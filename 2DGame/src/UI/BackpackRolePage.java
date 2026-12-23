package UI;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import Main.GamePanel;
import Skill.SkillManager.Role;

/** Halaman ROLE di backpack: pilih Fighter atau Magic. Skill role yang gak aktif gak bisa dipakai. */
final class BackpackRolePage {

    private static final String[] TITLE = {"FIGHTER", "MAGIC"};                 // urutan = Role.values()
    private static final Color[] ACCENT = {new Color(240, 120, 60), new Color(110, 160, 255)};
    private static final String[][][] SKILLS = {                                 // {tombol, nama, penjelasan}
        {{"V", "Barrage", "Teleport ke musuh, tinju bertubi-tubi"}},
        {{"F", "Fireball", "Tahan F: makin lama makin kuat"},
         {"G", "Thunder Strike", "Sambaran geledek ke musuh"}},
    };

    private final Rectangle[] cards = {new Rectangle(), new Rectangle()};

    void draw(Graphics2D g2, int x, int y, int w, int h, GamePanel gp) {
        Role active = gp.player.skillManager.role;
        int gap = 12, cardW = (w - gap) / 2;
        for (int i = 0; i < cards.length; i++) {
            Rectangle r = cards[i];
            r.setBounds(x + i * (cardW + gap), y, cardW, h);
            boolean on = active == Role.values()[i];

            g2.setColor(new Color(35, 25, 20));
            g2.fillRect(r.x, r.y, r.width, r.height);
            g2.setColor(on ? ACCENT[i] : new Color(120, 100, 80));
            g2.drawRect(r.x, r.y, r.width, r.height);
            if (on) g2.drawRect(r.x + 1, r.y + 1, r.width - 2, r.height - 2);

            g2.setFont(new Font("Monospaced", Font.BOLD, 22));
            g2.setColor(ACCENT[i]);
            g2.drawString(TITLE[i], r.x + 16, r.y + 34);

            int sy = r.y + 56;
            for (String[] s : SKILLS[i]) {
                g2.setColor(new Color(60, 45, 35));
                g2.fillRect(r.x + 12, sy, r.width - 24, 58);
                g2.setColor(ACCENT[i]);
                g2.fillRect(r.x + 20, sy + 13, 32, 32);
                g2.setFont(new Font("Monospaced", Font.BOLD, 18));
                g2.setColor(Color.BLACK);
                g2.drawString(s[0], r.x + 31, sy + 36);
                g2.setFont(new Font("Monospaced", Font.BOLD, 13));
                g2.setColor(Color.WHITE);
                g2.drawString(s[1], r.x + 60, sy + 25);
                g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
                g2.setColor(new Color(210, 190, 160));
                g2.drawString(s[2], r.x + 60, sy + 43);
                sy += 66;
            }

            g2.setFont(new Font("Monospaced", Font.BOLD, 13));
            g2.setColor(on ? ACCENT[i] : new Color(190, 170, 140));
            String label = on ? "ROLE AKTIF" : "Klik untuk pilih";
            g2.drawString(label, r.x + (r.width - g2.getFontMetrics().stringWidth(label)) / 2, r.y + r.height - 16);
        }
    }

    void click(int mx, int my, GamePanel gp) {
        for (int i = 0; i < cards.length; i++) {
            if (cards[i].contains(mx, my)) gp.player.skillManager.role = Role.values()[i];
        }
    }
}
