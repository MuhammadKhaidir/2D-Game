package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Sword Taoist: pahlawan baru, baru desain + animasi idle (melayang di atas pedang biru) di alun-alun istana.
 * Belum punya stat / skill / tabrakan dan belum masuk gacha.
 * Sprite: src/Aset/SwordTaoist/idle.png (dibuat tools/generate_sword_taoist.py).
 * Baris = arah (0 depan, 1 belakang, 2 kiri, 3 kanan), kolom = frame.
 */
public class SwordTaoist {

    private static final String NAME = "Sword Taoist";
    private static final int HOME_COL = 697, HOME_ROW = 148;    // alun-alun, di sebelah Seraphine
    private static final int FRAME = 64, FRAMES = 8, TICKS = 8, FACE_TICKS = 240;
    private static final int LIFT = 34;                          // tinggi melayang dari tanah (piksel layar)

    private final GamePanel gp;
    private final BufferedImage[][] idle = new BufferedImage[4][FRAMES];
    public final int x, y;
    private int tick;

    public SwordTaoist(GamePanel gp) {
        this.gp = gp;
        x = HOME_COL * gp.tileSize;
        y = HOME_ROW * gp.tileSize;
        try (InputStream in = SwordTaoist.class.getResourceAsStream("/Aset/SwordTaoist/idle.png")) {
            if (in == null) {
                System.err.println("[SwordTaoist] sprite nggak ketemu (Refresh project di Eclipse)");
                return;
            }
            BufferedImage sheet = ImageIO.read(in);
            for (int d = 0; d < 4; d++)
                for (int f = 0; f < FRAMES; f++)
                    idle[d][f] = sheet.getSubimage(f * FRAME, d * FRAME, FRAME, FRAME);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void update() {
        tick++;
    }

    public int getSortY() {
        return y + gp.tileSize;
    }

    public boolean isOnScreen() {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx + ts * 3 > gp.viewMinX() && sx - ts * 2 < gp.viewMaxX()
                && sy + ts * 3 > gp.viewMinY() && sy - ts * 2 < gp.viewMaxY();
    }

    public void draw(Graphics2D g2) {
        int ts = gp.tileSize, size = ts * 2;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int bob = (int) Math.round(Math.sin(tick * 0.06) * 4);
        int lift = LIFT + bob;
        int cx = sx + ts / 2;

        // bayangan di tanah: mengecil waktu dia naik
        g2.setColor(new Color(0, 0, 0, 70 - bob * 3));
        g2.fillOval(cx - 22 + bob, sy + ts - 8, 44 - bob * 2, 12);

        int drawX = sx - ts / 2, drawY = sy - ts / 3 - lift;
        // idle berputar pelan: depan -> kiri -> belakang -> kanan
        int[] faces = { 0, 2, 1, 3 };
        BufferedImage img = idle[faces[(tick / FACE_TICKS) % faces.length]][(tick / TICKS) % FRAMES];
        if (img != null) Gfx.Fx.sprite(g2, img, drawX, drawY, size, size);

        g2.setFont(new Font("Dialog", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        int tx = cx - fm.stringWidth(NAME) / 2, ty = drawY + 6;
        g2.setColor(Color.BLACK);
        g2.drawString(NAME, tx + 1, ty + 1);
        g2.setColor(new Color(150, 220, 255));
        g2.drawString(NAME, tx, ty);
    }
}
