package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import Main.GamePanel;

/**
 * Boneka latihan (dipanggil dari Dev Mode). Ada di gp.monsters, jadi hero & Pendekar otomatis menyerangnya,
 * tapi dia gak gerak, gak nyerang, dan gak bisa mati.
 */
public class Dummy extends Entity {

    private static final int HP = 1_000_000;
    private final int homeX, homeY;
    private int shake;

    public Dummy(GamePanel gp, int x, int y) {
        super(gp);
        name = "Dummy";
        this.x = homeX = x;
        this.y = homeY = y;
        maxLife = life = HP;
        direction = "down";
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
    }

    /** Semua jalur damage (player, hero, Pendekar, Guardian) lewat sini: cuma muncul angka, HP gak berkurang. */
    @Override
    public void takeDamage(int dmg, player attacker) {
        if (dmg <= 0) return;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);
        life = maxLife;
        shake = 10;
    }

    @Override
    public void update() {
        x = homeX;               // kebal dorongan / tarikan
        y = homeY;
        life = maxLife;
        isKnockback = false;
        if (shake > 0) shake--;
    }

    @Override
    public void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX + (shake % 4 < 2 ? 0 : 3);
        int sy = y - gp.player.y + gp.player.screenY;
        int cx = sx + ts / 2;

        drawShadow(g2);
        g2.setColor(new Color(92, 60, 34));           // tiang + palang lengan
        g2.fillRect(cx - 3, sy + 24, 6, 24);
        g2.fillRect(cx - 20, sy + 10, 40, 6);
        g2.setColor(new Color(204, 166, 92));         // badan & kepala jerami
        g2.fillRoundRect(cx - 11, sy + 4, 22, 30, 10, 10);
        g2.fillOval(cx - 9, sy - 14, 18, 18);
        g2.setColor(new Color(120, 82, 40));          // ikatan tali
        g2.fillRect(cx - 11, sy + 25, 22, 3);
        g2.fillRect(cx - 7, sy + 2, 14, 3);
        g2.setColor(new Color(190, 40, 40));          // sasaran
        g2.fillOval(cx - 7, sy + 9, 14, 14);
        g2.setColor(Color.WHITE);
        g2.fillOval(cx - 4, sy + 12, 8, 8);
        g2.setColor(new Color(190, 40, 40));
        g2.fillOval(cx - 2, sy + 14, 4, 4);

        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(Color.WHITE);
        g2.drawString(name, cx - g2.getFontMetrics().stringWidth(name) / 2, sy - 18);
    }
}
