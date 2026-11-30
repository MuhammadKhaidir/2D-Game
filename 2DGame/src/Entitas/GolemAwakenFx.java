package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

import static Entitas.TransformFx.alpha;
import static Entitas.TransformFx.clamp;
import static Entitas.TransformFx.flash;
import static Entitas.TransformFx.frac;
import static Entitas.TransformFx.glowOval;
import static Entitas.TransformFx.rnd;
import static Entitas.TransformFx.rock;

/**
 * Efek kebangkitan GOLEMITE+ (Golem). Sprite Golem-nya tetap animasi bawaan; kelas ini menambah suasananya.
 *
 * Masuk (2 detik): langit menggelap, tanah retak menyala lava, lingkaran rune, batu melayang berputar,
 * petir menyambar tiga kali, lalu semua batu menghantam badan: petir raksasa, kilatan, duri batu mencuat,
 * gelombang kejut, mata menyala, aura api, dan gelombang raungan.
 * Keluar (1,5 detik): badan rontok jadi bongkahan, debu dan uap mengepul, bara tanah padam.
 *
 * "cx, gy" = titik tanah di bawah kaki tempat transformasi dimulai (tidak ikut bergeser kalau player jalan).
 * "sx, sy" = posisi layar player sekarang; aura, api, raungan, dan mata menempel di badan.
 */
final class GolemAwakenFx {

    static final int INTO_TICKS = 80, OUT_TICKS = 60;
    /** Tick hentakan utama (pas frame Golem sudah utuh). Harus cocok dengan golem_in.wav (0,85 detik). */
    static final int SLAM = 34;

    private static final int[] STRIKES = {8, 18, 28};

    private GolemAwakenFx() { }

    // ============================================================= kamera & cahaya

    static float shake(boolean into, int t) {
        if (!into) {
            float v = 2.8f * clamp(1 - t / 46f);
            if (t >= 30) v += 2.2f * (float) Math.exp(-(t - 30) / 4.0) * clamp((OUT_TICKS - t) / 8f);
            return v;
        }
        if (t < SLAM) {
            float v = 0.6f + 1.8f * t / SLAM;
            for (int s : STRIKES) if (t >= s) v += 2.6f * (float) Math.exp(-(t - s) / 2.0);
            return v;
        }
        float v = 7.5f * (float) Math.exp(-(t - SLAM) / 6.5);
        if (t >= 40) v += 1.6f * clamp((66 - t) / 14f);        // getaran raungan
        return v * clamp((INTO_TICKS - t) / 12f);
    }

    /** Zoom sentakan sesaat waktu hentakan (0.06 = 6%). */
    static float punch(boolean into, int t) {
        if (!into || t < SLAM || t >= SLAM + 14) return 0;
        float k = 1 - (t - SLAM) / 14f;
        return 0.07f * k * k;
    }

    static int lightColor(boolean into, int t) {
        if (into && t >= SLAM && t < SLAM + 5) return 0xFFF0D0;
        return 0xFF6A20;
    }

    static float lightPower(boolean into, int t) {
        if (!into) return 0.8f * clamp(1 - t / (float) OUT_TICKS);
        if (t < SLAM) {
            float v = 0.25f + 0.5f * t / SLAM;
            for (int s : STRIKES) if (t >= s) v += 0.9f * clamp(1 - (t - s) / 6f);
            return v;
        }
        return (0.55f + 1.1f * (float) Math.exp(-(t - SLAM) / 8.0)) * clamp((INTO_TICKS - t) / 20f);
    }

    // ============================================================= lapisan tanah (belakang badan)

    static void back(Graphics2D g, int cx, int gy, boolean into, int t, int sx, int sy) {
        float ground = into ? clamp(t / 10f) * clamp((INTO_TICKS - t) / 20f) : clamp((OUT_TICKS - t) / 26f);
        glowOval(g, cx, gy, 92, 40, 0x120502, 0.85f * ground);
        if (into) {
            if (t >= SLAM - 4) {   // aura merah gelap di belakang badan
                float a = clamp((t - SLAM + 4) / 6f) * clamp((INTO_TICKS - t) / 22f);
                float pulse = 1 + 0.08f * (float) Math.sin(t * 0.9);
                flash(g, sx + 21, sy + 16, (int) (78 * pulse), 0x9A1400, 0.7f * a);
            }
        }
        cracks(g, cx, gy, growth(into, t), ground, false);
        if (into) {
            if (t < SLAM) {
                orbit(g, cx, gy, t, false);
            } else {
                spikes(g, cx, gy, t, false);
                burst(g, cx, gy, t, false);
            }
        }
    }

    // ============================================================= benda padat di depan badan

    static void front(Graphics2D g, int cx, int gy, boolean into, int t) {
        if (into) {
            if (t < SLAM) {
                orbit(g, cx, gy, t, true);
            } else {
                spikes(g, cx, gy, t, true);
                burst(g, cx, gy, t, true);
            }
        } else {
            crumble(g, cx, gy, t);
        }
    }

    /** Debu dan kerikil sisa hentakan, separuh di belakang badan dan separuh di depan. */
    private static void burst(Graphics2D g, int cx, int gy, int t, boolean frontSide) {
        dust(g, cx, gy, t - SLAM, 24, 124, 0.6f * clamp(1 - (t - SLAM) / 32f), frontSide);
        debris(g, cx, gy, t - SLAM, clamp((INTO_TICKS - t) / 12f), frontSide);
    }

    /** Batu-batu terangkat dari tanah, mengorbit makin cepat, lalu tersedot menghantam badan. */
    private static void orbit(Graphics2D g, int cx, int gy, int t, boolean frontSide) {
        for (int i = 0; i < 24; i++) {
            float delay = rnd(i, 101) * 14;
            float k = clamp((t - delay) / (SLAM - delay));
            if (k <= 0) continue;
            double ang = rnd(i, 102) * Math.PI * 2 + t * 0.07 + k * k * 3.2;
            if ((Math.sin(ang) >= 0) != frontSide) continue;
            float radius = 56 + rnd(i, 103) * 44;
            float rise = 1 - (1 - clamp(k * 1.5f)) * (1 - clamp(k * 1.5f));
            float x = cx + (float) Math.cos(ang) * radius;
            float y = gy + (float) Math.sin(ang) * radius * 0.38f - rise * (10 + rnd(i, 104) * 82)
                    + (float) Math.sin(t * 0.35 + i) * 3;
            float pull = clamp((t - (SLAM - 7)) / 7f);
            pull *= pull;
            x += (cx - x) * pull;
            y += (gy - 46 - y) * pull;
            rock(g, x, y, 3f + rnd(i, 105) * (i % 5 == 0 ? 11 : 6), i, clamp(k * 6));
        }
    }

    /** Duri batu mencuat melingkar saat hentakan, lalu tenggelam lagi. */
    private static void spikes(Graphics2D g, int cx, int gy, int t, boolean frontSide) {
        int since = t - SLAM;
        float sink = clamp((t - 62) / 16f);
        for (int i = 0; i < 13; i++) {
            double ang = i * Math.PI * 2 / 13 + rnd(i, 110) * 0.3 + 0.2;
            double side = Math.sin(ang);
            if ((side >= 0) != frontSide) continue;
            float k = clamp((since - rnd(i, 111) * 3) / 4f);
            if (k <= 0) continue;
            float pop = k < 1 ? k * 1.2f : 1 + 0.2f * clamp(1 - (since - 4) / 4f);
            float radius = 80 + rnd(i, 112) * 30;
            float bx = cx + (float) Math.cos(ang) * radius;
            float by = gy + (float) side * radius * 0.42f;
            float h = (28 + rnd(i, 113) * 40) * pop * (1 - sink) * (side > 0.4 ? 0.45f : 1f);
            if (h < 2) continue;
            float w = 7 + rnd(i, 114) * 8;
            float lean = (float) Math.cos(ang) * h * 0.38f;
            spike(g, bx, by, w, h, lean, 1 - sink * 0.6f);
            spike(g, bx + w * 0.9f, by + 3, w * 0.55f, h * 0.5f, lean * 0.8f, 1 - sink * 0.6f);
        }
    }

    private static void spike(Graphics2D g, float x, float y, float w, float h, float lean, float a) {
        alpha(g, a);
        Path2D.Float edge = new Path2D.Float();
        edge.moveTo(x - w - 2, y + 2);
        edge.lineTo(x - w * 0.45f + lean * 0.5f, y - h * 0.55f);
        edge.lineTo(x + lean, y - h - 3);
        edge.lineTo(x + w * 0.65f + lean * 0.45f, y - h * 0.45f);
        edge.lineTo(x + w + 2, y + 2);
        edge.lineTo(x, y + w * 0.45f + 2);
        edge.closePath();
        g.setColor(new Color(0x0C0606));
        g.fill(edge);
        Path2D.Float left = new Path2D.Float();
        left.moveTo(x - w, y);
        left.lineTo(x - w * 0.4f + lean * 0.5f, y - h * 0.54f);
        left.lineTo(x + lean, y - h);
        left.lineTo(x, y + w * 0.4f);
        left.closePath();
        g.setColor(new Color(0x4C3E3A));
        g.fill(left);
        Path2D.Float right = new Path2D.Float();
        right.moveTo(x + w, y);
        right.lineTo(x + w * 0.58f + lean * 0.45f, y - h * 0.45f);
        right.lineTo(x + lean, y - h);
        right.lineTo(x, y + w * 0.4f);
        right.closePath();
        g.setColor(new Color(0x241A1A));
        g.fill(right);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0xFF6A10));
        g.drawLine(Math.round(x), Math.round(y + w * 0.35f), Math.round(x + lean * 0.3f - 2), Math.round(y - h * 0.34f));
        g.drawLine(Math.round(x + lean * 0.3f - 2), Math.round(y - h * 0.34f),
                Math.round(x + lean * 0.5f + 1), Math.round(y - h * 0.5f));
    }

    private static void debris(Graphics2D g, int cx, int gy, int since, float a, boolean frontSide) {
        for (int i = 0; i < 38; i++) {
            double ang = rnd(i, 120) * Math.PI * 2;
            if ((Math.sin(ang) >= 0) != frontSide) continue;
            float speed = 2.2f + rnd(i, 121) * 4.8f;
            float travel = (float) (1 - Math.exp(-since / 9.0)) * 9;
            float z0 = 14 + rnd(i, 122) * 60, up = 1.4f + rnd(i, 123) * 4.0f;
            float z = z0 + up * since - 0.28f * since * since;
            if (z < 0) {   // memantul sekali
                float landed = (up + (float) Math.sqrt(up * up + 1.12f * z0)) / 0.56f;
                float s = since - landed;
                z = Math.max(0, 1.8f * s - 0.28f * s * s);
            }
            float d = 8 + speed * travel;
            rock(g, cx + (float) Math.cos(ang) * d, gy + (float) Math.sin(ang) * d * 0.4f - z,
                    2f + rnd(i, 124) * (i % 7 == 0 ? 8 : 4), i + 40, a);
        }
    }

    private static void dust(Graphics2D g, int cx, int gy, int since, int puffs, int reach, float a, boolean frontSide) {
        if (since < 0 || a <= 0.01f) return;
        for (int i = 0; i < puffs; i++) {
            double ang = i * Math.PI * 2 / puffs + rnd(i, 130) * 0.4;
            if ((Math.sin(ang) >= 0.25) != frontSide) continue;
            float travel = (float) (1 - Math.exp(-since / 8.0)) * (reach * (0.6f + rnd(i, 131) * 0.4f));
            int d = (int) (16 + rnd(i, 132) * 14 + since * 0.8f);
            int x = cx + (int) (Math.cos(ang) * travel);
            int y = gy + (int) (Math.sin(ang) * travel * 0.4f - since * 0.35f);
            alpha(g, a * 0.75f);
            g.setColor(new Color(i % 2 == 0 ? 0xB89C7C : 0x8C7662));
            g.fillOval(x - d / 2, y - d / 3, d, d * 2 / 3);
            alpha(g, a * 0.45f);
            g.setColor(new Color(0xDCC8A8));
            g.fillOval(x - d / 3, y - d / 3, d * 2 / 3, d / 3);
        }
    }

    /** Keluar dari wujud Golem: bongkahan rontok dari badan, menumpuk, lalu hilang bersama debu. */
    private static void crumble(Graphics2D g, int cx, int gy, int t) {
        float fade = clamp((OUT_TICKS - t) / 14f);
        for (int i = 0; i < 34; i++) {
            float s = t - rnd(i, 140) * 28;
            if (s < 0) continue;
            float side = rnd(i, 141) - 0.5f;
            float height = 14 + rnd(i, 142) * 70;
            float z = height + 0.8f * rnd(i, 143) * s - 0.24f * s * s;
            float fall = (float) Math.sqrt(height / 0.24f);
            if (z < 0) {
                float b = s - fall - rnd(i, 143) * 2;
                z = Math.max(0, 1.6f * b - 0.24f * b * b);
            }
            float drift = Math.min(s, fall + 5) * side * 2.6f;
            float x = cx + side * 58 + drift;
            float floor = (rnd(i, 144) - 0.45f) * 26;
            rock(g, x, gy + floor - z, 3f + rnd(i, 145) * (i % 6 == 0 ? 9 : 5), i + 60, fade);
        }
        float haze = 0.55f * clamp((t - 14) / 6f) * clamp((OUT_TICKS - t) / 24f);
        dust(g, cx, gy, t - 14, 16, 74, haze, true);
        dust(g, cx, gy, t - 14, 16, 74, haze, false);
        for (int i = 0; i < 14; i++) {   // uap panas
            float k = clamp((t - rnd(i, 150) * 24) / 30f);
            if (k <= 0 || k >= 1) continue;
            int d = (int) (8 + k * 22);
            int x = cx + (int) ((rnd(i, 151) - 0.5f) * 56 + Math.sin(k * 5 + i) * 5);
            int y = gy - 12 - (int) (rnd(i, 152) * 40 + k * 56);
            alpha(g, 0.35f * (1 - k) * clamp(k * 5));
            g.setColor(new Color(0xE8E0D8));
            g.fillOval(x - d / 2, y - d / 2, d, d);
        }
    }

    // ============================================================= retakan lava

    private static float growth(boolean into, int t) {
        if (!into) return 0.75f;
        if (t >= SLAM) return 1f + 0.18f * clamp((t - SLAM) / 4f);
        float v = 0.2f * clamp(t / 6f);
        for (int s : STRIKES) v += 0.17f * clamp((t - s) / 4f);   // retakan menjalar tiap petir menyambar
        return v;
    }

    private static void cracks(Graphics2D g, int cx, int gy, float grow, float a, boolean light) {
        if (a <= 0.01f || grow <= 0.02f) return;
        for (int i = 0; i < 13; i++) {
            double ang = i * Math.PI * 2 / 13 + rnd(i, 160) * 0.4;
            float len = (62 + rnd(i, 161) * 62) * grow;
            Polygon line = branch(cx, gy, ang, len, i, 7);
            crackLine(g, line, a, light, 6.5f);
            if (i % 2 == 0) {   // cabang
                int bx = line.xpoints[3], by = line.ypoints[3];
                crackLine(g, branch(bx, by, ang + (i % 4 == 0 ? 0.8 : -0.8), len * 0.4f, i + 31, 4), a, light, 4f);
            }
        }
    }

    private static Polygon branch(int x, int y, double ang, float len, int seed, int steps) {
        Polygon line = new Polygon();
        for (int s = 0; s <= steps; s++) {
            float k = s / (float) steps;
            double side = s == 0 ? 0 : (rnd(seed * 13 + s, 162) - 0.5) * 15;
            line.addPoint(x + (int) (Math.cos(ang) * len * k - Math.sin(ang) * side),
                    y + (int) ((Math.sin(ang) * len * k + Math.cos(ang) * side) * 0.42));
        }
        return line;
    }

    private static void crackLine(Graphics2D g, Polygon line, float a, boolean light, float width) {
        int[] x = line.xpoints, y = line.ypoints;
        int n = line.npoints, hot = Math.max(2, n * 2 / 3);
        if (light) {
            alpha(g, a * 0.3f);
            g.setStroke(new BasicStroke(width * 1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0xFF4A00));
            g.drawPolyline(x, y, hot);
            alpha(g, a * 0.9f);
            g.setStroke(new BasicStroke(width * 0.28f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0xFFD060));
            g.drawPolyline(x, y, hot);
            return;
        }
        alpha(g, a);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x1A0A04));
        g.drawPolyline(x, y, n);
        g.setStroke(new BasicStroke(width * 0.45f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0xE84A08));
        g.drawPolyline(x, y, hot);
    }

    // ============================================================= cahaya (di atas pencahayaan)

    /** @param dir  arah hadap player */
    static void glow(Graphics2D g, int cx, int gy, boolean into, int t, int sx, int sy, String dir) {
        // kalau Golem sudah jalan menjauh, cahaya tanah diredupkan supaya tidak menimpa badannya
        float onSpot = clamp(1 - (Math.abs(sx + 21 - cx) + Math.abs(sy + 64 - gy)) / 44f);
        if (into) {
            darken(g, cx, gy - 36, clamp(t / 7f) * clamp((74 - t) / 22f));
            float lava = clamp(t / 10f) * clamp((INTO_TICKS - t) / 20f);
            float pulse = 0.75f + 0.25f * (float) Math.sin(t * 0.8);
            glowOval(g, cx, gy, 70, 30, 0xFF5A08, 0.45f * lava * pulse);
            cracks(g, cx, gy, growth(true, t), lava * pulse * onSpot, true);
            runes(g, cx, gy, t);
            motes(g, cx, gy, t);
            if (t < SLAM) {
                for (int i = 0; i < STRIKES.length; i++) {
                    int since = t - STRIKES[i];
                    if (since < 0 || since >= 7) continue;
                    int tx = cx + (i == 0 ? -66 : i == 1 ? 70 : -34), ty = gy + (i == 2 ? 24 : -4);
                    screenTint(g, cx, gy, 0xFF9040, 0.22f * clamp(1 - since / 4f));
                    bolt(g, tx + (i - 1) * 46, ty - 430, tx, ty, STRIKES[i] * 7 + since / 2, boltAlpha(since, 7), 1f);
                    flash(g, tx, ty, 54, 0xFFA040, clamp(1 - since / 7f));
                }
                eyes(g, sx, sy, dir, t, clamp((t - 31) / 3f));
            } else {
                int since = t - SLAM;
                if (since < 9) {
                    bolt(g, cx - 40, gy - 460, cx, gy - 70, 500 + since / 2, boltAlpha(since, 9), 1.9f);
                    bolt(g, cx + 150, gy - 440, cx + 74, gy + 6, 600 + since / 2, boltAlpha(since, 9), 1.1f);
                    bolt(g, cx - 160, gy - 430, cx - 82, gy + 10, 700 + since / 2, boltAlpha(since, 9), 1.1f);
                }
                screenTint(g, cx, gy, 0xFFF0D8, 0.85f * clamp(1 - since / 6f));
                flash(g, cx, gy - 46, 150, 0xFF8A28, 0.9f * clamp(1 - since / 11f));
                ring(g, cx, gy, since, 16, 190, 0xFFE0B0, 7f);
                ring(g, cx, gy, since - 4, 18, 230, 0xFF7A20, 5f);
                ring(g, cx, gy, since - 10, 20, 160, 0xFF3C10, 3.5f);
                flames(g, sx + 21, sy + 64, t);
                spikeEmbers(g, cx, gy, t);
                roar(g, sx + 22, sy + 4, t);
                eyes(g, sx, sy, dir, t, clamp((INTO_TICKS - t) / 10f));
            }
        } else {
            darken(g, cx, gy - 36, 0.7f * clamp(t / 6f) * clamp((44 - t) / 18f));
            float lava = clamp((OUT_TICKS - t) / 34f);
            glowOval(g, cx, gy, 66, 28, 0xFF4A08, 0.4f * lava);
            cracks(g, cx, gy, growth(false, t), 0.8f * lava * onSpot, true);
            motes(g, cx, gy, t + 100);
            flash(g, cx, gy - 44, 70, 0xFF7020, 0.55f * clamp(1 - t / 16f));
            if (t >= 30) {
                flash(g, cx, gy - 18, 74, 0xFFC890, 0.6f * clamp(1 - (t - 30) / 10f));
                ring(g, cx, gy, t - 30, 18, 120, 0xFFD0A0, 4f);
            }
            if (t < 8) eyes(g, sx, sy, dir, 32, clamp(1 - t / 8f));
        }
    }

    private static final int DARK_R = 400;
    private static BufferedImage darkness;   // gradasi gelap dibuat sekali, tiap frame tinggal ditempel (hemat)

    /** Gelapkan sekeliling; tengahnya (tempat Golem) tetap terang. */
    private static void darken(Graphics2D g, int x, int y, float a) {
        if (a <= 0.01f) return;
        Color outer = new Color(4, 0, 3, 244);
        int size = DARK_R * 2;
        if (darkness == null) {
            darkness = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D d = darkness.createGraphics();
            d.setPaint(new RadialGradientPaint(DARK_R, DARK_R, DARK_R, new float[]{0f, 0.13f, 0.36f, 1f},
                    new Color[]{new Color(70, 4, 0, 62), new Color(52, 2, 4, 105), new Color(14, 0, 9, 208), outer},
                    MultipleGradientPaint.CycleMethod.NO_CYCLE));
            d.fillRect(0, 0, size, size);
            d.dispose();
        }
        alpha(g, a);
        g.drawImage(darkness, x - DARK_R, y - DARK_R, null);
        g.setColor(outer);   // sisa layar di luar gambar gradasi
        g.fillRect(x - 2000, y - 2000, 4000, 2000 - DARK_R);
        g.fillRect(x - 2000, y + DARK_R, 4000, 2000 - DARK_R);
        g.fillRect(x - 2000, y - DARK_R, 2000 - DARK_R, size);
        g.fillRect(x + DARK_R, y - DARK_R, 2000 - DARK_R, size);
    }

    private static void screenTint(Graphics2D g, int cx, int gy, int rgb, float a) {
        if (a <= 0.01f) return;
        alpha(g, a);
        g.setColor(new Color(rgb));
        g.fillRect(cx - 2000, gy - 2000, 4000, 4000);
    }

    private static float boltAlpha(int since, int life) {
        float flicker = (since == 2 || since == 5) ? 0.35f : 1f;
        return flicker * clamp(1.15f - since / (float) life);
    }

    private static void bolt(Graphics2D g, int x1, int y1, int x2, int y2, int seed, float a, float size) {
        int n = 14;
        int[] x = new int[n + 1], y = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            float k = i / (float) n;
            float jag = i == 0 || i == n ? 0 : (rnd(seed * 17 + i, 170) - 0.5f) * 38;
            x[i] = Math.round(x1 + (x2 - x1) * k + jag);
            y[i] = Math.round(y1 + (y2 - y1) * k + (i == 0 || i == n ? 0 : (rnd(seed * 17 + i, 171) - 0.5f) * 12));
        }
        strokeBolt(g, x, y, n + 1, a, size);
        for (int b = 0; b < 3; b++) {   // cabang
            int from = 4 + b * 3;
            int dir = rnd(seed + b, 172) < 0.5f ? -1 : 1;
            int[] bx = new int[5], by = new int[5];
            for (int i = 0; i < 5; i++) {
                bx[i] = x[from] + dir * i * 11 + (i == 0 ? 0 : (int) ((rnd(seed * 23 + b * 7 + i, 173) - 0.5f) * 16));
                by[i] = y[from] + i * 13 + (i == 0 ? 0 : (int) ((rnd(seed * 29 + b * 7 + i, 174) - 0.5f) * 10));
            }
            strokeBolt(g, bx, by, 5, a * 0.75f, size * 0.5f);
        }
    }

    private static void strokeBolt(Graphics2D g, int[] x, int[] y, int n, float a, float size) {
        int[] rgb = {0xFF3A10, 0xFFA838, 0xFFF8EC};
        float[] width = {13f, 5.5f, 2f};
        float[] strength = {0.34f, 0.85f, 1f};
        for (int p = 0; p < 3; p++) {
            alpha(g, a * strength[p]);
            g.setStroke(new BasicStroke(width[p] * size, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(rgb[p]));
            g.drawPolyline(x, y, n);
        }
    }

    /** Lingkaran rune berputar di tanah. */
    private static void runes(Graphics2D g, int cx, int gy, int t) {
        float a = clamp((t - 3) / 9f) * clamp((SLAM + 10 - t) / 10f);
        if (a <= 0.01f) return;
        float grow = t < SLAM ? 1 : 1 + (t - SLAM) * 0.03f;
        float rx = 84 * grow;
        g.setColor(new Color(0xFF8020));
        for (int ring = 0; ring < 2; ring++) {
            float r = rx * (ring == 0 ? 1f : 0.78f);
            alpha(g, a * 0.85f);
            g.setStroke(new BasicStroke(ring == 0 ? 2.2f : 1.2f));
            g.draw(new Ellipse2D.Float(cx - r, gy - r * 0.42f, r * 2, r * 0.84f));
        }
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI / 6 + t * 0.045;
            float r = rx * 0.89f;
            int x = cx + (int) (Math.cos(ang) * r), y = gy + (int) (Math.sin(ang) * r * 0.42f);
            alpha(g, a * (0.65f + 0.35f * (float) Math.sin(t * 0.7 + i * 2)));
            g.setColor(new Color(0xFFC850));
            int[][] glyph = {{-3, -3, 3, 3, 3, -3, -3, 3}, {0, -4, 0, 4, -3, -1, 3, -1}, {-3, 3, 0, -4, 0, -4, 3, 3}};
            int[] q = glyph[i % 3];
            g.drawLine(x + q[0], y + q[1], x + q[2], y + q[3]);
            g.drawLine(x + q[4], y + q[5], x + q[6], y + q[7]);
        }
    }

    /** Percikan lava naik dari tanah. */
    private static void motes(Graphics2D g, int cx, int gy, int t) {
        float env = t >= 100 ? clamp((100 + OUT_TICKS - t) / 20f) : clamp(t / 8f) * clamp((INTO_TICKS - t) / 18f);
        for (int i = 0; i < 40; i++) {
            float k = frac(t / (18f + rnd(i, 180) * 16) + rnd(i, 181));
            double ang = rnd(i, 182) * Math.PI * 2 + k * 1.6;
            float r = 18 + rnd(i, 183) * 70;
            int x = cx + (int) (Math.cos(ang) * r * (1 - k * 0.4f));
            int y = gy + (int) (Math.sin(ang) * r * 0.4f - k * (40 + rnd(i, 184) * 76));
            int size = i % 6 == 0 ? 4 : 2;
            alpha(g, env * (float) Math.sin(Math.PI * k));
            g.setColor(new Color(i % 3 == 0 ? 0xFFE080 : 0xFF6A18));
            g.fillRect(x, y, size, size + (i % 4 == 0 ? 2 : 0));
        }
    }

    /** Lidah api mengepul di sekeliling badan sesudah bangkit. */
    private static void flames(Graphics2D g, int cx, int gy, int t) {
        float env = clamp((t - SLAM - 2) / 6f) * clamp((INTO_TICKS - t) / 18f);
        if (env <= 0.01f) return;
        for (int i = 0; i < 34; i++) {
            float k = frac(t / (11f + rnd(i, 190) * 8) + rnd(i, 191));
            float side = rnd(i, 192) - 0.5f;
            float edge = side < 0 ? -1 : 1;
            float x = cx + edge * (38 + Math.abs(side) * 44) - edge * k * 8 + (float) Math.sin(t * 0.6 + i) * 3;
            float y = gy + 4 - rnd(i, 193) * 44 - k * 70;
            float h = (1 - k) * (22 + rnd(i, 194) * 20), w = (1 - k) * 7 + 1.5f;
            Path2D.Float tongue = new Path2D.Float();
            tongue.moveTo(x, y - h);
            tongue.quadTo(x + w * 1.6f, y, x, y + w);
            tongue.quadTo(x - w * 1.6f, y, x, y - h);
            alpha(g, env * (1 - k) * 0.6f);
            g.setColor(new Color(k < 0.2f ? 0xFF8A18 : k < 0.55f ? 0xE83404 : 0x7A0600));
            g.fill(tongue);
        }
    }

    /** Pangkal duri membara (digambar sesudah gelap supaya durinya tetap kelihatan). */
    private static void spikeEmbers(Graphics2D g, int cx, int gy, int t) {
        float a = clamp((t - SLAM - 1) / 4f) * clamp((74 - t) / 14f);
        if (a <= 0.01f) return;
        for (int i = 0; i < 13; i++) {
            double ang = i * Math.PI * 2 / 13 + rnd(i, 110) * 0.3 + 0.2;
            float radius = 80 + rnd(i, 112) * 30;
            int x = cx + (int) (Math.cos(ang) * radius);
            int y = gy + (int) (Math.sin(ang) * radius * 0.42);
            glowOval(g, x, y, 20, 10, 0xFF4A00, a * (0.55f + 0.2f * (float) Math.sin(t * 0.9 + i)));
        }
    }

    /** Gelombang raungan dari kepala. */
    private static void roar(Graphics2D g, int x, int y, int t) {
        for (int i = 0; i < 5; i++) {
            int s = t - 40 - i * 5;
            if (s < 0 || s > 16) continue;
            int rx = 28 + s * 9, ry = 20 + s * 6;
            float a = (1 - s / 16f) * 0.85f;
            g.setStroke(new BasicStroke(1.5f + 3.5f * (1 - s / 16f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            alpha(g, a);
            g.setColor(new Color(i % 2 == 0 ? 0xFFE8C8 : 0xFF6030));
            g.drawArc(x - rx, y - ry, rx * 2, ry * 2, -32, 64);
            g.drawArc(x - rx, y - ry, rx * 2, ry * 2, 148, 64);
        }
    }

    private static void ring(Graphics2D g, int cx, int gy, int since, int life, int reach, int rgb, float width) {
        if (since < 0 || since >= life) return;
        float k = since / (float) life;
        float rx = 18 + (1 - (1 - k) * (1 - k)) * reach;
        alpha(g, 1 - k);
        g.setColor(new Color(rgb));
        g.setStroke(new BasicStroke(1.5f + width * (1 - k)));
        g.draw(new Ellipse2D.Float(cx - rx, gy - rx * 0.42f, rx * 2, rx * 0.84f));
    }

    /** Mata menyala. Posisi mengikuti sprite: frame terakhir animasi spawn, lalu sprite diam sesuai arah. */
    private static void eyes(Graphics2D g, int sx, int sy, String dir, int t, float a) {
        if (a <= 0.01f) return;
        int[] x;
        int y;
        if (t < 40) { x = new int[]{15, 28}; y = 0; }
        else if ("left".equals(dir))  { x = new int[]{17}; y = -10; }
        else if ("right".equals(dir)) { x = new int[]{29}; y = -10; }
        else if ("up".equals(dir)) return;   // membelakangi kamera
        else { x = new int[]{13, 24}; y = -6; }
        float flare = 1 + 0.8f * clamp(1 - Math.abs(t - 40) / 14f);   // menyala paling terang pas meraung
        for (int dx : x) {
            int ex = sx + dx, ey = sy + y;
            flash(g, ex, ey, (int) (9 * flare), 0xFF2400, 0.85f * a);
            alpha(g, a * 0.8f);
            g.setColor(new Color(0xFF5A18));
            int len = (int) (13 * flare);
            g.fillRect(ex - len, ey, len * 2 + 1, 1);
            alpha(g, a);
            g.setColor(new Color(0xFFB020));
            g.fillRect(ex - 3, ey - 2, 6, 4);
            g.setColor(new Color(0xFFF6D0));
            g.fillRect(ex - 1, ey - 1, 3, 2);
        }
    }
}
