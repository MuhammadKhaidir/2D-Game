package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;

import Entitas.HeroGachaKeeper;
import Item.ItemManager;
import Main.GamePanel;
import Main.HeroRoster;

/** Layar gacha pahlawan (dibuka dari dialog Seraphine). Selama terbuka dunia berhenti. Klik PANGGIL, ESC keluar. */
public class HeroGachaUI {

    public boolean visible = false;

    private static final int PANEL_W = 720, PANEL_H = 420;
    private static final int CARD_W = 92, CARD_H = 210; // tujuh kartu muat satu baris
    private static final int ROLL_FRAMES = 70;           // lama animasi pemanggilan

    private static final Font TITLE = new Font("Monospaced", Font.BOLD, 18);
    private static final Font BOLD = new Font("Monospaced", Font.BOLD, 13);
    private static final Font SMALL = new Font("Monospaced", Font.PLAIN, 11);
    private static final Color GOLD = new Color(250, 190, 60);
    private static final Color TEXT = new Color(235, 228, 255);
    private static final Color DIM = new Color(165, 150, 200);
    private static final Color GOOD = new Color(130, 225, 140);

    private final GamePanel gp;
    private final BufferedImage[] shadows = new BufferedImage[HeroRoster.Hero.values().length];
    private HeroRoster.Pull result;                      // hasil terakhir (sudah diterima player)
    private String warning = "";
    private int roll = 0;                                // > 0 = animasi masih jalan
    private int tick = 0;
    private boolean hover = false;

    public HeroGachaUI(GamePanel gp) { this.gp = gp; }

    public void open() {
        visible = true;
        result = null;
        warning = "";
        roll = 0;
        gp.KeyH.escPressed = false;
    }

    public void close() {
        visible = false;
        roll = 0;
    }

    public void update() {
        if (!visible) return;
        if (gp.KeyH.escPressed) {
            gp.KeyH.escPressed = false;
            close();
            return;
        }
        tick++;
        if (roll > 0) roll--;
    }

    private int panelX() { return (gp.screenWidth - PANEL_W) / 2; }
    private int panelY() { return (gp.screenHeight - PANEL_H) / 2; }
    private Rectangle button() { return new Rectangle(panelX() + PANEL_W / 2 - 110, panelY() + 332, 220, 38); }

    public void handleMouseMove(MouseEvent e) {
        hover = button().contains(e.getPoint());
    }

    public void handleMouseClick(MouseEvent e) {
        if (!visible || e.getButton() != MouseEvent.BUTTON1) return;
        if (CloseButton.rect(panelX(), panelY(), PANEL_W, 12, 8).contains(e.getPoint())) {
            close();
            return;
        }
        if (!button().contains(e.getPoint()) || roll > 0 || gp.heroRoster.allOwned()) return;

        HeroRoster.Pull p = gp.heroRoster.pull();
        if (p == null) {
            warning = "Coin kurang!";
            return;
        }
        warning = "";
        result = p;
        roll = ROLL_FRAMES;
        gp.playSE("FireWhoosh.wav", 1.6f);
    }

    public void draw(Graphics2D g2) {
        if (!visible) return;
        Font oldFont = g2.getFont();
        Stroke oldStroke = g2.getStroke();
        int px = panelX(), py = panelY(), mid = px + PANEL_W / 2;
        ItemManager im = ItemManager.get();
        HeroRoster roster = gp.heroRoster;

        g2.setColor(new Color(0, 0, 0, 140));
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);
        g2.setColor(new Color(24, 16, 42, 248));
        g2.fillRoundRect(px, py, PANEL_W, PANEL_H, 20, 20);
        g2.setColor(new Color(170, 130, 240));
        g2.setStroke(new BasicStroke(3));
        g2.drawRoundRect(px, py, PANEL_W, PANEL_H, 20, 20);
        g2.setStroke(new BasicStroke(1));
        CloseButton.draw(g2, CloseButton.rect(px, py, PANEL_W, 12, 8));

        text(g2, "Pemanggilan Pahlawan", TITLE, GOLD, mid, py + 32);
        text(g2, "Coin kamu: " + im.count(im.COIN), BOLD, TEXT, mid, py + 54);

        HeroRoster.Hero[] heroes = HeroRoster.Hero.values();
        int cardRowW = heroes.length * CARD_W + (heroes.length - 1) * 10;
        for (int i = 0; i < heroes.length; i++) {
            HeroRoster.Hero h = heroes[i];
            int cx = px + (PANEL_W - cardRowW) / 2 + i * (CARD_W + 10), cy = py + 68;
            // selama animasi, pahlawan yang baru didapat masih ditutup
            boolean has = roster.has(h) && !(roll > 0 && result != null && result.hero == h);
            boolean fresh = roll == 0 && result != null && result.hero == h;
            g2.setColor(new Color(40, 28, 66));
            g2.fillRoundRect(cx, cy, CARD_W, CARD_H, 14, 14);
            g2.setColor(fresh ? GOLD : new Color(100, 75, 150));
            g2.setStroke(new BasicStroke(fresh ? 3 : 1));
            g2.drawRoundRect(cx, cy, CARD_W, CARD_H, 14, 14);
            g2.setStroke(new BasicStroke(1));

            Object hint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            BufferedImage face = has ? HeroGachaKeeper.portrait(h) : shadow(h);
            g2.drawImage(face, cx + CARD_W / 2 - 44, cy + 30, 88, 88, null);
            if (hint != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint);

            fitText(g2, h.title, BOLD, has ? TEXT : DIM, cx + CARD_W / 2, cy + 134, CARD_W - 8);
            wrapText(g2, h.desc, cx + CARD_W / 2, cy + 149);
            wrapText(g2, h.hint, cx + CARD_W / 2, cy + 173);
            fitText(g2, has ? "DIMILIKI" : "Belum didapat", BOLD, has ? GOOD : DIM, cx + CARD_W / 2, cy + 203, CARD_W - 8);
        }

        // hasil / animasi
        if (roll > 0) {
            for (int i = 0; i < 12; i++) {
                double a = tick * 0.2 + i * Math.PI / 6;
                int r = 6 + roll * 2;
                g2.setColor(i % 2 == 0 ? GOLD : new Color(120, 230, 255));
                g2.fillOval(mid + (int) (Math.cos(a) * r) - 4, py + 306 + (int) (Math.sin(a) * r * 0.25) - 4, 8, 8);
            }
            text(g2, "Memanggil...", BOLD, TEXT, mid, py + 310);
        } else if (!warning.isEmpty()) {
            text(g2, warning, BOLD, new Color(240, 110, 100), mid, py + 310);
        } else if (result != null) {
            text(g2, result.text, BOLD, result.hero != null ? GOLD : TEXT, mid, py + 310);
        }

        Rectangle b = button();
        boolean ready = roll == 0 && !roster.allOwned() && im.count(im.COIN) >= HeroRoster.PULL_COST;
        g2.setColor(!ready ? new Color(70, 62, 84) : hover ? new Color(150, 95, 225) : new Color(120, 70, 190));
        g2.fillRoundRect(b.x, b.y, b.width, b.height, 12, 12);
        text(g2, roster.allOwned() ? "SEMUA SUDAH DIDAPAT" : "PANGGIL (" + HeroRoster.PULL_COST + " Coin)",
             BOLD, Color.WHITE, mid, b.y + 24);

        if (!roster.allOwned()) {
            text(g2, "Peluang pahlawan " + HeroRoster.HERO_PERCENT + "%  -  pasti dapat dalam "
                    + roster.pullsUntilGuaranteed() + " panggilan", SMALL, DIM, mid, py + 390);
        }
        text(g2, "ESC = keluar", SMALL, DIM, mid, py + 408);

        g2.setFont(oldFont);
        g2.setStroke(oldStroke);
    }

    /** Siluet gelap buat pahlawan yang belum didapat. */
    private BufferedImage shadow(HeroRoster.Hero h) {
        int i = h.ordinal();
        if (shadows[i] == null) {
            BufferedImage src = HeroGachaKeeper.portrait(h);
            BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < src.getHeight(); y++)
                for (int x = 0; x < src.getWidth(); x++)
                    out.setRGB(x, y, (src.getRGB(x, y) & 0xFF000000) | 0x0E0818);
            shadows[i] = out;
        }
        return shadows[i];
    }

    /** Teks di tengah centerX; font dikecilkan (maksimal sampai 8pt) kalau lebih lebar dari maxW, biar nggak meluber ke kartu sebelah. */
    private void fitText(Graphics2D g2, String s, Font f, Color c, int centerX, int y, int maxW) {
        Font use = f;
        g2.setFont(use);
        while (g2.getFontMetrics().stringWidth(s) > maxW && use.getSize() > 8) {
            use = use.deriveFont((float) (use.getSize() - 1));
            g2.setFont(use);
        }
        text(g2, s, use, c, centerX, y);
    }

    /** Teks kecil di kartu: dipotong per kata jadi maksimal dua baris supaya gak nabrak kartu sebelah. */
    private void wrapText(Graphics2D g2, String s, int centerX, int y) {
        g2.setFont(SMALL);
        int cut = s.length();
        while (cut > 0 && g2.getFontMetrics().stringWidth(s.substring(0, cut)) > CARD_W - 8) cut = s.lastIndexOf(' ', cut - 1);
        if (cut <= 0 || cut == s.length()) { fitText(g2, s, SMALL, DIM, centerX, y, CARD_W - 8); return; }
        fitText(g2, s.substring(0, cut), SMALL, DIM, centerX, y, CARD_W - 8);
        fitText(g2, s.substring(cut + 1), SMALL, DIM, centerX, y + 11, CARD_W - 8);
    }

    private void text(Graphics2D g2, String s, Font f, Color c, int centerX, int y) {
        g2.setFont(f);
        g2.setColor(c);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(s, centerX - fm.stringWidth(s) / 2, y);
    }
}
