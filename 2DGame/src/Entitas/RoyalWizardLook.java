package Entitas;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * Tampilan Royal Wizard (penyihir BAIK penjaga istana): jubah biru kerajaan, kepala botak (tanpa topi),
 * janggut putih panjang, mata biru muda. Kebalikan dari Wizard api yang ungu-oranye di biome terkutuk.
 *
 * Sama kayak {@link WizardLook}: nggak ada file gambar baru. Badan dan baju diambil PERSIS dari aset player (pose, ukuran
 * 64x64, dan animasi jalannya sama), lalu warnanya ditukar lewat kode dan janggut digambar di wajah. Posisi
 * janggut dihitung dari kepala tiap frame, jadi ikut naik-turun pas jalan.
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

            // cast = frame dorong tangan, sama persis dengan serang mage pasukan (WarLook); mati = frame mati player (janggut cuma di frame pertama)
            for (int i = 0; i < CAST_FRAMES; i++)
                cast[d][i] = compose(load("/Aset/" + b + " (" + (i + 1) + ").png"),
                        load("/Aset/BaseCloth" + b + " (" + (i + 1) + ").png"), d);
            meteor[d] = compose(load("/Aset/" + b + "Attack (3).png"), load("/Aset/BaseCloth" + b + "2 (3).png"), d);
            for (int i = 0; i < DEAD_FRAMES; i++)
                dead[d][i] = compose(load("/Aset/Char" + b + "Dead (" + (i + 1) + ").png"),
                        load("/Aset/CharDead" + b + "Cloth (" + (i + 1) + ").png"), d, i == 0);
            if (d != UP)                    // dua frame rebah: letak muka beda, janggut ditaruh manual (belakang: muka nggak kelihatan)
                for (int i = 1; i < DEAD_FRAMES; i++) drawFallenBeard(dead[d][i], FALLEN_FACE[d][i - 1], d == RIGHT ? -1 : 1);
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

    /** Badan player (botak) + baju yang sudah ditukar warnanya + janggut. */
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

    private static final int WHITE = 0xF3F6FB, GREY = 0xC4CFE0, SHADE = 0x8E9DB8;   // janggut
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

    // =====================================================================  janggut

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

        drawBeard(img, body, w, h, dir, top);
    }

    /** Ujung kiri / kanan badan di baris y (-1 kalau kosong). */
    private static int edge(int[] body, int w, int h, int y, boolean right) {
        if (right) { for (int x = w - 1; x >= 0; x--) if (opaque(body, w, h, x, y)) return x; }
        else       { for (int x = 0; x < w; x++)      if (opaque(body, w, h, x, y)) return x; }
        return -1;
    }

    /** Titik tengah antara dua mata (x, y) di frame mati 2 dan 3, per arah. Arah belakang nggak dipakai. */
    private static final int[][][] FALLEN_FACE = {
            { {40, 24}, {38, 30} },
            null,
            { {42, 27}, {40, 34} },
            { {19, 27}, {22, 34} },
    };

    /** Janggut waktu rebah: mulai di mulut, miring ke arah dada. side = +1 miring ke kanan, -1 ke kiri. */
    private static void drawFallenBeard(BufferedImage img, int[] face, int side) {
        int[] widths = { 3, 5, 6, 5, 4, 2 };
        for (int i = 0; i < widths.length; i++) {
            int r = face[1] + 2 + i, wd = widths[i];
            int x0 = face[0] + side * (1 + i / 2) - wd / 2;
            for (int x = x0; x < x0 + wd; x++) {
                int rgb = WHITE;
                if (x == x0 + wd - 1 || i == widths.length - 1) rgb = SHADE;
                else if (x == x0 + wd - 2 || (x + r) % 4 == 0) rgb = GREY;
                put(img, x, r, rgb);
            }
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
}
