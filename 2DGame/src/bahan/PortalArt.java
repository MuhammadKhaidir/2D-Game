package bahan;

import java.awt.image.BufferedImage;

import bahan.Sprite3D.Convex;
import bahan.Sprite3D.Hit;
import bahan.Sprite3D.Tex;

/**
 * Gambar Gerbang Portal di halaman Istana Kerajaan: panggung batu bertingkat berlingkar rune, cincin gerbang
 * 24 balok (pita luar berukir rune + pita dalam beralur energi), dua tugu kristal, kunci lengkung bermata permata,
 * pecahan kristal, dan kristal melayang. Ukuran {@link #TILES_W} x {@link #TILES_H} tile, 24 piksel seni per tile,
 * diperbesar {@link #Z}x (tile 48 px).
 *
 * Bagian batu dipotret SEKALI oleh {@link Sprite3D}. Semua bagian yang menyala (pusaran portal, rune, alur energi,
 * lingkaran lantai, orb) ditandai dengan warna kunci khusus (lihat {@link #key}) lalu diganti per frame di {@link #compose},
 * jadi tiap frame murah: pusaran berputar, denyut energi merambat mengitari cincin, kristal melayang naik-turun,
 * partikel naik, dan pendar ungu menyapu batu di sekelilingnya.
 */
final class PortalArt {

    private PortalArt() {}

    static final int TILES_W = 7, TILES_H = 9;
    static final int PX_PER_TILE = 24;
    static final int W = TILES_W * PX_PER_TILE, H = TILES_H * PX_PER_TILE;
    static final int Z = 2;
    /** jumlah frame animasi (satu putaran penuh, berulang mulus) */
    static final int FRAMES = 12;

    private static final double K = Sprite3D.K;
    private static final double BASE = 196;                    // baris gambar tempat tanah (z = 0)
    private static final double CX = 84, ZC = 46, CY = 65;     // pusat cincin gerbang
    private static final double RO = 56, RM = 45, RI = 38;     // jari-jari luar, batas pita luar/dalam, lubang
    private static final double ZF_OUT = ZC - 7, ZF_IN = ZC - 4, ZF_DISC = ZC - 0.5;
    private static final double TOP_STEP = 11;                 // tinggi lantai panggung atas
    private static final int SEG = 24;
    private static final double TWO_PI = Math.PI * 2;

    private static final int GOLD = 0xD9A93A, GOLD_D = 0x8E6618, GOLD_HI = 0xFFE58A;
    private static final int SLATE = 0x777C91, SLATE_D = 0x50546A, SLATE_L = 0x9AA0B8;
    private static final int VIOLET = 0x9B5CFF, MAGENTA = 0xE04BD8, CYAN = 0x4DE8FF, HOT = 0xF6EEFF;

    // jenis warna kunci (lihat key())
    private static final int K_DISC = 1, K_GLYPH = 2, K_CHAN = 3, K_FLOOR = 4, K_PILLAR = 5, K_ORB = 6, K_GEM = 7;

    // ================================================================== kunci warna

    /** Piksel menyala yang nanti diganti per frame: merah 0xFC, hijau = jenis, biru = tingkat terang lokal (0..255). */
    private static int key(int kind, double level) {
        int l = (int) Math.max(0, Math.min(255, Math.round(level * 255)));
        return (Sprite3D.EMIT << 24) | 0xFC0000 | (kind << 8) | l;
    }

    private static boolean isKey(int c) {
        return (c >>> 24) == 0xFF && ((c >> 16) & 255) == 0xFC && ((c >> 8) & 255) >= 1 && ((c >> 8) & 255) <= 7;
    }

    // ================================================================== bantu

    private static int mul(int c, double f) { return Sprite3D.mul(c | 0xFF000000, f); }

    private static int mix(int a, int b, double t) { return Sprite3D.mix(a, b, Math.max(0, Math.min(1, t))); }

    private static double clamp01(double v) { return v < 0 ? 0 : (v > 1 ? 1 : v); }

    private static double smooth(double a, double b, double v) {
        double t = clamp01((v - a) / (b - a));
        return t * t * (3 - 2 * t);
    }

    private static int ramp(double v, int... cs) {
        v = clamp01(v) * (cs.length - 1);
        int i = Math.min(cs.length - 2, (int) v);
        return mix(cs[i], cs[i + 1], v - i);
    }

    private static <T extends Sprite3D.Shape> T put(Sprite3D s, T sh) {
        sh.id = s.list.size() + 1;
        s.list.add(sh);
        return sh;
    }

    /** Pelapukan batu: bercak, retak halus, lumut di dekat tanah, lelehan vertikal. */
    private static int weather(int c, double x, double y, double z, int seed, double mossTop, double mossAmt) {
        double n = Sprite3D.noise(x * 0.33 + z * 0.21, y * 0.33, seed);
        double g = Sprite3D.noise(x * 1.5 + z * 0.9, y * 1.5, seed + 7);
        c = mul(c, 0.88 + 0.22 * n + 0.10 * (g - 0.5));
        double cr = Math.abs(Sprite3D.noise(x * 0.21 + z * 0.12, y * 0.21, seed + 13) - 0.5);
        if (cr < 0.011) c = mul(c, 0.58);
        double st = Sprite3D.noise(x * 0.9, y * 0.06 + z * 0.02, seed + 19);
        if (st > 0.64) c = mul(c, 0.90);
        if (y < mossTop && mossAmt > 0) {
            double m = Sprite3D.noise(x * 0.16 + z * 0.1, y * 0.2, seed + 23);
            double f = clamp01((m - 0.46) * 3.2) * (1 - y / mossTop) * mossAmt;
            if (f > 0) c = mix(c, 0x4F7038, f * 0.85);
        }
        return c;
    }

    // ================================================================== rune

    private static final boolean[][][] GLYPHS = makeGlyphs(32);

    private static boolean[][][] makeGlyphs(int n) {
        boolean[][][] g = new boolean[n][5][5];
        for (int k = 0; k < n; k++) {
            boolean[][] m = g[k];
            for (int r = 0; r < 5; r++) m[r][2] = true;
            int strokes = 2 + (Sprite3D.hash(k, 3, 77) & 1);
            for (int s = 0; s < strokes; s++) {
                int r0 = (Sprite3D.hash(k, s, 11) >>> 3) % 5;
                int side = ((Sprite3D.hash(k, s, 12) >>> 5) & 1) == 0 ? 0 : 4;
                int dr = ((Sprite3D.hash(k, s, 13) >>> 7) % 3) - 1;
                int r1 = Math.max(0, Math.min(4, r0 + dr * 2));
                int steps = Math.max(Math.abs(r1 - r0), Math.abs(side - 2));
                for (int i = 0; i <= steps; i++) {
                    double t = steps == 0 ? 0 : i / (double) steps;
                    m[(int) Math.round(r0 + (r1 - r0) * t)][(int) Math.round(2 + (side - 2) * t)] = true;
                }
            }
            if ((Sprite3D.hash(k, 5, 91) & 3) == 0) { m[4][1] = m[4][3] = true; }   // palang atas pada sebagian rune
        }
        return g;
    }

    private static boolean glyphAt(boolean[][] g, int r, int c) {
        return r >= 0 && r < 5 && c >= 0 && c < 5 && g[r][c];
    }

    // ================================================================== balok cincin

    private static final class Seg implements Tex {
        final int i, band;
        final double a0, a1;

        Seg(int i, int band) {
            this.i = i;
            this.band = band;
            a0 = i * TWO_PI / SEG;
            a1 = (i + 1) * TWO_PI / SEG;
        }

        @Override public int at(Hit h) {
            double dx = h.px - CX, dy = h.py - CY, rho = Math.hypot(dx, dy);
            double th = Math.atan2(dy, dx) - a0;
            th = ((th + Math.PI) % TWO_PI + TWO_PI) % TWO_PI - Math.PI;
            double frac = th / (a1 - a0);                        // 0 = sisi kiri balok, 1 = sisi kanan
            double var = (Sprite3D.rnd(i, band, 41) - 0.5) * 0.24;
            int base = band == 0 ? SLATE : mix(SLATE, SLATE_D, 0.25);
            int c = mul(base, 1 + var);
            c = weather(c, h.px, h.py, h.pz, 500 + band * 31, 40, 0.9);
            boolean front = h.nz < -0.9;
            double nrx = dx / Math.max(rho, 1e-6), nry = dy / Math.max(rho, 1e-6);
            if (!front) {
                // dinding terowongan (menghadap pusat): terkena pendar portal
                if (band == 1 && h.nx * nrx + h.ny * nry < -0.7) {
                    double tint = 0.30 + 0.12 * Sprite3D.noise(h.px * 0.4, h.pz * 0.4, 61);
                    return mix(c, 0x8A5CFF, tint);
                }
                return c;
            }
            boolean seam = frac < 0.045 || frac > 0.955;
            if (seam) return mul(c, 0.50);
            if (frac < 0.12) c = mul(c, 1.08);
            else if (frac > 0.88) c = mul(c, 0.90);
            double arc = (a1 - a0);
            if (band == 0) {
                if (rho > RO - 1.3) return mul(c, 1.16);
                if (rho > RO - 4.0 && rho < RO - 2.6) {            // inlay emas
                    int gc = mix(GOLD_D, GOLD, 0.5 + 0.5 * Math.sin(frac * 12 + i));
                    if (rho < RO - 3.1 && rho > RO - 3.5) gc = mix(gc, GOLD_HI, 0.55);
                    return gc;
                }
                if (rho < RM + 1.0) return mul(c, 0.78);
                // rune berukir
                double gr = rho - 46.6;
                double gt = (frac - 0.5) * arc * 49.8;
                int row = (int) Math.floor(gr / 1.28), col = (int) Math.floor(gt / 1.40 + 2.5);
                boolean[][] g = GLYPHS[(i * 7 + 3) % GLYPHS.length];
                if (glyphAt(g, row, col)) return key(K_GLYPH, 0.75 + 0.25 * Sprite3D.rnd(row, col, i));
                for (int dr = -1; dr <= 1; dr++)
                    for (int dc = -1; dc <= 1; dc++)
                        if ((dr != 0 || dc != 0) && glyphAt(g, row + dr, col + dc)) return mul(c, 0.55);
                return c;
            }
            // pita dalam: alur energi dengan tepi menjorok
            if (rho > 40.6 && rho < 42.4) return key(K_CHAN, 0.55 + 0.45 * smooth(0, 1, 1 - Math.abs(rho - 41.5) / 0.9));
            if (rho > 39.5 && rho <= 40.6) return mul(c, 0.66);
            if (rho >= 42.4 && rho < 43.5) return mul(c, 0.66);
            if (rho > RM - 1.2) return mul(c, 1.12);
            if (rho < RI + 1.0) return mul(c, 0.85);
            return c;
        }
    }

    private static Convex wedge(Sprite3D s, double a0, double a1, double r0, double r1, double zf, double zb, Tex tex) {
        Convex c = new Convex();
        double m = (a0 + a1) / 2, ox = Math.cos(m), oy = Math.sin(m);
        c.plane(0, 0, -1, -zf, 0).plane(0, 0, 1, zb, 1);
        c.plane(ox, oy, 0, ox * CX + oy * CY + r1, 2);
        c.plane(-ox, -oy, 0, -(ox * CX + oy * CY) - r0, 3);
        double t0x = -Math.sin(a0), t0y = Math.cos(a0), t1x = -Math.sin(a1), t1y = Math.cos(a1);
        c.plane(-t0x, -t0y, 0, -(t0x * CX + t0y * CY), 4);
        c.plane(t1x, t1y, 0, t1x * CX + t1y * CY, 5);
        double k = 1 / Math.cos((a1 - a0) / 2);
        double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9;
        for (double a : new double[] {a0, a1}) {
            for (double r : new double[] {r0 / k, r1 * k}) {
                double px = CX + r * Math.cos(a), py = CY + r * Math.sin(a);
                minX = Math.min(minX, px); maxX = Math.max(maxX, px);
                minY = Math.min(minY, py); maxY = Math.max(maxY, py);
            }
        }
        c.x0 = minX - 1; c.x1 = maxX + 1; c.y0 = minY - 1; c.y1 = maxY + 1; c.z0 = zf; c.z1 = zb;
        c.tex = tex;
        return put(s, c);
    }

    /** Oktahedron memanjang (kristal): |x|/a + |y|/b + |z|/a <= 1 di sekitar (cx, cy, cz). */
    private static Convex octa(Sprite3D s, double cx, double cy, double cz, double a, double b, Tex tex) {
        Convex c = new Convex();
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sy = -1; sy <= 1; sy += 2)
                for (int sz = -1; sz <= 1; sz += 2) {
                    double nx = sx / a, ny = sy / b, nz = sz / a;
                    c.plane(nx, ny, nz, 1 + nx * cx + ny * cy + nz * cz, (sx + 1) / 2 + (sy + 1) + (sz + 1) * 2);
                }
        c.x0 = cx - a; c.x1 = cx + a; c.y0 = cy - b; c.y1 = cy + b; c.z0 = cz - a; c.z1 = cz + a;
        c.tex = tex;
        return put(s, c);
    }

    // ================================================================== panggung

    private static Tex plinth(int base, int seed, int bh, boolean upper) {
        return h -> {
            if (h.ny > 0.9) return plinthTop(h, base, seed, upper);
            int c = Sprite3D.brick(h.u, h.v, base, seed, 15, bh);
            return weather(c, h.px, h.py, h.pz, seed, upper ? 14 : 9, upper ? 0.45 : 1.0);
        };
    }

    private static int polarSlab(double rho, double th, int base, int seed) {
        double ringW = 6, ri = Math.floor(rho / ringW), rf = rho - ri * ringW;
        double cells = Math.max(6, Math.round(TWO_PI * (ri + 0.5) * ringW / 10));
        double a = (th + Math.PI) / TWO_PI * cells + (((int) ri & 1) == 0 ? 0 : 0.5);
        double ci = Math.floor(a), af = (a - ci) * (TWO_PI * rho / cells);
        double var = (Sprite3D.rnd((int) ci, (int) ri, seed) - 0.5) * 0.20;
        double f = 1 + var;
        if (rf < 0.9 || af < 0.9) f *= 0.55;
        else if (rf > ringW - 1.2) f *= 1.12;
        else if (af < 2.0) f *= 1.06;
        return mul(base, f);
    }

    private static int plinthTop(Hit h, int base, int seed, boolean upper) {
        double dx = h.px - CX, dz = h.pz - ZC, rho = Math.hypot(dx, dz), th = Math.atan2(dz, dx);
        int c = polarSlab(rho, th, base, seed);
        c = weather(c, h.px, h.pz, 0, seed + 3, 0, 0);
        if (upper) {
            // lingkaran rune: alur menyala bertepi gelap, jari-jari, dan titik di ujung jari-jari
            if (rho > 49.5 && rho < 51.3) return key(K_FLOOR, 0.7 + 0.3 * smooth(0, 1, 1 - Math.abs(rho - 50.4) / 0.9));
            if (rho > 48.4 && rho <= 49.5 || rho >= 51.3 && rho < 52.4) return mul(c, 0.55);
            if (rho > 30.0 && rho < 31.4) return key(K_FLOOR, 0.6);
            if (rho > 28.9 && rho <= 30.0 || rho >= 31.4 && rho < 32.5) return mul(c, 0.55);
            double sp = (th / (TWO_PI / 12.0));
            double sd = Math.abs(sp - Math.round(sp)) * (TWO_PI / 12.0) * rho;
            if (rho > 32.5 && rho < 48.4 && sd < 0.75) return key(K_FLOOR, 0.5);
            if (rho > 32.5 && rho < 48.4 && sd < 1.6) return mul(c, 0.7);
            double sq = ((th + TWO_PI / 24.0) / (TWO_PI / 12.0));
            double qd = Math.abs(sq - Math.round(sq)) * (TWO_PI / 12.0) * rho;
            if (Math.abs(rho - 40) + qd < 2.6) return key(K_FLOOR, 1.0);          // berlian kecil
            if (rho > 54.6 && rho < 56.4) return mix(GOLD_D, GOLD, 0.4 + 0.6 * Sprite3D.noise(th * 12, rho, 9));
            return c;
        }
        if (rho > 63.4 && rho < 65.2) return mix(GOLD_D, GOLD, 0.35 + 0.65 * Sprite3D.noise(th * 14, rho, 7));
        if (rho > 62.6 && rho <= 63.4 || rho >= 65.2 && rho < 66.0) return mul(c, 0.6);
        return c;
    }

    // ================================================================== adegan batu

    private static Sprite3D scene() {
        Sprite3D s = new Sprite3D(W, H, BASE);
        s.aoRange = 9;
        s.floor(-10, W + 10, -45, 125);

        // panggung dua tingkat
        s.frustum(CX, ZC, 70, 67, 0, 6).tex(plinth(0x676B7E, 301, 6, false));
        s.frustum(CX, ZC, 62, 58, 6, TOP_STEP).tex(plinth(SLATE, 302, 5, true));

        // cincin gerbang: 24 balok pita luar + 24 balok pita dalam
        for (int i = 0; i < SEG; i++) {
            double a0 = i * TWO_PI / SEG, a1 = (i + 1) * TWO_PI / SEG;
            wedge(s, a0, a1, RM, RO, ZF_OUT, ZC + 7, new Seg(i, 0));
            wedge(s, a0, a1, RI, RM + 0.4, ZF_IN, ZC + 4, new Seg(i, 1));
        }

        // permukaan portal: lempeng tipis, di luar lingkaran tembus pandang
        s.box(CX - RI - 2, CY - RI - 2, ZC - 0.5, CX + RI + 2, CY + RI + 2, ZC + 0.5).tex(h ->
            Math.hypot(h.px - CX, h.py - CY) > RI + 0.8 ? Sprite3D.CUT : key(K_DISC, 0)).noOutline();

        // batu kunci di puncak + permata + mahkota emas
        double ky = CY + RO - 5;
        s.box(CX - 11, ky, ZC - 9.5, CX + 11, ky + 16, ZC + 9).tex(h -> {
            int c = Sprite3D.brick(h.u, h.v, mix(SLATE, SLATE_L, 0.35), 611, 11, 5);
            c = weather(c, h.px, h.py, h.pz, 612, 0, 0);
            if (h.nz < -0.9) {
                double ex = Math.min(h.px - (CX - 11), (CX + 11) - h.px), ey = Math.min(h.py - ky, ky + 16 - h.py);
                if (ex < 1.6 || ey < 1.6) return mix(GOLD_D, GOLD, 0.55);
                if (ex < 2.4 || ey < 2.4) return mix(GOLD, GOLD_HI, 0.3);
            }
            return c;
        });
        s.ball(CX, ky + 8.3, ZC - 5.5, 6.8).color(GOLD).metal(0.8);
        s.ball(CX, ky + 8.3, ZC - 10.4, 4.6).tex(h -> key(K_GEM, 0.30 + 0.70 * clamp01(-h.nz * 0.75 + h.ny * 0.25 - h.nx * 0.2))).noOutline();
        s.hip(CX - 12, CX + 12, ZC - 10.5, ZC + 10, ky + 16, ky + 25, 8.5, 5.5).tex(h -> {
            int c = Sprite3D.shingles(h.u, h.v, GOLD, 613, 5, 3);
            return mix(c, GOLD_HI, 0.15 + 0.1 * Sprite3D.noise(h.px, h.py, 614));
        }).metal(0.55);
        s.ball(CX, ky + 28, ZC, 2.6).color(GOLD).metal(0.9);
        s.cone(CX, ZC, 1.4, ky + 25, ky + 30).color(GOLD_D);

        // dua tugu kristal mengapit gerbang
        for (int side = -1; side <= 1; side += 2) {
            final double px = CX + side * 62;
            s.box(px - 6, 6, ZC - 7.5, px + 6, 12, ZC + 7.5).tex(h -> weather(Sprite3D.brick(h.u, h.v, SLATE_D, 701, 9, 4), h.px, h.py, h.pz, 702, 16, 0.8));
            s.box(px - 4.2, 12, ZC - 5.6, px + 4.2, 60, ZC + 5.6).tex(h -> {
                int c = weather(Sprite3D.brick(h.u, h.v, SLATE, 703, 8, 6), h.px, h.py, h.pz, 704, 30, 0.6);
                if (h.nz < -0.9 && Math.abs(h.px - px) < 1.05) {
                    double yy = (h.py - 14) % 9;
                    if (yy > 1.5 && yy < 7.3) return key(K_PILLAR, 0.55 + 0.45 * (1 - Math.abs(yy - 4.4) / 3));
                }
                if (h.nz < -0.9 && Math.abs(h.px - px) < 1.9) return mul(c, 0.7);
                return c;
            });
            s.box(px - 5, 59, ZC - 6.4, px + 5, 63, ZC + 6.4).color(GOLD).metal(0.7);
            s.hip(px - 6, px + 6, ZC - 7.4, ZC + 7.4, 63, 70, 3.6, 3.6).tex(h -> Sprite3D.brick(h.u, h.v, SLATE_L, 705, 8, 4));
            s.cyl(px, ZC, 2.6, 70, 73).color(GOLD_D).metal(0.5);
            s.ball(px, 78.5, ZC, 4.4).tex(h -> key(K_ORB, 0.30 + 0.70 * clamp01(-h.nz * 0.75 + h.ny * 0.3 - h.nx * 0.2))).noOutline();
            // gugusan pecahan kristal di kaki tugu
            for (int k = 0; k < 4; k++) {
                double sx = px + side * (-3 + k * 4.2) + (k == 1 ? -side * 5 : 0), sz = ZC - 11 - (k & 1) * 3 + (k == 2 ? 6 : 0);
                double hgt = 7 + ((k * 5) % 4) * 2.2;
                final int kk = k;
                octa(s, sx, 6 + hgt * 0.55, sz, 2.3 + (k & 1) * 0.6, hgt * 0.62, shardTex(kk));
            }
        }
        return s;
    }

    private static Tex shardTex(int k) {
        return h -> {
            double lit = 0.5 + 0.5 * (h.nx * -0.58 + h.ny * 0.72 + h.nz * -0.40) / 0.99;
            int c = ramp(lit * (0.85 + 0.1 * k / 3.0), 0x3A1C9A, VIOLET, 0xE8D6FF);
            return (Sprite3D.EMIT << 24) | (c & 0xFFFFFF);
        };
    }

    // ================================================================== kristal melayang

    private static final class Crystal {
        final int w, h;
        final int[] px;
        Crystal(double a, double b) {
            this.w = (int) Math.ceil(a * 2) + 6;
            this.h = (int) Math.ceil(b * 2) + 8;
            Sprite3D s = new Sprite3D(w, h, h);
            s.aoRange = 4;
            octa(s, w / 2.0, h / 2.0, 0, a, b, h2 -> {
                double lit = 0.5 + 0.5 * (h2.nx * -0.58 + h2.ny * 0.72 + h2.nz * -0.40) / 0.99;
                double core = clamp01(1.1 - Math.hypot(h2.px - w / 2.0, (h2.py - h / 2.0) * 0.45) / a * 0.8);
                int c = ramp(clamp01(lit * 0.8 + core * 0.3), 0x2A1380, VIOLET, 0xBFF6FF);
                return (Sprite3D.EMIT << 24) | (c & 0xFFFFFF);
            });
            this.px = s.render(1).getRGB(0, 0, w, h, null, 0, w);
        }
    }

    // ================================================================== animasi

    private static int swirl(double dx, double dy, double t, int x, int y) {
        double r = Math.hypot(dx, dy), d = r / RI;
        double th = Math.atan2(dy, dx);
        double a = 0.5 + 0.5 * Math.cos(3 * th + 5.4 * Math.log(d + 0.10) - t);
        a = Math.pow(a, 2.0);
        double b = 0.5 + 0.5 * Math.cos(5 * th - 7.0 * Math.log(d + 0.14) + t);
        b = Math.pow(b, 6);
        double nu = d * 3.0 * Math.cos(3 * th - t), nv = d * 3.0 * Math.sin(3 * th - t);
        double n = Sprite3D.noise(nu + 20, nv + 20, 901) * 0.65 + Sprite3D.noise(nu * 2.3 + 40, nv * 2.3 + 40, 902) * 0.35;
        double v = 0.10 + 0.74 * a + 0.30 * b * (0.4 + 0.6 * d);
        v *= 0.80 + 0.42 * n;
        v += 0.85 * Math.pow(Math.max(0, 1 - d), 3.0);
        double hz = (d - 0.86) / 0.03;
        v += 0.45 * Math.exp(-hz * hz) * (0.72 + 0.28 * Math.cos(8 * th - 2 * t));
        v *= 1 - 0.55 * smooth(0.84, 1.0, d);
        double star = Sprite3D.rnd(x, y, 933);
        if (star > 0.982) v += (0.35 + 0.65 * Math.max(0, Math.cos(t + star * 80))) * (0.4 + 0.6 * smooth(0.2, 0.7, d));
        int c = ramp(v * 0.85, 0x0B0328, 0x2A0F8C, 0x7A33E6, 0xC65BFF, 0x66E9FF, 0xFFFFFF);
        c = mix(c, CYAN, 0.30 * b * (1 - 0.5 * d));
        return c;
    }

    private static double pulse(double theta, double t, double speed) {
        return 0.5 + 0.5 * Math.cos(theta - t * speed);
    }

    private static int keyed(int kind, double lev, int col, int row, double t) {
        double x = col + 0.5, rowc = row + 0.5;
        switch (kind) {
            case K_DISC: {
                double zd = ZF_DISC;
                double y = BASE - rowc - K * zd;
                return swirl(x - CX, y - CY, t, col, row);
            }
            case K_GLYPH: {
                double y = BASE - rowc - K * ZF_OUT;
                double p = pulse(Math.atan2(y - CY, x - CX), t, 1);
                double v = lev * (0.30 + 0.70 * Math.pow(p, 1.4));
                return ramp(v, 0x3A1480, VIOLET, HOT);
            }
            case K_CHAN: {
                double y = BASE - rowc - K * ZF_IN;
                double th = Math.atan2(y - CY, x - CX);
                double p = pulse(th, t, -1) * 0.7 + 0.3 * pulse(th * 3, t, 3);
                double v = lev * (0.35 + 0.65 * p);
                return ramp(v, 0x0F4F7A, CYAN, HOT);
            }
            case K_FLOOR: {
                double z = (BASE - rowc - TOP_STEP) / K;
                double th = Math.atan2(z - ZC, x - CX);
                double p = pulse(th, t, 1);
                double v = lev * (0.30 + 0.70 * p);
                return ramp(v, 0x2E1070, VIOLET, 0xF0DCFF);
            }
            case K_PILLAR: {
                double y = BASE - rowc - K * (ZC - 5.6);
                double p = 0.5 + 0.5 * Math.cos(y * 0.17 - t);
                return ramp(lev * (0.30 + 0.70 * p), 0x0F4F7A, CYAN, HOT);
            }
            case K_ORB: {
                double p = 0.78 + 0.22 * Math.cos(t);
                return ramp(lev * p * 1.05, 0x0F5F8F, CYAN, HOT);
            }
            default: {
                double p = 0.80 + 0.20 * Math.cos(t + 1.2);
                return ramp(lev * p * 1.05, 0x6A1070, MAGENTA, HOT);
            }
        }
    }

    private static void addPix(int[] px, int x, int y, int rgb, double k) {
        if (x < 0 || y < 0 || x >= W || y >= H || k <= 0) return;
        int o = px[y * W + x], oa = o >>> 24;
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        if (oa == 0) {
            px[y * W + x] = ((int) Math.min(255, k * 255) << 24) | (rgb & 0xFFFFFF);
            return;
        }
        int r2 = Math.min(255, (int) (((o >> 16) & 255) + r * k));
        int g2 = Math.min(255, (int) (((o >> 8) & 255) + g * k));
        int b2 = Math.min(255, (int) ((o & 255) + b * k));
        px[y * W + x] = (oa << 24) | (r2 << 16) | (g2 << 8) | b2;
    }

    private static void glow(int[] px, double cx, double cy, double rx, double ry, int rgb, double strength) {
        for (int y = (int) Math.max(0, cy - ry); y <= Math.min(H - 1, cy + ry); y++) {
            for (int x = (int) Math.max(0, cx - rx); x <= Math.min(W - 1, cx + rx); x++) {
                double d = Math.hypot((x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry);
                if (d >= 1) continue;
                addPix(px, x, y, rgb, strength * (1 - d) * (1 - d));
            }
        }
    }

    private static BufferedImage compose(int[] stat, Crystal[] cr, int f) {
        double t = TWO_PI * f / FRAMES;
        int[] out = new int[W * H];
        for (int i = 0; i < out.length; i++) {
            int c = stat[i];
            if (isKey(c)) c = 0xFF000000 | keyed((c >> 8) & 255, (c & 255) / 255.0, i % W, i / W, t);
            out[i] = c;
        }
        // pendar: portal, tugu, permata, lantai
        double rowc = BASE - (CY + K * ZC);
        glow(out, CX, rowc, 80, 80, 0x7A3DFF, 0.30 + 0.07 * Math.cos(t));
        glow(out, CX, rowc, 46, 46, 0xB488FF, 0.22 + 0.06 * Math.cos(t + 0.7));
        for (int side = -1; side <= 1; side += 2)
            glow(out, CX + side * 62, BASE - (78.5 + K * ZC), 20, 20, CYAN, 0.42 + 0.12 * Math.cos(t));
        glow(out, CX, BASE - (CY + RO + 3 + K * (ZC - 10)), 16, 16, MAGENTA, 0.45 + 0.10 * Math.cos(t + 1.2));
        glow(out, CX, BASE - (TOP_STEP + K * (ZC - 22)), 62, 22, VIOLET, 0.20 + 0.05 * Math.cos(t));

        // kristal melayang (naik-turun berlawanan fase)
        double[][] spots = {{CX - 71, 100, ZC - 6, 0}, {CX + 71, 100, ZC - 6, 2.4}, {CX - 49, 134, ZC, 4.1}, {CX + 49, 134, ZC, 1.1}};
        for (int k = 0; k < spots.length; k++) {
            Crystal c = cr[(k & 1) != 0 ? 1 : 0];
            double bob = 3.0 * Math.sin(t + spots[k][3]);
            int ox = (int) Math.round(spots[k][0] - c.w / 2.0);
            int oy = (int) Math.round(BASE - (spots[k][1] + bob + K * spots[k][2]) - c.h / 2.0);
            double bright = 0.94 + 0.16 * Math.cos(t * 2 + spots[k][3]);
            for (int y = 0; y < c.h; y++)
                for (int x = 0; x < c.w; x++) {
                    int p = c.px[y * c.w + x];
                    if ((p >>> 24) == 0) continue;
                    int xx = ox + x, yy = oy + y;
                    if (xx < 0 || yy < 0 || xx >= W || yy >= H) continue;
                    out[yy * W + xx] = 0xFF000000 | (Sprite3D.mul(p, bright) & 0xFFFFFF);
                }
            glow(out, ox + c.w / 2.0, oy + c.h / 2.0, 15, 15, VIOLET, 0.30 + 0.08 * Math.cos(t * 2 + spots[k][3]));
        }

        // partikel naik dari panggung
        for (int i = 0; i < 26; i++) {
            double u = (f / (double) FRAMES + Sprite3D.rnd(i, 1, 5)) % 1.0;
            double x = CX + (Sprite3D.rnd(i, 2, 5) - 0.5) * 118 + Math.sin(u * TWO_PI * 2 + i) * 3;
            double yw = TOP_STEP + 2 + u * (44 + 66 * Sprite3D.rnd(i, 3, 5));
            double z = ZC - 34 + Sprite3D.rnd(i, 4, 5) * 66;
            int px = (int) Math.round(x), py = (int) Math.round(BASE - (yw + K * z));
            double a = Math.sin(Math.PI * u);
            int rgb = i % 3 == 0 ? CYAN : i % 3 == 1 ? 0xC9A6FF : HOT;
            addPix(out, px, py, rgb, 0.9 * a);
            addPix(out, px + 1, py, rgb, 0.28 * a);
            addPix(out, px - 1, py, rgb, 0.28 * a);
            addPix(out, px, py + 1, rgb, 0.28 * a);
            addPix(out, px, py - 1, rgb, 0.28 * a);
        }

        BufferedImage img = new BufferedImage(W * Z, H * Z, BufferedImage.TYPE_INT_ARGB);
        int[] big = new int[W * Z * H * Z];
        for (int y = 0; y < H * Z; y++) {
            int sy = y / Z;
            for (int x = 0; x < W * Z; x++) big[y * W * Z + x] = out[sy * W + x / Z];
        }
        img.setRGB(0, 0, W * Z, H * Z, big, 0, W * Z);
        return img;
    }

    /** Semua frame animasi portal (dirender sekali saat CastleArt dibuat). */
    static BufferedImage[] frames() {
        int[] stat = scene().render(1).getRGB(0, 0, W, H, null, 0, W);
        Crystal[] cr = {new Crystal(5.4, 13.5), new Crystal(4.0, 9.5)};
        BufferedImage[] out = new BufferedImage[FRAMES];
        for (int f = 0; f < FRAMES; f++) out[f] = compose(stat, cr, f);
        return out;
    }
}
