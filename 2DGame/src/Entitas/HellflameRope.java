package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Tali api buat skill Hellflame (api kepala memanjang jadi tali, melempar lasso ke musuh, melilit badannya, lalu
 * menyeretnya ke depan Hellflame).
 *
 * Digambar per sel piksel lewat kode (nggak ada file gambar): tali pilin dengan pita terang-gelap bergantian, tepi gelap,
 * inti kuning, simpul, ekor api, dan percikan. Lilitan dibuat sebagai pilinan (helix) yang cuma kelihatan sisi depannya,
 * jadi terbaca melingkari badan musuh.
 */
final class HellflameRope {

    // ramp panas: 0 merah tua ... 5 inti putih
    private static final int[] RAMP = { 0xFFA81F0B, 0xFFDD4310, 0xFFFF7D1A, 0xFFFFB92E, 0xFFFFE066, 0xFFFFF6C4 };
    private static final int OUTLINE = 0xFF45090A;

    private static final double ROPE_R = 1.25;       // jari-jari tali (piksel seni)
    private static final double BAND_LEN = 2.2;     // panjang satu pita pilinan (piksel seni)

    private HellflameRope() { }

    private static double noise(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0;
    }

    /** Satu sampel tali: pusat (px layar), jari-jari (piksel seni), jarak tempuh di talinya (buat pita pilinan). */
    private static final class Pt {
        final double x, y, r, dist;
        Pt(double x, double y, double r, double dist) { this.x = x; this.y = y; this.r = r; this.dist = dist; }
    }

    /**
     * @param ox,oy   pangkal tali di layar (atas kepala Hellflame)
     * @param cx,cy   pusat lilitan / lasso di layar (pusat musuh, atau titik sasaran)
     * @param loopR   jari-jari lasso / lilitan (px layar), 0 = nggak ada
     * @param span    tinggi lilitan dari atas ke bawah (px layar), 0 = satu lingkaran datar
     * @param turns   jumlah putaran lilitan
     * @param full    true = lingkaran penuh (lasso di udara), false = cuma sisi depan (melilit badan)
     * @param grow    0..1 seberapa panjang tali sudah menjulur dari pangkal
     * @param slack   0 = tegang lurus, 1 = melengkung kendur
     * @param alpha   transparansi (buat menghilang)
     * @param p       piksel layar per piksel seni
     */
    static void draw(Graphics2D g2, double ox, double oy, double cx, double cy, double loopR, double span, double turns,
                     boolean full, double grow, double slack, float alpha, int p, int tick) {
        if (alpha <= 0.01f || grow <= 0.01) return;
        List<Pt> pts = new ArrayList<>();

        // ── lilitan / lasso ──
        double dx0 = ox - cx, dy0 = oy - cy, l0 = Math.max(1, Math.hypot(dx0, dy0));
        double ax = cx, ay = cy;                                  // titik tali masuk ke lilitan
        boolean hasLoop = loopR > 1;
        double top = cy - span * 0.62;
        if (hasLoop) {
            double a = loopR, b = loopR * 0.38;
            double th0 = Math.atan2(0.9, dx0 / l0);               // titik masuk menghadap Hellflame, di sisi depan
            int n = (int) (Math.PI * 2 * turns * Math.max(a, 4) * 0.75 / (p * 0.7)) + 8;
            n = Math.min(n, 420);
            double dist = 0, px = 0, py = 0;
            for (int k = 0; k <= n; k++) {
                double f = k / (double) n, th = th0 + f * Math.PI * 2 * turns;
                double x = cx + Math.cos(th) * a, y = top + span * f + Math.sin(th) * b;
                if (k == 0) { ax = x; ay = y; }
                else dist += Math.hypot(x - px, y - py);
                px = x;
                py = y;
                if (!full && Math.sin(th) < -0.08) continue;      // sisi belakang tertutup badan musuh
                double ends = Math.min(1, Math.min(f, 1 - f) * 14 + 0.45);
                pts.add(new Pt(x, y, ROPE_R * ends, dist));
            }
            if (span > 4) {                                       // ekor api di ujung lilitan
                double dir = dx0 >= 0 ? 1 : -1;
                for (int j = 0; j < 2; j++) {
                    double sd = j == 0 ? dir : -dir * 0.6;
                    for (int s = 0; s < 8; s++) {
                        double w = Math.sin(s * 0.9 - tick * 0.4 + j * 2) * p * 0.9;
                        double r = ROPE_R * 0.78 * (1 - s / 8.0);
                        pts.add(new Pt(px + sd * s * p * 0.8 + w, py + s * p * 0.9, r, dist + s * 2));
                    }
                }
            }
        }

        // ── tali dari kepala ke lilitan ──
        double tx = ox + (ax - ox) * grow, ty = oy + (ay - oy) * grow;
        double dx = tx - ox, dy = ty - oy, len = Math.hypot(dx, dy);
        if (len > p * 2) {
            double nx = -dy / len, ny = dx / len;
            int steps = Math.max(6, (int) (len / (p * 0.7)));
            double dist = 0, px = ox, py = oy;
            double amp = (3 + 11 * slack) * (0.4 + 0.6 * grow);
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps, env = Math.sin(Math.PI * t);
                double wob = Math.sin(t * (6 + 5 * slack) - tick * 0.5) * amp * env
                           + Math.sin(t * 13 + tick * 0.7) * p * 0.35 * env;
                double sag = slack * 0.16 * len * env;
                double x = ox + dx * t + nx * wob, y = oy + dy * t + ny * wob + sag;
                if (i > 0) dist += Math.hypot(x - px, y - py);
                px = x;
                py = y;
                pts.add(new Pt(x, y, ROPE_R * (0.5 + 0.5 * Math.min(1, t * 5)), dist));
            }
        }
        if (hasLoop && grow > 0.9) pts.add(new Pt(ax, ay, ROPE_R * 1.55, 0));   // simpul

        if (pts.isEmpty()) return;

        // ── kisi sel ──
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (Pt q : pts) {
            minX = Math.min(minX, q.x); maxX = Math.max(maxX, q.x);
            minY = Math.min(minY, q.y); maxY = Math.max(maxY, q.y);
        }
        int pad = p * 6;
        int gx0 = (int) Math.floor(minX) - pad, gy0 = (int) Math.floor(minY) - pad;
        int cols = (int) Math.ceil((maxX - minX + pad * 2) / p) + 2, rows = (int) Math.ceil((maxY - minY + pad * 2) / p) + 2;
        byte[][] lay = new byte[cols][rows];
        int[][] col = new int[cols][rows];
        for (Pt q : pts) {
            boolean on = (((int) Math.floor(q.dist / (p * BAND_LEN) + tick * 0.12)) & 1) == 0;
            stamp(lay, col, gx0, gy0, p, q.x, q.y, q.r + 0.8, 1, OUTLINE);
            stamp(lay, col, gx0, gy0, p, q.x, q.y, q.r, 2, on ? RAMP[1] : RAMP[0]);
            stamp(lay, col, gx0, gy0, p, q.x, q.y, q.r * 0.72, 3, on ? RAMP[3] : RAMP[2]);
            stamp(lay, col, gx0, gy0, p, q.x, q.y, q.r * 0.38, 4, on ? RAMP[5] : RAMP[4]);
        }

        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha)));
        for (int c = 0; c < cols; c++)
            for (int r = 0; r < rows; r++) {
                int l = lay[c][r];
                if (l == 0) continue;
                if (l == 2 && noise(c, r, tick >> 1) < 0.14) continue;       // tepi luar berkedip
                g2.setColor(new Color(col[c][r], false));
                g2.fillRect(gx0 + c * p, gy0 + r * p, p, p);
            }

        // percikan naik dari tali
        for (int k = 0; k < 8; k++) {
            Pt q = pts.get((int) (noise(k, 5, 1) * pts.size()) % pts.size());
            int s = (tick + k * 4) % 14;
            int ex = (int) (q.x + (noise(k, 7, (tick + k * 4) / 14) - 0.5) * p * 6);
            int ey = (int) q.y - s * p / 2 - p;
            int sz = Math.max(1, p * (s < 6 ? 2 : 1) / 2 + 1);
            g2.setColor(new Color(s < 4 ? RAMP[4] : s < 9 ? RAMP[3] : RAMP[1], false));
            g2.fillRect(ex, ey, sz, sz);
        }
        g2.setComposite(old);
    }

    /** Isi sel yang jatuh di dalam lingkaran jari-jari r (piksel seni) di (x, y); lapis lebih tinggi menimpa yang lebih rendah. */
    private static void stamp(byte[][] lay, int[][] col, int gx0, int gy0, int p, double x, double y, double r, int layer, int color) {
        double ccx = (x - gx0) / p - 0.5, ccy = (y - gy0) / p - 0.5;
        int span = (int) Math.ceil(r) + 1;
        int c0 = (int) Math.round(ccx), r0 = (int) Math.round(ccy);
        for (int a = -span; a <= span; a++)
            for (int b = -span; b <= span; b++) {
                int c = c0 + a, rr = r0 + b;
                if (c < 0 || rr < 0 || c >= lay.length || rr >= lay[0].length) continue;
                double ex = c - ccx, ey = rr - ccy;
                if (ex * ex + ey * ey <= r * r && lay[c][rr] < layer) {
                    lay[c][rr] = (byte) layer;
                    col[c][rr] = color;
                }
            }
    }
}
