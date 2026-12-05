package bahan;

import java.awt.image.BufferedImage;

/**
 * Menggambar "kulit" pasir biome gurun untuk satu chunk peta (di-bake sekali, lalu tinggal ditempel tiap frame).
 * Cara kerjanya sama dengan {@link IceGround} dan {@link CursedGround}: gambar RGBA {@link IceGround#PPT} piksel per tile,
 * piksel yang tidak tertutup dibiarkan transparan sehingga rumput di bawahnya kelihatan. Makin ke tengah gurun makin
 * banyak piksel pasir (dither + gumpalan), makin ke pinggir makin jarang, jadi rumput perlahan "kering" menjadi
 * pasir, bukan garis potong.
 *
 * Tambahan dibanding salju:
 *  - pasir bergaris bukit pasir diagonal (terang di punggung, gelap di lembah) dengan sedikit kerikil dan kilau
 *  - di sekitar air (oasis) pasirnya menipis, jadi cincin rumput hijau tetap kelihatan di tepi kolam
 *
 * Murni fungsi dari koordinat dunia, jadi chunk bersebelahan nyambung dan hasilnya selalu sama.
 */
public final class DesertGround {

    private DesertGround() {}

    private static final int PPT = IceGround.PPT;

    // ------------------------------------------------------------------ palet (ARGB)
    private static final int SAND_HI  = 0xFFF3DE9E;
    private static final int SAND_1   = 0xFFE7CB86;
    private static final int SAND_2   = 0xFFD9B66F;
    private static final int SAND_3   = 0xFFC8A05C;
    private static final int PEBBLE   = 0xFFA98A5A;
    private static final int SPARKLE  = 0xFFFFF4C8;

    private static final int NS1 = 0x3B21, NS2 = 0x6C0F, NS3 = 0x1D83, NS4 = 0x5E47, NS5 = 0x2F95, NS6 = 0x4A13;

    /** Jarak (tile) dari air sampai pasir kembali penuh: di dalam jarak ini rumput oasis dibiarkan. */
    private static final int OASIS_R = 4;

    /**
     * @return gambar (size*PPT) x (size*PPT) beserta tile yang tertutup penuh, atau null kalau chunk ini sama sekali
     *         bukan gurun.
     */
    public static IceGround.Result bake(WorldGen gen, int col0, int row0, int size) {
        final int W = size * PPT;

        // --- desert() di kisi 1/2 tile, mulai dari 1 tile sebelum chunk
        final int GS = (size + 2) * 2 + 1;
        float[] desG = new float[GS * GS];
        float maxDes = 0f;
        for (int gy = 0; gy < GS; gy++) {
            for (int gx = 0; gx < GS; gx++) {
                float tx = col0 - 1 + gx * 0.5f, ty = row0 - 1 + gy * 0.5f;
                float dv = gen.desert(tx, ty);
                desG[gy * GS + gx] = dv;
                if (dv > maxDes) maxDes = dv;
            }
        }
        if (maxDes < 0.04f) return null;

        // --- tile mana yang boleh tertutup pasir, dan seberapa penuh (menipis di dekat air)
        final int TS = size + 2;
        float[] tileK = new float[TS * TS];       // 0 = jangan ditutup, 1 = boleh penuh
        for (int r = 0; r < TS; r++) {
            for (int c = 0; c < TS; c++) {
                int cc = col0 - 1 + c, rr = row0 - 1 + r;
                if (cc < 0 || rr < 0 || cc >= WorldGen.WORLD_COLS || rr >= WorldGen.WORLD_ROWS) continue;
                if (gen.isVoid(cc, rr) || !WorldGen.isGrassLike(gen.baseTile(cc, rr))) continue;
                tileK[r * TS + c] = oasisFactor(gen, cc, rr);
            }
        }

        int[] out = new int[W * W];
        final int gx0 = col0 * PPT, gy0 = row0 * PPT;      // koordinat piksel seni dunia dari piksel (0,0)
        boolean any = false;

        for (int py = 0; py < W; py++) {
            int gy = gy0 + py;
            int tr = py / PPT + 1;
            float v = (py + PPT + 0.5f) / 8f;                        // posisi di kisi 1/2 tile (1 sel = 8 piksel seni; kisi mulai 1 tile sebelum chunk)
            int v0 = (int) v; if (v0 > GS - 2) v0 = GS - 2;
            float fv = v - v0;
            for (int px = 0; px < W; px++) {
                int gx = gx0 + px;
                int tc = px / PPT + 1;
                float k = tileK[tr * TS + tc];
                if (k <= 0f) continue;

                float u = (px + PPT + 0.5f) / 8f;
                int u0 = (int) u; if (u0 > GS - 2) u0 = GS - 2;
                float fu = u - u0;
                int i00 = v0 * GS + u0;
                float dv = lerp2(desG[i00], desG[i00 + 1], desG[i00 + GS], desG[i00 + GS + 1], fu, fv) * k;
                if (dv < 0.03f) continue;

                float white = WorldGen.rnd(gx, gy, NS3);
                float clump = 0.55f * WorldGen.vnoise(gx * 0.060f, gy * 0.060f, NS1)
                            + 0.30f * WorldGen.vnoise(gx * 0.150f + 7f, gy * 0.150f + 3f, NS2)
                            + 0.15f * WorldGen.vnoise(gx * 0.330f + 2f, gy * 0.330f + 9f, NS4);
                float t = 0.84f * clump + 0.16f * white;
                t = (t - 0.20f) / 0.60f;
                if (t > 1f) t = 1f;
                float cover = smoothstep(0.04f, 0.70f, dv) * 1.10f;
                if (!(cover > t)) continue;

                out[py * W + px] = sandColor(gx, gy, white);
                any = true;
            }
        }
        if (!any) return null;

        boolean[] covered = new boolean[size * size];
        for (int tr = 0; tr < size; tr++) {
            for (int tc = 0; tc < size; tc++) {
                boolean full = true;
                scan:
                for (int y = tr * PPT; y < (tr + 1) * PPT; y++) {
                    int base = y * W + tc * PPT;
                    for (int x = 0; x < PPT; x++) {
                        if ((out[base + x] >>> 24) == 0) { full = false; break scan; }
                    }
                }
                covered[tr * size + tc] = full;
            }
        }
        BufferedImage img = new BufferedImage(W, W, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, W, out, 0, W);
        return new IceGround.Result(img, covered);
    }

    /** 0 tepat di tepi air, naik pelan sampai 1 pada jarak {@link #OASIS_R} tile (jarak catur ke sel bukan-daratan terdekat). */
    private static float oasisFactor(WorldGen gen, int c, int r) {
        int best = OASIS_R + 1;
        for (int dy = -OASIS_R; dy <= OASIS_R; dy++) {
            for (int dx = -OASIS_R; dx <= OASIS_R; dx++) {
                int d = Math.max(Math.abs(dx), Math.abs(dy));
                if (d >= best) continue;
                if (!gen.isLand(c + dx, r + dy)) best = d;
            }
        }
        if (best > OASIS_R) return 1f;
        return smoothstep(1f, OASIS_R, best);
    }

    // ------------------------------------------------------------------ warna

    private static int sandColor(int gx, int gy, float white) {
        if (white < 0.0035f) return SPARKLE;
        if (white > 0.9968f) return PEBBLE;
        // bukit pasir diagonal yang meliuk pelan: sisi datar terang menuju punggung, sisi curam di belakangnya bayangan
        float warp = (WorldGen.fbm(gx * 0.012f, gy * 0.012f, NS5, 3) - 0.5f) * 7f;
        float phase = (gx * 0.60f + gy * 0.80f) * 0.075f + warp;
        float f = phase / (2f * (float) Math.PI);
        f += (WorldGen.vnoise(gx * 0.30f, gy * 0.30f, NS6) - 0.5f) * 0.07f;
        f -= (float) Math.floor(f);
        if (f >= 0.66f && f < 0.72f) return SAND_HI;
        if (f >= 0.72f && f < 0.88f) return SAND_3;
        if (f >= 0.88f || f < 0.12f) return SAND_2;
        return SAND_1;
    }

    // ------------------------------------------------------------------ util

    private static float lerp2(float a, float b, float c, float d, float fu, float fv) {
        float top = a + (b - a) * fu, bot = c + (d - c) * fu;
        return top + (bot - top) * fv;
    }

    private static float smoothstep(float a, float b, float x) {
        float t = (x - a) / (b - a);
        if (t < 0f) t = 0f; else if (t > 1f) t = 1f;
        return t * t * (3f - 2f * t);
    }
}
