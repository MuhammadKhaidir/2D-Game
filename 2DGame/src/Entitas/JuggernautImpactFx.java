package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.util.Random;

/**
 * Efek hantaman Juggernaut waktu mendarat: kilatan, gelombang kejut, tanah retak, batu terlempar, dan debu.
 * Posisinya dikunci di titik mendarat (koordinat dunia), jadi nggak ikut jalan kalau dia sudah pindah.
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

    /** Lapisan tanah (digambar sebelum semua karakter). (cx, cy) = titik mendarat di layar. */
    void drawGround(Graphics2D g2, int cx, int cy, int ts, double radiusTiles) {
        if (!active()) return;
        Stroke old = g2.getStroke();
        float fade = age < 45 ? 1f : (LIFE - age) / (float) (LIFE - 45);

        g2.setColor(new Color(35, 24, 16, (int) (120 * fade)));               // kawah
        g2.fillOval(cx - ts * 3 / 4, cy - ts / 3, ts * 3 / 2, ts * 2 / 3);

        int shown = Math.min(SEGMENTS, age + 1);                              // retakan menjalar cepat
        for (int i = 0; i < CRACKS; i++) {
            for (int p = 0; p < Math.min(shown, i % 2 == 0 ? SEGMENTS : SEGMENTS - 2); p++) {
                int x1 = cx + (int) (crack[i][p][0] * ts), y1 = cy + (int) (crack[i][p][1] * ts);
                int x2 = cx + (int) (crack[i][p + 1][0] * ts), y2 = cy + (int) (crack[i][p + 1][1] * ts);
                g2.setStroke(new BasicStroke(p < 2 ? 3f : p < 4 ? 2f : 1f));
                g2.setColor(new Color(58, 38, 24, (int) (215 * fade)));
                g2.drawLine(x1, y1, x2, y2);
                if (age < 30 && p < 3) {                                      // bara emas di dalam retakan
                    g2.setStroke(new BasicStroke(1f));
                    g2.setColor(new Color(255, 180, 40, 250 - age * 8));
                    g2.drawLine(x1, y1, x2, y2);
                }
                if (p == 2) {                                                 // cabang kecil
                    g2.setStroke(new BasicStroke(1f));
                    g2.setColor(new Color(58, 38, 24, (int) (190 * fade)));
                    g2.drawLine(x1, y1, x1 + (x2 - x1) / 2 + (y2 - y1), y1 + (y2 - y1) / 2 - (x2 - x1) / 2);
                }
            }
        }

        for (int ring = 0; ring < 2; ring++) {                                // dua gelombang kejut
            int a = age - ring * 5;
            if (a < 0 || a >= 18) continue;
            double p = 1 - Math.pow(1 - a / 18.0, 2);
            int rx = (int) (p * radiusTiles * ts), ry = rx / 2, alpha = 255 - a * 12;
            g2.setStroke(new BasicStroke(12 - a / 2f));                       // tepi gelap biar kelihatan di lantai terang
            g2.setColor(new Color(90, 55, 20, alpha / 2));
            g2.drawOval(cx - rx, cy - ry, rx * 2, ry * 2);
            g2.setStroke(new BasicStroke(7 - a / 3f));
            g2.setColor(ring == 0 ? new Color(255, 196, 50, alpha) : new Color(255, 255, 255, alpha));
            g2.drawOval(cx - rx, cy - ry, rx * 2, ry * 2);
        }
        g2.setStroke(old);
    }

    /** Lapisan udara (digambar setelah Juggernaut): kilatan, debu, batu. */
    void drawAir(Graphics2D g2, int cx, int cy, int ts) {
        if (!active()) return;
        if (age < 6) {
            for (int i = 3; i >= 1; i--) {
                int r = ts * i / 2 + age * 6;
                g2.setColor(new Color(255, 240, 190, Math.max(0, 75 - age * 12)));
                g2.fillOval(cx - r, cy - r * 2 / 3, r * 2, r * 4 / 3);
            }
        }
        if (age < 32) {
            double p = 1 - Math.pow(1 - age / 32.0, 2);
            for (int i = 0; i < PUFFS; i++) {
                double a = i * Math.PI * 2 / PUFFS;
                int px = cx + (int) (Math.cos(a) * (0.5 + p * 1.8) * power * ts);
                int py = cy + (int) (Math.sin(a) * (0.25 + p * 0.9) * power * ts) - age / 3;
                int r = (int) (ts * (0.14 + p * 0.22) * power);
                g2.setColor(new Color(176, 154, 122, 170 - age * 5));
                g2.fillOval(px - r, py - r * 3 / 4, r * 2, r * 3 / 2);
            }
        }
        int alpha = age < 55 ? 255 : 255 * (LIFE - age) / (LIFE - 55);
        for (double[] r : rock) {
            double airTime = 2 * r[2] / 0.012;                                // batu berhenti begitu jatuh
            double t = Math.min(age, airTime);
            double dist = 0.35 + r[1] * t, height = r[2] * t - 0.006 * t * t;
            int px = cx + (int) (Math.cos(r[0]) * dist * ts);
            int py = cy + (int) (Math.sin(r[0]) * dist * 0.5 * ts - height * ts);
            int s = (int) r[3];
            g2.setColor(new Color(58, 46, 36, alpha));
            g2.fillRect(px - s / 2, py - s / 2, s, s);
            g2.setColor(new Color(138, 116, 92, alpha));
            g2.fillRect(px - s / 2, py - s / 2, s, Math.max(1, s / 3));
        }
    }
}
