package Entitas;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * Tampilan Nyx the Shadowblade (assassin): tudung gelap dengan mata ungu menyala, syal dan sabuk ungu, pakaian hitam-ungu, sepatu hitam.
 *
 * Pose, ukuran, dan animasi PERSIS badan polos player (idle, jalan, lari; 4 arah). Sprite nggak digambar ulang: tiap pixel
 * badan polos player diganti warnanya lewat kode (kepala jadi tudung, badan jadi pakaian gelap), jadi gerakannya otomatis
 * sama kayak player. Tingkat terang/gelap badan polos (3 tingkat) dipakai sebagai shading, outline hitam dibiarkan.
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan.
 */
final class NyxLook {

    private static NyxLook instance;

    /** idle[arah][frame 0..1], walk[arah][frame 0..5], run[arah][frame 0..2]. Dibuat sekali. */
    final BufferedImage[][] idle = new BufferedImage[4][2];
    final BufferedImage[][] walk = new BufferedImage[4][6];
    final BufferedImage[][] run  = new BufferedImage[4][3];
    /** Frame serang badan polos player [arah][frame 0..3]: attack1 = state 1 (FrontAttack), attack4 = state 4 (Front 5-8). */
    final BufferedImage[][] attack1 = new BufferedImage[4][4];
    final BufferedImage[][] attack4 = new BufferedImage[4][4];

    static synchronized NyxLook get() {
        if (instance == null) instance = new NyxLook();
        return instance;
    }

    // ---- warna badan polos player (3 tingkat kulit) ----
    private static final int SKIN_LIGHT = 0xF8D8B8, SKIN_MID = 0xD89878, SKIN_DARK = 0x885848, EYE_WHITE = 0xF8F8F8, OUTLINE = 0x181818;

    // ---- warna Nyx, [terang, sedang, gelap] ----
    private static final int[] HOOD   = { 0x4B4F63, 0x2F3243, 0x1A1C28 };   // tudung
    private static final int[] MASK   = { 0x3A3D4E, 0x262836, 0x14151E };   // penutup wajah bawah
    private static final int[] CLOTH  = { 0x3A3D4C, 0x262836, 0x15161F };   // baju & celana kulit gelap
    private static final int[] BOOTS  = { 0x24242D, 0x14141B, 0x0A0A10 };
    private static final int[] ACCENT = { 0xA47BFF, 0x7B4FE0, 0x4F2FA8 };   // sabuk
    private static final int[] SKIN   = { 0xF8D8B8, 0xD89878, 0x6A4A40 };   // sepetak kulit di sekitar mata
    private static final int EYE_GLOW = 0xDCC8FF;

    private static final int HEAD_ROWS = 12;     // tinggi kepala dari puncak badan
    private static final int COLLAR_ROWS = 2;    // kerah tudung di bahu
    private static final int BELT_OFFSET = 7;    // sabuk: baris ke-N di bawah kepala
    private static final int BOOT_ROWS = 3;

    private NyxLook() {
        String[] prefix = { "Front", "Back", "Left", "Right" };
        for (int d = 0; d < 4; d++) {
            for (int i = 0; i < idle[d].length; i++) idle[d][i] = dress(load("/Aset/" + prefix[d] + "Idle" + (i + 1) + ".png"), d);
            for (int i = 0; i < walk[d].length; i++) walk[d][i] = dress(load("/Aset/" + prefix[d] + "Walk" + (i + 1) + ".png"), d);
            for (int i = 0; i < run[d].length; i++)  run[d][i]  = dress(load("/Aset/" + prefix[d] + "Run" + (i + 1) + ".png"), d);
            for (int i = 0; i < 4; i++) {
                attack1[d][i] = dress(load("/Aset/" + prefix[d] + "Attack (" + (i + 1) + ").png"), d);
                attack4[d][i] = dress(load("/Aset/" + prefix[d] + " (" + (i + 5) + ").png"), d);
            }
        }
    }

    private static boolean solid(BufferedImage img, int x, int y) {
        return x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight() && (img.getRGB(x, y) >>> 24) != 0;
    }

    private static void put(BufferedImage img, int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight() && (img.getRGB(x, y) >>> 24) == 0) img.setRGB(x, y, 0xFF000000 | rgb);
    }

    /**
     * Badan polos player -> assassin: tudung gelap menutupi kepala (bulat, tanpa jambul), cuma sepetak kulit di sekitar mata yang kelihatan
     * (mata menyala), penutup wajah di bawahnya, baju kulit gelap, sabuk ungu, sepatu hitam, jubah pendek di punggung kalau dilihat dari samping.
     */
    private static BufferedImage dress(BufferedImage body, int dir) {
        int w = body.getWidth(), h = body.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int top = h, bottom = -1, minX = w, maxX = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (solid(body, x, y)) { top = Math.min(top, y); bottom = Math.max(bottom, y); }
        int headEnd = top + HEAD_ROWS;
        int eyeRow = -1, eyeMin = w, eyeMax = -1;
        for (int y = top; y < headEnd; y++)
            for (int x = 0; x < w; x++)
                if (solid(body, x, y)) {
                    minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                    if ((body.getRGB(x, y) & 0xFFFFFF) == EYE_WHITE) { if (eyeRow < 0) eyeRow = y; eyeMin = Math.min(eyeMin, x); eyeMax = Math.max(eyeMax, x); }
                }
        boolean faceVisible = dir != 1 && eyeRow >= 0;          // dari belakang nggak ada wajah
        int cx = (minX + maxX) / 2;

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = body.getRGB(x, y);
                int a = argb >>> 24;
                if (a == 0) continue;
                int rgb = argb & 0xFFFFFF;
                if (rgb == OUTLINE) { out.setRGB(x, y, argb); continue; }     // outline dibiarkan
                int tone = rgb == SKIN_LIGHT ? 0 : rgb == SKIN_MID ? 1 : rgb == SKIN_DARK ? 2 : rgb == EYE_WHITE ? 3 : -1;
                if (tone < 0) {                                               // warna baju yang ikut tergambar di frame idle ke-2: ikut nada terang/gelapnya
                    int lum = (((rgb >> 16) & 255) * 3 + ((rgb >> 8) & 255) * 6 + (rgb & 255)) / 10;
                    tone = lum >= 150 ? 0 : lum >= 80 ? 1 : 2;
                }
                int row = y - top, rel = y - headEnd;
                int color;
                if (y < headEnd) {                                            // ---- kepala
                    boolean eyeBand = faceVisible && (y == eyeRow || y == eyeRow + 1);
                    boolean inOpening = eyeBand && (dir == 0 ? x >= eyeMin - 1 && x <= eyeMax + 1
                                                   : dir == 2 ? x <= eyeMax + 1 : x >= eyeMin - 1);
                    if (tone == 3) color = EYE_GLOW;                          // putih mata -> mata menyala
                    else if (inOpening) color = SKIN[tone];                   // kulit di sekitar mata
                    else if (faceVisible && y >= eyeRow + 2 && y < headEnd && (dir == 0 || (dir == 2 ? x <= eyeMax + 3 : x >= eyeMin - 3)))
                        color = MASK[tone];                                   // penutup wajah bawah
                    else color = HOOD[tone];                                  // tudung
                } else if (rel < COLLAR_ROWS) color = HOOD[tone];             // kerah tudung di bahu
                else if (y > bottom - BOOT_ROWS) color = BOOTS[tone];
                else if (rel == BELT_OFFSET) color = ACCENT[tone];
                else color = CLOTH[tone];
                out.setRGB(x, y, (a << 24) | color);
            }
        }

        // jubah pendek di punggung (tampak samping): dua petak di belakang badan, dari bahu sampai pinggul
        if (dir == 2 || dir == 3) {
            int step = dir == 2 ? 1 : -1;                                     // kiri: punggung di kanan
            for (int y = headEnd; y <= headEnd + BELT_OFFSET + 3; y++) {
                int edgeX = -1;
                for (int x = dir == 2 ? w - 1 : 0; x >= 0 && x < w; x -= step)
                    if (solid(out, x, y)) { edgeX = x; break; }
                if (edgeX < 0) continue;
                int len = y > headEnd + BELT_OFFSET ? 1 : 2;
                for (int k = 1; k <= len; k++) put(out, edgeX + step * k, y, CLOTH[k == len ? 2 : 1]);
            }
        }
        return out;
    }

    private static BufferedImage load(String path) {
        try (InputStream in = NyxLook.class.getResourceAsStream(path)) {
            if (in != null) return ImageIO.read(in);
        } catch (IOException e) {
            // jatuh ke gambar kosong di bawah
        }
        System.err.println("[NyxLook] Asset GA KETEMU: " + path);
        return new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
    }
}
