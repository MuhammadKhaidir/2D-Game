package Gfx;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Kunang-kunang, serbuk sari, daun jatuh, bara api, hujan berlapis + cipratan, dan petir. */
final class Particles {

    static final int FIREFLY = 0, POLLEN = 1, LEAF = 2, EMBER = 3, SPLASH = 4;

    static final class P {
        int kind;
        float x, y, vx, vy, age, life, phase;
        float floor;   // daun berhenti di tanah
    }

    final List<P> list = new ArrayList<>(256);
    private final Random rnd = new Random();
    private final int[] count = new int[5];

    private static final int RAIN = 240;
    private final float[] rx = new float[RAIN], ry = new float[RAIN];
    private boolean rainReady = false;
    private float flash = 0, nextBolt = 7;

    void clear() { list.clear(); java.util.Arrays.fill(count, 0); flash = 0; }

    float random() { return rnd.nextFloat(); }

    P add(int kind, float x, float y, float vx, float vy, float life) {
        P p = new P();
        p.kind = kind; p.x = x; p.y = y; p.vx = vx; p.vy = vy; p.life = life;
        p.phase = rnd.nextFloat() * 6.28f;
        p.floor = Float.MAX_VALUE;
        list.add(p);
        count[kind]++;
        return p;
    }

    int count(int kind) { return count[kind]; }

    void update(float dt) {
        for (int i = list.size() - 1; i >= 0; i--) {
            P p = list.get(i);
            p.age += dt;
            if (p.age >= p.life) {
                count[p.kind]--;
                list.set(i, list.get(list.size() - 1));
                list.remove(list.size() - 1);
                continue;
            }
            float t = p.age * 2.2f + p.phase;
            if (p.kind == FIREFLY) {
                p.x += (p.vx + (float) Math.sin(t * 1.3f) * 18f) * dt;
                p.y += (p.vy + (float) Math.cos(t) * 14f) * dt;
            } else if (p.kind == LEAF) {
                if (p.y < p.floor) {
                    p.x += (p.vx + (float) Math.sin(t * 1.7f) * 30f) * dt;
                    p.y += p.vy * dt;
                }
            } else if (p.kind != SPLASH) {
                p.x += (p.vx + (float) Math.sin(t) * 6f) * dt;
                p.y += p.vy * dt;
            }
        }
    }

    /** Dipanggil dengan transform dunia aktif; (ox, oy) = selisih koordinat dunia dan layar pra-zoom. */
    void draw(Graphics2D g, float ox, float oy) {
        Composite old = g.getComposite();
        Stroke os = g.getStroke();
        g.setStroke(new BasicStroke(1f));
        for (P p : list) {
            float fade = Math.min(1f, Math.min(p.age * 2f, (p.life - p.age) * 2f));
            if (fade <= 0) continue;
            int x = Math.round(p.x - ox), y = Math.round(p.y - oy);
            switch (p.kind) {
                case FIREFLY: {
                    float blink = 0.55f + 0.45f * (float) Math.sin(p.age * 4f + p.phase);
                    alpha(g, fade * blink * 0.8f);
                    g.drawImage(SpriteCache.glow(0xB6FF62), x - 9, y - 9, 18, 18, null);
                    alpha(g, fade * blink);
                    g.setColor(new Color(244, 255, 200));
                    g.fillRect(x - 1, y - 1, 3, 3);
                    break;
                }
                case POLLEN:
                    alpha(g, fade * 0.55f);
                    g.setColor(new Color(255, 246, 196));
                    g.fillRect(x, y, 2, 2);
                    break;
                case LEAF: {
                    alpha(g, fade * 0.95f);
                    boolean wide = Math.sin(p.age * 6f + p.phase) > 0;
                    g.setColor(p.phase > 3.1f ? new Color(150, 176, 52) : new Color(204, 158, 50));
                    g.fillRect(x, y, wide ? 6 : 3, wide ? 3 : 5);
                    break;
                }
                case EMBER:
                    alpha(g, fade);
                    g.drawImage(SpriteCache.glow(0xFF9A30), x - 4, y - 4, 8, 8, null);
                    g.setColor(new Color(255, 222, 130));
                    g.fillRect(x, y, 2, 2);
                    break;
                default: {
                    float k = p.age / p.life;
                    alpha(g, (1f - k) * 0.55f);
                    g.setColor(new Color(205, 232, 255));
                    int w = 3 + (int) (k * 13);
                    g.drawOval(x - w / 2, y - w / 5, w, Math.max(1, w * 2 / 5));
                }
            }
        }
        g.setStroke(os);
        g.setComposite(old);
    }

    private static void alpha(Graphics2D g, float a) {
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a))));
    }

    /** Kilat sesekali saat hujan; hasil = tambahan terang 0..1. */
    float lightning(boolean storm, float dt) {
        flash = Math.max(0f, flash - dt * 2.6f);
        if (!storm) return flash;
        nextBolt -= dt;
        if (nextBolt <= 0) {
            flash = 1f;
            nextBolt = 6f + rnd.nextFloat() * 10f;
        }
        // dua kedipan
        return flash > 0.55f && flash < 0.75f ? 0.1f : flash;
    }

    /** Hujan tiga lapis kedalaman, koordinat layar. */
    void rain(Graphics2D g, int w, int h, float dt) {
        if (!rainReady) {
            for (int i = 0; i < RAIN; i++) { rx[i] = rnd.nextFloat() * w; ry[i] = rnd.nextFloat() * h; }
            rainReady = true;
        }
        Stroke os = g.getStroke();
        for (int layer = 0; layer < 3; layer++) {
            float speed = 420f + layer * 260f;
            int len = 8 + layer * 8;
            g.setColor(new Color(190, 215, 255, 55 + layer * 40));
            g.setStroke(new BasicStroke(layer == 2 ? 1.6f : 1f));
            for (int i = layer; i < RAIN; i += 3) {
                ry[i] += speed * dt;
                rx[i] -= speed * 0.18f * dt;
                if (ry[i] > h) { ry[i] -= h + len; rx[i] = rnd.nextFloat() * (w + 120); }
                if (rx[i] < -20) rx[i] += w + 40;
                g.drawLine((int) rx[i], (int) ry[i], (int) (rx[i] - len * 0.18f), (int) ry[i] + len);
            }
        }
        g.setStroke(os);
    }
}
