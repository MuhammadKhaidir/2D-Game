package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;

/**
 * Whirlwind api super buat skill Hellflame. Digambar per blok piksel lewat kode (nggak ada gambar baru):
 * corong api raksasa yang melebar ke atas dan meliuk, permukaannya berputar (pita api beralur yang bergeser, tepi lebih
 * gelap, tengah paling panas), tiga lengan api spiral yang melilit, bara dan puing membara yang mengorbit (yang di
 * belakang digambar redup, yang di depan terang), mahkota api bergulung di puncak, cincin api + bekas hangus di tanah,
 * dan garis-garis api yang tersedot melingkar masuk dari jauh. Pita api dibuat agak tembus supaya musuh yang tertangkap
 * kelihatan berputar di dalamnya.
 */
final class HellflameTornado {

    // ramp panas: 0 asap gelap ... 5 inti putih
    private static final int[] RAMP = { 0x3E0B09, 0xA81F0B, 0xDD4310, 0xFF7D1A, 0xFFB92E, 0xFFF1A8 };
    static final int ROWS = 62;                         // tinggi whirlwind penuh (piksel seni)
    private static final double[][] BAYER = { { 0, 2 }, { 3, 1 } };

    private HellflameTornado() { }

    // ===================================================================================== util

    private static double noise(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static int rgba(int rgb, int a) { return (clamp(a, 0, 255) << 24) | (rgb & 0xFFFFFF); }

    /** Satu piksel seni di (u, h): u = geser horizontal dari sumbu, h = tinggi dari tanah. */
    private static void px(Graphics2D g2, int bx, int by, int p, double u, double h, int argb) {
        g2.setColor(new Color(argb, true));
        g2.fillRect(bx + (int) Math.round(u) * p - p / 2, by - ((int) Math.round(h) + 1) * p, p, p);
    }

    /** Piksel di bidang tanah (ellipse pipih): x = geser kanan, y = geser ke bawah layar. */
    private static void groundPx(Graphics2D g2, int bx, int by, int p, double u, double dy, int argb) {
        g2.setColor(new Color(argb, true));
        g2.fillRect(bx + (int) Math.round(u) * p - p / 2, by + (int) Math.round(dy) * p - p / 2, p, p);
    }

    /** Jari-jari corong pada tinggi relatif tt (0 dasar .. 1 puncak): ramping di bawah, melebar cepat di atas. */
    private static double radius(double tt, double rs) {
        return (3.4 + 14.8 * Math.pow(tt, 1.3)) * rs;
    }

    /** Liukan sumbu corong: makin tinggi makin lebar goyangnya. */
    private static double sway(double h, double tt, int tick) {
        return Math.sin(h * 0.21 - tick * 0.17) * (0.7 + 3.8 * tt) + Math.sin(h * 0.09 + tick * 0.11) * 1.6 * tt;
    }

    // ===================================================================================== gambar

    /**
     * @param bx,by  titik tengah dasar whirlwind di layar (kaki Hellflame)
     * @param grow   0..1, seberapa tinggi whirlwind tumbuh
     * @param alpha  transparansi (buat menghilang)
     * @param p      piksel layar per piksel seni
     * @param ts     ukuran satu petak (piksel layar), buat skala garis tersedot di tanah
     * @param tick   penghitung animasi
     */
    static void draw(Graphics2D g2, int bx, int by, double grow, float alpha, int p, int ts, int tick) {
        int H = (int) Math.round(ROWS * grow);
        if (H < 3 || alpha <= 0.01f) return;
        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha)));
        double rs = 0.6 + 0.4 * grow;
        double spin = tick * 0.2;

        glow(g2, bx, by, p, H, rs, tick);
        ground(g2, bx, by, p, ts, grow, rs, tick, spin, true);
        orbit(g2, bx, by, p, H, rs, tick, spin, true);
        funnel(g2, bx, by, p, H, rs, tick, spin);
        orbit(g2, bx, by, p, H, rs, tick, spin, false);
        ground(g2, bx, by, p, ts, grow, rs, tick, spin, false);
        g2.setComposite(old);
    }

    /** Cahaya oranye lembut di sekeliling corong (gradasi radial, nggak berpita). */
    private static void glow(Graphics2D g2, int bx, int by, int p, int H, double rs, int tick) {
        double pulse = 1 + 0.07 * Math.sin(tick * 0.25);
        float rad = (float) (Math.max(radius(1, rs) * 1.7, H * 0.55) * p * pulse);
        float cx = bx + (float) (sway(H * 0.5, 0.5, tick) * p), cy = by - H * p * 0.45f;
        RadialGradientPaint paint = new RadialGradientPaint(cx, cy, rad, new float[] { 0f, 0.55f, 1f },
                new Color[] { new Color(255, 120, 30, 78), new Color(255, 80, 20, 38), new Color(255, 60, 10, 0) });
        g2.setPaint(paint);
        g2.fillRect((int) (cx - rad), (int) (cy - rad), (int) (rad * 2), (int) (rad * 2));
    }

    /** Tanah: bekas hangus, cincin api (setengah belakang / depan), dan garis api tersedot masuk dari jauh. */
    private static void ground(Graphics2D g2, int bx, int by, int p, int ts, double grow, double rs, int tick, double spin, boolean back) {
        if (back) {
            int rx = (int) (13 * rs * p), ry = (int) (5 * rs * p);
            g2.setColor(new Color(20, 6, 4, 90));
            g2.fillOval(bx - rx, by - ry + p, rx * 2, ry * 2);
            g2.setColor(new Color(255, 90, 20, 40));
            g2.fillOval(bx - rx * 2 / 3, by - ry * 2 / 3 + p, rx * 4 / 3, ry * 4 / 3);
            // garis api tersedot: spiral masuk dari jangkauan sedot sampai ke dasar
            double tile = ts / (double) p;                        // piksel seni per petak
            for (int k = 0; k < 34; k++) {
                double ph = (tick * 0.011 + k / 34.0) % 1.0;
                double rad = (6.0 * (1 - ph) + 0.8) * tile * grow;
                double ang = k * 2.4 + ph * 5.2 + spin * 0.25;
                double u = Math.cos(ang) * rad, dy = Math.sin(ang) * rad * 0.42;
                double tx = -Math.sin(ang), ty = Math.cos(ang) * 0.42;      // arah garis (menyinggung spiral)
                int a = (int) (235 * Math.sin(ph * Math.PI));
                int len = 5 + (int) (ph * 8);
                for (int s = 0; s < len; s++) {
                    int col = s < 2 ? RAMP[4] : s < len / 2 ? RAMP[3] : s < len - 1 ? RAMP[2] : RAMP[1];
                    groundPx(g2, bx, by, p, u - tx * s * 1.1, dy - ty * s * 1.1, rgba(col, a * (len - s) / len));
                }
            }
        }
        // cincin api: lidah api berdiri melingkari dasar
        for (int k = 0; k < 26; k++) {
            double a = k * Math.PI * 2 / 26 + spin * 0.45;
            boolean front = Math.sin(a) > 0;
            if (front == back) continue;
            double rad = (8.2 + 2.2 * noise(k, tick >> 2, 7)) * rs;
            double u = Math.cos(a) * rad, dy = Math.sin(a) * rad * 0.4;
            int h = 2 + (int) (noise(k, tick >> 1, 11) * 4) + (int) (grow * 1.5);
            for (int s = 0; s < h; s++) {
                double fr = s / (double) h;
                int col = fr < 0.3 ? RAMP[4] : fr < 0.65 ? RAMP[3] : RAMP[2];
                groundPx(g2, bx, by, p, u, dy - s, rgba(col, back ? 150 : 235));
            }
        }
    }

    /** Badan corong: silinder yang berputar, pita api bergeser, tepi gelap & compang-camping, tengah paling panas. */
    private static void funnel(Graphics2D g2, int bx, int by, int p, int H, double rs, int tick, double spin) {
        for (int r = 0; r < H; r++) {
            double tt = (r + 0.5) / H, R = radius(tt, rs), sw = sway(r, tt, tick);
            int x0 = (int) Math.floor(sw - R), x1 = (int) Math.ceil(sw + R);
            for (int u = x0; u <= x1; u++) {
                double x = (u - sw) / R;
                if (Math.abs(x) > 1) continue;
                double z = Math.sqrt(1 - x * x), th = Math.asin(x);
                double n = noise(u, r, tick >> 1);
                if (z < 0.22 && n < 0.5) continue;                                  // tepi compang-camping
                double psi = th - spin + r * 0.16;                                  // fase putar: naik berpilin
                double band = 0.6 * Math.sin(3 * psi) + 0.25 * Math.sin(7 * psi + r * 0.35 - tick * 0.1);
                double heat = 0.8 * z + 0.72 * band - tt * 0.55 + 0.04 + (n - 0.5) * 0.25;
                if (Math.abs(x) < 0.28) heat += 0.2;                              // inti tengah
                int idx = clamp((int) Math.floor(heat * 4.6 + BAYER[r & 1][u & 1] * 0.25 + 0.15), 0, 5);
                int a = band > 0.12 ? 240 : 150;                                    // sela pita lebih tembus
                if (tt > 0.88 && idx < 2) a = (int) (a * (1 - (tt - 0.88) * 5));    // puncak menipis jadi asap
                px(g2, bx, by, p, u, r, rgba(RAMP[idx], a));
            }
        }
        // mulut corong di puncak: pusaran api bergulung (tengah gelap berasap, tepi menyala)
        double topSw = sway(H, 1, tick), rt = radius(1, rs);
        int ryMax = (int) Math.ceil(rt * 0.3);
        for (int dy = -ryMax; dy <= ryMax; dy++)
            for (int u = (int) -rt; u <= (int) rt; u++) {
                double ex = u / rt, ey = dy / (rt * 0.3), d = ex * ex + ey * ey;
                if (d > 1) continue;
                double sw2 = Math.sin(2 * Math.atan2(ey, ex) + d * 3.2 - spin * 1.3);
                int idx = clamp((int) Math.floor(0.4 + 3.6 * d + sw2 * 0.9 + BAYER[dy & 1][u & 1] * 0.3), 0, 5);
                px(g2, bx, by, p, topSw + u, H + dy, rgba(RAMP[idx], 235));
            }
    }

    /** Yang mengorbit corong: lengan api spiral, bara, puing membara, dan mahkota api di puncak. back = setengah lingkar belakang. */
    private static void orbit(Graphics2D g2, int bx, int by, int p, int H, double rs, int tick, double spin, boolean back) {
        // tiga lengan api spiral
        for (int arm = 0; arm < 3; arm++)
            for (int s = 0; s < 34; s++) {
                double tt = s / 34.0, h = tt * H;
                double ang = arm * 2.094 + h * 0.17 - spin * 1.15;
                if ((Math.cos(ang) > 0) == back) continue;
                double r = radius(tt, rs) * 1.16 + 1.2;
                double u = sway(h, tt, tick) + r * Math.sin(ang);
                int a = back ? 110 : 230;
                int col = s % 6 == 0 ? RAMP[5] : s % 3 == 0 ? RAMP[4] : RAMP[3];
                px(g2, bx, by, p, u, h, rgba(col, a));
                px(g2, bx, by, p, u + 1, h, rgba(RAMP[1], a * 3 / 4));   // ekor merah di belakang
            }
        // bara yang naik melingkar
        for (int k = 0; k < 44; k++) {
            double h01 = (tick * 0.012 * (0.8 + 0.5 * noise(k, 1, 1)) + noise(k, 2, 2)) % 1.0;
            double h = h01 * H, ang = spin * (0.8 + 0.6 * noise(k, 3, 3)) + k * 2.399;
            if ((Math.cos(ang) > 0) == back) continue;
            double r = radius(h01, rs) * (1.1 + 0.55 * noise(k, 4, 4)) + 1.0;
            double u = sway(h, h01, tick) + r * Math.sin(ang);
            int col = h01 < 0.3 ? RAMP[4] : h01 < 0.65 ? RAMP[3] : RAMP[2];
            int a = (int) (255 * (1 - 0.5 * h01 * h01)) / (back ? 2 : 1);
            px(g2, bx, by, p, u, h, rgba(col, a));
            if (k % 4 == 0) {                                                       // bara besar 2x2
                px(g2, bx, by, p, u + 1, h, rgba(col, a));
                px(g2, bx, by, p, u, h + 1, rgba(col, a));
                px(g2, bx, by, p, u + 1, h + 1, rgba(RAMP[1], a));
            }
        }
        // puing membara
        for (int d = 0; d < 6; d++) {
            double tt = 0.14 + 0.11 * d, h = tt * H;
            double ang = spin * 0.9 + d * 1.047 + d;
            if ((Math.cos(ang) > 0) == back) continue;
            double r = radius(tt, rs) * 1.38 + 1;
            double u = sway(h, tt, tick) + r * Math.sin(ang);
            int a = back ? 150 : 255;
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++) {
                    boolean rim = dx < 0 || dy > 0;                                 // sisi kena cahaya membara
                    int col = (dx == 0 && dy == 0) ? 0x2A1410 : rim ? RAMP[3] : 0x4A1A10;
                    if (Math.abs(dx) + Math.abs(dy) == 2 && noise(d, dx + 5, dy + 5) < 0.5) continue;   // sudut tak rata
                    px(g2, bx, by, p, u + dx, h + dy, rgba(col, a));
                }
        }
        // mahkota api di puncak: cincin bergulung + lidah api naik
        double topSw = sway(H, 1, tick), rt = radius(1, rs) + 2.5;
        for (int k = 0; k < 40; k++) {
            double a = k * Math.PI * 2 / 40 + spin * 0.7;
            boolean front = Math.sin(a) > 0;
            if (front == back) continue;
            double u = topSw + Math.cos(a) * rt, h = H + Math.sin(a) * rt * 0.3;
            int col = k % 5 == 0 ? RAMP[4] : k % 2 == 0 ? RAMP[3] : RAMP[2];
            px(g2, bx, by, p, u, h, rgba(col, back ? 140 : 240));
            px(g2, bx, by, p, u, h - 1, rgba(RAMP[1], back ? 120 : 220));
            int tongue = 1 + (int) (noise(k, tick >> 1, 13) * 5);
            for (int s = 1; s <= tongue && !back; s++) {
                double fr = s / (double) (tongue + 1);
                px(g2, bx, by, p, u + Math.sin(tick * 0.3 + k) * fr, h + s, rgba(fr < 0.4 ? RAMP[3] : fr < 0.75 ? RAMP[2] : RAMP[1], 230));
            }
        }
    }
}
