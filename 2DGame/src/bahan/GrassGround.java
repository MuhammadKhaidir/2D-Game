package bahan;

import java.awt.image.BufferedImage;

/**
 * Menggambar "kulit" rumput dataran hijau untuk satu chunk peta (di-bake sekali, lalu tinggal ditempel tiap frame).
 * Cara kerjanya sama dengan {@link IceGround}, {@link DesertGround} dan {@link CursedGround}: gambar RGBA
 * {@link IceGround#PPT} piksel per tile. Bedanya, rumput menutup penuh semua tile rumput (tidak ada piksel transparan),
 * jadi tekstur tile lama yang kotak-kotak tidak kelihatan lagi, dan biome lain (salju, pasir, kutukan, istana)
 * digambar di atasnya.
 *
 * Gayanya sengaja TENANG (detail dikurangi, isinya tetap lengkap): kalau banyak bintik halus, saat karakter jalan dan
 * layar bergeser bintiknya berkedip-kedip dan bikin pusing. Jadi tidak ada bintik acak per piksel / dithering; semua
 * variasi berupa petak datar berwarna rata atau bentuk kecil yang jarang:
 *  - dasar hijau empat nada dengan kontras rendah, dalam petak lebar
 *  - petak rumput kering kekuningan (tiga nada rata) dan tanah gembur coklat (tiga nada rata) dengan kerikil jarang
 *  - rumpun rumput kecil (5 x 4 piksel), semanggi bentuk plus, dan bunga liar 2 x 2 piksel, semuanya jarang
 *  - di dekat tile yang bukan rumput (pantai, jalan, air) rumpun dan bunga dihilangkan supaya tepinya nyambung ke tile lama
 *
 * Murni fungsi dari koordinat dunia, jadi chunk bersebelahan nyambung dan hasilnya selalu sama.
 */
public final class GrassGround {

    private GrassGround() {}

    /** Dipakai RoadGround untuk mengisi sisi rumput dari tile jalan dengan tekstur rumput yang sama. */
    static int plainGrass(int gx, int gy) {
        return grassColor(gx, gy, 1f);
    }

    private static final int PPT = IceGround.PPT;

    // ------------------------------------------------------------------ palet (ARGB)
    /** warna rata-rata tile rumput lama (66,145,63): dipakai di tepi supaya tidak ada sambungan */
    private static final int BASE     = 0xFF42913F;
    private static final int G_LUSH   = 0xFF479A42;   // empat nada dasar, selisihnya cuma beberapa tingkat
    private static final int G_MID    = 0xFF42913F;
    private static final int G_SHADE  = 0xFF3D873C;
    private static final int G_DEEP   = 0xFF397F3A;
    private static final int DRY_1    = 0xFF6F9A3F;
    private static final int DRY_2    = 0xFF86A847;
    private static final int DRY_3    = 0xFFA0B550;
    private static final int DIRT_1   = 0xFF7A6A3A;
    private static final int DIRT_2   = 0xFF8C7A45;
    private static final int DIRT_3   = 0xFF665830;
    private static final int PEBBLE   = 0xFF9A9684;
    private static final int CLOVER   = 0xFF2C7A3A;
    private static final int CLOVER_H = 0xFF3F9B4B;

    private static final int F_WHITE  = 0xFFFAFAF0;
    private static final int F_YELLOW = 0xFFFFE04A;
    private static final int F_PINK   = 0xFFF28BB5;
    private static final int F_BLUE   = 0xFF8FB4FF;

    private static final int NS1 = 0x2E41, NS2 = 0x5A07, NS3 = 0x1B93, NS4 = 0x6D2F, NS5 = 0x3C55,
                             NS6 = 0x7A19, NS7 = 0x4F63, NS8 = 0x2B8D, NS9 = 0x61C7, NS10 = 0x1175;

    /** bentuk rumpun 5 x 4: T ujung, M badan, B pangkal (warnanya diturunkan dari warna dasar di bawahnya) */
    private static final String[][] TUFT = {
        {"..T..", ".TMT.", "TMMMT", ".BBB."},
        {"T..T.", "MT.MT", ".MMM.", ".BBB."},
        {".T..T", "TM.TM", ".MMM.", ".BBB."},
    };
    private static final int TUFT_CELL_W = 16, TUFT_CELL_H = 12;
    private static final float TUFT_CHANCE = 0.46f;

    /** tile yang digambar sebagai rumput biasa oleh TileM (55 / 40 / 41 ditimpa rumput saat digambar) */
    static boolean eligible(int t) {
        if (t == 62) return false;                      // rumput animasi (gif): biarkan bergoyang
        return WorldGen.isGrassLike(t) || t == 55 || t == 40 || t == 41;
    }

    /**
     * tile yang rumputnya digambar di sini: rumput biasa + tile tanah jalan. Di bawah tile jalan rumput digambar penuh juga
     * (nada & bayangan sama persis dengan rumput di sebelahnya, tidak ada sambungan), lalu {@link RoadGround} menimpa tanahnya.
     */
    static boolean paintable(int t) {
        return eligible(t) || RoadGround.isRoad(t);
    }

    /**
     * @return gambar (size*PPT) x (size*PPT) beserta tile yang tertutup penuh, atau null kalau chunk ini tidak punya
     *         tile rumput sama sekali. {@code covered} sengaja kosong (false) supaya genangan hujan dan tile dasar
     *         tetap berperilaku seperti biasa.
     */
    public static IceGround.Result bake(WorldGen gen, int col0, int row0, int size) {
        final int W = size * PPT;
        final int TS = size + 2;
        boolean[] elig = new boolean[TS * TS];
        boolean any = false;
        for (int r = 0; r < TS; r++) {
            for (int c = 0; c < TS; c++) {
                int cc = col0 - 1 + c, rr = row0 - 1 + r;
                boolean ok = false;
                if (cc >= 0 && rr >= 0 && cc < WorldGen.WORLD_COLS && rr < WorldGen.WORLD_ROWS) {
                    ok = !gen.isVoid(cc, rr) && paintable(gen.baseTile(cc, rr));
                }
                elig[r * TS + c] = ok;
                if (ok && r >= 1 && c >= 1 && r <= size && c <= size) any = true;
            }
        }
        if (!any) return null;

        // tanah gembur dikecilkan pelan-pelan mendekati tanah jalan (warnanya beda, kalau bersebelahan jadi bertabrakan)
        boolean[] road = new boolean[TS * TS];
        for (int r = 0; r < TS; r++) {
            for (int c = 0; c < TS; c++) {
                int cc = col0 - 1 + c, rr = row0 - 1 + r;
                if (cc >= 0 && rr >= 0 && cc < WorldGen.WORLD_COLS && rr < WorldGen.WORLD_ROWS && !gen.isVoid(cc, rr)
                        && RoadGround.isRoad(gen.baseTile(cc, rr))) road[r * TS + c] = true;
            }
        }

        int[] out = new int[W * W];
        final int gx0 = col0 * PPT, gy0 = row0 * PPT;      // koordinat piksel seni dunia dari piksel (0,0)

        for (int tr = 0; tr < size; tr++) {
            for (int tc = 0; tc < size; tc++) {
                if (!elig[(tr + 1) * TS + (tc + 1)]) continue;
                boolean eN = elig[tr * TS + (tc + 1)], eS = elig[(tr + 2) * TS + (tc + 1)];
                boolean eW = elig[(tr + 1) * TS + tc], eE = elig[(tr + 1) * TS + (tc + 2)];
                boolean nearRoad = false;
                for (int dr = 0; dr < 3 && !nearRoad; dr++)
                    for (int dc = 0; dc < 3; dc++)
                        if (road[(tr + dr) * TS + tc + dc]) { nearRoad = true; break; }
                boolean allIn = eN && eS && eW && eE
                             && elig[tr * TS + tc] && elig[tr * TS + tc + 2]
                             && elig[(tr + 2) * TS + tc] && elig[(tr + 2) * TS + tc + 2];
                for (int y = 0; y < PPT; y++) {
                    int py = tr * PPT + y;
                    int gy = gy0 + py;
                    for (int x = 0; x < PPT; x++) {
                        int px = tc * PPT + x;
                        int gx = gx0 + px;
                        float amp = 1f;
                        if (!allIn) {
                            if (!eN) amp = Math.min(amp, edge(y));
                            if (!eS) amp = Math.min(amp, edge(PPT - 1 - y));
                            if (!eW) amp = Math.min(amp, edge(x));
                            if (!eE) amp = Math.min(amp, edge(PPT - 1 - x));
                        }
                        float pen = 0f;
                        if (nearRoad) {
                            int dMin = SOIL_FADE;
                            for (int dr = 0; dr < 3; dr++) {
                                for (int dc = 0; dc < 3; dc++) {
                                    if (!road[(tr + dr) * TS + tc + dc]) continue;
                                    int rx0 = (tc + dc - 1) * PPT, ry0 = (tr + dr - 1) * PPT;       // kotak tile jalan (piksel, relatif tile ini)
                                    int ddx = Math.max(0, Math.max(rx0 - x, x - (rx0 + PPT - 1)));
                                    int ddy = Math.max(0, Math.max(ry0 - y, y - (ry0 + PPT - 1)));
                                    dMin = Math.min(dMin, Math.max(ddx, ddy));
                                }
                            }
                            pen = 0.30f * (1f - dMin / (float) SOIL_FADE);
                        }
                        out[py * W + px] = grassColor(gx, gy, amp, pen);
                    }
                }
            }
        }

        BufferedImage img = new BufferedImage(W, W, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, W, out, 0, W);
        return new IceGround.Result(img, new boolean[size * size]);
    }

    /** 0 di tepi tile, naik pelan sampai 1 sejauh 6 piksel ke dalam */
    private static float edge(int d) {
        return smoothstep(0f, 6f, d + 0.5f);
    }

    // ------------------------------------------------------------------ warna

    /** jarak (piksel) dari tanah jalan sampai tanah gembur tumbuh normal lagi */
    private static final int SOIL_FADE = 16;

    private static int grassColor(int gx, int gy, float amp) {
        return grassColor(gx, gy, amp, 0f);
    }

    private static int grassColor(int gx, int gy, float amp, float soilPen) {
        // petak lebar empat nada (puluhan piksel seni), dua oktaf supaya tidak kelihatan berulang
        float lush = 0.70f * WorldGen.fbm(gx * 0.012f, gy * 0.012f, NS1, 2)
                   + 0.30f * WorldGen.vnoise(gx * 0.030f + 11f, gy * 0.030f + 5f, NS2);
        // kekeringan: petak lebih lebar lagi, jarang
        float dry = WorldGen.fbm(gx * 0.0075f + 40f, gy * 0.0075f + 90f, NS5, 3);
        // tanah gembur: petak lebih kecil, lebih jarang dari kering
        float soil = 0.65f * WorldGen.fbm(gx * 0.022f + 200f, gy * 0.022f + 17f, NS6, 3)
                   + 0.35f * WorldGen.vnoise(gx * 0.11f, gy * 0.11f, NS7);

        // ---- tanah gembur coklat (hanya di dalam, tidak di tepi tile lama): petak datar, tanpa bintik
        soil -= soilPen;
        if (amp > 0.99f && soil > 0.715f && dry > 0.40f) {
            if (soil < 0.745f) return DRY_1;                              // pinggir: rumput kering rata
            if (soil > 0.80f) {                                           // kerikil 2 x 2 yang jarang
                int pcx = Math.floorDiv(gx, 12), pcy = Math.floorDiv(gy, 12);
                if (WorldGen.rnd(pcx, pcy, NS3) < 0.14f) {
                    int px = pcx * 12 + 2 + (int) (WorldGen.rnd(pcx, pcy, NS9) * 7);
                    int py = pcy * 12 + 2 + (int) (WorldGen.rnd(pcx, pcy, NS10) * 7);
                    if (gx >= px && gx < px + 2 && gy == py) return PEBBLE;
                    if (gx >= px && gx < px + 2 && gy == py + 1) return DIRT_3;
                }
            }
            float s = WorldGen.vnoise(gx * 0.07f, gy * 0.07f, NS4);       // bercak tiga nada selebar ~14 piksel
            return s < 0.33f ? DIRT_3 : (s > 0.68f ? DIRT_2 : DIRT_1);
        }

        // ---- warna dasar dari tingkat kesuburan
        int c = lush < 0.34f ? G_DEEP : (lush < 0.44f ? G_SHADE : (lush < 0.60f ? G_MID : G_LUSH));

        // ---- rumput kering kekuningan: tiga nada rata
        if (dry > 0.585f) {
            float k = (dry - 0.585f) / 0.10f;
            c = k > 0.70f ? DRY_3 : (k > 0.30f ? DRY_2 : DRY_1);
        }

        // tepi tile lama: tarik ke warna dasar, tanpa rumpun / bunga
        if (amp < 0.5f) return mix(BASE, c, amp);

        // ---- rumpun rumput jarang: satu calon per sel 16 x 12 piksel
        int cx = Math.floorDiv(gx, TUFT_CELL_W), cy = Math.floorDiv(gy, TUFT_CELL_H);
        if (WorldGen.rnd(cx, cy, NS4) < TUFT_CHANCE) {
            int tx = cx * TUFT_CELL_W + 1 + (int) (WorldGen.rnd(cx, cy, NS5) * (TUFT_CELL_W - 7));
            int ty = cy * TUFT_CELL_H + 1 + (int) (WorldGen.rnd(cx, cy, NS6) * (TUFT_CELL_H - 6));
            int lx = gx - tx, ly = gy - ty;
            if (lx >= 0 && lx < 5 && ly >= 0 && ly < 4) {
                String[] shape = TUFT[(int) (WorldGen.rnd(cx, cy, NS7) * TUFT.length) % TUFT.length];
                switch (shape[ly].charAt(lx)) {
                    case 'T': return scale(c, 1.32f);
                    case 'M': return scale(c, 1.12f);
                    case 'B': return scale(c, 0.78f);
                    default: break;
                }
            }
        }

        // ---- semanggi gelap bergerombol: bentuk plus kecil, hanya di gerombol tertentu
        float cl = WorldGen.vnoise(gx * 0.070f + 31f, gy * 0.070f + 77f, NS9);
        if (cl > 0.70f && amp > 0.6f) {
            int qx = Math.floorDiv(gx, 9), qy = Math.floorDiv(gy, 8);
            if (WorldGen.rnd(qx, qy, NS8) < 0.45f) {
                int ox = qx * 9 + 2 + (int) (WorldGen.rnd(qx, qy, NS2) * 4);
                int oy = qy * 8 + 2 + (int) (WorldGen.rnd(qx, qy, NS1) * 3);
                int dx = gx - ox, dy = gy - oy;
                if (dx == 1 && dy == 1) return CLOVER_H;
                if ((dx == 1 && (dy == 0 || dy == 2)) || (dy == 1 && (dx == 0 || dx == 2))) return CLOVER;
            }
        }

        // ---- bunga liar: jarang, hanya di gerombol tertentu, 2 x 2 piksel satu warna
        float patch = WorldGen.fbm(gx * 0.030f + 500f, gy * 0.030f + 70f, NS8, 2);
        if (patch > 0.62f && amp > 0.8f) {
            int fx = Math.floorDiv(gx, 5), fy = Math.floorDiv(gy, 5);
            if (WorldGen.rnd(fx, fy, NS6 ^ 0x11) < 0.06f) {
                int ox = fx * 5 + 1 + (int) (WorldGen.rnd(fx, fy, NS5 ^ 0x22) * 2);
                int oy = fy * 5 + 1 + (int) (WorldGen.rnd(fx, fy, NS4 ^ 0x33) * 2);
                if (gx >= ox && gx < ox + 2 && gy >= oy && gy < oy + 2) {
                    int kind = (WorldGen.h2(gx >> 5, gy >> 5, NS1) >>> 3) & 3;      // satu jenis dominan per petak 32 px
                    if (WorldGen.rnd(fx, fy, NS7 ^ 0x44) > 0.78f) kind = (kind + 1) & 3;
                    switch (kind) {
                        case 0: return F_WHITE;
                        case 1: return F_YELLOW;
                        case 2: return F_PINK;
                        default: return F_BLUE;
                    }
                }
            }
        }

        // tepi tile lama: tarik ke warna dasar
        if (amp < 1f) c = mix(BASE, c, amp);
        return c;
    }

    // ------------------------------------------------------------------ util

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = (int) (ar + (br - ar) * t + 0.5f), g = (int) (ag + (bg - ag) * t + 0.5f), bl = (int) (ab + (bb - ab) * t + 0.5f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int scale(int c, float f) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * f + 0.5f));
        int g = Math.min(255, (int) (((c >> 8) & 255) * f + 0.5f));
        int b = Math.min(255, (int) ((c & 255) * f + 0.5f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static float smoothstep(float a, float b, float x) {
        float t = (x - a) / (b - a);
        if (t < 0f) t = 0f; else if (t > 1f) t = 1f;
        return t * t * (3f - 2f * t);
    }
}
