package bahan;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Air dunia yang realistis untuk semua tile air (dan tepi pantainya), tanpa aset gambar baru.
 *
 * Cara kerja:
 *  1. Satu tekstur air "dunia" 6x6 tile dibuat sekali pas load, WF frame. Isinya tinggi permukaan dari jumlah gelombang
 *     (swell lebar, ombak sedang, riak halus) yang nyambung ke segala arah dan nyambung dari frame terakhir ke pertama.
 *     Tiap piksel dihitung dari kemiringan permukaannya: kilap matahari (specular), terang-gelap, warna kedalaman yang
 *     berubah pelan, pendar puncak ombak, dan jaring cahaya (caustic) tipis. Resolusi penuh, bukan piksel seni.
 *  2. Tile air penuh cukup menggambar potongan 48x48 dari tekstur itu. Posisi potongan ditentukan dari kolom/baris tile,
 *     jadi danau yang luas kelihatan satu permukaan air yang sama.
 *  3. Tile tepi pantai: air animasi digambar dulu, lalu "lapisan darat" di atasnya = gambar tile aslinya dengan piksel
 *     airnya dilubangi, ditambah air dangkal (hijau-kebiruan, memudar ke laut) dan buih ombak yang maju-mundur di garis pantai.
 *     Bentuk pantai (rumput, tebing coklat, dst.) tidak berubah sama sekali.
 *
 * Warna air dibuat tetap biru (b > r + 40) supaya efek pantulan / tebing di Gfx.Renderer.water() tetap mengenali tile airnya.
 * artPixel() + palet lama dipertahankan karena masih dipakai WaterPortalArt.
 */
public final class WaterAnimator {

    /** piksel seni per sisi tile */
    public static final int ART = 16;
    /** sisi tekstur dalam piksel seni (6 tile) */
    public static final int N = 96;
    /** jumlah frame satu putaran loop untuk artPixel (dipakai WaterPortalArt) */
    public static final int F = 24;
    /** lama satu frame artPixel (ms) */
    public static final int FRAME_MS = 110;

    /** jumlah frame air dunia (lebih rapat dari F supaya gerak halus). Satu putaran = WF * WORLD_FRAME_MS = 2,64 detik. */
    static final int WF = 48;
    static final int WORLD_FRAME_MS = 55;

    private static final double TAU = Math.PI * 2.0;

    // palet lama (artPixel / WaterPortalArt). BASE harus sama dengan warna air di tile aslinya (59,143,202).
    static final int BASE    = 0x3B8FCA;
    static final int DEEP    = 0x2F80BE;
    static final int LIGHT   = 0x60AADC;
    static final int CREST   = 0x9CD4F2;
    static final int SPARK   = 0xEEF9FF;
    static final int SWELL_L = 0x4195CE;
    static final int SWELL_D = 0x3689C5;

    // warna air realistis (RGB 0..255) -- ubah di sini untuk menyetel tampilan
    private static final double[] C_DEEP  = { 30, 100, 168 };   // laut dalam
    private static final double[] C_MID   = { 50, 132, 196 };   // permukaan biasa
    private static final double[] C_LIGHT = { 92, 176, 224 };   // pendar puncak ombak
    private static final double[] C_SKY   = { 170, 214, 242 };  // pantulan langit
    private static final double[] C_SUN   = { 255, 250, 236 };  // kilap matahari
    private static final double[] C_SHALLOW = { 96, 206, 218 }; // air dangkal dekat pantai
    private static final double[] C_FOAM  = { 244, 251, 255 };  // buih
    private static final double SHALLOW_RANGE = 5.5;            // lebar air dangkal (piksel seni)
    private static final double SHALLOW_ALPHA = 0.62;

    private final int tile;      // sisi tile dalam piksel layar (48)
    private final int px;        // piksel layar per piksel seni (3)
    private final int period;    // sisi tekstur dalam tile (6)
    private final BufferedImage[] frames;
    private final BufferedImage[][] overlayOf;           // per index tile; null = air penuh
    private final boolean[] handled;
    private int cur = 0;

    public WaterAnimator(BufferedImage[] tileImages, int tileSize) {
        this.px = Math.max(1, tileSize / ART);
        this.tile = px * ART;
        this.period = N / ART;
        this.handled = new boolean[tileImages.length];
        this.overlayOf = new BufferedImage[tileImages.length][];
        this.frames = renderWorldFrames(px);

        Map<BufferedImage, BufferedImage[]> cache = new IdentityHashMap<>();
        for (int i = 0; i < tileImages.length; i++) {
            if (tileImages[i] == null || !WaterCollision.isWaterTile(i)) continue;
            handled[i] = true;
            BufferedImage src = tileImages[i];
            if (!cache.containsKey(src)) cache.put(src, buildShore(src, px));
            overlayOf[i] = cache.get(src);
        }
    }

    /** true kalau tile index ini digambar oleh WaterAnimator */
    public boolean handles(int tileIndex) {
        return tileIndex >= 0 && tileIndex < handled.length && handled[tileIndex];
    }

    /** Panggil sekali per frame gambar (sebelum menggambar tile), supaya semua tile pakai frame yang sama. */
    public void beginFrame() {
        cur = (int) ((System.nanoTime() / 1_000_000L / WORLD_FRAME_MS) % WF);
    }

    /** Untuk tes: paksa frame tertentu. */
    public void setFrame(int f) {
        cur = ((f % WF) + WF) % WF;
    }

    public int getFrame() {
        return cur;
    }

    /**
     * Gambar satu tile air.
     * @param col,row kolom/baris tile di peta (menentukan potongan tekstur dan fase buih)
     * @param sx,sy   posisi kiri-atas di layar
     * @param size    ukuran tile di layar
     */
    public void drawTile(Graphics2D g2, int tileIndex, int col, int row, int sx, int sy, int size) {
        int tx = Math.floorMod(col, period) * tile;
        int ty = Math.floorMod(row, period) * tile;
        g2.drawImage(frames[cur], sx, sy, sx + size, sy + size, tx, ty, tx + tile, ty + tile, null);

        BufferedImage[] ov = overlayOf[tileIndex];
        if (ov != null) {
            // fase buih bergeser per tile -> buih bergelombang menyusuri pantai, bukan kedip serentak
            int f = Math.floorMod(cur + 3 * (col + row), WF);
            g2.drawImage(ov[f], sx, sy, size, size, null);
        }
    }

    // ------------------------------------------------------------------ tekstur air dunia

    /** Gelombang: kx, ky = jumlah siklus per tekstur (bilangan bulat), m = siklus waktu per loop, amp = tinggi (piksel), ph = fase awal. */
    private static final double[][] WAVES = {
        // swell lebar & pelan
        { 1,  2, 1, 3.0, 0.4 }, { 2, -1, 1, 2.6, 2.0 }, { -2, -3, 1, 2.0, 4.1 }, { 3, -2, 1, 1.4, 1.3 },
        // ombak sedang
        { 4,  1, 2, 0.85, 1.1 }, { -3, 4, 2, 0.75, 3.3 }, { 5, -3, 2, 0.60, 5.2 }, { 1, -6, 1, 0.55, 0.9 },
        // riak halus
        { 13, 7, 3, 0.20, 2.2 }, { -11, 15, 4, 0.17, 4.4 }, { 21, -6, 3, 0.13, 0.3 }, { -9, -19, 5, 0.11, 5.9 }, { 17, 17, 4, 0.08, 1.7 },
    };

    private static final int SWELLS = 4;                 // 4 gelombang pertama = swell lebar (nggak ikut bikin kilap)
    private static final double SLOPE_GAIN = 1.5;
    private static final double SPEC_SLOPE_GAIN = 3.4;
    private static final double SPEC_POWER = 70;
    private static final double SPEC_GAIN = 0.9;

    /** WF frame tekstur air dunia, tiap sisi N*px piksel layar. Periodik di x, y, dan waktu. */
    static BufferedImage[] renderWorldFrames(int px) {
        final int S = N * px;
        final int P = S * S;
        final int W = WAVES.length;

        // bagian yang tidak tergantung waktu: sin/cos fase ruang tiap gelombang di tiap piksel
        final float[][] sa = new float[W][P];
        final float[][] ca = new float[W][P];
        IntStream.range(0, S).parallel().forEach(y -> {
            double v = (y + 0.5) / S;
            for (int x = 0; x < S; x++) {
                double u = (x + 0.5) / S;
                int p = y * S + x;
                for (int i = 0; i < W; i++) {
                    double a = TAU * (WAVES[i][0] * u + WAVES[i][1] * v) + WAVES[i][4];
                    sa[i][p] = (float) Math.sin(a);
                    ca[i][p] = (float) Math.cos(a);
                }
            }
        });

        // arah cahaya (dari kiri-atas), vektor setengah buat kilap
        final double[] L = norm(-0.50, -0.60, 0.62);
        final double[] H = norm(L[0], L[1], L[2] + 1.0);
        final double[] Ls = norm(-0.40, -0.50, 0.77);

        final BufferedImage[] out = new BufferedImage[WF];
        IntStream.range(0, WF).parallel().forEach(f -> {
            double tau = (double) f / WF;
            double[] cb = new double[W], sb = new double[W];
            for (int i = 0; i < W; i++) {
                double b = TAU * WAVES[i][2] * tau;
                cb[i] = Math.cos(b);
                sb[i] = Math.sin(b);
            }
            int[] data = new int[P];
            for (int y = 0; y < S; y++) {
                double v = (y + 0.5) / S;
                for (int x = 0; x < S; x++) {
                    int p = y * S + x;
                    double u = (x + 0.5) / S;
                    double h = 0, hx = 0, hy = 0, fx2 = 0, fy2 = 0;   // fx2, fy2: kemiringan dari ombak sedang + riak saja (buat kilap)
                    for (int i = 0; i < W; i++) {
                        // sin(A - B), cos(A - B)
                        double s = sa[i][p] * cb[i] - ca[i][p] * sb[i];
                        double c = ca[i][p] * cb[i] + sa[i][p] * sb[i];
                        double amp = WAVES[i][3];
                        h += amp * s;
                        double d = amp * TAU / S * c;
                        hx += d * WAVES[i][0];
                        hy += d * WAVES[i][1];
                        if (i >= SWELLS) {
                            fx2 += d * WAVES[i][0];
                            fy2 += d * WAVES[i][1];
                        }
                    }
                    // normal permukaan
                    double nx = -hx * SLOPE_GAIN, ny = -hy * SLOPE_GAIN, nz = 1.0;
                    double il = 1.0 / Math.sqrt(nx * nx + ny * ny + 1.0);
                    nx *= il; ny *= il; nz *= il;

                    // warna dasar: kedalaman berubah pelan (patch lebar yang geser)
                    double dv = 0.5 + 0.25 * Math.sin(TAU * (1 * u + 1 * v - tau) + 0.7)
                                    + 0.25 * Math.sin(TAU * (-2 * u + 1 * v + tau) + 2.1);
                    double[] col = mix(C_DEEP, C_MID, smooth(0.10, 0.90, dv));

                    // terang-gelap dari kemiringan terhadap cahaya
                    double lit = (nx * Ls[0] + ny * Ls[1] + nz * Ls[2]) - Ls[2];
                    double k = Math.max(0.78, Math.min(1.32, 1.0 + 1.25 * lit));
                    // pendar puncak ombak
                    double crest = smooth(0.35, 1.0, h / 4.6 + 0.25);
                    col = mix(col, C_LIGHT, 0.20 * crest);
                    // pantulan langit di sisi yang miring
                    col = mix(col, C_SKY, 0.03 + 0.9 * (1.0 - nz));
                    double r = col[0] * k, g = col[1] * k, b = col[2] * k;

                    // jaring cahaya tipis (caustic)
                    double r1 = 1.0 - Math.abs(Math.sin(TAU * (6 * u - 2 * v + tau) + 0.8 * Math.sin(TAU * (2 * u + 3 * v) - tau)));
                    double r2 = 1.0 - Math.abs(Math.sin(TAU * (-3 * u + 7 * v - tau) + 0.8 * Math.sin(TAU * (4 * u - v) + tau)));
                    double web = Math.pow(Math.max(0.0, r1 * r2), 7.0);
                    r += 14 * web; g += 18 * web; b += 17 * web;

                    // kilap matahari
                    double sx = -fx2 * SPEC_SLOPE_GAIN, sy = -fy2 * SPEC_SLOPE_GAIN;
                    double sl = 1.0 / Math.sqrt(sx * sx + sy * sy + 1.0);
                    double nh = Math.max(0.0, (sx * H[0] + sy * H[1] + H[2]) * sl);
                    double spec = SPEC_GAIN * Math.pow(nh, SPEC_POWER);
                    r += C_SUN[0] * spec; g += C_SUN[1] * spec; b += C_SUN[2] * spec;

                    data[p] = (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
                }
            }
            BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_RGB);
            img.setRGB(0, 0, S, S, data, 0, S);
            out[f] = img;
        });
        return out;
    }

    private static double[] norm(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return new double[] { x / l, y / l, z / l };
    }

    private static double[] mix(double[] a, double[] b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new double[] { a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t };
    }

    private static double smooth(double e0, double e1, double x) {
        double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static int clamp(double v) {
        return v < 0 ? 0 : v > 255 ? 255 : (int) (v + 0.5);
    }

    /** Warna satu piksel seni (x,y) pada frame t. Rumusnya sengaja dibuat periodik di x, y (N) dan t (F). */
    static int artPixel(int xi, int yi, int ti) {
        double x = xi, y = yi, t = ti;
        int c = BASE;

        // ayunan lebar & pelan (dua warna tipis)
        double sw = Math.sin(TAU * (1 * x / N + 2 * y / N - t / F) + 0.4)
                  + 0.8 * Math.sin(TAU * (-2 * x / N + 1 * y / N - t / F) + 2.0)
                  + 0.5 * Math.sin(TAU * (3 * x / N - 1 * y / N + 2 * t / F));
        if (sw > 1.05) c = SWELL_L;
        if (sw < -1.15) c = SWELL_D;

        // garis riak putus-putus: baris bergelombang yang geser ke samping
        double wob = 0.55 * Math.sin(TAU * (2 * x / N - t / F))
                   + 0.35 * Math.sin(TAU * (5 * x / N + 1.0 * t / F) + 1.3)
                   + 0.25 * Math.sin(TAU * (3 * y / N));
        double s = 10 * y / N + wob / 8.0;
        double fr = s - Math.floor(s);
        double dash = Math.sin(TAU * (3 * x / N - t / F) + 2.2 * Math.sin(TAU * (y / N)))
                    + 0.6 * Math.sin(TAU * (7 * x / N + 2 * t / F) + 0.7 * Math.sin(TAU * 2 * y / N));
        boolean on = dash > 0.30;
        if (on && fr >= 0.105 && fr < 0.21) c = DEEP;     // bayangan tipis di bawah riak
        if (on && fr > 0.0 && fr < 0.105) c = LIGHT;       // riak

        // garis kilau lebih terang, lebih jarang, geser ke arah lain
        double wob2 = 0.5 * Math.sin(TAU * (3 * x / N + t / F) + 0.8)
                    + 0.3 * Math.sin(TAU * (4 * x / N - 2 * t / F));
        double s2 = 7 * y / N + wob2 / 8.0 + 0.37;
        double fr2 = s2 - Math.floor(s2);
        double dash2 = Math.sin(TAU * (2 * x / N + t / F) + 1.0 + 1.5 * Math.sin(TAU * (2 * y / N)));
        if (dash2 > 0.88 && fr2 > 0.0 && fr2 < 0.145) c = CREST;

        // kilatan kecil
        double sp = Math.sin(TAU * (11 * x / N + 7 * y / N - 3 * t / F))
                  + Math.sin(TAU * (-9 * x / N + 13 * y / N + 2 * t / F) + 1.0);
        if (sp > 1.985) c = SPARK;
        return c;
    }

    // ------------------------------------------------------------------ lapisan darat + air dangkal + buih

    /**
     * Bikin WF frame lapisan darat untuk satu gambar tile tepi pantai.
     * Piksel yang warnanya persis warna air dilubangi (transparan), sisanya (rumput, tebing, dll.) tetap.
     * Piksel air dekat darat diberi air dangkal yang memudar ke laut, dan buih yang maju-mundur mengikuti ombak.
     * @return null kalau gambarnya air penuh (tidak ada darat), tidak perlu lapisan.
     */
    static BufferedImage[] buildShore(BufferedImage src, int px) {
        int w = src.getWidth(), h = src.getHeight();
        int bw = Math.max(1, w / ART), bh = Math.max(1, h / ART);
        int[] rgb = new int[ART * ART];
        boolean[] land = new boolean[ART * ART];
        boolean[] clear = new boolean[ART * ART];   // transparan (bukan air, bukan darat)
        int landCount = 0;
        for (int ay = 0; ay < ART; ay++) {
            for (int ax = 0; ax < ART; ax++) {
                int p = src.getRGB(Math.min(w - 1, ax * bw + bw / 2), Math.min(h - 1, ay * bh + bh / 2));
                int i = ay * ART + ax;
                rgb[i] = p & 0xFFFFFF;
                clear[i] = ((p >>> 24) & 0xFF) < 128;
                boolean water = !clear[i] && (p & 0xFFFFFF) == BASE;
                land[i] = !water && !clear[i];
                if (land[i]) landCount++;
            }
        }
        if (landCount == 0) return null;

        // jarak tiap piksel seni ke piksel darat terdekat (satuan piksel seni)
        double[] dist = new double[ART * ART];
        for (int ay = 0; ay < ART; ay++) {
            for (int ax = 0; ax < ART; ax++) {
                double best = 99;
                for (int by = 0; by < ART; by++) {
                    for (int bx = 0; bx < ART; bx++) {
                        if (!land[by * ART + bx]) continue;
                        double dx = ax - bx, dy = ay - by;
                        double d = Math.sqrt(dx * dx + dy * dy);
                        if (d < best) best = d;
                    }
                }
                dist[ay * ART + ax] = best;
            }
        }

        // sisi tile yang seluruhnya air: tetangganya kemungkinan laut biasa, jadi air dangkal dipudarkan menuju sisi itu (nggak ada garis sambungan)
        boolean topWater = true, botWater = true, leftWater = true, rightWater = true;
        for (int k = 0; k < ART; k++) {
            if (land[k] || clear[k]) topWater = false;
            if (land[(ART - 1) * ART + k] || clear[(ART - 1) * ART + k]) botWater = false;
            if (land[k * ART] || clear[k * ART]) leftWater = false;
            if (land[k * ART + ART - 1] || clear[k * ART + ART - 1]) rightWater = false;
        }

        final int size = ART * px;
        BufferedImage[] out = new BufferedImage[WF];
        final boolean fTop = topWater, fBot = botWater, fLeft = leftWater, fRight = rightWater;
        IntStream.range(0, WF).parallel().forEach(f -> {
            double phi = (double) f / WF;
            double swell = 0.5 - 0.5 * Math.cos(TAU * phi);   // 0..1: ombak maju lalu mundur
            int[] data = new int[size * size];
            for (int y = 0; y < size; y++) {
                double fy = (y + 0.5) / px;
                int ay = Math.min(ART - 1, (int) fy);
                double v = (y + 0.5) / size;
                for (int x = 0; x < size; x++) {
                    double fx = (x + 0.5) / px;
                    int ax = Math.min(ART - 1, (int) fx);
                    int i = ay * ART + ax;
                    if (land[i]) { data[y * size + x] = 0xFF000000 | rgb[i]; continue; }
                    if (clear[i]) continue;
                    double u = (x + 0.5) / size;

                    double d = Math.max(0.0, bilinear(dist, fx - 0.5, fy - 0.5) - 0.5);   // jarak ke tepi darat (piksel seni)
                    double fade = 1.0;
                    if (fTop)   fade = Math.min(fade, smooth(0, 4, fy));
                    if (fBot)   fade = Math.min(fade, smooth(0, 4, ART - fy));
                    if (fLeft)  fade = Math.min(fade, smooth(0, 4, fx));
                    if (fRight) fade = Math.min(fade, smooth(0, 4, ART - fx));

                    // air dangkal
                    double aS = SHALLOW_ALPHA * Math.pow(Math.max(0.0, 1.0 - d / SHALLOW_RANGE), 1.35) * fade;

                    // buih: garis ombak yang maju-mundur, pecah-pecah, plus renda tipis di bibir pantai
                    double front = 0.95 + 1.5 * swell + 0.30 * Math.sin(TAU * (3 * u + 2 * v) - TAU * 2 * phi);
                    double band = 1.0 - Math.abs(d - (front - 0.4)) / 0.62;
                    double brk = 0.5 + 0.5 * Math.sin(TAU * (5 * u + 3 * v) - TAU * 3 * phi + 1.1);
                    double aF = Math.max(0.0, band) * (0.35 + 0.65 * brk) * 0.95;
                    double lace = Math.max(0.0, 1.0 - d / 0.85) * (0.55 + 0.45 * Math.sin(TAU * (7 * u - 4 * v) + TAU * phi)) * (0.45 + 0.5 * swell);
                    double trail = Math.max(0.0, 1.0 - Math.abs(d - (front + 1.7)) / 0.45) * (0.25 + 0.75 * Math.max(0.0, Math.sin(TAU * (4 * u - 5 * v) - TAU * 2 * phi))) * 0.40 * (0.3 + 0.7 * swell);
                    double a2 = Math.max(aF, Math.max(lace * 0.85, trail)) * (0.35 + 0.65 * fade);
                    a2 = Math.min(0.96, a2);

                    double oa = a2 + aS * (1.0 - a2);
                    if (oa < 0.004) continue;
                    double r = (C_FOAM[0] * a2 + C_SHALLOW[0] * aS * (1 - a2)) / oa;
                    double g = (C_FOAM[1] * a2 + C_SHALLOW[1] * aS * (1 - a2)) / oa;
                    double b = (C_FOAM[2] * a2 + C_SHALLOW[2] * aS * (1 - a2)) / oa;
                    data[y * size + x] = (clamp(oa * 255) << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
                }
            }
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, size, size, data, 0, size);
            out[f] = img;
        });
        return out;
    }

    private static double bilinear(double[] grid, double gx, double gy) {
        int x0 = (int) Math.floor(gx), y0 = (int) Math.floor(gy);
        double tx = gx - x0, ty = gy - y0;
        double a = cell(grid, x0, y0), b = cell(grid, x0 + 1, y0), c = cell(grid, x0, y0 + 1), d = cell(grid, x0 + 1, y0 + 1);
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty;
    }

    private static double cell(double[] grid, int x, int y) {
        x = Math.max(0, Math.min(ART - 1, x));
        y = Math.max(0, Math.min(ART - 1, y));
        return grid[y * ART + x];
    }
}
