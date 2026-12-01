package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

import Gfx.Renderer;
import Main.GamePanel;

/**
 * Panel pengaturan: pilih level grafik LOW / MEDIUM / HIGH / ULTRA.
 * Dibuka lewat ikon gerigi (di bawah minimap, atau pojok kanan atas menu utama) dan menu Settings.
 * Selama panel terbuka dunia dijeda.
 */
public class SettingsUI {

    public boolean visible = false;

    private static final int W = 430, H = 262;
    private static final int OPT_W = 92, OPT_H = 44, OPT_GAP = 10;

    private static final Color BORDER_DARK = new Color(45, 30, 20);
    private static final Color BORDER = new Color(214, 176, 122);
    private static final Color BODY = new Color(70, 49, 34);
    private static final Color SLOT = new Color(48, 34, 25);
    private static final Color SLOT_HOVER = new Color(104, 76, 50);
    private static final Color GOLD = new Color(255, 214, 112);
    private static final Color TEXT = new Color(244, 232, 208);
    private static final Color MUTED = new Color(184, 163, 134);

    private static final String[] INFO = {
        "Paling ringan: tampilan asli tanpa efek cahaya.",
        "Cahaya dinamis, bayangan, dan bloom.",
        "Medium + pantulan air dan sinar matahari sore.",
        "Paling cakep: High + blur kedalaman (efek 3D)."
    };

    private final GamePanel gp;

    public SettingsUI(GamePanel gp) { this.gp = gp; }

    public void open() { visible = true; }

    public void close() { visible = false; }

    // ============================================================ posisi

    private Rectangle panel() {
        return new Rectangle((gp.screenWidth - W) / 2, (gp.screenHeight - H) / 2, W, H);
    }

    /** Kotak tombol level grafik ke-i (urut LOW..ULTRA). */
    public Rectangle option(int i) {
        Rectangle p = panel();
        int total = 4 * OPT_W + 3 * OPT_GAP;
        return new Rectangle(p.x + (W - total) / 2 + i * (OPT_W + OPT_GAP), p.y + 108, OPT_W, OPT_H);
    }

    public Rectangle closeRect() {
        Rectangle p = panel();
        return CloseButton.rect(p.x, p.y, p.width, 14, 12);
    }

    /** Ikon gerigi di pojok kanan atas menu utama. */
    public Rectangle menuGear() {
        return new Rectangle(gp.screenWidth - 52, 14, 38, 38);
    }

    private boolean menuGearShown() {
        MainMenu m = gp.mainMenu;
        return m != null && m.active
                && (m.menuState == MainMenu.MenuState.MAIN || m.menuState == MainMenu.MenuState.SETTINGS);
    }

    // ============================================================= input

    /** True kalau kliknya dipakai pengaturan (panel terbuka, atau kena gerigi di menu utama). */
    public boolean handleMousePressed(MouseEvent e) {
        if (visible) {
            if (e.getButton() != MouseEvent.BUTTON1) return true;
            if (closeRect().contains(e.getPoint())) { close(); return true; }
            for (int i = 0; i < 4; i++) {
                if (option(i).contains(e.getPoint())) { choose(i); return true; }
            }
            if (!panel().contains(e.getPoint())) close();
            return true;
        }
        if (e.getButton() == MouseEvent.BUTTON1 && menuGearShown() && menuGear().contains(e.getPoint())) {
            open();
            return true;
        }
        return false;
    }

    public void handleKey(int code) {
        int q = gp.gfx.quality();
        if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_ENTER) close();
        else if (code == KeyEvent.VK_A || code == KeyEvent.VK_LEFT) choose(Math.max(Renderer.LOW, q - 1));
        else if (code == KeyEvent.VK_D || code == KeyEvent.VK_RIGHT) choose(Math.min(Renderer.ULTRA, q + 1));
        else if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_4) choose(code - KeyEvent.VK_1);
        else if (code == KeyEvent.VK_F8) gp.gfx.cycleQuality();
    }

    private void choose(int level) {
        if (level != gp.gfx.quality()) gp.gfx.setQuality(level);
    }

    // ============================================================ gambar

    /** Panel (kalau terbuka). Di menu utama sekalian menggambar ikon geriginya. */
    public void draw(Graphics2D g) {
        boolean gear = menuGearShown();
        if (!visible && !gear) return;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (gear) {
            Rectangle r = menuGear();
            boolean hover = !visible && r.contains(gp.mouseX, gp.mouseY);
            g2.setColor(new Color(0, 0, 0, hover ? 190 : 140));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            paintGear(g2, new Rectangle(r.x + 4, r.y + 4, r.width - 8, r.height - 8),
                    hover ? Color.WHITE : GOLD, BORDER_DARK);
        }
        if (visible) drawPanel(g2);
        g2.dispose();
    }

    private void drawPanel(Graphics2D g2) {
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

        Rectangle p = panel();
        g2.setColor(BORDER_DARK);
        g2.fillRoundRect(p.x - 4, p.y - 4, p.width + 8, p.height + 8, 16, 16);
        g2.setColor(BORDER);
        g2.fillRoundRect(p.x - 2, p.y - 2, p.width + 4, p.height + 4, 14, 14);
        g2.setColor(BODY);
        g2.fillRoundRect(p.x + 1, p.y + 1, p.width - 2, p.height - 2, 11, 11);

        // judul
        g2.setFont(new Font("Monospaced", Font.BOLD, 20));
        String title = "PENGATURAN";
        int tw = g2.getFontMetrics().stringWidth(title);
        int tx = p.x + (p.width - tw - 34) / 2;
        paintGear(g2, new Rectangle(tx, p.y + 13, 26, 26), GOLD, BORDER_DARK);
        shadowText(g2, title, tx + 34, p.y + 33, GOLD);
        g2.setColor(new Color(214, 176, 122, 110));
        g2.fillRect(p.x + 18, p.y + 52, p.width - 36, 2);

        CloseButton.draw(g2, closeRect());

        g2.setFont(new Font("Monospaced", Font.BOLD, 14));
        shadowText(g2, "GRAFIK", option(0).x, p.y + 88, TEXT);

        int current = gp.gfx.quality(), shown = current;
        for (int i = 0; i < 4; i++) {
            Rectangle r = option(i);
            boolean selected = i == current, hover = r.contains(gp.mouseX, gp.mouseY);
            if (hover) shown = i;
            g2.setColor(selected ? GOLD : hover ? SLOT_HOVER : SLOT);
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(selected || hover ? Color.WHITE : BORDER);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);

            String name = Renderer.qualityName(i);
            g2.setFont(new Font("Monospaced", Font.BOLD, 15));
            int nx = r.x + (r.width - g2.getFontMetrics().stringWidth(name)) / 2;
            if (selected) {
                g2.setColor(BORDER_DARK);
                g2.drawString(name, nx, r.y + 23);
            } else {
                shadowText(g2, name, nx, r.y + 23, TEXT);
            }
            // batang tingkat: makin tinggi levelnya makin banyak yang terisi
            for (int k = 0; k < 4; k++) {
                g2.setColor(k <= i ? (selected ? BORDER_DARK : GOLD) : new Color(0, 0, 0, 90));
                g2.fillRect(r.x + r.width / 2 - 23 + k * 12, r.y + 31, 10, 5);
            }
        }

        g2.setFont(new Font("Monospaced", Font.PLAIN, 13));
        centered(g2, INFO[shown], p, p.y + 186, TEXT);
        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        centered(g2, "Klik / A D / 1-4 : pilih     ESC : tutup", p, p.y + 224, MUTED);
        centered(g2, "F8 : ganti cepat saat bermain", p, p.y + 242, MUTED);
    }

    private static void centered(Graphics2D g2, String s, Rectangle p, int y, Color c) {
        FontMetrics fm = g2.getFontMetrics();
        shadowText(g2, s, p.x + (p.width - fm.stringWidth(s)) / 2, y, c);
    }

    private static void shadowText(Graphics2D g2, String s, int x, int y, Color c) {
        g2.setColor(new Color(0, 0, 0, 150));
        g2.drawString(s, x + 1, y + 2);
        g2.setColor(c);
        g2.drawString(s, x, y);
    }

    /** Ikon gerigi 8 gigi, digambar dengan kode (tanpa file gambar), pas di dalam kotak r. */
    public static void paintGear(Graphics2D g2, Rectangle r, Color color, Color outline) {
        double u = r.width / 26.0, cx = r.x + r.width / 2.0, cy = r.y + r.height / 2.0;
        Path2D.Double teeth = new Path2D.Double();
        // tiap gigi: naik, puncak datar, turun, lalu lembah ke gigi berikutnya
        double[][] profile = {{-17, 8.0}, {-10, 11.5}, {10, 11.5}, {17, 8.0}};
        for (int i = 0; i < 8; i++) {
            for (int k = 0; k < profile.length; k++) {
                double a = Math.toRadians(i * 45 + profile[k][0]);
                double px = cx + Math.cos(a) * profile[k][1] * u, py = cy + Math.sin(a) * profile[k][1] * u;
                if (i == 0 && k == 0) teeth.moveTo(px, py);
                else teeth.lineTo(px, py);
            }
        }
        teeth.closePath();
        Area gear = new Area(teeth);
        gear.subtract(new Area(new Ellipse2D.Double(cx - 3.8 * u, cy - 3.8 * u, 7.6 * u, 7.6 * u)));

        Shape s = gear;
        java.awt.Stroke old = g2.getStroke();
        g2.setStroke(new BasicStroke((float) (3.5 * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(outline);
        g2.draw(s);
        g2.setColor(color);
        g2.fill(s);
        g2.setStroke(old);
    }
}
