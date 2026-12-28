package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Skill 3 Sword Taoist, Divine Sword Flurry: pedang pijakan lepas, menebas SATU target 5x (gerakan ayunan player
 * state 3 dan 4 bergantian, bulan sabitnya diambil dari sprite ayunan itu), lalu pulang ke bawah kaki.
 */
final class SwordFlurry {

    static final int SWINGS = 5, DAMAGE = 70, FINISH_DAMAGE = 140;
    private static final int LAUNCH = 10, WINDUP = 4, SLASH = 5, HOLD = 3, RETURN = 12, LAND = 10;
    private static final int FINISH_WINDUP = 9, FINISH_SLASH = 6, FINISH_HOLD = 8;
    private static final int FX_LIFE = 10;
    private static final double RADIUS = 34, HOME_SCALE = 1.5, FIGHT_SCALE = 2.1;
    /** Sudut bilah (derajat, relatif arah target, hadap kanan) di awal dan akhir ayunan. */
    private static final double[][] ARC = { { 135, -105 }, { -115, 125 } };   // state 3 (naik), state 4 (turun)

    private enum Phase { NONE, LAUNCH, SWING, RETURN, LAND }

    private static final class Fx {
        BufferedImage img, glow;
        double x, y, tx, ty, turn, scale;
        int age;
        boolean finisher;
    }

    private final GamePanel gp;
    private final SwordTaoist owner;
    private final SwordIntent intent;
    private BufferedImage blade;
    /** [arah 0 depan, 1 belakang, 2 kiri, 3 kanan][0 = state 3, 1 = state 4] */
    private final BufferedImage[][] arcs = new BufferedImage[4][2], glows = new BufferedImage[4][2];

    private Phase phase = Phase.NONE;
    private Entity target;
    private int t, swing, dir, age;
    private double x, y, angle, scale;              // pose pedang (koordinat dunia)
    private double fromX, fromY, fromAngle, fromScale, aim, tx, ty;
    private final ArrayDeque<double[]> trail = new ArrayDeque<>();
    private final List<Fx> fx = new ArrayList<>();

    SwordFlurry(GamePanel gp, SwordTaoist owner, SwordIntent intent) {
        this.gp = gp;
        this.owner = owner;
        this.intent = intent;
        blade = read("/Aset/SwordTaoist/pedang.png");
        String[] sheets = { "FrontSw", "BackSw", "LeftSw", "RightSw" };
        for (int d = 0; d < 4; d++)
            for (int s = 0; s < 2; s++) {
                BufferedImage src = read("/Aset/" + sheets[d] + " (" + (s == 0 ? 2 : 6) + ").png");
                arcs[d][s] = crescent(src, 0xF4FBFF);
                glows[d][s] = crescent(src, 0x54B4FF);
            }
    }

    private static BufferedImage read(String path) {
        try (InputStream in = SwordFlurry.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("gambar nggak ketemu: " + path);
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ambil cuma bulan sabitnya (gumpalan piksel putih terbesar) dari sprite pedang, lalu diwarnai. */
    private static BufferedImage crescent(BufferedImage src, int rgb) {
        int w = src.getWidth(), h = src.getHeight();
        boolean[] seen = new boolean[w * h];
        List<Integer> best = new ArrayList<>();
        for (int start = 0; start < w * h; start++) {
            if (seen[start] || !white(src.getRGB(start % w, start / w))) continue;
            List<Integer> blob = new ArrayList<>();
            blob.add(start);
            seen[start] = true;
            for (int i = 0; i < blob.size(); i++) {
                int px = blob.get(i) % w, py = blob.get(i) / w;
                for (int ny = Math.max(0, py - 1); ny <= Math.min(h - 1, py + 1); ny++)
                    for (int nx = Math.max(0, px - 1); nx <= Math.min(w - 1, px + 1); nx++)
                        if (!seen[ny * w + nx] && white(src.getRGB(nx, ny))) {
                            seen[ny * w + nx] = true;
                            blob.add(ny * w + nx);
                        }
            }
            if (blob.size() > best.size()) best = blob;
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int p : best) out.setRGB(p % w, p / w, 0xFF000000 | rgb);
        return out;
    }

    private static boolean white(int argb) {
        return (argb >>> 24) > 120 && ((argb >> 16) & 255) > 230 && ((argb >> 8) & 255) > 230 && (argb & 255) > 230;
    }

    /** Skill sedang jalan (termasuk mendarat); Taoist diam di tempat. */
    boolean active() { return phase != Phase.NONE; }

    /** Pedang lagi nggak di bawah kaki: pakai sprite tanpa pedang + pusaran angin. */
    boolean swordAway() { return phase != Phase.NONE && phase != Phase.LAND; }

    /** Tambahan tinggi melayang: naik sedikit selama pedang pergi, mengayun turun waktu mendarat. */
    int lift() {
        if (phase == Phase.LAUNCH) return 8 * t / LAUNCH;
        if (phase == Phase.LAND) return (int) Math.round(8 * Math.cos(Math.PI * 1.5 * t / LAND) * (1 - t / (double) LAND));
        return phase == Phase.NONE ? 0 : 8;
    }

    void cast(Entity enemy, int facing) {
        target = enemy;
        dir = facing;
        swing = t = age = 0;
        trail.clear();
        fx.clear();
        homePose();
        aimAt();
        phase = Phase.LAUNCH;
        remember();
        gp.playSEAt(owner, "SwordSfx1.wav");
    }

    void cancel() {
        phase = Phase.NONE;
        target = null;
        trail.clear();
        fx.clear();
    }

    /** Posisi pedang pijakan, sama persis dengan yang tergambar di idle.png. */
    private double[] home() {
        int ts = gp.tileSize;
        double px = dir < 2 ? 32.5 : 32, py = dir < 2 ? 43 : 46.5;
        double a = dir == 0 ? Math.PI / 2 : dir == 1 ? -Math.PI / 2 : dir == 2 ? Math.PI : 0;
        return new double[] { owner.x - ts / 2 + px * HOME_SCALE, owner.y - ts / 3 + py * HOME_SCALE - owner.hover(), a };
    }

    private void homePose() {
        double[] h = home();
        x = h[0]; y = h[1]; angle = h[2]; scale = HOME_SCALE;
    }

    private void aimAt() {
        tx = target.x + target.solidArea.x + target.solidArea.width / 2.0;
        ty = target.y + target.solidArea.y + target.solidArea.height / 2.0 - 8;
        if (swing == 0 && t == 0) {                  // arah dikunci sekali, supaya tebasan nggak goyang
            int ts = gp.tileSize;
            aim = Math.atan2(ty - (owner.y + ts / 2.0), tx - (owner.x + ts / 2.0));
        }
    }

    private boolean finisher() { return swing == SWINGS - 1; }
    private int state() { return finisher() ? 1 : swing % 2; }            // 3,4,3,4 lalu penutup tebasan turun
    private double bladeAngle(double k) {
        double mirror = dir == 2 ? -1 : 1;
        return aim + mirror * Math.toRadians(ARC[state()][0] + (ARC[state()][1] - ARC[state()][0]) * k);
    }

    /** Pedang di lingkar ayunan: poros ada di depan target, jadi bilah melewati badannya. */
    private double[] swingPose(double k) {
        double a = bladeAngle(k), reach = finisher() ? 36 : 30;
        return new double[] { tx - Math.cos(aim) * RADIUS + Math.cos(a) * reach,
                ty - Math.sin(aim) * RADIUS + Math.sin(a) * reach, a };
    }

    private void remember() { fromX = x; fromY = y; fromAngle = angle; fromScale = scale; }

    private void blend(double[] to, double toScale, double k) {
        x = fromX + (to[0] - fromX) * k;
        y = fromY + (to[1] - fromY) * k;
        angle = fromAngle + Math.atan2(Math.sin(to[2] - fromAngle), Math.cos(to[2] - fromAngle)) * k;
        scale = fromScale + (toScale - fromScale) * k;
    }

    private static double smooth(double k) { return k * k * (3 - 2 * k); }

    void update() {
        for (int i = fx.size() - 1; i >= 0; i--) if (++fx.get(i).age >= FX_LIFE + (fx.get(i).finisher ? 5 : 0)) fx.remove(i);
        if (phase == Phase.NONE) return;
        age++;
        t++;
        boolean attacking = phase == Phase.LAUNCH || phase == Phase.SWING;
        if (attacking) {
            // target tunggal: kalau sudah mati / hilang jauh, nggak pindah ke musuh lain, pedang langsung pulang
            if (!RoyalWizard.isLive(target) || Math.hypot(target.x - owner.x, target.y - owner.y) > 12 * gp.tileSize)
                startReturn();
            else aimAt();
        }
        switch (phase) {
            case LAUNCH: {
                double k = t / (double) LAUNCH;
                blend(swingPose(0), FIGHT_SCALE, k * k);                       // ancang-ancang lalu melesat
                if (t >= LAUNCH) { phase = Phase.SWING; t = 0; remember(); }
                break;
            }
            case SWING: {
                int windup = finisher() ? FINISH_WINDUP : WINDUP, slash = finisher() ? FINISH_SLASH : SLASH;
                int hold = finisher() ? FINISH_HOLD : HOLD;
                double big = finisher() ? FIGHT_SCALE + 0.5 : FIGHT_SCALE;
                if (t <= windup) blend(swingPose(0), big, smooth(t / (double) windup));
                else if (t <= windup + slash) {
                    double k = (t - windup) / (double) slash;
                    double[] p = swingPose(1 - (1 - k) * (1 - k) * (1 - k));
                    x = p[0]; y = p[1]; angle = p[2]; scale = big;
                    if (t == windup + 1) { addSlash(); gp.playSEAt(target, "SwordSfx1.wav"); }
                    if (t == windup + 2) hit();
                } else {
                    double[] p = swingPose(1);
                    x = p[0]; y = p[1]; angle = p[2];
                }
                if (t >= windup + slash + hold) {
                    remember();
                    t = 0;
                    if (finisher()) startReturn(); else swing++;
                }
                break;
            }
            case RETURN: {
                double k = smooth(t / (double) RETURN);
                blend(home(), HOME_SCALE, k);
                if (t >= RETURN) { phase = Phase.LAND; t = 0; trail.clear(); }
                break;
            }
            default:
                if (t >= LAND) { phase = Phase.NONE; target = null; }
        }
        if (swordAway()) {
            trail.addFirst(new double[] { x, y, angle, scale });
            while (trail.size() > 5) trail.removeLast();
        }
    }

    private void startReturn() {
        remember();
        phase = Phase.RETURN;
        t = 0;
    }

    private void addSlash() {
        Fx f = new Fx();
        f.img = arcs[dir][state()];
        f.glow = glows[dir][state()];
        f.x = tx - Math.cos(aim) * RADIUS;
        f.y = ty - Math.sin(aim) * RADIUS;
        f.tx = tx;
        f.ty = ty;
        double[] cardinal = { Math.PI / 2, -Math.PI / 2, Math.PI, 0 };
        f.turn = aim - cardinal[dir];
        f.finisher = finisher();
        f.scale = f.finisher ? 3.6 : 2.6;
        fx.add(f);
    }

    private void hit() {
        if (!RoyalWizard.isLive(target)) return;
        Item.HeroGear gear = gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST);
        int damage = intent.damage(target, gear.scaleDamage(finisher() ? FINISH_DAMAGE : DAMAGE));   // + bonus Sword Intent
        gear.struck = target;
        target.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.SWORD_TAOIST);
        target.takeDamageFromGuardian(damage, null);
        if (target.life > 0 && !target.isDead) target.noRewardKill = false;
    }

    // ── gambar ──

    /** true = pedang masih dekat kaki, digambar di belakang badan. */
    private boolean underBody() {
        double[] h = home();
        return Math.hypot(x - h[0], y - h[1]) < 28;
    }

    void drawUnder(Graphics2D g2) {
        if (swordAway() && underBody()) drawSword(g2);
    }

    void drawOver(Graphics2D g2) {
        if (swordAway() && !underBody()) drawSword(g2);
        if (fx.isEmpty()) return;
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        for (Fx f : fx) {
            float a = Math.max(0f, 1f - f.age / (float) (FX_LIFE + (f.finisher ? 5 : 0)));
            double grow = 1 + f.age * 0.025;
            drawArc(g, f.glow, f, ox, oy, f.scale * grow * 1.14, a * 0.75f);
            drawArc(g, f.img, f, ox, oy, f.scale * grow, a);
            // percikan di badan target
            int cx = (int) f.tx + ox, cy = (int) f.ty + oy, rays = f.finisher ? 12 : 6;
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
            for (int i = 0; i < rays; i++) {
                double an = i * 2 * Math.PI / rays + f.turn + 0.4;
                for (int k = 0; k < 3; k++) {
                    double r = 6 + f.age * (f.finisher ? 5 : 3) + k * 5;
                    g.setColor(k == 2 ? Color.WHITE : new Color(120, 205, 255));
                    g.fillRect((int) (cx + Math.cos(an) * r) - 1, (int) (cy + Math.sin(an) * r) - 1, 3, 3);
                }
            }
            g.setComposite(AlphaComposite.SrcOver);
        }
        g.dispose();
    }

    private void drawArc(Graphics2D g, BufferedImage img, Fx f, int ox, int oy, double sc, float alpha) {
        Graphics2D c = (Graphics2D) g.create();
        c.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        c.translate(f.x + ox, f.y + oy);
        c.rotate(f.turn);
        c.scale(sc, sc);
        c.drawImage(img, -32, -36, null);           // pusat lingkar sabit di dalam sprite 64x64
        c.dispose();
    }

    private void drawSword(Graphics2D g2) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        double[][] poses = trail.toArray(new double[0][]);
        for (int i = poses.length - 1; i >= 0; i--) {             // bayangan susulan, lalu pedangnya
            double[] p = poses[i];
            float alpha = i == 0 ? 1f : 0.45f - i * 0.08f;
            AffineTransform at = new AffineTransform();
            at.translate(p[0] + ox, p[1] + oy);
            at.rotate(p[2]);
            at.scale(p[3], p[3]);
            at.translate(-blade.getWidth() / 2.0, -blade.getHeight() / 2.0);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.05f, alpha)));
            g.drawImage(blade, at, null);
        }
        g.dispose();
    }

    /** Pusaran angin roh di bawah kaki; front = separuh cincin yang di depan badan. cx, cy = titik telapak (layar). */
    void drawWind(Graphics2D g2, int cx, int cy, boolean front) {
        if (phase == Phase.NONE) return;
        float fade = phase == Phase.LAND ? 1f - t / (float) LAND : Math.min(1f, age / (float) LAUNCH);
        double spread = phase == Phase.LAND ? 1 + t * 0.12 : 1;               // mendarat: angin menyebar
        Graphics2D g = (Graphics2D) g2.create();
        for (int ring = 0; ring < 3; ring++) {
            double rx = (30 - ring * 7) * spread, ry = rx * 0.32, yy = cy + ring * 8;
            for (int arm = 0; arm < 2; arm++) {
                double head = age * (0.32 + ring * 0.05) + arm * Math.PI + ring * 2.1;
                for (int k = 0; k < 14; k++) {
                    double a = head - k * 0.16;
                    if ((Math.sin(a) >= 0) != front) continue;
                    int alpha = (int) ((230 - k * 15) * fade), size = k < 4 ? 4 : k < 9 ? 3 : 2;
                    if (alpha <= 0) continue;
                    g.setColor(k < 3 ? new Color(240, 252, 255, alpha) : new Color(135, 220, 255, alpha));
                    g.fillRect((int) (cx + Math.cos(a) * rx) - size / 2, (int) (yy + Math.sin(a) * ry) - size / 2, size, size);
                }
            }
        }
        if (!front)                                                           // hembusan turun
            for (int i = 0; i < 6; i++) {
                int p = (age * 2 + i * 7) % 24;
                g.setColor(new Color(170, 232, 255, Math.max(0, (int) ((170 - p * 7) * fade))));
                g.fillRect(cx - 20 + i * 8 + (i < 3 ? -p / 4 : p / 4), cy + 2 + p, 2, 6);
            }
        g.dispose();
    }
}
