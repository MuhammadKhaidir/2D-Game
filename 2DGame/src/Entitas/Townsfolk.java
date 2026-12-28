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
    private static final int ROAD_WALKERS = 280, PER_VILLAGE = 30, STROLLERS = 260, CHAT_PAIRS_PER_VILLAGE = 4;
    private static final int LINE_TICKS = 120;
    private static final int CASTLE_VISITORS = 60;              // yang mulai dari dalam istana
    private static final int HERO_RADIUS = 9 * 48;
    private static final String[] HERO_JOY = { "A hero! I feel safe now.", "Look, it's a hero!", "We're lucky you're here!",
            "Nothing to fear now!" };
    private static final String[] HERO_HELP = { "Hero, save me!", "Stay close to the hero!", "Thank goodness, a hero!" };
    // jam dalam menit game (1 menit game = 60 tick)
    private static final int CURFEW_FIRST = 16 * 60 + 30, DARK = 18 * 60;
    private static final int WAKE_FIRST = 6 * 60, WAKE_SPREAD = 90;
    private static final int MAX_HP = 60;                        // zombie memukul 15 = 4 pukulan
    private static final int CORPSE_TICKS = 400, FADE_TICKS = 80;
    private static final double RUN_SPEED = 1.8;                 // lari kalau sudah gelap
    private static final double FLEE_SPEED = 2.4;                // lari ketakutan; zombie cuma 1.5
    private static final int SEE_RADIUS = 6 * 48, CLOSE_RADIUS = 4 * 48, ALARM_TICKS = 160;
    private static final int[] VILLAGE_NODE = { 7, 3, 1, 13 };   // simpul tiap tempat berlindung: 3 desa + istana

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
    private int hp = MAX_HP, downTicks, ghost, lastMinute = -1;
    private final List<double[]> way = new ArrayList<>();   // titik-titik menuju pintu rumah (piksel)
    private int wayAt;
    private double dayX, dayY;                  // posisi sebelum pulang, dituju lagi besok pagi
    private boolean scared;                     // habis lihat / diserang bahaya malam: nggak keluar lagi sampai pagi
    private int alarm;                          // >0: lagi panik
    private double threatX, threatY;            // posisi bahaya terakhir yang terlihat
    private boolean running;
    private Entity refuge;                      // pahlawan tempat berlindung
    private int joyCooldown;
    private static List<List<double[]>> doors;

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
    }

    public static List<Townsfolk> spawnAll(GamePanel gp) {
        List<Townsfolk> list = new ArrayList<>();
        int ts = gp.tileSize;
        doors = new ArrayList<>();
        for (int v = 0; v < VILLAGES.length; v++) doors.add(bahan.Village.homeDoors(gp.tileM.gen, v));
        doors.add(java.util.Arrays.asList(new double[] {699, 121.3}, new double[] {700.5, 121}, new double[] {702, 121.3}));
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
        schedule();
        if (phase == Phase.INSIDE) return;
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
        if (joyCooldown > 0) joyCooldown--;
        if (near && alarm == 0 && joyCooldown == 0 && (tick % 6) == 0) greetHero();
        if (alarm > 0) {
            if (--alarm == 0) refuge = null;
            else if (refuge != null && shelter()) return;
            else if (flee()) return;
        }
        if (phase != Phase.OUT) {
            followWay(near);
            return;
        }
        if (kind == Kind.CHAT) {
            walking = false;
            if (leader && near && partner.phase == Phase.OUT) converse();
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
        for (Entity m : gp.monsters) {
            if (m == null || m.isDead || m.life <= 0 || m.solidArea == null) continue;
            double dx = m.x + m.solidArea.x + m.solidArea.width / 2 - centerX();
            double dy = m.y + m.solidArea.y + m.solidArea.height / 2 - centerY();
            if (dx * dx + dy * dy < best) {
                best = dx * dx + dy * dy;
                seen = m;
            }
        }
        if (seen == null) return;
        threatX = seen.x + seen.solidArea.x + seen.solidArea.width / 2;
        threatY = seen.y + seen.solidArea.y + seen.solidArea.height / 2;
        Entity hero = nearestHero(HERO_RADIUS);
        if (hero != null && hero != refuge) say(HERO_HELP[rnd.nextInt(HERO_HELP.length)], 90);
        else if (alarm == 0 && bubbleTicks == 0) say(PANIC[rnd.nextInt(PANIC.length)], 60);
        refuge = hero;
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
        if (h == null) return;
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
        double gx = hx + ax / d * 56 + offsetSpread(0), gy = hy + ay / d * 56 + offsetSpread(1);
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
     * Lari menjauh. Kalau lagi pulang: menjauh sambil tetap condong ke arah rumah, dan kalau bahayanya sudah agak jauh
     * balik ikut rute biasa (return false).
     */
    private boolean flee() {
        double ax = centerX() - threatX, ay = centerY() - threatY, d = Math.max(1, Math.hypot(ax, ay));
        boolean homeward = phase == Phase.GOING_HOME && wayAt < way.size();
        if (homeward) {
            double hx = way.get(wayAt)[0] - x, hy = way.get(wayAt)[1] - y, h = Math.max(1, Math.hypot(hx, hy));
            if (d > CLOSE_RADIUS || (wayAt == way.size() - 1 && h < 4 * gp.tileSize)) return false;   // pintu sudah dekat
            ax = ax / d + hx / h * 0.8;
            ay = ay / d + hy / h * 0.8;
            d = Math.max(0.1, Math.hypot(ax, ay));
        }
        step(ax / d * FLEE_SPEED, ay / d * FLEE_SPEED, true);
        return true;
    }

    // ================================================================== jam malam

    private boolean shouldBeHome(int minute) { return minute >= curfew || minute < wake; }

    private void schedule() {
        int now = gp.world.hour * 60 + gp.world.minute;
        boolean jumped = lastMinute < 0 || Math.floorMod(now - lastMinute, 1440) > 20;   // game baru / load / jam diloncat
        lastMinute = now;
        if (now >= wake && now < CURFEW_FIRST) scared = false;
        boolean home = scared || shouldBeHome(now);
        if (jumped) {
            snap(home);
            return;
        }
        if (home && phase == Phase.OUT) goHome();
        else if (home && phase == Phase.COMING_OUT && now >= curfew) goHome();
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
        hp = MAX_HP;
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
        hp = MAX_HP;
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
        boolean dark = lastMinute >= DARK || lastMinute < WAKE_FIRST;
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
        hp -= damage;
        scared = true;
        if (hp <= 0) {
            phase = Phase.DOWN;
            downTicks = 0;
            walking = false;
            bubbleTicks = 0;
            return;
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
            if (Math.abs(nx - homeX) > radX || Math.abs(ny - homeY) > radY || !freeStatic(nx, ny)) continue;
            tx = nx;
            ty = ny;
            return;
        }
        tx = homeX;
        ty = homeY;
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

    private void move(double nx, double ny) {
        double dx = nx - x, dy = ny - y;
        if (Math.abs(dx) > Math.abs(dy) * 0.6) dir = dx < 0 ? "left" : "right";
        else dir = dy < 0 ? "up" : "down";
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
        if (walking && running) look.draw(g2, gp, sx, sy, "run", dir, tick / 6 % 3);
        else look.draw(g2, gp, sx, sy, walking ? "walk" : "idle", dir, walking ? tick / 7 % 6 : 0);
    }

    /** Balon bicara, digambar di atas semua karakter. */
    public void drawOverlay(Graphics2D g2) {
        if (bubbleTicks <= 0 || !isOnScreen()) return;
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
