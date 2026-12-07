package Entitas;

import java.awt.Color;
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
 * perisai layang dan tombak. Semua frame dibuat dari frame badan polos player lewat kode, lihat {@link GuardianLook}.
 *
 * Bukan Entity biasa (nggak masuk monsters[] / npc[]), jadi nggak ikut kena serangan player / skill / hitungan quest.
 * Collision dunia cuma ada di sekitar player (chunk dimuat per area), jadi: dekat player = jalan beneran dengan collision,
 * jauh = cuma ikut bentuk daratan (WorldGen) biar tetap "keliling peta" tanpa makan CPU.
 */
public class Guardian {

    public static final int COUNT = 6;

    private static final int NEAR_TILES = 36;    // lebih dekat dari ini = collision dunia sudah dimuat
    private static final int GREET_TILES = 3;    // player sedekat ini = Guardian berhenti dan menoleh
    private static final int TAG_TILES = 5;      // nama muncul kalau player sedekat ini

    private static final String[] DIRS = { "down", "up", "left", "right" };

    private enum State { IDLE, WALK }

    private final GamePanel gp;
    private final Random rnd = new Random();
    private final GuardianLook look = GuardianLook.get();

    public int x, y;                                               // pojok kiri-atas kotak 1 tile (sama kayak player)
    public final Rectangle solidArea = new Rectangle(8, 16, 32, 32);

    private int dir = 0;                                           // indeks DIRS
    private State state = State.IDLE;
    private int idleTimer = 60;
    private int targetX, targetY;
    private int stuck = 0;
    private int animTick = 0;
    private boolean wasNear = false;
    private boolean greeting = false;
    private boolean moving = false;

    public Guardian(GamePanel gp, int x, int y) {
        this.gp = gp;
        this.x = x;
        this.y = y;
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
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -2 * ts && sx < gp.screenWidth + 2 * ts && sy > -2 * ts && sy < gp.screenHeight + 2 * ts;
    }

    public void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;   // persis kayak player.draw()

        int shadowW = ts - 20, shadowH = ts / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        BufferedImage img = moving ? look.walk[dir][(animTick / 7) % look.walk[dir].length]
                                   : look.idle[dir][(animTick / 45) % look.idle[dir].length];
        Gfx.Fx.sprite(g2, img, drawX, drawY, size, size);

        int dx = x - gp.player.x, dy = y - gp.player.y;
        if (Math.abs(dx) < TAG_TILES * ts && Math.abs(dy) < TAG_TILES * ts) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            String tag = "Guardian";
            int tx = drawX + (size - fm.stringWidth(tag)) / 2, ty = drawY - 2;   // di atas ujung tombak
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(tag, tx + 1, ty + 1);
            g2.setColor(new Color(150, 195, 255));
            g2.drawString(tag, tx, ty);
        }
    }
}
