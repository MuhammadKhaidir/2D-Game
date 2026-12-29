package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.event.MouseEvent;

import Entitas.Entity;
import Entitas.Hellflame;
import Entitas.SwordTaoist;
import Entitas.Elf;
import Entitas.Juggernaut;
import Entitas.KnifeThrower;
import Entitas.Nyx;
import Entitas.RoyalWizard;
import Main.GamePanel;

/**
 * Input perintah skill pahlawan. Klik badan pahlawan, pilih kotak angka skill,
 * lalu klik titik tujuan. Titik bidik selalu dibatasi lingkaran jangkauan dunia.
 */
public final class HeroSkillCommandUI {

    // Kotak angka: gaya sama dengan ikon musik / SFX / index / setting di bawah minimap.
    private static final int BOX = 28;          // sisi tiap kotak angka (px)
    private static final int BOX_GAP = 5;       // jarak antar kotak; tiap kotak berdiri sendiri
    private static final int HEAD_CLEAR = 56;   // px dunia di atas y pahlawan: kepala + nama + HP bar, supaya sprite tidak tertutup
    private static final int FEET_CLEAR = 66;   // px dunia di bawah y pahlawan (dipakai kalau atas layar tidak muat)
    private static final int EDGE = 8;

    private static final Color FRAME      = new Color(220, 190, 150);   // sama dengan MiniMap.FRAME
    private static final Color FRAME_DARK = new Color(45, 30, 20);      // sama dengan MiniMap.FRAME_DARK
    private static final Color HOVER      = Color.WHITE;                // disorot mouse / sedang dibidik
    private static final Color OFF        = new Color(140, 135, 130);   // cooldown / belum tersedia

    private static final Font NUMBER = new Font("Monospaced", Font.BOLD, 16);
    private static final Font NOTICE = new Font("Monospaced", Font.BOLD, 12);

    private final GamePanel gp;
    private Juggernaut selectedJuggernaut;
    private RoyalWizard selectedWizard;
    private Nyx selectedNyx;
    private Hellflame selectedHellflame;
    private SwordTaoist selectedTaoist;
    private Elf selectedElf;
    private KnifeThrower selectedVex;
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
            if (menuVisible() && skillRect(selectedSkill).contains(e.getX(), e.getY())) {
                aiming = false;   // klik kotak yang sedang menyala = batal bidik
                selectedSkill = -1;
                return true;
            }
            if (clickedHero != null && !isSelected(clickedHero)) {
                selectHero(clickedHero);
                return true;
            }
            double[] target = clampedTarget(e.getX(), e.getY());
            int tx = (int) Math.round(target[0]), ty = (int) Math.round(target[1]);
            boolean cast = selectedJuggernaut != null ? selectedJuggernaut.castCommandSkill(selectedSkill, tx, ty)
                    : selectedWizard != null ? selectedWizard.castCommandSkill(selectedSkill, tx, ty)
                    : selectedNyx != null ? selectedNyx.castCommandSkill(selectedSkill, tx, ty)
                    : selectedTaoist != null ? selectedTaoist.castCommandSkill(selectedSkill, tx, ty)
                    : selectedElf != null ? selectedElf.castCommandSkill(selectedSkill, tx, ty)
                    : selectedVex != null ? selectedVex.castCommandSkill(selectedSkill, tx, ty)
                    : selectedHellflame != null && selectedHellflame.castCommandSkill(selectedSkill, tx, ty);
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
                && (gp.forge == null || !gp.forge.visible)
                && (gp.heroGacha == null || !gp.heroGacha.visible)
                && (gp.deathScreenUI == null || !gp.deathScreenUI.visible)
                && (gp.miniMap == null || !gp.miniMap.isExpanded());
    }

    private Entity selectedHero() {
        if (selectedJuggernaut != null) return selectedJuggernaut;
        if (selectedWizard != null) return selectedWizard;
        if (selectedNyx != null) return selectedNyx;
        if (selectedTaoist != null) return selectedTaoist;
        if (selectedElf != null) return selectedElf;
        if (selectedVex != null) return selectedVex;
        return selectedHellflame;
    }

    private boolean selectedHeroAlive() {
        if (selectedJuggernaut != null && !selectedJuggernaut.isAlive()) return false;
        if (selectedWizard != null && !selectedWizard.isAlive()) return false;
        if (selectedNyx != null && !selectedNyx.isAlive()) return false;
        if (selectedHellflame != null && !selectedHellflame.isAlive()) return false;
        if (selectedTaoist != null && !selectedTaoist.isAlive()) return false;
        if (selectedElf != null && !selectedElf.isAlive()) return false;
        if (selectedVex != null && !selectedVex.isAlive()) return false;
        return true;
    }

    private boolean isSelected(Entity e) {
        return e == selectedHero();
    }

    private void selectHero(Entity e) {
        selectedJuggernaut = e instanceof Juggernaut ? (Juggernaut) e : null;
        selectedWizard = e instanceof RoyalWizard ? (RoyalWizard) e : null;
        selectedNyx = e instanceof Nyx ? (Nyx) e : null;
        selectedHellflame = e instanceof Hellflame ? (Hellflame) e : null;
        selectedTaoist = e instanceof SwordTaoist ? (SwordTaoist) e : null;
        selectedElf = e instanceof Elf ? (Elf) e : null;
        selectedVex = e instanceof KnifeThrower ? (KnifeThrower) e : null;
        selectedSkill = -1;
        aiming = false;
        notice = "";
        noticeTicks = 0;
    }

    private void clearSelection() {
        selectedJuggernaut = null;
        selectedWizard = null;
        selectedNyx = null;
        selectedHellflame = null;
        selectedTaoist = null;
        selectedElf = null;
        selectedVex = null;
        selectedSkill = -1;
        aiming = false;
    }

    private Entity heroAt(int wx, int wy) {
        if (gp.juggernaut != null && gp.juggernaut.isAlive()) {
            Rectangle b = bodyBox(gp.juggernaut);
            b.grow(gp.tileSize / 3, gp.tileSize / 3);
            if (b.contains(wx, wy)) return gp.juggernaut;
        }
        if (gp.nyx != null && gp.nyx.isAlive()) {
            Rectangle b = bodyBox(gp.nyx);
            b.grow(gp.tileSize / 3, gp.tileSize / 3);
            if (b.contains(wx, wy)) return gp.nyx;
        }
        if (gp.hellflame != null && gp.hellflame.isAlive()) {
            Rectangle b = bodyBox(gp.hellflame);
            b.grow(gp.tileSize / 3, gp.tileSize / 3);
            if (b.contains(wx, wy)) return gp.hellflame;
        }
        if (gp.swordTaoist != null && gp.swordTaoist.isAlive()) {
            Rectangle b = bodyBox(gp.swordTaoist);
            b.grow(gp.tileSize / 3, gp.tileSize);          // dia melayang, jadi kliknya boleh lebih tinggi
            if (b.contains(wx, wy)) return gp.swordTaoist;
        }
        if (gp.elf != null && gp.elf.isAlive()) {
            Rectangle b = bodyBox(gp.elf);
            b.grow(gp.tileSize / 3, gp.tileSize / 3);
            if (b.contains(wx, wy)) return gp.elf;
        }
        if (gp.knifeThrower != null && gp.knifeThrower.isAlive()) {
            Rectangle b = bodyBox(gp.knifeThrower);
            b.grow(gp.tileSize / 3, gp.tileSize / 3);
            if (b.contains(wx, wy)) return gp.knifeThrower;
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
        if (selectedNyx != null) return selectedNyx.commandSkillCount();
        if (selectedHellflame != null) return selectedHellflame.commandSkillCount();
        if (selectedTaoist != null) return selectedTaoist.commandSkillCount();
        if (selectedElf != null) return selectedElf.commandSkillCount();
        if (selectedVex != null) return selectedVex.commandSkillCount();
        return 0;
    }

    private String skillName(int index) {
        if (selectedJuggernaut != null) return selectedJuggernaut.commandSkillName(index);
        if (selectedWizard != null) return selectedWizard.commandSkillName(index);
        if (selectedNyx != null) return selectedNyx.commandSkillName(index);
        if (selectedHellflame != null) return selectedHellflame.commandSkillName(index);
        if (selectedTaoist != null) return selectedTaoist.commandSkillName(index);
        if (selectedElf != null) return selectedElf.commandSkillName(index);
        if (selectedVex != null) return selectedVex.commandSkillName(index);
        return "Skill";
    }

    private double skillRangeTiles(int index) {
        if (selectedJuggernaut != null) return selectedJuggernaut.commandSkillRangeTiles(index);
        if (selectedWizard != null) return selectedWizard.commandSkillRangeTiles(index);
        if (selectedNyx != null) return selectedNyx.commandSkillRangeTiles(index);
        if (selectedHellflame != null) return selectedHellflame.commandSkillRangeTiles(index);
        if (selectedTaoist != null) return selectedTaoist.commandSkillRangeTiles(index);
        if (selectedElf != null) return selectedElf.commandSkillRangeTiles(index);
        if (selectedVex != null) return selectedVex.commandSkillRangeTiles(index);
        return 0;
    }

    private boolean canCast(int index) {
        if (selectedJuggernaut != null) return selectedJuggernaut.canCommandSkill(index);
        if (selectedWizard != null) return selectedWizard.canCommandSkill(index);
        if (selectedNyx != null) return selectedNyx.canCommandSkill(index);
        if (selectedHellflame != null) return selectedHellflame.canCommandSkill(index);
        if (selectedTaoist != null) return selectedTaoist.canCommandSkill(index);
        if (selectedElf != null) return selectedElf.canCommandSkill(index);
        if (selectedVex != null) return selectedVex.canCommandSkill(index);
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

    /** Penanda kaki dimasukkan ke draw-list TileM agar ikut Y-sort bersama pahlawannya. */
    public boolean hasSelection() {
        return selectedHero() != null && selectedHeroAlive();
    }

    /** Selisih kecil membuat cincin digambar tepat sebelum sprite hero pada Y yang sama. */
    public int groundSortY() {
        Entity hero = selectedHero();
        return hero == null ? Integer.MAX_VALUE : hero.getSortY() - 1;
    }

    /** Cincin pipih di tanah, bukan lingkaran besar di tengah badan karakter. */
    public void drawGround(Graphics2D g2) {
        Entity hero = selectedHero();
        if (hero == null || !selectedHeroAlive()) return;

        int cx = centerX() - gp.player.x + gp.player.screenX;
        // Juggernaut memakai anchor kaki khusus; hero lain memakai anchor standar.
        int footOffset = selectedJuggernaut != null ? 3 : -6;
        int cy = hero.getSortY() + footOffset - gp.player.y + gp.player.screenY;
        int w = gp.tileSize * 5 / 6;
        int h = Math.max(9, gp.tileSize / 4);
        Color oldColor = g2.getColor();
        Stroke oldStroke = g2.getStroke();

        g2.setColor(new Color(255, 210, 95, 38));
        g2.fillOval(cx - w / 2, cy - h / 2, w, h);
        g2.setColor(new Color(255, 220, 115, 205));
        g2.setStroke(new BasicStroke(2f));
        g2.drawOval(cx - w / 2, cy - h / 2, w, h);
        g2.setColor(new Color(255, 245, 190, 125));
        g2.drawOval(cx - w / 2 + 3, cy - h / 2 + 2, w - 6, Math.max(5, h - 4));
        g2.setStroke(oldStroke);
        g2.setColor(oldColor);
    }

    /** Menu disembunyikan selama Juggernaut melompat supaya kotak tidak tertabrak sprite yang naik. */
    private boolean menuVisible() {
        return !(selectedJuggernaut != null && selectedJuggernaut.isAirborne());
    }

    /** Barisan kotak angka: di atas kepala + nama + HP bar pahlawan, jadi tidak menutupi sprite. */
    private Rectangle menuBounds() {
        Entity e = selectedHero();
        int n = Math.max(1, skillCount());
        int w = n * BOX + (n - 1) * BOX_GAP;
        int anchorX = gp.worldToScreenX(centerX());
        int x = Math.max(EDGE, Math.min(gp.screenWidth - w - EDGE, anchorX - w / 2));
        int y = gp.worldToScreenY(e.y - HEAD_CLEAR) - BOX;
        if (y < EDGE) {   // mepet atas layar: pindah ke bawah kaki
            y = Math.min(gp.screenHeight - BOX - EDGE, gp.worldToScreenY(e.y + FEET_CLEAR));
        }
        return new Rectangle(x, y, w, BOX);
    }

    private Rectangle skillRect(int index) {
        Rectangle p = menuBounds();
        return new Rectangle(p.x + index * (BOX + BOX_GAP), p.y, BOX, BOX);
    }

    private int skillAt(int sx, int sy) {
        if (!menuVisible()) return -1;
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
        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        if (menuVisible()) {
            for (int i = 0; i < skillCount(); i++) {
                if (aiming && i != selectedSkill) continue;   // lagi membidik: cukup kotak yang dipakai
                drawBox(g2, i);
            }
        }
        if (noticeTicks > 0 && !notice.isEmpty()) drawBanner(g2, notice);

        if (oldAA != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA);
        g2.setColor(oldColor);
        g2.setFont(oldFont);
        g2.setStroke(oldStroke);
    }

    /** Satu kotak angka: krem + garis tepi gelap, putih kalau disorot / dibidik, abu-abu kalau cooldown. */
    private void drawBox(Graphics2D g2, int index) {
        Rectangle r = skillRect(index);
        boolean active = aiming && index == selectedSkill;
        boolean ready = active || canCast(index);
        boolean hovered = !aiming && r.contains(gp.mouseX, gp.mouseY);
        int y = r.y + (hovered && ready ? -1 : 0);
        Color fill = (active || (hovered && ready)) ? HOVER : (ready ? FRAME : OFF);

        g2.setColor(FRAME_DARK);
        g2.fillRoundRect(r.x - 1, y - 1, r.width + 2, r.height + 2, 10, 10);
        g2.setColor(fill);
        g2.fillRoundRect(r.x, y, r.width, r.height, 8, 8);

        g2.setFont(NUMBER);
        FontMetrics fm = g2.getFontMetrics();
        String n = String.valueOf(index + 1);
        g2.setColor(FRAME_DARK);
        g2.drawString(n, r.x + (r.width - fm.stringWidth(n)) / 2,
                y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }

    private void drawBanner(Graphics2D g2, String text) {
        g2.setFont(NOTICE);
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 24;
        int x = (gp.screenWidth - w) / 2;
        int y = 18;
        g2.setColor(FRAME_DARK);
        g2.fillRoundRect(x - 1, y - 1, w + 2, 30, 10, 10);
        g2.setColor(FRAME);
        g2.fillRoundRect(x, y, w, 28, 8, 8);
        g2.setColor(FRAME_DARK);
        g2.drawString(text, x + 12, y + 18);
    }
    private void setNotice(String text) {
        notice = text;
        noticeTicks = 100;
    }
}