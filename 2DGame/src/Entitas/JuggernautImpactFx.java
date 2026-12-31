package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Random;

/**
 * Efek hantaman Juggernaut waktu mendarat: kilatan, gelombang kejut, tanah retak, batu terlempar, dan debu.
 * Gaya pixel (blok 2x2) dengan bayangan material: debu bervolume, batu bersisi terang/gelap, retakan berkedalaman, bara menyala.
 * Cahaya datang dari kiri atas. Posisinya dikunci di titik mendarat (koordinat dunia), jadi nggak ikut jalan kalau dia sudah pindah.
 */
final class JuggernautImpactFx {

    static final int LIFE = 80;                  // tick (40 = 1 detik)
    private static final int CRACKS = 7, SEGMENTS = 5, ROCKS = 16, PUFFS = 14;

    private final Random rnd = new Random();
    private final double[][][] crack = new double[CRACKS][SEGMENTS + 1][2];   // satuan tile
    private final double[][] rock = new double[ROCKS][5];                     // sudut, laju, lompat, ukuran, -
    private int age = LIFE;
    private double power = 1;                                                  // > 1 = hantaman lebih dahsyat
    int worldX, worldY;

    boolean active() { return age < LIFE; }

    void start(int wx, int wy) { start(wx, wy, 1.0); }

    void start(int wx, int wy, double force) {
        power = force;
        worldX = wx;
        worldY = wy;
        age = 0;
        for (int i = 0; i < CRACKS; i++) {
            double a = i * Math.PI * 2 / CRACKS + rnd.nextDouble() * 0.5, len = 0.4;
            for (int p = 0; p <= SEGMENTS; p++) {                            // zigzag pendek-pendek, mulai di luar badan
                double side = (p % 2 == 0 ? 1 : -1) * (0.05 + rnd.nextDouble() * 0.09);
                crack[i][p][0] = (Math.cos(a) * len - Math.sin(a) * side) * power;
                crack[i][p][1] = (Math.sin(a) * len + Math.cos(a) * side) * 0.55 * power;   // dipipihkan: kesan di tanah
                len += 0.16 + rnd.nextDouble() * 0.14;
            }
        }
        for (double[] r : rock) {
            r[0] = rnd.nextDouble() * Math.PI * 2;
            r[1] = (0.03 + rnd.nextDouble() * 0.07) * power;                  // tile per tick
            r[2] = (0.09 + rnd.nextDouble() * 0.11) * power;                  // laju ke atas
            r[3] = (int) Math.round((3 + rnd.nextInt(5)) * power);
        }
    }

    void tick() { if (age < LIFE) age++; }

    private static final int PX = 2;                                          // satu "piksel" efek = 2x2 layar, sama dengan sprite

    /** Elips berblok. lip: warna kalau blok di tepi kanan bawah (dinding kawah yang kena cahaya). */
    private static void disc(Graphics2D g2, int cx, int cy, int rx, int ry, Color c, Color lip) {
        for (int y = -ry; y < ry; y += PX) {
            double v = (y + PX / 2.0) / ry;
            int half = (int) Math.round(rx * Math.sqrt(Math.max(0, 1 - v * v)) / PX) * PX;
            if (half <= 0) continue;
            g2.setColor(c);
            g2.fillRect(snap(cx - half), snap(cy + y), half * 2, PX);
            if (lip != null && v > 0.15) {
                g2.setColor(lip);
                g2.fillRect(snap(cx + half) - PX * 2, snap(cy + y), PX * 2, PX);
            }
        }
    }

    private static int snap(int v) { return Math.floorDiv(v, PX) * PX; }

    private static void line(Graphics2D g2, int x1, int y1, int x2, int y2, int w, Color c) {
        int n = Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)) / PX);
        g2.setColor(c);
        for (int i = 0; i <= n; i++)
            g2.fillRect(snap(x1 + (x2 - x1) * i / n), snap(y1 + (y2 - y1) * i / n), w, w);
    }

    private static Color rgba(int r, int g, int b, double a) {
        return new Color(r, g, b, (int) Math.max(0, Math.min(255, a)));
    }

    /** Lapisan tanah (digambar sebelum semua karakter). (cx, cy) = titik mendarat di layar. */
    void drawGround(Graphics2D g2, int cx, int cy, int ts, double radiusTiles) {
        if (!active()) return;
        float fade = age < 45 ? 1f : (LIFE - age) / (float) (LIFE - 45);
        double heat = Math.max(0, 1 - age / 40.0);                            // bara mendingin: kuning -> merah -> hilang

        if (age < 16) {                                                       // cahaya ledakan memantul di tanah
            double a = 1 - age / 16.0;
            disc(g2, cx, cy, (int) (ts * 1.7 * power), (int) (ts * 0.85 * power), rgba(255, 150, 60, 34 * a), null);
            disc(g2, cx, cy, (int) (ts * 1.1 * power), (int) (ts * 0.55 * power), rgba(255, 190, 90, 46 * a), null);
        }
        disc(g2, cx, cy, ts * 3 / 4, ts / 3, rgba(46, 32, 22, 105 * fade), rgba(196, 164, 122, 120 * fade));
        disc(g2, cx - PX, cy - PX, ts / 2, ts / 5, rgba(24, 16, 12, 120 * fade), null);

        int shown = Math.min(SEGMENTS, age + 1);                              // retakan menjalar cepat
        for (int i = 0; i < CRACKS; i++) {
            for (int p = 0; p < Math.min(shown, i % 2 == 0 ? SEGMENTS : SEGMENTS - 2); p++) {
                int x1 = cx + (int) (crack[i][p][0] * ts), y1 = cy + (int) (crack[i][p][1] * ts);
                int x2 = cx + (int) (crack[i][p + 1][0] * ts), y2 = cy + (int) (crack[i][p + 1][1] * ts);
                int w = p < 2 ? PX * 2 : PX;
                line(g2, x1, y1 + PX, x2, y2 + PX, w, rgba(188, 156, 116, 150 * fade));   // bibir retakan yang kena cahaya
                line(g2, x1, y1, x2, y2, w, rgba(34, 22, 16, 230 * fade));                // celah dalam
                if (heat > 0 && p < 3)                                        // bara di dasar celah
                    line(g2, x1, y1, x2, y2, PX, rgba(255, (int) (60 + 160 * heat), (int) (20 + 50 * heat), 255 * Math.min(1, heat * 1.6)));
            }
        }

        for (int ring = 0; ring < 2; ring++) {                                // dua gelombang kejut berupa debu tanah
            int a = age - ring * 5;
            if (a < 0 || a >= 18) continue;
            double p = 1 - Math.pow(1 - a / 18.0, 2);
            double rx = p * radiusTiles * ts, ry = rx / 2;
            int n = Math.max(24, (int) (rx * 4.8 / PX)), alpha = 235 - a * 12, t = a < 9 ? PX * 2 : PX;
            for (int i = 0; i < n; i++) {
                double an = i * Math.PI * 2 / n;
                int x = snap(cx + (int) (Math.cos(an) * rx)), y = snap(cy + (int) (Math.sin(an) * ry));
                g2.setColor(rgba(92, 66, 42, alpha * 0.6));                   // sisi bawah gelap
                g2.fillRect(x, y + t, t, t);
                g2.setColor(ring == 0 ? rgba(255, 206, 110, alpha) : rgba(226, 208, 174, alpha));
                g2.fillRect(x, y, t, t);
            }
        }
    }

    private static final int[][] DUST = { { 92, 72, 56 }, { 134, 110, 84 }, { 176, 152, 118 }, { 214, 194, 158 } };
    private static final int[][] HOT = { { 124, 62, 40 }, { 196, 98, 44 }, { 244, 160, 62 }, { 255, 222, 128 } };
    private static final BufferedImage[][][] BALLS = new BufferedImage[2][33][4];

    /** Gumpalan debu bervolume: bola berbonjol, 4 tingkat warna + dither. Dibuat sekali lalu disimpan. */
    private static BufferedImage ball(boolean hot, int r, int variant) {
        r = Math.max(2, Math.min(32, r));
        BufferedImage img = BALLS[hot ? 1 : 0][r][variant];
        if (img != null) return img;
        img = new BufferedImage(r * 2, r * 2, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < r * 2; y++)
            for (int x = 0; x < r * 2; x++) {
                double nx = (x + 0.5 - r) / r, ny = (y + 0.5 - r) / r;
                double edge = 0.9 + 0.1 * Math.sin(Math.atan2(ny, nx) * 6 + variant * 1.7);
                double d = Math.hypot(nx, ny) / edge;
                if (d > 1) continue;
                double nz = Math.sqrt(1 - d * d);
                double light = -0.5 * nx - 0.65 * ny + 0.55 * nz                        // cahaya kiri atas
                        + 0.16 * Math.sin(nx * 7 + variant) * Math.sin(ny * 6 - variant);   // tekstur kasar
                if (hot) light = 0.25 + 0.55 * nz + 0.25 * ny;                          // panas: menyala dari inti dan bawah
                double dither = ((x + y) & 1) == 0 ? 0.06 : -0.06;
                int tone = (int) Math.max(0, Math.min(3, (light + dither + 0.25) * 2.9));
                int[] c = (hot ? HOT : DUST)[tone];
                img.setRGB(x, y, ((d > 0.82 ? 190 : 255) << 24) | (c[0] << 16) | (c[1] << 8) | c[2]);
            }
        BALLS[hot ? 1 : 0][r][variant] = img;
        return img;
    }

    private static void puff(Graphics2D g2, BufferedImage img, int px, int py, double alpha) {
        if (alpha <= 0) return;
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) Math.min(1, alpha)));
        int w = img.getWidth() * PX, h = img.getHeight() * PX * 4 / 5;
        g.drawImage(img, snap(px - w / 2), snap(py - h / 2), w, h, null);
        g.dispose();
    }

    /** Lapisan udara (digambar setelah Juggernaut): kilatan, debu, percikan, batu. */
    void drawAir(Graphics2D g2, int cx, int cy, int ts) {
        if (!active()) return;
        if (age < 6) {                                                        // kilatan: tiga lapis, inti paling putih
            double a = 1 - age / 6.0;
            disc(g2, cx, cy, ts + age * 7, (ts + age * 7) * 3 / 5, rgba(255, 170, 70, 80 * a), null);
            disc(g2, cx, cy, ts * 2 / 3 + age * 5, ts * 2 / 5 + age * 3, rgba(255, 214, 120, 130 * a), null);
            disc(g2, cx, cy - PX * 2, ts / 3 + age * 2, ts / 5 + age, rgba(255, 250, 226, 220 * a), null);
        }
        if (age < 32) {
            double p = 1 - Math.pow(1 - age / 32.0, 2);
            double alpha = 0.82 * Math.min(1, (32 - age) / 18.0);
            for (int k = 0; k < PUFFS; k++) {
                int i = (PUFFS * 3 / 4 + (k % 2 == 0 ? k / 2 : PUFFS - (k + 1) / 2)) % PUFFS;   // yang di belakang digambar duluan
                double a = i * Math.PI * 2 / PUFFS;
                int px = cx + (int) (Math.cos(a) * (0.5 + p * 1.8) * power * ts);
                int py = cy + (int) (Math.sin(a) * (0.25 + p * 0.9) * power * ts) - age / 3;
                int r = (int) (ts * (0.14 + p * 0.22) * power * (i % 3 == 0 ? 1.2 : 1.0)) / PX;
                puff(g2, ball(false, r, i % 4), px, py, alpha);
                if (age < 10) puff(g2, ball(true, r, i % 4), px, py, alpha * (1 - age / 10.0));   // debu masih membara
            }
        }
        if (age < 22) {                                                       // percikan bara
            for (int i = 0; i < ROCKS; i++) {
                double a = rock[i][0] + 0.9, d = (0.4 + age * rock[i][1] * 1.7) * ts;
                double h = (age * rock[i][2] * 1.2 - 0.007 * age * age) * ts;
                int x = snap(cx + (int) (Math.cos(a) * d)), y = snap(cy + (int) (Math.sin(a) * d * 0.5 - h));
                g2.setColor(rgba(255, 110, 30, 110 - age * 5));
                g2.fillRect(x - PX, y - PX, PX * 3, PX * 3);
                g2.setColor(rgba(255, 230 - age * 6, 130 - age * 5, 255 - age * 9));
                g2.fillRect(x, y, PX, PX);
            }
        }
        double alpha = age < 55 ? 255 : 255.0 * (LIFE - age) / (LIFE - 55);
        for (double[] r : rock) {
            double airTime = 2 * r[2] / 0.012;                                // batu berhenti begitu jatuh
            double t = Math.min(age, airTime);
            double dist = 0.35 + r[1] * t, height = Math.max(0, r[2] * t - 0.006 * t * t);
            int px = snap(cx + (int) (Math.cos(r[0]) * dist * ts));
            int ground = snap(cy + (int) (Math.sin(r[0]) * dist * 0.5 * ts));
            int s = Math.max(2, (int) r[3] / PX) * PX, x = px - snap(s / 2), y = ground - snap((int) (height * ts)) - snap(s / 2);
            g2.setColor(rgba(20, 14, 10, alpha * 0.32));                      // bayangan di tanah
            g2.fillRect(x, ground + snap(s / 2) - PX, s, PX);
            g2.setColor(rgba(34, 26, 22, alpha));                             // garis tepi
            g2.fillRect(x, y - PX, s, s + PX * 2);
            g2.fillRect(x - PX, y, s + PX * 2, s);
            g2.setColor(rgba(112, 94, 76, alpha));                            // badan batu
            g2.fillRect(x, y, s, s);
            g2.setColor(rgba(70, 57, 48, alpha));                             // sisi bayangan
            g2.fillRect(x + s - PX, y, PX, s);
            g2.fillRect(x, y + s - PX, s, PX);
            g2.setColor(rgba(184, 162, 132, alpha));                          // sisi kena cahaya
            g2.fillRect(x, y, s - PX, PX);
            g2.setColor(rgba(226, 208, 174, alpha));
            g2.fillRect(x, y, PX, PX);
        }
    }
}
