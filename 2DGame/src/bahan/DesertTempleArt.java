package bahan;

import java.awt.image.BufferedImage;
import java.util.Random;

import bahan.DesertSprites.Art;

/**
 * Gambar kuil gurun, dilukis lewat kode (tanpa file aset), gayanya sama dengan {@link DesertSprites}.
 *
 *  - {@link #exterior()}: tampak depan kuil bergaya Mesir: dua pylon bata pasir di kiri-kanan, piramida bertingkat
 *    dengan puncak emas di tengah, gerbang berpintu lengkung, obor, spanduk, dan tangga. 240 x 192 piksel seni,
 *    diperbesar 3x jadi 720 x 576 px = 15 x 12 tile (tile 48 px).
 *  - {@link #interior()}: ruang dalam kuil dilihat dari atas: lantai bata pasir, karpet merah, altar dengan peti emas,
 *    pilar, relung patung, dan obor. 288 x 208 piksel seni, diperbesar 3x jadi 864 x 624 px = 18 x 13 tile.
 *
 * Koordinat tembok / pilar / pintu untuk collision ada di {@code World.DesertTemple}, dan harus cocok dengan angka di sini.
 */
public final class DesertTempleArt {

    private DesertTempleArt() {}

    public static final int Z = 3;

    // ------------------------------------------------------------------ palet
    private static final int OUT = 0xFF4A3519;
    private static final int S_BASE = 0xFFD8B676, S_HI = 0xFFEFD49E, S_LO = 0xFFB68E55, S_DK = 0xFF8E6B3A, S_LINE = 0xFFA27B45;
    private static final int GOLD = 0xFFE9BA3B, GOLD_D = 0xFFA9771B, GOLD_HI = 0xFFFFE27A;
    private static final int TEAL = 0xFF2FA5A0, TEAL_D = 0xFF1B6F6D;
    private static final int RED = 0xFFB5352B, RED_D = 0xFF7E211C;
    private static final int DARK = 0xFF1B130C, DARK2 = 0xFF3A2A1A;
    private static final int FLAME1 = 0xFFFF7A2B, FLAME2 = 0xFFFFC04D, FLAME3 = 0xFFFFF0A0;
    private static final int GLYPH = 0xFF7A5A2E;

    // ================================================================== eksterior

    public static BufferedImage exterior() {
        Art a = new Art(240, 192);
        Random rnd = new Random(7714L);

        // bayangan tanah + pasir yang menumpuk di kaki bangunan
        a.oval(0x44000000, 0, 176, 240, 16);

        // --- piramida bertingkat di belakang (tampak di antara dua pylon)
        int[][] tiers = { {70, 84, 100, 26}, {82, 62, 76, 24}, {94, 42, 52, 22}, {104, 26, 32, 17} };
        for (int[] t : tiers) {
            int[] poly = { t[0], t[1], t[0] + t[2], t[1], t[0] + t[2], t[1] + t[3], t[0], t[1] + t[3] };
            block(a, rnd, poly, t[0], t[1], t[0] + t[2], t[1] + t[3], 5);
            a.rect(GOLD_D, t[0], t[1], t[2], 1);             // lis emas di tiap tingkat
            a.rect(S_HI, t[0], t[1] + 1, t[2], 1);
        }
        a.poly(OUT, 120, 5, 109, 27, 131, 27);               // puncak emas
        a.poly(GOLD, 120, 8, 112, 26, 128, 26);
        a.poly(GOLD_HI, 120, 8, 116, 26, 120, 26);

        // --- platform dasar
        int[] plat = { 2, 188, 8, 172, 232, 172, 238, 188 };
        block(a, rnd, plat, 2, 172, 238, 188, 4);
        a.strokePoly(OUT, 1.4f, plat);
        a.rect(S_HI, 9, 173, 222, 1);

        // --- gerbang tengah
        int[] gate = { 84, 106, 156, 106, 156, 174, 84, 174 };
        block(a, rnd, gate, 84, 106, 156, 174, 5);
        a.strokePoly(OUT, 1.3f, gate);
        a.rect(GOLD_D, 84, 106, 72, 2);
        a.rect(GOLD, 84, 104, 72, 3);
        a.rect(OUT, 84, 103, 72, 1);

        // --- dua pylon yang meruncing ke atas
        pylon(a, rnd, 8, 88, 20, 76);
        pylon(a, rnd, 152, 232, 164, 220);

        // --- pintu lengkung
        a.oval(GOLD_D, 99, 117, 42, 28);                     // bingkai
        a.rect(GOLD_D, 99, 131, 42, 43);
        a.oval(DARK, 102, 120, 36, 24);
        a.rect(DARK, 102, 132, 36, 42);
        a.rect(DARK2, 106, 150, 28, 24);                     // ruang di dalam sedikit lebih terang
        a.rect(DARK, 110, 154, 20, 20);
        a.rect(GOLD, 99, 131, 2, 43);
        a.rect(GOLD, 139, 131, 2, 43);
        for (int i = 0; i < 4; i++) {                        // tangga naik ke pintu
            int x0 = 98 - 3 * i, x1 = 142 + 3 * i, y = 172 + 4 * i;
            a.rect(OUT, x0 - 1, y, x1 - x0 + 2, 5);
            a.rect(i % 2 == 0 ? S_HI : S_BASE, x0, y, x1 - x0, 3);
            a.rect(S_LO, x0, y + 3, x1 - x0, 1);
        }

        // --- cakram matahari bersayap di atas pintu
        a.curve(TEAL_D, 3.2f, 118, 110, 100, 104, 90, 112);
        a.curve(TEAL_D, 3.2f, 122, 110, 140, 104, 150, 112);
        a.curve(TEAL, 1.8f, 118, 110, 100, 104, 90, 112);
        a.curve(TEAL, 1.8f, 122, 110, 140, 104, 150, 112);
        a.curve(GOLD, 1f, 118, 111, 102, 107, 94, 113);
        a.curve(GOLD, 1f, 122, 111, 138, 107, 146, 113);
        a.oval(OUT, 111, 103, 18, 18);
        a.oval(GOLD, 112, 104, 16, 16);
        a.oval(GOLD_HI, 114, 106, 8, 7);
        a.oval(RED, 117, 109, 6, 6);

        // --- spanduk merah di pylon
        banner(a, 42);
        banner(a, 186);

        // --- obor di kiri-kanan pintu
        torch(a, 93, 140);
        torch(a, 147, 140);

        // --- pasir yang tertiup ke kaki bangunan
        a.oval(0x66F2DC9A, 0, 178, 46, 12);
        a.oval(0x66F2DC9A, 196, 180, 44, 11);
        a.oval(0x44C79C55, 6, 183, 34, 6);
        a.oval(0x44C79C55, 200, 184, 32, 6);
        return a.done(Z);
    }

    /** Pylon (menara gerbang) meruncing: kaki x0..x1 di y=172, atap xa..xb di y=62. */
    private static void pylon(Art a, Random rnd, int x0, int x1, int xa, int xb) {
        int[] poly = { x0, 172, xa, 62, xb, 62, x1, 172 };
        block(a, rnd, poly, x0, 62, x1, 172, 6);
        // sisi terang di kiri, gelap di kanan
        a.clipPoly(poly);
        a.rect(0x2AFFFFFF, x0, 62, (x1 - x0) / 5, 110);
        a.rect(0x3A000000, x1 - (x1 - x0) / 4, 62, (x1 - x0) / 4 + 1, 110);
        a.noClip();
        a.strokePoly(OUT, 1.4f, poly);
        // pita hieroglif
        int cx = (x0 + x1) / 2;
        a.clipPoly(poly);
        a.rect(S_LO, x0, 90, x1 - x0, 14);
        a.rect(S_DK, x0, 90, x1 - x0, 1);
        a.rect(S_DK, x0, 103, x1 - x0, 1);
        for (int i = 0; i < 6; i++) glyph(a, cx - 25 + i * 9, 93, (i + (x0 > 100 ? 3 : 0)) % 4);
        a.noClip();
        // lis atap: teal dan emas
        a.rect(OUT, xa - 3, 55, xb - xa + 6, 9);
        a.rect(GOLD, xa - 2, 56, xb - xa + 4, 2);
        a.rect(TEAL, xa - 2, 58, xb - xa + 4, 4);
        a.rect(TEAL_D, xa - 2, 61, xb - xa + 4, 1);
        a.rect(S_HI, xa - 2, 62, xb - xa + 4, 1);
    }

    private static void banner(Art a, int x) {
        a.rect(GOLD_D, x - 7, 66, 20, 3);                    // tiang
        a.rect(OUT, x - 1, 68, 14, 38);
        a.rect(RED, x, 69, 12, 35);
        a.rect(RED_D, x + 8, 69, 4, 35);
        a.rect(GOLD, x, 69, 12, 1);
        a.rect(GOLD, x + 5, 74, 2, 14);                      // motif ankh sederhana
        a.rect(GOLD, x + 3, 77, 6, 2);
        a.oval(GOLD, x + 4, 71, 4, 4);
        a.oval(RED, x + 5, 72, 2, 2);
        a.poly(RED_D, x, 104, x + 6, 99, x + 12, 104);       // ujung spanduk
    }

    private static void torch(Art a, int x, int y) {
        a.oval(0x33FFA030, x - 9, y - 16, 20, 22);           // cahaya
        a.rect(OUT, x - 1, y, 5, 24);
        a.rect(0xFF6B4423, x, y, 3, 24);
        a.rect(GOLD_D, x - 3, y - 2, 9, 4);
        a.rect(GOLD, x - 2, y - 3, 7, 2);
        a.poly(OUT, x + 1, y - 17, x - 4, y - 3, x + 6, y - 3);
        a.poly(FLAME1, x + 1, y - 15, x - 3, y - 3, x + 5, y - 3);
        a.poly(FLAME2, x + 1, y - 11, x - 1, y - 3, x + 3, y - 3);
        a.poly(FLAME3, x + 1, y - 7, x, y - 3, x + 2, y - 3);
    }

    /** Hieroglif kecil (4 jenis): mata, ankh, burung, garis air. */
    private static void glyph(Art a, int x, int y, int type) {
        switch (type) {
            case 0:  a.oval(GLYPH, x, y + 2, 7, 4); a.dot(S_LO, x + 3, y + 3); a.rect(GLYPH, x + 1, y + 6, 5, 1); break;
            case 1:  a.oval(GLYPH, x + 1, y, 5, 4); a.rect(GLYPH, x + 3, y + 3, 1, 7); a.rect(GLYPH, x + 1, y + 5, 5, 1); break;
            case 2:  a.poly(GLYPH, x, y + 7, x + 3, y + 1, x + 6, y + 7); a.rect(GLYPH, x + 2, y + 7, 2, 2); break;
            default: for (int i = 0; i < 3; i++) a.rect(GLYPH, x, y + 2 + i * 3, 7, 1); break;
        }
    }

    /** Poligon batu bata pasir: warna dasar, baris bata bergeser, dan bercak terang/gelap acak. */
    private static void block(Art a, Random rnd, int[] poly, int x0, int y0, int x1, int y1, int rowH) {
        a.poly(S_BASE, poly);
        a.clipPoly(poly);
        int row = 0;
        for (int y = y0; y < y1; y += rowH, row++) {
            int off = (row % 2 == 0) ? 0 : 6;
            int bw = 12;
            for (int x = x0 - off; x < x1; x += bw) {
                int roll = rnd.nextInt(10);
                if (roll == 0) a.rect(0x26FFFFFF, x + 1, y + 1, bw - 1, rowH - 1);
                else if (roll == 1) a.rect(0x1E000000, x + 1, y + 1, bw - 1, rowH - 1);
                a.rect(S_LINE, x, y, 1, rowH);               // sambungan tegak
            }
            a.rect(S_LINE, x0, y, x1 - x0, 1);               // sambungan datar
            a.rect(0x22FFFFFF, x0, y + 1, x1 - x0, 1);       // tepi atas bata sedikit terang
        }
        a.noClip();
    }

    // ================================================================== interior

    public static final int IN_W = 288, IN_H = 208;          // piksel seni

    public static BufferedImage interior() {
        Art a = new Art(IN_W, IN_H);
        Random rnd = new Random(9031L);

        // --- lantai: ubin bata pasir 16 x 16 selang-seling + retakan
        for (int ty = 0; ty < IN_H; ty += 16) {
            for (int tx = 0; tx < IN_W; tx += 16) {
                boolean alt = ((tx / 16) + (ty / 16)) % 2 == 0;
                a.rect(alt ? 0xFFD3AF71 : 0xFFC7A264, tx, ty, 16, 16);
                a.rect(0x22FFFFFF, tx, ty, 16, 1);
                a.rect(0x22FFFFFF, tx, ty, 1, 16);
                a.rect(0xFFA98550, tx + 15, ty, 1, 16);
                a.rect(0xFFA98550, tx, ty + 15, 16, 1);
                if (rnd.nextInt(5) == 0) {                   // retakan kecil
                    int cx = tx + 3 + rnd.nextInt(8), cy = ty + 3 + rnd.nextInt(8);
                    a.line(0xFF9B7745, 1f, cx, cy, cx + 3 + rnd.nextInt(4), cy + 2 + rnd.nextInt(4));
                }
                if (rnd.nextInt(7) == 0) a.dot(0xFFEBD08F, tx + rnd.nextInt(16), ty + rnd.nextInt(16));
            }
        }
        // pasir tertiup masuk dari pintu dan di sudut
        a.oval(0x66F2DC9A, 110, 176, 68, 26);
        a.oval(0x55F2DC9A, 14, 160, 40, 28);
        a.oval(0x55F2DC9A, 238, 164, 40, 26);

        // --- karpet merah dari pintu sampai altar
        a.rect(GOLD_D, 125, 92, 38, 116);
        a.rect(RED, 128, 92, 32, 116);
        a.rect(RED_D, 128, 92, 3, 116);
        a.rect(RED_D, 157, 92, 3, 116);
        a.rect(GOLD, 128, 92, 1, 116);
        a.rect(GOLD, 159, 92, 1, 116);
        for (int y = 100; y < 200; y += 16) {                // motif berlian emas
            a.poly(GOLD, 144, y, 150, y + 6, 144, y + 12, 138, y + 6);
            a.poly(RED, 144, y + 3, 147, y + 6, 144, y + 9, 141, y + 6);
        }

        // --- cahaya dari pintu (menerangi lantai)
        a.poly(0x33FFF3C8, 120, 208, 168, 208, 188, 150, 100, 150);

        // --- dinding belakang (bata, pita hieroglif, relung patung)
        a.rect(0xFFB38C52, 0, 0, IN_W, 56);
        for (int y = 0; y < 52; y += 8) {
            int off = (y / 8) % 2 == 0 ? 0 : 8;
            a.rect(0xFF8E6B3A, 0, y + 7, IN_W, 1);
            for (int x = -off; x < IN_W; x += 16) a.rect(0xFF8E6B3A, x, y, 1, 8);
        }
        a.rect(0x33FFFFFF, 0, 0, IN_W, 2);
        a.rect(TEAL_D, 0, 18, IN_W, 12);                     // pita hieroglif
        a.rect(TEAL, 0, 19, IN_W, 10);
        a.rect(GOLD, 0, 18, IN_W, 1);
        a.rect(GOLD, 0, 29, IN_W, 1);
        for (int x = 8; x < IN_W - 8; x += 10) {
            int t = (x / 10) % 4;
            if (x > 76 && x < 100 || x > 188 && x < 212) continue;   // lewati area relung
            glyphLight(a, x, 21, t);
        }
        a.rect(0xFF6B4D26, 0, 52, IN_W, 4);                  // lis dasar dinding
        a.rect(0xFF4A3519, 0, 55, IN_W, 1);
        niche(a, 46);
        niche(a, 214);

        // --- dinding kiri-kanan
        sideWall(a, 0);
        sideWall(a, 274);

        // --- altar: panggung bertangga + peti emas
        a.rect(OUT, 94, 58, 100, 42);
        a.rect(S_LO, 96, 60, 96, 40);
        a.rect(S_BASE, 96, 60, 96, 30);
        a.rect(S_HI, 96, 60, 96, 2);
        a.rect(S_DK, 96, 92, 96, 8);
        a.rect(S_LO, 104, 66, 80, 26);
        a.rect(S_HI, 104, 66, 80, 1);
        a.oval(0x55000000, 116, 82, 56, 12);                 // bayangan peti
        a.oval(OUT, 118, 62, 52, 28);
        a.rect(OUT, 118, 72, 52, 14);
        a.oval(GOLD_D, 119, 63, 50, 26);
        a.rect(GOLD_D, 119, 73, 50, 12);
        a.oval(GOLD, 121, 64, 46, 20);
        a.rect(GOLD, 121, 72, 46, 12);
        a.rect(GOLD_HI, 123, 66, 14, 2);
        a.oval(TEAL, 134, 66, 20, 14);                       // topeng
        a.oval(GOLD, 136, 67, 16, 11);
        a.rect(TEAL_D, 138, 70, 4, 2);
        a.rect(TEAL_D, 146, 70, 4, 2);
        a.rect(TEAL, 140, 75, 8, 1);
        for (int i = 0; i < 4; i++) a.rect(i % 2 == 0 ? TEAL : RED, 128 + i * 8, 83, 6, 2);
        brazier(a, 80, 68);
        brazier(a, 208, 68);

        // --- pilar (kapital emas) di kiri-kanan
        pillar(a, 28, 76);
        pillar(a, 28, 128);
        pillar(a, 240, 76);
        pillar(a, 240, 128);

        // --- guci di sudut bawah
        pot(a, 20, 176);
        pot(a, 254, 176);

        // --- dinding bawah dengan celah pintu
        bottomWall(a, 0, 124);
        bottomWall(a, 164, IN_W);
        a.rect(0xFFF3DE9E, 124, 196, 40, 12);                // cahaya pasir di luar pintu
        a.rect(0x66FFFFFF, 124, 196, 40, 2);
        a.rect(OUT, 122, 190, 2, 18);
        a.rect(OUT, 164, 190, 2, 18);

        // --- vinyet: sudut dan tepi dibikin sedikit gelap supaya ruangan terasa tertutup
        a.rect(0x33000000, 0, 0, IN_W, 3);
        a.rect(0x22000000, 14, 56, 6, 140);
        a.rect(0x22000000, 268, 56, 6, 140);
        return a.done(Z);
    }

    private static void glyphLight(Art a, int x, int y, int t) {
        final int c = 0xFFF3DE9E;
        switch (t) {
            case 0:  a.oval(c, x, y + 2, 7, 4); a.dot(DARK2, x + 3, y + 3); break;
            case 1:  a.oval(c, x + 1, y, 5, 4); a.rect(c, x + 3, y + 3, 1, 6); a.rect(c, x + 1, y + 5, 5, 1); break;
            case 2:  a.poly(c, x, y + 7, x + 3, y + 1, x + 6, y + 7); break;
            default: for (int i = 0; i < 3; i++) a.rect(c, x, y + 2 + i * 3, 7, 1); break;
        }
    }

    /** Relung di dinding belakang dengan patung penjaga berkepala serigala (Anubis) dari emas. */
    private static void niche(Art a, int cx) {
        a.rect(OUT, cx - 15, 32, 30, 22);
        a.rect(DARK, cx - 13, 34, 26, 20);
        a.rect(DARK2, cx - 13, 34, 26, 3);
        a.oval(0x33FFA030, cx - 12, 36, 24, 18);
        a.rect(0xFF6B4D26, cx - 14, 53, 28, 3);
        a.rect(GOLD_D, cx - 5, 44, 10, 10);                  // badan
        a.rect(GOLD, cx - 4, 44, 8, 9);
        a.oval(GOLD_D, cx - 4, 36, 9, 9);                    // kepala
        a.oval(GOLD, cx - 3, 37, 7, 7);
        a.poly(GOLD_D, cx - 4, 38, cx - 3, 32, cx - 1, 37);  // telinga
        a.poly(GOLD_D, cx + 5, 38, cx + 3, 32, cx + 1, 37);
        a.rect(GOLD, cx - 1, 42, 5, 3);                      // moncong
        a.dot(DARK, cx, 40); a.dot(DARK, cx + 3, 40);
        a.rect(TEAL, cx - 4, 45, 8, 1);
    }

    private static void sideWall(Art a, int x) {
        a.rect(0xFF9C7843, x, 0, 14, IN_H);
        for (int y = 0; y < IN_H; y += 8) {
            a.rect(0xFF7A5A2E, x, y + 7, 14, 1);
            a.rect(0xFF7A5A2E, x + ((y / 8) % 2 == 0 ? 5 : 10), y, 1, 8);
        }
        a.rect(0x33FFFFFF, x == 0 ? x : x + 13, 0, 1, IN_H);
        a.rect(x == 0 ? 0x44000000 : 0x22000000, x == 0 ? x + 11 : x, 0, 3, IN_H);
        a.rect(OUT, x == 0 ? x + 13 : x, 0, 1, IN_H);
    }

    private static void bottomWall(Art a, int x0, int x1) {
        a.rect(0xFF9C7843, x0, 192, x1 - x0, 16);
        for (int x = x0; x < x1; x += 16) {
            a.rect(0xFF7A5A2E, x, 192, 1, 8);
            a.rect(0xFF7A5A2E, x + 8, 200, 1, 8);
        }
        a.rect(0xFF7A5A2E, x0, 199, x1 - x0, 1);
        a.rect(OUT, x0, 192, x1 - x0, 1);
        a.rect(0x33FFFFFF, x0, 193, x1 - x0, 1);
    }

    private static void brazier(Art a, int x, int y) {
        a.oval(0x44FFA030, x - 14, y - 18, 30, 30);          // cahaya api
        a.oval(0x33FFD060, x - 9, y - 13, 20, 20);
        a.oval(0x55000000, x - 7, y + 8, 16, 5);
        a.rect(OUT, x - 2, y + 2, 5, 9);
        a.rect(GOLD_D, x - 1, y + 3, 3, 8);
        a.oval(OUT, x - 7, y - 3, 15, 8);
        a.oval(GOLD_D, x - 6, y - 2, 13, 6);
        a.oval(GOLD, x - 5, y - 2, 11, 4);
        a.poly(OUT, x, y - 15, x - 6, y - 1, x + 7, y - 1);
        a.poly(FLAME1, x, y - 13, x - 5, y - 1, x + 6, y - 1);
        a.poly(FLAME2, x, y - 9, x - 3, y - 1, x + 4, y - 1);
        a.poly(FLAME3, x, y - 5, x - 1, y - 1, x + 2, y - 1);
    }

    /** Pilar: bayangan, dasar, batang bata pasir dengan sisi terang/gelap, kapital emas-teal. Menempati (x..x+20, y..y+44). */
    private static void pillar(Art a, int x, int y) {
        a.oval(0x44000000, x - 1, y + 36, 22, 8);
        a.rect(OUT, x + 1, y + 30, 18, 14);                  // dasar
        a.rect(S_BASE, x + 2, y + 31, 16, 12);
        a.rect(S_HI, x + 2, y + 31, 16, 2);
        a.rect(S_DK, x + 2, y + 41, 16, 2);
        a.rect(OUT, x + 3, y + 6, 14, 26);                   // batang
        a.rect(S_BASE, x + 4, y + 6, 12, 25);
        a.rect(S_HI, x + 4, y + 6, 3, 25);
        a.rect(S_LO, x + 12, y + 6, 4, 25);
        for (int i = 0; i < 3; i++) a.rect(S_LINE, x + 4, y + 12 + i * 7, 12, 1);
        a.rect(OUT, x, y, 20, 8);                            // kapital
        a.rect(GOLD, x + 1, y + 1, 18, 3);
        a.rect(TEAL, x + 1, y + 4, 18, 3);
        a.rect(GOLD_D, x + 1, y + 6, 18, 1);
        a.rect(GOLD_HI, x + 2, y + 1, 6, 1);
    }

    private static void pot(Art a, int x, int y) {
        a.oval(0x44000000, x - 1, y + 10, 18, 6);
        a.oval(OUT, x, y + 2, 16, 14);
        a.oval(0xFFB4592F, x + 1, y + 3, 14, 12);
        a.oval(0xFFD77A45, x + 3, y + 4, 6, 6);
        a.rect(OUT, x + 3, y, 10, 4);
        a.rect(0xFF8F431F, x + 4, y + 1, 8, 3);
        a.rect(TEAL, x + 1, y + 8, 14, 2);
        a.rect(GOLD, x + 1, y + 10, 14, 1);
    }
}
