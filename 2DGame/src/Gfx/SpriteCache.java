package Gfx;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.WeakHashMap;

/** Gambar turunan yang cukup dihitung sekali: siluet bayangan, versi ber-volume, oval lembut, dan titik pendar. */
final class SpriteCache {

    private SpriteCache() {}

    /** Siluet hitam (sudah diperkecil) plus titik pijak sprite dalam piksel gambar ASLI. */
    static final class Shape {
        BufferedImage silhouette;   // null = gambar kosong
        float toSource;             // 1 piksel siluet = sekian piksel gambar asli
        float footX, footY;         // titik kaki di gambar asli
        boolean ground;             // petak tanah penuh: tanpa bayangan / volume
    }

    private static final int MAX_SIL = 96;
    private static final Map<BufferedImage, Shape> shapes = new WeakHashMap<>();
    private static final Map<BufferedImage, BufferedImage> volumes = new WeakHashMap<>();
    private static final Map<Integer, BufferedImage> glows = new java.util.HashMap<>();
    private static BufferedImage oval;

    static Shape shape(BufferedImage img) {
        Shape s = shapes.get(img);
        if (s != null) return s;
        s = new Shape();
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        int top = h, bottom = -1;
        int need = Math.max(1, w / 40);
        for (int y = 0; y < h; y++) {
            int n = 0;
            for (int x = 0; x < w; x++) if ((px[y * w + x] >>> 24) > 160) n++;
            if (n >= need) { if (y < top) top = y; bottom = y; }
        }
        // gambar persegi yang penuh = petak tanah, bukan benda berdiri
        s.ground = (px[0] >>> 24) > 160 && (px[w - 1] >>> 24) > 160 && (px[w * h - 1] >>> 24) > 160 && (px[w * (h - 1)] >>> 24) > 160;
        if (bottom >= 0 && !s.ground) {
            int from = bottom - Math.max(1, (bottom - top) / 7);
            long sum = 0; int n = 0, minX = w, maxX = 0;
            for (int y = Math.max(0, from); y <= bottom; y++) {
                for (int x = 0; x < w; x++) {
                    if ((px[y * w + x] >>> 24) > 160) {
                        sum += x; n++;
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                    }
                }
            }
            s.footX = n == 0 ? w / 2f : sum / (float) n + 0.5f;
            s.footY = bottom + 1;

            float k = Math.max(1f, Math.max(w, h) / (float) MAX_SIL);
            int sw = Math.max(1, Math.round(w / k)), sh = Math.max(1, Math.round(h / k));
            BufferedImage sil = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB_PRE);
            for (int y = 0; y < sh; y++) {
                int sy = Math.min(h - 1, (int) ((y + 0.5f) * k));
                if (sy > bottom) continue;
                for (int x = 0; x < sw; x++) {
                    int sx = Math.min(w - 1, (int) ((x + 0.5f) * k));
                    if ((px[sy * w + sx] >>> 24) > 160) sil.setRGB(x, y, 0xFF000000);
                }
            }
            s.silhouette = sil;
            s.toSource = w / (float) sw;
        }
        shapes.put(img, s);
        return s;
    }

    /** Shading semu-3D: atas-kiri terang, dasar gelap, garis tepi menyala di sisi cahaya dan gelap di sisi seberang. */
    static BufferedImage volume(BufferedImage img, int drawWidth) {
        BufferedImage out = volumes.get(img);
        if (out != null) return out;
        out = shade(img, drawWidth);
        volumes.put(img, out);
        return out;
    }

    /** Versi tanpa cache dari volume() (dipakai Scaled: shading dihitung di gambar yang sudah diperkecil). */
    static BufferedImage shade(BufferedImage img, int drawWidth) {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        int left = w, right = 0, top = h, bottom = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((px[y * w + x] >>> 24) > 160) {
                    if (x < left) left = x;
                    if (x > right) right = x;
                    if (y < top) top = y;
                    if (y > bottom) bottom = y;
                }
            }
        }
        float bw = Math.max(1, right - left), bh = Math.max(1, bottom - top);
        int d = Math.max(1, Math.round(3f * w / Math.max(1, Math.abs(drawWidth))));
        int[] res = new int[px.length];
        for (int y = 0; y < h; y++) {
            float v = Math.max(0f, Math.min(1f, (y - top) / bh));
            for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                int a = c >>> 24;
                if (a <= 160) { res[y * w + x] = c; continue; }
                float u = Math.max(0f, Math.min(1f, (x - left) / bw));
                float f = 1.13f - 0.22f * v + 0.14f * (0.5f - u);
                if (v > 0.78f) f -= (v - 0.78f) * 0.9f;
                float warm = 0f;
                if (clear(px, w, h, x - d, y - d) || clear(px, w, h, x, y - d)) { f += 0.24f * (1f - v); warm = 20f * (1f - v); }
                else if (clear(px, w, h, x + d, y + d) || clear(px, w, h, x + d, y)) f -= 0.24f;
                int r = clamp((int) (((c >> 16) & 255) * f + warm));
                int g = clamp((int) (((c >> 8) & 255) * f + warm * 0.75f));
                int b = clamp((int) ((c & 255) * (f + (f < 1f ? (1f - f) * 0.25f : 0f))));   // bagian gelap condong kebiruan
                res[y * w + x] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, res, 0, w);
        return out;
    }

    private static boolean clear(int[] px, int w, int h, int x, int y) {
        return x < 0 || y < 0 || x >= w || y >= h || (px[y * w + x] >>> 24) <= 60;
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    static BufferedImage softOval() {
        if (oval == null) oval = radial(48, 0x000000, 210, 1.3);
        return oval;
    }

    static BufferedImage glow(int rgb) {
        BufferedImage g = glows.get(rgb);
        if (g == null) {
            g = radial(32, rgb, 230, 2.2);
            glows.put(rgb, g);
        }
        return g;
    }

    private static BufferedImage radial(int n, int rgb, int maxAlpha, double power) {
        BufferedImage im = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        double c = (n - 1) / 2.0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double d = Math.hypot(x - c, y - c) / c;
                int a = d >= 1 ? 0 : (int) (maxAlpha * Math.min(1.0, Math.pow(1 - d, power) * 1.7));
                im.setRGB(x, y, (a << 24) | rgb);
            }
        }
        return im;
    }

    static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }
}
