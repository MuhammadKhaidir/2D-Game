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
import Object.breakable;

/**
 * Juggernaut BAIK penjaga Istana Kerajaan: berjaga di alun-alun dekat air mancur, dan bisa dipanggil player (tombol J)
 * kalau ada keributan / kastil diserang. Tekan J lagi = dia pulang ke pos. Waktu pertama kali melihat musuh dia
 * melompat ke arahnya, dan hantaman waktu mendarat melukai semua musuh di sekitarnya (JUMP_DAMAGE). Pukulan biasa
 * juga memberi damage kecil pada setiap hantaman. Juggernaut memiliki 5.000 HP dan menerima 30% lebih sedikit damage.
 * Kapaknya bisa dilempar (lihat JuggernautAxe): berputar, menyapu musuh dengan damage area + knockback (kecuali boss), lalu
 * balik ke tangannya. Dilempar kalau musuh di luar jangkauan pukul, atau kalau lagi dikepung lebih dari SURROUND_COUNT musuh.
 * Badannya padat (lihat Collision.blockedByJuggernaut).
 *
 * Bukan bagian monsters[] / npc[], dan tidak disimpan di save: selalu dibuat ulang lewat gp.setupGame().
 */
public class Juggernaut extends Entity {

    // ---- angka gampang diubah di sini
    private static final int HOME_COL = 693, HOME_ROW = 157; // alun-alun istana, sebelah barat jalan utama
    private static final int ROAM_TILES = 2;                 // radius mondar-mandir di pos
    private static final double WALK_SPEED = 0.5;            // px per tick
    private static final double RUSH_SPEED = 1.5;            // waktu dipanggil (minimal; ikut naik kalau player lebih cepat)
    private static final int FAR_TILES = 14;                 // lebih jauh dari ini = muncul di dekat player / langsung di pos
    private static final int STOP_TILES = 2;                 // berhenti sedekat ini dari player
    private static final int STUCK_TICKS = 100;              // segini tick nggak makin dekat = pindah langsung
    private static final int SIGHT_TILES = 7;                // jarak pandang ke musuh
    private static final int HOLD_TILES = 8;                 // lagi ikut: tetap hadapi musuh selama player sedekat ini
    private static final int CALM_TICKS = 120;               // 3 detik tanpa musuh = siaga lagi (boleh lompat lagi)
    private static final int CROUCH_TICKS = 20;               // ancang-ancang sebelum lompat
    private static final double JUMP_HEIGHT = 2.0;           // tinggi lompatan (tile)
    private static final int MAX_LIFE = 5000;
    private static final double DAMAGE_TAKEN_MULTIPLIER = 0.70; // reduksi damage masuk 30%
    private static final double DAMAGE_TAKEN_LOW_HP_MULTIPLIER = 0.50; // HP di bawah 50%: damage masuk -50%
    private static final double DAMAGE_TAKEN_CRITICAL_HP_MULTIPLIER = 0.30; // HP di bawah 20%: damage masuk -70%
    private static final int JUMP_DAMAGE = 350;              // damage hantaman waktu mendarat
    private static final double SLAM_TILES = 2.5;            // radius hantaman (tile)
    private static final int PUNCH_DAMAGE = 70;              // damage setiap pukulan biasa
    private static final double PUNCH_TILES = 0.85;          // jangkauan pukul pendek, diukur ke tepi badan musuh
    /** Lama tampil tiap frame tebasan (tick): tarik 0-1, ancang-ancang 2-3, nyabet 4, kena 5, tertahan 6, bangkit 7. */
    private static final int[] PUNCH_HOLD = { 3, 3, 8, 4, 2, 9, 4, 4 };
    private static final int PUNCH_HIT_TICK = 3 + 3 + 8 + 4 + 2 + 1;   // tick pertama frame 5 muncul
    private static final int PUNCH_TOTAL = PUNCH_HIT_TICK - 1 + 9 + 4 + 4;
    private static final int PUNCH_COOLDOWN = 14;            // jeda antar tebasan
    private static final int COMMAND_SLAM_COOLDOWN = 8 * 40;    // skill manual Hantaman Tanah
    private static final int RECOVER_TICKS = 26;             // bertahan di pose mendarat sebelum lanjut
    private static final float SHAKE_LAND = 13f;             // kekuatan getaran layar waktu mendarat (px)

    // ---- Hantaman Bumi (skill 3): kapak diayun satu tangan sampai menancap di tanah
    private static final int SMASH_DAMAGE = 600;             // semua musuh dalam radius
    private static final double SMASH_TILES = 3.5;           // radius dari titik kapak menghantam (tile)
    private static final int SMASH_COOLDOWN = 12 * 40;       // 12 detik
    private static final double SMASH_AI_TILES = 1.8;        // dipakai sendiri kalau musuh sedekat ini (ke tepi badan)
    private static final float SHAKE_SMASH = 22f;            // getaran layar (px)
    private static final int SMASH_SHAKE_TICKS = 30;
    private static final int[] SMASH_FRAME_TICKS = { 6, 6, 16, 4, 4, 8, 18, 10 };   // frame 2 = ancang-ancang ditahan
    private static final int SMASH_HIT_TICK = 6 + 6 + 16 + 4 + 4 + 1;               // tick pertama frame 5 (kapak kena tanah)
    private static final int SMASH_SWING_TICK = 6 + 6 + 16 + 1;                     // mulai mengayun
    // posisi mata kapak di tanah relatif titik kaki, per arah (depan, belakang, kiri, kanan), dalam piksel sprite
    private static final int[][] SMASH_POINT = { { -39, 14 }, { 39, -14 }, { -55, -10 }, { 55, 10 } };
    private static final Rectangle SIGHT_BOX = new Rectangle(-4, -4, 8, 8);
    private static final int DEATH_SHOW_TICKS = 4 * 40;      // lama badan yang roboh masih kelihatan
    private static final int ACTIVE_TILES = 30;              // lebih jauh dari player = diam saja

    // ---- Teriakan Tantangan (skill 4): monster di sekitarnya dipaksa mengincar Juggernaut
    private static final int TAUNT_TICKS = 80;               // lama teriakan (40 tick = 1 detik)
    private static final int TAUNT_SHOUT_AT = 16;            // sebelum ini masih ancang-ancang
    private static final int TAUNT_COOLDOWN = 15 * 40;       // 15 detik
    private static final double TAUNT_TILES = 6.0;           // radius taunt
    private static final int TAUNT_HOLD = 6 * 40;            // monster tetap mengincar dia selama 6 detik

    // ---- kapak lempar (damage, kecepatan, dll ada di JuggernautAxe)
    private static final int AXE_COOLDOWN = 160;             // jeda sejak kapak balik ke tangan sampai boleh lempar lagi (40 tick = 1 detik)
    private static final double AXE_FAR_TILES = 1.5;         // musuh di luar jangkauan pukul DAN lebih jauh dari ini (diukur ke tepi badan) = lempar
    private static final int SURROUND_COUNT = 5;             // dikepung LEBIH dari ini musuh = lempar walau musuhnya dekat
    private static final double SURROUND_TILES = 2.5;        // musuh sedekat ini (ke tepi badan) dihitung mengepung
    private static final double AXE_MIN_TILES = 4.0;         // jarak lempar ke satu musuh: minimal ...
    private static final double AXE_MAX_TILES = 7.5;         // ... maksimal (jarak musuh + 2 tile, biar kapak menembus)
    private static final double AXE_CROWD_TILES = 4.5;       // jarak lempar waktu dikepung
    private static final int THROW_FRAME_TICKS = 3;          // lama tiap frame ayunan lempar
    private static final int THROW_FRAMES = 4;               // pakai frame pukulan ke-3 player (4 frame pertama)
    private static final int THROW_RELEASE_TICK = THROW_FRAME_TICKS * 2 + 1;   // kapak lepas dari tangan di frame ke-3

    // Latihan tanding lawan Nyx (HeroSparring): cuma skill ulti (loncat + lempar kapak), damage dimatikan
    private static final int SPAR_AXE_COOLDOWN = 30;         // jeda lempar kapak waktu latihan (jauh lebih pendek)
    private static final int SPAR_JUMP_COOLDOWN = 90;        // jeda antar loncat waktu latihan
    private static final double SPAR_PUNCH_CHANCE = 0.005;   // peluang per tick mukul biasa kalau lawan di jangkauan (jarang)
    private static final double SPAR_KEEP_TILES = 3.5;       // lawan lebih dekat dari ini = mundur ke tempat berdiri

    private final Random rnd = new Random();
    private final JuggernautImpactFx impact = new JuggernautImpactFx();
    private int recoverTimer = 0;                            // > 0 = masih di pose mendarat
    private int commandSlamCooldown = 0;
    private int smashTick = 0;                               // > 0 = lagi Hantaman Bumi
    private int smashCooldown = 0;
    private int tauntTick = 0;                               // > 0 = lagi teriak
    private int tauntCooldown = 0;
    private int tauntHold = 0;                               // > 0 = monster di taunted[] masih mengincar dia
    private final java.util.Set<Entity> taunted = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private double impactRadius = SLAM_TILES;                // radius gelombang kejut efek terakhir
    private final JuggernautLook look = JuggernautLook.get();
    private final JuggernautAxe axe;
    private int axeCooldown = 0;                             // > 0 = belum boleh lempar lagi (jalan terus kalau kapak sudah di tangan)
    private int throwTick = 0;                               // > 0 = lagi mengayun buat melempar kapak
    private double throwDirX, throwDirY, throwRange;         // arah lempar (vektor satuan) dan jaraknya (px)
    private Entity throwAim;                                 // musuh yang dibidik; null = lempar ke arah kerumunan
    private int crowd = 0;                                   // jumlah musuh yang mengepung (dihitung ulang tiap 8 tick)
    private final List<Entity> enemyBuf = new ArrayList<>();
    private Nyx sparPartner;                                 // != null = lagi latihan tanding lawan Nyx
    private double sparCol, sparRow;                         // tempat berdiri di ring (tile)
    private int sparX, sparY;                                // tempat berdiri di ring (piksel)
    private boolean sparArrived = false, sparSettled = false;
    private boolean sparBusy = false;                        // true = ada musuh asli: lawan dulu, latihan nunggu
    private int sparJumpCooldown = 0;

    private enum State { POST, FOLLOW, RETURN }

    private final RaiderPathing path;
    private State state = State.POST;
    private double bestDist = Double.MAX_VALUE;             // jarak terdekat ke tujuan sejauh ini (deteksi nyangkut)
    private int stuckTicks = 0;
    private int puffTimer = 0;                               // efek muncul / mendarat
    private Entity enemy;                                    // musuh yang sedang dilihat
    private Entity provokedAttacker;                          // monster yang lebih dulu memukul
    private boolean alerted = false;                         // sudah melihat musuh pertama (nggak lompat lagi sampai tenang)
    private int calmTicks = 0;
    private int jumpTick = 0, jumpLength = 1;                // jumpTick > 0 = lagi lompat
    private int fromX, fromY, toX, toY;
    private int punchTick = 0, punchCooldown = 0;            // punchTick > 0 = lagi nebas (sekali)
    private Entity punchTarget;                               // target dikunci sampai seluruh animasi pukulan selesai
    private String message = "";
    private int messageTimer = 0;
    private int homeX, homeY;
    private int targetX, targetY;
    private int waitTimer = 90;
    private int walkTicks = 0;
    private int facing = 0;                                  // 0 bawah, 1 atas, 2 kiri, 3 kanan
    private boolean moving = false;
    private int runHold = 0;                                 // > 0 = pose lari; ditahan sebentar biar nggak kedip di batas jarak berhenti
    private double runPhase = 0;                             // posisi di siklus lari (frame), maju sesuai jarak tempuh
    private int runStride = 1;                               // stride warping: 0 pendek, 1 sedang, 2 panjang
    private static final double[] RUN_PX = { 9.2, 14.1, 16.3 };      // px tempuh per frame (16 * 0.68 * skala langkah * 1.3 biar berat)
    private static final double CATCH_ON = 3.0, CATCH_OFF = 2.3;     // jarak (tile) mulai / selesai lari ngejar player
    private static final double WALK_PX = 9.0;                       // px tempuh per frame jalan waktu ikut player
    private boolean catchingUp = false;
    private double walkDistance = 0;
    private double walkPhase = -1;                                   // < 0 = frame jalan ikut animTick (keliling / pulang)
    private int animTick = 0;

    // ---- keterangan buat halaman PAHLAWAN di backpack
    public static int baseLife() { return MAX_LIFE; }

    public static String passiveInfo() {
        return "Damage taken -" + pct(DAMAGE_TAKEN_MULTIPLIER) + " / -" + pct(DAMAGE_TAKEN_LOW_HP_MULTIPLIER)
                + " (HP<50%) / -" + pct(DAMAGE_TAKEN_CRITICAL_HP_MULTIPLIER) + " (HP<20%)";
    }

    private static String pct(double multiplier) { return Math.round((1 - multiplier) * 100) + "%"; }

    public static HeroSkillInfo[] skillInfos() {
        return new HeroSkillInfo[] {
            new HeroSkillInfo("jugg_pukulan", "Axe Strike",
                    HeroSkillInfo.num(PUNCH_DAMAGE), "1 enemy, close range",
                    HeroSkillInfo.sec(PUNCH_COOLDOWN), "Basic attack, no extra effect."),
            new HeroSkillInfo("jugg_tanah", "Ground Slam",
                    HeroSkillInfo.num(JUMP_DAMAGE), "radius " + HeroSkillInfo.num(SLAM_TILES) + " tiles",
                    HeroSkillInfo.sec(COMMAND_SLAM_COOLDOWN),
                    "Leaps and slams down. Trees it lands on fall. Used automatically when he first sees an enemy."),
            new HeroSkillInfo("jugg_kapak", "Spinning Axe",
                    JuggernautAxe.DAMAGE + " out + " + JuggernautAxe.DAMAGE + " back",
                    "path, max " + HeroSkillInfo.num(AXE_MAX_TILES) + " tiles",
                    HeroSkillInfo.sec(AXE_COOLDOWN) + " (from return)",
                    "Enemies are knocked back, except bosses and Golems."),
            new HeroSkillInfo("jugg_bumi", "Earth Smash",
                    HeroSkillInfo.num(SMASH_DAMAGE), "radius " + HeroSkillInfo.num(SMASH_TILES) + " tiles",
                    HeroSkillInfo.sec(SMASH_COOLDOWN), "The axe sticks into the ground and hits every enemy around it."),
            new HeroSkillInfo("jugg_teriak", "Taunting Roar",
                    "none", "radius " + HeroSkillInfo.num(TAUNT_TILES) + " tiles",
                    HeroSkillInfo.sec(TAUNT_COOLDOWN),
                    "Taunt: nearby monsters are forced to target Juggernaut for " + HeroSkillInfo.sec(TAUNT_HOLD) + ".")
        };
    }

    public Juggernaut(GamePanel gp) {
        super(gp);
        this.name = "Juggernaut";
        this.maxLife = MAX_LIFE;
        this.life = MAX_LIFE;
        this.solidArea = new Rectangle(6, 14, 36, 34);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
        this.path = new RaiderPathing(gp, this);
        this.axe = new JuggernautAxe(gp);
    }

    /** Semua sumber serangan biasa melewati pengurangan damage yang sama. */
    @Override
    public void takeDamage(int dmg, player attacker) {
        if (isDead || dmg <= 0) return;
        double multiplier = DAMAGE_TAKEN_MULTIPLIER;
        if (life * 2 < maxLife) multiplier = DAMAGE_TAKEN_LOW_HP_MULTIPLIER;
        if (life * 5 < maxLife) multiplier = DAMAGE_TAKEN_CRITICAL_HP_MULTIPLIER;
        int reducedDamage = Math.max(1, (int) Math.round(dmg * multiplier));
        reducedDamage = gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).reduce(reducedDamage);
        if (reducedDamage <= 0) return;
        super.takeDamage(reducedDamage, attacker);
    }

    @Override
    public void takeDamageFromGuardian(int dmg, Guardian attacker) {
        takeDamage(dmg, (player) null);
    }

    /** Dipakai oleh monster yang menyerang lewat MinionTargeting. */
    public void takeDamageFromMonster(int dmg, Entity attacker) {
        if (attacker != null && RoyalWizard.isLive(attacker)) {
            enemy = attacker;
            provokedAttacker = attacker;
            calmTicks = 0;
        }
        takeDamage(dmg, (player) null);
    }

    public boolean isAlive() {
        return !isDead && life > 0;
    }
    public boolean isFollowing() { return isAlive() && state == State.FOLLOW; }

    @Override
    public void onDeath() {
        respawnTimer = 0;
        sparPartner = null;
        enemy = null;
        provokedAttacker = null;
        moving = false;
        jumpTick = 0;
        smashTick = 0;
        tauntTick = 0;
        tauntHold = 0;
        taunted.clear();
        punchTick = 0;
        punchTarget = null;
        throwTick = 0;
        axe.cancel();
    }

    @Override
    public void respawn() {
        super.respawn();
        x = homeX;
        y = homeY;
        collisionOn = false;
        respawnTimer = 0;
        state = State.POST;
        enemy = null;
        provokedAttacker = null;
        alerted = false;
        calmTicks = 0;
        jumpTick = 0;
        punchTick = 0;
        punchTarget = null;
        punchCooldown = 0;
        throwTick = 0;
        axeCooldown = 0;
        commandSlamCooldown = 0;
        smashTick = 0;
        smashCooldown = 0;
        tauntTick = 0;
        tauntCooldown = 0;
        tauntHold = 0;
        taunted.clear();
        crowd = 0;
        axe.cancel();
        moving = false;
        bestDist = Double.MAX_VALUE;
        stuckTicks = 0;
        targetX = x;
        targetY = y;
        waitTimer = 90;
    }

    /** Cari petak kosong terdekat dari (HOME_COL, HOME_ROW). Cara pakai: gp.juggernaut = Juggernaut.spawn(gp). */
    public static Juggernaut spawn(GamePanel gp) {
        Juggernaut j = new Juggernaut(gp);
        int ts = gp.tileSize;
        j.x = HOME_COL * ts;
        j.y = HOME_ROW * ts;
        search:
        for (int r = 0; r <= 10; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    int px = (HOME_COL + dx) * ts, py = (HOME_ROW + dy) * ts;
                    if (!gp.colision.isBlockedByWorld(j.solidArea, px, py)) {
                        j.x = px;
                        j.y = py;
                        break search;
                    }
                }
            }
        }
        j.homeX = j.targetX = j.x;
        j.homeY = j.targetY = j.y;
        return j;
    }

    /** Panggil dia, atau suruh pulang kalau lagi ikut. Maksimal dua hero mengikuti player. */
    public void toggleCall() {
        if (!gp.inOutsideWorld()) return;
        if (state != State.FOLLOW && gp.heroRoster.calledCount() >= Main.HeroRoster.MAX_CALLED_HEROES) {
            say("At most 2 heroes can follow you.");
            return;
        }
        bestDist = Double.MAX_VALUE;
        stuckTicks = 0;
        walkTicks = 0;
        if (state == State.FOLLOW) {
            state = State.RETURN;
            say(sparPartner != null ? "Juggernaut goes back to training." : "Juggernaut returns to his post.");
        } else {
            state = State.FOLLOW;
            if (distToPlayer() > FAR_TILES * gp.tileSize) warpNearPlayer();
            say("Juggernaut is coming!");
        }
    }

    /**
     * Player pindah ke rumah / domain / balik ke luar (HeroEscort): kalau lagi ikut, Juggernaut langsung muncul di (nx, ny)
     * dekat player. Serangan / lompatan / kapak yang lagi jalan dibatalkan.
     */
    public void escortArrive(int nx, int ny) {
        x = nx;
        y = ny;
        enemy = null;
        provokedAttacker = null;
        alerted = false;
        calmTicks = 0;
        jumpTick = 0;
        recoverTimer = 0;
        smashTick = 0;
        tauntTick = 0;
        tauntHold = 0;
        taunted.clear();
        punchTick = 0;
        punchTarget = null;
        throwTick = 0;
        axe.cancel();
        moving = false;
        bestDist = Double.MAX_VALUE;
        stuckTicks = 0;
        puffTimer = 24;
    }

    /**
     * Gugur waktu ikut player di dunia dalam (domain / rumah) lalu player pindah tempat (HeroEscort): badannya dikirim
     * pulang ke pos dunia luar dan bangkit di sana. Badan yang roboh disembunyikan, supaya nggak nongol di koordinat
     * dunia lama; timer bangkit tetap jalan.
     */
    public void escortLeaveDead() {
        x = homeX;
        y = homeY;
        respawnTimer = Math.max(respawnTimer, Math.min(RESPAWN_TIME - 1, DEATH_SHOW_TICKS));
    }

    private void say(String text) {
        message = text;
        messageTimer = 100;
    }

    private double distToPlayer() { return Math.hypot(gp.player.x - x, gp.player.y - y); }

    private final HeroRegen regen = new HeroRegen();

    public void update() {
        updateHero();
        gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).update(this, isAlive(), facing, "Juggernaut", isFollowing());
    }

    private void updateHero() {
        if (isDead) {
            if (++respawnTimer >= RESPAWN_TIME) respawn();
            return;
        }
        regen.update(this);                            // HP pulih pelan kalau lagi tenang
        int ts = gp.tileSize;
        if (messageTimer > 0) messageTimer--;
        if (puffTimer > 0) puffTimer--;
        impact.tick();
        if (runHold > 0) runHold--;
        if (punchCooldown > 0) punchCooldown--;
        if (commandSlamCooldown > 0) commandSlamCooldown--;
        if (smashCooldown > 0) smashCooldown--;
        if (tauntCooldown > 0) tauntCooldown--;
        if (tauntHold > 0 && --tauntHold == 0) taunted.clear();
        if (axeCooldown > 0 && !axe.isActive()) axeCooldown--;     // cooldown baru jalan setelah kapaknya balik
        if (axe.update(this)) axeCooldown = sparring() ? SPAR_AXE_COOLDOWN : AXE_COOLDOWN;          // true = kapak baru saja kembali ke tangan
        if (jumpTick > 0) {
            animTick++;
            updateJump();
            return;
        }
        if (recoverTimer > 0) {                  // hero landing: diam sebentar, baru bergerak / mukul lagi
            recoverTimer--;
            animTick++;
            moving = false;
            return;
        }
        if (smashTick > 0) {                     // Hantaman Bumi: diam di tempat sampai selesai
            animTick++;
            moving = false;
            updateSmash();
            return;
        }
        if (tauntTick > 0) {                     // Teriakan Tantangan: berdiri di tempat sampai selesai
            animTick++;
            moving = false;
            if (++tauntTick == TAUNT_SHOUT_AT) shoutImpact();
            if (tauntTick > TAUNT_TICKS) tauntTick = 0;
            return;
        }
        // Begitu ayunan dimulai, selesaikan seluruh animasi dan hit ke target yang dikunci.
        // Gerakan target / perubahan jarak / pergantian state tidak boleh membatalkan pukulan.
        if (punchTick > 0) {
            animTick++;
            moving = false;
            updatePunch();
            return;
        }
        if (sparPartner != null && state == State.FOLLOW) {   // dipanggil player: latihan ditunda (Nyx nunggu di ring)
            sparArrived = false;                             // begitu dipulangkan, jalan langsung ke ring, bukan ke pos dulu
            sparBusy = false;
            bestDist = Double.MAX_VALUE;
            stuckTicks = 0;
        }
        if (sparPartner != null && state != State.FOLLOW) {
            if (state == State.RETURN) state = State.POST;   // dipulangkan di tengah latihan: langsung ke ring, nggak mampir ke pos
            boolean wasBusy = sparBusy;
            if (animTick % 8 == 0) sparBusy = findEnemy() != null;   // musuh asli masuk: lawan dulu, jangan latihan
            if (sparBusy) {
                sparArrived = false;                         // habis musuhnya beres, jalan balik ke ring dulu
                if (!wasBusy) enemy = null;
            } else {
                if (wasBusy) {                               // musuh sudah habis: lanjut latihan (bukan berhenti)
                    enemy = null;
                    alerted = false;
                    calmTicks = 0;
                    bestDist = Double.MAX_VALUE;
                    stuckTicks = 0;
                }
                updateSpar();
                return;
            }
        }
        if (state == State.FOLLOW && gp.player.isDead) state = State.RETURN;
        boolean raidActive = gp.castleNightRaid != null && gp.castleNightRaid.isActive();
        if (state == State.POST && distToPlayer() > ACTIVE_TILES * ts && !raidActive) return;
        animTick++;

        if (throwTick > 0) {                     // lagi mengayun buat melempar kapak: diam di tempat sampai ayunannya selesai
            moving = false;
            updateThrow();
            return;
        }
        if (animTick % 8 == 0) lookForEnemy();
        if (jumpTick > 0) return;
        if (enemy != null && (state == State.POST
                || (state == State.FOLLOW && (distToPlayer() <= HOLD_TILES * ts || provokedAttacker != null))
                || (state == State.RETURN && provokedAttacker != null))) {
            if (!RoyalWizard.isLive(enemy)) {
                enemy = null;
                provokedAttacker = null;
                punchTick = 0;
            } else {
                boolean inReach = inPunchReach(enemy);
                if (gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).unlocked(3) && punchTick == 0 && tauntCooldown == 0 && edgeDistanceTo(enemy) <= TAUNT_TILES * ts) {
                    startTaunt(enemy.x - x, enemy.y - y);    // tank: tantang dulu biar semua mengincar dia
                    return;
                }
                if (gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).unlocked(2) && punchTick == 0 && smashCooldown == 0 && !axe.isActive()
                        && edgeDistanceTo(enemy) <= SMASH_AI_TILES * ts && !UltCutin.has(this)) {
                    ultimate(enemy.x - x, enemy.y - y);
                    if (smashTick > 0) return;               // belum giliran (hero lain lagi ulti): lanjut mukul dulu
                }
                if (punchTick == 0 && tryStartThrow(inReach)) return;   // musuh di luar jangkauan / lagi dikepung: lempar kapak
                if (!inReach) {
                    // Jangan berhenti di radius pukul yang lama: dekati musuh dulu, baru ayunkan kapak.
                    punchTick = 0;
                    moving = walk(enemy.x - x, enemy.y - y, RUSH_SPEED);
                } else {
                    moving = false;
                    bestDist = Double.MAX_VALUE;
                    stuckTicks = 0;
                    if (punchTick == 0) face(enemy.x - x, enemy.y - y);
                    updatePunch();
                }
            }
            return;
        }
        if (punchTick > 0 && state == State.POST) {  // musuh keburu hilang / mati: selesaikan pukulannya dulu
            moving = false;
            updatePunch();
            return;
        }
        punchTick = 0;                               // harus jalan (ikut player / pulang): pukulan dibatalkan
        if (sparPartner != null && state != State.FOLLOW) { moving = false; return; }   // latihan ditunda gara-gara musuh asli, musuhnya baru hilang: diam dulu, jangan keliling pos, sebentar lagi balik ke ring

        if (state == State.FOLLOW) updateFollow();
        else if (state == State.RETURN) updateReturn();
        else updatePost();
    }

    // =====================================================================  latihan tanding (HeroSparring)

    /** Hidup dan nggak lagi ikut player (di pos atau lagi dipulangkan) = boleh diajak latihan. */
    boolean sparOk() { return isAlive() && state != State.FOLLOW; }

    /** Lagi latihan beneran (bukan lagi ngelawan musuh asli / dipanggil player): damage antar hero dimatikan. */
    private boolean sparring() { return sparPartner != null && !sparBusy && state != State.FOLLOW; }

    /** Sudah berdiri di posisi di ring dan siap tanding (dipanggil player = nggak siap, lawannya nunggu). */
    boolean sparIsReady() { return sparPartner != null && sparArrived && state != State.FOLLOW; }

    void beginSpar(Nyx partner, double col, double row) {
        if (state == State.RETURN) state = State.POST;       // lagi pulang ke pos: langsung ke ring saja
        sparPartner = partner;
        sparCol = col;
        sparRow = row;
        int[] s = HeroSparring.freeSpot(gp, this, col, row);
        sparX = s[0];
        sparY = s[1];
        sparArrived = false;
        sparSettled = false;
        sparBusy = false;
        sparJumpCooldown = 0;
        smashTick = 0;
        tauntTick = 0;
        alerted = false;
        calmTicks = 0;
        enemy = null;
        punchTick = 0;
        punchTarget = null;
        throwTick = 0;
        bestDist = Double.MAX_VALUE;
        stuckTicks = 0;
    }

    /** Latihan selesai / batal: kalau masih di pos, pulang jalan kaki. */
    void endSpar() {
        if (sparPartner == null) return;
        sparPartner = null;
        sparBusy = false;
        enemy = null;
        punchTick = 0;
        punchTarget = null;
        throwTick = 0;
        moving = false;
        if (state == State.POST) {
            state = State.RETURN;
            bestDist = Double.MAX_VALUE;
            stuckTicks = 0;
        }
    }

    /** Begitu player cukup dekat, collision ring sudah dimuat: cari ulang tempat berdiri yang benar-benar kosong. */
    private void sparSettle() {
        if (sparSettled) return;
        sparSettled = true;
        int[] s = HeroSparring.freeSpot(gp, this, sparCol, sparRow);
        sparX = s[0];
        sparY = s[1];
        if (sparArrived && gp.colision.isBlockedByWorld(solidArea, x, y)) { x = sparX; y = sparY; }
    }

    private void updateSpar() {
        int ts = gp.tileSize;
        animTick++;
        if (sparJumpCooldown > 0) sparJumpCooldown--;
        if (distToPlayer() > ACTIVE_TILES * ts) {            // player jauh: langsung berdiri di ring, simulasi diam
            if (!sparArrived) { x = sparX; y = sparY; sparArrived = true; }
            moving = false;
            return;
        }
        sparSettle();
        if (throwTick > 0) { moving = false; updateThrow(); return; }
        if (!sparArrived) {                                  // jalan ke ring
            double d = Math.hypot(sparX - x, sparY - y);
            if (d <= ts / 2.0 || stuck(d)) {
                if (d > ts / 2.0) { x = sparX; y = sparY; puffTimer = 24; }
                sparArrived = true;
                moving = false;
                return;
            }
            walk(sparX - x, sparY - y, RUSH_SPEED);
            return;
        }
        Nyx p = sparPartner;
        if (!p.isAlive()) { moving = false; return; }
        if (!p.sparIsReady()) {                              // tunggu Nyx sampai di posisi / selesai dipanggil player
            moving = false;
            if (!p.isFollowing()) face(p.x - x, p.y - y);    // dia lagi pergi ikut player: jangan ikut menoleh ke mana dia jalan
            return;
        }
        enemy = p;
        crowd = 0;
        if (tryStartThrow(false)) return;                    // ulti 1: lempar kapak
        if (sparJumpCooldown == 0) {                         // ulti 2: loncat + hantam
            startJump(p);
            if (jumpTick > 0) { sparJumpCooldown = SPAR_JUMP_COOLDOWN; return; }
        }
        if (inPunchReach(p) && rnd.nextDouble() < SPAR_PUNCH_CHANCE) {   // serangan biasa: jarang sekali
            updatePunch();
            if (punchTick > 0) return;
        }
        if (Math.hypot(p.x - x, p.y - y) < SPAR_KEEP_TILES * ts) walk(sparX - x, sparY - y, RUSH_SPEED);   // kedekatan: mundur
        else moving = false;
        if (!moving) face(p.x - x, p.y - y);
    }

    // =====================================================================  lihat musuh + lompat

    private void lookForEnemy() {
        crowd = countCrowd();
        if (provokedAttacker != null && !RoyalWizard.isLive(provokedAttacker)) provokedAttacker = null;
        Entity seen = provokedAttacker != null && canSee(provokedAttacker)
                ? provokedAttacker : findEnemy();  // penyerang diprioritaskan sampai situasi tenang
        if (seen != null) {
            enemy = seen;
            calmTicks = 0;
            if (!alerted) {                                  // musuh pertama: lompat ke sana
                alerted = true;
                startJump(seen);
            }
            return;
        }
        enemy = null;
        if (alerted && (calmTicks += 8) >= CALM_TICKS) {
            provokedAttacker = null;
            alerted = false;
            if (state == State.POST && Math.hypot(homeX - x, homeY - y) > ROAM_TILES * gp.tileSize) {
                state = State.RETURN;
                bestDist = Double.MAX_VALUE;
                stuckTicks = 0;
            }
        }
    }

    /** Monster hidup atau tentara musuh terdekat yang kelihatan. */
    private Entity findEnemy() {
        Entity best = null;
        double bestD = Double.MAX_VALUE;
        if (!gp.inOutsideWorld()) {                // di dalam domain: cuma monster domain yang agresif (nyerang duluan)
            for (Entity m : gp.heroEscort.domainEnemies()) {
                double d = Math.hypot(m.x - x, m.y - y);
                if (d < bestD && canSee(m)) { best = m; bestD = d; }
            }
            return best;
        }
        if (gp.monsters != null)
            for (Entity m : gp.monsters) {
                if (m == null) continue;
                double d = Math.hypot(m.x - x, m.y - y);
                if (d < bestD && canSee(m)) { best = m; bestD = d; }
            }
        if (gp.guardians != null)
            for (Guardian g : gp.guardians) {
                if (g == null || !g.isHostile()) continue;
                double d = Math.hypot(g.x - x, g.y - y);
                if (d < bestD && canSee(g)) { best = g; bestD = d; }
            }
        return best;
    }

    /** Masih hidup, dalam jarak pandang, dan nggak terhalang tembok. */
    private boolean canSee(Entity e) {
        if (!RoyalWizard.isLive(e)) return false;
        double d = Math.hypot(e.x - x, e.y - y);
        if (d > SIGHT_TILES * gp.tileSize) return false;
        int x0 = x + solidArea.x + solidArea.width / 2, y0 = y + solidArea.y + solidArea.height / 2;
        int x1 = e.x + e.solidArea.x + e.solidArea.width / 2, y1 = e.y + e.solidArea.y + e.solidArea.height / 2;
        int steps = Math.max(1, (int) (d / 12));
        for (int i = 1; i < steps; i++)
            if (gp.colision.isBlockedByWorld(SIGHT_BOX, x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps)) return false;
        return true;
    }

    /** Cari petak mendarat di samping musuh (sisi terdekat dulu), lalu lompat. */
    private void startJump(Entity e) {
        int ts = gp.tileSize;
        if (state == State.RETURN) state = State.POST;
        if (Math.hypot(e.x - x, e.y - y) < 2 * ts) return;      // sudah di depan hidung
        double base = Math.atan2(y - e.y, x - e.x);
        for (int k = 0; k < 8; k++) {
            double a = base + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 4;
            int nx = e.x + (int) (Math.cos(a) * ts * 1.3), ny = e.y + (int) (Math.sin(a) * ts * 1.3);
            Rectangle box = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
            if (gp.colision.isBlockedByWorld(solidArea, nx, ny) || bodyAt(nx, ny) || overlaps(box, gp.player)) continue;
            fromX = x;
            fromY = y;
            toX = nx;
            toY = ny;
            jumpLength = 20 + (int) (Math.hypot(nx - x, ny - y) / ts * 2);
            jumpTick = 1;
            punchTick = 0;
            throwTick = 0;
            moving = false;
            face(e.x - x, e.y - y);
            return;
        }
    }

    private void updateJump() {
        int air = ++jumpTick - CROUCH_TICKS;
        if (air <= 0) return;
        double t = Math.min(1.0, air / (double) jumpLength);
        x = (int) Math.round(fromX + (toX - fromX) * t);
        y = (int) Math.round(fromY + (toY - fromY) * t);
        if (t >= 1) {
            jumpTick = 0;
            recoverTimer = RECOVER_TICKS;
            crushTreesAtLanding();
            impactRadius = SLAM_TILES;
            impact.start(x + gp.tileSize / 2, footY());
            gp.playSEAt(this, "GolemSmash.wav");
            slam();
        }
    }

    /** Hantaman mendarat: semua monster & tentara musuh di sekitar kaki Juggernaut kena JUMP_DAMAGE. */
    private void slam() {
        if (!gp.inOutsideWorld()) {
            for (Entity m : gp.heroEscort.domainEnemies()) if (inSlam(m)) hurt(m);
            return;
        }
        if (gp.monsters != null)
            for (Entity m : gp.monsters) if (inSlam(m)) hurt(m);
        if (gp.guardians != null)
            for (Guardian g : gp.guardians) if (g != null && g.isHostile() && inSlam(g)) hurt(g);
    }

    /** Diukur ke tepi badan musuh (bukan titik tengahnya), jadi boss yang badannya besar tetap kena. */
    private boolean inSlam(Entity e) {
        return inRadius(e, x + solidArea.x + solidArea.width / 2, y + solidArea.y + solidArea.height / 2, SLAM_TILES);
    }

    private boolean inRadius(Entity e, int cx, int cy, double tiles) {
        if (e == null || !RoyalWizard.isLive(e)) return false;
        int left = e.x + e.solidArea.x, top = e.y + e.solidArea.y;
        int nx = Math.max(left, Math.min(cx, left + e.solidArea.width));
        int ny = Math.max(top, Math.min(cy, top + e.solidArea.height));
        return Math.hypot(nx - cx, ny - cy) <= tiles * gp.tileSize;
    }

    /** Garis kaki sprite di dunia (sama dengan yang dipakai draw). */
    private int footY() { return y - gp.tileSize / 3 + 45 * (gp.tileSize * 2) / 64; }

    // =====================================================================  Hantaman Bumi

    /** Hadap ke arah sumbu yang paling dominan, lalu mulai ayunan. */
    /** Skill 3 (Earth Smash) = ultimate: lewat antrean cut-in, smash-nya keluar bareng panjinya. */
    private void ultimate(int dx, int dy) {
        JuggernautLook look = JuggernautLook.get();
        UltCutin.request(this, "JUGGERNAUT", "EARTH SMASH", look.smash[0][2],
                look.idleAnim[0][0].getSubimage(76, 74, 40, 40), new java.awt.Color(122, 28, 30), () -> {
            if (!isAlive() || jumpTick > 0 || recoverTimer > 0 || throwTick > 0 || tauntTick > 0 || smashTick > 0
                    || axe.isActive()) return false;
            startSmash(dx, dy);
            return true;
        });
    }

    private void startSmash(int dx, int dy) {
        if (Math.abs(dy) > Math.abs(dx)) facing = dy < 0 ? 1 : 0;
        else facing = dx < 0 ? 2 : 3;
        smashTick = 1;
        smashCooldown = SMASH_COOLDOWN;
        punchTick = 0;
        punchTarget = null;
        throwTick = 0;
        runHold = 0;
        moving = false;
        bestDist = Double.MAX_VALUE;
        stuckTicks = 0;
    }

    private void startTaunt(int dx, int dy) {
        if (Math.abs(dy) > Math.abs(dx)) facing = dy < 0 ? 1 : 0;
        else facing = dx < 0 ? 2 : 3;
        tauntTick = 1;
        tauntCooldown = TAUNT_COOLDOWN;
        punchTick = 0;
        punchTarget = null;
        throwTick = 0;
        runHold = 0;
        moving = false;
        bestDist = Double.MAX_VALUE;
        stuckTicks = 0;
    }

    /** Teriakan lepas: catat semua monster dalam radius. Mereka mengincar dia (lihat MinionTargeting). */
    private void shoutImpact() {
        taunted.clear();
        tauntHold = TAUNT_HOLD;
        List<Entity> near = new ArrayList<>();
        if (!gp.inOutsideWorld()) near.addAll(gp.heroEscort.domainEnemies());
        else if (gp.monsters != null)
            for (Entity m : gp.monsters) if (m != null) near.add(m);
        for (Entity m : near)
            if (RoyalWizard.isLive(m) && inRadius(m, bodyCenterX(), bodyCenterY(), TAUNT_TILES)) taunted.add(m);
        gp.playSEAt(this, "comehere.wav");
    }

    /** Monster ini lagi terpancing teriakan dan Juggernaut masih bisa diserang. */
    public boolean isTaunting(Entity hunter) {
        return tauntHold > 0 && isAlive() && taunted.contains(hunter);
    }

    private void updateSmash() {
        smashTick++;
        if (smashTick == SMASH_SWING_TICK) gp.playSEAt(this, "AxeSlash.wav");
        if (smashTick == SMASH_HIT_TICK) smashImpact();
        int total = 0;
        for (int t : SMASH_FRAME_TICKS) total += t;
        if (smashTick > total) {
            smashTick = 0;
            punchCooldown = PUNCH_COOLDOWN;
        }
    }

    /** Kapak menancap: retakan besar di ujung kapak, semua musuh dalam SMASH_TILES kena SMASH_DAMAGE. */
    private void smashImpact() {
        int cx = x + gp.tileSize / 2 + SMASH_POINT[facing][0], cy = footY() + SMASH_POINT[facing][1];
        impactRadius = SMASH_TILES;
        impact.start(cx, cy, 1.5);
        gp.playSEAt(this, "GolemSmash.wav");
        if (!gp.inOutsideWorld()) {
            for (Entity m : gp.heroEscort.domainEnemies()) if (inRadius(m, cx, cy, SMASH_TILES)) hurt(m, SMASH_DAMAGE);
            return;
        }
        if (gp.monsters != null)
            for (Entity m : gp.monsters) if (inRadius(m, cx, cy, SMASH_TILES)) hurt(m, SMASH_DAMAGE);
        if (gp.guardians != null)
            for (Guardian g : gp.guardians)
                if (g != null && g.isHostile() && inRadius(g, cx, cy, SMASH_TILES)) hurt(g, SMASH_DAMAGE);
    }

    private int smashFrame() {
        int t = smashTick - 1;
        for (int i = 0; i < SMASH_FRAME_TICKS.length; i++) {
            if (t < SMASH_FRAME_TICKS[i]) return i;
            t -= SMASH_FRAME_TICKS[i];
        }
        return SMASH_FRAME_TICKS.length - 1;
    }

    /** Frame basic attack yang ditampilkan di tick sekarang (cuma tampilan, waktu damage diatur updatePunch). */
    private int punchFrame() {
        int i = 0, t = punchTick - 1;
        while (i < PUNCH_HOLD.length - 1 && t >= PUNCH_HOLD[i]) t -= PUNCH_HOLD[i++];
        return i;
    }

    /** Kill dari Juggernaut tidak memberikan reward kepada player. */
    private void hurt(Entity e) {
        hurt(e, JUMP_DAMAGE);
    }

    private void hurt(Entity e, int damage) {
        damage = gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).scaleDamage(damage);
        if (e == sparPartner && e != null) return;           // latihan: nggak ada damage
        e.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.JUGGERNAUT);
        e.takeDamageFromGuardian(damage, null);
        gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).struck = e;
        if (e.life > 0 && !e.isDead) e.noRewardKill = false;
    }

    /**
     * Mukul kalau musuh dalam jangkauan: sekali tebas, habis itu jeda, baru tebas lagi.
     * PUNCH_DAMAGE diberikan saat frame benturan muncul.
     */
    private void updatePunch() {
        if (punchTick == 0) {
            if (punchCooldown == 0 && inPunchReach(enemy)) {
                punchTarget = enemy;
                punchTick = 1;
            }
            return;
        }
        punchTick++;
        // Hit memakai target saat ayunan dimulai, bukan posisi/jarak target sekarang.
        if (punchTick == PUNCH_HIT_TICK
                && punchTarget != null && RoyalWizard.isLive(punchTarget)) {
            Entity hit = punchTarget;
            gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).grave().strike(hit, PUNCH_DAMAGE, true, d -> hurt(hit, d));
            gp.playSEAt(this, "AxeSlash.wav");
        }
        if (punchTick > PUNCH_TOTAL) {
            punchTick = 0;
            punchCooldown = PUNCH_COOLDOWN;
            punchTarget = null;
        }
    }

    /** Musuh masih hidup dan tepi badannya dalam PUNCH_TILES dari tengah badan Juggernaut. */
    private boolean inPunchReach(Entity e) {
        if (e == null || !RoyalWizard.isLive(e)) return false;
        int cx = x + solidArea.x + solidArea.width / 2, cy = y + solidArea.y + solidArea.height / 2;
        int left = e.x + e.solidArea.x, top = e.y + e.solidArea.y;
        int nx = Math.max(left, Math.min(cx, left + e.solidArea.width));
        int ny = Math.max(top, Math.min(cy, top + e.solidArea.height));
        return Math.hypot(nx - cx, ny - cy) <= PUNCH_TILES * gp.tileSize;
    }

    // =====================================================================  kapak lempar

    /** Titik tengah badan di tanah: tempat kapak dilepas dan tujuan kapak waktu balik ke tangan. */
    int bodyCenterX() { return x + solidArea.x + solidArea.width / 2; }

    int bodyCenterY() { return y + solidArea.y + solidArea.height / 2; }

    /** Dua skill yang bisa diarahkan manual dari menu perintah pahlawan. */
    public int commandSkillCount() { return 4; }

    public String commandSkillName(int index) {
        String name = rawSkillName(index);
        return gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).unlocked(index) ? name : name + " (Lv " + Item.HeroGear.skillLevel(index) + ")";
    }

    private String rawSkillName(int index) {
        if (index == 0) return "Ground Slam";
        if (index == 1) return "Spinning Axe";
        if (index == 2) return "Earth Smash";
        if (index == 3) return "Taunting Roar";
        return "Skill";
    }

    public double commandSkillRangeTiles(int index) {
        if (index == 0) return 8.0;
        if (index == 1) return AXE_MAX_TILES;
        if (index == 2) return SMASH_TILES;              // cuma buat milih arah
        if (index == 3) return TAUNT_TILES;
        return 0.0;
    }

    public boolean canCommandSkill(int index) {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).unlocked(index)) return false;
        if (!isAlive() || jumpTick > 0 || recoverTimer > 0 || throwTick > 0 || punchTick > 0 || smashTick > 0 || tauntTick > 0) return false;
        if (index == 3) return tauntCooldown <= 0;         // boleh teriak walau kapaknya lagi terbang
        if (axe.isActive()) return false;
        if (index == 0) return commandSlamCooldown <= 0;
        if (index == 1) return axeCooldown <= 0;
        if (index == 2) return smashCooldown <= 0 && !UltCutin.has(this);
        return false;
    }

    /** Skill 1 melompat ke titik tujuan lalu menghantam; skill 2 melempar kapak tepat ke arah titik itu. */
    public boolean castCommandSkill(int index, int worldX, int worldY) {
        if (!canCommandSkill(index)) return false;
        if (index == 0) {
            if (!startCommandJump(worldX, worldY)) return false;
            commandSlamCooldown = COMMAND_SLAM_COOLDOWN;
            return true;
        }
        if (index == 1) {
            double dx = worldX - bodyCenterX();
            double dy = worldY - bodyCenterY();
            double len = Math.hypot(dx, dy);
            if (len < 1.0) return false;
            throwDirX = dx / len;
            throwDirY = dy / len;
            throwRange = Math.max(1.0, Math.min(AXE_MAX_TILES * gp.tileSize, len - gp.tileSize * 0.4));
            throwAim = null;                 // arah manual tidak boleh diubah AI saat animasi lempar
            throwTick = 1;
            punchTick = 0;
            moving = false;
            bestDist = Double.MAX_VALUE;
            stuckTicks = 0;
            faceThrow();
            return true;
        }
        if (index == 3) {
            startTaunt(worldX - bodyCenterX(), worldY - bodyCenterY());
            return true;
        }
        if (index == 2) {
            ultimate(worldX - bodyCenterX(), worldY - bodyCenterY());
            return true;
        }
        return false;
    }

    /** Cari petak pendaratan paling dekat dengan titik bidik; jangan mendarat di tembok, badan, atau player. */
    private boolean startCommandJump(int targetX, int targetY) {
        int ts = gp.tileSize;
        int baseX = targetX - solidArea.x - solidArea.width / 2;
        int baseY = targetY - solidArea.y - solidArea.height / 2;
        for (int ring = 0; ring <= 4; ring++) {
            int samples = ring == 0 ? 1 : 16;
            int radius = ring * ts / 6;
            for (int k = 0; k < samples; k++) {
                double a = k * Math.PI * 2.0 / samples;
                int nx = baseX + (int) Math.round(Math.cos(a) * radius);
                int ny = baseY + (int) Math.round(Math.sin(a) * radius);
                Rectangle box = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
                if (isCommandJumpBlocked(box) || bodyAt(nx, ny) || overlaps(box, gp.player)) continue;

                fromX = x;
                fromY = y;
                toX = nx;
                toY = ny;
                jumpLength = 20 + (int) (Math.hypot(nx - x, ny - y) / ts * 2);
                jumpTick = 1;
                punchTick = 0;
                throwTick = 0;
                moving = false;
                if (state == State.RETURN) state = State.POST;
                enemy = null;
                alerted = true;
                calmTicks = 0;
                face(targetX - x, targetY - y);
                return true;
            }
        }
        return false;
    }

    /** Collision pohon tebang boleh ditembus khusus oleh titik pendaratan skill lompat. */
    private boolean isCommandJumpBlocked(Rectangle landingBox) {
        if (gp.objCol == null || gp.objCol.objects == null) return false;
        for (Rectangle obstacle : gp.objCol.objects.near(landingBox)) {
            if (obstacle == null || !landingBox.intersects(obstacle)) continue;
            if (isBreakableTreeCollision(obstacle)) continue;
            return true;
        }
        return false;
    }

    private boolean isBreakableTreeCollision(Rectangle obstacle) {
        if (gp.tileM == null || gp.tileM.breakables == null || gp.tileM.breakableTile == null) return false;
        breakable[] objects = gp.tileM.breakables;
        int[] types = gp.tileM.breakableTile;
        for (int i = 0; i < objects.length && i < types.length; i++) {
            breakable tree = objects[i];
            if (types[i] == 55 && tree != null && !tree.destroyed && !tree.isFalling
                    && tree.ownsCollision(obstacle)) return true;
        }
        return false;
    }

    /** Pohon yang tepat tertimpa hitbox saat mendarat langsung masuk animasi tumbang dan melepas collision. */
    private void crushTreesAtLanding() {
        if (!gp.inOutsideWorld()) return;       // pohon cuma ada di dunia luar
        if (gp.tileM == null || gp.tileM.breakables == null || gp.tileM.breakableTile == null) return;
        breakable[] objects = gp.tileM.breakables;
        int[] types = gp.tileM.breakableTile;
        Rectangle footprint = getBodyBox();
        for (int i = 0; i < objects.length && i < types.length; i++) {
            breakable tree = objects[i];
            if (types[i] != 55 || tree == null || tree.destroyed || tree.isFalling) continue;
            if (tree.bodyIntersects(footprint)) tree.takeDamage(Math.max(1, tree.hp), gp);
        }
    }

    /** Monster hidup + tentara musuh. Daftarnya dipakai ulang tiap panggilan: jangan disimpan, langsung dipakai. */
    List<Entity> liveEnemies() {
        enemyBuf.clear();
        if (!gp.inOutsideWorld()) {
            enemyBuf.addAll(gp.heroEscort.domainEnemies());
            return enemyBuf;
        }
        if (sparring()) {                                    // latihan: yang dilawan cuma Nyx
            if (sparPartner.isAlive()) enemyBuf.add(sparPartner);
            return enemyBuf;
        }
        if (gp.monsters != null)
            for (Entity m : gp.monsters) if (m != null && RoyalWizard.isLive(m)) enemyBuf.add(m);
        if (gp.guardians != null)
            for (Guardian g : gp.guardians) if (g != null && g.isHostile() && RoyalWizard.isLive(g)) enemyBuf.add(g);
        return enemyBuf;
    }

    /** Kapak mengenai musuh: lewat jalur damage yang sama dengan hantaman lain, jadi kill-nya tanpa reward. */
    void axeHurt(Entity e, int damage) {
        hurt(e, damage);
    }

    /** Jarak dari tengah badan Juggernaut ke tepi badan musuh. */
    private double edgeDistanceTo(Entity e) {
        int cx = bodyCenterX(), cy = bodyCenterY();
        int left = e.x + e.solidArea.x, top = e.y + e.solidArea.y;
        int nx = Math.max(left, Math.min(cx, left + e.solidArea.width));
        int ny = Math.max(top, Math.min(cy, top + e.solidArea.height));
        return Math.hypot(nx - cx, ny - cy);
    }

    /** Jumlah musuh hidup yang tepi badannya dalam SURROUND_TILES dari Juggernaut. */
    private int countCrowd() {
        double reach = SURROUND_TILES * gp.tileSize;
        int n = 0;
        for (Entity e : liveEnemies()) if (edgeDistanceTo(e) <= reach) n++;
        return n;
    }

    /**
     * Lempar kapak kalau (a) musuh terdekat di luar jangkauan pukul (dan nggak mepet banget), atau (b) lagi dikepung
     * lebih dari SURROUND_COUNT musuh. Syaratnya kapak ada di tangan (nggak lagi terbang dan cooldown habis).
     * True = ayunan lempar dimulai; kapaknya lepas dari tangan di THROW_RELEASE_TICK (lihat updateThrow).
     */
    private boolean tryStartThrow(boolean inReach) {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).unlocked(1)) return false;
        if (axeCooldown > 0 || axe.isActive() || !RoyalWizard.isLive(enemy)) return false;
        boolean surrounded = crowd > SURROUND_COUNT;
        boolean tooFar = !inReach && edgeDistanceTo(enemy) >= AXE_FAR_TILES * gp.tileSize;
        if (!surrounded && !tooFar) return false;
        if (surrounded) aimAtCrowd();
        else aimAt(enemy);
        throwAim = surrounded ? null : enemy;
        throwTick = 1;
        punchTick = 0;
        moving = false;
        bestDist = Double.MAX_VALUE;
        stuckTicks = 0;
        faceThrow();
        return true;
    }

    /** Bidik tengah badan musuh. Jaraknya musuh + 2 tile supaya kapak menembus, dibatasi AXE_MIN_TILES..AXE_MAX_TILES. */
    private void aimAt(Entity e) {
        double dx = e.x + e.solidArea.x + e.solidArea.width / 2.0 - bodyCenterX();
        double dy = e.y + e.solidArea.y + e.solidArea.height / 2.0 - bodyCenterY();
        double len = Math.hypot(dx, dy);
        if (len < 1) {                                       // tepat di atas badan: lempar ke arah hadap
            dx = facing == 2 ? -1 : facing == 3 ? 1 : 0;
            dy = facing == 0 ? 1 : facing == 1 ? -1 : 0;
            len = 1;
        }
        int ts = gp.tileSize;
        throwDirX = dx / len;
        throwDirY = dy / len;
        throwRange = Math.max(AXE_MIN_TILES * ts, Math.min(AXE_MAX_TILES * ts, len + 2 * ts));
    }

    /** Waktu dikepung: coba arah ke tiap musuh dekat, pilih koridor kapak yang menyapu musuh terbanyak. */
    private void aimAtCrowd() {
        int ts = gp.tileSize;
        double cx = bodyCenterX(), cy = bodyCenterY();
        double reach = AXE_CROWD_TILES * ts, half = JuggernautAxe.HIT_TILES * ts;
        List<Entity> all = liveEnemies();
        double bestScore = -1, bestX = 0, bestY = 0;
        for (Entity c : all) {
            double dx = c.x + c.solidArea.x + c.solidArea.width / 2.0 - cx;
            double dy = c.y + c.solidArea.y + c.solidArea.height / 2.0 - cy;
            double len = Math.hypot(dx, dy);
            if (len < 1 || len > reach) continue;
            dx /= len;
            dy /= len;
            int hits = 0;
            for (Entity e : all) {
                double ex = e.x + e.solidArea.x + e.solidArea.width / 2.0 - cx;
                double ey = e.y + e.solidArea.y + e.solidArea.height / 2.0 - cy;
                double along = ex * dx + ey * dy, side = Math.abs(ey * dx - ex * dy);
                if (along >= -ts / 2.0 && along <= reach && side <= half) hits++;
            }
            double score = hits - len / (reach * 100);       // sama banyak: pilih yang lebih dekat
            if (score > bestScore) {
                bestScore = score;
                bestX = dx;
                bestY = dy;
            }
        }
        if (bestScore < 0) {                                 // nggak ada yang terjangkau: bidik musuh terdekat saja
            aimAt(enemy);
            return;
        }
        throwDirX = bestX;
        throwDirY = bestY;
        throwRange = reach;
    }

    private void faceThrow() {
        face((int) Math.round(throwDirX * 100), (int) Math.round(throwDirY * 100));
    }

    /** Ayunan lempar (frame pukulan ke-3 player). Kapaknya lepas di THROW_RELEASE_TICK, sisanya ayunan selesai. */
    private void updateThrow() {
        throwTick++;
        if (throwTick == THROW_RELEASE_TICK) {
            if (throwAim != null && RoyalWizard.isLive(throwAim)) {   // bidik ulang: musuhnya sudah bergerak
                aimAt(throwAim);
                faceThrow();
            }
            axe.launch(bodyCenterX() + throwDirX * gp.tileSize * 0.4, bodyCenterY() + throwDirY * gp.tileSize * 0.4,
                    throwDirX, throwDirY, throwRange);
        }
        if (throwTick > THROW_FRAME_TICKS * THROW_FRAMES) throwTick = 0;
    }

    /** Kekuatan getaran layar saat ini: kecil waktu lepas landas, besar waktu mendarat. Makin jauh makin lemah. */
    public float shake() {
        if (isDead || !gp.inOutsideWorld()) return 0;
        float amp = 0;
        int sinceTakeoff = jumpTick - CROUCH_TICKS;
        if (jumpTick > 0 && sinceTakeoff >= 0 && sinceTakeoff < 8) amp = 3.5f * (1 - sinceTakeoff / 8f);
        if (recoverTimer > 0) {
            float left = 1 - (RECOVER_TICKS - recoverTimer) / (float) RECOVER_TICKS;
            amp = SHAKE_LAND * left * left;
        }
        int sincePunch = punchTick - PUNCH_HIT_TICK;                 // tebasan kena: hentakan pendek
        if (sincePunch >= 0 && sincePunch < 8) amp = Math.max(amp, 3f * (1 - sincePunch / 8f));
        int sinceSmash = smashTick - SMASH_HIT_TICK;
        if (smashTick > 0 && sinceSmash >= 0 && sinceSmash < SMASH_SHAKE_TICKS) {
            float left = 1 - sinceSmash / (float) SMASH_SHAKE_TICKS;
            amp = SHAKE_SMASH * left * left;
        }
        double tiles = distToPlayer() / gp.tileSize;
        return amp * (float) Math.max(0, Math.min(1, (13 - tiles) / 8));
    }

    public int shakeX() { return Math.round((float) Math.sin(animTick * 2.9) * shake()); }
    public int shakeY() { return Math.round((float) Math.cos(animTick * 4.3) * shake() * 0.8f); }

    /** Retakan & gelombang kejut di tanah. Dipanggil sebelum karakter digambar. */
    public void drawGroundFx(Graphics2D g2) {
        if (isDead) return;
        impact.drawGround(g2, impact.worldX - gp.player.x + gp.player.screenX,
                impact.worldY - gp.player.y + gp.player.screenY, gp.tileSize, impactRadius);
    }

    public boolean isAirborne() { return jumpTick > CROUCH_TICKS; }

    private double jumpProgress() { return Math.max(0, jumpTick - CROUCH_TICKS) / (double) jumpLength; }

    private void updateFollow() {
        int ts = gp.tileSize;
        double d = distToPlayer();
        if (d <= STOP_TILES * ts) {                 // sudah sampai: berdiri di dekat player
            moving = false;
            bestDist = Double.MAX_VALUE;
            stuckTicks = 0;
            face(gp.player.x - x, gp.player.y - y);
            catchingUp = false;
            runHold = 0;
            return;
        }
        if (d > FAR_TILES * ts || (d > 3 * ts && stuck(d))) {
            warpNearPlayer();
            return;
        }
        // Player jalan = ikut jalan, player lari = ikut lari, ketinggalan jauh = lari ngejar.
        if (d > CATCH_ON * ts) catchingUp = true;
        else if (d <= CATCH_OFF * ts) catchingUp = false;
        if (!catchingUp) { bestDist = Double.MAX_VALUE; stuckTicks = 0; }   // jalan seirama: jarak tetap itu wajar, bukan mentok
        boolean run = catchingUp || gp.player.isSprinting;
        double pace = Math.max(RUSH_SPEED, gp.player.speed);
        if (catchingUp) pace = Math.max(pace, gp.player.speed * 1.3);     // harus lebih kencang dari player biar kekejar
        walk(gp.player.x - x, gp.player.y - y, pace, run);
    }

    private void updateReturn() {
        int ts = gp.tileSize;
        double d = Math.hypot(homeX - x, homeY - y);
        if (d <= ts / 2 || (distToPlayer() > FAR_TILES * ts) || stuck(d)) {
            if (d > ts / 2) { x = homeX; y = homeY; }
            state = State.POST;
            targetX = x;
            targetY = y;
            rest();
            return;
        }
        walk(homeX - x, homeY - y, RUSH_SPEED * 0.7);
    }

    private void updatePost() {
        int px = gp.player.x - x, py = gp.player.y - y;
        if (distToPlayer() < gp.tileSize * 1.6) {   // player dekat: berhenti dan menoleh
            moving = false;
            face(px, py);
            return;
        }
        if (waitTimer > 0) {
            moving = false;
            if (--waitTimer == 0) pickTarget();
            return;
        }
        int tx = targetX - x, ty = targetY - y;
        if (Math.hypot(tx, ty) <= 2 || ++walkTicks > 400) { rest(); return; }
        if (!walk(tx, ty, WALK_SPEED)) rest();      // mentok: diam dulu, nanti cari tujuan lain
    }

    /** Satu langkah (memutari halangan kalau perlu). Animasi jalan cuma kalau posisinya benar-benar bergeser. */
    private boolean walk(int tx, int ty, double speed) {
        return walk(tx, ty, speed, speed >= RUSH_SPEED);
    }

    private boolean walk(int tx, int ty, double speed, boolean run) {
        int ox = x, oy = y;
        boolean ok = path.step(tx, ty, speed);
        moving = x != ox || y != oy;
        if (moving) face(path.faceDX, path.faceDY);
        walkPhase = -1;
        if (!run) {                                  // keliling, pulang, atau nemenin player jalan
            runHold = 0;
            if (moving && speed >= RUSH_SPEED) {     // seirama player: kaki ikut jarak tempuh
                walkDistance += Math.hypot(x - ox, y - oy);
                walkPhase = walkDistance / WALK_PX;
            }
        }
        else if (moving) {                           // ngejar musuh / player lari / ketinggalan: lari
            runHold = 8;
            runStride = speed < 2.5 ? 0 : speed < 4.5 ? 1 : 2;     // makin ngebut, langkah makin panjang
            runPhase += Math.hypot(x - ox, y - oy) / RUN_PX[runStride];   // kaki ikut jarak yang benar-benar ditempuh
        }
        return ok;
    }

    /** True kalau sudah lama nggak makin dekat ke tujuan. */
    private boolean stuck(double d) {
        if (d < bestDist - gp.tileSize / 2.0) {
            bestDist = d;
            stuckTicks = 0;
            return false;
        }
        return ++stuckTicks > STUCK_TICKS;
    }

    /** Muncul di petak kosong dekat player, lebih diutamakan yang garis lurusnya ke player nggak terhalang. */
    private void warpNearPlayer() {
        int ts = gp.tileSize;
        int[] rings = { 4, 3, 2 };
        for (int ring : rings) {
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8;
                int nx = gp.player.x + (int) (Math.cos(a) * ring * ts), ny = gp.player.y + (int) (Math.sin(a) * ring * ts);
                if (!clearLine(nx, ny)) continue;
                x = nx;
                y = ny;
                bestDist = Double.MAX_VALUE;
                stuckTicks = 0;
                puffTimer = 24;
                jumpTick = 0;
                smashTick = 0;
                punchTick = 0;
                throwTick = 0;
                return;
            }
        }
    }

    private boolean clearLine(int nx, int ny) {
        for (int i = 0; i <= 8; i++) {
            int sx = nx + (gp.player.x - nx) * i / 8, sy = ny + (gp.player.y - ny) * i / 8;
            if (gp.colision.isBlockedByWorld(solidArea, sx, sy) || bodyAt(sx, sy)) return false;
        }
        return true;
    }

    /** Ada badan lain di petak itu? */
    private boolean bodyAt(int nx, int ny) {
        Rectangle box = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        if (!gp.inOutsideWorld()) {
            for (Entity m : gp.heroEscort.domainMonsters()) if (overlaps(box, m)) return true;
            return false;
        }
        if (gp.monsters != null)
            for (Entity m : gp.monsters) if (m != null && !m.isDead && overlaps(box, m)) return true;
        if (gp.guardians != null)
            for (Guardian g : gp.guardians) if (g != null && !g.isDead && overlaps(box, g)) return true;
        return gp.royalWizard != null && gp.royalWizard.isAlive() && overlaps(box, gp.royalWizard);
    }

    private static boolean overlaps(Rectangle box, Entity e) {
        return e.solidArea != null
                && box.intersects(new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height));
    }

    private void rest() {
        moving = false;
        waitTimer = 60 + rnd.nextInt(150);
    }

    private void pickTarget() {
        int r = ROAM_TILES * gp.tileSize;
        targetX = homeX + rnd.nextInt(2 * r + 1) - r;
        targetY = homeY + rnd.nextInt(2 * r + 1) - r;
        walkTicks = 0;
        if (gp.colision.isBlockedByWorld(solidArea, targetX, targetY)) waitTimer = 10;   // tujuan di tembok: undi lagi
    }

    /** Pesan di tengah atas layar: hasil panggilan, atau pengingat tombol J waktu kastil diserang. */
    public void drawHud(Graphics2D g2) {
        String text = messageTimer > 0 ? message : null;
        if (text == null && state != State.FOLLOW && gp.castleNightRaid != null && gp.castleNightRaid.isActive()
                && playerInCastle()) {
            text = "The castle is under attack!  Press [J] to call Juggernaut";
        }
        if (text == null) return;
        g2.setFont(new Font("Arial", Font.BOLD, 14));
        int w = g2.getFontMetrics().stringWidth(text);
        int tx = (gp.screenWidth - w) / 2, ty = 62;
        g2.setColor(new Color(0, 0, 0, 175));
        g2.fillRoundRect(tx - 12, ty - 18, w + 24, 27, 12, 12);
        g2.setColor(new Color(255, 214, 107));
        g2.drawString(text, tx, ty);
    }

    private boolean playerInCastle() {
        int col = gp.player.x / gp.tileSize, row = gp.player.y / gp.tileSize;
        return col >= bahan.RoyalCastle.X0 && col <= bahan.RoyalCastle.X1
                && row >= bahan.RoyalCastle.Y0 && row <= bahan.RoyalCastle.Y1 + 45;   // termasuk jembatan selatan
    }

    /** Serong = hadap kiri / kanan (seperti player), atas / bawah hanya kalau hampir lurus vertikal. */
    private void face(int dx, int dy) {
        if (Math.abs(dy) > Math.abs(dx) * 2) facing = dy < 0 ? 1 : 0;
        else facing = dx < 0 ? 2 : 3;
    }

    private boolean blocked(int nx, int ny) {
        if (gp.colision.isBlockedByWorld(solidArea, nx, ny)) return true;
        Rectangle cur = getBodyBox();
        Rectangle next = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        if (hits(cur, next, gp.player)) return true;
        if (!gp.inOutsideWorld()) {
            for (Entity m : gp.heroEscort.domainMonsters()) if (hits(cur, next, m)) return true;
            return false;
        }
        if (gp.guardians != null)
            for (Guardian g : gp.guardians) if (g != null && !g.isDead && hits(cur, next, g)) return true;
        if (gp.monsters != null)
            for (Entity m : gp.monsters) if (m != null && !m.isDead && m.life > 0 && hits(cur, next, m)) return true;
        return gp.royalWizard != null && gp.royalWizard.isAlive() && hits(cur, next, gp.royalWizard);
    }

    /** Menabrak badan `e`? Kalau sudah terlanjur numpuk, boleh gerak asal menjauh. */
    private static boolean hits(Rectangle cur, Rectangle next, Entity e) {
        if (e.solidArea == null) return false;
        Rectangle other = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        if (!next.intersects(other)) return false;
        if (!cur.intersects(other)) return true;
        return Math.hypot(next.getCenterX() - other.getCenterX(), next.getCenterY() - other.getCenterY())
                < Math.hypot(cur.getCenterX() - other.getCenterX(), cur.getCenterY() - other.getCenterY());
    }

    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -3 * ts && sx < gp.screenWidth + 3 * ts && sy > -3 * ts && sy < gp.screenHeight + 3 * ts
                || axe.isVisible();                                  // badannya di luar layar tapi kapaknya masih kelihatan
    }

    public void draw(Graphics2D g2) {
        gp.heroRoster.gear(Main.HeroRoster.Hero.JUGGERNAUT).draw(g2, this, isAlive(), facing, () -> drawHero(g2));
    }

    private void drawHero(Graphics2D g2) {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        // kaki sprite dibuat sejajar dengan kaki player; sprite digambar 1:1 (nggak diskala, biar pikselnya tajam)
        int foot = sy - ts / 3 + 45 * (ts * 2) / 64;
        int drawX = sx + ts / 2 - JuggernautLook.FOOT_X, drawY = foot - JuggernautLook.FOOT_Y;
        if (isDead) {
            drawDeath(g2, drawX, drawY);
            return;
        }

        double t = jumpProgress();
        int lift = (int) (4 * JUMP_HEIGHT * ts * t * (1 - t));
        int shrink = lift / 8;                                  // bayangan mengecil waktu di udara
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, sx - 2 + shrink, foot - ts / 5 + shrink / 3, ts + 4 - shrink * 2, ts * 2 / 5 - shrink * 2 / 3);
        if (puffTimer > 0) {                                  // cincin emas waktu muncul
            int r = (24 - puffTimer) * 3 + 8;
            g2.setColor(new Color(255, 214, 107, puffTimer * 9));
            g2.drawOval(sx + ts / 2 - r, foot - r / 3, r * 2, r * 2 / 3);
            g2.drawOval(sx + ts / 2 - r + 2, foot - r / 3 + 1, r * 2 - 4, r * 2 / 3 - 2);
        }

        boolean empty = axe.isActive();                      // kapaknya lagi terbang: tangan kosong
        BufferedImage img = moving
                ? (empty ? look.walkEmpty : look.walk)[facing][(walkPhase < 0 ? animTick / 9 : (int) walkPhase) % JuggernautLook.WALK_FRAMES]
                : (empty ? look.idleEmpty : look.idleAnim)[facing][(animTick / 12) % JuggernautLook.IDLE_FRAMES];
        if (runHold > 0)
            img = (runStride == 0 ? (empty ? look.runShortEmpty : look.runShort)
                    : runStride == 2 ? (empty ? look.runLongEmpty : look.runLong)
                    : (empty ? look.runEmpty : look.run))[facing][(int) runPhase % JuggernautLook.RUN_FRAMES];
        BufferedImage[] leap = (empty ? look.jumpEmpty : look.jump)[facing];
        BufferedImage[] swing = (empty ? look.punchEmpty : look.punch)[facing];
        if (jumpTick > 0) {
            img = leap[isAirborne() && t < 0.85 ? 1 : 0];    // jongkok - terbang - siap mendarat
            drawY -= lift;
        } else if (recoverTimer > 0) {
            img = leap[2];                                   // kapak menghantam tanah
        } else if (smashTick > 0) {
            img = look.smash[facing][smashFrame()];
        } else if (tauntTick > 0) {
            int f = tauntTick < 8 || tauntTick > TAUNT_TICKS - 8 ? 0 : tauntTick < TAUNT_SHOUT_AT ? 1 : 2 + tauntTick / 4 % 2;
            img = (empty ? look.tauntEmpty : look.taunt)[facing][f];
            if (shouting()) drawX += tauntTick / 2 % 2 == 0 ? 1 : -1;          // badan gemetar
        } else if (throwTick > 0) {
            img = (empty ? look.throwSwingEmpty : look.throwSwing)[facing][Math.min(THROW_FRAMES - 1, (throwTick - 1) / THROW_FRAME_TICKS)];   // ayunan lempar
        } else if (punchTick > 0) {
            img = swing[punchFrame()];
        }
        int eyeMode = life * 5 < maxLife ? 2 : life * 2 < maxLife ? 1 : 0;
        img = look.withEyeMode(img, eyeMode, animTick / 5);
        Gfx.Fx.sprite(g2, img, drawX, drawY);
        if (shouting()) drawShout(g2, sx + ts / 2, foot);
        impact.drawAir(g2, impact.worldX - gp.player.x + gp.player.screenX,
                impact.worldY - gp.player.y + gp.player.screenY, ts);
        axe.draw(g2);

        if (life < maxLife && !sparring()) {
            int barWidth = 58, barHeight = 5;
            int barX = sx + ts / 2 - barWidth / 2, barY = foot - lift - JuggernautLook.HEIGHT - 8;
            int hpWidth = (int) (Math.max(0, life) / (double) maxLife * barWidth);
            g2.setColor(new Color(20, 20, 24, 210));
            g2.fillRoundRect(barX - 1, barY - 1, barWidth + 2, barHeight + 2, 3, 3);
            g2.setColor(new Color(150, 42, 42));
            g2.fillRect(barX, barY, barWidth, barHeight);
            g2.setColor(new Color(70, 190, 95));
            g2.fillRect(barX, barY, Math.min(barWidth, hpWidth), barHeight);
        }

        if (Math.abs(x - gp.player.x) < 5 * ts && Math.abs(y - gp.player.y) < 5 * ts) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            int tx = sx + ts / 2 - fm.stringWidth(name) / 2, ty = foot - lift - JuggernautLook.HEIGHT - (life < maxLife && !sparring() ? 11 : 4);
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(name, tx + 1, ty + 1);
            g2.setColor(new Color(255, 214, 107));
            g2.drawString(name, tx, ty);
        }
    }

    private boolean shouting() { return tauntTick >= TAUNT_SHOUT_AT && tauntTick <= TAUNT_TICKS - 8; }

    /** Getaran teriakan: garis lengkung putus-putus di kanan-kiri & atas badan, plus gelombang pipih di tanah. */
    private void drawShout(Graphics2D g2, int cx, int foot) {
        java.awt.Stroke old = g2.getStroke();
        int age = tauntTick - TAUNT_SHOUT_AT, cy = foot - JuggernautLook.HEIGHT / 2;
        int fade = Math.min(255, (TAUNT_TICKS - 8 - tauntTick) * 20 + 40);
        java.awt.Stroke back = new java.awt.BasicStroke(7f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND);
        java.awt.Stroke front = new java.awt.BasicStroke(3f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND);
        for (int w = 0; w < 3; w++) {                                     // tiga lapis menyebar bergantian
            int phase = (age + w * 7) % 21;
            int r = 34 + phase * 2, a = Math.max(0, fade - phase * 8);
            int shake = (age / 2 + w) % 2 == 0 ? 2 : -2;
            for (int pass = 0; pass < 2; pass++) {                        // garis tepi gelap dulu biar kelihatan di lantai terang
                g2.setStroke(pass == 0 ? back : front);
                g2.setColor(pass == 0 ? new Color(70, 30, 10, a * 3 / 4) : new Color(255, 248, 225, a));
                for (int start : new int[]{ -32, 8, 148, 188 })          // kanan dan kiri
                    g2.drawArc(cx - r + shake, cy - r, r * 2, r * 2, start, 22);
                g2.drawArc(cx - r - shake, cy - r - 6, r * 2, r * 2, 62, 18);   // atas kepala
                g2.drawArc(cx - r - shake, cy - r - 6, r * 2, r * 2, 100, 18);
            }
        }
        g2.setStroke(front);
        for (int w = 0; w < 2; w++) {                                     // gelombang di tanah sampai radius taunt
            double k = ((age + w * 16) % 32) / 32.0;
            int r = (int) (24 + k * (TAUNT_TILES * gp.tileSize - 24));
            g2.setColor(new Color(255, 120, 40, (int) (Math.max(0, fade) * 0.8 * (1 - k))));
            g2.drawOval(cx - r, foot - r / 2, r * 2, r);
        }
        g2.setStroke(old);
    }

    /** Roboh lalu tergeletak sebentar dan memudar (dia bangkit lagi setelah RESPAWN_TIME). */
    private void drawDeath(Graphics2D g2, int drawX, int drawY) {
        int gone = Math.min(RESPAWN_TIME, DEATH_SHOW_TICKS);
        if (respawnTimer >= gone) return;
        Composite old = g2.getComposite();
        float a = Math.min(1f, (gone - respawnTimer) / 40f);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, a)));
        Gfx.Fx.sprite(g2, look.death[facing][Math.min(JuggernautLook.DEATH_FRAMES - 1, respawnTimer / 7)], drawX, drawY);
        g2.setComposite(old);
    }
}
