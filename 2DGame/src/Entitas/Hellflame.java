package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;

import Main.GamePanel;

/**
 * Hellflame (pahlawan baru): kepala tengkorak berapi, badan serba merah. Muncul di Istana Kerajaan, mondar-mandir acak
 * di sekitar posnya: diam sebentar, jalan ke titik acak, diam lagi, dst. Menghindari tembok / halangan dunia.
 *
 * Hellflame memakai Entity agar memiliki HP, hitbox, collision, dan dapat dipilih monster sebagai target.
 * Serangan tangan kosong memakai animasi yang sudah ada; satu ayunan memberi 200 damage.
 * Nggak disimpan di save: dibuat ulang lewat gp.setupGame().
 */
public class Hellflame extends Entity {

    private static final int HOME_COL = 701, HOME_ROW = 157;   // di jalan utama istana, 4 petak dari pos Nyx (697, 157)
    private static final Rectangle PLACE_BOX = new Rectangle(8, 16, 32, 32);   // cuma buat cari petak kosong

    private static final int MAX_LIFE = 1500;
    private static final int HIT_DAMAGE = 200;
    private static final int RESPAWN_TICKS = 600;
    private static final int ROAM_TILES = 5;
    private static final int ACTIVE_TILES = 30;
    private static final double SPEED = 0.7;
    private static final double COMBAT_SPEED = 1.8;
    private static final int ATTACK_REACH = 64, ATTACK_SPREAD = 30;
    private static final int MAX_WALK_TICKS = 400;

    /** true = Hellflame nyerang sendiri tiap kali diam (cuma buat lihat animasinya selama belum ada pemicu). */
    private static final boolean DEMO_LOOP = false;
    private static final int FRAME_TICKS = 5;        // sama kayak player: 1 frame serang = 5 tick
    private static final int STATE_TICKS = 19;       // 1 state serang = 19 tick (4 frame, frame terakhir ditahan)

    private static final int DETECT_TILES = 7;       // musuh sedekat ini = dia nyerang (animasi doang)
    private static final int ATTACK_GAP = 20;        // jeda antar ayunan selama musuh masih dekat (0,5 detik)

    /** true = Hellflame napas api sendiri tiap kali diam (cuma buat lihat animasinya selama belum ada pemicu skill). */
    private static final boolean DEMO_BREATH = false;
    // napas api (skill): badan state 1 player, api keluar dari mulut. Satu semburan = persiapan, api tumbuh, tahan, menyusut.
    private static final int BREATH_PRE = 15, BREATH_GROW = 12, BREATH_HOLD = 40, BREATH_FADE = 14;
    private static final int BREATH_TOTAL = BREATH_PRE + BREATH_GROW + BREATH_HOLD + BREATH_FADE;   // 81 tick, sekitar 2 detik
    private static final int BREATH_RANGE_TILES = 5;

    private static HellflameLook look;

    private final GamePanel gp;
    private final Random random = new Random();
    public int x, y;
    private double fx, fy;                           // posisi halus (x, y dibulatkan dari sini)
    private int homeX, homeY, targetX, targetY;
    private int waitTimer, walkTicks, stuckTicks, animTick;
    private int facing = 0;                          // 0 bawah, 1 atas, 2 kiri, 3 kanan
    private boolean moving = false;
    private int attackTick = 0;
    private int attackGap = 0;
    private int breathTick = 0;
    private int respawnTimer = 0;
    private Entity attackTarget;
    private Entity combatTarget;
    private boolean firstBreathPending = false;
    private boolean breathHitDone = false;
    private boolean attackHitDone = false;

    private Hellflame(GamePanel gp) {
        super(gp);
        this.gp = gp;
        name = "Hellflame";
        maxLife = MAX_LIFE;
        life = MAX_LIFE;
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
        if (look == null) look = HellflameLook.get();
    }

    /** Cari petak kosong terdekat dari (HOME_COL, HOME_ROW). Cara pakai: gp.hellflame = Hellflame.spawn(gp). */
    public static Hellflame spawn(GamePanel gp) {
        Hellflame h = new Hellflame(gp);
        int ts = gp.tileSize;
        h.x = HOME_COL * ts;
        h.y = HOME_ROW * ts;
        search:
        for (int r = 0; r <= 10; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    int px = (HOME_COL + dx) * ts, py = (HOME_ROW + dy) * ts;
                    if (!gp.colision.isBlockedByWorld(PLACE_BOX, px, py)) {
                        h.x = px;
                        h.y = py;
                        break search;
                    }
                }
            }
        }
        h.fx = h.x;
        h.fy = h.y;
        h.homeX = h.targetX = h.x;
        h.homeY = h.targetY = h.y;
        h.waitTimer = 40 + h.random.nextInt(120);
        return h;
    }

    public boolean isAlive() { return !isDead && life > 0; }

    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    public void update() {
        if (isDead) {
            moving = false;
            if (++respawnTimer >= RESPAWN_TICKS) respawn();
            return;
        }
        int ts = gp.tileSize;
        if (Math.hypot(gp.player.x - x, gp.player.y - y) > ACTIVE_TILES * ts) { moving = false; return; }
        animTick++;
        if (attackGap > 0) attackGap--;
        if (breathTick > 0) {                          // napas api: diam di tempat sampai selesai
            moving = false;
            if (!breathHitDone && breathTick >= BREATH_PRE + BREATH_GROW + 1) {
                dealBreathDamage();
                breathHitDone = true;
            }
            if (++breathTick > BREATH_TOTAL) {
                breathTick = 0;
                breathHitDone = false;
                attackGap = ATTACK_GAP;
                rest();
            }
            return;
        }
        if (attackTick > 0) {
            moving = false;
            if (!attackHitDone && attackTick == FRAME_TICKS * 2 + 1) {
                dealAttackDamage();
                attackHitDone = true;
            }
            if (++attackTick > STATE_TICKS * 2) {
                attackTick = 0;
                attackGap = ATTACK_GAP;
                attackTarget = null;
                attackHitDone = false;
                rest();
            }
            return;
        }

        Entity foe = findNearbyEnemy();
        if (foe != null) {
            if (foe != combatTarget) firstBreathPending = true;
            combatTarget = foe;
            faceToward(foe);
            double distance = distanceTo(foe);
            boolean canBreathe = distance <= gp.tileSize * BREATH_RANGE_TILES && isInBreathLine(foe);
            if (attackGap == 0 && canBreathe && (firstBreathPending || distance > gp.tileSize * 1.2)) {
                firstBreathPending = false;
                breatheFire(facing);
            } else if (distance > gp.tileSize * 1.2) {
                moveToward(foe);
            } else {
                moving = false;
                if (attackGap == 0) {
                    attackTarget = foe;
                    attackHitDone = false;
                    attack(facing);
                }
            }
            return;
        }
        combatTarget = null;
        firstBreathPending = false;

        if (waitTimer > 0) {
            moving = false;
            if (DEMO_BREATH && waitTimer == 20) { breatheFire(facing); return; }
            if (DEMO_LOOP && waitTimer == 20) { attack(facing); return; }
            if (--waitTimer == 0) pickTarget();
            return;
        }
        double dx = targetX - fx, dy = targetY - fy, len = Math.hypot(dx, dy);
        if (len <= 2 || ++walkTicks > MAX_WALK_TICKS) { rest(); return; }

        double sx = dx / len * SPEED, sy = dy / len * SPEED;
        int ox = x, oy = y;
        double nfx = fx + sx, nfy = fy + sy;
        if (!blocked((int) Math.round(nfx), y)) fx = nfx;
        if (!blocked(x, (int) Math.round(nfy))) fy = nfy;
        x = (int) Math.round(fx);
        y = (int) Math.round(fy);
        moving = x != ox || y != oy;
        if (moving) {
            stuckTicks = 0;
            facing = Math.abs(sy) > Math.abs(sx) ? (sy > 0 ? 0 : 1) : (sx < 0 ? 2 : 3);
        } else if (++stuckTicks > 20) {          // mentok: diam dulu, nanti cari tujuan lain
            rest();
        }
    }

    /** Mulai animasi serang menghadap dir (0 bawah, 1 atas, 2 kiri, 3 kanan): state 3 lalu state 4, tangan kosong. */
    public void attack(int dir) {
        if (attackTick > 0 || breathTick > 0) return;
        facing = Math.max(0, Math.min(3, dir));
        moving = false;
        attackTick = 1;
    }

    public boolean isAttacking() { return attackTick > 0; }

    private void moveToward(Entity target) {
        double dx = target.x + target.solidArea.x + target.solidArea.width / 2.0
                - (x + solidArea.x + solidArea.width / 2.0);
        double dy = target.y + target.solidArea.y + target.solidArea.height / 2.0
                - (y + solidArea.y + solidArea.height / 2.0);
        double len = Math.hypot(dx, dy);
        if (len <= 1) return;

        double sx = dx / len * COMBAT_SPEED, sy = dy / len * COMBAT_SPEED;
        int ox = x, oy = y;
        double nfx = fx + sx, nfy = fy + sy;
        if (!blocked((int) Math.round(nfx), y)) fx = nfx;
        if (!blocked(x, (int) Math.round(nfy))) fy = nfy;
        x = (int) Math.round(fx);
        y = (int) Math.round(fy);
        moving = x != ox || y != oy;
        if (moving) {
            stuckTicks = 0;
            facing = Math.abs(sy) > Math.abs(sx) ? (sy > 0 ? 0 : 1) : (sx < 0 ? 2 : 3);
        } else if (++stuckTicks > 40) {
            rest();
        }
    }

    private double distanceTo(Entity target) {
        double dx = target.x + target.solidArea.x + target.solidArea.width / 2.0
                - (x + solidArea.x + solidArea.width / 2.0);
        double dy = target.y + target.solidArea.y + target.solidArea.height / 2.0
                - (y + solidArea.y + solidArea.height / 2.0);
        return Math.hypot(dx, dy);
    }

    private Rectangle attackBox() {
        int cx = x + solidArea.x + solidArea.width / 2;
        int cy = y + solidArea.y + solidArea.height / 2;
        switch (facing) {
            case 1: return new Rectangle(cx - ATTACK_SPREAD, cy - solidArea.height / 2 - ATTACK_REACH,
                    ATTACK_SPREAD * 2, ATTACK_REACH);
            case 2: return new Rectangle(cx - solidArea.width / 2 - ATTACK_REACH, cy - ATTACK_SPREAD,
                    ATTACK_REACH, ATTACK_SPREAD * 2);
            case 3: return new Rectangle(cx + solidArea.width / 2, cy - ATTACK_SPREAD,
                    ATTACK_REACH, ATTACK_SPREAD * 2);
            default: return new Rectangle(cx - ATTACK_SPREAD, cy + solidArea.height / 2,
                    ATTACK_SPREAD * 2, ATTACK_REACH);
        }
    }

    private void dealAttackDamage() {
        Entity target = attackTarget;
        if (!isLiveEnemy(target)) return;
        Rectangle box = new Rectangle(target.x + target.solidArea.x, target.y + target.solidArea.y,
                target.solidArea.width, target.solidArea.height);
        if (!attackBox().intersects(box)) return;
        if (target.life <= HIT_DAMAGE) target.noRewardKill = true;
        target.takeDamageFromGuardian(HIT_DAMAGE, null);
        if (target.life > 0 && !target.isDead) target.noRewardKill = false;
    }

    /** Mulai napas api ke arah dir; damage area diberikan saat semburan mencapai panjang penuh. */
    public void breatheFire(int dir) {
        if (attackTick > 0 || breathTick > 0) return;
        facing = Math.max(0, Math.min(3, dir));
        moving = false;
        breathHitDone = false;
        breathTick = 1;
    }

    public boolean isBreathing() { return breathTick > 0; }

    /** Tahap panjang api (0..BREATH_PHASES-1) di tick ini, atau -1 kalau belum / sudah nggak ada api. */
    private int breathPhase() {
        int t = breathTick;
        double frac;
        if (t < BREATH_PRE) return -1;
        if (t < BREATH_PRE + BREATH_GROW) {
            double p = (t - BREATH_PRE) / (double) BREATH_GROW;
            frac = 1 - (1 - p) * (1 - p);                          // tumbuh cepat di awal
        } else if (t < BREATH_PRE + BREATH_GROW + BREATH_HOLD) {
            frac = 1;
        } else {
            double p = (t - BREATH_PRE - BREATH_GROW - BREATH_HOLD) / (double) BREATH_FADE;
            frac = 1 - p * p;                                      // menyusut
        }
        int ph = (int) Math.ceil(frac * HellflameLook.BREATH_PHASES) - 1;
        return ph < 0 ? -1 : Math.min(HellflameLook.BREATH_PHASES - 1, ph);
    }

    /** Area semburan mengikuti arah visual napas api: panjang 5 tile dan lebar sekitar 2,75 tile. */
    private Rectangle breathBox() {
        Rectangle body = getBodyBox();
        int cx = (int) body.getCenterX(), cy = (int) body.getCenterY();
        int half = Math.max(1, (int) Math.round(gp.tileSize * 1.375));
        int range = gp.tileSize * BREATH_RANGE_TILES;
        switch (facing) {
            case 1: return new Rectangle(cx - half, body.y - range, half * 2, range);
            case 2: return new Rectangle(body.x - range, cy - half, range, half * 2);
            case 3: return new Rectangle(body.x + body.width, cy - half, range, half * 2);
            default: return new Rectangle(cx - half, body.y + body.height, half * 2, range);
        }
    }

    private boolean isInBreathLine(Entity target) {
        Rectangle targetBox = new Rectangle(target.x + target.solidArea.x,
                target.y + target.solidArea.y, target.solidArea.width, target.solidArea.height);
        return breathBox().intersects(targetBox);
    }

    /** Satu semburan melukai setiap musuh hidup yang berada di jalur api, masing-masing satu kali. */
    private void dealBreathDamage() {
        Rectangle area = breathBox();
        for (Entity target : gp.outsideMonsters()) {
            if (!isLiveEnemy(target)) continue;
            Rectangle targetBox = new Rectangle(target.x + target.solidArea.x,
                    target.y + target.solidArea.y, target.solidArea.width, target.solidArea.height);
            if (!area.intersects(targetBox)) continue;
            if (target.life <= HIT_DAMAGE) target.noRewardKill = true;
            target.takeDamageFromGuardian(HIT_DAMAGE, null);
            if (target.life > 0 && !target.isDead) target.noRewardKill = false;
        }
    }

    // ───────────────────────── Deteksi musuh ─────────────────────────

    /** Musuh hidup terdekat di dunia luar dalam DETECT_TILES, atau null. Cuma dibaca: musuh gak diubah sama sekali. */
    private Entity findNearbyEnemy() {
        int ts = gp.tileSize;
        double best = DETECT_TILES * ts;
        int myX = x + PLACE_BOX.x + PLACE_BOX.width / 2, myY = y + PLACE_BOX.y + PLACE_BOX.height / 2;
        Entity found = null;
        for (Entity m : gp.outsideMonsters()) {
            if (!isLiveEnemy(m)) continue;
            double d = Math.hypot(m.x + m.solidArea.x + m.solidArea.width / 2 - myX,
                                  m.y + m.solidArea.y + m.solidArea.height / 2 - myY);
            if (d <= best) { best = d; found = m; }
        }
        return found;
    }

    /** Sama kayak GolemMinion.isTargetableEnemy: tiap monster punya cara sendiri nandain dirinya mati / belum muncul. */
    private static boolean isLiveEnemy(Entity e) {
        if (e == null || e.solidArea == null || e.isDead || e.life <= 0) return false;
        if (e instanceof Skeleton) return ((Skeleton) e).alive;
        if (e instanceof SkeletonKing) return ((SkeletonKing) e).alive;
        if (e instanceof Golem) return ((Golem) e).isAlive();
        if (e instanceof Golemite) return ((Golemite) e).isAlive();
        if (e instanceof Wolf) return ((Wolf) e).isAlive();
        if (e instanceof Goblin) return ((Goblin) e).isAlive();
        if (e instanceof Werewolf) return ((Werewolf) e).isAlive();
        if (e instanceof Wizard) return ((Wizard) e).isAlive();
        if (e instanceof DrownedSoldier) return ((DrownedSoldier) e).isAlive();
        return true;
    }

    /** Hadap ke musuh: 0 bawah, 1 atas, 2 kiri, 3 kanan (sumbu yang lebih jauh menang). */
    private void faceToward(Entity e) {
        double dx = e.x + e.solidArea.x + e.solidArea.width / 2.0 - (x + PLACE_BOX.x + PLACE_BOX.width / 2.0);
        double dy = e.y + e.solidArea.y + e.solidArea.height / 2.0 - (y + PLACE_BOX.y + PLACE_BOX.height / 2.0);
        facing = Math.abs(dy) > Math.abs(dx) ? (dy > 0 ? 0 : 1) : (dx < 0 ? 2 : 3);
    }

    private void rest() {
        moving = false;
        stuckTicks = 0;
        walkTicks = 0;
        waitTimer = 80 + random.nextInt(200);    // 2 - 7 detik
    }

    /** Titik acak di sekitar pos yang nggak kena tembok. */
    private void pickTarget() {
        int ts = gp.tileSize;
        walkTicks = 0;
        for (int i = 0; i < 10; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = (1.0 + random.nextDouble() * (ROAM_TILES - 1)) * ts;
            int tx = homeX + (int) (Math.cos(a) * r), ty = homeY + (int) (Math.sin(a) * r);
            if (!blocked(tx, ty)) { targetX = tx; targetY = ty; return; }
        }
        rest();
    }

    private boolean blocked(int px, int py) {
        if (gp.colision.isBlockedByWorld(this, px, py)) return true;
        Rectangle current = getBodyBox();
        Rectangle next = new Rectangle(px + solidArea.x, py + solidArea.y, solidArea.width, solidArea.height);
        for (Entity mob : gp.outsideMonsters()) {
            if (mob == null || mob == this || !isLiveEnemy(mob)) continue;
            Rectangle mobBox = new Rectangle(mob.x + mob.solidArea.x, mob.y + mob.solidArea.y,
                    mob.solidArea.width, mob.solidArea.height);
            if (!next.intersects(mobBox)) continue;
            if (!current.intersects(mobBox) || centerDistance(next, mobBox) < centerDistance(current, mobBox)) return true;
        }
        if (gp.player == null || gp.player.isDead || gp.player.solidArea == null) return false;

        Rectangle playerBox = new Rectangle(gp.player.x + gp.player.solidArea.x,
                gp.player.y + gp.player.solidArea.y, gp.player.solidArea.width, gp.player.solidArea.height);
        if (!next.intersects(playerBox)) return false;
        if (!current.intersects(playerBox)) return true;
        return Math.hypot(next.getCenterX() - playerBox.getCenterX(), next.getCenterY() - playerBox.getCenterY())
                < Math.hypot(current.getCenterX() - playerBox.getCenterX(), current.getCenterY() - playerBox.getCenterY());
    }

    private static double centerDistance(Rectangle a, Rectangle b) {
        return Math.hypot(a.getCenterX() - b.getCenterX(), a.getCenterY() - b.getCenterY());
    }

    public void takeDamageFromMonster(int damage, Entity attacker) {
        if (!isAlive() || damage <= 0) return;
        takeDamage(damage, (player) null);
    }

    @Override
    public void onDeath() {
        respawnTimer = 0;
        attackTarget = null;
        attackTick = 0;
        attackHitDone = false;
        breathTick = 0;
        breathHitDone = false;
        combatTarget = null;
        firstBreathPending = false;
        moving = false;
    }

    @Override
    public void respawn() {
        super.respawn();
        x = homeX;
        y = homeY;
        fx = x;
        fy = y;
        respawnTimer = 0;
        collisionOn = false;
        attackTarget = null;
        attackTick = 0;
        attackGap = 0;
        attackHitDone = false;
        breathTick = 0;
        breathHitDone = false;
        combatTarget = null;
        firstBreathPending = false;
        moving = false;
        rest();
    }

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        if (!isAlive()) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int m = (breathTick > 0 ? 9 : 3) * ts;   // api napas menjulur jauh, tetap digambar walau badannya sudah di pinggir layar
        return sx > -m && sx < gp.screenWidth + m && sy > -m && sy < gp.screenHeight + m;
    }

    public void draw(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;   // sama kayak player.draw()

        int shadowW = ts - 20, shadowH = ts / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        // api di kepala berkobar tiap 0,09 detik. Diam: napas idle tiap 0,25 detik. Jalan: 6 frame, ganti tiap 7 tick (sama kayak Nyx).
        long now = System.nanoTime();
        int flame = (int) ((now / 90_000_000L) % HellflameLook.FIRE_FRAMES);
        BufferedImage body, fire, trail = null;
        int breathFr = 0, breathPh = -1;
        if (breathTick > 0) {
            breathFr = Math.min(3, (breathTick - 1) / FRAME_TICKS);       // state 1 player: 4 frame, frame terakhir ditahan
            body = look.attack1[facing][breathFr];
            fire = look.attack1Fire[facing][breathFr][flame];
            breathPh = breathPhase();
        } else if (attackTick > 0) {
            boolean second = attackTick > STATE_TICKS;
            int fr = Math.min(3, ((attackTick - 1) % STATE_TICKS) / FRAME_TICKS);
            body = (second ? look.attack4 : look.attack3)[facing][fr];
            fire = (second ? look.attack4Fire : look.attack3Fire)[facing][fr][flame];
            trail = (second ? look.trail4 : look.trail3)[facing][fr][flame];   // trail api ayunan (cuma tampilan)
        } else if (moving) {
            int fr = (animTick / 7) % look.walk[facing].length;
            body = look.walk[facing][fr];
            fire = look.walkFire[facing][fr][flame];
        } else {
            int fr = (int) ((now / 250_000_000L) % 2);
            body = look.idle[facing][fr];
            fire = look.fire[facing][fr][flame];
        }
        // napas api: dari belakang kepala kalau menghadap atas (api menjauhi kamera), selain itu di depan badan
        if (breathPh >= 0 && facing == 1) look.drawBreath(g2, facing, breathFr, breathPh, flame, drawX, drawY, size);
        Gfx.Fx.sprite(g2, body, drawX, drawY, size, size);
        if (breathPh >= 0 && facing != 1) look.drawBreath(g2, facing, breathFr, breathPh, flame, drawX, drawY, size);
        if (trail != null) Gfx.Fx.sprite(g2, trail, drawX, drawY, size, size);   // di atas badan, di bawah api kepala
        Gfx.Fx.sprite(g2, fire, drawX, drawY, size, size);
    }
}
