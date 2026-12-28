package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;

/**
 * Pedagang & pembeli di pasar Istana Kerajaan. Sama seperti ElfVillager: cuma sprite, tanpa stat, bisa ditembus.
 * Pedagang berdiri rapi di sudut depan kanan kios; pembeli datang dari lorong lalu berhadapan dengannya di depan meja.
 * Posisi (fx, fy) = titik kaki dalam satuan tile. Menjelang malam pembeli bergegas pulang, lalu pedagang menutup kios
 * (papan CLOSED) dan ikut masuk; pagi mereka keluar lagi.
 */
public class MarketFolk {

    // ---- angka gampang diubah di sini (40 tick = 1 detik)
    private static final int BUYERS = 10, LINE_TICKS = 80;
    private static final double SPEED = 1.6 / 48;               // tile per tick
    private static final double RUSH = 2.5 / 48;                // bergegas pulang
    private static final double KEEP_X = 700.5, KEEP_Y = 121.2; // pintu istana tempat mereka masuk
    private static final int[] OPEN_STALLS = { 0, 2, 4, 5, 7, 9, 11, 13, 16, 18 };   // nomor kios yang ada pedagangnya (0..19)

    // tata letak pasar, harus sama dengan RoyalCastle.LAYOUT
    private static final int[] STALL_ROWS = { 141, 152, 163, 174 };
    private static final int STALL_COL0 = 649, STALL_GAP = 7;
    // posisi berdiri (tile, relatif ke pojok kiri-atas kios): berjejer satu garis di depan meja, saling berhadapan
    private static final double SELLER_X = 4.25, BUYER_X = 2.95, STAND_Y = 4.15;
    private static final double AISLE_Y = 5.6, AISLE_STEP = 0.35;   // jalur jalan, di depan garis berdiri
    private static final double LANE = 684.5;                   // lorong tegak di timur kios, buat pindah baris

    // barang per jenis kios (urutan sama dengan CastleArt.stall: buah, gerabah, kain, senjata)
    private static final String[][] ITEMS = {
        { "apples", "oranges", "grapes" },
        { "a clay jug", "a big pot", "a water jar" },
        { "a bolt of silk", "blue linen", "a red scarf" },
        { "a dagger", "a short sword", "a shield" } };
    private static final int[][] PRICES = { { 2, 3, 4 }, { 6, 9, 8 }, { 18, 10, 7 }, { 15, 28, 24 } };
    private static final int[][] COLORS = {
        { 0xE03C31, 0xF39C12, 0x8E44AD }, { 0xB5652F, 0x8A4A28, 0xC98050 },
        { 0x8E44AD, 0x3498DB, 0xE74C3C }, { 0xC8D0E0, 0xA8B0C0, 0x2E6DB4 } };
    private static final String[] SHOUTS = { "Fresh fruit! Sweet and cheap!", "Sturdy pots! They never leak!",
            "Fine cloth from across the sea!", "Sharp blades, fair prices!" };

    private static final PlayerLook[] SELLERS = { PlayerLook.VENDOR_RED, PlayerLook.VENDOR_BLUE,
            PlayerLook.VENDOR_GREEN, PlayerLook.VENDOR_OCHRE };
    private static final PlayerLook[] SHOPPERS = { PlayerLook.TOWN_ROSE, PlayerLook.TOWN_SKY, PlayerLook.TOWN_SAND,
            PlayerLook.TOWN_MOSS, PlayerLook.TOWN_PLUM, PlayerLook.KID };

    private static final class Stall {
        int col, row, kind;
        MarketFolk seller, customer;
    }

    private enum State { STROLL, GOING, DEAL, SELL, LEAVING, AWAY, RETURNING }

    private final GamePanel gp;
    private final Random rnd;
    private final PlayerLook look;
    private final boolean seller;
    private final List<Stall> stalls;
    private final ArrayDeque<double[]> path = new ArrayDeque<>();
    private Stall stall;                 // pedagang: kiosnya; pembeli: kios tujuan
    private State state = State.STROLL;
    private double fx, fy;
    private String dir = "down";
    private boolean walking;
    private double lane;                 // geseran jalur tiap pembeli biar tidak numpuk
    private int tick, timer, line, item;
    private int bagColor = -1, coinTicks, coinAmount;
    private String bubble;
    private int bubbleTicks;
    private int closeAt, openAt, lastMinute = -1;       // menit game
    private double postX, postY;                        // tempat semula, dituju lagi besok

    private MarketFolk(GamePanel gp, List<Stall> stalls, boolean seller, PlayerLook look, long seed) {
        this.gp = gp;
        this.stalls = stalls;
        this.seller = seller;
        this.look = look;
        rnd = new Random(seed);
        tick = rnd.nextInt(400);
        closeAt = seller ? 18 * 60 + rnd.nextInt(20) : 17 * 60 + 30 + rnd.nextInt(30);
        openAt = seller ? 6 * 60 + rnd.nextInt(20) : 6 * 60 + 25 + rnd.nextInt(60);
    }

    public static List<MarketFolk> spawnAll(GamePanel gp) {
        List<Stall> stalls = new ArrayList<>();
        for (int r = 0; r < STALL_ROWS.length; r++)
            for (int c = 0; c < 5; c++) {
                Stall s = new Stall();
                s.col = STALL_COL0 + c * STALL_GAP;
                s.row = STALL_ROWS[r];
                s.kind = (r * 5 + c) % 4;
                stalls.add(s);
            }
        List<MarketFolk> list = new ArrayList<>();
        for (int i = 0; i < OPEN_STALLS.length; i++) {
            Stall s = stalls.get(OPEN_STALLS[i]);
            MarketFolk m = new MarketFolk(gp, stalls, true, SELLERS[s.kind], i * 7919L + 3);
            m.stall = s;
            s.seller = m;
            m.fx = s.col + SELLER_X;
            m.fy = s.row + STAND_Y;
            m.state = State.SELL;
            list.add(m);
        }
        for (int i = 0; i < BUYERS; i++) {
            MarketFolk b = new MarketFolk(gp, stalls, false, SHOPPERS[i % SHOPPERS.length], i * 104729L + 11);
            b.lane = (i % 3) * AISLE_STEP;
            b.fy = STALL_ROWS[i % STALL_ROWS.length] + AISLE_Y + b.lane;
            b.fx = 649 + b.rnd.nextInt(33);
            b.timer = b.rnd.nextInt(240);
            list.add(b);
        }
        return list;
    }

    // ================================================================== logika

    public void update() {
        tick++;
        if (bubbleTicks > 0) bubbleTicks--;
        if (coinTicks > 0) coinTicks--;
        schedule();
        switch (state) {
            case AWAY: return;
            case LEAVING:
                if (walk(RUSH)) state = State.AWAY;
                return;
            case RETURNING:
                if (walk(RUSH)) {
                    state = seller ? State.SELL : State.STROLL;
                    timer = 60 + rnd.nextInt(120);
                    dir = "down";
                }
                return;
            default:
                if (awe()) return;
                if (seller) updateSeller(); else updateBuyer();
        }
    }

    private void schedule() {
        int now = gp.world.hour * 60 + gp.world.minute;
        boolean jumped = lastMinute < 0 || Math.floorMod(now - lastMinute, 1440) > 20;
        lastMinute = now;
        boolean closed = now >= closeAt || now < openAt;
        boolean gone = state == State.LEAVING || state == State.AWAY;
        if (jumped) {
            if (closed == gone) return;
            if (closed) {
                leaveStall();
                state = State.AWAY;
            } else {
                fx = postX;
                fy = postY;
                state = seller ? State.SELL : State.STROLL;
            }
            path.clear();
            walking = false;
            bubbleTicks = 0;
        } else if (closed && !gone) goHome();
        else if (!closed && state == State.AWAY) comeBack();
    }

    /** Lepas kios & belanjaan, ingat tempat semula. */
    private void leaveStall() {
        if (state == State.RETURNING) return;           // tujuan semula masih sama
        if (!seller && stall != null) {
            stall.customer = null;
            stall = null;
        }
        coinTicks = 0;
        postX = seller || Math.abs(fx - LANE) < 1 ? fx : Math.min(fx, LANE - 1);
        postY = seller ? fy : aisleBelow(fy);
    }

    private double aisleBelow(double y) {
        for (int row : STALL_ROWS)
            if (row + AISLE_Y + lane >= y - 0.2) return row + AISLE_Y + lane;
        return STALL_ROWS[STALL_ROWS.length - 1] + AISLE_Y + lane;
    }

    private void goHome() {
        leaveStall();
        path.clear();
        if (Math.abs(fx - LANE) > 0.6) {                        // turun ke lorong dulu, baru ke timur
            double aisle = aisleBelow(fy);
            path.add(new double[] { fx, aisle });
            path.add(new double[] { LANE, aisle });
        }
        path.addAll(homeRoute());
        state = State.LEAVING;
        say(seller ? "Closing time! See you tomorrow." : "It's getting late, I must go!", 110);
    }

    /** Keluar istana lewat gerbang selatan, ikut jalan keliling, sampai pintu rumah di desa barat / timur. */
    private List<double[]> homeRoute() {
        int v = Math.floorMod(look.hashCode() + (int) (lane * 1000) + (seller ? 1 : 0), 2);
        List<double[]> route = new ArrayList<>();
        route.add(new double[] { LANE, 170 });
        route.add(new double[] { 701, 170 });
        double[][] n = Townsfolk.NODES;
        int[] nodes = v == 0 ? new int[] { 8, 5, 6, 7 } : new int[] { 8, 5, 4, 3 };
        for (int i : nodes) route.add(new double[] { n[i][0], n[i][1] });
        List<double[]> houses = Townsfolk.doors == null ? null : Townsfolk.doors.get(v);
        if (houses != null && !houses.isEmpty()) {
            double[] d = houses.get(Math.floorMod((int) (lane * 7919) + tick % 1, houses.size()));
            route.add(new double[] { d[0], d[1] });
        }
        return route;
    }

    /** Ada Juggernaut di dekatnya: diam, tidak berani ribut. */
    private boolean awe() {
        Entity j = gp.juggernaut;
        if (!Tamed.MinionTargeting.heroTargetable(gp, j)) return false;
        double dx = Tamed.MinionTargeting.centerX(j) - fx * gp.tileSize, dy = Tamed.MinionTargeting.centerY(j) - fy * gp.tileSize;
        if (dx * dx + dy * dy > 25.0 * gp.tileSize * gp.tileSize) return false;
        walking = false;
        return true;
    }

    private void comeBack() {
        List<double[]> route = homeRoute();
        java.util.Collections.reverse(route);
        double[] start = route.get(0);
        fx = start[0];
        fy = start[1];
        double aisle = seller ? aisleBelow(postY) : postY;
        path.clear();
        path.addAll(route);
        path.add(new double[] { LANE, aisle });
        path.add(new double[] { postX, aisle });
        path.add(new double[] { postX, postY });
        state = State.RETURNING;
    }

    private void updateSeller() {
        if (stall.customer == null || stall.customer.state != State.DEAL) {
            dir = "down";
            if (gp.world.hour < 17 && stall.customer == null && tick % 520 == 0) say(SHOUTS[stall.kind], 120);
        } else dir = "left";
    }

    private void updateBuyer() {
        switch (state) {
            case STROLL:
                if (!walk(SPEED)) return;
                if (--timer > 0) return;
                chooseStall();
                break;
            case GOING:
                if (!walk(SPEED)) return;
                state = State.DEAL;
                line = -1;
                timer = 20;
                dir = "right";
                break;
            default:
                if (--timer > 0) return;
                deal();
        }
    }

    private void chooseStall() {
        List<Stall> free = new ArrayList<>();
        for (Stall s : stalls)
            if (s.seller != null && s.seller.state == State.SELL && s.customer == null) free.add(s);
        if (free.isEmpty() || rnd.nextInt(4) == 0) {                // jalan-jalan dulu
            path.add(new double[] { 649 + rnd.nextInt(33), fy });
            timer = 60 + rnd.nextInt(160);
            return;
        }
        stall = free.get(rnd.nextInt(free.size()));
        stall.customer = this;
        item = rnd.nextInt(3);
        bagColor = -1;
        routeToAisle(stall.row + AISLE_Y + lane);
        path.add(new double[] { stall.col + BUYER_X, stall.row + AISLE_Y + lane });
        path.add(new double[] { stall.col + BUYER_X, stall.row + STAND_Y });
        state = State.GOING;
    }

    private void deal() {
        MarketFolk v = stall.seller;
        int price = PRICES[stall.kind][item];
        String name = ITEMS[stall.kind][item];
        line++;
        timer = LINE_TICKS;
        switch (line) {
            case 0: say("Hello! I'd like " + name + ".", LINE_TICKS); break;
            case 1: v.say("Good choice! That's " + price + " gold.", LINE_TICKS); break;
            case 2: say("Here you go.", LINE_TICKS); break;
            case 3:
                v.coinAmount = price;
                v.coinTicks = 60;
                bagColor = COLORS[stall.kind][item];
                if (stall.kind == 3 && item < 2) Townsfolk.armOne(gp);   // beli belati / pedang
                v.say("Thank you, come again!", LINE_TICKS);
                break;
            default:
                path.add(new double[] { stall.col + BUYER_X, stall.row + AISLE_Y + lane });
                stall.customer = null;
                stall = null;
                state = State.STROLL;
                timer = 80 + rnd.nextInt(200);
        }
    }

    /** Pindah baris lewat lorong timur supaya tidak menembus kios. */
    private void routeToAisle(double aisle) {
        if (Math.abs(fy - aisle) < 0.1) return;
        path.add(new double[] { LANE, fy });
        path.add(new double[] { LANE, aisle });
    }

    /** Jalan mengikuti path. true kalau sudah sampai. */
    private boolean walk(double speed) {
        double[] p = path.peek();
        walking = p != null;
        if (p == null) return true;
        double dx = p[0] - fx, dy = p[1] - fy, d = Math.hypot(dx, dy);
        if (d <= speed) {
            fx = p[0];
            fy = p[1];
            path.poll();
        } else {
            fx += dx / d * speed;
            fy += dy / d * speed;
            dir = Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? "left" : "right") : (dy < 0 ? "up" : "down");
        }
        walking = !path.isEmpty();
        return path.isEmpty();
    }

    private void say(String text, int ticks) {
        bubble = text;
        bubbleTicks = ticks;
    }

    // ================================================================== gambar

    private int screenX() {
        return (int) (fx * gp.tileSize) - gp.tileSize / 2 - gp.player.x + gp.player.screenX;
    }

    private int screenY() {
        return (int) (fy * gp.tileSize) - 50 - gp.player.y + gp.player.screenY;
    }

    public boolean isOnScreen() {
        if (state == State.AWAY) return false;
        int m = gp.tileSize * 5;
        return Math.abs(fx * gp.tileSize - gp.player.x) < gp.screenWidth / 2 + m
                && Math.abs(fy * gp.tileSize - gp.player.y) < gp.screenHeight / 2 + m;
    }

    public int getSortY() { return (int) (fy * gp.tileSize); }

    public void draw(Graphics2D g2) {
        int sx = screenX(), sy = screenY(), ts = gp.tileSize;
        String anim = walking ? "walk" : "idle";
        int frame = walking ? tick / 6 % 6 : 0;
        if (walking && state == State.LEAVING) {
            anim = "run";
            frame = Townsfolk.RUN_ORDER[tick / 6 % 4];
        }
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, sx + 10, sy + 44, ts - 20, ts / 4);
        look.draw(g2, gp, sx, sy, anim, dir, frame);
        if (bagColor >= 0) drawGoods(g2, "left".equals(dir) ? sx + 6 : sx + 30, sy + 30);
    }

    /** Papan CLOSED di meja kios yang sudah tutup. */
    private void drawClosed(Graphics2D g2) {
        int ts = gp.tileSize;
        int x = (stall.col + 2) * ts - gp.player.x + gp.player.screenX, y = (stall.row + 3) * ts - gp.player.y + gp.player.screenY;
        if (x < -80 || y < -40 || x > gp.screenWidth + 80 || y > gp.screenHeight + 40) return;
        g2.setColor(new Color(0x2A1A10));
        g2.fillRect(x - 33, y - 11, 66, 22);
        g2.setColor(new Color(0x8A5A2E));
        g2.fillRect(x - 30, y - 8, 60, 16);
        g2.setFont(new Font("Dialog", Font.BOLD, 11));
        g2.setColor(new Color(0xFFE9B0));
        g2.drawString("CLOSED", x - g2.getFontMetrics().stringWidth("CLOSED") / 2, y + 4);
    }

    /** Buntelan belanjaan / peti stok kecil di tangan. */
    private void drawGoods(Graphics2D g2, int x, int y) {
        g2.setColor(new Color(0x1E1410));
        g2.fillRect(x - 3, y, 18, 15);
        g2.setColor(new Color(bagColor));
        g2.fillRect(x, y + 3, 12, 9);
        g2.setColor(new Color(bagColor).brighter());
        g2.fillRect(x, y + 3, 12, 3);
    }

    /** Balon bicara & koin, digambar di atas semua karakter. */
    public void drawOverlay(Graphics2D g2) {
        if (seller && (state == State.LEAVING || state == State.AWAY)) drawClosed(g2);
        if (!isOnScreen()) return;
        int sx = screenX() + gp.tileSize / 2, sy = screenY();
        if (coinTicks > 0) {
            int y = sy - 4 - (60 - coinTicks) / 2;
            g2.setColor(new Color(0xF2C230));
            g2.fillOval(sx + 14, y - 9, 10, 10);
            g2.setFont(new Font("Dialog", Font.BOLD, 13));
            g2.setColor(new Color(255, 232, 130));
            g2.drawString("+" + coinAmount, sx + 27, y);
        }
        if (bubbleTicks <= 0) return;
        g2.setFont(new Font("Dialog", Font.PLAIN, 12));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(bubble) + 16, bx = sx - w / 2;
        int by = sy - 30;
        g2.setColor(new Color(48, 34, 22, 225));
        g2.fillRoundRect(bx, by, w, 22, 10, 10);
        g2.setColor(new Color(240, 200, 110));
        g2.drawRoundRect(bx, by, w, 22, 10, 10);
        g2.setColor(Color.WHITE);
        g2.drawString(bubble, bx + 8, by + 15);
    }
}
