package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;
import Object.Weapon;
import bahan.RoyalCastle;

/**
 * Rakyat di lingkar desa (antara parit istana dan parit luar). Sama seperti MarketFolk / ElfVillager: cuma sprite, tanpa stat,
 * bisa ditembus. Ada yang lalu-lalang di jalan keliling, warga desa, pejalan di padang, dan pasangan yang ngobrol.
 * Semua tetap bergerak walau jauh dari player (kalau dibekukan, layar lama-lama kosong); collision baru dicek saat dekat.
 *
 * Jam malam: sore hari mereka pulang satu per satu lewat jalan keliling ke rumah di desa terdekat, jadi makin malam makin
 * sepi. Yang telat masih di luar waktu zombie muncul (18:00) dan bisa diserang sampai tumbang. Pagi keluar lagi.
 * Kalau melihat monster di dekatnya mereka teriak dan lari menjauh (malam: sekalian pulang). Kalau ada pahlawan di dekat
 * situ mereka malah lari ke pahlawan itu dan berlindung di belakangnya. Sebagian juga masuk ke istana lewat gerbang selatan.
 */
public class Townsfolk {

    // ---- angka gampang diubah di sini (40 tick = 1 detik)
    private static final int ROAD_WALKERS = 64, PER_VILLAGE = 10, STROLLERS = 40, CHAT_PAIRS_PER_VILLAGE = 2;
    private static final int LINE_TICKS = 120;
    private static final int CASTLE_VISITORS = 12;              // yang mulai dari dalam istana
    private static final int HERO_RADIUS = 9 * 48;
    private static final String[] HERO_JOY = { "A hero! I feel safe now.", "Look, it's a hero!", "We're lucky you're here!",
            "Nothing to fear now!" };
    private static final String[] HERO_HELP = { "Hero, save me!", "Stay close to the hero!", "Thank goodness, a hero!" };
    // jam dalam menit game (1 menit game = 60 tick)
    private static final int CURFEW_FIRST = 16 * 60 + 30, DARK = 18 * 60;
    private static final int WAKE_FIRST = 6 * 60, WAKE_SPREAD = 90;
    private static final int CORPSE_TICKS = 400, FADE_TICKS = 80;
    private static final double RUN_SPEED = 1.8;                 // lari kalau sudah gelap
    private static final double FLEE_SPEED = 2.4;                // lari ketakutan; zombie cuma 1.5
    private static final int SEE_RADIUS = 6 * 48, CLOSE_RADIUS = 4 * 48, ALARM_TICKS = 160;
    private static final int[] VILLAGE_NODE = { 7, 3, 1 };   // simpul tiap desa (istana bukan tempat tinggal warga)

    private static final String[] LATE = { "It's getting dark!", "I must get home!", "Hurry, hurry!", "They come at night..." };
    private static final String[] PANIC = { "Zombie!!", "Help me!", "Aaah!", "Guards!" };

    private enum Phase { OUT, GOING_HOME, INSIDE, COMING_OUT, DOWN }

    /** Simpul jalan keliling {kolom, baris}. Juga dipakai patroli penjaga (Guardian.spawnTownPatrol). */
    static final double[][] NODES = {
        {610.5, 61.5}, {704.5, 61.5}, {798.5, 61.5}, {798.5, 161.5}, {798.5, 243.5},
        {701, 243.5}, {610.5, 243.5}, {610.5, 151.5},
        {701, 222}, {701, 256},                         // jembatan istana & gerbang selatan
        {701, 170}, {696, 158}, {696, 128}, {700.5, 122},   // 10-13: dalam istana (memutari air mancur & portal) sampai tangga
        {684.5, 170}, {684.5, 141} };                   // 14-15: lorong pasar
    private static final int[][] LINKS = { {1, 7}, {0, 2}, {1, 3}, {2, 4}, {3, 5}, {4, 6, 8, 9}, {5, 7}, {6, 0}, {5, 10}, {5},
        {8, 11, 14}, {10, 12}, {11, 13}, {12}, {10, 15}, {14} };

    /** Desa di lingkar: {kolom, baris, radius x, radius y}; sama dengan Village.SITES. */
    static final int[][] VILLAGES = { {606, 150, 17, 24}, {794, 160, 17, 24}, {700, 60, 26, 17} };

    private static final PlayerLook[] LOOKS = { PlayerLook.TOWN_ROSE, PlayerLook.TOWN_SKY, PlayerLook.TOWN_SAND,
            PlayerLook.TOWN_MOSS, PlayerLook.TOWN_PLUM, PlayerLook.KID, PlayerLook.VENDOR_RED, PlayerLook.VENDOR_BLUE,
            PlayerLook.VENDOR_GREEN, PlayerLook.VENDOR_OCHRE };

    private static final String[] GREETS = { "Good day!", "Lovely weather.", "The market is busy today.",
            "Stay safe, traveler.", "The guards are on watch.", "I need more firewood.", "Have you eaten?",
            "Long live the kingdom!", "Off to the fields.", "Watch your step!" };
    private static final String[][] TALKS = {
        { "Did you sell your harvest?", "All of it, before noon.", "Then you buy the bread." },
        { "I feel safe with the guards around.", "Me too.", "Even the nights are quiet." },
        { "My kid wants to be a knight.", "Start him with a wooden sword.", "He already broke two." },
        { "Have you seen the castle gate?", "Taller every time I look.", "You're just getting shorter." } };

    private enum Kind { ROAD, VILLAGE, STROLL, CHAT }

    private final GamePanel gp;
    private final Random rnd;
    private final PlayerLook look;
    private final Kind kind;
    public double x, y;
    private double tx, ty, speed = 1;
    private double offX, offY;                  // geseran jalur biar tidak berbaris satu garis
    private double homeX, homeY, radX, radY;    // daerah jalan (piksel)
    private int node, prevNode;
    private String dir = "down";
    private boolean walking, wasNear;
    private int timer, tick, blocked, detour, detourSide = 1;
    private Townsfolk partner;
    private boolean leader;
    private int talk, line = -1;
    private String bubble;
    private int bubbleTicks;
    private Phase phase = Phase.OUT;
    private final int curfew, wake;             // menit game
    private int maxHp, power, attackDelay;   // tiap warga beda: nyawa, tenaga tebasan, jeda tebas
    private String wantDir = "down";
    private int wantTicks;
    private int hp, downTicks, ghost, lastMinute = -1;
    private final List<double[]> way = new ArrayList<>();   // titik-titik menuju pintu rumah (piksel)
    private int wayAt;
    private double dayX, dayY;                  // posisi sebelum pulang, dituju lagi besok pagi
    private boolean scared;                     // habis lihat / diserang bahaya malam: nggak keluar lagi sampai pagi
    private int alarm;                          // >0: lagi panik
    private double threatX, threatY;            // posisi bahaya terakhir yang terlihat
    private boolean running;
    private Entity refuge;                      // pahlawan tempat berlindung
    private int joyCooldown;
    static List<List<double[]>> doors;
    private boolean armed;                      // punya pedang (beli di pasar)
    private int attackCooldown, swing;
    private Entity swingTarget;
    /** Warga anomali: mestinya jadi penjaga istana, tapi memilih hidup sebagai warga. */
    private enum Role { NONE, MAGE, BLADE, TANK }
    private Role role = Role.NONE;
    private static final int ANOMALY_PERCENT = 4;       // sekitar 4 dari 100 warga
    private Entity duel, orbTarget;
    private boolean retreat;                    // anomali sekarat: satu-satunya alasan dia masuk rumah
    private double orbX, orbY;
    private java.awt.image.BufferedImage shieldSheet;
    private int commit;                         // sisa tick memegang arah kabur
    private double pushX, pushY;                // dorongan menjauhi warga lain
    private static final int SWING_TICKS = 20;  // 4 frame x 5 tick, sama dengan tebasan player
    private final List<double[]> threats = new ArrayList<>();
    private double fleeX, fleeY, clearance;     // arah kabur terpilih & seberapa lega celahnya
    static final int[] RUN_ORDER = { 0, 1, 2, 1 };   // sama dengan RUN_ANIM_ORDER player
    private static Weapon sword;         // gambar pedang yang sama dengan punya player
    private static final int CORNERED = 62;     // celah di bawah ini (px) = terdesak
    private static final int AWE_RADIUS = 5 * 48;

    private Townsfolk(GamePanel gp, Kind kind, long seed) {
        this.gp = gp;
        this.kind = kind;
        rnd = new Random(seed * 7919L + 31);
        look = LOOKS[rnd.nextInt(LOOKS.length)];
        speed = 0.8 + rnd.nextDouble() * 0.6;
        tick = rnd.nextInt(400);
        int roll = rnd.nextInt(100);            // kebanyakan pulang sebelum gelap, sebagian telat, sedikit bandel
        curfew = roll < 75 ? CURFEW_FIRST + rnd.nextInt(DARK - CURFEW_FIRST)
                : roll < 92 ? DARK + rnd.nextInt(60) : DARK + 60 + rnd.nextInt(120);
        wake = WAKE_FIRST + rnd.nextInt(WAKE_SPREAD);
        maxHp = 40 + rnd.nextInt(161);          // 40..200 (zombie memukul 15: sekitar 3 sampai 14 pukulan)
        hp = maxHp;
        power = 8 + rnd.nextInt(38);            // 8..45 per tebasan
        attackDelay = 28 + rnd.nextInt(25);
        armed = rnd.nextInt(100) < 8;
        if (kind != Kind.CHAT && rnd.nextInt(100) < ANOMALY_PERCENT) {
            role = Role.values()[1 + rnd.nextInt(3)];
            armed = role != Role.MAGE;
            // Ex-Guard selalu di bawah penjaga asli: nyawa (Guardian 3000 / merah 2500) dan damage (Guardian 100 / 70 / 90)
            maxHp = role == Role.TANK ? 2200 : role == Role.BLADE ? 900 : 600;
            power = role == Role.TANK ? 45 : role == Role.BLADE ? 55 : 60;
            attackDelay = role == Role.BLADE ? 24 : role == Role.MAGE ? 60 : 36;
            hp = maxHp;
            if (role == Role.TANK) shieldSheet = shield(rnd.nextBoolean() ? "HeavyShield" : "MediumShield");
        }           // sebagian sudah beli sebelumnya
    }

    public static List<Townsfolk> spawnAll(GamePanel gp) {
        List<Townsfolk> list = new ArrayList<>();
        int ts = gp.tileSize;
        doors = new ArrayList<>();
        for (int v = 0; v < VILLAGES.length; v++) doors.add(bahan.Village.homeDoors(gp.tileM.gen, v));
        for (int i = 0; i < ROAD_WALKERS; i++) {
            Townsfolk t = new Townsfolk(gp, Kind.ROAD, list.size());
            int a = i % 8, b = LINKS[a][LINKS[a].length > 1 ? 1 : 0];     // disebar rata di 8 ruas keliling
            if (a == 7) b = 0;
            if (a == 5) b = 6;
            if (i % 2 == 1) { int s = a; a = b; b = s; }
            t.offX = (t.rnd.nextDouble() - 0.5) * 3 * ts;
            t.offY = (t.rnd.nextDouble() - 0.5) * 3 * ts;
            double f = t.rnd.nextDouble();
            t.prevNode = a;
            t.node = b;
            t.x = px(NODES[a][0] + (NODES[b][0] - NODES[a][0]) * f, ts) + t.offX;
            t.y = py(NODES[a][1] + (NODES[b][1] - NODES[a][1]) * f, ts) + t.offY;
            t.aimNode();
            list.add(t);
        }
        for (int i = 0; i < CASTLE_VISITORS; i++) {
            Townsfolk t = new Townsfolk(gp, Kind.ROAD, list.size());
            int[][] edges = { {8, 10}, {10, 11}, {11, 12}, {12, 13}, {10, 14}, {14, 15} };
            int[] e = edges[i % edges.length];
            t.offX = (t.rnd.nextDouble() - 0.5) * 3 * ts;
            t.offY = (t.rnd.nextDouble() - 0.5) * 3 * ts;
            double f = t.rnd.nextDouble();
            t.prevNode = e[i / edges.length % 2];
            t.node = e[1 - i / edges.length % 2];
            t.x = px(NODES[e[0]][0] + (NODES[e[1]][0] - NODES[e[0]][0]) * f, ts) + t.offX * 0.3;
            t.y = py(NODES[e[0]][1] + (NODES[e[1]][1] - NODES[e[0]][1]) * f, ts) + t.offY * 0.3;
            t.aimNode();
            list.add(t);
        }
        for (int[] v : VILLAGES) {
            for (int i = 0; i < PER_VILLAGE; i++) {
                Townsfolk t = new Townsfolk(gp, Kind.VILLAGE, list.size());
                t.area(px(v[0], ts), py(v[1], ts), (v[2] - 2) * ts, (v[3] - 2) * ts);
                t.placeInArea();
                list.add(t);
            }
            for (int i = 0; i < CHAT_PAIRS_PER_VILLAGE; i++) {
                Townsfolk a = new Townsfolk(gp, Kind.CHAT, list.size()), b = new Townsfolk(gp, Kind.CHAT, list.size() + 1);
                a.area(px(v[0], ts), py(v[1], ts), (v[2] - 4) * ts, (v[3] - 4) * ts);
                a.placeInArea();
                b.x = a.x + ts * 1.2;
                b.y = a.y;
                a.dir = "right";
                b.dir = "left";
                a.partner = b;
                b.partner = a;
                a.leader = true;
                a.talk = i;
                a.timer = a.rnd.nextInt(200);
                list.add(a);
                list.add(b);
            }
        }
        for (int i = 0; i < STROLLERS; i++) {
            Townsfolk t = new Townsfolk(gp, Kind.STROLL, list.size());
            int c = 0, r = 0;
            for (int tries = 0; tries < 60; tries++) {
                c = RoyalCastle.OX0 + 4 + t.rnd.nextInt(RoyalCastle.OX1 - RoyalCastle.OX0 - 8);
                r = RoyalCastle.OY0 + 4 + t.rnd.nextInt(RoyalCastle.OY1 - RoyalCastle.OY0 - 8);
                if (inRing(c, r)) break;
            }
            t.area(px(c, ts), py(r, ts), 9 * ts, 9 * ts);
            t.x = t.tx = t.homeX;
            t.y = t.ty = t.homeY;
            t.timer = t.rnd.nextInt(160);
            list.add(t);
        }
        return list;
    }

    private static double px(double col, int ts) { return col * ts - ts / 2; }
    private static double py(double row, int ts) { return row * ts - ts * 2 / 3; }

    /** Tile di daratan lingkar desa (bukan pulau istana / parit dalam). */
    static boolean inRing(double c, double r) {
        int m = RoyalCastle.MOAT + 3;
        if (c < RoyalCastle.OX0 + 3 || c > RoyalCastle.OX1 - 3 || r < RoyalCastle.OY0 + 3 || r > RoyalCastle.OY1 - 3) return false;
        return c < RoyalCastle.X0 - m || c > RoyalCastle.X1 + m || r < RoyalCastle.Y0 - m || r > RoyalCastle.Y1 + m;
    }

    private void area(double cx, double cy, double rx, double ry) {
        homeX = cx;
        homeY = cy;
        radX = rx;
        radY = ry;
    }

    private void placeInArea() {
        for (int i = 0; i < 30; i++) {
            x = homeX + (rnd.nextDouble() * 2 - 1) * radX * 0.9;
            y = homeY + (rnd.nextDouble() * 2 - 1) * radY * 0.9;
            if (freeStatic(x, y)) break;
        }
        tx = x;
        ty = y;
        timer = rnd.nextInt(160);
    }

    private void aimNode() {
        double k = node >= 10 ? 0.3 : 1;            // di dalam istana jalurnya lebih sempit
        tx = px(NODES[node][0], gp.tileSize) + offX * k;
        ty = py(NODES[node][1], gp.tileSize) + offY * k;
    }

    // ================================================================== logika

    public void update() {
        tick++;
        if (bubbleTicks > 0) bubbleTicks--;
        if (attackCooldown > 0) attackCooldown--;
        if (swing > 0) swing--;
        if (role != Role.NONE) recover();
        schedule();
        if (phase == Phase.INSIDE) {
            orbTarget = null;
            return;
        }
        flyOrb();
        if (swing > 0 && phase != Phase.DOWN) {       // lagi menebas: diam di tempat sampai ayunan selesai
            walking = false;
            if (swing == SWING_TICKS / 2 && swingTarget != null) strike();
            return;
        }
        if (phase == Phase.DOWN) {
            walking = false;
            if (++downTicks > CORPSE_TICKS) phase = Phase.INSIDE;      // diurus; keluar lagi besok pagi
            return;
        }
        boolean near = Math.abs(x - gp.player.x) < gp.screenWidth && Math.abs(y - gp.player.y) < gp.screenHeight;
        if (near && !wasNear) unstick();
        wasNear = near;
        if ((tick % 6) == 0 && Math.abs(x - gp.player.x) < gp.screenWidth * 2 && Math.abs(y - gp.player.y) < gp.screenHeight * 2)
            lookForDanger();
        // anomali yang masih kuat tidak pernah kabur: ketemu musuh langsung diserang
        if (role != Role.NONE && !retreat && phase != Phase.GOING_HOME && combat()) return;
        if (joyCooldown > 0) joyCooldown--;
        if (near && alarm == 0 && joyCooldown == 0 && (tick % 6) == 0) greetHero();
        if (alarm > 0) {
            if (--alarm == 0) refuge = null;
            else if ((role == Role.NONE || retreat) && escape()) return;
        }
        if (near && kind != Kind.CHAT) spreadOut();
        if (phase == Phase.OUT && near && awe()) return;
        if (phase != Phase.OUT) {
            followWay(near);
            return;
        }
        if (kind == Kind.CHAT) {
            walking = false;
            if (leader && near && !night() && partner.phase == Phase.OUT) converse();
            return;
        }
        if (timer > 0) {
            timer--;
            walking = false;
            return;
        }
        double dx = tx - x, dy = ty - y, d = Math.hypot(dx, dy);
        if (d <= 2) {
            arrive();
            return;
        }
        step(dx / d * speed, dy / d * speed, near);
        // sesekali berhenti sebentar, kadang menyapa
        if (rnd.nextInt(700) == 0) {
            timer = 40 + rnd.nextInt(120);
            dir = "down";
            if (near && rnd.nextBoolean()) say(GREETS[rnd.nextInt(GREETS.length)], 90);
        }
    }

    // ================================================================== bahaya

    private void lookForDanger() {
        double best = (double) SEE_RADIUS * SEE_RADIUS;
        Entity seen = null;
        threats.clear();
        for (Entity m : gp.monsters) {
            if (m == null || m.isDead || m.life <= 0 || m.solidArea == null) continue;
            double dx = m.x + m.solidArea.x + m.solidArea.width / 2 - centerX();
            double dy = m.y + m.solidArea.y + m.solidArea.height / 2 - centerY();
            if (dx * dx + dy * dy < (double) SEE_RADIUS * SEE_RADIUS) threats.add(new double[] { dx + centerX(), dy + centerY() });
            if (dx * dx + dy * dy < best) {
                best = dx * dx + dy * dy;
                seen = m;
            }
        }
        if (seen == null || (role != Role.NONE && !retreat)) return;     // anomali: urusannya combat()
        threatX = seen.x + seen.solidArea.x + seen.solidArea.width / 2;
        threatY = seen.y + seen.solidArea.y + seen.solidArea.height / 2;
        if (alarm == 0 && bubbleTicks == 0) say(PANIC[rnd.nextInt(PANIC.length)], 60);
        alarm = ALARM_TICKS;
        timer = 0;
        int hour = gp.world.hour;
        if (hour >= 17 || hour < 6) {                      // bahaya malam: pulang dan jangan keluar lagi
            scared = true;
            if (phase == Phase.OUT || phase == Phase.COMING_OUT) goHome();
        }
    }

    // ================================================================== pahlawan

    private Entity nearestHero(double radius) {
        Entity found = null;
        double best = radius * radius;
        for (Entity h : new Entity[] { gp.juggernaut, gp.nyx, gp.hellflame, gp.swordTaoist, gp.elf, gp.knifeThrower, gp.pendekar }) {
            if (!Tamed.MinionTargeting.heroTargetable(gp, h)) continue;
            double dx = Tamed.MinionTargeting.centerX(h) - centerX(), dy = Tamed.MinionTargeting.centerY(h) - centerY();
            if (dx * dx + dy * dy < best) {
                best = dx * dx + dy * dy;
                found = h;
            }
        }
        return found;
    }

    /** Lagi aman dan melihat pahlawan: berhenti sebentar, menoleh, kelihatan senang. */
    private void greetHero() {
        if (kind == Kind.CHAT || phase != Phase.OUT) return;
        Entity h = nearestHero(5 * gp.tileSize);
        if (h == null || h == gp.juggernaut) return;
        joyCooldown = 900 + rnd.nextInt(900);
        if (rnd.nextInt(3) != 0) return;            // tidak semua orang sekaligus
        face(h);
        timer = 70;
        say(HERO_JOY[rnd.nextInt(HERO_JOY.length)], 90);
    }

    private void face(Entity e) {
        double dx = Tamed.MinionTargeting.centerX(e) - centerX(), dy = Tamed.MinionTargeting.centerY(e) - centerY();
        dir = Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? "left" : "right") : (dy < 0 ? "up" : "down");
    }

    /** Lari ke pahlawan, berdiri di belakangnya (sisi yang jauh dari bahaya). false = pahlawannya sudah tidak ada. */
    private boolean shelter() {
        if (!Tamed.MinionTargeting.heroTargetable(gp, refuge)) {
            refuge = null;
            return false;
        }
        double hx = Tamed.MinionTargeting.centerX(refuge), hy = Tamed.MinionTargeting.centerY(refuge);
        double ax = hx - threatX, ay = hy - threatY, d = Math.max(1, Math.hypot(ax, ay));
        double gx = hx + ax / d * (refuge == gp.juggernaut ? 130 : 56) + offsetSpread(0), gy = hy + ay / d * (refuge == gp.juggernaut ? 130 : 56) + offsetSpread(1);
        double dx = gx - centerX(), dy = gy - centerY(), left = Math.hypot(dx, dy);
        if (left > 14) step(dx / left * FLEE_SPEED, dy / left * FLEE_SPEED, true);
        else {
            walking = false;
            face(refuge);
        }
        return true;
    }

    /** Geseran tetap per orang biar yang berlindung tidak menumpuk di satu titik. */
    private double offsetSpread(int axis) { return ((curfew * (axis == 0 ? 37 : 91) + wake) % 61) - 30; }

    /**
     * Kabur lewat celah di antara zombie, atau menerobos kalau dikepung; yang bersenjata dan terdesak melawan.
     * Arah yang sudah dipilih dipegang dulu (tidak dihitung ulang tiap saat) supaya tidak bolak-balik di tempat.
     * false = bahayanya sudah agak jauh, lanjut jalan pulang biasa.
     */
    private boolean escape() {
        double nearest = Double.MAX_VALUE;
        for (double[] t : threats) nearest = Math.min(nearest, Math.hypot(t[0] - centerX(), t[1] - centerY()));
        if (commit > 0) commit--;
        else {
            if (phase == Phase.GOING_HOME && wayAt < way.size() && nearest > CLOSE_RADIUS) return false;
            pickGap();
            if (clearance < CORNERED && armed && fight()) return true;
            commit = clearance < CORNERED ? 60 : 24;      // menerobos: pegang arah lebih lama
        }
        double nx = x + fleeX * FLEE_SPEED, ny = y + fleeY * FLEE_SPEED;
        if ((fleeX != 0 || fleeY != 0) && free(nx, ny)) move(nx, ny);   // zombie tidak menghalangi, cuma tembok / air
        else {
            pickGap();
            commit = 24;
            if (clearance == 0) {                         // benar-benar buntu
                walking = false;
                if (armed) fight();
                else if (!free(x, y)) unstick();
            }
        }
        return true;
    }

    private boolean dying() { return hp <= maxHp / 4; }

    /** Sekarat = mundur ke rumah; di sana pulih sampai 80% baru keluar lagi. */
    private void recover() {
        if (phase == Phase.DOWN || hp <= 0) return;
        if (tick % 20 == 0 && (phase == Phase.INSIDE || (!retreat && alarm == 0))) hp = Math.min(maxHp, hp + maxHp / 100);
        if (dying()) retreat = true;
        else if (phase == Phase.INSIDE && hp >= maxHp * 8 / 10) retreat = false;
    }

    private static boolean alive(Entity e) { return e != null && RoyalWizard.isLive(e); }

    /** Musuh terdekat (monster atau penjaga musuh) dalam radius, atau null. */
    private Entity nearestFoe(double radius) {
        Entity best = null;
        double bestD = radius;
        for (Entity m : gp.monsters)
            if (alive(m) && distanceTo(m) < bestD) {
                best = m;
                bestD = distanceTo(m);
            }
        for (Entity g : gp.guardians)
            if (alive(g) && ((Guardian) g).isHostile() && distanceTo(g) < bestD) {
                best = g;
                bestD = distanceTo(g);
            }
        return best;
    }

    /** Anomali tidak kabur: mendatangi musuh terdekat dan melawan. false = tidak ada musuh di sekitar. */
    private boolean combat() {
        if (duel != null && (!alive(duel) || distanceTo(duel) > 8 * 48)) duel = null;
        if (duel == null && tick % 6 == 0) duel = nearestFoe(7 * 48);
        if (duel == null) return false;
        double dx = Tamed.MinionTargeting.centerX(duel) - centerX(), dy = Tamed.MinionTargeting.centerY(duel) - centerY();
        double d = Math.max(1, Math.hypot(dx, dy));
        boolean mage = role == Role.MAGE;
        if (d <= (mage ? 5 * 48 : 70)) {
            walking = false;
            if (attackCooldown == 0 && orbTarget == null) attack(duel);
            return true;
        }
        double mx = dx / d * FLEE_SPEED, my = dy / d * FLEE_SPEED;
        if (free(x + mx, y + my)) move(x + mx, y + my);
        else if (Math.abs(mx) > 0.3 && free(x + mx, y)) move(x + mx, y);     // susur tembok, jangan mundur
        else if (Math.abs(my) > 0.3 && free(x, y + my)) move(x, y + my);
        else walking = false;
        return true;
    }

    private void attack(Entity foe) {
        face(foe);
        attackCooldown = attackDelay;
        swing = SWING_TICKS;
        swingTarget = foe;
    }

    private double distanceTo(Entity m) {
        return Math.hypot(Tamed.MinionTargeting.centerX(m) - centerX(), Tamed.MinionTargeting.centerY(m) - centerY());
    }

    private void damage(Entity foe) {
        foe.noRewardKill = true;                    // warga bukan pengikut: kill-nya nggak ngasih apa-apa
        if (foe instanceof Zombie) ((Zombie) foe).hurtByVillager(power);
        else foe.takeDamageFromGuardian(power, null);
        if (foe.life > 0 && !foe.isDead) foe.noRewardKill = false;
    }

    /** Pukulan kena di tengah ayunan: penyihir melepas bola sihir, ahli pedang menyapu semua yang dekat. */
    private void strike() {
        if (!alive(swingTarget)) return;
        if (role == Role.MAGE) {
            orbTarget = swingTarget;
            orbX = centerX();
            orbY = centerY() - 16;
        } else if (role == Role.BLADE) {
            List<Entity> near = new ArrayList<>();
            for (Entity m : gp.monsters) if (alive(m) && distanceTo(m) < 90) near.add(m);
            for (Entity g : gp.guardians) if (alive(g) && ((Guardian) g).isHostile() && distanceTo(g) < 90) near.add(g);
            for (Entity e : near) damage(e);
        } else damage(swingTarget);
    }

    private void flyOrb() {
        if (orbTarget == null) return;
        if (!alive(orbTarget)) {
            orbTarget = null;
            return;
        }
        double dx = Tamed.MinionTargeting.centerX(orbTarget) - orbX, dy = Tamed.MinionTargeting.centerY(orbTarget) - orbY;
        double d = Math.hypot(dx, dy);
        if (d < 14) {
            damage(orbTarget);
            orbTarget = null;
        } else {
            orbX += dx / d * 9;
            orbY += dy / d * 9;
        }
    }

    private static java.awt.image.BufferedImage shield(String name) {
        try (java.io.InputStream in = Townsfolk.class.getResourceAsStream("/Aset/" + name + ".png")) {
            return javax.imageio.ImageIO.read(in);
        } catch (java.io.IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    /** Perisai saat diam / jalan / lari: digenggam di tangan kanan, mengikuti ayunan tangan frame badannya. */
    private void drawShield(Graphics2D g2, String state, int frame, int wx, int wy, int size) {
        // sel lembar shield {kolom, baris}: depan = muka perisai, belakang = sisi dalam, kiri = tampak tepi, kanan = muka miring
        int[] c = "down".equals(dir) ? new int[] { 0, 0 } : "up".equals(dir) ? new int[] { 2, 0 }
                : "left".equals(dir) ? new int[] { 1, 0 } : new int[] { 6, 0 };
        java.awt.image.BufferedImage cell = shieldSheet.getSubimage(c[0] * 64, c[1] * 64, 64, 64);
        Rectangle b = opaque(cell);
        int[] h = hand(look.frame(state, dir, frame), dir);
        double k = size / 64.0;
        g2.drawImage(cell.getSubimage(b.x, b.y, b.width, b.height), wx + (int) ((h[0] - b.width / 2.0) * k),
                wy + (int) ((h[1] - b.height / 2.0) * k), (int) (b.width * k), (int) (b.height * k), null);
    }

    static Rectangle opaque(java.awt.image.BufferedImage img) {
        Rectangle r = null;
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++)
                if ((img.getRGB(x, y) >>> 24) > 100) {
                    if (r == null) r = new Rectangle(x, y, 1, 1);
                    else r.add(new Rectangle(x, y, 1, 1));
                }
        return r;
    }

    /** Titik genggam di frame 64x64: piksel kulit setinggi pinggang di sisi tangan yang memegang. */
    static int[] hand(java.awt.image.BufferedImage body, String dir) {
        int top = opaque(body).y;
        int sumX = 0, sumY = 0, n = 0, edge = "up".equals(dir) || "right".equals(dir) ? -1 : 99;
        boolean rightSide = "up".equals(dir);
        boolean side = "left".equals(dir) || "right".equals(dir);
        for (int y = top + 14; y <= top + 21 && y < 64; y++)
            for (int x = 16; x < 48; x++) {
                int p = body.getRGB(x, y), r = p >> 16 & 255, gr = p >> 8 & 255, bl = p & 255;
                boolean skin = (p >>> 24) > 200 && r > 170 && gr > 110 && r - bl > 40 && gr - bl < 75 && r - gr > 25;
                if (!skin) continue;
                if (!side && (rightSide ? x < 34 : x > 30)) continue;
                sumX += x;
                sumY += y;
                n++;
            }
        if (n == 0)                                                 // tangan tertutup badan: posisi istirahat
            return new int[] { "down".equals(dir) ? 25 : "up".equals(dir) ? 39 : "left".equals(dir) ? 28 : 35, top + 18 };
        int hx = sumX / n, hy = sumY / n;
        if ("down".equals(dir)) hx -= 1;                            // perisai di depan kepalan, sedikit ke luar
        else if ("up".equals(dir)) hx += 1;
        else hx = "left".equals(dir) ? Math.min(hx - 4, 25) : hx + 2;  // menghadap samping: menonjol ke depan
        return new int[] { hx, hy };
    }

    /** Coba 16 arah, pilih yang jalurnya (3 tile ke depan) paling jauh dari semua bahaya. */
    private void pickGap() {
        double best = -1e9;
        clearance = 0;
        double oldX = fleeX, oldY = fleeY;
        fleeX = fleeY = 0;
        boolean homeward = phase == Phase.GOING_HOME && wayAt < way.size();
        double hx = 0, hy = 0;
        if (homeward) {
            double dx = way.get(wayAt)[0] - x, dy = way.get(wayAt)[1] - y, d = Math.max(1, Math.hypot(dx, dy));
            hx = dx / d;
            hy = dy / d;
        }
        List<double[]> danger = threats.isEmpty() ? java.util.Collections.singletonList(new double[] { threatX, threatY }) : threats;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8, ux = Math.cos(a), uy = Math.sin(a);
            if (!free(x + ux * 24, y + uy * 24) || !free(x + ux * 60, y + uy * 60)) continue;
            double room = 1e9;
            for (int k = 1; k <= 3; k++)
                for (double[] t : danger)
                    room = Math.min(room, Math.hypot(centerX() + ux * 48 * k - t[0], centerY() + uy * 48 * k - t[1]));
            double score = Math.min(room, 200) + (ux * hx + uy * hy) * 40 + (ux * oldX + uy * oldY) * 40;     // condong tetap ke arah sebelumnya, tidak zig-zag
            if (score > best) {
                best = score;
                clearance = room;
                fleeX = ux;
                fleeY = uy;
            }
        }
    }

    /** Terdesak dan bersenjata: tebas zombie yang menempel. false = tidak ada zombie dalam jangkauan. */
    private boolean fight() {
        Zombie foe = null;
        double best = 80;
        for (Entity m : gp.monsters) {
            if (!(m instanceof Zombie) || m.isDead || m.life <= 0 || m.solidArea == null) continue;
            double d = Math.hypot(Tamed.MinionTargeting.centerX(m) - centerX(), Tamed.MinionTargeting.centerY(m) - centerY());
            if (d < best) {
                best = d;
                foe = (Zombie) m;
            }
        }
        if (foe == null) return false;
        walking = false;
        if (attackCooldown == 0) attack(foe);
        return true;
    }

    /** Juggernaut disegani: warga minggir, menghadap dia, dan tidak banyak bicara. */
    private boolean awe() {
        Entity j = gp.juggernaut;
        if (!Tamed.MinionTargeting.heroTargetable(gp, j)) return false;
        double dx = centerX() - Tamed.MinionTargeting.centerX(j), dy = centerY() - Tamed.MinionTargeting.centerY(j);
        double d = Math.max(1, Math.hypot(dx, dy));
        if (d > AWE_RADIUS) return false;
        if (d < AWE_RADIUS * 0.7) step(dx / d * 1.2, dy / d * 1.2, true);
        else walking = false;
        face(j);
        if (bubbleTicks == 0 && rnd.nextInt(600) == 0) say("...", 60);
        return true;
    }

    /** Satu orang lagi jadi bersenjata (dipanggil tiap ada warga beli pedang / belati di pasar). */
    static void armOne(GamePanel gp) {
        int n = gp.townsfolk.size();
        for (int i = 0; n > 0 && i < 20; i++) {
            Townsfolk t = gp.townsfolk.get((int) (Math.random() * n));
            if (!t.armed) {
                t.armed = true;
                return;
            }
        }
    }

    // ================================================================== jam malam

    private boolean shouldBeHome(int minute) { return minute >= curfew || minute < wake; }

    private void schedule() {
        int now = gp.world.hour * 60 + gp.world.minute;
        boolean jumped = lastMinute < 0 || Math.floorMod(now - lastMinute, 1440) > 20;   // game baru / load / jam diloncat
        lastMinute = now;
        if (now >= wake && now < CURFEW_FIRST) scared = false;
        boolean home = role != Role.NONE ? retreat || (scared && hp <= 0)
                : scared || shouldBeHome(now) || (inPalace() && now >= CURFEW_FIRST + 30);
        if (jumped) {
            snap(home);
            return;
        }
        if (home && phase == Phase.OUT) goHome();
        else if (home && phase == Phase.COMING_OUT && (role != Role.NONE || now >= curfew)) goHome();
        else if (!home && phase == Phase.INSIDE) comeOut();
    }

    /** Waktu meloncat: langsung taruh di tempat yang semestinya, tanpa jalan dulu. */
    private void snap(boolean home) {
        if (phase != Phase.OUT) {
            if (!way.isEmpty()) {
                x = dayX;
                y = dayY;
            }
            way.clear();
        }
        hp = maxHp;
        retreat = false;
        downTicks = 0;
        ghost = 0;
        alarm = 0;
        refuge = null;
        bubbleTicks = 0;
        walking = false;
        wasNear = false;
        if (home) {
            dayX = x;
            dayY = y;
            phase = Phase.INSIDE;
        } else {
            phase = Phase.OUT;
            if (kind == Kind.ROAD) aimNode();
            else {
                tx = x;
                ty = y;
            }
        }
    }

    private boolean night() { return gp.world.hour >= 17 || gp.world.hour < 6; }

    /** Di halaman istana (dalam parit). */
    private boolean inPalace() {
        double c = (x + 24) / gp.tileSize, r = (y + 32) / gp.tileSize;
        return c > RoyalCastle.X0 && c < RoyalCastle.X1 && r > RoyalCastle.Y0 && r < RoyalCastle.Y1;
    }

    private void goHome() {
        if (phase == Phase.OUT) {
            dayX = x;
            dayY = y;
        }
        planWay();
        phase = Phase.GOING_HOME;
        timer = 0;
        detour = 0;
        blocked = 0;
    }

    /** Pagi: keluar dari pintu yang sama, jalan balik lewat rute semalam. */
    private void comeOut() {
        hp = maxHp;
        downTicks = 0;
        wasNear = false;
        if (way.isEmpty()) {                    // dari awal sudah di dalam: muncul di tempatnya
            phase = Phase.OUT;
            if (kind == Kind.ROAD) aimNode();
            return;
        }
        double[] door = way.get(way.size() - 1);
        x = door[0];
        y = door[1];
        way.remove(way.size() - 1);
        java.util.Collections.reverse(way);
        way.add(new double[] { dayX, dayY });
        wayAt = 0;
        phase = Phase.COMING_OUT;
    }

    /** Rute ke rumah: langsung kalau sudah di desa, kalau tidak lewat jalan keliling (tidak memotong parit). */
    private void planWay() {
        int ts = gp.tileSize;
        way.clear();
        wayAt = 0;
        double col = (x + ts / 2) / ts, row = (y + ts * 2 / 3) / ts;
        int village = -1;
        for (int v = 0; v < VILLAGES.length; v++)
            if (Math.hypot((col - VILLAGES[v][0]) / VILLAGES[v][2], (row - VILLAGES[v][1]) / VILLAGES[v][3]) <= 1.3) village = v;
        if (village < 0) {
            double[][] dist = graph();
            int start = -1;
            double best = Double.MAX_VALUE;
            for (int n = 0; n < NODES.length; n++) {
                for (int v = 0; v < VILLAGE_NODE.length; v++) {
                    double cost = Math.hypot(NODES[n][0] - col, NODES[n][1] - row) + dist[n][VILLAGE_NODE[v]];
                    if (cost < best && clearLine(col, row, NODES[n][0], NODES[n][1])) {
                        best = cost;
                        start = n;
                        village = v;
                    }
                }
            }
            if (start < 0) village = 0;
            else {
                int at = start, end = VILLAGE_NODE[village];
                addNode(at);
                while (at != end) {
                    int next = at;
                    for (int m : LINKS[at])
                        if (Math.abs(length(at, m) + dist[m][end] - dist[at][end]) < 0.01) next = m;
                    if (next == at) break;
                    at = next;
                    addNode(at);
                }
            }
        }
        List<double[]> houses = doors.get(village);
        double[] door = houses.isEmpty() ? NODES[VILLAGE_NODE[village]] : houses.get(rnd.nextInt(houses.size()));
        way.add(new double[] { px(door[0], ts), py(door[1], ts) });
    }

    private void addNode(int n) {
        int ts = gp.tileSize;
        double k = n >= 10 ? 0.2 : 0.5;
        way.add(new double[] { px(NODES[n][0], ts) + offX * k, py(NODES[n][1], ts) + offY * k });
    }

    private static double length(int a, int b) { return Math.hypot(NODES[a][0] - NODES[b][0], NODES[a][1] - NODES[b][1]); }

    private static double[][] graphCache;

    private static double[][] graph() {
        if (graphCache != null) return graphCache;
        int n = NODES.length;
        double[][] d = new double[n][n];
        for (double[] row : d) java.util.Arrays.fill(row, 1e9);
        for (int a = 0; a < n; a++) {
            d[a][a] = 0;
            for (int b : LINKS[a]) d[a][b] = length(a, b);
        }
        for (int k = 0; k < n; k++)
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++) d[i][j] = Math.min(d[i][j], d[i][k] + d[k][j]);
        return graphCache = d;
    }

    private boolean clearLine(double c0, double r0, double c1, double r1) {
        int steps = (int) Math.ceil(Math.hypot(c1 - c0, r1 - r0) / 3);
        for (int i = 1; i < steps; i++)
            if (!gp.tileM.gen.isLand((int) (c0 + (c1 - c0) * i / steps), (int) (r0 + (r1 - r0) * i / steps))) return false;
        return true;
    }

    /** Jalan menyusuri rute (pulang atau berangkat). */
    private void followWay(boolean near) {
        if (wayAt >= way.size()) {
            finishWay();
            return;
        }
        double[] p = way.get(wayAt);
        double dx = p[0] - x, dy = p[1] - y, d = Math.hypot(dx, dy);
        boolean last = wayAt == way.size() - 1;
        if (d <= (last ? 6 : 40)) {
            wayAt++;
            if (wayAt >= way.size()) finishWay();
            return;
        }
        boolean dark = lastMinute >= DARK || lastMinute < WAKE_FIRST || inPalace();
        double v = alarm > 0 ? FLEE_SPEED : dark ? RUN_SPEED : Math.max(1.0, speed);
        if (near && dark && rnd.nextInt(500) == 0) say(LATE[rnd.nextInt(LATE.length)], 90);
        if (ghost > 0) {                        // buntu lama (pagar / sudut rumah): lewati saja
            ghost--;
            move(x + dx / d * v, y + dy / d * v);
        } else step(dx / d * v, dy / d * v, near);
    }

    private void finishWay() {
        walking = false;
        if (phase == Phase.GOING_HOME) phase = Phase.INSIDE;
        else {
            phase = Phase.OUT;
            way.clear();
            if (kind == Kind.ROAD) aimNode();
            else {
                tx = x;
                ty = y;
                if (partner != null) dir = leader ? "right" : "left";
            }
        }
    }

    // ================================================================== diserang zombie

    private boolean exposed() { return phase == Phase.OUT || phase == Phase.GOING_HOME || phase == Phase.COMING_OUT; }

    /** Warga di luar rumah yang paling dekat dengan titik (cx, cy), atau null kalau tidak ada dalam radius. */
    public static Townsfolk nearestPrey(GamePanel gp, double cx, double cy, double radius) {
        Townsfolk best = null;
        double bestSq = radius * radius;
        for (Townsfolk t : gp.townsfolk) {
            double dx = t.centerX() - cx, dy = t.centerY() - cy, sq = dx * dx + dy * dy;
            if (sq < bestSq && t.exposed()) {
                best = t;
                bestSq = sq;
            }
        }
        return best;
    }

    public int centerX() { return (int) x + 24; }
    public int centerY() { return (int) y + 32; }

    public void hurt(int damage) {
        if (!exposed()) return;
        if (role == Role.TANK) damage = Math.max(1, damage * 65 / 100);    // tertahan perisai (penjaga asli 50%)
        hp -= damage;
        scared = true;
        if (hp <= 0) {
            phase = Phase.DOWN;
            retreat = false;
            downTicks = 0;
            walking = false;
            bubbleTicks = 0;
            return;
        }
        if (role != Role.NONE) {
            if (!dying()) return;                                   // masih kuat: tetap melawan
            retreat = true;
            alarm = ALARM_TICKS;
        }
        say(PANIC[rnd.nextInt(PANIC.length)], 60);
        if (phase != Phase.GOING_HOME) goHome();
    }

    private void arrive() {
        walking = false;
        blocked = 0;
        if (kind == Kind.ROAD) {
            int[] next = LINKS[node];
            int pick = next[rnd.nextInt(next.length)];
            for (int i = 0; i < 4 && pick == prevNode && next.length > 1; i++) pick = next[rnd.nextInt(next.length)];
            prevNode = node;
            node = pick;
            aimNode();
            return;
        }
        timer = 40 + rnd.nextInt(200);
        newSpot();
    }

    private void newSpot() {
        double reach = 7 * gp.tileSize;
        for (int i = 0; i < 10; i++) {
            double nx = x + (rnd.nextDouble() * 2 - 1) * reach, ny = y + (rnd.nextDouble() * 2 - 1) * reach;
            if (Math.abs(nx - homeX) > radX || Math.abs(ny - homeY) > radY || !freeStatic(nx, ny) || crowded(nx, ny)) continue;
            tx = nx;
            ty = ny;
            return;
        }
        tx = homeX;
        ty = homeY;
    }

    private boolean crowded(double nx, double ny) {
        for (Townsfolk t : gp.townsfolk)
            if (t != this && t.phase == Phase.OUT && Math.abs(t.x - nx) < 96 && Math.abs(t.y - ny) < 96) return true;
        return false;
    }

    /** Geser pelan menjauhi warga yang terlalu dekat, tanpa mengubah arah hadap. */
    private void spreadOut() {
        if (tick % 10 == 0) {
            pushX = pushY = 0;
            for (Townsfolk t : gp.townsfolk) {
                if (t == this || !t.exposed()) continue;
                double dx = x - t.x, dy = y - t.y, d = Math.hypot(dx, dy);
                if (d >= 40) continue;
                if (d < 1) {
                    dx = rnd.nextDouble() - 0.5;
                    dy = rnd.nextDouble() - 0.5;
                    d = Math.max(0.1, Math.hypot(dx, dy));
                }
                pushX += dx / d;
                pushY += dy / d;
            }
            double len = Math.hypot(pushX, pushY);
            if (len > 1) {
                pushX /= len;
                pushY /= len;
            }
        }
        if ((pushX != 0 || pushY != 0) && free(x + pushX * 0.6, y + pushY * 0.6)) {
            x += pushX * 0.6;
            y += pushY * 0.6;
        }
    }

    /** Jalan satu langkah; dekat player: menyusur / memutari objek, jauh: lurus saja. */
    private void step(double mx, double my, boolean near) {
        double nx = x + mx, ny = y + my;
        if (detour > 0) {                                   // lagi memutari: geser tegak lurus arah tujuan
            detour--;
            double sx = x - my * detourSide, sy = y + mx * detourSide;
            if (free(sx, sy)) {
                move(sx, sy);
                if (free(x + mx * 8, y + my * 8)) detour = 0;
            } else detourSide = -detourSide;
            if (++blocked > (phase == Phase.OUT ? 320 : 200)) giveUp();
            return;
        }
        if (!near || free(nx, ny)) {
            move(nx, ny);
            blocked = 0;
        } else {
            detour = 60 + rnd.nextInt(40);
            detourSide = rnd.nextBoolean() ? 1 : -1;
            blocked += 20;
            if (blocked > 320) giveUp();
        }
    }

    private void giveUp() {
        blocked = 0;
        detour = 0;
        if (phase != Phase.OUT) {
            ghost = 100;
            return;
        }
        if (kind == Kind.ROAD) {                            // buntu: balik arah
            int t = node;
            node = prevNode;
            prevNode = t;
            aimNode();
        } else newSpot();
    }

    /** Hadap baru dipakai setelah bertahan beberapa tick, supaya sprite tidak kedip kiri-kanan. */
    private void turn(String next) {
        if (next.equals(dir)) wantTicks = 0;
        else if (!next.equals(wantDir)) {
            wantDir = next;
            wantTicks = 1;
        } else if (++wantTicks >= 10 || !walking) {
            dir = next;
            wantTicks = 0;
        }
    }

    private void move(double nx, double ny) {
        double dx = nx - x, dy = ny - y;
        turn(Math.abs(dx) > Math.abs(dy) * (dir.equals("left") || dir.equals("right") ? 0.6 : 1.3)
                ? (dx < 0 ? "left" : "right") : (dy < 0 ? "up" : "down"));
        x = nx;
        y = ny;
        walking = true;
        running = dx * dx + dy * dy > 1.6 * 1.6;
    }

    /** Bebas dari bangunan / pohon yang sudah dimuat (tanpa cek daratan). */
    private boolean freeObjects(double nx, double ny) {
        Rectangle feet = new Rectangle((int) nx + 12, (int) ny + 24, 24, 20);
        for (Rectangle obj : gp.objCol.objects.near(feet))
            if (feet.intersects(obj)) return false;
        return true;
    }

    private boolean free(double nx, double ny) {
        int ts = gp.tileSize;
        return gp.tileM.gen.isLand((int) ((nx + ts / 2) / ts), (int) ((ny + ts * 3 / 4) / ts)) && freeObjects(nx, ny);
    }

    private boolean freeStatic(double nx, double ny) {
        int ts = gp.tileSize;
        return inRing((nx + ts / 2) / ts, (ny + ts * 3 / 4) / ts) && freeObjects(nx, ny);
    }

    /** Kebetulan ada di dalam pohon / rumah: geser ke tempat kosong terdekat. */
    private void unstick() {
        if (free(x, y)) return;
        int ts = gp.tileSize;
        for (int ring = 1; ring <= 10; ring++)
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                double nx = x + Math.cos(a) * ring * ts / 2, ny = y + Math.sin(a) * ring * ts / 2;
                if (free(nx, ny)) {
                    x = nx;
                    y = ny;
                    return;
                }
            }
    }

    private void converse() {
        if (--timer > 0) return;
        line++;
        String[] talkLines = TALKS[talk % TALKS.length];
        if (line >= talkLines.length) {
            line = -1;
            talk++;
            timer = 320;
            return;
        }
        (line % 2 == 0 ? this : partner).say(talkLines[line], LINE_TICKS);
        timer = LINE_TICKS;
    }

    private void say(String text, int ticks) {
        // malam / dikejar: cuma sesekali yang bersuara
        if ((night() || alarm > 0) && (bubbleTicks > 0 || rnd.nextInt(8) != 0)) return;
        bubble = text;
        bubbleTicks = ticks;
    }

    // ================================================================== gambar

    public boolean isOnScreen() {
        if (phase == Phase.INSIDE) return false;
        int m = gp.tileSize * 4;
        return Math.abs(x - gp.player.x) < gp.screenWidth / 2 + m && Math.abs(y - gp.player.y) < gp.screenHeight / 2 + m;
    }

    public int getSortY() { return (int) y + gp.tileSize; }

    public void draw(Graphics2D g2) {
        int sx = (int) x - gp.player.x + gp.player.screenX, sy = (int) y - gp.player.y + gp.player.screenY, ts = gp.tileSize;
        if (phase == Phase.DOWN) {                  // tumbang, lalu memudar
            java.awt.Composite old = g2.getComposite();
            float alpha = Math.max(0f, Math.min(1f, (CORPSE_TICKS - downTicks) / (float) FADE_TICKS));
            g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
            look.draw(g2, gp, sx, sy, "dead", "down", Math.min(2, downTicks / 8));
            g2.setComposite(old);
            return;
        }
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, sx + 10, sy + 44, ts - 20, ts / 4);
        if (swing > 0 && sword == null) sword = new Weapon("Town Sword", "Sword");
        boolean run = walking && running;
        String state = run ? "run" : walking ? "walk" : "idle";
        int frame = run ? RUN_ORDER[tick / 6 % 4] : walking ? tick / 7 % 6 : 0;
        boolean holding = role != Role.TANK && armed && (alarm > 0 || role != Role.NONE);   // perisai itu senjatanya
        if (holding && sword == null) sword = new Weapon("Town Sword", "Sword");
        int size = ts * 2, wx = sx - ts / 2, wy = sy - ts / 3;
        boolean shielded = shieldSheet != null;
        boolean behind = "up".equals(dir) || "left".equals(dir);      // tangan kanan ada di sisi jauh
        if (swing > 0 && role == Role.MAGE) {
            look.draw(g2, gp, sx, sy, "punch", dir, Math.min(3, (SWING_TICKS - swing) / 5));
            return;
        }
        if (swing > 0 && shielded) {                // badan + perisai frame serangan 2, pas satu sama lain
            int i = Math.min(3, (SWING_TICKS - swing) / 5);
            int row = "up".equals(dir) ? 5 : "right".equals(dir) ? 6 : "left".equals(dir) ? 7 : 4;
            look.draw(g2, gp, sx, sy, "swing", dir, i);
            g2.drawImage(shieldSheet.getSubimage((4 + i) * 64, row * 64, 64, 64), wx, wy, size, size, null);
            return;
        }
        if (swing > 0) {                            // badan tebas + pedang tebas, kotak gambarnya sama dengan player
            int i = Math.min(3, (SWING_TICKS - swing) / 5);
            look.draw(g2, gp, sx, sy, "slash", dir, i);
            java.awt.image.BufferedImage[] blade = "up".equals(dir) ? sword.wpState1Up : "left".equals(dir) ? sword.wpState1Left
                    : "right".equals(dir) ? sword.wpState1Right : sword.wpState1Down;
            if (blade[i] != null) g2.drawImage(blade[i], wx, wy, size, size, null);
            return;
        }
        if (holding) HeldWeapon.draw(g2, sword, true, state, dir, frame, look.frame(state, dir, frame), wx, wy, size);
        if (shielded && behind) drawShield(g2, state, frame, wx, wy, size);
        look.draw(g2, gp, sx, sy, state, dir, frame);
        if (holding) HeldWeapon.draw(g2, sword, false, state, dir, frame, look.frame(state, dir, frame), wx, wy, size);
        if (shielded && !behind) drawShield(g2, state, frame, wx, wy, size);
    }

    /** Penanda anomali: nama peran (kalau dekat), bar nyawa (kalau terluka), dan bola sihir. */
    private void drawBadge(Graphics2D g2) {
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        int mid = (int) x + ox + gp.tileSize / 2, top = (int) y + oy - 6;
        if (orbTarget != null) {
            double angle = Math.atan2(Tamed.MinionTargeting.centerY(orbTarget) - orbY, Tamed.MinionTargeting.centerX(orbTarget) - orbX);
            g2.setColor(new Color(255, 140, 30, 60));
            Gfx.Fx.oval(g2, (int) orbX + ox - 11, (int) orbY + oy - 11, 22, 22);
            Gfx.FireFx.comet(g2, orbX + ox, orbY + oy, angle, 34, false, tick / 2);
        }
        if (hp < maxHp) {
            g2.setColor(new Color(0, 0, 0, 170));
            g2.fillRect(mid - 17, top, 34, 5);
            g2.setColor(new Color(110, 220, 110));
            g2.fillRect(mid - 16, top + 1, Math.max(0, 32 * hp / maxHp), 3);
        }
        if (Math.hypot(x - gp.player.x, y - gp.player.y) > 4 * gp.tileSize) return;
        String name = role == Role.MAGE ? "Ex-Guard Mage" : role == Role.BLADE ? "Ex-Guard Blade" : "Ex-Guard Shield";
        g2.setFont(new Font("Dialog", Font.BOLD, 11));
        int w = g2.getFontMetrics().stringWidth(name);
        g2.setColor(Color.BLACK);
        g2.drawString(name, mid - w / 2 + 1, top - 2);
        g2.setColor(new Color(160, 215, 255));
        g2.drawString(name, mid - w / 2, top - 3);
    }

    /** Balon bicara, digambar di atas semua karakter. */
    public void drawOverlay(Graphics2D g2) {
        if (!isOnScreen()) return;
        if (role != Role.NONE && phase != Phase.DOWN) drawBadge(g2);
        if (bubbleTicks <= 0) return;
        int sx = (int) x - gp.player.x + gp.player.screenX + gp.tileSize / 2;
        int sy = (int) y - gp.player.y + gp.player.screenY;
        g2.setFont(new Font("Dialog", Font.PLAIN, 12));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(bubble) + 16, bx = sx - w / 2, by = sy - 28;
        g2.setColor(new Color(48, 34, 22, 225));
        g2.fillRoundRect(bx, by, w, 22, 10, 10);
        g2.setColor(new Color(240, 200, 110));
        g2.drawRoundRect(bx, by, w, 22, 10, 10);
        g2.setColor(Color.WHITE);
        g2.drawString(bubble, bx + 8, by + 15);
    }
}
