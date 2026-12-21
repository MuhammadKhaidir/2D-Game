package Entitas;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * Tampilan Hellflame: kepala tengkorak (rongga mata menyala api, hidung bolong, deretan gigi), badan serba merah
 * (dada, bahu, lengan, celana), sabuk api, sepatu merah gelap.
 *
 * Pose, ukuran, dan animasi PERSIS badan polos player (kayak NyxLook): tiap pixel badan polos player diganti warnanya
 * lewat kode, jadi nggak ada gambar baru. Idle (2 frame x 4 arah), jalan (6 frame x 4 arah), dan serang tangan kosong
 * (state 3 dan state 4 serangan player, masing-masing 4 frame x 4 arah). Kepalanya berapi-api: lapisan api terpisah
 * (fire), 6 frame berkobar, digambar di atas badan.
 *
 * Pas serang ada trail api (trail3 / trail4): bentuknya busur tebasan pedang player di state yang sama (cuma dipakai sebagai
 * cetakan, pedangnya nggak ikut), tapi isinya api kayak di kepala. Lihat trailFrame().
 *
 * Badan state 1 player (attack1) dipakai pose merapal Ashen Prison. Apinya satu jenis sama api kepala dan trail serang (palet FIRE_*, heatColor).
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan.
 */
final class HellflameLook {

    private static HellflameLook instance;

    /** idle[arah][frame 0..1]. Dibuat sekali. */
    final BufferedImage[][] idle = new BufferedImage[4][2];
    /** Api di kepala [arah][frame badan idle][frame api 0..FIRE_FRAMES-1]. Digambar SETELAH badan. */
    final BufferedImage[][][] fire = new BufferedImage[4][2][FIRE_FRAMES];
    /** walk[arah][frame 0..5] dan api-nya walkFire[arah][frame jalan][frame api]. */
    final BufferedImage[][] walk = new BufferedImage[4][6];
    final BufferedImage[][][] walkFire = new BufferedImage[4][6][FIRE_FRAMES];
    /** Frame serang badan polos player [arah][frame 0..3]: attack3 = state 3 (Front 1-4), attack4 = state 4 (Front 5-8). Api-nya [arah][frame][frame api]. */
    final BufferedImage[][] attack3 = new BufferedImage[4][4];
    final BufferedImage[][] attack4 = new BufferedImage[4][4];
    final BufferedImage[][][] attack3Fire = new BufferedImage[4][4][FIRE_FRAMES];
    final BufferedImage[][][] attack4Fire = new BufferedImage[4][4][FIRE_FRAMES];
    /** Trail api ayunan [arah][frame serang 0..3][frame api]: trail3 buat state 3, trail4 buat state 4. Digambar di atas badan, di bawah api kepala. */
    final BufferedImage[][][] trail3 = new BufferedImage[4][4][FIRE_FRAMES];
    final BufferedImage[][][] trail4 = new BufferedImage[4][4][FIRE_FRAMES];
    /** Frame badan state 1 player (Front/Back/Left/Right Attack 1-4) [arah][frame 0..3], dipakai skill napas api. Api kepalanya [arah][frame][frame api]. */
    final BufferedImage[][] attack1 = new BufferedImage[4][4];
    final BufferedImage[][][] attack1Fire = new BufferedImage[4][4][FIRE_FRAMES];
    static final int FIRE_FRAMES = 6;

    static synchronized HellflameLook get() {
        if (instance == null) instance = new HellflameLook();
        return instance;
    }

    // ---- warna badan polos player (3 tingkat kulit) ----
    private static final int SKIN_LIGHT = 0xF8D8B8, SKIN_MID = 0xD89878, SKIN_DARK = 0x885848, EYE_WHITE = 0xF8F8F8, OUTLINE = 0x181818;

    // ---- warna Hellflame, [terang, sedang, gelap] ----
    private static final int[] BONE   = { 0xF4EEDF, 0xD6CBB4, 0x93866F };   // tengkorak, leher
    private static final int[] RED    = { 0xE24B3A, 0xB32A20, 0x6E1410 };   // baju & celana
    private static final int[] BELT   = { 0xFFC23C, 0xF08A1C, 0xA84A0A };   // sabuk api
    private static final int[] BOOTS  = { 0x5A1812, 0x38100C, 0x1C0806 };
    private static final int SOCKET = 0x1B0808, NOSE = 0x2A1010, GAP = 0x3A2A22;
    private static final int FLAME_HOT = 0xFFE070, FLAME = 0xFF7A1A;
    // api di kepala, dari pangkal (panas) ke ujung
    private static final int FIRE_CORE = 0xFFF0A0, FIRE_YELLOW = 0xFFC23C, FIRE_ORANGE = 0xFF7A1A, FIRE_RED = 0xD2300F;
    private static final double TAU = Math.PI * 2;
    /** Warna busur tebasan di gambar ayunan pedang (sama kayak Weapon.ARC_RGB); piksel lain di gambar itu = pedangnya. */
    private static final int ARC_RGB = 0xF4F9F8;

    private static final int HEAD_ROWS = 12;     // tinggi kepala standar (idle depan) dari puncak badan; dipakai buat api kepala dan posisi sabuk
    private static final int HEAD_ROWS_BACK = 11; // tinggi kepala tengkorak kalau dilihat dari belakang (nggak ada mata buat patokan)
    private static final int BELT_OFFSET = 7;    // sabuk: baris ke-N di bawah kepala standar
    private static final int BOOT_ROWS = 3;

    private HellflameLook() {
        String[] prefix = { "Front", "Back", "Left", "Right" };
        for (int d = 0; d < 4; d++) {
            for (int i = 0; i < idle[d].length; i++) {
                idle[d][i] = dress(load("/Aset/" + prefix[d] + "Idle" + (i + 1) + ".png"), d);
                for (int f = 0; f < FIRE_FRAMES; f++) fire[d][i][f] = fireFrame(idle[d][i], f);
            }
            for (int i = 0; i < walk[d].length; i++) {
                walk[d][i] = dress(load("/Aset/" + prefix[d] + "Walk" + (i + 1) + ".png"), d);
                for (int f = 0; f < FIRE_FRAMES; f++) walkFire[d][i][f] = fireFrame(walk[d][i], f);
            }
            for (int i = 0; i < 4; i++) {
                attack3[d][i] = dress(load("/Aset/" + prefix[d] + " (" + (i + 1) + ").png"), d);
                attack4[d][i] = dress(load("/Aset/" + prefix[d] + " (" + (i + 5) + ").png"), d);
                attack1[d][i] = dress(load("/Aset/" + prefix[d] + "Attack (" + (i + 1) + ").png"), d);
                for (int f = 0; f < FIRE_FRAMES; f++) attack1Fire[d][i][f] = fireFrame(attack1[d][i], f);
                for (int f = 0; f < FIRE_FRAMES; f++) {
                    attack3Fire[d][i][f] = fireFrame(attack3[d][i], f);
                    attack4Fire[d][i][f] = fireFrame(attack4[d][i], f);
                }
            }
            // trail api: busur tebasan pedang state 3 (frame 1-4) lalu state 4 (frame 5-8), satu urutan 8 frame
            boolean[][][] arc = new boolean[8][][];
            for (int i = 0; i < 8; i++) arc[i] = arcMask(load("/Aset/" + prefix[d] + "Sw (" + (i + 1) + ").png"));
            for (int i = 0; i < 8; i++) {
                BufferedImage body = i < 4 ? attack3[d][i] : attack4[d][i - 4];
                for (int f = 0; f < FIRE_FRAMES; f++) {
                    BufferedImage t = trailFrame(arc[i], i >= 1 ? arc[i - 1] : null, i >= 2 ? arc[i - 2] : null, body, f);
                    if (i < 4) trail3[d][i][f] = t; else trail4[d][i - 4][f] = t;
                }
            }
        }
    }

    // =====================================================================  trail api ayunan

    /** Piksel busur tebasan (warna persis ARC_RGB) di satu gambar ayunan pedang; pedang dan lainnya diabaikan. */
    private static boolean[][] arcMask(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        boolean[][] m = new boolean[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int p = img.getRGB(x, y);
                m[y][x] = (p >>> 24) != 0 && (p & 0xFFFFFF) == ARC_RGB;
            }
        return m;
    }

    /** Jarak tiap piksel busur ke tepi terdekat (1 = piksel tepi, makin besar makin ke tengah); di luar busur 0. */
    private static int[][] depth(boolean[][] m) {
        int h = m.length, w = m[0].length;
        int[][] d = new int[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) d[y][x] = m[y][x] ? 99 : 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (y > 0) d[y][x] = Math.min(d[y][x], d[y - 1][x] + 1);
                if (x > 0) d[y][x] = Math.min(d[y][x], d[y][x - 1] + 1);
            }
        for (int y = h - 1; y >= 0; y--)
            for (int x = w - 1; x >= 0; x--) {
                if (y + 1 < h) d[y][x] = Math.min(d[y][x], d[y + 1][x] + 1);
                if (x + 1 < w) d[y][x] = Math.min(d[y][x], d[y][x + 1] + 1);
            }
        return d;
    }

    /** Angka acak tetap (bukan Random) dari posisi + frame api, biar tiap frame api punya kobaran sendiri tapi hasilnya selalu sama. */
    private static int hash(int x, int y, int f) {
        int h = x * 73856093 ^ y * 19349663 ^ f * 83492791;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    private static int heatColor(double hot) {
        return hot < 1.4 ? FIRE_RED : hot < 2.4 ? FIRE_ORANGE : hot < 3.4 ? FIRE_YELLOW : FIRE_CORE;
    }

    /**
     * Satu frame trail api. Bentuknya busur tebasan frame itu: tengah busur kuning-putih, ke tepi oranye lalu merah (palet api
     * kepala), tepinya compang-camping berkobar, ada lidah api naik dari tepi atas, cahaya tipis di sekelilingnya, dan
     * percikan yang naik. Busur 1-2 frame sebelumnya ikut digambar redup sebagai bara, jadi jejaknya memudar pelan, nggak
     * hilang mendadak. Kosong kalau frame itu nggak ada busur maupun bara (frame awal tiap ayunan).
     *
     * @param cur   busur frame ini; prev1 / prev2 = busur 1 dan 2 frame sebelumnya (null kalau belum ada)
     * @param body  badan Hellflame di frame itu (cahaya nggak digambar di atas badan)
     * @param f     frame api 0..FIRE_FRAMES-1
     */
    private static BufferedImage trailFrame(boolean[][] cur, boolean[][] prev1, boolean[][] prev2, BufferedImage body, int f) {
        int h = cur.length, w = cur[0].length;
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[][] px = new int[h][w];                                   // 0 = kosong, selain itu ARGB
        boolean any = false;

        // ---- bara: busur 2 dan 1 frame sebelumnya, redup dan bolong-bolong (yang lebih lama lebih redup)
        for (int age = 2; age >= 1; age--) {
            boolean[][] m = age == 1 ? prev1 : prev2;
            if (m == null) continue;
            int[][] dm = depth(m);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    if (!m[y][x] || cur[y][x]) continue;
                    if ((hash(x, y, f + age * 7) & 3) < age) continue;
                    int col = age == 1 && dm[y][x] >= 2 ? FIRE_ORANGE : FIRE_RED;
                    px[y][x] = ((age == 1 ? 150 : 85) << 24) | col;
                    any = true;
                }
        }

        // ---- busur sekarang: tengah panas, tepi dingin, tepinya berkedip
        int[][] d = depth(cur);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (!cur[y][x]) continue;
                boolean inner = (y > 0 && d[y - 1][x] >= 2) || (y + 1 < h && d[y + 1][x] >= 2)
                             || (x > 0 && d[y][x - 1] >= 2) || (x + 1 < w && d[y][x + 1] >= 2);
                if (d[y][x] == 1 && inner && (hash(x, y, f) & 3) == 0) continue;           // tepi compang-camping
                double hot = d[y][x] + ((hash(x, y, f + 5) % 100) / 100.0 - 0.5) * 1.6;
                px[y][x] = 0xFF000000 | heatColor(hot);
                any = true;
            }

        // ---- lidah api naik dari tepi atas busur
        for (int y = 1; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (!cur[y][x] || d[y][x] != 1 || cur[y - 1][x]) continue;
                int s = hash(x, y, f) & 7;
                if (s > 2) continue;                                   // cuma sebagian yang berlidah
                for (int k = 1; k <= s + 1; k++) {
                    int tx = x + (k == 3 ? ((hash(x, y, f + 9) & 1) * 2 - 1) : 0), ty = y - k;
                    if (tx < 0 || tx >= w || ty < 0 || px[ty][tx] != 0) continue;
                    px[ty][tx] = 0xFF000000 | (k == 1 ? FIRE_ORANGE : FIRE_RED);
                }
            }

        // ---- cahaya tipis di tepi api (nggak di atas badan)
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (px[y][x] != 0 || solid(body, x, y)) continue;
                boolean next = (y > 0 && (px[y - 1][x] >>> 24) == 0xFF) || (y + 1 < h && (px[y + 1][x] >>> 24) == 0xFF)
                            || (x > 0 && (px[y][x - 1] >>> 24) == 0xFF) || (x + 1 < w && (px[y][x + 1] >>> 24) == 0xFF);
                if (next) px[y][x] = (70 << 24) | FIRE_ORANGE;
            }

        // ---- percikan naik dari busur (atau dari bara kalau busurnya sudah lewat)
        boolean[][] src = hasAny(cur) ? cur : (prev1 != null && hasAny(prev1) ? prev1 : null);
        if (src != null) {
            java.util.List<int[]> pts = new java.util.ArrayList<>();
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) if (src[y][x]) pts.add(new int[] { x, y });
            for (int k = 0; k < 3; k++) {
                double p = ((f + 2 * k) % FIRE_FRAMES) / (double) FIRE_FRAMES;
                int[] o = pts.get((k * 53 + 17) % pts.size());
                int ex = o[0] + (int) Math.round(Math.sin(p * TAU + k) * 1.5);
                int ey = (int) Math.round(o[1] - 2 - p * 6);
                if (ex >= 0 && ex < w && ey >= 0 && ey < h && px[ey][ex] == 0) {
                    px[ey][ex] = (((int) (255 * (1 - p))) << 24) | 0xFFB030;
                    any = true;
                }
            }
        }

        if (!any) return out;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) if (px[y][x] != 0) out.setRGB(x, y, px[y][x]);
        return out;
    }

    private static boolean hasAny(boolean[][] m) {
        for (boolean[] row : m) for (boolean b : row) if (b) return true;
        return false;
    }

    /**
     * Satu frame api di atas kepala: mahkota api dengan beberapa lidah yang naik-turun dan goyang, pangkalnya kuning-putih,
     * ujungnya merah, plus sedikit cahaya di sekelilingnya dan dua percikan yang naik. Bentuknya ngikut puncak kepala
     * di gambar badan itu, jadi tetap pas di semua arah dan di kedua frame napas.
     */
    private static BufferedImage fireFrame(BufferedImage body, int f) {
        int w = body.getWidth(), h = body.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int top = h;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (solid(body, x, y)) top = Math.min(top, y);
        int[] colTop = new int[w];
        int minX = w, maxX = -1;
        for (int x = 0; x < w; x++) {
            colTop[x] = -1;
            for (int y = top; y < top + HEAD_ROWS; y++)
                if (solid(body, x, y)) { colTop[x] = y; break; }
            if (colTop[x] >= 0) { minX = Math.min(minX, x); maxX = Math.max(maxX, x); }
        }
        if (maxX < 0) return out;
        double ph = TAU * f / FIRE_FRAMES;
        int n = 4;
        double[] c = new double[n], hh = new double[n];
        for (int k = 0; k < n; k++) {
            c[k] = minX + 0.5 + (maxX - minX) * (k + 0.5) / n + 0.8 * Math.sin(ph + k * 2.1);
            hh[k] = 4.0 + (k == 1 || k == 2 ? 2.5 : 0.0) + 1.8 * Math.sin(ph * (k % 2 == 0 ? 1 : 2) + k * 1.3);
        }
        final double half = 2.3;
        int[] flameTop = new int[w];
        java.util.Arrays.fill(flameTop, Integer.MAX_VALUE);
        int[][] px = new int[h][w];                                   // 0 = kosong, selain itu ARGB
        for (int x = Math.max(0, minX - 1); x <= Math.min(w - 1, maxX + 1); x++) {
            int base = colTop[x] >= 0 ? colTop[x] : (x < minX ? colTop[minX] : colTop[maxX]) + 2;   // di luar kepala: api menjilat turun sedikit
            double height = 1.6 + 0.6 * Math.sin(ph + x * 1.1);        // mahkota rendah yang nyambung
            double near = 0;
            for (int k = 0; k < n; k++) {
                double t = 1.0 - Math.abs(x - c[k]) / half;
                if (t > 0) {
                    double hk = hh[k] * Math.pow(t, 0.9);
                    if (hk > height) { height = hk; near = Math.abs(x - c[k]) / half; }
                }
            }
            int rows = (int) Math.round(height);
            for (int r = 0; r <= rows; r++) {
                int y = base - r;
                if (y < 0 || y >= h) continue;
                if (r == rows && rows >= 3 && (((x * 31 + f * 17) ^ (x + f)) & 1) == 0) continue;   // ujung api berkedip
                double rel = rows == 0 ? 0 : (double) r / rows;
                double heat = rel * 0.75 + near * 0.45;
                int col = heat < 0.20 ? FIRE_CORE : heat < 0.42 ? FIRE_YELLOW : heat < 0.68 ? FIRE_ORANGE : FIRE_RED;
                px[y][x] = 0xFF000000 | col;
                flameTop[x] = Math.min(flameTop[x], y);
            }
        }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (px[y][x] != 0) { out.setRGB(x, y, px[y][x]); continue; }
                if (solid(body, x, y)) continue;
                boolean next = (y > 0 && px[y - 1][x] != 0) || (y + 1 < h && px[y + 1][x] != 0)
                            || (x > 0 && px[y][x - 1] != 0) || (x + 1 < w && px[y][x + 1] != 0);
                if (next) out.setRGB(x, y, (70 << 24) | FIRE_ORANGE);   // cahaya tipis di tepi api
            }
        // percikan naik
        int cx = (minX + maxX) / 2, highest = h;
        for (int x = 0; x < w; x++) highest = Math.min(highest, flameTop[x]);
        for (int k = 0; k < 2; k++) {
            double p = ((f + 3 * k) % FIRE_FRAMES) / (double) FIRE_FRAMES;
            int ex = cx + (k == 0 ? -3 : 4) + (int) Math.round(Math.sin(p * TAU + k));
            int ey = (int) Math.round(highest - 2 - p * 5);
            if (ex >= 0 && ex < w && ey >= 0 && ey < h && (out.getRGB(ex, ey) >>> 24) == 0)
                out.setRGB(ex, ey, (((int) (255 * (1 - p))) << 24) | 0xFFB030);
        }
        return out;
    }

    private static boolean solid(BufferedImage img, int x, int y) {
        return x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight() && (img.getRGB(x, y) >>> 24) != 0;
    }

    /** Badan polos player -> Hellflame. */
    private static BufferedImage dress(BufferedImage body, int dir) {
        int w = body.getWidth(), h = body.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int top = h, bottom = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (solid(body, x, y)) { top = Math.min(top, y); bottom = Math.max(bottom, y); }
        int eyeRow = -1, eyeMin = w, eyeMax = -1;
        for (int y = top; y < top + HEAD_ROWS; y++)
            for (int x = 0; x < w; x++)
                if (solid(body, x, y) && (body.getRGB(x, y) & 0xFFFFFF) == EYE_WHITE) {
                    if (eyeRow < 0) eyeRow = y;
                    eyeMin = Math.min(eyeMin, x); eyeMax = Math.max(eyeMax, x);
                }
        boolean faceVisible = dir != 1 && eyeRow >= 0;          // dari belakang nggak ada wajah
        // pusat kepala dari 3 baris teratas (tangan yang terangkat di samping kepala nggak menggesernya)
        int c0 = w, c1 = -1;
        for (int y = top; y <= Math.min(h - 1, top + 2); y++)
            for (int x = 0; x < w; x++)
                if (solid(body, x, y)) { c0 = Math.min(c0, x); c1 = Math.max(c1, x); }
        double cxf = (c0 + c1) / 2.0;
        int cx = (c0 + c1) / 2;
        // tengkorak berakhir di baris gigi (mata + 3), jadi pas buat pose berdiri maupun menunduk. Dari belakang pakai tinggi tetap.
        // Di bawah itu dan di luar sekitar kepala semuanya baju merah: nggak ada "leher" putih selebar bahu lagi.
        int headEnd = top + (faceVisible ? eyeRow - top + 4 : HEAD_ROWS_BACK);
        int beltRow = top + HEAD_ROWS + BELT_OFFSET;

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
                int color;
                boolean jaw = dir == 0 && faceVisible && y >= eyeRow + 2;     // rahang depan lebih sempit: bahu di sebelahnya tetap merah
                if (y < headEnd && Math.abs(x - cxf) <= (jaw ? 3.0 : 7.0)) {   // ---- kepala = tengkorak (cuma di sekitar kepala)
                    color = BONE[tone == 3 ? 0 : tone];
                    if (faceVisible) {
                        boolean sideEye = dir != 0;
                        // rongga mata: kotak gelap 3x3 di sekitar putih mata, isinya api
                        boolean nearEye = false;
                        for (int ex = eyeMin; ex <= eyeMax; ex++) {
                            if (!solidEye(body, ex, eyeRow, eyeRow + 1)) continue;
                            if (Math.abs(x - ex) <= 1 && y >= eyeRow - 1 && y <= eyeRow + 1) nearEye = true;
                        }
                        if (tone == 3) color = y == eyeRow ? FLAME_HOT : FLAME;                   // putih mata -> api menyala
                        else if (nearEye) color = SOCKET;
                        else if (!sideEye && y >= eyeRow && y <= eyeRow + 1 && Math.abs(x - cx) <= (y == eyeRow ? 1 : 0) && x >= cx - 1 && x <= cx)
                            color = y == eyeRow ? BONE[2] : NOSE;                                // lubang hidung
                        else if (y == eyeRow + 3 && (dir == 0 || (dir == 2 ? x <= eyeMax + 3 : x >= eyeMin - 3)))
                            color = (x & 1) == 0 ? BONE[0] : GAP;                                // deretan gigi
                    }
                } else if (y > bottom - BOOT_ROWS) color = BOOTS[tone];
                else if (y == beltRow) color = BELT[tone];
                else color = RED[tone];
                out.setRGB(x, y, (a << 24) | color);
            }
        }
        return out;
    }

    /** Ada putih mata di (x, y0..y1)? Dipakai buat menandai kolom mata. */
    private static boolean solidEye(BufferedImage body, int x, int y0, int y1) {
        for (int y = y0; y <= y1; y++)
            if (solid(body, x, y) && (body.getRGB(x, y) & 0xFFFFFF) == EYE_WHITE) return true;
        return false;
    }

    private static BufferedImage load(String path) {
        try (InputStream in = HellflameLook.class.getResourceAsStream(path)) {
            if (in != null) return ImageIO.read(in);
        } catch (IOException e) {
            // jatuh ke gambar kosong di bawah
        }
        System.err.println("[HellflameLook] Asset GA KETEMU: " + path);
        return new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
    }
}
