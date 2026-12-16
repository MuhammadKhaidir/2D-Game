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
 * Gambarnya = frame PERTAMA ayunan (wpState1) arah itu, jadi ukuran dan gaya pikselnya sama dengan pas nyerang.
 * Di sini senjata diputar dengan TITIK GENGGAMAN GAGANG sebagai poros, lalu poros itu ditempel ke tangan di tiap frame
 * badan. Gagang selalu ada di genggaman, dan senjatanya ngayun ngikutin lengan.
 *
 * Sudut miring dihitung dari gerak tangan (jadi ritmenya nyambung sama animasi badan):
 *     miring = dasar[state] + gx * (tangan x - tangan x idle) + gy * (tangan y - tangan y idle) + trim
 *   - dasar : posisi "istirahat" senjata tiap state (idle / walk / run / jump)
 *   - gx, gy: derajat miring per piksel tangan geser; tangan naik / maju => ujung senjata naik / ngayun keluar
 *   - trim  : koreksi manual per frame (kolom ke-3 tabel), default 0
 *   Sudut dibulatkan per 5 derajat dan dibatasi biar gak muter ekstrem. Positif = searah jarum jam di layar.
 *
 * Arah:
 *   - kanan : bilah mengarah ke depan, ujungnya naik pas tangan maju dan turun pas tangan mundur.
 *   - kiri  : cermin kanan (sprite badan kiri memang cermin kanan).
 *   - depan : bilah menggantung ke bawah di samping badan, miring keluar.
 *   - belakang: bilah ke atas di samping badan, DI BELAKANG badan.
 *   - kapak depan / belakang: gambar aslinya dipakai apa adanya, cuma dimiringin dikit ke luar biar bentuk kapaknya kebaca
 *
 * Posisi / sudut kurang pas? Ubah tabel pose atau konstanta Rig di bawah.
 */
final class HeldWeapon {

    private static final int IDLE = 0, WALK = 1, RUN = 2, JUMP = 3;

    /** Satu arah hadap: tangan tiap frame + aturan miring + lapisan gambar. */
    private static final class Rig {
        // [state][frame] = {tangan x, tangan y, trim derajat}; koordinat sprite badan 64x64.
        // Opsional (frame loncat): elemen ke-4 = sudut tetap (menggantikan hitungan dari gerak tangan),
        // elemen ke-5 = 1 kalau senjatanya digambar di BELAKANG badan (tangan lagi ngangkat ke belakang kepala).
        final int[][][] poses;
        final int[][] jumpLeft;  // pose loncat khusus kiri (sprite loncat kiri bukan cermin persis kanan); null = cermin kanan
        final double[] base;     // miring dasar per state
        final double gx, gy, limit;
        final boolean behindBody;

        Rig(int[][][] poses, double[] base, double gx, double gy, double limit, boolean behindBody) {
            this(poses, null, base, gx, gy, limit, behindBody);
        }

        Rig(int[][][] poses, int[][] jumpLeft, double[] base, double gx, double gy, double limit, boolean behindBody) {
            this.poses = poses; this.jumpLeft = jumpLeft; this.base = base;
            this.gx = gx; this.gy = gy; this.limit = limit; this.behindBody = behindBody;
        }

        double tilt(int state, int[] pose) {
            return tilt(state, pose, 1.0, limit);
        }

        /** walkMul memperbesar ayunan waktu jalan (hasil gerak tangan dikali walkMul); lim = batas miring. */
        double tilt(int state, int[] pose, double walkMul, double lim) {
            int[] rest = poses[IDLE][0];
            double follow = gx * (pose[0] - rest[0]) + gy * (pose[1] - rest[1]);
            if (state == WALK) follow *= walkMul;
            double t = base[state] + follow + pose[2];
            t = Math.max(-lim, Math.min(lim, t));
            return Math.round(t / 5.0) * 5.0;
        }
    }

    // urutan frame: idle 1, walk 6, run 3, jump 2 (ancang-ancang, melayang)

    // kanan (kiri = cermin): bilah searah hadap. Tangan maju => ujung naik, tangan mundur => ujung turun.
    private static final Rig RIGHT = new Rig(new int[][][] {
            {{30, 34, 0}},
            {{28, 34, 0}, {33, 34, 0}, {35, 33, 0}, {34, 33, 0}, {30, 34, 0}, {26, 33, 0}},
            {{38, 26, 0}, {30, 31, 0}, {24, 27, 0}},
            // loncat: genggam tetap di tangan yang sama kayak idle/walk, ujung senjata SELALU ke bawah. Ancang-ancang: tangan
            // ngayun ke belakang, bilah menjuntai ke belakang badan. Melayang: tangan naik ke samping kepala, bilah menjuntai ke bawah
            {{29, 33, 0, 120, 1}, {28, 21, 0, 100, 0}}},
            // kiri: x disimpan dalam ruang "kanan" (dicerminkan 63 - x); kepalan kiri sprite loncat kiri ada di x 35 / 37
            new int[][] {{28, 33, 0, 120, 1}, {26, 20, 0, 100, 0}},
            new double[] {-15, -15, -10, -15}, -3.0, 1.0, 45, false);

    // depan (hadap layar): bilah menggantung ke bawah, miring keluar (negatif = ujung ke kanan layar)
    private static final Rig DOWN = new Rig(new int[][][] {
            {{37, 34, 0}},
            {{35, 34, 0}, {37, 34, 0}, {37, 34, 0}, {37, 32, 0}, {37, 33, 0}, {36, 34, 0}},
            {{40, 26, 0}, {37, 34, 0}, {38, 29, 0}},
            // loncat: senjata ikut tangan (ujung ke bawah, miring keluar ke kanan layar) dan digambar DI BELAKANG badan,
            // biar bilahnya (apalagi yang lebar kayak pedang tulang) gak nutupin badan / kepala
            {{43, 32, 0, -40, 1}, {38, 23, 0, -40, 1}}},
            new double[] {-10, -10, -10, -10}, -2.0, 4.0, 35, false);

    // belakang: bilah ke atas di samping badan (kiri layar), di belakang badan, miring keluar (negatif = ujung ke kiri layar)
    private static final Rig UP = new Rig(new int[][][] {
            {{26, 33, 0}},
            {{27, 31, 0}, {26, 32, 0}, {26, 33, 0}, {27, 34, 0}, {25, 33, 0}, {26, 31, 0}},
            {{24, 30, 0}, {26, 33, 0}, {25, 24, 0}},
            {{23, 34, 0, -150}, {24, 21, 0, -150}}},
            new double[] {-10, -10, -10, -10}, 2.0, 4.0, 35, true);

    /** Pengali ayunan kapak waktu jalan ke belakang (gerak tangan di sprite belakang kecil, jadi ayun kapak diperlebar). */
    private static final double AXE_BACK_WALK_SWING = 2.5;

    /** Miring tambahan (derajat, ke luar) buat kapak pas hadap depan / belakang. */
    private static final double AXE_FB_EXTRA_TILT = 15;

    /**
     * Kapak pas JALAN hadap belakang: miringnya ngikutin posisi tangan di tiap frame (tabel pose UP, state walk).
     * Tangan paling belakang => miring jauh ke kiri (LEFT); tangan paling depan (kaki kanan di depan) => miring jauh ke kanan
     * (RIGHT). Kapaknya SELALU digambar DI BAWAH (belakang) badan, jadi gak pernah nutupin kepala; pas miring ke kanan
     * malah hampir ketutup karakter. Frame di tengah-tengahnya menyesuaikan posisi tangannya. Positif = searah jarum jam di layar.
     */
    private static final double AXE_BACK_WALK_LEFT = -70;
    private static final double AXE_BACK_WALK_RIGHT = 35;

    /**
     * Semua senjata (kapak juga) pas JALAN hadap depan: miringnya ngikutin posisi tangan, aturannya sama kayak hadap belakang.
     * Tangan paling belakang => senjata ke kanan layar, hampir lurus (BACK); tangan paling depan => senjata ke kiri,
     * nyilang di atas badan (FWD). Dihitung buat senjata yang ujungnya ke bawah (pedang); kapak yang dibalik (kepala di atas)
     * otomatis dibalik tandanya. Positif = ujung ke kiri layar.
     */
    private static final double FRONT_WALK_BACK = -10;
    private static final double FRONT_WALK_FWD = 50;

    // titik genggam gagang di frame ayunan pertama (koordinat 64x64), urutan: down, up, left, right
    private static final int[][] SWORD_GRIP = {{39, 29}, {23, 35}, {42, 33}, {21, 33}};
    private static final int[][] AXE_GRIP   = {{39, 32}, {23, 32}, {40, 33}, {23, 33}};
    private static final int[][] BONE_GRIP  = {{39, 30}, {24, 34}, {43, 33}, {20, 33}};

    /** frame senjata asli -> (pose -> gambar yang sudah diputar & digeser). Kunci lemah: senjata yang dilepas ikut dibuang. */
    private static final Map<BufferedImage, Map<String, BufferedImage>> cache = new WeakHashMap<>();
    private static final Map<BufferedImage, BufferedImage> flipCache = new WeakHashMap<>();

    private HeldWeapon() {}

    /**
     * Gambar senjata buat satu frame badan. Dipanggil dua kali: sebelum badan (behindLayer = true) dan sesudah
     * baju / armor (false); yang benar-benar menggambar cuma satu, tergantung lapisan arah hadap itu.
     *
     * @param state "idle", "walk", "run", atau "jump"
     * @param body  sprite badan frame itu (dipakai biar jari tangan nutupin gagang)
     */
    static void draw(Graphics2D g2, Weapon weapon, boolean behindLayer, String state, String dir, int frame,
                     BufferedImage body, int x, int y, int size) {
        if (weapon == null) return;
        Rig rig;
        BufferedImage[] swing;
        int side;
        switch (dir) {
            case "down":  rig = DOWN;  swing = weapon.wpState1Down;  side = 0; break;
            case "up":    rig = UP;    swing = weapon.wpState1Up;    side = 1; break;
            case "left":  rig = RIGHT; swing = weapon.wpState1Left;  side = 2; break;
            case "right": rig = RIGHT; swing = weapon.wpState1Right; side = 3; break;
            default: return;
        }
        int s = stateIndex(state);
        boolean mirror = side == 2;
        int[][] poses = (mirror && s == JUMP && rig.jumpLeft != null) ? rig.jumpLeft : rig.poses[s];
        int f = Math.floorMod(frame, poses.length);
        int[] pose = poses[f];
        // kapak hadap belakang (selain loncat) digambar DI DEPAN badan + lubang tangan: gagangnya kelihatan nembus
        // kepalan, bukan ketutup lengan / badan sampai kayak cuma kepala kapak yang ditempel
        // alur gerak kapak hadap belakang (di bawah badan, ayun ngikutin tangan) berlaku buat SEMUA senjata; hadap depan gak ikut
        boolean axeBack = side == 1 && s != JUMP;
        boolean axeBackWalk = axeBack && s == WALK;
        double walkTilt = axeBackWalk ? axeBackWalkTilt(poses, pose) : 0;
        boolean behind = (rig.behindBody && !axeBack) || (pose.length > 4 && pose[4] == 1)
                || axeBackWalk;   // kapak jalan hadap belakang: selalu di bawah badan, biar gak nutupin kepala
        if (behind != behindLayer) return;
        BufferedImage source = swing[0];
        if (source == null) return;

        int[] grip = grips(weapon)[side];
        // Kapak hadap depan (bukan loncat): gambar aslinya kepala di bawah, dipegang di ujung gagang. Dibalik atas-bawah
        // biar gagang nembus kepalan tangan: ujung gagang nongol di bawah tangan, bilah nongol di atas tangan.
        boolean flipped = side == 0 && s != JUMP && isAxe(weapon);
        boolean frontWalk = side == 0 && s == WALK;
        if (flipped) {
            source = flipVertical(source);
            grip = new int[] {grip[0], 63 - grip[1]};
        }

        int handX = mirror ? 63 - pose[0] : pose[0];
        double tilt = pose.length > 3 ? pose[3]
                : axeBackWalk ? walkTilt
                : frontWalk ? frontWalkTilt(poses, pose)
                : axeBack ? Math.min(rig.tilt(s, pose, AXE_BACK_WALK_SWING, rig.limit + 10), -15)   // jangan sampai nabrak kepala
                : rig.tilt(s, pose);
        // kapak depan / belakang (gambar aslinya dipakai apa adanya) dimiringin dikit ke luar biar bentuk kapaknya kebaca
        if (flipped) tilt = -tilt + (frontWalk ? 0 : AXE_FB_EXTRA_TILT * 0.7);   // kepala di atas: miring keluar = putar searah jarum jam
        else if (axeBack && !axeBackWalk) tilt -= AXE_FB_EXTRA_TILT;
        if (mirror) tilt = -tilt;

        BufferedImage src = source;
        double fTilt = tilt;
        int[] fGrip = grip;
        BufferedImage img = cache.computeIfAbsent(source, k -> new HashMap<>())
                .computeIfAbsent(state + '/' + dir + '/' + f,
                        k -> render(src, fGrip, handX, pose[1], fTilt, behind ? null : body));
        g2.drawImage(img, x, y, size, size, null);
    }

    /** Miring kapak jalan hadap belakang dari posisi tangan (y): paling belakang = LEFT, paling depan = RIGHT, sisanya di antaranya. */
    private static double axeBackWalkTilt(int[][] walkPoses, int[] pose) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int[] p : walkPoses) { lo = Math.min(lo, p[1]); hi = Math.max(hi, p[1]); }
        double t = hi == lo ? 0.5 : (double) (hi - pose[1]) / (hi - lo);   // 0 = tangan paling belakang (y terbesar), 1 = paling depan
        double deg = AXE_BACK_WALK_LEFT + (AXE_BACK_WALK_RIGHT - AXE_BACK_WALK_LEFT) * t;
        return Math.round(deg / 5.0) * 5.0;
    }

    /** Miring senjata jalan hadap depan dari posisi tangan: paling belakang = BACK, paling depan = FWD, sisanya di antaranya. */
    private static double frontWalkTilt(int[][] walkPoses, int[] pose) {
        int xMax = Integer.MIN_VALUE, yMin = Integer.MAX_VALUE;
        for (int[] p : walkPoses) { xMax = Math.max(xMax, p[0]); yMin = Math.min(yMin, p[1]); }
        int vMax = 0;
        for (int[] p : walkPoses) vMax = Math.max(vMax, (xMax - p[0]) + (p[1] - yMin));
        // tangan makin ke depan = makin turun (y besar) dan makin dekat badan (x kecil)
        double t = vMax == 0 ? 0.5 : (double) ((xMax - pose[0]) + (pose[1] - yMin)) / vMax;
        double deg = FRONT_WALK_BACK + (FRONT_WALK_FWD - FRONT_WALK_BACK) * t;
        return Math.round(deg / 5.0) * 5.0;
    }

    private static int stateIndex(String state) {
        switch (state) {
            case "walk": return WALK;
            case "run":  return RUN;
            case "jump": return JUMP;
            default:     return IDLE;
        }
    }

    private static BufferedImage flipVertical(BufferedImage src) {
        return flipCache.computeIfAbsent(src, im -> {
            int w = im.getWidth(), h = im.getHeight();
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) out.setRGB(x, h - 1 - y, im.getRGB(x, y));
            return out;
        });
    }

    private static boolean isAxe(Weapon weapon) {
        return "Axe".equalsIgnoreCase(weapon.type) || "Kapak".equalsIgnoreCase(weapon.type);
    }

    private static int[][] grips(Weapon weapon) {
        if (isAxe(weapon)) return AXE_GRIP;
        if ("BoneSword".equalsIgnoreCase(weapon.type)) return BONE_GRIP;
        return SWORD_GRIP;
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
