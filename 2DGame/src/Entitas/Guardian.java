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
 * Guardian: penjaga yang keliling peta. Spawn di tempat acak (daratan), jalan patroli dari titik ke titik (lurus, termasuk
 * serong) dan berhenti sebentar di tiap titik. Player lewat di dekatnya nggak mengubah apa-apa: dia nggak berhenti dan nggak menoleh.
 *
 * Tampilan dan kelas: tiga jenis pasukan arena perang (swordsman, shield man, mage), lihat {@link WarLook}.
 * Shield man lebih tahan pukul, mage menembak sihir dari jauh.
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
 *
 * Ada dua jenis. Guardian biru (default) patroli di utara sungai dan cuma melawan monster. Guardian MERAH (hostile, lihat
 * {@link #spawnHostile}) adalah tentara musuh di daratan selatan sungai: baju plat merah, jambul hitam, dan langsung ngejar
 * serta nyerang player begitu player masuk jarak pandangnya. Bentuk, animasi, dan gaya serangnya sama persis dengan yang biru.
 */
public class Guardian extends Entity {

    private static final String[] FIRST_NAMES = { "Alden", "Bram", "Cedric", "Darian", "Edric", "Gareth", "Hadrian", "Ivar", "Kael", "Lucan", "Marek", "Nolan", "Orin", "Ronan", "Theron", "Ulric", "Varen", "Wystan", "Damon", "Edrin" };
    private static final String[] FAMILY_NAMES = { "Ashford", "Blackwood", "Crowe", "Duskbane", "Emberfall", "Frostborn", "Grimhart", "Ironwood", "Nightfall", "Oakenshield", "Ravencrest", "Stormvale", "Thorne", "Valeguard", "Wolfram", "Stonehelm", "Dawnwatch", "Greyfell", "Holloway", "Redmont" };
    private static int nextNameNumber = 1;
    private static final long HOUR_MS = 60L * 60L * 1000L;
    private static final long MAX_HIRE_MS = 6L * HOUR_MS;
    private static final int HIRE_1H_COST = 100;
    private static final int HIRE_3H_COST = 270;
    private static final int HIRE_6H_COST = 480;
    private static final int EXTEND_1H_COST = 100;
    public static final int COUNT = 10;
    /** Jumlah tentara musuh (Guardian merah) di daratan selatan sungai. */
    public static final int HOSTILE_COUNT = 20;

    private static final int NEAR_TILES = 36;    // lebih dekat dari ini = collision dunia sudah dimuat
    private static final int TAG_TILES = 5;      // nama muncul kalau player sedekat ini

    // ---- tempur (angka gampang diubah di sini)
    public static final int MAX_LIFE = 3000;
    private static final int ATTACK_DAMAGE = 25;     // damage pedang ke player; gaya tebas (gaya ke-2) x1.5 kayak player
    private static final int ATTACK_TICKS = 20;      // satu ayunan = 4 frame x 5 tick, sama kayak animasi serang player
    private static final int ATTACK_HIT_TICK = 9;    // pedang kena di tick ini (frame ke-2), sama kayak timing HIT player
    private static final int ATTACK_COOLDOWN = 30;   // jeda sebelum ayunan berikutnya
    private static final int GIANT_WINDUP_TICKS = 75;   // Panglima Merah: lama "stuck" di pose awal tebasan (tanda dia mau mengeluarkan tebasan raksasa)
    private static final int GIANT_FIRE_AFTER = 5;       // tebasan raksasa keluar 5 tick setelah pose awal dilepas (frame ke-3 ayunan)
    private static final int GIANT_TOTAL_AFTER = 25;     // ayunan selesai 25 tick setelah pose awal dilepas
    private static final int GIANT_COOLDOWN = 360;       // jeda antar tebasan raksasa (9 detik)
    private static final int GIANT_TRIGGER_TILES = 7;    // target harus sejauh ini atau lebih dekat, dan lurus di depannya
    private static final int ATTACK_REACH = 15;      // jangkauan pedang dari tepi badan (sama kayak getAttackArea() player)
    private static final int HOLD_GAP = 24;          // target cuma geser segini di luar jangkauan pedang: tunggu di tempat sampai cooldown habis
    // Hadap 8 arah kayak player: serong = hadap kiri/kanan, hadap atas/bawah cuma kalau geraknya hampir lurus vertikal.
    // Dua ambang beda (histeresis) supaya di batas sektor nggak kedip-kedip: masuk vertikal kalau |x| < 0.35 |y|, keluar kalau |x| > 0.5 |y|.
    private static final double FACE_VERT_ENTER = 0.35;
    private static final double FACE_VERT_LEAVE = 0.5;
    private static final int DETOUR_HOLD = 30;       // komitmen belok memutari objek: bertahan di sisi yang sama segini tick tanpa jalur lurus bebas
    private static final int CLEAR_LOOKAHEAD = 6;    // jalur lurus dianggap bebas kalau 6 piksel ke depan (tiap sumbu) kosong
    private static final int STILL_GRACE = 4;       // posisi nggak bergeser lebih dari segini tick = animasi IDLE (jalan serong pelan kadang 1-2 tick tanpa geser piksel)
    private static final int LOCK_GIVEUP = 90;      // target lock: terhalang (nggak bisa nyampai target) segini tick = lepas kunci
    private static final int IGNORE_TICKS = 180;     // target yang dilepas gara-gara terhalang nggak dikunci lagi selama ini
    private static final int CHASE_SPEED = 2;        // sama kayak jalan player (player lari lebih cepat, jadi masih bisa kabur)
    private static final int ANGRY_LIMIT = 600;      // sama kayak NPC: 10 detik nggak dipukul lagi = tenang
    private static final int REGEN_DELAY = 180;      // sama kayak NPC: HP pulih pelan kalau lagi tenang
    private static final int REGEN_RATE = 2;
    private static final int KNOCKBACK_TICKS = 8;    // terpental sedikit waktu dipukul (nggak kalau lagi mengayun pedang)
    private static final int KNOCKBACK_SPEED = 3;
    private static final int FADE_TICKS = 45;        // mati: menghilang pelan-pelan
    private static final int RESPAWN_TIME = 1800;    // 30 detik setelah mati, hidup lagi di tempat awalnya

    // ---- Guardian merah (tentara musuh): angka gampang diubah di sini
    private static final int HOSTILE_LIFE = 2500;
    private static final int HOSTILE_DAMAGE = 30;          // damage pedang ke player (sebelum dikurangi DEF / armor); tebas x1.5
    private static final int HOSTILE_AGGRO_RADIUS = 360;   // player masuk jarak ini (piksel, sekitar 7 tile) = langsung dikejar
    private static final int HOSTILE_LEASH_RADIUS = 640;   // player kabur lebih jauh dari ini = dia menyerah dan balik patroli
    private static final int HOSTILE_RESPAWN_TIME = 5400;  // 90 detik setelah mati
    private static final int HOSTILE_RESPAWN_CLEAR = 420;  // nggak hidup lagi selama player masih sedekat ini dari tempat awalnya
    private static final int HOSTILE_EXP = 40;             // hadiah player kalau berhasil mengalahkannya
    private static final int HOSTILE_COIN = 25;
    private static final int HOSTILE_GAP = 70;             // jarak antar tentara musuh waktu spawn (tile, Manhattan)

    private static final String[] DIRS = { "down", "up", "left", "right" };

    private enum State { IDLE, WALK }

    private final Random rnd = new Random();
    private final boolean hostile;           // true = Guardian merah (tentara musuh): targetnya player, bukan monster
    // Mage: peluru sihir yang lagi terbang (satu per mage)
    private Entity boltTarget;               // null = nggak ada peluru
    private double boltX, boltY;
    private int boltLife, boltDamage;
    private Entity monsterTarget;            // target lock: dikunci sekali, dipertahankan sampai mati / kabur jauh / nggak bisa dicapai (Guardian merah: player)
    private int stillTicks = 0;              // sudah berapa tick berturut-turut posisinya nggak bergeser sama sekali
    private int detourTicks = 0;             // > 0 = lagi komit memutari objek (lihat chaseStep)
    private int detourSide = 1;             // sisi belok saat ngejar terhalang: +1 / -1 (diingat, jadi nggak ganti-ganti sisi tiap tick)
    private int blockedTicks = 0;            // sudah berapa tick berturut-turut target terkunci tapi nggak bisa didekati
    private Entity ignoreTarget;             // target yang baru dilepas karena terhalang (jangan langsung dikunci lagi)
    private int ignoreTimer = 0;

    private int dir = 0;                                          // indeks DIRS
    private State state = State.IDLE;
    private int idleTimer = 60;
    private int targetX, targetY;
    private int stuck = 0;
    private int animTick = 0;
    private boolean wasNear = false;
    private boolean moving = false;
    private double accX = 0, accY = 0;       // sisa pecahan piksel buat jalan serong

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
    private boolean commander = false;       // Panglima Merah: punya tebasan raksasa
    private boolean patrol = false;          // penjaga lingkar desa: keliling lewat jalur tetap (Townsfolk.NODES)
    private int[] route;                     // urutan simpul jalur, diulang terus
    private int routeAt = 0, routeStep = 1, patrolStuck = 0;
    private int laneX = 0, laneY = 0;
    private boolean giantSlash = false;      // lagi menjalankan tebasan raksasa (attacking juga true)
    private boolean giantFired = false;
    private int specialCooldown = 90;
    private int attackCooldown = 0;
    private final int homeX, homeY;
    private boolean kingdomWar = false;
    private boolean kingdomWarReleased = false;
    private boolean warWasStationed = false;
    private boolean stationed = false;       // pengawal istana: berdiri diam di pos (homeX, homeY) menghadap postDir, nggak patroli
    private int postDir = 0;
    private static final int POST_LEASH_TILES = 7;   // pengawal cuma meladeni monster yang masuk sejauh ini dari posnya
    // Minggir waktu latihan tanding (HeroSparring): pengawal yang posnya di dalam ring pindah ke titik aman di luar ring
    // sampai latihan selesai, lalu balik ke pos aslinya.
    private boolean yielding = false;
    private boolean yieldSettled = false;    // titik aman sudah dicek ke collision dunia (baru bisa kalau player cukup dekat)
    private double yieldCol, yieldRow, yieldSafeTiles;   // pusat ring (tile) dan jarak aman dari pusatnya
    private int yieldX, yieldY, yieldDir;    // titik aman (piksel) dan arah hadap (ke ring)
    private long hireStartedAt = 0L;
    private long hireEndsAt = 0L;
    private int storedCoins = 0;
    private final List<Item.ItemStack> backpackContents = new ArrayList<>();

    public Guardian(GamePanel gp, int x, int y) {
        this(gp, x, y, false);
    }

    /** hostile = true: Guardian merah (tentara musuh yang menyerang player). */
    public Guardian(GamePanel gp, int x, int y, boolean hostile) {
        super(gp);
        this.hostile = hostile;
        this.x = x;
        this.y = y;
        this.maxLife = hostile ? HOSTILE_LIFE : MAX_LIFE;
        this.life = maxLife;
        this.solidArea = new Rectangle(8, 16, 32, 32);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
        this.name = FIRST_NAMES[rnd.nextInt(FIRST_NAMES.length)] + " " + FAMILY_NAMES[rnd.nextInt(FAMILY_NAMES.length)] + " #" + nextNameNumber++;
        if (hostile) {
            this.getExpValue = HOSTILE_EXP;
            this.coinDrop = HOSTILE_COIN;
        }
        this.homeX = x;
        this.homeY = y;
        this.dir = rnd.nextInt(4);
        this.idleTimer = 30 + rnd.nextInt(150);
    }

    public boolean isHostile() { return hostile; }

    // ---- kelas pasukan: ditentukan dari nomor di nama, jadi tetap sama setelah save / load. Panglima selalu swordsman.
    private static final int SHIELD_TAKEN_PERCENT = 50;   // shield man: damage masuk tinggal 50%
    // Damage penjaga asli ke monster / sesama Guardian. Harus selalu di atas Ex-Guard (lihat Townsfolk).
    private static final int[] ROLE_DAMAGE = { 100, 70, 90 };   // swordsman (tebas x1.5), shield man, mage
    private static final int MAGE_RANGE_TILES = 5;        // jarak tembak mage
    private static final int MAGE_KEEP_TILES = 2;         // musuh sedekat ini = mage mundur sambil nunggu jeda
    private static final int MAGE_COOLDOWN = 60;
    private static final int BOLT_SPEED = 7;
    private static final int BOLT_LIFE = 60;

    private int role() {
        int i = name.lastIndexOf('#');
        if (commander || i < 0) return WarLook.SWORDSMAN;
        try {
            return Math.floorMod(Integer.parseInt(name.substring(i + 1).trim()), 3);
        } catch (NumberFormatException e) {
            return WarLook.SWORDSMAN;
        }
    }

    private GuardianLook look() { return GuardianLook.of(role(), hostile); }
    public boolean isStationed() { return stationed; }
    public boolean isPatrol() { return patrol; }
    public boolean isYielding() { return yielding; }

    /** Pos pengawal ini ada dalam jarak `tiles` tile dari titik (col, row)? Dipakai HeroSparring buat cari penjaga ring. */
    public boolean postWithin(double col, double row, double tiles) {
        int ts = gp.tileSize;
        return Math.hypot(homeX + ts / 2.0 - col * ts, homeY + ts / 2.0 - row * ts) <= tiles * ts;
    }

    /**
     * Minggir dari ring latihan (pusat col, row dalam tile) ke titik aman `safeTiles` dari pusat, hadap ke ring, dan tetap
     * di sana sampai {@link #endYield()}. Cuma buat pengawal istana; yang lain diabaikan.
     */
    public void yieldFromRing(double col, double row, double safeTiles) {
        if (!stationed || hostile || kingdomWar) return;
        yielding = true;
        yieldSettled = false;
        yieldCol = col;
        yieldRow = row;
        yieldSafeTiles = safeTiles;
        pickYieldSpot(false);
    }

    /** Latihan selesai: balik ke pos asli (jalan, bukan teleport). */
    public void endYield() {
        yielding = false;
    }

    /**
     * Pilih titik aman di lingkaran radius yieldSafeTiles dari pusat ring. Arah pertama = dari pusat ke pos (pos pas di pusat
     * ring = ke selatan), lalu geser tiap 22,5 derajat bolak-balik sampai ketemu yang bebas. checkWorld = false: belum bisa
     * cek collision (player jauh), pakai arah pertama dulu; nanti dicek ulang lewat settleYield().
     */
    private void pickYieldSpot(boolean checkWorld) {
        int ts = gp.tileSize;
        double cx = yieldCol * ts, cy = yieldRow * ts, r = yieldSafeTiles * ts;
        double hx = homeX + ts / 2.0 - cx, hy = homeY + ts / 2.0 - cy;
        double pref = Math.hypot(hx, hy) > ts ? Math.atan2(hy, hx) : Math.PI / 2;
        boolean found = false;
        for (int k = 0; k < 16 && !found; k++) {
            int step = k == 0 ? 0 : (k % 2 == 1 ? (k + 1) / 2 : -k / 2);
            double a = pref + step * Math.PI / 8;
            int px = (int) Math.round(cx + Math.cos(a) * r - ts / 2.0), py = (int) Math.round(cy + Math.sin(a) * r - ts / 2.0);
            if (checkWorld && gp.colision.isBlockedByWorld(solidArea, px, py)) continue;
            yieldX = px;
            yieldY = py;
            found = true;
        }
        if (!found) return;                      // semua sisi buntu: pakai titik yang lama
        double vx = cx - (yieldX + ts / 2.0), vy = cy - (yieldY + ts / 2.0);
        yieldDir = Math.abs(vy) >= Math.abs(vx) ? (vy > 0 ? 0 : 1) : (vx > 0 ? 3 : 2);
    }

    /** Player sudah dekat = collision dunia dimuat: cek ulang titik aman, dan geser kalau lagi berdiri di tempat yang buntu. */
    private void settleYield() {
        yieldSettled = true;
        pickYieldSpot(true);
        unstick();
    }

    /** Pindahkan Guardian ke formasi perang sementara tanpa mengubah pos asli / save. */
    public void prepareKingdomWar(int worldX, int worldY, int facing, boolean released) {
        if (!kingdomWar) warWasStationed = stationed;
        kingdomWar = true;
        kingdomWarReleased = released;
        stationed = false;
        x = worldX;
        y = worldY;
        dir = Math.max(0, Math.min(3, facing));
        monsterTarget = null;
        ignoreTarget = null;
        ignoreTimer = 0;
        blockedTicks = 0;
        detourTicks = 0;
        attacking = false;
        giantSlash = false;
        giantFired = false;
        isKnockback = false;
        moving = false;
        isAngry = false;
        state = State.IDLE;
        attackTimer = 0;
    }

    /** Perintah serbu: kedua pihak baru mulai bergerak dan menyerang setelah komando dilepas. */
    public void setKingdomWarOrder(boolean released) {
        if (!kingdomWar) return;
        kingdomWarReleased = released;
        monsterTarget = null;
        blockedTicks = 0;
        detourTicks = 0;
    }

    /** Akhiri perang dan kembalikan Guardian ke home / pos asalnya. */
    public void endKingdomWar() {
        if (!kingdomWar) return;
        kingdomWar = false;
        kingdomWarReleased = false;
        stationed = warWasStationed;
        monsterTarget = null;
        ignoreTarget = null;
        ignoreTimer = 0;
        blockedTicks = 0;
        detourTicks = 0;
        attacking = false;
        giantSlash = false;
        giantFired = false;
        isKnockback = false;
        isAngry = false;
        moving = false;
        attackTimer = 0;
        if (!isDead) {
            x = homeX;
            y = homeY;
            dir = stationed ? postDir : dir;
            state = State.IDLE;
            idleTimer = 60;
        }
    }

    @Override
    public void facePlayer(player p) {
        if (p != null) faceToward(p.x - x, p.y - y);
    }

    /** Kontrak memakai jam nyata, bukan jam dunia game. Koin yang sudah terkumpul tetap tersimpan setelah kontrak habis. */
    public boolean isHired() {
        // Guardian merah adalah musuh dan tidak pernah bisa memiliki kontrak sewa.
        if (hostile) {
            hireStartedAt = 0L;
            hireEndsAt = 0L;
            return false;
        }
        if (hireEndsAt > 0L && System.currentTimeMillis() >= hireEndsAt) {
            hireStartedAt = 0L;
            hireEndsAt = 0L;
            if (hostile) {
                monsterTarget = null;
                isAngry = false;
                attacking = false;
            }
        }
        return hireEndsAt > System.currentTimeMillis();
    }

    public int getStoredCoins() { return storedCoins; }
    public long getHireStartedAt() { return hireStartedAt; }
    public long getHireEndsAt() { return hireEndsAt; }

    /** Isi backpack untuk UI. Saat ini hasil buruan Guardian berupa Coin. */
    public List<Item.ItemStack> getBackpackContents() {
        syncBackpackContents();
        return backpackContents;
    }

    /** Ambil barang dari backpack Guardian. Tidak ada operasi deposit ke backpack ini. */
    public int withdrawBackpack(int index, int amount) {
        syncBackpackContents();
        if (index != 0 || amount <= 0 || storedCoins <= 0 || backpackContents.isEmpty()) return 0;
        int moved = Math.min(storedCoins, amount);
        if (moved <= 0) return 0;
        storedCoins -= moved;
        Item.ItemManager im = Item.ItemManager.get();
        im.add(im.COIN, moved);
        syncBackpackContents();
        return moved;
    }

    private void syncBackpackContents() {
        if (storedCoins <= 0) {
            backpackContents.clear();
            return;
        }
        Item.Item coin = Item.ItemManager.get().COIN;
        if (backpackContents.isEmpty()) backpackContents.add(new Item.ItemStack(coin, storedCoins));
        else backpackContents.get(0).amount = storedCoins;
    }

    /** Dipanggil SaveManager untuk memulihkan identitas, kontrak jam nyata, dan tabungan Guardian. */
    public void restorePersistentState(String savedName, long startedAt, long endsAt, int coins) {
        if (savedName != null && !savedName.trim().isEmpty()) name = savedName;
        hireStartedAt = hostile ? 0L : Math.max(0L, startedAt);
        hireEndsAt = hostile ? 0L : Math.max(0L, endsAt);
        storedCoins = hostile ? 0 : Math.max(0, coins);
        syncBackpackContents();
        if (hireEndsAt <= System.currentTimeMillis()) {
            hireStartedAt = 0L;
            hireEndsAt = 0L;
        }
    }

    private boolean takePlayerCoins(int cost) {
        if (cost <= 0) return true;
        Item.ItemManager im = Item.ItemManager.get();
        int available = 0;
        for (Item.ItemStack stack : Item.ItemManager.inventory) {
            if (stack != null && stack.item != null && "Coin".equalsIgnoreCase(stack.item.name)) {
                available += Math.max(0, stack.amount);
            }
        }
        if (available < cost) return false;

        int remaining = cost;
        java.util.Iterator<Item.ItemStack> it = Item.ItemManager.inventory.iterator();
        while (it.hasNext() && remaining > 0) {
            Item.ItemStack stack = it.next();
            if (stack == null || stack.item == null || !"Coin".equalsIgnoreCase(stack.item.name)) continue;
            int used = Math.min(remaining, stack.amount);
            stack.amount -= used;
            remaining -= used;
            if (stack.amount <= 0) it.remove();
        }
        return remaining == 0;
    }

    private boolean hireForHours(int hours, int cost) {
        if (hostile || isHired() || hours <= 0 || hours > 6 || !takePlayerCoins(cost)) return false;
        long now = System.currentTimeMillis();
        hireStartedAt = now;
        hireEndsAt = now + Math.min(MAX_HIRE_MS, hours * HOUR_MS);
        monsterTarget = null;
        ignoreTarget = null;
        ignoreTimer = 0;
        blockedTicks = 0;
        detourTicks = 0;
        isAngry = false;
        attacking = false;
        startIdle();
        return true;
    }

    /** Tambah kontrak per satu jam, tetapi total kontrak sejak pertama disewa tidak pernah melewati 6 jam. */
    private long extendHireOneHour() {
        if (hostile || !isHired()) return -1L;
        long cap = hireStartedAt + MAX_HIRE_MS;
        long add = Math.min(HOUR_MS, cap - hireEndsAt);
        if (add <= 0L) return 0L;
        int cost = (int) Math.max(1L, (EXTEND_1H_COST * add + HOUR_MS - 1L) / HOUR_MS);
        if (!takePlayerCoins(cost)) return -1L;
        hireEndsAt += add;
        return add;
    }

    private String remainingHireText() {
        long left = Math.max(0L, hireEndsAt - System.currentTimeMillis());
        long minutes = (left + 59999L) / 60000L;
        return (minutes / 60L) + " jam " + (minutes % 60L) + " menit";
    }

    private int collectStoredCoins() {
        int amount = storedCoins;
        if (amount <= 0) return 0;
        storedCoins = 0;
        Item.ItemManager im = Item.ItemManager.get();
        im.add(im.COIN, amount);
        return amount;
    }

    /** Dipanggil oleh reward player hanya saat Guardian ini menjadi sumber kill langsung. */
    public void recordKillReward(Entity target) {
        if (target == null) return;
        int amount = Math.max(1, target.coinDrop);
        if (hostile) return;
        storedCoins = (int) Math.min(Integer.MAX_VALUE, (long) storedCoins + amount);
        syncBackpackContents();
        if (gp.speechBubble != null) gp.speechBubble.show(name + " menyimpan " + amount + " Coin");
    }

    private void addHireOptions(DialogNode node) {
        DialogNode one = new DialogNode("");
        node.addOption("Sewa 1 jam (" + HIRE_1H_COST + " Coin)", one,
                () -> one.text = hireForHours(1, HIRE_1H_COST)
                        ? name + " mulai bekerja selama 1 jam waktu nyata. Hasil kill tersimpan di BP-ku."
                        : "Coin-mu kurang atau aku sedang terikat kontrak.");
        DialogNode three = new DialogNode("");
        node.addOption("Sewa 3 jam (" + HIRE_3H_COST + " Coin)", three,
                () -> three.text = hireForHours(3, HIRE_3H_COST)
                        ? name + " mulai bekerja selama 3 jam waktu nyata. Hasil kill tersimpan di BP-ku."
                        : "Coin-mu kurang atau aku sedang terikat kontrak.");
        DialogNode six = new DialogNode("");
        node.addOption("Sewa 6 jam (" + HIRE_6H_COST + " Coin)", six,
                () -> six.text = hireForHours(6, HIRE_6H_COST)
                        ? name + " mulai bekerja selama 6 jam waktu nyata. Hasil kill tersimpan di BP-ku."
                        : "Coin-mu kurang atau aku sedang terikat kontrak.");
    }

    /** Dialog Guardian dibuka lewat tombol E, memakai dialog pilihan yang sama dengan NPC. */
    public DialogNode createDialog() {
        if (hostile) return null; // Guardian merah jahat: tidak bisa diajak bicara atau disewa.
        if (stationed) {          // pengawal istana: terikat sumpah jaga, nggak bisa disewa
            DialogNode post = new DialogNode("Namaku " + name + ", Pengawal Istana. Aku berjaga di pos ini. "
                    + "Monster yang berani mendekat akan kuhadapi!");
            post.addOption("Semangat berjaga!", null);
            return post;
        }

        if (patrol) {             // penjaga lingkar desa: tugas kerajaan, nggak bisa disewa
            DialogNode watch = new DialogNode("Namaku " + name + ", Penjaga Desa. Aku berkeliling menjaga rakyat di sini.");
            watch.addOption("Terima kasih, penjaga!", null);
            return watch;
        }

        boolean hired = isHired();
        DialogNode root = new DialogNode(hired
                ? "Aku sedang bekerja untukmu. Sisa kontrak: " + remainingHireText()
                    + ". Coin di backpack-ku: " + storedCoins + "."
                : "Namaku " + name + ". Aku berpatroli di wilayah ini dan bisa menerima pekerjaan berburu monster.");

        root.addOption("Buka backpack (" + storedCoins + " Coin)", null,
                () -> {
                    if (gp.chestUI != null) gp.chestUI.openForGuardian(this);
                });

        if (hired) {
            DialogNode extended = new DialogNode("");
            root.addOption("Perpanjang kontrak (maks. 1 jam)", extended, () -> {
                long added = extendHireOneHour();
                if (added < 0L) extended.text = "Coin-mu tidak cukup untuk memperpanjang kontrak.";
                else if (added == 0L) extended.text = "Batas maksimal kontrak 6 jam sudah tercapai.";
                else extended.text = "Kontrak diperpanjang " + Math.max(1L, (added + 59999L) / 60000L)
                        + " menit. Sisa kontrak: " + remainingHireText() + ".";
            });
            root.addOption("Sampai jumpa.", null);
            return root;
        }

        DialogNode hirePage = new DialogNode("Pilih lama kontrak. Waktu dihitung berdasarkan jam nyata dan maksimal 6 jam.");
        addHireOptions(hirePage);
        root.addOption("Sewa Guardian", hirePage);
        root.addOption("Sampai jumpa.", null);
        return root;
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
            if (!gen.isUpperMainland(c, r) || !solidLand(gen, c, r) || bahan.Village.inside(c, r)) continue;   // jangan muncul di tengah desa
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

    /**
     * Tentara musuh: HOSTILE_COUNT Guardian merah, tersebar di daratan selatan sungai (seberang daratan utara tempat Guardian
     * biru patroli), saling berjauhan. Cara pakainya: gp.guardians.addAll(Guardian.spawnHostile(gp)). Posisi tiap tentara
     * dicetak ke console.
     */
    public static List<Guardian> spawnHostile(GamePanel gp) {
        List<Guardian> list = new ArrayList<>();
        WorldGen gen = gp.tileM.gen;
        if (gen == null) return list;
        Random rnd = new Random();
        int ts = gp.tileSize;
        for (int attempt = 0; attempt < 8000 && list.size() < HOSTILE_COUNT; attempt++) {
            int c = 12 + rnd.nextInt(WorldGen.WORLD_COLS - 24);
            int r = 12 + rnd.nextInt(WorldGen.WORLD_ROWS - 24);
            if (!gen.isLowerMainland(c, r) || !solidLand(gen, c, r)) continue;
            boolean tooClose = false;
            for (Guardian g : list) {
                if (Math.abs(g.x / ts - c) + Math.abs(g.y / ts - r) < HOSTILE_GAP) { tooClose = true; break; }
            }
            if (tooClose) continue;
            list.add(new Guardian(gp, c * ts, r * ts, true));
            System.out.println("[Guardian merah] #" + list.size() + " mulai di tile (" + c + ", " + r
                    + ") = world (" + (c * ts) + ", " + (r * ts) + ")");
        }
        if (list.size() < HOSTILE_COUNT) System.out.println("[Guardian merah] cuma " + list.size() + " dari " + HOSTILE_COUNT + " yang dapat tempat");
        return list;
    }

    /**
     * Pengawal Istana: satu Guardian biru di tiap pos {@link bahan.RoyalCastle#GUARD_POSTS}. Mereka berdiri diam menghadap arah
     * posnya, maju cuma kalau ada monster di dekat pos, lalu balik lagi ke tempat dan hadap semula. Tidak ikut disimpan di save
     * (selalu dibuat ulang di posnya). Cara pakainya: gp.guardians.addAll(Guardian.spawnCastle(gp)).
     */
    public static List<Guardian> spawnCastle(GamePanel gp) {
        List<Guardian> list = new ArrayList<>();
        int ts = gp.tileSize;
        for (int[] p : bahan.RoyalCastle.GUARD_POSTS) {
            Guardian g = new Guardian(gp, p[0] * ts, p[1] * ts);
            g.stationed = true;
            g.postDir = p[2];
            g.dir = p[2];
            list.add(g);
        }
        System.out.println("[Guardian] " + list.size() + " pengawal istana berjaga di posnya");
        return list;
    }

    /** Pasukan Kerajaan Musuh: Guardian merah yang berjaga di posnya. Yang pertama Panglima (HP dan hadiah besar). */
    public static List<Guardian> spawnEnemy(GamePanel gp) {
        List<Guardian> list = new ArrayList<>();
        int ts = gp.tileSize;
        for (int[] p : bahan.EnemyCastle.GUARD_POSTS) {
            Guardian g = new Guardian(gp, (bahan.EnemyCastle.X0 + p[0]) * ts, (bahan.EnemyCastle.Y0 + p[1]) * ts, true);
            g.stationed = true;
            g.postDir = p[2];
            g.dir = p[2];
            if (list.isEmpty()) {
                g.commander = true;
                g.name = "Panglima Merah";
                g.maxLife = g.life = 10000;
                g.getExpValue = 500;
                g.coinDrop = 500;
            }
            list.add(g);
        }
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
        int ox = x, oy = y;
        updateBolt();
        updateLogic();
        // Animasi jalan cuma kalau posisinya benar-benar bergeser. Menabrak / nyangkut / diam di tempat = IDLE, bukan jalan di tempat.
        stillTicks = (x != ox || y != oy) ? 0 : stillTicks + 1;
        if (stillTicks > STILL_GRACE) moving = false;
    }

    private void updateLogic() {
        int ts = gp.tileSize;
        int dx = x - gp.player.x, dy = y - gp.player.y;
        boolean near = Math.abs(dx) < NEAR_TILES * ts && Math.abs(dy) < NEAR_TILES * ts;
        if (kingdomWar) near = true; // selama perang, kedua pasukan memakai collision area pertempuran
        if (stationed && !near && findNearestMonster() != null) near = true; // pengawal tetap aktif saat kastil diserang jauh dari player
        if (near && !wasNear) unstick();   // baru masuk jangkauan: pastikan nggak nyangkut di pohon / batu yang baru dimuat
        wasNear = near;
        if (yielding && near && !yieldSettled) settleYield();   // minggir dari ring: titik aman dicek ke collision begitu player dekat
        animTick++;
        if (hitFlashTimer > 0) hitFlashTimer--;
        if (attackCooldown > 0) attackCooldown--;
        if (specialCooldown > 0) specialCooldown--;

        // mati: menghilang, lalu hidup lagi di tempat awal (kayak NPC: respawnTimer sampai RESPAWN_TIME)
        if (isDead) {
            if (++deadTimer >= (hostile ? HOSTILE_RESPAWN_TIME : RESPAWN_TIME) && canRespawn()) respawn();
            return;
        }

        // terpental dulu (kayak Entity.update: knockback jalan duluan, sisanya nunggu)
        if (isKnockback) {
            updateKnockback();
            return;
        }

        // Pasukan menahan formasi sampai komandan memberi perintah serbu.
        if (kingdomWar && !kingdomWarReleased) {
            monsterTarget = null;
            attacking = false;
            moving = false;
            isAngry = false;
            return;
        }

        // pengawal istana yang jauh dari player (collision dunia belum dimuat): diparkir rapi di posnya
        if (stationed && !near && !kingdomWar) {
            parkAtPost();
            return;
        }

        // Guardian biru hanya mengunci monster, bukan player. Kalau player memukulnya, dia tetap tidak membalas.
        // Guardian merah (hostile) kebalikannya: yang dikunci player (lihat findNearestMonster), dan nggak peduli sama monster.
        // TARGET LOCK: begitu mengunci satu monster, dia tetap di monster itu sampai mati, kabur lewat batas leash, atau terhalang
        // terus. Nggak ganti ke monster lain cuma karena ada yang lebih dekat atau ikut memukul, jadi waktu ada 2 musuh
        // hadapnya nggak bolak-balik kiri-kanan. Setelah target selesai baru cari yang berikutnya.
        if (ignoreTimer > 0 && --ignoreTimer == 0) ignoreTarget = null;
        if (!isLockValid(monsterTarget)) {
            monsterTarget = findNearestMonster();
            blockedTicks = 0;
            detourTicks = 0;
        }

        // Ayunan yang sudah mulai selalu diselesaikan sampai habis, walau targetnya keburu mati atau pergi, dan badannya diam
        // selama mengayun. (Dulu ayunan cuma diteruskan lewat fight(): kalau target mati di tengah ayunan dan nggak ada monster
        // lain, fight() nggak dipanggil lagi dan `attacking` nyangkut true selamanya, jadi Guardian terus digambar menyerang.)
        if (attacking) {
            moving = false;
            if (giantSlash) updateGiantSlash();
            else updateAttack(monsterTarget);
            return;
        }

        if (monsterTarget != null) {
            isAngry = true;
            angryTimer = 0;
            fight(monsterTarget, near);
            return;
        }
        isAngry = false;
        angryTimer = 0;
        if (kingdomWar) { moving = false; return; } // tetap menahan posisi sampai musuh masuk jangkauan

        // lagi tenang: HP pulih pelan
        if (life < maxLife && ++regenTimer >= REGEN_DELAY) life = Math.min(maxLife, life + REGEN_RATE);

        // pengawal istana: nggak patroli, balik ke pos lalu berdiri tegak
        if (stationed) {
            returnToPost();
            return;
        }

        if (patrol) {
            patrolRoute(near);
            return;
        }

        // patroli. Player lewat dekat nggak berpengaruh apa-apa: nggak berhenti, nggak menoleh.
        if (state == State.IDLE) {
            moving = false;
            if (--idleTimer <= 0) pickTarget(near);
            return;
        }

        int speed = near ? 1 : 3;
        int tx = targetX - x, ty = targetY - y;
        if (Math.abs(tx) <= speed && Math.abs(ty) <= speed) { startIdle(); return; }
        moving = moveToward(tx, ty, speed, near, true);
        if (moving) stuck = 0;
        else if (++stuck > 15) startIdle();
    }

    // =====================================================================  tempur

    /** Kotak yang kena kalau player memukul Guardian (satu tile penuh, sama kayak kotak serang player). */
    public Rectangle getHitBox() {
        return new Rectangle(x, y, gp.tileSize, gp.tileSize);
    }

    /**
     * Pukulan player. Guardian biru cuma kehilangan HP dan tidak pernah mengubah target ke player. Guardian merah langsung
     * mengunci player yang memukulnya, dan kalau pukulan itu menjatuhkannya player dapat EXP + koin kayak ngalahin monster.
     */
    @Override
    public void takeDamage(int dmg, player attacker) {
        boolean wasAlive = !isDead;
        boolean fresh = !attacking && monsterTarget == null;   // lagi ngelawan: berdiri mantap, nggak terpental
        applyDamage(dmg);
        if (isDead) {
            if (hostile && wasAlive && attacker != null) {
                attacker.clearKillCredit(this);
                attacker.killMonster(this);
            }
            return;
        }
        if (hostile && !isHired() && attacker != null) aggroOn(attacker);
        if (fresh && attacker != null) startKnockback(attacker.direction);
    }

    @Override
    public void takeDamage(int dmg) {
        applyDamage(dmg);
        if (hostile && !isHired() && !isDead) aggroOn(gp.player);
    }

    /** Guardian merah: kunci player sebagai target, marah, dan lupakan status "dilepas karena terhalang". */
    private void aggroOn(Entity p) {
        if (p == null || p.isDead) return;
        monsterTarget = p;
        ignoreTarget = null;
        ignoreTimer = 0;
        blockedTicks = 0;
        detourTicks = 0;
        isAngry = true;
        angryTimer = 0;
    }

    /**
     * Monster yang memukul Guardian menjadi target balasan, KECUALI Guardian sudah mengunci monster lain: kunci nggak dilepas
     * cuma karena ada monster kedua yang ikut memukul (itu yang bikin hadapnya dulu bolak-balik).
     */
    public void takeDamageFromMonster(int dmg, Entity attacker) {
        applyDamage(dmg);
        if (hostile && !isHired()) return;   // tentara merah yang belum disewa cuma peduli sama player
        if (isDead || attacker == null || attacker.isDead || attacker.life <= 0) return;
        if (isLockValid(monsterTarget)) return;
        monsterTarget = attacker;
        blockedTicks = 0;
        isAngry = true;
        angryTimer = 0;
        // sengaja nggak terpental: lagi ngelawan monster, Guardian berdiri mantap di tempat
    }

    /** Damage antar-Guardian hanya berlaku saat perang dan langsung membuat pihak yang diserang membalas. */
    @Override
    public void takeDamageFromGuardian(int dmg, Guardian attacker) {
        boolean wasAlive = !isDead && life > 0;
        applyDamage(dmg);
        if (attacker == null && hostile && wasAlive && isDead && !noRewardKill) gp.player.killMonster(this);
        if (!kingdomWar || isDead || attacker == null || !attacker.kingdomWar
                || attacker.hostile == hostile || isLockValid(monsterTarget)) return;
        monsterTarget = attacker;
        blockedTicks = 0;
        detourTicks = 0;
        isAngry = true;
        angryTimer = 0;
    }

    private void applyDamage(int dmg) {
        if (isDead || dmg <= 0) return;
        if (role() == WarLook.SHIELDMAN) dmg = Math.max(1, dmg * SHIELD_TAKEN_PERCENT / 100);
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
        if (gp.colision.isBlockedByWorld(solidArea, nx, ny) || blockedByBodies(nx, ny)) isKnockback = false;
        else { x = nx; y = ny; }
        if (++knockbackCounter >= KNOCKBACK_TICKS) isKnockback = false;
    }

    /** Hidup lagi di tempat awalnya dengan status tempur bersih. (Entity.respawn() memindahkan ke (700, 1000), jadi di-override.) */
    @Override
    public void respawn() {
        super.respawn();
        x = yielding ? yieldX : homeX;
        y = yielding ? yieldY : homeY;
        life = maxLife;
        deadTimer = 0;
        monsterTarget = null;
        ignoreTarget = null;
        ignoreTimer = 0;
        blockedTicks = 0;
        detourTicks = 0;
        isAngry = false;
        angryTimer = 0;
        regenTimer = 0;
        hitFlashTimer = 0;
        isKnockback = false;
        attacking = false;
        attackTimer = 0;
        attackCooldown = 0;
        boltTarget = null;
        accX = 0;
        accY = 0;
        wasNear = false;
        startIdle();
    }

    /** Guardian merah nggak hidup lagi di depan mata player: tunggu sampai player menjauh dari tempat awalnya. */
    private boolean canRespawn() {
        if (!hostile || !gp.inOutsideWorld()) return true;
        return Math.hypot(gp.player.x - homeX, gp.player.y - homeY) >= HOSTILE_RESPAWN_CLEAR;
    }

    /** Jarak titik tengah badan target ke pos pengawal (piksel). */
    private double distanceToPost(Entity t) {
        int bx = t.x + t.solidArea.x + t.solidArea.width / 2, by = t.y + t.solidArea.y + t.solidArea.height / 2;
        int px = yielding ? yieldX : homeX, py = yielding ? yieldY : homeY;   // lagi minggir: titik amannya yang jadi pos
        return Math.hypot(bx - (px + solidArea.x + solidArea.width / 2), by - (py + solidArea.y + solidArea.height / 2));
    }

    private void parkAtPost() {
        monsterTarget = null;
        boltTarget = null;
        attacking = false;
        isAngry = false;
        moving = false;
        x = yielding ? yieldX : homeX;
        y = yielding ? yieldY : homeY;
        accX = 0;
        accY = 0;
        dir = yielding ? yieldDir : postDir;
        state = State.IDLE;
    }

    /** Jalan balik ke pos (memutari kios / pilar seperti waktu ngejar), sampai di sana berdiri diam menghadap arah posnya. */
    private void returnToPost() {
        state = State.IDLE;
        int postX = yielding ? yieldX : homeX, postY = yielding ? yieldY : homeY;   // lagi minggir dari ring: tujuannya titik aman
        int tx = postX - x, ty = postY - y;
        if (Math.abs(tx) <= 2 && Math.abs(ty) <= 2) {
            x = postX;
            y = postY;
            moving = false;
            stuck = 0;
            detourTicks = 0;
            if (!isTalking) dir = yielding ? yieldDir : postDir;
            return;
        }
        faceToward(tx, ty);
        moving = chaseStep(tx, ty, true);
        if (moving) stuck = 0;
        else if (++stuck > 120) {                 // buntu total lama: langsung kembali ke pos
            x = postX;
            y = postY;
            stuck = 0;
        }
    }

    /** Keliling mengikuti jalur lingkar desa; kalau buntu lama, balik arah. */
    private void patrolRoute(boolean near) {
        state = State.IDLE;
        int ts = gp.tileSize;
        double[] p = Townsfolk.NODES[route[routeAt]];
        int tx = (int) (p[0] * ts) - ts / 2 + laneX - x, ty = (int) (p[1] * ts) - ts * 2 / 3 + laneY - y;
        if (Math.abs(tx) <= ts && Math.abs(ty) <= ts) {
            routeAt = Math.floorMod(routeAt + routeStep, route.length);
            patrolStuck = 0;
            return;
        }
        moving = detourTicks == 0 && moveToward(tx, ty, 1, near, true);
        if (!moving) {
            faceToward(tx, ty);
            moving = chaseStep(tx, ty, near);
        }
        if (moving && detourTicks == 0) patrolStuck = 0;
        else if (++patrolStuck > 240) {
            routeStep = -routeStep;
            routeAt = Math.floorMod(routeAt + routeStep, route.length);
            patrolStuck = 0;
            detourTicks = 0;
        }
    }

    /**
     * Penjaga lingkar desa: berpasangan keliling jalur yang sama dengan warga. Seperti pengawal istana, tidak ikut disimpan
     * (selalu dibuat ulang), tidak bisa disewa, dan tetap menyerang monster yang mendekat.
     */
    public static List<Guardian> spawnTownPatrol(GamePanel gp) {
        final int pairs = 24;
        final int[] loop = { 0, 1, 2, 3, 4, 5, 6, 7 };
        List<Guardian> list = new ArrayList<>();
        int ts = gp.tileSize;
        for (int i = 0; i < pairs; i++) {
            int seg = i % loop.length;
            double f = 0.15 + 0.35 * (i / loop.length);
            double[] a = Townsfolk.NODES[loop[seg]], b = Townsfolk.NODES[loop[(seg + 1) % loop.length]];
            int step = i % 2 == 0 ? 1 : -1;
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]), ux = (b[0] - a[0]) / len, uy = (b[1] - a[1]) / len;
            for (int k = 0; k < 2; k++) {                       // dua penjaga beriringan
                double col = a[0] + (b[0] - a[0]) * f - ux * step * k * 1.5;
                double row = a[1] + (b[1] - a[1]) * f - uy * step * k * 1.5;
                Guardian g = new Guardian(gp, (int) (col * ts) - ts / 2, (int) (row * ts) - ts * 2 / 3);
                g.patrol = true;
                g.route = loop;
                g.routeStep = step;
                g.routeAt = step > 0 ? (seg + 1) % loop.length : seg;
                list.add(g);
            }
        }
        return list;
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
    private static final double WAR_AGGRO_RADIUS = 1800.0;

    /** Guardian merah: player yang hidup, ada di dunia luar, dan masuk jarak pandang = target. Guardian biru: monster terdekat. */
    private Entity findNearestMonster() {
        if (kingdomWar) {
            Entity nearest = null;
            double best = WAR_AGGRO_RADIUS;
            if (gp.guardians != null) {
                for (Guardian candidate : gp.guardians) {
                    if (candidate == null || candidate == this || !candidate.kingdomWar
                            || candidate.hostile == hostile || candidate.isDead || candidate.life <= 0) continue;
                    double d = distanceToMonster(candidate);
                    if (d < best) { best = d; nearest = candidate; }
                }
            }
            if (hostile) {
                Entity[] heroes = { gp.player, gp.juggernaut, gp.nyx, gp.royalWizard, gp.hellflame, gp.swordTaoist, gp.elf, gp.knifeThrower, gp.pendekar };
                for (Entity candidate : heroes) {
                    if (candidate == null || candidate == ignoreTarget || candidate.isDead
                            || candidate.life <= 0 || candidate.solidArea == null) continue;
                    double d = distanceToMonster(candidate);
                    if (d < best) { best = d; nearest = candidate; }
                }
            }
            return nearest;
        }
        if (hostile && !isHired()) {
            if (!gp.inOutsideWorld()) return null;
            player p = gp.player;
            Entity nearest = null;
            double best = HOSTILE_AGGRO_RADIUS;
            if (p != null && !p.isDead && p != ignoreTarget && p.solidArea != null) {
                double d = distanceToMonster(p);
                if (d <= best) {
                    best = d;
                    nearest = p;
                }
            }
            Juggernaut juggernaut = gp.juggernaut;
            Nyx nyx = gp.nyx;
            if (nyx != null && nyx.isAlive() && nyx != ignoreTarget && nyx.solidArea != null) {
                double d = distanceToMonster(nyx);
                if (d < best) { best = d; nearest = nyx; }
            }
            if (juggernaut != null && juggernaut.isAlive() && juggernaut != ignoreTarget
                    && juggernaut.solidArea != null) {
                double d = distanceToMonster(juggernaut);
                if (d < best) { best = d; nearest = juggernaut; }
            }
            Hellflame hellflame = gp.hellflame;
            if (hellflame != null && hellflame.isAlive() && hellflame != ignoreTarget && hellflame.solidArea != null) {
                double d = distanceToMonster(hellflame);
                if (d < best) nearest = hellflame;
            }
            return nearest;
        }
        if (gp.monsters == null) return null;
        Entity nearest = null;
        double best = MONSTER_AGGRO_RADIUS;
        for (Entity candidate : gp.monsters) {
            if (candidate == null || candidate == this || candidate == ignoreTarget || candidate.isDead || candidate.life <= 0
                    || candidate.solidArea == null) continue;
            if (candidate instanceof Golem && !((Golem) candidate).isAlive()) continue;
            if (stationed && distanceToPost(candidate) > POST_LEASH_TILES * gp.tileSize) continue;   // di luar wilayah pos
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

    /** Guardian mengejar monster terdekat. Begitu di jangkauan pedang dia berdiri mantap: nggak geser, nggak ikut terpental. */
    private void fight(Entity target, boolean near) {
        if (target == null || target.isDead || target.life <= 0) {
            monsterTarget = null;
            return;
        }
        Rectangle box = entityBox(target);

        if (commander && tryGiantSlash(target)) return;   // Panglima Merah: tebasan raksasa didahulukan kalau sudah siap
        if (role() == WarLook.MAGE) {
            mageFight(target, near);
            return;
        }

        // Target sudah kena jangkauan pedang ke arah hadap sekarang: JANGAN menoleh lagi (target yang goyang sedikit nggak boleh
        // bikin hadap kedip-kedip), diam dan ayun kalau sudah siap.
        if (swordBox(false).intersects(box)) {
            moving = false;
            blockedTicks = 0;
            if (attackCooldown == 0) startAttack();
            return;
        }

        int tx = target.x + target.solidArea.x + target.solidArea.width / 2
                - (x + solidArea.x + solidArea.width / 2);
        int ty = target.y + target.solidArea.y + target.solidArea.height / 2
                - (y + solidArea.y + solidArea.height / 2);
        faceToward(tx, ty);                       // cuma menoleh ke target yang terkunci, nggak pernah ke monster lain

        Rectangle reach = swordBox(false);
        if (reach.intersects(box)) {              // setelah menoleh ternyata sudah di jangkauan
            moving = false;
            blockedTicks = 0;
            if (attackCooldown == 0) startAttack();
            return;
        }
        if (attackCooldown > 0 && inflate(reach, HOLD_GAP).intersects(box)) {   // target cuma geser sedikit: tunggu jedanya habis
            moving = false;
            return;
        }
        moving = chaseStep(tx, ty, near);
        if (moving) {
            blockedTicks = 0;
        } else if (++blockedTicks > LOCK_GIVEUP) {   // kekunci tapi nggak bisa didekati (terhalang monster lain / tembok): lepas, cari yang lain
            ignoreTarget = target;
            ignoreTimer = IGNORE_TICKS;
            monsterTarget = null;
            blockedTicks = 0;
        }
    }

    /** Mage: tembak dari jauh, mundur kalau didekati waktu sihirnya belum siap. */
    private void mageFight(Entity target, boolean near) {
        Rectangle box = entityBox(target);
        int tx = (int) box.getCenterX() - (x + solidArea.x + solidArea.width / 2);
        int ty = (int) box.getCenterY() - (y + solidArea.y + solidArea.height / 2);
        double dist = Math.hypot(tx, ty);
        faceToward(tx, ty);
        if (dist <= MAGE_RANGE_TILES * gp.tileSize) {
            blockedTicks = 0;
            if (attackCooldown == 0 && boltTarget == null) startAttack();
            else if (!stationed && dist < MAGE_KEEP_TILES * gp.tileSize) moving = moveToward(-tx, -ty, 1, near, false);
            else moving = false;
            return;
        }
        moving = chaseStep(tx, ty, near);
        if (moving) {
            blockedTicks = 0;
        } else if (++blockedTicks > LOCK_GIVEUP) {
            ignoreTarget = target;
            ignoreTimer = IGNORE_TICKS;
            monsterTarget = null;
            blockedTicks = 0;
        }
    }

    private void castBolt(Entity target) {
        if (target == null || target.isDead || target.life <= 0 || target.solidArea == null) return;
        boltTarget = target;
        boltX = x + gp.tileSize / 2.0;
        boltY = y + gp.tileSize / 2.0;
        boltLife = BOLT_LIFE;
        boltDamage = baseDamage(target);
        gp.playSEAt(this, "FireWhoosh.wav");
    }

    /** Peluru sihir mengejar targetnya; kena = damage, target mati / kelamaan = hilang. */
    private void updateBolt() {
        Entity t = boltTarget;
        if (t == null) return;
        if (isDead || t.isDead || t.life <= 0 || t.solidArea == null || --boltLife <= 0) {
            boltTarget = null;
            return;
        }
        Rectangle box = entityBox(t);
        double dx = box.getCenterX() - boltX, dy = box.getCenterY() - boltY, d = Math.hypot(dx, dy);
        if (d <= BOLT_SPEED + 8) {
            boltTarget = null;
            strike(t, boltDamage);
            return;
        }
        boltX += dx / d * BOLT_SPEED;
        boltY += dy / d * BOLT_SPEED;
    }

    private void drawBolt(Graphics2D g2) {
        if (boltTarget == null) return;
        int bx = (int) boltX - gp.player.x + gp.player.screenX, by = (int) boltY - gp.player.y + gp.player.screenY;
        Rectangle box = entityBox(boltTarget);
        double angle = Math.atan2(box.getCenterY() - boltY, box.getCenterX() - boltX);
        g2.setColor(hostile ? new Color(230, 45, 20, 60) : new Color(255, 140, 30, 60));
        Gfx.Fx.oval(g2, bx - 13, by - 13, 26, 26);
        Gfx.FireFx.comet(g2, bx, by, angle, 40, hostile, animTick / 2);
    }

    /**
     * Satu langkah ngejar target. Pertama coba lurus ke target: tiap sumbu dicek sendiri-sendiri, jadi kalau satu sumbu mentok dia
     * tetap nyusur di sumbu satunya (sama kayak player.moveWithCollision(): X dicoba, lalu Y). Kalau buntu total (objek tepat di
     * depan, nggak ada sumbu yang bebas) dia belok DIAGONAL memutari objek: coba serong 45 derajat, lalu 90, lalu 135 ke satu
     * sisi, baru sisi satunya. Sisi yang berhasil diingat (detourSide) supaya nggak ganti-ganti sisi tiap tick.
     * Return false = buntu di semua arah (dihitung blockedTicks di fight(), lama-lama kunci dilepas).
     */
    private boolean chaseStep(int tx, int ty, boolean near) {
        if (detourTicks > 0) {
            // Lagi memutar: tetap di sisi yang sama sampai jalur lurus benar-benar bebas. Tanpa komitmen ini nyusur langsung
            // (ditarik ke offset target) dan belok diagonal saling tarik ke arah berlawanan, Guardian bolak-balik di tepi objek.
            if (straightClear(tx, ty, near) && moveToward(tx, ty, CHASE_SPEED, near, false)) {
                detourTicks = 0;
                return true;
            }
            detourTicks--;
        } else {
            if (moveToward(tx, ty, CHASE_SPEED, near, false)) return true;
            // Mulai memutar. Sisi pertama = yang gesernya searah offset target (kalau target agak ke samping); target lurus
            // sejajar = pakai sisi yang diingat.
            int pref = Integer.signum(tx) * Integer.signum(ty) * (Math.abs(tx) >= Math.abs(ty) ? 1 : -1);
            if (pref != 0) detourSide = pref;
        }
        for (int pass = 0; pass < 2; pass++) {
            int side = pass == 0 ? detourSide : -detourSide;
            for (int deg = 45; deg <= 135; deg += 45) {
                double a = Math.toRadians(deg * side);
                int vx = (int) Math.round(tx * Math.cos(a) - ty * Math.sin(a));
                int vy = (int) Math.round(tx * Math.sin(a) + ty * Math.cos(a));
                if (moveToward(vx, vy, CHASE_SPEED, near, false)) {
                    detourSide = side;
                    detourTicks = DETOUR_HOLD;
                    faceToward(vx, vy);           // lagi memutar: hadap ikut arah jalan (serong = kiri/kanan, kayak player)
                    return true;
                }
            }
        }
        detourTicks = 0;
        return false;
    }

    /** True kalau jalur lurus ke target bebas di KEDUA sumbu sejauh CLEAR_LOOKAHEAD piksel (bukan cuma salah satu sumbu). */
    private boolean straightClear(int tx, int ty, boolean near) {
        int sx = Integer.signum(tx), sy = Integer.signum(ty);
        return (sx == 0 || !blockedAt(x + sx * CLEAR_LOOKAHEAD, y, near))
                && (sy == 0 || !blockedAt(x, y + sy * CLEAR_LOOKAHEAD, near));
    }

    /** True kalau Guardian nggak bisa berdiri di (nx, ny): dekat player = collision dunia + badan player/monster, jauh = cuma bentuk daratan. */
    private boolean blockedAt(int nx, int ny, boolean near) {
        if (kingdomWar) return gp.colision.isBlockedByWorld(solidArea, nx, ny) || blockedByBodies(nx, ny);
        if (!near) return !landAt(nx, ny);
        // Guardian merah juga dibatasi daratannya waktu ngejar, jadi nggak pernah nyebur ke sungai atau nyeberang ke utara
        return gp.colision.isBlockedByWorld(solidArea, nx, ny) || blockedByBodies(nx, ny) || (hostile && !landAt(nx, ny));
    }

    /** Kunci masih sah: monsternya hidup dan masih dalam batas leash. */
    private boolean isLockValid(Entity t) {
        if (t == null || t.isDead || t.life <= 0 || t.solidArea == null) return false;
        if (kingdomWar) {
            if (t instanceof Guardian) {
                Guardian other = (Guardian) t;
                return other.kingdomWar && other.hostile != hostile && distanceToMonster(t) <= WAR_AGGRO_RADIUS;
            }
            return hostile && (t == gp.player || t == gp.juggernaut || t == gp.nyx || t == gp.royalWizard || t == gp.hellflame || t == gp.swordTaoist || t == gp.elf || t == gp.knifeThrower || t == gp.pendekar)
                    && distanceToMonster(t) <= WAR_AGGRO_RADIUS;
        }
        if (t instanceof Golem && !((Golem) t).isAlive()) return false;
        if (hostile && !isHired() && !gp.inOutsideWorld()) return false;   // player masuk rumah / domain: tentara merah berhenti mengejar
        if (stationed && distanceToPost(t) > (POST_LEASH_TILES + 2) * gp.tileSize) return false;   // monster kabur dari pos: biarkan, balik jaga
        return distanceToMonster(t) <= (hostile ? HOSTILE_LEASH_RADIUS : MONSTER_LEASH_RADIUS);
    }

    /** Kotak badan Guardian (solidArea di posisi dunia), dipakai Collision supaya player dan monster nggak bisa menembusnya. */
    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    /**
     * True kalau Guardian, andai berdiri di (nx, ny), nabrak player atau monster hidup. Sesama Guardian sengaja TIDAK dicek,
     * jadi mereka saling tembus. Kalau sudah terlanjur numpuk, tetap boleh gerak asal menjauh (nggak pernah nyangkut).
     */
    private boolean blockedByBodies(int nx, int ny) {
        if (!gp.inOutsideWorld()) return false;
        Rectangle cur = getBodyBox();
        Rectangle next = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        if (!gp.player.isDead && bodyHits(cur, next, playerBox())) return true;
        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (m == null || m == this || m.isDead || m.life <= 0 || m.solidArea == null) continue;
                if (m instanceof Golem && !((Golem) m).isAlive()) continue;
                if (bodyHits(cur, next, entityBox(m))) return true;
            }
        }
        return false;
    }

    private static boolean bodyHits(Rectangle cur, Rectangle next, Rectangle other) {
        if (!next.intersects(other)) return false;
        if (!cur.intersects(other)) return true;
        double dn = Math.hypot(next.getCenterX() - other.getCenterX(), next.getCenterY() - other.getCenterY());
        double dc = Math.hypot(cur.getCenterX() - other.getCenterX(), cur.getCenterY() - other.getCenterY());
        return dn < dc;
    }

    private static Rectangle inflate(Rectangle r, int g) {
        return new Rectangle(r.x - g, r.y - g, r.width + 2 * g, r.height + 2 * g);
    }

    private void startAttack() {
        giantSlash = false;
        attacking = true;
        attackTimer = 0;
        attackHitDone = false;
        attackStyle ^= 1;
        moving = false;
    }

    /**
     * Panglima Merah: kalau target lurus di depan (dalam {@link #GIANT_TRIGGER_TILES} tile, selisih samping maksimal 1,5 tile) dia
     * menoleh, lalu berhenti lama di pose awal tebasan (GIANT_WINDUP_TICKS, nggak ikut terpental, arah tebasan sudah terkunci).
     * Setelah itu tebasannya diayunkan dan keluar tebasan raksasa ({@link GiantSlash}) yang melaju lurus ke depan.
     */
    private boolean tryGiantSlash(Entity target) {
        if (specialCooldown > 0 || attackCooldown > 0 || attacking || target.solidArea == null) return false;
        int ts = gp.tileSize;
        int tx = target.x + target.solidArea.x + target.solidArea.width / 2 - (x + solidArea.x + solidArea.width / 2);
        int ty = target.y + target.solidArea.y + target.solidArea.height / 2 - (y + solidArea.y + solidArea.height / 2);
        faceToward(tx, ty);
        int forward = dir == 0 ? ty : dir == 1 ? -ty : dir == 2 ? -tx : tx;
        int across = Math.abs(dir < 2 ? tx : ty);
        if (forward <= 0 || forward > GIANT_TRIGGER_TILES * ts || across > ts * 3 / 2) return false;
        attacking = true;
        giantSlash = true;
        giantFired = false;
        attackTimer = 0;
        attackHitDone = true;
        attackStyle = 1;                  // gaya tebas: frame pertamanya pedang terangkat
        moving = false;
        return true;
    }

    private void updateGiantSlash() {
        attackTimer++;
        int released = attackTimer - GIANT_WINDUP_TICKS;
        if (!giantFired && released >= GIANT_FIRE_AFTER) {
            giantFired = true;
            gp.playSEAt(this, "AxeSlash.wav");
            GiantSlash.spawn(gp, this, dir);
        }
        if (released >= GIANT_TOTAL_AFTER) {
            attacking = false;
            giantSlash = false;
            attackCooldown = ATTACK_COOLDOWN;
            specialCooldown = GIANT_COOLDOWN;
        }
    }

    /** Frame ayunan tebasan raksasa: tahan di frame 0 selama GIANT_WINDUP_TICKS, sisanya 5 tick per frame. */
    private int giantFrame() {
        int released = attackTimer - GIANT_WINDUP_TICKS;
        return released < 0 ? 0 : Math.min(3, 1 + released / 5);
    }

    /** Lukai player / pahlawan (Juggernaut, Nyx, Hellflame) oleh serangan Guardian ini. */
    void hurt(Entity target, int damage) {
        if (target instanceof player) ((player) target).takeDamageFrom(damage, this);   // kena DEF / armor / dodge player
        else target.takeDamageFromGuardian(damage, this);
    }

    /** Satu ayunan: timing dan animasi tetap sama, tetapi targetnya monster yang sedang dikunci. */
    private void updateAttack(Entity target) {
        attackTimer++;
        int role = role();
        if (!attackHitDone && attackTimer >= ATTACK_HIT_TICK) {
            attackHitDone = true;
            if (role == WarLook.MAGE) {
                castBolt(target);
            } else {
                gp.playSEAt(this, attackStyle == 0 ? "SwordSfx1.wav" : "SwordSfx2.wav");
                boolean heavy = role == WarLook.SWORDSMAN && attackStyle == 1;   // tebasan berat cuma punya swordsman
                if (target != null && !target.isDead && target.life > 0
                        && swordBox(heavy).intersects(entityBox(target))) {
                    int base = baseDamage(target);
                    strike(target, heavy ? base * 3 / 2 : base);
                }
            }
        }
        if (attackTimer >= ATTACK_TICKS) {
            attacking = false;
            attackCooldown = role == WarLook.MAGE ? MAGE_COOLDOWN : ATTACK_COOLDOWN;
        }
    }

    /** Guardian merah yang memukul player / pahlawan tetap pakai angka lama; lawan monster dan Guardian pakai angka kelas. */
    private int baseDamage(Entity target) {
        if (hostile && !(target instanceof Guardian)) return target instanceof player ? HOSTILE_DAMAGE : ATTACK_DAMAGE;
        return ROLE_DAMAGE[role()];
    }

    /** Lukai target dan catat jasa bunuhnya ke Guardian ini. */
    private void strike(Entity target, int damage) {
        if (target instanceof player) {
            ((player) target).takeDamageFrom(damage, this);   // kena DEF / armor / dodge player seperti monster biasa
            return;
        }
        Guardian previous = gp.guardianRewardSource;
        Guardian previousCredit = target.guardianKillCredit;
        boolean previousHiredCredit = target.guardianKillWasHired;
        if (target.life <= damage) {
            target.guardianKillCredit = this;
            target.guardianKillWasHired = isHired();
        }
        gp.guardianRewardSource = this;
        try {
            target.takeDamageFromGuardian(damage, this);
        } finally {
            gp.guardianRewardSource = previous;
            if (target.life > 0 && !target.isDead) {
                target.guardianKillCredit = previousCredit;
                target.guardianKillWasHired = previousHiredCredit;
            }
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

    /**
     * Satu tick jalan ke arah (tx, ty) dengan kecepatan `speed` px/tick. Geraknya lurus ke tujuan, jadi serong kalau kedua sumbu
     * sama-sama jauh (sisa pecahan piksel ditabung di accX / accY). Tiap sumbu dicek collision sendiri, jadi kalau satu sumbu
     * mentok dia tetap meluncur di sumbu satunya. Return false = mentok total.
     * faceMovement: hadap mengikuti arah gerak (patroli); false = hadap diatur pemanggil (pas ngelawan, hadap ke target).
     */
    private boolean moveToward(int tx, int ty, double speed, boolean near, boolean faceMovement) {
        double len = Math.hypot(tx, ty);
        if (len < 1) return false;
        double step = Math.min(speed, len);
        accX += tx / len * step;
        accY += ty / len * step;
        int mx = (int) accX, my = (int) accY;     // dibulatkan ke arah nol, jadi nggak pernah kebablasan
        accX -= mx;
        accY -= my;
        if (mx == 0 && my == 0) {                 // jalan pelan serong, belum genap 1 piksel: bukan mentok, KECUALI piksel berikutnya memang buntu
            boolean free = (tx != 0 && !blockedAt(x + Integer.signum(tx), y, near))
                    || (ty != 0 && !blockedAt(x, y + Integer.signum(ty), near));
            if (!free) {                          // dulu di sini selalu return true: menempel ke objek tetap dianggap "jalan" (walk + stuck nggak pernah naik)
                accX = 0;
                accY = 0;
                return false;
            }
            if (faceMovement) faceToward(tx, ty);
            return true;
        }
        int movedX = stepAxis(mx, true, near), movedY = stepAxis(my, false, near);
        if (movedX == 0 && movedY == 0) {
            accX = 0;
            accY = 0;
            return false;
        }
        if (faceMovement) {
            // Hadap ikut ARAH TUJUAN (tx, ty), bukan piksel yang kebetulan bergerak di tick ini. Jalan serong kecepatan 1 geser
            // sumbu X di satu tick dan sumbu Y di tick berikutnya, jadi kalau hadap diambil dari piksel itu hasilnya
            // depan-kiri-depan-kiri. Cuma kalau satu sumbu benar-benar mentok (nyusur tembok) hadap ikut sumbu yang jalan,
            // sama kayak player.moveWithCollision().
            boolean blockedX = mx != 0 && movedX == 0, blockedY = my != 0 && movedY == 0;
            if (blockedX && !blockedY) faceToward(0, ty);
            else if (blockedY && !blockedX) faceToward(tx, 0);
            else faceToward(tx, ty);
        }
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

    /**
     * Hadap ke arah vektor (vx, vy) dengan aturan 8 arah kayak player: serong (kanan-atas, kiri-bawah, dst.) selalu menghadap
     * kiri/kanan seperti player yang menekan dua tombol arah, dan atas/bawah cuma kalau vektornya hampir lurus vertikal.
     * Histeresis di batas sektor mencegah hadap berganti-ganti pada gerak serong yang sedikit goyang.
     */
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
            if (!homeLand(gen, c, r) || !solidLand(gen, c, r)) continue;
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
        return homeLand(gen, c, r);
    }

    /** Daratan tempat Guardian ini boleh berada: biru = utara sungai, merah = selatan sungai. */
    private boolean homeLand(WorldGen gen, int c, int r) {
        return hostile ? gen.isLowerMainland(c, r) : gen.isUpperMainland(c, r);
    }

    /** Perang boleh berlangsung di daratan kedua kerajaan, bukan hanya wilayah patroli asal. */
    private boolean anyLandAt(int px, int py) {
        WorldGen gen = gp.tileM.gen;
        if (gen == null) return true;
        int ts = gp.tileSize, c = (px + ts / 2) / ts, r = (py + ts) / ts;
        return c >= 4 && r >= 4 && c < WorldGen.WORLD_COLS - 4 && r < WorldGen.WORLD_ROWS - 4
                && gen.isLand(c, r) && !gen.isVoid(c, r);
    }

    /** Kalau lagi nabrak sesuatu, geser ke spot kosong terdekat (spiral). */
    private void unstick() {
        if (!gp.colision.isBlockedByWorld(solidArea, x, y)) return;
        final int[][] around = { {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1} };
        for (int ring = 1; ring <= 40; ring++) {
            for (int[] o : around) {
                int nx = x + o[0] * ring * 8, ny = y + o[1] * ring * 8;
                if (!gp.colision.isBlockedByWorld(solidArea, nx, ny) && (kingdomWar ? anyLandAt(nx, ny) : landAt(nx, ny))) {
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
        GuardianLook look = look();
        if (isDead) {
            img = look.dead[dir][Math.min(look.dead[dir].length - 1, deadTimer / 8)];
        } else if (attacking) {
            int f = giantSlash ? giantFrame() : Math.min(3, attackTimer / 5);
            img = look.attack[dir][attackStyle][f];
            blade = look.swordFx[dir][attackStyle][f];
        } else {
            img = moving ? look.walk[dir][(animTick / 7) % look.walk[dir].length]
                         : look.idle[dir][(animTick / 45) % look.idle[dir].length];
        }
        Gfx.Fx.sprite(g2, hitFlashTimer > 0 ? HitFlash.whiteVersion(img) : img, drawX, drawY, size, size);
        if (blade != null) g2.drawImage(blade, drawX, drawY, size, size, null);
        g2.setComposite(oldComp);
        drawBolt(g2);
        if (isDead) return;

        // bar HP (muncul kalau sudah pernah kena)
        if (life < maxLife && (!isHostile() || Main.GameSettings.showEnemyHealthBars())) {
            int barW = 40, barH = 5, bx = drawX + size / 2 - barW / 2, by = drawY - 20;
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(bx, by, barW, barH);
            g2.setColor(new Color(200, 50, 50));
            g2.fillRect(bx, by, (int) ((double) life / maxLife * barW), barH);
        }

        int dx = x - gp.player.x, dy = y - gp.player.y;
        if (isAngry || (Math.abs(dx) < TAG_TILES * ts && Math.abs(dy) < TAG_TILES * ts)) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            String tag = name;
            int tx = drawX + (size - fm.stringWidth(tag)) / 2, ty = drawY - 2;   // di atas ujung jambul
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(tag, tx + 1, ty + 1);
            g2.setColor(hostile ? new Color(255, isAngry ? 70 : 100, isAngry ? 70 : 100)
                                : isAngry ? new Color(255, 120, 120) : new Color(150, 195, 255));
            g2.drawString(tag, tx, ty);
        }
    }
}
