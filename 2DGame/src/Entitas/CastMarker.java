package Entitas;

import java.awt.Graphics2D;
import java.awt.Rectangle;

import Main.GamePanel;

/**
 * Titik bidik kosong buat skill pahlawan. Waktu player membidik tempat yang nggak ada musuhnya, skill tetap jalan ke
 * titik itu dengan "musuh" siluman ini sebagai sasarannya: hidup, punya badan, tapi nggak kelihatan, nggak masuk daftar
 * apa pun, dan kebal (damage apa pun diabaikan). Dibuang begitu skill selesai.
 */
final class CastMarker extends Entity {

    CastMarker(GamePanel gp, int worldX, int worldY) {
        super(gp);
        solidArea = new Rectangle(8, 16, 32, 32);
        x = worldX - solidArea.x - solidArea.width / 2;     // pusat badan tepat di titik bidik
        y = worldY - solidArea.y - solidArea.height / 2;
        maxLife = 1_000_000;
        life = maxLife;
    }

    @Override public void takeDamage(int dmg) { }
    @Override public void takeDamageFromGuardian(int dmg, Guardian attacker) { }
    @Override public void takeDamage(int dmg, player attacker) { }
    @Override public void update() { }
    @Override public void draw(Graphics2D g2) { }
}
