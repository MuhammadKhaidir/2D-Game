package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;

/**
 * Skill Meteor punya Eldrin ({@link RoyalWizard}): lingkaran sihir muncul di tanah selagi dia merapal, meteor jatuh dari
 * langit, meledak, lalu kawahnya terbakar beberapa detik. Kelas ini cuma urus waktu + gambar; damage diurus RoyalWizard
 * (lihat tick()). 1 tick = 1/40 detik.
 */
class MeteorFx {

    static final int RADIUS = 150;              // radius ledakan & kawah (px)
    static final int CHARGE_TICKS = 50;         // lama merapal sebelum meteor muncul di langit
    static final int FALL_TICKS = 28;           // lama jatuh
    static final int BURN_TICKS = 160;          // lama kawah terbakar (4 detik)
    static final int BURN_EVERY = 20;           // damage kawah tiap segini tick
    private static final int FADE_TICKS = 40;
    private static final int SHAKE_TICKS = 24;
    private static final float SHAKE_POWER = 15f;
    private static final float FROM_X = 150f, FROM_Y = -380f;    // titik muncul meteor, relatif ke sasaran

    /** Kejadian yang harus ditindaklanjuti pemiliknya di tick ini. */
    enum Event { NONE, IMPACT, BURN }
    private enum Phase { IDLE, CHARGE, FALL, BURN, FADE }

    private final GamePanel gp;
    private final Random rnd = new Random();
    private Phase phase = Phase.IDLE;
    private int t = 0, shakeT = 0, clock = 0;
    float tx, ty;                               // sasaran (dunia)

    private static final class P {
        float x, y, vx, vy, size, grav;
        int life, max, kind;                    // 0 = api, 1 = asap, 2 = bongkahan batu
    }
    private final List<P> parts = new ArrayList<>();

    MeteorFx(GamePanel gp) { this.gp = gp; }

    boolean active() { return phase != Phase.IDLE || !parts.isEmpty(); }

    void start(float x, float y) {
        tx = x;
        ty = y;
        phase = Phase.CHARGE;
        t = 0;
    }

    /** Sasaran boleh digeser selagi masih awal merapal. */
    void aim(float x, float y) {
        if (phase == Phase.CHARGE && t < CHARGE_TICKS / 2) { tx = x; ty = y; }
    }

    /** Perapalnya mati sebelum meteornya muncul: batal. Yang sudah jatuh tetap jalan. */
    void cancelCharge() {
        if (phase == Phase.CHARGE) phase = Phase.IDLE;
    }

    Event tick() {
        clock++;
        if (shakeT > 0) shakeT--;
        for (int i = parts.size() - 1; i >= 0; i--) {
            P p = parts.get(i);
            p.x += p.vx;
            p.y += p.vy;
            p.vy += p.grav;
            p.vx *= 0.96f;
            if (--p.life <= 0) parts.remove(i);
        }
        if (phase == Phase.IDLE) return Event.NONE;
        t++;
        switch (phase) {
            case CHARGE:
                if (t >= CHARGE_TICKS) { phase = Phase.FALL; t = 0; }
                break;
            case FALL: {
                float k = fall();
                for (int i = 0; i < 6; i++) {
                    add(mx(k) + rnd.nextInt(30) - 15, my(k) + rnd.nextInt(30) - 15, 1.5f + rnd.nextFloat() * 2f,
                            -2.5f - rnd.nextFloat() * 2f, 7f + rnd.nextFloat() * 9f, 0f, 12 + rnd.nextInt(10), i == 0 ? 1 : 0);
                }
                if (t >= FALL_TICKS) {
                    phase = Phase.BURN;
                    t = 0;
                    shakeT = SHAKE_TICKS;
                    burst();
                    return Event.IMPACT;
                }
                break;
            }
            case BURN:
                for (int i = 0; i < 3; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * RADIUS * 0.8;
                    add(tx + (float) (Math.cos(a) * r), ty + (float) (Math.sin(a) * r * 0.7), 0f,
                            -0.8f - rnd.nextFloat(), 4f + rnd.nextFloat() * 6f, 0f, 14 + rnd.nextInt(12), rnd.nextInt(5) == 0 ? 1 : 0);
                }
                if (t >= BURN_TICKS) { phase = Phase.FADE; t = 0; }
                else if (t % BURN_EVERY == 0) return Event.BURN;
                break;
            case FADE:
                if (t >= FADE_TICKS) phase = Phase.IDLE;
                break;
            default:
                break;
        }
        return Event.NONE;
    }

    private void burst() {
        for (int i = 0; i < 90; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float s = 2f + rnd.nextFloat() * 8f;
            add(tx, ty, (float) Math.cos(a) * s, (float) Math.sin(a) * s * 0.7f, 6f + rnd.nextFloat() * 10f, 0f, 18 + rnd.nextInt(18), 0);
        }
        for (int i = 0; i < 30; i++) {
            add(tx + rnd.nextInt(120) - 60, ty + rnd.nextInt(60) - 30, rnd.nextFloat() * 3f - 1.5f, -1f - rnd.nextFloat() * 2.5f,
                    14f + rnd.nextFloat() * 16f, 0f, 35 + rnd.nextInt(25), 1);
        }
        for (int i = 0; i < 28; i++) {
            add(tx, ty, rnd.nextFloat() * 12f - 6f, -4f - rnd.nextFloat() * 8f, 4f + rnd.nextFloat() * 7f, 0.55f, 30 + rnd.nextInt(14), 2);
        }
    }

    private void add(float x, float y, float vx, float vy, float size, float grav, int life, int kind) {
        if (parts.size() >= 420) return;
        P p = new P();
        p.x = x; p.y = y; p.vx = vx; p.vy = vy; p.size = size; p.grav = grav; p.kind = kind;
        p.life = p.max = life;
        parts.add(p);
    }

    private float fall() { float k = Math.min(1f, t / (float) FALL_TICKS); return k * k; }   // makin cepat
    private float mx(float k) { return tx + FROM_X * (1f - k); }
    private float my(float k) { return ty + FROM_Y * (1f - k); }
    private float sx(float wx) { return wx - gp.player.x + gp.player.screenX; }
    private float sy(float wy) { return wy - gp.player.y + gp.player.screenY; }

    float shake() {
        if (shakeT <= 0 || Math.abs(tx - gp.player.x) > gp.screenWidth || Math.abs(ty - gp.player.y) > gp.screenHeight) return 0f;
        return SHAKE_POWER * shakeT / SHAKE_TICKS;
    }

    // =====================================================================  gambar

    /** Di tanah, di bawah semua karakter: lingkaran sihir, bayangan meteor, kawah. */
    void drawGround(Graphics2D g2) {
        if (phase == Phase.IDLE) return;
        float cx = sx(tx), cy = sy(ty), rx = RADIUS, ry = RADIUS * 0.72f;
        Stroke old = g2.getStroke();

        if (phase == Phase.CHARGE || phase == Phase.FALL) {
            float grow = phase == Phase.CHARGE ? Math.min(1f, t / (float) (CHARGE_TICKS * 0.6f)) : 1f;
            float pulse = 0.75f + 0.25f * (float) Math.sin(clock * 0.35);
            ring(g2, cx, cy, rx * grow, ry * grow, new Color(255, 80, 20, (int) (55 * pulse)), true);
            g2.setStroke(new BasicStroke(3f));
            ring(g2, cx, cy, rx * grow, ry * grow, new Color(255, 150, 40, (int) (230 * pulse)), false);
            ring(g2, cx, cy, rx * grow * 0.66f, ry * grow * 0.66f, new Color(255, 205, 90, 180), false);
            for (int i = 0; i < 3; i++) {           // dua segitiga / rune berputar
                double a = clock * 0.04 + i * Math.PI * 2 / 3, b = a + Math.PI * 2 / 3;
                for (int s = -1; s <= 1; s += 2) {
                    g2.drawLine((int) (cx + s * Math.cos(a) * rx * grow * 0.66), (int) (cy + s * Math.sin(a) * ry * grow * 0.66),
                                (int) (cx + s * Math.cos(b) * rx * grow * 0.66), (int) (cy + s * Math.sin(b) * ry * grow * 0.66));
                }
            }
            if (phase == Phase.FALL) {
                float k = fall();
                ring(g2, cx, cy, 70f * k + 10f, 44f * k + 6f, new Color(0, 0, 0, (int) (60 + 110 * k)), true);
            }
        } else {
            float a = phase == Phase.FADE ? 1f - t / (float) FADE_TICKS : 1f;
            ring(g2, cx, cy, rx * 0.85f, ry * 0.85f, new Color(30, 14, 8, (int) (170 * a)), true);
            ring(g2, cx, cy, rx * 0.45f, ry * 0.45f, new Color(12, 5, 3, (int) (200 * a)), true);
            glow(g2, cx, cy, rx * 0.8f, new Color(255, 100, 20), (0.35f + 0.12f * (float) Math.sin(clock * 0.3)) * a);
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(255, 150, 40, (int) (220 * a)));
            Random crack = new Random(7);           // retakan: bentuknya tetap tiap frame
            for (int i = 0; i < 11; i++) {
                double ang = i * Math.PI * 2 / 11 + crack.nextDouble() * 0.4;
                float px = cx, py = cy;
                for (int s = 1; s <= 3; s++) {
                    double aa = ang + crack.nextDouble() * 0.6 - 0.3;
                    float nx = cx + (float) Math.cos(aa) * rx * 0.3f * s, ny = cy + (float) Math.sin(aa) * ry * 0.3f * s;
                    g2.drawLine((int) px, (int) py, (int) nx, (int) ny);
                    px = nx;
                    py = ny;
                }
            }
            if (phase == Phase.BURN && t < 16) {    // gelombang kejut
                float k = t / 16f;
                g2.setStroke(new BasicStroke(10f * (1f - k) + 1f));
                ring(g2, cx, cy, rx * (0.3f + 1.1f * k), ry * (0.3f + 1.1f * k), new Color(255, 225, 150, (int) (240 * (1f - k))), false);
            }
        }
        g2.setStroke(old);
    }

    /** Di atas semua: bola tenaga di atas kepala perapal, meteor, partikel, kilatan. */
    void drawSky(Graphics2D g2, float casterX, float casterY) {
        if (!active()) return;
        if (phase == Phase.CHARGE) {
            float k = t / (float) CHARGE_TICKS;
            float ox = sx(casterX), oy = sy(casterY) - 62;
            glow(g2, ox, oy, 14f + 26f * k, new Color(255, 120, 30), 0.85f);
            glow(g2, ox, oy, 6f + 10f * k, new Color(255, 245, 200), 1f);
        }
        for (P p : parts) {
            float age = 1f - p.life / (float) p.max;
            float x = sx(p.x), y = sy(p.y), r = p.size * (p.kind == 1 ? 0.6f + age : 1f - 0.6f * age);
            if (p.kind == 2) g2.setColor(new Color(75, 45, 32, age > 0.75f ? (int) (255 * (1f - age) * 4) : 255));
            else if (p.kind == 1) g2.setColor(new Color(55, 46, 46, (int) (140 * (1f - age))));
            else g2.setColor(new Color(255, (int) (230 - 190 * age), (int) (110 - 100 * age), (int) (245 * (1f - age * age))));
            g2.fill(new Ellipse2D.Float(x - r / 2, y - r / 2, r, r));
        }
        if (phase == Phase.FALL) {
            float k = fall(), x = sx(mx(k)), y = sy(my(k));
            glow(g2, x, y, 95f, new Color(255, 110, 20), 0.75f);
            glow(g2, x, y, 55f, new Color(255, 210, 80), 0.9f);
            double spin = clock * 0.22;
            float[] bumps = { 1f, 0.82f, 1.08f, 0.9f, 1.02f, 0.78f, 1f, 0.92f, 1.1f, 0.85f };
            Path2D.Float rock = new Path2D.Float();
            for (int i = 0; i < bumps.length; i++) {
                double a = spin + i * Math.PI * 2 / bumps.length;
                float px = x + (float) Math.cos(a) * 30f * bumps[i], py = y + (float) Math.sin(a) * 30f * bumps[i];
                if (i == 0) rock.moveTo(px, py); else rock.lineTo(px, py);
            }
            rock.closePath();
            g2.setColor(new Color(78, 40, 28));
            g2.fill(rock);
            Stroke old = g2.getStroke();
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(255, 170, 40));
            g2.draw(rock);
            for (int i = 0; i < 4; i++) {
                double a = spin + i * 1.7;
                g2.drawLine((int) x, (int) y, (int) (x + Math.cos(a) * 20), (int) (y + Math.sin(a) * 20));
            }
            g2.setStroke(old);
        }
        if (phase == Phase.BURN && t < 12) {
            glow(g2, sx(tx), sy(ty), RADIUS * 1.6f, new Color(255, 240, 200), 0.95f * (1f - t / 12f));
        }
    }

    private void ring(Graphics2D g2, float cx, float cy, float rx, float ry, Color c, boolean fill) {
        g2.setColor(c);
        Ellipse2D.Float e = new Ellipse2D.Float(cx - rx, cy - ry, rx * 2, ry * 2);
        if (fill) g2.fill(e); else g2.draw(e);
    }

    private void glow(Graphics2D g2, float x, float y, float r, Color c, float alpha) {
        if (r < 1f || alpha <= 0f) return;
        Paint old = g2.getPaint();
        int al = Math.max(0, Math.min(255, (int) (alpha * 255)));
        g2.setPaint(new RadialGradientPaint(x, y, r, new float[] { 0f, 1f },
                new Color[] { new Color(c.getRed(), c.getGreen(), c.getBlue(), al),
                              new Color(c.getRed(), c.getGreen(), c.getBlue(), 0) },
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g2.fill(new Ellipse2D.Float(x - r, y - r, r * 2, r * 2));
        g2.setPaint(old);
    }
}
