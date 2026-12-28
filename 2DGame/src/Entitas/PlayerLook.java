package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

import Main.GamePanel;

/** NPC pakai sprite badan player + baju player yang diwarnai ulang. */
public enum PlayerLook {
    // warna: baju (lengan/kerah), rompi & sepatu, celana
    GUARD(0x2F5FB3, 0x8A93A3, 0x2B2F3A, Hair.NONE, 0, 0x1E1A20),               // botak, brewok hitam
    MYSTIC(0x6B3FA0, 0x4A3B66, 0x2E2547, Hair.SHORT, 0x2A2228, 0),
    KID(0xE0A526, 0x5F9E4A, 0x6B4A2E, Hair.SHORT, 0x8A5A2B, 0),
    POTION(0x2E8B57, 0xD8CBA0, 0x3E5C48, Hair.SHORT, 0x8E3B24, 0),
    ARMOR(0xB5561D, 0x6B4A33, 0x3A3A3A, Hair.SHORT, 0x1E1A20, 0x1E1A20),       // rambut + brewok hitam
    KEEPER(0x2FB7C4, 0xE6E2F0, 0x54408A, Hair.SHORT, 0xA8A8B8, 0),
    // warga elf netral di Hutan Elf (rambut panjang + kuping runcing)
    ELF_LEAF(0x3F8F4E, 0x8A6A3F, 0x2F4A35, Hair.ELF, 0xE8C860, 0),
    ELF_MOON(0x4B5FA8, 0xC8D0E0, 0x343A5C, Hair.ELF, 0xD8DCE8, 0),
    ELF_BARK(0x7A5A34, 0x4F7A4A, 0x3E3226, Hair.ELF, 0x8A4A28, 0),
    ELF_TEAL(0x1F7A78, 0xD8D2A8, 0x24484A, Hair.ELF, 0xB8E0C0, 0),
    ELF_DUSK(0x6E3F7A, 0x6A8A58, 0x34283C, Hair.ELF, 0x3A2E30, 0),
    // pedagang pasar kerajaan (buah, gerabah, kain, senjata)
    VENDOR_RED(0xC0392B, 0xEFE6D2, 0x5A3A28, Hair.SHORT, 0x3A2418, 0),
    VENDOR_BLUE(0x2E6DB4, 0xD9C08A, 0x33405A, Hair.SHORT, 0xB8B0A8, 0xB8B0A8),
    VENDOR_GREEN(0x2E8B57, 0xE8D9B0, 0x4A3A50, Hair.SHORT, 0x6B2E1C, 0),
    VENDOR_OCHRE(0xC8901A, 0x6A4A30, 0x2E2E34, Hair.NONE, 0, 0x4A2E1E),
    // warga yang belanja
    TOWN_ROSE(0xC75B7A, 0xF0E0D0, 0x5A4458, Hair.SHORT, 0x4A2A1A, 0),
    TOWN_SKY(0x5AA6C8, 0x8A6A48, 0x3A4A5A, Hair.SHORT, 0xD0A850, 0),
    TOWN_SAND(0xC9B27C, 0x7A5238, 0x4A4034, Hair.SHORT, 0x241C18, 0),
    TOWN_MOSS(0x6E8B3D, 0xB89A6A, 0x44382A, Hair.SHORT, 0x9A4A20, 0),
    TOWN_PLUM(0x7E4E8E, 0xC8C0D8, 0x2E2A40, Hair.SHORT, 0x6A6A74, 0);

    private enum Hair { NONE, SHORT, ELF }
    private final Hair hair;
    private final int hairColor, beardColor;   // beardColor 0 = gak brewokan

    private final int shirt, vest, pants;
    private final Map<String, BufferedImage> cache = new HashMap<>();

    PlayerLook(int shirt, int vest, int pants, Hair hair, int hairColor, int beardColor) {
        this.hair = hair;
        this.hairColor = hairColor;
        this.beardColor = beardColor;
        this.shirt = shirt;
        this.vest = vest;
        this.pants = pants;
    }

    /** dir: down/up/left/right. state: "idle", "walk" (6 frame), "run" (3 frame), "punch" (4 frame), "dead" (3 frame). */
    public BufferedImage frame(String state, String dir, int i) {
        return cache.computeIfAbsent(state + dir + i, k -> build(state, dir, i));
    }

    private BufferedImage build(String state, String dir, int i) {
        String d = "up".equals(dir) ? "Back" : "left".equals(dir) ? "Left" : "right".equals(dir) ? "Right" : "Front";
        String body, cloth;
        if ("walk".equals(state)) {
            body = d + "Walk" + (i + 1);
            cloth = "Cloth" + d + "Walk (" + (i + 1) + ")";
        } else if ("run".equals(state)) {
            body = d + "Run" + (i + 1);
            cloth = "Cloth" + d + "Run (" + (i + 1) + ")";
        } else if ("slash".equals(state)) {          // tebasan pedang, sama dengan serangan 1 player
            body = d + "Attack (" + (i + 1) + ")";
            cloth = "BaseCloth" + d + "2 (" + (i + 1) + ")";
        } else if ("swing".equals(state)) {          // serangan 2 player: ayunan perisai
            body = d + "Swing (" + (i + 1) + ")";
            cloth = "BaseCloth" + d + "2 (" + (i + 5) + ")";
        } else if ("punch".equals(state)) {
            body = d + " (" + (i + 1) + ")";
            cloth = "BaseCloth" + d + " (" + (i + 1) + ")";
        } else if ("dead".equals(state)) {
            body = "Char" + d + "Dead (" + (i + 1) + ")";
            cloth = "CharDead" + d + "Cloth (" + (i + 1) + ")";
        } else {
            body = d + "Idle1";
            cloth = "Cloth" + d + "Idle";
        }
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        BufferedImage skin = read(body);
        g.drawImage(skin, 0, 0, null);
        BufferedImage c = read(cloth);
        if (c != null) g.drawImage(recolor(c), 0, 0, null);
        g.dispose();
        if (!"dead".equals(state)) decorate(out, skin, read(d + "Idle1"), d);
        else if (hair == Hair.ELF && "Front".equals(d) && i == 2) {   // pose rebahan: rambut + kuping
            for (int y = 25; y <= 34; y++)
                for (int x = 33; x <= 46; x++)
                    if (y <= 29 || x >= 43) tint(out, skin, x, y, hairColor);
            ear(out, 44, 31, 1);
        }
        return out;
    }

    /** Rambut & brewok digambar per piksel, nempel ke kepala di tiap frame. */
    private void decorate(BufferedImage out, BufferedImage skin, BufferedImage idle, String d) {
        if (hair == Hair.NONE && beardColor == 0) return;
        // cari geseran kepala frame ini dibanding pose idle (cocokin bagian atas tengkorak)
        int bx = 0, by = 0;
        long best = Long.MAX_VALUE;
        for (int dy = -6; dy <= 12; dy++) {
            for (int dx = -10; dx <= 10; dx++) {
                long diff = Math.abs(dx) + Math.abs(dy);        // kalau seri, pilih yang paling dekat
                for (int y = 15; y <= 21; y++)
                    for (int x = 26; x <= 38; x++) diff += 4L * colorDiff(idle.getRGB(x, y), skin.getRGB(x + dx, y + dy));
                if (diff < best) { best = diff; bx = dx; by = dy; }
            }
        }
        // cuma ganti warna piksel kulit yang sudah ada: bentuk, outline, dan bayangan sprite gak berubah
        boolean mirror = "Right".equals(d);                     // kanan = cermin dari koordinat kiri
        boolean front = "Front".equals(d), back = "Back".equals(d);
        for (int y = 15; y <= 27; y++) {
            for (int x = 25; x <= 38; x++) {
                int ix = mirror ? 63 - x : x;                   // koordinat pose idle menghadap depan/belakang/kiri
                boolean onHair = false, onBeard = false;
                if (front) {
                    onHair = y <= 18 || (y == 19 && (x <= 29 || x >= 34)) || (y <= 21 && (x <= 27 || x >= 36));
                    onBeard = ((y == 23 || y == 24) && (x <= 28 || x >= 35)) || (y >= 25 && y <= 26 && x >= 28 && x <= 35);
                } else if (back) {
                    onHair = y <= 22 || (y == 23 && x >= 29 && x <= 34);
                } else {
                    onHair = y <= 17 || (y == 18 && ix >= 30) || (y == 19 && ix >= 32) || (y == 20 && ix >= 35)
                            || (y >= 21 && y <= 22 && ix >= 36);
                    onBeard = (y == 24 && ix >= 31 && ix <= 32) || (y == 25 && ix >= 27 && ix <= 31)
                            || (y == 26 && ix >= 27 && ix <= 29);
                }
                if (hair == Hair.ELF) {                          // rambut panjang sampai tengkuk
                    if (front) onHair |= y <= 24 && (x <= 27 || x >= 36);
                    else if (back) onHair |= y <= 26;
                    else onHair |= y <= 25 && ix >= 35;
                }
                if (hair != Hair.NONE && onHair) tint(out, skin, x + bx, y + by, hairColor);
                if (beardColor != 0 && onBeard) tint(out, skin, x + bx, y + by, beardColor);
            }
        }
        if (hair != Hair.ELF) return;
        if (front || back) {
            ear(out, 26 + bx, 21 + by, -1);
            ear(out, 37 + bx, 21 + by, 1);
        } else {
            ear(out, (mirror ? 28 : 35) + bx, 21 + by, mirror ? -1 : 1);   // samping: menjulur ke belakang kepala
        }
    }

    /** Kuping runcing elf: menjulur miring ke atas dari (x, y) ke arah side (-1 kiri, 1 kanan). */
    private static void ear(BufferedImage out, int x, int y, int side) {
        int[][] px = {                                   // {maju, naik, warna}
            {0, 1, 0xFF101010}, {1, 1, 0xFF101010}, {2, 0, 0xFF101010}, {3, -1, 0xFF101010},
            {4, -2, 0xFF101010}, {4, -3, 0xFF101010},
            {0, 0, 0xFFD89878}, {1, 0, 0xFFF8D8B8}, {2, -1, 0xFFF8D8B8}, {3, -2, 0xFFF8D8B8},
            {0, -1, 0xFFF8D8B8}, {1, -1, 0xFFD89878}, {2, -2, 0xFF101010}, {3, -3, 0xFF101010},
            {0, -2, 0xFF101010}, {1, -2, 0xFF101010} };
        for (int[] p : px) out.setRGB(x + side * p[0], y + p[1], p[2]);
    }

    /** Kalau piksel itu kulit (dan gak ketutup baju), ganti ke warna rambut dengan terang-gelap yang sama. */
    private static void tint(BufferedImage out, BufferedImage skin, int x, int y, int color) {
        if (x < 0 || y < 0 || x >= 64 || y >= 64 || out.getRGB(x, y) != skin.getRGB(x, y)) return;
        double f;
        switch (skin.getRGB(x, y)) {
            case 0xFFF8D8B8: f = 1.3; break;   // kulit terang
            case 0xFFD89878: f = 1.0; break;   // kulit bayangan
            case 0xFF885848: f = 0.65; break;  // garis kulit
            default: return;                   // mata & outline hitam dibiarin
        }
        int r = (int) Math.min(255, ((color >> 16) & 255) * f);
        int g = (int) Math.min(255, ((color >> 8) & 255) * f);
        int b = (int) Math.min(255, (color & 255) * f);
        out.setRGB(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
    }

    private static int colorDiff(int a, int b) {
        boolean ta = (a >>> 24) == 0, tb = (b >>> 24) == 0;
        if (ta || tb) return ta == tb ? 0 : 400;
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255))
                + Math.abs((a & 255) - (b & 255));
    }

    private static BufferedImage read(String name) {
        try (java.io.InputStream in = PlayerLook.class.getResourceAsStream("/Aset/" + name + ".png")) {
            if (in != null) return ImageIO.read(in);
        } catch (java.io.IOException e) {
            e.printStackTrace();
        }
        System.err.println("[PlayerLook] Asset tidak ditemukan: " + name);
        return null;
    }

    private BufferedImage recolor(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        float[] hsb = new float[3];
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int p = src.getRGB(x, y);
                Color.RGBtoHSB((p >> 16) & 255, (p >> 8) & 255, p & 255, hsb);
                float h = hsb[0], s = hsb[1], b = hsb[2];
                int target = -1;
                float base = 1;                          // terang rata-rata warna asli, biar bayangannya tetap
                if (b > 0.18f) {                         // outline gelap dibiarin
                    if ((h > 0.85f || h < 0.035f) && s > 0.4f)     { target = shirt; base = 0.60f; }
                    else if (h > 0.52f && h < 0.72f && s > 0.25f)  { target = pants; base = 0.45f; }
                    else if (h > 0.09f && h < 0.20f)               { target = vest;  base = 0.70f; }
                }
                if (target >= 0) {
                    float[] t = Color.RGBtoHSB((target >> 16) & 255, (target >> 8) & 255, target & 255, null);
                    int rgb = Color.HSBtoRGB(t[0], t[1], Math.min(1f, t[2] * b / base));
                    p = (p & 0xFF000000) | (rgb & 0xFFFFFF);
                }
                out.setRGB(x, y, p);
            }
        }
        return out;
    }

    /** screenX/Y = pojok kiri atas tile, ukuran & posisinya sama persis kayak gambar player. */
    public void draw(Graphics2D g2, GamePanel gp, int screenX, int screenY, String state, String dir, int i) {
        int size = gp.tileSize * 2;
        Gfx.Fx.sprite(g2, frame(state, dir, i), screenX - gp.tileSize / 2, screenY - gp.tileSize / 3, size, size);
    }
}
