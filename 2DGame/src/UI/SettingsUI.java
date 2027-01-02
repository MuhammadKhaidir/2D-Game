package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

import Gfx.GfxOption;
import Gfx.Renderer;
import Main.GamePanel;
import Main.GameSettings;
import Main.Main;

/**
 * Pengaturan terpadu: display, audio, gameplay, dan key binding.
 * Gaya visual disamakan dengan BackpackUI: bingkai coklat bertingkat, sudut kotak (pixel), tanpa antialias.
 */
public class SettingsUI {
    public boolean visible = false;

    // ── ukuran ──
    private static final int W = 700, H = 484;
    private static final int MARGIN = 24, TOP = 62, BOTTOM = 32, SIDE_W = 150, GAP = 14, PAD = 14;
    private static final int ROW_H = 32, ROW_STEP = 38, SLIDER_H = 54;

    private static final String[] TABS = {"DISPLAY", "GRAPHICS", "AUDIO", "GAMEPLAY", "CONTROLS"};
    private static final String[] QUALITY_INFO = {
        "Classic look, no lighting engine. Lightest option.",
        "Day / night light, shadows, fog. Light.",
        "Medium + sun rays. Still light.",
        "High + bloom, reflections, blur. Heaviest."
    };

    // ── palet: sama dengan BackpackUI ──
    private static final Color BG_OUTER  = new Color(45, 30, 20);
    private static final Color BG_INNER  = new Color(85, 65, 50);
    private static final Color SUB_PANEL = new Color(35, 25, 20);
    private static final Color SLOT      = new Color(60, 45, 35);
    private static final Color SLOT_DARK = new Color(25, 20, 15);
    private static final Color BORDER    = new Color(220, 190, 150);
    private static final Color ACCENT    = new Color(250, 180, 40);
    private static final Color ROW_BG    = new Color(45, 35, 28);
    private static final Color ROW_LINE  = new Color(100, 80, 60);
    private static final Color DIVIDER   = new Color(120, 100, 80);
    private static final Color MUTED     = new Color(175, 155, 130);
    private static final Color ON_COLOR  = new Color(84, 140, 64);
    private static final Color OFF_COLOR = new Color(112, 56, 46);
    private static final Color ERROR     = new Color(255, 140, 120);
    private static final Color DIM       = new Color(0, 0, 0, 178);
    private static final Color SHADOW    = new Color(0, 0, 0, 80);
    private static final Color BEVEL_LIT = new Color(255, 255, 255, 40);

    private static final Font F_TITLE = new Font("Monospaced", Font.BOLD, 20);
    private static final Font F_HEAD  = new Font("Monospaced", Font.BOLD, 12);
    private static final Font F_BODY  = new Font("Monospaced", Font.PLAIN, 11);
    private static final Font F_LABEL = new Font("Monospaced", Font.BOLD, 11);
    private static final Font F_BTN   = new Font("Monospaced", Font.BOLD, 10);
    private static final Font F_SMALL = new Font("Monospaced", Font.PLAIN, 10);

    private final GamePanel gp;
    private int tab = 0;
    private String waitingKey = null;
    private String status = "";
    private int statusTicks;
    private int draggingSlider = -1;
    private Rectangle closeRect, importRect, removeMusicRect, resetKeysRect;
    private final Rectangle[] tabRects = new Rectangle[TABS.length];
    private final Rectangle[] qualityRects = new Rectangle[4];
    private final Rectangle[] toggleRects = new Rectangle[Math.max(8, GfxOption.values().length)];
    private final Rectangle[] keyRects = new Rectangle[16];
    private final Rectangle[] sliderBars = new Rectangle[3];   // batang slider (dipakai buat hitung nilai)
    private final Rectangle[] sliderHits = new Rectangle[3];   // area klik slider (sedikit lebih tinggi dari batang)

    public SettingsUI(GamePanel gp) { this.gp = gp; }

    public void open() { visible = true; waitingKey = null; status = ""; }
    public void close() { visible = false; waitingKey = null; draggingSlider = -1; }

    // ============================================================ layout

    private Rectangle panel() {
        return new Rectangle((gp.screenWidth - W) / 2, (gp.screenHeight - H) / 2, W, H);
    }

    private Rectangle sidebar() {
        Rectangle p = panel();
        return new Rectangle(p.x + MARGIN, p.y + TOP, SIDE_W, H - TOP - BOTTOM);
    }

    private Rectangle content() {
        Rectangle p = panel();
        int x = p.x + MARGIN + SIDE_W + GAP;
        return new Rectangle(x, p.y + TOP, p.x + W - MARGIN - x, H - TOP - BOTTOM);
    }

    private boolean inside(Rectangle r, MouseEvent e) { return r != null && r.contains(e.getPoint()); }

    // ============================================================ input

    /** Settings menangkap semua klik saat terbuka. */
    public boolean handleMousePressed(MouseEvent e) {
        if (!visible) {
            if (e.getButton() == MouseEvent.BUTTON1 && menuGearShown() && menuGear().contains(e.getPoint())) {
                open();
                return true;
            }
            return false;
        }
        if (e.getButton() != MouseEvent.BUTTON1) return true;
        if (inside(closeRect, e)) { close(); return true; }

        for (int i = 0; i < TABS.length; i++) {
            if (inside(tabRects[i], e)) { tab = i; waitingKey = null; return true; }
        }

        if (tab == 0) {
            for (int i = 0; i < 4; i++) if (inside(qualityRects[i], e)) {
                gp.gfx.setQuality(i);
                return true;
            }
            if (inside(toggleRects[0], e)) setOption("display.shadows", !GameSettings.shadows());
            else if (inside(toggleRects[1], e)) setOption("display.particles", !GameSettings.particles());
            else if (inside(toggleRects[2], e)) setOption("display.screenShake", !GameSettings.screenShake());
            else if (inside(toggleRects[3], e)) Main.setFullscreen(!Main.isFullscreen());
            else if (inside(sliderHits[0], e)) { draggingSlider = 0; updateSlider(e.getX()); }
        } else if (tab == 1) {
            GfxOption[] all = GfxOption.values();
            for (int i = 0; i < all.length; i++) if (inside(toggleRects[i], e)) gp.gfx.toggle(all[i]);
        } else if (tab == 2) {
            for (int i = 0; i < 3; i++) if (inside(sliderHits[i], e)) {
                draggingSlider = i;
                updateSlider(e.getX());
                return true;
            }
            if (inside(toggleRects[0], e)) gp.setMusicEnabled(!GameSettings.musicEnabled());
            else if (inside(toggleRects[1], e)) gp.setSfxEnabled(!GameSettings.sfxEnabled());
            else if (inside(importRect, e)) importMusic();
            else if (inside(removeMusicRect, e)) {
                gp.music.setCustomMusicPath(null);
                gp.refreshMusic();
                setStatus("Custom music removed.");
            }
        } else if (tab == 3) {
            if (inside(toggleRects[0], e)) setOption("game.damageNumbers", !GameSettings.showDamageNumbers());
            else if (inside(toggleRects[1], e)) setOption("game.enemyHealthBars", !GameSettings.showEnemyHealthBars());
            else if (inside(toggleRects[2], e)) setOption("game.minimap", !GameSettings.showMinimap());
            else if (inside(toggleRects[3], e)) setOption("controls.mouseZoom", !GameSettings.mouseZoom());
        } else if (tab == 4) {
            if (inside(resetKeysRect, e)) {
                gp.controls.reset();
                waitingKey = null;
                setStatus("Controls restored to default.");
            } else {
                for (int i = 0; i < gp.controls.size(); i++) if (inside(keyRects[i], e)) {
                    waitingKey = gp.controls.idAt(i);
                    setStatus("Press a key for " + gp.controls.labelAt(i) + ".");
                    return true;
                }
            }
        }
        return true;
    }

    public void handleMouseDragged(MouseEvent e) {
        if (!visible || draggingSlider < 0) return;
        updateSlider(e.getX());
    }

    public void handleMouseReleased(MouseEvent e) { draggingSlider = -1; }

    private void updateSlider(int mouseX) {
        Rectangle r = sliderBars[draggingSlider];
        if (r == null) return;
        int pct = (int) Math.round(100.0 * Math.max(0, Math.min(r.width, mouseX - r.x)) / r.width);
        if (tab == 0) {
            float z = 0.5f + pct / 100f * 1.5f;
            z = Math.round(z * 100f) / 100f;
            gp.setDefaultZoom(z);
            return;
        }
        if (draggingSlider == 0) gp.setMasterVolume(pct);
        else if (draggingSlider == 1) gp.setMusicVolume(pct);
        else if (draggingSlider == 2) gp.setSfxVolume(pct);
    }

    private void setOption(String key, boolean value) {
        GameSettings.saveBoolean(key, value);
    }

    public void handleKey(int code) {
        if (!visible) return;
        if (waitingKey != null) {
            if (code == KeyEvent.VK_ESCAPE) {
                waitingKey = null;
                setStatus("Key binding cancelled.");
                return;
            }
            if (gp.controls.set(waitingKey, code)) {
                setStatus("Key saved: " + KeyEvent.getKeyText(code));
            } else {
                setStatus("That key is reserved or already assigned.");
            }
            waitingKey = null;
            return;
        }
        if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_ENTER) { close(); return; }
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) tab = (tab + TABS.length - 1) % TABS.length;
        else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) tab = (tab + 1) % TABS.length;
        else if (tab == 0 && code >= KeyEvent.VK_1 && code <= KeyEvent.VK_4) gp.gfx.setQuality(code - KeyEvent.VK_1);
        else if (tab == 4 && (code == KeyEvent.VK_R)) {
            gp.controls.reset();
            setStatus("Controls restored to default.");
        }
    }

    private void setStatus(String message) {
        status = message;
        statusTicks = 120;
    }

    private boolean menuGearShown() {
        MainMenu m = gp.mainMenu;
        return m != null && m.active
                && (m.menuState == MainMenu.MenuState.MAIN || m.menuState == MainMenu.MenuState.SETTINGS);
    }

    private Rectangle menuGear() { return new Rectangle(gp.screenWidth - 52, 14, 38, 38); }

    private void importMusic() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose a music file");
        chooser.setFileFilter(new FileNameExtensionFilter("Supported audio (WAV, AIFF, AU)", "wav", "aiff", "aif", "au"));
        if (chooser.showOpenDialog(gp) != JFileChooser.APPROVE_OPTION) return;
        File source = chooser.getSelectedFile();
        try (AudioInputStream ignored = AudioSystem.getAudioInputStream(source)) {
            File folder = new File("saves/custom_music");
            if (!folder.exists() && !folder.mkdirs()) throw new java.io.IOException("Cannot create music folder.");
            String name = source.getName().replaceAll("[^A-Za-z0-9._-]", "_");
            String base = name;
            int dot = name.lastIndexOf('.');
            String stem = dot > 0 ? name.substring(0, dot) : name;
            String ext = dot > 0 ? name.substring(dot) : ".wav";
            File target = new File(folder, base);
            int suffix = 2;
            while (target.exists()) target = new File(folder, stem + "_" + suffix++ + ext);
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
            gp.music.setCustomMusicPath(target.getPath());
            gp.refreshMusic();
            setStatus("Music imported and saved.");
        } catch (Exception ex) {
            setStatus("Unsupported audio file: use WAV, AIFF, or AU.");
            System.err.println("[SettingsUI] Import music failed: " + ex.getMessage());
        }
    }

    // ============================================================ render

    public void draw(Graphics2D g) {
        boolean gear = menuGearShown();
        if (!visible && !gear) return;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setStroke(new BasicStroke(1));
        if (gear) {
            Rectangle r = menuGear();
            pixelBox(g2, r, SLOT, BORDER);
            paintGear(g2, new Rectangle(r.x + 5, r.y + 5, r.width - 10, r.height - 10), ACCENT, Color.BLACK);
        }
        if (visible) drawPanel(g2);
        g2.dispose();
    }

    private void clearHitboxes() {
        closeRect = importRect = removeMusicRect = resetKeysRect = null;
        Arrays.fill(tabRects, null);
        Arrays.fill(qualityRects, null);
        Arrays.fill(toggleRects, null);
        Arrays.fill(keyRects, null);
        Arrays.fill(sliderBars, null);
        Arrays.fill(sliderHits, null);
    }

    private void drawPanel(Graphics2D g) {
        clearHitboxes();
        Rectangle p = panel();

        g.setColor(DIM);
        g.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

        // bingkai bertingkat, sama dengan BackpackUI
        g.setColor(SHADOW);
        g.fillRect(p.x + 8, p.y + 8, p.width, p.height);
        g.setColor(BG_OUTER);
        g.fillRect(p.x, p.y, p.width, p.height);
        g.setColor(BG_INNER);
        g.fillRect(p.x + 6, p.y + 6, p.width - 12, p.height - 12);
        g.setColor(BORDER);
        g.setStroke(new BasicStroke(2));
        g.drawRect(p.x + 8, p.y + 8, p.width - 16, p.height - 16);
        g.setStroke(new BasicStroke(1));

        // judul di plat tengah
        String title = "SETTINGS";
        g.setFont(F_TITLE);
        FontMetrics fm = g.getFontMetrics();
        int titleW = fm.stringWidth(title), titleX = p.x + (p.width - titleW) / 2;
        g.setColor(BG_OUTER);
        g.fillRect(titleX - 20, p.y + 18, titleW + 40, 30);
        g.setColor(BORDER);
        g.drawRect(titleX - 20, p.y + 18, titleW + 40, 30);
        g.setColor(Color.BLACK);
        g.drawString(title, titleX + 2, p.y + 40);
        g.setColor(ACCENT);
        g.drawString(title, titleX, p.y + 38);

        closeRect = new Rectangle(p.x + W - MARGIN - 28, p.y + 19, 28, 28);
        button(g, closeRect, "X", false);

        // ── sidebar tab ──
        Rectangle s = sidebar();
        subPanel(g, s);
        g.setFont(F_HEAD);
        g.setColor(BORDER);
        g.drawString("- MENU -", s.x + 12, s.y + 22);
        for (int i = 0; i < TABS.length; i++) {
            tabRects[i] = new Rectangle(s.x + 12, s.y + 38 + i * 44, s.width - 24, 34);
            button(g, tabRects[i], TABS[i], i == tab);
        }
        g.setFont(F_SMALL);
        g.setColor(MUTED);
        g.drawString("Changes save", s.x + 12, s.y + s.height - 26);
        g.drawString("automatically.", s.x + 12, s.y + s.height - 13);

        // ── isi tab ──
        Rectangle c = content();
        subPanel(g, c);
        g.setFont(F_HEAD);
        g.setColor(BORDER);
        g.drawString("- " + TABS[tab] + " -", c.x + PAD, c.y + 22);
        g.setColor(DIVIDER);
        g.drawLine(c.x + PAD, c.y + 32, c.x + c.width - PAD, c.y + 32);

        if (tab == 0) drawDisplay(g, c);
        else if (tab == 1) drawGraphics(g, c);
        else if (tab == 2) drawAudio(g, c);
        else if (tab == 3) drawGameplay(g, c);
        else drawControls(g, c);

        if (statusTicks > 0) {
            if (gp.tickFrame) statusTicks--;
            g.setFont(F_SMALL);
            g.setColor(status.startsWith("That") || status.startsWith("Unsupported") ? ERROR : ACCENT);
            g.drawString(status, c.x + PAD, c.y + c.height - 12);
        }

        g.setFont(F_SMALL);
        g.setColor(MUTED);
        String hint = "ESC: CLOSE     A / D: SWITCH TAB     1-4: GRAPHICS QUALITY";
        g.drawString(hint, p.x + (p.width - g.getFontMetrics().stringWidth(hint)) / 2, p.y + H - 15);
    }

    private void drawDisplay(Graphics2D g, Rectangle c) {
        int x = c.x + PAD, w = c.width - PAD * 2, y = c.y + 44;

        g.setFont(F_LABEL);
        g.setColor(ACCENT);
        g.drawString("GRAPHICS QUALITY", x, y + 10);
        int q = gp.gfx.quality();
        int bw = (w - 3 * 8) / 4;
        for (int i = 0; i < 4; i++) {
            qualityRects[i] = new Rectangle(x + i * (bw + 8), y + 20, bw, 30);
            button(g, qualityRects[i], Renderer.qualityName(i), q == i);
        }
        g.setFont(F_SMALL);
        g.setColor(MUTED);
        g.drawString(QUALITY_INFO[q], x, y + 68);

        int ry = y + 84;
        toggle(g, 0, x, ry, w, "Dynamic shadows", GameSettings.shadows());
        toggle(g, 1, x, ry + ROW_STEP, w, "Ambient particles", GameSettings.particles());
        toggle(g, 2, x, ry + ROW_STEP * 2, w, "Screen shake", GameSettings.screenShake());
        toggle(g, 3, x, ry + ROW_STEP * 3, w, "Fullscreen", Main.isFullscreen());

        float zoom = GameSettings.defaultZoom();
        slider(g, 0, x, ry + ROW_STEP * 4 + 6, w, "Default zoom", "50% - 200%",
                Math.round((zoom - 0.5f) / 1.5f * 100f), Math.round(zoom * 100f) + "%");
    }

    private void drawGraphics(Graphics2D g, Rectangle c) {
        int x = c.x + PAD, w = c.width - PAD * 2, y = c.y + 44;
        GfxOption[] all = GfxOption.values();
        for (int i = 0; i < all.length; i++) {
            toggle(g, i, x, y + i * ROW_STEP, w, all[i].label + (all[i].heavy ? "  (heavy)" : ""), gp.gfx.has(all[i]));
        }
        g.setFont(F_SMALL);
        g.setColor(MUTED);
        g.drawString("Laggy? Turn off the (heavy) ones first.", x, y + all.length * ROW_STEP + 12);
    }

    private void drawAudio(Graphics2D g, Rectangle c) {
        int x = c.x + PAD, w = c.width - PAD * 2, y = c.y + 44;
        slider(g, 0, x, y, w, "Master volume", null, GameSettings.masterVolume(), GameSettings.masterVolume() + "%");
        slider(g, 1, x, y + SLIDER_H + 6, w, "Music volume", null, GameSettings.musicVolume(), GameSettings.musicVolume() + "%");
        slider(g, 2, x, y + (SLIDER_H + 6) * 2, w, "Sound effects", null, GameSettings.sfxVolume(), GameSettings.sfxVolume() + "%");

        int ty = y + (SLIDER_H + 6) * 3 + 4;
        toggle(g, 0, x, ty, w, "Music enabled", GameSettings.musicEnabled());
        toggle(g, 1, x, ty + ROW_STEP, w, "Sound effects enabled", GameSettings.sfxEnabled());

        String custom = gp.music.customMusicName();
        int cy = ty + ROW_STEP * 2 + 10;
        g.setFont(F_LABEL);
        g.setColor(ACCENT);
        g.drawString("CUSTOM TRACK", x, cy + 10);
        g.setFont(F_BODY);
        g.setColor(Color.WHITE);
        g.drawString(custom == null ? "Biome music (default)" : fit(g, custom, w - 120), x + 112, cy + 10);

        int bw = (w - 8) / 2;
        importRect = new Rectangle(x, cy + 20, bw, 28);
        removeMusicRect = new Rectangle(x + bw + 8, cy + 20, bw, 28);
        button(g, importRect, "IMPORT MUSIC", true);
        if (custom != null) button(g, removeMusicRect, "USE GAME MUSIC", false);
        else disabledButton(g, removeMusicRect, "USE GAME MUSIC");
        g.setFont(F_SMALL);
        g.setColor(MUTED);
        g.drawString("WAV / AIFF / AU - copied into saves/custom_music", x, cy + 64);
    }

    private void drawGameplay(Graphics2D g, Rectangle c) {
        int x = c.x + PAD, w = c.width - PAD * 2, y = c.y + 44;
        toggle(g, 0, x, y, w, "Damage numbers", GameSettings.showDamageNumbers());
        toggle(g, 1, x, y + ROW_STEP, w, "Enemy health bars", GameSettings.showEnemyHealthBars());
        toggle(g, 2, x, y + ROW_STEP * 2, w, "Minimap", GameSettings.showMinimap());
        toggle(g, 3, x, y + ROW_STEP * 3, w, "Mouse wheel zoom", GameSettings.mouseZoom());
    }

    private void drawControls(Graphics2D g, Rectangle c) {
        int x = c.x + PAD, w = c.width - PAD * 2;
        g.setFont(F_SMALL);
        g.setColor(MUTED);
        g.drawString("CLICK A KEY TO REBIND IT. ESC CANCELS.", x, c.y + 50);

        int n = gp.controls.size(), rows = (n + 1) / 2, colW = (w - 10) / 2, top = c.y + 62;
        for (int i = 0; i < n; i++) {
            Rectangle cell = new Rectangle(x + (i / rows) * (colW + 10), top + (i % rows) * 36, colW, 30);
            row(g, cell);
            g.setFont(F_BODY);
            g.setColor(Color.WHITE);
            leftText(g, gp.controls.labelAt(i), cell.x + 10, cell);

            keyRects[i] = new Rectangle(cell.x + cell.width - 92, cell.y + 4, 84, 22);
            boolean selected = gp.controls.idAt(i).equals(waitingKey);
            g.setFont(F_BTN);
            String text = selected ? "PRESS KEY..." : fit(g, gp.controls.keyText(gp.controls.idAt(i)), keyRects[i].width - 8);
            button(g, keyRects[i], text, selected);
        }
        resetKeysRect = new Rectangle(x, top + rows * 36 + 10, 180, 28);
        button(g, resetKeysRect, "RESET CONTROLS", false);
    }

    // ============================================================ komponen

    private void subPanel(Graphics2D g, Rectangle r) {
        g.setColor(SUB_PANEL);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(BG_OUTER);
        g.drawRect(r.x, r.y, r.width, r.height);
    }

    private void row(Graphics2D g, Rectangle r) {
        g.setColor(ROW_BG);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(ROW_LINE);
        g.drawRect(r.x, r.y, r.width - 1, r.height - 1);
    }

    /** Kotak ala slot BackpackUI: sisi atas-kiri terang, bawah-kanan gelap. */
    private void pixelBox(Graphics2D g, Rectangle r, Color fill, Color outline) {
        g.setColor(fill);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(new Color(fill.getRed() * 55 / 100, fill.getGreen() * 55 / 100, fill.getBlue() * 55 / 100));
        g.fillRect(r.x, r.y + r.height - 3, r.width, 3);
        g.fillRect(r.x + r.width - 3, r.y, 3, r.height);
        g.setColor(BEVEL_LIT);
        g.fillRect(r.x, r.y, r.width, 2);
        g.fillRect(r.x, r.y, 2, r.height);
        g.setColor(outline);
        g.drawRect(r.x, r.y, r.width - 1, r.height - 1);
    }

    private void button(Graphics2D g, Rectangle r, String text, boolean selected) {
        pixelBox(g, r, selected ? ACCENT : SLOT, selected ? BG_OUTER : BORDER);
        g.setFont(F_BTN);
        g.setColor(selected ? Color.BLACK : Color.WHITE);
        centerText(g, text, r);
    }

    private void disabledButton(Graphics2D g, Rectangle r, String text) {
        g.setColor(SLOT_DARK);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(ROW_LINE);
        g.drawRect(r.x, r.y, r.width - 1, r.height - 1);
        g.setFont(F_BTN);
        g.setColor(new Color(120, 105, 90));
        centerText(g, text, r);
    }

    private void toggle(Graphics2D g, int index, int x, int y, int w, String label, boolean on) {
        Rectangle r = new Rectangle(x, y, w, ROW_H);
        toggleRects[index] = r;
        row(g, r);
        g.setFont(F_BODY);
        g.setColor(Color.WHITE);
        leftText(g, label, r.x + 12, r);

        Rectangle sw = new Rectangle(r.x + r.width - 12 - 58, r.y + 6, 58, 20);
        pixelBox(g, sw, on ? ON_COLOR : OFF_COLOR, BG_OUTER);
        g.setFont(F_BTN);
        g.setColor(Color.WHITE);
        centerText(g, on ? "ON" : "OFF", sw);
    }

    private void slider(Graphics2D g, int index, int x, int y, int w, String label, String range, int value, String valueText) {
        Rectangle card = new Rectangle(x, y, w, SLIDER_H);
        row(g, card);
        g.setFont(F_BODY);
        g.setColor(Color.WHITE);
        g.drawString(label, x + 12, y + 20);
        if (range != null) {
            g.setFont(F_SMALL);
            g.setColor(MUTED);
            g.drawString(range, x + 12 + g.getFontMetrics(F_BODY).stringWidth(label) + 10, y + 20);
        }
        g.setFont(F_HEAD);
        g.setColor(ACCENT);
        g.drawString(valueText, x + w - 12 - g.getFontMetrics().stringWidth(valueText), y + 20);

        Rectangle bar = new Rectangle(x + 12, y + 30, w - 24, 12);
        sliderBars[index] = bar;
        sliderHits[index] = new Rectangle(bar.x - 6, bar.y - 10, bar.width + 12, bar.height + 20);
        g.setColor(SLOT_DARK);
        g.fillRect(bar.x, bar.y, bar.width, bar.height);
        int fill = Math.max(0, Math.min(bar.width, (int) Math.round(bar.width * value / 100.0)));
        g.setColor(ACCENT);
        g.fillRect(bar.x + 1, bar.y + 1, Math.max(0, fill - 2), bar.height - 2);
        g.setColor(BORDER);
        g.drawRect(bar.x, bar.y, bar.width - 1, bar.height - 1);

        Rectangle knob = new Rectangle(Math.max(bar.x, Math.min(bar.x + bar.width - 10, bar.x + fill - 5)), bar.y - 4, 10, 20);
        pixelBox(g, knob, BORDER, BG_OUTER);
    }

    // ============================================================ teks

    private static void centerText(Graphics2D g, String text, Rectangle r) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, r.x + (r.width - fm.stringWidth(text)) / 2, r.y + (r.height - fm.getHeight()) / 2 + fm.getAscent());
    }

    private static void leftText(Graphics2D g, String text, int x, Rectangle r) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, x, r.y + (r.height - fm.getHeight()) / 2 + fm.getAscent());
    }

    /** Potong teks dengan "..." kalau lebih lebar dari maxWidth (pakai font yang lagi aktif). */
    private static String fit(Graphics2D g, String s, int maxWidth) {
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(s) <= maxWidth) return s;
        while (s.length() > 1 && fm.stringWidth(s + "...") > maxWidth) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    /** Ikon gear 8 gigi untuk shortcut settings. */
    public static void paintGear(Graphics2D g2, Rectangle r, Color color, Color outline) {
        double u = r.width / 26.0, cx = r.x + r.width / 2.0, cy = r.y + r.height / 2.0;
        java.awt.geom.Path2D.Double teeth = new java.awt.geom.Path2D.Double();
        double[][] profile = {{-17, 8.0}, {-10, 11.5}, {10, 11.5}, {17, 8.0}};
        for (int i = 0; i < 8; i++) for (int k = 0; k < profile.length; k++) {
            double a = Math.toRadians(i * 45 + profile[k][0]);
            double px = cx + Math.cos(a) * profile[k][1] * u, py = cy + Math.sin(a) * profile[k][1] * u;
            if (i == 0 && k == 0) teeth.moveTo(px, py); else teeth.lineTo(px, py);
        }
        teeth.closePath();
        java.awt.geom.Area gear = new java.awt.geom.Area(teeth);
        gear.subtract(new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Double(cx - 3.8 * u, cy - 3.8 * u, 7.6 * u, 7.6 * u)));
        java.awt.Stroke old = g2.getStroke();
        g2.setStroke(new BasicStroke((float) (3.5 * u), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(outline); g2.draw(gear);
        g2.setColor(color); g2.fill(gear);
        g2.setStroke(old);
    }
}
