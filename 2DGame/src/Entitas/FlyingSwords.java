package Entitas;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Serangan Sword Taoist: beberapa pedang muncul melayang di dekatnya, membidik, lalu melesat menebas musuh.
 * Jenis pedangnya diacak tiap serangan (cuma pedang: bukan pedang tulang, bukan kapak).
 */
final class FlyingSwords {

    private static final int SWORDS = 3;            // jumlah pedang per serangan
    private static final int DAMAGE = 60;           // damage per pedang
    private static final int APPEAR = 16;           // muncul
    private static final int AIM = 18;              // membidik
    private static final int STAGGER = 9;           // jeda lesatan antar pedang
    private static final int SLASH = 12;            // lama kilatan tebasan
    private static final double SPEED = 20;         // piksel per tick
    private static final double OVERSHOOT = 70;     // terus melaju sesudah menembus musuh
    private static final int LENGTH = 46;           // panjang pedang di layar

    /** Gambar + sudut ujung bilah di file aslinya (0 = kanan, 90 = bawah). */
    private static final class Kind {
        final BufferedImage img;
        final double angle;
        Kind(BufferedImage img, double angle) { this.img = img; this.angle = angle; }
    }

    private static final class Sword {
        Kind kind;
        Entity target;
        double x, y, angle, vx, vy, travel, range;
        int age, delay, slash;
        boolean dashing, hit;
        double slashX, slashY, slashAngle;
    }

    private final GamePanel gp;
    private final SwordIntent intent;
    private final List<Kind> kinds = new ArrayList<>();
    private final List<Sword> swords = new ArrayList<>();

    FlyingSwords(GamePanel gp, SwordIntent intent) {
        this.gp = gp;
        this.intent = intent;
        add("/Aset/SwordTaoist/pedang.png", 0);     // pedang biru Taoist
        add("/Aset/BasicSword.png", -45);
        add("/drop/fishing/coral_cutlass.png", -45);     // Coral Cutlass
        add("/Aset/SwordLeft (1).png", 180);        // pedang putih
    }

    private void add(String path, double angle) {
        try (InputStream in = FlyingSwords.class.getResourceAsStream(path)) {
            if (in == null) {
                System.err.println("[FlyingSwords] gambar nggak ketemu: " + path);
                return;
            }
            kinds.add(new Kind(trim(ImageIO.read(in)), angle));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static BufferedImage trim(BufferedImage src) {
        int x0 = src.getWidth(), y0 = src.getHeight(), x1 = -1, y1 = -1;
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++)
                if ((src.getRGB(x, y) >>> 24) > 40) {
                    x0 = Math.min(x0, x); x1 = Math.max(x1, x);
                    y0 = Math.min(y0, y); y1 = Math.max(y1, y);
                }
        return x1 < 0 ? src : src.getSubimage(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    boolean busy() {
        return !swords.isEmpty();
    }

    /** Panggil pedang di sekitar (cx, cy). */
    void cast(double cx, double cy, Entity target) {
        if (kinds.isEmpty()) return;
        List<Kind> mix = new ArrayList<>(kinds);
        Collections.shuffle(mix);
        double[][] spots = { { 0, -58 }, { -50, -24 }, { 50, -24 } };   // atas, kiri, kanan
        for (int i = 0; i < SWORDS; i++) {
            Sword s = new Sword();
            s.kind = mix.get(i % mix.size());
            s.target = target;
            s.x = cx + spots[i % spots.length][0];
            s.y = cy + spots[i % spots.length][1];
            s.delay = i * STAGGER;
            s.angle = Math.atan2(cy(target) - s.y, cx(target) - s.x);
            swords.add(s);
        }
    }

    /** nearest = musuh pengganti kalau target pedang keburu mati sebelum melesat (boleh null). */
    void update(Entity nearest) {
        for (int i = swords.size() - 1; i >= 0; i--) {
            Sword s = swords.get(i);
            s.age++;
            if (s.slash > 0) s.slash--;
            if (!s.dashing) {
                if (!RoyalWizard.isLive(s.target)) s.target = nearest;
                if (s.target == null) { swords.remove(i); continue; }
                double dx = cx(s.target) - s.x, dy = cy(s.target) - s.y;
                s.angle = Math.atan2(dy, dx);
                if (s.age >= APPEAR + AIM + s.delay) {
                    s.dashing = true;
                    s.vx = Math.cos(s.angle) * SPEED;
                    s.vy = Math.sin(s.angle) * SPEED;
                    s.range = Math.hypot(dx, dy) + OVERSHOOT;
                    gp.playSEAt(s.target, "SwordSfx1.wav");
                }
                continue;
            }
            if (s.travel < s.range) {
                double px = s.x, py = s.y;
                s.x += s.vx;
                s.y += s.vy;
                s.travel += SPEED;
                if (!s.hit && RoyalWizard.isLive(s.target) && near(px, py, s.x, s.y, s.target)) hit(s);
            } else if (s.slash == 0) {
                swords.remove(i);
            }
        }
    }

    /** Lintasan pedang tick ini lewat dekat badan target. */
    private boolean near(double x1, double y1, double x2, double y2, Entity t) {
        double dx = x2 - x1, dy = y2 - y1, len = dx * dx + dy * dy;
        double k = len == 0 ? 0 : Math.max(0, Math.min(1, ((cx(t) - x1) * dx + (cy(t) - y1) * dy) / len));
        double reach = Math.max(t.solidArea.width, t.solidArea.height) / 2.0 + 10;
        return Math.hypot(x1 + dx * k - cx(t), y1 + dy * k - cy(t)) <= reach;
    }

    private void hit(Sword s) {
        Entity t = s.target;
        s.hit = true;
        s.slash = SLASH;
        s.slashX = cx(t);
        s.slashY = cy(t);
        s.slashAngle = s.angle;
        int damage = gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).scaleDamage(DAMAGE);
        damage = intent.damage(t, damage);
        gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).struck = t;
        t.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.SWORD_TAOIST);
        gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).grave().strike(t, damage, true, d -> t.takeDamageFromGuardian(d, null));
        if (t.life > 0 && !t.isDead) t.noRewardKill = false;
        if (t.life > 0 && !t.isDead) t.noRewardKill = false;
    }

    private static double cx(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2.0; }
    private static double cy(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2.0; }

    void draw(Graphics2D g2) {
        if (swords.isEmpty()) return;
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (Sword s : swords) {
            if (s.travel < s.range || !s.dashing) drawSword(g, s, ox, oy);
            if (s.slash > 0) drawSlash(g, s, ox, oy);
        }
        g.dispose();
    }

    private void drawSword(Graphics2D g, Sword s, int ox, int oy) {
        double grow = Math.min(1.0, s.age / (double) APPEAR);
        double sx = s.x + ox, sy = s.y + oy;
        if (!s.dashing) sy += Math.sin(s.age * 0.18 + s.delay) * 3;
        BufferedImage img = s.kind.img;
        double own = Math.toRadians(s.kind.angle);
        // panjang bilah di gambar asli (diagonal kalau gambarnya miring)
        double len = s.kind.angle % 90 == 0 ? Math.max(img.getWidth(), img.getHeight())
                : Math.hypot(img.getWidth(), img.getHeight()) * 0.92;
        double scale = LENGTH / len * (0.5 + 0.5 * grow);

        Graphics2D c = (Graphics2D) g.create();
        c.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) grow));
        if (s.dashing) {                                    // jejak qi di belakang pedang
            c.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int k = 1; k <= 4; k++) {
                c.setColor(new Color(130, 220, 255, 110 - k * 22));
                c.drawLine((int) (sx - s.vx * (k - 1) - Math.cos(s.angle) * 20), (int) (sy - s.vy * (k - 1) - Math.sin(s.angle) * 20),
                        (int) (sx - s.vx * k - Math.cos(s.angle) * 20), (int) (sy - s.vy * k - Math.sin(s.angle) * 20));
            }
        } else {                                            // pendar biru waktu melayang
            c.setColor(new Color(110, 200, 255, 60));
            c.fillOval((int) sx - 18, (int) sy - 18, 36, 36);
        }
        AffineTransform at = new AffineTransform();
        at.translate(sx, sy);
        at.rotate(s.angle - own);
        at.scale(scale, scale);
        at.translate(-img.getWidth() / 2.0, -img.getHeight() / 2.0);
        c.drawImage(img, at, null);
        c.dispose();
    }

    /** Kilatan tebasan sabit memotong badan musuh. */
    private void drawSlash(Graphics2D g, Sword s, int ox, int oy) {
        float a = s.slash / (float) SLASH;
        Graphics2D c = (Graphics2D) g.create();
        c.translate(s.slashX + ox, s.slashY + oy);
        c.rotate(s.slashAngle);
        int r = 26 + (SLASH - s.slash) * 2;
        c.setStroke(new BasicStroke(7 * a, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        c.setColor(new Color(110, 190, 255, (int) (220 * a)));
        c.drawArc(-r, -r, r * 2, r * 2, -70, 140);
        c.setStroke(new BasicStroke(3 * a, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        c.setColor(new Color(245, 252, 255, (int) (255 * a)));
        c.drawArc(-r, -r, r * 2, r * 2, -55, 110);
        c.dispose();
    }
}
