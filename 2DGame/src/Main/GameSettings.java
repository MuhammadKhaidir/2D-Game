package Main;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/** Pengaturan lintas sesi. Semua key disimpan bersama agar update satu opsi tidak menghapus opsi lain. */
public final class GameSettings {
    private static final File FILE = new File("saves/pengaturan.properties");
    private static final Object LOCK = new Object();

    private GameSettings() {}

    private static Properties read() {
        Properties p = new Properties();
        if (!FILE.isFile()) return p;
        try (InputStream in = new FileInputStream(FILE)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[GameSettings] Gagal membaca pengaturan: " + e.getMessage());
        }
        return p;
    }

    private static void write(Properties p) {
        synchronized (LOCK) {
            FILE.getParentFile().mkdirs();
            try (OutputStream out = new FileOutputStream(FILE)) {
                p.store(out, "Pengaturan Myrkwold");
            } catch (IOException e) {
                System.err.println("[GameSettings] Gagal menyimpan pengaturan: " + e.getMessage());
            }
        }
    }

    public static String loadString(String key, String fallback) {
        synchronized (LOCK) { return read().getProperty(key, fallback).trim(); }
    }

    public static void saveString(String key, String value) {
        synchronized (LOCK) {
            Properties p = read();
            if (value == null || value.trim().isEmpty()) p.remove(key);
            else p.setProperty(key, value.trim());
            write(p);
        }
    }

    public static boolean loadBoolean(String key, boolean fallback) {
        String v = loadString(key, Boolean.toString(fallback));
        return "true".equalsIgnoreCase(v) || (!"false".equalsIgnoreCase(v) && fallback);
    }

    public static void saveBoolean(String key, boolean value) {
        saveString(key, Boolean.toString(value));
    }

    public static int loadInt(String key, int fallback) {
        try { return Integer.parseInt(loadString(key, Integer.toString(fallback))); }
        catch (NumberFormatException e) { return fallback; }
    }

    public static void saveInt(String key, int value) {
        saveString(key, Integer.toString(value));
    }

    public static float loadFloat(String key, float fallback) {
        try {
            float value = Float.parseFloat(loadString(key, Float.toString(fallback)));
            return Float.isFinite(value) ? value : fallback;
        } catch (NumberFormatException e) { return fallback; }
    }

    public static void saveFloat(String key, float value) {
        saveString(key, Float.toString(value));
    }

    public static int loadGraphics(String[] names, int fallback) {
        String saved = loadString("grafik", "");
        for (int i = 0; i < names.length; i++) if (names[i].equalsIgnoreCase(saved)) return i;
        return fallback;
    }

    public static void saveGraphics(String name) {
        saveString("grafik", name);
    }

    public static int masterVolume() { return clamp(loadInt("audio.master", 100), 0, 100); }
    public static int musicVolume()  { return clamp(loadInt("audio.music", 75), 0, 100); }
    public static int sfxVolume()    { return clamp(loadInt("audio.sfx", 85), 0, 100); }
    public static boolean musicEnabled() { return loadBoolean("audio.music.enabled", true); }
    public static boolean sfxEnabled() { return loadBoolean("audio.sfx.enabled", true); }
    public static boolean screenShake() { return loadBoolean("display.screenShake", true); }
    public static boolean shadows() { return loadBoolean("display.shadows", true); }
    public static boolean particles() { return loadBoolean("display.particles", true); }
    public static boolean showDamageNumbers() { return loadBoolean("game.damageNumbers", true); }
    public static boolean showEnemyHealthBars() { return loadBoolean("game.enemyHealthBars", true); }
    public static boolean showMinimap() { return loadBoolean("game.minimap", true); }
    public static boolean mouseZoom() { return loadBoolean("controls.mouseZoom", true); }
    public static float defaultZoom() {
        return Math.max(0.5f, Math.min(2.0f, loadFloat("zoom.default", 1.0f)));
    }

    public static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
}
