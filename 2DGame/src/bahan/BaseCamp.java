package bahan;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import Main.GamePanel;

/**
 * Susunan base utama (tempat player spawn). Semua tata letaknya ada di sini:
 * alun-alun, jalan, hiasan desa, dan collision yang dihitung dari bentuk tiap benda (bukan kotak manual).
 */
final class BaseCamp {

    private BaseCamp() {}

    /** area base (px dunia): pohon / batu lama di dalamnya dibuang */
    static boolean inArea(int x, int y) { return x >= 300 && x < 1700 && y >= 300 && y < 1450; }

    private static final int ROAD = 3, GRASS = 0, FIRST_TILE = 900;

    /** Tata ulang tanah base: air dibiarkan, sisanya rumput rapi + alun-alun + jalan. */
    static void layGround(int[][] map) {
        for (int c = 8; c <= 30; c++) {
            for (int r = 9; r <= 31; r++) {
                if (WaterCollision.isWaterTile(map[c][r])) continue;
                double px = (c + 0.5 - 18.2) / 6.2, py = (r + 0.5 - 21.5) / 3.3;
                boolean road = px * px + py * py <= 1.0                       // alun-alun
                        || (r >= 21 && r <= 22 && c >= 10)                    // jalan utama ke timur
                        || (c >= 17 && c <= 18 && r >= 13 && r <= 27)         // jalan utara - selatan
                        || ((c == 22 || c == 23) && r >= 19 && r <= 21)   // ke pintu rumah
                        || (r == 12 && c >= 10 && c <= 18)                    // ke Kael
                        || (r >= 26 && r <= 27 && c >= 10 && c <= 22)         // jalan selatan
                        || (c >= 10 && c <= 24 && r >= 21 && r <= 31)          // tengah (quest board, peti, lampu) + sela jalan jembatan
                        || (c >= 16 && c <= 19 && r >= 17 && r <= 20)          // bawah dua lampu atas
                        || ((c == 13 || c == 17 || c == 18 || c == 21 || c == 22) && r >= 26);   // ke tiga jembatan
                map[c][r] = road ? ROAD : GRASS;
            }
        }
        for (int c = 31; c <= 42; c++) {                                      // sambungan jalan utama ke jalan lama
            for (int r = 21; r <= 22; r++) if (!WaterCollision.isWaterTile(map[c][r])) map[c][r] = ROAD;
        }
    }

    /** {jenis, x, y, varian} */
    private static final int[][] PROPS = {
        // pagar utara (celah di tengah buat jalan)
        {Village.K_FENCE_H, 432, 530, 0}, {Village.K_FENCE_H, 624, 530, 1},
        {Village.K_FENCE_H, 912, 530, 2}, {Village.K_FENCE_H, 1104, 530, 3},
        // lampu jalan
        {Village.K_LAMPPOST, 762, 790, 0}, {Village.K_LAMPPOST, 934, 790, 0},
        {Village.K_LAMPPOST, 576, 1090, 0}, {Village.K_LAMPPOST, 1150, 1090, 0},
        {Village.K_LAMPPOST, 762, 1230, 0}, {Village.K_LAMPPOST, 934, 1230, 0},
        // satu toko
        {Village.K_STALL, 1262, 790, 1}, {Village.K_CRATES, 1240, 900, 1},
        // bunga
        {Village.K_FLOWERS, 528, 960, 0}, {Village.K_FLOWERS, 690, 900, 1}, {Village.K_FLOWERS, 990, 930, 2},
        {Village.K_FLOWERS, 1240, 960, 1}, {Village.K_FLOWERS, 640, 1160, 2}, {Village.K_FLOWERS, 1000, 1160, 0},
        {Village.K_FLOWERS, 700, 700, 0}, {Village.K_FLOWERS, 950, 690, 1},
    };

    /** pohon bawaan game (tile 5): {x, y} gambar 200 x 200; kaki batang ada di (x + 100, y + 155) */
    private static final int[][] TREES = {
        {420, 610}, {540, 660}, {440, 770}, {580, 800},
        {480, 360}, {1040, 360}, {1400, 600},
    };

    /** Daftarkan gambar + collision hiasan base, kembalikan entri worldObjects-nya. */
    static List<int[]> build(GamePanel gp, TileM tm) {
        List<int[]> out = new ArrayList<>();
        int ts = gp.tileSize, slot = FIRST_TILE;
        for (int[] p : PROPS) {
            VillageArt.Spec sp = VillageArt.spec(p[0]);
            tm.tile[slot] = new Tile();
            boolean pagar = p[0] == Village.K_FENCE_H;
            tm.tile[slot].image = pagar ? fence(p[3]) : VillageArt.get().image(p[0], p[3]);
            out.add(new int[] {p[1], p[2], sp.wt * ts, sp.ht * ts, slot, sp.flat ? 1 : 0, 0});
            if (pagar) gp.objCol.add(p[1], p[2] + 72, sp.wt * ts, 12);
            else for (float[] s : sp.solids) {
                gp.objCol.add(p[1] + Math.round(s[0] * ts), p[2] + Math.round(s[1] * ts),
                        Math.round(s[2] * ts), Math.round(s[3] * ts));
            }
            slot++;
        }
        for (int[] t : TREES) {
            out.add(new int[] {t[0], t[1], 200, 200, 5, 0, 1});
            gp.objCol.add(t[0] + 84, t[1] + 134, 32, 22);
        }
        return out;
    }

    // ------------------------------------------------------------------ pagar kayu: material PBR prosedural

    /** 64 x 32 piksel seni. Bentuk = peta tinggi; serat kayu = noise; lalu diterangi dari kiri atas. */
    private static BufferedImage fence(int seed) {
        final int w = 64, h = 32;
        float[] z = new float[w * h];       // 0 = kosong
        boolean[] post = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int u = x % 16 - 5, i = y * w + x;                 // tiang lebar 6, tiap 16 piksel
                int top = 6 + (u == 0 || u == 5 ? 2 : u == 1 || u == 4 ? 1 : 0);     // ujung tiang runcing tumpul
                if (u >= 0 && u < 6 && y >= top && y < 29) {
                    z[i] = 3f + 2f * (float) Math.sin((u + 0.5) / 6 * Math.PI);
                    post[i] = true;
                } else if ((y >= 12 && y < 16) || (y >= 20 && y < 24)) {
                    z[i] = 1f + 1.4f * (float) Math.sin(((y % 4) + 0.5) / 4 * Math.PI);
                }
            }
        }
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (z[i] == 0) {
                    boolean edge = at(z, x - 1, y) > 0 || at(z, x + 1, y) > 0 || at(z, x, y - 1) > 0 || at(z, x, y + 1) > 0;
                    if (edge) img.setRGB(x, y, 0xFF2A160C);
                    else if (y >= 28 && x % 16 >= 4 && x % 16 < 14) img.setRGB(x, y, 0x50000000);   // bayangan di tanah
                    continue;
                }
                boolean p = post[i];
                // serat: noise ditarik searah kayu (tiang tegak, palang mendatar)
                float gx = p ? x * 0.9f : x * 0.14f, gy = p ? y * 0.14f : y * 0.9f;
                float grain = noise(gx + seed * 19, gy), fine = noise(gx * 2.3f, gy * 2.3f + seed * 7);
                float ring = (float) Math.abs(Math.sin(grain * 11));
                float nx = (height(z, x - 1, y, z[i]) - height(z, x + 1, y, z[i])) * 0.45f
                         + (p ? (noise(gx - 0.5f, gy) - noise(gx + 0.5f, gy)) * 0.7f : 0);
                float ny = (height(z, x, y - 1, z[i]) - height(z, x, y + 1, z[i])) * 0.45f
                         + (p ? 0 : (noise(gx, gy - 0.5f) - noise(gx, gy + 0.5f)) * 0.7f);
                float len = (float) Math.sqrt(nx * nx + ny * ny + 1);
                float diff = Math.max(0, (-0.5f * nx - 0.6f * ny + 0.62f) / len);
                float ao = !p && (at(post, x - 1, y) || at(post, x + 1, y)) ? 0.65f : 1f;        // palang terhalang tiang
                if (y > 25) ao *= 0.8f;
                float light = (0.45f + 0.85f * diff) * ao * (0.82f + 0.22f * ring + 0.14f * fine);
                light = Math.round(light * 10) / 10f;                                            // bertingkat ala pixel art
                float spec = diff > 0.9f && fine > 0.55f ? 40 : 0;
                int r = Math.min(255, (int) (150 * light + spec)), g = Math.min(255, (int) (100 * light + spec * 0.8f)),
                    b = Math.min(255, (int) (58 * light + spec * 0.5f));
                img.setRGB(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }
        return img;
    }

    private static float at(float[] z, int x, int y) { return x < 0 || y < 0 || x >= 64 || y >= 32 ? 0 : z[y * 64 + x]; }

    private static boolean at(boolean[] m, int x, int y) { return x >= 0 && y >= 0 && x < 64 && y < 32 && m[y * 64 + x]; }

    private static float height(float[] z, int x, int y, float self) {
        if (x < 0 || x >= 64) return self;                 // sambungan antar potongan pagar tetap rata
        float v = at(z, x, y);
        return v == 0 ? self - 1.5f : v;
    }

    private static float noise(float x, float y) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float tx = x - x0, ty = y - y0;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        float top = rnd(x0, y0) + (rnd(x0 + 1, y0) - rnd(x0, y0)) * tx;
        float bot = rnd(x0, y0 + 1) + (rnd(x0 + 1, y0 + 1) - rnd(x0, y0 + 1)) * tx;
        return top + (bot - top) * ty;
    }

    private static float rnd(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xFFFF) / 65535f;
    }
}
