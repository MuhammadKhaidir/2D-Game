package bahan;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.Stroke;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;

/** Suasana Electro Island: langit agak gelap, percikan melayang, dan sesekali petir menyambar. */
public final class ElectroAtmosphere {

    private static final int SPARKS = 46;
    private static final int STRIKE_TICKS = 26;
    private static final int SCORCH_TICKS = 90;          // bekas gosong yang masih membara
    private static final int LW = 165, LH = 120, CELL = 4; // peta cahaya: LW x LH sel, tiap sel CELL piksel layar

    private final GamePanel gp;
    private final Random rng = new Random();
    private float intensity, time;
    private int wait = 40, strike;            // strike > 0 = petir sedang tampil
    private final List<Bolt> bolts = new ArrayList<>();
    private BufferedImage light;                 // cahaya petir yang jatuh ke tanah (dihitung sekali per sambaran)
    private int scorch;
    private final float[][] debris = new float[26][4];   // serpihan pijar: x, y, vx, vy

    private static final class Bolt {
        final int[] x, y;
        final float width;
        Bolt(int[] x, int[] y, float width) { this.x = x; this.y = y; this.width = width; }
    }
    private int hitWorldX, hitWorldY;         // titik sambar (dunia), jadi petirnya tidak ikut geser saat kamera jalan

    public ElectroAtmosphere(GamePanel gp) { this.gp = gp; }

    public void update() {
        WorldGen gen = gp.tileM.gen;
        boolean on = false;
        if (gen != null && gp.player != null) {
            int c = (gp.player.x + gp.tileSize / 2) / gp.tileSize, r = (gp.player.y + gp.tileSize / 2) / gp.tileSize;
            on = WorldGen.isElectro(c, r) && gen.isLand(c, r);
        }
        intensity += ((on ? 1f : 0f) - intensity) * 0.04f;
        time += 1f / gp.FPS;
        if (scorch > 0) scorch--;
        if (strike > 0) {
            strike--;
            int age = STRIKE_TICKS - strike;
            if (age == 6 || age == 12) buildBolts();      // sambaran susulan: jalurnya pecah ulang
            for (float[] d : debris) { d[0] += d[2]; d[1] += d[3]; d[3] += 0.55f; if (d[1] > 0 && d[3] > 0) { d[3] *= -0.4f; d[2] *= 0.7f; d[1] = 0; } }
        } else if (on && --wait <= 0) newStrike();
    }

    private void newStrike() {
        wait = 50 + rng.nextInt(150);
        strike = STRIKE_TICKS;
        scorch = SCORCH_TICKS;
        hitWorldX = gp.player.x + rng.nextInt(gp.screenWidth * 2 / 3) - gp.screenWidth / 3;
        hitWorldY = gp.player.y + rng.nextInt(gp.screenHeight / 2) - gp.screenHeight / 8;
        buildBolts();
        light = bakeLight(hitWorldX, hitWorldY);
        for (float[] d : debris) {
            double a = rng.nextDouble() * Math.PI * 2;
            float v = 2f + rng.nextFloat() * 5f;
            d[0] = 0; d[1] = -2; d[2] = (float) Math.cos(a) * v; d[3] = -2f - rng.nextFloat() * 6f;
        }
    }

    /** Petir fraktal: batang utama + cabang-cabang, ujung bawahnya di (0,0). */
    private void buildBolts() {
        bolts.clear();
        List<float[]> main = jag(rng.nextInt(120) - 60, -430, 0, 0, 90);
        bolts.add(toBolt(main, 1f));
        for (int i = 0; i < 4; i++) {
            float[] from = main.get(4 + rng.nextInt(main.size() - 9));
            float side = rng.nextBoolean() ? 1 : -1;
            float ex = from[0] + side * (45 + rng.nextInt(100)), ey = Math.min(-12, from[1] + 40 + rng.nextInt(100));
            List<float[]> branch = jag(from[0], from[1], ex, ey, 36);
            bolts.add(toBolt(branch, 0.45f));
            float[] twig = branch.get(branch.size() / 2);
            bolts.add(toBolt(jag(twig[0], twig[1], twig[0] + side * (15 + rng.nextInt(40)), twig[1] + 25 + rng.nextInt(35), 14), 0.22f));
        }
        // arus yang merambat di tanah dari titik sambar
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5 + rng.nextDouble();
            float len = 45 + rng.nextInt(70);
            bolts.add(toBolt(jag(0, 0, (float) Math.cos(a) * len, (float) Math.sin(a) * len * 0.45f, 16), 0.2f));
        }
    }

    /** Pecah garis lurus jadi zig-zag (midpoint displacement). */
    private List<float[]> jag(float x0, float y0, float x1, float y1, float offset) {
        List<float[]> pts = new ArrayList<>();
        pts.add(new float[] { x0, y0 });
        pts.add(new float[] { x1, y1 });
        for (int depth = 0; depth < 5; depth++, offset *= 0.52f) {
            for (int i = pts.size() - 1; i > 0; i--) {
                float[] p = pts.get(i - 1), q = pts.get(i);
                pts.add(i, new float[] { (p[0] + q[0]) / 2 + (rng.nextFloat() - 0.5f) * offset,
                        (p[1] + q[1]) / 2 + (rng.nextFloat() - 0.5f) * offset * 0.4f });
            }
        }
        return pts;
    }

    private static Bolt toBolt(List<float[]> pts, float width) {
        int[] x = new int[pts.size()], y = new int[pts.size()];
        for (int i = 0; i < x.length; i++) { x[i] = Math.round(pts.get(i)[0]); y[i] = Math.round(pts.get(i)[1]); }
        return new Bolt(x, y, width);
    }

    /** Cahaya petir di tanah: tanpa relief (tanahnya 2D), tapi mengikuti noise batunya dan retakan ikut menyala. */
    private BufferedImage bakeLight(int wx, int wy) {
        BufferedImage img = new BufferedImage(LW, LH, BufferedImage.TYPE_INT_ARGB);
        WorldGen gen = gp.tileM.gen;
        float art = IceGround.PPT / (float) gp.tileSize;          // piksel dunia -> piksel seni
        float cx = wx + gp.tileSize / 2f, cy = wy + gp.tileSize / 2f;
        for (int j = 0; j < LH; j++) {
            float dy = (j - LH / 2) * CELL;
            for (int i = 0; i < LW; i++) {
                float dx = (i - LW / 2) * CELL;
                float edge = (dx * dx) / (LW * LW * CELL * CELL / 4f) + (dy * dy) / (LH * LH * CELL * CELL / 4f);
                if (edge >= 1f) continue;
                float px = cx + dx, py = cy + dy;
                if (!gen.isLand((int) (px / gp.tileSize), (int) (py / gp.tileSize))) continue;
                float grain = WorldGen.fbm(px * art * 0.030f, py * art * 0.030f, 0x7E1C, 3);       // noise yang sama dengan tanah
                float a = (1f - edge) * (1f - edge) * 0.6f * Math.max(0.3f, 1f + (grain - 0.5f) * 3f);
                if (ElectroGround.edge(px * art, py * art, null) < 1.5f) a *= 1.8f;
                if (a < 0.02f) continue;
                img.setRGB(i, j, (int) (Math.min(1f, a) * 235) << 24 | 0x6EB4FF);
            }
        }
        return img;
    }

    public void draw(Graphics2D g2) {
        if (intensity < 0.02f) return;
        Composite old = g2.getComposite();
        Stroke oldStroke = g2.getStroke();
        int W = gp.screenWidth, H = gp.screenHeight;

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.16f * intensity));
        g2.setColor(new Color(18, 20, 70));
        g2.fillRect(0, 0, W, H);

        drawSparks(g2, W, H);

        if (strike > 0 || scorch > 0) {
            AffineTransform base = g2.getTransform();
            gp.applyWorldZoom(g2);                       // petir nempel di dunia, jadi ikut zoom
            g2.translate(hitWorldX + gp.tileSize / 2 - gp.player.x + gp.player.screenX,
                    hitWorldY + gp.tileSize / 2 - gp.player.y + gp.player.screenY);
            drawScorch(g2);
            if (strike > 0) drawStrike(g2);
            g2.setTransform(base);
        }
        g2.setStroke(oldStroke);
        g2.setComposite(old);
    }

    private void drawSparks(Graphics2D g2, int W, int H) {
        // percikan melayang (posisi dihitung dari waktu, tanpa state)
        for (int i = 0; i < SPARKS; i++) {
            float blink = (float) Math.sin(time * (3f + i % 5) + i * 1.7f);
            if (blink < 0.35f) continue;
            float x = i * 131.7f + time * (8 + i % 7) - gp.player.x * 0.6f, y = i * 89.3f - time * (6 + i % 4) - gp.player.y * 0.6f;
            int sx = (int) ((x % W + W) % W), sy = (int) ((y % H + H) % H);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, intensity * blink));
            g2.setColor(i % 4 == 0 ? new Color(255, 232, 110) : new Color(150, 240, 255));
            g2.fillRect(sx, sy, 3, 3);
            if (i % 3 == 0) { g2.fillRect(sx - 3, sy + 1, 9, 1); g2.fillRect(sx + 1, sy - 3, 1, 9); }
        }
    }

    private void drawScorch(Graphics2D g2) {
        float left = scorch / (float) SCORCH_TICKS;
        alpha(g2, 0.55f * Math.min(1f, left * 2f) * intensity);
        g2.setColor(new Color(6, 6, 12));
        g2.fillOval(-26, -11, 52, 22);
        alpha(g2, left * left * intensity);
        g2.setColor(new Color(255, 170, 80));
        for (int i = 0; i < 9; i++) g2.fillRect((i * 37) % 41 - 21, (i * 23) % 15 - 7, 3, 3);
    }

    private void drawStrike(Graphics2D g2) {
        int age = STRIKE_TICKS - strike;
        // tiga sambaran balik: terang - redup - terang - redup - terang, lalu memudar
        float flick = age < 3 ? 1f : age < 6 ? 0.3f : age < 9 ? 0.95f : age < 12 ? 0.25f : age < 15 ? 0.8f
                : 0.7f * strike / (float) (STRIKE_TICKS - 15);
        float a = Math.min(1f, flick * intensity);

        alpha(g2, a);
        if (light != null) g2.drawImage(light, -LW * CELL / 2, -LH * CELL / 2, LW * CELL, LH * CELL, null);

        for (Bolt b : bolts) stroke(g2, b, 13f * b.width, new Color(60, 110, 255), a * 0.22f);
        for (Bolt b : bolts) stroke(g2, b, 6f * b.width, new Color(110, 200, 255), a * 0.55f);
        for (Bolt b : bolts) stroke(g2, b, Math.max(1f, 2.6f * b.width), new Color(235, 250, 255), a);

        // inti ledakan di titik sambar
        for (int i = 3; i >= 1; i--) {
            alpha(g2, a * (i == 1 ? 0.9f : 0.22f));
            g2.setColor(i == 1 ? Color.WHITE : new Color(120, 200, 255));
            int rx = 9 * i + (age < 3 ? 6 : 0);
            g2.fillOval(-rx, -rx / 2, rx * 2, rx);
        }
        // gelombang kejut pipih di tanah
        alpha(g2, Math.max(0f, 1f - age / 14f) * intensity * 0.7f);
        g2.setColor(new Color(170, 230, 255));
        g2.setStroke(new BasicStroke(3f));
        int rad = 14 + age * 9;
        g2.drawOval(-rad, -rad * 2 / 5, rad * 2, rad * 4 / 5);
        // serpihan pijar terpental
        alpha(g2, Math.min(1f, strike / 12f) * intensity);
        for (int i = 0; i < debris.length; i++) {
            float[] d = debris[i];
            g2.setColor(i % 3 == 0 ? new Color(255, 224, 120) : new Color(170, 240, 255));
            g2.setStroke(new BasicStroke(2f));
            g2.drawLine((int) d[0], (int) d[1], (int) (d[0] - d[2] * 1.5f), (int) (d[1] - d[3] * 1.5f));
        }
    }

    private static void alpha(Graphics2D g2, float a) {
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a))));
    }

    private static void stroke(Graphics2D g2, Bolt b, float width, Color color, float a) {
        alpha(g2, a);
        g2.setColor(color);
        g2.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
        g2.drawPolyline(b.x, b.y, b.x.length);
    }
}
