package World;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Kuda yang keluyuran di sekitar tempat dia muncul: diam sebentar, jalan ke salah satu dari 4 arah, diam lagi.
 * Belum bisa ditunggangi.
 * Sheet /Aset/Kuda/Kuda_{Idle,Walk}.png: tiap frame 256x192, baris: bawah (depan), atas (belakang), kiri, kanan.
 */
public class Horse {

    private static final int FRAME_W = 256, FRAME_H = 192;
    private static final int DRAW_W = 128, DRAW_H = 96;       // setengah ukuran asli
    private static final int LEFT = 2, RIGHT = 3;             // arah = nomor baris di sheet: 0 bawah, 1 atas, 2 kiri, 3 kanan
    private static final int[] DX = { 0, 0, -1, 1 }, DY = { 1, -1, 0, 0 };
    private static final int[] HOOF_Y = { 89, 91, 83, 83 };   // posisi telapak kaki di dalam frame, per arah

    private static final int SPEED = 1;                       // piksel per tick (game jalan 40 tick per detik)
    private static final int WANDER_TILES = 5;                // sejauh apa boleh pergi dari titik awal
    private static final int IDLE_FRAME_TICKS = 12, WALK_FRAME_TICKS = 5;

    private static BufferedImage[][] idle, walk;              // [arah][frame]; dimuat sekali saja

    private final GamePanel gp;
    private final Random random = new Random();
    private int footX, footY;                                 // koordinat dunia: tengah telapak kaki
    private int homeX, homeY;
    private int dir = LEFT;
    private int timer = 60, tick;
    private boolean walking, placed;

    public Horse(GamePanel gp) {
        this.gp = gp;
        if (idle == null) idle = load("/Aset/Kuda/Kuda_Idle.png");
        if (walk == null) walk = load("/Aset/Kuda/Kuda_Walk.png");
    }

    private static BufferedImage[][] load(String path) {
        try (InputStream in = Horse.class.getResourceAsStream(path)) {
            if (in == null) {
                System.err.println("[Horse] Gambar tidak ketemu: " + path + " (refresh project lalu build ulang)");
                return null;
            }
            BufferedImage sheet = ImageIO.read(in);
            BufferedImage[][] out = new BufferedImage[4][sheet.getWidth() / FRAME_W];
            for (int d = 0; d < out.length; d++) {
                for (int i = 0; i < out[d].length; i++) {
                    out[d][i] = new BufferedImage(DRAW_W, DRAW_H, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = out[d][i].createGraphics();
                    g.drawImage(sheet, 0, 0, DRAW_W, DRAW_H,
                            i * FRAME_W, d * FRAME_H, (i + 1) * FRAME_W, (d + 1) * FRAME_H, null);
                    g.dispose();
                }
            }
            return out;
        } catch (IOException e) {
            System.err.println("[Horse] Gagal membaca " + path + ": " + e.getMessage());
            return null;
        }
    }

    public void update() {
        if (gp.gameState != GamePanel.GameState.OUTSIDE) return;
        if (!placed) {
            place();
            return;
        }
        if (gp.isWorldFrozen()) return;
        // Jauh dari player: collision di situ (pohon, batu) bisa belum dimuat, jadi diam dulu
        int far = 30 * gp.tileSize;
        if (Math.abs(footX - gp.player.x) > far || Math.abs(footY - gp.player.y) > far) return;

        tick++;
        if (--timer <= 0) {
            walking = !walking;
            if (walking) dir = random.nextInt(4);
            timer = 40 + random.nextInt(walking ? 81 : 121);   // jalan 1-3 detik, diam 1-4 detik
            tick = 0;
        }
        if (!walking) return;

        int nx = footX + DX[dir] * SPEED, ny = footY + DY[dir] * SPEED;
        if (canStep(nx, ny)) {
            footX = nx;
            footY = ny;
        } else {                                               // mentok: berhenti sebentar, lalu cari arah lain
            walking = false;
            timer = 10 + random.nextInt(30);
            tick = 0;
        }
    }

    private boolean canStep(int nx, int ny) {
        int max = WANDER_TILES * gp.tileSize;
        if (Math.abs(nx - homeX) > max || Math.abs(ny - homeY) > max) return false;
        // Kalau sudah terlanjur numpuk (mis. player jalan menembus kuda), tetap boleh keluar
        if (!isGroundFree(nx, ny) && isGroundFree(footX, footY)) return false;
        return !isCrowded(nx, ny) || isCrowded(footX, footY);
    }

    /** Sekali saja: taruh kuda di tempat kosong di samping player (setelah posisi save dipasang). */
    private void place() {
        int t = gp.tileSize;
        int px = gp.player.x + t / 2, py = gp.player.y + t;    // kaki player
        int[][] offsets = { {2, 0}, {-2, 0}, {3, 0}, {-3, 0}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}, {0, 3}, {4, 0} };
        footX = px + offsets[0][0] * t;
        footY = py;
        for (int[] o : offsets) {
            int x = px + o[0] * t, y = py + o[1] * t;
            if (isGroundFree(x, y) && !isCrowded(x, y)) {
                footX = x;
                footY = y;
                break;
            }
        }
        homeX = footX;
        homeY = footY;
        dir = footX < px ? RIGHT : LEFT;                       // awalnya menghadap player
        placed = true;
    }

    /** Tidak ada tembok, pohon, batu, atau air di bawah kakinya. */
    private boolean isGroundFree(int x, int y) {
        Rectangle area = new Rectangle(x - 36, y - 24, 72, 24);
        for (Rectangle r : gp.objCol.objects) {
            if (r.intersects(area)) return false;
        }
        for (int col = area.x / gp.tileSize; col <= (area.x + area.width) / gp.tileSize; col++) {
            for (int row = area.y / gp.tileSize; row <= (area.y + area.height) / gp.tileSize; row++) {
                if (col < 0 || row < 0 || col >= gp.maxWorldCol || row >= gp.maxWorldRow) return false;
                int tile = gp.tileM.mapTileNum[col][row];
                if (gp.tileM.tile[tile] != null && gp.tileM.tile[tile].collision) return false;
            }
        }
        return true;
    }

    /** Badannya bakal menimpa NPC atau player. */
    private boolean isCrowded(int x, int y) {
        Rectangle body = new Rectangle(x - 40, y - 48, 80, 60);
        if (body.intersects(new Rectangle(gp.player.x, gp.player.y, gp.tileSize, gp.tileSize))) return true;
        for (Entitas.Entity n : gp.npc) {
            if (n != null && body.intersects(new Rectangle(n.x, n.y, gp.tileSize, gp.tileSize))) return true;
        }
        return false;
    }

    public boolean isPlaced() { return placed && idle != null && walk != null; }

    /** Garis kaki, buat urutan gambar (Y-sort) bareng player dan objek lain. */
    public int getSortY() { return footY; }

    public void draw(Graphics2D g2, int camX, int camY) {
        if (!isPlaced()) return;
        int d = dir;
        int sx = footX - camX + gp.player.screenX - DRAW_W / 2;
        int sy = footY - camY + gp.player.screenY - HOOF_Y[d];
        if (sx + DRAW_W < gp.viewMinX() || sx > gp.viewMaxX()
                || sy + DRAW_H < gp.viewMinY() || sy > gp.viewMaxY()) return;

        int shadowW = (d == LEFT || d == RIGHT) ? 70 : 32;
        g2.setColor(new Color(0, 0, 0, 90));
        Gfx.Fx.oval(g2, sx + (DRAW_W - shadowW) / 2, sy + HOOF_Y[d] - 8, shadowW, 14);

        BufferedImage[] anim = walking ? walk[d] : idle[d];
        int frame = (tick / (walking ? WALK_FRAME_TICKS : IDLE_FRAME_TICKS)) % anim.length;
        Gfx.Fx.sprite(g2, anim[frame], sx, sy, DRAW_W, DRAW_H);
    }
}
