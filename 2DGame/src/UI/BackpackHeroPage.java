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
import java.util.LinkedHashMap;
import java.util.Map;

import Entitas.HeroGachaKeeper;
import Entitas.HeroSkillInfo;
import Entitas.Hellflame;
import Entitas.SwordTaoist;
import Entitas.Elf;
import Entitas.KnifeThrower;
import Entitas.Juggernaut;
import Entitas.Nyx;
import Entitas.RoyalWizard;
import Main.GamePanel;
import Main.HeroRoster.Hero;
import World.GifFrames;

/**
 * Halaman PAHLAWAN di backpack (tab sebelah ITEM): daftar semua pahlawan di kiri, detail yang dipilih di kanan:
 * animasi skill (GIF looping), daftar skill yang bisa diklik, damage / area / cooldown / efek. Tidak ada item di sini. Digambar BackpackUI tiap frame, klik diteruskan lewat click().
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
    private final Rectangle[] gearRects = new Rectangle[4];

    /** Klik kanan slot aksesori = lepas, balik ke tas. */
    void rightClick(int mx, int my, GamePanel gp) {
        Hero h = Hero.values()[selected];
        for (int i = 0; i < gearRects.length; i++)
            if (gearRects[i] != null && gearRects[i].contains(mx, my)) gp.heroRoster.removeGear(h, i);
    }

    // skill: animasi GIF + daftar tombol
    private static final int PREVIEW_W = 264, PREVIEW_H = 198, MAX_SKILLS = 5, GIF_CACHE = 3;
    private final Rectangle[] skillRects = new Rectangle[MAX_SKILLS];
    private final Map<Hero, HeroSkillInfo[]> skills = new EnumMap<>(Hero.class);
    /** GIF di-decode baru waktu dibuka; cuma beberapa yang terakhir disimpan biar hemat memori. */
    private final Map<String, GifFrames> gifs = new LinkedHashMap<String, GifFrames>(8, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, GifFrames> e) { return size() > GIF_CACHE; }
    };
    private int selectedSkill = 0;
    private long gifStart = System.currentTimeMillis();

    /** Klik skill = putar animasinya. Klik baris = pilih pahlawan; double-click = panggil / pulangkan (Juggernaut, Nyx, Hellflame). */
    boolean click(int mx, int my, int clickCount, GamePanel gp) {
        Hero[] heroes = Hero.values();
        for (int i = 0; i < gearRects.length; i++) {
            if (gearRects[i] != null && gearRects[i].contains(mx, my)) {
                gp.heroRoster.cycleGear(heroes[selected], i);
                return true;
            }
        }
        for (int i = 0; i < skillRects.length; i++) {
            if (skillRects[i] != null && skillRects[i].contains(mx, my)) {
                selectSkill(i);
                return true;
            }
        }
        for (int i = 0; i < rowRects.length; i++) {
            if (rowRects[i] != null && rowRects[i].contains(mx, my)) {
                if (selected != i) selectSkill(0);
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
            case SWORD_TAOIST:
                if (gp.swordTaoist != null) {
                    i.alive = gp.swordTaoist.isAlive();
                    i.life = gp.swordTaoist.life; i.max = gp.swordTaoist.maxLife;
                }
                break;
            case ELF:
                if (gp.elf != null) {
                    i.alive = gp.elf.isAlive();
                    i.life = gp.elf.life; i.max = gp.elf.maxLife;
                }
                break;
            case KNIFE:
                if (gp.knifeThrower != null) {
                    i.alive = gp.knifeThrower.isAlive();
                    i.life = gp.knifeThrower.life; i.max = gp.knifeThrower.maxLife;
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
        if (!i.owned) return "Not obtained";
        if (!i.alive) return "Fallen";
        return i.follow ? "Following you" : "On guard";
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
        drawDetail(g2, heroes[selected], x + LIST_W + GAP, y, w - LIST_W - GAP, h, gp);
    }

    // ───────────────────────── detail + skill ─────────────────────────

    private void selectSkill(int index) {
        selectedSkill = index;
        gifStart = System.currentTimeMillis();           // animasi mulai dari awal
    }

    private static HeroSkillInfo[] skillsOf(Hero h) {
        switch (h) {
            case JUGGERNAUT: return Juggernaut.skillInfos();
            case NYX:        return Nyx.skillInfos();
            case ELDRIN:     return RoyalWizard.skillInfos();
            case SWORD_TAOIST: return SwordTaoist.skillInfos();
            case ELF:        return Elf.skillInfos();
            case KNIFE:      return KnifeThrower.skillInfos();
            default:         return Hellflame.skillInfos();
        }
    }

    private static String passiveOf(Hero h) {
        switch (h) {
            case JUGGERNAUT: return Juggernaut.passiveInfo();
            case NYX:        return Nyx.passiveInfo();
            case ELDRIN:     return RoyalWizard.passiveInfo();
            case SWORD_TAOIST: return SwordTaoist.passiveInfo();
            case ELF:        return Elf.passiveInfo();
            case KNIFE:      return KnifeThrower.passiveInfo();
            default:         return Hellflame.passiveInfo();
        }
    }

    private static int baseLife(Hero h) {
        switch (h) {
            case JUGGERNAUT: return Juggernaut.baseLife();
            case NYX:        return Nyx.baseLife();
            case ELDRIN:     return RoyalWizard.baseLife();
            case SWORD_TAOIST: return SwordTaoist.baseLife();
            case ELF:        return Elf.baseLife();
            case KNIFE:      return KnifeThrower.baseLife();
            default:         return Hellflame.baseLife();
        }
    }

    private void drawDetail(Graphics2D g2, Hero hero, int dx, int y, int dw, int h, GamePanel gp) {
        Info inf = info(hero, gp);
        g2.setColor(SUB);
        g2.fillRect(dx, y, dw, h);
        g2.setColor(OUTER);
        g2.drawRect(dx, y, dw, h);

        // kepala: potret, nama, HP, status, pasif
        int pad = 10, box = 46;
        g2.setColor(DARK);
        g2.fillRect(dx + pad, y + 8, box, box);
        g2.setColor(OUTER);
        g2.drawRect(dx + pad, y + 8, box, box);
        drawFace(g2, face(hero, inf.owned), dx + pad + 2, y + 10, box - 4);

        int tx = dx + pad + box + 10, tw = dx + dw - pad - tx;
        int gs = 28, gx = dx + dw - pad - 4 * (gs + 6) + 6;   // 4 slot aksesori di pojok kanan atas
        for (int i = 0; i < gearRects.length; i++) {
            gearRects[i] = null;
            if (!inf.owned) continue;
            Rectangle r = new Rectangle(gx + i * (gs + 6), y + 4, gs, gs);
            gearRects[i] = r;
            String name = gp.heroRoster.gear(hero).get(i);
            g2.setColor(DARK);
            g2.fillRect(r.x, r.y, gs, gs);
            g2.setColor(name != null ? ACCENT : OUTER);
            g2.drawRect(r.x, r.y, gs, gs);
            Item.Item item = name == null ? null : Item.ItemManager.get().accessory(name);
            if (item != null) g2.drawImage(item.icon, r.x + 3, r.y + 3, gs - 6, gs - 6, null);
            g2.setFont(new Font("Monospaced", Font.BOLD, 8));
            g2.setColor(DIM);
            String label = Item.HeroGear.SLOT_NAMES[i];
            g2.drawString(label, r.x + (gs - g2.getFontMetrics().stringWidth(label)) / 2, r.y + gs + 9);
        }
        int headW = inf.owned ? gx - tx - 8 : tw;
        g2.setFont(new Font("Monospaced", Font.BOLD, 15));
        g2.setColor(inf.owned ? ACCENT : DIM);
        g2.drawString(fit(g2.getFontMetrics(), hero.title, headW), tx, y + 21);

        g2.setFont(new Font("Monospaced", Font.BOLD, 11));
        boolean showLife = inf.owned && inf.alive && inf.max > 0;
        String hp = showLife ? "HP " + Math.max(0, inf.life) + " / " + inf.max : "HP " + baseLife(hero);
        g2.setColor(Color.WHITE);
        g2.drawString(hp, tx, y + 37);
        g2.setColor(statusColor(inf));
        g2.drawString(statusText(inf), tx + g2.getFontMetrics().stringWidth(hp) + 14, y + 37);
        Item.HeroGear prog = gp.heroRoster.gear(hero);
        if (inf.owned) {   // level & XP di bawah nama slot aksesori
            g2.setColor(ACCENT);
            String lv = "Lv " + prog.level() + "  XP " + prog.xp() + "/" + prog.xpNeeded();
            g2.drawString(lv, dx + dw - pad - g2.getFontMetrics().stringWidth(lv), y + 52);
        }
        g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
        g2.setColor(new Color(200, 180, 150));
        g2.drawString(fit(g2.getFontMetrics(), "Passive: " + passiveOf(hero), inf.owned ? tw - 130 : tw), tx, y + 52);

        HeroSkillInfo[] list = skills.computeIfAbsent(hero, BackpackHeroPage::skillsOf);
        if (selectedSkill >= list.length) selectedSkill = 0;
        HeroSkillInfo skill = list[selectedSkill];

        // animasi skill
        int py = y + 62, px = dx + pad;
        drawPreview(g2, skill, px, py, gp);

        // tombol skill
        int bx = px + PREVIEW_W + 8, bw = dx + dw - pad - bx, bh = 36, gap = (PREVIEW_H - bh * MAX_SKILLS) / (MAX_SKILLS - 1);
        for (int i = 0; i < skillRects.length; i++) {
            if (i >= list.length) { skillRects[i] = null; continue; }
            int by = py + i * (bh + gap);
            skillRects[i] = new Rectangle(bx, by, bw, bh);
            boolean on = i == selectedSkill;
            g2.setColor(on ? SLOT : DARK);
            g2.fillRect(bx, by, bw, bh);
            g2.setColor(on ? ACCENT : OUTER);
            g2.drawRect(bx, by, bw, bh);
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(on ? Color.WHITE : BORDER);
            int lines = g2.getFontMetrics().stringWidth(list[i].name) > bw - 52 ? 2 : 1;
            // Eldrin: skill 1 = Fireball. Pahlawan lain: baris pertama = serangan biasa (selalu kebuka).
            int cmd = hero == Hero.ELDRIN || hero == Hero.ELF || hero == Hero.SWORD_TAOIST ? i : i - 1;
            boolean locked = cmd >= 0 && !prog.unlocked(cmd);
            if (locked) g2.setColor(DIM);
            wrap(g2, locked ? "Lv " + Item.HeroGear.skillLevel(cmd) + " - " + list[i].name : list[i].name, bx + 6, by + (lines == 1 ? 22 : 15), bw - 12, 13);
        }

        // keterangan skill
        int ly = py + PREVIEW_H + 16, lw = dw - pad * 2;
        ly = field(g2, "Damage  ", skill.damage, px, ly, lw, GOOD);
        ly = field(g2, "Area    ", skill.area, px, ly, lw, Color.WHITE);
        ly = field(g2, "Cooldown", skill.cooldown, px, ly, lw, Color.WHITE);
        field(g2, "Effect  ", skill.effect, px, ly, lw, Color.WHITE);

        // baris bawah: cara memanggil
        g2.setFont(new Font("Monospaced", Font.BOLD, 10));
        String foot;
        if (!inf.owned) foot = "Get heroes by summoning (gacha) from Seraphine.";
        else if (hero == Hero.ELDRIN) foot = hero.hint;              // Eldrin patroli sendiri, nggak bisa dipanggil
        else foot = "Double-click a name = call / send home   Called " + gp.heroRoster.calledCount()
                + "/" + Main.HeroRoster.MAX_CALLED_HEROES;
        g2.setColor(inf.owned ? ACCENT : DIM);
        g2.drawString(fit(g2.getFontMetrics(), foot, lw - 110), px, y + h - 7);
        if (inf.owned) {   // bonus dari level
            String bonus = "DMG/HP +" + (prog.level() - 1) + "%  DEF +" + prog.defenseBonus();
            g2.setColor(GOOD);
            g2.drawString(bonus, dx + dw - pad - g2.getFontMetrics().stringWidth(bonus), y + h - 7);
        }
    }

    /** "Label  nilai", nilainya turun baris kalau kepanjangan. */
    private int field(Graphics2D g2, String label, String value, int x, int y, int w, Color color) {
        g2.setFont(new Font("Monospaced", Font.BOLD, 11));
        g2.setColor(ACCENT);
        g2.drawString(label, x, y);
        int off = g2.getFontMetrics().stringWidth(label) + 8;
        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        g2.setColor(color);
        return wrap(g2, value, x + off, y, w - off, 13) + 1;
    }

    private void drawPreview(Graphics2D g2, HeroSkillInfo skill, int x, int y, GamePanel gp) {
        g2.setColor(DARK);
        g2.fillRect(x, y, PREVIEW_W, PREVIEW_H);
        GifFrames gif = gifs.computeIfAbsent(skill.gif,
                n -> GifFrames.load(BackpackHeroPage.class, "/Aset/HeroPreview/" + n + ".gif", gp.FPS));
        if (gif != null && gif.size() > 0) {
            long tick = (System.currentTimeMillis() - gifStart) * gp.FPS / 1000 % Math.max(1, gif.totalTicks());
            int f = 0;
            while (f < gif.size() - 1 && tick >= gif.delayTicks[f]) tick -= gif.delayTicks[f++];
            g2.drawImage(gif.frames[f], x, y, null);
        } else {
            g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
            g2.setColor(DIM);
            g2.drawString("No animation yet", x + 70, y + PREVIEW_H / 2);
        }
        g2.setColor(OUTER);
        g2.drawRect(x, y, PREVIEW_W, PREVIEW_H);
    }
}
