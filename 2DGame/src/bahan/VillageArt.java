package bahan;

import java.awt.image.BufferedImage;
import java.util.Random;

import bahan.Sprite3D.Tex;

/**
 * Gambar semua bangunan dan perabot desa ({@link Village}). Sama seperti {@link CastleArt}: tiap benda dirakit jadi model 3D kecil
 * lalu dipotret oleh {@link Sprite3D} (kamera oblique, bayangan + ambient occlusion). 16 piksel seni = 1 tile, diperbesar {@link #Z}x.
 * Lahan pertanian, bunga, dan tanah jalan digambar rata (Java2D) karena memang cuma lantai.
 *
 * Ukuran gambar + kotak collision tiap jenis ada di {@link #spec(int)} (tidak perlu membuat gambarnya), jadi
 * {@link Village} bisa menghitung layout dan collision tanpa memuat sprite. Dimensi di spec HARUS cocok dengan builder di bawah.
 */
public final class VillageArt {

    public static final int Z = 3;

    // ------------------------------------------------------------------ palet
    private static final int WOOD = 0x8A5A2B, WOOD_D = 0x5B3818, WOOD_HI = 0xB07A43, WOOD_GREY = 0x8C7A62;
    private static final int IRON = 0x3A3D44, STEEL = 0xC9D0D8, GOLD = 0xE9BA3B, GOLD_D = 0xA9771B;
    private static final int GLOW = 0xFFD27A, GLOW_HI = 0xFFF4C8, WIN = 0x1D2536;
    private static final int ST = 0xA9A294, ST_LT = 0xC9C2B2, ST_DK = 0x7C766A;
    private static final int LEAF = 0x4A9A3C, LEAF_D = 0x2F6B2A;
    private static final int HAY = 0xD8B24A, HAY_D = 0xA98529;

    // ================================================================== spec: ukuran gambar + kotak solid (tidak butuh gambar)

    /** Ukuran gambar (tile), jumlah variasi, apakah lantai (digambar rata), dan kotak solid {x, y, w, h} (tile, relatif pojok kiri-atas gambar). */
    public static final class Spec {
        public final int wt, ht, nv;
        public final boolean flat;
        public final float[][] solids;
        Spec(int wt, int ht, int nv, boolean flat, float[][] solids) { this.wt = wt; this.ht = ht; this.nv = nv; this.flat = flat; this.solids = solids; }
    }

    private static final Spec[] SPECS = new Spec[128];

    private static void spec(int kind, int wt, int ht, int nv, boolean flat, float[]... solids) {
        SPECS[kind] = new Spec(wt, ht, nv, flat, solids);
    }

    /** Kotak solid dari koordinat seni: lebar x0..x1, kedalaman z0..z1 (z kecil = depan), base = baris tanah (z = 0). Satuan hasil: tile. */
    private static float[] fp(double base, double x0, double x1, double z0, double z1) {
        double k = Sprite3D.K;
        return new float[] {(float) (x0 / 16), (float) ((base - k * z1) / 16), (float) ((x1 - x0) / 16), (float) (k * (z1 - z0) / 16)};
    }

    public static Spec spec(int kind) { return kind >= 0 && kind < SPECS.length ? SPECS[kind] : null; }

    static {
        spec(Village.K_COTTAGE, 6, 6, 6, false, fp(90, 12, 84, 0, 34));
        spec(Village.K_LONGHOUSE, 8, 6, 2, false, fp(90, 10, 118, 0, 34));
        spec(Village.K_INN, 9, 8, 1, false, fp(122, 12, 132, 0, 44));
        spec(Village.K_BARN, 8, 7, 1, false, fp(106, 10, 118, 0, 46));
        spec(Village.K_WINDMILL, 7, 10, 1, false, fp(152, 32, 80, 0, 48));
        spec(Village.K_WELL, 3, 3, 1, false, fp(44, 9, 39, 3, 29));
        spec(Village.K_HAYSTACK, 3, 3, 2, false, fp(44, 8, 40, 0, 26));
        spec(Village.K_FENCE_H, 4, 2, 1, false, fp(28, 0, 64, 0, 3));
        spec(Village.K_FENCE_V, 1, 4, 1, false, fp(60, 6, 9.5, 0, 64));
        spec(Village.K_FIELD, 8, 4, 4, true);
        spec(Village.K_SCARECROW, 2, 3, 1, false, fp(44, 12, 20, 6, 14));
        spec(Village.K_LOGCABIN, 6, 5, 2, false, fp(74, 12, 84, 0, 34));
        spec(Village.K_LOGPILE, 3, 2, 1, false, fp(28, 4, 44, 0, 18));
        spec(Village.K_TENT, 4, 4, 3, false, fp(58, 6, 58, 0, 34));
        spec(Village.K_WATCHTOWER, 4, 8, 1, false, fp(120, 10, 14, 2, 6), fp(120, 50, 54, 2, 6), fp(120, 10, 14, 22, 26), fp(120, 50, 54, 22, 26));
        spec(Village.K_PALISADE, 4, 3, 1, false, fp(44, 1, 63, 1, 9));
        spec(Village.K_FISHHUT, 5, 5, 2, false, fp(74, 12, 68, 0, 30));
        spec(Village.K_DRYRACK, 3, 3, 1, false, fp(44, 4, 44, 3, 8));
        spec(Village.K_BOAT, 4, 3, 2, false, fp(42, 6, 58, 3, 26));
        spec(Village.K_MINE, 6, 5, 1, false, fp(74, 6, 90, 0, 40));
        spec(Village.K_ORECART, 3, 2, 1, false, fp(28, 6, 40, 3, 17));
        spec(Village.K_ROCKPILE, 3, 2, 2, false, fp(28, 4, 40, 3, 20));
        spec(Village.K_HIVE, 2, 2, 2, false, fp(28, 2, 30, 3, 15));
        spec(Village.K_LAMPPOST, 1, 3, 1, false, fp(44, 6, 10, 6, 10));
        spec(Village.K_CAMPFIRE, 2, 2, 1, false, fp(28, 6, 26, 4, 16));
        spec(Village.K_APPLETREE, 4, 5, 3, false, fp(70, 28, 36, 12, 20));
        spec(Village.K_FLOWERS, 2, 2, 3, true);
        spec(Village.K_DIRT, 3, 3, 3, true);
        spec(Village.K_SIGNPOST, 2, 3, 1, false, fp(44, 13, 19, 5, 11));
        spec(Village.K_STALL, 4, 4, 4, false, fp(58, 3, 61, 3, 18));
        spec(Village.K_CRATES, 2, 2, 2, false, fp(27, 2, 30, 2, 16));
        spec(Village.K_CHAPEL, 6, 8, 1, false, fp(122, 16, 80, -8, 46));
    }

    // ================================================================== registri gambar

    private final BufferedImage[][] imgs = new BufferedImage[128][];

    public VillageArt() {
        imgs[Village.K_COTTAGE] = variants(Village.K_COTTAGE, this::cottage);
        imgs[Village.K_LONGHOUSE] = variants(Village.K_LONGHOUSE, this::longhouse);
        imgs[Village.K_INN] = variants(Village.K_INN, v -> inn());
        imgs[Village.K_BARN] = variants(Village.K_BARN, v -> barn());
        imgs[Village.K_WINDMILL] = variants(Village.K_WINDMILL, v -> windmill());
        imgs[Village.K_WELL] = variants(Village.K_WELL, v -> well());
        imgs[Village.K_HAYSTACK] = variants(Village.K_HAYSTACK, this::haystack);
        imgs[Village.K_FENCE_H] = variants(Village.K_FENCE_H, v -> fenceH());
        imgs[Village.K_FENCE_V] = variants(Village.K_FENCE_V, v -> fenceV());
        imgs[Village.K_FIELD] = variants(Village.K_FIELD, this::field);
        imgs[Village.K_SCARECROW] = variants(Village.K_SCARECROW, v -> scarecrow());
        imgs[Village.K_LOGCABIN] = variants(Village.K_LOGCABIN, this::logcabin);
        imgs[Village.K_LOGPILE] = variants(Village.K_LOGPILE, v -> logpile());
        imgs[Village.K_TENT] = variants(Village.K_TENT, this::tent);
        imgs[Village.K_WATCHTOWER] = variants(Village.K_WATCHTOWER, v -> watchtower());
        imgs[Village.K_PALISADE] = variants(Village.K_PALISADE, v -> palisade());
        imgs[Village.K_FISHHUT] = variants(Village.K_FISHHUT, this::fishhut);
        imgs[Village.K_DRYRACK] = variants(Village.K_DRYRACK, v -> dryrack());
        imgs[Village.K_BOAT] = variants(Village.K_BOAT, this::boat);
        imgs[Village.K_MINE] = variants(Village.K_MINE, v -> mine());
        imgs[Village.K_ORECART] = variants(Village.K_ORECART, v -> orecart());
        imgs[Village.K_ROCKPILE] = variants(Village.K_ROCKPILE, this::rockpile);
        imgs[Village.K_HIVE] = variants(Village.K_HIVE, this::hive);
        imgs[Village.K_LAMPPOST] = variants(Village.K_LAMPPOST, v -> lamppost());
        imgs[Village.K_CAMPFIRE] = variants(Village.K_CAMPFIRE, v -> campfire());
        imgs[Village.K_APPLETREE] = variants(Village.K_APPLETREE, this::appletree);
        imgs[Village.K_FLOWERS] = variants(Village.K_FLOWERS, this::flowers);
        imgs[Village.K_DIRT] = variants(Village.K_DIRT, this::dirt);
        imgs[Village.K_SIGNPOST] = variants(Village.K_SIGNPOST, v -> signpost());
        imgs[Village.K_STALL] = variants(Village.K_STALL, this::stall);
        imgs[Village.K_CRATES] = variants(Village.K_CRATES, this::crates);
        imgs[Village.K_CHAPEL] = variants(Village.K_CHAPEL, v -> chapel());
    }

    private interface Maker { BufferedImage make(int v); }

    private static BufferedImage[] variants(int kind, Maker m) {
        BufferedImage[] out = new BufferedImage[SPECS[kind].nv];
        for (int v = 0; v < out.length; v++) out[v] = m.make(v);
        return out;
    }

    public BufferedImage image(int kind, int variant) {
        if (kind < 0 || kind >= imgs.length || imgs[kind] == null) return null;
        return imgs[kind][Math.floorMod(variant, imgs[kind].length)];
    }

    // ---- dibangun di thread latar supaya start game tidak tertahan; yang butuh gambar menunggu lewat get()
    private static volatile VillageArt instance;

    public static VillageArt get() {
        VillageArt a = instance;
        if (a == null) {
            synchronized (VillageArt.class) {
                if (instance == null) instance = new VillageArt();
                a = instance;
            }
        }
        return a;
    }

    /** Mulai membuat semua gambar di thread latar (aman dipanggil berulang). */
    public static void prewarm() {
        if (instance != null) return;
        Thread t = new Thread(VillageArt::get, "village-art");
        t.setDaemon(true);
        t.start();
    }

    // ================================================================== bahan tekstur

    private static int emit(int rgb) { return (Sprite3D.EMIT << 24) | (rgb & 0xFFFFFF); }

    private static int mul(int c, double f) { return Sprite3D.mul(c, f); }

    private static Tex solid(int rgb) { final int c = 0xFF000000 | rgb; return h -> c; }

    private static Tex wood(int base, int seed) { return h -> Sprite3D.planks(h.u, h.v, 0xFF000000 | base, seed, 5); }

    private static Tex stone(int base, int seed) {
        return h -> {
            int c = Sprite3D.brick(h.u, h.v, 0xFF000000 | base, seed, 11, 6);
            if (h.py < 14 && h.ny < 0.8) c = mul(c, 0.78 + 0.22 * Math.max(0, h.py) / 14);
            return c;
        };
    }

    private static Tex plaster(int base, int seed) {
        return h -> {
            double n = Sprite3D.noise(h.u * 0.22, h.v * 0.22, seed);
            int c = mul(0xFF000000 | base, 0.93 + 0.14 * n);
            if (h.py < 9 && h.ny < 0.8) c = mul(c, 0.82 + 0.18 * Math.max(0, h.py) / 9);   // tanah memercik ke dinding bawah
            return c;
        };
    }

    private static Tex logs(int base, int seed) {
        return h -> {
            double row = Math.floor(h.v / 5.0), fv = h.v - row * 5.0;
            double var = (Sprite3D.rnd((int) row, 3, seed) - 0.5) * 0.22;
            double shade = fv < 0.9 ? 0.58 : fv > 3.9 ? 1.14 : 1.0;
            return mul(0xFF000000 | base, (1 + var) * shade * (0.95 + 0.08 * Math.sin(h.u * 0.8 + row * 2.1)));
        };
    }

    /** Atap: 0 jerami, 1 genteng, 2 sirap batu (slate), 3 sirap kayu, 4 berlumut. */
    private static Tex roof(int kind, int rgb, int seed) {
        switch (kind) {
            case 0: return h -> {
                double n = Sprite3D.noise(h.u * 0.55, h.v * 1.9, seed);
                double band = ((int) Math.floor(h.v / 6.0) & 1) == 0 ? 1.0 : 0.9;
                double end = (h.v % 6.0) < 1.0 ? 0.78 : 1.0;
                return mul(0xFF000000 | rgb, (0.76 + 0.42 * n) * band * end);
            };
            case 1: return h -> Sprite3D.shingles(h.u, h.v, 0xFF000000 | rgb, seed, 8, 5);
            case 2: return h -> Sprite3D.shingles(h.u, h.v, 0xFF000000 | rgb, seed, 6, 4);
            case 3: return h -> Sprite3D.shingles(h.u, h.v, 0xFF000000 | rgb, seed, 5, 6);
            default: return h -> {
                int c = Sprite3D.shingles(h.u, h.v, 0xFF000000 | rgb, seed, 7, 5);
                double m = Sprite3D.noise(h.u * 0.16, h.v * 0.16, seed + 5);
                return m > 0.66 ? Sprite3D.mix(c, 0xFF000000 | 0x5E8F3E, Math.min(0.45, (m - 0.66) * 2.2)) : c;
            };
        }
    }

    private static Tex layer(Tex base, Tex... over) {
        return h -> {
            for (Tex o : over) { int c = o.at(h); if (c != 0) return c; }
            return base.at(h);
        };
    }

    /** Pintu di muka depan: pusat cx, lebar w, tinggi hh. arch = ujung atas melengkung. */
    private static Tex door(double cx, double w, double hh, int rgb, int frame, boolean arch) {
        return h -> {
            if (h.nz > -0.5) return 0;
            double x = h.px - cx, y = h.py, hw = w / 2;
            boolean in = Math.abs(x) <= hw && y >= 0 && y <= hh;
            boolean fr = Math.abs(x) <= hw + 1.4 && y >= 0 && y <= hh + 1.4;
            if (arch) {
                double ay = y - (hh - hw);
                if (ay > 0) { in = Math.abs(x) <= hw && x * x + ay * ay <= hw * hw; double fw = hw + 1.4; fr = x * x + ay * ay <= fw * fw && Math.abs(x) <= fw; }
            }
            if (in) {
                int c = Sprite3D.planks(h.u, h.v, 0xFF000000 | rgb, 77, 3);
                double sh = (hh - y) < 2 ? 0.62 : 1.0;
                if (Math.abs(x) > hw - 1.1) sh *= 0.78;
                if (x > hw - 3.2 && x < hw - 1.9 && Math.abs(y - hh * 0.42) < 0.8) return mul(0xFF000000 | GOLD, 1.0);
                return mul(c, sh);
            }
            return fr ? mul(0xFF000000 | frame, x > 0 ? 0.88 : 1.0) : 0;
        };
    }

    private static Tex window(double cx, double cy, double w, double hh, boolean glow, int frame) {
        return h -> {
            if (h.nz > -0.5) return 0;
            double x = h.px - cx, y = h.py - cy, hw = w / 2, hhh = hh / 2;
            if (Math.abs(x) <= hw && Math.abs(y) <= hhh) {
                if (Math.abs(x) < 0.6 || Math.abs(y) < 0.6) return mul(0xFF000000 | frame, 0.9);
                return glow ? emit(y > 0 ? GLOW_HI : GLOW) : mul(0xFF000000 | WIN, 1.0);
            }
            if (Math.abs(x) <= hw + 1.3 && Math.abs(y) <= hhh + 1.3) return mul(0xFF000000 | frame, y < -hhh ? 0.78 : 1.0);
            return 0;
        };
    }

    /** Balok kayu penyangga bergaya rumah tudor: tiang di tepi + tiap sepertiga lebar, dan balok mendatar. */
    private static Tex beams(double x0, double x1, double wallH, int rgb) {
        return h -> {
            if (h.nz > -0.5) return 0;
            double x = h.px, y = h.py, seg = (x1 - x0) / 3.0;
            boolean b = x < x0 + 2 || x > x1 - 2 || y > wallH - 2.4 || (y > wallH * 0.5 - 1 && y < wallH * 0.5 + 0.6 && wallH > 38)
                    || Math.abs(((x - x0) % seg)) < 1.0 || Math.abs(((x - x0) % seg) - seg) < 1.0;
            return b ? mul(0xFF000000 | rgb, 0.92 + 0.12 * Math.sin(h.v * 0.6)) : 0;
        };
    }

    private static void foundation(Sprite3D s, double x0, double x1, double zd, int seed) {
        s.box(x0 - 0.8, 0, -0.8, x1 + 0.8, 4, zd + 0.8).tex(stone(ST, seed));
    }

    private static void chimney(Sprite3D s, double cx, double z, double yTop, int seed) {
        s.box(cx - 4, yTop - 22, z, cx + 4, yTop, z + 8).tex(stone(0xB5ADA0, seed));
        s.box(cx - 5, yTop, z - 1, cx + 5, yTop + 2.4, z + 9).tex(stone(ST_LT, seed + 1));
    }

    private static void barrel(Sprite3D s, double cx, double cz, double r, double y0, double hh) {
        Tex wd = h -> Sprite3D.planks(h.u, h.v, 0xFF000000 | WOOD, 140, 4);
        s.frustum(cx, cz, r * 0.86, r, y0, y0 + hh * 0.5).tex(wd);
        s.frustum(cx, cz, r, r * 0.86, y0 + hh * 0.5, y0 + hh).tex(wd);
        s.frustum(cx, cz, r * 0.82, r * 0.82, y0 + hh - 0.1, y0 + hh).tex(h -> mul(0xFF000000 | WOOD_D, 1.1));
        for (double f : new double[] {0.16, 0.84}) s.frustum(cx, cz, r * 0.95 + 0.3, r * 0.95 + 0.3, y0 + hh * f - 0.8, y0 + hh * f + 0.8).color(IRON);
    }

    private static void crate(Sprite3D s, double x, double z, double sz, double y0, int seed) {
        Tex t = h -> {
            int c = Sprite3D.planks(h.u + 3, h.v, 0xFF000000 | WOOD_HI, seed, 6);
            double u = h.u - x, v = h.v - y0;
            if (h.nz < -0.5 && (Math.abs(u - v) < 1.2 || Math.abs(u + v - sz) < 1.2)) c = mul(0xFF000000 | WOOD_D, 1.0);
            if (h.nz < -0.5 && (u < 1.4 || u > sz - 1.4 || v < 1.4 || v > sz - 1.4)) c = mul(0xFF000000 | WOOD_D, 1.15);
            return c;
        };
        s.box(x, y0, z, x + sz, y0 + sz, z + sz).tex(t);
    }

    private static Sprite3D canvas(int w, int h, double base, double ao) {
        Sprite3D s = new Sprite3D(w, h, base);
        s.aoRange = ao;
        s.floor(-8, w + 8, -20, 40);
        return s;
    }

    // ================================================================== rumah biasa 96 x 96 (6 x 6 tile)

    private BufferedImage cottage(int v) {
        // dinding, jenis atap, warna atap, pintu, bingkai
        int[][] pal = {
            {0xE9DDBF, 0, 0xC8A24A, 0x7A4A22, 0x5B3818},
            {0xF1ECE0, 1, 0xB5472F, 0x3F6A9A, 0x5B3818},
            {0x9C968A, 2, 0x56667A, 0x5B3818, 0xC9C2B2},
            {0xEBD9A0, 3, 0x6E4B2D, 0x2F7A4C, 0x5B3818},
            {0xB4694F, 2, 0x474E5C, 0x7A4A22, 0xDDD5C3},
            {0xC9D8B8, 0, 0xB89B54, 0xA04030, 0x5B3818},
        };
        int[] p = pal[v % pal.length];
        boolean stoneWall = v == 2 || v == 4;
        Sprite3D s = canvas(96, 96, 90, 9);
        double x0 = 12, x1 = 84, zd = 34, wh = 30;
        foundation(s, x0, x1, zd, 200 + v);
        Tex wall = stoneWall ? stone(p[0], 210 + v) : plaster(p[0], 210 + v);
        Tex front = layer(wall, door(48, 11, 21, p[3], p[4], false), window(28, 17, 11, 12, true, p[4]), window(68, 17, 11, 12, true, p[4]),
                stoneWall ? h -> 0 : beams(x0, x1, wh, WOOD_D));
        s.box(x0, 4, 0, x1, wh, zd).tex(front);
        s.gable(x0 - 5, x1 + 5, -6, zd + 6, wh, wh + 24, true).tex(roof(p[1], p[2], 220 + v));
        chimney(s, x0 + 14, zd * 0.52, wh + 30, 230 + v);
        s.box(41, 0, -5, 55, 2.5, 0).tex(stone(ST_LT, 240));   // anak tangga
        if (v % 2 == 0) { s.box(20, 7, -2.6, 36, 10, -0.2).tex(wood(WOOD, 241)); s.ball(24, 11.5, -1.6, 1.6).color(0xE0526A); s.ball(30, 11.5, -1.6, 1.6).color(0xF2D04A); }   // kotak bunga
        return s.render(Z);
    }

    // ================================================================== rumah panjang 128 x 96 (8 x 6 tile)

    private BufferedImage longhouse(int v) {
        Sprite3D s = canvas(128, 96, 90, 9);
        double x0 = 10, x1 = 118, zd = 34, wh = 28;
        int wallC = v == 0 ? 0xE2D2A8 : 0xC7B491;
        foundation(s, x0, x1, zd, 250 + v);
        Tex front = layer(plaster(wallC, 251 + v), door(40, 11, 20, 0x7A4A22, WOOD_D, false), door(90, 11, 20, 0x7A4A22, WOOD_D, false),
                window(20, 16, 10, 11, true, WOOD_D), window(65, 16, 10, 11, true, WOOD_D), window(108, 16, 10, 11, true, WOOD_D), beams(x0, x1, wh, WOOD_D));
        s.box(x0, 4, 0, x1, wh, zd).tex(front);
        s.gable(x0 - 5, x1 + 5, -6, zd + 6, wh, wh + 22, true).tex(v == 0 ? roof(0, 0xC8A24A, 252) : roof(1, 0xA84432, 253));
        chimney(s, x0 + 24, zd * 0.5, wh + 27, 254);
        chimney(s, x1 - 24, zd * 0.5, wh + 27, 255);
        barrel(s, 120, -2, 5, 0, 12);
        return s.render(Z);
    }

    // ================================================================== penginapan 144 x 128 (9 x 8 tile)

    private BufferedImage inn() {
        Sprite3D s = canvas(144, 128, 122, 10);
        double x0 = 12, x1 = 132, zd = 44, wh = 52;
        foundation(s, x0, x1, zd, 260);
        Tex front = layer(plaster(0xEFE3C6, 261), door(72, 15, 27, 0x6B3F1E, WOOD_D, true),
                window(30, 18, 11, 13, true, WOOD_D), window(114, 18, 11, 13, true, WOOD_D),
                window(24, 40, 10, 13, true, WOOD_D), window(60, 40, 10, 13, true, WOOD_D), window(84, 40, 10, 13, true, WOOD_D), window(120, 40, 10, 13, true, WOOD_D),
                beams(x0, x1, wh, WOOD_D));
        s.box(x0, 4, 0, x1, wh, zd).tex(front);
        s.box(x0 - 2, wh - 6, -2, x1 + 2, wh - 3, zd + 2).tex(wood(WOOD_D, 262));   // balok lantai atas
        s.gable(x0 - 6, x1 + 6, -7, zd + 7, wh, wh + 32, true).tex(roof(1, 0x9C3B2C, 263));
        chimney(s, 36, zd * 0.5, wh + 38, 264);
        chimney(s, 108, zd * 0.5, wh + 38, 265);
        // kanopi pintu + papan nama
        s.gable(60, 84, -9, 2, 30, 38, true).tex(roof(3, 0x5E3E24, 266));
        s.box(60.5, 0, -8.6, 62, 30, -7.2).tex(wood(WOOD_D, 267));
        s.box(82, 0, -8.6, 83.5, 30, -7.2).tex(wood(WOOD_D, 268));
        s.box(96, 40, -9, 97.4, 52, -7.6).tex(wood(WOOD_D, 269));
        s.box(97, 47, -10, 124, 50, -8.8).color(IRON);
        s.box(104, 36, -11, 124, 47, -9.6).tex(h -> {
            if (h.nz > -0.5) return mul(0xFF000000 | WOOD_D, 0.9);
            double cx = h.px - 114, cy = h.py - 41.5;
            if (cx * cx + cy * cy < 11) return mul(0xFF000000 | GOLD, 1.0);   // lambang emas
            return mul(0xFF000000 | 0x3C5E8C, 0.95);
        });
        barrel(s, 8, -3, 6, 0, 16);
        barrel(s, 20, -6, 5.5, 0, 14);
        s.glow(72, 22, -6, 14, 0x55FFD27A);
        return s.render(Z);
    }

    // ================================================================== lumbung 128 x 112 (8 x 7 tile)

    private BufferedImage barn() {
        Sprite3D s = canvas(128, 112, 106, 10);
        double x0 = 10, x1 = 118, zd = 46, wh = 36;
        s.box(x0 - 1, 0, -1, x1 + 1, 4, zd + 1).tex(stone(ST_DK, 270));
        final int red = 0xA8382B;
        Tex planks = h -> Sprite3D.planks(h.u, h.v, 0xFF000000 | red, 271, 6);
        Tex bigDoor = h -> {
            if (h.nz > -0.5) return 0;
            double x = h.px - 64, y = h.py;
            if (Math.abs(x) <= 17 && y >= 0 && y <= 30) {
                boolean frame = Math.abs(x) > 15.2 || y > 28.2 || Math.abs(x) < 0.9;
                boolean cross = Math.abs(Math.abs(x) - ((30 - y) * 0.5)) < 1.2 && Math.abs(x) <= 15;
                if (frame || cross) return mul(0xFFEFE6D2, 0.96);
                return mul(0xFF000000 | 0x8E2A20, 0.9 + 0.1 * Math.sin(h.u * 1.3));
            }
            if (Math.abs(x) <= 18.4 && y <= 31.4) return mul(0xFFEFE6D2, 0.9);
            // jendela loteng jerami
            double lx = h.px - 64, ly = h.py - 46;
            if (Math.abs(lx) <= 7 && Math.abs(ly) <= 6) return Math.abs(lx) > 5.4 || Math.abs(ly) > 4.6 ? mul(0xFFEFE6D2, 0.95) : mul(0xFF000000 | HAY, 0.85 + 0.15 * Math.sin(lx * 2));
            return 0;
        };
        s.box(x0, 4, 0, x1, wh, zd).tex(layer(planks, bigDoor));
        s.gable(x0 - 4, x1 + 4, -6, zd + 6, wh, wh + 34, true).tex(roof(3, 0x5A4636, 272));
        // lorong loteng + katrol
        s.box(60, wh + 26, -9, 68, wh + 29, -2).tex(wood(WOOD_D, 273));
        s.box(63, wh + 20, -8, 65, wh + 26, -6).tex(wood(WOOD_D, 274));
        // tumpukan jerami di samping
        s.frustum(124, 6, 10, 8, 0, 14).tex(h -> mul(0xFF000000 | HAY, 0.9 + 0.12 * Math.sin(h.u * 1.4 + h.py * 0.6)));
        s.cone(124, 6, 8, 14, 24).tex(h -> mul(0xFF000000 | HAY_D, 0.95 + 0.1 * Math.sin(h.u * 1.8)));
        crate(s, 2, -5, 9, 0, 275);
        return s.render(Z);
    }

    // ================================================================== kincir angin 112 x 160 (7 x 10 tile)

    private BufferedImage windmill() {
        Sprite3D s = canvas(112, 160, 152, 12);
        final double cx = 56, cz = 24;
        s.frustum(cx, cz, 28, 28, 0, 6).tex(stone(ST, 280));
        s.frustum(cx, cz, 24, 16, 6, 74).tex(h -> {
            int c = Sprite3D.mix(0xFF000000 | 0xEDE2C8, 0xFF000000 | 0xD9CBA8, 0.5 + 0.5 * Math.sin(h.u * 0.35));
            if (h.nz < -0.5) {
                double x = h.px - cx;
                if (Math.abs(x) <= 6 && h.py <= 20) return mul(0xFF000000 | 0x6B3F1E, 1.0 - (Math.abs(x) > 4.6 ? 0.2 : 0));
                if (Math.abs(x) <= 7.4 && h.py <= 21.4) return mul(0xFF000000 | WOOD_D, 1.0);
                if (Math.abs(x - 0) <= 3 && Math.abs(h.py - 42) <= 4) return emit(GLOW);
            }
            if (h.py > 8 && h.py < 11) return mul(c, 0.8);
            return mul(c, 0.9 + 0.1 * Math.sin(h.py * 0.5));
        });
        s.frustum(cx, cz, 18.5, 18.5, 70, 76).tex(wood(WOOD_D, 281));
        s.cone(cx, cz, 20, 76, 104).tex(roof(3, 0x6B3F2A, 282));
        s.ball(cx, 106, cz, 2.2).color(GOLD).metal(0.8);
        // poros + bilah layar (silang)
        final double hx = cx, hy = 80, hz = 2.5;
        s.ball(hx, hy, hz, 5).tex(solid(WOOD_D));
        Tex lattice = h -> {
            boolean bar = (h.u % 5.0) < 1.1 || (h.v % 5.0) < 1.1;
            return bar ? mul(0xFF000000 | WOOD_D, 1.0) : mul(0xFFEADFC4, 0.95 + 0.07 * Math.sin(h.u * 0.9 + h.v * 0.5));
        };
        s.box(hx - 2.2, hy - 40, 0.2, hx + 2.2, hy + 40, 3.6).tex(wood(WOOD, 283));
        s.box(hx - 40, hy - 2.2, 0.2, hx + 40, hy + 2.2, 3.6).tex(wood(WOOD, 284));
        s.box(hx + 2.2, hy + 4, 0.0, hx + 13, hy + 38, 1.2).tex(lattice);   // atas -> kanan
        s.box(hx + 4, hy - 12.5, 0.0, hx + 38, hy - 2.2, 1.2).tex(lattice);   // kanan -> bawah
        s.box(hx - 13, hy - 38, 0.0, hx - 2.2, hy - 4, 1.2).tex(lattice);   // bawah -> kiri
        s.box(hx - 38, hy + 2.2, 0.0, hx - 4, hy + 12.5, 1.2).tex(lattice);   // kiri -> atas
        crate(s, 82, -3, 10, 0, 285);
        return s.render(Z);
    }

    // ================================================================== sumur 48 x 48 (3 x 3 tile)

    private BufferedImage well() {
        Sprite3D s = canvas(48, 48, 44, 7);
        final double cx = 24, cz = 16;
        s.frustum(cx, cz, 13.5, 14.5, 0, 12).tex(stone(ST, 290));
        s.frustum(cx, cz, 15, 15, 11, 13.2).tex(stone(ST_LT, 291));
        s.frustum(cx, cz, 10.5, 10.5, 12.4, 13.4).tex(h -> mul(0xFF000000 | 0x2E5C8C, 0.9 + 0.2 * Math.sin(h.px * 0.7 + h.pz * 0.6)));
        s.box(9, 12, 14, 12.2, 36, 17.2).tex(wood(WOOD, 292));
        s.box(35.8, 12, 14, 39, 36, 17.2).tex(wood(WOOD, 293));
        s.box(8, 34, 13.4, 40, 37.5, 17.8).tex(wood(WOOD_D, 294));
        s.gable(5, 43, 8, 25, 37.5, 46, true).tex(roof(3, 0x6E4B2D, 295));
        s.cyl(cx, 15.6, 0.5, 24, 34).color(0xD8C8A0);
        s.frustum(cx, 15.6, 3, 2.6, 18, 24).tex(wood(WOOD_HI, 296));
        return s.render(Z);
    }

    // ================================================================== tumpukan jerami 48 x 48 (3 x 3 tile)

    private BufferedImage haystack(int v) {
        Sprite3D s = canvas(48, 48, 44, 8);
        Tex hay = h -> mul(0xFF000000 | HAY, 0.88 + 0.16 * Math.sin(h.u * 1.5 + h.py * 0.55) + 0.05 * Sprite3D.noise(h.u * 0.5, h.v * 0.5, 297));
        if (v == 0) {
            s.frustum(24, 13, 16, 12, 0, 18).tex(hay);
            s.cone(24, 13, 12.5, 18, 36).tex(h -> mul(0xFF000000 | HAY_D, 0.95 + 0.12 * Math.sin(h.u * 2.1)));
            s.cyl(24, 13, 0.6, 34, 40).tex(solid(WOOD_D));
        } else {
            s.frustum(15, 14, 11, 9, 0, 13).tex(hay);
            s.cone(15, 14, 9.5, 13, 27).tex(h -> mul(0xFF000000 | HAY_D, 0.95 + 0.12 * Math.sin(h.u * 2.1)));
            s.frustum(34, 9, 7.5, 6.5, 0, 9).tex(hay);
            s.cone(34, 9, 6.8, 9, 19).tex(h -> mul(0xFF000000 | HAY_D, 0.95 + 0.12 * Math.sin(h.u * 2.1)));
            s.box(24, 0, 20, 30, 5, 24).tex(h -> mul(0xFF000000 | HAY, 0.95));   // bal
        }
        return s.render(Z);
    }

    // ================================================================== pagar 64 x 32 (4 x 2 tile) dan 16 x 64 (1 x 4 tile)

    private BufferedImage fenceH() {
        Sprite3D s = canvas(64, 32, 28, 6);
        s.box(1, 7, 0.8, 63, 9.4, 2.2).tex(wood(WOOD_HI, 300));
        s.box(1, 13, 0.8, 63, 15.4, 2.2).tex(wood(WOOD_HI, 301));
        for (double x : new double[] {1, 17, 33, 49, 60}) {
            s.box(x, 0, 0, x + 3.4, 18, 3.4).tex(wood(WOOD, 302 + (int) x));
            s.box(x - 0.3, 18, -0.3, x + 3.7, 19.4, 3.7).tex(wood(WOOD_D, 303));
        }
        return s.render(Z);
    }

    private BufferedImage fenceV() {
        Sprite3D s = canvas(16, 64, 60, 6);
        s.box(7.2, 7, 0, 8.8, 9.4, 64).tex(wood(WOOD_HI, 310));
        s.box(7.2, 13, 0, 8.8, 15.4, 64).tex(wood(WOOD_HI, 311));
        for (double z : new double[] {0, 20, 40, 60}) {
            s.box(6, 0, z, 9.4, 18, z + 3.4).tex(wood(WOOD, 312 + (int) z));
            s.box(5.7, 18, z - 0.3, 9.7, 19.4, z + 3.7).tex(wood(WOOD_D, 313));
        }
        return s.render(Z);
    }

    // ================================================================== lahan pertanian (rata) 128 x 64 art px (8 x 4 tile)

    private BufferedImage field(int v) {
        int W = 128, H = 64;
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Random rnd = new Random(900 + v);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                // tepi bergelombang: elips + noise supaya tidak kotak-kotak
                double nx = (x - W / 2.0 + 0.5) / (W / 2.0), ny = (y - H / 2.0 + 0.5) / (H / 2.0);
                double d = Math.pow(Math.abs(nx), 6) + Math.pow(Math.abs(ny), 6);
                double edge = 1.0 + 0.06 * (Sprite3D.noise(x * 0.18, y * 0.18, 901 + v) - 0.5) * 6;
                if (d > edge) continue;
                int row = (y / 8) & 1;
                int base = row == 0 ? 0x7A5230 : 0x6B4527;
                double n = Sprite3D.noise(x * 0.5, y * 0.5, 902);
                int c = mul(0xFF000000 | base, 0.88 + 0.22 * n);
                if (d > edge * 0.80) c = Sprite3D.mix(c, 0xFF000000 | 0x4F6B30, Math.min(1, (d / edge - 0.80) * 4.5) * 0.7);   // tepi berumput
                im.setRGB(x, y, c);
            }
        }
        int[][] pal = {{0xD8B848, 0xF2DA7C}, {0x6FAE4E, 0xA6D77A}, {0x4F9E3A, 0xE08A2E}, {0xD9822B, 0x4F9E3A}};
        int[] cr = pal[v % pal.length];
        for (int ry = 4; ry < H - 3; ry += 8) {
            for (int rx = 6; rx < W - 4; rx += 6) {
                if (im.getRGB(rx, ry) >>> 24 == 0 || im.getRGB(rx + 2, ry) >>> 24 == 0) continue;
                int jx = rx + rnd.nextInt(2), jy = ry + rnd.nextInt(2);
                switch (v % 4) {
                    case 0: // gandum: rumpun bulir
                        for (int k = -1; k <= 1; k++) { put(im, jx + k, jy, cr[0]); put(im, jx + k, jy - 1, cr[0]); put(im, jx + k, jy - 2 - (k == 0 ? 1 : 0), cr[1]); }
                        break;
                    case 1: // kubis
                        for (int dy = -2; dy <= 1; dy++) for (int dx = -2; dx <= 2; dx++) if (dx * dx + dy * dy * 1.6 <= 5) put(im, jx + dx, jy + dy, (dx + dy) < 0 ? cr[1] : cr[0]);
                        break;
                    case 2: // wortel: daun + ujung oranye
                        for (int k = -1; k <= 1; k++) put(im, jx + k, jy - 1 - Math.abs(k), cr[0]);
                        put(im, jx, jy, cr[1]); put(im, jx, jy - 1, cr[0]);
                        break;
                    default: // labu
                        for (int dy = -1; dy <= 1; dy++) for (int dx = -2; dx <= 2; dx++) put(im, jx + dx, jy + dy, dx == 0 ? 0xB86418 : cr[0]);
                        put(im, jx, jy - 2, cr[1]);
                }
            }
        }
        return scale(im, Z);
    }

    private static void put(BufferedImage im, int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < im.getWidth() && y < im.getHeight() && (im.getRGB(x, y) >>> 24) != 0) im.setRGB(x, y, 0xFF000000 | rgb);
    }

    private static BufferedImage scale(BufferedImage im, int z) {
        BufferedImage out = new BufferedImage(im.getWidth() * z, im.getHeight() * z, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) out.setRGB(x, y, im.getRGB(x / z, y / z));
        return out;
    }

    // ================================================================== orang-orangan sawah 32 x 48 (2 x 3 tile)

    private BufferedImage scarecrow() {
        Sprite3D s = canvas(32, 48, 44, 6);
        s.cyl(16, 10, 1.4, 0, 33).tex(wood(WOOD, 320));
        s.box(4, 22, 8.6, 28, 24.8, 11.4).tex(wood(WOOD_HI, 321));
        s.frustum(16, 10, 5.2, 4.2, 12, 26).tex(h -> {
            boolean a = ((int) Math.floor(h.u / 2.5) + (int) Math.floor(h.v / 2.5)) % 2 == 0;
            return mul(0xFF000000 | (a ? 0xB5352B : 0x8E2A20), 1.0);
        });
        s.ball(16, 31, 10, 4.3).tex(h -> mul(0xFF000000 | 0xC9B27A, 0.95 + 0.1 * Math.sin(h.u * 1.3)));
        s.frustum(16, 10, 8.2, 8.2, 34.4, 35.6).tex(wood(0xB8923E, 322));
        s.cone(16, 10, 5.2, 35.4, 43).tex(wood(0xB8923E, 323));
        for (int side = -1; side <= 1; side += 2) {
            s.frustum(16 + side * 14, 10, 0.3, 1.8, 18, 21).color(HAY);
            s.frustum(16 + side * 12.5, 10, 0.3, 1.4, 17.5, 21).color(HAY_D);
        }
        s.frustum(16, 10, 0.5, 4.4, 7, 12).color(HAY);
        return s.render(Z);
    }

    // ================================================================== rumah gelondongan 96 x 80 (6 x 5 tile)

    private BufferedImage logcabin(int v) {
        Sprite3D s = canvas(96, 80, 74, 8);
        double x0 = 12, x1 = 84, zd = 34, wh = 28;
        int logC = v == 0 ? 0x9A6A38 : 0x7C5230;
        s.box(x0 - 0.8, 0, -0.8, x1 + 0.8, 3.4, zd + 0.8).tex(stone(ST_DK, 330));
        Tex front = layer(logs(logC, 331 + v), door(34, 10, 20, 0x5B3818, 0x3B2410, false), window(64, 16, 10, 10, true, 0x3B2410));
        s.box(x0, 3.4, 0, x1, wh, zd).tex(front);
        for (double x : new double[] {x0 - 2.4, x1 - 2.6}) {   // ujung gelondong di sudut
            s.box(x, 3.4, -2.4, x + 5, wh + 1, 2.6).tex(h -> {
                double row = Math.floor(h.v / 5.0);
                return mul(0xFF000000 | logC, 0.95 + 0.1 * Math.sin(row * 2.7) + (h.nz < -0.5 && (h.v % 5.0) > 3.2 ? 0.1 : 0));
            });
        }
        s.gable(x0 - 5, x1 + 5, -6, zd + 6, wh, wh + 20, true).tex(roof(4, v == 0 ? 0x4A5E36 : 0x5B3F28, 332 + v));
        chimney(s, x1 - 14, zd * 0.55, wh + 24, 334);
        s.box(30, 0, -8, 38, 4, -1).tex(wood(WOOD, 335));   // papan teras
        s.box(46, 0, -6, 56, 12, -0.5).tex(wood(WOOD_D, 336)); // peti kayu bakar
        return s.render(Z);
    }

    // ================================================================== tumpukan kayu gelondong 48 x 32 (3 x 2 tile)

    private BufferedImage logpile() {
        Sprite3D s = canvas(48, 32, 28, 6);
        Tex bark = h -> {
            if (h.nz < -0.5) {   // ujung gelondong bulat: pusat tiap batang ada di (cx, cy)
                double lx = (h.px - h.s.x0) / (h.s.x1 - h.s.x0) - 0.5, ly = (h.py - h.s.y0) / (h.s.y1 - h.s.y0) - 0.5;
                double d = Math.hypot(lx, ly) * 2;
                if (d > 1.0) return Sprite3D.CUT;
                if (d > 0.84) return mul(0xFF000000 | 0x6B4A2A, 1.0);
                double ring = Math.sin(d * 11) * 0.08;
                return mul(0xFF000000 | 0xD2AE72, 0.94 + ring - d * 0.18);
            }
            return mul(0xFF000000 | 0x7C5634, 0.92 + 0.1 * Math.sin(h.u * 0.8 + h.py));
        };
        int[][] rows = {{0, 6}, {1, 5}, {2, 4}};
        for (int[] rw : rows) {
            for (int i = 0; i < rw[1]; i++) {
                double x = 3.5 + i * 7.2 + rw[0] * 3.6;
                s.box(x, rw[0] * 6.2, 2, x + 6.6, rw[0] * 6.2 + 6.6, 18).tex(bark);
            }
        }
        return s.render(Z);
    }

    // ================================================================== tenda 64 x 64 (4 x 4 tile)

    private BufferedImage tent(int v) {
        Sprite3D s = canvas(64, 64, 58, 8);
        int[] col = {0xD8C79A, 0x6E8F55, 0xC2553F};
        final int c = col[v % 3];
        Tex cloth = h -> {
            double n = 0.95 + 0.07 * Math.sin(h.u * 0.5);
            boolean stripe = v == 2 && ((int) Math.floor(h.u / 7.0) & 1) == 0;
            return mul(0xFF000000 | (stripe ? 0xF1E8D3 : c), n);
        };
        Tex tex = h -> {
            if (h.nz < -0.5) {   // muka depan segitiga: pintu tenda
                double x = h.px - 32, y = h.py;
                double open = 11 * (1 - y / 30.0);
                if (Math.abs(x) < open && y < 28) return mul(0xFF000000 | 0x241B14, y < 2 ? 1.3 : 1.0);
                if (Math.abs(x) < open + 1.2 && y < 29) return mul(0xFF000000 | 0x4A3A28, 1.0);
            }
            return cloth.at(h);
        };
        s.gable(6, 58, 0, 36, 0, 32, false).tex(tex);
        s.box(31, 31, 15, 33, 38, 17).color(WOOD_D);
        s.box(33, 34, 15.6, 43, 38, 16.4).tex(solid(v == 2 ? 0xF2D04A : 0xC0392B));
        s.cyl(5, -1, 0.7, 0, 22).tex(solid(WOOD_D));
        s.cyl(59, -1, 0.7, 0, 22).tex(solid(WOOD_D));
        return s.render(Z);
    }

    // ================================================================== menara pengintai 64 x 128 (4 x 8 tile)

    private BufferedImage watchtower() {
        Sprite3D s = canvas(64, 128, 120, 10);
        for (double x : new double[] {10, 50}) for (double z : new double[] {2, 22}) s.box(x, 0, z, x + 4, 72, z + 4).tex(wood(WOOD, 340 + (int) (x + z)));
        // palang silang
        s.box(12, 18, 1.2, 52, 21, 3.4).tex(wood(WOOD_D, 350));
        s.box(12, 44, 1.2, 52, 47, 3.4).tex(wood(WOOD_D, 351));
        for (int i = 0; i < 10; i++) { double x = 13 + i * 3.8; s.box(x, 21 + i * 2.3, 1.0, x + 3.6, 24 + i * 2.3, 3.6).tex(wood(WOOD_HI, 352)); }
        // tangga di depan kiri
        s.box(6, 0, -2, 8, 74, 0.2).tex(wood(WOOD_HI, 353));
        s.box(14, 0, -2, 16, 74, 0.2).tex(wood(WOOD_HI, 354));
        for (double y = 6; y < 72; y += 8) s.box(8, y, -2, 14, y + 1.6, 0.2).tex(wood(WOOD, 355));
        // lantai pos + pagar
        s.box(4, 72, -2, 60, 76, 32).tex(wood(WOOD_HI, 356));
        s.box(5, 76, -1, 59, 78, 1).tex(wood(WOOD_D, 357));
        s.box(5, 84, -1, 59, 86, 1).tex(wood(WOOD_D, 358));
        for (double x : new double[] {5, 20, 38, 54}) s.box(x, 76, -1, x + 2.4, 92, 1.4).tex(wood(WOOD, 359));
        for (double x : new double[] {5, 57}) for (double z : new double[] {0, 29}) s.box(x, 76, z - 0.4, x + 2.4, 100, z + 2.2).tex(wood(WOOD, 360 + (int) x));
        s.hip(2, 62, -4, 34, 100, 118, 24, 11).tex(roof(3, 0x6B4A2E, 361));
        s.cyl(32, 15, 0.8, 118, 128).tex(solid(WOOD_D));
        s.box(32.8, 120, 14.4, 46, 127, 15.6).tex(h -> mul(0xFF000000 | (h.u > 38 ? 0xB5352B : 0xC0392B), 1.0));
        s.glow(32, 82, 6, 14, 0x44FFD27A);
        return s.render(Z);
    }

    // ================================================================== pagar kayu runcing 64 x 48 (4 x 3 tile)

    private BufferedImage palisade() {
        Sprite3D s = canvas(64, 48, 44, 6);
        s.box(1, 12, 4, 63, 14.4, 6).tex(wood(WOOD_D, 370));
        s.box(1, 22, 4, 63, 24.4, 6).tex(wood(WOOD_D, 371));
        for (int i = 0; i < 8; i++) {
            double x = 4 + i * 7.6, zz = 7 - (i % 2) * 3.4;
            double hgt = 30 + (i * 5 % 4);
            s.cyl(x, zz, 3.2, 0, hgt).tex(wood(i % 2 == 0 ? WOOD : WOOD_GREY, 372 + i));
            s.cone(x, zz, 3.2, hgt, hgt + 8).tex(wood(i % 2 == 0 ? WOOD_HI : WOOD, 380 + i));
        }
        return s.render(Z);
    }

    // ================================================================== gubuk nelayan 80 x 80 (5 x 5 tile)

    private BufferedImage fishhut(int v) {
        Sprite3D s = canvas(80, 80, 74, 8);
        double x0 = 12, x1 = 68, zd = 30, wh = 24;
        int wallC = v == 0 ? 0x9AA3A8 : 0xB5A07A;
        s.box(x0 - 0.8, 0, -0.8, x1 + 0.8, 3.6, zd + 0.8).tex(stone(ST_DK, 390));
        Tex front = layer(wood(wallC, 391 + v), door(40, 10, 19, 0x5B3818, 0x3B2410, false), window(20, 15, 9, 9, true, 0x3B2410), window(60, 15, 9, 9, true, 0x3B2410));
        s.box(x0, 3.6, 0, x1, wh, zd).tex(front);
        s.gable(x0 - 5, x1 + 5, -5, zd + 5, wh, wh + 19, true).tex(roof(0, v == 0 ? 0xA89C62 : 0xC4B07A, 393 + v));
        chimney(s, x1 - 12, zd * 0.5, wh + 22, 395);
        barrel(s, 8, -3, 5, 0, 13);
        crate(s, 62, -6, 9, 0, 396);
        s.glow(40, 12, -3, 11, 0x44FFD27A);
        return s.render(Z);
    }

    // ================================================================== rak penjemur ikan 48 x 48 (3 x 3 tile)

    private BufferedImage dryrack() {
        Sprite3D s = canvas(48, 48, 44, 6);
        for (double x : new double[] {4, 40}) s.box(x, 0, 3, x + 3.4, 32, 6.4).tex(wood(WOOD, 400 + (int) x));
        s.box(2, 29, 3, 46, 32.4, 6.4).tex(wood(WOOD_D, 401));
        s.box(4, 15, 3.6, 44, 17, 5.8).tex(wood(WOOD_D, 402));
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < 6; i++) {
                double x = 8 + i * 6.3 + row * 3;
                double top = row == 0 ? 29 : 15, len = row == 0 ? 12 : 9;
                final int tint = (i + row) % 2 == 0 ? 0x8FA8B8 : 0xB4B8B0;
                s.box(x, top - len, 4.2, x + 3.2, top, 5.2).tex(h -> {
                    double t = (top - h.py) / len;
                    double hw = 1.6 * (1 - 0.7 * Math.abs(t - 0.4));
                    return Math.abs(h.px - (x + 1.6)) > hw ? Sprite3D.CUT : mul(0xFF000000 | tint, 0.9 + 0.2 * (1 - t));
                });
            }
        }
        return s.render(Z);
    }

    // ================================================================== perahu terdampar 64 x 48 (4 x 3 tile)

    private BufferedImage boat(int v) {
        Sprite3D s = canvas(64, 48, 42, 7);
        int hull = v == 0 ? 0x7C5230 : 0x4F6E8E;
        Tex plank = h -> h.ny > 0.6 ? mul(0xFF000000 | 0x9C7646, 0.95) : Sprite3D.planks(h.u, h.v, 0xFF000000 | hull, 410, 4);
        // lambung bertingkat: badan + haluan meruncing di kanan + buritan datar di kiri
        s.box(8, 1, 7, 46, 11, 21).tex(plank);
        s.box(46, 1, 9, 51, 11, 19).tex(plank);
        s.box(51, 2, 11, 55, 12, 17).tex(plank);
        s.box(55, 3, 13, 58, 13, 15).tex(plank);
        s.box(8, 6, 8.6, 46, 12, 19.4).tex(h -> mul(0xFF000000 | 0x4B3420, 1.0));   // rongga dalam
        s.box(20, 7.5, 8, 24, 9.4, 20) .tex(wood(WOOD_HI, 411));
        s.box(34, 7.5, 8, 38, 9.4, 20).tex(wood(WOOD_HI, 412));
        s.box(6, 10, 5.6, 47, 12.4, 7.6).tex(wood(WOOD_D, 413));      // sisi depan
        s.box(6, 10, 20.4, 47, 12.4, 22.4).tex(wood(WOOD_D, 414));    // sisi belakang
        s.box(6, 9, 7, 9, 13, 21).tex(wood(WOOD_D, 417));             // papan buritan
        s.box(47, 0, 24, 49, 30, 26).tex(wood(WOOD_HI, 415));         // dayung bersandar
        s.box(45.8, 26, 24, 50.4, 38, 26).tex(wood(WOOD, 416));
        s.box(0, 0, 4, 5, 4, 8).tex(stone(ST_DK, 418));
        return s.render(Z);
    }

    // ================================================================== tambang 96 x 80 (6 x 5 tile)

    private BufferedImage mine() {
        Sprite3D s = canvas(96, 80, 74, 10);
        Tex rock = h -> {
            double n = Sprite3D.noise(h.u * 0.16, h.v * 0.16, 420), m = Sprite3D.noise(h.u * 0.55, h.v * 0.55, 421);
            int c = Sprite3D.mix(0xFF000000 | 0x7E786E, 0xFF000000 | 0xA39C8F, n);
            if (m > 0.78) c = mul(c, 0.78);
            return mul(c, 0.9 + 0.14 * Sprite3D.noise(h.px * 0.5, h.py * 0.5, 422));
        };
        s.ball(48, 20, 36, 31).tex(rock);
        s.ball(18, 12, 26, 18).tex(rock);
        s.ball(80, 13, 26, 17).tex(rock);
        s.ball(32, 7, 14, 9).tex(rock);
        s.ball(67, 7, 14, 9).tex(rock);
        s.box(33, 0, -1, 63, 28, 6).tex(h -> mul(0xFF000000 | 0x14110F, 1.0));   // lorong gelap
        s.box(30, 0, -3, 35, 30, 2).tex(wood(WOOD, 423));
        s.box(61, 0, -3, 66, 30, 2).tex(wood(WOOD, 424));
        s.box(28, 28, -3.4, 68, 33, 2.4).tex(wood(WOOD_D, 425));
        s.box(38, 33, -2, 58, 36, 1.5).tex(wood(WOOD, 426));
        s.box(26, 20, -4.5, 28, 26, -2.5).tex(solid(IRON));
        s.ball(27, 18.5, -4.0, 2.4).tex(h -> emit(GLOW)).noOutline();
        s.glow(27, 18, -4, 14, 0x66FFAA40);
        return s.render(Z);
    }

    private BufferedImage orecart() {
        Sprite3D s = canvas(48, 32, 28, 6);
        s.box(6, 5, 4, 40, 13, 17).tex(h -> Sprite3D.planks(h.u, h.v, 0xFF000000 | 0x5A4A3A, 430, 5));
        s.box(5, 12, 3.4, 41, 14, 17.6).tex(solid(IRON));
        s.ball(15, 14.5, 10.5, 6).tex(h -> mul(0xFF000000 | 0xB87333, 0.9 + 0.25 * Sprite3D.noise(h.u * 0.7, h.py * 0.7, 431))).metal(0.3);
        s.ball(27, 14, 10.5, 6.4).tex(h -> mul(0xFF000000 | 0x7C8794, 0.9 + 0.25 * Sprite3D.noise(h.u * 0.7, h.py * 0.7, 432))).metal(0.3);
        s.ball(33, 13.4, 9, 3.4).color(0xE0B040).metal(0.6);
        for (double x : new double[] {9, 33}) s.cyl(x + 2, 5, 3.4, 0, 6).tex(solid(IRON));
        s.box(40, 6, 9, 46, 8, 11.4).tex(solid(IRON));
        return s.render(Z);
    }

    private BufferedImage rockpile(int v) {
        Sprite3D s = canvas(48, 32, 28, 7);
        Tex rock = h -> mul(Sprite3D.mix(0xFF000000 | 0x80796E, 0xFF000000 | 0xA7A092, Sprite3D.noise(h.u * 0.2 + v, h.v * 0.2, 440)), 0.92 + 0.16 * Sprite3D.noise(h.px * 0.6, h.py * 0.6, 441));
        s.ball(15, 9, 11, 9.5).tex(rock);
        s.ball(30, 7, 9, 7.5).tex(rock);
        s.ball(23, 5, 17, 5.5).tex(rock);
        s.ball(38, 3.5, 14, 3.6).tex(rock);
        if (v == 1) s.ball(11, 19, 11, 2.2).tex(h -> emit(0x6FD0F0)).noOutline();   // kristal biru kecil
        return s.render(Z);
    }

    // ================================================================== sarang lebah 32 x 32 (2 x 2 tile)

    private BufferedImage hive(int v) {
        Sprite3D s = canvas(32, 32, 28, 6);
        s.box(2, 5, 4, 30, 7.4, 14).tex(wood(WOOD, 450));
        for (double x : new double[] {3.5, 26.5}) s.box(x, 0, 5.4, x + 2.2, 5, 7.6).tex(wood(WOOD_D, 451));
        for (int i = 0; i < 2; i++) {
            double cx = 9 + i * 14;
            Tex sk = h -> mul(0xFF000000 | 0xD9B44A, 0.9 + 0.2 * Math.sin(h.py * 1.9) + 0.05 * Math.sin(h.u));
            s.frustum(cx, 9, 5.8, 4.9, 7.4, 12.5).tex(sk);
            s.frustum(cx, 9, 4.9, 3.6, 12.5, 16.5).tex(sk);
            s.frustum(cx, 9, 3.6, 1.6, 16.5, 19).tex(sk);
            s.box(cx - 1.4, 7.4, 3.6, cx + 1.4, 9.2, 4.1).tex(h -> mul(0xFF000000 | 0x2A1C10, 1.0));
        }
        if (v == 1) { s.ball(16, 11, 17, 2.4).color(0xE0526A); s.ball(21, 10, 18, 2.1).color(0xF2D04A); }
        return s.render(Z);
    }

    // ================================================================== lampu jalan kayu 16 x 48 (1 x 3 tile)

    private BufferedImage lamppost() {
        Sprite3D s = canvas(16, 48, 44, 5);
        s.box(5, 0, 5, 11, 3, 11).tex(stone(ST, 460));
        s.cyl(8, 8, 1.3, 3, 32).tex(wood(WOOD_D, 461));
        s.box(8, 29, 7.2, 14.4, 30.8, 8.8).color(IRON);
        s.box(11, 22, 7, 15.4, 31, 9).tex(h -> {
            boolean bar = Math.abs(((h.u - 11) % 4.4)) < 0.6 || h.py < 23 || h.py > 29.6;
            return bar ? mul(0xFF000000 | IRON, 1.0) : emit(h.py > 27 ? GLOW_HI : GLOW);
        }).noOutline();
        s.cone(13.2, 8, 3.6, 31, 34).color(IRON);
        s.glow(13, 26, 8, 12, 0x55FFD27A);
        return s.render(Z);
    }

    // ================================================================== api unggun 32 x 32 (2 x 2 tile)

    private BufferedImage campfire() {
        Sprite3D s = canvas(32, 32, 28, 6);
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9;
            s.ball(16 + Math.cos(a) * 9, 2.4, 10 + Math.sin(a) * 6.2, 2.9).tex(h -> mul(Sprite3D.mix(0xFF000000 | 0x7E786E, 0xFF000000 | 0xA7A092, Sprite3D.noise(h.u, h.v, 470)), 1.0));
        }
        s.obox(16, 10, 8, 1.5, 0.5, 1.5, 4.5).tex(wood(WOOD_D, 471));
        s.obox(16, 10, 8, 1.5, -0.5, 1.5, 4.5).tex(wood(WOOD, 472));
        s.cone(16, 10, 4.4, 3, 15).tex(h -> emit(0xFF7A1F)).noOutline();
        s.cone(16, 10, 3.0, 4, 13).tex(h -> emit(0xFFB830)).noOutline();
        s.cone(16, 10, 1.6, 5, 11).tex(h -> emit(0xFFF0A0)).noOutline();
        s.glow(16, 8, 10, 16, 0x66FF9A30);
        return s.render(Z);
    }

    // ================================================================== pohon buah 64 x 80 (4 x 5 tile)

    private BufferedImage appletree(int v) {
        Sprite3D s = canvas(64, 80, 70, 9);
        s.frustum(32, 16, 4.2, 2.8, 0, 26).tex(h -> mul(0xFF000000 | 0x6B4A2A, 0.88 + 0.2 * Math.sin(h.u * 1.4 + h.py * 0.3)));
        int leaf = v == 2 ? 0x77AE5C : 0x4C9A3C;
        Tex lf = h -> {
            double n = Sprite3D.noise(h.u * 0.34, h.v * 0.34, 480 + v);
            int c = mul(0xFF000000 | leaf, 0.76 + 0.46 * n);
            return h.ny < -0.3 ? mul(c, 0.78) : c;
        };
        s.ball(32, 36, 15, 13).tex(lf);
        s.ball(20, 31, 14, 10.5).tex(lf);
        s.ball(44, 31, 14, 10.5).tex(lf);
        s.ball(32, 47, 14, 11.5).tex(lf);
        s.ball(23, 43, 11, 8.5).tex(lf);
        s.ball(41, 43, 11, 8.5).tex(lf);
        Random r = new Random(90 + v);
        int[] fruit = {0xD8382C, 0xE8C838, 0xF6C8DC};
        for (int i = 0; i < 10; i++) {
            double a = r.nextDouble() * Math.PI * 2, rad = 4 + r.nextDouble() * 12;
            s.ball(32 + Math.cos(a) * rad * 1.2, 38 + Math.sin(a) * rad * 0.9 + 3, 1.4 + r.nextDouble() * 2, 1.7).tex(h -> mul(0xFF000000 | fruit[v % 3], 1.0 + 0.1 * Math.sin(h.u))).noOutline();
        }
        return s.render(Z);
    }

    // ================================================================== bunga (rata) 32 x 32 art px? 2 x 2 tile = 32 x 32 art px

    private BufferedImage flowers(int v) {
        int W = 32, H = 32;
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(500 + v);
        int[][] pal = {{0xF4F0E4, 0xF2D04A, 0xE0526A}, {0xB46AD8, 0xF4F0E4, 0x6AA8E8}, {0xF28AB0, 0xF2D04A, 0xFFB35C}};
        int[] cols = pal[v % pal.length];
        for (int i = 0; i < 36; i++) {
            double a = r.nextDouble() * Math.PI * 2, rad = Math.sqrt(r.nextDouble()) * 13;
            int x = (int) (16 + Math.cos(a) * rad), y = (int) (16 + Math.sin(a) * rad * 0.75);
            setA(im, x - 1, y + 1, 0x3E8A34); setA(im, x + 1, y + 1, 0x3E8A34); setA(im, x, y + 2, 0x2F6B2A);
            int c = cols[r.nextInt(cols.length)];
            setA(im, x, y, c); setA(im, x + 1, y, c); setA(im, x, y - 1, c); setA(im, x - 1, y, c);
            setA(im, x, y, 0xF7E066);
        }
        return scale(im, Z);
    }

    private static void setA(BufferedImage im, int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < im.getWidth() && y < im.getHeight()) im.setRGB(x, y, 0xFF000000 | rgb);
    }

    // ================================================================== tanah jalan (rata) 3 x 3 tile = 48 x 48 art px

    private BufferedImage dirt(int v) {
        int W = 48, H = 48;
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double dx = (x - 23.5) / 23.5, dy = (y - 23.5) / 23.5;
                double d = Math.sqrt(dx * dx + dy * dy);
                double wob = (Sprite3D.noise(x * 0.17 + v * 7, y * 0.17, 510) - 0.5) * 0.42;
                double e = d + wob;
                if (e >= 0.92) continue;
                double n = Sprite3D.noise(x * 0.4, y * 0.4, 511 + v);
                int c = Sprite3D.mix(0xFF000000 | 0xA98458, 0xFF000000 | 0xC4A272, n);
                if (Sprite3D.rnd(x, y, 512 + v) > 0.965) c = mul(c, 0.78);
                else if (Sprite3D.rnd(x, y, 513 + v) > 0.975) c = mul(c, 1.14);
                int alpha = e > 0.76 ? (int) Math.max(0, 255 * (0.92 - e) / 0.16) : 255;
                im.setRGB(x, y, (alpha << 24) | (c & 0xFFFFFF));
            }
        }
        return scale(im, Z);
    }

    // ================================================================== papan penunjuk jalan 32 x 48 (2 x 3 tile)

    private BufferedImage signpost() {
        Sprite3D s = canvas(32, 48, 44, 6);
        s.box(14, 0, 6, 18, 38, 10).tex(wood(WOOD_D, 520));
        Tex board = h -> {
            if (h.nz > -0.5) return mul(0xFF000000 | WOOD, 0.8);
            boolean mark = Sprite3D.rnd((int) Math.floor(h.u / 2.0), (int) Math.floor(h.v / 2.0), 521) > 0.55 && (h.v % 6.0) > 1.2 && (h.v % 6.0) < 4.6;
            return mark ? mul(0xFF000000 | 0x3B2A18, 1.0) : mul(0xFFE6D5A8, 0.95 + 0.06 * Math.sin(h.u));
        };
        s.box(3, 27, 4.4, 22, 34, 6).tex(board);
        s.obox(24, 5.2, 3.2, 0.8, 0.0, 27, 34).tex(board);
        s.box(11, 17, 4.4, 29, 24, 6).tex(board);
        s.ball(16, 39, 8, 1.8).color(GOLD).metal(0.7);
        return s.render(Z);
    }

    // ================================================================== kios pasar 64 x 64 (4 x 4 tile)

    private BufferedImage stall(int v) {
        Sprite3D s = canvas(64, 64, 58, 8);
        int[] cloth = {0xC0392B, 0x2E6DB4, 0x2E8B57, 0xD4A017};
        final int c = cloth[v % 4];
        s.box(6, 4, 17, 58, 34, 18).tex(h -> mul(0xFF000000 | c, 0.55 + 0.08 * Math.sin(h.u * 1.2)));
        for (double x : new double[] {3, 57}) { s.box(x, 0, 14, x + 4, 46, 18).tex(wood(WOOD, 530)); s.box(x, 0, 2, x + 4, 42, 6).tex(wood(WOOD, 531)); }
        s.box(2, 0, 3, 62, 17, 17).tex(h -> h.ny > 0.8 ? Sprite3D.planks(h.u, h.v, 0xFF000000 | WOOD_HI, 532, 8) : Sprite3D.planks(h.u, h.v, 0xFF000000 | WOOD, 533, 7));
        Random rnd = new Random(31 + v);
        switch (v % 4) {
            case 0:
                for (int b = 0; b < 3; b++) {
                    double bx = 14 + b * 18;
                    s.frustum(bx, 10, 7, 5, 17, 22).tex(wood(0xC8954E, 534));
                    int fruit = new int[] {0xE03C31, 0xF39C12, 0x7DBE3C}[b];
                    for (int k = 0; k < 6; k++) s.ball(bx - 4 + (k % 3) * 4, 23.5 + (k / 3) * 1.5, 9 + (k / 3) * 3 - 1.5, 2.3).color(fruit).metal(0.5);
                }
                break;
            case 1:
                for (int b = 0; b < 5; b++) {
                    double bx = 9 + b * 11;
                    final int fish = b % 2 == 0 ? 0x8FA8B8 : 0xB4B8B0;
                    s.box(bx, 17, 6, bx + 8, 19, 15).tex(h -> mul(0xFF000000 | fish, 0.9 + 0.2 * Math.sin(h.u * 1.4)));
                    s.box(bx + 1, 19, 8, bx + 7, 21, 13).tex(h -> mul(0xFF000000 | fish, 1.05));
                }
                break;
            case 2:
                for (int b = 0; b < 4; b++) {
                    double bx = 11 + b * 13, hh = 9 + rnd.nextInt(5);
                    s.ball(bx, 17 + hh * 0.5, 10, 4.6).tex(solid(0xB5652F)).metal(0.25);
                    s.frustum(bx, 10, 2.4, 3.4, 17 + hh * 0.5 + 3, 17 + hh + 3).color(0xB5652F);
                }
                break;
            default:
                int[] rolls = {0x8E44AD, 0xE74C3C, 0x16A085, 0xF1C40F, 0x3498DB};
                for (int b = 0; b < 5; b++) { final int rc = rolls[b]; s.cyl(10 + b * 11, 10, 4.2, 17, 17 + 11 + (b % 2) * 3).tex(h -> mul(0xFF000000 | rc, 1.0 + 0.1 * Math.sin(h.u * 2))); }
        }
        Tex stripes = h -> ((int) Math.floor(h.px / 8) & 1) == 0 ? mul(0xFF000000 | c, 1.0) : mul(0xFFF4EFE6, 1.0);
        s.gable(-1, 65, -3, 21, 41, 50, true).tex(stripes);
        for (int i = 0; i < 9; i++) s.ball(4 + i * 7.1, 40.3, -2.4, 3.6).tex(stripes);
        s.box(-1, 49, 7, 65, 51, 11).tex(solid(WOOD_D));
        return s.render(Z);
    }

    // ================================================================== peti & tong 32 x 32 (2 x 2 tile)

    private BufferedImage crates(int v) {
        Sprite3D s = canvas(32, 32, 27, 7);
        if (v == 0) { crate(s, 2, 2, 16, 0, 541); crate(s, 5.5, 4, 11, 16, 542); barrel(s, 24, 9, 6, 0, 17); }
        else {
            barrel(s, 8, 9, 6, 0, 17);
            barrel(s, 19, 6, 6, 0, 15);
            s.ball(25, 5, 12, 5.4).tex(h -> mul(0xFFD8C08A, 0.95 + 0.1 * Math.sin(h.u * 1.5 + h.py * 0.9)));
            s.cone(25, 12, 2.2, 8.5, 12).color(0x8A7448);
        }
        return s.render(Z);
    }

    // ================================================================== kapel 96 x 128 (6 x 8 tile)

    private BufferedImage chapel() {
        Sprite3D s = canvas(96, 128, 122, 10);
        double x0 = 16, x1 = 80, zd = 46, wh = 36;
        s.box(x0 - 1, 0, -9, x1 + 1, 4, zd + 1).tex(stone(ST_DK, 550));
        Tex nave = layer(plaster(0xEFE8D6, 551), window(30, 22, 8, 14, true, ST_LT), window(66, 22, 8, 14, true, ST_LT));
        s.box(x0, 4, 0, x1, wh, zd).tex(nave);
        s.gable(x0 - 3, x1 + 3, -3, zd + 3, wh, wh + 24, false).tex(h -> {
            if (h.nz < -0.5) {   // dinding depan segitiga + jendela bundar
                double cx = h.px - 48, cy = h.py - (wh + 9);
                if (cx * cx + cy * cy < 22) return emit(GLOW);
                if (cx * cx + cy * cy < 32) return mul(0xFF000000 | ST_LT, 1.0);
                return plaster(0xEFE8D6, 552).at(h);
            }
            return roof(2, 0x56667A, 553).at(h);
        });
        // menara lonceng di depan
        s.box(34, 4, -8, 62, 58, 14).tex(layer(plaster(0xEFE8D6, 554),
                door(48, 14, 24, 0x6B3F1E, ST_LT, true),
                h -> {
                    if (h.nz > -0.5) return 0;
                    double x = h.px - 48, y = h.py - 47;
                    if (Math.abs(x) <= 5.5 && y >= 0 && y <= 9 && (x * x + Math.max(0, y - 5) * Math.max(0, y - 5) * 3 < 30)) return mul(0xFF000000 | 0x161412, 1.0);
                    if (Math.abs(x) <= 7 && y >= -1.4 && y <= 10.5) return mul(0xFF000000 | ST_LT, 1.0);
                    return 0;
                }));
        s.box(32, 56, -10, 64, 60, 16).tex(stone(ST_LT, 555));
        s.hip(33, 63, -9, 15, 60, 94, 14, 14).tex(roof(2, 0x56667A, 556));
        s.cyl(48, 3, 0.9, 94, 106).color(GOLD).metal(0.7);
        s.box(43.5, 99, 2.2, 52.5, 101, 3.8).color(GOLD).metal(0.7);
        s.box(47.2, 96, 2.2, 48.8, 106, 3.8).color(GOLD).metal(0.7);
        s.glow(48, 30, -9, 14, 0x44FFD27A);
        return s.render(Z);
    }

    /** Dipakai tes: gambar untuk semua jenis + variasi, urut kind lalu variasi. */
    public java.util.List<BufferedImage> all() {
        java.util.List<BufferedImage> out = new java.util.ArrayList<>();
        for (BufferedImage[] arr : imgs) if (arr != null) for (BufferedImage b : arr) out.add(b);
        return out;
    }
}
