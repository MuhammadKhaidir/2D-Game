package bahan;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Air dunia gaya PIXEL ART untuk semua tile air (dan tepi pantainya), tanpa aset gambar baru.
 *
 * Cara kerja:
 *  1. Satu tekstur air "dunia" 6x6 tile dibuat sekali pas load, WF frame. Isinya blok piksel BESAR (8 x 8 blok per tile,
 *     tiap blok 6 px layar) dengan palet cuma 5 warna: biru dasar, dua petak lebih gelap/terang, garis ombak putus-putus
 *     yang bergeser pelan, dan kilau putih jarang. Nyambung ke segala arah dan dari frame terakhir ke pertama.
 *  2. Tile air penuh cukup menggambar potongan 48x48 dari tekstur itu. Posisi potongan ditentukan dari kolom/baris tile,
 *     jadi danau yang luas kelihatan satu permukaan air yang sama. Frame berganti pelan (WORLD_FRAME_MS) biar terasa piksel.
 *  3. Tile tepi pantai: air animasi digambar dulu, lalu "lapisan darat" di atasnya = gambar tile aslinya dengan piksel
 *     airnya dilubangi, ditambah air dangkal (satu pita toska) dan buih putih yang maju-mundur di garis pantai, semuanya
 *     dalam blok yang sama. Bentuk pantai (rumput, tebing coklat, dst.) tidak berubah sama sekali.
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

    /** jumlah frame air dunia. Satu putaran = WF * WORLD_FRAME_MS = 2,56 detik; geraknya sengaja patah-patah biar terasa piksel. */
    static final int WF = 16;
    static final int WORLD_FRAME_MS = 160;
    /** blok air per sisi tile (tiap blok = 6 piksel layar kalau tile 48) dan per sisi tekstur dunia */
    static final int BPT = 8;
    static final int NB = (N / ART) * BPT;

    private static final double TAU = Math.PI * 2.0;

    // palet lama (artPixel / WaterPortalArt). BASE harus sama dengan warna air di tile aslinya (59,143,202).
    static final int BASE    = 0x3B8FCA;
    static final int DEEP    = 0x2F80BE;
    static final int LIGHT   = 0x60AADC;
    static final int CREST   = 0x9CD4F2;
    static final int SPARK   = 0xEEF9FF;
    static final int SWELL_L = 0x4195CE;
    static final int SWELL_D = 0x3689C5;

    // palet air pixel art (semua tetap b > r + 40 supaya dikenali Gfx.Renderer.water())
    private static final int PX_DEEP  = 0x2C7CBC;   // petak dalam + bayangan garis ombak
    private static final int PX_MID   = BASE;       // permukaan biasa
    private static final int PX_MID_L = 0x4799D3;   // petak sedikit lebih terang
    private static final int PX_LIGHT = 0x66B2E3;   // garis ombak
    private static final int PX_FOAM  = 0xC4E6F8;   // kilau / buih
    private static final int PX_SHALLOW_N = 0x58C3D8;   // air dangkal, dekat pantai
    private static final int PX_SHALLOW_F = 0x45A9D4;   // air dangkal, agak jauh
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
        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        boolean swap = oldHint != RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR;
        if (swap) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);   // blok tetap tegas saat zoom
        g2.drawImage(frames[cur], sx, sy, sx + size, sy + size, tx, ty, tx + tile, ty + tile, null);

        BufferedImage[] ov = overlayOf[tileIndex];
        if (ov != null) {
            // fase buih bergeser per tile -> buih bergelombang menyusuri pantai, bukan kedip serentak
            int f = Math.floorMod(cur + 3 * (col + row), WF);
            g2.drawImage(ov[f], sx, sy, size, size, null);
        }
        if (swap && oldHint != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
    }

    // ------------------------------------------------------------------ tekstur air dunia (blok piksel)

    /** Warna satu blok (bx, by) pada frame f. Periodik di bx, by (NB) dan f (WF), jadi tekstur nyambung ke segala arah. */
    static int blockColor(int bx, int by, int f) {
        double t = (double) f / WF, x = bx, y = by;
        int c = PX_MID;

        // petak lebar yang geser pelan: sedikit lebih gelap / lebih terang
        double pa = Math.sin(TAU * (x / NB + 2 * y / NB - t)) + 0.9 * Math.sin(TAU * (-2 * x / NB + y / NB + t) + 1.4);
        if (pa > 1.05) c = PX_MID_L;
        else if (pa < -1.10) c = PX_DEEP;

        // garis ombak: jalur 6 blok, bergoyang naik-turun satu blok, dash putus-putus yang geser ke samping
        double wob = 0.9 * Math.sin(TAU * (2 * x / NB - t) + 0.5);
        int row = Math.floorMod((int) Math.round(y + wob), NB);
        int lane = row % 6, laneId = row / 6;
        double dash = Math.sin(TAU * (3 * x / NB - t) + laneId * 2.1);
        if (dash > 0.35) {
            if (lane == 1) c = PX_LIGHT;
            else if (lane == 2) c = PX_DEEP;
            if (lane == 1 && dash > 0.93) c = PX_FOAM;
        }

        // kilau putih jarang, kedip beberapa frame
        double h = Sprite3D.rnd(bx, by, 7);
        if (h > 0.975 && Math.sin(TAU * (t + h * 40)) > 0.80) c = PX_FOAM;
        return c;
    }

    /** WF frame tekstur air dunia, tiap sisi NB * blok piksel layar. Periodik di x, y, dan waktu. */
    static BufferedImage[] renderWorldFrames(int px) {
        final int blk = Math.max(1, px * ART / BPT);
        final int S = NB * blk;
        final BufferedImage[] out = new BufferedImage[WF];
        IntStream.range(0, WF).parallel().forEach(f -> {
            int[] data = new int[S * S];
            for (int by = 0; by < NB; by++) {
                for (int bx = 0; bx < NB; bx++) {
                    int c = 0xFF000000 | blockColor(bx, by, f);
                    for (int y = by * blk; y < (by + 1) * blk; y++) {
                        int o = y * S + bx * blk;
                        for (int x = 0; x < blk; x++) data[o + x] = c;
                    }
                }
            }
            BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_RGB);
            img.setRGB(0, 0, S, S, data, 0, S);
            out[f] = img;
        });
        return out;
    }

    private static double smooth(double e0, double e1, double x) {
        double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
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

    private static final int LAND_G_DEEP = 0x3D873C, LAND_G_BASE = 0x42913F, LAND_G_LUSH = 0x479A42;

    /**
     * Ratakan warna darat gambar tile lama: rumputnya (bercak abu-hijau, hijau muda, hijau biasa) jadi tiga nada hijau yang sama
     * dengan {@link GrassGround} supaya menyatu dengan rumput di sebelahnya; tebing coklat dibiarkan.
     */
    private static boolean isGreen(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return g > r + 12 && g >= b;                    // rumput: hijau jelas lebih tinggi dari merah. Tebing coklat: merah >= hijau
    }

    private static int flatLand(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255;
        if (!isGreen(rgb)) return rgb;
        if (g >= 145 && r >= 88) return LAND_G_LUSH;    // hijau muda (5C9355, 629D5A)
        if (g < 135) return LAND_G_DEEP;                // bercak abu-hijau di pinggir (517C4C, 4D7648)
        return LAND_G_BASE;
    }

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
                rgb[i] = flatLand(p & 0xFFFFFF);
                clear[i] = ((p >>> 24) & 0xFF) < 128;
                int pr = (p >> 16) & 255, pg = (p >> 8) & 255, pb = p & 255;
                // piksel biru (sama dengan syarat Gfx.Renderer.water) = air; tile air 'water01' punya beberapa piksel biru muda
                // yang kalau dianggap darat bikin bercak air dangkal / buih di tengah laut
                boolean water = !clear[i] && ((p & 0xFFFFFF) == BASE || (pb > pr + 40 && pb >= pg - 6));
                land[i] = !water && !clear[i];
                if (land[i]) landCount++;
            }
        }
        if (landCount == 0) return null;

        // haluskan pinggir darat: gigi-gigi 1 piksel (rumput / tebing / air selang-seling) disamakan dengan mayoritas 3x3
        {
            int[] cls = new int[ART * ART];          // 0 air, 1 rumput, 2 tebing, 3 transparan
            for (int i = 0; i < cls.length; i++) {
                if (clear[i]) cls[i] = 3;
                else if (!land[i]) cls[i] = 0;
                else cls[i] = isGreen(rgb[i]) ? 1 : 2;
            }
            int[] nc = cls.clone();
            int[] nrgb = rgb.clone();
            for (int ay = 0; ay < ART; ay++) {
                for (int ax = 0; ax < ART; ax++) {
                    int i = ay * ART + ax;
                    if (cls[i] == 3) continue;
                    int[] n = new int[4];
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int yy = Math.max(0, Math.min(ART - 1, ay + dy)), xx = Math.max(0, Math.min(ART - 1, ax + dx));
                            n[cls[yy * ART + xx]]++;
                        }
                    }
                    int best = cls[i];
                    for (int k = 0; k < 3; k++) if (n[k] > n[best]) best = k;
                    if (best == cls[i]) continue;
                    nc[i] = best;
                    if (best == 1) nrgb[i] = LAND_G_BASE;
                    else if (best == 2) {
                        int c2 = 0x7A4B1F;
                        for (int dy = -1; dy <= 1; dy++)
                            for (int dx = -1; dx <= 1; dx++) {
                                int yy = Math.max(0, Math.min(ART - 1, ay + dy)), xx = Math.max(0, Math.min(ART - 1, ax + dx));
                                if (cls[yy * ART + xx] == 2) c2 = rgb[yy * ART + xx];
                            }
                        nrgb[i] = c2;
                    }
                }
            }
            landCount = 0;
            for (int i = 0; i < cls.length; i++) {
                land[i] = nc[i] == 1 || nc[i] == 2;
                rgb[i] = nrgb[i];
                if (land[i]) landCount++;
            }
            if (landCount == 0) return null;
        }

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
        final int blk = Math.max(1, px * ART / BPT);      // piksel layar per blok air (6)
        final int nb = Math.max(1, size / blk);           // blok per sisi tile (8)
        BufferedImage[] out = new BufferedImage[WF];
        final boolean fTop = topWater, fBot = botWater, fLeft = leftWater, fRight = rightWater;
        IntStream.range(0, WF).parallel().forEach(f -> {
            double phi = (double) f / WF;
            double swell = 0.5 - 0.5 * Math.cos(TAU * phi);   // 0..1: ombak maju lalu mundur

            // warna air dangkal / buih per blok (0 = air biasa, tidak digambar)
            int[] block = new int[nb * nb];
            for (int by = 0; by < nb; by++) {
                for (int bx = 0; bx < nb; bx++) {
                    double fx = (bx + 0.5) * blk / px, fy = (by + 0.5) * blk / px;    // pusat blok (piksel seni)
                    double u = (bx + 0.5) / nb, v = (by + 0.5) / nb;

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
                    double a2 = Math.max(aF, lace * 0.85) * (0.35 + 0.65 * fade);

                    int c = 0;
                    if (a2 > 0.50) c = 0xFF000000 | PX_FOAM;
                    else if (aS > 0.36) c = 0xFF000000 | PX_SHALLOW_N;
                    else if (aS > 0.16) c = 0xFF000000 | PX_SHALLOW_F;
                    block[by * nb + bx] = c;
                }
            }

            int[] data = new int[size * size];
            for (int y = 0; y < size; y++) {
                int ay = Math.min(ART - 1, y / px), by = Math.min(nb - 1, y / blk);
                for (int x = 0; x < size; x++) {
                    int ax = Math.min(ART - 1, x / px), i = ay * ART + ax;
                    if (land[i]) { data[y * size + x] = 0xFF000000 | rgb[i]; continue; }   // rgb[] sudah diratakan (flatLand)
                    if (clear[i]) continue;
                    data[y * size + x] = block[by * nb + Math.min(nb - 1, x / blk)];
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
