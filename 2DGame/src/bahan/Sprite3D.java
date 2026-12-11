package bahan;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Mini renderer 3D (ray-caster CPU, tanpa dependensi) untuk membuat sprite 2D yang benar-benar berbentuk 3D.
 * Benda disusun dari kotak / limas / silinder / kerucut / bola, disinari matahari (bayangan jatuh + ambient occlusion),
 * lalu dipotret dengan kamera oblique (kedalaman naik {@link #K} piksel layar tiap 1 satuan ke belakang) jadi gambar
 * ARGB biasa dengan garis tepi. Hasilnya dipakai {@link CastleArt}; ukuran gambar sengaja sama dengan versi datar lamanya.
 *
 * Koordinat dunia: x ke kanan, y ke atas (tinggi), z ke belakang (utara). Satu satuan = satu piksel seni.
 */
final class Sprite3D {

    /** tiap 1 satuan z ke belakang, titik naik K piksel di layar */
    static final double K = 0.55;

    private static final double LX, LY, LZ;
    static {
        double x = -0.58, y = 0.72, z = -0.40, n = Math.sqrt(x * x + y * y + z * z);
        LX = x / n; LY = y / n; LZ = z / n;
    }

    /** nilai kembalian {@link Tex}: lubang, sinar menembus */
    static final int CUT = 0x01000000;
    /** alpha khusus: warna menyala, tidak kena pencahayaan */
    static final int EMIT = 0xFE;

    private static final double EPS = 1e-3;

    // ================================================================== tekstur & bahan

    interface Tex { int at(Hit h); }

    static final class Hit {
        double t, nx, ny, nz, px, py, pz, u, v;
        int face;
        boolean inside;
        Shape s;
    }

    // ================================================================== bentuk

    abstract static class Shape {
        double x0, x1, y0, y1, z0, z1;
        Tex tex = h -> 0xFF808080;
        int id;
        boolean ground, metal, noOutline;
        double shine = 0;

        abstract boolean hit(double ox, double oy, double oz, double dx, double dy, double dz,
                             double tMin, double tMax, boolean inside, Hit h);

        abstract void uv(Hit h);

        Shape tex(Tex t) { tex = t; return this; }
        Shape color(int rgb) { final int c = 0xFF000000 | rgb; tex = h -> c; return this; }
        Shape metal(double s) { metal = true; shine = s; return this; }
        Shape noOutline() { noOutline = true; return this; }
        Shape groundShadow() { ground = true; return this; }
    }

    /** Bangun cembung dari bidang-bidang (kotak, limas, atap pelana, prisma segi-n). */
    static final class Convex extends Shape {
        private double[] nx = new double[12], ny = new double[12], nz = new double[12], d = new double[12];
        private int[] tag = new int[12];
        private int n;

        /** n . p <= d, sisi luar = arah n. tg = penanda sisi untuk tekstur */
        Convex plane(double a, double b, double c, double dd, int tg) {
            double l = Math.sqrt(a * a + b * b + c * c);
            if (n == nx.length) {
                int m = n * 2;
                nx = java.util.Arrays.copyOf(nx, m); ny = java.util.Arrays.copyOf(ny, m);
                nz = java.util.Arrays.copyOf(nz, m); d = java.util.Arrays.copyOf(d, m); tag = java.util.Arrays.copyOf(tag, m);
            }
            nx[n] = a / l; ny[n] = b / l; nz[n] = c / l; d[n] = dd / l; tag[n] = tg; n++;
            return this;
        }

        @Override boolean hit(double ox, double oy, double oz, double dx, double dy, double dz,
                              double tMin, double tMax, boolean inside, Hit h) {
            double t0 = tMin, t1 = tMax;
            int in = -1, out = -1;
            for (int i = 0; i < n; i++) {
                double den = nx[i] * dx + ny[i] * dy + nz[i] * dz;
                double num = d[i] - (nx[i] * ox + ny[i] * oy + nz[i] * oz);
                if (den > 1e-12) { double t = num / den; if (t < t1) { t1 = t; out = i; } }
                else if (den < -1e-12) { double t = num / den; if (t > t0) { t0 = t; in = i; } }
                else if (num < 0) return false;
                if (t0 > t1) return false;
            }
            if (inside) {
                if (out < 0) return false;
                h.t = t1; h.nx = -nx[out]; h.ny = -ny[out]; h.nz = -nz[out]; h.face = tag[out]; h.inside = true;
                return true;
            }
            if (in < 0) return false;
            h.t = t0; h.nx = nx[in]; h.ny = ny[in]; h.nz = nz[in]; h.face = tag[in]; h.inside = false;
            return true;
        }

        @Override void uv(Hit h) {
            if (Math.abs(h.ny) > 0.8) { h.u = h.px; h.v = h.pz; }
            else if (Math.abs(h.nz) >= Math.abs(h.nx)) { h.u = h.px; h.v = h.py; }
            else { h.u = h.pz; h.v = h.py; }
        }
    }

    /** Silinder / kerucut / kerucut terpotong tegak (r0 di y0, r1 di y1). */
    static final class Frustum extends Shape {
        final double cx, cz, r0, r1, ya, yb;

        Frustum(double cx, double cz, double r0, double r1, double ya, double yb) {
            this.cx = cx; this.cz = cz; this.r0 = r0; this.r1 = r1; this.ya = ya; this.yb = yb;
            double r = Math.max(r0, r1);
            x0 = cx - r; x1 = cx + r; z0 = cz - r; z1 = cz + r; y0 = ya; y1 = yb;
        }

        @Override boolean hit(double ox, double oy, double oz, double dx, double dy, double dz,
                              double tMin, double tMax, boolean inside, Hit h) {
            if (inside) return false;
            double best = tMax; int bf = -1;
            double m = (r1 - r0) / (yb - ya);
            double rx = ox - cx, rz = oz - cz;
            double e = r0 + m * (oy - ya), f = m * dy;
            double a = dx * dx + dz * dz - f * f, b = rx * dx + rz * dz - e * f, c = rx * rx + rz * rz - e * e;
            if (Math.abs(a) > 1e-12) {
                double disc = b * b - a * c;
                if (disc >= 0) {
                    double sq = Math.sqrt(disc), ta = (-b - sq) / a, tb = (-b + sq) / a;
                    if (ta > tb) { double s = ta; ta = tb; tb = s; }
                    for (int k = 0; k < 2; k++) {
                        double t = k == 0 ? ta : tb;
                        if (t > tMin && t < best) {
                            double y = oy + t * dy, rr = e + f * t;
                            if (y >= ya && y <= yb && rr >= 0) {
                                double px = ox + t * dx - cx, pz = oz + t * dz - cz, ny = -rr * m;
                                if (px * dx + ny * dy + pz * dz < 0) { best = t; bf = 0; break; }
                            }
                        }
                    }
                }
            }
            if (Math.abs(dy) > 1e-12) {
                double t = (yb - oy) / dy;
                if (t > tMin && t < best && dy < 0) {
                    double px = ox + t * dx - cx, pz = oz + t * dz - cz;
                    if (px * px + pz * pz <= r1 * r1) { best = t; bf = 1; }
                }
                t = (ya - oy) / dy;
                if (t > tMin && t < best && dy > 0) {
                    double px = ox + t * dx - cx, pz = oz + t * dz - cz;
                    if (px * px + pz * pz <= r0 * r0) { best = t; bf = 2; }
                }
            }
            if (bf < 0) return false;
            h.t = best; h.face = bf; h.inside = false;
            if (bf == 0) {
                double y = oy + best * dy, rr = r0 + m * (y - ya);
                double px = ox + best * dx - cx, pz = oz + best * dz - cz;
                double ny = -rr * m, l = Math.sqrt(px * px + ny * ny + pz * pz);
                if (l < 1e-9) l = 1;
                h.nx = px / l; h.ny = ny / l; h.nz = pz / l;
            } else { h.nx = 0; h.ny = bf == 1 ? 1 : -1; h.nz = 0; }
            return true;
        }

        @Override void uv(Hit h) {
            if (h.face == 0) {
                double rr = r0 + (r1 - r0) * (h.py - ya) / (yb - ya);
                h.u = Math.atan2(h.px - cx, -(h.pz - cz)) * Math.max(rr, 1);
                h.v = h.py;
            } else { h.u = h.px; h.v = h.pz; }
        }
    }

    static final class Ball extends Shape {
        final double cx, cy, cz, r;

        Ball(double cx, double cy, double cz, double r) {
            this.cx = cx; this.cy = cy; this.cz = cz; this.r = r;
            x0 = cx - r; x1 = cx + r; y0 = cy - r; y1 = cy + r; z0 = cz - r; z1 = cz + r;
        }

        @Override boolean hit(double ox, double oy, double oz, double dx, double dy, double dz,
                              double tMin, double tMax, boolean inside, Hit h) {
            if (inside) return false;
            double rx = ox - cx, ry = oy - cy, rz = oz - cz;
            double a = dx * dx + dy * dy + dz * dz, b = rx * dx + ry * dy + rz * dz, c = rx * rx + ry * ry + rz * rz - r * r;
            double disc = b * b - a * c;
            if (disc < 0) return false;
            double t = (-b - Math.sqrt(disc)) / a;
            if (t <= tMin || t >= tMax) return false;
            h.t = t; h.face = 0; h.inside = false;
            h.nx = (rx + t * dx) / r; h.ny = (ry + t * dy) / r; h.nz = (rz + t * dz) / r;
            return true;
        }

        @Override void uv(Hit h) { h.u = Math.atan2(h.px - cx, -(h.pz - cz)) * r; h.v = h.py; }
    }

    // ================================================================== adegan

    final int w, h;
    final double base;
    final List<Shape> list = new ArrayList<>();
    private Shape[] arr;
    private final List<int[]> glows = new ArrayList<>();
    double aoRange = 12, aoStrength = 0.62, groundAo = 0.55, zStart = -80;
    double ambient = 1.0, sun = 1.0;
    /** true = kamera tegak lurus dari atas (jembatan, lantai): baris gambar = z, y = tinggi */
    boolean topDown;
    /** true = bayangan matahari juga jatuh di bidang tanah (selain bayangan kontak) */
    boolean groundSun;

    /** w x h = ukuran gambar (piksel seni), base = baris gambar tempat bidang tanah di z = 0 */
    Sprite3D(int w, int h, double base) { this.w = w; this.h = h; this.base = base; }

    private <T extends Shape> T add(T s) { s.id = list.size() + 1; list.add(s); return s; }

    Convex box(double x0, double y0, double z0, double x1, double y1, double z1) {
        Convex c = new Convex();
        c.plane(0, 0, -1, -z0, 0).plane(0, 0, 1, z1, 1).plane(-1, 0, 0, -x0, 2).plane(1, 0, 0, x1, 3)
         .plane(0, 1, 0, y1, 4).plane(0, -1, 0, -y0, 5);
        c.x0 = x0; c.x1 = x1; c.y0 = y0; c.y1 = y1; c.z0 = z0; c.z1 = z1;
        return add(c);
    }

    /** Limas terpotong (atap tenda): alas (x0..x1, z0..z1) di yb, puncak menyusut ix / iz tiap sisi sampai yt. */
    Convex hip(double x0, double x1, double z0, double z1, double yb, double yt, double ix, double iz) {
        double hh = yt - yb;
        Convex c = new Convex();
        c.plane(0, iz, -hh, iz * yb - hh * z0, 10).plane(0, iz, hh, iz * yb + hh * z1, 11)
         .plane(-hh, ix, 0, ix * yb - hh * x0, 12).plane(hh, ix, 0, ix * yb + hh * x1, 13)
         .plane(0, 1, 0, yt, 4).plane(0, -1, 0, -yb, 5);
        c.x0 = x0; c.x1 = x1; c.y0 = yb; c.y1 = yt; c.z0 = z0; c.z1 = z1;
        return add(c);
    }

    /** Atap pelana: bubungan sepanjang x (alongX) atau sepanjang z. */
    Convex gable(double x0, double x1, double z0, double z1, double yb, double yr, boolean alongX) {
        double hh = yr - yb;
        Convex c = new Convex();
        if (alongX) {
            double hz = (z1 - z0) / 2, zm = (z0 + z1) / 2;
            c.plane(0, hz, -hh, hz * yb - hh * z0, 10).plane(0, hz, hh, hz * yb + hh * z1, 11)
             .plane(-1, 0, 0, -x0, 2).plane(1, 0, 0, x1, 3);
        } else {
            double hx = (x1 - x0) / 2;
            c.plane(-hh, hx, 0, hx * yb - hh * x0, 12).plane(hh, hx, 0, hx * yb + hh * x1, 13)
             .plane(0, 0, -1, -z0, 0).plane(0, 0, 1, z1, 1);
        }
        c.plane(0, -1, 0, -yb, 5);
        c.x0 = x0; c.x1 = x1; c.y0 = yb; c.y1 = yr; c.z0 = z0; c.z1 = z1;
        return add(c);
    }

    /** Kotak berputar rot radian di bidang tanah (lebar hw ke samping, kedalaman hd), pusat (cx, cz). */
    Convex obox(double cx, double cz, double hw, double hd, double rot, double ya, double yb) {
        double ex = Math.cos(rot), ez = Math.sin(rot), fx = -ez, fz = ex;
        Convex c = new Convex();
        double pc = ex * cx + ez * cz, qc = fx * cx + fz * cz;
        c.plane(ex, 0, ez, pc + hw, 20).plane(-ex, 0, -ez, -pc + hw, 21).plane(fx, 0, fz, qc + hd, 22).plane(-fx, 0, -fz, -qc + hd, 23);
        c.plane(0, 1, 0, yb, 4).plane(0, -1, 0, -ya, 5);
        double ax = Math.abs(ex) * hw + Math.abs(fx) * hd, az = Math.abs(ez) * hw + Math.abs(fz) * hd;
        c.x0 = cx - ax; c.x1 = cx + ax; c.z0 = cz - az; c.z1 = cz + az; c.y0 = ya; c.y1 = yb;
        return add(c);
    }

    /** Prisma segi-n beraturan (menara segi delapan, tiang). rot = putaran awal (radian). */
    Convex prism(double cx, double cz, double r, int n, double rot, double ya, double yb) {
        Convex c = new Convex();
        for (int i = 0; i < n; i++) {
            double a = rot + (i + 0.5) * 2 * Math.PI / n, ax = Math.sin(a), az = -Math.cos(a);
            c.plane(ax, 0, az, ax * cx + az * cz + r * Math.cos(Math.PI / n), 20 + i);
        }
        c.plane(0, 1, 0, yb, 4).plane(0, -1, 0, -ya, 5);
        c.x0 = cx - r; c.x1 = cx + r; c.z0 = cz - r; c.z1 = cz + r; c.y0 = ya; c.y1 = yb;
        return add(c);
    }

    Frustum cyl(double cx, double cz, double r, double ya, double yb) { return add(new Frustum(cx, cz, r, r, ya, yb)); }
    Frustum cone(double cx, double cz, double r, double ya, double yTip) { return add(new Frustum(cx, cz, r, 0.001, ya, yTip)); }
    Frustum frustum(double cx, double cz, double r0, double r1, double ya, double yb) { return add(new Frustum(cx, cz, r0, r1, ya, yb)); }
    Ball ball(double cx, double cy, double cz, double r) { return add(new Ball(cx, cy, cz, r)); }

    /** Bidang tanah (hanya memunculkan bayangan kontak / ambient occlusion di sekitar benda). */
    Convex floor(double x0, double x1, double z0, double z1) {
        Convex c = box(x0, -2, z0, x1, 0, z1);
        c.ground = true;
        return c;
    }

    /** Pendar cahaya lembut di titik dunia. */
    void glow(double x, double y, double z, int radius, int argb) {
        glows.add(new int[] {(int) Math.round(x), (int) Math.round(base - (y + K * z)), radius, argb});
    }

    // ================================================================== pelacakan sinar

    private boolean cast(double ox, double oy, double oz, double dx, double dy, double dz, double tMax,
                         Hit best, Shape inside, boolean any, Shape ignoreGround) {
        boolean found = false;
        Hit tmp = new Hit();
        double limit = tMax;
        Shape[] s = arr;
        for (int i = 0; i < s.length; i++) {
            Shape sh = s[i];
            if (any && sh.ground) continue;
            // uji kotak pembatas (slab)
            double t0 = EPS, t1 = limit;
            if (dx == 0) { if (ox < sh.x0 || ox > sh.x1) continue; }
            else { double iv = 1 / dx, ta = (sh.x0 - ox) * iv, tb = (sh.x1 - ox) * iv; if (ta > tb) { double q = ta; ta = tb; tb = q; } if (ta > t0) t0 = ta; if (tb < t1) t1 = tb; if (t0 > t1) continue; }
            if (dy == 0) { if (oy < sh.y0 || oy > sh.y1) continue; }
            else { double iv = 1 / dy, ta = (sh.y0 - oy) * iv, tb = (sh.y1 - oy) * iv; if (ta > tb) { double q = ta; ta = tb; tb = q; } if (ta > t0) t0 = ta; if (tb < t1) t1 = tb; if (t0 > t1) continue; }
            if (dz == 0) { if (oz < sh.z0 || oz > sh.z1) continue; }
            else { double iv = 1 / dz, ta = (sh.z0 - oz) * iv, tb = (sh.z1 - oz) * iv; if (ta > tb) { double q = ta; ta = tb; tb = q; } if (ta > t0) t0 = ta; if (tb < t1) t1 = tb; if (t0 > t1) continue; }
            boolean ins = sh == inside;
            if (sh.hit(ox, oy, oz, dx, dy, dz, EPS, limit, ins, tmp)) {
                if (any) return true;
                if (tmp.t < limit) {
                    limit = tmp.t; found = true;
                    best.t = tmp.t; best.nx = tmp.nx; best.ny = tmp.ny; best.nz = tmp.nz;
                    best.face = tmp.face; best.inside = tmp.inside; best.s = sh;
                }
            }
        }
        return found;
    }

    /** satu sinar utama; hasil: argb (alpha 0 = kosong), isi juga id / kedalaman lewat out[] */
    private int pixel(int px, int py, Hit h, double[] out) {
        double a = px + 0.5, b = base - (py + 0.5);
        double ox = a, oy = b - K * zStart, oz = zStart, dx = 0, dy = -K, dz = 1;
        if (topDown) { ox = a; oy = 400; oz = b; dx = 0; dy = -1; dz = 0; }
        Shape inside = null;
        int color = 0;
        boolean got = false;
        for (int iter = 0; iter < 8; iter++) {
            if (!cast(ox, oy, oz, dx, dy, dz, 1e9, h, inside, false, null)) return 0;
            h.px = ox + h.t * dx; h.py = oy + h.t * dy; h.pz = oz + h.t * dz;
            h.s.uv(h);
            color = h.s.tex.at(h);
            if (color == CUT) {
                ox = h.px + dx * EPS * 4; oy = h.py + dy * EPS * 4; oz = h.pz + dz * EPS * 4;
                inside = h.inside ? null : h.s;
                continue;
            }
            got = true;
            break;
        }
        if (!got) return 0;
        out[0] = h.s.id; out[1] = h.t;
        return shade(h, color);
    }

    private static final double[][] AO_DIR = {
        {0, 1, 0}, {0.78, 0.62, 0}, {-0.78, 0.62, 0}, {0, 0.62, 0.78}, {0, 0.62, -0.78},
        {0.55, 0.62, 0.55}, {-0.55, 0.62, 0.55}, {0.55, 0.62, -0.55}, {-0.55, 0.62, -0.55}
    };

    private double occlusion(Hit h, double range) {
        double nx = h.nx, ny = h.ny, nz = h.nz;
        double tx, ty, tz;
        if (Math.abs(ny) < 0.9) { tx = -nz; ty = 0; tz = nx; } else { tx = 1; ty = 0; tz = 0; }
        double l = Math.sqrt(tx * tx + ty * ty + tz * tz); tx /= l; ty /= l; tz /= l;
        double bx = ny * tz - nz * ty, by = nz * tx - nx * tz, bz = nx * ty - ny * tx;
        double ox = h.px + nx * 0.05, oy = h.py + ny * 0.05, oz = h.pz + nz * 0.05;
        Hit tmp = new Hit();
        double occ = 0;
        int n = AO_DIR.length;
        for (double[] d : AO_DIR) {
            // arah lokal (x = tangen, y = normal, z = bitangen)
            double dx = tx * d[0] + nx * d[1] + bx * d[2], dy = ty * d[0] + ny * d[1] + by * d[2], dz = tz * d[0] + nz * d[1] + bz * d[2];
            if (cast(ox, oy, oz, dx, dy, dz, range, tmp, null, false, null)) occ += 1 - Math.min(1, tmp.t / range);
        }
        return occ / n;
    }

    private int shade(Hit h, int c) {
        int alpha = c >>> 24;
        if (alpha == EMIT) return 0xFF000000 | (c & 0xFFFFFF);
        double nx = h.nx, ny = h.ny, nz = h.nz;
        if (h.s.ground) {
            double occ = occlusion(h, aoRange * 1.5);
            int a = (int) Math.min(200, 255 * groundAo * Math.min(1, occ * 2.2));
            if (groundSun && cast(h.px, h.py + 0.05, h.pz, LX, LY, LZ, 1e9, new Hit(), null, true, null)) a = Math.max(a, 105);
            return a < 6 ? 0 : (a << 24) | (c & 0xFFFFFF);
        }
        double nl = Math.max(0, nx * LX + ny * LY + nz * LZ);
        double sh = 1;
        if (nl > 0 && !h.inside) {
            double ox = h.px + nx * 0.05, oy = h.py + ny * 0.05, oz = h.pz + nz * 0.05;
            if (cast(ox, oy, oz, LX, LY, LZ, 1e9, new Hit(), null, true, null)) sh = 0;
        }
        double occ = occlusion(h, aoRange);
        double ao = 1 - aoStrength * Math.min(1, occ * 1.7);
        if (h.inside) { ao *= 0.45; nl = 0; }
        double hemi = 0.5 + 0.5 * ny;
        double ar = (0.31 + 0.10 * hemi) * ambient, ag = (0.34 + 0.11 * hemi) * ambient, ab = (0.45 + 0.08 * hemi) * ambient;
        double sr = 0.98 * sun, sg = 0.90 * sun, sb = 0.74 * sun;
        double dif = nl * sh;
        double r = ((c >> 16) & 255) / 255.0, g = ((c >> 8) & 255) / 255.0, b = (c & 255) / 255.0;
        double lr = ar * ao + sr * dif, lg = ag * ao + sg * dif, lb = ab * ao + sb * dif;
        double or = r * lr, og = g * lg, ob = b * lb;
        if (h.s.metal) {   // kilap logam: vektor setengah antara arah matahari dan arah ke kamera
            double vx = 0, vy = 0.5, vz = -1, vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double hx = LX + vx / vl, hy = LY + vy / vl, hz = LZ + vz / vl, hl = Math.sqrt(hx * hx + hy * hy + hz * hz);
            double sp = Math.pow(Math.max(0, (nx * hx + ny * hy + nz * hz) / hl), 24) * h.s.shine * sh;
            or += sp; og += sp; ob += sp * 0.9;
        }
        return 0xFF000000 | clamp(or) << 16 | clamp(og) << 8 | clamp(ob);
    }

    private static int clamp(double v) { int i = (int) (v * 255 + 0.5); return i < 0 ? 0 : (i > 255 ? 255 : i); }

    // ================================================================== hasil

    /** Render ke gambar w x h (ARGB) lalu diperbesar zoom kali tanpa penghalusan. */
    BufferedImage render(int zoom) {
        arr = list.toArray(new Shape[0]);
        final int[] px = new int[w * h];
        final int[] ids = new int[w * h];
        final float[] dep = new float[w * h];
        IntStream.range(0, h).parallel().forEach(y -> {
            Hit hit = new Hit();
            double[] out = new double[2];
            for (int x = 0; x < w; x++) {
                int c = pixel(x, y, hit, out);
                px[y * w + x] = c;
                if ((c >>> 24) != 0 && !hit.s.ground) { ids[y * w + x] = (int) out[0]; dep[y * w + x] = (float) out[1]; }
            }
        });
        outline(px, ids, dep);
        for (int[] g : glows) drawGlow(px, g[0], g[1], g[2], g[3]);
        BufferedImage img = new BufferedImage(w * zoom, h * zoom, BufferedImage.TYPE_INT_ARGB);
        int[] big = new int[w * zoom * h * zoom];
        for (int y = 0; y < h * zoom; y++) {
            int sy = y / zoom;
            for (int x = 0; x < w * zoom; x++) big[y * w * zoom + x] = px[sy * w + x / zoom];
        }
        img.setRGB(0, 0, w * zoom, h * zoom, big, 0, w * zoom);
        return img;
    }

    private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Garis tepi gelap di siluet dan di batas antar-benda (sisi yang lebih jauh). */
    private void outline(int[] px, int[] ids, float[] dep) {
        int[] res = px.clone();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, id = ids[i];
                if (id == 0) continue;
                Shape s = list.get(id - 1);
                if (s.noOutline) continue;
                boolean sil = false, inner = false;
                for (int[] d : N4) {
                    int xx = x + d[0], yy = y + d[1];
                    if (xx < 0 || yy < 0 || xx >= w || yy >= h || ids[yy * w + xx] == 0) { sil = true; continue; }
                    int j = yy * w + xx;
                    if (ids[j] != id && dep[j] < dep[i] - 3.0f && !list.get(ids[j] - 1).noOutline) inner = true;
                }
                if (sil) res[i] = lerpArgb(px[i], 0xFF1E1B18, 0.82);
                else if (inner) res[i] = lerpArgb(px[i], 0xFF1E1B18, 0.52);
            }
        }
        System.arraycopy(res, 0, px, 0, px.length);
    }

    static int lerpArgb(int a, int b, double t) {
        int aa = a >>> 24, ba = b >>> 24;
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (aa << 24) | (r << 16) | (g << 8) | bl;
    }

    private void drawGlow(int[] px, int cx, int cy, int r, int argb) {
        int ga = argb >>> 24;
        for (int y = Math.max(0, cy - r); y <= Math.min(h - 1, cy + r); y++) {
            for (int x = Math.max(0, cx - r); x <= Math.min(w - 1, cx + r); x++) {
                double d = Math.hypot(x - cx, y - cy) / r;
                if (d >= 1) continue;
                double k = (1 - d) * (1 - d) * ga / 255.0;
                int o = px[y * w + x], oa = o >>> 24;
                int gr = (argb >> 16) & 255, gg = (argb >> 8) & 255, gb = argb & 255;
                if (oa == 0) { px[y * w + x] = ((int) (k * 255) << 24) | (argb & 0xFFFFFF); continue; }
                int r2 = Math.min(255, (int) (((o >> 16) & 255) + gr * k * 0.9));
                int g2 = Math.min(255, (int) (((o >> 8) & 255) + gg * k * 0.9));
                int b2 = Math.min(255, (int) ((o & 255) + gb * k * 0.9));
                px[y * w + x] = (oa << 24) | (r2 << 16) | (g2 << 8) | b2;
            }
        }
    }

    // ================================================================== pustaka tekstur

    static int hash(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1103515245;
        return h ^ (h >>> 16);
    }

    static double rnd(int a, int b, int c) { return (hash(a, b, c) & 0xFFFF) / 65535.0; }

    static double noise(double x, double y, int seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        double fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
        double a = rnd(xi, yi, seed), b = rnd(xi + 1, yi, seed), c = rnd(xi, yi + 1, seed), d = rnd(xi + 1, yi + 1, seed);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    static int rgb(int c) { return 0xFF000000 | c; }

    static int mul(int c, double f) {
        int a = c >>> 24 == 0 ? 0xFF : c >>> 24;
        return (a << 24) | clamp(((c >> 16) & 255) / 255.0 * f) << 16 | clamp(((c >> 8) & 255) / 255.0 * f) << 8 | clamp((c & 255) / 255.0 * f);
    }

    static int mix(int a, int b, double t) { return lerpArgb(a | 0xFF000000, b | 0xFF000000, t) | 0xFF000000; }

    /** Bata batu bertumpuk dengan nat, bevel, variasi warna & noda. u, v dalam piksel (v ke atas). */
    static int brick(double u, double v, int base, int seed, int bw, int bh) {
        int row = (int) Math.floor(v / bh);
        double uu = u + ((row & 1) == 0 ? 0 : bw * 0.5);
        int col = (int) Math.floor(uu / bw);
        double fu = uu - col * (double) bw, fv = v - row * (double) bh;
        double var = (rnd(col, row, seed) - 0.5) * 0.20;
        double big = 0.93 + 0.14 * noise(u * 0.045, v * 0.045, seed + 3);
        double f = (1 + var) * big;
        if (fv < 1.0 || fu < 1.0) return mul(base, 0.55 * big);
        if (fv > bh - 1.3) f *= 1.15; else if (fv < 2.2) f *= 0.86;
        if (fu < 2.0) f *= 1.06; else if (fu > bw - 1.6) f *= 0.90;
        if (rnd(col, row, seed + 9) > 0.93) f *= 0.82;
        return mul(base, f);
    }

    /** Papan kayu vertikal. */
    static int planks(double u, double v, int base, int seed, int pw) {
        int col = (int) Math.floor(u / pw);
        double fu = u - col * (double) pw;
        double var = (rnd(col, 0, seed) - 0.5) * 0.22;
        if (fu < 1.0) return mul(base, 0.50);
        double f = 1 + var + 0.05 * Math.sin(v * 0.7 + col * 3.1);
        if (fu < 2.0) f *= 1.12; else if (fu > pw - 1.5) f *= 0.88;
        return mul(base, f);
    }

    /** Genteng sisik. */
    static int shingles(double u, double v, int base, int seed, int sw, int sh) {
        int row = (int) Math.floor(v / sh);
        double uu = u + ((row & 1) == 0 ? 0 : sw * 0.5);
        int col = (int) Math.floor(uu / sw);
        double fu = uu - col * (double) sw, fv = v - row * (double) sh;
        double var = (rnd(col, row, seed) - 0.5) * 0.16;
        double edge = Math.abs(fu - sw * 0.5) / (sw * 0.5);
        double f = 1 + var;
        if (fv < 1.2 + edge * 1.3) f *= 0.62;
        else if (fv > sh - 1.5) f *= 1.14;
        return mul(base, f);
    }

    /** Lempeng paving persegi panjang. */
    static int slabs(double u, double v, int base, int seed, int sw, int sh) {
        return brick(u, v, base, seed, sw, sh);
    }
}
