package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import Main.GamePanel;

/**
 * Skill 2 Sword Taoist: Sword Intent. Satu musuh ditandai energi roh; semua serangan pedang Taoist ke musuh itu
 * dapat bonus damage yang naik selama tanda menempel. Bonus kembali ke awal kalau targetnya ganti atau mati.
 * Nggak ada efek area.
 */
final class SwordIntent {

    // ---- angka gampang diubah di sini (40 tick = 1 detik)
    static final int BONUS_START = 10;          // bonus awal (%)
    static final int BONUS_STEP = 5;            // tambahan per detik (%)
    static final int BONUS_MAX = 60;            // batas atas (%): tercapai setelah 10 detik
    private static final int STEP_TICKS = 40;
    private static final double LOSE_TILES = 10;    // lebih jauh dari ini tandanya lepas

    private final GamePanel gp;
    private final SwordTaoist owner;
    private Entity target;
    private int ticks;
    private boolean outside;                    // dunia tempat tanda dipasang

    SwordIntent(GamePanel gp, SwordTaoist owner) {
        this.gp = gp;
        this.owner = owner;
    }

    Entity target() { return target; }

    int bonusPercent() {
        return target == null ? 0 : Math.min(BONUS_MAX, BONUS_START + ticks / STEP_TICKS * BONUS_STEP);
    }

    /** Menandai target yang sama nggak mengulang hitungan; target lain mulai dari awal. */
    void mark(Entity e) {
        if (e == target) return;
        target = e;
        ticks = 0;
        outside = gp.inOutsideWorld();
    }

    void clear() {
        target = null;
        ticks = 0;
    }

    void update() {
        if (target == null) return;
        if (!valid()) clear();
        else if (bonusPercent() < BONUS_MAX) ticks++;
    }

    private boolean valid() {
        if (!RoyalWizard.isLive(target) || outside != gp.inOutsideWorld()) return false;
        if (target instanceof Guardian && !((Guardian) target).isHostile()) return false;
        return Math.hypot(target.x - owner.x, target.y - owner.y) <= LOSE_TILES * gp.tileSize;
    }

    /** Damage pedang ke musuh e, sudah termasuk bonus kalau e yang lagi ditandai. */
    int damage(Entity e, int base) {
        return e != null && e == target ? (int) Math.round(base * (100 + bonusPercent()) / 100.0) : base;
    }

    /** Tanda biru di atas kepala target + besar bonusnya; cincin luar terisi sampai bonus maksimal. */
    void draw(Graphics2D g2) {
        if (target == null || !valid()) return;
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        int cx = target.x + target.solidArea.x + target.solidArea.width / 2 + ox;
        int cy = target.y + target.solidArea.y - 34 + oy + (int) Math.round(Math.sin(ticks * 0.15) * 2);
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setColor(new Color(70, 170, 255, 80));
        g.fillOval(cx - 17, cy - 17, 34, 34);
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(30, 70, 130, 200));
        g.drawOval(cx - 13, cy - 13, 26, 26);
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(150, 225, 255));
        g.drawArc(cx - 13, cy - 13, 26, 26, 90, -360 * bonusPercent() / BONUS_MAX);

        // pedang kecil menunjuk ke bawah, ke arah target
        int[] bx = { cx - 3, cx + 3, cx + 3, cx, cx - 3 };
        int[] by = { cy - 4, cy - 4, cy + 5, cy + 10, cy + 5 };
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(20, 50, 100));
        g.drawPolygon(bx, by, 5);
        g.setColor(new Color(120, 205, 255));
        g.fillPolygon(bx, by, 5);
        g.setColor(new Color(235, 250, 255));
        g.drawLine(cx, cy - 9, cx, cy + 6);
        g.drawLine(cx - 6, cy - 4, cx + 6, cy - 4);

        g.setFont(new Font("Dialog", Font.BOLD, 11));
        FontMetrics fm = g.getFontMetrics();
        String text = "+" + bonusPercent() + "%";
        int tx = cx - fm.stringWidth(text) / 2, ty = cy - 18;
        g.setColor(Color.BLACK);
        g.drawString(text, tx + 1, ty + 1);
        g.setColor(new Color(170, 230, 255));
        g.drawString(text, tx, ty);
        g.dispose();
    }
}
