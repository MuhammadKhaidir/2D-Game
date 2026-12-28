package bahan;

import java.awt.image.BufferedImage;

/**
 * Tanah Electro Island: 2D (tanpa bibir timbul), tapi bertekstur dari noise prosedural: bercak mineral, serat batu,
 * retakan rambut, dan cahaya arus yang memendar dari retakan. Di-bake per chunk.
 */
public final class ElectroGround {

    private static final int SLAB = 38;                 // jarak rata-rata antar lempeng (piksel seni)
    private static final int[] STONE = { 0x1E2133, 0x23273B, 0x282D43, 0x2E344C, 0x353C56, 0x3D4560 };
    private static final int CRACK = 0x151725;

    private ElectroGround() {}

    /** Jarak ke retakan terdekat di piksel seni (gx, gy); {@code tone[0]} diisi 0..1 untuk warna lempengnya. */
    static float edge(float gx, float gy, float[] tone) {
        float wx = gx + (WorldGen.fbm(gx * 0.045f, gy * 0.045f, 0x51A7, 2) - 0.5f) * 20f;   // retakan tidak lurus
        float wy = gy + (WorldGen.fbm(gx * 0.045f, gy * 0.045f, 0x7C2B, 2) - 0.5f) * 20f;
        int cx = (int) Math.floor(wx / SLAB), cy = (int) Math.floor(wy / SLAB);
        float d1 = 1e9f, d2 = 1e9f;
        int bx = 0, by = 0;
        for (int j = cy - 1; j <= cy + 1; j++) {
            for (int i = cx - 1; i <= cx + 1; i++) {
                float sx = (i + 0.15f + 0.7f * WorldGen.rnd(i, j, 0x1A2B)) * SLAB;
                float sy = (j + 0.15f + 0.7f * WorldGen.rnd(i, j, 0x3C4D)) * SLAB;
                float d = (wx - sx) * (wx - sx) + (wy - sy) * (wy - sy);
                if (d < d1) { d2 = d1; d1 = d; bx = i; by = j; }
                else if (d < d2) d2 = d;
            }
        }
        if (tone != null) tone[0] = WorldGen.rnd(bx, by, 0x0F1E);
        return (float) (Math.sqrt(d2) - Math.sqrt(d1));
    }

    /** Kekuatan arus di retakan sekitar titik ini, 0 = retakan mati. */
    static float charge(float gx, float gy) {
        float z = WorldGen.fbm(gx * 0.0085f, gy * 0.0085f, 0x1D47, 2);
        return Math.max(0f, Math.min(1f, (z - 0.53f) * 9f));
    }

    private static int mix(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return r << 16 | g << 8 | bl;
    }

    public static IceGround.Result bake(WorldGen gen, int col0, int row0, int size) {
        if (col0 + size <= WorldGen.LAND_COLS) return null;
        final int ppt = IceGround.PPT, w = size * ppt;
        int[] out = new int[w * w];
        boolean[] covered = new boolean[size * size];
        boolean any = false;
        float[] tone = new float[1];
        for (int tr = 0; tr < size; tr++) {
            for (int tc = 0; tc < size; tc++) {
                int c = col0 + tc, r = row0 + tr;
                if (!WorldGen.isElectro(c, r) || !gen.isLand(c, r) || !WorldGen.isGrassLike(gen.baseTile(c, r))) continue;
                any = covered[tr * size + tc] = true;
                for (int y = 0; y < ppt; y++) {
                    for (int x = 0; x < ppt; x++) {
                        int gx = c * ppt + x, gy = r * ppt + y;
                        float e = edge(gx, gy, tone), power = charge(gx, gy);
                        // noise bertingkat: bercak besar + serat halus, dikuantisasi jadi beberapa warna (bukan bintik acak)
                        float patch = WorldGen.fbm(gx * 0.030f, gy * 0.030f, 0x7E1C, 3);
                        float grain = WorldGen.fbm(gx * 0.13f, gy * 0.085f, 0x2D91, 2);
                        float v = 2.3f + (patch - 0.5f) * 7f + (grain - 0.5f) * 3.2f + (tone[0] - 0.5f) * 1.2f;
                        int color = STONE[Math.max(0, Math.min(5, Math.round(v)))];
                        // retakan rambut di sebagian area
                        if (WorldGen.fbm(gx * 0.020f, gy * 0.020f, 0x4A11, 2) > 0.52f
                                && Math.abs(WorldGen.fbm(gx * 0.055f, gy * 0.055f, 0x33A9, 2) - 0.5f) < 0.010f) color = STONE[0];
                        if (e < 1.5f) {                                  // retakan utama
                            color = power > 0f ? mix(CRACK, e < 0.7f ? 0x9BE4F5 : 0x3A9CC4, power) : CRACK;
                        } else if (power > 0f && e < 9f) {               // cahaya memendar ke batu di sekitarnya
                            float k = 1f - (e - 1.5f) / 7.5f;
                            color = mix(color, 0x2C86B8, Math.round(k * k * 0.55f * power * 8f) / 8f);
                        }
                        out[(tr * ppt + y) * w + tc * ppt + x] = 0xFF000000 | color;
                    }
                }
            }
        }
        if (!any) return null;
        BufferedImage img = new BufferedImage(w, w, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, w, w, out, 0, w);
        return new IceGround.Result(img, covered);
    }
}
