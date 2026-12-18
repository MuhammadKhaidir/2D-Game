package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

import Gfx.Renderer;
import Main.GamePanel;
import Main.GameSettings;
import Main.Main;

/** Pengaturan terpadu: display, audio, gameplay, dan key binding. */
public class SettingsUI {
    public boolean visible = false;

    private static final int W = 650, H = 520;
    private static final String[] TABS = {"DISPLAY", "AUDIO", "GAMEPLAY", "CONTROLS"};
    private static final Color DARK = new Color(27, 22, 19, 245);
    private static final Color PANEL = new Color(61, 45, 32);
    private static final Color PANEL2 = new Color(42, 32, 25);
    private static final Color BORDER = new Color(188, 148, 91);
    private static final Color GOLD = new Color(255, 211, 125);
    private static final Color TEXT = new Color(239, 229, 209);
    private static final Color MUTED = new Color(174, 157, 132);
    private static final Color GREEN = new Color(104, 184, 105);
    private static final Color RED = new Color(178, 83, 67);

    private final GamePanel gp;
    private int tab = 0;
    private String waitingKey = null;
    private String status = "";
    private int statusTicks;
    private int draggingSlider = -1;
    private Rectangle closeRect, importRect, removeMusicRect, resetKeysRect;
    private final Rectangle[] tabRects = new Rectangle[TABS.length];
    private final Rectangle[] qualityRects = new Rectangle[4];
    private final Rectangle[] toggleRects = new Rectangle[8];
    private final Rectangle[] keyRects = new Rectangle[16];

    public SettingsUI(GamePanel gp) { this.gp = gp; }

    public void open() { visible = true; waitingKey = null; status = ""; }
    public void close() { visible = false; waitingKey = null; draggingSlider = -1; }

    private Rectangle panel() {
        return new Rectangle((gp.screenWidth - W) / 2, (gp.screenHeight - H) / 2, W, H);
    }

    private Rectangle content() {
        Rectangle p = panel();
        return new Rectangle(p.x + 166, p.y + 62, W - 184, H - 82);
    }

    private Rectangle sliderRect(int index) {
        Rectangle c = content();
        int y = tab == 0 ? c.y + 365 : c.y + 110 + index * 73;
        return new Rectangle(c.x + 14, y, c.width - 28, 10);
    }

    private Rectangle toggleRect(int index) {
        Rectangle c = content();
        return new Rectangle(c.x + 6, c.y + 108 + index * 51, c.width - 12, 34);
    }

    private Rectangle keyRect(int index) {
        Rectangle c = content();
        return new Rectangle(c.x + c.width - 132, c.y + 44 + index * 28, 120, 23);
    }

    private boolean inside(Rectangle r, MouseEvent e) { return r != null && r.contains(e.getPoint()); }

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

        Rectangle c = content();
        if (tab == 0) {
            for (int i = 0; i < 4; i++) if (inside(qualityRects[i], e)) {
                gp.gfx.setQuality(i);
                return true;
            }
            if (inside(toggleRects[0], e)) setOption("display.shadows", !GameSettings.shadows());
            else if (inside(toggleRects[1], e)) setOption("display.particles", !GameSettings.particles());
            else if (inside(toggleRects[2], e)) gp.setScreenShakeEnabled(!GameSettings.screenShake());
            else if (inside(toggleRects[3], e)) Main.setFullscreen(!Main.isFullscreen());
            else if (inside(sliderRect(0), e)) { draggingSlider = 0; updateSlider(e.getX()); }
        } else if (tab == 1) {
            for (int i = 0; i < 3; i++) if (inside(sliderRect(i), e)) {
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
        } else if (tab == 2) {
            if (inside(toggleRects[0], e)) setOption("game.damageNumbers", !GameSettings.showDamageNumbers());
            else if (inside(toggleRects[1], e)) setOption("game.enemyHealthBars", !GameSettings.showEnemyHealthBars());
            else if (inside(toggleRects[2], e)) setOption("game.minimap", !GameSettings.showMinimap());
            else if (inside(toggleRects[3], e)) setOption("controls.mouseZoom", !GameSettings.mouseZoom());
        } else if (tab == 3) {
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
        Rectangle r = tab == 0 ? sliderRect(0) : sliderRect(draggingSlider);
        int pct = (int) Math.round(100.0 * Math.max(0, Math.min(r.width, mouseX - r.x)) / r.width);
        if (tab == 0) {
            float z = 0.5f + pct / 100f * 1.5f;
            z = Math.round(z * 100f) / 100f;
            GameSettings.saveFloat("zoom.default", z);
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
        else if (tab == 3 && (code == KeyEvent.VK_R)) {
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
        if (gear) {
            Rectangle r = menuGear();
            g2.setColor(new Color(0, 0, 0, 150));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            SettingsUI.paintGear(g2, new Rectangle(r.x + 4, r.y + 4, r.width - 8, r.height - 8), GOLD, Color.BLACK);
        }
        if (visible) drawPanel(g2);
        g2.dispose();
    }

    private void drawPanel(Graphics2D g) {
        Rectangle p = panel(), c = content();
        g.setColor(new Color(0, 0, 0, 178));
        g.fillRect(0, 0, gp.screenWidth, gp.screenHeight);
        g.setColor(Color.BLACK);
        g.fillRoundRect(p.x - 5, p.y - 5, p.width + 10, p.height + 10, 18, 18);
        g.setColor(BORDER);
        g.fillRoundRect(p.x - 2, p.y - 2, p.width + 4, p.height + 4, 15, 15);
        g.setColor(DARK);
        g.fillRoundRect(p.x, p.y, p.width, p.height, 12, 12);

        g.setFont(new Font("Monospaced", Font.BOLD, 20));
        shadowText(g, "SETTINGS", p.x + 22, p.y + 34, GOLD);
        g.setFont(new Font("Monospaced", Font.PLAIN, 10));
        shadowText(g, "MYRKWOLD  /  GAME OPTIONS", p.x + 23, p.y + 51, MUTED);
        closeRect = new Rectangle(p.x + W - 39, p.y + 13, 26, 26);
        g.setColor(PANEL);
        g.fillRect(closeRect.x, closeRect.y, closeRect.width, closeRect.height);
        g.setColor(BORDER);
        g.drawRect(closeRect.x, closeRect.y, closeRect.width, closeRect.height);
        g.setFont(new Font("Monospaced", Font.BOLD, 17));
        shadowText(g, "X", closeRect.x + 8, closeRect.y + 19, TEXT);

        g.setColor(BORDER);
        g.drawLine(p.x + 14, p.y + 61, p.x + W - 14, p.y + 61);
        g.setColor(PANEL2);
        g.fillRoundRect(p.x + 12, p.y + 72, 140, H - 88, 8, 8);

        for (int i = 0; i < TABS.length; i++) {
            tabRects[i] = new Rectangle(p.x + 20, p.y + 88 + i * 48, 124, 36);
            boolean selected = i == tab;
            g.setColor(selected ? GOLD : PANEL);
            g.fillRoundRect(tabRects[i].x, tabRects[i].y, tabRects[i].width, tabRects[i].height, 7, 7);
            g.setColor(BORDER);
            g.drawRoundRect(tabRects[i].x, tabRects[i].y, tabRects[i].width, tabRects[i].height, 7, 7);
            g.setFont(new Font("Monospaced", Font.BOLD, 11));
            shadowText(g, TABS[i], tabRects[i].x + 9, tabRects[i].y + 23, selected ? Color.BLACK : TEXT);
        }

        g.setColor(PANEL2);
        g.fillRoundRect(c.x, c.y, c.width, c.height, 8, 8);
        g.setColor(new Color(155, 120, 77));
        g.drawRoundRect(c.x, c.y, c.width, c.height, 8, 8);
        g.setFont(new Font("Monospaced", Font.BOLD, 15));
        shadowText(g, TABS[tab], c.x + 15, c.y + 27, GOLD);

        if (tab == 0) drawDisplay(g, c);
        else if (tab == 1) drawAudio(g, c);
        else if (tab == 2) drawGameplay(g, c);
        else drawControls(g, c);

        if (statusTicks > 0) {
            statusTicks--;
            g.setFont(new Font("Monospaced", Font.PLAIN, 10));
            shadowText(g, status, p.x + 176, p.y + H - 15, status.startsWith("That") || status.startsWith("Unsupported") ? new Color(255, 140, 120) : GOLD);
        }
        g.setFont(new Font("Monospaced", Font.PLAIN, 10));
        shadowText(g, "CHANGES SAVE AUTOMATICALLY", p.x + 20, p.y + H - 15, MUTED);
    }

    private void drawDisplay(Graphics2D g, Rectangle c) {
        g.setFont(new Font("Monospaced", Font.BOLD, 11));
        shadowText(g, "GRAPHICS QUALITY", c.x + 14, c.y + 61, TEXT);
        String[] names = {"LOW", "MEDIUM", "HIGH", "ULTRA"};
        for (int i = 0; i < 4; i++) {
            qualityRects[i] = new Rectangle(c.x + 14 + i * 100, c.y + 73, 90, 34);
            boolean selected = gp.gfx.quality() == i;
            g.setColor(selected ? GOLD : PANEL);
            g.fillRoundRect(qualityRects[i].x, qualityRects[i].y, qualityRects[i].width, qualityRects[i].height, 6, 6);
            g.setColor(BORDER);
            g.drawRoundRect(qualityRects[i].x, qualityRects[i].y, qualityRects[i].width, qualityRects[i].height, 6, 6);
            g.setFont(new Font("Monospaced", Font.BOLD, 10));
            shadowText(g, names[i], qualityRects[i].x + 11, qualityRects[i].y + 22, selected ? Color.BLACK : TEXT);
        }
        drawToggle(g, 0, c, "Dynamic shadows", GameSettings.shadows(), 128);
        drawToggle(g, 1, c, "Ambient particles", GameSettings.particles(), 180);
        drawToggle(g, 2, c, "Screen shake", GameSettings.screenShake(), 232);
        drawToggle(g, 3, c, "Fullscreen", Main.isFullscreen(), 284);
        drawSlider(g, c, 0, "Default zoom", Math.round((GameSettings.defaultZoom() - 0.5f) / 1.5f * 100f), "50% - 200%", 351);
    }

    private void drawAudio(Graphics2D g, Rectangle c) {
        drawSlider(g, c, 0, "Master volume", GameSettings.masterVolume(), GameSettings.masterVolume() + "%", 96);
        drawSlider(g, c, 1, "Music volume", GameSettings.musicVolume(), GameSettings.musicVolume() + "%", 169);
        drawSlider(g, c, 2, "Sound effects", GameSettings.sfxVolume(), GameSettings.sfxVolume() + "%", 242);
        String custom = gp.music.customMusicName();
        g.setFont(new Font("Monospaced", Font.PLAIN, 10));
        drawToggle(g, 0, c, "Music enabled", GameSettings.musicEnabled(), 294);
        drawToggle(g, 1, c, "Sound effects enabled", GameSettings.sfxEnabled(), 331);
        shadowText(g, "CUSTOM TRACK: " + (custom == null ? "BIOME MUSIC" : trim(custom, 34)), c.x + 14, c.y + 381, TEXT);
        importRect = new Rectangle(c.x + 14, c.y + 390, 184, 30);
        removeMusicRect = new Rectangle(c.x + 210, c.y + 390, 184, 30);
        drawButton(g, importRect, "IMPORT MUSIC", true);
        drawButton(g, removeMusicRect, "USE GAME MUSIC", custom != null);
        g.setFont(new Font("Monospaced", Font.PLAIN, 9));
        shadowText(g, "WAV / AIFF / AU  -  copied into saves/custom_music", c.x + 14, c.y + 430, MUTED);
    }

    private void drawGameplay(Graphics2D g, Rectangle c) {
        drawToggle(g, 0, c, "Damage numbers", GameSettings.showDamageNumbers(), 92);
        drawToggle(g, 1, c, "Enemy health bars", GameSettings.showEnemyHealthBars(), 143);
        drawToggle(g, 2, c, "Minimap", GameSettings.showMinimap(), 194);
        drawToggle(g, 3, c, "Mouse wheel zoom", GameSettings.mouseZoom(), 245);
        g.setFont(new Font("Monospaced", Font.PLAIN, 10));
        shadowText(g, "Gameplay display options are saved automatically.", c.x + 14, c.y + 330, MUTED);
    }

    private void drawControls(Graphics2D g, Rectangle c) {
        g.setFont(new Font("Monospaced", Font.PLAIN, 9));
        shadowText(g, "CLICK A KEY TO REBIND IT. ESC CANCELS CAPTURE.", c.x + 14, c.y + 46, MUTED);
        for (int i = 0; i < gp.controls.size(); i++) {
            int y = c.y + 58 + i * 27;
            g.setFont(new Font("Monospaced", Font.PLAIN, 11));
            shadowText(g, gp.controls.labelAt(i), c.x + 16, y + 16, TEXT);
            keyRects[i] = new Rectangle(c.x + c.width - 132, y, 116, 22);
            boolean selected = gp.controls.idAt(i).equals(waitingKey);
            drawButton(g, keyRects[i], selected ? "PRESS KEY..." : gp.controls.keyText(gp.controls.idAt(i)), selected);
        }
        resetKeysRect = new Rectangle(c.x + 14, c.y + c.height - 45, 170, 30);
        drawButton(g, resetKeysRect, "RESET CONTROLS", false);
    }

    private void drawToggle(Graphics2D g, int index, Rectangle c, String label, boolean on, int yOffset) {
        toggleRects[index] = new Rectangle(c.x + 12, c.y + yOffset, c.width - 24, 36);
        g.setColor(PANEL);
        g.fillRoundRect(toggleRects[index].x, toggleRects[index].y, toggleRects[index].width, toggleRects[index].height, 5, 5);
        g.setColor(BORDER);
        g.drawRoundRect(toggleRects[index].x, toggleRects[index].y, toggleRects[index].width, toggleRects[index].height, 5, 5);
        g.setFont(new Font("Monospaced", Font.PLAIN, 11));
        shadowText(g, label, toggleRects[index].x + 12, toggleRects[index].y + 23, TEXT);
        Rectangle pill = new Rectangle(toggleRects[index].x + toggleRects[index].width - 72, toggleRects[index].y + 7, 60, 22);
        g.setColor(on ? new Color(55, 116, 68) : new Color(91, 53, 45));
        g.fillRoundRect(pill.x, pill.y, pill.width, pill.height, 8, 8);
        g.setFont(new Font("Monospaced", Font.BOLD, 9));
        shadowText(g, on ? "ON" : "OFF", pill.x + 18, pill.y + 15, TEXT);
    }

    private void drawSlider(Graphics2D g, Rectangle c, int index, String label, int value, String valueText, int yOffset) {
        g.setFont(new Font("Monospaced", Font.PLAIN, 11));
        shadowText(g, label, c.x + 14, c.y + yOffset, TEXT);
        shadowText(g, valueText, c.x + c.width - 58, c.y + yOffset, GOLD);
        Rectangle bar = new Rectangle(c.x + 14, c.y + yOffset + 14, c.width - 28, 10);
        g.setColor(new Color(15, 12, 10));
        g.fillRoundRect(bar.x, bar.y, bar.width, bar.height, 5, 5);
        int fill = Math.max(0, Math.min(bar.width, (int) Math.round(bar.width * value / 100.0)));
        g.setColor(GOLD);
        g.fillRoundRect(bar.x, bar.y, fill, bar.height, 5, 5);
        g.setColor(BORDER);
        g.drawRoundRect(bar.x, bar.y, bar.width, bar.height, 5, 5);
        g.fillOval(bar.x + fill - 5, bar.y - 3, 16, 16);
    }

    private void drawButton(Graphics2D g, Rectangle r, String text, boolean selected) {
        g.setColor(selected ? GOLD : PANEL);
        g.fillRoundRect(r.x, r.y, r.width, r.height, 6, 6);
        g.setColor(BORDER);
        g.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6);
        Font old = g.getFont();
        g.setFont(new Font("Monospaced", Font.BOLD, 9));
        FontMetrics fm = g.getFontMetrics();
        int tx = r.x + (r.width - fm.stringWidth(text)) / 2;
        shadowText(g, text, tx, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2, selected ? Color.BLACK : TEXT);
        g.setFont(old);
    }

    private static String trim(String s, int n) { return s.length() <= n ? s : s.substring(0, n - 3) + "..."; }

    private static void shadowText(Graphics2D g, String s, int x, int y, Color color) {
        g.setColor(new Color(0, 0, 0, 180));
        g.drawString(s, x + 1, y + 2);
        g.setColor(color);
        g.drawString(s, x, y);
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
