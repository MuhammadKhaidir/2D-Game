package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;

import Entitas.HeroGachaKeeper;
import Main.GamePanel;
import Main.HeroRoster.Hero;

/**
 * Halaman PAHLAWAN di backpack (tab sebelah ITEM): daftar semua pahlawan di kiri, detail yang dipilih di kanan.
 * Cuma menampilkan; tidak ada item di sini. Digambar BackpackUI tiap frame, klik diteruskan lewat click().
 */
final class BackpackHeroPage {

    private static final Color SUB     = new Color(35, 25, 20);
    private static final Color OUTER   = new Color(45, 30, 20);
    private static final Color SLOT    = new Color(60, 45, 35);
    private static final Color DARK    = new Color(25, 20, 15);
    private static final Color BORDER  = new Color(220, 190, 150);
    private static final Color ACCENT  = new Color(250, 180, 40);
    private static final Color DIM     = new Color(150, 130, 112);
    private static final Color GOOD    = new Color(120, 220, 120);
    private static final Color BAD     = new Color(235, 100, 90);
    private static final Color HP_FILL = new Color(210, 60, 55);

    private static final int LIST_W = 230, GAP = 12, ROW_GAP = 8;

    private final Rectangle[] rowRects = new Rectangle[Hero.values().length];
    private final Map<Hero, BufferedImage> faces = new EnumMap<>(Hero.class);
    private final Map<Hero, BufferedImage> shadows = new EnumMap<>(Hero.class);
    private int selected = 0;

    /** Klik baris = pilih pahlawan; double-click = panggil / pulangkan (Juggernaut, Nyx, Hellflame). */
    boolean click(int mx, int my, int clickCount, GamePanel gp) {
        Hero[] heroes = Hero.values();
        for (int i = 0; i < rowRects.length; i++) {
            if (rowRects[i] != null && rowRects[i].contains(mx, my)) {
                selected = i;
                if (clickCount >= 2) gp.heroRoster.toggleCall(heroes[i]);
                return true;
            }
        }
        return false;
    }

    /** Jumlah pahlawan yang sudah dimiliki, buat label tab. */
    static int ownedCount(GamePanel gp) {
        int n = 0;
        for (Hero h : Hero.values()) if (gp.heroRoster.has(h)) n++;
        return n;
    }

    // ───────────────────────── status pahlawan ─────────────────────────

    private static final class Info {
        boolean owned, alive, follow;
        int life, max;
    }

    private static Info info(Hero h, GamePanel gp) {
        Info i = new Info();
        i.owned = gp.heroRoster.has(h);
        if (!i.owned) return i;
        i.follow = gp.heroRoster.isCalled(h);
        switch (h) {
            case JUGGERNAUT:
                if (gp.juggernaut != null) {
                    i.alive = gp.juggernaut.isAlive();
                    i.life = gp.juggernaut.life; i.max = gp.juggernaut.maxLife;
                }
                break;
            case NYX:
                if (gp.nyx != null) {
                    i.alive = gp.nyx.isAlive();
                    i.life = gp.nyx.life; i.max = gp.nyx.maxLife;
                }
                break;
            case ELDRIN:
                if (gp.royalWizard != null) {
                    i.alive = gp.royalWizard.isAlive();
                    i.life = gp.royalWizard.life; i.max = gp.royalWizard.maxLife;
                }
                break;
            case HELLFLAME:
                if (gp.hellflame != null) {
                    i.alive = gp.hellflame.isAlive();
                    i.life = gp.hellflame.life; i.max = gp.hellflame.maxLife;
                }
                break;
        }
        return i;
    }

    private static String statusText(Info i) {
        if (!i.owned) return "Belum didapat";
        if (!i.alive) return "Gugur";
        return i.follow ? "Mengikuti kamu" : "Berjaga";
    }

    private static Color statusColor(Info i) {
        if (!i.owned) return DIM;
        if (!i.alive) return BAD;
        return i.follow ? GOOD : ACCENT;
    }

    // ───────────────────────── gambar ─────────────────────────

    private BufferedImage face(Hero h, boolean owned) {
        if (owned) return faces.computeIfAbsent(h, k -> trim(HeroGachaKeeper.portrait(k)));
        return shadows.computeIfAbsent(h, k -> {                 // siluet gelap: belum didapat
            BufferedImage src = face(k, true);
            BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < src.getHeight(); y++)
                for (int x = 0; x < src.getWidth(); x++)
                    if ((src.getRGB(x, y) >>> 24) > 40) out.setRGB(x, y, 0xFF1E1830);
            return out;
        });
    }

    /** Buang pinggiran transparan supaya tiap pahlawan memenuhi kotaknya (ukuran kanvas tiap hero beda). */
    private static BufferedImage trim(BufferedImage src) {
        int x0 = src.getWidth(), y0 = src.getHeight(), x1 = -1, y1 = -1;
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++)
                if ((src.getRGB(x, y) >>> 24) > 0) {
                    if (x < x0) x0 = x;
                    if (x > x1) x1 = x;
                    if (y < y0) y0 = y;
                    if (y > y1) y1 = y;
                }
        if (x1 < 0) return src;
        return src.getSubimage(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    private static void drawFace(Graphics2D g2, BufferedImage img, int x, int y, int size) {
        double s = size / (double) Math.max(img.getWidth(), img.getHeight());
        if (s >= 1) s = Math.floor(s);                       // kelipatan bulat: pixel art tetap tajam
        int w = (int) Math.round(img.getWidth() * s), h = (int) Math.round(img.getHeight() * s);
        Object hint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.drawImage(img, x + (size - w) / 2, y + (size - h) / 2, w, h, null);
        if (hint != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint);
    }

    private static String fit(FontMetrics fm, String s, int maxW) {
        if (fm.stringWidth(s) <= maxW) return s;
        while (s.length() > 1 && fm.stringWidth(s + "...") > maxW) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static int wrap(Graphics2D g2, String text, int x, int y, int maxW, int lineH) {
        FontMetrics fm = g2.getFontMetrics();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (fm.stringWidth(next) > maxW && line.length() > 0) {
                g2.drawString(line.toString(), x, y);
                y += lineH;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) { g2.drawString(line.toString(), x, y); y += lineH; }
        return y;
    }

    /** Gambar seluruh halaman di area (x, y, w, h). */
    void draw(Graphics2D g2, int x, int y, int w, int h, GamePanel gp) {
        Hero[] heroes = Hero.values();
        g2.setStroke(new BasicStroke(1));
        if (selected >= heroes.length) selected = 0;

        // ── daftar (kiri) ──
        int rowH = (h - ROW_GAP * (heroes.length - 1)) / heroes.length;
        for (int i = 0; i < heroes.length; i++) {
            Hero hero = heroes[i];
            Info inf = info(hero, gp);
            int ry = y + i * (rowH + ROW_GAP);
            rowRects[i] = new Rectangle(x, ry, LIST_W, rowH);

            g2.setColor(SUB);
            g2.fillRect(x, ry, LIST_W, rowH);
            g2.setColor(i == selected ? ACCENT : OUTER);
            g2.drawRect(x, ry, LIST_W, rowH);
            if (i == selected) g2.drawRect(x + 1, ry + 1, LIST_W - 2, rowH - 2);

            int box = Math.min(rowH - 16, 64);
            g2.setColor(DARK);
            g2.fillRect(x + 10, ry + (rowH - box) / 2, box, box);
            drawFace(g2, face(hero, inf.owned), x + 10, ry + (rowH - box) / 2, box);

            int tx = x + 10 + box + 10, tw = LIST_W - (tx - x) - 8;
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(inf.owned ? Color.WHITE : DIM);
            g2.drawString(fit(fm, hero.title, tw), tx, ry + rowH / 2 - 4);
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(statusColor(inf));
            g2.drawString(fit(g2.getFontMetrics(), statusText(inf), tw), tx, ry + rowH / 2 + 14);
        }

        // ── detail (kanan) ──
        int dx = x + LIST_W + GAP, dw = w - LIST_W - GAP;
        Hero hero = heroes[selected];
        Info inf = info(hero, gp);
        g2.setColor(SUB);
        g2.fillRect(dx, y, dw, h);
        g2.setColor(OUTER);
        g2.drawRect(dx, y, dw, h);

        int pad = 16, box = 150;
        g2.setColor(DARK);
        g2.fillRect(dx + pad, y + pad, box, box);
        g2.setColor(OUTER);
        g2.drawRect(dx + pad, y + pad, box, box);
        drawFace(g2, face(hero, inf.owned), dx + pad + 4, y + pad + 4, box - 8);

        int tx = dx + pad + box + pad, tw = dx + dw - pad - tx;
        g2.setFont(new Font("Monospaced", Font.BOLD, 16));
        g2.setColor(inf.owned ? ACCENT : DIM);
        int ty = y + pad + 16;
        g2.drawString(fit(g2.getFontMetrics(), hero.title, tw), tx, ty);

        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(statusColor(inf));
        ty += 24;
        g2.drawString(statusText(inf), tx, ty);

        if (inf.owned && inf.alive && inf.max > 0) {              // bar HP
            ty += 14;
            int bw = Math.min(tw, 200), bh = 12;
            g2.setColor(DARK);
            g2.fillRect(tx, ty, bw, bh);
            g2.setColor(HP_FILL);
            g2.fillRect(tx, ty, (int) (bw * Math.max(0, Math.min(1, inf.life / (double) inf.max))), bh);
            g2.setColor(BORDER);
            g2.drawRect(tx, ty, bw, bh);
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(Color.WHITE);
            g2.drawString("HP " + Math.max(0, inf.life) + " / " + inf.max, tx, ty + bh + 15);
            ty += bh + 15;
        }

        // keterangan
        int infoY = y + pad + box + 22;
        g2.setColor(OUTER);
        g2.drawLine(dx + pad, infoY - 12, dx + dw - pad, infoY - 12);
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(ACCENT);
        g2.drawString("INFO", dx + pad, infoY + 2);
        g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
        g2.setColor(Color.WHITE);
        int ly = wrap(g2, hero.desc, dx + pad, infoY + 22, dw - pad * 2, 17);
        g2.setColor(new Color(200, 180, 150));
        ly = wrap(g2, hero.hint, dx + pad, ly + 2, dw - pad * 2, 17);

        if (!inf.owned) {
            g2.setColor(DIM);
            wrap(g2, "Dapatkan lewat panggilan (gacha) di Seraphine.", dx + pad, ly + 10, dw - pad * 2, 17);
        } else if (hero != Hero.ELDRIN) {                           // Eldrin patroli sendiri; sisanya bisa dipanggil
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(ACCENT);
            g2.drawString("Dipanggil: " + gp.heroRoster.calledCount() + " / " + Main.HeroRoster.MAX_CALLED_HEROES,
                    dx + pad, y + h - 14);
        }
    }
}
