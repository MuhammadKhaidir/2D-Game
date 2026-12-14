package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.event.MouseEvent;

import Entitas.Entity;
import Entitas.Juggernaut;
import Entitas.RoyalWizard;
import Main.GamePanel;

/**
 * Input perintah skill pahlawan. Klik badan pahlawan, pilih kotak angka skill,
 * lalu klik titik tujuan. Titik bidik selalu dibatasi lingkaran jangkauan dunia.
 */
public final class HeroSkillCommandUI {

    private static final int PANEL_W = 258;
    private static final int PANEL_H = 66;
    private static final int CELL_W = 120;
    private static final int CELL_H = 50;
    private static final int PANEL_GAP = 4;

    private static final Font LABEL = new Font("Arial", Font.BOLD, 12);
    private static final Font SMALL = new Font("Arial", Font.PLAIN, 10);
    private static final Font NUMBER = new Font("Arial", Font.BOLD, 14);

    private final GamePanel gp;
    private Juggernaut selectedJuggernaut;
    private RoyalWizard selectedWizard;
    private int selectedSkill = -1;
    private boolean aiming;
    private String notice = "";
    private int noticeTicks;

    public HeroSkillCommandUI(GamePanel gp) {
        this.gp = gp;
    }

    /** Dipanggil sebelum update dunia; panel modal membatalkan mode perintah supaya input tidak nyangkut. */
    public void update() {
        if (noticeTicks > 0) noticeTicks--;
        if (!inputAllowed() || !selectedHeroAlive()) {
            clearSelection();
            return;
        }
        if (gp.KeyH.escPressed && selectedHero() != null) {
            gp.KeyH.escPressed = false;
            if (aiming) {
                aiming = false;
                selectedSkill = -1;
                setNotice("Bidikan dibatalkan.");
            } else {
                clearSelection();
            }
        }
    }

    /** Mengembalikan true bila klik sudah dipakai oleh sistem perintah pahlawan. */
    public boolean handleMousePressed(MouseEvent e) {
        if (e.getButton() != MouseEvent.BUTTON1 || !inputAllowed()) return false;

        gp.mouseX = e.getX();
        gp.mouseY = e.getY();
        int worldX = gp.screenToWorldX(e.getX());
        int worldY = gp.screenToWorldY(e.getY());
        Entity clickedHero = heroAt(worldX, worldY);

        if (aiming) {
            if (clickedHero != null && !isSelected(clickedHero)) {
                selectHero(clickedHero);
                return true;
            }
            double[] target = clampedTarget(e.getX(), e.getY());
            boolean cast = selectedJuggernaut != null
                    ? selectedJuggernaut.castCommandSkill(selectedSkill, (int) Math.round(target[0]), (int) Math.round(target[1]))
                    : selectedWizard.castCommandSkill(selectedSkill, (int) Math.round(target[0]), (int) Math.round(target[1]));
            if (cast) {
                String name = skillName(selectedSkill);
                aiming = false;
                selectedSkill = -1;
                setNotice(name + " diarahkan.");
            } else {
                aiming = false;
                selectedSkill = -1;
                setNotice("Skill belum siap atau titik pendaratan terhalang.");
            }
            return true;
        }

        if (selectedHero() != null) {
            int option = skillAt(e.getX(), e.getY());
            if (option >= 0) {
                if (canCast(option)) {
                    selectedSkill = option;
                    aiming = true;
                    notice = "";
                    noticeTicks = 0;
                } else {
                    setNotice("Skill sedang cooldown / belum tersedia.");
                }
                return true;
            }
        }

        if (clickedHero != null) {
            if (isSelected(clickedHero)) clearSelection();
            else selectHero(clickedHero);
            return true;
        }

        // Saat menu pilihan terbuka, klik dunia yang belum memilih skill tidak boleh membuat player meninju.
        return selectedHero() != null;
    }

    private boolean inputAllowed() {
        return gp.gameState == GamePanel.GameState.OUTSIDE
                && !gp.dialogOn && !gp.inspectOn && !gp.chatMode && !gp.player.isDead
                && !gp.isWorldFrozen()
                && (gp.mainMenu == null || !gp.mainMenu.active)
                && !gp.settingsUI.visible && !gp.devMenu.visible
                && (gp.war == null || !gp.war.isActive())
                && (gp.backpack == null || !gp.backpack.visible)
                && (gp.statUI == null || !gp.statUI.visible)
                && (gp.mobIndexUI == null || !gp.mobIndexUI.visible)
                && (gp.totemUI == null || !gp.totemUI.visible)
                && (gp.chestUI == null || !gp.chestUI.visible)
                && (gp.bountyUI == null || !gp.bountyUI.visible)
                && (gp.potionShop == null || !gp.potionShop.visible)
                && (gp.armorShop == null || !gp.armorShop.visible)
                && (gp.heroGacha == null || !gp.heroGacha.visible)
                && (gp.deathScreenUI == null || !gp.deathScreenUI.visible)
                && (gp.miniMap == null || !gp.miniMap.isExpanded());
    }

    private Entity selectedHero() {
        return selectedJuggernaut != null ? selectedJuggernaut : selectedWizard;
    }

    private boolean selectedHeroAlive() {
        if (selectedJuggernaut != null && !selectedJuggernaut.isAlive()) return false;
        if (selectedWizard != null && !selectedWizard.isAlive()) return false;
        return true;
    }

    private boolean isSelected(Entity e) {
        return e == selectedHero();
    }

    private void selectHero(Entity e) {
        selectedJuggernaut = e instanceof Juggernaut ? (Juggernaut) e : null;
        selectedWizard = e instanceof RoyalWizard ? (RoyalWizard) e : null;
        selectedSkill = -1;
        aiming = false;
        notice = "";
        noticeTicks = 0;
    }

    private void clearSelection() {
        selectedJuggernaut = null;
        selectedWizard = null;
        selectedSkill = -1;
        aiming = false;
    }

    private Entity heroAt(int wx, int wy) {
        if (gp.juggernaut != null && gp.juggernaut.isAlive()) {
            Rectangle b = bodyBox(gp.juggernaut);
            b.grow(gp.tileSize / 3, gp.tileSize / 3);
            if (b.contains(wx, wy)) return gp.juggernaut;
        }
        if (gp.royalWizard != null && gp.royalWizard.isAlive()) {
            Rectangle b = bodyBox(gp.royalWizard);
            b.grow(gp.tileSize / 3, gp.tileSize / 3);
            if (b.contains(wx, wy)) return gp.royalWizard;
        }
        return null;
    }

    private Rectangle bodyBox(Entity e) {
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y,
                e.solidArea.width, e.solidArea.height);
    }

    private int skillCount() {
        if (selectedJuggernaut != null) return selectedJuggernaut.commandSkillCount();
        if (selectedWizard != null) return selectedWizard.commandSkillCount();
        return 0;
    }

    private String skillName(int index) {
        if (selectedJuggernaut != null) return selectedJuggernaut.commandSkillName(index);
        if (selectedWizard != null) return selectedWizard.commandSkillName(index);
        return "Skill";
    }

    private double skillRangeTiles(int index) {
        if (selectedJuggernaut != null) return selectedJuggernaut.commandSkillRangeTiles(index);
        if (selectedWizard != null) return selectedWizard.commandSkillRangeTiles(index);
        return 0;
    }

    private boolean canCast(int index) {
        if (selectedJuggernaut != null) return selectedJuggernaut.canCommandSkill(index);
        if (selectedWizard != null) return selectedWizard.canCommandSkill(index);
        return false;
    }

    private int centerX() {
        Entity e = selectedHero();
        return e == null ? 0 : e.x + e.solidArea.x + e.solidArea.width / 2;
    }

    private int centerY() {
        Entity e = selectedHero();
        return e == null ? 0 : e.y + e.solidArea.y + e.solidArea.height / 2;
    }

    private Rectangle menuBounds() {
        int anchorX = gp.worldToScreenX(centerX());
        int anchorY = gp.worldToScreenY(centerY());
        int x = Math.max(8, Math.min(gp.screenWidth - PANEL_W - 8, anchorX - PANEL_W / 2));
        int y = anchorY - PANEL_H - 34;
        if (y < 8) y = Math.min(gp.screenHeight - PANEL_H - 8, anchorY + 42);
        return new Rectangle(x, y, PANEL_W, PANEL_H);
    }

    private Rectangle skillRect(int index) {
        Rectangle p = menuBounds();
        return new Rectangle(p.x + 7 + index * (CELL_W + PANEL_GAP), p.y + 8, CELL_W, CELL_H);
    }

    private int skillAt(int sx, int sy) {
        for (int i = 0; i < skillCount(); i++) if (skillRect(i).contains(sx, sy)) return i;
        return -1;
    }

    /** Titik mouse dikonversi ke dunia lalu dipotong tepat pada radius skill. */
    private double[] clampedTarget(int sx, int sy) {
        double cx = centerX(), cy = centerY();
        double tx = gp.screenToWorldX(sx), ty = gp.screenToWorldY(sy);
        double dx = tx - cx, dy = ty - cy;
        double distance = Math.hypot(dx, dy);
        double maxDistance = skillRangeTiles(selectedSkill) * gp.tileSize;
        if (distance > maxDistance && distance > 0.0001) {
            double scale = maxDistance / distance;
            tx = cx + dx * scale;
            ty = cy + dy * scale;
        }
        return new double[] { tx, ty };
    }

    /** Digambar ketika transform zoom dunia sedang aktif. */
    public void drawWorld(Graphics2D g2) {
        Entity hero = selectedHero();
        if (hero == null || !selectedHeroAlive()) return;

        int hx = centerX() - gp.player.x + gp.player.screenX;
        int hy = centerY() - gp.player.y + gp.player.screenY;
        Stroke oldStroke = g2.getStroke();
        Color oldColor = g2.getColor();

        g2.setColor(new Color(255, 220, 105, 210));
        g2.setStroke(new BasicStroke(2f));
        g2.drawOval(hx - gp.tileSize / 2, hy - gp.tileSize / 2, gp.tileSize, gp.tileSize);

        if (aiming) {
            double range = skillRangeTiles(selectedSkill) * gp.tileSize;
            int r = (int) Math.round(range);
            g2.setColor(new Color(70, 190, 255, 24));
            g2.fillOval(hx - r, hy - r, r * 2, r * 2);
            g2.setColor(new Color(95, 205, 255, 190));
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[] { 8f, 7f }, 0f));
            g2.drawOval(hx - r, hy - r, r * 2, r * 2);

            double[] target = clampedTarget(gp.mouseX, gp.mouseY);
            int tx = (int) Math.round(target[0] - gp.player.x + gp.player.screenX);
            int ty = (int) Math.round(target[1] - gp.player.y + gp.player.screenY);
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(255, 230, 125, 235));
            g2.drawLine(hx, hy, tx, ty);
            double angle = Math.atan2(ty - hy, tx - hx);
            int head = 16;
            g2.drawLine(tx, ty, tx - (int) (head * Math.cos(angle - Math.PI / 6)),
                    ty - (int) (head * Math.sin(angle - Math.PI / 6)));
            g2.drawLine(tx, ty, tx - (int) (head * Math.cos(angle + Math.PI / 6)),
                    ty - (int) (head * Math.sin(angle + Math.PI / 6)));
            g2.setColor(new Color(255, 245, 185, 235));
            g2.fillOval(tx - 6, ty - 6, 12, 12);
            g2.setColor(new Color(255, 255, 255, 230));
            g2.drawOval(tx - 12, ty - 12, 24, 24);
        }
        g2.setStroke(oldStroke);
        g2.setColor(oldColor);
    }

    /** UI layar normal, tidak ikut membesar saat zoom dunia. */
    public void drawScreen(Graphics2D g2) {
        if (selectedHero() == null || !selectedHeroAlive()) return;
        Color oldColor = g2.getColor();
        Font oldFont = g2.getFont();
        Stroke oldStroke = g2.getStroke();
        if (!aiming) {
            Rectangle p = menuBounds();
            g2.setColor(new Color(8, 13, 24, 225));
            g2.fillRoundRect(p.x, p.y, p.width, p.height, 12, 12);
            g2.setColor(new Color(105, 190, 225, 220));
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawRoundRect(p.x, p.y, p.width, p.height, 12, 12);

            for (int i = 0; i < skillCount(); i++) {
                Rectangle r = skillRect(i);
                boolean ready = canCast(i);
                g2.setColor(ready ? new Color(37, 63, 78, 245) : new Color(48, 48, 55, 235));
                g2.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
                g2.setColor(ready ? new Color(95, 205, 245) : new Color(120, 120, 130));
                g2.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);

                Rectangle number = new Rectangle(r.x + 6, r.y + 11, 25, 25);
                g2.setColor(ready ? new Color(18, 34, 46) : new Color(35, 35, 40));
                g2.fillRoundRect(number.x, number.y, number.width, number.height, 5, 5);
                g2.setFont(NUMBER);
                g2.setColor(ready ? Color.WHITE : new Color(145, 145, 150));
                FontMetrics nfm = g2.getFontMetrics();
                String n = String.valueOf(i + 1);
                g2.drawString(n, number.x + (number.width - nfm.stringWidth(n)) / 2,
                        number.y + (number.height + nfm.getAscent() - nfm.getDescent()) / 2);

                g2.setFont(LABEL);
                g2.setColor(ready ? Color.WHITE : new Color(165, 165, 170));
                g2.drawString(skillName(i), r.x + 37, r.y + 21);
                g2.setFont(SMALL);
                g2.setColor(ready ? new Color(150, 220, 240) : new Color(155, 145, 145));
                g2.drawString(String.format("Jarak %.1f tile  %s", skillRangeTiles(i), ready ? "SIAP" : "COOLDOWN"),
                        r.x + 37, r.y + 37);
            }
        } else {
            String text = "BIDIK: " + skillName(selectedSkill) + "   |   Klik untuk cast   |   ESC batal";
            drawBanner(g2, text);
        }

        if (noticeTicks > 0 && !notice.isEmpty()) drawBanner(g2, notice);
        g2.setColor(oldColor);
        g2.setFont(oldFont);
        g2.setStroke(oldStroke);
    }

    private void drawBanner(Graphics2D g2, String text) {
        g2.setFont(LABEL);
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 28;
        int x = (gp.screenWidth - w) / 2;
        int y = 18;
        g2.setColor(new Color(5, 10, 18, 220));
        g2.fillRoundRect(x, y, w, 28, 10, 10);
        g2.setColor(new Color(115, 205, 235));
        g2.drawRoundRect(x, y, w, 28, 10, 10);
        g2.setColor(Color.WHITE);
        g2.drawString(text, x + 14, y + 18);
    }

    private void setNotice(String text) {
        notice = text;
        noticeTicks = 100;
    }
}
