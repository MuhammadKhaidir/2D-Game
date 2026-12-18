package bahan;

import java.awt.image.BufferedImage;

/**
 * Menggambar "kulit" rumput dataran hijau untuk satu chunk peta (di-bake sekali, lalu tinggal ditempel tiap frame).
 * Cara kerjanya sama dengan {@link IceGround}, {@link DesertGround} dan {@link CursedGround}: gambar RGBA
 * {@link IceGround#PPT} piksel per tile. Bedanya, rumput menutup penuh semua tile rumput (tidak ada piksel transparan),
 * jadi tekstur tile lama yang kotak-kotak tidak kelihatan lagi, dan biome lain (salju, pasir, kutukan, istana)
 * digambar di atasnya.
 *
 * Isi tanahnya:
 *  - dasar hijau dengan petak terang (subur) dan gelap (teduh) berukuran besar, halus, tanpa pola kotak
 *  - helai rumput kecil (goresan 2 piksel terang / gelap) yang lebih rapat di petak subur
 *  - petak rumput kering kekuningan dan tanah gembur dengan kerikil, jarang
 *  - semanggi gelap dan bunga liar kecil (putih, kuning, merah muda, biru) bergerombol
 *  - di dekat tile yang bukan rumput (pantai, jalan, air) variasinya dikecilkan supaya tepinya nyambung ke tile lama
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
    private static final int G_LUSH_H = 0xFF63B94A;
    private static final int G_LUSH   = 0xFF4FA444;
    private static final int G_MID    = 0xFF42913F;
    private static final int G_SHADE  = 0xFF39823A;
    private static final int G_DEEP   = 0xFF2F7233;
    private static final int BLADE_L  = 0xFF7CCB5A;
    private static final int BLADE_H  = 0xFF9ADB6A;
    private static final int BLADE_D  = 0xFF2A6830;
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
    private static final int F_RED    = 0xFFE5503E;
    private static final int F_CORE   = 0xFFF2B42B;

    private static final int NS1 = 0x2E41, NS2 = 0x5A07, NS3 = 0x1B93, NS4 = 0x6D2F, NS5 = 0x3C55,
                             NS6 = 0x7A19, NS7 = 0x4F63, NS8 = 0x2B8D, NS9 = 0x61C7, NS10 = 0x1175;

    /** tile yang digambar sebagai rumput biasa oleh TileM (55 / 40 / 41 ditimpa rumput saat digambar) */
    static boolean eligible(int t) {
        if (t == 62) return false;                      // rumput animasi (gif): biarkan bergoyang
        return WorldGen.isGrassLike(t) || t == 55 || t == 40 || t == 41;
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
                    ok = !gen.isVoid(cc, rr) && eligible(gen.baseTile(cc, rr));
                }
                elig[r * TS + c] = ok;
                if (ok && r >= 1 && c >= 1 && r <= size && c <= size) any = true;
            }
        }
        if (!any) return null;

        int[] out = new int[W * W];
        final int gx0 = col0 * PPT, gy0 = row0 * PPT;      // koordinat piksel seni dunia dari piksel (0,0)

        for (int tr = 0; tr < size; tr++) {
            for (int tc = 0; tc < size; tc++) {
                if (!elig[(tr + 1) * TS + (tc + 1)]) continue;
                boolean eN = elig[tr * TS + (tc + 1)], eS = elig[(tr + 2) * TS + (tc + 1)];
                boolean eW = elig[(tr + 1) * TS + tc], eE = elig[(tr + 1) * TS + (tc + 2)];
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
                        out[py * W + px] = grassColor(gx, gy, amp);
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

    private static int grassColor(int gx, int gy, float amp) {
        float white = WorldGen.rnd(gx, gy, NS3);

        // petak subur / teduh berukuran besar (puluhan piksel seni), dua oktaf supaya tidak kelihatan berulang
        float lush = 0.62f * WorldGen.fbm(gx * 0.014f, gy * 0.014f, NS1, 3)
                   + 0.38f * WorldGen.vnoise(gx * 0.050f + 11f, gy * 0.050f + 5f, NS2);
        // kekeringan: petak lebih lebar lagi, jarang
        float dry = WorldGen.fbm(gx * 0.0075f + 40f, gy * 0.0075f + 90f, NS5, 3);
        // tanah gembur: petak kecil, lebih jarang dari kering
        float soil = 0.65f * WorldGen.fbm(gx * 0.022f + 200f, gy * 0.022f + 17f, NS6, 3)
                   + 0.35f * WorldGen.vnoise(gx * 0.11f, gy * 0.11f, NS7);
        // gerombolan bunga / semanggi
        float patch = WorldGen.fbm(gx * 0.030f + 500f, gy * 0.030f + 70f, NS8, 2);
        float cl = WorldGen.vnoise(gx * 0.070f + 31f, gy * 0.070f + 77f, NS9);

        // ---- tanah gembur (hanya di dalam, tidak di tepi tile lama)
        if (amp > 0.99f && soil > 0.745f && dry > 0.40f) {
            if (white > 0.985f) return PEBBLE;
            float s = WorldGen.vnoise(gx * 0.35f, gy * 0.35f, NS4);
            if (soil > 0.80f) return s < 0.35f ? DIRT_3 : (s < 0.75f ? DIRT_1 : DIRT_2);
            // pinggir tanah: bercampur rumput kering
            return white < 0.45f ? DIRT_1 : DRY_1;
        }

        // ---- warna dasar dari tingkat kesuburan
        int c;
        float l = lush + (white - 0.5f) * 0.07f;
        if (l < 0.30f) c = G_DEEP;
        else if (l < 0.40f) c = G_SHADE;
        else if (l < 0.56f) c = G_MID;
        else if (l < 0.66f) c = G_LUSH;
        else c = G_LUSH_H;

        // ---- rumput kering kekuningan
        if (dry > 0.585f && amp > 0.5f) {
            float k = (dry - 0.585f) / 0.10f;
            if (white < 0.20f + 0.60f * Math.min(1f, k)) {
                c = k > 0.70f ? (white < 0.18f ? DRY_3 : DRY_2) : (k > 0.30f ? DRY_2 : DRY_1);
                if (white > 0.93f) c = DRY_3;
            }
        }

        // ---- semanggi gelap bergerombol
        if (cl > 0.70f && amp > 0.6f) {
            float r = WorldGen.rnd(gx >> 1, gy >> 1, NS10);
            if (r > 0.45f) c = (r > 0.85f) ? CLOVER_H : CLOVER;
        }

        // ---- helai rumput: goresan 2 piksel vertikal
        int bx = gx & 3;
        float blade = WorldGen.rnd(gx >> 2, gy >> 1, NS4);
        float bladeP = 0.050f + 0.090f * lush;
        if (blade < bladeP * amp) {
            float t = WorldGen.rnd(gx >> 2, gy >> 1, NS2);
            if (t < 0.18f) return BLADE_D;
            if ((gy & 1) == 0 && bx != 3) return t > 0.88f ? BLADE_H : BLADE_L;
            return c == G_DEEP ? G_SHADE : BLADE_L;
        }
        if (white > 0.992f && amp > 0.3f) return BLADE_H;
        if (white < 0.012f) return BLADE_D;

        // ---- bunga liar
        if (patch > 0.58f && amp > 0.8f) {
            float density = 0.0025f + 0.020f * smoothstep(0.58f, 0.78f, patch);
            float fr = WorldGen.rnd(gx >> 1, gy >> 1, NS6);
            if (fr < density) {
                int kind = (WorldGen.h2(gx >> 5, gy >> 5, NS1) >>> 3) & 3;      // satu jenis dominan per petak 32 px
                float pick = WorldGen.rnd(gx >> 1, gy >> 1, NS7);
                if (pick > 0.78f) kind = (kind + 1 + (int) (pick * 7f)) & 3;
                boolean core = ((gx ^ gy) & 1) == 0 && pick > 0.55f && kind != 1;
                if (core) return F_CORE;
                switch (kind) {
                    case 0: return F_WHITE;
                    case 1: return F_YELLOW;
                    case 2: return F_PINK;
                    default: return pick > 0.5f ? F_BLUE : F_RED;
                }
            }
        }

        // ---- tepi tile lama: tarik ke warna dasar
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

    private static float smoothstep(float a, float b, float x) {
        float t = (x - a) / (b - a);
        if (t < 0f) t = 0f; else if (t > 1f) t = 1f;
        return t * t * (3f - 2f * t);
    }
}
