package Entitas;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * Tampilan Wizard: penyihir api penghuni biome terkutuk. Jubah ungu tua dengan sabuk dan sepatu kulit coklat, topi
 * lancip berpita emas yang ujungnya menekuk, dan mata menyala oranye.
 *
 * Sprite TIDAK digambar ulang dari nol: badan (FrontWalk1.., FrontIdle1, FrontAttack (1).., CharFrontDead (1)..) dan baju
 * (ClothFrontWalk (1).., ClothFrontIdle, BaseClothFront2 (1).., CharDeadFrontCloth (1)..) diambil PERSIS dari aset
 * player, jadi pose, ukuran 64x64, dan animasi jalan / pukul / matinya sama dengan player. Yang beda cuma tampilan:
 * warna baju ditukar lewat kode (merah / biru jadi ungu, krem jadi coklat kulit), mata putih jadi oranye, dan topi
 * digambar di atas kepala (posisinya dihitung dari kepala tiap frame, jadi ikut naik-turun pas jalan / merunduk).
 * Semuanya dibuat saat game jalan, nggak ada file gambar baru.
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan (sama dengan GuardianLook).
 * Pose sihir memakai frame pukulan player (FrontAttack 1..4), sama persis dengan pose cast Fireball player.
 */
final class WizardLook {

    static final int DOWN = 0, UP = 1, LEFT = 2, RIGHT = 3;
    static final int WALK_FRAMES = 6;
    static final int IDLE_FRAMES = 2;
    static final int CAST_FRAMES = 4;
    static final int DEAD_FRAMES = 3;
    /** Ukuran frame sumber (px). Digambar 2 x tileSize, sama kayak sprite player. */
    static final int SRC = 64;

    private static WizardLook instance;

    final BufferedImage[][] walk = new BufferedImage[4][WALK_FRAMES];
    final BufferedImage[][] idle = new BufferedImage[4][IDLE_FRAMES];
    final BufferedImage[][] cast = new BufferedImage[4][CAST_FRAMES];
    final BufferedImage[][] dead = new BufferedImage[4][DEAD_FRAMES];

    static synchronized WizardLook get() {
        if (instance == null) instance = new WizardLook();
        return instance;
    }

    private WizardLook() {
        String[] body = { "Front", "Back", "Left", "Right" };
        for (int d = 0; d < 4; d++) {
            String b = body[d];
            for (int i = 0; i < WALK_FRAMES; i++)
                walk[d][i] = compose(load("/Aset/" + b + "Walk" + (i + 1) + ".png"),
                        load("/Aset/Cloth" + b + "Walk (" + (i + 1) + ").png"), d, true);

            // idle: frame badan player (Idle1) + baju idle player. Frame ke-2 cuma tarikan napas 1 piksel (digeser di draw)
            BufferedImage idleImg = compose(load("/Aset/" + b + "Idle1.png"), load("/Aset/Cloth" + b + "Idle.png"), d, true);
            idle[d][0] = idleImg;
            idle[d][1] = idleImg;

            for (int i = 0; i < CAST_FRAMES; i++)
                cast[d][i] = compose(load("/Aset/" + b + "Attack (" + (i + 1) + ").png"),
                        load("/Aset/BaseCloth" + b + "2 (" + (i + 1) + ").png"), d, true);

            for (int i = 0; i < DEAD_FRAMES; i++)
                dead[d][i] = compose(load("/Aset/Char" + b + "Dead (" + (i + 1) + ").png"),
                        load("/Aset/CharDead" + b + "Cloth (" + (i + 1) + ").png"), d, i == 0);
        }
    }

    /** Frame buat ikon (daftar mob): wizard menghadap kanan, diam. */
    BufferedImage icon() {
        return idle[RIGHT][0];
    }

    private static BufferedImage load(String path) {
        try (InputStream is = WizardLook.class.getResourceAsStream(path)) {
            if (is == null) throw new IOException("tidak ada");
            return ImageIO.read(is);
        } catch (IOException | RuntimeException e) {
            System.err.println("[Wizard] sprite player nggak ketemu: " + path);
            return new BufferedImage(SRC, SRC, BufferedImage.TYPE_INT_ARGB);
        }
    }

    // =====================================================================  komposisi

    /** Badan player + baju yang sudah ditukar warnanya + topi (kalau hat = true). */
    private static BufferedImage compose(BufferedImage body, BufferedImage cloth, int dir, boolean hat) {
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
        if (hat) drawHat(out, src, w, h, dir);
        return out;
    }

    // =====================================================================  warna

    private static final int OUT = 0x140A2A;

    private static final int[] PURPLE = { 0x24123F, 0x3B1F6B, 0x5B30A3, 0x8A5CE0 };   // jubah: gelap -> terang
    private static final int[] LEATHER = { 0x33231A, 0x5E412A, 0x8A6540 };            // sabuk & sepatu

    /** Mata putih badan player jadi oranye menyala (api). */
    private static int eyes(int argb) {
        if ((argb & 0xFFFFFF) == 0xF8F8F8) return (argb & 0xFF000000) | 0xFFA030;
        return argb;
    }

    /**
     * Tukar warna satu piksel baju player: yang berwarna (merah baju, biru celana) jadi ungu dengan tingkat terang-gelap
     * yang sama; yang krem / abu (sabuk, rompi, sepatu) jadi coklat kulit; outline gelap dibiarkan.
     */
    private static int robe(int argb) {
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        float[] hsb = Color.RGBtoHSB(r, g, b, null);
        float s = hsb[1], v = hsb[2];
        if (v < 0.14f) return argb;                       // outline
        int to;
        if (s < 0.30f) {                                  // krem / abu
            to = v < 0.50f ? LEATHER[0] : v < 0.72f ? LEATHER[1] : LEATHER[2];
        } else {                                          // merah / biru
            to = v < 0.30f ? PURPLE[0] : v < 0.47f ? PURPLE[1] : v < 0.66f ? PURPLE[2] : PURPLE[3];
        }
        return (a << 24) | to;
    }

    // =====================================================================  topi

    private static final int HAT_DARK = 0x2F1A5C, HAT_MID = 0x4B2A8C, HAT_LIGHT = 0x7A4FD0;
    private static final int GOLD_D = 0x9A6E14, GOLD = 0xE8B830, GOLD_L = 0xFFE27A;

    private static boolean opaque(int[] px, int w, int h, int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h && (px[y * w + x] >>> 24) != 0;
    }

    private static void put(BufferedImage img, int x, int y, int rgb) {
        if (x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight()) return;
        img.setRGB(x, y, 0xFF000000 | rgb);
    }

    /**
     * Topi lancip di kepala: kerucut menekuk ke belakang + pinggiran lebar + pita emas. Titik kepala dicari dari piksel
     * badan paling atas di frame itu (badan polos, tanpa baju), jadi pas di tiap pose.
     */
    private static void drawHat(BufferedImage img, int[] body, int w, int h, int dir) {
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

        int face = dir == RIGHT ? 1 : dir == LEFT ? -1 : 0;     // arah hadap menyamping
        int lean = dir == RIGHT ? -1 : 1;                       // ujung topi menekuk ke belakang (depan / belakang: ke kanan layar)
        int base = top + 3;                                     // baris atas pinggiran topi (menutup dahi)
        final int H = 14;                                       // tinggi kerucut
        final double HALF = 5.2;                                // setengah lebar kerucut di dasar

        // ── kerucut (dari bawah ke atas) ──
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
                else if (k == 1 || k == 2) col = rel < 0 ? GOLD_L : (rel == 0 ? GOLD : GOLD_D);   // pita emas
                else if (rel < -half / 3) col = HAT_LIGHT;
                else if (rel > half / 3) col = HAT_DARK;
                else col = HAT_MID;
                put(img, x, y, col);
            }
            if (half == 0) put(img, c0, y - 1, OUT);
            // garis luar atas kerucut
            if (k == H - 1) { for (int x = c0 - 1; x <= c0 + 1; x++) put(img, x, y - 1, OUT); }
        }

        // pita emas: outline kiri-kanan ikut digambar (dua baris)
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
