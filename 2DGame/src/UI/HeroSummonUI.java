package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

import Main.GamePanel;
import Main.HeroRoster;

/** Menu pemanggilan hero yang dibuka dengan tombol J. */
public final class HeroSummonUI {

    public boolean visible;

    private static final int PANEL_W = 460, PANEL_H = 210;
    private static final Color PANEL = new Color(28, 24, 22, 248);
    private static final Color BORDER = new Color(190, 151, 94);
    private static final Color GOLD = new Color(255, 215, 135);
    private static final Color TEXT = new Color(238, 229, 210);
    private static final Color MUTED = new Color(145, 132, 118);
    private static final Font TITLE = new Font("Monospaced", Font.BOLD, 16);
    private static final Font LABEL = new Font("Monospaced", Font.BOLD, 13);
    private static final Font SMALL = new Font("Monospaced", Font.PLAIN, 10);

    private final GamePanel gp;
    private Rectangle juggernautButton;
    private Rectangle nyxButton;

    public HeroSummonUI(GamePanel gp) { this.gp = gp; }

    public void open() {
        visible = true;
        gp.KeyH.escPressed = false;
    }

    public void close() { visible = false; }

    public void handleKey(int code) {
        if (!visible) return;
        if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_J) {
            close();
        } else if (code == KeyEvent.VK_1 || code == KeyEvent.VK_NUMPAD1) {
            choose(HeroRoster.Hero.JUGGERNAUT);
        } else if (code == KeyEvent.VK_2 || code == KeyEvent.VK_NUMPAD2) {
            choose(HeroRoster.Hero.NYX);
        }
    }

    public boolean handleMousePressed(MouseEvent e) {
        if (!visible) return false;
        if (e.getButton() == MouseEvent.BUTTON1) {
            int px = panelX(), py = panelY();
            if (CloseButton.rect(px, py, PANEL_W, 10, 8).contains(e.getPoint())) {
                close();
                return true;
            }
            if (juggernautButton != null && juggernautButton.contains(e.getPoint())) {
                choose(HeroRoster.Hero.JUGGERNAUT);
                return true;
            }
            if (nyxButton != null && nyxButton.contains(e.getPoint())) {
                choose(HeroRoster.Hero.NYX);
                return true;
            }
        }
        return true; // modal: klik di luar pilihan tidak diteruskan ke dunia
    }

    private void choose(HeroRoster.Hero hero) {
        if (!gp.heroRoster.has(hero)) return;
        if (hero == HeroRoster.Hero.JUGGERNAUT && gp.juggernaut != null) {
            gp.juggernaut.toggleCall();
        } else if (hero == HeroRoster.Hero.NYX && gp.nyx != null) {
            gp.nyx.toggleCall();
        }
        close();
    }

    private int panelX() { return (gp.screenWidth - PANEL_W) / 2; }
    private int panelY() { return (gp.screenHeight - PANEL_H) / 2; }

    public void draw(Graphics2D g) {
        if (!visible) return;
        int px = panelX(), py = panelY(), mid = px + PANEL_W / 2;
        g.setColor(new Color(0, 0, 0, 155));
        g.fillRect(0, 0, gp.screenWidth, gp.screenHeight);
        g.setColor(PANEL);
        g.fillRoundRect(px, py, PANEL_W, PANEL_H, 16, 16);
        g.setColor(BORDER);
        g.setStroke(new BasicStroke(2));
        g.drawRoundRect(px, py, PANEL_W, PANEL_H, 16, 16);
        g.setStroke(new BasicStroke(1));
        CloseButton.draw(g, CloseButton.rect(px, py, PANEL_W, 10, 8));
        centered(g, "PILIH PAHLAWAN", TITLE, GOLD, mid, py + 32);
        centered(g, "Pilih hero yang ingin dipanggil atau dipulangkan", SMALL, TEXT, mid, py + 52);

        int bw = 190, bh = 64, gap = 18, by = py + 76;
        int bx = mid - bw - gap / 2;
        juggernautButton = new Rectangle(bx, by, bw, bh);
        nyxButton = new Rectangle(mid + gap / 2, by, bw, bh);
        drawChoice(g, juggernautButton, HeroRoster.Hero.JUGGERNAUT, 1);
        drawChoice(g, nyxButton, HeroRoster.Hero.NYX, 2);
        centered(g, "ESC / J = tutup", SMALL, MUTED, mid, py + 184);
    }

    private void drawChoice(Graphics2D g, Rectangle r, HeroRoster.Hero hero, int key) {
        boolean owned = gp.heroRoster.has(hero);
        boolean alive = hero == HeroRoster.Hero.JUGGERNAUT
                ? gp.juggernaut != null && gp.juggernaut.isAlive()
                : gp.nyx != null && gp.nyx.isAlive();
        boolean following = hero == HeroRoster.Hero.JUGGERNAUT
                ? gp.juggernaut != null && gp.juggernaut.isFollowing()
                : gp.nyx != null && gp.nyx.isFollowing();
        g.setColor(owned ? new Color(73, 55, 38) : new Color(42, 38, 35));
        g.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g.setColor(owned ? GOLD : new Color(95, 88, 80));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        String title = hero == HeroRoster.Hero.JUGGERNAUT ? "JUGGERNAUT" : "NYX";
        centered(g, "[" + key + "] " + title, LABEL, owned ? TEXT : MUTED,
                r.x + r.width / 2, r.y + 25);
        String status = !owned ? "BELUM DIMILIKI" : !alive ? "RESPAWN" : following ? "PULANGKAN" : "PANGGIL";
        centered(g, status, SMALL, owned ? GOLD : MUTED, r.x + r.width / 2, r.y + 46);
    }

    private void centered(Graphics2D g, String text, Font font, Color color, int cx, int y) {
        g.setFont(font);
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, y);
    }
}
