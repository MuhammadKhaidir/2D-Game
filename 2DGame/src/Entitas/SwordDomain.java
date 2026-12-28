package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Sword Domain: 4 pedang biru yang "hidup", melayang acak di sekitar Sword Taoist. Musuh mendekat: tiap pedang
 * melesat menusuk, lalu mundur atau putar balik dan menusuk lagi. Semua proyektil musuh yang masuk radius ditangkis
 * (cuma dipanggil dari kode proyektil, jadi serangan jarak dekat nggak bisa memicunya).
 */
final class SwordDomain {

    private static final int SWORDS = 5, DAMAGE = 50, LENGTH = 40, HOVER = 20;
    private static final double RADIUS_TILES = 1.6, ATTACK_TILES = 10;
    private static final double DRIFT = 2.6, STAB = 11, TURN_SPEED = 6, TURN_RATE = 0.22;

    private enum Mode { DRIFT, STAB, PULL, TURN, BLOCK }

    /** Posisi relatif terhadap badan Taoist, jadi ikut pindah waktu dia jalan / teleport. */
    private static final class Blade {
        double x, y, vx, vy, angle, goalX, goalY, travel, range;
        int timer;
        boolean hit;
        Mode mode = Mode.DRIFT;
    }

    private final GamePanel gp;
    private final SwordTaoist owner;
    private final SwordIntent intent;
    private BufferedImage blade;                       // pedang biru, ujungnya ke kanan
    private final Blade[] blades = new Blade[SWORDS];

    SwordDomain(GamePanel gp, SwordTaoist owner, SwordIntent intent) {
        this.gp = gp;
        this.owner = owner;
        this.intent = intent;
        for (int i = 0; i < SWORDS; i++) {
            Blade b = blades[i] = new Blade();
            double a = i * 2 * Math.PI / SWORDS;
            b.x = Math.cos(a) * gp.tileSize;
            b.y = Math.sin(a) * gp.tileSize;
            b.angle = a;
        }
        try {
            blade = ImageIO.read(SwordDomain.class.getResourceAsStream("/Aset/SwordTaoist/pedang.png"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private double cx() { return owner.x + owner.solidArea.x + owner.solidArea.width / 2.0; }
    private double cy() { return owner.y + owner.solidArea.y + owner.solidArea.height / 2.0; }

    void update(Entity enemy) {
        double ex = 0, ey = 0;
        if (enemy != null && enemy.solidArea != null) {
            ex = enemy.x + enemy.solidArea.x + enemy.solidArea.width / 2.0 - cx();
            ey = enemy.y + enemy.solidArea.y + enemy.solidArea.height / 2.0 - cy();
            if (Math.hypot(ex, ey) > ATTACK_TILES * gp.tileSize) enemy = null;
        } else enemy = null;
        for (Blade b : blades) step(b, enemy, ex, ey);
    }

    private void step(Blade b, Entity enemy, double ex, double ey) {
        if (b.mode == Mode.BLOCK) {
            if (--b.timer <= 0) b.mode = Mode.DRIFT;
        } else if (enemy == null) {
            b.mode = Mode.DRIFT;
        }
        double aim = Math.atan2(ey - b.y, ex - b.x), dist = Math.hypot(ex - b.x, ey - b.y);
        switch (b.mode) {
            case DRIFT:
                if (enemy != null && Math.random() < 0.12) { stab(b, aim, dist); break; }
                drift(b);
                break;
            case STAB:
                double px = b.x, py = b.y;
                b.x += b.vx;
                b.y += b.vy;
                b.travel += STAB;
                if (!b.hit && pierces(px, py, b.x, b.y, ex, ey, enemy)) { b.hit = true; hit(enemy); }
                if (b.travel >= b.range) {                     // habis menembus: cabut mundur, atau putar balik
                    b.mode = Math.random() < 0.4 ? Mode.PULL : Mode.TURN;
                    b.timer = b.mode == Mode.PULL ? 10 : 45;
                }
                break;
            case PULL:                                         // mundur lurus, ujung tetap menghadap musuh
                b.angle = aim;
                b.x -= Math.cos(aim) * 6;
                b.y -= Math.sin(aim) * 6;
                if (--b.timer <= 0) stab(b, aim, Math.hypot(ex - b.x, ey - b.y));
                break;
            case TURN:                                         // melengkung balik sampai lurus ke musuh
                double diff = Math.atan2(Math.sin(aim - b.angle), Math.cos(aim - b.angle));
                b.angle += Math.max(-TURN_RATE, Math.min(TURN_RATE, diff));
                b.x += Math.cos(b.angle) * TURN_SPEED;
                b.y += Math.sin(b.angle) * TURN_SPEED;
                if (Math.abs(diff) < TURN_RATE || --b.timer <= 0) stab(b, aim, dist);
                break;
            default:                                           // BLOCK: melesat ke titik tangkisan
                b.x += (b.goalX - b.x) * 0.45;
                b.y += (b.goalY - b.y) * 0.45;
        }
    }

    private void stab(Blade b, double aim, double dist) {
        b.mode = Mode.STAB;
        b.angle = aim;
        b.vx = Math.cos(aim) * STAB;
        b.vy = Math.sin(aim) * STAB;
        b.travel = 0;
        b.range = dist + gp.tileSize * (0.8 + Math.random() * 0.6);
        b.hit = false;
    }

    /** Melayang bebas ke titik acak di sekitar Taoist: atas, bawah, samping. */
    private void drift(Blade b) {
        if (--b.timer <= 0 || Math.hypot(b.goalX - b.x, b.goalY - b.y) < 6) {
            double a = Math.random() * Math.PI * 2, r = gp.tileSize * (0.6 + Math.random() * 1.0);
            b.goalX = Math.cos(a) * r;
            b.goalY = Math.sin(a) * r;
            b.timer = 30 + (int) (Math.random() * 60);
        }
        double d = Math.max(1, Math.hypot(b.goalX - b.x, b.goalY - b.y));
        b.vx += ((b.goalX - b.x) / d * DRIFT - b.vx) * 0.08;
        b.vy += ((b.goalY - b.y) / d * DRIFT - b.vy) * 0.08;
        b.x += b.vx;
        b.y += b.vy;
        double diff = Math.atan2(b.vy, b.vx) - b.angle;
        b.angle += Math.atan2(Math.sin(diff), Math.cos(diff)) * 0.15;   // ujung pelan-pelan ikut arah gerak
    }

    private static boolean pierces(double x1, double y1, double x2, double y2, double tx, double ty, Entity t) {
        double dx = x2 - x1, dy = y2 - y1, len = dx * dx + dy * dy;
        double k = len == 0 ? 0 : Math.max(0, Math.min(1, ((tx - x1) * dx + (ty - y1) * dy) / len));
        return Math.hypot(x1 + dx * k - tx, y1 + dy * k - ty) <= Math.max(t.solidArea.width, t.solidArea.height) / 2.0 + 10;
    }

    private void hit(Entity t) {
        if (!RoyalWizard.isLive(t)) return;
        Item.HeroGear gear = gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST);
        int damage = intent.damage(t, gear.scaleDamage(DAMAGE));
        gear.struck = t;
        t.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.SWORD_TAOIST);
        t.takeDamageFromGuardian(damage, null);
        if (t.life > 0 && !t.isDead) t.noRewardKill = false;
    }

    /** true = kotak proyektil masuk domain: proyektilnya harus dimusnahkan pemanggil. */
    boolean intercept(Rectangle box) {
        double x = cx(), y = cy(), r = RADIUS_TILES * gp.tileSize;
        double nx = Math.max(box.x, Math.min(x, box.x + box.width));
        double ny = Math.max(box.y, Math.min(y, box.y + box.height));
        if (Math.hypot(nx - x, ny - y) > r) return false;
        Blade near = blades[0];                        // pedang terdekat melesat menangkis
        for (Blade b : blades)
            if (Math.hypot(b.x - (nx - x), b.y - (ny - y)) < Math.hypot(near.x - (nx - x), near.y - (ny - y))) near = b;
        near.mode = Mode.BLOCK;
        near.timer = 8;
        near.goalX = nx - x;
        near.goalY = ny - y;
        near.angle = Math.atan2(near.goalY - near.y, near.goalX - near.x);
        gp.playSEAt(owner, "SwordSfx1.wav");
        return true;
    }

    /** front = pedang yang posisinya di depan badan. */
    void draw(Graphics2D g2, boolean front) {
        double ox = gp.player.screenX - gp.player.x + cx(), oy = gp.player.screenY - gp.player.y + cy() - HOVER;
        for (Blade b : blades) {
            if ((b.y >= 0) != front) continue;
            int x = (int) (b.x + ox), y = (int) (b.y + oy);
            Graphics2D g = (Graphics2D) g2.create();
            g.setColor(new Color(110, 200, 255, 60));
            g.fillOval(x - 14, y - 14, 28, 28);
            if (b.mode != Mode.DRIFT) {                       // jejak qi waktu melesat
                g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(130, 220, 255, 110));
                g.drawLine(x, y, x - (int) (Math.cos(b.angle) * 34), y - (int) (Math.sin(b.angle) * 34));
            }
            AffineTransform at = new AffineTransform();
            at.translate(x, y);
            at.rotate(b.angle);
            double sc = LENGTH / (double) Math.max(blade.getWidth(), blade.getHeight());
            at.scale(sc, sc);
            at.translate(-blade.getWidth() / 2.0, -blade.getHeight() / 2.0);
            g.drawImage(blade, at, null);
            g.dispose();
        }
    }
}
