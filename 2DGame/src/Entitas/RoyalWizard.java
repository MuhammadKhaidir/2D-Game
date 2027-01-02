package Entitas;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;

/**
 * Royal Wizard: penyihir BAIK penjaga Istana Kerajaan. Dia tidak bisa dipukul player, kerjanya patroli
 * bolak-balik di jalan utama istana: dari sisi selatan air mancur di alun-alun sampai gerbang / awal jembatan, berhenti
 * sebentar di tiap ujung (memandangi air mancur, memandangi parit dan jembatan), lalu jalan lagi.
 *
 * Tempur (meniru {@link Wizard} api, tapi arahnya dibalik): kalau pas patroli ada monster dalam jangkauan, dia berhenti, ngecas,
 * lalu menembakkan Fireball yang sama kayak Wizard api (ledakan berradius, melukai semua monster di dalamnya). Setelah
 * monsternya mati / pergi dia lanjut patroli. Sebaliknya monster bisa menyerangnya (lewat MinionTargeting, sama kayak
 * Guardian): HP-nya habis = mati, lalu muncul lagi di air mancur setelah RESPAWN_TICKS. Kill oleh dia nggak ngasih koin.
 *
 * Skill METEOR (lihat {@link MeteorFx}): kalau lagi ada musuh dan cooldown-nya siap, dia merapal lalu menjatuhkan meteor di
 * kerumunan musuh paling padat. Damage besar berarea + kawah terbakar. Cuma melukai monster, sama kayak bola apinya.
 *
 * Tampilan: jubah biru kerajaan, topi lancip biru, janggut putih panjang. Semua frame dibuat dari frame badan player lewat
 * kode, lihat {@link RoyalWizardLook}. Bukan Wizard api musuh di biome terkutuk ({@link Wizard}): ini kelas terpisah.
 *
 * Badannya padat: player dan monster nggak bisa menembusnya (lihat Collision.blockedByRoyalWizard). Sebaliknya dia nggak
 * menembus player / Guardian / monster: kalau ada yang menghalangi dia berdiri diam (animasi IDLE, bukan jalan di tempat),
 * kalau masih terhalang dia geser ke lajur lain di jalan yang lebar itu, lalu balik ke tengah jalan setelah lewat.
 *
 * Bukan Entity biasa (nggak masuk monsters[] / npc[]), jadi nggak ikut hitungan quest dan nggak disimpan di save: selalu
 * dibuat ulang di ujung air mancur lewat gp.setupGame(). Dirender lewat TileM (tipe 11) dan diupdate di GamePanel.update().
 */
public class RoyalWizard extends Entity {

    // ---- rute patroli (tile). Lurus di tengah jalan utama istana (kolom 697..703 => tengahnya 700).
    /** Kolom tengah jalan utama. */
    public static final int ROUTE_COL = (bahan.RoyalCastle.AVE0 + bahan.RoyalCastle.AVE1) / 2;
    /** Ujung utara rute: tepat di sisi selatan air mancur (air mancur menempati baris 148..153). */
    public static final int FOUNTAIN_ROW = 154;
    /** Ujung selatan rute: di atas jembatan, sedikit setelah gerbang (gerbang selesai di baris Y1, jembatan mulai di Y1 - 1). */
    public static final int GATE_ROW = bahan.RoyalCastle.Y1 + 1;

    // ---- angka gampang diubah di sini
    private static final double WALK_SPEED = 1.5;     // piksel per tick (60 tick = 1 detik), pelan karena dia cuma jalan-jalan
    private static final int PAUSE_FOUNTAIN = 420;    // berhenti di air mancur: 7 detik
    private static final int PAUSE_GATE = 300;        // berhenti di gerbang: 5 detik
    private static final int BLOCK_WAIT = 45;         // terhalang segini tick = coba geser lajur
    private static final int BLOCK_GIVEUP = 600;      // terhalang segini tick (10 detik) = putar balik
    private static final int RETURN_DELAY = 150;      // jalan lancar segini tick di lajur samping = balik ke tengah jalan
    private static final int LANE_SHIFT = 2;          // lajur samping: 2 tile di kiri / kanan tengah jalan (jalan lebarnya 7 tile)
    private static final int NEAR_TILES = 36;         // lebih dekat dari ini = collision dunia dicek; jauh = cukup ikuti rute lurus
    private static final int TAG_TILES = 5;           // nama muncul kalau player sedekat ini
    private static final int STILL_GRACE = 4;         // posisi nggak bergeser lebih dari segini tick = animasi IDLE
    // Hadap 8 arah kayak player (sama kayak Guardian): serong = hadap kiri / kanan, atas / bawah cuma kalau hampir lurus vertikal.
    private static final double FACE_VERT_ENTER = 0.35;
    private static final double FACE_VERT_LEAVE = 0.5;

    // ---- tempur (angka sihir sama dengan Wizard api, gampang diubah di sini). 1 tick = 1/40 detik.
    private static final int MAX_LIFE = 1500;
    private static final int AGGRO_RADIUS = 360;      // monster sedekat ini = ditembak (harus lebih kecil dari CAST_RANGE)
    private static final int LEASH_RADIUS = 480;      // target yang sudah dikunci dilepas kalau lebih jauh dari ini
    private static final int CAST_RANGE = 400;        // mulai ngecas kalau target sedekat ini (bola api jangkauannya 9 tile)
    private static final int NO_SHOT_GIVEUP = 120;    // target nggak bisa ditembak (terhalang tembok / kejauhan) segini tick = lepas
    private static final int IGNORE_TICKS = 400;      // target yang dilepas diabaikan selama ini
    private static final int REGEN_DELAY = 200;       // tenang segini tick (5 detik) baru HP pulih pelan
    private static final int REGEN_RATE = 20;         // HP pulih tiap 20 tick
    private static final int HIT_FLASH_FRAMES = 5;
    private static final int DEAD_LIE_TICKS = 90;
    private static final int DEAD_FADE_TICKS = 50;
    private static final int RESPAWN_TICKS = 40 * 60; // 60 detik setelah mati, muncul lagi di air mancur
    private static final int CAST_LOCK = 20;          // lama pose cast: 4 frame x 5 tick, sama kayak serang mage pasukan
    private static final int CAST_RELEASE = 10;       // frame sihir dilepas
    private static final int CHARGE_TICKS = 30;       // ngumpulin tenaga sebelum nembak
    private static final int CAST_COOLDOWN = 80;      // jeda antar tembakan
    private static final float POWER = 0.5f;          // kekuatan tembakan 0..1
    private static final int MIN_DAMAGE = 30;         // damage ke monster pas power 0...
    private static final int MAX_DAMAGE = 200;        // ...sampai power 1
    private static final float SIZE_BOOST = 1.1f;     // bola api +110% di power 1
    private static final float BLAST_BOOST = 1.0f;    // radius ledakan +100% di power 1
    private static final float FIRE_SPEED = 9f;       // px per frame
    private static final float RANGE_TILES = 9f;      // jarak maksimal (tile)
    private static final int BLAST_RADIUS = 84;       // radius ledakan dasar (px)
    private static final int BLAST_FRAMES = 16;       // lama ring ledakan dasar
    private static final int MAX_SPARKS = 220;
    // ---- skill meteor (waktu & radius ada di MeteorFx)
    private static final int METEOR_COOLDOWN = 15 * 40;   // 15 detik
    private static final int METEOR_DAMAGE = 600;         // damage waktu menghantam
    private static final int METEOR_BURN_DAMAGE = 25;     // damage kawah tiap setengah detik
    private static final String SFX_CAST = "FireWhoosh.wav";
    private static final String SFX_IMPACT = "FireExplosion.wav";
    private static final Color FIRE_Y = new Color(255, 225, 110);
    private static final Color FIRE_O = new Color(255, 140, 30);
    private static final Color FIRE_R = new Color(190, 40, 10);
    private static final Color SMOKE = new Color(70, 60, 60);

    // ---- keterangan buat halaman PAHLAWAN di backpack
    public static int baseLife() { return MAX_LIFE; }

    public static String passiveInfo() { return "Patrols on its own and shoots approaching monsters"; }

    public static HeroSkillInfo[] skillInfos() {
        final int tile = 48;
        int ball = Math.round(MIN_DAMAGE + (MAX_DAMAGE - MIN_DAMAGE) * POWER);
        int burnHits = (MeteorFx.BURN_TICKS - 1) / MeteorFx.BURN_EVERY;
        return new HeroSkillInfo[] {
            new HeroSkillInfo("eldrin_api", "Fireball",
                    HeroSkillInfo.num(ball),
                    "blast " + HeroSkillInfo.num(BLAST_RADIUS * (1 + BLAST_BOOST * POWER) / tile) + " tiles",
                    HeroSkillInfo.sec(CAST_COOLDOWN),
                    "Explodes on hitting an enemy or a wall, range " + HeroSkillInfo.num(RANGE_TILES) + " tiles."),
            new HeroSkillInfo("eldrin_meteor", "Meteor",
                    METEOR_DAMAGE + " + " + burnHits + " x " + METEOR_BURN_DAMAGE + " (max "
                            + HeroSkillInfo.num(METEOR_DAMAGE + burnHits * METEOR_BURN_DAMAGE) + ")",
                    "radius " + HeroSkillInfo.num(MeteorFx.RADIUS / (double) tile) + " tiles",
                    HeroSkillInfo.sec(METEOR_COOLDOWN),
                    "Burning crater " + HeroSkillInfo.sec(MeteorFx.BURN_TICKS) + ": enemies still inside take "
                            + METEOR_BURN_DAMAGE + " every " + HeroSkillInfo.sec(MeteorFx.BURN_EVERY) + ".")
        };
    }

    private enum State { PAUSE, WALK, CAST, METEOR, DYING, ABSENT }

    private final Random rnd = new Random();
    private final RoyalWizardLook look = RoyalWizardLook.get();

    private State state = State.PAUSE;
    private boolean kingdomWarEscort = false;
    private boolean toGate = true;          // arah patroli: true = menuju gerbang (selatan), false = balik ke air mancur (utara)
    private int pauseTimer = 120;
    private int laneOffset = 0;             // 0 = tengah jalan, +-LANE_SHIFT = lagi menghindari yang menghalangi
    private int blockedTicks = 0;           // berturut-turut: ingin jalan tapi mentok
    private int clearTicks = 0;             // berturut-turut: jalan lancar
    private int stillTicks = 0;             // berturut-turut: posisi nggak bergeser sama sekali
    private int dir = 1;                    // 0 = bawah, 1 = atas, 2 = kiri, 3 = kanan (indeks look)
    private boolean moving = false;
    private int animTick = 0;
    private double accX = 0, accY = 0;      // sisa pecahan piksel (kecepatan 1.5 px/tick)
    private double slideAcc = 0;            // sisa pecahan piksel waktu meluncur di samping benda yang menghalangi

    // ---- tempur
    private State resumeState = State.WALK;  // state sebelum ngecas (PAUSE / WALK), dikembalikan setelah tembakan selesai
    private Entity monsterTarget;            // monster yang dikunci (dipertahankan sampai mati / kejauhan / nggak bisa ditembak)
    private Entity ignoreTarget;             // target yang dilepas karena nggak bisa ditembak, diabaikan sebentar
    private int ignoreTimer = 0;
    private int noShotTicks = 0;
    private int attackCd = 0;
    private int castTimer = 0;               // 0..CAST_LOCK, persis kayak Wizard
    private int chargeTicks = 0;
    private Entity castTarget;
    private boolean commandCastAtPoint;
    private float commandCastX, commandCastY;
    private int regenTimer = 0;
    private int whiteFlashTimer = 0;
    private int dyingTimer = 0;
    private int respawnTimer = 0;
    private final MeteorFx meteor;
    private int meteorCd = 0;                // 0 = siap (pertarungan pertama langsung bisa)
    private int meteorTimer = 0;             // lama di pose merapal

    public RoyalWizard(GamePanel gp) {
        super(gp);
        int ts = gp.tileSize;
        this.name = "Eldrin the Wise";
        this.meteor = new MeteorFx(gp);
        this.maxLife = MAX_LIFE;
        this.life = MAX_LIFE;
        this.x = ROUTE_COL * ts;
        this.y = FOUNTAIN_ROW * ts;
        this.solidArea = new Rectangle(8, 16, 32, 32);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
    }

    /** Satu Royal Wizard, mulai di ujung air mancur. Cara pakainya: gp.royalWizard = RoyalWizard.spawn(gp). */
    public static RoyalWizard spawn(GamePanel gp) {
        RoyalWizard w = new RoyalWizard(gp);
        System.out.println("[RoyalWizard] patroli di kolom " + ROUTE_COL + ", baris " + FOUNTAIN_ROW + " (air mancur) sampai " + GATE_ROW + " (gerbang / jembatan)");
        return w;
    }

    /** Ikut ekspedisi perang: tetap di formasi sampai musuh masuk jangkauan sihir. */
    public void setKingdomWarEscort(boolean active) {
        kingdomWarEscort = active;
        monsterTarget = null;
        ignoreTarget = null;
        ignoreTimer = 0;
        noShotTicks = 0;
        if (active) {
            state = State.PAUSE;
            pauseTimer = Integer.MAX_VALUE;
            moving = false;
        } else {
            if (state == State.CAST || state == State.METEOR) resumeState = State.PAUSE;
            else if (state != State.DYING && state != State.ABSENT) state = State.PAUSE;
            pauseTimer = 120;
            toGate = true;
        }
    }

    // =====================================================================  logika

    private int gearDir;

    public void update() {
        int bx = x, by = y;
        updateHero();
        if (x != bx || y != by)
            gearDir = Math.abs(x - bx) > Math.abs(y - by) ? (x < bx ? 2 : 3) : (y < by ? 1 : 0);
        gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).update(this, isAlive(), gearDir, "Eldrin", gp.heroRoster.has(Main.HeroRoster.Hero.ELDRIN));
    }

    private void updateHero() {
        int ox = x, oy = y;
        animTick++;
        if (whiteFlashTimer > 0) whiteFlashTimer--;
        tickEffects();                              // bola api yang sudah dilepas tetap jalan walau dia lagi mati
        tickMeteor();
        if (state == State.DYING) {
            if (++dyingTimer >= DEAD_LIE_TICKS + DEAD_FADE_TICKS) { state = State.ABSENT; respawnTimer = RESPAWN_TICKS; }
            return;
        }
        if (state == State.ABSENT) {
            if (--respawnTimer <= 0) reappear();
            return;
        }
        updateLogic();
        // Animasi jalan cuma kalau posisinya benar-benar bergeser. Menabrak / nyangkut / diam di tempat = IDLE, bukan jalan di tempat.
        stillTicks = (x != ox || y != oy) ? 0 : stillTicks + 1;
        if (stillTicks > STILL_GRACE) moving = false;
    }

    private void updateLogic() {
        int ts = gp.tileSize;
        boolean near = Math.abs(x - gp.player.x) < NEAR_TILES * ts && Math.abs(y - gp.player.y) < NEAR_TILES * ts;

        if (attackCd > 0) attackCd--;
        if (ignoreTimer > 0 && --ignoreTimer == 0) ignoreTarget = null;
        if (meteorCd > 0) meteorCd--;
        if (state == State.CAST) { updateCast(); return; }
        if (state == State.METEOR) { updateMeteorCast(); return; }

        // Monster di sekitar: dikunci satu per satu, dia berdiri diam menghadapnya dan menembak. Selama ada target patroli ditahan.
        if (!near) monsterTarget = null;
        else if (!lockValid(monsterTarget)) {
            monsterTarget = (animTick % 8 == 0) ? findMonster() : null;   // cari tiap 8 tick saja, cukup
            noShotTicks = 0;
        }
        if (monsterTarget != null) {
            fightMonster();
            return;
        }
        if (kingdomWarEscort) { moving = false; return; }
        if (life < maxLife) {                       // lagi tenang: HP pulih pelan
            if (regenTimer < REGEN_DELAY) regenTimer++;
            else if (animTick % 20 == 0) life = Math.min(maxLife, life + REGEN_RATE);
        }

        if (state == State.PAUSE) {
            moving = false;
            if (--pauseTimer <= 0) { state = State.WALK; blockedTicks = 0; clearTicks = 0; }
            return;
        }

        // Jauh dari player nggak ada yang bisa menghalangi, jadi selalu di tengah jalan.
        if (!near) laneOffset = 0;

        int targetX = (ROUTE_COL + laneOffset) * ts;
        int targetY = (toGate ? GATE_ROW : FOUNTAIN_ROW) * ts;
        int tx = targetX - x, ty = targetY - y;
        if (Math.abs(tx) <= 2 && Math.abs(ty) <= 2) { arrive(); return; }

        moving = moveToward(tx, ty, WALK_SPEED, near);
        if (moving) {
            blockedTicks = 0;
            if (laneOffset != 0 && ++clearTicks > RETURN_DELAY) { laneOffset = 0; clearTicks = 0; }
            return;
        }

        clearTicks = 0;
        blockedTicks++;
        if (blockedTicks >= BLOCK_GIVEUP) {        // buntu lama (misal ada benda baru yang menutup jalan): putar balik saja
            toGate = !toGate;
            laneOffset = 0;
            blockedTicks = 0;
        } else if (blockedTicks >= BLOCK_WAIT && (blockedTicks - BLOCK_WAIT) % 30 == 0) {
            pickLane();                            // kalau dua lajur samping penuh, dicoba lagi tiap setengah detik
        }
    }

    /** Sampai di ujung rute: berdiri, hadap ke air mancur (utara) atau ke jembatan (selatan), lalu nanti balik. */
    private void arrive() {
        state = State.PAUSE;
        moving = false;
        accX = 0;
        accY = 0;
        pauseTimer = toGate ? PAUSE_GATE : PAUSE_FOUNTAIN;
        dir = toGate ? 0 : 1;
        toGate = !toGate;
    }

    /** Ada yang menghalangi cukup lama: geser ke lajur samping (atau balik ke tengah) yang kosong. */
    private void pickLane() {
        int[] options = laneOffset == 0
                ? (rnd.nextBoolean() ? new int[] { -LANE_SHIFT, LANE_SHIFT } : new int[] { LANE_SHIFT, -LANE_SHIFT })
                : new int[] { 0, -laneOffset };
        for (int off : options) {
            int lx = (ROUTE_COL + off) * gp.tileSize;
            if (!blockedAt(lx, y, true)) {
                laneOffset = off;
                blockedTicks = 0;
                return;
            }
        }
        // dua sisi sama-sama penuh: tunggu dulu, nanti dicoba lagi
    }

    // =====================================================================  tempur

    /** True kalau Royal Wizard masih hidup (belum mati / nunggu muncul lagi). */
    public boolean isAlive() { return state != State.DYING && state != State.ABSENT; }

    /** Dua skill Eldrin yang dapat diarahkan manual. */
    public int commandSkillCount() { return 2; }

    public String commandSkillName(int index) {
        String name = rawSkillName(index);
        return gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).unlocked(index) ? name : name + " (Lv " + Item.HeroGear.skillLevel(index) + ")";
    }

    private String rawSkillName(int index) {
        if (index == 0) return "Fireball";
        if (index == 1) return "Meteor";
        return "Skill";
    }

    public double commandSkillRangeTiles(int index) {
        if (index == 0) return RANGE_TILES - 0.5; // memberi ruang untuk posisi tangan di depan badan
        if (index == 1) return LEASH_RADIUS / (double) gp.tileSize;
        return 0.0;
    }

    public boolean canCommandSkill(int index) {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).unlocked(index)) return false;
        if (!isAlive() || state == State.CAST || state == State.METEOR || attackCd > 0) return false;
        if (index == 0) return true;
        if (index == 1) return meteorCd <= 0;
        return false;
    }

    /** Mulai cast manual ke koordinat dunia yang dipilih player. */
    public boolean castCommandSkill(int index, int worldX, int worldY) {
        if (!canCommandSkill(index)) return false;
        if (index == 0) {
            resumeState = state;
            state = State.CAST;
            castTimer = 0;
            chargeTicks = 0;
            castTarget = null;
            commandCastAtPoint = true;
            commandCastX = worldX;
            commandCastY = worldY;
            regenTimer = 0;
            moving = false;
            faceToward(worldX - centerX(), worldY - centerY());
            return true;
        }
        if (index == 1) {
            resumeState = state;
            state = State.METEOR;
            meteorTimer = 0;
            castTarget = null;
            commandCastAtPoint = false;
            meteorCd = METEOR_COOLDOWN;
            regenTimer = 0;
            moving = false;
            meteor.start(worldX, worldY);
            faceToward(worldX - centerX(), worldY - centerY());
            playNear(SFX_CAST, 3f);
            return true;
        }
        return false;
    }

    /** True kalau dia lagi mengincar `hunter`. Dipakai MinionTargeting: monster yang lagi diincar / memukulnya membalas dia, bukan player. */
    public boolean isTargeting(Entity hunter) { return isAlive() && monsterTarget == hunter; }

    private int centerX() { return x + solidArea.x + solidArea.width / 2; }
    private int centerY() { return y + solidArea.y + solidArea.height / 2; }
    private static int cx(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2; }
    private static int cy(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2; }
    private double distTo(Entity e) { return Math.hypot(cx(e) - centerX(), cy(e) - centerY()); }

    /** Monster ini hidup dan bisa kena sihir? Pola sama kayak DeathTotemManager.isLive. */
    static boolean isLive(Entity e) {   // dipakai juga oleh Juggernaut
        if (e.isDead || e.life <= 0 || e.solidArea == null) return false;
        if (e instanceof Skeleton)               return ((Skeleton) e).alive;
        if (e instanceof SkeletonKing)           return ((SkeletonKing) e).alive;
        if (e instanceof Golem)                  return ((Golem) e).isAlive();
        if (e instanceof Golemite)               return ((Golemite) e).isAlive();
        if (e instanceof Wolf)                   return ((Wolf) e).isAlive();
        if (e instanceof Werewolf)               return ((Werewolf) e).isAlive();
        if (e instanceof Wizard)                 return ((Wizard) e).isAlive();
        if (e instanceof DrownedSoldier)         return ((DrownedSoldier) e).isAlive();
        return true;
    }

    private boolean validMonster(Entity m) {
        return m != null && m != this && m != ignoreTarget && isLive(m);
    }

    /** Kunci masih sah: monsternya hidup dan masih dalam batas leash. */
    private boolean lockValid(Entity t) {
        return validMonster(t) && distTo(t) <= LEASH_RADIUS;
    }

    /** Monster terdekat di dalam AGGRO_RADIUS yang bisa ditembak (nggak terhalang tembok). */
    private Entity findMonster() {
        if (!gp.inOutsideWorld()) return null;
        Entity best = null;
        double bestD = AGGRO_RADIUS;
        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (!validMonster(m)) continue;
                double d = distTo(m);
                if (d < bestD && clearShot(m)) { bestD = d; best = m; }
            }
        }
        if (gp.kingdomWar != null && gp.kingdomWar.isBattleActive() && gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g == null || !g.isHostile() || !isLive(g)) continue;
                double d = distTo(g);
                if (d < bestD && clearShot(g)) { bestD = d; best = g; }
            }
        }
        return best;
    }

    /** Garis lurus ke target nggak nabrak tembok / pohon? */
    private boolean clearShot(Entity t) {
        float x0 = centerX(), y0 = centerY(), dx = cx(t) - x0, dy = cy(t) - y0;
        int steps = Math.max(1, (int) (Math.hypot(dx, dy) / 12));
        for (int i = 1; i < steps; i++) {
            if (fireBlockedAt(x0 + dx * i / steps, y0 + dy * i / steps)) return false;
        }
        return true;
    }

    /** Ada target terkunci: berdiri diam menghadapnya, tembak kalau sudah siap. Nggak bisa ditembak lama = lepas, cari yang lain. */
    private void fightMonster() {
        Entity t = monsterTarget;
        moving = false;
        faceToward(cx(t) - centerX(), cy(t) - centerY());
        if (distTo(t) <= CAST_RANGE && clearShot(t)) {
            noShotTicks = 0;
            if (attackCd == 0) {
                if (gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).unlocked(1) && meteorCd == 0 && !meteor.active()) startMeteor(t);
                else startCast(t);
            }
        } else if (++noShotTicks > NO_SHOT_GIVEUP) {
            ignoreTarget = t;
            ignoreTimer = IGNORE_TICKS;
            monsterTarget = null;
            noShotTicks = 0;
        }
    }

    /**
     * Serangan monster ke Royal Wizard (dipanggil lewat MinionTargeting.applyDamage, sama kayak Guardian). Monster yang memukulnya
     * jadi target balasan, KECUALI dia sudah mengunci monster lain.
     */
    public void takeDamageFromMonster(int dmg, Entity attacker) {
        if (!isAlive() || dmg <= 0) return;
        dmg = gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).reduce(dmg);
        if (dmg <= 0) return;
        life -= dmg;
        whiteFlashTimer = HIT_FLASH_FRAMES;
        regenTimer = 0;
        if (gp.damagePopups != null) gp.damagePopups.spawnAt(centerX(), y + solidArea.y, dmg, Main.DamagePopup.Type.ENEMY);
        if (life <= 0) {
            life = 0;
            die();
            return;
        }
        if (!lockValid(monsterTarget) && validMonster(attacker)) {
            monsterTarget = attacker;
            noShotTicks = 0;
        }
    }

    /** Serangan Guardian merah saat perang memakai efek luka dan state mati Royal Wizard. */
    @Override
    public void takeDamageFromGuardian(int dmg, Guardian attacker) {
        if (!isAlive() || dmg <= 0) return;
        dmg = gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).reduce(dmg);
        if (dmg <= 0) return;
        life -= dmg;
        whiteFlashTimer = HIT_FLASH_FRAMES;
        regenTimer = 0;
        if (gp.damagePopups != null) gp.damagePopups.spawnAt(centerX(), y + solidArea.y, dmg, Main.DamagePopup.Type.ENEMY);
        if (life <= 0) {
            life = 0;
            die();
            return;
        }
        if (attacker != null && attacker.isHostile() && !lockValid(monsterTarget)) {
            monsterTarget = attacker;
            noShotTicks = 0;
        }
    }

    private void die() {
        state = State.DYING;
        dyingTimer = 0;
        isDead = true;
        moving = false;
        monsterTarget = null;
        castTarget = null;
        commandCastAtPoint = false;
        meteor.cancelCharge();
    }

    /** Muncul lagi di ujung air mancur dengan HP penuh. */
    private void reappear() {
        x = ROUTE_COL * gp.tileSize;
        y = FOUNTAIN_ROW * gp.tileSize;
        life = maxLife;
        isDead = false;
        state = State.PAUSE;
        pauseTimer = 120;
        toGate = true;
        laneOffset = 0;
        blockedTicks = 0;
        clearTicks = 0;
        stillTicks = 0;
        accX = 0;
        accY = 0;
        attackCd = 0;
        meteorCd = 0;
        dir = 0;
        moving = false;
        monsterTarget = null;
        castTarget = null;
        commandCastAtPoint = false;
        ignoreTarget = null;
    }

    // ---- sihir (meniru Wizard api: pose cast frame pukulan player, tahan buat ngecas, lepas di CAST_RELEASE)

    private void startCast(Entity target) {
        resumeState = state;
        state = State.CAST;
        castTimer = 0;
        chargeTicks = 0;
        castTarget = target;
        commandCastAtPoint = false;
        regenTimer = 0;
    }

    private void updateCast() {
        moving = false;
        Entity aim = (castTarget != null && lockValid(castTarget)) ? castTarget : null;
        if (aim == null && !commandCastAtPoint && castTimer < CAST_RELEASE) { // target AI mati / pergi sebelum sempat nembak
            attackCd = 20;
            castTarget = null;
            commandCastAtPoint = false;
            state = resumeState;
            return;
        }
        if (castTimer < CAST_LOCK) {
            if (castTimer == 0 && chargeTicks < CHARGE_TICKS) {
                chargeTicks++;                              // frame pertama ditahan, tenaga terkumpul
                gather();
                if (commandCastAtPoint) faceToward(commandCastX - centerX(), commandCastY - centerY());
                else faceToward(cx(aim) - centerX(), cy(aim) - centerY());
            } else {
                castTimer++;
                if (castTimer == CAST_RELEASE) {
                    if (commandCastAtPoint) releaseAtPoint(commandCastX, commandCastY);
                    else release(aim);
                }
            }
        }
        if (castTimer >= CAST_LOCK) {
            attackCd = CAST_COOLDOWN;
            castTarget = null;
            commandCastAtPoint = false;
            state = resumeState;
        }
    }

    /** Frame dorong tangan (0-3), 5 tick per frame kayak mage pasukan. Selama ngecas tertahan di frame 0. */
    private int castPoseFrame() {
        return Math.min(RoyalWizardLook.CAST_FRAMES - 1, castTimer * RoyalWizardLook.CAST_FRAMES / CAST_LOCK);
    }

    private float chargeT() {
        return Math.min(1f, chargeTicks / (float) Math.max(1, CHARGE_TICKS));
    }

    /** Vektor arah hadap: {dx, dy} (0 = bawah, 1 = atas, 2 = kiri, 3 = kanan). */
    private int[] faceVec() {
        switch (dir) {
            case 1:  return new int[] { 0, -1 };
            case 2:  return new int[] { -1, 0 };
            case 3:  return new int[] { 1, 0 };
            default: return new int[] { 0, 1 };
        }
    }

    /** Posisi telapak di sprite 64x64, per arah (bawah, atas, kiri, kanan) dan per frame cast. */
    private static final int[][][] HAND = {
            { {42, 28}, {41, 36}, {23, 29}, {23, 29} },
            { {17, 38}, {20, 25}, {43, 33}, {43, 33} },
            { {46, 33}, {35, 36}, {22, 27}, {22, 27} },
            { {18, 33}, {29, 36}, {42, 27}, {42, 27} },
    };

    /** Titik tangan di koordinat dunia (tempat bola api muncul), ikut frame yang lagi tampil. */
    private float[] handWorld() {
        int[] h = HAND[dir][castPoseFrame()];
        float scale = gp.tileSize * 2 / (float) RoyalWizardLook.SRC;
        // sama dengan posisi gambar di drawHero(): drawX = x - ts/2, drawY = y - ts/3
        return new float[] { x - gp.tileSize / 2 + h[0] * scale, y - gp.tileSize / 3 + h[1] * scale };
    }

    /** Bola api yang baru dilempar masih kecil, lalu membesar sambil melesat (12 tick pertama). */
    private static float grow(Fireball f) {
        return 0.25f + 0.75f * Math.min(1f, f.travelled / (FIRE_SPEED * 12f));
    }

    // ---- skill meteor

    /** Sasaran = monster yang paling banyak temannya di dalam radius ledakan. */
    private Entity densest(Entity fallback) {
        List<Entity> vs = victims();
        Entity best = fallback;
        int bestN = 0;
        for (Entity a : vs) {
            if (distTo(a) > LEASH_RADIUS) continue;
            int n = 0;
            for (Entity b : vs) if (Math.hypot(cx(a) - cx(b), cy(a) - cy(b)) <= MeteorFx.RADIUS) n++;
            if (n > bestN) { bestN = n; best = a; }
        }
        return best;
    }

    private void startMeteor(Entity t) {
        UltCutin.request(this, "ELDRIN", "METEOR", look.idle[0], null,
        new java.awt.Color(52, 60, 140), () -> {
            releaseMeteor(t);
            return true;
        });
    }

    private void releaseMeteor(Entity t) {
        resumeState = state;
        state = State.METEOR;
        meteorTimer = 0;
        castTarget = densest(t);
        meteorCd = METEOR_COOLDOWN;
        regenTimer = 0;
        meteor.start(cx(castTarget), cy(castTarget));
        faceToward(cx(castTarget) - centerX(), cy(castTarget) - centerY());
        playNear(SFX_CAST, 3f);
    }

    private void updateMeteorCast() {
        moving = false;
        if (castTarget != null && isLive(castTarget)) meteor.aim(cx(castTarget), cy(castTarget));
        if (++meteorTimer >= MeteorFx.CHARGE_TICKS + MeteorFx.FALL_TICKS) {
            attackCd = CAST_COOLDOWN;
            castTarget = null;
            state = resumeState;
        }
    }

    private void tickMeteor() {
        MeteorFx.Event ev = meteor.tick();
        if (ev == MeteorFx.Event.NONE) return;
        int dmg = ev == MeteorFx.Event.IMPACT ? METEOR_DAMAGE : METEOR_BURN_DAMAGE;
        for (Entity m : victims()) {
            Rectangle b = boxOf(m);
            if (Math.hypot(b.getCenterX() - meteor.tx, b.getCenterY() - meteor.ty) <= MeteorFx.RADIUS) hurt(m, dmg);
        }
        if (ev == MeteorFx.Event.IMPACT) playNear(SFX_IMPACT, 5.5f);
    }

    /** Lingkaran sihir & kawah, digambar di bawah semua karakter (TileM). */
    public void drawGroundFx(Graphics2D g2) { meteor.drawGround(g2); }

    /** Meteor & ledakannya, digambar di atas semua karakter (GamePanel.drawOutsideOverlays). */
    public void drawSkyFx(Graphics2D g2) {
        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        meteor.drawSky(g2, centerX(), centerY());
        if (oldAA != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA);
    }

    public float shake() { return meteor.shake(); }
    public int shakeX() { return Math.round((float) Math.sin(System.nanoTime() / 14_000_000.0) * shake()); }
    public int shakeY() { return Math.round((float) Math.cos(System.nanoTime() / 9_000_000.0) * shake() * 0.8f); }

    // ---- bola api yang melayang / meledak (bisa lebih dari satu)

    private static final class Fireball {
        float px, py, dx, dy, travelled;
        boolean flying = true, blasting;
        float bx, by;           // titik ledakan
        int blastTimer, blastFrames;
        float blastR;
        int damage;
        float maxTravel;          // > 0 hanya untuk Fireball perintah manual (berhenti tepat di titik bidik)
        float power;
    }

    private final List<Fireball> balls = new ArrayList<>();

    /** Sihir dilepas: bola api muncul di telapak tangan dan melesat ke target. */
    private void release(Entity aim) {
        float[] h = handWorld();
        Fireball f = new Fireball();
        f.power = POWER;
        f.px = h[0];
        f.py = h[1];

        float ax, ay;
        if (aim != null) {
            ax = cx(aim) - f.px;
            ay = cy(aim) - f.py;
        } else {
            int[] d = faceVec();
            ax = d[0];
            ay = d[1];
        }
        float len = (float) Math.hypot(ax, ay);
        if (len < 1e-3f) { int[] d = faceVec(); ax = d[0]; ay = d[1]; len = 1f; }
        f.dx = ax / len;
        f.dy = ay / len;
        f.damage = Math.round(MIN_DAMAGE + (MAX_DAMAGE - MIN_DAMAGE) * f.power);
        balls.add(f);

        playNear(SFX_CAST, 0.8f + 3.2f * f.power);
        int n = 8 + (int) (10 * f.power);
        float fs = 1f + SIZE_BOOST * f.power;
        for (int i = 0; i < n; i++) {
            spawnSpark(f.px, f.py, f.dx * 2f + (rnd.nextFloat() - .5f) * 3f, f.dy * 2f + (rnd.nextFloat() - .5f) * 3f,
                    1.5f, 10 + rnd.nextInt(6), FIRE_Y, FIRE_R, 0.9f);
        }
    }

    /** Varian Fireball manual: proyektil berhenti di titik bidik, bukan terus sampai batas otomatis 9 tile. */
    private void releaseAtPoint(float targetX, float targetY) {
        float[] h = handWorld();
        Fireball f = new Fireball();
        f.power = POWER;
        f.px = h[0];
        f.py = h[1];
        float ax = targetX - f.px;
        float ay = targetY - f.py;
        float len = (float) Math.hypot(ax, ay);
        if (len < 1e-3f) {
            int[] d = faceVec();
            ax = d[0];
            ay = d[1];
            len = 1f;
        }
        f.dx = ax / len;
        f.dy = ay / len;
        f.maxTravel = Math.max(12f, len);
        f.damage = Math.round(MIN_DAMAGE + (MAX_DAMAGE - MIN_DAMAGE) * f.power);
        balls.add(f);

        playNear(SFX_CAST, 0.8f + 3.2f * f.power);
        int n = 8 + (int) (10 * f.power);
        float fs = 1f + SIZE_BOOST * f.power;
        for (int i = 0; i < n; i++)
            spawnSpark(f.px, f.py, f.dx * 2f + (rnd.nextFloat() - .5f) * 3f,
                    f.dy * 2f + (rnd.nextFloat() - .5f) * 3f,
                    1.5f, 10 + rnd.nextInt(6), FIRE_Y, FIRE_R, 0.9f);
    }

    /** Bunyi cuma kalau cukup dekat dengan player (biar nggak berisik dari seberang peta). */
    private void playNear(String sfx, float volume) {
        if (Math.hypot(centerX() - (gp.player.x + gp.player.solidArea.x + gp.player.solidArea.width / 2),
                       centerY() - (gp.player.y + gp.player.solidArea.y + gp.player.solidArea.height / 2)) < 900) gp.playSE(sfx, volume);
    }

    /** Percikan api tersedot ke tangan; makin lama ngecas makin banyak & makin jauh asalnya. */
    private void gather() {
        float t = chargeT();
        float[] h = handWorld();
        int n = animTicks() % 2 == 0 ? 1 : 0;
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float dist = 9f + 5f * t + rnd.nextFloat() * 3f;
            float cxx = (float) Math.cos(a), cyy = (float) Math.sin(a);
            spawnSpark(h[0] + cxx * dist, h[1] + cyy * dist, -cxx * dist / 9f, -cyy * dist / 9f,
                    1f + t, 9, FIRE_Y, FIRE_R, 1f);
        }
    }

    /** Semua monster hidup di dunia luar: yang kena bola api / ledakan Royal Wizard. Player, Guardian, dan minion player aman. */
    private List<Entity> victims() {
        List<Entity> out = new ArrayList<>();
        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (m != null && m != this && isLive(m)) out.add(m);
            }
        }
        if (gp.kingdomWar != null && gp.kingdomWar.isBattleActive() && gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g != null && g.isHostile() && isLive(g)) out.add(g);
            }
        }
        return out;
    }

    /** True kalau titik dunia (wx, wy) nabrak collision dunia. Air nggak menghalangi sihir (sama kayak Wizard.fireBlockedAt). */
    private boolean fireBlockedAt(float wx, float wy) {
        Rectangle box = new Rectangle((int) wx - 5, (int) wy - 5, 10, 10);
        for (Rectangle obj : gp.objCol.objects.near(box)) {
            if (box.intersects(obj) && !gp.waterBoxes.contains(obj)) return true;
        }
        return false;
    }

    /**
     * Kena ledakan = damage lewat takeDamageFromGuardian (jalur yang sama kayak pedang Guardian). Kalau pukulan ini yang
     * mematikan, kill-nya nggak ngasih koin / bounty ke player (lihat Entity.noRewardKill), sama kayak Guardian yang belum disewa.
     */
    private void hurt(Entity m, int dmg) {
        dmg = gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).scaleDamage(dmg);
        m.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.ELDRIN);
        m.takeDamageFromGuardian(dmg, null);
        gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).struck = m;
        if (m.life > 0 && !m.isDead) m.noRewardKill = false;
    }

    /** Update semua bola api & percikan (jalan terus walau Royal Wizard-nya lagi mati). */
    private void tickEffects() {
        if (!balls.isEmpty()) {
            List<Entity> vs = null;
            for (int i = balls.size() - 1; i >= 0; i--) {
                Fireball f = balls.get(i);
                if (f.flying) {
                    if (vs == null) vs = victims();
                    tickFlying(f, vs);
                }
                if (f.blasting) {
                    f.blastTimer++;
                    if (f.blastTimer >= f.blastFrames) f.blasting = false;
                }
                if (!f.flying && !f.blasting) balls.remove(i);
            }
        }
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark sp = sparks.get(i);
            sp.x += sp.vx;
            sp.y += sp.vy;
            sp.vx *= sp.drag;
            sp.vy *= sp.drag;
            if (--sp.life <= 0) sparks.remove(i);
        }
    }

    private void tickFlying(Fireball f, List<Entity> vs) {
        float fs = 1f + SIZE_BOOST * f.power;
        f.px += f.dx * FIRE_SPEED;
        f.py += f.dy * FIRE_SPEED;
        f.travelled += FIRE_SPEED;

        // ekor api + jelaga
        int tail = 2 + (int) (2 * f.power);
        for (int i = 0; i < tail; i++) {
            spawnSpark(f.px - f.dx * 6f * fs, f.py - f.dy * 6f * fs,
                    -f.dx * 0.8f + (rnd.nextFloat() - .5f) * 1.6f * fs, -f.dy * 0.8f + (rnd.nextFloat() - .5f) * 1.6f * fs - 0.15f,
                    (3f + rnd.nextFloat() * 3f) * fs * grow(f), 12 + rnd.nextInt(8) + (int) (6 * f.power), FIRE_Y, FIRE_R, 0.92f);
        }
        if (rnd.nextInt(3) == 0) {
            spawnSpark(f.px - f.dx * 8f * fs, f.py - f.dy * 8f * fs, (rnd.nextFloat() - .5f) * 0.8f, -0.5f - rnd.nextFloat() * 0.5f,
                    3f * fs * grow(f), 20, SMOKE, SMOKE, 0.95f);
        }

        int half = Math.round(11f * fs);
        Rectangle box = new Rectangle((int) f.px - half, (int) f.py - half, half * 2, half * 2);
        boolean hitBody = false;
        for (Entity e : vs) {
            if (box.intersects(boxOf(e))) { hitBody = true; break; }
        }
        boolean hitWall = !hitBody && fireBlockedAt(f.px, f.py);
        float travelLimit = f.maxTravel > 0f ? f.maxTravel : RANGE_TILES * gp.tileSize;
        if (hitBody || hitWall || f.travelled >= travelLimit) {
            // kalau nabrak tembok, ledakan digeser sedikit ke belakang biar nggak "di dalam" tembok
            explode(f, hitWall ? f.px - f.dx * FIRE_SPEED : f.px, hitWall ? f.py - f.dy * FIRE_SPEED : f.py, vs);
        }
    }

    private void explode(Fireball f, float ex, float ey, List<Entity> vs) {
        f.flying = false;
        f.blasting = true;
        f.blastTimer = 0;
        f.blastFrames = BLAST_FRAMES + (int) (10 * f.power);
        f.blastR = BLAST_RADIUS * (1f + BLAST_BOOST * f.power);
        f.bx = ex;
        f.by = ey;

        for (Entity e : vs) {
            Rectangle b = boxOf(e);
            if (Math.hypot(b.getCenterX() - f.bx, b.getCenterY() - f.by) <= f.blastR) gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).grave().strike(e, f.damage, true, d -> hurt(e, d));
        }

        playNear(SFX_IMPACT, 0.6f + 4.4f * f.power);
        float fs = 1f + SIZE_BOOST * f.power;
        int fire = 30 + (int) (60 * f.power);
        for (int i = 0; i < fire; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float sp = (1.5f + rnd.nextFloat() * 4.5f) * (1f + 0.7f * f.power);
            spawnSpark(f.bx, f.by, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp,
                    (2.5f + rnd.nextFloat() * 3.5f) * (0.8f + 0.5f * f.power), 14 + rnd.nextInt(14) + (int) (8 * f.power), FIRE_Y, FIRE_R, 0.9f);
        }
        int smoke = 8 + (int) (14 * f.power);
        for (int i = 0; i < smoke; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            spawnSpark(f.bx, f.by, (float) Math.cos(a) * 1.2f * fs, (float) Math.sin(a) * 1.2f * fs - 0.4f,
                    (5f + rnd.nextFloat() * 3f) * fs, 28 + rnd.nextInt(10), SMOKE, SMOKE, 0.94f);
        }
    }

    // ---- partikel

    private static final class Spark {
        float x, y, vx, vy, size, drag;
        int life, maxLife;
        Color c0, c1;   // warna awal -> akhir (di-lerp sesuai umur)
    }

    private final List<Spark> sparks = new ArrayList<>();

    private void spawnSpark(float px, float py, float vx, float vy, float size, int life, Color c0, Color c1, float drag) {
        if (sparks.size() >= MAX_SPARKS) return;
        Spark sp = new Spark();
        sp.x = px; sp.y = py; sp.vx = vx; sp.vy = vy;
        sp.size = size; sp.maxLife = sp.life = Math.max(1, life);
        sp.c0 = c0; sp.c1 = c1; sp.drag = drag;
        sparks.add(sp);
    }

    // =====================================================================  gerak + collision

    /** Kotak badan (solidArea di posisi dunia), dipakai Collision supaya player dan monster nggak bisa menembusnya. */
    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    /** True kalau Royal Wizard nggak bisa berdiri di (nx, ny): dekat player = collision dunia + badan player / Guardian / monster. */
    private boolean blockedAt(int nx, int ny, boolean near) {
        if (!near) return false;
        return gp.colision.isBlockedByWorld(solidArea, nx, ny) || blockedByBodies(nx, ny);
    }

    private boolean blockedByBodies(int nx, int ny) {
        if (!gp.inOutsideWorld()) return false;
        Rectangle cur = getBodyBox();
        Rectangle next = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        if (!gp.player.isDead && bodyHits(cur, next, boxOf(gp.player))) return true;
        if (gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g == null || g.isDead) continue;
                if (bodyHits(cur, next, g.getBodyBox())) return true;
            }
        }
        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (m == null || m.isDead || m.life <= 0 || m.solidArea == null) continue;
                if (m instanceof Golem && !((Golem) m).isAlive()) continue;
                if (bodyHits(cur, next, boxOf(m))) return true;
            }
        }
        return false;
    }

    private static Rectangle boxOf(Entity e) {
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    /** Menabrak kalau kotak berikutnya numpuk dengan `other`. Kalau sudah terlanjur numpuk, boleh gerak asal menjauh (nggak pernah nyangkut). */
    private static boolean bodyHits(Rectangle cur, Rectangle next, Rectangle other) {
        if (!next.intersects(other)) return false;
        if (!cur.intersects(other)) return true;
        double dn = Math.hypot(next.getCenterX() - other.getCenterX(), next.getCenterY() - other.getCenterY());
        double dc = Math.hypot(cur.getCenterX() - other.getCenterX(), cur.getCenterY() - other.getCenterY());
        return dn < dc;
    }

    /**
     * Satu tick jalan ke arah (tx, ty) dengan kecepatan `speed` px/tick. Lurus ke tujuan (serong kalau pindah lajur), sisa
     * pecahan piksel ditabung di accX / accY. Tiap sumbu dicek sendiri, jadi kalau satu sumbu mentok dia tetap meluncur di
     * sumbu satunya. Return false = mentok total.
     */
    private boolean moveToward(int tx, int ty, double speed, boolean near) {
        double len = Math.hypot(tx, ty);
        if (len < 1) return false;
        double step = Math.min(speed, len);
        accX += tx / len * step;
        accY += ty / len * step;
        int mx = (int) accX, my = (int) accY;     // dibulatkan ke arah nol, jadi nggak pernah kebablasan
        accX -= mx;
        accY -= my;
        if (mx == 0 && my == 0) {                 // belum genap 1 piksel: bukan mentok, KECUALI piksel berikutnya memang buntu
            boolean free = (tx != 0 && !blockedAt(x + Integer.signum(tx), y, near))
                    || (ty != 0 && !blockedAt(x, y + Integer.signum(ty), near));
            if (!free) {
                accX = 0;
                accY = 0;
                return false;
            }
            faceToward(tx, ty);
            return true;
        }
        int movedX = stepAxis(mx, true, near), movedY = stepAxis(my, false, near);
        boolean blockedX = mx != 0 && movedX == 0, blockedY = my != 0 && movedY == 0;
        if (blockedX != blockedY) {
            // Satu sumbu mentok (misal player berdiri tepat di depan): luncur di sumbu satunya dengan kecepatan PENUH, bukan
            // cuma sebesar komponen serongnya, kalau nggak sisa pecahan pikselnya nggak pernah genap dan dia nggak bakal geser.
            boolean horizontal = blockedY;
            int rest = horizontal ? tx : ty;
            if (rest != 0) {
                slideAcc += speed;
                int whole = (int) slideAcc;
                slideAcc -= whole;
                int got = stepAxis(Integer.signum(rest) * Math.min(whole, Math.abs(rest)), horizontal, near);
                if (horizontal) movedX += got; else movedY += got;
            }
        }
        if (blockedX) accX = 0;
        if (blockedY) accY = 0;
        if (movedX == 0 && movedY == 0) {
            accX = 0;
            accY = 0;
            return false;
        }
        // Hadap ikut ARAH TUJUAN, bukan piksel yang kebetulan bergerak di tick ini (supaya jalan serong nggak kedip-kedip).
        // Cuma kalau satu sumbu benar-benar mentok, hadap ikut sumbu yang jalan (sama kayak player.moveWithCollision()).
        if (blockedX && !blockedY) faceToward(0, ty);
        else if (blockedY && !blockedX) faceToward(tx, 0);
        else faceToward(tx, ty);
        return true;
    }

    /** Geser satu sumbu `amount` piksel, satu per satu, berhenti di piksel terakhir yang masih bebas. Return jarak yang berhasil. */
    private int stepAxis(int amount, boolean horizontal, boolean near) {
        int sign = Integer.signum(amount), moved = 0;
        for (int i = 0; i < Math.abs(amount); i++) {
            int nx = horizontal ? x + sign : x, ny = horizontal ? y : y + sign;
            if (blockedAt(nx, ny, near)) break;
            x = nx;
            y = ny;
            moved += sign;
        }
        return moved;
    }

    /** Hadap ke arah vektor (vx, vy) dengan aturan 8 arah kayak player, dengan histeresis di batas sektor. */
    private void faceToward(double vx, double vy) {
        double ax = Math.abs(vx), ay = Math.abs(vy);
        if (ax == 0 && ay == 0) return;
        boolean vertical = dir < 2;
        if (vertical) {
            if (ax > ay * FACE_VERT_LEAVE) vertical = false;
        } else if (ax < ay * FACE_VERT_ENTER) {
            vertical = true;
        }
        if (vertical) dir = vy > 0 ? 0 : 1;
        else dir = vx > 0 ? 3 : 2;
    }

    // =====================================================================  gambar

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        if (!balls.isEmpty() || !sparks.isEmpty()) return true;   // bola api yang masih melayang tetap digambar
        if (state == State.ABSENT) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -2 * ts && sx < gp.screenWidth + 2 * ts && sy > -2 * ts && sy < gp.screenHeight + 2 * ts;
    }

    private float alpha() {
        if (state == State.ABSENT) return 0f;
        if (state == State.DYING) return dyingTimer <= DEAD_LIE_TICKS ? 1f : 1f - (dyingTimer - DEAD_LIE_TICKS) / (float) DEAD_FADE_TICKS;
        return 1f;
    }

    /** Frame mati dari timer: sempoyongan -> jatuh -> tergeletak (diam di frame terakhir). Sama kayak Wizard. */
    private int deadFrame() {
        if (dyingTimer < 8)  return 0;
        if (dyingTimer < 16) return 1;
        return RoyalWizardLook.DEAD_FRAMES - 1;
    }

    private BufferedImage currentFrame() {
        if (state == State.DYING) return look.dead[dir][deadFrame()];
        if (state == State.CAST) return look.cast[dir][castPoseFrame()];
        if (state == State.METEOR) return look.meteor[dir];
        if (moving) return look.walk[dir][(animTick / 7) % RoyalWizardLook.WALK_FRAMES];
        return look.idle[dir];
    }

    private float scrX(float wx) { return wx - gp.player.x + gp.player.screenX; }
    private float scrY(float wy) { return wy - gp.player.y + gp.player.screenY; }

    public void draw(Graphics2D g2) {
        gp.heroRoster.gear(Main.HeroRoster.Hero.ELDRIN).draw(g2, this, isAlive(), gearDir, () -> drawHero(g2));
    }

    private void drawHero(Graphics2D g2) {
        float a = Math.max(0f, Math.min(1f, alpha()));
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;   // persis kayak player.draw()

        if (a > 0f) {
            Composite old = g2.getComposite();
            if (state != State.DYING) {
                int shadowW = ts - 20, shadowH = ts / 4;
                g2.setColor(new Color(0, 0, 0, 100));
                Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);
            }

            BufferedImage img = currentFrame();
            if (whiteFlashTimer > 0) img = HitFlash.whiteVersion(img);
            int bob = (state != State.DYING && state != State.CAST && state != State.METEOR && !moving) ? (animTick / 24) % 2 : 0;   // tarikan napas: naik-turun 1 piksel
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
            Gfx.Fx.sprite(g2, img, drawX, drawY + bob, size, size);
            g2.setComposite(old);

            if (isAlive()) {
                boolean hurt = life < maxLife;
                if (hurt) {                                                // HP bar cuma kalau lagi luka
                    int bw = 56, bh = 5, bx = drawX + (size - bw) / 2, by = drawY - 7;
                    g2.setColor(Color.DARK_GRAY);
                    g2.fillRect(bx, by, bw, bh);
                    g2.setColor(Color.RED);
                    g2.fillRect(bx, by, (int) ((double) life / maxLife * bw), bh);
                }
                int dx = x - gp.player.x, dy = y - gp.player.y;
                if (Math.abs(dx) < TAG_TILES * ts && Math.abs(dy) < TAG_TILES * ts) {
                    g2.setFont(new Font("Monospaced", Font.BOLD, 12));
                    FontMetrics fm = g2.getFontMetrics();
                    int tx = drawX + (size - fm.stringWidth(name)) / 2, ty = drawY - (hurt ? 9 : 2);   // di atas ujung topi
                    g2.setColor(new Color(0, 0, 0, 170));
                    g2.drawString(name, tx + 1, ty + 1);
                    g2.setColor(new Color(160, 215, 255));
                    g2.drawString(name, tx, ty);
                }
            }
        }

        drawFire(g2);
    }

    /** Semua efek api: cahaya & bola api di tangan waktu ngecas, bola api yang melayang, ledakan, percikan (sama kayak Wizard). */
    private void drawFire(Graphics2D g2) {
        boolean casting = state == State.CAST;
        if (!casting && balls.isEmpty() && sparks.isEmpty()) return;

        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        for (Spark sp : sparks) {
            float age = 1f - sp.life / (float) sp.maxLife;          // 0 baru lahir -> 1 mau mati
            float al = Math.max(0f, 1f - age * age);
            float r = sp.size * (1f - 0.55f * age);
            g2.setColor(lerp(sp.c0, sp.c1, age, al));
            g2.fill(new Ellipse2D.Float(scrX(sp.x) - r, scrY(sp.y) - r, r * 2, r * 2));
        }

        if (casting) {
            if (castTimer < CAST_RELEASE && chargeTicks > 0) drawCharge(g2);
        }

        for (Fireball f : balls) {
            if (f.flying) {
                float fs = (1f + SIZE_BOOST * f.power) * grow(f) * 0.75f;   // tampilan api diperkecil, hitbox tetap
                float fx = scrX(f.px), fy = scrY(f.py);
                float fl = 0.9f + rnd.nextFloat() * 0.25f;
                glow(g2, fx, fy, 34f * fl * fs, FIRE_O, 0.45f);
                glow(g2, fx, fy, 20f * fl * fs, FIRE_Y, 0.85f);
                Gfx.FireFx.comet(g2, fx, fy, Math.atan2(f.dy, f.dx), 74f * fs, false, animTicks());
            }
            if (f.blasting) drawBlast(g2, f);
        }

        if (oldAA != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA);
    }

    /** Bola api yang membesar di tangan selama ngecas. */
    private void drawCharge(Graphics2D g2) {
        float t = chargeT();
        boolean full = chargeTicks >= CHARGE_TICKS;
        float[] h = handWorld();
        float gx = scrX(h[0]), gy = scrY(h[1]);
        float f = 0.9f + rnd.nextFloat() * 0.25f;
        float pulse = full ? 1f + 0.18f * (float) Math.sin(chargeTicks * 0.6) : 1f;
        float r = (4f + 3f * t) * f * pulse;          // kecil, pas di genggaman
        glow(g2, gx, gy, r * 1.6f, FIRE_R, 0.30f + 0.25f * t);
        glow(g2, gx, gy, r, FIRE_O, 0.65f);
        Gfx.FireFx.ball(g2, gx, gy, r * 2.6f, false, animTicks(), 1f);
    }

    /** Penghitung frame animasi api (~20 frame per detik). */
    private static int animTicks() { return (int) (System.currentTimeMillis() / 50); }

    /** Ledakan: cahaya + api + ring. */
    private void drawBlast(Graphics2D g2, Fireball f) {
        float t = f.blastTimer / (float) f.blastFrames;       // 0 -> 1
        float bx = scrX(f.bx), by = scrY(f.by);
        glow(g2, bx, by, f.blastR * (0.7f + 0.5f * t), FIRE_O, 0.8f * (1f - t));
        glow(g2, bx, by, f.blastR * 0.45f * (1f - t * 0.5f), Color.WHITE, 0.9f * (1f - t) * (1f - t));
        if (f.power > 0f) glow(g2, bx, by, f.blastR * (0.5f + 0.5f * t), FIRE_R, 0.55f * f.power * (1f - t));

        for (int i = 0; i < 6; i++) {          // lidah api menyebar dari pusat ledakan
            double a = i * Math.PI / 3 + 0.4;
            float d = f.blastR * 0.55f * t;
            Gfx.FireFx.ball(g2, bx + Math.cos(a) * d, by + Math.sin(a) * d * 0.6, f.blastR * (1.1f - 0.5f * t), false,
                    animTicks() + i * 3, 1f - t);
        }
        Gfx.FireFx.ball(g2, bx, by, f.blastR * (1.2f + 0.8f * t), false, animTicks(), 1f - t * t);

        float rr = f.blastR * (0.3f + 0.7f * t);
        g2.setStroke(new BasicStroke(Math.max(1f, (5f + 3f * f.power) * (1f - t))));
        g2.setColor(new Color(255, 190, 70, (int) (230 * (1f - t))));
        g2.draw(new Ellipse2D.Float(bx - rr, by - rr, rr * 2, rr * 2));

        if (f.power > 0.3f) {   // ledakan kuat: ring kedua menyusul
            float t2 = Math.max(0f, (t - 0.2f) / 0.8f);
            float r2 = f.blastR * (0.2f + 0.8f * t2);
            g2.setStroke(new BasicStroke(Math.max(1f, 4f * (1f - t2))));
            g2.setColor(new Color(255, 120, 40, (int) (200 * (1f - t2))));
            g2.draw(new Ellipse2D.Float(bx - r2, by - r2, r2 * 2, r2 * 2));
        }
        g2.setStroke(new BasicStroke(1f));
    }

    private static Color lerp(Color c0, Color c1, float t, float alpha) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (c0.getRed()   + (c1.getRed()   - c0.getRed())   * t);
        int g = (int) (c0.getGreen() + (c1.getGreen() - c0.getGreen()) * t);
        int bl = (int) (c0.getBlue() + (c1.getBlue()  - c0.getBlue())  * t);
        return new Color(r, g, bl, Math.max(0, Math.min(255, (int) (alpha * 255))));
    }

    /** Cahaya bulat lembut (gradien radial) di koordinat LAYAR. */
    private void glow(Graphics2D g2, float gx, float gy, float r, Color c, float alpha) {
        if (r < 1f || alpha <= 0f) return;
        int al = Math.max(0, Math.min(255, (int) (alpha * 255)));
        g2.setPaint(new RadialGradientPaint(gx, gy, r, new float[] { 0f, 1f },
                new Color[] { new Color(c.getRed(), c.getGreen(), c.getBlue(), al),
                              new Color(c.getRed(), c.getGreen(), c.getBlue(), 0) }));
        g2.fill(new Ellipse2D.Float(gx - r, gy - r, r * 2, r * 2));
    }
}
