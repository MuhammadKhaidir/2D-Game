package bahan;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.Random;

import bahan.DesertSprites.Art;

/**
 * Gambar Istana Kerajaan dan isi halamannya, dilukis lewat kode (tanpa file aset), 16 piksel seni = 1 tile,
 * diperbesar {@link #Z}x (tile 48 px). Ukuran tiap gambar harus cocok dengan layout di {@link RoyalCastle}.
 */
public final class CastleArt {

    public static final int Z = 3;

    // ------------------------------------------------------------------ palet
    private static final int OUT = 0xFF2B2722;
    private static final int ST = 0xFFB9B2A4, ST_HI = 0xFFD9D3C6, ST_LO = 0xFF948C7E, ST_DK = 0xFF6E675C, MORTAR = 0xFF857D70;
    private static final int ROOF = 0xFF3B5BA8, ROOF_D = 0xFF27407C, ROOF_HI = 0xFF6286D0;
    private static final int GOLD = 0xFFE9BA3B, GOLD_D = 0xFFA9771B, GOLD_HI = 0xFFFFE58A;
    private static final int RED = 0xFFB5352B, RED_D = 0xFF7E211C;
    private static final int WOOD = 0xFF8A5A2B, WOOD_D = 0xFF5B3818, WOOD_HI = 0xFFB07A43;
    private static final int WIN = 0xFF1E2433, GLOW = 0xFFFFD27A, GLOW_HI = 0xFFFFF4C8;
    private static final int WATER = 0xFF3F7FC8, WATER_HI = 0xFF8CC4F0, WATER_D = 0xFF2A5C9A;
    private static final int LEAF = 0xFF3F8F3A, LEAF_D = 0xFF2A6428, IRON = 0xFF3A3D44, STEEL = 0xFFC9D0D8;

    public final BufferedImage castle = castle();
    public final BufferedImage[] colonnade = {colonnade(false), colonnade(true)};
    public final BufferedImage[] arch = {arch(0xFFE86A9A), arch(0xFFF2D04A)};
    public final BufferedImage[] stall = {stall(0), stall(1), stall(2), stall(3)};
    public final BufferedImage[] crates = {crates(0), crates(1)};
    public final BufferedImage gatehouse = gatehouse();
    public final BufferedImage tower = tower();
    public final BufferedImage[] sentry = {sentry(false), sentry(true)};
    public final BufferedImage[] fountain = {fountain(0), fountain(1), fountain(2), fountain(3)};
    public final BufferedImage[] lamp = {lamp(false), lamp(true)};
    public final BufferedImage dummy = dummy();
    public final BufferedImage target = target();
    public final BufferedImage[] rack = {rack(false), rack(true)};
    public final BufferedImage bridge = bridge();

    public BufferedImage image(int kind, int v) {
        switch (kind) {
            case RoyalCastle.K_CASTLE:    return castle;
            case RoyalCastle.K_COLONNADE: return colonnade[v & 1];
            case RoyalCastle.K_ARCH:      return arch[v & 1];
            case RoyalCastle.K_STALL:     return stall[v & 3];
            case RoyalCastle.K_CRATES:    return crates[v & 1];
            case RoyalCastle.K_GATEHOUSE: return gatehouse;
            case RoyalCastle.K_TOWER:     return tower;
            case RoyalCastle.K_SENTRY:    return sentry[v & 1];
            case RoyalCastle.K_FOUNTAIN:  return fountain[0];
            case RoyalCastle.K_LAMP:      return lamp[v & 1];
            case RoyalCastle.K_DUMMY:     return dummy;
            case RoyalCastle.K_TARGET:    return target;
            case RoyalCastle.K_RACK:      return rack[v & 1];
            case RoyalCastle.K_BRIDGE:    return bridge;
            default:                      return null;
        }
    }

    /** Frame air mancur saat ini (4 frame, berganti tiap 160 ms). */
    public BufferedImage fountainFrame() {
        return fountain[(int) ((System.nanoTime() / 160_000_000L) & 3)];
    }

    // ================================================================== bahan dasar

    /** Tembok bata batu berbingkai, diterangi dari kiri (cyl = beri gelap-terang seperti silinder). */
    private static void wall(Art a, Random rnd, int x, int y, int w, int h, boolean cyl) {
        a.rect(OUT, x - 1, y - 1, w + 2, h + 2);
        a.rect(ST, x, y, w, h);
        for (int j = 0; y + j * 5 < y + h; j++) {
            int ry = y + j * 5;
            a.rect(MORTAR, x, ry + 4, w, 1);
            int off = (j & 1) * 5;
            for (int bx = x - off; bx < x + w; bx += 10) {
                int bx0 = Math.max(x, bx), bx1 = Math.min(x + w, bx + 9);
                if (bx1 <= bx0) continue;
                float r = rnd.nextFloat();
                if (r < 0.18f) a.rect(ST_HI, bx0, ry, bx1 - bx0, Math.min(4, y + h - ry));
                else if (r < 0.34f) a.rect(ST_LO, bx0, ry, bx1 - bx0, Math.min(4, y + h - ry));
                if (bx + 9 < x + w && bx + 9 >= x) a.rect(MORTAR, bx + 9, ry, 1, Math.min(4, y + h - ry));
            }
        }
        a.rect(ST_HI, x, y, w, 1);
        a.rect(ST_DK, x, y + h - 2, w, 2);
        if (cyl) {
            a.rect(0x2EFFFFFF, x, y, Math.max(2, w / 4), h);
            a.rect(0x40000000, x + w - Math.max(2, w / 4), y, Math.max(2, w / 4), h);
        }
    }

    /** Pagar tembok bergerigi (merlon) di atas tembok. */
    private static void crenel(Art a, int x, int y, int w) {
        a.rect(OUT, x - 1, y - 1, w + 2, 5);
        a.rect(ST_HI, x, y, w, 3);
        for (int i = 0; i + 4 <= w; i += 7) {
            a.rect(OUT, x + i - 1, y - 6, 6, 6);
            a.rect(ST, x + i, y - 5, 4, 5);
            a.rect(ST_HI, x + i, y - 5, 4, 1);
        }
    }

    /** Atap kerucut menara: dari puncak (cx, peak) ke alas lebar 2*half di baseY, dengan lis emas & genteng. */
    private static void cone(Art a, int cx, int peak, int baseY, int half) {
        a.poly(OUT, cx, peak - 2, cx + half + 2, baseY + 2, cx - half - 2, baseY + 2);
        a.poly(ROOF, cx, peak, cx + half, baseY, cx - half, baseY);
        a.poly(ROOF_D, cx, peak, cx + half, baseY, cx + half / 3, baseY);
        a.poly(ROOF_HI, cx, peak, cx - half / 2, baseY, cx - half + 2, baseY);
        a.clipPoly(cx, peak, cx + half, baseY, cx - half, baseY);
        for (int yy = peak + 5; yy < baseY; yy += 4) a.rect(0x50101830, cx - half, yy, half * 2, 1);
        a.noClip();
        a.rect(OUT, cx - half - 3, baseY, half * 2 + 6, 4);
        a.rect(GOLD_D, cx - half - 2, baseY + 1, half * 2 + 4, 2);
        a.rect(GOLD, cx - half - 2, baseY + 1, half * 2 + 4, 1);
        a.rect(GOLD, cx - 1, peak - 4, 2, 4);
        a.dot(GOLD_HI, cx, peak - 5);
    }

    private static void flag(Art a, int x, int y) {
        a.rect(IRON, x, y, 1, 12);
        a.poly(RED_D, x + 1, y, x + 12, y + 3, x + 1, y + 6);
        a.poly(RED, x + 1, y, x + 10, y + 2, x + 1, y + 4);
    }

    /** Jendela lengkung (glow = menyala kuning). */
    private static void window(Art a, int x, int y, int w, int h, boolean glow) {
        a.rect(OUT, x - 1, y - 1, w + 2, h + 2);
        a.oval(OUT, x - 1, y - 1 - w / 2f, w + 2, w + 2);
        int f = glow ? GLOW : WIN;
        a.rect(f, x, y, w, h);
        a.oval(f, x, y - w / 2f, w, w);
        if (glow) { a.rect(GLOW_HI, x + 1, y, 1, h - 2); a.rect(0xFFB98A3A, x + w / 2, y - w / 2, 1, h + w / 2); }
        a.rect(ST_HI, x - 2, y + h + 1, w + 4, 1);
    }

    /** Panji kerajaan: merah dengan mahkota emas, ujung bawah runcing. */
    private static void banner(Art a, int x, int y, int w, int h) {
        a.rect(OUT, x - 1, y - 1, w + 2, h + 1);
        a.poly(OUT, x - 1, y + h, x + w / 2, y + h + 6, x + w + 1, y + h);
        a.rect(RED, x, y, w, h);
        a.poly(RED, x, y + h, x + w / 2, y + h + 4, x + w, y + h);
        a.rect(RED_D, x + w - 2, y, 2, h);
        a.rect(GOLD, x - 2, y - 2, w + 4, 2);
        int cx = x + w / 2, cy = y + h / 2;
        a.rect(GOLD, cx - 3, cy, 7, 3);
        a.rect(GOLD, cx - 3, cy - 3, 1, 3); a.rect(GOLD, cx, cy - 4, 1, 4); a.rect(GOLD, cx + 3, cy - 3, 1, 3);
        a.rect(GOLD_D, cx - 3, cy + 2, 7, 1);
    }

    private static void torch(Art a, int x, int y) {
        a.rect(IRON, x, y + 4, 2, 6);
        a.oval(0x55FFB040, x - 5, y - 7, 12, 12);
        a.oval(0xFFFF7A2B, x - 1, y - 2, 4, 6);
        a.oval(0xFFFFC04D, x, y - 1, 2, 4);
    }

    private static void shadow(Art a, int x, int y, int w, int h) { a.oval(0x40000000, x, y, w, h); }

    private static void clearOval(Art a, float x, float y, float w, float h) {
        Composite old = a.g.getComposite();
        a.g.setComposite(AlphaComposite.Clear);
        a.g.fill(new Ellipse2D.Float(x, y, w, h));
        a.g.setComposite(old);
    }

    // ================================================================== istana 420 x 288, diperbesar 4x (35 x 24 tile)

    private static BufferedImage castle() {
        Art a = new Art(420, 288);
        a.g.translate(2, 0);
        Random rnd = new Random(4242L);
        shadow(a, 0, 266, 416, 22);

        // menara puncak di tengah belakang
        wall(a, rnd, 186, 44, 44, 130, true);
        window(a, 203, 70, 10, 14, true);
        window(a, 203, 100, 10, 14, false);
        cone(a, 208, 8, 46, 30);
        flag(a, 208, 0);

        // bangunan inti (keep) + atap limas
        wall(a, rnd, 128, 104, 160, 156, false);
        a.poly(OUT, 138, 76, 278, 76, 294, 107, 122, 107);
        a.poly(ROOF, 140, 78, 276, 78, 291, 105, 125, 105);
        a.poly(ROOF_D, 240, 78, 276, 78, 291, 105, 250, 105);
        for (int yy = 82; yy < 105; yy += 4) a.rect(0x50101830, 128, yy, 160, 1);
        a.rect(GOLD, 140, 77, 136, 2);
        for (int i = 0; i < 3; i++) {                                  // jendela loteng
            int dx = 160 + i * 40;
            a.poly(OUT, dx - 7, 98, dx, 84, dx + 7, 98);
            a.poly(ROOF_HI, dx - 5, 97, dx, 87, dx + 5, 97);
            a.rect(GLOW, dx - 2, 92, 4, 5);
        }
        crenel(a, 128, 108, 160);
        a.oval(OUT, 194, 118, 28, 28);                                 // jendela mawar
        a.oval(GOLD_D, 196, 120, 24, 24);
        a.oval(0xFF3060B8, 199, 123, 18, 18);
        a.rect(0xFFD24848, 207, 123, 2, 18); a.rect(0xFFD24848, 199, 131, 18, 2);
        a.oval(GLOW, 205, 129, 6, 6);
        for (int wx : new int[] {150, 172, 236, 258}) { window(a, wx, 128, 9, 15, true); window(a, wx, 196, 9, 15, (wx & 2) == 0); }
        banner(a, 142, 152, 14, 34);
        banner(a, 260, 152, 14, 34);

        // gerbang istana
        a.oval(OUT, 180, 166, 56, 56);
        a.oval(ST_HI, 182, 168, 52, 52);
        a.rect(OUT, 180, 194, 56, 66);
        a.rect(ST_HI, 182, 194, 52, 66);
        a.oval(WOOD_D, 188, 174, 40, 40);
        a.rect(WOOD_D, 188, 194, 40, 64);
        for (int px = 192; px < 226; px += 6) a.rect(WOOD, px, 180, 4, 78);
        a.rect(OUT, 207, 176, 2, 82);
        for (int sy = 196; sy < 256; sy += 14) for (int px = 194; px < 226; px += 8) a.dot(GOLD_HI, px, sy);
        a.rect(GOLD, 200, 222, 4, 3); a.rect(GOLD, 212, 222, 4, 3);
        // lambang di atas gerbang
        a.poly(OUT, 196, 150, 220, 150, 220, 162, 208, 170, 196, 162);
        a.poly(ROOF, 198, 152, 218, 152, 218, 161, 208, 168, 198, 161);
        a.rect(GOLD, 205, 154, 6, 8); a.rect(GOLD, 202, 157, 12, 2);
        torch(a, 172, 204);
        torch(a, 242, 204);

        // sayap kiri & kanan
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? 30 : 288;
            wall(a, rnd, x, 150, 98, 110, false);
            crenel(a, x, 150, 98);
            for (int i = 0; i < 4; i++) {
                window(a, x + 12 + i * 22, 174, 8, 14, ((i + side) & 1) == 0);
                window(a, x + 12 + i * 22, 214, 8, 14, ((i + side) & 1) == 1);
            }
        }

        // menara dalam (mengapit keep) dan menara sudut
        int[][] towers = { {92, 66, 44, 194, 30, 20}, {280, 66, 44, 194, 30, 20}, {4, 118, 44, 146, 29, 70}, {368, 118, 44, 146, 29, 70} };
        for (int[] t : towers) {
            wall(a, rnd, t[0], t[1], t[2], t[3], true);
            crenel(a, t[0] - 2, t[1], t[2] + 4);
            int cx = t[0] + t[2] / 2;
            for (int wy = t[1] + 26; wy < t[1] + t[3] - 30; wy += 34) window(a, cx - 4, wy, 8, 14, ((wy / 34) & 1) == 0);
            cone(a, cx, t[5], t[1] - 6, t[4]);
            if (t[5] >= 13) flag(a, cx, t[5] - 13);
        }
        banner(a, 19, 170, 14, 30);
        banner(a, 383, 170, 14, 30);

        // fondasi + tangga
        a.rect(OUT, 1, 255, 414, 12);
        a.rect(ST_LO, 2, 257, 412, 9);
        a.rect(ST_HI, 2, 257, 412, 2);
        for (int i = 0; i < 4; i++) {
            int x0 = 172 - i * 6, x1 = 244 + i * 6, y = 258 + i * 7;
            a.rect(OUT, x0 - 1, y - 1, x1 - x0 + 2, 9);
            a.rect(ST_HI, x0, y, x1 - x0, 4);
            a.rect(ST_LO, x0, y + 4, x1 - x0, 3);
        }
        a.rect(RED_D, 194, 258, 28, 28);                               // karpet merah
        a.rect(RED, 196, 258, 24, 28);
        a.rect(GOLD, 196, 258, 1, 28); a.rect(GOLD, 219, 258, 1, 28);
        return a.done(4);
    }

    // ================================================================== galeri berpilar 96 x 64 (6 x 4 tile)

    private static void pillar(Art a, int x, int y0, int y1) {
        a.rect(OUT, x - 1, y0, 12, y1 - y0);
        a.rect(ST, x, y0, 10, y1 - y0);
        a.rect(ST_HI, x + 1, y0, 2, y1 - y0);
        a.rect(ST_LO, x + 7, y0, 3, y1 - y0);
        a.rect(OUT, x - 3, y0 - 3, 16, 5);  a.rect(ST_HI, x - 2, y0 - 2, 14, 3);    // kepala pilar
        a.rect(OUT, x - 3, y1 - 2, 16, 6);  a.rect(ST, x - 2, y1 - 1, 14, 4);       // alas pilar
        a.rect(ST_HI, x - 2, y1 - 1, 14, 1);
    }

    private static BufferedImage colonnade(boolean endCap) {
        Art a = new Art(96, 64);
        a.rect(0x46000000, 0, 22, 96, 8);                              // teduh di bawah atap
        a.rect(OUT, 0, 0, 96, 18);
        a.rect(ROOF, 0, 1, 96, 13);
        a.rect(ROOF_HI, 0, 1, 96, 2);
        for (int x = 2; x < 96; x += 4) a.rect(ROOF_D, x, 4, 1, 10);
        a.rect(ROOF_D, 0, 13, 96, 1);
        a.rect(ST_HI, 0, 14, 96, 5);
        a.rect(GOLD, 0, 18, 96, 1);
        a.rect(OUT, 0, 19, 96, 1);
        for (int x : endCap ? new int[] {3, 51, 83} : new int[] {3, 51}) pillar(a, x, 22, 59);
        for (int lx : new int[] {29, 77}) {                            // lentera gantung
            if (endCap && lx == 77) continue;
            a.rect(IRON, lx, 20, 1, 5);
            a.rect(OUT, lx - 3, 25, 7, 7);
            a.rect(GLOW, lx - 2, 26, 5, 5);
            a.oval(0x30FFD27A, lx - 7, 21, 15, 15);
        }
        return a.done(Z);
    }

    // ================================================================== lorong lengkung 64 x 64 (4 x 4 tile)

    private static BufferedImage arch(int flower) {
        Art a = new Art(64, 64);
        Random rnd = new Random(flower);
        a.curve(OUT, 9f, 6, 24, 32, -10, 58, 24);
        a.curve(WOOD, 6f, 6, 24, 32, -10, 58, 24);
        a.curve(WOOD_HI, 2f, 7, 22, 32, -11, 57, 22);
        for (int x : new int[] {2, 54}) {
            a.rect(OUT, x - 1, 20, 10, 42);
            a.rect(WOOD, x, 20, 8, 41);
            a.rect(WOOD_HI, x + 1, 20, 2, 41);
            a.rect(WOOD_D, x + 6, 20, 2, 41);
            a.rect(ST_DK, x - 1, 56, 10, 6);
        }
        for (int i = 0; i < 46; i++) {                                 // tanaman rambat + bunga
            float t = rnd.nextFloat();
            int px, py;
            if (i < 26) { px = Math.round((1 - t) * (1 - t) * 6 + 2 * (1 - t) * t * 32 + t * t * 58); py = Math.round((1 - t) * (1 - t) * 24 + 2 * (1 - t) * t * -10 + t * t * 24); }
            else { px = (i & 1) == 0 ? 2 + rnd.nextInt(8) : 54 + rnd.nextInt(8); py = 20 + rnd.nextInt(30); }
            px += rnd.nextInt(5) - 2; py += rnd.nextInt(5) - 2;
            a.rect(LEAF_D, px - 1, py, 3, 2);
            a.rect(LEAF, px - 1, py - 1, 2, 2);
            if (rnd.nextFloat() < 0.35f) a.rect(flower, px, py, 2, 2);
        }
        return a.done(Z);
    }

    // ================================================================== kios pasar 64 x 64 (4 x 4 tile)

    private static BufferedImage stall(int v) {
        Art a = new Art(64, 64);
        int[] cloth = {0xFFC0392B, 0xFF2E6DB4, 0xFF2E8B57, 0xFFD4A017};
        int c = cloth[v], cd = (c & 0xFEFEFE) >> 1 | 0xFF000000;
        shadow(a, 0, 52, 64, 12);
        a.rect(cd, 7, 20, 50, 22);                                     // kain belakang
        for (int x : new int[] {4, 56}) { a.rect(OUT, x - 1, 16, 6, 42); a.rect(WOOD, x, 16, 4, 41); a.rect(WOOD_HI, x, 16, 1, 41); }
        a.rect(OUT, 1, 37, 62, 21);                                    // meja
        a.rect(WOOD, 2, 42, 60, 15);
        for (int x = 2; x < 62; x += 10) a.rect(WOOD_D, x, 42, 1, 15);
        a.rect(WOOD_HI, 2, 38, 60, 4);
        a.rect(WOOD_D, 2, 55, 60, 2);
        Random rnd = new Random(31 + v);
        switch (v) {
            case 0:   // buah-buahan di keranjang
                for (int b = 0; b < 3; b++) {
                    int bx = 8 + b * 18;
                    a.oval(OUT, bx - 1, 30, 16, 10); a.oval(0xFFC8954E, bx, 31, 14, 8);
                    int[] fruit = {0xFFE03C31, 0xFFF39C12, 0xFF7DBE3C};
                    for (int k = 0; k < 6; k++) { a.oval(OUT, bx + 1 + k * 2, 27 + (k & 1) * 2, 5, 5); a.oval(fruit[b], bx + 2 + k * 2, 28 + (k & 1) * 2, 3, 3); }
                }
                break;
            case 1:   // gerabah
                for (int b = 0; b < 4; b++) {
                    int bx = 7 + b * 13, hh = 9 + rnd.nextInt(4);
                    a.oval(OUT, bx - 1, 38 - hh, 11, hh + 2); a.oval(0xFFB5652F, bx, 39 - hh, 9, hh); a.rect(0xFFE0A070, bx + 2, 40 - hh, 2, hh - 3);
                }
                break;
            case 2:   // gulungan kain
                int[] rolls = {0xFF8E44AD, 0xFFE74C3C, 0xFF16A085, 0xFFF1C40F, 0xFF3498DB};
                for (int b = 0; b < 5; b++) { a.rect(OUT, 6 + b * 11, 29, 10, 10); a.rect(rolls[b], 7 + b * 11, 30, 8, 8); a.rect(0x40FFFFFF, 7 + b * 11, 30, 8, 2); }
                break;
            default:  // senjata & perisai
                for (int b = 0; b < 3; b++) { a.line(STEEL, 2f, 10 + b * 7, 38, 14 + b * 7, 22); a.rect(GOLD, 9 + b * 7, 36, 4, 2); }
                a.oval(OUT, 36, 24, 18, 16); a.oval(0xFF2E6DB4, 37, 25, 16, 14); a.oval(GOLD, 42, 29, 6, 6);
        }
        // tenda bergaris dengan pinggiran bergelombang
        a.poly(OUT, 0, 25, 4, 4, 60, 4, 64, 25);
        for (int i = 0; i < 8; i++) {
            int x0 = i * 8, x1 = x0 + 8;
            int col = (i & 1) == 0 ? c : 0xFFF4EFE6;
            a.poly(col, Math.max(1, x0), 23, Math.max(5, x0 + 4 - i / 2), 6, Math.min(59, x1 + 3 - i / 2), 6, Math.min(63, x1), 23);
            a.oval(OUT, x0, 20, 8, 7);
            a.oval(col, x0 + 1, 20, 6, 5);
        }
        a.rect(WOOD_D, 3, 4, 58, 2);
        return a.done(Z);
    }

    // ================================================================== peti & tong 32 x 32

    private static void barrel(Art a, int x, int y, int w, int h) {
        a.oval(OUT, x - 1, y - 1, w + 2, h + 2);
        a.rect(OUT, x - 1, y + 3, w + 2, h - 6);
        a.oval(WOOD, x, y, w, h);
        a.rect(WOOD_HI, x + 2, y + 3, 2, h - 6);
        a.rect(IRON, x, y + 4, w, 2); a.rect(IRON, x, y + h - 6, w, 2);
        a.oval(WOOD_D, x + 1, y, w - 2, 5);
    }

    private static void crate(Art a, int x, int y, int s) {
        a.rect(OUT, x - 1, y - 1, s + 2, s + 2);
        a.rect(WOOD, x, y, s, s);
        a.rect(WOOD_HI, x, y, s, 2);
        a.line(WOOD_D, 2f, x + 1, y + 1, x + s - 2, y + s - 2);
        a.rect(WOOD_D, x, y + s / 2, s, 1);
    }

    private static BufferedImage crates(int v) {
        Art a = new Art(32, 32);
        shadow(a, 0, 24, 32, 8);
        if (v == 0) { crate(a, 2, 14, 16); crate(a, 6, 2, 12); barrel(a, 19, 13, 11, 17); }
        else {
            barrel(a, 2, 12, 11, 18); barrel(a, 14, 14, 11, 16);
            a.oval(OUT, 20, 4, 11, 12); a.oval(0xFFD8C08A, 21, 5, 9, 10); a.rect(0xFF8A7448, 24, 5, 3, 2);   // karung
        }
        return a.done(Z);
    }

    // ================================================================== gerbang + menara jaga 336 x 144 (21 x 9 tile)

    private static BufferedImage gatehouse() {
        Art a = new Art(336, 144);
        Random rnd = new Random(1717L);
        shadow(a, 0, 128, 112, 16);
        shadow(a, 224, 128, 112, 16);
        // jembatan tembok di atas jalan, dengan lubang lengkung
        wall(a, rnd, 100, 34, 136, 40, false);
        crenel(a, 100, 34, 136);
        clearOval(a, 112, 50, 112, 48);
        a.g.setClip(new java.awt.Rectangle(100, 0, 136, 74));
        a.g.setStroke(new java.awt.BasicStroke(4f));
        a.g.setColor(new java.awt.Color(ST_HI, true));
        a.g.draw(new Ellipse2D.Float(112, 50, 112, 48));
        a.g.setStroke(new java.awt.BasicStroke(1f));
        a.g.setColor(new java.awt.Color(OUT, true));
        a.g.draw(new Ellipse2D.Float(110, 48, 116, 52));
        a.noClip();
        for (int x = 136; x <= 200; x += 8) a.rect(IRON, x, 52, 2, x == 168 ? 6 : 8 - Math.abs(x - 168) / 10);   // gigi jeruji
        a.poly(OUT, 157, 36, 179, 36, 179, 48, 168, 55, 157, 48);   // lambang
        a.poly(ROOF, 159, 38, 177, 38, 177, 47, 168, 53, 159, 47);
        a.rect(GOLD, 165, 40, 6, 8); a.rect(GOLD, 162, 43, 12, 2);
        // dua menara bastion
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? 6 : 230;
            wall(a, rnd, x, 46, 100, 94, true);
            crenel(a, x - 2, 46, 104);
            wall(a, rnd, x + 26, 14, 48, 32, true);
            crenel(a, x + 24, 14, 52);
            flag(a, x + 50, 0);
            banner(a, x + 42, 64, 16, 34);
            window(a, x + 16, 70, 6, 12, false);
            window(a, x + 78, 70, 6, 12, false);
            window(a, x + 47, 26, 6, 10, true);
            a.rect(OUT, x + 40, 112, 20, 28);                          // pintu menara
            a.oval(OUT, x + 40, 104, 20, 18);
            a.rect(WOOD_D, x + 42, 114, 16, 26);
            a.oval(WOOD_D, x + 42, 106, 16, 16);
            a.rect(WOOD, x + 44, 112, 5, 28); a.rect(WOOD, x + 51, 112, 5, 28);
            torch(a, side == 0 ? x + 94 : x + 4, 92);
        }
        return a.done(Z);
    }

    // ================================================================== menara jaga sudut 64 x 112 (4 x 7 tile)

    private static BufferedImage tower() {
        Art a = new Art(64, 112);
        Random rnd = new Random(919L);
        shadow(a, 2, 98, 60, 14);
        wall(a, rnd, 8, 42, 48, 66, true);
        crenel(a, 6, 42, 52);
        cone(a, 32, 6, 36, 30);
        a.rect(OUT, 29, 54, 6, 14); a.rect(WIN, 30, 55, 4, 12);
        a.rect(OUT, 29, 74, 6, 12); a.rect(WIN, 30, 75, 4, 10);
        a.rect(OUT, 23, 90, 18, 18); a.oval(OUT, 23, 84, 18, 14);
        a.rect(WOOD_D, 25, 92, 14, 16); a.oval(WOOD_D, 25, 86, 14, 12);
        a.rect(WOOD, 27, 90, 4, 18); a.rect(WOOD, 33, 90, 4, 18);
        return a.done(Z);
    }

    // ================================================================== pos penjaga 48 x 64 (3 x 4 tile)

    private static BufferedImage sentry(boolean wooden) {
        Art a = new Art(48, 64);
        Random rnd = new Random(55L);
        shadow(a, 0, 52, 48, 12);
        if (wooden) {
            a.rect(OUT, 5, 23, 38, 38);
            a.rect(WOOD, 6, 24, 36, 36);
            for (int x = 6; x < 42; x += 6) a.rect(WOOD_D, x, 24, 1, 36);
            a.rect(WOOD_HI, 6, 24, 36, 2);
        } else wall(a, rnd, 6, 24, 36, 36, false);
        a.rect(OUT, 14, 30, 20, 14);
        a.rect(WIN, 15, 31, 18, 12);
        a.rect(0xFF4A3A2A, 15, 39, 18, 4);
        a.rect(OUT, 6, 44, 36, 2);
        a.rect(wooden ? WOOD_HI : ST_HI, 6, 43, 36, 1);
        int r = wooden ? RED : ROOF, rd = wooden ? RED_D : ROOF_D;
        a.poly(OUT, 0, 27, 24, 2, 48, 27);
        a.poly(r, 3, 25, 24, 5, 45, 25);
        a.poly(rd, 24, 5, 45, 25, 24, 25);
        a.rect(GOLD, 0, 25, 48, 2);
        a.rect(GOLD, 23, 0, 2, 4);
        a.oval(OUT, 17, 46, 14, 14); a.oval(ROOF, 18, 47, 12, 12); a.rect(GOLD, 23, 49, 2, 8); a.rect(GOLD, 20, 52, 8, 2);   // perisai
        a.line(WOOD_D, 1.5f, 45, 62, 45, 14);                          // tombak
        a.poly(OUT, 43, 15, 45, 6, 47, 15);
        a.poly(STEEL, 44, 14, 45, 8, 46, 14);
        return a.done(Z);
    }

    // ================================================================== air mancur 80 x 80 (5 x 5 tile), 4 frame

    private static BufferedImage fountain(int f) {
        Art a = new Art(80, 80);
        shadow(a, 2, 62, 76, 16);
        a.oval(OUT, 3, 37, 74, 42);                                    // dinding kolam
        a.oval(ST_LO, 4, 38, 72, 40);
        a.oval(OUT, 3, 31, 74, 40);                                    // bibir kolam
        a.oval(ST_HI, 4, 32, 72, 38);
        a.oval(ST, 7, 35, 66, 32);
        a.oval(WATER_D, 9, 37, 62, 28);                                // air
        a.oval(WATER, 11, 39, 58, 24);
        for (int i = 0; i < 3; i++) {                                  // riak menyebar
            float k = ((f + i * 1.33f) % 4) / 4f;
            float rw = 12 + k * 40, rh = 5 + k * 16;
            a.g.setColor(new java.awt.Color(WATER_HI & 0x00FFFFFF | ((int) (200 * (1 - k)) << 24), true));
            a.g.draw(new Ellipse2D.Float(40 - rw / 2, 51 - rh / 2, rw, rh));
        }
        a.rect(OUT, 34, 22, 12, 32);                                   // tiang tengah
        a.rect(ST, 35, 22, 10, 31);
        a.rect(ST_HI, 36, 22, 2, 31);
        a.rect(ST_LO, 42, 22, 3, 31);
        a.oval(OUT, 22, 19, 36, 13);                                   // mangkuk tengah
        a.oval(ST_HI, 23, 20, 34, 11);
        a.oval(WATER, 26, 21, 28, 6);
        a.rect(OUT, 37, 9, 6, 11); a.rect(ST, 38, 9, 4, 11);
        a.oval(OUT, 31, 6, 18, 7); a.oval(ST_HI, 32, 7, 16, 5); a.oval(WATER, 34, 7, 12, 3);
        // pancuran atas dan aliran jatuh (titik air bergeser tiap frame)
        a.rect(WATER_HI, 39, 1, 2, 6);
        a.dot(0xFFFFFFFF, 40, (f * 2) % 6 + 1);
        for (int side = -1; side <= 1; side += 2) {
            for (int k = 0; k < 6; k++) {
                float t = ((k + f * 0.5f) % 6) / 6f;
                int sx = Math.round(40 + side * (14 + t * 10)), sy = Math.round(26 + t * t * 26);
                a.rect(WATER_HI, sx, sy, 2, 2);
                float t2 = ((k + f * 0.5f) % 6) / 6f;
                a.dot(0xFFDDF0FF, Math.round(40 + side * (8 + t2 * 6)), Math.round(10 + t2 * t2 * 12));
            }
            a.rect(0xCCFFFFFF, 40 + side * 25 - 1, 51 - (f & 1), 3, 2);
        }
        for (int s = 0; s < 4; s++) a.dot(0xFFFFFFFF, 18 + ((s * 13 + f * 7) % 44), 44 + ((s * 5 + f * 3) % 14));
        return a.done(Z);
    }

    // ================================================================== lampu / panji 16 x 48 (1 x 3 tile)

    private static BufferedImage lamp(boolean banner) {
        Art a = new Art(16, 48);
        shadow(a, 2, 42, 12, 6);
        a.rect(OUT, 4, 41, 8, 6); a.rect(ST, 5, 42, 6, 4);
        if (!banner) {
            a.oval(0x38FFD27A, -2, -2, 20, 22);
            a.rect(OUT, 6, 12, 4, 31); a.rect(IRON, 7, 12, 2, 30);
            a.rect(OUT, 3, 3, 10, 11); a.rect(GLOW, 4, 4, 8, 9); a.rect(GLOW_HI, 6, 5, 4, 6);
            a.rect(IRON, 7, 4, 2, 9);
            a.poly(OUT, 2, 4, 8, -1, 14, 4); a.rect(IRON, 3, 2, 10, 2);
        } else {
            a.rect(OUT, 6, 2, 4, 41); a.rect(WOOD_D, 7, 3, 2, 40);
            a.rect(GOLD, 6, 0, 4, 3);
            a.rect(IRON, 2, 6, 12, 1);
            banner(a, 3, 8, 10, 20);
        }
        return a.done(Z);
    }

    // ================================================================== orang-orangan latihan 32 x 48

    private static BufferedImage dummy() {
        Art a = new Art(32, 48);
        shadow(a, 6, 41, 20, 7);
        a.rect(OUT, 8, 43, 16, 4); a.rect(WOOD_D, 9, 44, 14, 2);
        a.rect(OUT, 14, 10, 4, 36); a.rect(WOOD, 15, 10, 2, 35);
        a.rect(OUT, 3, 17, 26, 5); a.rect(WOOD, 4, 18, 24, 3);
        a.oval(OUT, 8, 13, 16, 23); a.oval(0xFFD8B46A, 9, 14, 14, 21); a.oval(0xFFE8CC8A, 10, 15, 5, 12);
        a.rect(0xFF8A6A3A, 9, 20, 14, 2); a.rect(0xFF8A6A3A, 9, 28, 14, 2);
        a.oval(OUT, 10, 2, 12, 13); a.oval(0xFFD8B46A, 11, 3, 10, 11);
        a.line(RED, 1.5f, 13, 6, 18, 11); a.line(RED, 1.5f, 18, 6, 13, 11);
        a.rect(0xFFB5352B, 9, 24, 14, 3);                              // sabuk merah
        return a.done(Z);
    }

    // ================================================================== papan panahan 32 x 48

    private static BufferedImage target() {
        Art a = new Art(32, 48);
        shadow(a, 4, 41, 24, 7);
        a.line(OUT, 3f, 16, 20, 6, 46); a.line(WOOD, 1.5f, 16, 20, 6, 46);
        a.line(OUT, 3f, 16, 20, 26, 46); a.line(WOOD, 1.5f, 16, 20, 26, 46);
        int[] ring = {OUT, 0xFFF4EFE6, RED, 0xFFF4EFE6, RED, GOLD};
        for (int i = 0; i < ring.length; i++) a.oval(ring[i], 3 + i * 2.2f, 4 + i * 2.2f, 26 - i * 4.4f, 28 - i * 4.4f);
        a.line(WOOD_D, 1f, 20, 14, 27, 9); a.rect(0xFFF4EFE6, 26, 8, 3, 2);   // anak panah
        return a.done(Z);
    }

    // ================================================================== rak senjata 48 x 32

    private static BufferedImage rack(boolean shields) {
        Art a = new Art(48, 32);
        shadow(a, 0, 26, 48, 6);
        for (int x : new int[] {3, 42}) { a.rect(OUT, x - 1, 3, 5, 28); a.rect(WOOD, x, 4, 3, 26); }
        a.rect(OUT, 2, 7, 44, 4); a.rect(WOOD_HI, 3, 8, 42, 2);
        a.rect(OUT, 2, 22, 44, 4); a.rect(WOOD, 3, 23, 42, 2);
        if (!shields) {
            for (int i = 0; i < 5; i++) {
                int x = 9 + i * 7;
                if ((i & 1) == 0) { a.rect(OUT, x - 1, 1, 4, 25); a.rect(STEEL, x, 2, 2, 20); a.rect(GOLD, x - 2, 20, 6, 2); a.rect(WOOD_D, x, 22, 2, 4); }
                else { a.rect(WOOD_D, x, 0, 2, 28); a.poly(STEEL, x - 1, 3, x + 1, -2, x + 3, 3); }
            }
        } else {
            int[] cols = {0xFF2E6DB4, RED, 0xFF2E6DB4};
            for (int i = 0; i < 3; i++) {
                int x = 6 + i * 13;
                a.oval(OUT, x - 1, 5, 14, 16); a.oval(cols[i], x, 6, 12, 14); a.oval(GOLD, x + 4, 11, 4, 4);
                a.rect(0x40FFFFFF, x + 2, 8, 3, 3);
            }
        }
        return a.done(Z);
    }

    // ================================================================== jembatan batu 176 x (16 * BRIDGE_ROWS), datar

    private static BufferedImage bridge() {
        final int H = RoyalCastle.BRIDGE_ROWS * 16;
        Art a = new Art(176, H);
        a.rect(0x50000000, 8, 0, 10, H);                             // bayangan sisi jembatan di air
        a.rect(0x50000000, 158, 0, 10, H);
        a.rect(ST_DK, 14, 0, 4, H);
        a.rect(ST_DK, 158, 0, 4, H);
        // lantai jembatan: batu persegi besar
        a.rect(0xFF8F8676, 32, 0, 112, H);
        for (int y = 0; y < H; y += 8) {
            int off = ((y / 8) & 1) * 8;
            for (int x = 32 - off; x < 144; x += 16) {
                int x0 = Math.max(32, x), x1 = Math.min(144, x + 15);
                int h = WorldGen.h2(x, y, 5) >>> 29;
                a.rect(h < 3 ? 0xFFB8AF9E : h < 6 ? 0xFFAAA190 : 0xFFC4BCAC, x0, y, x1 - x0, 7);
                a.rect(0x30FFFFFF, x0, y, x1 - x0, 1);
            }
        }
        a.rect(0x30000000, 32, 0, 4, H);
        a.rect(0x30000000, 140, 0, 4, H);
        // pagar (tembok rendah) di kiri-kanan, tiang tiap 48 piksel
        for (int x : new int[] {18, 144}) {
            a.rect(OUT, x - 1, 0, 16, H);
            a.rect(ST, x, 0, 14, H);
            a.rect(ST_HI, x, 0, 4, H);
            a.rect(ST_LO, x + 11, 0, 3, H);
            for (int y = 15; y < H; y += 16) a.rect(MORTAR, x, y, 14, 1);
            for (int y = 0; y < H; y += 48) {
                int py = Math.min(y, H - 18);
                a.rect(OUT, x - 3, py, 20, 18);
                a.rect(ST_HI, x - 2, py + 1, 18, 16);
                a.rect(ST, x + 1, py + 4, 12, 10);
                if (y == 0 || y + 48 >= H) { a.oval(0x55FFD27A, x - 4, py - 2, 22, 22); a.rect(OUT, x + 3, py + 3, 8, 8); a.rect(GLOW, x + 4, py + 4, 6, 6); }
            }
        }
        return a.done(Z);
    }
}
