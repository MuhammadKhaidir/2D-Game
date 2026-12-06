package bahan;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.QuadCurve2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Gambar-gambar biome gurun. Semuanya dilukis lewat kode (tanpa file aset), sebagai "piksel seni" kecil yang
 * diperbesar {@link #Z} kali tanpa penghalusan, jadi gayanya sama dengan sprite biome es dan terkutuk:
 *  - kaktus (3 variasi), batu pasir (3), pohon palem oasis (2) + animasi kena-pukul / tumbang (dibuat dari sprite-nya)
 *  - semak kering / gulma, gundukan pasir (datar), tengkorak dan tulang
 */
public final class DesertSprites {

    static final int Z = 4;

    public final BufferedImage[] cactus = new BufferedImage[3];
    public final BufferedImage[] sandrock = new BufferedImage[3];
    public final BufferedImage[] palm = new BufferedImage[2];
    public final BufferedImage[][] palmHit = new BufferedImage[2][];
    public final BufferedImage[][] palmDown = new BufferedImage[2][];
    public final BufferedImage[] dbush = new BufferedImage[2];
    public final BufferedImage[] dune = new BufferedImage[2];
    public final BufferedImage[] skull = new BufferedImage[2];
    /** Kuil gurun (eksterior): 720 x 576 px = 15 x 12 tile. Interiornya ada di {@link DesertTempleArt}. */
    public final BufferedImage temple = DesertTempleArt.exterior();

    // ------------------------------------------------------------------ palet
    private static final int G_OUT = 0xFF1B3A20, G_BASE = 0xFF4E9B4B, G_HI = 0xFF7CC76E, G_LO = 0xFF2F6B36;
    private static final int SPINE = 0xFFF3EBC6, FLOWER = 0xFFE8587A, FLOWER_C = 0xFFFFD35C;
    private static final int R_OUT = 0xFF5A4326, R_BASE = 0xFFC9A66B, R_HI = 0xFFE5C98F, R_LO = 0xFFA58349, R_LINE = 0xFF8A6A3A;
    private static final int T_OUT = 0xFF43291A, T_BASE = 0xFF8B5E34, T_HI = 0xFFB07F4A, T_RING = 0xFF5E3C20;
    private static final int F_OUT = 0xFF1F4D22, F_BASE = 0xFF3F9B3B, F_HI = 0xFF73C95C;
    private static final int BONE = 0xFFE6DEC4, BONE_D = 0xFFA99F85, BONE_OUT = 0xFF4A3E2C;

    public DesertSprites() {
        for (int i = 0; i < cactus.length; i++) cactus[i] = paintCactus(i);
        for (int i = 0; i < sandrock.length; i++) sandrock[i] = paintRock(i);
        for (int i = 0; i < palm.length; i++) {
            palm[i] = paintPalm(i);
            palmHit[i] = IceSprites.hitFrames(palm[i]);
            palmDown[i] = IceSprites.downFrames(palm[i]);
        }
        for (int i = 0; i < dbush.length; i++) dbush[i] = paintBush(i);
        for (int i = 0; i < dune.length; i++) dune[i] = paintDune(i);
        for (int i = 0; i < skull.length; i++) skull[i] = paintSkull(i);
    }

    // ================================================================== kanvas piksel seni

    static final class Art {
        final BufferedImage img;
        final Graphics2D g;

        Art(int w, int h) {
            img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        }

        void poly(int argb, int... xy) {
            Polygon p = new Polygon();
            for (int i = 0; i + 1 < xy.length; i += 2) p.addPoint(xy[i], xy[i + 1]);
            g.setColor(new Color(argb, true));
            g.fillPolygon(p);
        }

        /** poligon yang dibesarkan s kali dari titik pusatnya (dipakai buat garis tepi) */
        void polyOutline(int outArgb, int fillArgb, float s, int... xy) {
            float cx = 0, cy = 0;
            int n = xy.length / 2;
            for (int i = 0; i < n; i++) { cx += xy[2 * i]; cy += xy[2 * i + 1]; }
            cx /= n; cy /= n;
            int[] big = new int[xy.length];
            for (int i = 0; i < n; i++) {
                big[2 * i] = Math.round(cx + (xy[2 * i] - cx) * s);
                big[2 * i + 1] = Math.round(cy + (xy[2 * i + 1] - cy) * s);
            }
            poly(outArgb, big);
            poly(fillArgb, xy);
        }

        void line(int argb, float w, float x0, float y0, float x1, float y1) {
            g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(argb, true));
            g.draw(new Line2D.Float(x0, y0, x1, y1));
        }

        void curve(int argb, float w, float x0, float y0, float cx, float cy, float x1, float y1) {
            g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(argb, true));
            g.draw(new QuadCurve2D.Float(x0, y0, cx, cy, x1, y1));
        }

        void oval(int argb, float x, float y, float w, float h) {
            g.setColor(new Color(argb, true));
            g.fill(new Ellipse2D.Float(x, y, w, h));
        }

        void rect(int argb, int x, int y, int w, int h) {
            g.setColor(new Color(argb, true));
            g.fillRect(x, y, w, h);
        }

        void dot(int argb, int x, int y) {
            rect(argb, x, y, 1, 1);
        }

        /** poligon kosong dengan garis tepi tebal w */
        void strokePoly(int argb, float w, int... xy) {
            Polygon p = new Polygon();
            for (int i = 0; i + 1 < xy.length; i += 2) p.addPoint(xy[i], xy[i + 1]);
            g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(argb, true));
            g.drawPolygon(p);
        }

        /** Batasi semua gambar berikutnya ke poligon ini (sampai {@link #noClip()}). */
        void clipPoly(int... xy) {
            Polygon p = new Polygon();
            for (int i = 0; i + 1 < xy.length; i += 2) p.addPoint(xy[i], xy[i + 1]);
            g.setClip(p);
        }

        void noClip() { g.setClip(null); }

        BufferedImage done() { return done(Z); }

        /** Diperbesar z kali tanpa penghalusan. */
        BufferedImage done(int z) {
            g.dispose();
            int w = img.getWidth() * z, h = img.getHeight() * z;
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D og = out.createGraphics();
            og.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            og.drawImage(img, 0, 0, w, h, null);
            og.dispose();
            return out;
        }
    }

    // ================================================================== kaktus

    /** Satu batang kaktus (kapsul tegak): x, y, lebar, tinggi. */
    private static final class Stem {
        final int x, y, w, h;
        Stem(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }
    }

    private static BufferedImage paintCactus(int v) {
        Art a = new Art(28, 40);
        Random rnd = new Random(900L + v * 37L);
        List<Stem> st = new ArrayList<>();
        if (v == 0) {                                   // saguaro dengan dua lengan
            st.add(new Stem(10, 4, 9, 35));
            st.add(new Stem(3, 11, 5, 14));  st.add(new Stem(3, 20, 12, 5));
            st.add(new Stem(22, 14, 5, 14)); st.add(new Stem(14, 24, 12, 5));
        } else if (v == 1) {                            // saguaro satu lengan, lebih ramping
            st.add(new Stem(9, 6, 9, 33));
            st.add(new Stem(21, 10, 5, 15)); st.add(new Stem(14, 21, 11, 5));
        } else {                                        // kaktus gentong bulat berbunga
            st.add(new Stem(5, 17, 18, 22));
        }
        a.oval(0x55000000, 1, 34, 26, 5);               // bayangan di tanah
        for (Stem s : st) {                             // 1) garis tepi dulu supaya sambungan antar batang tidak bergaris
            a.oval(G_OUT, s.x - 1, s.y - 1, s.w + 2, s.w + 2);
            a.rect(G_OUT, s.x - 1, s.y + s.w / 2, s.w + 2, s.h - s.w / 2 + 1);
        }
        for (Stem s : st) {                             // 2) badan
            a.oval(G_BASE, s.x, s.y, s.w, s.w);
            a.rect(G_BASE, s.x, s.y + s.w / 2, s.w, s.h - s.w / 2);
        }
        for (Stem s : st) {                             // 3) sisi terang di kiri, gelap di kanan, rusuk di tengah
            int top = s.y + s.w / 2, hh = s.h - s.w / 2;
            a.rect(G_HI, s.x + 1, top, Math.max(1, s.w / 4), hh - 1);
            a.rect(G_LO, s.x + s.w - Math.max(2, s.w / 3), top, Math.max(1, s.w / 3) - 1, hh - 1);
            if (s.w >= 8) a.rect(G_LO, s.x + s.w / 2 - 1, top, 1, hh - 1);
            if (s.w >= 14) { a.rect(G_LO, s.x + s.w / 4 + 1, top, 1, hh - 1); a.rect(G_LO, s.x + s.w * 3 / 4 - 1, top, 1, hh - 1); }
            for (int i = 0; i < Math.max(2, s.h / 5); i++) {         // duri
                int px = s.x + 1 + rnd.nextInt(Math.max(1, s.w - 2));
                int py = top + rnd.nextInt(Math.max(1, hh - 2));
                a.dot(SPINE, px, py);
            }
        }
        if (v == 2) {                                   // bunga di puncak gentong
            a.oval(FLOWER, 11, 13, 6, 5);
            a.dot(FLOWER_C, 13, 15); a.dot(FLOWER_C, 14, 14);
            a.dot(FLOWER, 9, 16); a.dot(FLOWER, 18, 16);
        } else if (rnd.nextBoolean()) {
            Stem t = st.get(0);
            a.dot(FLOWER, t.x + t.w / 2, t.y - 1);
            a.dot(FLOWER_C, t.x + t.w / 2, t.y);
        }
        return a.done();
    }

    // ================================================================== batu pasir

    private static BufferedImage paintRock(int v) {
        Art a = new Art(32, 28);
        Random rnd = new Random(1200L + v * 31L);
        a.oval(0x55000000, 1, 22, 30, 6);
        int[] p = {4, 24, 2, 16, 6, 9, 12, 3, 19, 4, 25, 9, 29, 17, 27, 24, 16, 26};
        for (int i = 0; i < p.length; i++) p[i] += rnd.nextInt(3) - 1;
        if (v == 1) { p[7] += 3; p[9] += 3; }           // lebih pendek
        a.polyOutline(R_OUT, R_BASE, 1.10f, p);
        a.poly(R_HI, p[2], p[3], p[4], p[5], p[6], p[7], p[6] + 1, 13, p[2] + 2, 17);
        a.poly(R_LO, p[8], p[9], p[10], p[11], p[12], p[13], p[12] - 7, 17);
        a.line(R_HI, 1f, p[4], p[5], p[6], p[7]);
        // lapisan batu pasir: garis mendatar patah-patah
        for (int i = 0; i < 3; i++) {
            int y = 12 + i * 4 + rnd.nextInt(2);
            int x0 = 6 + rnd.nextInt(4), x1 = 20 + rnd.nextInt(6);
            a.line(R_LINE, 1f, x0, y, x1, y + (rnd.nextInt(3) - 1));
        }
        a.dot(R_HI, 9, 10); a.dot(R_HI, 15, 6);
        return a.done();
    }

    // ================================================================== pohon palem

    private static BufferedImage paintPalm(int v) {
        Art a = new Art(44, 56);
        boolean flip = v == 1;
        a.oval(0x55000000, 12, 50, 20, 5);
        float lean = flip ? -5f : 5f;
        float bx = 22f, by = 53f, cx = 22f + lean, cy = 36f, tx = 22f + lean * 0.4f, ty = 18f;
        // batang: garis tepi gelap, badan cokelat, sisi terang, lalu cincin batang
        a.curve(T_OUT, 6f, bx, by, cx, cy, tx, ty);
        a.curve(T_BASE, 4f, bx, by, cx, cy, tx, ty);
        a.curve(T_HI, 1.2f, bx - 1f, by, cx - 1f, cy, tx - 1f, ty);
        for (int i = 1; i < 9; i++) {
            float t = i / 9f;
            float x = (1 - t) * (1 - t) * bx + 2 * (1 - t) * t * cx + t * t * tx;
            float y = (1 - t) * (1 - t) * by + 2 * (1 - t) * t * cy + t * t * ty;
            a.line(T_RING, 1f, x - 2f, y, x + 2f, y + 1f);
        }
        // daun: enam pelepah yang melengkung dan terkulai
        float[][] fr = {
            {-18, -3, -8, -10}, {-12, -12, -5, -16}, {-2, -17, 3, -17}, {10, -15, 7, -15}, {17, -5, 9, -10}, {19, 6, 10, -2}
        };
        for (float[] f : fr) {
            float ex = tx + (flip ? -f[0] : f[0]), ey = ty + f[1];
            float mx = tx + (flip ? -f[2] : f[2]), my = ty + f[3];
            a.curve(F_OUT, 4.2f, tx, ty, mx, my, ex, ey);
        }
        for (float[] f : fr) {
            float ex = tx + (flip ? -f[0] : f[0]), ey = ty + f[1];
            float mx = tx + (flip ? -f[2] : f[2]), my = ty + f[3];
            a.curve(F_BASE, 2.6f, tx, ty, mx, my, ex, ey);
            a.curve(F_HI, 1f, tx, ty - 1f, mx, my - 1f, ex, ey - 1f);
        }
        a.oval(T_OUT, tx - 3, ty - 1, 7, 6);
        a.oval(0xFF6B4423, tx - 2, ty, 3, 3);
        a.oval(0xFF6B4423, tx + 1, ty + 1, 3, 3);
        return a.done();
    }

    // ================================================================== semak kering / gulma

    private static BufferedImage paintBush(int v) {
        Art a = new Art(24, 18);
        Random rnd = new Random(1500L + v * 17L);
        a.oval(0x44000000, 2, 13, 20, 4);
        final int D1 = 0xFF6B4F2A, D2 = 0xFF8D6C3B, D3 = 0xFFB8935A, DOUT = 0xFF3F2E17;
        if (v == 0) {                                   // gulma bulat: tumpukan ranting melingkar
            for (int i = 0; i < 16; i++) {
                float a0 = (float) (rnd.nextDouble() * Math.PI * 2), a1 = a0 + 1.4f + rnd.nextFloat() * 1.6f;
                float r0 = 4f + rnd.nextFloat() * 3f;
                float x0 = 12 + (float) Math.cos(a0) * r0, y0 = 8 + (float) Math.sin(a0) * r0 * 0.9f;
                float x1 = 12 + (float) Math.cos(a1) * r0, y1 = 8 + (float) Math.sin(a1) * r0 * 0.9f;
                a.line(DOUT, 2f, x0, y0, x1, y1);
            }
            for (int i = 0; i < 16; i++) {
                float a0 = (float) (rnd.nextDouble() * Math.PI * 2), a1 = a0 + 1.4f + rnd.nextFloat() * 1.6f;
                float r0 = 4f + rnd.nextFloat() * 3f;
                float x0 = 12 + (float) Math.cos(a0) * r0, y0 = 8 + (float) Math.sin(a0) * r0 * 0.9f;
                float x1 = 12 + (float) Math.cos(a1) * r0, y1 = 8 + (float) Math.sin(a1) * r0 * 0.9f;
                a.line(i % 3 == 0 ? D3 : (i % 2 == 0 ? D2 : D1), 1f, x0, y0, x1, y1);
            }
        } else {                                        // rumpun ranting kering yang mencuat dari tanah
            for (int i = 0; i < 9; i++) {
                float ex = 12 + (i - 4) * 2.2f + rnd.nextFloat() * 2f - 1f, ey = 2 + rnd.nextFloat() * 5f;
                a.line(DOUT, 2f, 12, 15, ex, ey);
            }
            for (int i = 0; i < 9; i++) {
                float ex = 12 + (i - 4) * 2.2f + rnd.nextFloat() * 2f - 1f, ey = 2 + rnd.nextFloat() * 5f;
                a.line(i % 2 == 0 ? D2 : D1, 1f, 12, 15, ex, ey);
                a.dot(D3, Math.round(ex), Math.round(ey));
            }
        }
        return a.done();
    }

    // ================================================================== gundukan pasir (datar)

    private static BufferedImage paintDune(int v) {
        Art a = new Art(40, 14);
        a.oval(0x33A8803F, 1, 4, 38, 9);
        a.oval(0x44C79C55, 3, 3, 34, 7);
        a.oval(0x55F2DC9A, 6, 2, 26, 5);
        if (v == 0) {
            a.curve(0x66FFF3C8, 1f, 6, 6, 18, 2, 32, 6);
            a.curve(0x558A6431, 1f, 8, 9, 20, 6, 33, 9);
        } else {
            a.curve(0x66FFF3C8, 1f, 4, 5, 14, 1, 24, 5);
            a.curve(0x66FFF3C8, 1f, 16, 7, 26, 3, 36, 7);
            a.curve(0x558A6431, 1f, 6, 10, 18, 7, 30, 10);
        }
        return a.done();
    }

    // ================================================================== tengkorak dan tulang

    private static BufferedImage paintSkull(int v) {
        Art a = new Art(22, 12);
        if (v == 0) {                                   // tengkorak sapi bertanduk
            a.oval(BONE_OUT, 6, 2, 10, 9);
            a.oval(BONE, 7, 2, 8, 7);
            a.rect(BONE, 8, 8, 6, 2);
            a.dot(0xFF241C12, 8, 5); a.dot(0xFF241C12, 13, 5);
            a.dot(BONE_D, 9, 9); a.dot(BONE_D, 12, 9);
            a.curve(BONE_OUT, 2.6f, 7, 4, 2, 4, 1, 1);
            a.curve(BONE_OUT, 2.6f, 15, 4, 20, 4, 21, 1);
            a.curve(BONE, 1.4f, 7, 4, 2, 4, 1, 1);
            a.curve(BONE, 1.4f, 15, 4, 20, 4, 21, 1);
        } else {                                        // tulang rusuk
            a.line(BONE_OUT, 3f, 2, 10, 20, 10);
            a.line(BONE, 1.4f, 2, 10, 20, 10);
            for (int i = 0; i < 4; i++) {
                float x = 5 + i * 4;
                a.curve(BONE_OUT, 3f, x, 10, x + 1, 2, x + 4, 4);
                a.curve(BONE, 1.4f, x, 10, x + 1, 2, x + 4, 4);
            }
            a.dot(BONE_D, 6, 10); a.dot(BONE_D, 14, 10);
        }
        return a.done();
    }
}
