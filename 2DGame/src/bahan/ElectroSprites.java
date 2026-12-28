package bahan;

import java.awt.image.BufferedImage;

/**
 * Sprite Electro Island, dirender lewat kode gaya material PBR. Tiap pixel punya normal (bentuk) + bahan; noise
 * prosedural menggores normal map-nya, lalu disinari dari arah yang sama dengan tanah (kiri atas).
 * Resolusinya sekitar 1/3 ukuran tampil, jadi kerapatan pixelnya sama dengan tanah.
 */
public final class ElectroSprites {

    public final BufferedImage[] crystal = new BufferedImage[3], rock = new BufferedImage[3],
            spark = new BufferedImage[3];
    public final BufferedImage glow;

    private static final float LX = -0.48f, LY = -0.62f, LZ = 0.62f;

    /** Bahan: 7 tingkat warna (gelap ke terang) + sifat permukaannya. */
    private static final class Mat {
        final int[] ramp;
        final float rough, grain, specPow, specGain, glow;
        Mat(float rough, float grain, float specPow, float specGain, float glow, int... ramp) {
            this.rough = rough; this.grain = grain; this.specPow = specPow; this.specGain = specGain; this.glow = glow;
            this.ramp = ramp;
        }
    }

    private static final Mat[] GEM = {
        new Mat(0.36f, 0.13f, 24, 3.2f, 3.2f, 0x0A2440, 0x0F4068, 0x166594, 0x2291BC, 0x45C3DF, 0x8BE8F5, 0xEFFFFF),
        new Mat(0.36f, 0.13f, 24, 3.2f, 3.2f, 0x33220A, 0x5E3D08, 0x8F640A, 0xC29012, 0xECC22E, 0xFFE57A, 0xFFFDE8),
        new Mat(0.36f, 0.13f, 24, 3.2f, 3.2f, 0x1E1240, 0x33206A, 0x4C3496, 0x6C4FC0, 0x957AE2, 0xC6B2FA, 0xF8F3FF),
    };
    private static final Mat BASALT = new Mat(1.5f, 0.24f, 30, 0.8f, 0,
            0x12131E, 0x1C1F30, 0x262A3E, 0x323850, 0x414964, 0x56607F, 0x7480A0);
    /** Kanvas geometri: tiap pixel menyimpan bahan, normal, dan pancaran; warnanya baru dihitung di akhir. */
    private static final class Canvas {
        final int w, h;
        final Mat[] mat;
        final float[] nx, ny, nz, emit;

        Canvas(int w, int h) {
            this.w = w; this.h = h;
            mat = new Mat[w * h];
            nx = new float[w * h]; ny = new float[w * h]; nz = new float[w * h]; emit = new float[w * h];
        }

        void put(int x, int y, Mat m, float ax, float ay, float az, float e) {
            if (x < 0 || y < 0 || x >= w || y >= h) return;
            int i = y * w + x;
            mat[i] = m; nx[i] = ax; ny[i] = ay; nz[i] = az; emit[i] = e;
        }

        /** Bidang datar (poligon) dengan satu arah hadap; pancaran meredup dari bawah ke atas. */
        void facet(Mat m, float ax, float ay, float az, float eTop, float eBottom, float... xy) {
            float minY = h, maxY = 0;
            for (int i = 1; i < xy.length; i += 2) { minY = Math.min(minY, xy[i]); maxY = Math.max(maxY, xy[i]); }
            for (int y = (int) minY; y <= (int) maxY; y++) {
                for (int x = 0; x < w; x++) {
                    float px = x + 0.5f, py = y + 0.5f;
                    boolean in = false;
                    for (int i = 0, j = xy.length - 2; i < xy.length; j = i, i += 2) {
                        if ((xy[i + 1] > py) != (xy[j + 1] > py)
                                && px < (xy[j] - xy[i]) * (py - xy[i + 1]) / (xy[j + 1] - xy[i + 1]) + xy[i]) in = !in;
                    }
                    if (!in) continue;
                    float t = (py - minY) / Math.max(1f, maxY - minY);
                    put(x, y, m, ax, ay, az, eTop + (eBottom - eTop) * t);
                }
            }
        }

        /** Batang bulat dari (x0,y0) ke (x1,y1) dengan jari-jari r0 ke r1. */
        void rod(Mat m, float x0, float y0, float x1, float y1, float r0, float r1) {
            float dx = x1 - x0, dy = y1 - y0, len2 = Math.max(0.001f, dx * dx + dy * dy);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float t = Math.max(0f, Math.min(1f, ((x + 0.5f - x0) * dx + (y + 0.5f - y0) * dy) / len2));
                    float r = r0 + (r1 - r0) * t;
                    float ox = x + 0.5f - x0 - dx * t, oy = y + 0.5f - y0 - dy * t;
                    float d2 = ox * ox + oy * oy;
                    if (d2 > r * r) continue;
                    put(x, y, m, ox / r, oy / r, (float) Math.sqrt(1 - d2 / (r * r)), 0);
                }
            }
        }

        /** Gumpalan elipsoid (bola pepat). */
        void blob(Mat m, float cx, float cy, float rx, float ry) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float u = (x + 0.5f - cx) / rx, v = (y + 0.5f - cy) / ry, d2 = u * u + v * v;
                    if (d2 <= 1f) put(x, y, m, u, v, (float) Math.sqrt(1 - d2), 0);
                }
            }
        }

        /** Urat menyala: cuma menempel di bagian yang sudah ada bendanya. */
        void vein(Mat m, float x0, float y0, float x1, float y1) {
            int n = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) + 1;
            for (int k = 0; k <= n; k++) {
                int x = Math.round(x0 + (x1 - x0) * k / n), y = Math.round(y0 + (y1 - y0) * k / n);
                if (x >= 0 && y >= 0 && x < w && y < h && mat[y * w + x] != null) put(x, y, m, 0, 0, 1, 0.75f);
            }
        }

        BufferedImage shade(int seed) {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            float hl = (float) Math.sqrt(LX * LX + LY * LY + (LZ + 1) * (LZ + 1));
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    Mat m = mat[i];
                    if (m == null) continue;
                    // normal map prosedural: turunan noise menggoyang arah permukaan
                    float n0 = WorldGen.fbm(x * m.grain, y * m.grain, seed, 3);
                    float ax = nx[i] + (n0 - WorldGen.fbm((x + 1) * m.grain, y * m.grain, seed, 3)) * 7f * m.rough;
                    float ay = ny[i] + (n0 - WorldGen.fbm(x * m.grain, (y + 1) * m.grain, seed, 3)) * 7f * m.rough;
                    float len = (float) Math.sqrt(ax * ax + ay * ay + nz[i] * nz[i]);
                    ax /= len; ay /= len;
                    float az = nz[i] / len;
                    float diffuse = Math.max(0f, ax * LX + ay * LY + az * LZ);
                    float spec = (float) Math.pow(Math.max(0f, (ax * LX + ay * LY + az * (LZ + 1)) / hl), m.specPow);
                    float v = 0.6f + diffuse * 4.0f + spec * m.specGain + emit[i] * m.glow;
                    if (m.glow > 0) v += (n0 - 0.5f) * 2f + (float) Math.pow(1 - az, 2) * 1.2f;   // isi keruh + tepi bening
                    int c = m.ramp[Math.max(0, Math.min(6, Math.round(v)))];
                    boolean rim = x == 0 || y == 0 || x == w - 1 || y == h - 1;
                    img.setRGB(x, y, 0xFF000000 | (rim ? m.ramp[0] : c));
                }
            }
            return finish(img);
        }

        /** Outline gelap + bayangan kontak di kaki benda. */
        private BufferedImage finish(BufferedImage in) {
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            int minX = w, maxX = 0, maxY = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if ((in.getRGB(x, y) >>> 24) != 0) continue;
                    if (x > 0 && (in.getRGB(x - 1, y) >>> 24) != 0 || x < w - 1 && (in.getRGB(x + 1, y) >>> 24) != 0
                            || y > 0 && (in.getRGB(x, y - 1) >>> 24) != 0 || y < h - 1 && (in.getRGB(x, y + 1) >>> 24) != 0) {
                        out.setRGB(x, y, 0xFF0B0D18);
                    }
                }
            }
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if ((in.getRGB(x, y) >>> 24) == 0) continue;
                    out.setRGB(x, y, in.getRGB(x, y));
                    if (y > maxY) maxY = y;
                }
            }
            for (int y = Math.max(0, maxY - 4); y <= maxY; y++) {
                for (int x = 0; x < w; x++) if ((in.getRGB(x, y) >>> 24) != 0) { minX = Math.min(minX, x); maxX = Math.max(maxX, x); }
            }
            float cx = (minX + maxX + 1) / 2f + 2, rx = (maxX - minX) / 2f + 4, ry = Math.max(3f, rx * 0.28f);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float u = (x + 0.5f - cx) / rx, v = (y + 0.5f - maxY) / ry;
                    if (u * u + v * v < 1 && (out.getRGB(x, y) >>> 24) == 0) out.setRGB(x, y, 0x66040510);
                }
            }
            return out;
        }
    }

    public ElectroSprites() {
        for (int i = 0; i < 3; i++) {
            crystal[i] = crystal(GEM[i], i);
            rock[i] = rock(GEM[i], i);
            spark[i] = spark(GEM[i], i);
        }
        glow = new BufferedImage(32, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 32; x++) {
                double d = Math.hypot((x - 15.5) / 16, (y - 7.5) / 8);
                if (d < 1) glow.setRGB(x, y, ((int) ((1 - d) * 120) << 24) | 0x7FE8FF);
            }
        }
    }

    /** Prisma kristal: tiga sisi badan + tiga sisi ujung, masing-masing menghadap arah berbeda. */
    private static void prism(Canvas c, Mat m, float bx, float by, float tx, float ty, float half) {
        float dx = tx - bx, dy = ty - by, len = (float) Math.hypot(dx, dy);
        float ux = dx / len, uy = dy / len, px = -uy, py = ux;          // px menunjuk ke kanan layar
        float sx = tx - ux * half * 1.7f, sy = ty - uy * half * 1.7f;   // bahu (awal ujung runcing)
        float[] side = { -1f, -0.38f, 0.42f, 1f };
        float[][] face = { { -0.86f, -0.05f, 0.50f }, { -0.14f, -0.10f, 0.98f }, { 0.82f, 0f, 0.57f } };
        for (int i = 0; i < 3; i++) {
            float ax = bx + px * half * side[i], ay = by + py * half * side[i];
            float cx = bx + px * half * side[i + 1], cy = by + py * half * side[i + 1];
            float ex = sx + px * half * side[i + 1], ey = sy + py * half * side[i + 1];
            float fx = sx + px * half * side[i], fy = sy + py * half * side[i];
            float[] n = face[i];
            c.facet(m, n[0], n[1], n[2], 0f, 0.55f, ax, ay, cx, cy, ex, ey, fx, fy);
            c.facet(m, n[0] * 0.8f, n[1] - 0.62f, n[2] * 0.7f, 0.15f, 0f, fx, fy, ex, ey, tx, ty);
        }
        // rusuk depan yang menangkap cahaya
        float ex = bx + px * half * side[1], ey = by + py * half * side[1];
        c.rod(m, ex, ey - 1, sx + px * half * side[1], sy + py * half * side[1], 0.6f, 0.6f);
    }

    private static BufferedImage crystal(Mat gem, int v) {
        Canvas c = new Canvas(48, 48);
        prism(c, gem, 15, 41, 5 + v, 20 - v * 2, 4.5f);
        prism(c, gem, 33, 41, 43 - v, 17 + v * 2, 5f);
        prism(c, gem, 24, 42, 22 + v * 2, 3, 7.5f);
        prism(c, gem, 17, 43, 12, 29 + v, 3f);
        prism(c, gem, 31, 43, 37, 31 - v, 3f);
        c.blob(BASALT, 12, 43, 8, 4);
        c.blob(BASALT, 36, 43, 8, 4);
        c.blob(BASALT, 24, 45, 10, 3);
        return c.shade(0x311 + v);
    }

    private static BufferedImage rock(Mat gem, int v) {
        Canvas c = new Canvas(40, 40);
        c.blob(BASALT, 18 + v, 23, 14, 12);
        c.blob(BASALT, 27, 28 - v, 10, 9);
        c.blob(BASALT, 10, 30, 8, 7);
        c.blob(BASALT, 20 + v * 2, 15, 8, 7);
        c.vein(gem, 20, 9, 23, 17);
        c.vein(gem, 23, 17, 17, 24);
        c.vein(gem, 17, 24, 22, 30);
        c.vein(gem, 22, 30, 20, 36);
        c.vein(gem, 23, 17, 32, 23);
        c.vein(gem, 32, 23, 34, 31);
        c.vein(gem, 17, 24, 8, 27);
        prism(c, gem, 30, 24, 35, 9 + v * 2, 2.5f);
        return c.shade(0x522 + v);
    }

    /** Tunas kristal kecil di tanah (hiasan). */
    private static BufferedImage spark(Mat gem, int v) {
        Canvas c = new Canvas(20, 20);
        prism(c, gem, 7, 17, 3 + v, 8, 2.2f);
        prism(c, gem, 13, 17, 17 - v, 9 + v, 2.2f);
        prism(c, gem, 10, 18, 10 + v, 3, 3f);
        return c.shade(0xB55 + v);
    }
}
