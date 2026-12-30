package Entitas;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * Tampilan Royal Wizard (penyihir BAIK penjaga istana): jubah biru kerajaan, topi lancip biru berpita putih dengan bintang
 * emas, janggut dan rambut putih panjang, mata biru muda. Kebalikan dari Wizard api yang ungu-oranye di biome terkutuk.
 *
 * Sama kayak {@link WizardLook}: nggak ada file gambar baru. Badan dan baju diambil PERSIS dari aset player (pose, ukuran
 * 64x64, dan animasi jalannya sama), lalu warnanya ditukar lewat kode dan topi + janggut digambar di atas kepala. Posisi
 * topi / janggut dihitung dari kepala tiap frame, jadi ikut naik-turun pas jalan.
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan (sama dengan GuardianLook / WizardLook).
 */
final class RoyalWizardLook {

    static final int DOWN = 0, UP = 1, LEFT = 2, RIGHT = 3;
    static final int WALK_FRAMES = 6;
    static final int CAST_FRAMES = 4;
    static final int DEAD_FRAMES = 3;
    /** Ukuran frame sumber (px). Digambar 2 x tileSize, sama kayak sprite player. */
    static final int SRC = 64;

    private static RoyalWizardLook instance;

    final BufferedImage[][] walk = new BufferedImage[4][WALK_FRAMES];
    final BufferedImage[] idle = new BufferedImage[4];
    final BufferedImage[] meteor = new BufferedImage[4];     // pose merapal meteor
    final BufferedImage[][] cast = new BufferedImage[4][CAST_FRAMES];
    final BufferedImage[][] dead = new BufferedImage[4][DEAD_FRAMES];

    static synchronized RoyalWizardLook get() {
        if (instance == null) instance = new RoyalWizardLook();
        return instance;
    }

    private RoyalWizardLook() {
        String[] body = { "Front", "Back", "Left", "Right" };
        for (int d = 0; d < 4; d++) {
            String b = body[d];
            for (int i = 0; i < WALK_FRAMES; i++)
                walk[d][i] = compose(load("/Aset/" + b + "Walk" + (i + 1) + ".png"),
                        load("/Aset/Cloth" + b + "Walk (" + (i + 1) + ").png"), d);
            idle[d] = compose(load("/Aset/" + b + "Idle1.png"), load("/Aset/Cloth" + b + "Idle.png"), d);

            // cast = frame dorong tangan, sama persis dengan serang mage pasukan (WarLook); mati = frame mati player (topi / janggut cuma di frame pertama)
            for (int i = 0; i < CAST_FRAMES; i++)
                cast[d][i] = compose(load("/Aset/" + b + " (" + (i + 1) + ").png"),
                        load("/Aset/BaseCloth" + b + " (" + (i + 1) + ").png"), d);
            meteor[d] = compose(load("/Aset/" + b + "Attack (3).png"), load("/Aset/BaseCloth" + b + "2 (3).png"), d);
            for (int i = 0; i < DEAD_FRAMES; i++)
                dead[d][i] = compose(load("/Aset/Char" + b + "Dead (" + (i + 1) + ").png"),
                        load("/Aset/CharDead" + b + "Cloth (" + (i + 1) + ").png"), d, i == 0);
        }
    }

    private static BufferedImage load(String path) {
        try (InputStream is = RoyalWizardLook.class.getResourceAsStream(path)) {
            if (is == null) throw new IOException("tidak ada");
            return ImageIO.read(is);
        } catch (IOException | RuntimeException e) {
            System.err.println("[RoyalWizard] sprite player nggak ketemu: " + path);
            return new BufferedImage(SRC, SRC, BufferedImage.TYPE_INT_ARGB);
        }
    }

    // =====================================================================  komposisi

    /** Badan player + baju yang sudah ditukar warnanya + rambut, janggut, dan topi. */
    private static BufferedImage compose(BufferedImage body, BufferedImage cloth, int dir) {
        return compose(body, cloth, dir, true);
    }

    private static BufferedImage compose(BufferedImage body, BufferedImage cloth, int dir, boolean dressUp) {
        int w = body.getWidth(), h = body.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] src = body.getRGB(0, 0, w, h, null, 0, w);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            if ((src[i] >>> 24) == 0) continue;
            px[i] = eyes(src[i]);
        }
        if (cloth != null) {
            int cw = Math.min(w, cloth.getWidth()), ch = Math.min(h, cloth.getHeight());
            for (int y = 0; y < ch; y++) {
                for (int x = 0; x < cw; x++) {
                    int c = cloth.getRGB(x, y);
                    if ((c >>> 24) == 0) continue;
                    px[y * w + x] = robe(c);
                }
            }
        }
        out.setRGB(0, 0, w, h, px, 0, w);
        if (dressUp) dress(out, src, w, h, dir);
        return out;
    }

    // =====================================================================  warna

    private static final int[] BLUE = { 0x14295C, 0x2349A0, 0x3F76DB, 0x8CBDFF };   // jubah: gelap -> terang
    private static final int[] TRIM = { 0x4D3B20, 0xC9A74A, 0xF4F0E4 };            // sepatu / sabuk emas / rompi krem

    private static final int WHITE = 0xF3F6FB, GREY = 0xC4CFE0, SHADE = 0x8E9DB8;   // rambut & janggut
    private static final int OUT = 0x0E1A38;
    private static final int HAT_DARK = 0x1D3A82, HAT_MID = 0x2F5BC0, HAT_LIGHT = 0x6FA0F0;
    private static final int GOLD = 0xE8B830, GOLD_L = 0xFFE27A;

    /** Mata putih badan player jadi biru muda bercahaya. */
    private static int eyes(int argb) {
        if ((argb & 0xFFFFFF) == 0xF8F8F8) return (argb & 0xFF000000) | 0x6FD0FF;
        return argb;
    }

    /** Tukar warna satu piksel baju player: yang berwarna (merah baju, biru celana) jadi biru kerajaan, krem / abu jadi emas-krem. */
    private static int robe(int argb) {
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        float[] hsb = Color.RGBtoHSB(r, g, b, null);
        float s = hsb[1], v = hsb[2];
        if (v < 0.14f) return argb;                       // outline
        int to;
        if (s < 0.30f) {                                  // krem / abu
            to = v < 0.50f ? TRIM[0] : v < 0.72f ? TRIM[1] : TRIM[2];
        } else {                                          // merah / biru
            to = v < 0.30f ? BLUE[0] : v < 0.47f ? BLUE[1] : v < 0.66f ? BLUE[2] : BLUE[3];
        }
        return (a << 24) | to;
    }

    // =====================================================================  rambut, janggut, topi

    private static boolean opaque(int[] px, int w, int h, int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h && (px[y * w + x] >>> 24) != 0;
    }

    private static void put(BufferedImage img, int x, int y, int rgb) {
        if (x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight()) return;
        img.setRGB(x, y, 0xFF000000 | rgb);
    }

    /** Baris-baris kepala dihitung dari piksel badan paling atas, jadi pas di tiap pose (badan polos, tanpa baju). */
    private static void dress(BufferedImage img, int[] body, int w, int h, int dir) {
        int top = -1;
        for (int y = 0; y < h && top < 0; y++)
            for (int x = 0; x < w; x++)
                if (opaque(body, w, h, x, y)) { top = y; break; }
        if (top < 0) return;

        long sum = 0;
        int n = 0;
        for (int y = top; y <= Math.min(h - 1, top + 2); y++)
            for (int x = 0; x < w; x++)
                if (opaque(body, w, h, x, y)) { sum += x; n++; }
        int cx = (int) Math.round(sum / (double) Math.max(1, n));

        drawHair(img, body, w, h, dir, top, cx);
        drawBeard(img, body, w, h, dir, top);
        drawHat(img, dir, top, cx);
    }

    /** Ujung kiri / kanan badan di baris y (-1 kalau kosong). */
    private static int edge(int[] body, int w, int h, int y, boolean right) {
        if (right) { for (int x = w - 1; x >= 0; x--) if (opaque(body, w, h, x, y)) return x; }
        else       { for (int x = 0; x < w; x++)      if (opaque(body, w, h, x, y)) return x; }
        return -1;
    }

    /**
     * Rambut putih panjang: pelipis di depan, seluruh belakang kepala, dan ekornya yang jatuh ke punggung. Kepala player cuma
     * 10 baris (top..top+9) dan matanya di baris top+8 / top+9, jadi rambut dan janggut dijaga di luar titik mata.
     */
    private static void drawHair(BufferedImage img, int[] body, int w, int h, int dir, int top, int cx) {
        for (int r = top + 4; r <= top + 9; r++) {
            int l = edge(body, w, h, r, false), rt = edge(body, w, h, r, true);
            if (l < 0) continue;
            for (int x = l; x <= rt; x++) {
                if (!opaque(body, w, h, x, r)) continue;
                boolean hair;
                if (dir == UP) hair = true;                              // belakang kepala: semua rambut
                else if (dir == DOWN) hair = x - l < 2 || rt - x < 2;    // depan: cuma pelipis kiri-kanan
                else if (dir == RIGHT) hair = x < cx - 1;                // samping: bagian belakang kepala
                else hair = x > cx + 1;
                if (hair) put(img, x, r, (x + r) % 5 == 0 ? GREY : WHITE);
            }
        }
        if (dir == DOWN) return;                                         // dari depan, ekornya tertutup badan
        int[] tail = { 8, 8, 6, 6, 4, 2 };
        int mid = dir == UP ? cx : dir == RIGHT ? cx - 4 : cx + 4;
        for (int i = 0; i < tail.length; i++) {
            int r = top + 10 + i, x0 = mid - tail[i] / 2;
            for (int x = x0; x < x0 + tail[i]; x++)
                put(img, x, r, (x == x0 + tail[i] - 1 || i == tail.length - 1) ? SHADE : ((x + r) % 3 == 0 ? GREY : WHITE));
        }
    }

    /** Kumis + janggut putih panjang yang jatuh ke dada, mulai tepat di bawah mata. Dari belakang nggak kelihatan. */
    private static void drawBeard(BufferedImage img, int[] body, int w, int h, int dir, int top) {
        if (dir == UP) return;
        int r0 = top + 9;                                           // baris kumis (baris mata kedua), janggut mulai di bawahnya
        if (dir == DOWN) {
            int l = edge(body, w, h, top + 7, false), rt = edge(body, w, h, top + 7, true);
            if (l < 0) return;
            int mid2 = l + rt + 1;                                  // 2 x titik tengah, supaya lebar genap tetap simetris
            int[] widths = { 4, 8, 8, 6, 6, 4, 4, 2, 2 };           // kumis sempit di antara dua mata, lalu mengerucut ke bawah
            for (int i = 0; i < widths.length; i++) {
                int r = r0 + i, wd = widths[i];
                int x0 = (mid2 - wd) / 2;
                for (int x = x0; x < x0 + wd; x++) {
                    int rgb = WHITE;
                    if (x == x0 + wd - 1 || i == widths.length - 1) rgb = SHADE;
                    else if (x == x0 + wd - 2 || (x + r) % 4 == 0) rgb = GREY;
                    put(img, x, r, rgb);
                }
            }
            return;
        }
        boolean right = dir == RIGHT;
        int fe = edge(body, w, h, top + 7, right);                  // tepi depan wajah
        if (fe < 0) return;
        int[] widths = { 3, 5, 5, 4, 4, 3, 2, 1 };
        int[] inset  = { 0, 0, 0, 0, 1, 1, 2, 2 };
        for (int i = 0; i < widths.length; i++) {
            int r = r0 + i, wd = widths[i], in = inset[i];
            for (int k = 0; k < wd; k++) {
                int x = right ? fe - in - k : fe + in + k;          // k = 0 di tepi depan
                int rgb = k == wd - 1 || i == widths.length - 1 ? SHADE : (k == wd - 2 || (x + r) % 4 == 0 ? GREY : WHITE);
                put(img, x, r, rgb);
            }
        }
    }

    /**
     * Topi lancip: kerucut biru menekuk ke belakang + pinggiran lebar + pita putih + bintang emas di tengah kerucut.
     */
    private static void drawHat(BufferedImage img, int dir, int top, int cx) {
        int face = dir == RIGHT ? 1 : dir == LEFT ? -1 : 0;     // arah hadap menyamping
        int lean = dir == RIGHT ? -1 : 1;                       // ujung topi menekuk ke belakang (depan / belakang: ke kanan layar)
        int base = top + 3;                                     // baris atas pinggiran topi (menutup dahi)
        final int H = 14;                                       // tinggi kerucut
        final double HALF = 5.2;                                // setengah lebar kerucut di dasar

        for (int k = 0; k < H; k++) {
            int y = base - 1 - k;
            double t = k / (double) H;
            int half = (int) Math.round(HALF * (1.0 - t));
            int off = (int) Math.round(lean * t * t * 6.0) + face;
            int c0 = cx + off;
            for (int x = c0 - half; x <= c0 + half; x++) {
                int rel = x - c0;
                int col;
                if (x == c0 - half || x == c0 + half) col = OUT;
                else if (k == 1 || k == 2) col = rel < 0 ? WHITE : (rel == 0 ? GREY : SHADE);           // pita putih
                else if (rel < -half / 3) col = HAT_LIGHT;
                else if (rel > half / 3) col = HAT_DARK;
                else col = HAT_MID;
                // bintang emas kecil (plus 3x3) di tengah kerucut
                if (k == 7 && Math.abs(rel) <= 1 && x > c0 - half && x < c0 + half) col = rel == 0 ? GOLD_L : GOLD;
                if ((k == 6 || k == 8) && rel == 0 && half > 1) col = GOLD;
                put(img, x, y, col);
            }
            if (half == 0) put(img, c0, y - 1, OUT);
            if (k == H - 1) { for (int x = c0 - 1; x <= c0 + 1; x++) put(img, x, y - 1, OUT); }
        }

        // ── pinggiran lebar ──
        final int brim = 8;
        int bc = cx + face;
        for (int x = bc - brim; x <= bc + brim; x++) {
            int rel = x - bc;
            boolean edge = Math.abs(rel) == brim;
            put(img, x, base, edge ? OUT : (rel < 0 ? HAT_LIGHT : HAT_MID));
            put(img, x, base + 1, edge ? OUT : HAT_DARK);
        }
        for (int x = bc - brim + 1; x <= bc + brim - 1; x++) put(img, x, base + 2, OUT);   // garis bawah pinggiran
    }
}
