package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;

import Main.GamePanel;
import Object.Weapon;

/** Nyx the Shadowblade: hero assassin yang didapat dari spin dan dipanggil lewat menu tombol J. */
public class Nyx extends Entity {

    private static final int HOME_COL = 697, HOME_ROW = 157;
    private static final Rectangle SIGHT_BOX = new Rectangle(-4, -4, 8, 8);

    // Assassin: HP lebih rendah dari Juggernaut, tetapi serangannya cepat dan punya 20% dodge.
    private static final int MAX_LIFE = 1800;
    private static final int HIT_DAMAGE = 105;
    private static final int DODGE_CHANCE_PERCENT = 20;
    private static final int RESPAWN_TICKS = 600;
    private static final int ATTACK_COOLDOWN = 8;
    private static final double MOVE_SPEED = 2.2;
    private static final double ATTACK_TILES = 0.85;
    private static final int SIGHT_TILES = 8;
    private static final int LEASH_TILES = 12;
    private static final int STOP_TILES = 2;
    private static final int FAR_TILES = 16;
    private static final int ACTIVE_TILES = 30;

    private enum State { POST, FOLLOW, RETURN }

    private static NyxLook sharedLook;
    private static Weapon sword;

    private final GamePanel gp;
    private final NyxLook look;
    private final NyxAttack attack = new NyxAttack();
    private final RaiderPathing path;
    private final Random random = new Random();

    private State state = State.POST;
    private Entity enemy;
    private Entity attackTarget;
    private int homeX, homeY;
    private int facing = 0; // 0 bawah, 1 atas, 2 kiri, 3 kanan
    private int animTick = 0;
    private int attackCooldown = 0;
    private int dodgeTimer = 0;
    private boolean moving = false;

    /** Pedang dasar player, dibuat sekali untuk semua frame Nyx. */
    static synchronized Weapon sword() {
        if (sword == null) sword = new Weapon("Basic Sword", "Sword");
        return sword;
    }

    /** Frame badan + senjata dengan layer senjata belakang/depan yang sama seperti player. */
    static void drawFrame(Graphics2D g2, BufferedImage body, String state, String dir,
                          int frame, int x, int y, int size) {
        Weapon w = sword();
        HeldWeapon.draw(g2, w, true, state, dir, frame, body, x, y, size);
        if ("up".equals(dir)) HeldWeapon.draw(g2, w, false, state, dir, frame, body, x, y, size);
        Gfx.Fx.sprite(g2, body, x, y, size, size);
        if (!"up".equals(dir)) HeldWeapon.draw(g2, w, false, state, dir, frame, body, x, y, size);
    }

    private Nyx(GamePanel gp) {
        super(gp);
        this.gp = gp;
        if (sharedLook == null) sharedLook = NyxLook.get();
        this.look = sharedLook;
        this.path = new RaiderPathing(gp, this);
        this.name = "Nyx";
        this.maxLife = MAX_LIFE;
        this.life = MAX_LIFE;
        this.solidArea = new Rectangle(8, 16, 32, 32);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
    }

    /** Portrait untuk daftar spin. */
    public static BufferedImage portrait() {
        return NyxLook.get().idle[0][0];
    }

    /** Spawn di pos awal istana setelah Nyx didapat dari gacha. */
    public static Nyx spawn(GamePanel gp) {
        Nyx n = new Nyx(gp);
        int ts = gp.tileSize;
        n.x = HOME_COL * ts;
        n.y = HOME_ROW * ts;
        search:
        for (int r = 0; r <= 10; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    int px = (HOME_COL + dx) * ts, py = (HOME_ROW + dy) * ts;
                    if (!gp.colision.isBlockedByWorld(n.solidArea, px, py)) {
                        n.x = px;
                        n.y = py;
                        break search;
                    }
                }
            }
        }
        n.homeX = n.x;
        n.homeY = n.y;
        return n;
    }

    public boolean isAlive() { return !isDead && life > 0; }
    public boolean isFollowing() { return isAlive() && state == State.FOLLOW; }
    public int getSortY() { return y + gp.tileSize; }

    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    public boolean isOnScreen() {
        if (!isAlive()) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -3 * ts && sx < gp.screenWidth + 3 * ts
                && sy > -3 * ts && sy < gp.screenHeight + 3 * ts;
    }

    /** Tombol J membuka pilihan hero; pilihan Nyx memanggil atau menyuruhnya pulang. */
    public void toggleCall() {
        if (!gp.inOutsideWorld() || isDead) return;
        if (state == State.FOLLOW) {
            state = State.RETURN;
            enemy = null;
            attackTarget = null;
            attack.cancel();
        } else {
            state = State.FOLLOW;
            if (distanceToPlayer() > FAR_TILES * gp.tileSize) warpNearPlayer();
        }
    }

    public void update() {
        if (isDead) {
            if (++respawnTimer >= RESPAWN_TICKS) respawn();
            return;
        }

        animTick++;
        if (dodgeTimer > 0) dodgeTimer--;
        if (attackCooldown > 0) attackCooldown--;

        // Kunci target sampai kedua tebasan selesai; gerakan target tidak membatalkan combo.
        if (attack.active()) {
            int hits = attack.update();
            while (hits-- > 0) {
                if (attackTarget != null && RoyalWizard.isLive(attackTarget)) {
                    hurt(attackTarget, HIT_DAMAGE);
                    gp.playSE("SwordSfx1.wav");
                }
            }
            if (!attack.active()) {
                attackTarget = null;
                attackCooldown = ATTACK_COOLDOWN;
            }
            moving = false;
            return;
        }

        if (state == State.FOLLOW && gp.player.isDead) state = State.RETURN;
        if (state == State.POST && distanceToPlayer() > ACTIVE_TILES * gp.tileSize) { moving = false; return; }

        if (state != State.RETURN) {
            if (!validEnemy(enemy)) enemy = null;
            // Scan kandidat secara berkala, bukan setiap frame saat tidak ada target.
            if (animTick % 8 == 0) {
                Entity candidate = findEnemy();
                if (candidate != null || enemy == null) enemy = candidate;
            }
            if (enemy != null) {
                if (edgeDistanceTo(enemy) <= ATTACK_TILES * gp.tileSize) {
                    moving = false;
                    face(enemy.x - x, enemy.y - y);
                    if (attackCooldown == 0) {
                        attackTarget = enemy;
                        attack.start(directionName());
                    }
                } else {
                    int oldX = x, oldY = y;
                    path.step(centerX(enemy) - centerX(), centerY(enemy) - centerY(), MOVE_SPEED);
                    moving = x != oldX || y != oldY;
                    if (moving) face(path.faceDX, path.faceDY);
                }
                return;
            }
        }

        if (state == State.FOLLOW) updateFollow();
        else if (state == State.RETURN) updateReturn();
        else moving = false;
    }

    private void updateFollow() {
        int dx = centerX(gp.player) - centerX();
        int dy = centerY(gp.player) - centerY();
        double distance = Math.hypot(dx, dy);
        if (distance <= STOP_TILES * gp.tileSize) {
            moving = false;
            face(dx, dy);
            return;
        }
        if (distance > FAR_TILES * gp.tileSize) {
            warpNearPlayer();
            return;
        }
        int oldX = x, oldY = y;
        path.step(dx, dy, MOVE_SPEED);
        moving = x != oldX || y != oldY;
        if (moving) face(path.faceDX, path.faceDY);
    }

    private void updateReturn() {
        int dx = homeX - x, dy = homeY - y;
        if (Math.hypot(dx, dy) <= gp.tileSize / 2.0) {
            x = homeX;
            y = homeY;
            state = State.POST;
            moving = false;
            enemy = null;
            return;
        }
        int oldX = x, oldY = y;
        path.step(dx, dy, MOVE_SPEED);
        moving = x != oldX || y != oldY;
        if (moving) face(path.faceDX, path.faceDY);
    }

    private Entity findEnemy() {
        if (!gp.inOutsideWorld()) return null;
        Entity best = null;
        double bestDistance = SIGHT_TILES * gp.tileSize;
        if (gp.monsters != null) {
            for (Entity candidate : gp.monsters) {
                if (!canSee(candidate)) continue;
                double d = distanceTo(candidate);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = candidate;
                }
            }
        }
        if (gp.guardians != null) {
            for (Guardian candidate : gp.guardians) {
                if (candidate == null || !candidate.isHostile() || !canSee(candidate)) continue;
                double d = distanceTo(candidate);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private boolean validEnemy(Entity e) {
        return e != null && e.solidArea != null && RoyalWizard.isLive(e)
                && distanceTo(e) <= LEASH_TILES * gp.tileSize;
    }

    private boolean canSee(Entity e) {
        if (e == null || e.solidArea == null || !RoyalWizard.isLive(e)) return false;
        double d = distanceTo(e);
        if (d > SIGHT_TILES * gp.tileSize) return false;
        int x0 = centerX(), y0 = centerY(), x1 = centerX(e), y1 = centerY(e);
        int steps = Math.max(1, (int) (d / 12));
        for (int i = 1; i < steps; i++) {
            int sx = x0 + (x1 - x0) * i / steps;
            int sy = y0 + (y1 - y0) * i / steps;
            if (gp.colision.isBlockedByWorld(SIGHT_BOX, sx, sy)) return false;
        }
        return true;
    }

    private double distanceTo(Entity e) {
        return Math.hypot(centerX(e) - centerX(), centerY(e) - centerY());
    }

    private double distanceToPlayer() { return Math.hypot(gp.player.x - x, gp.player.y - y); }

    private int centerX() { return x + solidArea.x + solidArea.width / 2; }
    private int centerY() { return y + solidArea.y + solidArea.height / 2; }
    private static int centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2; }
    private static int centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2; }

    private double edgeDistanceTo(Entity e) {
        int cx = centerX(), cy = centerY();
        int left = e.x + e.solidArea.x, top = e.y + e.solidArea.y;
        int nx = Math.max(left, Math.min(cx, left + e.solidArea.width));
        int ny = Math.max(top, Math.min(cy, top + e.solidArea.height));
        return Math.hypot(nx - cx, ny - cy);
    }

    private void hurt(Entity target, int damage) {
        if (target == null || !RoyalWizard.isLive(target)) return;
        if (target.life <= damage) target.noRewardKill = true;
        target.takeDamageFromGuardian(damage, null);
        if (target.life > 0 && !target.isDead) target.noRewardKill = false;
    }

    /** Serangan monster bisa dihindari dengan peluang 20%. */
    @Override
    public void takeDamage(int damage, player attacker) {
        if (isDead || damage <= 0) return;
        if (random.nextInt(100) < DODGE_CHANCE_PERCENT) {
            dodgeTimer = 18;
            return;
        }
        super.takeDamage(damage, attacker);
    }

    public void takeDamageFromMonster(int damage, Entity attacker) {
        if (attacker != null && RoyalWizard.isLive(attacker)) {
            enemy = attacker;
            state = State.FOLLOW; // Nyx membalas saat diserang, termasuk ketika sedang kembali ke pos.
        }
        takeDamage(damage, (player) null);
    }

    @Override
    public void takeDamageFromGuardian(int damage, Guardian attacker) {
        if (attacker != null && attacker.isHostile()) {
            enemy = attacker;
            state = State.FOLLOW;
        }
        takeDamage(damage, (player) null);
    }

    @Override
    public void onDeath() {
        respawnTimer = 0;
        enemy = null;
        attackTarget = null;
        attack.cancel();
        moving = false;
        state = State.POST;
    }

    @Override
    public void respawn() {
        super.respawn();
        x = homeX;
        y = homeY;
        respawnTimer = 0;
        enemy = null;
        attackTarget = null;
        attack.cancel();
        attackCooldown = 0;
        moving = false;
        state = State.POST;
    }

    private void warpNearPlayer() {
        int ts = gp.tileSize;
        int[] rings = { 4, 3, 2 };
        for (int ring : rings) {
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8;
                int nx = gp.player.x + (int) (Math.cos(a) * ring * ts);
                int ny = gp.player.y + (int) (Math.sin(a) * ring * ts);
                if (!gp.colision.isBlockedByWorld(solidArea, nx, ny)) {
                    x = nx;
                    y = ny;
                    return;
                }
            }
        }
    }

    private void face(int dx, int dy) {
        if (Math.abs(dy) > Math.abs(dx) * 2) facing = dy < 0 ? 1 : 0;
        else facing = dx < 0 ? 2 : 3;
    }

    private String directionName() {
        return facing == 1 ? "up" : facing == 2 ? "left" : facing == 3 ? "right" : "down";
    }

    public void draw(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX;
        int sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;

        int shadowW = ts - 20, shadowH = ts / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        if (!attack.draw(g2, look, drawX, drawY, size)) {
            String dir = directionName();
            BufferedImage body;
            String animation;
            int frame;
            if (moving) {
                animation = "walk";
                frame = (animTick / 7) % look.walk[facing].length;
                body = look.walk[facing][frame];
            } else {
                animation = "idle";
                frame = (animTick / 18) % 2;
                body = look.idle[facing][frame];
            }
            drawFrame(g2, body, animation, dir, frame, drawX, drawY, size);
        }

        if (life < maxLife) {
            int bw = 54, bh = 5, bx = drawX + (size - bw) / 2, by = drawY - 8;
            g2.setColor(new Color(20, 20, 24, 210));
            g2.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
            g2.setColor(new Color(150, 42, 42));
            g2.fillRect(bx, by, bw, bh);
            g2.setColor(new Color(70, 190, 95));
            g2.fillRect(bx, by, Math.max(0, Math.min(bw, (int) (bw * life / (double) maxLife))), bh);
        }

        if (dodgeTimer > 0) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            FontMetrics fm = g2.getFontMetrics();
            String label = "DODGE";
            g2.setColor(new Color(0, 0, 0, 180));
            g2.drawString(label, sx - fm.stringWidth(label) / 2 + 1, drawY - 12);
            g2.setColor(new Color(170, 225, 255));
            g2.drawString(label, sx - fm.stringWidth(label) / 2, drawY - 13);
        }

        if (Math.abs(x - gp.player.x) < 5 * ts && Math.abs(y - gp.player.y) < 5 * ts) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            int tx = sx - fm.stringWidth(name) / 2;
            int ty = drawY - (life < maxLife ? 10 : 2);
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(name, tx + 1, ty + 1);
            g2.setColor(new Color(190, 170, 255));
            g2.drawString(name, tx, ty);
        }
    }
}
