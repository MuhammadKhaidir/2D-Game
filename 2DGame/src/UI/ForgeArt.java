package UI;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Tekstur forge bergaya PBR, dibuat sekali lewat kode: heightmap dari value noise (fbm) lalu diberi
 * cahaya dari kiri atas (diffuse + specular sesuai roughness). Murni BufferedImage, gak butuh file.
 */
final class ForgeArt {

    private ForgeArt() {}

    /** Besi tempa gelap: agak kasar, kilap logam, bekas pukulan palu. */
    static BufferedImage iron(int w, int h)    { return plate(w, h, new Color(58, 54, 54), 0.34, 22, 2.6, 0.55, 11, 1); }
    /** Batu dapur tempa: matte, butiran kasar. */
    static BufferedImage stone(int w, int h)   { return plate(w, h, new Color(44, 34, 28), 0.05, 4, 2.0, 0.0, 23, 1); }
    /** Perunggu tua buat tombol: kilap, serat horizontal. */
    static BufferedImage bronze(int w, int h)  { return plate(w, h, new Color(168, 108, 42), 0.60, 28, 1.4, 0.0, 37, 5); }
    /** Perunggu mati (tombol nonaktif). */
    static BufferedImage dull(int w, int h)    { return plate(w, h, new Color(74, 64, 56), 0.10, 6, 1.2, 0.0, 41, 3); }

    private static BufferedImage plate(int w, int h, Color base, double specular, double shininess,
                                       double bump, double dents, int seed, int stretch) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        double[][] height = new double[w + 1][h + 1];
        for (int x = 0; x <= w; x++) {
            for (int y = 0; y <= h; y++) {
                double v = fbm(x / (double) stretch, y, seed);
                if (dents > 0) v -= dents * Math.max(0, noise(x / 17.0, y / 17.0, seed + 5) - 0.6) * 2;
                height[x][y] = v;
            }
        }
        double lx = -0.5, ly = -0.65, lz = 0.57;            // arah cahaya
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                double nx = (height[x][y] - height[x + 1][y]) * bump;
                double ny = (height[x][y] - height[x][y + 1]) * bump;
                double len = Math.sqrt(nx * nx + ny * ny + 1);
                double dot = Math.max(0, (nx * lx + ny * ly + lz) / len);
                double albedo = 0.86 + 0.28 * noise(x / 40.0, y / 40.0, seed + 9);
                double light = (0.55 + 0.75 * dot) * albedo;
                double spec = specular * Math.pow(dot, shininess) * 160;
                img.setRGB(x, y, rgb(base.getRed() * light + spec,
                                     base.getGreen() * light + spec * 0.9,
                                     base.getBlue() * light + spec * 0.75));
            }
        }
        return img;
    }

    /** Gambar tekstur plus bevel dan bayangan dalam. sunken = cekung (slot), selain itu timbul. */
    static void bevel(Graphics2D g2, BufferedImage tex, int x, int y, boolean sunken) {
        int w = tex.getWidth(), h = tex.getHeight();
        g2.drawImage(tex, x, y, null);
        Color top    = sunken ? new Color(0, 0, 0, 170) : new Color(255, 225, 180, 90);
        Color bottom = sunken ? new Color(255, 225, 180, 60) : new Color(0, 0, 0, 170);
        for (int i = 0; i < 2; i++) {
            g2.setColor(top);
            g2.fillRect(x + i, y + i, w - 2 * i, 1);
            g2.fillRect(x + i, y + i, 1, h - 2 * i);
            g2.setColor(bottom);
            g2.fillRect(x + i, y + h - 1 - i, w - 2 * i, 1);
            g2.fillRect(x + w - 1 - i, y + i, 1, h - 2 * i);
        }
    }

    /** Paku keling besi dengan kilap. */
    static void rivet(Graphics2D g2, int cx, int cy) {
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillOval(cx - 4, cy - 3, 10, 10);
        g2.setColor(new Color(92, 84, 80));
        g2.fillOval(cx - 4, cy - 4, 8, 8);
        g2.setColor(new Color(215, 200, 180));
        g2.fillOval(cx - 2, cy - 3, 3, 3);
    }

    private static double fbm(double x, double y, int seed) {
        return noise(x / 14, y / 14, seed) * 0.6 + noise(x / 5, y / 5, seed + 1) * 0.28
             + noise(x / 1.7, y / 1.7, seed + 2) * 0.12;
    }

    private static double noise(double x, double y, int seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        double a = hash(x0, y0, seed) + (hash(x0 + 1, y0, seed) - hash(x0, y0, seed)) * fx;
        double b = hash(x0, y0 + 1, seed) + (hash(x0 + 1, y0 + 1, seed) - hash(x0, y0 + 1, seed)) * fx;
        return a + (b - a) * fy;
    }

    private static double hash(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1274126177;
        n = (n ^ (n >>> 13)) * 1103515245;
        return ((n ^ (n >>> 16)) & 0xFFFF) / 65535.0;
    }

    private static int rgb(double r, double g, double b) {
        return (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    private static int clamp(double v) { return (int) Math.max(0, Math.min(255, v)); }
}
