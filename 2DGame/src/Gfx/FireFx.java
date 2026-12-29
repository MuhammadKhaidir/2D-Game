package Gfx;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/**
 * Api prosedural bergaya material PBR (versi 2D): bentuknya dari noise fraktal yang bergulir, warnanya dari "suhu"
 * (inti putih -> kuning -> oranye -> merah -> jelaga), jadi terlihat memancar sendiri. Frame dibuat sekali lalu dipakai ulang.
 */
public final class FireFx {

    private static final int S = 48, FRAMES = 16, PERIOD = 8;

    // suhu -> warna {suhu, a, r, g, b}
    private static final int[][] HOT = {
        { 0, 0, 40, 10, 8 }, { 14, 90, 60, 18, 14 }, { 28, 200, 140, 22, 8 }, { 45, 240, 225, 66, 10 },
        { 62, 255, 255, 134, 18 }, { 78, 255, 255, 205, 60 }, { 100, 255, 255, 250, 222 } };
    private static final int[][] RED = {
        { 0, 0, 30, 4, 6 }, { 14, 90, 52, 8, 10 }, { 28, 200, 112, 8, 8 }, { 45, 240, 184, 18, 10 },
        { 62, 255, 232, 48, 16 }, { 78, 255, 255, 116, 30 }, { 100, 255, 255, 212, 150 } };

    private static final BufferedImage[][] COMET = new BufferedImage[2][], BALL = new BufferedImage[2][];

    private FireFx() {}

    /** Bola api melesat. (x, y) = pusat kepala api, angle = arah terbang (radian), size = panjang total (piksel). */
    public static void comet(Graphics2D g2, double x, double y, double angle, double size, boolean red, int tick) {
        BufferedImage img = frames(COMET, red, true)[Math.floorMod(tick, FRAMES)];
        AffineTransform at = new AffineTransform();
        at.translate(x, y);
        at.rotate(angle);
        at.scale(size / S, size / S);
        at.translate(-S * 0.70, -S * 0.5);
        draw(g2, img, at);
    }

    /** Gumpalan api diam (lidah api ke atas): ngecas di tangan, ledakan. alpha 0..1. */
    public static void ball(Graphics2D g2, double x, double y, double size, boolean red, int tick, float alpha) {
        if (alpha <= 0f || size < 2) return;
        BufferedImage img = frames(BALL, red, false)[Math.floorMod(tick, FRAMES)];
        AffineTransform at = new AffineTransform();
        at.translate(x, y);
        at.scale(size / S, size / S);
        at.translate(-S * 0.5, -S * 0.62);
        Composite old = g2.getComposite();
        if (alpha < 1f) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        draw(g2, img, at);
        g2.setComposite(old);
    }

    // ------------------------------------------------------------------ batu meteor: material PBR 2D

    private static final int R = 40;
    private static BufferedImage[] rocks;

    /** Batu meteor berdiameter `size` piksel. Berputar lewat `tick`, arah cahayanya tetap (kiri atas). */
    public static void rock(Graphics2D g2, double x, double y, double size, int tick) {
        AffineTransform at = new AffineTransform();
        at.translate(x - size / 2, y - size / 2);
        at.scale(size / R, size / R);
        draw(g2, rockFrames()[Math.floorMod(tick, FRAMES)], at);
    }

    private static synchronized BufferedImage[] rockFrames() {
        if (rocks == null) {
            rocks = new BufferedImage[FRAMES];
            for (int f = 0; f < FRAMES; f++) rocks[f] = bakeRock(f * Math.PI * 2 / FRAMES);
        }
        return rocks;
    }

    private static BufferedImage bakeRock(double spin) {
        BufferedImage img = new BufferedImage(R, R, BufferedImage.TYPE_INT_ARGB);
        double cos = Math.cos(spin), sin = Math.sin(spin), e = 1.5 / R;
        for (int py = 0; py < R; py++)
            for (int px = 0; px < R; px++) {
                double x = (px + 0.5) * 2 / R - 1, y = (py + 0.5) * 2 / R - 1;
                double u = x * cos + y * sin, v = -x * sin + y * cos;          // koordinat menempel di batu
                double edge = 0.80 + 0.28 * (fbm(u / Math.max(0.3, Math.hypot(u, v)) * 2 + 5, v / Math.max(0.3, Math.hypot(u, v)) * 2 + 5, false) - 0.5);
                double d = Math.hypot(x, y) / edge;
                if (d > 1) continue;
                // normal = bentuk bola + tonjolan dari noise
                double bx = height(x - e, y, cos, sin) - height(x + e, y, cos, sin);
                double by = height(x, y - e, cos, sin) - height(x, y + e, cos, sin);
                double nx = x / edge * 0.8 + bx * 3.2, ny = y / edge * 0.8 + by * 3.2, nz = Math.sqrt(Math.max(0.05, 1 - d * d));
                double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
                double diff = Math.max(0, (-0.5 * nx - 0.6 * ny + 0.62 * nz) / len);
                double spec = Math.pow(diff, 14) * 60;
                double albedo = 0.55 + 0.75 * fbm(u * 5 + 11, v * 5 + 3, false);     // basalt gelap
                double light = (0.28 + 1.0 * diff) * albedo;
                double r = 112 * light + spec, g = 74 * light + spec * 0.8, b = 62 * light + spec * 0.7;
                // retakan membara (emisif) + tepi terpanggang
                double crack = 1 - Math.abs(fbm(u * 3 + 20, v * 3 + 7, false) - 0.5) * 9;
                double glow = Math.max(Math.max(0, crack), Math.max(0, d - 0.82) * 3.5);
                if (glow > 0) {
                    double k = Math.min(1, glow);
                    r += (255 - r) * k;
                    g += (60 + 170 * k * k - g) * k;
                    b += (20 + 60 * k * k * k - b) * k;
                }
                img.setRGB(px, py, 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b));
            }
        return img;
    }

    private static double height(double x, double y, double cos, double sin) {
        return fbm((x * cos + y * sin) * 3.5 + 2, (-x * sin + y * cos) * 3.5 + 8, false) * 0.5;
    }

    private static int clamp(double v) { return (int) Math.max(0, Math.min(255, v)); }

    // ------------------------------------------------------------------ bekas ledakan meteor: kawah hangus + retakan membara

    private static final int CW = 128, CH = 92;
    private static BufferedImage crater, lava;

    /** Kawah berpusat di (x, y) selebar 2*rx. alpha = sisa terlihat, heat = seberapa panas retakannya (0..1). */
    public static void crater(Graphics2D g2, double x, double y, double rx, double ry, float alpha, float heat) {
        if (alpha <= 0f) return;
        bakeCrater();
        AffineTransform at = new AffineTransform();
        at.translate(x - rx, y - ry);
        at.scale(2 * rx / CW, 2 * ry / CH);
        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha)));
        draw(g2, crater, at);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha * heat))));
        draw(g2, lava, at);
        g2.setComposite(old);
    }

    private static synchronized void bakeCrater() {
        if (crater != null) return;
        BufferedImage rock = new BufferedImage(CW, CH, BufferedImage.TYPE_INT_ARGB);
        BufferedImage hot = new BufferedImage(CW, CH, BufferedImage.TYPE_INT_ARGB);
        for (int py = 0; py < CH; py++)
            for (int px = 0; px < CW; px++) {
                double x = (px + 0.5) * 2 / CW - 1, y = (py + 0.5) * 2 / CH - 1;
                double edge = 0.86 + 0.34 * (fbm(x * 3 + 31, y * 3 + 17, false) - 0.5);
                double d = Math.hypot(x, y) / edge;
                if (d > 1) continue;
                // material: tanah hangus, diterangi dari kiri atas lewat peta tinggi (cekungan + bibir + bongkahan)
                double nx = (ground(x - 0.02, y) - ground(x + 0.02, y)) * 9;
                double ny = (ground(x, y - 0.02) - ground(x, y + 0.02)) * 9;
                double diff = Math.max(0, (-0.5 * nx - 0.6 * ny + 0.62) / Math.sqrt(nx * nx + ny * ny + 1));
                double grain = fbm(x * 14 + 3, y * 14 + 9, false), ash = fbm(x * 5 + 40, y * 5 + 2, false);
                double light = (0.3 + 0.95 * diff) * (0.6 + 0.7 * grain) * (0.45 + 0.55 * Math.min(1, d * 1.4));
                double r = 98 * light, g = 72 * light, b = 58 * light;
                if (ash > 0.62) { double k = (ash - 0.62) * 2.5; r += 60 * k; g += 56 * k; b += 52 * k; }   // abu
                int a = d > 0.75 ? clamp(255 * (1 - d) / 0.25) : 255;                                        // tepi melebur ke tanah
                rock.setRGB(px, py, (a << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b));
                // emisif: retakan berkelok (noise ridged) + lelehan di pusat
                double wx = x + (fbm(x * 4, y * 4 + 60, false) - 0.5) * 0.35, wy = y + (fbm(x * 4 + 60, y * 4, false) - 0.5) * 0.35;
                double crack = 1 - Math.abs(fbm(wx * 4 + 12, wy * 4 + 25, false) - 0.5) * 22;
                double molten = Math.max(0, 1 - d / 0.32) * (fbm(x * 9 + 7, y * 9 + 7, false) + 0.35);
                double t = Math.min(1, Math.max(crack * (0.95 - d) * 1.15, molten) * 1.25);
                if (t > 0.08) hot.setRGB(px, py, color(HOT, 25 + 70 * t));
            }
        lava = hot;
        crater = rock;
    }

    private static double ground(double x, double y) {
        double d = Math.hypot(x, y);
        double bowl = 0.22 * Math.exp(-Math.pow((d - 0.68) / 0.13, 2)) - 0.18 * Math.max(0, 1 - d / 0.6);
        return bowl + 0.22 * fbm(x * 7 + 21, y * 7 + 13, false);
    }

    private static void draw(Graphics2D g2, BufferedImage img, AffineTransform at) {
        Object old = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);   // tetap pixel art
        g2.drawImage(img, at, null);
        if (old != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
    }

    private static synchronized BufferedImage[] frames(BufferedImage[][] cache, boolean red, boolean comet) {
        int k = red ? 1 : 0;
        if (cache[k] == null) {
            cache[k] = new BufferedImage[FRAMES];
            for (int f = 0; f < FRAMES; f++) cache[k][f] = bake(f, comet, red ? RED : HOT);
        }
        return cache[k];
    }

    private static BufferedImage bake(int f, boolean comet, int[][] ramp) {
        BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        double flow = f * (double) PERIOD / FRAMES;   // geser noise; habis FRAMES frame balik ke awal
        for (int py = 0; py < S; py++)
            for (int px = 0; px < S; px++) {
                double u = (px + 0.5) / S, v = (py + 0.5) / S, heat;
                if (comet) {
                    double n = fbm(u * 6 + flow, v * 7, true), w = fbm(u * 4 + flow, v * 4 + 9, true) - 0.5;
                    double head = 0.70, tail = Math.max(0, (head - u) / head);
                    double r = 0.24 * (1 - tail * 0.85);
                    double dx = Math.max(0, u - head), dy = v - 0.5 + w * tail * 0.45;
                    double d = 1 - Math.hypot(dx, dy) / Math.max(0.02, r);
                    heat = d * 0.95 + (n - 0.5) * (0.6 + 1.6 * tail) + 0.22 - tail * 0.35;
                    if (u < 0.08) heat *= u / 0.08;
                } else {
                    double n = fbm(v * 6 + flow, u * 7, true), w = fbm(v * 4 + flow, u * 4 + 5, true) - 0.5;
                    double up = Math.max(0, (0.62 - v) / 0.62);
                    double dx = u - 0.5 + w * up * 0.4, dy = v - 0.62;
                    double d = 1 - Math.hypot(dx / (1 - up * 0.55), dy < 0 ? dy * 0.55 : dy * 1.15) / 0.30;
                    heat = d * 0.9 + (n - 0.5) * (0.7 + 1.5 * up) + 0.18;
                }
                if (heat > 0.02) img.setRGB(px, py, color(ramp, Math.min(1, heat) * 100));
            }
        return img;
    }

    /** Warna bertingkat (bukan gradasi halus) supaya senada dengan pixel art. */
    private static int color(int[][] ramp, double t) {
        t = Math.floor(t / 7) * 7;
        int i = 1;
        while (i < ramp.length - 1 && t > ramp[i][0]) i++;
        int[] a = ramp[i - 1], b = ramp[i];
        double k = Math.max(0, Math.min(1, (t - a[0]) / (b[0] - a[0])));
        int[] c = new int[4];
        for (int j = 0; j < 4; j++) c[j] = (int) Math.round(a[j + 1] + (b[j + 1] - a[j + 1]) * k);
        return (c[0] << 24) | (c[1] << 16) | (c[2] << 8) | c[3];
    }

    /** Noise 3 oktaf; sumbu x berulang tiap PERIOD satuan. */
    private static double fbm(double x, double y, boolean loop) {
        double sum = 0, amp = 0.57;
        for (int o = 0, m = 1; o < 3; o++, m *= 2, amp *= 0.5)
            sum += amp * noise(x * m, y * m, loop ? PERIOD * m : 1 << 20);
        return sum;
    }

    private static double noise(double x, double y, int period) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        int a = Math.floorMod(x0, period), b = Math.floorMod(x0 + 1, period);
        double top = hash(a, y0) + (hash(b, y0) - hash(a, y0)) * fx;
        double bot = hash(a, y0 + 1) + (hash(b, y0 + 1) - hash(a, y0 + 1)) * fx;
        return top + (bot - top) * fy;
    }

    private static double hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 65535.0;
    }
}
