package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import Object.Weapon;

/**
 * Senjata yang keliatan di tangan player pas idle / jalan / lari / lompat (pas nyerang tetap pakai frame serang di Weapon).
 *
 * Gambarnya = frame PERTAMA ayunan (wpState1) arah itu, jadi ukuran dan bentuk pikselnya sama dengan pas nyerang.
 * Beda sama pas nyerang, di sini senjata dimiringkan (diputar) dengan TITIK GENGGAMAN GAGANG sebagai poros, lalu
 * poros itu ditempel ke tangan di tiap frame badan. Jadi gagang selalu ada di tangan, dan bilahnya ngayun ngikutin lengan.
 *
 * Tiap pose = {tangan x, tangan y, miring}:
 *   - tangan: koordinat piksel di sprite badan 64x64 (urutan frame: idle 1, walk 6, run 3, jump 2: ancang-ancang, melayang)
 *   - miring: derajat, 0 = persis frame ayunan pertama (bilah lurus searah hadap = posisi "siap nusuk"),
 *             positif = searah jarum jam di layar. Sisi kiri = cermin sisi kanan (sprite badan kiri memang cermin kanan),
 *             jadi cuma sisi kanan, depan, dan belakang yang ditulis.
 *
 * Posisi / sudut kurang pas? Ubah tabel pose di bawah.
 */
final class HeldWeapon {

    // ---- depan (hadap layar): bilah menggantung ke bawah, miring ke luar (negatif = ujung ke kanan layar)
    private static final int[][] DOWN_IDLE  = {{37, 34, -8}};
    private static final int[][] DOWN_WALK  = {{35, 34, -6}, {37, 34, -8}, {37, 34, -8}, {37, 32, -12}, {37, 33, -10}, {36, 34, -7}};
    private static final int[][] DOWN_RUN   = {{40, 26, -22}, {37, 34, -8}, {38, 29, -16}};
    private static final int[][] DOWN_JUMP  = {{43, 32, -40}, {38, 25, -18}};

    // ---- belakang: bilah ke atas di samping badan (kiri layar), miring ke luar (negatif = ujung ke kiri layar)
    private static final int[][] UP_IDLE    = {{26, 33, -8}};
    private static final int[][] UP_WALK    = {{27, 31, -10}, {26, 32, -8}, {26, 33, -8}, {27, 34, -6}, {25, 33, -10}, {26, 31, -12}};
    private static final int[][] UP_RUN     = {{24, 30, -22}, {26, 33, -10}, {25, 24, -28}};
    private static final int[][] UP_JUMP    = {{23, 34, -35}, {23, 21, -15}};

    // ---- kanan: ujung bilah turun ke depan; makin maju lengannya makin naik ujungnya (kiri = cermin)
    private static final int[][] RIGHT_IDLE = {{30, 34, 50}};
    private static final int[][] RIGHT_WALK = {{28, 34, 56}, {33, 34, 41}, {35, 33, 35}, {34, 33, 38}, {30, 34, 50}, {26, 33, 62}};
    private static final int[][] RIGHT_RUN  = {{38, 26, 15}, {30, 31, 60}, {24, 27, 100}};
    private static final int[][] RIGHT_JUMP = {{29, 33, 65}, {40, 25, -20}};

    // titik genggam gagang di frame ayunan pertama (koordinat 64x64), urutan: down, up, left, right
    private static final int[][] SWORD_GRIP = {{39, 29}, {23, 35}, {42, 33}, {21, 33}};
    private static final int[][] AXE_GRIP   = {{39, 32}, {23, 35}, {40, 33}, {23, 33}};
    private static final int[][] BONE_GRIP  = {{39, 30}, {24, 34}, {43, 33}, {20, 33}};

    /** frame senjata asli -> (pose -> gambar yang sudah diputar & digeser). Kunci lemah: senjata yang dilepas ikut dibuang. */
    private static final Map<BufferedImage, Map<String, BufferedImage>> cache = new WeakHashMap<>();

    private HeldWeapon() {}

    /**
     * Gambar senjata buat satu frame badan. Dipanggil dua kali: sebelum badan (behindLayer = true) dan sesudah
     * baju / armor (false); yang benar-benar menggambar cuma salah satu (hadap belakang = di belakang badan).
     *
     * @param state "idle", "walk", "run", atau "jump"
     * @param body  sprite badan frame itu (dipakai biar jari tangan nutupin gagang)
     */
    static void draw(Graphics2D g2, Weapon weapon, boolean behindLayer, String state, String dir, int frame,
                     BufferedImage body, int x, int y, int size) {
        boolean behind = "up".equals(dir);
        if (weapon == null || behind != behindLayer) return;

        BufferedImage[] swing;
        int side;
        switch (dir) {
            case "down":  swing = weapon.wpState1Down;  side = 0; break;
            case "up":    swing = weapon.wpState1Up;    side = 1; break;
            case "left":  swing = weapon.wpState1Left;  side = 2; break;
            case "right": swing = weapon.wpState1Right; side = 3; break;
            default: return;
        }
        BufferedImage source = swing[0];
        if (source == null) return;

        int[][] poses = poses(dir, state);
        int f = Math.floorMod(frame, poses.length);
        int[] pose = poses[f];
        boolean mirror = "left".equals(dir);
        int handX = mirror ? 63 - pose[0] : pose[0];
        double tilt = mirror ? -pose[2] : pose[2];

        int[] grip = grips(weapon)[side];
        BufferedImage img = cache.computeIfAbsent(source, k -> new HashMap<>())
                .computeIfAbsent(state + '/' + dir + '/' + f,
                        k -> render(source, grip, handX, pose[1], tilt, behind ? null : body));
        g2.drawImage(img, x, y, size, size, null);
    }

    private static int[][] grips(Weapon weapon) {
        String t = weapon.type;
        if ("Axe".equalsIgnoreCase(t) || "Kapak".equalsIgnoreCase(t)) return AXE_GRIP;
        if ("BoneSword".equalsIgnoreCase(t)) return BONE_GRIP;
        return SWORD_GRIP;
    }

    private static int[][] poses(String dir, String state) {
        boolean walk = "walk".equals(state), run = "run".equals(state), jump = "jump".equals(state);
        switch (dir) {
            case "down": return walk ? DOWN_WALK : run ? DOWN_RUN : jump ? DOWN_JUMP : DOWN_IDLE;
            case "up":   return walk ? UP_WALK : run ? UP_RUN : jump ? UP_JUMP : UP_IDLE;
            default:     return walk ? RIGHT_WALK : run ? RIGHT_RUN : jump ? RIGHT_JUMP : RIGHT_IDLE;   // kiri = cermin kanan
        }
    }

    /**
     * Putar frame senjata sebesar tilt derajat dengan poros di titik genggam, lalu taruh titik genggam itu di (handX, handY)
     * sprite badan. Pixel-art tetap rapi: tiap piksel hasil diambil dari warna yang paling dominan di sub-sampel-nya
     * (bukan dirata-rata), jadi gak ada piksel setengah transparan atau warna baru. Kalau body diisi, piksel badan di sekitar
     * tangan dibiarkan tampil (senjata dilubangi) supaya kelihatan digenggam.
     */
    private static BufferedImage render(BufferedImage source, int[] grip, int handX, int handY, double tilt, BufferedImage body) {
        int w = source.getWidth(), h = source.getHeight();
        int k = Math.max(1, w / 64);   // frame BoneSword 128x128, lainnya 64x64
        int[] in = source.getRGB(0, 0, w, h, null, 0, w);
        int[] out = new int[w * h];

        double rad = Math.toRadians(tilt), cos = Math.cos(rad), sin = Math.sin(rad);
        double gx = (grip[0] + 0.5) * k, gy = (grip[1] + 0.5) * k;     // poros di gambar senjata
        double hx = (handX + 0.5) * k, hy = (handY + 0.5) * k;         // tangan di gambar tujuan
        int ss = k == 1 ? 4 : 2;
        int total = ss * ss;
        int[] colors = new int[total];
        int[] counts = new int[total];

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int distinct = 0, opaque = 0;
                for (int j = 0; j < ss; j++) {
                    for (int i = 0; i < ss; i++) {
                        double dx = x + (i + 0.5) / ss - hx, dy = y + (j + 0.5) / ss - hy;
                        int sx = (int) Math.floor(gx + dx * cos + dy * sin);
                        int sy = (int) Math.floor(gy - dx * sin + dy * cos);
                        if (sx < 0 || sy < 0 || sx >= w || sy >= h) continue;
                        int c = in[sy * w + sx];
                        if ((c >>> 24) < 128) continue;
                        opaque++;
                        int n = 0;
                        while (n < distinct && colors[n] != c) n++;
                        if (n == distinct) { colors[distinct] = c; counts[distinct] = 0; distinct++; }
                        counts[n]++;
                    }
                }
                if (opaque * 5 < total * 2) continue;   // kurang dari 40% terisi: kosong
                int best = 0;
                for (int n = 1; n < distinct; n++) if (counts[n] > counts[best]) best = n;
                out[y * w + x] = colors[best];
            }
        }

        if (body != null) {
            for (int by = handY - 1; by <= handY + 1; by++) {
                for (int bx = handX - 1; bx <= handX + 1; bx++) {
                    if (bx < 0 || by < 0 || bx >= body.getWidth() || by >= body.getHeight()) continue;
                    if ((body.getRGB(bx, by) >>> 24) == 0) continue;
                    for (int i = 0; i < k * k; i++) {
                        int px = bx * k + i % k, py = by * k + i / k;
                        if (px < w && py < h) out[py * w + px] = 0;
                    }
                }
            }
        }

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, w, h, out, 0, w);
        return img;
    }
}
