package bahan;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import javax.imageio.ImageIO;

/**
 * Menggambar "kulit" tanah jalan (tanah coklat) untuk satu chunk peta, di-bake sekali lalu tinggal ditempel tiap frame.
 * Caranya sama dengan {@link GrassGround}, {@link IceGround}, {@link CastleGround}: gambar RGBA {@link IceGround#PPT} piksel per
 * tile, murni fungsi dari koordinat dunia, jadi chunk bersebelahan nyambung dan hasilnya selalu sama.
 *
 * Tile jalan lama (3 / 7 / 64 = tanah polos, 8 / 9 / 30..39 = tanah dengan tepi rumput) punya gambar resolusi besar yang
 * kelihatan kotak-kotak dan beda gaya dengan rumput baru. Di sini semuanya digambar ulang jadi satu hamparan tanah:
 *  - bentuk jalan dibaca dari gambar tile lama (tile tepi dipetakan ke 16x16 piksel), lalu tepinya digoyang noise
 *    sampai ke tile rumput di sebelahnya, jadi pinggir jalan berkelok alami, bukan garis lurus per tile
 *  - tanah: belang tua / muda besar, butiran halus, petak berdebu (pasir) dan petak lembap, retakan tipis di bagian kering
 *  - kerikil kecil dengan highlight + bayangan, bintik gelap / terang
 *  - tepi tanah menggelap (kesan jalan sedikit cekung), helai rumput kecil menjulur ke jalan
 *  - tepi rumput di dekat jalan diberi bayangan tipis (semi transparan) supaya nyambung ke {@link GrassGround}
 *  - bagian rumput di tile tepi digambar pakai warna rumput yang sama dengan {@link GrassGround}
 */
public final class RoadGround {

    private RoadGround() {}

    private static final int PPT = IceGround.PPT;
    /** pinggiran piksel di sekeliling chunk: cukup untuk goyangan tepi (3 px) + jarak ke tepi (3 px) + selisih sampel */
    private static final int PAD = 8;

    // ------------------------------------------------------------------ palet (ARGB)
    private static final int D_HI     = 0xFFC99A5E;
    private static final int D_LIGHT  = 0xFFB98A50;
    private static final int D_MID    = 0xFFA97B45;
    private static final int D_MID_D  = 0xFF9A6C3C;
    private static final int D_DARK   = 0xFF86592F;
    private static final int D_DEEP   = 0xFF6E4726;
    private static final int D_SAND   = 0xFFCFA86C;
    private static final int D_SAND_L = 0xFFDDBB7F;
    private static final int D_DAMP   = 0xFF8A6038;
    private static final int D_DAMP_D = 0xFF7A5230;

    private static final int PB_HI    = 0xFFBDB4A2;
    private static final int PB       = 0xFF9C9382;
    private static final int PB_SH    = 0xFF6D6455;
    private static final int PB_WARM  = 0xFF9A8468;

    private static final int BLADE_L  = 0xFF7CCB5A;
    private static final int BLADE_D  = 0xFF2A6830;
    private static final int G_MID    = 0xFF42913F;
    private static final int RIM_G    = 0x1B4524;           // warna bayangan rumput (RGB, alpha dipasang terpisah)

    private static final int NS1 = 0x3A11, NS2 = 0x6B27, NS3 = 0x1F59, NS4 = 0x5C83, NS5 = 0x2D4B,
                             NS6 = 0x71E3, NS7 = 0x4817, NS8 = 0x13C9, NS9 = 0x66B1, NS10 = 0x2A95;

    // ------------------------------------------------------------------ jenis tile

    /** tile yang gambarnya tanah jalan coklat (polos atau dengan tepi rumput) */
    static boolean isRoad(int t) {
        return t == 3 || t == 7 || t == 64 || t == 8 || t == 9 || (t >= 30 && t <= 39);
    }

    private static boolean isPure(int t) {
        return t == 3 || t == 7 || t == 64;
    }

    // ------------------------------------------------------------------ bentuk tile tepi (dari gambar lama)

    private static final float[][] MASKS = new float[40][];

    /** 16 x 16 nilai 0..1 = seberapa banyak tanah di sel itu pada gambar tile lama (1 = tanah penuh) */
    private static synchronized float[] mask(int t) {
        float[] m = MASKS[t];
        if (m != null) return m;
        m = new float[PPT * PPT];
        boolean ok = false;
        try {
            String name = t == 8 ? "road01" : (t == 9 ? "road02" : String.format("road%02d", t - 27));
            URL u = RoadGround.class.getResource("/latar/" + name + ".png");
            if (u != null) {
                BufferedImage im = ImageIO.read(u);
                if (im != null) {
                    int w = im.getWidth(), h = im.getHeight();
                    int[] px = im.getRGB(0, 0, w, h, null, 0, w);
                    for (int cy = 0; cy < PPT; cy++) {
                        int y0 = cy * h / PPT, y1 = (cy + 1) * h / PPT;
                        for (int cx = 0; cx < PPT; cx++) {
                            int x0 = cx * w / PPT, x1 = (cx + 1) * w / PPT;
                            int brown = 0, n = 0;
                            for (int y = y0; y < y1; y++) {
                                int row = y * w;
                                for (int x = x0; x < x1; x++) {
                                    int p = px[row + x];
                                    int r = (p >> 16) & 255, g = (p >> 8) & 255;
                                    if (r > g - 4) brown++;     // coklat / pasir: merah >= hijau. Rumput: hijau jelas lebih tinggi
                                    n++;
                                }
                            }
                            m[cy * PPT + cx] = n == 0 ? 1f : brown / (float) n;
                        }
                    }
                    ok = true;
                }
            }
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
        if (!ok) {   // gambar tidak terbaca: anggap tanah dengan bingkai tipis saja, tetap jalan
            for (int i = 0; i < m.length; i++) m[i] = 1f;
        }
        MASKS[t] = m;
        return m;
    }

    // ------------------------------------------------------------------ bake

    /**
     * @return gambar (size*PPT) x (size*PPT) beserta tile yang tertutup penuh, atau null kalau tidak ada tanah jalan di chunk
     *         ini (maupun 1 tile di sekelilingnya). {@code covered} sengaja kosong supaya genangan hujan dan tile dasar tetap
     *         berperilaku seperti biasa.
     */
    public static IceGround.Result bake(WorldGen gen, int col0, int row0, int size) {
        final int W = size * PPT;
        final int TS = size + 2;
        final int[] tid = new int[TS * TS];
        boolean any = false;
        for (int r = 0; r < TS; r++) {
            for (int c = 0; c < TS; c++) {
                int cc = col0 - 1 + c, rr = row0 - 1 + r;
                int t = -1;
                if (cc >= 0 && rr >= 0 && cc < WorldGen.WORLD_COLS && rr < WorldGen.WORLD_ROWS && !gen.isVoid(cc, rr)) {
                    t = gen.baseTile(cc, rr);
                }
                tid[r * TS + c] = t;
                if (t >= 0 && isRoad(t)) any = true;
            }
        }
        if (!any) return null;

        final int PW = W + 2 * PAD;
        final int gx0 = col0 * PPT - PAD, gy0 = row0 * PPT - PAD;      // koordinat piksel seni dunia dari piksel (0,0) berpinggiran

        // ---- kelas piksel (0 = bukan rumput / jalan, 1 = rumput biasa, 2 = tile jalan) dan kadar tanah awal (sebelum digoyang)
        final byte[] cls = new byte[PW * PW];
        final float[] f0 = new float[PW * PW];
        for (int py = 0; py < PW; py++) {
            int gy = gy0 + py;
            int tr = Math.floorDiv(gy, PPT) - (row0 - 1);
            int ly = Math.floorMod(gy, PPT);
            for (int px = 0; px < PW; px++) {
                int gx = gx0 + px;
                int tc = Math.floorDiv(gx, PPT) - (col0 - 1);
                int t = tid[tr * TS + tc];
                if (t < 0) continue;
                int i = py * PW + px;
                if (isRoad(t)) {
                    cls[i] = 2;
                    f0[i] = isPure(t) ? 1f : mask(t)[ly * PPT + Math.floorMod(gx, PPT)];
                } else if (GrassGround.eligible(t)) {
                    cls[i] = 1;
                }
            }
        }

        // ---- bentuk akhir: tepi digoyang noise (dua oktaf), sampel yang jatuh di tile lain (air, rumah) diabaikan
        final boolean[] dirt = new boolean[PW * PW];
        for (int py = 0; py < PW; py++) {
            int gy = gy0 + py;
            for (int px = 0; px < PW; px++) {
                int i = py * PW + px;
                if (cls[i] == 0) continue;
                int gx = gx0 + px;
                int sx = px + wobble(gx, gy, NS1), sy = py + wobble(gx, gy, NS2);
                float f;
                if (sx < 0 || sy < 0 || sx >= PW || sy >= PW || cls[sy * PW + sx] == 0) f = f0[i];
                else f = f0[sy * PW + sx];
                dirt[i] = f > 0.5f;
            }
        }

        // ---- gambar
        final int[] out = new int[W * W];
        boolean painted = false;
        for (int y = 0; y < W; y++) {
            int py = y + PAD, gy = gy0 + py;
            for (int x = 0; x < W; x++) {
                int px = x + PAD, gx = gx0 + px;
                int i = py * PW + px;
                byte k = cls[i];
                if (k == 0) continue;
                if (dirt[i]) {
                    int e = distToGrass(dirt, cls, PW, px, py);      // 1..3, 4 = jauh
                    out[y * W + x] = dirtColor(gx, gy, e);
                    painted = true;
                } else {
                    int e = distToDirt(dirt, PW, px, py);            // 1..3, 4 = jauh
                    if (k == 2) {
                        out[y * W + x] = shade(GrassGround.plainGrass(gx, gy), e);
                        painted = true;
                    } else if (e <= 2) {
                        // rumput biasa: cuma bayangan tipis di atas GrassGround
                        int a = e == 1 ? 0x96 : 0x34;
                        out[y * W + x] = (a << 24) | RIM_G;
                        painted = true;
                    }
                }
            }
        }
        if (!painted) return null;

        BufferedImage img = new BufferedImage(W, W, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, W, out, 0, W);
        return new IceGround.Result(img, new boolean[size * size]);
    }

    // ------------------------------------------------------------------ bentuk

    /** goyangan tepi dalam piksel (-3..3): gelombang lebar (~13 px) + riak halus (~5 px) */
    private static int wobble(int gx, int gy, int s) {
        float n = (WorldGen.vnoise(gx * 0.075f + 3f, gy * 0.075f + 11f, s) - 0.5f) * 4.4f
                + (WorldGen.vnoise(gx * 0.21f + 7f, gy * 0.21f + 2f, s + 1) - 0.5f) * 1.9f;
        int v = Math.round(n);
        return v < -3 ? -3 : (v > 3 ? 3 : v);
    }

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DY = {0, 0, 1, -1, 1, -1, 1, -1};

    /** jarak (1..3) ke piksel rumput terdekat dalam 8 arah; 4 kalau tidak ada. Air / rumah dianggap bukan rumput. */
    private static int distToGrass(boolean[] dirt, byte[] cls, int PW, int px, int py) {
        for (int k = 1; k <= 3; k++) {
            for (int d = 0; d < 8; d++) {
                int j = (py + DY[d] * k) * PW + (px + DX[d] * k);
                if (cls[j] != 0 && !dirt[j]) return k;
            }
        }
        return 4;
    }

    /** jarak (1..3) ke piksel tanah terdekat dalam 8 arah; 4 kalau tidak ada */
    private static int distToDirt(boolean[] dirt, int PW, int px, int py) {
        for (int k = 1; k <= 3; k++) {
            for (int d = 0; d < 8; d++) {
                if (dirt[(py + DY[d] * k) * PW + (px + DX[d] * k)]) return k;
            }
        }
        return 4;
    }

    // ------------------------------------------------------------------ warna

    private static int dirtColor(int gx, int gy, int e) {
        float w = WorldGen.rnd(gx, gy, NS3);

        // belang tua / muda berukuran besar + gumpalan tanah kecil
        float m = 0.55f * WorldGen.fbm(gx * 0.032f, gy * 0.032f, NS1, 3)
                + 0.45f * WorldGen.vnoise(gx * 0.115f + 9f, gy * 0.115f + 4f, NS2);
        float clod = WorldGen.vnoise(gx * 0.42f + 5f, gy * 0.42f + 13f, NS4) - 0.5f;
        float dry = WorldGen.fbm(gx * 0.020f + 60f, gy * 0.020f + 10f, NS5, 3);
        float damp = WorldGen.fbm(gx * 0.026f + 120f, gy * 0.026f + 40f, NS6, 3);

        float l = m + clod * 0.20f + (w - 0.5f) * 0.12f;
        int c;
        if (l < 0.27f) c = D_DARK;
        else if (l < 0.40f) c = D_MID_D;
        else if (l < 0.60f) c = D_MID;
        else if (l < 0.74f) c = D_LIGHT;
        else c = D_HI;

        // petak berdebu (pasir) dan petak lembap
        if (dry > 0.575f) {
            float k = Math.min(1f, (dry - 0.575f) / 0.09f);
            if (w < 0.18f + 0.62f * k) c = (l > 0.55f && w < 0.5f * k) ? D_SAND_L : D_SAND;
        } else if (damp > 0.60f) {
            float k = Math.min(1f, (damp - 0.60f) / 0.08f);
            if (w < 0.22f + 0.60f * k) c = l < 0.45f ? D_DAMP_D : D_DAMP;
        }

        // retakan tipis di tanah kering
        if (dry > 0.545f) {
            float cr = Math.abs(WorldGen.vnoise(gx * 0.055f + 31f, gy * 0.055f + 77f, NS7) - 0.5f);
            if (cr < 0.011f && w > 0.15f) c = D_DARK;
        }

        // bintik gelap / terang
        if (w < 0.013f) c = D_DEEP;
        else if (w > 0.994f) c = D_HI;

        // kerikil 2x2: terang di kiri atas, bayangan di kanan bawah
        float pr = WorldGen.rnd(gx >> 1, gy >> 1, NS8);
        if (pr < 0.0105f && e >= 2) {
            int cx = gx & 1, cy = gy & 1;
            boolean warm = WorldGen.rnd(gx >> 1, gy >> 1, NS9) > 0.6f;
            if (cx == 0 && cy == 0) return warm ? PB_WARM : PB_HI;
            if (cx == 1 && cy == 1) return PB_SH;
            return warm ? PB_WARM : PB;
        }
        // kerikil tunggal
        if (pr > 0.9935f && e >= 2) return (w > 0.5f) ? PB : PB_SH;

        // rumput kecil tumbuh di pinggir jalan (dan sangat jarang di tengah)
        float tf = WorldGen.rnd(gx >> 1, gy >> 1, NS10);
        float tp = e <= 3 ? 0.11f * (4 - e) / 3f : 0.0016f;
        if (tf < tp) return ((gy & 1) == 0) ? BLADE_L : (w > 0.4f ? BLADE_D : G_MID);

        // pinggir tanah menggelap: kesan jalan cekung
        if (e == 1) return mix(c, D_DEEP, 0.62f);
        if (e == 2) return mix(c, D_DARK, 0.34f);
        if (e == 3) return mix(c, D_DARK, 0.14f);
        return c;
    }

    /** rumput di tile tepi: bayangan di sebelah tanah, sama dengan yang dipasang di atas GrassGround */
    private static int shade(int grass, int e) {
        if (e == 1) return mix(grass, 0xFF000000 | RIM_G, 0.60f);
        if (e == 2) return mix(grass, 0xFF000000 | RIM_G, 0.20f);
        return grass;
    }

    // ------------------------------------------------------------------ util

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = (int) (ar + (br - ar) * t + 0.5f), g = (int) (ag + (bg - ag) * t + 0.5f), bl = (int) (ab + (bb - ab) * t + 0.5f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
