package World;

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
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import Entitas.WarSprites;
import Main.GamePanel;

/**
 * PERANG: Kerajaan Baik lawan Kerajaan Musuh, di arena.
 *
 * Tiap pasukan 50 prajurit: 20 swordsman + 20 shield man + 10 mage (biru / merah, lihat WarLook), ditambah 1 jagoan:
 * Juggernaut di Kerajaan Baik, Panglima Merah di Kerajaan Musuh. Perang cuma dimulai
 * kalau player menyetujui lewat dialog (tekan [K] di dunia luar, lalu [Enter] atau klik "Mulai Perang"). Player
 * jadi penonton: dunia berhenti selama perang, lalu balik persis seperti sebelumnya.
 *
 * Perang ini simulasi mandiri di arena (bukan Guardian / Wizard dunia asli), jadi nggak ngubah isi dunia, quest, atau save.
 * Sprite pasukan dirakit dari sprite yang sudah ada (WarLook) (lihat {@link WarSprites}).
 *
 * Alur: CONFIRM (minta persetujuan) -> COUNTDOWN (3 detik, pasukan berbaris) -> BATTLE -> RESULT.
 * Selama COUNTDOWN / BATTLE, [ESC] membuka konfirmasi "hentikan perang?", [SPASI] ditahan = 3x lebih cepat.
 *
 * Perilaku unit (angka gampang diubah di bagian konstanta, 1 tick = 1/40 detik):
 *  - Ksatria: ngejar musuh terdekat, kalau sudah dekat mengayun pedang (tusuk / tebas gantian, animasi serang Guardian).
 *  - Wizard: menjaga jarak, nembak bola api dari jauh (ledakan berradius), mundur kalau musuh mendekat.
 *  - Juggernaut (Baik): lebih lambat dari ksatria, mukul satu musuh dengan kapak (dua kali per putaran), damage masuk -30%.
 *    Skill dan angkanya sama kayak Juggernaut di dunia (lihat blok ANGKA JAGOAN): LOMPAT HANTAM ke musuh pertama yang
 *    kelihatan (ledakan area ke semua yang kena + layar bergetar), LEMPAR KAPAK (berputar melesat lalu balik, kena musuh di
 *    jalan pergi dan pulang) kalau musuh jauh atau dia dikepung, dan RAGE (HP < 50% damage masuk -50%, HP < 20% -80%).
 *  - Panglima Merah (Musuh): Guardian merah dengan HP 10000 dan serangan 30 di dunia, tanpa skill (di dunia memang nggak punya).
 *  - Kena pukul = terpental sedikit. HP habis = jatuh dan menghilang pelan-pelan. Pasukan yang habis duluan kalah.
 */
public final class WarArena {

    // ---- jumlah pasukan
    public static final int TEAM_SIZE = 50;
    public static final int WIZARDS_PER_TEAM = 10;
    public static final int KNIGHTS_PER_TEAM = TEAM_SIZE - WIZARDS_PER_TEAM;
    public static final int HEROES_PER_TEAM = 1;                     // jagoan: Juggernaut (Baik) / Panglima Merah (Musuh), di luar 50 prajurit
    public static final int TEAM_TOTAL = TEAM_SIZE + HEROES_PER_TEAM;

    // ---- angka ksatria
    private static final int KNIGHT_HP = 220;
    private static final int KNIGHT_DMG_MIN = 9;
    private static final int KNIGHT_DMG_MAX = 15;
    private static final double KNIGHT_SPEED = 1.5;
    private static final double KNIGHT_REACH = 31;        // jarak pusat-ke-pusat buat bisa memukul
    private static final int KNIGHT_SWING_TICKS = 20;     // 4 frame x 5 tick, sama kayak Guardian
    private static final int KNIGHT_HIT_TICK = 9;         // pedang kena di tick ini
    private static final int KNIGHT_COOLDOWN = 22;

    // ---- angka wizard
    private static final int WIZARD_HP = 90;
    private static final double WIZARD_SPEED = 1.1;
    private static final double WIZARD_RANGE = 230;       // mulai nembak kalau musuh sedekat ini
    private static final double WIZARD_FLEE = 85;         // musuh lebih dekat dari ini = wizard mundur
    private static final int WIZARD_CAST_TICKS = 16;      // 4 frame x 4 tick
    private static final int WIZARD_RELEASE_TICK = 9;     // bola api lepas di tick ini
    private static final int WIZARD_COOLDOWN = 90;
    private static final double FIRE_SPEED = 5.5;         // px per tick
    private static final int FIRE_DAMAGE = 26;            // di pusat ledakan; jatuh sampai 50% di tepi
    private static final double BLAST_RADIUS = 46;
    private static final double FIRE_HIT_RADIUS = 14;     // bola api meledak kalau sedekat ini dengan musuh
    private static final int BLAST_TICKS = 18;

    // ---- ANGKA JAGOAN: diambil dari kode dunia (Juggernaut.java, JuggernautAxe.java, Guardian.java), lalu diskala ke arena.
    // Dunia: tile 48 px, Guardian 3000 HP / serangan 25 / lari 2. Arena: ksatria 220 HP / serangan 9-15 / lari 1.5, gambar 56 px.
    // Skala: HP dan damage skill dihitung sebagai bagian dari HP Guardian (x 220/3000), serangan biasa relatif ke serangan
    // Guardian (ksatria rata-rata 12 = 25 di dunia), jarak x 56/96 (1 tile dunia = TILE px arena).
    private static final double GUARDIAN_HP = 3000, GUARDIAN_HIT = 25;   // Guardian.MAX_LIFE / ATTACK_DAMAGE
    private static final double HP_SCALE = KNIGHT_HP / GUARDIAN_HP;
    private static final double HIT_SCALE = (KNIGHT_DMG_MIN + KNIGHT_DMG_MAX) / 2.0 / GUARDIAN_HIT;
    private static final double TILE = 28;               // 1 tile dunia (48 px) di arena
    private static final double BODY = 8;                // dunia mengukur jarak ke TEPI badan musuh, arena ke titik tengahnya: tambah setengah badan

    // Juggernaut (Baik)
    private static final int JUG_HP = (int) Math.round(5000 * HP_SCALE);                   // MAX_LIFE 5000
    private static final double JUG_DAMAGE_TAKEN = 0.70;       // reduksi damage masuk 30%
    private static final double RAGE_HALF_TAKEN = 0.50;        // HP < 50%: damage masuk -50%
    private static final double RAGE_LOW_TAKEN = 0.20;         // HP < 20%: damage masuk -80%
    private static final double JUG_SPEED = KNIGHT_SPEED * 1.5 / 2.0;                      // RUSH_SPEED 1.5 vs lari Guardian 2
    private static final double JUG_REACH = 0.85 * TILE + BODY;                            // PUNCH_TILES 0.85
    private static final int JUG_DMG_MIN = (int) Math.round(KNIGHT_DMG_MIN * 35 / GUARDIAN_HIT);   // PUNCH_DAMAGE 35 = 1,4x serangan Guardian
    private static final int JUG_DMG_MAX = (int) Math.round(KNIGHT_DMG_MAX * 35 / GUARDIAN_HIT);
    private static final int JUG_TICKS_PER_FRAME = 4;          // PUNCH_FRAME_TICKS: 8 frame ayunan kapak
    private static final int JUG_SWING_TICKS = 32;
    private static final int JUG_HIT_TICK = 9, JUG_HIT_TICK2 = 25;   // dua pukulan per putaran (tick 4*2+1 dan 4*6+1)
    private static final int JUG_COOLDOWN = 20;                // PUNCH_COOLDOWN
    private static final double JUG_SCALE = 1.2;               // SCALE: ukuran gambar relatif ke ksatria

    // Panglima Merah (Musuh) = Guardian merah dengan HP 10000 dan serangan 30 (HOSTILE_DAMAGE) di dunia
    private static final int PANG_HP = (int) Math.round(10000 * HP_SCALE);
    private static final int PANG_DMG_MIN = (int) Math.round(KNIGHT_DMG_MIN * 30 / GUARDIAN_HIT);
    private static final int PANG_DMG_MAX = (int) Math.round(KNIGHT_DMG_MAX * 30 / GUARDIAN_HIT);

    // Skill Juggernaut: lompat hantam. Dunia: lompat ke musuh PERTAMA yang kelihatan (jarak pandang 7 tile); setelah 3 detik
    // nggak ada musuh kelihatan, siaga lagi dan boleh lompat lagi.
    private static final double SIGHT = 7 * TILE;              // SIGHT_TILES
    private static final int CALM_TICKS = 120;
    private static final double JUMP_MIN_DIST = 2 * TILE;      // musuh sudah di depan hidung = nggak lompat
    private static final double LAND_DIST = 1.3 * TILE;        // mendarat segini dari musuh
    private static final int JUMP_CROUCH_TICKS = 20;           // CROUCH_TICKS: ancang-ancang
    private static final double JUMP_HEIGHT = 2.0 * TILE;      // tinggi lompatan
    private static final int RECOVER_TICKS = 26;               // diam jongkok habis mendarat
    private static final int SLAM_DMG = (int) Math.round(1000 * HP_SCALE);                 // JUMP_DAMAGE 1000, rata ke semua yang kena
    private static final double SLAM_RADIUS = 2.5 * TILE + BODY;   // SLAM_TILES 2.5
    private static final int SHAKE_TICKS = 24;                 // layar bergetar waktu mendarat
    private static final float SHAKE_AMP = (float) (13 * TILE / 48);   // SHAKE_LAND 13 px dunia
    private static final double FX_TILE = 36;                  // ukuran "tile" efek hantaman (radius efek = SLAM_RADIUS / FX_TILE tile)

    // Skill Juggernaut: lempar kapak
    private static final int AXE_COOLDOWN = 160;               // jeda sejak kapak balik ke tangan sampai boleh lempar lagi
    private static final int AXE_DMG = (int) Math.round(300 * HP_SCALE);                   // JuggernautAxe.DAMAGE 300, tiap sapuan (pergi dan pulang dihitung terpisah)
    private static final double AXE_HIT_R = 1.05 * TILE + BODY;    // HIT_TILES 1.05
    private static final double AXE_KNOCK = 1.7 * TILE / 5;    // KNOCK_TILES 1.7 total (geseran terpental = dorongan x 5 karena gesekan 0.8)
    private static final double AXE_OUT_SPEED = 15 * TILE / 48;
    private static final double AXE_TURN_SPEED = 3 * TILE / 48;
    private static final double AXE_BACK_START = 3 * TILE / 48;
    private static final double AXE_BACK_MAX = 15 * TILE / 48;
    private static final double AXE_BACK_ACCEL = 0.5 * TILE / 48;
    private static final double AXE_SPIN = 0.65;               // radian per tick
    private static final double AXE_CATCH = 0.55 * TILE;       // CATCH_TILES
    private static final double AXE_LIFT = 0.45 * TILE;        // LIFT_TILES: tinggi terbang
    private static final int AXE_MAX_TICKS = 300;              // pengaman
    private static final double AXE_FAR = 1.5 * TILE + BODY;   // AXE_FAR_TILES: musuh di luar jangkauan pukul dan lebih jauh dari ini = lempar
    private static final int SURROUND_COUNT = 5;               // dikepung LEBIH dari ini musuh = lempar walau musuhnya dekat
    private static final double SURROUND_RADIUS = 2.5 * TILE + BODY;   // SURROUND_TILES
    private static final double AXE_MIN_RANGE = 4.0 * TILE;    // jarak lempar ke satu musuh: minimal ...
    private static final double AXE_MAX_RANGE = 7.5 * TILE;    // ... maksimal (jarak musuh + 2 tile, biar kapak menembus)
    private static final double AXE_CROWD_RANGE = 4.5 * TILE;  // jarak lempar waktu dikepung
    private static final int THROW_FRAME_TICKS = 3;            // lama tiap frame ayunan lempar
    private static final int THROW_FRAMES = 4;
    private static final int THROW_RELEASE_TICK = THROW_FRAME_TICKS * 2 + 1;   // kapak lepas di frame ke-3
    private static final double AXE_SCALE = 1.4;               // SIZE_MUL: ukuran kapak terbang relatif ke kapak di tangan

    private static final int SK_NONE = 0, SK_CROUCH = 1, SK_AIR = 2, SK_LAND = 3, SK_THROW = 4;

    // ---- umum
    private static final double SEP = 21;                 // jarak minimal antar unit (biar nggak numpuk)
    private static final int RETARGET_TICKS = 15;
    private static final int COUNTDOWN_TICKS = 120;       // 3 detik
    private static final int FIGHT_BANNER_TICKS = 40;     // tulisan "PERANG!" setelah hitung mundur
    private static final int DEAD_LIE_TICKS = 60;         // jasad tergeletak segini tick, lalu memudar
    private static final int DEAD_FADE_TICKS = 40;
    private static final int MAX_BATTLE_TICKS = 40 * 60 * 4;   // 4 menit: lewat ini yang HP-nya lebih banyak menang
    private static final int SPEED_UP = 3;                // [SPASI] ditahan = 3 langkah simulasi per frame
    private static final int INPUT_LOCK = 10;             // anti auto-repeat tombol

    // ---- tampilan
    private static final int UNIT_SIZE = 56;              // sprite 64 px digambar segini
    private static final double FEET_FRAC = 0.635;        // posisi kaki dari atas sprite (sama kayak Guardian di dunia)
    private static final int HUD_H = 64;
    private static final Color GOOD = new Color(95, 155, 255);
    private static final Color EVIL = new Color(240, 85, 75);
    private static final Color COL_PANEL = new Color(30, 22, 16, 245);
    private static final Color COL_BORDER = new Color(220, 190, 150);
    private static final Color COL_ACCENT = new Color(250, 180, 40);
    private static final Color COL_TEXT = new Color(255, 235, 200);
    private static final Color COL_TEXT_DIM = new Color(190, 170, 140);
    private static final Font FONT_TITLE = new Font("Monospaced", Font.BOLD, 20);
    private static final Font FONT_BODY = new Font("Monospaced", Font.PLAIN, 13);
    private static final Font FONT_BTN = new Font("Monospaced", Font.BOLD, 14);
    private static final Font FONT_HUD = new Font("Monospaced", Font.BOLD, 13);
    private static final Font FONT_SMALL = new Font("Monospaced", Font.PLAIN, 10);
    private static final Font FONT_BIG = new Font("Monospaced", Font.BOLD, 64);

    private enum Phase { OFF, CONFIRM, COUNTDOWN, BATTLE, STOP_CONFIRM, RESULT }

    private static final class Unit {
        final int id, side;
        int kind;
        final boolean wizard, hero;
        final double speedMul;
        final int bias;                    // sisi belok kalau jalannya penuh (-1 / +1)
        double x, y, vx, vy;               // x, y = titik kaki
        int hp, maxHp, dir;
        Unit target;
        int cooldown, atkTimer = -1, style;
        boolean hitDone, hitDone2, moving, dead;
        // angka serang (ksatria biasa = konstanta KNIGHT_*, jagoan = JUG_* / PANG_*)
        double speed = KNIGHT_SPEED, reach = KNIGHT_REACH, dmgTaken = 1.0;
        int dmgMin = KNIGHT_DMG_MIN, dmgMax = KNIGHT_DMG_MAX, swingTicks = KNIGHT_SWING_TICKS;
        int hitTick = KNIGHT_HIT_TICK, hitTick2 = 0, cooldownTicks = KNIGHT_COOLDOWN;
        // skill Juggernaut (jagoan Baik)
        int skill = SK_NONE, skillTick, calm, axeCd, jumpLen;
        boolean air, axeOut, alerted;   // alerted = sudah lompat ke musuh pertama (siaga lagi setelah CALM_TICKS tanpa musuh kelihatan)
        double fromX, fromY, toX, toY, lift;
        double throwDX, throwDY, throwRange;
        Unit throwAim;
        int animTick, hitFlash, deadTimer;

        Unit(int id, int side, boolean wizard, boolean hero, Random rnd) {
            this.id = id;
            this.side = side;
            this.wizard = wizard;
            this.hero = hero;
            this.kind = hero ? (side == 0 ? WarSprites.JUGGERNAUT : WarSprites.PANGLIMA)
                      : wizard ? (side == 0 ? WarSprites.WIZARD_GOOD : WarSprites.WIZARD_EVIL)
                               : (side == 0 ? WarSprites.KNIGHT_GOOD : WarSprites.KNIGHT_EVIL);
            this.maxHp = wizard ? WIZARD_HP : KNIGHT_HP;
            if (hero && side == 0) {          // Juggernaut
                maxHp = JUG_HP;
                speed = JUG_SPEED;
                reach = JUG_REACH;
                dmgMin = JUG_DMG_MIN;
                dmgMax = JUG_DMG_MAX;
                swingTicks = JUG_SWING_TICKS;
                hitTick = JUG_HIT_TICK;
                hitTick2 = JUG_HIT_TICK2;
                cooldownTicks = JUG_COOLDOWN;
                dmgTaken = JUG_DAMAGE_TAKEN;
            } else if (hero) {                // Panglima Merah
                maxHp = PANG_HP;            // selebihnya (lari, jangkauan, kecepatan ayun) sama kayak Guardian biasa
                dmgMin = PANG_DMG_MIN;
                dmgMax = PANG_DMG_MAX;
            }
            this.hp = maxHp;
            this.speedMul = hero ? 1.0 : 0.9 + rnd.nextDouble() * 0.2;
            this.bias = rnd.nextBoolean() ? 1 : -1;
            this.dir = side == 0 ? 3 : 2;
            this.animTick = rnd.nextInt(60);
        }
    }

    private static final class Fireball {
        final int side;
        double x, y;
        final double dx, dy, maxDist;
        double traveled;
        final double[] hx = new double[7], hy = new double[7];
        int trail;

        Fireball(int side, double x, double y, double dx, double dy, double maxDist) {
            this.side = side;
            this.x = x;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
            this.maxDist = maxDist;
            for (int i = 0; i < hx.length; i++) { hx[i] = x; hy[i] = y; }
        }
    }

    private static final class Blast {
        final double x, y;
        final int side;
        int age;

        Blast(double x, double y, int side) { this.x = x; this.y = y; this.side = side; }
    }

    /** Kapak lempar Juggernaut: melesat lurus sambil berputar, berbalik di ujung jangkauan, lalu terbang kembali ke tangannya. */
    private static final class Axe {
        final Unit owner;
        double x, y;                       // titik tengah kapak di tanah
        final double dx, dy, range;
        double travelled, speed, angle;
        boolean back;
        int age;
        final Set<Integer> hitOut = new HashSet<>(), hitBack = new HashSet<>();   // id musuh yang sudah kena (maks sekali per arah)
        final double[][] trail = new double[6][3];                                 // x, y, sudut: bayangan putaran
        int trailHead, trailLen;

        Axe(Unit owner, double x, double y, double dx, double dy, double range) {
            this.owner = owner;
            this.x = x;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
            this.range = range;
            this.angle = Math.atan2(dy, dx);
        }
    }

    private final GamePanel gp;
    private final int W, H;
    private final int playL, playT, playR, playB;
    private final Random rnd = new Random();

    private volatile Phase phase = Phase.OFF;
    private Phase resumePhase = Phase.BATTLE;
    private volatile Unit[] units = new Unit[0];
    private final List<Fireball> fireballs = new CopyOnWriteArrayList<>();
    private final List<Blast> blasts = new CopyOnWriteArrayList<>();
    private final List<Axe> axes = new CopyOnWriteArrayList<>();
    private WarSprites.Impact impact = new WarSprites.Impact();   // efek hantaman lompat Juggernaut
    private int shakeTicks = 0;

    private int countdown = 0;
    private int battleTick = 0;
    private int visualTick = 0;
    private int inputLock = 0;
    private int sfxCd = 0;
    private int winner = -1;            // 0 = Baik, 1 = Musuh, -1 = seri
    private int goodAlive, evilAlive;
    private int goodKnights, goodWizards, goodHeroes, evilKnights, evilWizards, evilHeroes;
    private int goodHp, evilHp;
    private int goodMaxHp, evilMaxHp;
    private boolean fast = false;
    private int mouseX = -1, mouseY = -1;
    private BufferedImage floor;

    public WarArena(GamePanel gp) {
        this.gp = gp;
        this.W = gp.screenWidth;
        this.H = gp.screenHeight;
        this.playL = 24;
        this.playR = W - 24;
        this.playT = HUD_H + 20;
        this.playB = H - 24;
    }

    // ===================================================================
    // STATUS
    // ===================================================================

    /** True selama ada sesuatu dari perang di layar (dialog persetujuan, perang, atau hasil). */
    public boolean isActive() { return phase != Phase.OFF; }

    /** True kalau arena menutupi seluruh layar (selain dialog persetujuan, yang tampil di atas dunia). */
    public boolean coversScreen() { return phase != Phase.OFF && phase != Phase.CONFIRM; }

    /** Buka dialog persetujuan. Perang belum mulai sampai player setuju. */
    public void openConfirm() {
        if (phase != Phase.OFF) return;
        phase = Phase.CONFIRM;
        inputLock = INPUT_LOCK;
        gp.KeyH.enterPressed = false;
        gp.KeyH.escPressed = false;
    }

    private void close() {
        phase = Phase.OFF;
        units = new Unit[0];
        fireballs.clear();
        blasts.clear();
        axes.clear();
        shakeTicks = 0;
        fast = false;
        inputLock = INPUT_LOCK;
        gp.KeyH.enterPressed = false;
        gp.KeyH.escPressed = false;
    }

    // ===================================================================
    // MULAI PERANG
    // ===================================================================

    private void beginCountdown() {
        fireballs.clear();
        blasts.clear();
        axes.clear();
        impact = new WarSprites.Impact();
        shakeTicks = 0;
        Unit[] list = new Unit[TEAM_TOTAL * 2];
        int n = 0;
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < TEAM_SIZE; i++) {
                boolean wiz = i < WIZARDS_PER_TEAM;
                Unit u = new Unit(n, side, wiz, false, rnd);
                place(u, i, wiz, side);
                list[n++] = u;
            }
            Unit hero = new Unit(n, side, false, true, rnd);   // Juggernaut (Baik) / Panglima Merah (Musuh)
            placeHero(hero, side);
            list[n++] = hero;
        }
        int base = KNIGHTS_PER_TEAM * KNIGHT_HP + WIZARDS_PER_TEAM * WIZARD_HP;
        goodMaxHp = base + JUG_HP;
        evilMaxHp = base + PANG_HP;
        units = list;
        battleTick = 0;
        countdown = COUNTDOWN_TICKS;
        winner = -1;
        fast = false;
        sfxCd = 0;
        refreshCounts();
        phase = Phase.COUNTDOWN;
        inputLock = INPUT_LOCK;
    }

    /** Formasi awal: wizard di barisan belakang (2 kolom x 5), ksatria di depan (5 kolom x 8). */
    private void place(Unit u, int i, boolean wizard, int side) {
        double sign = side == 0 ? 1 : -1;
        double edge = side == 0 ? playL : playR;
        double fieldH = playB - playT;
        double px, py;
        if (!wizard && !u.hero) {   // shield man di barisan depan (20), swordsman di belakangnya (20)
            int k = i - WIZARDS_PER_TEAM;
            if (k / 8 > 2 || (k / 8 == 2 && k % 2 == 0))
                u.kind = side == 0 ? WarSprites.SHIELD_GOOD : WarSprites.SHIELD_EVIL;
        }
        if (wizard) {
            int col = i / 5, row = i % 5;
            px = edge + sign * (34 + col * 34);
            py = playT + 44 + row * ((fieldH - 88) / 4.0);
        } else {
            int k = i - WIZARDS_PER_TEAM;
            int col = k / 8, row = k % 8;
            px = edge + sign * (125 + col * 30);
            py = playT + 26 + row * ((fieldH - 52) / 7.0);
        }
        u.x = px + (rnd.nextDouble() - 0.5) * 5;
        u.y = py + (rnd.nextDouble() - 0.5) * 5;
    }

    /** Jagoan berdiri di depan barisan ksatria, tepat di tengah lapangan. */
    private void placeHero(Unit u, int side) {
        double sign = side == 0 ? 1 : -1;
        double edge = side == 0 ? playL : playR;
        u.x = edge + sign * 290;
        u.y = (playT + playB) / 2.0;
    }

    // ===================================================================
    // UPDATE
    // ===================================================================

    /** Dipanggil GamePanel.update() tiap frame selama perang aktif. Dunia luar berhenti selama ini. */
    public void update() {
        if (phase == Phase.OFF) return;
        visualTick++;
        if (inputLock > 0) inputLock--;

        // ambil input dulu, lalu bersihkan semua tombol supaya nggak "bocor" ke game pas perang selesai
        Main.KeyHandler k = gp.KeyH;
        boolean enter = k.enterPressed, esc = k.escPressed;
        fast = k.spacePressed && phase == Phase.BATTLE;
        k.enterPressed = false;
        k.escPressed = false;
        k.yPressed = false;
        k.tabPressed = false;
        k.mPressed = false;
        k.interactPressed = false;
        k.inspectPressed = false;
        k.tPressed = false;
        k.boatCallPressed = false;
        k.juggernautCallPressed = false;
        k.warPressed = false;
        k.onePressed = false;
        k.twoPressed = false;
        k.threePressed = false;
        k.emoteHi = false;

        if (inputLock == 0) {
            if (enter) { inputLock = INPUT_LOCK; onYes(); }
            else if (esc) { inputLock = INPUT_LOCK; onNo(); }
        }

        switch (phase) {
            case COUNTDOWN:
                if (--countdown <= 0) phase = Phase.BATTLE;
                break;
            case BATTLE:
                int steps = fast ? SPEED_UP : 1;
                for (int s = 0; s < steps && phase == Phase.BATTLE; s++) stepSim();
                break;
            default:
                break;
        }
    }

    /** [Enter] / tombol kiri: setuju, ya, atau lanjut. */
    private void onYes() {
        switch (phase) {
            case CONFIRM:      beginCountdown(); break;
            case STOP_CONFIRM: close(); break;
            case RESULT:       close(); break;
            default:           break;
        }
    }

    /** [ESC] / tombol kanan: batal, tolak, atau minta berhenti. */
    private void onNo() {
        switch (phase) {
            case CONFIRM:   close(); break;
            case COUNTDOWN:
            case BATTLE:
                resumePhase = phase;
                phase = Phase.STOP_CONFIRM;
                break;
            case STOP_CONFIRM: phase = resumePhase; break;
            case RESULT:       close(); break;
            default:           break;
        }
    }

    private void stepSim() {
        battleTick++;
        if (sfxCd > 0) sfxCd--;
        Unit[] arr = units;

        for (Unit u : arr) {
            if (u.dead) { u.deadTimer++; continue; }
            u.animTick++;
            if (u.hitFlash > 0) u.hitFlash--;
            if (u.target == null || u.target.dead || (battleTick + u.id) % RETARGET_TICKS == 0) retarget(u, arr);
            if (u.wizard) actWizard(u, arr);
            else if (u.kind == WarSprites.JUGGERNAUT) actJuggernaut(u, arr);
            else actKnight(u, arr);
            // terpental
            u.x += u.vx;
            u.y += u.vy;
            u.vx *= 0.8;
            u.vy *= 0.8;
            if (Math.abs(u.vx) < 0.05) u.vx = 0;
            if (Math.abs(u.vy) < 0.05) u.vy = 0;
        }

        separate(arr);
        for (Unit u : arr) if (!u.dead) clamp(u);

        updateFireballs(arr);
        updateAxes(arr);
        impact.tick();
        if (shakeTicks > 0) shakeTicks--;
        for (Blast b : blasts) if (++b.age > BLAST_TICKS) blasts.remove(b);

        refreshCounts();
        if (goodAlive == 0 || evilAlive == 0) {
            finish(goodAlive == 0 && evilAlive == 0 ? -1 : (goodAlive > 0 ? 0 : 1));
        } else if (battleTick >= MAX_BATTLE_TICKS) {
            finish(goodHp == evilHp ? -1 : (goodHp > evilHp ? 0 : 1));
        }
    }

    private void finish(int win) {
        winner = win;
        phase = Phase.RESULT;
        fast = false;
        inputLock = INPUT_LOCK * 2;   // kasih jeda biar [Enter] yang masih ketahan nggak langsung menutup hasil
        fireballs.clear();
    }

    private void refreshCounts() {
        int gk = 0, gw = 0, gj = 0, ek = 0, ew = 0, ej = 0, gh = 0, eh = 0;
        for (Unit u : units) {
            if (u.dead) continue;
            if (u.side == 0) { if (u.wizard) gw++; else if (u.hero) gj++; else gk++; gh += u.hp; }
            else             { if (u.wizard) ew++; else if (u.hero) ej++; else ek++; eh += u.hp; }
        }
        goodKnights = gk; goodWizards = gw; goodHeroes = gj;
        evilKnights = ek; evilWizards = ew; evilHeroes = ej;
        goodAlive = gk + gw + gj;
        evilAlive = ek + ew + ej;
        goodHp = gh;
        evilHp = eh;
    }

    private void retarget(Unit u, Unit[] arr) {
        Unit best = null;
        double bd = Double.MAX_VALUE;
        for (Unit o : arr) {
            if (o.side == u.side || o.dead) continue;
            double dx = o.x - u.x, dy = o.y - u.y, d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = o; }
        }
        u.target = best;
    }

    private void face(Unit u, double dx, double dy) {
        if (Math.abs(dx) > Math.abs(dy)) u.dir = dx < 0 ? 2 : 3;
        else u.dir = dy < 0 ? 1 : 0;
    }

    private void walk(Unit u, double ux, double uy, double speed) {
        double s = speed * u.speedMul;
        u.x += ux * s;
        u.y += uy * s;
        u.moving = true;
    }

    /** Ksatria dan jagoan: ngejar musuh terdekat, lalu mengayun senjata (angka serangnya ada di Unit). */
    private void actKnight(Unit u, Unit[] arr) {
        if (u.atkTimer >= 0) {   // lagi mengayun senjata
            u.atkTimer++;
            u.moving = false;
            if (!u.hitDone && u.atkTimer >= u.hitTick) {
                u.hitDone = true;
                strike(u, arr);
            }
            if (u.hitTick2 > 0 && !u.hitDone2 && u.atkTimer >= u.hitTick2) {   // ayunan kedua (Juggernaut)
                u.hitDone2 = true;
                strike(u, arr);
            }
            if (u.atkTimer >= u.swingTicks) {
                u.atkTimer = -1;
                u.cooldown = u.cooldownTicks;
            }
            return;
        }
        if (u.cooldown > 0) u.cooldown--;
        Unit t = u.target;
        if (t == null) { u.moving = false; return; }
        double dx = t.x - u.x, dy = t.y - u.y, d = Math.hypot(dx, dy);
        if (d < 0.001) d = 0.001;
        face(u, dx, dy);
        if (d <= u.reach) {
            u.moving = false;
            if (u.cooldown <= 0) {
                u.atkTimer = 0;
                u.hitDone = false;
                u.hitDone2 = false;
                u.style ^= 1;   // tusuk dan tebas gantian
            }
        } else {
            double ux = dx / d, uy = dy / d;
            if (d < 90) {   // dekat musuh tapi jalan penuh: geser sedikit ke samping supaya mengalir
                ux += -uy * 0.35 * u.bias;
                uy += ux * 0.35 * u.bias;
                double m = Math.hypot(ux, uy);
                ux /= m;
                uy /= m;
            }
            walk(u, ux, uy, u.speed);
        }
    }

    /** Saat senjata benar-benar kena: satu musuh (ksatria, Panglima, dan pukulan kapak Juggernaut, sama kayak di dunia). */
    private void strike(Unit u, Unit[] arr) {
        int dmg = u.dmgMin + rnd.nextInt(u.dmgMax - u.dmgMin + 1);
        if (u.kind != WarSprites.JUGGERNAUT && u.style == 1) dmg = dmg * 3 / 2;   // tebas lebih kuat, sama kayak Guardian
        Unit t = u.target;
        if (t != null && !t.dead && Math.hypot(t.x - u.x, t.y - u.y) <= u.reach + 8) {
            hit(t, u.x, u.y, dmg, 1.8);
            if (u.kind == WarSprites.JUGGERNAUT) sfx("AxeSlash.wav", -8f, 3);
            else sfx(u.style == 1 ? "SwordSfx2.wav" : "SwordSfx1.wav", -10f, 3);
        }
    }

    // ===================================================================
    // SKILL JUGGERNAUT: aturan dan angkanya dari Juggernaut.java / JuggernautAxe.java (diskala, lihat blok ANGKA JAGOAN).
    // Kodenya ditulis ulang di sini karena Juggernaut dunia terikat ke Entity / GamePanel / tile; yang dipakai ulang langsung
    // dari dunia: gambar dan frame animasinya (JuggernautLook), sprite kapak, efek hantaman (JuggernautImpactFx), dan suaranya.
    // ===================================================================

    /** Juggernaut: urutan sama kayak update() di dunia: skill yang lagi jalan, lihat musuh (lompat), lempar kapak, baru mukul / jalan. */
    private void actJuggernaut(Unit u, Unit[] arr) {
        if (u.axeCd > 0 && !u.axeOut) u.axeCd--;   // cooldown baru jalan setelah kapaknya balik
        switch (u.skill) {
            case SK_CROUCH:
                u.moving = false;
                if (++u.skillTick >= JUMP_CROUCH_TICKS) { u.skill = SK_AIR; u.skillTick = 0; u.air = true; }
                return;
            case SK_AIR: {
                u.moving = false;
                double t = Math.min(1.0, ++u.skillTick / (double) u.jumpLen);
                u.x = u.fromX + (u.toX - u.fromX) * t;
                u.y = u.fromY + (u.toY - u.fromY) * t;
                u.lift = 4 * JUMP_HEIGHT * t * (1 - t);
                if (t >= 1) land(u, arr);
                return;
            }
            case SK_LAND:
                u.moving = false;
                if (++u.skillTick >= RECOVER_TICKS) { u.skill = SK_NONE; u.skillTick = 0; }
                return;
            case SK_THROW:
                u.moving = false;
                u.skillTick++;
                if (u.skillTick == THROW_RELEASE_TICK) releaseAxe(u);
                if (u.skillTick > THROW_FRAME_TICKS * THROW_FRAMES) { u.skill = SK_NONE; u.skillTick = 0; }
                return;
            default:
                break;
        }
        lookForEnemy(u);
        if (u.skill == SK_CROUCH) return;   // barusan mulai lompat
        if (u.atkTimer < 0 && u.target != null && !u.target.dead && tryThrow(u, arr)) return;
        actKnight(u, arr);
    }

    /**
     * Sama kayak lookForEnemy() di dunia: musuh terdekat yang kelihatan (jarak pandang SIGHT). Musuh PERTAMA yang kelihatan =
     * lompat ke sana. Setelah CALM_TICKS (3 detik) nggak ada musuh kelihatan, siaga lagi dan boleh lompat lagi.
     */
    private void lookForEnemy(Unit u) {
        Unit seen = u.target;
        if (seen != null && !seen.dead && Math.hypot(seen.x - u.x, seen.y - u.y) <= SIGHT) {
            u.calm = 0;
            if (!u.alerted) {
                u.alerted = true;
                startJump(u, seen);
            }
            return;
        }
        if (u.alerted && ++u.calm >= CALM_TICKS) u.alerted = false;
    }

    /** Lompat ke musuh dan mendarat LAND_DIST dari dia, di sisi yang menghadap Juggernaut. Kalau sudah di depan hidung: nggak lompat. */
    private void startJump(Unit u, Unit e) {
        double dx = e.x - u.x, dy = e.y - u.y, d = Math.hypot(dx, dy);
        if (d < JUMP_MIN_DIST) return;
        double k = (d - LAND_DIST) / d;
        u.fromX = u.x;
        u.fromY = u.y;
        u.toX = Math.max(playL + 14, Math.min(playR - 14, u.x + dx * k));
        u.toY = Math.max(playT + 22, Math.min(playB - 14, u.y + dy * k));
        u.jumpLen = 20 + (int) (Math.hypot(u.toX - u.x, u.toY - u.y) / TILE * 2);
        u.skill = SK_CROUCH;
        u.skillTick = 0;
        u.atkTimer = -1;
        u.moving = false;
        face(u, dx, dy);
    }

    /** Mendarat: JUMP_DAMAGE (diskala) ke semua musuh dalam radius hantaman, rata, tanpa knockback; layar bergetar. */
    private void land(Unit u, Unit[] arr) {
        u.x = u.toX;
        u.y = u.toY;
        u.air = false;
        u.lift = 0;
        u.skill = SK_LAND;
        u.skillTick = 0;
        impact.start((int) Math.round(u.x), (int) Math.round(u.y));
        shakeTicks = SHAKE_TICKS;
        gp.playSE("GolemSmash.wav", -2f);
        for (Unit o : arr) {
            if (o.dead || o.side == u.side) continue;
            if (Math.hypot(o.x - u.x, o.y - u.y) <= SLAM_RADIUS) hit(o, u.x, u.y, SLAM_DMG, 0);
        }
    }

    private int countNear(Unit u, Unit[] arr, double radius) {
        int n = 0;
        for (Unit o : arr) {
            if (o.dead || o.side == u.side || o.air) continue;
            if (Math.hypot(o.x - u.x, o.y - u.y) <= radius) n++;
        }
        return n;
    }

    /**
     * Sama kayak tryStartThrow() di dunia: lempar kalau (a) musuh terdekat di luar jangkauan pukul DAN lebih jauh dari AXE_FAR,
     * atau (b) dikepung LEBIH dari SURROUND_COUNT musuh. Syaratnya kapak ada di tangan (nggak lagi terbang dan cooldown habis).
     */
    private boolean tryThrow(Unit u, Unit[] arr) {
        if (u.axeCd > 0 || u.axeOut) return false;
        Unit t = u.target;
        double d = Math.hypot(t.x - u.x, t.y - u.y);
        boolean surrounded = countNear(u, arr, SURROUND_RADIUS) > SURROUND_COUNT;
        boolean tooFar = d > u.reach && d >= AXE_FAR;
        if (!surrounded && !tooFar) return false;
        if (surrounded) { aimAtCrowd(u, arr); u.throwAim = null; }
        else { aimAt(u, t); u.throwAim = t; }
        u.skill = SK_THROW;
        u.skillTick = 1;
        u.atkTimer = -1;
        u.moving = false;
        face(u, u.throwDX, u.throwDY);
        return true;
    }

    /** Bidik tengah badan musuh. Jaraknya musuh + 2 tile supaya kapak menembus, dibatasi AXE_MIN_RANGE..AXE_MAX_RANGE. */
    private void aimAt(Unit u, Unit t) {
        double dx = t.x - u.x, dy = t.y - u.y, len = Math.hypot(dx, dy);
        if (len < 1) { dx = u.dir == 2 ? -1 : u.dir == 3 ? 1 : 0; dy = u.dir == 0 ? 1 : u.dir == 1 ? -1 : 0; len = 1; }
        u.throwDX = dx / len;
        u.throwDY = dy / len;
        u.throwRange = Math.max(AXE_MIN_RANGE, Math.min(AXE_MAX_RANGE, len + 2 * TILE));
    }

    /** Waktu dikepung: coba arah ke tiap musuh dekat, pilih koridor kapak yang menyapu musuh terbanyak. */
    private void aimAtCrowd(Unit u, Unit[] arr) {
        double half = AXE_HIT_R - BODY;   // setengah lebar koridor = HIT_TILES
        double bestScore = -1, bx = 0, by = 0;
        for (Unit c : arr) {
            if (c.dead || c.side == u.side) continue;
            double dx = c.x - u.x, dy = c.y - u.y, len = Math.hypot(dx, dy);
            if (len < 1 || len > AXE_CROWD_RANGE) continue;
            dx /= len;
            dy /= len;
            int hits = 0;
            for (Unit e : arr) {
                if (e.dead || e.side == u.side) continue;
                double ex = e.x - u.x, ey = e.y - u.y;
                double along = ex * dx + ey * dy, side = Math.abs(ey * dx - ex * dy);
                if (along >= -TILE / 2 && along <= AXE_CROWD_RANGE && side <= half) hits++;
            }
            double score = hits - len / (AXE_CROWD_RANGE * 100);   // sama banyak: pilih yang lebih dekat
            if (score > bestScore) { bestScore = score; bx = dx; by = dy; }
        }
        if (bestScore < 0) { aimAt(u, u.target); return; }
        u.throwDX = bx;
        u.throwDY = by;
        u.throwRange = AXE_CROWD_RANGE;
    }

    private void releaseAxe(Unit u) {
        if (u.throwAim != null && !u.throwAim.dead) { aimAt(u, u.throwAim); face(u, u.throwDX, u.throwDY); }   // bidik ulang: musuhnya sudah bergerak
        axes.add(new Axe(u, u.x + u.throwDX * TILE * 0.4, u.y + u.throwDY * TILE * 0.4, u.throwDX, u.throwDY, u.throwRange));
        u.axeOut = true;
        gp.playSE("ribhavagrawal-woosh-230554.wav", -3f);
    }

    /** Terbang kapak, sama kayak JuggernautAxe.update(): melesat makin pelan sampai ujung jangkauan, berbalik, lalu makin cepat sampai tertangkap. */
    private void updateAxes(Unit[] arr) {
        for (Axe a : axes) {
            Unit o = a.owner;
            if (o.dead) { axes.remove(a); continue; }
            a.age++;
            a.angle += AXE_SPIN;
            a.trail[a.trailHead][0] = a.x;
            a.trail[a.trailHead][1] = a.y;
            a.trail[a.trailHead][2] = a.angle;
            a.trailHead = (a.trailHead + 1) % a.trail.length;
            a.trailLen = Math.min(a.trail.length, a.trailLen + 1);
            if (a.age > AXE_MAX_TICKS) { axes.remove(a); o.axeOut = false; o.axeCd = AXE_COOLDOWN; continue; }

            if (!a.back) {
                double p = Math.min(1.0, a.travelled / a.range);
                double sp = AXE_TURN_SPEED + (AXE_OUT_SPEED - AXE_TURN_SPEED) * Math.pow(1 - p, 1.2);
                double nx = a.x + a.dx * sp, ny = a.y + a.dy * sp;
                if (a.travelled > TILE && (nx < playL || nx > playR || ny < playT || ny > playB)) {
                    a.back = true;                          // nabrak tembok arena: langsung balik
                    a.speed = AXE_BACK_START;
                } else {
                    a.x = nx;
                    a.y = ny;
                    a.travelled += sp;
                    if (a.travelled >= a.range) { a.back = true; a.speed = AXE_BACK_START; }
                }
            } else {
                double hx = o.x - a.x, hy = o.y - a.y, d = Math.hypot(hx, hy);
                if (d <= AXE_CATCH) {                       // tertangkap: cooldown mulai jalan
                    axes.remove(a);
                    o.axeOut = false;
                    o.axeCd = AXE_COOLDOWN;
                    gp.playSE("AxeSlash.wav", -6f);
                    continue;
                }
                double step = Math.min(a.speed, d);
                a.x += hx / d * step;
                a.y += hy / d * step;
                a.speed = Math.min(AXE_BACK_MAX, a.speed + AXE_BACK_ACCEL);
            }

            Set<Integer> done = a.back ? a.hitBack : a.hitOut;
            boolean any = false;
            for (Unit e : arr) {   // sapuan: tiap musuh kena maksimal sekali di jalan pergi dan sekali di jalan pulang
                if (e.dead || e.side == o.side || e.air || done.contains(e.id)) continue;
                if (Math.hypot(e.x - a.x, e.y - a.y) > AXE_HIT_R) continue;
                done.add(e.id);
                // terpental menjauhi Juggernaut (60%) dan menjauhi kapak (40%), sama kayak startPush() di dunia
                double ax = e.x - o.x, ay = e.y - o.y, bx = e.x - a.x, by = e.y - a.y;
                double al = Math.hypot(ax, ay), bl = Math.hypot(bx, by), ux = 0, uy = 0;
                if (al > 1e-3) { ux += ax / al * 0.6; uy += ay / al * 0.6; }
                if (bl > 1e-3) { ux += bx / bl * 0.4; uy += by / bl * 0.4; }
                double n = Math.hypot(ux, uy);
                if (n < 1e-3) { ux = a.dx; uy = a.dy; n = 1; }
                hit(e, e.x - ux / n, e.y - uy / n, AXE_DMG, AXE_KNOCK);
                any = true;
            }
            if (any) sfx("AxeSlash.wav", -8f, 3);
        }
    }

    private void actWizard(Unit u, Unit[] arr) {
        if (u.atkTimer >= 0) {   // lagi ngecas
            u.atkTimer++;
            u.moving = false;
            if (!u.hitDone && u.atkTimer >= WIZARD_RELEASE_TICK) {
                u.hitDone = true;
                launch(u);
            }
            if (u.atkTimer >= WIZARD_CAST_TICKS) {
                u.atkTimer = -1;
                u.cooldown = WIZARD_COOLDOWN + rnd.nextInt(20);
            }
            return;
        }
        if (u.cooldown > 0) u.cooldown--;
        Unit t = u.target;
        if (t == null) { u.moving = false; return; }
        double dx = t.x - u.x, dy = t.y - u.y, d = Math.hypot(dx, dy);
        if (d < 0.001) d = 0.001;
        face(u, dx, dy);
        if (d <= WIZARD_RANGE && u.cooldown <= 0) {
            u.atkTimer = 0;
            u.hitDone = false;
            u.moving = false;
            return;
        }
        if (d < WIZARD_FLEE) {
            walk(u, -dx / d, -dy / d, WIZARD_SPEED);          // mundur
        } else if (d > WIZARD_RANGE - 20) {
            walk(u, dx / d, dy / d, WIZARD_SPEED);            // maju sampai kena jangkauan
        } else {
            u.moving = false;
        }
    }

    private void launch(Unit u) {
        Unit t = u.target;
        if (t == null || t.dead) return;
        double sx = u.x, sy = u.y - 22;
        double tx = t.x, ty = t.y - 14;
        double dx = tx - sx, dy = ty - sy, d = Math.hypot(dx, dy);
        if (d < 1) d = 1;
        fireballs.add(new Fireball(u.side, sx, sy, dx / d * FIRE_SPEED, dy / d * FIRE_SPEED, d + 40));
        sfx("FireWhoosh.wav", -9f, 6);
    }

    private void updateFireballs(Unit[] arr) {
        for (Fireball f : fireballs) {
            for (int i = f.hx.length - 1; i > 0; i--) { f.hx[i] = f.hx[i - 1]; f.hy[i] = f.hy[i - 1]; }
            f.hx[0] = f.x;
            f.hy[0] = f.y;
            f.x += f.dx;
            f.y += f.dy;
            f.traveled += FIRE_SPEED;
            boolean boom = f.traveled >= f.maxDist || f.x < playL || f.x > playR || f.y < playT - 30 || f.y > playB;
            if (!boom) {
                for (Unit u : arr) {
                    if (u.dead || u.air || u.side == f.side) continue;
                    double dx = f.x - u.x, dy = f.y - (u.y - 14);
                    if (dx * dx + dy * dy < FIRE_HIT_RADIUS * FIRE_HIT_RADIUS) { boom = true; break; }
                }
            }
            if (boom) {
                explode(f, arr);
                fireballs.remove(f);
            }
        }
    }

    private void explode(Fireball f, Unit[] arr) {
        blasts.add(new Blast(f.x, f.y, f.side));
        for (Unit u : arr) {
            if (u.dead || u.side == f.side) continue;
            double dx = f.x - u.x, dy = f.y - (u.y - 14), d = Math.hypot(dx, dy);
            if (d > BLAST_RADIUS) continue;
            int dmg = (int) Math.round(FIRE_DAMAGE * (1.0 - 0.5 * d / BLAST_RADIUS));
            hit(u, f.x, f.y + 14, dmg, 2.6);
        }
        sfx("FireExplosion.wav", -6f, 8);
    }

    /** Kena serangan: kurangi HP, kilat putih, terpental menjauhi sumber. HP habis = mati. */
    private void hit(Unit victim, double fromX, double fromY, int dmg, double push) {
        if (victim.dead || victim.air) return;   // yang lagi di udara (lompat) nggak bisa dipukul
        double mul = victim.dmgTaken;            // Juggernaut: damage masuk -30%
        if (victim.kind == WarSprites.JUGGERNAUT) {   // rage: makin tipis HP makin kebal, sama kayak di dunia
            if (victim.hp * 2 < victim.maxHp) mul = RAGE_HALF_TAKEN;
            if (victim.hp * 5 < victim.maxHp) mul = RAGE_LOW_TAKEN;
        }
        if (mul != 1.0) dmg = Math.max(1, (int) Math.round(dmg * mul));
        victim.hp -= dmg;
        victim.hitFlash = 4;
        double dx = victim.x - fromX, dy = victim.y - fromY, d = Math.hypot(dx, dy);
        if (d > 0.01 && victim.atkTimer < 0) {   // yang lagi mengayun / ngecas nggak terpental
            victim.vx += dx / d * push;
            victim.vy += dy / d * push;
        }
        if (victim.hp <= 0) {
            victim.hp = 0;
            victim.dead = true;
            victim.deadTimer = 0;
            victim.atkTimer = -1;
            victim.skill = SK_NONE;
            victim.air = false;
            victim.lift = 0;
            victim.moving = false;
            victim.vx = victim.vy = 0;
        }
    }

    private void separate(Unit[] arr) {
        int n = arr.length;
        for (int i = 0; i < n; i++) {
            Unit a = arr[i];
            if (a.dead) continue;
            for (int j = i + 1; j < n; j++) {
                Unit b = arr[j];
                if (b.dead || a.air || b.air) continue;   // yang lagi melompat nggak ikut tolak-menolak
                double dx = b.x - a.x, dy = b.y - a.y, d2 = dx * dx + dy * dy;
                if (d2 >= SEP * SEP) continue;
                double d = Math.sqrt(d2);
                if (d < 0.01) { dx = rnd.nextDouble() - 0.5; dy = rnd.nextDouble() - 0.5; d = Math.hypot(dx, dy); if (d < 0.01) { dx = 1; dy = 0; d = 1; } }
                double push = (SEP - d) * 0.3;
                double nx = dx / d, ny = dy / d;
                a.x -= nx * push;
                a.y -= ny * push;
                b.x += nx * push;
                b.y += ny * push;
            }
        }
    }

    private void clamp(Unit u) {
        double r = SEP / 2;
        if (u.x < playL + r) u.x = playL + r;
        if (u.x > playR - r) u.x = playR - r;
        if (u.y < playT + r + 8) u.y = playT + r + 8;
        if (u.y > playB - r) u.y = playB - r;
    }

    /** Bunyi dengan batas laju supaya 100 unit nggak bikin berisik / berat. */
    private void sfx(String file, float volume, int gapTicks) {
        if (sfxCd > 0) return;
        sfxCd = gapTicks;
        gp.playSE(file, volume);
    }

    // ===================================================================
    // INPUT MOUSE
    // ===================================================================

    /** Klik: dialog / hasil menelan semua klik selama perang aktif. Return true kalau klik sudah ditangani. */
    public boolean handleMousePressed(MouseEvent e) {
        if (phase == Phase.OFF) return false;
        if (e.getButton() != MouseEvent.BUTTON1 || inputLock > 0) return true;
        Rectangle[] btn = buttons();
        if (btn == null) return true;
        if (btn[0].contains(e.getX(), e.getY())) { inputLock = INPUT_LOCK; onYes(); }
        else if (btn.length > 1 && btn[1].contains(e.getX(), e.getY())) { inputLock = INPUT_LOCK; onNo(); }
        return true;
    }

    public boolean handleMouseMoved(MouseEvent e) {
        mouseX = e.getX();
        mouseY = e.getY();
        return phase != Phase.OFF;
    }

    // ===================================================================
    // GAMBAR
    // ===================================================================

    private int modalLines() {
        switch (phase) {
            case CONFIRM:      return 6;
            case STOP_CONFIRM: return 2;
            case RESULT:       return 3;
            default:           return 0;
        }
    }

    private Rectangle modalRect() {
        int pw = 480, ph = 96 + modalLines() * 22 + 64;
        return new Rectangle((W - pw) / 2, (H - ph) / 2, pw, ph);
    }

    /** Tombol dialog yang lagi tampil: [0] = ya / setuju / lanjut, [1] = tidak (kalau ada). null = nggak ada dialog. */
    private Rectangle[] buttons() {
        if (modalLines() == 0) return null;
        Rectangle p = modalRect();
        int bw = 190, bh = 38, y = p.y + p.height - bh - 18;
        if (phase == Phase.RESULT) return new Rectangle[] { new Rectangle(p.x + (p.width - bw) / 2, y, bw, bh) };
        int gap = 24;
        int x0 = p.x + (p.width - (bw * 2 + gap)) / 2;
        return new Rectangle[] { new Rectangle(x0, y, bw, bh), new Rectangle(x0 + bw + gap, y, bw, bh) };
    }

    public void draw(Graphics2D g2) {
        if (phase == Phase.OFF) return;
        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        Object oldTA = g2.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (phase == Phase.CONFIRM) {
            g2.setColor(new Color(0, 0, 0, 150));
            g2.fillRect(0, 0, W, H);
            drawModal(g2, "PERANG DUA KERAJAAN", COL_ACCENT, new String[] {
                    "Kerajaan Baik melawan Kerajaan Musuh di arena.",
                    "Tiap pasukan: " + TEAM_SIZE + " prajurit (" + KNIGHTS_PER_TEAM + " swordsman & shield man + " + WIZARDS_PER_TEAM + " mage) + 1 jagoan.",
                    "Juggernaut (Baik) vs Panglima Merah (Musuh).",
                    "Kamu menonton; dunia berhenti sampai perang selesai.",
                    "",
                    "Mulai perang sekarang?" },
                    "Mulai Perang [Enter]", "Batal [Esc]");
        } else {
            AffineTransform shakeTx = g2.getTransform();
            if (shakeTicks > 0) {   // hantaman Juggernaut: arena bergetar (HUD dan tulisan tetap diam)
                float amp = SHAKE_AMP * shakeTicks / SHAKE_TICKS;
                g2.setColor(new Color(26, 22, 20));
                g2.fillRect(0, 0, W, H);
                g2.translate(Math.round(Math.sin(visualTick * 2.9) * amp), Math.round(Math.cos(visualTick * 4.3) * amp * 0.8));
            }
            drawArena(g2);
            g2.setTransform(shakeTx);
            drawHud(g2);
            drawOverlays(g2);
        }

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA != null ? oldAA : RenderingHints.VALUE_ANTIALIAS_DEFAULT);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, oldTA != null ? oldTA : RenderingHints.VALUE_TEXT_ANTIALIAS_DEFAULT);
    }

    // ---- lantai arena (digambar sekali, di-cache)

    private void buildFloor() {
        floor = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = floor.createGraphics();
        Random r = new Random(7);

        // latar luar
        g.setColor(new Color(26, 22, 20));
        g.fillRect(0, 0, W, H);

        // tembok batu: bingkai di sekeliling lapangan
        int wl = playL - 14, wt = playT - 14, wr = playR + 14, wb = playB + 14;
        g.setColor(new Color(96, 88, 82));
        g.fillRect(wl, wt, wr - wl, wb - wt);
        g.setColor(new Color(62, 56, 52));
        for (int y = wt; y < wb; y += 7) g.drawLine(wl, y, wr, y);
        for (int row = 0, y = wt; y < wb; y += 7, row++)
            for (int x = wl + (row % 2) * 9; x < wr; x += 18) g.drawLine(x, y, x, y + 6);
        g.setColor(new Color(130, 120, 112));
        g.drawRect(wl, wt, wr - wl - 1, wb - wt - 1);

        // lantai pasir: papan catur halus + bintik
        for (int y = playT, row = 0; y < playB; y += 32, row++) {
            for (int x = playL, col = 0; x < playR; x += 32, col++) {
                boolean alt = ((row + col) & 1) == 0;
                g.setColor(alt ? new Color(196, 170, 120) : new Color(186, 160, 112));
                g.fillRect(x, y, Math.min(32, playR - x), Math.min(32, playB - y));
            }
        }
        for (int i = 0; i < 700; i++) {
            int x = playL + r.nextInt(playR - playL), y = playT + r.nextInt(playB - playT);
            g.setColor(r.nextBoolean() ? new Color(160, 134, 92, 110) : new Color(214, 190, 142, 110));
            g.fillRect(x, y, 2, 2);
        }

        // zona pasukan: biru di kiri, merah di kanan
        g.setColor(new Color(70, 120, 235, 46));
        g.fillRect(playL, playT, 150, playB - playT);
        g.setColor(new Color(230, 70, 60, 46));
        g.fillRect(playR - 150, playT, 150, playB - playT);

        // garis tengah putus-putus
        g.setColor(new Color(120, 96, 60, 150));
        for (int y = playT + 6; y < playB - 6; y += 18) g.fillRect(W / 2 - 1, y, 3, 10);

        // spanduk di tembok atas
        int[] bx = { 70, 150, W - 70, W - 150 };
        for (int i = 0; i < bx.length; i++) {
            Color c = i < 2 ? GOOD : EVIL;
            int x = bx[i] - 9, y = wt - 2;
            g.setColor(c.darker());
            g.fillPolygon(new int[] { x, x + 18, x + 18, x + 9, x }, new int[] { y, y, y + 26, y + 20, y + 26 }, 5);
            g.setColor(c);
            g.fillPolygon(new int[] { x + 2, x + 16, x + 16, x + 9, x + 2 }, new int[] { y, y, y + 22, y + 17, y + 22 }, 5);
            g.setColor(new Color(233, 190, 69));
            g.fillRect(x, y - 3, 18, 3);
        }

        // tiang sudut (apinya digambar dinamis di drawArena)
        int[][] corners = { { wl, wt }, { wr, wt }, { wl, wb }, { wr, wb } };
        for (int[] c : corners) {
            g.setColor(new Color(70, 64, 60));
            g.fillRect(c[0] - 9, c[1] - 9, 18, 18);
            g.setColor(new Color(140, 130, 120));
            g.drawRect(c[0] - 9, c[1] - 9, 17, 17);
        }
        g.dispose();
    }

    private void drawArena(Graphics2D g2) {
        if (floor == null) buildFloor();
        g2.drawImage(floor, 0, 0, null);

        // api obor di empat sudut
        int wl = playL - 14, wt = playT - 14, wr = playR + 14, wb = playB + 14;
        int[][] corners = { { wl, wt }, { wr, wt }, { wl, wb }, { wr, wb } };
        for (int i = 0; i < corners.length; i++) {
            double flick = 0.5 + 0.5 * Math.sin(visualTick * 0.35 + i * 1.7);
            int fx = corners[i][0], fy = corners[i][1] - 8;
            g2.setColor(new Color(255, 120, 30, 200));
            g2.fillOval(fx - 5, fy - 9 - (int) (flick * 4), 10, 14 + (int) (flick * 4));
            g2.setColor(new Color(255, 215, 110, 230));
            g2.fillOval(fx - 3, fy - 5 - (int) (flick * 3), 6, 8 + (int) (flick * 3));
        }

        if (impact.active())   // retakan tanah + gelombang kejut dari lompat Juggernaut (di bawah semua karakter)
            impact.drawGround(g2, impact.x(), impact.y(), (int) FX_TILE, SLAM_RADIUS / FX_TILE);

        Unit[] arr = units;
        // jasad dulu (di bawah), lalu yang hidup diurutkan dari atas ke bawah
        for (Unit u : arr) if (u.dead && u.deadTimer < DEAD_LIE_TICKS + DEAD_FADE_TICKS) drawUnit(g2, u);
        List<Unit> alive = new ArrayList<>(arr.length);
        for (Unit u : arr) if (!u.dead) alive.add(u);
        alive.sort(Comparator.comparingDouble(u -> u.y));
        for (Unit u : alive) drawUnit(g2, u);

        if (impact.active()) impact.drawAir(g2, impact.x(), impact.y(), (int) FX_TILE);   // kilatan, debu, batu
        for (Axe a : axes) drawAxe(g2, a);
        for (Blast b : blasts) drawBlast(g2, b);
        for (Fireball f : fireballs) drawFireball(g2, f);
    }

    /** Kapak lempar: sprite kapak Juggernaut yang berputar, dengan bayangan putaran, bayangan di tanah, dan busur angin. */
    private void drawAxe(Graphics2D g2, Axe a) {
        BufferedImage img = WarSprites.axe();
        double scale = (UNIT_SIZE * JUG_SCALE) / 192.0 * AXE_SCALE;
        int lift = (int) Math.round(AXE_LIFT);
        Composite old = g2.getComposite();
        AffineTransform oldTx = g2.getTransform();
        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        g2.setColor(new Color(0, 0, 0, 90));   // bayangan di tanah
        g2.fillOval((int) a.x - 10, (int) a.y - 3, 20, 7);

        for (int i = 0; i < a.trailLen - 1; i++) {   // bayangan putaran di belakang kapak
            double[] t = a.trail[Math.floorMod(a.trailHead - a.trailLen + i, a.trail.length)];
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.10f + 0.22f * (i + 1) / a.trailLen));
            drawRotated(g2, img, t[0], t[1] - lift, t[2], scale);
        }
        g2.setComposite(old);
        drawRotated(g2, img, a.x, a.y - lift, a.angle, scale);
        if (oldHint != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);

        g2.setTransform(oldTx);   // busur angin berputar di sekeliling kapak
        g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 3; i++) {
            int r = 14 + i * 6;
            int start = (int) Math.toDegrees(a.angle * 0.6) + i * 120;
            g2.setColor(new Color(210, 235, 255, 150 - i * 40));
            g2.drawArc((int) a.x - r, (int) a.y - lift - r, r * 2, r * 2, start, 70);
        }
        g2.setComposite(old);
    }

    private void drawRotated(Graphics2D g2, BufferedImage img, double cx, double cy, double rot, double scale) {
        AffineTransform at = new AffineTransform();
        at.translate(cx, cy);
        at.rotate(rot);
        at.scale(scale, scale);
        at.translate(-img.getWidth() / 2.0, -img.getHeight() / 2.0);
        g2.drawImage(img, at, null);
    }

    private void drawUnit(Graphics2D g2, Unit u) {
        int S = UNIT_SIZE;
        int sw = S, sh = S;          // ukuran gambar (jagoan lebih besar)
        double feet = FEET_FRAC;
        if (u.kind == WarSprites.JUGGERNAUT) {          // sama kayak Juggernaut di dunia (frame 192x192)
            sh = (int) Math.round(S * JUG_SCALE);
            sw = sh;                                     // frame-nya persegi, kaki di y = 156 dari 192
            feet = 156 / 192.0;
        }
        int cx = (int) Math.round(u.x);
        int fy = (int) Math.round(u.y);
        int lift = (int) Math.round(u.lift);   // tinggi lompatan (cuma Juggernaut)
        if (u.skill == SK_LAND) {              // habis mendarat: badan gepeng sebentar
            float squash = Math.max(0, (RECOVER_TICKS - u.skillTick) - (RECOVER_TICKS - 8)) / 8f;
            sw += (int) (sw * 0.16f * squash);
            sh -= (int) (sh * 0.12f * squash);
        }
        int dx = cx - sw / 2, dy = fy - (int) Math.round(sh * feet) - lift;

        Composite oldComp = g2.getComposite();
        AffineTransform oldTx = g2.getTransform();
        float alpha = 1f;
        if (u.dead) alpha = Math.max(0f, Math.min(1f, 1f - (u.deadTimer - DEAD_LIE_TICKS) / (float) DEAD_FADE_TICKS));
        if (alpha <= 0f) return;

        // bayangan + cincin warna pasukan di kaki
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f * alpha));
        g2.setColor(Color.BLACK);
        int shw = (u.hero ? 32 : 22) - lift / 4;   // bayangan mengecil waktu di udara
        g2.fillOval(cx - shw / 2, fy - 4, shw, 8);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f * alpha));
        g2.setColor(u.side == 0 ? GOOD : EVIL);
        g2.setStroke(new BasicStroke(1.6f));
        g2.drawOval(cx - shw / 2 + 1, fy - 4, shw - 2, 8);

        BufferedImage img, blade = null;
        if (u.dead) {
            if (!u.hero) {
                img = WarSprites.dead(u.kind, u.dir, u.deadTimer / 8);
            } else {   // jagoan nggak punya frame mati: rebah ke samping
                img = WarSprites.idle(u.kind, u.dir);
                double ang = Math.toRadians((u.side == 0 ? 82 : -82) * Math.min(1.0, u.deadTimer / 8.0));
                g2.rotate(ang, cx, fy);
            }
        } else if (u.skill == SK_CROUCH || u.skill == SK_LAND) {
            img = WarSprites.jump(u.kind, u.dir, 0);   // jongkok: ancang-ancang / habis mendarat
        } else if (u.skill == SK_AIR) {
            img = WarSprites.jump(u.kind, u.dir, (double) u.skillTick / u.jumpLen < 0.85 ? 1 : 0);   // di udara, lalu siap mendarat
        } else if (u.skill == SK_THROW) {
            img = WarSprites.attack(u.kind, u.dir, 0, Math.min(THROW_FRAMES - 1, (u.skillTick - 1) / THROW_FRAME_TICKS));   // ayunan lempar
        } else if (u.atkTimer >= 0) {
            int f = u.kind == WarSprites.JUGGERNAUT ? Math.min(WarSprites.JUGGERNAUT_ATTACK_FRAMES - 1, u.atkTimer / JUG_TICKS_PER_FRAME)
                  : u.wizard ? Math.min(3, u.atkTimer / 4) : Math.min(3, u.atkTimer / 5);
            img = WarSprites.attack(u.kind, u.dir, u.style, f);
            blade = WarSprites.blade(u.kind, u.dir, u.style, f);
        } else if (u.moving) {
            img = u.kind == WarSprites.JUGGERNAUT ? WarSprites.juggernautRun(u.dir, u.animTick / 4)
                    : WarSprites.walk(u.kind, u.dir, u.animTick / 7);
        } else {
            img = WarSprites.idle(u.kind, u.dir);
        }
        if (u.kind == WarSprites.JUGGERNAUT && !u.dead) {   // rage: mata merah (HP < 50%), mata berapi (HP < 20%)
            int eye = u.hp * 5 < u.maxHp ? 2 : u.hp * 2 < u.maxHp ? 1 : 0;
            img = WarSprites.juggernautEyes(img, eye, u.animTick / 5);
        }
        if (u.hitFlash > 0 && !u.dead) img = WarSprites.white(img);

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        Object hint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        if (u.kind == WarSprites.JUGGERNAUT)             // sprite detail diperkecil: pakai bilinear biar nggak pecah
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(img, dx, dy, sw, sh, null);
        if (hint != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint);
        if (blade != null) g2.drawImage(blade, dx, dy, sw, sh, null);
        g2.setTransform(oldTx);
        g2.setComposite(oldComp);

        if (!u.dead && (u.hero || u.hp < u.maxHp)) {   // bar HP muncul kalau sudah pernah kena (jagoan: selalu)
            int bw = u.hero ? 44 : 24, bh = u.hero ? 5 : 3, bx = cx - bw / 2, by = dy + 2;
            g2.setColor(new Color(20, 20, 20, 200));
            g2.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
            g2.setColor(u.side == 0 ? GOOD : EVIL);
            g2.fillRect(bx, by, Math.max(1, (int) Math.round((double) u.hp / u.maxHp * bw)), bh);
            if (u.hero) {   // nama jagoan di atas bar HP
                String nm = u.side == 0 ? "Juggernaut" : "Panglima Merah";
                g2.setFont(FONT_SMALL);
                FontMetrics fm = g2.getFontMetrics();
                int tx = cx - fm.stringWidth(nm) / 2, ty = by - 4;
                g2.setColor(new Color(0, 0, 0, 180));
                g2.drawString(nm, tx + 1, ty + 1);
                g2.setColor(COL_ACCENT);
                g2.drawString(nm, tx, ty);
            }
        }
    }

    private void drawFireball(Graphics2D g2, Fireball f) {
        boolean good = f.side == 0;
        Color outer = good ? new Color(70, 150, 255) : new Color(255, 120, 25);
        Color core = good ? new Color(225, 245, 255) : new Color(255, 230, 120);
        Composite old = g2.getComposite();
        for (int i = f.hx.length - 1; i >= 0; i--) {   // ekor
            float a = 0.35f * (1f - i / (float) f.hx.length);
            int r = 6 - i / 2;
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, a)));
            g2.setColor(outer);
            g2.fillOval((int) (f.hx[i] - r), (int) (f.hy[i] - r), r * 2, r * 2);
        }
        g2.setComposite(old);
        int gr = 15;
        g2.setPaint(new RadialGradientPaint((float) f.x, (float) f.y, gr, new float[] { 0f, 1f },
                new Color[] { new Color(outer.getRed(), outer.getGreen(), outer.getBlue(), 170),
                              new Color(outer.getRed(), outer.getGreen(), outer.getBlue(), 0) }));
        g2.fillOval((int) f.x - gr, (int) f.y - gr, gr * 2, gr * 2);
        g2.setColor(outer);
        g2.fillOval((int) f.x - 6, (int) f.y - 6, 12, 12);
        g2.setColor(core);
        g2.fillOval((int) f.x - 3, (int) f.y - 3, 6, 6);
    }

    private void drawBlast(Graphics2D g2, Blast b) {
        boolean good = b.side == 0;
        float t = b.age / (float) BLAST_TICKS;
        int cr = good ? 70 : 255, cg = good ? 150 : 130, cb = good ? 255 : 30;
        int r = (int) (8 + (BLAST_RADIUS - 8) * Math.min(1f, t * 1.4f));
        if (t < 0.4f) {   // kilat di pusat
            int fr = (int) (BLAST_RADIUS * 0.8f);
            g2.setPaint(new RadialGradientPaint((float) b.x, (float) b.y, fr, new float[] { 0f, 1f },
                    new Color[] { new Color(255, 245, 210, (int) (200 * (1f - t / 0.4f))), new Color(cr, cg, cb, 0) }));
            g2.fillOval((int) b.x - fr, (int) b.y - fr, fr * 2, fr * 2);
        }
        int a = (int) (200 * (1f - t));
        g2.setStroke(new BasicStroke(3.5f * (1f - t) + 1f));
        g2.setColor(new Color(cr, cg, cb, Math.max(0, a)));
        g2.drawOval((int) b.x - r, (int) b.y - r, r * 2, r * 2);
        g2.setColor(new Color(cr, cg, cb, Math.max(0, a / 4)));
        g2.fillOval((int) b.x - r, (int) b.y - r, r * 2, r * 2);
    }

    private void drawHud(Graphics2D g2) {
        g2.setColor(new Color(24, 18, 14));
        g2.fillRect(0, 0, W, HUD_H);
        g2.setColor(COL_ACCENT);
        g2.fillRect(0, HUD_H - 3, W, 3);

        drawTeamHud(g2, 16, false, "KERAJAAN BAIK", GOOD, goodHp, goodMaxHp, goodKnights, goodWizards, goodHeroes, goodAlive);
        drawTeamHud(g2, W - 16, true, "KERAJAAN MUSUH", EVIL, evilHp, evilMaxHp, evilKnights, evilWizards, evilHeroes, evilAlive);

        g2.setFont(FONT_HUD);
        g2.setColor(COL_ACCENT);
        drawCentered(g2, "PERANG", W / 2, 20);
        int sec = battleTick / 40;
        g2.setColor(COL_TEXT);
        drawCentered(g2, String.format("%02d:%02d%s", sec / 60, sec % 60, fast ? " >>>" : ""), W / 2, 36);
        g2.setFont(FONT_SMALL);
        g2.setColor(COL_TEXT_DIM);
        drawCentered(g2, "[SPASI] ngebut  [ESC] stop", W / 2, 52);
    }

    private void drawTeamHud(Graphics2D g2, int edge, boolean rightAligned, String name, Color col,
                             int hp, int maxHp, int knights, int wizards, int heroes, int alive) {
        int bw = 270, bh = 12, x = rightAligned ? edge - bw : edge;
        g2.setFont(FONT_HUD);
        g2.setColor(col);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(name, rightAligned ? edge - fm.stringWidth(name) : edge, 18);
        g2.setColor(new Color(20, 15, 10));
        g2.fillRect(x, 24, bw, bh);
        int fill = (int) Math.round((double) hp / Math.max(1, maxHp) * bw);
        g2.setColor(col);
        int fx = rightAligned ? x + bw - fill : x;
        g2.fillRect(fx, 24, fill, bh);
        g2.setColor(new Color(255, 255, 255, 60));
        g2.fillRect(fx, 24, fill, 4);
        g2.setColor(COL_BORDER);
        g2.drawRect(x, 24, bw, bh);
        g2.setFont(FONT_SMALL);
        g2.setColor(COL_TEXT);
        String info = "Hidup " + alive + "/" + TEAM_TOTAL + "  Prajurit " + knights + "  Mage " + wizards + "  Jagoan " + heroes;
        fm = g2.getFontMetrics();
        g2.drawString(info, rightAligned ? edge - fm.stringWidth(info) : edge, 52);
    }

    private void drawOverlays(Graphics2D g2) {
        if (phase == Phase.COUNTDOWN) {
            int n = (countdown + 39) / 40;
            g2.setFont(FONT_TITLE);
            g2.setColor(COL_TEXT);
            drawCentered(g2, "BERSIAP", W / 2, H / 2 - 60);
            drawBigText(g2, String.valueOf(Math.max(1, n)), H / 2 + 20, COL_ACCENT);
        } else if (phase == Phase.BATTLE && battleTick < FIGHT_BANNER_TICKS) {
            drawBigText(g2, "PERANG!", H / 2 + 20, new Color(255, 90, 60));
        } else if (phase == Phase.STOP_CONFIRM) {
            g2.setColor(new Color(0, 0, 0, 140));
            g2.fillRect(0, 0, W, H);
            drawModal(g2, "HENTIKAN PERANG?", COL_ACCENT, new String[] {
                    "Perang dibatalkan dan kamu kembali ke permainan.",
                    "Hasil pertempuran tidak disimpan." },
                    "Hentikan [Enter]", "Lanjutkan [Esc]");
        } else if (phase == Phase.RESULT) {
            g2.setColor(new Color(0, 0, 0, 130));
            g2.fillRect(0, 0, W, H);
            String title;
            Color tc;
            if (winner == 0) { title = "KERAJAAN BAIK MENANG!"; tc = GOOD; }
            else if (winner == 1) { title = "KERAJAAN MUSUH MENANG!"; tc = EVIL; }
            else { title = "PERANG BERAKHIR SERI"; tc = COL_ACCENT; }
            int sec = battleTick / 40;
            drawModal(g2, title, tc, new String[] {
                    "Sisa pasukan  Baik: " + goodAlive + "/" + TEAM_TOTAL + "   Musuh: " + evilAlive + "/" + TEAM_TOTAL,
                    "Lama perang: " + String.format("%02d:%02d", sec / 60, sec % 60),
                    winner == -1 ? "Kedua pasukan sama kuat." : "Perang selesai." },
                    "Kembali [Enter]", null);
        }
    }

    private void drawBigText(Graphics2D g2, String text, int baseline, Color c) {
        g2.setFont(FONT_BIG);
        FontMetrics fm = g2.getFontMetrics();
        int x = (W - fm.stringWidth(text)) / 2;
        g2.setColor(new Color(0, 0, 0, 180));
        g2.drawString(text, x + 4, baseline + 4);
        g2.setColor(c);
        g2.drawString(text, x, baseline);
    }

    private void drawCentered(Graphics2D g2, String text, int cx, int baseline) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }

    /** Panel dialog: judul, baris teks, dan satu / dua tombol (no = null: cuma satu tombol). */
    private void drawModal(Graphics2D g2, String title, Color titleColor, String[] lines, String yes, String no) {
        Rectangle p = modalRect();
        g2.setColor(COL_PANEL);
        g2.fillRoundRect(p.x, p.y, p.width, p.height, 14, 14);
        g2.setColor(COL_BORDER);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(p.x, p.y, p.width, p.height, 14, 14);

        g2.setFont(FONT_TITLE);
        g2.setColor(titleColor);
        drawCentered(g2, title, p.x + p.width / 2, p.y + 38);
        g2.setColor(new Color(95, 75, 55));
        g2.drawLine(p.x + 24, p.y + 52, p.x + p.width - 24, p.y + 52);

        g2.setFont(FONT_BODY);
        g2.setColor(COL_TEXT);
        for (int i = 0; i < lines.length; i++) drawCentered(g2, lines[i], p.x + p.width / 2, p.y + 82 + i * 22);

        Rectangle[] btn = buttons();
        if (btn == null) return;
        drawButton(g2, btn[0], yes, new Color(60, 140, 70), new Color(85, 175, 95));
        if (no != null && btn.length > 1) drawButton(g2, btn[1], no, new Color(150, 60, 50), new Color(190, 85, 70));
    }

    private void drawButton(Graphics2D g2, Rectangle r, String label, Color base, Color hover) {
        boolean over = r.contains(mouseX, mouseY);
        g2.setColor(over ? hover : base);
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g2.setColor(COL_BORDER);
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g2.setFont(FONT_BTN);
        g2.setColor(Color.WHITE);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(label, r.x + (r.width - fm.stringWidth(label)) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }
}
