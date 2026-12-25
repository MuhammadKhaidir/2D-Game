package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Pendekar: sekutu player yang jaga di depan Rumah Penyihir.
 * Menghajar monster & tentara merah yang mendekat dengan kombo straight - straight - uppercut.
 * Semua musuh bisa menargetnya (lihat MinionTargeting). Gugur = bangkit lagi di pos.
 */
public class Pendekar extends Entity {

    // posisi jaga (px dunia): depan Rumah Penyihir, di samping titik keluar pintu
    private static final int HOME_X = 4200, HOME_Y = 4000;

    // ---- stat
    private static final int MAX_LIFE = 4000;
    private static final double DAMAGE_TAKEN = 0.70;     // damage masuk -30%
    private static final int STRAIGHT_DAMAGE = 90;
    private static final int UPPERCUT_DAMAGE = 260;
    private static final double RUN_SPEED = 3.0, WALK_SPEED = 1.4;
    private static final int AGGRO_TILES = 7;            // musuh sedekat ini diserang
    private static final int LEASH_TILES = 11;           // sejauh ini dari pos paling jauh ngejar
    private static final int REACH = 62;                 // jarak antar titik tengah biar pukulan kena
    private static final int COMBO_COOLDOWN = 24;        // tick (40 tick = 1 detik)
    private static final int RESPAWN_TICKS = 30 * 40;
    private static final int REGEN_WAIT = 5 * 40;

    // ---- sprite: frame 192x192, baris = bawah, atas, kiri, kanan
    private static final int FRAME = 192, FOOT_X = 96, FOOT_Y = 156;
    private static final int DOWN = 0, UP = 1, LEFT = 2, RIGHT = 3;
    private static final int TICK_MS = 25;
    private final BufferedImage[][] idle, walk, run;
    private final BufferedImage[][][] combo;             // [langkah][arah][frame]
    private static final int[] STRAIGHT_MS = { 40, 30, 30, 60, 20, 40, 60 };
    private static final int[][] COMBO_MS = { STRAIGHT_MS, STRAIGHT_MS, { 45, 80, 30, 30, 70, 90 } };
    private static final int[] HIT_FRAME = { 5, 5, 4 };

    private int dir = DOWN;
    private int anim;                    // penghitung tick buat idle / jalan / lari
    private boolean moving, running;
    private int step = -1;               // -1 = gak lagi mukul, 0..2 = langkah kombo
    private int stepMs;
    private boolean hitDone;
    private int cooldown;
    private Entity foe, ignored;
    private int ignoreTicks, stuck, quiet, deadTicks, flash;
    private double accX, accY;

    public Pendekar(GamePanel gp) {
        super(gp);
        name = "Pendekar";
        maxLife = MAX_LIFE;
        life = MAX_LIFE;
        x = HOME_X;
        y = HOME_Y;
        direction = "down";
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
        idle = load("idle");
        walk = load("jalan");
        run = load("lari");
        // straight kanan, straight kiri, uppercut
        combo = new BufferedImage[][][] { load("pukul_kanan"), load("pukul"), load("uppercut") };
    }

    private BufferedImage[][] load(String file) {
        try {
            BufferedImage sheet = ImageIO.read(getClass().getResourceAsStream("/Aset/Pendekar/" + file + ".png"));
            BufferedImage[][] out = new BufferedImage[4][sheet.getWidth() / FRAME];
            for (int r = 0; r < 4; r++)
                for (int c = 0; c < out[r].length; c++)
                    out[r][c] = sheet.getSubimage(c * FRAME, r * FRAME, FRAME, FRAME);
            return out;
        } catch (Exception e) {
            throw new IllegalStateException("Sprite pendekar gagal dimuat: " + file, e);
        }
    }

    public boolean isAlive() { return !isDead && life > 0; }

    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    // ================================================================ logika

    public void update() {
        anim++;
        moving = false;
        if (flash > 0) flash--;
        if (!isAlive()) {
            if (++deadTicks >= RESPAWN_TICKS) revive();
            return;
        }
        if (cooldown > 0) cooldown--;
        if (ignoreTicks > 0 && --ignoreTicks == 0) ignored = null;
        quiet++;
        if (quiet > REGEN_WAIT && anim % 20 == 0) life = Math.min(maxLife, life + maxLife / 100);

        if (step >= 0) { updateCombo(); return; }
        if (!valid(foe) || anim % 20 == 0) foe = findFoe();
        if (foe != null) chase();
        else goHome();
    }

    private boolean valid(Entity e) {
        if (e == null || e == ignored || !RoyalWizard.isLive(e)) return false;
        int ts = gp.tileSize;
        return Math.hypot(e.x - HOME_X, e.y - HOME_Y) <= LEASH_TILES * ts;
    }

    private Entity findFoe() {
        Entity best = null;
        double bestD = AGGRO_TILES * gp.tileSize * 2;
        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (!valid(m) || Tamed.MinionTargeting.distance(this, m) >= AGGRO_TILES * gp.tileSize) continue;
                double d = Tamed.MinionTargeting.distance(this, m);
                if (m instanceof Dummy) d += AGGRO_TILES * gp.tileSize;   // musuh asli selalu didahulukan
                if (d < bestD) { bestD = d; best = m; }
            }
        }
        if (gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g == null || !g.isHostile() || g.isHired() || !valid(g)
                        || Tamed.MinionTargeting.distance(this, g) >= AGGRO_TILES * gp.tileSize) continue;
                double d = Tamed.MinionTargeting.distance(this, g);
                if (d < bestD) { bestD = d; best = g; }
            }
        }
        return best;
    }

    private int dxTo(Entity e) { return Tamed.MinionTargeting.centerX(e) - Tamed.MinionTargeting.centerX(this); }
    private int dyTo(Entity e) { return Tamed.MinionTargeting.centerY(e) - Tamed.MinionTargeting.centerY(this); }

    private void chase() {
        int dx = dxTo(foe), dy = dyTo(foe);
        face(dx, dy);
        if (Math.hypot(dx, dy) <= REACH) {
            stuck = 0;
            if (cooldown == 0) startStep(0);
            return;
        }
        if (move(dx, dy, RUN_SPEED)) { running = true; stuck = 0; }
        else if (++stuck > 80) {          // buntu 2 detik: lupakan dulu musuh ini
            ignored = foe;
            ignoreTicks = 200;
            foe = null;
            stuck = 0;
        }
    }

    private void goHome() {
        int dx = HOME_X - x, dy = HOME_Y - y;
        if (Math.abs(dx) <= 2 && Math.abs(dy) <= 2) { dir = DOWN; direction = "down"; stuck = 0; return; }
        face(dx, dy);
        if (move(dx, dy, WALK_SPEED)) { running = false; stuck = 0; }
        else if (++stuck > 160) { x = HOME_X; y = HOME_Y; stuck = 0; }
    }

    private boolean move(int dx, int dy, double speed) {
        double len = Math.hypot(dx, dy);
        if (len < 1) return false;
        double s = Math.min(speed, len);
        accX += dx / len * s;
        accY += dy / len * s;
        int mx = (int) accX, my = (int) accY;
        accX -= mx;
        accY -= my;
        if (mx == 0 && my == 0) return moving = true;
        boolean movedX = mx != 0 && !blocked(x + mx, y);
        if (movedX) x += mx;
        boolean movedY = my != 0 && !blocked(x, y + my);
        if (movedY) y += my;
        moving = movedX || movedY;
        return moving;
    }

    private boolean blocked(int nx, int ny) {
        if (gp.colision.isBlockedByWorld(solidArea, nx, ny)) return true;
        if (gp.colision.blockedByGuardian(this, nx, ny) || gp.colision.blockedByRoyalWizard(this, nx, ny)) return true;
        Rectangle cur = getBodyBox();
        Rectangle next = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        if (hits(cur, next, gp.player)) return true;
        if (gp.monsters != null)
            for (Entity m : gp.monsters)
                if (m != null && RoyalWizard.isLive(m) && hits(cur, next, m)) return true;
        return false;
    }

    private static boolean hits(Rectangle cur, Rectangle next, Entity e) {
        Rectangle b = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        // sudah terlanjur numpuk: boleh gerak biar gak nyangkut
        return next.intersects(b) && !cur.intersects(b);
    }

    private void face(int dx, int dy) {
        if (Math.abs(dx) > Math.abs(dy)) dir = dx > 0 ? RIGHT : LEFT;
        else dir = dy > 0 ? DOWN : UP;
        direction = dir == UP ? "up" : dir == DOWN ? "down" : dir == LEFT ? "left" : "right";
    }

    // ---- kombo

    private void startStep(int s) {
        step = s;
        stepMs = 0;
        hitDone = false;
        face(dxTo(foe), dyTo(foe));
    }

    private int comboFrame() {
        int t = stepMs, i = 0;
        while (i < COMBO_MS[step].length - 1 && t >= COMBO_MS[step][i]) t -= COMBO_MS[step][i++];
        return i;
    }

    private void updateCombo() {
        stepMs += TICK_MS;
        if (!hitDone && comboFrame() >= HIT_FRAME[step]) {
            hitDone = true;
            hit(step == 2 ? UPPERCUT_DAMAGE : STRAIGHT_DAMAGE);
        }
        int total = 0;
        for (int ms : COMBO_MS[step]) total += ms;
        if (stepMs < total) return;

        if (!valid(foe)) foe = findFoe();
        if (step < 2 && foe != null && Math.hypot(dxTo(foe), dyTo(foe)) <= REACH + 16) startStep(step + 1);
        else {
            step = -1;
            cooldown = COMBO_COOLDOWN;
        }
    }

    private void hit(int damage) {
        if (!valid(foe) || Math.hypot(dxTo(foe), dyTo(foe)) > REACH + 16) return;
        // sama kayak Royal Wizard: kill dari sekutu gak ngasih koin / bounty ke player
        if (foe.life <= damage) foe.noRewardKill = true;
        foe.takeDamageFromGuardian(damage, null);
        if (foe.life > 0 && !foe.isDead) foe.noRewardKill = false;
    }

    // ---- kena serang

    public void takeDamageFromMonster(int dmg, Entity attacker) {
        if (!isAlive() || dmg <= 0) return;
        dmg = Math.max(1, (int) Math.round(dmg * DAMAGE_TAKEN));
        life -= dmg;
        flash = 6;
        quiet = 0;
        if (gp.damagePopups != null)
            gp.damagePopups.spawnAt(x + solidArea.x + solidArea.width / 2, y + solidArea.y, dmg, Main.DamagePopup.Type.ENEMY);
        if (life <= 0) {
            life = 0;
            isDead = true;
            deadTicks = 0;
            step = -1;
            foe = null;
        }
    }

    @Override
    public void takeDamageFromGuardian(int dmg, Guardian attacker) {
        takeDamageFromMonster(dmg, attacker);
    }

    private void revive() {
        x = HOME_X;
        y = HOME_Y;
        life = maxLife;
        isDead = false;
        dir = DOWN;
        direction = "down";
        cooldown = 0;
        stuck = 0;
        ignored = null;
    }

    // ================================================================ gambar

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        if (!isAlive()) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -4 * ts && sx < gp.screenWidth + 4 * ts && sy > -4 * ts && sy < gp.screenHeight + 4 * ts;
    }

    @Override
    public void draw(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2;                // seukuran hero lain
        int drawX = sx + ts / 2 - FOOT_X * size / FRAME, drawY = sy + ts - FOOT_Y * size / FRAME;   // telapak kaki di dasar tile

        drawShadow(g2);
        BufferedImage img;
        if (step >= 0) img = combo[step][dir][comboFrame()];
        else if (moving && running) img = run[dir][(anim * TICK_MS / 80) % run[dir].length];
        else if (moving) img = walk[dir][(anim * TICK_MS / 110) % walk[dir].length];
        else img = idle[dir][(anim * TICK_MS / 160) % idle[dir].length];
        if (flash > 0) img = HitFlash.whiteVersion(img);
        Gfx.Fx.sprite(g2, img, drawX, drawY, size, size);

        int top = drawY + 8;             // kira-kira di atas kepala
        if (life < maxLife) {
            int bw = 56, bx = sx + ts / 2 - bw / 2;
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(bx, top, bw, 5);
            g2.setColor(Color.RED);
            g2.fillRect(bx, top, (int) ((double) life / maxLife * bw), 5);
        }
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        int tx = sx + ts / 2 - fm.stringWidth(name) / 2;
        g2.setColor(new Color(0, 0, 0, 170));
        g2.drawString(name, tx + 1, top - 2);
        g2.setColor(new Color(160, 215, 255));
        g2.drawString(name, tx, top - 3);
    }
}
