package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Tangan api + lengan api buat skill Hellflame (api kepala berubah jadi tangan, narik musuh).
 *
 * Tangan digambar sebagai pixel art detail (dibangun lewat kode, nggak ada file gambar): punggung tangan dengan urat dan
 * sendi buku jari, 4 jari beruas tiga yang meruncing jadi cakar, jempol beruas dua, pergelangan, dan api yang menjilat dari
 * ujung cakar. Ada 3 pose (terbuka, setengah menggenggam, kepalan) x 4 frame kedip api. Warna dari tepi gelap ke inti putih
 * dengan dithering, jadi tiap piksel seni terbaca jelas.
 */
final class HellflameHand {

    // ramp panas: 0 merah tua ... 5 inti putih
    private static final int[] RAMP = { 0xFFA81F0B, 0xFFDD4310, 0xFFFF7D1A, 0xFFFFB92E, 0xFFFFE066, 0xFFFFF6C4 };
    private static final int OUTLINE = 0xFF45090A;

    // kanvas sprite: u -23..22 (kanan +), v 38..-15 (atas +); titik nol = tengah telapak
    private static final int SW = 46, SH = 54, OU = 23, OV = 38;
    private static final double[] POSE_OPEN = { 1.0, 0.55, 0.0 };     // 0 terbuka, 1 setengah, 2 kepalan
    private static final int FRAMES = 4;
    private static final double[] KNUCKLE_U = { -6.6, -2.2, 2.2, 6.6 };    // jari telunjuk -> kelingking
    private static final double[] FINGER_ANGLE = { -17, -6, 5, 18 };        // derajat dari arah atas, + = ke kanan
    private static final double[] FINGER_LEN = { 15, 17.5, 15.5, 12 };

    private static int[][][] sprites;                                       // [pose][frame][SW * SH] ARGB

    private HellflameHand() { }

    // ===================================================================================== sprite

    private static final class Shape {
        final byte[][] kind = new byte[SW][SH];        // 0 kosong, 1 telapak/pergelangan, 2 jari, 3 jempol, 4 buku jari / cakar
        final float[][] along = new float[SW][SH];     // posisi di sepanjang jari (0 pangkal .. 1 ujung)
        final boolean[][] axis = new boolean[SW][SH];  // garis tengah jari (lebih panas)
        final boolean[][] joint = new boolean[SW][SH]; // garis sendi (lebih gelap)
        final boolean[][] tendon = new boolean[SW][SH];
        final boolean[][] glint = new boolean[SW][SH]; // kilau buku jari
        final List<double[]> tips = new ArrayList<>(); // ujung jari / cakar (u, v, arah derajat)
    }

    private static synchronized int[][][] sprites() {
        if (sprites != null) return sprites;
        int[][][] out = new int[POSE_OPEN.length][FRAMES][];
        for (int pose = 0; pose < POSE_OPEN.length; pose++) {
            Shape s = shape(POSE_OPEN[pose]);
            for (int f = 0; f < FRAMES; f++) out[pose][f] = paint(s, pose, f);
        }
        sprites = out;
        return out;
    }

    private static int gx(double u) { return (int) Math.round(u) + OU; }
    private static int gy(double v) { return OV - (int) Math.round(v); }

    /** Isi kapsul meruncing dari (ax, ay) ke (bx, by) dengan jari-jari ra -> rb. */
    private static void capsule(Shape s, int kind, double ax, double ay, double bx, double by, double ra, double rb,
                                double t0, double t1, boolean jointEnd) {
        double abx = bx - ax, aby = by - ay, len2 = abx * abx + aby * aby, len = Math.sqrt(len2);
        for (int x = 0; x < SW; x++)
            for (int y = 0; y < SH; y++) {
                double u = x - OU, v = OV - y;
                double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((u - ax) * abx + (v - ay) * aby) / len2));
                double cu = ax + abx * t, cv = ay + aby * t, dist = Math.hypot(u - cu, v - cv);
                double r = ra + (rb - ra) * t;
                if (dist > r) continue;
                s.kind[x][y] = (byte) kind;
                s.along[x][y] = (float) (t0 + (t1 - t0) * t);
                s.axis[x][y] = dist <= 0.62;
                s.joint[x][y] = jointEnd && (1 - t) * len < 0.95 && t > 0.5;
                s.tendon[x][y] = false;
                s.glint[x][y] = false;
            }
    }

    private static void finger(Shape s, int i, double open) {
        double base = 4.6, ang = FINGER_ANGLE[i];
        double lenScale = 0.36 + 0.64 * open;
        double hook = (-ang * 0.5 + 3) * (1 + (1 - open) * 1.6);                   // ujung jari menekuk ke tengah
        double[] frac = { 0.42, 0.33, 0.25 };
        double u = KNUCKLE_U[i], v = base, cum = 0, r0 = 1.8, r1 = 0.7;
        double len = FINGER_LEN[i] * lenScale;
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians(ang + hook * (k == 0 ? 0 : k == 1 ? 0.45 : 1.0));
            double seg = len * frac[k];
            double nu = u + Math.sin(a) * seg, nv = v + Math.cos(a) * seg;
            double ra = r0 + (r1 - r0) * cum, rb = r0 + (r1 - r0) * (cum + frac[k]);
            capsule(s, 2, u, v, nu, nv, ra, rb, cum, cum + frac[k], k < 2);
            cum += frac[k];
            u = nu;
            v = nv;
            if (k == 2) s.tips.add(new double[] { u, v, Math.toDegrees(a) });
        }
    }

    private static void thumb(Shape s, double open) {
        double ang = 38 - 100 * open;                     // terbuka: mencuat ke kiri-atas; kepalan: menyilang ke kanan di depan telapak
        double bu = -7.8, bv = -2.4;
        double a1 = Math.toRadians(ang), a2 = Math.toRadians(ang + 30 - 12 * open);
        double l1 = 6.0, l2 = 5.2;
        double mu = bu + Math.sin(a1) * l1, mv = bv + Math.cos(a1) * l1;
        double tu = mu + Math.sin(a2) * l2, tv = mv + Math.cos(a2) * l2;
        capsule(s, 3, bu, bv, mu, mv, 3.3, 2.8, 0, 0.5, true);
        capsule(s, 3, mu, mv, tu, tv, 2.8, 1.1, 0.5, 1, false);
        s.tips.add(new double[] { tu, tv, Math.toDegrees(a2) });
    }

    private static Shape shape(double open) {
        Shape s = new Shape();
        // pergelangan
        for (int x = 0; x < SW; x++)
            for (int y = 0; y < SH; y++) {
                double u = x - OU, v = OV - y;
                if (v < -5.5 && v >= -15 && Math.abs(u) <= 5.0 - (-5.5 - v) * 0.04) {
                    s.kind[x][y] = 1;
                    s.axis[x][y] = Math.abs(u) <= 1;
                }
            }
        // gelang api di pergelangan
        for (int u = -6; u <= 6; u++)
            for (int v = -10; v <= -9; v++) {
                int x = gx(u), y = gy(v);
                if (x >= 0 && x < SW && y >= 0 && y < SH && s.kind[x][y] != 0) s.joint[x][y] = true;
            }
        // punggung tangan: kotak membulat 16 x 13
        for (int x = 0; x < SW; x++)
            for (int y = 0; y < SH; y++) {
                double u = x - OU, v = OV - y;
                double dx = Math.max(Math.abs(u) - 5.0, 0), dy = Math.max(Math.abs(v + 0.5) - 3.0, 0);
                if (Math.hypot(dx, dy) <= 3.6) {
                    s.kind[x][y] = 1;
                    s.axis[x][y] = Math.hypot(u, v + 0.8) <= 2.6;
                }
            }
        // urat punggung tangan: tiap jari ke pergelangan
        for (int i = 0; i < 4; i++)
            for (int v = 3; v >= -5; v--) {
                int u = (int) Math.round(KNUCKLE_U[i] * (1 - (3 - v) / 17.0));
                int x = gx(u), y = gy(v);
                if (x >= 0 && x < SW && y >= 0 && y < SH && s.kind[x][y] == 1) s.tendon[x][y] = true;
            }

        if (open > 0.2) {
            for (int i = 3; i >= 0; i--) finger(s, i, open);
            thumb(s, open);
        } else {                                       // kepalan (tampak depan): 4 jari melengkung rapat, lipatan, duri di buku jari, jempol menyilang
            for (int i = 0; i < 4; i++) {
                double ku = KNUCKLE_U[i] * 0.97;
                capsule(s, 2, ku, 3.2, ku, 5.9, 1.95, 1.95, 0.05, 0.3, false);
                int x = gx(ku - 0.5), y = gy(8.0);
                if (x >= 0 && x + 1 < SW && y >= 0 && y < SH) { s.glint[x][y] = true; s.glint[x + 1][y] = true; }
                double sway = Math.signum(KNUCKLE_U[i]) * 1.3;
                capsule(s, 4, ku, 8.0, ku + sway, 12.2, 1.6, 0.35, 0.1, 1, false);
                s.tips.add(new double[] { ku + sway, 12.2, Math.toDegrees(Math.atan2(sway, 4.2)) });
            }
            for (int i = 0; i < 3; i++) {                  // lipatan antar jari
                int cu = (int) Math.round((KNUCKLE_U[i] * 0.97 + KNUCKLE_U[i + 1] * 0.97) / 2);
                for (int v = 2; v <= 7; v++) {
                    int x = gx(cu), y = gy(v);
                    if (x >= 0 && x < SW && y >= 0 && y < SH && s.kind[x][y] != 0) s.joint[x][y] = true;
                }
            }
            for (int u = -8; u <= 8; u++) {                // lipatan tempat ujung jari menekuk ke telapak
                int x = gx(u), y = gy(1.6);
                if (x >= 0 && x < SW && y >= 0 && y < SH && s.kind[x][y] != 0 && !s.joint[x][y]) s.tendon[x][y] = true;
            }
            thumb(s, 0);
        }
        // kilau buku jari pada pose terbuka
        if (open > 0.2)
            for (int i = 0; i < 4; i++) {
                int x = gx(KNUCKLE_U[i] - 0.5), y = gy(4.6);
                if (x >= 0 && x + 1 < SW && y >= 0 && y < SH) { s.glint[x][y] = true; s.glint[x + 1][y] = true; }
            }
        return s;
    }

    private static double noise(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0;
    }

    private static final double[][] BAYER = { { 0, 2 }, { 3, 1 } };

    private static boolean in(Shape s, int x, int y) {
        return x >= 0 && y >= 0 && x < SW && y < SH && s.kind[x][y] != 0;
    }

    /** Jarak ke tepi (1 = piksel paling luar), maksimal 4. */
    private static int edge(Shape s, int x, int y) {
        for (int r = 1; r <= 3; r++)
            for (int dx = -r; dx <= r; dx++)
                for (int dy = -r; dy <= r; dy++) {
                    if (dx * dx + dy * dy > r * r + 1) continue;
                    if (!in(s, x + dx, y + dy)) return r;
                }
        return 4;
    }

    private static int[] paint(Shape s, int pose, int f) {
        int[] px = new int[SW * SH];
        for (int x = 0; x < SW; x++)
            for (int y = 0; y < SH; y++) {
                if (!in(s, x, y)) continue;
                int d = edge(s, x, y);
                double heat = d;
                if (s.axis[x][y]) heat += 1.0;
                if (s.kind[x][y] >= 2) heat += s.along[x][y] > 0.78 ? 0.9 : 0;   // ujung jari paling panas
                heat += (BAYER[y & 1][x & 1] / 3.0 - 0.5) * 0.9;
                int idx = (int) Math.floor(heat);
                if (d == 1) {                              // tepi berkedip
                    double n = noise(x, y, f * 7 + pose);
                    if (n < 0.22) idx -= 1; else if (n > 0.82) idx += 1;
                }
                if (s.tendon[x][y]) idx -= 1;
                if (s.joint[x][y]) idx -= 2;
                if (s.glint[x][y]) idx += 2;
                px[y * SW + x] = RAMP[Math.max(0, Math.min(5, Math.max(1, idx)))];
                if (s.joint[x][y] || s.tendon[x][y]) px[y * SW + x] = RAMP[Math.max(0, Math.min(5, Math.max(0, idx)))];
            }
        // garis tepi gelap di luar siluet
        for (int x = 0; x < SW; x++)
            for (int y = 0; y < SH; y++) {
                if (in(s, x, y)) continue;
                if (in(s, x - 1, y) || in(s, x + 1, y) || in(s, x, y - 1) || in(s, x, y + 1)) px[y * SW + x] = OUTLINE;
            }
        // lidah api dari ujung jari / cakar
        for (int i = 0; i < s.tips.size(); i++) {
            double[] t = s.tips.get(i);
            int h = 2 + (int) (noise(i, f, pose + 3) * 3.4) + (pose == 2 ? 0 : 1);
            double dir = Math.toRadians(t[2]);
            for (int k = 1; k <= h; k++) {
                int u = (int) Math.round(t[0] + Math.sin(dir) * k * 0.7 + Math.sin(f * 1.7 + i) * 0.6 * k / h);
                int v = (int) Math.round(t[1] + Math.cos(dir) * k);
                int x = gx(u), y = gy(v);
                if (x < 0 || x >= SW || y < 0 || y >= SH) continue;
                double fr = (double) k / (h + 1);
                px[y * SW + x] = fr < 0.34 ? RAMP[4] : fr < 0.67 ? RAMP[2] : RAMP[1];
            }
        }
        // jilatan kecil di tepi punggung tangan
        for (int x = 1; x < SW - 1; x++)
            for (int y = 1; y < SH - 1; y++) {
                if (!in(s, x, y) || edge(s, x, y) != 1 || in(s, x, y - 1)) continue;
                if (noise(x, y, f + 40) > 0.10) continue;
                int yy = y - 2;
                if (yy >= 0 && px[yy * SW + x] == 0) px[yy * SW + x] = RAMP[1];
            }
        return px;
    }

    // ===================================================================================== gambar

    private static void block(Graphics2D g2, int rgb, int x, int y, int w, int h) {
        g2.setColor(new Color(rgb, false));
        g2.fillRect(x, y, w, h);
    }

    /**
     * @param ox,oy  pangkal lengan di layar (atas kepala)
     * @param hx,hy  pusat tangan di layar
     * @param open   1 = terbuka, 0 = mengepal
     * @param scale  ukuran tangan (0..1)
     * @param alpha  transparansi (buat menghilang)
     * @param p      piksel layar per piksel seni
     * @param arm    gambar lengan api dari pangkal ke tangan?
     */
    static void draw(Graphics2D g2, int ox, int oy, int hx, int hy, double open, double scale, float alpha, int p, int tick, boolean arm) {
        if (alpha <= 0.01f || scale <= 0.01) return;
        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha)));
        if (arm) drawArm(g2, ox, oy, hx, hy, p, tick);

        int pose = open >= 0.78 ? 0 : open >= 0.3 ? 1 : 2;
        int[] img = sprites()[pose][(tick / 3) % FRAMES];
        double theta = Math.atan2(hy - oy, hx - ox);
        double phi = theta + Math.PI / 2;               // "atas" tangan menjauhi kepala
        double cos = Math.cos(phi), sin = Math.sin(phi);
        int R = (int) Math.ceil(30 * scale) + 1;
        for (int j = -R; j <= R; j++) {
            for (int i = -R; i <= R; i++) {
                double sx = i / scale, sy = j / scale;
                double rx = sx * cos + sy * sin, ry = -sx * sin + sy * cos;   // putar balik ke ruang tangan
                int x = (int) Math.round(rx) + OU, y = (int) Math.round(ry) + OV;   // ry searah layar (bawah +), sama dengan baris sprite
                if (x < 0 || x >= SW || y < 0 || y >= SH) continue;
                int c = img[y * SW + x];
                if (c == 0) continue;
                block(g2, c, hx + i * p - p / 2, hy + j * p - p / 2, p, p);
            }
        }
        // percikan naik dari tangan
        for (int k = 0; k < 6; k++) {
            int s = (tick + k * 5) % 14;
            double a = noise(k, 3, (tick + k * 5) / 14) * Math.PI * 2;
            int ex = hx + (int) (Math.cos(a) * p * 9 * scale), ey = hy + (int) (Math.sin(a) * p * 8 * scale) - s * p;
            int sz = Math.max(1, p * (s < 7 ? 2 : 1) / 2 + 1);
            block(g2, s < 4 ? RAMP[4] : s < 9 ? RAMP[3] : RAMP[1], ex, ey, sz, sz);
        }
        g2.setComposite(old);
    }

    /** Lengan api: gumpalan berlapis (merah, oranye, kuning, inti) yang menggeliat dari kepala ke tangan, digambar per sel piksel. */
    private static void drawArm(Graphics2D g2, int ox, int oy, int hx, int hy, int p, int tick) {
        double dx = hx - ox, dy = hy - oy, len = Math.hypot(dx, dy);
        if (len < p * 3) return;
        double nx = -dy / len, ny = dx / len;
        int pad = p * 8;
        int minX = Math.min(ox, hx) - pad, minY = Math.min(oy, hy) - pad;
        int cols = (Math.abs(hx - ox) + pad * 2) / p + 2, rows = (Math.abs(hy - oy) + pad * 2) / p + 2;
        byte[][] cell = new byte[cols][rows];
        int steps = Math.max(4, (int) (len / (p * 1.5)));
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double wob = Math.sin(t * 8 - tick * 0.5) * p * 1.4 + Math.sin(t * 15 + tick * 0.8) * p * 0.6;
            double cx = ox + dx * t + nx * wob, cy = oy + dy * t + ny * wob;
            double r = 2.4 + 2.6 * t;                      // jari-jari (piksel seni): tipis di kepala, tebal di pergelangan
            for (int layer = 1; layer <= 4; layer++) {
                double lr = r * (layer == 1 ? 1.0 : layer == 2 ? 0.74 : layer == 3 ? 0.46 : 0.22);
                int c0 = (int) Math.floor((cx - minX) / p), r0 = (int) Math.floor((cy - minY) / p);
                int span = (int) Math.ceil(lr) + 1;
                for (int a = -span; a <= span; a++)
                    for (int b = -span; b <= span; b++) {
                        int cc = c0 + a, rr = r0 + b;
                        if (cc < 0 || rr < 0 || cc >= cols || rr >= rows) continue;
                        double ex = (minX + cc * p + p / 2.0 - cx) / p, ey = (minY + rr * p + p / 2.0 - cy) / p;
                        if (ex * ex + ey * ey <= lr * lr && cell[cc][rr] < layer) cell[cc][rr] = (byte) layer;
                    }
            }
        }
        for (int cc = 0; cc < cols; cc++)
            for (int rr = 0; rr < rows; rr++) {
                int layer = cell[cc][rr];
                if (layer == 0) continue;
                if (layer == 1 && noise(cc, rr, tick >> 1) < 0.18) continue;               // tepi luar berkedip
                int color = layer == 1 ? RAMP[1] : layer == 2 ? RAMP[2] : layer == 3 ? RAMP[3] : RAMP[4];
                if (layer == 2 && noise(cc, rr, (tick >> 2) + 9) < 0.20) color = RAMP[1];     // dithering antar lapis
                if (layer == 3 && noise(cc, rr, (tick >> 2) + 17) < 0.20) color = RAMP[2];
                block(g2, color, minX + cc * p, minY + rr * p, p, p);
            }
    }
}
