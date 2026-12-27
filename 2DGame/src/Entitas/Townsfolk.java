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
 */
public class Townsfolk {

    // ---- angka gampang diubah di sini (40 tick = 1 detik)
    private static final int ROAD_WALKERS = 280, PER_VILLAGE = 30, STROLLERS = 260, CHAT_PAIRS_PER_VILLAGE = 4;
    private static final int LINE_TICKS = 120;

    /** Simpul jalan keliling {kolom, baris}. Juga dipakai patroli penjaga (Guardian.spawnTownPatrol). */
    static final double[][] NODES = {
        {610.5, 61.5}, {704.5, 61.5}, {798.5, 61.5}, {798.5, 161.5}, {798.5, 243.5},
        {701, 243.5}, {610.5, 243.5}, {610.5, 151.5},
        {701, 222}, {701, 256} };                       // jembatan istana & gerbang selatan
    private static final int[][] LINKS = { {1, 7}, {0, 2}, {1, 3}, {2, 4}, {3, 5}, {4, 6, 8, 9}, {5, 7}, {6, 0}, {5}, {5} };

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

    private Townsfolk(GamePanel gp, Kind kind, long seed) {
        this.gp = gp;
        this.kind = kind;
        rnd = new Random(seed * 7919L + 31);
        look = LOOKS[rnd.nextInt(LOOKS.length)];
        speed = 0.8 + rnd.nextDouble() * 0.6;
        tick = rnd.nextInt(400);
    }

    public static List<Townsfolk> spawnAll(GamePanel gp) {
        List<Townsfolk> list = new ArrayList<>();
        int ts = gp.tileSize;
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
        tx = px(NODES[node][0], gp.tileSize) + offX;
        ty = py(NODES[node][1], gp.tileSize) + offY;
    }

    // ================================================================== logika

    public void update() {
        tick++;
        if (bubbleTicks > 0) bubbleTicks--;
        boolean near = Math.abs(x - gp.player.x) < gp.screenWidth && Math.abs(y - gp.player.y) < gp.screenHeight;
        if (near && !wasNear) unstick();
        wasNear = near;
        if (kind == Kind.CHAT) {
            if (leader && near) converse();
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
            if (++blocked > 320) giveUp();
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
        int m = gp.tileSize * 4;
        return Math.abs(x - gp.player.x) < gp.screenWidth / 2 + m && Math.abs(y - gp.player.y) < gp.screenHeight / 2 + m;
    }

    public int getSortY() { return (int) y + gp.tileSize; }

    public void draw(Graphics2D g2) {
        int sx = (int) x - gp.player.x + gp.player.screenX, sy = (int) y - gp.player.y + gp.player.screenY, ts = gp.tileSize;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, sx + 10, sy + 44, ts - 20, ts / 4);
        look.draw(g2, gp, sx, sy, walking ? "walk" : "idle", dir, walking ? tick / 7 % 6 : 0);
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
