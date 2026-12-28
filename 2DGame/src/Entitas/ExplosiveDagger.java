package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;

import Main.GamePanel;

/**
 * Skill 1 Vex: pisau peledak. Melengkung sambil ngejar satu target, terus meledak waktu kena.
 * Damage cuma ke target itu; ledakannya murni visual (musuh di sekitarnya nggak kena apa-apa).
 * Kalau targetnya mati duluan, pisau tetap jatuh di posisi terakhirnya lalu meledak tanpa damage.
 */
final class ExplosiveDagger {

    private static final double SPEED = 11, ARC = 0.18;          // ARC: tinggi lengkungan per px jarak
    private static final int MAX_ARC = 56, BLAST_TICKS = 40;
    private static final double DAGGER_SCALE = 0.6;              // besar proyektil (pisau + ekor api)
    private static final int PIXEL = 4;                          // ukuran "piksel" efek biar senada pixel-art

    private final GamePanel gp;
    private final Entity target;
    private final int damage;
    private double x, y, goalX, goalY;                           // posisi di "tanah"; lengkungan cuma buat gambar
    private double lift, angle, travelled;
    private int age, blast = -1;                                 // blast >= 0: sudah meledak
    private final double[][] sparks = new double[26][4];         // sudut, kecepatan, ukuran, warna
    private final double[][] smoke = new double[12][4];          // dx, dy, radius, delay

    ExplosiveDagger(GamePanel gp, double x, double y, Entity target, int damage) {
        this.gp = gp;
        this.x = x;
        this.y = y;
        this.target = target;
        this.damage = damage;
        aim();
        angle = Math.atan2(goalY - y, goalX - x);
    }

    private void aim() {
        if (!RoyalWizard.isLive(target)) return;
        goalX = target.x + target.solidArea.x + target.solidArea.width / 2.0;
        goalY = target.y + target.solidArea.y + target.solidArea.height / 2.0;
    }

    /** @return false kalau efeknya sudah selesai dan boleh dibuang. */
    boolean update() {
        if (blast >= 0) return ++blast < BLAST_TICKS;
        aim();
        double dx = goalX - x, dy = goalY - y, d = Math.hypot(dx, dy);
        if (d <= SPEED || ++age > 100) {
            explode();
            return true;
        }
        x += dx / d * SPEED;
        y += dy / d * SPEED;
        travelled += SPEED;
        double total = travelled + d - SPEED;
        double newLift = Math.sin(Math.PI * travelled / total) * Math.min(MAX_ARC, total * ARC);
        angle = Math.atan2(dy / d * SPEED - (newLift - lift), dx / d * SPEED);
        lift = newLift;
        return true;
    }

    private void explode() {
        x = goalX;
        y = goalY;
        blast = 0;
        for (int i = 0; i < sparks.length; i++)
            sparks[i] = new double[] { Math.PI * 2 * (i + Math.random()) / sparks.length, 2 + Math.random() * 5,
                    1 + (int) (Math.random() * 2), (int) (Math.random() * 3) };
        for (int i = 0; i < smoke.length; i++)
            smoke[i] = new double[] { Math.random() * 40 - 20, Math.random() * 30 - 15,
                    10 + Math.random() * 10, (int) (Math.random() * 8) };
        gp.playSEAt((int) x, (int) y, "FireExplosion.wav");
        if (RoyalWizard.isLive(target)) {                                              // SATU target saja
            target.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.KNIFE);
            target.takeDamageFromGuardian(damage, null);
            if (target.life > 0 && !target.isDead) target.noRewardKill = false;
        }
    }

    void draw(Graphics2D g2) {
        double sx = x + gp.player.screenX - gp.player.x, sy = y + gp.player.screenY - gp.player.y;
        if (blast < 0) drawDagger(g2, sx, sy);
        else drawBlast(g2, (int) sx, (int) sy);
    }

    private void drawDagger(Graphics2D g2, double sx, double sy) {
        g2.setColor(new Color(0, 0, 0, 60));
        g2.fillOval((int) sx - 5, (int) sy + 8, 10, 4);                  // bayangan di tanah
        AffineTransform old = g2.getTransform();
        g2.translate(sx, sy - lift);
        g2.rotate(angle);
        g2.scale(DAGGER_SCALE, DAGGER_SCALE);
        for (int i = 1; i <= 6; i++) {                                   // ekor api
            g2.setColor(new Color(255, 200 - i * 24, 40, 220 - i * 30));
            int s = 10 - i;
            g2.fillRect(-14 - i * 7, -s / 2 + ((age + i) % 3 - 1) * 2, s, s);
        }
        g2.setColor(new Color(38, 26, 30));
        g2.fillRect(-15, -4, 30, 8);
        g2.setColor(new Color(122, 74, 40));
        g2.fillRect(-13, -2, 8, 4);                                      // gagang
        g2.setColor(new Color(201, 162, 74));
        g2.fillRect(-5, -7, 3, 14);                                      // pelindung
        g2.setColor(new Color(214, 224, 232));
        g2.fillRect(-2, -3, 15, 6);                                      // bilah
        g2.fillRect(13, -1, 4, 2);
        g2.setColor(new Color(200, 40, 40));
        g2.fillRect(1, -6, 8, 12);                                       // tabung peledak diikat di bilah
        g2.setColor(new Color(240, 210, 120));
        g2.fillRect(4, -6, 2, 12);
        g2.setColor(age % 6 < 3 ? Color.WHITE : new Color(255, 190, 40));
        g2.fillRect(-1, -10, 4, 4);                                      // percikan sumbu
        g2.setTransform(old);
    }

    private void drawBlast(Graphics2D g2, int sx, int sy) {
        Stroke oldStroke = g2.getStroke();
        double t = blast / (double) BLAST_TICKS;

        if (blast >= 6) {                                                // asap naik (di belakang api)
            for (double[] s : smoke) {
                double a = blast - 6 - s[3];
                if (a < 0) continue;
                int alpha = (int) (180 * Math.max(0, 1 - t));
                int tone = 60 + (int) s[3] * 6;
                g2.setColor(new Color(tone, tone - 6, tone - 8, alpha));
                blob(g2, sx + (int) (s[0] * (1 + a / 40)), sy + (int) (s[1] - a * 1.1), (int) (s[2] + a * 0.35));
            }
        }
        if (blast < 22) {                                                // bola api
            double grow = 1 - Math.pow(1 - Math.min(1, blast / 9.0), 3);
            int r = (int) (14 + 30 * grow), alpha = blast < 10 ? 255 : 255 * (22 - blast) / 12;
            g2.setColor(new Color(190, 45, 20, alpha));
            blob(g2, sx, sy - 4, r);
            g2.setColor(new Color(255, 130, 20, alpha));
            blob(g2, sx - 3, sy - 7, r * 7 / 10);
            g2.setColor(new Color(255, 220, 80, alpha));
            blob(g2, sx + 2, sy - 5, r * 4 / 10);
        }
        if (blast < 16) {                                                // cincin gelombang kejut
            int r = 16 + blast * 5;
            g2.setStroke(new BasicStroke(Math.max(1f, 6 - blast / 3f)));
            g2.setColor(new Color(255, 225, 160, 230 - blast * 14));
            g2.drawOval(sx - r, sy - r * 2 / 3, r * 2, r * 4 / 3);
        }
        if (blast < 5) {                                                 // kilatan putih
            g2.setColor(new Color(255, 245, 200, 230 - blast * 45));
            blob(g2, sx, sy - 4, 46 - blast * 3);
            g2.fillRect(sx - 70 + blast * 8, sy - 6, 140 - blast * 16, 4);
            g2.fillRect(sx - 2, sy - 62 + blast * 8, 4, 116 - blast * 16);
        }
        for (double[] p : sparks) {                                      // partikel terlempar + jatuh
            double dist = p[1] * blast * (1 - t * 0.4);
            int px = sx + (int) (Math.cos(p[0]) * dist);
            int py = sy - 4 + (int) (Math.sin(p[0]) * dist * 0.7 + 0.09 * blast * blast - blast * 1.2);
            int alpha = (int) (255 * (1 - t));
            g2.setColor(p[3] == 0 ? new Color(255, 230, 90, alpha)
                    : p[3] == 1 ? new Color(255, 110, 30, alpha) : new Color(60, 44, 40, alpha));
            int size = (int) p[2] * PIXEL;
            g2.fillRect(px - size / 2, py - size / 2, size, size);
        }
        g2.setStroke(oldStroke);
    }

    /** Lingkaran bergerigi piksel. */
    private static void blob(Graphics2D g2, int cx, int cy, int r) {
        for (int y = -r; y < r; y += PIXEL) {
            double mid = y + PIXEL / 2.0;
            int w = (int) (Math.sqrt(Math.max(0, r * r - mid * mid)) / PIXEL) * PIXEL;
            g2.fillRect(cx - w, cy + y, w * 2, PIXEL);
        }
    }
}
