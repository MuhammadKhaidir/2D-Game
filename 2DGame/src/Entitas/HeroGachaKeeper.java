package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

import Main.GamePanel;

/**
 * Seraphine: NPC gacha pahlawan di alun-alun Istana Kerajaan. Diam di atas lingkaran pemanggilan; tekan E buat ngobrol,
 * pilih "Panggil pahlawan" buat buka UI.HeroGachaUI. Sprite-nya digambar sendiri dari pola teks di bawah.
 */
public class HeroGachaKeeper extends Entity {

    public static final String DIALOG_ID = "herogacha";
    private static final String DISPLAY_NAME = "Seraphine, Pemanggil";
    private static final String TALK_HINT = "[E] Talk";
    private static final int HOME_COL = 694, HOME_ROW = 145;   // alun-alun, barat laut air mancur

    // Setengah badan kiri (12 kolom), dicerminkan jadi 24. Tiap huruf = satu piksel.
    private static final String[] HALF = {
        "............", "..........OO", "........OOPP", ".......OPPLL", "......OPPLPP", ".....OPLPGGG",
        ".....OPPGHHH", "....OPPGHHHH", "....OPPGHSSS", "....OPPGHSES", "....OPPGHSSS", "....OPPGHHSS",
        ".....OPPGHOO", "....OPPPGHGG", "...OPLPPPGHG", "..OPLPPPPPGP", "..OPLPOPPPGP", ".OPLPPOPPSOP",
        ".OPLPPOPSSOP", ".OGGGOOPPSOP", "..OSSOPPPPOO", "...OOOPPPPGG", ".....OPLPPGG", "....OPPLPPGG",
        "....OPLPPPGG", "...OPPLPPPGG", "...OPLPPPPGG", "..OPPLPPPPGG", "..OPLPPPPPGG", "..OGGGGGGGGG",
        "..OOOOOOOOOO",
    };
    private static final String[] ORB = { ".OOOO.", "OCWCCO", "OCCCCO", "OcCCcO", ".OOOO." };

    private static final BufferedImage BODY = paint(HALF, true);
    private static final BufferedImage ORB_IMG = paint(ORB, false);

    private int tick = 0;

    public HeroGachaKeeper(GamePanel gp) {
        super(gp);
        int ts = gp.tileSize;
        direction = "down";
        speed = 0;
        npcState = NPCState.STAY;
        name = DISPLAY_NAME;
        dialogId = DIALOG_ID;
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;

        x = HOME_COL * ts;
        y = HOME_ROW * ts;
        search:
        for (int r = 0; r <= 8; r++)
            for (int dy = -r; dy <= r; dy++)
                for (int dx = -r; dx <= r; dx++) {
                    int px = (HOME_COL + dx) * ts, py = (HOME_ROW + dy) * ts;
                    if (!gp.colision.isBlockedByWorld(solidArea, px, py)) {
                        x = px;
                        y = py;
                        break search;
                    }
                }
    }

    public static void registerDialog(GamePanel gp) {
        DialogNode root = new DialogNode(
            "Roh para pahlawan masih menjaga kerajaan ini. Beri aku " + Main.HeroRoster.PULL_COST
          + " Coin, dan akan kucoba memanggil salah satunya.");
        root.addOption("Panggil pahlawan.", null, () -> gp.heroGacha.open());
        root.addOption("Lain kali.", null);
        gp.dialogMap.put(DIALOG_ID, root);
    }

    public void initDialog() {
        dialogRoot = gp.dialogMap.get(dialogId);
        currentDialog = dialogRoot;
    }

    /** Potret pahlawan (menghadap depan) buat layar gacha. */
    public static BufferedImage portrait(Main.HeroRoster.Hero h) {
        // potong rapat ke badannya (ukuran kanvas tiap hero beda)
        if (h == Main.HeroRoster.Hero.JUGGERNAUT)
            return JuggernautLook.get().idle[0].getSubimage(JuggernautLook.FOOT_X - 64, JuggernautLook.FOOT_Y - 103, 128, 128);
        if (h == Main.HeroRoster.Hero.NYX) return Nyx.portrait();
        if (h == Main.HeroRoster.Hero.HELLFLAME) return Hellflame.portrait();
        if (h == Main.HeroRoster.Hero.SWORD_TAOIST) return SwordTaoist.portrait();
        if (h == Main.HeroRoster.Hero.ELF) return Elf.portrait();
        if (h == Main.HeroRoster.Hero.KNIFE) return KnifeThrower.portrait();
        return RoyalWizardLook.get().idle[0].getSubimage(12, 8, 40, 40);
    }

    private static BufferedImage paint(String[] rows, boolean mirror) {
        int half = rows[0].length(), w = mirror ? half * 2 : half;
        BufferedImage img = new BufferedImage(w, rows.length, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows.length; y++)
            for (int x = 0; x < w; x++) {
                int argb = color(rows[y].charAt(x < half ? x : w - 1 - x));
                if (argb != 0) img.setRGB(x, y, argb);
            }
        return img;
    }

    private static int color(char c) {
        switch (c) {
            case 'O': return 0xFF1B1030;   // garis tepi
            case 'P': return 0xFF5B2A86;   // jubah ungu
            case 'L': return 0xFF8246B4;   // jubah terang
            case 'G': return 0xFFE8B840;   // emas
            case 'H': return 0xFFE6E4F0;   // rambut perak
            case 'S': return 0xFFF2C29A;   // kulit
            case 'E': return 0xFF2FB8D8;   // mata
            case 'C': return 0xFF5FE6FF;   // bola kristal
            case 'c': return 0xFF2A9CC8;
            case 'W': return 0xFFFFFFFF;
            default:  return 0;
        }
    }

    @Override
    public void setAction() {}

    @Override
    public void update() {
        tick++;
        if (talkCooldown > 0) talkCooldown--;
    }

    @Override
    public void draw(Graphics2D g2) {
        int ts = gp.tileSize, px = ts / 24;                     // 1 piksel sprite = 2 piksel layar
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        if (sx + ts * 3 < gp.viewMinX() || sx - ts * 2 > gp.viewMaxX()
                || sy + ts * 2 < gp.viewMinY() || sy - ts * 2 > gp.viewMaxY()) return;

        int cx = sx + ts / 2, feet = sy + ts - 4;
        // lingkaran pemanggilan di tanah
        g2.setColor(new Color(150, 90, 230, 60));
        g2.fillOval(cx - 46, feet - 18, 92, 36);
        g2.setColor(new Color(120, 230, 255, 170));
        g2.drawOval(cx - 46, feet - 18, 92, 36);
        g2.drawOval(cx - 36, feet - 14, 72, 28);
        for (int i = 0; i < 6; i++) {
            double a = tick * 0.02 + i * Math.PI / 3;
            g2.fillRect(cx + (int) (Math.cos(a) * 41) - 2, feet + (int) (Math.sin(a) * 16) - 2, 4, 4);
        }

        PlayerLook.KEEPER.draw(g2, gp, sx, sy, "idle", "down", 0);
        int bh = BODY.getHeight() * px;   // tinggi lama, dipakai buat posisi bola kristal

        // bola kristal melayang di depan dada
        int bob = (int) Math.round(Math.sin(tick * 0.08) * 3);
        int ow = ORB_IMG.getWidth() * px, oh = ORB_IMG.getHeight() * px;
        int oy = feet - bh + 17 * px + bob;
        g2.setColor(new Color(95, 230, 255, 55 + (int) (25 * Math.sin(tick * 0.12))));
        g2.fillOval(cx - 14, oy + oh / 2 - 14, 28, 28);
        g2.drawImage(ORB_IMG, cx - ow / 2, oy, ow, oh, null);
    }

    @Override
    public void drawOverhead(Graphics2D g2) {
        int ts = gp.tileSize;
        int cx = x - gp.player.x + gp.player.screenX + ts / 2;
        int nameY = y - gp.player.y + gp.player.screenY - ts / 3 - 10;

        g2.setFont(new Font("Dialog", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(Color.BLACK);
        g2.drawString(DISPLAY_NAME, cx - fm.stringWidth(DISPLAY_NAME) / 2 + 1, nameY + 1);
        g2.setColor(new Color(215, 185, 255));
        g2.drawString(DISPLAY_NAME, cx - fm.stringWidth(DISPLAY_NAME) / 2, nameY);

        if (gp.player.getInteractArea().intersects(getInteractArea())) {
            g2.setFont(new Font("Dialog", Font.PLAIN, 11));
            fm = g2.getFontMetrics();
            int w = fm.stringWidth(TALK_HINT);
            g2.setColor(new Color(0, 0, 0, 160));
            g2.fillRoundRect(cx - w / 2 - 4, nameY - 28, w + 8, 16, 6, 6);
            g2.setColor(Color.WHITE);
            g2.drawString(TALK_HINT, cx - w / 2, nameY - 16);
        }
    }

    @Override
    public Rectangle getInteractArea() {
        return new Rectangle(x - gp.tileSize, y - gp.tileSize, gp.tileSize * 3, gp.tileSize * 3);
    }
}
