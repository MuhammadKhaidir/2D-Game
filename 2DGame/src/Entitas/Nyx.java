package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

import Main.GamePanel;
import Object.Weapon;

/**
 * Nyx the Shadowblade (tipe assassin). Tampilan + sprite + animasi serang.
 *
 * Sprite = pose & animasi badan polos player (lihat NyxLook) dengan desain assassin sendiri, pedang biasa player
 * ("Basic Sword") di tangan, digambar persis kayak player.draw() saat idle menghadap depan.
 * Animasi serang: lihat NyxAttack (state 1 lalu state 4 serangan player).
 *
 * Belum ada: stat / HP, interaksi, collision (bisa ditembus), gerak, dan belum masuk sistem gacha.
 * Bukan bagian monsters[] / npc[] / guardians, dan nggak disimpan di save: dibuat ulang lewat gp.setupGame().
 */
public class Nyx {

    private static final int HOME_COL = 697, HOME_ROW = 157;   // 4 petak dari pos Juggernaut (693, 157)
    private static final Rectangle PLACE_BOX = new Rectangle(8, 16, 32, 32);   // ukuran badan player, cuma buat cari petak kosong

    private static NyxLook look;
    private static Weapon sword;

    /** Pedang biasa player, dibuat sekali. */
    static synchronized Weapon sword() {
        if (sword == null) sword = new Weapon("Basic Sword", "Sword");
        return sword;
    }

    /**
     * Satu frame lengkap, urutan lapisan kayak player.draw(): senjata (belakang) -> badan -> senjata (depan).
     * Bedanya: waktu hadap belakang pedang SELALU di bawah badan (HeldWeapon menaruhnya di depan badan buat idle / lari hadap belakang).
     *
     * @param state "idle", "walk", atau "run";  dir "down" / "up" / "left" / "right"
     */
    static void drawFrame(Graphics2D g2, BufferedImage body, String state, String dir, int frame, int x, int y, int size) {
        Weapon w = sword();
        HeldWeapon.draw(g2, w, true, state, dir, frame, body, x, y, size);
        if (dir.equals("up")) HeldWeapon.draw(g2, w, false, state, dir, frame, body, x, y, size);
        Gfx.Fx.sprite(g2, body, x, y, size, size);
        if (!dir.equals("up")) HeldWeapon.draw(g2, w, false, state, dir, frame, body, x, y, size);
    }

    private final GamePanel gp;
    public int x, y;
    private final NyxAttack attack = new NyxAttack();

    private Nyx(GamePanel gp) {
        this.gp = gp;
        if (look == null) {
            look = NyxLook.get();
        }
    }

    /** Cari petak kosong terdekat dari (HOME_COL, HOME_ROW). Cara pakai: gp.nyx = Nyx.spawn(gp). */
    public static Nyx spawn(GamePanel gp) {
        Nyx n = new Nyx(gp);
        int ts = gp.tileSize;
        n.x = HOME_COL * ts;
        n.y = HOME_ROW * ts;
        search:
        for (int r = 0; r <= 10; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    int px = (HOME_COL + dx) * ts, py = (HOME_ROW + dy) * ts;
                    if (!gp.colision.isBlockedByWorld(PLACE_BOX, px, py)) {
                        n.x = px;
                        n.y = py;
                        break search;
                    }
                }
            }
        }
        return n;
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

        if (!attack.draw(g2, look, drawX, drawY, size)) {   // lagi nyerang: frame serang (state 1 lalu 4), bukan idle
            // napas idle: ganti frame tiap 10 tick (0,25 detik), sama kayak player
            BufferedImage body = look.idle[0][(int) ((System.nanoTime() / 250_000_000L) % 2)];
            drawFrame(g2, body, "idle", "down", 0, drawX, drawY, size);
        }
    }
}
