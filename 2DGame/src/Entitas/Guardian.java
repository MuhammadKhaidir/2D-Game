package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;
import bahan.WorldGen;

/**
 * Guardian: penjaga yang keliling peta. Spawn di tempat acak (daratan), jalan patroli dari titik ke titik, berhenti sebentar,
 * dan menoleh ke player kalau player lewat dekat.
 *
 * Tampilan: ksatria berbaju plat biru-baja, helm berjambul merah dengan celah visor menyala, bahu plat, jubah biru,
 * perisai layang dan pedang. Semua frame dibuat dari frame badan polos player lewat kode, lihat {@link GuardianLook}.
 *
 * Bukan Entity biasa (nggak masuk monsters[] / npc[]), jadi nggak ikut hitungan quest. Yang bisa mukul dia cuma serangan
 * biasa player (lihat blok "HIT GUARDIAN" di player.java).
 * Collision dunia cuma ada di sekitar player (chunk dimuat per area), jadi: dekat player = jalan beneran dengan collision,
 * jauh = cuma ikut bentuk daratan (WorldGen) biar tetap "keliling peta" tanpa makan CPU.
 *
 * Perilaku kalau dipukul dibuat meniru NPC (Entity): kena pukul -> marah (isAngry), ngejar player, dan kalau sudah dekat
 * menyerang. Marahnya reda sendiri kalau nggak dipukul lagi selama ANGRY_LIMIT tick atau player kabur jauh. Serangannya
 * pakai pedang dengan animasi dan timing yang sama kayak serangan player (empat frame, kena di frame ke-2/3, gaya tusuk
 * dan tebas gantian). HP habis = mati, hilang pelan-pelan, hidup lagi di tempat awalnya setelah RESPAWN_TIME tick.
 */
public class Guardian extends Entity {

    public static final int COUNT = 6;

    private static final int NEAR_TILES = 36;    // lebih dekat dari ini = collision dunia sudah dimuat
    private static final int GREET_TILES = 3;    // player sedekat ini = Guardian berhenti dan menoleh
    private static final int TAG_TILES = 5;      // nama muncul kalau player sedekat ini

    // ---- tempur (angka gampang diubah di sini)
    public static final int MAX_LIFE = 3000;
    private static final int ATTACK_DAMAGE = 25;     // damage pedang ke player; gaya tebas (gaya ke-2) x1.5 kayak player
    private static final int ATTACK_TICKS = 20;      // satu ayunan = 4 frame x 5 tick, sama kayak animasi serang player
    private static final int ATTACK_HIT_TICK = 9;    // pedang kena di tick ini (frame ke-2), sama kayak timing HIT player
    private static final int ATTACK_COOLDOWN = 30;   // jeda sebelum ayunan berikutnya
    private static final int ATTACK_REACH = 15;      // jangkauan pedang dari tepi badan (sama kayak getAttackArea() player)
    private static final int CHASE_SPEED = 2;        // sama kayak jalan player (player lari lebih cepat, jadi masih bisa kabur)
    private static final int ANGRY_LIMIT = 600;      // sama kayak NPC: 10 detik nggak dipukul lagi = tenang
    private static final int REGEN_DELAY = 180;      // sama kayak NPC: HP pulih pelan kalau lagi tenang
    private static final int REGEN_RATE = 2;
    private static final int KNOCKBACK_TICKS = 8;    // terpental sedikit waktu dipukul (nggak kalau lagi mengayun pedang)
    private static final int KNOCKBACK_SPEED = 3;
    private static final int FADE_TICKS = 45;        // mati: menghilang pelan-pelan
    private static final int RESPAWN_TIME = 1800;    // 30 detik setelah mati, hidup lagi di tempat awalnya

    private static final String[] DIRS = { "down", "up", "left", "right" };

    private enum State { IDLE, WALK }

    private final Random rnd = new Random();
    private final GuardianLook look = GuardianLook.get();
    private Entity monsterTarget;

    private int dir = 0;                                           // indeks DIRS
    private State state = State.IDLE;
    private int idleTimer = 60;
    private int targetX, targetY;
    private int stuck = 0;
    private int animTick = 0;
    private boolean wasNear = false;
    private boolean greeting = false;
    private boolean moving = false;

    // tempur (meniru Entity: life, isAngry, angryTimer, knockback, hit flash, respawn)
    private int angryTimer = 0;
    private int regenTimer = 0;
    private int hitFlashTimer = 0;
    private int deadTimer = 0;
    private boolean isKnockback = false;
    private int knockbackCounter = 0;
    private int knockbackDX = 0, knockbackDY = 0;
    private boolean attacking = false;
    private int attackTimer = 0;
    private int attackStyle = 1;             // 0 = tusuk, 1 = tebas; dibalik tiap ayunan baru, jadi ayunan pertama = tusuk
    private boolean attackHitDone = false;
    private int attackCooldown = 0;
    private final int homeX, homeY;

    public Guardian(GamePanel gp, int x, int y) {
        super(gp);
        this.x = x;
        this.y = y;
        this.maxLife = MAX_LIFE;
        this.life = MAX_LIFE;
        this.solidArea = new Rectangle(8, 16, 32, 32);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
        this.name = "Guardian";
        this.homeX = x;
        this.homeY = y;
        this.dir = rnd.nextInt(4);
        this.idleTimer = 30 + rnd.nextInt(150);
    }

    // =====================================================================  spawn

    /** Sebagian penjaga muncul dekat titik awal player (40..110 tile) supaya gampang ketemu; sisanya tersebar di seluruh peta. */
    public static final int NEAR_COUNT = 3;

    /**
     * Isi gp.guardians dengan COUNT penjaga di daratan: NEAR_COUNT pertama di sekitar titik awal player, sisanya acak di
     * seluruh dunia (jauh dari titik awal dan saling berjauhan). Posisi tiap penjaga dicetak ke console.
     * Posisinya acak tiap game / load, dan penjaga terus berpatroli, jadi koordinat di log cuma titik mulainya.
     */
    public static List<Guardian> spawnAll(GamePanel gp) {
        List<Guardian> list = new ArrayList<>();
        WorldGen gen = gp.tileM.gen;
        if (gen == null) return list;
        Random rnd = new Random();
        int ts = gp.tileSize;
        int px = gp.player.x / ts, py = gp.player.y / ts;
        for (int attempt = 0; attempt < 6000 && list.size() < COUNT; attempt++) {
            boolean near = list.size() < NEAR_COUNT;
            int c, r;
            if (near) {
                double ang = rnd.nextDouble() * Math.PI * 2;
                int reach = 40 + rnd.nextInt(71);
                c = px + (int) Math.round(Math.cos(ang) * reach);
                r = py + (int) Math.round(Math.sin(ang) * reach);
                if (c < 12 || r < 12 || c >= WorldGen.WORLD_COLS - 12 || r >= WorldGen.WORLD_ROWS - 12) continue;
            } else {
                c = 12 + rnd.nextInt(WorldGen.WORLD_COLS - 24);
                r = 12 + rnd.nextInt(WorldGen.WORLD_ROWS - 24);
                if (Math.abs(c - px) + Math.abs(r - py) < 30) continue;
            }
            if (!solidLand(gen, c, r)) continue;
            int gap = near ? 50 : 120;
            boolean tooClose = false;
            for (Guardian g : list) {
                if (Math.abs(g.x / ts - c) + Math.abs(g.y / ts - r) < gap) { tooClose = true; break; }
            }
            if (tooClose) continue;
            list.add(new Guardian(gp, c * ts, r * ts));
            System.out.println("[Guardian] #" + list.size() + (near ? " (dekat awal)" : "") + " mulai di tile (" + c + ", " + r
                    + ") = world (" + (c * ts) + ", " + (r * ts) + "), player mulai di tile (" + px + ", " + py + ")");
        }
        if (list.size() < COUNT) System.out.println("[Guardian] cuma " + list.size() + " dari " + COUNT + " yang dapat tempat");
        return list;
    }

    /** Tile daratan dengan 8 tetangganya juga daratan (bukan tepi pantai / void). */
    private static boolean solidLand(WorldGen gen, int c, int r) {
        for (int dr = -1; dr <= 1; dr++)
            for (int dc = -1; dc <= 1; dc++)
                if (!gen.isLand(c + dc, r + dr) || gen.isVoid(c + dc, r + dr)) return false;
        return true;
    }

    // =====================================================================  logika

    public void update() {
        int ts = gp.tileSize;
        int dx = x - gp.player.x, dy = y - gp.player.y;
        boolean near = Math.abs(dx) < NEAR_TILES * ts && Math.abs(dy) < NEAR_TILES * ts;
        if (near && !wasNear) unstick();   // baru masuk jangkauan: pastikan nggak nyangkut di pohon / batu yang baru dimuat
        wasNear = near;
        animTick++;
        if (hitFlashTimer > 0) hitFlashTimer--;

        // mati: menghilang, lalu hidup lagi di tempat awal (kayak NPC: respawnTimer sampai RESPAWN_TIME)
        if (isDead) {
            if (++deadTimer >= RESPAWN_TIME) respawn();
            return;
        }

        // terpental dulu (kayak Entity.update: knockback jalan duluan, sisanya nunggu)
        if (isKnockback) {
            updateKnockback();
            return;
        }

        // Guardian hanya mengunci monster, bukan player. Kalau player memukulnya, dia tetap tidak membalas.
        if (monsterTarget == null || monsterTarget.isDead || monsterTarget.life <= 0
                || distanceToMonster(monsterTarget) > MONSTER_LEASH_RADIUS) {
            monsterTarget = findNearestMonster();
        }
        if (monsterTarget != null) {
            isAngry = true;
            angryTimer = 0;
            fight(monsterTarget, near);
            return;
        }
        isAngry = false;
        angryTimer = 0;

        // lagi tenang: HP pulih pelan
        if (life < MAX_LIFE && ++regenTimer >= REGEN_DELAY) life = Math.min(MAX_LIFE, life + REGEN_RATE);

        // player lewat dekat: berhenti dan menoleh
        greeting = near && Math.abs(dx) < GREET_TILES * ts && Math.abs(dy) < GREET_TILES * ts;
        if (greeting) {
            moving = false;
            if (Math.abs(dx) >= Math.abs(dy)) dir = dx > 0 ? 2 : 3;
            else dir = dy > 0 ? 1 : 0;
            return;
        }

        if (state == State.IDLE) {
            moving = false;
            if (--idleTimer <= 0) pickTarget(near);
            return;
        }

        int speed = near ? 1 : 3;
        int tx = targetX - x, ty = targetY - y;
        if (Math.abs(tx) <= speed && Math.abs(ty) <= speed) { startIdle(); return; }
        boolean horizontalFirst = Math.abs(tx) >= Math.abs(ty);
        moving = tryStep(horizontalFirst, tx, ty, speed, near) || tryStep(!horizontalFirst, tx, ty, speed, near);
        if (moving) stuck = 0;
        else if (++stuck > 15) startIdle();
    }

    // =====================================================================  tempur

    /** Kotak yang kena kalau player memukul Guardian (satu tile penuh, sama kayak kotak serang player). */
    public Rectangle getHitBox() {
        return new Rectangle(x, y, gp.tileSize, gp.tileSize);
    }

    /** Pukulan player hanya mengurangi HP Guardian; tidak pernah mengubah target ke player. */
    @Override
    public void takeDamage(int dmg, player attacker) {
        applyDamage(dmg);
        if (!isDead && !attacking && attacker != null) startKnockback(attacker.direction);
    }

    @Override
    public void takeDamage(int dmg) {
        applyDamage(dmg);
    }

    /** Monster yang memukul Guardian menjadi target balasan Guardian. */
    public void takeDamageFromMonster(int dmg, Entity attacker) {
        applyDamage(dmg);
        if (isDead || attacker == null || attacker.isDead || attacker.life <= 0) return;
        monsterTarget = attacker;
        isAngry = true;
        angryTimer = 0;
        if (!attacking && attacker.direction != null) startKnockback(attacker.direction);
    }

    private void applyDamage(int dmg) {
        if (isDead || dmg <= 0) return;
        life -= dmg;
        if (gp.damagePopups != null)
            gp.damagePopups.spawnAt(x + solidArea.x + solidArea.width / 2, y + solidArea.y, dmg, Main.DamagePopup.Type.ENEMY);
        hitFlashTimer = 10;
        regenTimer = 0;
        if (life <= 0) {
            life = 0;
            isDead = true;
            deadTimer = 0;
            monsterTarget = null;
            isAngry = false;
            attacking = false;
            isKnockback = false;
            moving = false;
        }
    }

    private void startKnockback(String attackerDirection) {
        knockbackDX = 0;
        knockbackDY = 0;
        if ("up".equals(attackerDirection)) knockbackDY = -1;
        else if ("down".equals(attackerDirection)) knockbackDY = 1;
        else if ("left".equals(attackerDirection)) knockbackDX = -1;
        else if ("right".equals(attackerDirection)) knockbackDX = 1;
        else return;
        isKnockback = true;
        knockbackCounter = 0;
        moving = false;
    }

    private void updateKnockback() {
        int nx = x + knockbackDX * KNOCKBACK_SPEED, ny = y + knockbackDY * KNOCKBACK_SPEED;
        if (gp.colision.isBlockedByWorld(solidArea, nx, ny)) isKnockback = false;
        else { x = nx; y = ny; }
        if (++knockbackCounter >= KNOCKBACK_TICKS) isKnockback = false;
    }

    private void calm() {
        isAngry = false;
        angryTimer = 0;
        attacking = false;
        moving = false;
        startIdle();
    }

    private static final int MONSTER_AGGRO_RADIUS = 220;
    private static final int MONSTER_LEASH_RADIUS = 320;

    private Entity findNearestMonster() {
        if (gp.monsters == null) return null;
        Entity nearest = null;
        double best = MONSTER_AGGRO_RADIUS;
        for (Entity candidate : gp.monsters) {
            if (candidate == null || candidate == this || candidate.isDead || candidate.life <= 0
                    || candidate.solidArea == null) continue;
            if (candidate instanceof Golem && !((Golem) candidate).isAlive()) continue;
            double distance = distanceToMonster(candidate);
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private double distanceToMonster(Entity target) {
        int ax = x + solidArea.x + solidArea.width / 2;
        int ay = y + solidArea.y + solidArea.height / 2;
        int bx = target.x + target.solidArea.x + target.solidArea.width / 2;
        int by = target.y + target.solidArea.y + target.solidArea.height / 2;
        return Math.hypot(ax - bx, ay - by);
    }

    public boolean isTargeting(Entity target) {
        return !isDead && monsterTarget == target;
    }

    private Rectangle entityBox(Entity target) {
        return new Rectangle(target.x + target.solidArea.x, target.y + target.solidArea.y,
                target.solidArea.width, target.solidArea.height);
    }

    /** Guardian mengejar dan menyerang monster terdekat seperti monster mengejar player. */
    private void fight(Entity target, boolean near) {
        if (target == null || target.isDead || target.life <= 0) {
            attacking = false;
            monsterTarget = null;
            return;
        }
        if (attacking) { updateAttack(target); return; }
        if (attackCooldown > 0) attackCooldown--;

        int tx = target.x + target.solidArea.x + target.solidArea.width / 2
                - (x + solidArea.x + solidArea.width / 2);
        int ty = target.y + target.solidArea.y + target.solidArea.height / 2
                - (y + solidArea.y + solidArea.height / 2);
        if (Math.abs(tx) >= Math.abs(ty)) dir = tx > 0 ? 3 : 2;
        else dir = ty > 0 ? 0 : 1;

        if (swordBox(false).intersects(entityBox(target))) {
            moving = false;
            if (attackCooldown == 0) startAttack();
            return;
        }
        boolean horizontalFirst = Math.abs(tx) >= Math.abs(ty);
        moving = tryStep(horizontalFirst, tx, ty, CHASE_SPEED, near)
                || tryStep(!horizontalFirst, tx, ty, CHASE_SPEED, near);
    }

    private void startAttack() {
        attacking = true;
        attackTimer = 0;
        attackHitDone = false;
        attackStyle ^= 1;
        moving = false;
    }

    /** Satu ayunan: timing dan animasi tetap sama, tetapi targetnya monster yang sedang dikunci. */
    private void updateAttack(Entity target) {
        attackTimer++;
        if (!attackHitDone && attackTimer >= ATTACK_HIT_TICK) {
            attackHitDone = true;
            gp.playSE(attackStyle == 0 ? "SwordSfx1.wav" : "SwordSfx2.wav");
            if (target != null && !target.isDead && target.life > 0
                    && swordBox(attackStyle == 1).intersects(entityBox(target))) {
                int damage = attackStyle == 1 ? ATTACK_DAMAGE * 3 / 2 : ATTACK_DAMAGE;
                target.takeDamageFromGuardian(damage, this);
            }
        }
        if (attackTimer >= ATTACK_TICKS) {
            attacking = false;
            attackCooldown = ATTACK_COOLDOWN;
        }
    }

    /** Daerah kena pedang ke arah hadap sekarang, bentuknya sama kayak player.getAttackArea() (gaya tebas lebih lebar). */
    private Rectangle swordBox(boolean wide) {
        int ts = gp.tileSize, w = wide ? 12 : 0;
        switch (dir) {
            case 1:  return new Rectangle(x - w, y - ATTACK_REACH, ts + 2 * w, ATTACK_REACH);
            case 2:  return new Rectangle(x - ATTACK_REACH, y - w, ATTACK_REACH, ts + 2 * w);
            case 3:  return new Rectangle(x + ts, y - w, ATTACK_REACH, ts + 2 * w);
            default: return new Rectangle(x - w, y + ts, ts + 2 * w, ATTACK_REACH);
        }
    }

    private Rectangle playerBox() {
        player p = gp.player;
        return new Rectangle(p.x + p.solidArea.x, p.y + p.solidArea.y, p.solidArea.width, p.solidArea.height);
    }

    private boolean tryStep(boolean horizontal, int tx, int ty, int speed, boolean near) {
        int d = horizontal ? Integer.signum(tx) * Math.min(speed, Math.abs(tx))
                           : Integer.signum(ty) * Math.min(speed, Math.abs(ty));
        if (d == 0) return false;
        int nx = horizontal ? x + d : x, ny = horizontal ? y : y + d;
        boolean blocked = near ? gp.colision.isBlockedByWorld(solidArea, nx, ny) : !landAt(nx, ny);
        if (blocked) return false;
        x = nx;
        y = ny;
        dir = horizontal ? (d > 0 ? 3 : 2) : (d > 0 ? 0 : 1);
        return true;
    }

    private void startIdle() {
        state = State.IDLE;
        moving = false;
        stuck = 0;
        idleTimer = 90 + rnd.nextInt(210);
    }

    /** Pilih titik patroli berikutnya: dekat player pendek-pendek, jauh dari player bisa sampai puluhan tile. */
    private void pickTarget(boolean near) {
        WorldGen gen = gp.tileM.gen;
        int ts = gp.tileSize;
        int c0 = (x + ts / 2) / ts, r0 = (y + ts) / ts;
        for (int i = 0; i < 12 && gen != null; i++) {
            int reach = near ? 6 + rnd.nextInt(9) : 15 + rnd.nextInt(31);
            double a = rnd.nextDouble() * Math.PI * 2;
            int c = c0 + (int) Math.round(Math.cos(a) * reach), r = r0 + (int) Math.round(Math.sin(a) * reach);
            if (c < 6 || r < 6 || c >= WorldGen.WORLD_COLS - 6 || r >= WorldGen.WORLD_ROWS - 6) continue;
            if (!solidLand(gen, c, r)) continue;
            targetX = c * ts;
            targetY = r * ts;
            state = State.WALK;
            stuck = 0;
            return;
        }
        startIdle();
    }

    /** True kalau titik kaki (x, y) ada di daratan menurut generator dunia. */
    private boolean landAt(int px, int py) {
        WorldGen gen = gp.tileM.gen;
        if (gen == null) return true;
        int ts = gp.tileSize;
        int c = (px + ts / 2) / ts, r = (py + ts) / ts;
        if (c < 4 || r < 4 || c >= WorldGen.WORLD_COLS - 4 || r >= WorldGen.WORLD_ROWS - 4) return false;
        return gen.isLand(c, r) && !gen.isVoid(c, r);
    }

    /** Kalau lagi nabrak sesuatu, geser ke spot kosong terdekat (spiral). */
    private void unstick() {
        if (!gp.colision.isBlockedByWorld(solidArea, x, y)) return;
        final int[][] around = { {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1} };
        for (int ring = 1; ring <= 40; ring++) {
            for (int[] o : around) {
                int nx = x + o[0] * ring * 8, ny = y + o[1] * ring * 8;
                if (!gp.colision.isBlockedByWorld(solidArea, nx, ny) && landAt(nx, ny)) {
                    x = nx;
                    y = ny;
                    return;
                }
            }
        }
    }

    // =====================================================================  gambar

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        if (isDead && deadTimer > FADE_TICKS) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -2 * ts && sx < gp.screenWidth + 2 * ts && sy > -2 * ts && sy < gp.screenHeight + 2 * ts;
    }

    public void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;   // persis kayak player.draw()

        Composite oldComp = g2.getComposite();
        if (isDead) {
            float a = Math.max(0f, 1f - deadTimer / (float) FADE_TICKS);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
        }

        int shadowW = ts - 20, shadowH = ts / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        // serang: badan + pedang dari frame serang player (badan dulu, pedang di atasnya, urutan sama kayak player.draw())
        BufferedImage img, blade = null;
        if (attacking) {
            int f = Math.min(3, attackTimer / 5);
            img = look.attack[dir][attackStyle][f];
            blade = look.swordFx[dir][attackStyle][f];
        } else {
            img = moving ? look.walk[dir][(animTick / 7) % look.walk[dir].length]
                         : look.idle[dir][(animTick / 45) % look.idle[dir].length];
        }
        Gfx.Fx.sprite(g2, hitFlashTimer > 0 ? HitFlash.whiteVersion(img) : img, drawX, drawY, size, size);
        if (blade != null) g2.drawImage(blade, drawX, drawY, size, size, null);
        g2.setComposite(oldComp);
        if (isDead) return;

        // bar HP (muncul kalau sudah pernah kena)
        if (life < MAX_LIFE) {
            int barW = 40, barH = 5, bx = drawX + size / 2 - barW / 2, by = drawY - 20;
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(bx, by, barW, barH);
            g2.setColor(new Color(200, 50, 50));
            g2.fillRect(bx, by, (int) ((double) life / MAX_LIFE * barW), barH);
        }

        int dx = x - gp.player.x, dy = y - gp.player.y;
        if (isAngry || (Math.abs(dx) < TAG_TILES * ts && Math.abs(dy) < TAG_TILES * ts)) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            String tag = "Guardian";
            int tx = drawX + (size - fm.stringWidth(tag)) / 2, ty = drawY - 2;   // di atas ujung jambul
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(tag, tx + 1, ty + 1);
            g2.setColor(isAngry ? new Color(255, 120, 120) : new Color(150, 195, 255));
            g2.drawString(tag, tx, ty);
        }
    }
}
