package bahan;

import java.awt.image.BufferedImage;

/** Tanah hutan elf: lumut hijau-toska dengan bintik cahaya. Di-bake per chunk seperti {@link CursedGround}. */
public final class ElfGround {

    private ElfGround() {}

    public static IceGround.Result bake(WorldGen gen, int col0, int row0, int size) {
        if (col0 + size <= WorldGen.LAND_COLS) return null;
        final int ppt = IceGround.PPT, w = size * ppt;
        int[] out = new int[w * w];
        boolean[] covered = new boolean[size * size];
        boolean any = false;
        for (int tr = 0; tr < size; tr++) {
            for (int tc = 0; tc < size; tc++) {
                int c = col0 + tc, r = row0 + tr;
                if (c < WorldGen.LAND_COLS || WorldGen.isElectro(c, r) || !gen.isLand(c, r) || !WorldGen.isGrassLike(gen.baseTile(c, r))) continue;
                any = covered[tr * size + tc] = true;
                for (int y = 0; y < ppt; y++) {
                    for (int x = 0; x < ppt; x++) {
                        int gx = c * ppt + x, gy = r * ppt + y;
                        float n = WorldGen.fbm(gx * 0.035f, gy * 0.035f, 0x51AF, 3);
                        float dot = WorldGen.rnd(gx, gy, 0x2B7D);
                        int color = n < 0.40f ? 0xFF17524F : n < 0.52f ? 0xFF1F6B63 : n < 0.64f ? 0xFF277D6B : 0xFF35946F;
                        if (dot > 0.996f) color = 0xFFBFFFF0;
                        else if (dot > 0.985f) color = 0xFF5FD1A8;
                        else if (dot < 0.04f) color = 0xFF134442;
                        out[(tr * ppt + y) * w + tc * ppt + x] = color;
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
