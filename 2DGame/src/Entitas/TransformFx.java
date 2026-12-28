package Entitas;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;

import Main.GamePanel;

/**
 * Efek transformasi ras player. Semuanya digambar lewat kode (tanpa file gambar) dan dihitung dari
 * hitungan tick, jadi tidak ada partikel yang perlu disimpan.
 *
 * Werewolf  : sinar bulan, aura merah menyedot ke badan, mata merah, kilatan, cakaran, bulu & sobekan baju, lolongan.
 * Skeleton  : lingkaran arwah, api hijau, tulang beterbangan menyatu, badan berkedip jadi tulang, arwah keluar.
 * Golemite  : tanah retak, batu melayang lalu menempel, ledakan debu & kerikil, percikan ore, getar ringan.
 * Golem (Golemite yang sudah evolve): animasi bawaan + efek kebangkitan di {@link GolemAwakenFx}.
 *
 * Lapisan gambar: drawBack (di tanah, belakang badan), drawFront (benda padat di depan badan),
 * drawGlow (cahaya; digambar sesudah pencahayaan supaya tetap terang di malam hari).
 */
public final class TransformFx {

    private static final int INTO_TICKS = 52, OUT_TICKS = 40;   // 40 tick = 1 detik

    private final player p;
    private final GamePanel gp;

    private player.Race race = player.Race.HUMAN;
    private boolean into, golem;
    private int t, duration, swapTick;
    private boolean playing;
    private String message;   // teks ras, ditahan sampai efek selesai supaya tidak menutupi efeknya
    private int anchorX, anchorY;   // posisi dunia player saat transformasi dimulai

    public TransformFx(player p, GamePanel gp) {
        this.p = p;
        this.gp = gp;
    }

    // ============================================================= keadaan

    int durationFor(boolean intoForm) {
        return intoForm ? INTO_TICKS : OUT_TICKS;
    }

    void start(player.Race race, boolean intoForm, boolean golemForm, int ticks) {
        this.race = race;
        this.into = intoForm;
        this.golem = golemForm;
        // efek Golem lebih panjang dari animasi sprite-nya (player cuma ditahan selama "ticks")
        this.duration = golemForm ? (intoForm ? GolemAwakenFx.INTO_TICKS : GolemAwakenFx.OUT_TICKS) : Math.max(1, ticks);
        this.swapTick = Math.round(duration * (intoForm ? 0.5f : 0.4f));
        this.anchorX = p.x;
        this.anchorY = p.y;
        this.t = 0;
        this.playing = true;
        this.message = null;
        // mis. "werewolf_in", "skeleton_out", "golem_in"
        String sound = golemForm ? "golem" : race.name().toLowerCase(java.util.Locale.ROOT);
        SFX.Sfx.transform(gp, sound + (intoForm ? "_in" : "_out"));
    }

    void sayWhenDone(String text) {
        message = text;
    }

    void tick() {
        if (!playing) return;
        t++;
        // mati, ganti ras, atau (efek Golem) player sudah dipindah jauh, mis. masuk portal
        if (p.isDead || p.getRace() != race || (golem && Math.abs(p.x - anchorX) + Math.abs(p.y - anchorY) > 480)) {
            playing = false;
            return;
        }
        if (t >= duration) {
            playing = false;
            if (message != null && gp.speechBubble != null) gp.speechBubble.show(message);
        }
    }

    public boolean isPlaying() {
        return playing;
    }

    /** Efek per ras sedang jalan (bukan animasi Golem yang punya sprite sendiri). */
    boolean isRaceEffect() {
        return playing && !golem && p.getRace() == race;
    }

    /** Efek kebangkitan / keruntuhan Golem sedang jalan. */
    boolean isGolemEffect() {
        return playing && golem && p.getRace() == race;
    }

    /** Badan yang digambar sekarang wujud ras (true) atau manusia (false). Wujud baru muncul di puncak efek. */
    boolean displaysForm() {
        boolean swapped = t >= swapTick;
        boolean form = into == swapped;
        // skeleton: berkedip antara daging dan tulang sebelum benar-benar berubah
        if (race == player.Race.SKELETON && !swapped && t >= swapTick - 10 && ((t / 2) & 1) == 0) form = !form;
        return form;
    }

    // ============================================================== getaran

    /** Kekuatan getar layar (pixel). 0 = tidak getar. */
    public float shake() {
        if (!playing) return 0;
        if (golem) return GolemAwakenFx.shake(into, t);
        int since = t - swapTick;
        if (race == player.Race.WEREWOLF && into) {
            if (since >= 0) return since < 12 ? 3.0f * (1 - since / 12f) : 0;
            return since > -8 ? 0.9f : 0;
        }
        if (race == player.Race.GOLEMITE) {
            if (since >= 0) return since < 10 ? (into ? 2.6f : 1.5f) * (1 - since / 10f) : 0;
            return into ? 1.1f * t / swapTick : 0;
        }
        return 0;
    }

    /** Zoom sentakan layar (0.05 = 5%), cuma dipakai kebangkitan Golem. */
    public float punch() {
        return playing && golem ? GolemAwakenFx.punch(into, t) : 0;
    }

    public int shakeX() { return Math.round((float) Math.sin(t * 2.9) * shake()); }
    public int shakeY() { return Math.round((float) Math.cos(t * 4.3) * shake() * 0.8f); }

    // ============================================================== cahaya

    public int lightColor() {
        if (golem) return GolemAwakenFx.lightColor(into, t);
        if (race == player.Race.WEREWOLF) return (into && t < swapTick) ? 0xA8C0FF : (into ? 0xFF4A58 : 0xFFD8B0);
        if (race == player.Race.SKELETON) return 0x50FFB0;
        return 0xFFA848;
    }

    public float lightPower() {
        if (isGolemEffect()) return GolemAwakenFx.lightPower(into, t);
        if (!isRaceEffect()) return 0;
        float flash = t >= swapTick ? clamp(1 - (t - swapTick) / 10f) : 0;
        return 0.75f * envelope() + 0.7f * flash;
    }

    public float lightRadius() {
        return golem ? 340 : 220;
    }

    // ============================================================== gambar

    private int cx() { return p.screenX + gp.tileSize / 2; }
    private int gy() { return p.screenY + 50; }   // garis tanah di kaki

    // titik tanah Golem: tetap di tempat transformasi walau player sudah jalan lagi
    private int golemX() { return cx() - 3 + anchorX - p.x; }
    private int golemY() { return p.screenY + 64 + anchorY - p.y; }

    private float charge() { return clamp(t / (float) swapTick); }
    private float after() { return clamp((t - swapTick) / (float) Math.max(1, duration - swapTick)); }
    /** 0 -> 1 -> 0 : naik sampai puncak lalu memudar. */
    private float envelope() { return t < swapTick ? charge() : 1 - after(); }

    void drawBack(Graphics2D g) {
        if (isGolemEffect()) {
            Graphics2D g2 = (Graphics2D) g.create();
            GolemAwakenFx.back(g2, golemX(), golemY(), into, t, p.screenX, p.screenY);
            g2.dispose();
            return;
        }
        if (!isRaceEffect()) return;
        Graphics2D g2 = (Graphics2D) g.create();
        if (race == player.Race.WEREWOLF) {
            float a = envelope() * (into ? 0.75f : 0.35f);
            glowOval(g2, cx(), gy(), 62, 26, into ? 0x2A0410 : 0x4A2A20, a);
        } else if (race == player.Race.SKELETON) {
            glowOval(g2, cx(), gy(), 56, 24, 0x03140E, envelope() * 0.7f);
            necroCircle(g2, envelope());
        } else {
            cracks(g2, into ? Math.min(1f, charge() * 1.25f) : 0.6f, into ? (t < swapTick ? 1f : 1 - after()) : envelope());
        }
        g2.dispose();
    }

    Graphics2D bodyGraphics(Graphics2D g) {
        Graphics2D g2 = (Graphics2D) g.create();
        if (into && t < swapTick) {   // badan gemetar menahan perubahan
            float amp = race == player.Race.WEREWOLF ? 2.2f * charge() : race == player.Race.GOLEMITE ? 1.2f * charge() : 0;
            g2.translate(Math.round(Math.sin(t * 5.3) * amp), 0);
        }
        return g2;
    }

    void drawFront(Graphics2D g) {
        if (isGolemEffect()) {
            Graphics2D g2 = (Graphics2D) g.create();
            GolemAwakenFx.front(g2, golemX(), golemY(), into, t);
            g2.dispose();
            return;
        }
        if (!isRaceEffect()) return;
        Graphics2D g2 = (Graphics2D) g.create();
        if (race == player.Race.WEREWOLF) fur(g2);
        else if (race == player.Race.SKELETON) bones(g2);
        else rocks(g2);
        g2.dispose();
    }

    public void drawGlow(Graphics2D g) {
        if (isGolemEffect()) {
            Graphics2D g2 = (Graphics2D) g.create();
            GolemAwakenFx.glow(g2, golemX(), golemY(), into, t, p.screenX, p.screenY, p.direction);
            g2.dispose();
            return;
        }
        if (!isRaceEffect()) return;
        Graphics2D g2 = (Graphics2D) g.create();
        if (race == player.Race.WEREWOLF) werewolfGlow(g2);
        else if (race == player.Race.SKELETON) skeletonGlow(g2);
        else golemiteGlow(g2);
        g2.dispose();
    }

    // ------------------------------------------------------------ werewolf

    private void werewolfGlow(Graphics2D g) {
        int cx = cx(), gy = gy(), since = t - swapTick;
        if (into) {
            float moon = t < swapTick ? clamp(charge() * 1.6f) : clamp(1 - after() * 1.3f);
            moonBeam(g, cx, gy, moon);
            if (since < 0) {
                // aura merah berputar menyedot ke badan
                for (int i = 0; i < 26; i++) {
                    float k = frac(charge() * 1.7f + rnd(i, 1));
                    double ang = rnd(i, 2) * Math.PI * 2 + k * 4.2;
                    float r = (1 - k) * (46 + rnd(i, 3) * 24);
                    for (int tail = 0; tail < 3; tail++) {
                        double a2 = ang - tail * 0.16;
                        float r2 = r + tail * 4;
                        alpha(g, charge() * (0.95f - tail * 0.28f) * clamp(k * 4));
                        g.setColor(new Color(tail == 0 ? 0xFF6070 : 0xC01830));
                        int s = tail == 0 ? 3 : 2;
                        g.fillRect(cx + (int) (Math.cos(a2) * r2), gy - 12 - (int) (k * 24) + (int) (Math.sin(a2) * r2 * 0.45), s, s);
                    }
                }
                if (charge() > 0.45f) eyes(g, clamp((charge() - 0.45f) * 3));
            } else {
                flash(g, cx, gy - 24, 100, 0xFF3048, 0.85f * clamp(1 - since / 9f));
                flash(g, cx, gy - 24, 46, 0xFFF0F0, clamp(1 - since / 5f));
                shockRing(g, cx, gy, since, 14, 0xFF5064);
                claws(g, cx, gy - 24, since);
                eyes(g, clamp(1 - since / 22f));
                // gelombang lolongan di atas kepala
                for (int i = 0; i < 3; i++) {
                    int s = since - 4 - i * 4;
                    if (s < 0 || s > 14) continue;
                    int r = 12 + s * 4;
                    alpha(g, (1 - s / 14f) * 0.85f);
                    g.setStroke(new BasicStroke(2.5f));
                    g.setColor(new Color(0xE8F0FF));
                    g.drawArc(cx - r, gy - 46 - r * 2 / 3, r * 2, r * 4 / 3, 25, 130);
                }
                embers(g, since, 0xFF4858, 20);
            }
        } else {   // balik jadi manusia: aura lepas keluar, kilau hangat
            for (int i = 0; i < 18; i++) {
                float k = clamp(t / (float) duration * 1.3f - rnd(i, 4) * 0.3f);
                if (k <= 0 || k >= 1) continue;
                double ang = rnd(i, 2) * Math.PI * 2 - k * 3;
                float r = 8 + k * 52;
                alpha(g, (1 - k) * 0.8f);
                g.setColor(new Color(0xC83048));
                g.fillRect(cx + (int) (Math.cos(ang) * r), gy - 22 - (int) (k * 14) + (int) (Math.sin(ang) * r * 0.45), 3, 3);
            }
            if (since >= 0) {
                flash(g, cx, gy - 22, 66, 0xFFE0B8, 0.7f * clamp(1 - since / 12f));
                shockRing(g, cx, gy, since, 16, 0xFFE8CC);
            }
        }
    }

    private void moonBeam(Graphics2D g, int cx, int gy, float a) {
        if (a <= 0.01f) return;
        alpha(g, a);
        g.setPaint(new GradientPaint(cx, gy - 175, new Color(190, 210, 255, 0), cx, gy, new Color(190, 210, 255, 90)));
        g.fillPolygon(new int[]{cx - 16, cx + 16, cx + 32, cx - 32}, new int[]{gy - 175, gy - 175, gy, gy}, 4);
        g.setPaint(new GradientPaint(cx, gy - 175, new Color(225, 235, 255, 0), cx, gy, new Color(225, 235, 255, 60)));
        g.fillPolygon(new int[]{cx - 5, cx + 5, cx + 13, cx - 13}, new int[]{gy - 175, gy - 175, gy, gy}, 4);
        // bulan sabit
        int my = gy - 104;
        flash(g, cx, my, 30, 0xC8D8FF, a * 0.65f);
        alpha(g, a);
        Area moon = new Area(new Ellipse2D.Float(cx - 12, my - 12, 24, 24));
        moon.subtract(new Area(new Ellipse2D.Float(cx - 5, my - 16, 23, 23)));
        g.setColor(new Color(0xF4F6E4));
        g.fill(moon);
    }

    private void eyes(Graphics2D g, float a) {
        if ("up".equals(p.direction) || a <= 0) return;
        int y = p.screenY + 18;
        int[] xs = "left".equals(p.direction) ? new int[]{p.screenX + 17}
                : "right".equals(p.direction) ? new int[]{p.screenX + 29}
                : new int[]{p.screenX + 19, p.screenX + 27};
        for (int x : xs) {
            flash(g, x + 1, y + 1, 9, 0xFF2030, a * 0.9f);
            alpha(g, a);
            g.setColor(new Color(0xFF3038));
            g.fillRect(x, y, 3, 2);
            g.setColor(new Color(0xFFD0C0));
            g.fillRect(x + 1, y, 1, 1);
        }
    }

    private void claws(Graphics2D g, int cx, int cy, int since) {
        if (since > 16) return;
        float grow = clamp((since + 1) / 4f), a = since < 6 ? 1f : 1 - (since - 6) / 10f;
        for (int i = -1; i <= 1; i++) {
            float x0 = cx + 30 + i * 13, y0 = cy - 36 + i * 5;
            float x1 = cx - 30 + i * 13, y1 = cy + 30 + i * 5;
            int steps = (int) (26 * grow);
            for (int s = 0; s <= steps; s++) {
                float k = s / 26f;
                float bend = (float) Math.sin(Math.PI * k);
                int x = Math.round(x0 + (x1 - x0) * k + bend * 9);
                int y = Math.round(y0 + (y1 - y0) * k + bend * 4);
                int w = 1 + Math.round(bend * 4);
                alpha(g, a * 0.9f);
                g.setColor(new Color(0xE01C34));
                g.fillRect(x - w / 2 - 1, y - 1, w + 2, 3);
                alpha(g, a);
                g.setColor(new Color(0xFFF4EE));
                g.fillRect(x - w / 2, y, w, 1);
            }
        }
    }

    private void fur(Graphics2D g) {
        int cx = cx(), gy = gy(), since = t - swapTick;
        if (since < 0) return;
        int[] colors = {0x3E302C, 0x5C463A, 0x8A7262, 0x3E302C, 0x8A2436};   // bulu + sobekan baju
        int n = into ? 34 : 22;
        float life = duration - swapTick;
        for (int i = 0; i < n; i++) {
            double ang = rnd(i, 10) * Math.PI * 2;
            float speed = into ? 1.6f + rnd(i, 11) * 3.2f : 0.3f + rnd(i, 11) * 1.1f;
            float drag = (float) (1 - Math.exp(-since / 9.0)) * 9;
            float x = cx + (float) Math.cos(ang) * (6 + speed * drag);
            float z = 8 + rnd(i, 12) * 30 + (into ? (float) Math.sin(ang) * speed * drag * 0.5f + since * 1.2f : 0) - 0.09f * since * since;
            float y = gy - Math.max(-6 + rnd(i, 13) * 12, z);
            x += (float) Math.sin(since * 0.35f + i) * 1.5f;
            alpha(g, clamp((life - since) / 8f));
            boolean cloth = i % 7 == 0;
            g.setColor(new Color(cloth ? colors[4] : colors[i % 4]));
            int dir = ((since / 3 + i) & 1) == 0 ? 1 : -1;
            if (cloth) {
                g.fillRect((int) x, (int) y, 4, 3);
                g.fillRect((int) x + dir * 2, (int) y + 3, 2, 2);
            } else {
                g.fillRect((int) x, (int) y, 2, 2);
                g.fillRect((int) x + dir * 2, (int) y + 2, 2, 2);
                g.fillRect((int) x + dir * 4, (int) y + 4, 1, 1);
            }
        }
    }

    // ------------------------------------------------------------ skeleton

    private void necroCircle(Graphics2D g, float a) {
        if (a <= 0.01f) return;
        int cx = cx(), gy = gy();
        float grow = clamp(t / 12f);
        float rx = 54 * grow, ry = rx * 0.42f;
        g.setStroke(new BasicStroke(2f));
        alpha(g, a);
        g.setColor(new Color(0x46F0A0));
        g.draw(new Ellipse2D.Float(cx - rx, gy - ry, rx * 2, ry * 2));
        g.draw(new Ellipse2D.Float(cx - rx * 0.7f, gy - ry * 0.7f, rx * 1.4f, ry * 1.4f));
        double spin = t * 0.06;
        for (int i = 0; i < 12; i++) {   // huruf rune di antara dua cincin
            double ang = spin + i * Math.PI / 6;
            int x = cx + (int) (Math.cos(ang) * rx * 0.85), y = gy + (int) (Math.sin(ang) * ry * 0.85);
            g.fillRect(x - 1, y - 2, 2, 5);
            g.fillRect(x - 3 + (i % 3) * 2, y - 2 + (i % 2) * 3, 4, 1);
        }
        for (int tri = 0; tri < 2; tri++) {
            Polygon poly = new Polygon();
            for (int i = 0; i < 3; i++) {
                double ang = -spin * 1.4 + tri * Math.PI / 3 + i * Math.PI * 2 / 3;
                poly.addPoint(cx + (int) (Math.cos(ang) * rx * 0.7), gy + (int) (Math.sin(ang) * ry * 0.7));
            }
            alpha(g, a * 0.6f);
            g.drawPolygon(poly);
        }
    }

    private void skeletonGlow(Graphics2D g) {
        int cx = cx(), gy = gy(), since = t - swapTick;
        float a = envelope();
        flash(g, cx, gy, 60, 0x30E090, a * 0.35f);
        // api arwah mengelilingi lingkaran
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4 + t * 0.025;
            int x = cx + (int) (Math.cos(ang) * 50), y = gy + (int) (Math.sin(ang) * 21);
            float h = (14 + rnd(i, 20) * 12) * a * (0.8f + 0.2f * (float) Math.sin(t * 0.9 + i * 2));
            flame(g, x, y, h, i, a);
        }
        if (since >= 0) {
            if (into) {
                flash(g, cx, gy - 24, 90, 0x60FFB8, 0.8f * clamp(1 - since / 9f));
                flash(g, cx, gy - 24, 40, 0xF0FFF4, clamp(1 - since / 5f));
                shockRing(g, cx, gy, since, 16, 0x70FFC0);
                // arwah tengkorak melayang naik
                float k = after();
                int sy = gy - 62 - (int) (k * 62);
                int sx = cx + (int) (Math.sin(since * 0.3) * 5);
                flash(g, sx, sy, 30, 0x40FFA8, (1 - k) * 0.6f);
                skull(g, sx, sy, 3, (1 - k) * 0.85f, 0xD8FFE8, 0x20D878);
                for (int i = 1; i <= 5; i++) {
                    alpha(g, (1 - k) * (0.5f - i * 0.08f));
                    g.setColor(new Color(0x70FFC0));
                    int w = 18 - i * 3;
                    g.fillRect(sx - w / 2 + (int) (Math.sin(since * 0.4 + i) * 4), sy + 14 + i * 6, w, 4);
                }
            } else {
                flash(g, cx, gy - 22, 66, 0xFFEBD0, 0.7f * clamp(1 - since / 12f));
                shockRing(g, cx, gy, since, 16, 0x90FFD0);
            }
        }
        // serpihan arwah naik berputar
        for (int i = 0; i < 16; i++) {
            float k = frac(t / 34f + rnd(i, 21));
            double ang = rnd(i, 22) * Math.PI * 2 + k * 5;
            float r = 14 + rnd(i, 23) * 28 * (1 - k * 0.5f);
            alpha(g, a * (1 - k));
            g.setColor(new Color(i % 3 == 0 ? 0xE8FFF0 : 0x58F8A8));
            g.fillRect(cx + (int) (Math.cos(ang) * r), gy - (int) (k * 66) + (int) (Math.sin(ang) * r * 0.35), 2, 3);
        }
    }

    private void flame(Graphics2D g, int x, int y, float h, int seed, float a) {
        if (h < 2) return;
        flash(g, x, y - (int) (h * 0.4f), (int) (h * 0.9f), 0x30FF98, a * 0.4f);
        int rows = (int) (h / 2);
        for (int r = 0; r <= rows; r++) {
            float k = r / (float) Math.max(1, rows);
            int w = Math.max(1, Math.round((1 - k) * (7 + (float) Math.sin(t * 0.7 + seed + r) * 1.5f)));
            int sway = (int) Math.round(Math.sin(t * 0.55 + seed * 1.7 + k * 4) * 3 * k);
            alpha(g, a * (1 - k * 0.35f));
            g.setColor(new Color(0x18C878));
            g.fillRect(x - w / 2 + sway - 1, y - r * 2, w + 2, 2);
            g.setColor(new Color(k < 0.35f ? 0xE0FFE8 : 0x68FFB0));
            g.fillRect(x - w / 2 + sway, y - r * 2, Math.max(1, w - 2), 2);
        }
    }

    private static final String[] SKULL = {
        "...#####...",
        "..#######..",
        ".#########.",
        ".#########.",
        ".#oo###oo#.",
        ".#oo###oo#.",
        ".####o####.",
        "..#######..",
        "..#o#o#o#..",
        "...#####...",
    };

    private void skull(Graphics2D g, int x, int y, int px, float a, int bone, int hole) {
        if (a <= 0.01f) return;
        alpha(g, a);
        int ox = x - SKULL[0].length() * px / 2, oy = y - SKULL.length * px / 2;
        for (int r = 0; r < SKULL.length; r++) {
            for (int c = 0; c < SKULL[r].length(); c++) {
                char ch = SKULL[r].charAt(c);
                if (ch == '.') continue;
                g.setColor(new Color(ch == '#' ? bone : hole));
                g.fillRect(ox + c * px, oy + r * px, px, px);
            }
        }
    }

    private void bones(Graphics2D g) {
        int cx = cx(), gy = gy(), since = t - swapTick;
        for (int i = 0; i < 16; i++) {
            double base = rnd(i, 30) * Math.PI * 2;
            float x, y, a, scale;
            double rot;
            if (into) {   // naik dari tanah, berputar, lalu menyatu ke badan
                if (since >= 0) return;
                float k = clamp((charge() - rnd(i, 31) * 0.35f) / 0.65f);
                if (k <= 0) continue;
                float r = (52 + rnd(i, 32) * 20) * (1 - k * k);
                double ang = base + k * 3.4;
                float lift = (float) Math.sin(k * Math.PI * 0.55) * (18 + rnd(i, 33) * 34);
                x = cx + (float) Math.cos(ang) * r;
                y = gy + (float) Math.sin(ang) * r * 0.42f - lift;
                a = clamp(k * 5);
                scale = 1f - 0.35f * k * k;
                rot = base + k * 7;
            } else {      // rontok: terlempar lalu jatuh ke tanah
                if (since < 0) return;
                float speed = 1.0f + rnd(i, 32) * 2.2f;
                float travel = (float) (1 - Math.exp(-since / 8.0)) * 8;
                x = cx + (float) Math.cos(base) * speed * travel;
                float floor = (float) Math.sin(base) * 12;
                float z = 12 + rnd(i, 33) * 30 + since * (0.5f + rnd(i, 34)) - 0.17f * since * since;
                y = gy + floor - Math.max(0, z);
                a = clamp((duration - t) / 9f);
                scale = 0.95f;
                rot = base + (z > 0 ? since * 0.4 : 1.3);
            }
            if (i % 6 == 0) skull(g, (int) x, (int) y, 1, a, 0xEDE6CC, 0x2A221C);
            else bone(g, x, y, rot, scale, a);
        }
    }

    private static void bone(Graphics2D g, float x, float y, double rot, float scale, float a) {
        Graphics2D b = (Graphics2D) g.create();
        b.translate(x, y);
        b.rotate(rot);
        b.scale(scale, scale);
        alpha(b, a);
        b.setColor(new Color(0x3A3026));
        b.fillRect(-7, -2, 14, 5);
        b.fillRect(-9, -4, 5, 9);
        b.fillRect(4, -4, 5, 9);
        b.setColor(new Color(0xEDE6CC));
        b.fillRect(-6, -1, 12, 3);
        for (int sx = -8; sx <= 5; sx += 13) {
            b.fillRect(sx, -3, 3, 3);
            b.fillRect(sx, 1, 3, 3);
        }
        b.setColor(new Color(0xB4A88A));
        b.fillRect(-5, 1, 10, 1);
        b.dispose();
    }

    /** Ledakan tulang Grave Rupture: kilat, cincin kejut, lalu potongan tulang terpental. k = 0..1. */
    public static void boneBurst(Graphics2D g, int x, int y, float k) {
        Graphics2D b = (Graphics2D) g.create();
        flash(b, x, y, 48, 0xF4EBCB, 1 - k * 3);
        float spread = 1 - (1 - k) * (1 - k);
        alpha(b, 1 - k);
        b.setColor(new Color(0xEDE6CC));
        b.setStroke(new BasicStroke(1.5f + 4 * (1 - k)));
        float rx = 14 + spread * 82;                    // tepi cincin = radius ledakan (2 tile)
        b.draw(new Ellipse2D.Float(x - rx, y - rx * 0.42f, rx * 2, rx * 0.84f));
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + rnd(i, 61);
            float far = spread * (46 + rnd(i, 62) * 46);
            float hop = (float) Math.sin(Math.PI * k) * (14 + rnd(i, 63) * 28);
            bone(b, x + (float) Math.cos(a) * far, y + (float) Math.sin(a) * far * 0.55f - hop,
                    a + k * 9 * (i % 2 == 0 ? 1 : -1), 0.9f + rnd(i, 64) * 0.6f, 1 - k * k);
        }
        b.dispose();
    }

    // ------------------------------------------------------------ golemite

    private void cracks(Graphics2D g, float grow, float a) {
        if (a <= 0.01f) return;
        int cx = cx(), gy = gy() + 4;
        for (int i = 0; i < 9; i++) {
            double ang = i * Math.PI * 2 / 9 + rnd(i, 40) * 0.5;
            float len = (34 + rnd(i, 41) * 34) * grow;
            Polygon line = new Polygon();
            for (int s = 0; s <= 5; s++) {
                float k = s / 5f;
                double side = s == 0 ? 0 : (rnd(i * 7 + s, 42) - 0.5) * 11;
                line.addPoint(cx + (int) (Math.cos(ang) * len * k - Math.sin(ang) * side),
                        gy + (int) ((Math.sin(ang) * len * k + Math.cos(ang) * side) * 0.42));
            }
            alpha(g, a * 0.9f);
            g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0x24160E));
            g.drawPolyline(line.xpoints, line.ypoints, line.npoints);
            g.setStroke(new BasicStroke(1.4f));
            g.setColor(new Color(0xFF9A30));
            g.drawPolyline(line.xpoints, line.ypoints, 4);
        }
    }

    private void rocks(Graphics2D g) {
        int cx = cx(), gy = gy(), since = t - swapTick;
        if (into && since < 0) {   // batu terangkat dari tanah lalu menempel ke badan
            for (int i = 0; i < 18; i++) {
                float k = clamp((charge() - rnd(i, 50) * 0.35f) / 0.65f);
                if (k <= 0) continue;
                double ang = rnd(i, 51) * Math.PI * 2 + k * 2.0;
                float r = (46 + rnd(i, 52) * 28) * (1 - k * k * k);
                float lift = (float) Math.sin(k * Math.PI * 0.6) * (14 + rnd(i, 53) * 36);
                rock(g, cx + (float) Math.cos(ang) * r, gy + (float) Math.sin(ang) * r * 0.42f - lift,
                        3.5f + rnd(i, 54) * 5.5f, i, clamp(k * 5));
            }
            return;
        }
        if (since < 0) return;
        dust(g, cx, gy, since);
        for (int i = 0; i < 24; i++) {   // kerikil muncrat / rontok, memantul sekali
            double ang = rnd(i, 60) * Math.PI * 2;
            float speed = into ? 1.4f + rnd(i, 61) * 3.0f : 0.5f + rnd(i, 61) * 1.6f;
            float travel = (float) (1 - Math.exp(-since / 8.0)) * 8;
            float z0 = 10 + rnd(i, 62) * 34, up = into ? 1.0f + rnd(i, 63) * 2.4f : 0;
            float z = z0 + up * since - 0.2f * since * since;
            if (z < 0) {
                float landed = (up + (float) Math.sqrt(up * up + 0.8f * z0)) / 0.4f;
                float s = since - landed;
                z = Math.max(0, 1.4f * s - 0.2f * s * s);
            }
            rock(g, cx + (float) Math.cos(ang) * (4 + speed * travel),
                    gy + (float) Math.sin(ang) * (4 + speed * travel) * 0.4f - z,
                    2f + rnd(i, 64) * (into ? 3.5f : 4.5f), i + 20, clamp((duration - t) / 8f));
        }
    }

    static void rock(Graphics2D g, float x, float y, float r, int seed, float a) {
        Polygon edge = new Polygon(), body = new Polygon(), lit = new Polygon();
        for (int i = 0; i < 7; i++) {
            double ang = i * Math.PI * 2 / 7 + seed;
            float k = 0.72f + rnd(seed * 11 + i, 70) * 0.42f;
            float dx = (float) Math.cos(ang) * r * k, dy = (float) Math.sin(ang) * r * k * 0.88f;
            edge.addPoint(Math.round(x + dx * 1.3f), Math.round(y + dy * 1.3f));
            body.addPoint(Math.round(x + dx), Math.round(y + dy));
            lit.addPoint(Math.round(x - r * 0.2f + dx * 0.55f), Math.round(y - r * 0.28f + dy * 0.5f));
        }
        alpha(g, a);
        g.setColor(new Color(0x2C2420));
        g.fillPolygon(edge);
        g.setColor(new Color(seed % 3 == 0 ? 0x6E5A46 : 0x6A6660));
        g.fillPolygon(body);
        g.setColor(new Color(seed % 3 == 0 ? 0x9A8266 : 0x9C978C));
        g.fillPolygon(lit);
        if (seed % 4 == 0 && r > 3) {   // bijih ore di batu
            g.setColor(new Color(0xFFB040));
            g.fillRect(Math.round(x), Math.round(y), 2, 2);
        }
    }

    private void dust(Graphics2D g, int cx, int gy, int since) {
        float k = clamp(since / (float) (duration - swapTick));
        for (int i = 0; i < 16; i++) {
            double ang = i * Math.PI / 8 + rnd(i, 80) * 0.4;
            float travel = (float) (1 - Math.exp(-since / 7.0)) * (38 + rnd(i, 81) * 30);
            int d = (int) (12 + rnd(i, 82) * 10 + k * 18);
            int x = cx + (int) (Math.cos(ang) * travel);
            int y = gy + (int) (Math.sin(ang) * travel * 0.4f - k * 14);
            alpha(g, (into ? 0.55f : 0.45f) * (1 - k));
            g.setColor(new Color(i % 2 == 0 ? 0xC4A57C : 0xA68B6A));
            g.fillOval(x - d / 2, y - d / 3, d, d * 2 / 3);
        }
    }

    private void golemiteGlow(Graphics2D g) {
        int cx = cx(), gy = gy(), since = t - swapTick;
        flash(g, cx, gy + 2, 58, 0xFF8A20, envelope() * 0.35f);
        if (since >= 0) {
            flash(g, cx, gy - 20, into ? 82 : 56, 0xFFB040, (into ? 0.75f : 0.45f) * clamp(1 - since / 8f));
            if (into) flash(g, cx, gy - 20, 34, 0xFFF4D8, clamp(1 - since / 5f));
            shockRing(g, cx, gy + 4, since, 14, 0xFFC878);
        }
        // kerlip ore
        for (int i = 0; i < 10; i++) {
            float k = frac(t / 14f + rnd(i, 90));
            float a = (float) Math.sin(Math.PI * k) * envelope();
            if (a <= 0.05f) continue;
            int round = (int) (t / 14f + rnd(i, 90));
            int x = cx + (int) ((rnd(i + round * 13, 91) - 0.5f) * 84);
            int y = gy - 4 - (int) (rnd(i + round * 13, 92) * 58);
            int s = 1 + Math.round(a * 4);
            alpha(g, a);
            g.setColor(new Color(i % 3 == 0 ? 0x90F0FF : 0xFFD060));
            g.fillRect(x - s, y, s * 2 + 1, 1);
            g.fillRect(x, y - s, 1, s * 2 + 1);
            g.setColor(Color.WHITE);
            g.fillRect(x - 1, y - 1, 3, 3);
        }
    }

    // ------------------------------------------------------------ bersama

    /** Cincin kejut yang melebar di tanah. */
    private void shockRing(Graphics2D g, int cx, int gy, int since, int life, int rgb) {
        if (since < 0 || since >= life) return;
        float k = since / (float) life;
        float rx = 14 + (1 - (1 - k) * (1 - k)) * 86;
        alpha(g, 1 - k);
        g.setColor(new Color(rgb));
        g.setStroke(new BasicStroke(1.5f + 4 * (1 - k)));
        g.draw(new Ellipse2D.Float(cx - rx, gy - rx * 0.42f, rx * 2, rx * 0.84f));
    }

    private void embers(Graphics2D g, int since, int rgb, int n) {
        float k = after();
        for (int i = 0; i < n; i++) {
            int x = cx() + (int) ((rnd(i, 95) - 0.5f) * 70 + Math.sin(since * 0.25 + i) * 4);
            int y = gy() - 6 - (int) (rnd(i, 96) * 40 + since * (0.8f + rnd(i, 97) * 1.4f));
            alpha(g, (1 - k) * 0.9f);
            g.setColor(new Color(rgb));
            g.fillRect(x, y, 2, 2);
        }
    }

    static void flash(Graphics2D g, int x, int y, int radius, int rgb, float a) {
        if (a <= 0.01f || radius < 1) return;
        Color c = new Color(rgb);
        alpha(g, a);
        g.setPaint(new RadialGradientPaint(x, y, radius, new float[]{0f, 0.45f, 1f},
                new Color[]{c, new Color(c.getRed(), c.getGreen(), c.getBlue(), 120),
                        new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g.fillOval(x - radius, y - radius, radius * 2, radius * 2);
    }

    static void glowOval(Graphics2D g, int x, int y, int rx, int ry, int rgb, float a) {
        if (a <= 0.01f) return;
        Graphics2D o = (Graphics2D) g.create();
        o.translate(x, y);
        o.scale(1, ry / (double) rx);
        flash(o, 0, 0, rx, rgb, a);
        o.dispose();
    }

    static void alpha(Graphics2D g, float a) {
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, clamp(a)));
    }

    static float clamp(float v) { return v < 0 ? 0 : (v > 1 ? 1 : v); }
    static float frac(float v) { return v - (float) Math.floor(v); }

    /** Angka acak tetap per (indeks, jenis), 0..1. */
    static float rnd(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65536f;
    }
}
