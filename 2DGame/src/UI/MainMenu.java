package UI;

import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import Main.GamePanel;
import Main.SaveManager;
import World.GifFrames;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

public class MainMenu {

    private GamePanel gp;
    private IntroCinematic cinematic;

    // ===== STATE (FUNGSI TETAP) =====
    public boolean active = true;
    public enum MenuState { MAIN, SETTINGS, CONFIRM_QUIT, LOAD_GAME, CINEMATIC, OPENING, OPENING_FADE }
    public MenuState menuState = MenuState.MAIN;

    private final String[] mainItems = {"New Game", "Load Game", "Settings", "Quit"};
    private static final int ITEM_NEW = 0, ITEM_LOAD = 1, ITEM_SETTINGS = 2, ITEM_QUIT = 3;
    private int selectedIndex = 0;

    private final String[] settingsItems = {"Music: ON", "SFX: ON", "Grafik", "Back"};
    private int settingsIndex = 0;
    public boolean musicOn = Main.GameSettings.musicEnabled();
    public boolean sfxOn   = Main.GameSettings.sfxEnabled();
    
    private Main.SaveData[] saveSlots;
    private int loadSelectedIndex = 0;

    // ===== OPENING STORY =====
    private static final int OPENING_TYPE_DELAY = 2;
    private static final String[] OPENING_PAGES = {
        "There were two of you. You knew every road beyond the village, every quiet shore, and every star above the fields. You believed the world ended where your maps ended.",
        "Then your friend vanished on a night without moonlight. The room was locked from the inside. The window was sealed. No footprints crossed the dust. By sunrise, the villagers could barely remember their face.",
        "You searched the village until you found a map hidden beneath the floorboards. It showed islands absent from every sailor's chart, ruins beneath the sea, and coastlines that seemed to move whenever you looked away.",
        "The farther you travelled, the stranger the answers became. A frozen land held footprints leading out of a blizzard. An ancient kingdom slept beneath the waves. At the edge of the continent, the land itself seemed to forget its own shape.",
        "You do not know whether your friend is alive, whether they are lost, or whether someone erased them from the world. So you will search every inch of every continent, every island, and every forgotten place. Somewhere beyond the edge of the map, something is waiting."
    };
    private int openingPage;
    private int openingVisibleChars;
    private int openingTypeTimer;
    private boolean openingAdvanceKeyDown;
    private int openingFadeAlpha;
    private Clip typingClip;
    private boolean typingSoundUnavailable;

    // ===== BACKGROUND GIF =====
    // Static + di-cache: MainMenu dibuat ulang tiap gp.setupGame(), jangan decode GIF berkali-kali.
    private static final String BG_PATH = "/latar/myrkwold_menu.gif";
    private static BufferedImage[] bgFrames;
    private static int[] bgDelay;
    private static boolean bgTried;
    private int bgIndex = 0;
    private int bgTimer = 0;

    // ===== ANIMASI PIXEL =====
    private int selectorTimer = 0;
    private final Random rand = new Random();

    // Partikel Kotak (Pixel)
    private static class Pixel {
        int x, y, size;
        Color color;
        Pixel(int sw, int sh, Random r) {
            x = r.nextInt(sw);
            y = r.nextInt(sh);
            size = 2 + r.nextInt(4);
            color = new Color(255, 255, 255, 40 + r.nextInt(60));
        }
        void update(int sh) {
            y -= 1;
            if (y < 0) y = sh;
        }
    }
    private List<Pixel> pixels = new ArrayList<>();

    public MainMenu(GamePanel gp) {
        this.gp = gp;
        this.cinematic = new IntroCinematic(gp);
        for (int i = 0; i < 40; i++) pixels.add(new Pixel(gp.screenWidth, gp.screenHeight, rand));
        loadBackground();
    }

    /** Warna rata-rata satu baris piksel di tepi gambar. */
    private static Color edgeColor(BufferedImage img, int row) {
        long r = 0, gr = 0, b = 0;
        int w = img.getWidth();
        for (int x = 0; x < w; x++) {
            int c = img.getRGB(x, row);
            r += (c >> 16) & 0xFF; gr += (c >> 8) & 0xFF; b += c & 0xFF;
        }
        return new Color((int) (r / w), (int) (gr / w), (int) (b / w));
    }

    /** Decode GIF sekali, lalu scale + crop ke ukuran layar biar draw per frame murah. */
    private void loadBackground() {
        if (bgTried) return;
        bgTried = true;
        GifFrames gif = GifFrames.load(MainMenu.class, BG_PATH, gp.FPS);
        if (gif == null) return; // fallback ke background solid lama

        int sw = gp.screenWidth, sh = gp.screenHeight;
        BufferedImage[] out = new BufferedImage[gif.size()];
        for (int i = 0; i < out.length; i++) {
            BufferedImage src = gif.frames[i];
            // Muat UTUH (tanpa crop): skala sampai pas lebar/tinggi layar, sisanya jadi bar
            double scale = Math.min((double) sw / src.getWidth(), (double) sh / src.getHeight());
            int dw = (int) Math.round(src.getWidth() * scale);
            int dh = (int) Math.round(src.getHeight() * scale);
            int dx = (sw - dw) / 2;
            int dy = (sh - dh) / 2;

            BufferedImage img = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            // Bar atas/bawah diwarnai sama dengan warna tepi GIF biar nyatu
            if (dy > 0) {
                g.setColor(edgeColor(src, 0));
                g.fillRect(0, 0, sw, dy);
                g.setColor(edgeColor(src, src.getHeight() - 1));
                g.fillRect(0, dy + dh, sw, sh - dy - dh);
            }
            if (dx > 0) {
                g.setColor(edgeColor(src, 0));
                g.fillRect(0, 0, dx, sh);
                g.fillRect(dx + dw, 0, sw - dx - dw, sh);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, dx, dy, dw, dh, null);
            g.dispose();
            out[i] = img;
        }
        bgDelay = gif.delayTicks.clone();
        bgFrames = out;
    }

    public void update() {
        if (!active) return;
        if (menuState == MenuState.CINEMATIC) {
            cinematic.update();
            if (cinematic.done) startOpening();
            return;
        }
        if (menuState == MenuState.OPENING_FADE) {
            openingFadeAlpha = Math.max(0, openingFadeAlpha - 5);
            if (openingFadeAlpha == 0) {
                menuState = MenuState.MAIN;
                active = false;
            }
            return;
        }
        if (menuState == MenuState.OPENING) {
            updateOpening();
            return;
        }
        if (bgFrames != null && ++bgTimer >= bgDelay[bgIndex]) {
            bgTimer = 0;
            bgIndex = (bgIndex + 1) % bgFrames.length;
        }
        for (Pixel p : pixels) p.update(gp.screenHeight);
        selectorTimer++;
        if (selectorTimer > 30) selectorTimer = 0;
    }
    
    private void drawLoadItems(Graphics2D g2, int x, int y, int w) {
        g2.setFont(new Font("Monospaced", Font.BOLD, 14));
        g2.setColor(Color.WHITE);
        g2.drawString("LOAD GAME", getCenterX(g2, "LOAD GAME", x, w), y + 35);

        if (saveSlots == null) saveSlots = SaveManager.getAllSlots();

        for (int i = 0; i < 3; i++) {
            int ty = y + 70 + (i * 55);
            Main.SaveData sd = saveSlots[i];

            if (i == loadSelectedIndex) g2.setColor(Color.YELLOW);
            else g2.setColor(Color.GRAY);

            if (sd != null) {
                g2.drawString("> Slot " + (i+1) + " | Lv." + sd.playerLevel, x + 20, ty);
                g2.setColor(Color.LIGHT_GRAY);
                g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
                g2.drawString("  " + SaveManager.formatTime(sd.saveTime), x + 20, ty + 16);
                g2.setFont(new Font("Monospaced", Font.BOLD, 14));
            } else {
                g2.drawString("> Slot " + (i+1) + " | -- KOSONG --", x + 20, ty);
            }
        }

        g2.setColor(Color.GRAY);
        g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
        g2.drawString("[ESC] Kembali", x + 20, y + 230);
    }

    // ===== DRAW (Hanya Ubah Visual Menjadi Pixel) =====
    public void draw(Graphics2D g2) {
        if (!active) return;

        // MATIKAN SMOOTHING AGAR PIXEL TAJAM
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        if (menuState == MenuState.CINEMATIC) {
            cinematic.draw(g2);
            return;
        }
        if (menuState == MenuState.OPENING) {
            drawOpening(g2);
            return;
        }

        // 1. BACKGROUND (GIF; fallback solid kalau file gak ketemu)
        if (bgFrames != null) {
            g2.drawImage(bgFrames[bgIndex], 0, 0, null);
        } else {
            g2.setColor(new Color(15, 15, 25));
            g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

            for (Pixel p : pixels) {
                g2.setColor(p.color);
                g2.fillRect(p.x, p.y, p.size, p.size);
            }

            // Judul sudah ada di dalam GIF, jadi cuma digambar di mode fallback
            g2.setFont(new Font("Monospaced", Font.BOLD, 52));
            String title = "MYRKWOLD";
            int tx = getCenterX(g2, title);
            g2.setColor(new Color(80, 50, 0));
            g2.drawString(title, tx + 4, 94);
            g2.setColor(new Color(255, 200, 0));
            g2.drawString(title, tx, 90);
        }

        // 2. MENU WINDOW (tengah, di bawah judul GIF)
        boolean main = (menuState == MenuState.MAIN);
        int winW = main ? 210 : 300;
        int winH = main ? 190 : 250;
        int winX = gp.screenWidth / 2 - winW / 2;
        int winY = main ? (gp.screenHeight * 39 / 100) : gp.screenHeight - winH - 16;
        drawPixelWindow(g2, winX, winY, winW, winH);

        // 5. ISI MENU SESUAI STATE
        switch (menuState) {
            case MAIN:         drawMainItems(g2, winX, winY, winW); break;
            case SETTINGS:     drawSettingsItems(g2, winX, winY, winW); break;
            case CONFIRM_QUIT: drawQuitItems(g2, winX, winY, winW); break;
            case LOAD_GAME: drawLoadItems(g2, winX, winY, winW); break;
        }
    }

    private void drawMainItems(Graphics2D g2, int x, int y, int w) {
        g2.setFont(new Font("Monospaced", Font.BOLD, 18));
        for (int i = 0; i < mainItems.length; i++) {
            int ty = y + 50 + (i * 36);
            String text;
            if (i == selectedIndex) {
                g2.setColor(Color.WHITE);
                text = (selectorTimer < 15) ? "> " + mainItems[i] + " <" : "  " + mainItems[i] + "  ";
            } else {
                g2.setColor(Color.GRAY);
                text = mainItems[i];
            }
            g2.drawString(text, getCenterX(g2, text, x, w), ty);
        }
    }

    private void drawSettingsItems(Graphics2D g2, int x, int y, int w) {
        g2.setFont(new Font("Monospaced", Font.BOLD, 18));
        settingsItems[2] = "Grafik: " + Gfx.Renderer.qualityName(gp.gfx.quality());
        for (int i = 0; i < settingsItems.length; i++) {
            int ty = y + 60 + (i * 45);
            if (i == settingsIndex) {
                g2.setColor(Color.YELLOW);
                g2.drawString("> " + settingsItems[i], x + 40, ty);
            } else {
                g2.setColor(Color.LIGHT_GRAY);
                g2.drawString("  " + settingsItems[i], x + 40, ty);
            }
        }
    }

    private void drawQuitItems(Graphics2D g2, int x, int y, int w) {
        g2.setFont(new Font("Monospaced", Font.BOLD, 16));
        g2.setColor(Color.WHITE);
        String msg = "QUIT GAME?";
        g2.drawString(msg, getCenterX(g2, msg, x, w), y + 80);
        
        g2.setColor(Color.RED);
        g2.drawString("[ENTER] YES", x + 40, y + 150);
        g2.setColor(Color.GREEN);
        g2.drawString("[ESC] NO", x + 160, y + 150);
    }

    private void drawPixelWindow(Graphics2D g2, int x, int y, int w, int h) {
        g2.setColor(new Color(0, 0, 0, 200)); // agak transparan biar GIF tetep kelihatan
        g2.fillRect(x, y, w, h);
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(2));
        g2.drawRect(x + 4, y + 4, w - 8, h - 8); // Border dalam
    }

    private int getCenterX(Graphics2D g2, String text) {
        int length = (int)g2.getFontMetrics().getStringBounds(text, g2).getWidth();
        return gp.screenWidth / 2 - length / 2;
    }

    /** Rata tengah di dalam window (x, w), bukan di tengah layar. */
    private int getCenterX(Graphics2D g2, String text, int x, int w) {
        int length = (int)g2.getFontMetrics().getStringBounds(text, g2).getWidth();
        return x + (w - length) / 2;
    }

    // ===== INPUT (SEMUA FUNGSI LAMA DIKEMBALIKAN) =====
    public void handleInput(int keyCode) {
        switch (menuState) {
            case MAIN:         handleMainInput(keyCode);     break;
            case SETTINGS:     handleSettingsInput(keyCode); break;
            case CONFIRM_QUIT: handleQuitInput(keyCode);     break;
            case LOAD_GAME: handleLoadInput(keyCode); break;
            case CINEMATIC: if (keyCode == KeyEvent.VK_ESCAPE) cinematic.skip(); break;
            case OPENING: handleOpeningInput(keyCode); break;
            case OPENING_FADE: break;
        }
    }

    /** Reset tombol lanjut agar tombol yang ditahan tidak melewati banyak halaman. */
    public void handleKeyReleased(int keyCode) {
        if (keyCode == KeyEvent.VK_ENTER || keyCode == KeyEvent.VK_SPACE) {
            openingAdvanceKeyDown = false;
        }
    }
    private void handleLoadInput(int keyCode) {
        if (keyCode == KeyEvent.VK_W || keyCode == KeyEvent.VK_UP)
            loadSelectedIndex = (loadSelectedIndex - 1 + 3) % 3;
        if (keyCode == KeyEvent.VK_S || keyCode == KeyEvent.VK_DOWN)
            loadSelectedIndex = (loadSelectedIndex + 1) % 3;
        if (keyCode == KeyEvent.VK_ENTER) {
            if (saveSlots[loadSelectedIndex] != null) {
                gp.setupGame();
                SaveManager.applyToGame(gp, saveSlots[loadSelectedIndex]);
                active = false;
            }
        }
        if (keyCode == KeyEvent.VK_ESCAPE) menuState = MenuState.MAIN;
    }
    
    private void handleMainInput(int keyCode) {
        Main.Log.d("KEY: " + keyCode + " | selectedIndex: " + selectedIndex); // DEBUG
        if (keyCode == KeyEvent.VK_W || keyCode == KeyEvent.VK_UP) selectedIndex = (selectedIndex - 1 + mainItems.length) % mainItems.length;
        if (keyCode == KeyEvent.VK_S || keyCode == KeyEvent.VK_DOWN) selectedIndex = (selectedIndex + 1) % mainItems.length;
        if (keyCode == KeyEvent.VK_ENTER) {
            Main.Log.d("ENTER pressed, selectedIndex: " + selectedIndex); // DEBUG
            if (selectedIndex == ITEM_NEW) startCinematic();
            if (selectedIndex == ITEM_LOAD) { 
                saveSlots = SaveManager.getAllSlots();
                menuState = MenuState.LOAD_GAME; 
            }
            if (selectedIndex == ITEM_SETTINGS) {
                settingsIndex = 0;
                settingsItems[0] = "Music: " + (musicOn ? "ON" : "OFF");
                settingsItems[1] = "SFX: " + (sfxOn ? "ON" : "OFF");
                menuState = MenuState.SETTINGS;
            }
            if (selectedIndex == ITEM_QUIT) menuState = MenuState.CONFIRM_QUIT;
        }
    }

    private void handleSettingsInput(int keyCode) {
        if (keyCode == KeyEvent.VK_W || keyCode == KeyEvent.VK_UP) settingsIndex = (settingsIndex - 1 + settingsItems.length) % settingsItems.length;
        if (keyCode == KeyEvent.VK_S || keyCode == KeyEvent.VK_DOWN) settingsIndex = (settingsIndex + 1) % settingsItems.length;
        if (keyCode == KeyEvent.VK_ENTER) {
            if (settingsIndex == 0) { gp.setMusicEnabled(!musicOn); settingsItems[0] = "Music: " + (musicOn ? "ON" : "OFF"); }
            if (settingsIndex == 1) { gp.setSfxEnabled(!sfxOn); settingsItems[1] = "SFX: " + (sfxOn ? "ON" : "OFF"); }
            if (settingsIndex == 2) gp.settingsUI.open();
            if (settingsIndex == 3) menuState = MenuState.MAIN;
        }
        if (keyCode == KeyEvent.VK_ESCAPE) menuState = MenuState.MAIN;
    }

    private void handleQuitInput(int keyCode) {
        if (keyCode == KeyEvent.VK_ENTER) System.exit(0);
        if (keyCode == KeyEvent.VK_ESCAPE) menuState = MenuState.MAIN;
    }

    private void startCinematic() {
        gp.music.stop();
        menuState = MenuState.CINEMATIC;
        cinematic.start();
    }

    private void startOpening() {
        openingPage = 0;
        openingVisibleChars = 0;
        openingTypeTimer = 0;
        openingAdvanceKeyDown = false;
        openingFadeAlpha = 255;
        gp.music.stop();
        menuState = MenuState.OPENING;
    }

    private void updateOpening() {
        String page = OPENING_PAGES[openingPage];
        if (openingVisibleChars < page.length()) {
            openingTypeTimer++;
            if (openingTypeTimer >= OPENING_TYPE_DELAY) {
                openingTypeTimer = 0;
                char next = page.charAt(openingVisibleChars++);
                if (!Character.isWhitespace(next)) playTypingTick();
            }
        }
    }

    private void handleOpeningInput(int keyCode) {
        if (keyCode == KeyEvent.VK_ESCAPE) {
            finishOpening();
            return;
        }
        if (keyCode != KeyEvent.VK_ENTER && keyCode != KeyEvent.VK_SPACE) return;
        if (openingAdvanceKeyDown) return;
        openingAdvanceKeyDown = true;

        if (openingVisibleChars < OPENING_PAGES[openingPage].length()) {
            openingVisibleChars = OPENING_PAGES[openingPage].length();
            openingTypeTimer = 0;
        } else if (openingPage < OPENING_PAGES.length - 1) {
            openingPage++;
            openingVisibleChars = 0;
            openingTypeTimer = 0;
        } else {
            finishOpening();
        }
    }

    private void finishOpening() {
        gp.setupGame();
        openingFadeAlpha = 255;
        menuState = MenuState.OPENING_FADE;
        active = true;
    }

    /** True selama narasi berjalan; dipakai GamePanel untuk mematikan BGM. */
    public boolean isOpening() {
        return menuState == MenuState.OPENING || menuState == MenuState.CINEMATIC;
    }

    /** True selama transisi hitam menuju gameplay. */
    public boolean isFadingIn() {
        return menuState == MenuState.OPENING_FADE;
    }

    private void drawOpening(Graphics2D g2) {
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

        g2.setFont(new Font("Monospaced", Font.PLAIN, 17));
        g2.setColor(Color.WHITE);
        FontMetrics fm = g2.getFontMetrics();
        String visible = OPENING_PAGES[openingPage].substring(0, openingVisibleChars);
        List<String> lines = wrapOpeningText(visible, fm, gp.screenWidth - 180);
        List<String> completeLines = wrapOpeningText(OPENING_PAGES[openingPage], fm, gp.screenWidth - 180);
        int lineHeight = fm.getHeight() + 12;
        int firstY = (gp.screenHeight - completeLines.size() * lineHeight) / 2 + fm.getAscent();
        int textX = 90;

        for (int i = 0; i < lines.size(); i++) {
            g2.drawString(lines.get(i), textX, firstY + i * lineHeight);
        }
    }

    /** Overlay hitam transparan yang perlahan menghilang di atas dunia yang sudah dirender. */
    public void drawFade(Graphics2D g2) {
        if (!isFadingIn() || openingFadeAlpha <= 0) return;
        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, openingFadeAlpha / 255f));
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);
        g2.setComposite(old);
    }

    /** Buat bunyi ketikan pendek secara lokal, jadi tidak memerlukan file audio tambahan. */
    public void stopTransientSounds() {
        try { if (typingClip != null && typingClip.isRunning()) typingClip.stop(); } catch (Exception ignored) { }
        if (cinematic != null) cinematic.muteAudio();
    }

    private void playTypingTick() {
        if (!gp.isSfxEnabled()) return;
        if (typingClip == null && !typingSoundUnavailable) createTypingClip();
        if (typingClip == null) return;
        try {
            if (typingClip.isRunning()) typingClip.stop();
            if (typingClip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) typingClip.getControl(FloatControl.Type.MASTER_GAIN);
                float db = -12f + gp.sfxVolumeOffsetDb();
                gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
            }
            typingClip.setFramePosition(0);
            typingClip.start();
        } catch (IllegalStateException ignored) {
            // Perangkat audio sedang tidak tersedia; narasi tetap berjalan normal.
        }
    }

    private void createTypingClip() {
        try {
            final float sampleRate = 22050f;
            final int sampleCount = 520;
            AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);
            byte[] audio = new byte[sampleCount * 2];
            for (int i = 0; i < sampleCount; i++) {
                double t = i / sampleRate;
                double envelope = Math.exp(-t / 0.0055);
                double tone = Math.sin(2.0 * Math.PI * 1750.0 * t);
                double overtone = 0.35 * Math.sin(2.0 * Math.PI * 3100.0 * t);
                long noiseState = (i * 1103515245L + 12345L) & 0x7fffffffL;
                double noise = ((noiseState >>> 16) / 16384.0) - 1.0;
                double sample = (tone * 0.55 + overtone * 0.20 + noise * 0.25) * envelope * 0.18;
                short value = (short) Math.max(Short.MIN_VALUE,
                        Math.min(Short.MAX_VALUE, (int) (sample * 32767.0)));
                audio[i * 2] = (byte) (value & 0xFF);
                audio[i * 2 + 1] = (byte) ((value >>> 8) & 0xFF);
            }
            Clip clip = AudioSystem.getClip();
            clip.open(format, audio, 0, audio.length);
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                ((FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN)).setValue(-12f);
            }
            typingClip = clip;
        } catch (Exception e) {
            typingSoundUnavailable = true;
            System.err.println("[Opening] Typing sound unavailable: " + e.getMessage());
        }
    }

    private List<String> wrapOpeningText(String text, FontMetrics fm, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text.isEmpty()) return lines;
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && fm.stringWidth(candidate) > maxWidth) {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            } else {
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}