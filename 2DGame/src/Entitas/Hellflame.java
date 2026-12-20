package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import Main.GamePanel;

/**
 * Hellflame (pahlawan baru): kepala tengkorak, badan serba merah. TAHAP 1: cuma gambar idle, muncul di Istana Kerajaan.
 *
 * Belum ada: stat / HP, interaksi, collision (bisa ditembus, bukan Entity), gerak, serangan, gacha.
 * Nggak disimpan di save: dibuat ulang lewat gp.setupGame().
 */
public class Hellflame {

    private static final int HOME_COL = 701, HOME_ROW = 157;   // di jalan utama istana, 4 petak dari pos Nyx (697, 157)
    private static final Rectangle PLACE_BOX = new Rectangle(8, 16, 32, 32);   // cuma buat cari petak kosong

    private static HellflameLook look;

    private final GamePanel gp;
    public int x, y;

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
        return h;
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

        // napas idle: ganti frame tiap 0,25 detik, sama kayak player. Api di kepala berkobar lebih cepat (0,09 detik per frame).
        long now = System.nanoTime();
        int breath = (int) ((now / 250_000_000L) % 2);
        int flame = (int) ((now / 90_000_000L) % HellflameLook.FIRE_FRAMES);
        Gfx.Fx.sprite(g2, look.idle[0][breath], drawX, drawY, size, size);
        Gfx.Fx.sprite(g2, look.fire[0][breath][flame], drawX, drawY, size, size);
    }
}
