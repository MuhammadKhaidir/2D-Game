package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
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

    // dipanggil player (double-click slot di backpack): ikut jalan di belakang player, pulang ke pos kalau dipulangkan
    private static final int POST = 0, FOLLOW = 1, RETURN = 2;
    private static final double FOLLOW_SPEED = 2.2;       // sama kayak Nyx
    private static final int STOP_TILES = 2, FAR_TILES = 16;   // dekat player = berhenti, lebih jauh dari FAR = langsung muncul di dekat player

    /** true = Hellflame nyerang sendiri tiap kali diam (cuma buat lihat animasinya selama belum ada pemicu). */
    private static final boolean DEMO_LOOP = false;
    private static final int FRAME_TICKS = 5;        // sama kayak player: 1 frame serang = 5 tick
    private static final int STATE_TICKS = 19;       // 1 state serang = 19 tick (4 frame, frame terakhir ditahan)

    private static final int DETECT_TILES = 7;       // musuh sedekat ini = dia nyerang (animasi doang)
    private static final int ATTACK_GAP = 20;        // jeda antar ayunan selama musuh masih dekat (0,5 detik)

    // Ashen Prison (skill): tiang arang jatuh satu per satu menancap ngelilingi satu musuh -> musuh dijepit -> meledak (Entitas/AshenPrison.java)
    private static final int PRISON_RANGE_TILES = 6;     // musuh sedekat ini = dia merapal
    private static final int PRISON_COOLDOWN = 600;      // 15 detik antar rapalan (dihitung dari mulai merapal)
    private static final int CAST_TOTAL = 20, CAST_LAUNCH = 8;    // rapal: pose state 1 player, tiang mulai jatuh di tick 8

    // tangan api (skill): api kepala berubah jadi tangan, meraih musuh, menariknya ke depan Hellflame, lalu tangan menghilang.
    private static final int HAND_FORM = 12, HAND_REACH = 14, HAND_GRAB = 6, HAND_PULL = 18, HAND_FADE = 12;
    private static final int HAND_END_FORM = HAND_FORM, HAND_END_REACH = HAND_END_FORM + HAND_REACH,
            HAND_END_GRAB = HAND_END_REACH + HAND_GRAB, HAND_END_PULL = HAND_END_GRAB + HAND_PULL,
            HAND_TOTAL = HAND_END_PULL + HAND_FADE;      // 62 tick, sekitar 1,5 detik
    private static final int HAND_COOLDOWN = 320;        // 8 detik
    private static final double HAND_MIN_TILES = 2.2, HAND_RANGE_TILES = 6;

    // tornado api (skill): Hellflame berubah jadi tornado api (dia sendiri nggak kelihatan), menyedot musuh di sekitarnya, lalu kembali.
    private static final int TORNADO_FORM = 16, TORNADO_ACTIVE = 150, TORNADO_FADE = 18;
    private static final int TORNADO_END_FORM = TORNADO_FORM, TORNADO_END_ACTIVE = TORNADO_FORM + TORNADO_ACTIVE,
            TORNADO_TOTAL = TORNADO_END_ACTIVE + TORNADO_FADE;   // 184 tick, sekitar 4,6 detik
    private static final int TORNADO_COOLDOWN = 800;             // 20 detik
    private static final double TORNADO_TRIGGER_TILES = 5;       // ada musuh sedekat ini = berubah jadi tornado
    private static final double TORNADO_PULL_TILES = 6.5;        // jangkauan sedot
    private static final double TORNADO_PULL_SPEED = 2.6;        // piksel per tick
    private static final double TORNADO_ORBIT_TILES = 0.55;      // musuh yang tertangkap berputar di radius segini
    private static final double TORNADO_SPIN = 0.22;             // radian per tick
    private static final int TORNADO_BURN_DAMAGE = 0;            // damage per 10 tick ke musuh yang tertangkap (0 = cuma menyedot)

    // skill manual (menu perintah pahlawan, lihat UI/HeroSkillCommandUI): musuh yang dipilih = yang paling dekat ke titik bidik
    private static final double CMD_PICK_TILES = 2.5;          // maksimal sejauh ini dari titik bidik
    private static final double CMD_PRISON_RANGE_TILES = 9;    // jangkauan bidik Ashen Prison
    private static final double CMD_HAND_RANGE_TILES = 7;      // jangkauan bidik Tangan Api
    private static final int CMD_PRISON_COOLDOWN = 320;        // cooldown skill manual: terpisah dari cooldown AI, jadi cast otomatis nggak ngabisin jatah
    private static final int CMD_HAND_COOLDOWN = 160;
    private static final int CMD_TORNADO_COOLDOWN = 480;

    private static HellflameLook look;

    private final GamePanel gp;
    private final Random random = new Random();
    private double fx, fy;                           // posisi halus (x, y dibulatkan dari sini)
    private int homeX, homeY, targetX, targetY;
    private int waitTimer, walkTicks, stuckTicks, animTick;
    private int facing = 0;                          // 0 bawah, 1 atas, 2 kiri, 3 kanan
    private boolean moving = false;
    private int attackTick = 0;
    private int attackGap = 0;
    private int respawnTimer = 0;
    private Entity attackTarget;
    private Entity combatTarget;
    private boolean attackHitDone = false;
    private final AshenPrison prison;
    private final RaiderPathing path;
    private int mode = POST;
    private int prisonCooldown = 0;
    private int castTick = 0;
    private Entity castTarget;
    private int handTick = 0, pullCooldown = 0;
    private int tornadoTick = 0, tornadoCooldown = 0;
    private int cmdPrisonCd = 0, cmdHandCd = 0, cmdTornadoCd = 0;
    private final Map<Entity, double[]> caught = new IdentityHashMap<>();   // musuh tertangkap -> {sudut, radius}
    private Entity handTarget;
    private double handHX, handHY;                   // pusat tangan api (dunia)
    private double pullStartX, pullStartY, landX, landY;   // titik tarik: tengah musuh waktu digenggam -> tempat mendarat

    // ---- keterangan buat halaman PAHLAWAN di backpack
    public static int baseLife() { return MAX_LIFE; }

    public static String passiveInfo() { return "Skills are only used in the outside world"; }

    public static HeroSkillInfo[] skillInfos() {
        String burn = TORNADO_BURN_DAMAGE > 0 ? TORNADO_BURN_DAMAGE + " every " + HeroSkillInfo.sec(10) : "none";
        return new HeroSkillInfo[] {
            new HeroSkillInfo("hell_pukul", "Flame Swing",
                    HIT_DAMAGE + " per attack", "1 enemy, close range",
                    HeroSkillInfo.sec(ATTACK_GAP), "Two swings, one hit of damage. Does not burn."),
            new HeroSkillInfo("hell_prison", "Ashen Prison",
                    HeroSkillInfo.num(AshenPrison.BLAST_DAMAGE),
                    "blast " + HeroSkillInfo.num(AshenPrison.BLAST_RADIUS_TILES) + "+ tiles",
                    HeroSkillInfo.sec(CMD_PRISON_COOLDOWN) + " (auto " + HeroSkillInfo.sec(PRISON_COOLDOWN) + ")",
                    "Target is trapped (cannot move or attack) until the cage explodes, "
                            + HeroSkillInfo.sec(AshenPrison.JAIL_TICKS) + "."),
            new HeroSkillInfo("hell_tali", "Fire Rope",
                    "none", "1 target, " + HeroSkillInfo.num(CMD_HAND_RANGE_TILES) + " tiles",
                    HeroSkillInfo.sec(CMD_HAND_COOLDOWN) + " (auto " + HeroSkillInfo.sec(HAND_COOLDOWN) + ")",
                    "Binds an enemy and pulls it in front of Hellflame."),
            new HeroSkillInfo("hell_tornado", "Fire Tornado",
                    burn, "pull " + HeroSkillInfo.num(TORNADO_PULL_TILES) + " tiles",
                    HeroSkillInfo.sec(CMD_TORNADO_COOLDOWN) + " (auto " + HeroSkillInfo.sec(TORNADO_COOLDOWN) + ")",
                    "Enemies are pulled in and spun for " + HeroSkillInfo.sec(TORNADO_ACTIVE) + ".")
        };
    }

    private Hellflame(GamePanel gp) {
        super(gp);
        this.gp = gp;
        prison = new AshenPrison(gp);
        path = new RaiderPathing(gp, this);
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

    public AshenPrison prison() { return prison; }

    private final HeroRegen regen = new HeroRegen();

    public void update() {
        updateHero();
        gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).update(this, isAlive(), facing, "Hellflame", isFollowing());
    }

    private void updateHero() {
        prison.update();                               // sangkar jalan terus walau Hellflame lagi di jauh / lagi apa pun
        if (isDead) {
            moving = false;
            if (++respawnTimer >= RESPAWN_TICKS) respawn();
            return;
        }
        regen.update(this);                            // HP pulih pelan kalau lagi tenang
        int ts = gp.tileSize;
        if (mode == POST && Math.hypot(gp.player.x - x, gp.player.y - y) > ACTIVE_TILES * ts) { moving = false; return; }
        animTick++;
        if (attackGap > 0) attackGap--;
        if (prisonCooldown > 0) prisonCooldown--;
        if (pullCooldown > 0) pullCooldown--;
        if (tornadoCooldown > 0) tornadoCooldown--;
        if (cmdPrisonCd > 0) cmdPrisonCd--;
        if (cmdHandCd > 0) cmdHandCd--;
        if (cmdTornadoCd > 0) cmdTornadoCd--;
        if (tornadoTick > 0) {                         // tornado: diam di tempat, menyedot musuh
            updateTornado();
            return;
        }
        if (handTick > 0) {                            // tangan api: diam di tempat sampai selesai
            updateHand();
            return;
        }
        if (castTick > 0) {                            // merapal Ashen Prison: diam, angkat tangan
            moving = false;
            if (isLiveEnemy(castTarget)) faceToward(castTarget);
            if (castTick == CAST_LAUNCH) launchPrison();
            if (++castTick > CAST_TOTAL) {
                castTick = 0;
                castTarget = null;
                attackGap = 12;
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

        if (mode == FOLLOW && distanceToPlayer() > FAR_TILES * ts) { warpNearPlayer(); return; }   // ketinggalan jauh: langsung nyusul

        Entity foe = findNearbyEnemy();
        if (foe != null) {
            combatTarget = foe;
            faceToward(foe);
            double distance = distanceTo(foe);
            boolean skills = gp.inOutsideWorld();          // gambar skill cuma ada di dunia luar: di rumah / domain dia cuma memukul
            if (skills && tornadoCooldown == 0 && distance <= gp.tileSize * TORNADO_TRIGGER_TILES && castFireTornado()) return;
            if (skills && pullCooldown == 0 && distance >= gp.tileSize * HAND_MIN_TILES && distance <= gp.tileSize * HAND_RANGE_TILES
                    && castFireHand(foe)) return;
            if (skills && prisonCooldown == 0 && !prison.isBusy() && distance <= gp.tileSize * PRISON_RANGE_TILES) {
                castPrison(foe);
                return;
            }
            if (distance > gp.tileSize * 1.2) {
                if (mode == POST) moveToward(foe);
                else stepPath(foe.x - x, foe.y - y, COMBAT_SPEED);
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

        if (mode == FOLLOW && gp.player.isDead) mode = RETURN;
        if (mode == FOLLOW) { updateFollow(); return; }
        if (mode == RETURN) { updateReturn(); return; }

        if (waitTimer > 0) {
            moving = false;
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
        if (attackTick > 0 || handTick > 0 || tornadoTick > 0) return;
        facing = Math.max(0, Math.min(3, dir));
        moving = false;
        attackTick = 1;
    }

    public boolean isAttacking() { return attackTick > 0; }

    // ───────────────────────── Dipanggil player ─────────────────────────

    public boolean isFollowing() { return isAlive() && mode == FOLLOW; }

    /** Panggil Hellflame atau suruh pulang ke pos. Maksimal dua hero mengikuti player. */
    public void toggleCall() {
        if (!gp.inOutsideWorld() || isDead) return;
        if (mode != FOLLOW && gp.heroRoster.calledCount() >= Main.HeroRoster.MAX_CALLED_HEROES) return;
        if (mode == FOLLOW) {
            mode = RETURN;
            combatTarget = null;
            stuckTicks = 0;
        } else {
            mode = FOLLOW;
            waitTimer = 0;
            if (distanceToPlayer() > FAR_TILES * gp.tileSize) warpNearPlayer();
        }
    }

    /** Perang kerajaan (KingdomWar): ikut pasukan tanpa kena batas dua hero, dan dipindah / dikembalikan langsung. */
    public void callForWar() {
        if (isDead) return;
        mode = FOLLOW;
        waitTimer = 0;
        combatTarget = null;
    }

    public void setPosition(int nx, int ny) {
        x = nx;
        y = ny;
        fx = x;
        fy = y;
        moving = false;
    }

    private double distanceToPlayer() { return Math.hypot(gp.player.x - x, gp.player.y - y); }

    /** Satu langkah ke arah vektor (dx, dy) lewat pathing penyerbu (muter halangan), lalu samakan posisi halusnya. */
    private void stepPath(int dx, int dy, double speed) {
        int ox = x, oy = y;
        path.step(dx, dy, speed);
        fx = x;
        fy = y;
        moving = x != ox || y != oy;
        if (moving) {
            stuckTicks = 0;
            facing = Math.abs(path.faceDY) > Math.abs(path.faceDX) ? (path.faceDY > 0 ? 0 : 1) : (path.faceDX < 0 ? 2 : 3);
        } else {
            stuckTicks++;
        }
    }

    private void updateFollow() {
        double dx = centerX(gp.player) - centerX(), dy = centerY(gp.player) - centerY();
        if (Math.hypot(dx, dy) <= STOP_TILES * gp.tileSize) {
            moving = false;
            facing = Math.abs(dy) > Math.abs(dx) ? (dy > 0 ? 0 : 1) : (dx < 0 ? 2 : 3);
            return;
        }
        stepPath((int) dx, (int) dy, FOLLOW_SPEED);
    }

    private void updateReturn() {
        int dx = homeX - x, dy = homeY - y;
        if (Math.hypot(dx, dy) <= gp.tileSize / 2.0 || stuckTicks > 120) {   // sampai (atau mentok lama): berdiri di pos lagi
            x = homeX;
            y = homeY;
            fx = x;
            fy = y;
            mode = POST;
            rest();
            return;
        }
        stepPath(dx, dy, FOLLOW_SPEED);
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
                    fx = x;
                    fy = y;
                    return;
                }
            }
        }
    }

    /**
     * Player pindah ke rumah / domain / balik ke luar (HeroEscort): kalau lagi ikut, Hellflame langsung muncul di (nx, ny)
     * dekat player. Skill yang lagi jalan dibatalkan.
     */
    public void escortArrive(int nx, int ny) {
        x = nx;
        y = ny;
        fx = x;
        fy = y;
        attackTarget = null;
        attackTick = 0;
        attackHitDone = false;
        combatTarget = null;
        castTick = 0;
        castTarget = null;
        handTick = 0;
        handTarget = null;
        tornadoTick = 0;
        caught.clear();
        prison.cancel();
        moving = false;
        stuckTicks = 0;
    }

    /** Gugur waktu ikut player di dunia dalam lalu player pindah tempat (HeroEscort): dikirim pulang ke pos dunia luar, bangkit di sana. */
    public void escortLeaveDead() {
        x = homeX;
        y = homeY;
        fx = x;
        fy = y;
    }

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
        int hit = gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).scaleDamage(HIT_DAMAGE);
        target.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.HELLFLAME);
        Entity foe = target;
        gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).grave().strike(foe, hit, true, d -> foe.takeDamageFromGuardian(d, null));
        gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).struck = target;
        if (target.life > 0 && !target.isDead) target.noRewardKill = false;
    }

    /** Putus ayunan biasa yang lagi jalan (skill manual boleh menyela). */
    private void endAttack() {
        attackTick = 0;
        attackTarget = null;
        attackHitDone = false;
    }

    /** Mulai merapal Ashen Prison ke musuh foe. */
    private void castPrison(Entity foe) {
        endAttack();
        castTarget = foe;
        castTick = 1;
        prisonCooldown = PRISON_COOLDOWN;
        moving = false;
        faceToward(foe);
    }

    public boolean isCasting() { return castTick > 0; }

    // ───────────────────────── Tali api ─────────────────────────

    /** Mulai skill tangan api ke musuh: false kalau lagi sibuk atau targetnya bukan musuh hidup. */
    public boolean castFireHand(Entity target) {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).unlocked(1)) return false;
        if (handTick > 0 || tornadoTick > 0 || attackTick > 0 || castTick > 0 || prison.isBusy() || !isAlive() || !isLiveEnemy(target)) return false;
        return startFireHand(target);
    }

    private boolean startFireHand(Entity target) {
        if (!isLiveEnemy(target)) return false;
        endAttack();
        handTarget = target;
        handTick = 1;
        moving = false;
        faceToward(target);
        return true;
    }

    public boolean isCastingFireHand() { return handTick > 0; }

    // ───────────────────────── Tornado api ─────────────────────────

    /** Berubah jadi tornado api. false kalau lagi sibuk. */
    public boolean castFireTornado() {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).unlocked(2)) return false;
        if (tornadoTick > 0 || handTick > 0 || attackTick > 0 || castTick > 0 || prison.isBusy() || !isAlive()) return false;
        return startFireTornado();
    }

    private boolean startFireTornado() {
        endAttack();
        tornadoTick = 1;
        moving = false;
        caught.clear();
        return true;
    }

    public boolean isTornado() { return tornadoTick > 0; }

    private void updateTornado() {
        moving = false;
        if (tornadoTick > TORNADO_END_FORM && tornadoTick <= TORNADO_END_ACTIVE) suckEnemies();
        else if (!caught.isEmpty()) caught.clear();    // fase kembali: musuh dilepas
        if (++tornadoTick > TORNADO_TOTAL) {
            tornadoTick = 0;
            caught.clear();
            tornadoCooldown = TORNADO_COOLDOWN;
            attackGap = 10;                            // musuh dilepas di dekatnya: langsung ayun
            rest();
        }
    }

    /** Sedot semua musuh dalam jangkauan ke tengah tornado, lalu putar mereka di dalamnya. */
    private void suckEnemies() {
        int ts = gp.tileSize;
        double cx = centerX(), cy = centerY();
        for (Entity m : enemies()) {
            if (m == null) continue;
            if (!isLiveEnemy(m)) { caught.remove(m); continue; }
            double dx = cx - centerX(m), dy = cy - centerY(m), d = Math.hypot(dx, dy);
            double[] st = caught.get(m);
            if (st == null) {
                if (d > ts * TORNADO_PULL_TILES) continue;
                if (d <= ts * 1.0) { caught.put(m, new double[] { Math.atan2(-dy, -dx), d }); continue; }   // sampai: tertangkap
                double step = Math.min(TORNADO_PULL_SPEED, d);
                moveEntityBy(m, dx / d * step, dy / d * step);
            } else {                                   // tertangkap: berputar mengelilingi pusat, makin mendekat
                st[0] += TORNADO_SPIN;
                st[1] = Math.max(ts * TORNADO_ORBIT_TILES, st[1] - 1.2);
                double wx = cx + Math.cos(st[0]) * st[1], wy = cy + Math.sin(st[0]) * st[1] * 0.8;
                double mx = wx - centerX(m), my = wy - centerY(m);
                moveEntityBy(m, Math.max(-6, Math.min(6, mx)), Math.max(-6, Math.min(6, my)));
                if (TORNADO_BURN_DAMAGE > 0 && tornadoTick % 10 == 0) {
                    m.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.HELLFLAME);
                    m.takeDamageFromGuardian(TORNADO_BURN_DAMAGE, null);
                    if (m.life > 0 && !m.isDead) m.noRewardKill = false;
                }
            }
        }
    }

    /** Geser musuh per sumbu, tiap sumbu dicek tembok sendiri-sendiri. */
    private void moveEntityBy(Entity e, double dx, double dy) {
        int rx = (int) Math.round(dx), ry = (int) Math.round(dy);
        if (rx != 0 && !gp.colision.isBlockedByWorld(e, e.x + rx, e.y)) e.x += rx;
        if (ry != 0 && !gp.colision.isBlockedByWorld(e, e.x, e.y + ry)) e.y += ry;
    }

    /** Seberapa kelihatan badan Hellflame: memudar waktu berubah jadi tornado, hilang total selama tornado, muncul lagi di akhir. */
    private double bodyVisibility() {
        if (tornadoTick <= 0) return 1;
        if (tornadoTick <= TORNADO_END_FORM) return 1 - tornadoTick / (double) TORNADO_FORM;
        if (tornadoTick <= TORNADO_END_ACTIVE) return 0;
        return Math.min(1, (tornadoTick - TORNADO_END_ACTIVE) / (double) TORNADO_FADE);
    }

    public boolean isTornadoVisible() { return tornadoTick > 0 && isOnScreen(); }

    /** Tornado digambar di atas Hellflame DAN musuh yang tertangkap, makanya urutannya sendiri di drawList. */
    public int getTornadoSortY() {
        int maxY = y;
        for (Entity m : caught.keySet()) maxY = Math.max(maxY, m.y);
        return maxY + gp.tileSize + 1;
    }

    public void drawTornado(Graphics2D g2) {
        if (tornadoTick <= 0 || !isAlive()) return;
        int ts = gp.tileSize, p = Math.max(2, ts / 16);       // 1 piksel seni whirlwind = 3 piksel layar (ts 48)
        int bx = (int) Math.round(x + ts / 2.0 + gp.player.screenX - gp.player.x);
        int by = (int) Math.round(y + ts - 2 + gp.player.screenY - gp.player.y);
        int t = tornadoTick;
        double grow = 1;
        float alpha = 1f;
        if (t <= TORNADO_END_FORM) {
            double q = t / (double) TORNADO_FORM;
            grow = 0.1 + 0.9 * q * q * (3 - 2 * q);
        } else if (t > TORNADO_END_ACTIVE) {
            double q = (t - TORNADO_END_ACTIVE) / (double) TORNADO_FADE;
            grow = 1 - 0.5 * q;
            alpha = (float) (1 - q);
        }
        HellflameTornado.draw(g2, bx, by, grow, alpha, p, ts, animTick);
    }

    private double centerX() { return x + solidArea.x + solidArea.width / 2.0; }
    private double centerY() { return y + solidArea.y + solidArea.height / 2.0; }
    private static double centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2.0; }
    private static double centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2.0; }

    private void updateHand() {
        moving = false;
        int ts = gp.tileSize;
        int t = handTick;
        boolean live = isLiveEnemy(handTarget);
        if (!live && t <= HAND_END_PULL) {             // musuh keburu mati / hilang: tangan langsung menghilang
            t = handTick = HAND_END_PULL + 1;
        }
        if (live && t <= HAND_END_PULL) faceToward(handTarget);

        double hoverX = x + ts / 2.0, hoverY = y + ts / 6.0 - ts * 0.62;   // di atas kepala, tempat api kepala tadi
        if (t <= HAND_END_FORM) {
            handHX = hoverX;
            handHY = hoverY;
        } else if (t <= HAND_END_REACH) {
            double p = (t - HAND_END_FORM) / (double) HAND_REACH;
            p = p * p * (3 - 2 * p);
            handHX = hoverX + (centerX(handTarget) - hoverX) * p;
            handHY = hoverY + (centerY(handTarget) - hoverY) * p;
            if (t == HAND_END_REACH) {                  // kena: hitung tempat musuh mendarat di depan Hellflame
                pullStartX = centerX(handTarget);
                pullStartY = centerY(handTarget);
                double dx = pullStartX - centerX(), dy = pullStartY - centerY(), len = Math.max(1, Math.hypot(dx, dy));
                double ux = dx / len, uy = dy / len;
                double gap = Math.abs(ux) * (solidArea.width + handTarget.solidArea.width) / 2.0
                           + Math.abs(uy) * (solidArea.height + handTarget.solidArea.height) / 2.0 + 4;
                landX = centerX() + ux * gap;
                landY = centerY() + uy * gap;
            }
        } else if (t <= HAND_END_GRAB) {                // tangan menggenggam musuh
            handHX = centerX(handTarget);
            handHY = centerY(handTarget);
        } else if (t <= HAND_END_PULL) {                // tarik musuh ke depan Hellflame
            double p = (t - HAND_END_GRAB) / (double) HAND_PULL;
            p = p * p * (3 - 2 * p);
            moveEntityCenterTo(handTarget, pullStartX + (landX - pullStartX) * p, pullStartY + (landY - pullStartY) * p);
            handHX = centerX(handTarget);
            handHY = centerY(handTarget);
        }                                               // fase hilang: tangan diam di tempat terakhir

        if (++handTick > HAND_TOTAL) {
            handTick = 0;
            handTarget = null;
            pullCooldown = HAND_COOLDOWN;
            attackGap = 6;                              // musuh sudah di depan: langsung ayun
            rest();
        }
    }

    /** Geser musuh supaya pusatnya di (cx, cy), tapi nggak menembus tembok. */
    private void moveEntityCenterTo(Entity e, double cx, double cy) {
        int nx = (int) Math.round(cx - e.solidArea.x - e.solidArea.width / 2.0);
        int ny = (int) Math.round(cy - e.solidArea.y - e.solidArea.height / 2.0);
        if (gp.colision.isBlockedByWorld(e, nx, ny)) return;
        e.x = nx;
        e.y = ny;
    }

    /** Skala api kepala: mengecil waktu berubah jadi tangan, hilang selama tangan ada, tumbuh lagi waktu tangan menghilang. */
    private double fireScale() {
        if (handTick <= 0) return 1;
        if (handTick <= HAND_END_FORM) return 1 - handTick / (double) HAND_FORM;
        if (handTick <= HAND_END_PULL) return 0;
        return Math.min(1, (handTick - HAND_END_PULL) / (double) HAND_FADE);
    }

    public boolean isHandVisible() { return handTick > 0 && isOnScreen(); }

    /** Tali digambar di atas Hellflame DAN musuh yang diikat, makanya urutannya sendiri di drawList. */
    public int getHandSortY() {
        int ty = handTarget != null ? handTarget.y : y;
        return Math.max(y, ty) + gp.tileSize + 1;
    }

    public void drawHand(Graphics2D g2) {
        if (handTick <= 0 || !isAlive()) return;
        int ts = gp.tileSize, p = Math.max(2, ts / 16);       // 1 piksel seni tali = 3 piksel layar (ts 48)
        int offX = gp.player.screenX - gp.player.x, offY = gp.player.screenY - gp.player.y;
        double ox = x + ts / 2.0 + offX, oy = y + ts / 6.0 + offY;   // pangkal tali di atas kepala
        double cx = handHX + offX, cy = handHY + offY;
        boolean bind = handTarget != null && !(handTarget instanceof CastMarker);   // titik kosong: tali jatuh tanpa melilit apa-apa
        double rw = handTarget != null && handTarget.solidArea != null ? Math.max(12, handTarget.solidArea.width * 0.55) : 14;
        double rh = handTarget != null && handTarget.solidArea != null ? Math.max(24, handTarget.solidArea.height) : 32;
        int t = handTick;
        double loopR, span = 0, turns = 1, grow = 1, slack, q;
        boolean full = true;
        float alpha = 1f;
        if (t <= HAND_END_FORM) {                       // api kepala memanjang jadi tali, ujungnya melingkar
            q = t / (double) HAND_FORM;
            grow = q;
            loopR = 9 * q;
            slack = 0.6;
        } else if (t <= HAND_END_REACH) {               // lasso melayang ke musuh
            q = (t - HAND_END_FORM) / (double) HAND_REACH;
            loopR = 9 + (rw * 1.35 - 9) * q;
            slack = 0.55 - 0.4 * q;
        } else if (t <= HAND_END_GRAB) {                // lasso mengetat, tali mulai melilit badan
            q = (t - HAND_END_REACH) / (double) HAND_GRAB;
            loopR = rw * (1.35 - 0.3 * q);
            span = rh * 0.95 * q;
            turns = 1 + 1.2 * q;
            full = q < 0.15;
            slack = 0.15 * (1 - q);
        } else if (t <= HAND_END_PULL) {                // musuh terikat, ditarik: tali tegang
            q = (t - HAND_END_GRAB) / (double) HAND_PULL;
            loopR = rw * (1.05 - 0.04 * Math.sin(q * Math.PI * 4));
            span = rh * 0.95;
            turns = 2.2;
            full = false;
            slack = 0.02;
        } else {                                        // melonggar dan lenyap jadi api
            q = (t - HAND_END_PULL) / (double) HAND_FADE;
            loopR = rw * (1.05 + 0.6 * q);
            span = rh * 0.95 * (1 + 0.2 * q);
            turns = 2.2;
            full = false;
            slack = 0.2 + 0.7 * q;
            alpha = (float) (1 - q);
        }
        if (!bind && t > HAND_END_REACH) {              // nggak ada yang dililit: lasso menciut lalu hilang
            span = 0;
            turns = 1;
            full = true;
            loopR = t <= HAND_END_GRAB ? loopR * (1 - (t - HAND_END_REACH) / (double) HAND_GRAB) : 0;
        }
        HellflameRope.draw(g2, ox, oy, cx, cy, loopR, span, turns, full, grow, slack, alpha, p, animTick);
    }

    /** Api kepala yang ikut mengecil / hilang selama skill tangan api. Pangkalnya tetap di atas kepala. */
    private void drawHeadFire(Graphics2D g2, BufferedImage fire, int drawX, int drawY, int size) {
        double s = fireScale();
        if (s >= 0.999) { Gfx.Fx.sprite(g2, fire, drawX, drawY, size, size); return; }
        if (s <= 0.02) return;
        AffineTransform old = g2.getTransform();
        double ax = drawX + size / 2.0, ay = drawY + size * 0.27;
        g2.translate(ax, ay);
        g2.scale(0.5 + 0.5 * s, s);
        g2.translate(-ax, -ay);
        Gfx.Fx.sprite(g2, fire, drawX, drawY, size, size);
        g2.setTransform(old);
    }

    private void launchPrison() {
        if (!isLiveEnemy(castTarget)) return;
        prison.start(castTarget);
    }

    // ───────────────────────── Deteksi musuh ─────────────────────────

    /** Musuh hidup terdekat di dunia luar dalam DETECT_TILES, atau null. Cuma dibaca: musuh gak diubah sama sekali. */
    private Entity findNearbyEnemy() {
        int ts = gp.tileSize;
        double best = DETECT_TILES * ts;
        int myX = x + PLACE_BOX.x + PLACE_BOX.width / 2, myY = y + PLACE_BOX.y + PLACE_BOX.height / 2;
        Entity found = null;
        for (Entity m : enemies()) {
            if (!isLiveEnemy(m)) continue;
            double d = Math.hypot(m.x + m.solidArea.x + m.solidArea.width / 2 - myX,
                                  m.y + m.solidArea.y + m.solidArea.height / 2 - myY);
            if (d <= best) { best = d; found = m; }
        }
        return found;
    }

    /** Semua yang boleh diserang sekarang: monster + tentara merah (kerajaan musuh) di dunia luar, monster agresif domain di dalam. */
    private List<Entity> enemies() {
        if (!gp.inOutsideWorld()) return gp.heroEscort.domainEnemies();
        List<Entity> out = new ArrayList<>();
        for (Entity m : gp.outsideMonsters()) if (m != null) out.add(m);
        if (gp.guardians != null) for (Guardian g : gp.guardians) if (g != null && g.isHostile()) out.add(g);
        return out;
    }

    /** Sama kayak GolemMinion.isTargetableEnemy: tiap monster punya cara sendiri nandain dirinya mati / belum muncul. */
    static boolean isLiveEnemy(Entity e) {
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

    @Override
    public void takeDamage(int damage, player attacker) {
        if (isDead || damage <= 0) return;
        damage = gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).reduce(damage);
        if (damage > 0) super.takeDamage(damage, attacker);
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
        castTick = 0;
        castTarget = null;
        handTick = 0;
        handTarget = null;
        tornadoTick = 0;
        caught.clear();
        prison.cancel();                                // Hellflame gugur: sangkar hilang, musuh dilepas
        combatTarget = null;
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
        mode = POST;
        collisionOn = false;
        attackTarget = null;
        attackTick = 0;
        attackGap = 0;
        attackHitDone = false;
        castTick = 0;
        castTarget = null;
        prisonCooldown = 0;
        handTick = 0;
        handTarget = null;
        pullCooldown = 0;
        tornadoTick = 0;
        tornadoCooldown = 0;
        cmdPrisonCd = cmdHandCd = cmdTornadoCd = 0;
        caught.clear();
        prison.cancel();
        combatTarget = null;
        moving = false;
        rest();
    }

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        if (!isAlive()) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int m = (handTick > 0 ? 9 : tornadoTick > 0 ? 5 : 3) * ts;   // tangan api menjulur jauh, tetap digambar walau badannya sudah di pinggir layar
        return sx > -m && sx < gp.screenWidth + m && sy > -m && sy < gp.screenHeight + m;
    }

    public void draw(Graphics2D g2) {
        gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).draw(g2, this, isAlive(), facing, () -> drawHero(g2));
    }

    private void drawHero(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;   // sama kayak player.draw()

        int shadowW = ts - 20, shadowH = ts / 4;
        if (tornadoTick > 0) { shadowW = (int) (ts * 1.3 * (1 - 0.5 * bodyVisibility())); shadowH = ts / 3; }   // bayangan tornado lebih lebar
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        double vis = bodyVisibility();                 // 0 = jadi tornado (badan nggak kelihatan)
        if (vis <= 0.02) return;
        Composite oldComposite = g2.getComposite();
        if (vis < 0.999) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) vis));

        // api di kepala berkobar tiap 0,09 detik. Diam: napas idle tiap 0,25 detik. Jalan: 6 frame, ganti tiap 7 tick (sama kayak Nyx).
        long now = System.nanoTime();
        int flame = (int) ((now / 90_000_000L) % HellflameLook.FIRE_FRAMES);
        BufferedImage body, fire, trail = null;
        if (castTick > 0) {                    // merapal: pose state 1 player (angkat tangan)
            int fr = Math.min(3, (castTick - 1) / FRAME_TICKS);
            body = look.attack1[facing][fr];
            fire = look.attack1Fire[facing][fr][flame];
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
        Gfx.Fx.sprite(g2, body, drawX, drawY, size, size);
        if (trail != null) Gfx.Fx.sprite(g2, trail, drawX, drawY, size, size);   // di atas badan, di bawah api kepala
        drawHeadFire(g2, fire, drawX, drawY, size);
        g2.setComposite(oldComposite);

        if (life < maxLife) {                          // HP bar cuma kalau lagi luka (sama kayak Nyx / Juggernaut)
            int bw = 54, bh = 5, bx = drawX + (size - bw) / 2, by = drawY - 4;
            g2.setColor(new Color(20, 20, 24, 210));
            g2.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
            g2.setColor(new Color(150, 42, 42));
            g2.fillRect(bx, by, bw, bh);
            g2.setColor(new Color(70, 190, 95));
            g2.fillRect(bx, by, Math.max(0, Math.min(bw, (int) (bw * life / (double) maxLife))), bh);
        }
    }

    // ───────────────────────── Skill manual (menu pahlawan) ─────────────────────────

    /** Potret buat layar gacha: badan menghadap depan + api kepala. */
    public static BufferedImage portrait() {
        if (look == null) look = HellflameLook.get();
        BufferedImage body = look.idle[0][0], fire = look.fire[0][0][0];
        BufferedImage out = new BufferedImage(body.getWidth(), body.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(body, 0, 0, null);
        g.drawImage(fire, 0, 0, null);
        g.dispose();
        return out;
    }

    /** Tiga skill Hellflame yang bisa diarahkan manual: Ashen Prison, Tali Api, Tornado Api. */
    public int commandSkillCount() { return 3; }

    public String commandSkillName(int index) {
        String name = rawSkillName(index);
        return gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).unlocked(index) ? name : name + " (Lv " + Item.HeroGear.skillLevel(index) + ")";
    }

    private String rawSkillName(int index) {
        if (index == 0) return "Ashen Prison";
        if (index == 1) return "Fire Rope";
        if (index == 2) return "Fire Tornado";
        return "Skill";
    }

    public double commandSkillRangeTiles(int index) {
        if (index == 0) return CMD_PRISON_RANGE_TILES;
        if (index == 1) return CMD_HAND_RANGE_TILES;
        if (index == 2) return TORNADO_PULL_TILES;       // tornado muncul di tempat Hellflame berdiri: lingkarannya = jangkauan sedotnya
        return 0.0;
    }

    /** Bebas dipakai kapan saja: cuma ketahan kalau skillnya sendiri masih jalan atau cooldown manualnya belum habis. Ayunan biasa dan sangkar yang lagi jalan nggak menghalangi. */
    public boolean canCommandSkill(int index) {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).unlocked(index)) return false;
        if (!isAlive()) return false;
        if (tornadoTick > 0 || handTick > 0 || castTick > 0) return false;
        if (index == 0) return cmdPrisonCd <= 0 && !prison.isBusy();
        if (index == 1) return cmdHandCd <= 0;
        if (index == 2) return cmdTornadoCd <= 0;
        return false;
    }

    /** Skill 1 dan 2 menyasar musuh terdekat dari titik bidik, atau titik kosongnya kalau nggak ada musuh; skill 3 (tornado) jalan di tempat dia berdiri. */
    public boolean castCommandSkill(int index, int worldX, int worldY) {
        if (!canCommandSkill(index)) return false;
        if (index == 2) {
            if (!startFireTornado()) return false;
            cmdTornadoCd = CMD_TORNADO_COOLDOWN;
            return true;
        }
        double range = (index == 0 ? CMD_PRISON_RANGE_TILES : CMD_HAND_RANGE_TILES) * gp.tileSize;
        Entity foe = enemyNear(worldX, worldY, CMD_PICK_TILES * gp.tileSize, range);
        if (foe == null) foe = new CastMarker(gp, worldX, worldY);   // tempat kosong / acak: skill tetap jalan ke titik itu
        if (index == 0) {
            castPrison(foe);
            cmdPrisonCd = CMD_PRISON_COOLDOWN;
            return true;
        }
        if (!startFireHand(foe)) return false;
        cmdHandCd = CMD_HAND_COOLDOWN;
        return true;
    }

    /** Musuh hidup (monster atau tentara merah) paling dekat ke titik (wx, wy), maksimal pickPx dari titik itu dan rangePx dari Hellflame. */
    private Entity enemyNear(int wx, int wy, double pickPx, double rangePx) {
        Entity best = null;
        double bestD = pickPx;
        for (Entity m : gp.outsideMonsters()) {
            if (!isLiveEnemy(m)) continue;
            double d = Math.hypot(centerX(m) - wx, centerY(m) - wy);
            if (d < bestD && distanceTo(m) <= rangePx) { bestD = d; best = m; }
        }
        if (gp.inOutsideWorld() && gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g == null || !g.isHostile() || !isLiveEnemy(g)) continue;
                double d = Math.hypot(centerX(g) - wx, centerY(g) - wy);
                if (d < bestD && distanceTo(g) <= rangePx) { bestD = d; best = g; }
            }
        }
        return best;
    }
}
