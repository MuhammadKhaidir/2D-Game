package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;

import Main.GamePanel;

/**
 * Hellflame (pahlawan baru): kepala tengkorak berapi, badan serba merah. Muncul di Istana Kerajaan, mondar-mandir acak
 * di sekitar posnya: diam sebentar, jalan ke titik acak, diam lagi, dst. Menghindari tembok / halangan dunia.
 *
 * Animasi serang tangan kosong (state 3 lalu state 4 serangan player) sudah ada: panggil attack(arah). Belum ada yang memicunya.
 *
 * Belum ada: stat / HP, interaksi, collision dengan makhluk lain (bisa ditembus, bukan Entity), damage, gacha.
 * Nggak disimpan di save: dibuat ulang lewat gp.setupGame().
 */
public class Hellflame {

    private static final int HOME_COL = 701, HOME_ROW = 157;   // di jalan utama istana, 4 petak dari pos Nyx (697, 157)
    private static final Rectangle PLACE_BOX = new Rectangle(8, 16, 32, 32);   // cuma buat cari petak kosong

    private static final int ROAM_TILES = 5;        // radius mondar-mandir dari pos
    private static final int ACTIVE_TILES = 30;      // lebih jauh dari player = diam saja (data dunia di sana belum tentu dimuat)
    private static final double SPEED = 0.7;         // piksel per tick (40 tick = 1 detik)
    private static final int MAX_WALK_TICKS = 400;

    /** true = Hellflame nyerang sendiri tiap kali diam (cuma buat lihat animasinya selama belum ada pemicu). */
    private static final boolean DEMO_LOOP = false;
    private static final int FRAME_TICKS = 5;        // sama kayak player: 1 frame serang = 5 tick
    private static final int STATE_TICKS = 19;       // 1 state serang = 19 tick (4 frame, frame terakhir ditahan)

    private static HellflameLook look;

    private final GamePanel gp;
    private final Random random = new Random();
    public int x, y;
    private double fx, fy;                           // posisi halus (x, y dibulatkan dari sini)
    private int homeX, homeY, targetX, targetY;
    private int waitTimer, walkTicks, stuckTicks, animTick;
    private int facing = 0;                          // 0 bawah, 1 atas, 2 kiri, 3 kanan
    private boolean moving = false;
    private int attackTick = 0;                      // > 0 = lagi nyerang (state 3 lalu state 4)

    private Hellflame(GamePanel gp) {
        this.gp = gp;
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

    public void update() {
        int ts = gp.tileSize;
        if (Math.hypot(gp.player.x - x, gp.player.y - y) > ACTIVE_TILES * ts) { moving = false; return; }
        animTick++;
        if (attackTick > 0) {
            moving = false;
            if (++attackTick > STATE_TICKS * 2) {
                attackTick = 0;
                rest();
            }
            return;
        }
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
        if (attackTick > 0) return;
        facing = Math.max(0, Math.min(3, dir));
        moving = false;
        attackTick = 1;
    }

    public boolean isAttacking() { return attackTick > 0; }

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
        return gp.colision.isBlockedByWorld(PLACE_BOX, px, py);
    }

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -3 * ts && sx < gp.screenWidth + 3 * ts && sy > -3 * ts && sy < gp.screenHeight + 3 * ts;
    }

    public void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;   // sama kayak player.draw()

        int shadowW = ts - 20, shadowH = ts / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        // api di kepala berkobar tiap 0,09 detik. Diam: napas idle tiap 0,25 detik. Jalan: 6 frame, ganti tiap 7 tick (sama kayak Nyx).
        long now = System.nanoTime();
        int flame = (int) ((now / 90_000_000L) % HellflameLook.FIRE_FRAMES);
        BufferedImage body, fire;
        if (attackTick > 0) {
            boolean second = attackTick > STATE_TICKS;
            int fr = Math.min(3, ((attackTick - 1) % STATE_TICKS) / FRAME_TICKS);
            body = (second ? look.attack4 : look.attack3)[facing][fr];
            fire = (second ? look.attack4Fire : look.attack3Fire)[facing][fr][flame];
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
        Gfx.Fx.sprite(g2, fire, drawX, drawY, size, size);
    }
}
