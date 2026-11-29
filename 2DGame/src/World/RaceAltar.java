package World;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import Entitas.player;
import Main.GamePanel;

/**
 * Altar Ras di dekat reruntuhan tempat spawn.
 *
 * Alur: player dekat altar + tekan [E] -> muncul konfirmasi, tekan [E] lagi (dalam 3 detik) -> bayar
 * {@link player#RACE_REROLL_COST} Coin dan ras diacak (Skeleton 50% / Golemite 25% / Werewolf 25%).
 * Tombol REROLL di layar stat tetap ada, altar ini cuma jalur kedua.
 * Gambarnya dibikin pakai Graphics2D, jadi gak butuh file gambar. Posisi bisa diubah lewat WORLD_X / WORLD_Y.
 */
public class RaceAltar {

    /** Koordinat dunia (pojok kiri-atas altar). Ruin dekat spawn ada di (510, 680) - (710, 880). */
    public static final int WORLD_X = 650;
    public static final int WORLD_Y = 866;

    public static final int DRAW_W = 72;
    public static final int DRAW_H = 64;

    private static final long CONFIRM_MS = 3000;

    private final GamePanel gp;
    private long confirmUntil = 0;

    public RaceAltar(GamePanel gp) {
        this.gp = gp;
        // Altar padat: bagian bawah (alas batu) jadi penghalang.
        gp.objCol.add(WORLD_X + 6, WORLD_Y + DRAW_H / 2, DRAW_W - 12, DRAW_H / 2);
    }

    public Rectangle getInteractArea() {
        return new Rectangle(WORLD_X - 12, WORLD_Y - 12, DRAW_W + 24, DRAW_H + 24);
    }

    /** Dipakai buat Y-sort (urutan gambar terhadap player/NPC/monster). */
    public int getSortY() {
        return WORLD_Y + DRAW_H;
    }

    public boolean isPlayerNear(player p) {
        return p != null && p.getInteractArea().intersects(getInteractArea());
    }

    private boolean isConfirming() {
        return System.currentTimeMillis() < confirmUntil;
    }

    /** Player menekan [E]. Return true kalau altar memakai tombol E. */
    public boolean tryActivate(player p) {
        if (!isPlayerNear(p)) return false;

        if (!p.canAffordRaceReroll()) {
            confirmUntil = 0;
            p.rerollRace(); // sudah memunculkan pesan "NEED 100 COINS TO REROLL"
            return true;
        }
        if (!isConfirming()) {
            confirmUntil = System.currentTimeMillis() + CONFIRM_MS;
            if (gp.speechBubble != null) {
                gp.speechBubble.show("REROLL RACE FOR " + player.RACE_REROLL_COST + " COINS? PRESS E AGAIN");
            }
            return true;
        }
        confirmUntil = 0;
        p.rerollRace();
        return true;
    }

    /** Gambar altar. Dipanggil dari TileM.drawYSorted (di dalam transform zoom dunia). */
    public void draw(Graphics2D g2, int camX, int camY) {
        int sx = WORLD_X - camX + gp.player.screenX;
        int sy = WORLD_Y - camY + gp.player.screenY;

        if (sx + DRAW_W < gp.viewMinX() || sx > gp.viewMaxX()) return;
        if (sy + DRAW_H < gp.viewMinY() || sy > gp.viewMaxY()) return;

        // bayangan di dasar altar
        java.awt.Composite oc = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
        g2.setColor(Color.BLACK);
        g2.fillOval(sx + 2, sy + DRAW_H - 10, DRAW_W - 4, 18);
        g2.setComposite(oc);

        Color stone = new Color(112, 116, 128);
        Color stoneLight = new Color(150, 154, 168);
        Color stoneDark = new Color(62, 64, 76);

        // alas bertingkat
        g2.setColor(stoneDark);
        g2.fillRect(sx, sy + 44, DRAW_W, 18);
        g2.setColor(stone);
        g2.fillRect(sx + 3, sy + 41, DRAW_W - 6, 17);
        g2.setColor(stoneLight);
        g2.fillRect(sx + 3, sy + 41, DRAW_W - 6, 3);

        // tugu tengah
        g2.setColor(stoneDark);
        g2.fillRect(sx + 18, sy + 8, DRAW_W - 36, 36);
        g2.setColor(stone);
        g2.fillRect(sx + 20, sy + 10, DRAW_W - 40, 34);
        g2.setColor(stoneLight);
        g2.fillRect(sx + 20, sy + 10, 4, 34);

        // rune bercahaya (berdenyut pelan)
        float pulse = 0.55f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 380.0);
        int cx = sx + DRAW_W / 2, cy = sy + 26;
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pulse * 0.45f));
        g2.setColor(new Color(150, 90, 255));
        g2.fillOval(cx - 14, cy - 14, 28, 28);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, pulse + 0.2f)));
        g2.setColor(new Color(215, 185, 255));
        g2.drawOval(cx - 8, cy - 8, 16, 16);
        g2.drawLine(cx, cy - 8, cx, cy + 8);
        g2.drawLine(cx - 6, cy - 3, cx + 6, cy + 3);
        g2.drawLine(cx + 6, cy - 3, cx - 6, cy + 3);
        g2.setComposite(oc);

        if (isPlayerNear(gp.player)) {
            drawPrompt(g2, sx + DRAW_W / 2, sy - 6);
        }
    }

    private void drawPrompt(Graphics2D g2, int centerX, int bottomY) {
        Font old = g2.getFont();
        g2.setFont(new Font("Monospaced", Font.BOLD, 11));
        FontMetrics fm = g2.getFontMetrics();
        String text = isConfirming()
                ? "[E] Press again: reroll"
                : "[E] Race Altar (" + player.RACE_REROLL_COST + " Coin)";
        int w = fm.stringWidth(text) + 12;
        int h = fm.getHeight() + 2;
        int x = centerX - w / 2;
        int y = bottomY - h;

        java.awt.Composite oc = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
        g2.setColor(new Color(30, 22, 40));
        g2.fillRoundRect(x, y, w, h, 8, 8);
        g2.setComposite(oc);
        g2.setColor(new Color(190, 160, 230));
        g2.drawRoundRect(x, y, w, h, 8, 8);
        g2.setColor(new Color(240, 225, 255));
        g2.drawString(text, x + 6, y + h - 5);
        g2.setFont(old);
    }
}
