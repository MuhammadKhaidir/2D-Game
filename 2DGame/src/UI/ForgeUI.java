package UI;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import Item.Forge;
import Item.Item;
import Item.ItemManager;
import Item.Recipe;
import Item.RecipeRegistry;
import Main.GamePanel;

/**
 * Jendela forge (dibuka dari dialog Armor Merchant). Dunia berhenti selama terbuka.
 * Kiri: kategori + daftar resep. Kanan: detail, bahan (punya/butuh), tombol CRAFT.
 */
public class ForgeUI {

    public boolean visible = false;

    private static final int W = 700, H = 500;
    private static final int LIST_W = 250, ROW_H = 44, ROWS = 7;
    private static final int COOLDOWN_FRAMES = 30;   // jeda anti dobel-craft

    private static final Color BORDER = new Color(220, 190, 150);
    private static final Color ACCENT = new Color(250, 180, 40);
    private static final Color TEXT   = new Color(255, 235, 200);
    private static final Color DIM    = new Color(190, 170, 140);
    private static final Color GOOD   = new Color(130, 220, 130);
    private static final Color BAD    = new Color(235, 100, 90);

    private static final Font TITLE = new Font("Monospaced", Font.BOLD, 20);
    private static final Font NAME  = new Font("Monospaced", Font.BOLD, 13);
    private static final Font BODY  = new Font("Monospaced", Font.PLAIN, 11);

    private final GamePanel gp;
    private Recipe.Category category = Recipe.Category.ACCESSORIES;
    private Recipe selected;
    private int scroll, cooldown, feedbackTimer;
    private boolean feedbackGood;
    private String feedback = "";
    private Point mouse = new Point();

    // tekstur dibuat sekali pas pertama dibuka
    private BufferedImage panelTex, listTex, detailTex, rowTex, rowSelTex, tabTex, tabSelTex, slotTex, bigSlotTex, btnTex, btnOffTex;

    public ForgeUI(GamePanel gp) {
        this.gp = gp;
    }

    public void open() {
        if (panelTex == null) {
            panelTex   = ForgeArt.iron(W, H);
            listTex    = ForgeArt.stone(LIST_W, ROWS * ROW_H + 12);
            detailTex  = ForgeArt.stone(W - LIST_W - 52, H - 100);
            rowTex     = ForgeArt.iron(LIST_W - 12, ROW_H - 4);
            rowSelTex  = ForgeArt.bronze(LIST_W - 12, ROW_H - 4);
            tabTex     = ForgeArt.dull(80, 28);
            tabSelTex  = ForgeArt.bronze(80, 28);
            slotTex    = ForgeArt.stone(34, 34);
            bigSlotTex = ForgeArt.iron(72, 72);
            btnTex     = ForgeArt.bronze(180, 40);
            btnOffTex  = ForgeArt.dull(180, 40);
        }
        visible = true;
        scroll = 0;
        cooldown = 0;
        feedbackTimer = 0;
        select(category);
        gp.KeyH.escPressed = false;
    }

    public void close() { visible = false; }

    public void update() {
        if (!visible) return;
        if (gp.KeyH.escPressed) {
            gp.KeyH.escPressed = false;
            close();
            return;
        }
        if (cooldown > 0) cooldown--;
        if (feedbackTimer > 0) feedbackTimer--;
    }

    private void select(Recipe.Category c) {
        category = c;
        scroll = 0;
        List<Recipe> list = RecipeRegistry.byCategory(c);
        if (selected == null || selected.category != c) selected = list.isEmpty() ? null : list.get(0);
    }

    // ── geometri ──
    private int px() { return (gp.screenWidth - W) / 2; }
    private int py() { return (gp.screenHeight - H) / 2; }
    private Rectangle tabRect(int i)  { return new Rectangle(px() + 20 + i * 85, py() + 56, 80, 28); }
    private Rectangle listRect()      { return new Rectangle(px() + 20, py() + 92, LIST_W, ROWS * ROW_H + 12); }
    private Rectangle rowRect(int i)  { return new Rectangle(px() + 26, py() + 98 + i * ROW_H, LIST_W - 12, ROW_H - 4); }
    private Rectangle detailRect()    { return new Rectangle(px() + LIST_W + 32, py() + 56, W - LIST_W - 52, H - 100); }
    private Rectangle craftRect() {
        Rectangle d = detailRect();
        return new Rectangle(d.x + (d.width - 180) / 2, d.y + d.height - 52, 180, 40);
    }

    // ── input ──
    public void handleMouseMove(MouseEvent e) {
        if (visible) mouse = e.getPoint();
    }

    public void handleMouseWheel(int rotation) {
        if (!visible) return;
        int max = Math.max(0, RecipeRegistry.byCategory(category).size() - ROWS);
        scroll = Math.max(0, Math.min(max, scroll + rotation));
    }

    public void handleMouseClick(MouseEvent e) {
        if (!visible || e.getButton() != MouseEvent.BUTTON1) return;
        Point p = e.getPoint();
        if (CloseButton.rect(px(), py(), W, 14, 14).contains(p)) {
            close();
            return;
        }
        Recipe.Category[] cats = Recipe.Category.values();
        for (int i = 0; i < cats.length; i++) {
            if (tabRect(i).contains(p)) {
                select(cats[i]);
                return;
            }
        }
        List<Recipe> list = RecipeRegistry.byCategory(category);
        for (int i = 0; i < ROWS && i + scroll < list.size(); i++) {
            if (rowRect(i).contains(p)) {
                selected = list.get(i + scroll);
                feedbackTimer = 0;
                return;
            }
        }
        if (selected != null && craftRect().contains(p)) craft(e);
    }

    private void craft(MouseEvent e) {
        if (cooldown > 0 || e.getClickCount() > 1) return;
        Forge.Result result = Forge.craft(selected);
        feedbackGood = result == Forge.Result.OK;
        feedback = feedbackGood ? "Forged " + selected.outputName + "! Check your backpack." : result.message;
        feedbackTimer = 120;
        if (feedbackGood) cooldown = COOLDOWN_FRAMES;
    }

    // ── gambar ──
    public void draw(Graphics2D g2) {
        if (!visible) return;
        Font oldFont = g2.getFont();
        Stroke oldStroke = g2.getStroke();
        int x = px(), y = py();

        g2.setColor(new Color(0, 0, 0, 140));
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

        ForgeArt.bevel(g2, panelTex, x, y, false);
        g2.setColor(BORDER);
        g2.setStroke(new BasicStroke(2));
        g2.drawRect(x + 5, y + 5, W - 11, H - 11);
        g2.setStroke(new BasicStroke(1));
        for (int cx : new int[] { x + 14, x + W - 15 })
            for (int cy : new int[] { y + H - 15, y + H / 2 }) ForgeArt.rivet(g2, cx, cy);
        ForgeArt.rivet(g2, x + 14, y + 14);

        g2.setFont(TITLE);
        g2.setColor(ACCENT);
        center(g2, "THE FORGE", x + W / 2, y + 34);
        CloseButton.draw(g2, CloseButton.rect(x, y, W, 14, 14));

        drawTabs(g2);
        drawList(g2);
        drawDetail(g2);

        g2.setFont(BODY);
        if (feedbackTimer > 0) {
            g2.setColor(feedbackGood ? GOOD : BAD);
            center(g2, feedback, x + W / 2, y + H - 24);
        } else {
            g2.setColor(DIM);
            center(g2, "Select a recipe, then CRAFT    ESC to leave", x + W / 2, y + H - 24);
        }

        g2.setFont(oldFont);
        g2.setStroke(oldStroke);
    }

    private void drawTabs(Graphics2D g2) {
        Recipe.Category[] cats = Recipe.Category.values();
        g2.setFont(new Font("Monospaced", Font.BOLD, 10));
        for (int i = 0; i < cats.length; i++) {
            Rectangle r = tabRect(i);
            boolean on = cats[i] == category;
            ForgeArt.bevel(g2, on ? tabSelTex : tabTex, r.x, r.y, false);
            shadowed(g2, cats[i].label, r.x + r.width / 2, r.y + 18, on || r.contains(mouse) ? Color.WHITE : DIM);
        }
    }

    private void drawList(Graphics2D g2) {
        Rectangle box = listRect();
        ForgeArt.bevel(g2, listTex, box.x, box.y, true);
        List<Recipe> list = RecipeRegistry.byCategory(category);
        if (list.isEmpty()) {
            g2.setFont(BODY);
            g2.setColor(DIM);
            center(g2, "No recipes yet.", box.x + box.width / 2, box.y + 40);
            return;
        }
        for (int i = 0; i < ROWS && i + scroll < list.size(); i++) {
            Recipe recipe = list.get(i + scroll);
            Rectangle r = rowRect(i);
            boolean on = recipe == selected;
            ForgeArt.bevel(g2, on ? rowSelTex : rowTex, r.x, r.y, false);
            if (!on && r.contains(mouse)) {
                g2.setColor(new Color(255, 200, 120, 35));
                g2.fillRect(r.x, r.y, r.width, r.height);
            }
            slot(g2, Forge.item(recipe.outputName), r.x + 4, r.y + 3);
            g2.setFont(NAME);
            g2.setColor(Color.BLACK);
            g2.drawString(recipe.name, r.x + 47, r.y + 26);
            g2.setColor(Forge.check(recipe) == Forge.Result.OK ? GOOD : TEXT);
            g2.drawString(recipe.name, r.x + 46, r.y + 25);
        }
    }

    private void drawDetail(Graphics2D g2) {
        Rectangle d = detailRect();
        ForgeArt.bevel(g2, detailTex, d.x, d.y, true);
        if (selected == null) {
            g2.setFont(BODY);
            g2.setColor(DIM);
            center(g2, "Nothing to forge here yet.", d.x + d.width / 2, d.y + d.height / 2);
            return;
        }
        ItemManager im = ItemManager.get();
        Item out = Forge.item(selected.outputName);

        // preview hasil, dengan pendar bara di belakangnya
        int ix = d.x + 14, iy = d.y + 14;
        ForgeArt.bevel(g2, bigSlotTex, ix, iy, true);
        Paint oldPaint = g2.getPaint();
        g2.setPaint(new RadialGradientPaint(ix + 36, iy + 36, 34, new float[] { 0f, 1f },
                new Color[] { new Color(255, 120, 30, 120), new Color(255, 120, 30, 0) }));
        g2.fillRect(ix + 2, iy + 2, 68, 68);
        g2.setPaint(oldPaint);
        if (out != null && out.icon != null) g2.drawImage(out.icon, ix + 6, iy + 6, 60, 60, null);

        g2.setFont(NAME);
        g2.setColor(ACCENT);
        g2.drawString(selected.name + (selected.outputQty > 1 ? " x" + selected.outputQty : ""), ix + 84, iy + 16);
        g2.setFont(BODY);
        g2.setColor(TEXT);
        int ty = iy + 34;
        for (String line : wrap(g2.getFontMetrics(), selected.description, d.width - 112)) {
            g2.drawString(line, ix + 84, ty);
            ty += 14;
        }
        g2.setColor(DIM);
        g2.drawString("In backpack: " + (out == null ? 0 : im.count(out)), ix + 84, iy + 76);

        // bahan
        int y = d.y + 108;
        g2.setFont(NAME);
        g2.setColor(BORDER);
        g2.drawString("Materials", ix, y);
        y += 8;
        for (Map.Entry<String, Integer> e : selected.ingredients().entrySet()) {
            Item in = Forge.item(e.getKey());
            y = costRow(g2, in, e.getKey(), in == null ? 0 : im.count(in), e.getValue(), d, y);
        }
        if (selected.coinCost() > 0)
            costRow(g2, im.COIN, "Coin", im.count(im.COIN), selected.coinCost(), d, y);

        // tombol
        Rectangle b = craftRect();
        boolean ready = Forge.check(selected) == Forge.Result.OK && cooldown == 0;
        ForgeArt.bevel(g2, ready ? btnTex : btnOffTex, b.x, b.y, false);
        if (ready && b.contains(mouse)) {
            g2.setColor(new Color(255, 220, 150, 50));
            g2.fillRect(b.x, b.y, b.width, b.height);
        }
        g2.setFont(TITLE);
        shadowed(g2, "CRAFT", b.x + b.width / 2, b.y + 27, ready ? Color.WHITE : new Color(130, 118, 108));
    }

    private int costRow(Graphics2D g2, Item item, String name, int have, int need, Rectangle d, int y) {
        slot(g2, item, d.x + 14, y);
        g2.setFont(BODY);
        g2.setColor(TEXT);
        g2.drawString(name, d.x + 58, y + 21);
        String amount = have + " / " + need;
        g2.setFont(NAME);
        g2.setColor(have >= need ? GOOD : BAD);
        g2.drawString(amount, d.x + d.width - 16 - g2.getFontMetrics().stringWidth(amount), y + 22);
        return y + 38;
    }

    private void slot(Graphics2D g2, Item item, int x, int y) {
        ForgeArt.bevel(g2, slotTex, x, y, true);
        if (item != null && item.icon != null) g2.drawImage(item.icon, x + 3, y + 3, 28, 28, null);
    }

    private static List<String> wrap(FontMetrics fm, String text, int width) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (fm.stringWidth(next) > width && !line.isEmpty()) {
                lines.add(line);
                line = word;
            } else line = next;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    private void shadowed(Graphics2D g2, String s, int cx, int y, Color color) {
        g2.setColor(Color.BLACK);
        center(g2, s, cx + 1, y + 1);
        g2.setColor(color);
        center(g2, s, cx, y);
    }

    private void center(Graphics2D g2, String s, int cx, int y) {
        g2.drawString(s, cx - g2.getFontMetrics().stringWidth(s) / 2, y);
    }
}
