package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;

/**
 * Tornado api buat skill Hellflame. Digambar per blok piksel lewat kode (nggak ada gambar baru): corong api yang
 * menyempit di bawah dan melebar di atas, meliuk, dengan pilinan garis api berputar, percikan yang naik melingkar,
 * dan cincin api di tanah.
 */
final class HellflameTornado {

    private static final int CORE = 0xFFF0A0, YELLOW = 0xFFC23C, ORANGE = 0xFF7A1A, RED = 0xD2300F;
    static final int ROWS = 34;   // tinggi tornado penuh (piksel seni)

    private HellflameTornado() { }

    private static double noise(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0;
    }

    private static void block(Graphics2D g2, int rgb, int x, int y, int w, int h) {
        g2.setColor(new Color(rgb));
        g2.fillRect(x, y, w, h);
    }

    private static double sway(int r, double tt, double grow, int tick) {
        return Math.sin(r * 0.30 - tick * 0.22) * (1.0 + 3.5 * tt) * grow;
    }

    private static double half(double tt, double grow) {
        return (2.6 + 9.0 * Math.pow(tt, 0.85)) * (0.6 + 0.4 * grow);
    }

    /**
     * @param bx,by  titik tengah dasar tornado di layar (kaki Hellflame)
     * @param grow   0..1, seberapa tinggi tornado tumbuh
     * @param alpha  transparansi (buat menghilang)
     * @param p      piksel layar per piksel seni
     */
    static void draw(Graphics2D g2, int bx, int by, double grow, float alpha, int p, int tick) {
        int H = (int) Math.round(ROWS * grow);
        if (H < 2 || alpha <= 0.01f) return;
        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha * 0.85f)));

        // cincin api di tanah
        for (int k = 0; k < 18; k++) {
            if (noise(k, tick >> 1, 5) < 0.35) continue;
            double a = k * Math.PI * 2 / 18 + tick * 0.12;
            double rad = (4.5 + 2.5 * noise(k, 9, tick >> 2)) * grow;
            int x = bx + (int) Math.round(Math.cos(a) * rad * p), y = by + (int) Math.round(Math.sin(a) * rad * p * 0.4);
            block(g2, k % 3 == 0 ? YELLOW : ORANGE, x - p / 2, y - p / 2, p, p);
        }

        // corong
        for (int r = 0; r < H; r++) {
            double tt = r / (double) H;
            double sw = sway(r, tt, grow, tick), hf = half(tt, grow);
            int x0 = (int) Math.round(sw - hf), x1 = (int) Math.round(sw + hf);
            int y = by - (r + 1) * p;
            for (int u = x0; u <= x1; u++) {
                int edge = Math.min(u - x0, x1 - u);                          // 0 di tepi
                if (edge < 1 && noise(u, r, tick >> 1) < 0.45) continue;       // tepi compang-camping
                double band = Math.sin(u * 0.55 + r * 0.42 - tick * 0.45);     // pilinan api yang berputar naik
                double heat = tt * 0.55 + (edge < 2 ? 0.28 : 0.0) + 0.22 * band + (noise(u, r, tick >> 1) - 0.5) * 0.2;
                int col = heat < 0.22 ? CORE : heat < 0.45 ? YELLOW : heat < 0.75 ? ORANGE : RED;
                block(g2, col, bx + u * p - p / 2, y, p, p);
            }
        }

        // percikan yang naik melingkari corong
        for (int k = 0; k < 16; k++) {
            double h = ((tick * 0.9 + k * 7) % 40) / 40.0;                   // 0..1 tinggi
            double ang = tick * 0.35 + k * 1.9;
            double tt = h;
            int row = (int) Math.round(h * H);
            double rad = half(tt, grow) + 1.5;
            int sx = bx + (int) Math.round((sway(row, tt, grow, tick) + Math.cos(ang) * rad) * p);
            int sy = by - (row + 1) * p;
            block(g2, k % 2 == 0 ? YELLOW : ORANGE, sx, sy, Math.max(2, p - 1), Math.max(2, p - 1));
        }
        g2.setComposite(old);
    }
}
