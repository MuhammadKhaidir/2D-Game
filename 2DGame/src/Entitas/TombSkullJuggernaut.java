package Entitas;

import Main.GamePanel;
import java.awt.*;
import java.awt.image.BufferedImage;

/**
 * Skull Juggernaut versi domain Tomb. Turunan Skeleton supaya ikut daftar skeleton domain (bisa dipukul, kena skill,
 * jadi sasaran pahlawan / minion), tapi gambar, gerak, dan serangannya punya juggernaut.
 */
public class TombSkullJuggernaut extends Skeleton {

    private static final int SIZE = 192, FOOT_X = 96, FOOT_Y = 156;
    private static final int HP = 2000, DAMAGE = 40;
    private static final int PAUSE = 30, RESPAWN = 30 * 60, CHASE = 420;

    private static BufferedImage[][] walk, attack, death, idle;

    private final JuggernautImpactFx impact = new JuggernautImpactFx();
    private int frame, tick, pause, clock, dying = -1, respawnWait;
    private boolean attacking, moving;
    private double accX, accY;

    public TombSkullJuggernaut(GamePanel gp) {
        super(gp);
        if (walk == null) {
            walk = ZombieJuggernaut.load("SkullJuggernaut", "walk", SkullJuggernaut.WALK_FRAMES);
            attack = ZombieJuggernaut.load("SkullJuggernaut", "attack", SkullJuggernaut.ATTACK_TICKS.length);
            death = ZombieJuggernaut.load("SkullJuggernaut", "death", 6);
            idle = ZombieJuggernaut.load("SkullJuggernaut", "idle", SkullJuggernaut.IDLE_FRAMES);
        }
        maxLife = life = HP;
        getExpValue = 300;
        coinDrop = 50;
        noDrop = true;
    }

    @Override
    public void update() {
        clock++;
        impact.tick();
        if (!alive) {
            dying++;
            if (dying >= RESPAWN && !noRespawn) respawn();
            return;
        }
        if (life <= 0) { die(); return; }
        moving = false;
        if (pause > 0) pause--;

        Entity target = target();
        double dx = 0, dy = 0;
        if (target != null) {
            dx = Tamed.MinionTargeting.centerX(target) - Tamed.MinionTargeting.centerX(this);
            dy = Tamed.MinionTargeting.centerY(target) - Tamed.MinionTargeting.centerY(this);
        }
        double dist = Math.hypot(dx, dy);
        int reach = gp.tileSize + gp.tileSize / 4;

        if (attacking) {
            if (++tick < SkullJuggernaut.ATTACK_TICKS[frame]) return;
            tick = 0;
            frame++;
            if (frame == SkullJuggernaut.SWING_FRAME) gp.playSEAt(this, "AxeSlash.wav");
            if (frame == SkullJuggernaut.HIT_FRAME) hit(target, dist, reach);
            if (frame >= SkullJuggernaut.ATTACK_TICKS.length) {
                attacking = false;
                frame = 0;
                pause = PAUSE;
            }
            return;
        }

        if (target == null || dist > CHASE) { frame = 0; return; }
        if (dist <= reach) {
            face(dx, dy);
            if (pause == 0) { attacking = true; frame = tick = 0; }
            return;
        }

        moving = true;
        face(dx, dy);
        accX += dx / dist * SkullJuggernaut.WALK_PACE;
        accY += dy / dist * SkullJuggernaut.WALK_PACE;
        int stepX = (int) accX, stepY = (int) accY;
        accX -= stepX;
        accY -= stepY;
        if (free(stepX, 0)) x += stepX;
        if (free(0, stepY)) y += stepY;
        if (++tick >= SkullJuggernaut.FRAME_TICKS) {
            tick = 0;
            frame = (frame + 1) % SkullJuggernaut.WALK_FRAMES;
        }
    }

    private Entity target() {
        Entity best = gp.player.isDead ? null : gp.player;
        double d = best == null ? Double.MAX_VALUE : Tamed.MinionTargeting.distance(this, best);
        java.util.List<Entity> others = new java.util.ArrayList<>(gp.heroEscort.followers());
        if (gp.deathTotemManager != null) others.addAll(gp.deathTotemManager.getMinions());
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.swordTaoist)) others.add(gp.swordTaoist);
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.elf)) others.add(gp.elf);
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.knifeThrower)) others.add(gp.knifeThrower);
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.pendekar)) others.add(gp.pendekar);
        for (Entity e : others) {
            if (e == null || e.isDead || e.life <= 0 || e.solidArea == null) continue;
            double n = Tamed.MinionTargeting.distance(this, e);
            if (n < d) { d = n; best = e; }
        }
        return best;
    }

    private boolean free(int dx, int dy) {
        return !gp.domainManager.checkCollision(new Rectangle(x + solidArea.x + dx, y + solidArea.y + dy,
                solidArea.width, solidArea.height));
    }

    /** Sama kayak SkullJuggernaut.face: ada jeda ambang biar gak kedip waktu jalan serong. */
    private void face(double dx, double dy) {
        boolean side = "left".equals(direction) || "right".equals(direction);
        double ax = Math.abs(dx), ay = Math.abs(dy);
        if (side ? ay > ax * 1.25 : ax <= ay * 1.25) direction = dy > 0 ? "down" : "up";
        else direction = dx > 0 ? "right" : "left";
    }

    private int row() {
        return "up".equals(direction) ? 1 : "left".equals(direction) ? 2 : "right".equals(direction) ? 3 : 0;
    }

    private int footY() { return y - gp.tileSize / 3 + 45 * (gp.tileSize * 2) / 64; }

    private void hit(Entity target, double dist, int reach) {
        int[] p = SkullJuggernaut.HIT_POINT[row()];
        impact.start(x + gp.tileSize / 2 + p[0], footY() + p[1], 1.5);
        gp.playSEAt(this, "GolemSmash.wav");
        if (target != null && dist <= reach + 10) Tamed.MinionTargeting.applyDamage(gp, target, DAMAGE, this);
    }

    @Override
    public void takeDamage(int dmg) {
        if (!alive) return;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);
        life -= dmg;
        if (life <= 0) die();
    }

    private void die() {
        life = 0;
        alive = false;
        isDead = true;
        attacking = false;
        dying = 0;
        solidArea.x = -9999;
        solidArea.y = -9999;
        gp.player.killMonster(this);
    }

    @Override
    public void respawn() {
        alive = true;
        isDead = false;
        life = maxLife;
        x = spawnX;
        y = spawnY;
        direction = "down";
        dying = -1;
        frame = tick = pause = 0;
        solidArea.x = solidAreaDefaultX;
        solidArea.y = solidAreaDefaultY;
    }

    /** Badannya berat: gak kedorong. */
    @Override
    public void knockbackFrom(Entity attacker) { }

    @Override
    public void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        impact.drawGround(g2, impact.worldX + ox, impact.worldY + oy, ts, 1.5);
        int linger = 6 * 8 + 80 + 40;                       // animasi mati + tergeletak + memudar
        if (!alive && dying >= linger) return;

        int cx = x + ox + ts / 2, foot = footY() + oy;
        BufferedImage img = !alive ? death[row()][Math.min(5, dying / 8)]
                : attacking ? attack[row()][Math.min(SkullJuggernaut.ATTACK_TICKS.length - 1, frame)]
                : moving ? walk[row()][frame] : idle[row()][clock / 6 % SkullJuggernaut.IDLE_FRAMES];
        if (img == null) return;
        float alpha = alive ? 1f : Math.min(1f, (linger - dying) / 40f);

        Zombie.drawGroundShadow(g2, cx, foot, SIZE, alpha);
        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, alpha)));
        Gfx.Fx.sprite(g2, img, cx - FOOT_X, foot - FOOT_Y);
        g2.setComposite(old);

        impact.drawAir(g2, impact.worldX + ox, impact.worldY + oy, ts);
        if (!alive || life >= maxLife) return;
        int top = foot - 90;
        g2.setColor(new Color(15, 20, 15, 220));
        g2.fillRect(cx - 36, top - 1, 72, 8);
        g2.setColor(new Color(110, 190, 60));
        g2.fillRect(cx - 35, top, 70 * life / maxLife, 6);
    }
}
