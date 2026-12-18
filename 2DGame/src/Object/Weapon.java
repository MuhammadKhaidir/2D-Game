package Object;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public class Weapon {
    private static final Set<Clip> ALL_AUDIO = Collections.newSetFromMap(new IdentityHashMap<Clip, Boolean>());
    private static volatile boolean audioEnabled = true;
    private static volatile float audioVolumeOffsetDb = 0f;

    public static void configureAudio(boolean enabled, float offsetDb) {
        audioEnabled = enabled;
        audioVolumeOffsetDb = offsetDb;
        synchronized (ALL_AUDIO) {
            for (Clip c : ALL_AUDIO) {
                try {
                    if (!enabled && c.isRunning()) c.stop();
                    else if (enabled && c.isOpen() && c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                        FloatControl gain = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
                        gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), offsetDb)));
                    }
                } catch (Exception ignored) { }
            }
        }
    }
    public String name;
    public String type; // "Sword", "Axe", atau "BoneSword"
    
    public int damage;

    // State 1 (4 frame per arah)
    public BufferedImage[] wpState1Up    = new BufferedImage[4];
    public BufferedImage[] wpState1Down  = new BufferedImage[4];
    public BufferedImage[] wpState1Left  = new BufferedImage[4];
    public BufferedImage[] wpState1Right = new BufferedImage[4];

    // State 2 (4 frame per arah)
    public BufferedImage[] wpState2Up    = new BufferedImage[4];
    public BufferedImage[] wpState2Down  = new BufferedImage[4];
    public BufferedImage[] wpState2Left  = new BufferedImage[4];
    public BufferedImage[] wpState2Right = new BufferedImage[4];

    // State 3 (4 frame per arah)
    public BufferedImage[] wpState3Up    = new BufferedImage[4];
    public BufferedImage[] wpState3Down  = new BufferedImage[4];
    public BufferedImage[] wpState3Left  = new BufferedImage[4];
    public BufferedImage[] wpState3Right = new BufferedImage[4];

    // State 4 (4 frame per arah)
    public BufferedImage[] wpState4Up    = new BufferedImage[4];
    public BufferedImage[] wpState4Down  = new BufferedImage[4];
    public BufferedImage[] wpState4Left  = new BufferedImage[4];
    public BufferedImage[] wpState4Right = new BufferedImage[4];

    private Clip swordSfx1;
    private Clip swordSfx2;
    private Clip punchSfx;

    // Konstruktor lama (tetap ada untuk kompatibilitas)
    public Weapon(String name, String type) {
        this.name = name;
        this.type = type;
        
        // ===== SET DAMAGE BERDASARKAN TIPE SENJATA =====
        if (type.equalsIgnoreCase("BoneSword")) {
            this.damage = 100;
        } else if (type.equalsIgnoreCase("Sword")) {
            this.damage = 2500;
        } else if (type.equalsIgnoreCase("Axe") || type.equalsIgnoreCase("Kapak")) {
            this.damage = 20;
        } else {
            this.damage = 0; // Jaga-jaga jika tangan kosong / tipe tidak dikenal
        }
        
        loadWeaponImages();
        preloadSounds();
    }
    
    /**
     * Senjata varian (mis. hasil mancing): pakai set animasi tipe "Sword" / "Axe" / "BoneSword",
     * tapi damage-nya sendiri dan gambarnya diwarnai (tintRgb = 0xRRGGBB).
     */
    public Weapon(String name, String type, int damage, int tintRgb) {
        this(name, type);
        this.damage = damage;
        tintAllFrames(tintRgb);
    }

    /**
     * Senjata dengan gambar ayunan sendiri (hasil mancing). heldSheetPath = lembar frame 1024x256 dari
     * tools/import_fishing_sheet.py: kolom = state 1..4 x frame 1..4, baris = up / down / left / right, sel 64x64.
     * Yang diwarnai tintRgb cuma efek tebasan putihnya; gambar senjatanya dibiarkan, jadi bentuknya sama kayak ikon di backpack.
     * Kalau lembarnya gak ketemu, jatuh ke cara lama: frame tipe "type" bawaan yang diwarnai semua.
     */
    public Weapon(String name, String type, int damage, int tintRgb, String heldSheetPath) {
        this.name = name;
        this.type = type;
        this.damage = damage;
        if (!loadHeldSheet(heldSheetPath, tintRgb)) {
            loadWeaponImages();
            tintAllFrames(tintRgb);
        }
        preloadSounds();
    }

    private static final int HELD_CELL = 64;
    /** Warna efek tebasan di frame ayunan (cuma efek yang pakai warna persis ini). */
    private static final int ARC_RGB = 0xF4F9F8;

    private boolean loadHeldSheet(String path, int tintRgb) {
        if (path == null) return false;
        BufferedImage sheet = readImageSafely(path);
        if (sheet == null || sheet.getWidth() < 16 * HELD_CELL || sheet.getHeight() < 4 * HELD_CELL) return false;

        BufferedImage[][][] frames = {
            { wpState1Up, wpState1Down, wpState1Left, wpState1Right },
            { wpState2Up, wpState2Down, wpState2Left, wpState2Right },
            { wpState3Up, wpState3Down, wpState3Left, wpState3Right },
            { wpState4Up, wpState4Down, wpState4Left, wpState4Right }
        };
        for (int state = 0; state < 4; state++) {
            for (int dir = 0; dir < 4; dir++) {          // 0 up, 1 down, 2 left, 3 right
                for (int i = 0; i < 4; i++) {
                    BufferedImage cell = sheet.getSubimage((state * 4 + i) * HELD_CELL, dir * HELD_CELL, HELD_CELL, HELD_CELL);
                    frames[state][dir][i] = tintArcOnly(cell, tintRgb);
                }
            }
        }
        Main.Log.d("[Weapon System] Memuat gambar ayunan sendiri untuk: " + name);
        return true;
    }

    /** Warnai efek tebasan saja (piksel berwarna persis ARC_RGB), sisanya disalin apa adanya. Hasilnya gambar baru (bukan potongan sheet). */
    private static BufferedImage tintArcOnly(BufferedImage src, int rgb) {
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage tinted = tint(src, rgb);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = src.getRGB(x, y);
                boolean arc = (argb >>> 24) != 0 && (argb & 0xFFFFFF) == ARC_RGB;
                out.setRGB(x, y, arc ? tinted.getRGB(x, y) : argb);
            }
        }
        return out;
    }

    private void tintAllFrames(int rgb) {
        BufferedImage[][] all = {
            wpState1Up, wpState1Down, wpState1Left, wpState1Right,
            wpState2Up, wpState2Down, wpState2Left, wpState2Right,
            wpState3Up, wpState3Down, wpState3Left, wpState3Right,
            wpState4Up, wpState4Down, wpState4Left, wpState4Right
        };
        for (BufferedImage[] frames : all) {
            for (int i = 0; i < frames.length; i++) frames[i] = tint(frames[i], rgb);
        }
    }

    /**
     * Warnai gambar: kecerahan tiap piksel dipertahankan, warnanya ditarik ke tintRgb (85%).
     * Putih (busur tebasan) jadi warna tint penuh, abu-abu (bilah) jadi tint yang lebih gelap, outline gelap tetap gelap.
     */
    private static BufferedImage tint(BufferedImage src, int rgb) {
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        final float mix = 0.85f;
        float tr = (rgb >> 16) & 0xFF, tg = (rgb >> 8) & 0xFF, tb = rgb & 0xFF;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = src.getRGB(x, y);
                int a = argb >>> 24;
                if (a == 0) continue;
                int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                float lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f;
                float l = Math.min(1f, lum * 1.2f + 0.05f);
                int nr = Math.min(255, Math.round(r * (1 - mix) + tr * l * mix));
                int ng = Math.min(255, Math.round(g * (1 - mix) + tg * l * mix));
                int nb = Math.min(255, Math.round(b * (1 - mix) + tb * l * mix));
                out.setRGB(x, y, (a << 24) | (nr << 16) | (ng << 8) | nb);
            }
        }
        return out;
    }

    private BufferedImage readImageSafely(String path) {
        InputStream is = getClass().getResourceAsStream(path);
        if (is == null) {
            System.err.println("[Weapon Error] Asset Hilang/Salah Nama: " + path);
            return null;
        }
        try {
            return ImageIO.read(is);
        } catch (IOException e) {
            return null;
        }
    }

    private void loadWeaponImages() {
        Main.Log.d("[Weapon System] Memuat aset untuk: " + name + " (" + type + ")");

        for (int i = 0; i < 4; i++) {
            int frameNum = i + 1;

            if (type.equalsIgnoreCase("Sword")) {
                wpState1Up[i]    = readImageSafely("/Aset/SwordBack (" + frameNum + ").png");
                wpState1Down[i]  = readImageSafely("/Aset/SwordFront (" + frameNum + ").png");
                wpState1Left[i]  = readImageSafely("/Aset/SwordLeft (" + frameNum + ").png");
                wpState1Right[i] = readImageSafely("/Aset/SwordRight (" + frameNum + ").png");

                wpState2Up[i]    = readImageSafely("/Aset/SwingBack (" + frameNum + ").png");
                wpState2Down[i]  = readImageSafely("/Aset/SwingFront (" + frameNum + ").png");
                wpState2Left[i]  = readImageSafely("/Aset/SwingLeft (" + frameNum + ").png");
                wpState2Right[i] = readImageSafely("/Aset/SwingRight (" + frameNum + ").png");

                wpState3Up[i]    = readImageSafely("/Aset/BackSw (" + frameNum + ").png");
                wpState3Down[i]  = readImageSafely("/Aset/FrontSw (" + frameNum + ").png");
                wpState3Left[i]  = readImageSafely("/Aset/LeftSw (" + frameNum + ").png");
                wpState3Right[i] = readImageSafely("/Aset/RightSw (" + frameNum + ").png");

                wpState4Up[i]    = readImageSafely("/Aset/BackSw (" + (i + 5) + ").png");
                wpState4Down[i]  = readImageSafely("/Aset/FrontSw (" + (i + 5) + ").png");
                wpState4Left[i]  = readImageSafely("/Aset/LeftSw (" + (i + 5) + ").png");
                wpState4Right[i] = readImageSafely("/Aset/RightSw (" + (i + 5) + ").png");

            } else if (type.equalsIgnoreCase("Axe") || type.equalsIgnoreCase("Kapak")) {
                wpState1Up[i]    = readImageSafely("/Aset/BackAxeThrust (" + frameNum + ").png");
                wpState1Down[i]  = readImageSafely("/Aset/FrontAxeThrust (" + frameNum + ").png");
                wpState1Left[i]  = readImageSafely("/Aset/LeftAxeThrust (" + frameNum + ").png");
                wpState1Right[i] = readImageSafely("/Aset/RightAxeThrust (" + frameNum + ").png");

                wpState2Up[i]    = readImageSafely("/Aset/BackAxeBash (" + frameNum + ").png");
                wpState2Down[i]  = readImageSafely("/Aset/FrontAxeBash (" + frameNum + ").png");
                wpState2Left[i]  = readImageSafely("/Aset/LeftAxeBash (" + frameNum + ").png");
                wpState2Right[i] = readImageSafely("/Aset/RightAxeBash (" + frameNum + ").png");

                wpState3Up[i]    = readImageSafely("/Aset/BackAxeSwing (" + frameNum + ").png");
                wpState3Down[i]  = readImageSafely("/Aset/FrontAxeSwing (" + frameNum + ").png");
                wpState3Left[i]  = readImageSafely("/Aset/LeftAxeSwing (" + frameNum + ").png");
                wpState3Right[i] = readImageSafely("/Aset/RightAxeSwing (" + frameNum + ").png");

                wpState4Up[i]    = readImageSafely("/Aset/BackAxeSwing (" + (i + 5) + ").png");
                wpState4Down[i]  = readImageSafely("/Aset/FrontAxeSwing (" + (i + 5) + ").png");
                wpState4Left[i]  = readImageSafely("/Aset/LeftAxeSwing (" + (i + 5) + ").png");
                wpState4Right[i] = readImageSafely("/Aset/RightAxeSwing (" + (i + 5) + ").png");

            } else if (type.equalsIgnoreCase("BoneSword")) {
                // State 1: Thrust  — SkullSwFront/Back/Left/RightThrust (1)-(4)
                wpState1Up[i]    = readImageSafely("/Aset/SkullSwBackThrust (" + frameNum + ").png");
                wpState1Down[i]  = readImageSafely("/Aset/SkullSwFrontThrust (" + frameNum + ").png");
                wpState1Left[i]  = readImageSafely("/Aset/SkullSwLeftThrust (" + frameNum + ").png");
                wpState1Right[i] = readImageSafely("/Aset/SkullSwRightThrust (" + frameNum + ").png");

                // State 2: Bash   — SkullSwFront/Back/Left/RightBash (1)-(4)
                wpState2Up[i]    = readImageSafely("/Aset/SkullSwBackBash (" + frameNum + ").png");
                wpState2Down[i]  = readImageSafely("/Aset/SkullSwFrontBash (" + frameNum + ").png");
                wpState2Left[i]  = readImageSafely("/Aset/SkullSwLeftBash (" + frameNum + ").png");
                wpState2Right[i] = readImageSafely("/Aset/SkullSwRightBash (" + frameNum + ").png");

                // State 3: Swing  — SkullSwFront/Back/Left/RightSwing (1)-(4)
                wpState3Up[i]    = readImageSafely("/Aset/SkullSwBackSwing (" + frameNum + ").png");
                wpState3Down[i]  = readImageSafely("/Aset/SkullSwFrontSwing (" + frameNum + ").png");
                wpState3Left[i]  = readImageSafely("/Aset/SkullSwLeftSwing (" + frameNum + ").png");
                wpState3Right[i] = readImageSafely("/Aset/SkullSwRightSwing (" + frameNum + ").png");

                // State 4: Swing  — SkullSwFront/Back/Left/RightSwing (5)-(8)
                wpState4Up[i]    = readImageSafely("/Aset/SkullSwBackSwing (" + (i + 5) + ").png");
                wpState4Down[i]  = readImageSafely("/Aset/SkullSwFrontSwing (" + (i + 5) + ").png");
                wpState4Left[i]  = readImageSafely("/Aset/SkullSwLeftSwing (" + (i + 5) + ").png");
                wpState4Right[i] = readImageSafely("/Aset/SkullSwRightSwing (" + (i + 5) + ").png");
            }
        }
        Main.Log.d("[Weapon System] Selesai memuat tipe: " + type);
    }

    private void preloadSounds() {
        swordSfx1 = loadClip("/SFX/SwordSfx1.wav");
        swordSfx2 = loadClip("/SFX/SwordSfx2.wav");
        punchSfx  = loadClip("/SFX/freesound_community-punch-2-37333.wav");
    }

    private Clip loadClip(String path) {
        try {
            URL url = getClass().getResource(path);
            if (url == null) return null;
            AudioInputStream ais = AudioSystem.getAudioInputStream(url);
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            synchronized (ALL_AUDIO) { ALL_AUDIO.add(clip); }
            return clip;
        } catch (Exception e) {
            return null;
        }
    }

    private void playClip(Clip clip) {
        if (!audioEnabled || clip == null) return;
        if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), audioVolumeOffsetDb)));
        }
        if (clip.isRunning()) clip.stop();
        clip.setFramePosition(0);
        clip.start();
    }

    public void playAttackSound(int attackType, boolean isWeaponEquipped) {
        if (!isWeaponEquipped) { playClip(punchSfx); return; }
        switch (attackType) {
            case 1: playClip(swordSfx1); break;
            case 2: playClip(swordSfx2); break;
            case 3:
            case 4: playClip(Math.random() < 0.5 ? swordSfx1 : swordSfx2); break;
        }
    }
}