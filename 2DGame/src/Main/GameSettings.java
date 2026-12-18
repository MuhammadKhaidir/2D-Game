package Main;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Pengaturan lintas sesi. Semua key disimpan bersama agar update satu opsi tidak menghapus opsi lain.
 *
 * Semua nilai disimpan di memori (dibaca dari disk sekali saja). Getter dipanggil puluhan kali per frame
 * (bayangan, partikel, health bar tiap musuh, minimap, ...), jadi TIDAK boleh menyentuh disk.
 * Penulisan ke disk ditunda dan digabung di thread latar, jadi menggeser slider tidak menulis file per event mouse.
 */
public final class GameSettings {
    private static final File FILE = new File("saves/pengaturan.properties");
    private static final long FLUSH_DELAY_MS = 400;
    private static final Object LOCK = new Object();

    /** Snapshot tak-berubah: dibaca tanpa lock oleh game loop, diganti utuh (copy-on-write) saat ada perubahan. */
    private static volatile Map<String, String> values = load();

    // Nilai panas yang dipakai tiap frame: sudah berupa primitif, tidak ada parsing / lookup.
    private static volatile boolean shadows, particles, screenShake, damageNumbers, enemyHealthBars, minimap, mouseZoom;
    private static volatile boolean musicEnabled, sfxEnabled;
    private static volatile int masterVolume, musicVolume, sfxVolume;
    private static volatile float defaultZoom;

    private static ScheduledExecutorService writer;
    private static boolean flushScheduled = false;

    static {
        refreshHot();
        Runtime.getRuntime().addShutdownHook(new Thread(GameSettings::flushNow, "GameSettings-flush"));
    }

    private GameSettings() {}

    // ================================================================ disk

    private static Map<String, String> load() {
        Map<String, String> m = new HashMap<>();
        if (!FILE.isFile()) return m;
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(FILE)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[GameSettings] Gagal membaca pengaturan: " + e.getMessage());
        }
        for (String k : p.stringPropertyNames()) m.put(k, p.getProperty(k));
        return m;
    }

    /** Jadwalkan penulisan; perubahan beruntun (drag slider) digabung jadi satu tulisan. */
    private static void scheduleFlush() {
        synchronized (LOCK) {
            if (flushScheduled) return;
            flushScheduled = true;
            if (writer == null) {
                writer = Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread t = new Thread(r, "GameSettings-writer");
                    t.setDaemon(true);
                    return t;
                });
            }
            writer.schedule(GameSettings::flushNow, FLUSH_DELAY_MS, TimeUnit.MILLISECONDS);
        }
    }

    private static void flushNow() {
        Map<String, String> snapshot;
        synchronized (LOCK) {
            flushScheduled = false;
            snapshot = values;
        }
        Properties p = new Properties();
        p.putAll(snapshot);
        File parent = FILE.getAbsoluteFile().getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(FILE.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            p.store(out, "Pengaturan Myrkwold");
        } catch (IOException e) {
            System.err.println("[GameSettings] Gagal menyimpan pengaturan: " + e.getMessage());
            return;
        }
        try {
            Files.move(tmp.toPath(), FILE.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            try {
                Files.copy(tmp.toPath(), FILE.toPath(), StandardCopyOption.REPLACE_EXISTING);
                tmp.delete();
            } catch (IOException e2) {
                System.err.println("[GameSettings] Gagal menyimpan pengaturan: " + e2.getMessage());
            }
        }
    }

    // ============================================================= generik

    public static String loadString(String key, String fallback) {
        String v = values.get(key);
        return v == null ? fallback.trim() : v.trim();
    }

    public static void saveString(String key, String value) {
        boolean changed;
        synchronized (LOCK) {
            Map<String, String> next = new HashMap<>(values);
            if (value == null || value.trim().isEmpty()) changed = next.remove(key) != null;
            else {
                String old = next.put(key, value.trim());
                changed = !value.trim().equals(old);
            }
            if (!changed) return;   // nilai sama: tidak perlu menulis ulang
            values = next;
            refreshHot();
        }
        scheduleFlush();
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

    // ============================================================ jalur panas

    private static void refreshHot() {
        shadows = loadBoolean("display.shadows", true);
        particles = loadBoolean("display.particles", true);
        screenShake = loadBoolean("display.screenShake", true);
        damageNumbers = loadBoolean("game.damageNumbers", true);
        enemyHealthBars = loadBoolean("game.enemyHealthBars", true);
        minimap = loadBoolean("game.minimap", true);
        mouseZoom = loadBoolean("controls.mouseZoom", true);
        musicEnabled = loadBoolean("audio.music.enabled", true);
        sfxEnabled = loadBoolean("audio.sfx.enabled", true);
        masterVolume = clamp(loadInt("audio.master", 100), 0, 100);
        musicVolume = clamp(loadInt("audio.music", 75), 0, 100);
        sfxVolume = clamp(loadInt("audio.sfx", 85), 0, 100);
        defaultZoom = Math.max(0.5f, Math.min(2.0f, loadFloat("zoom.default", 1.0f)));
    }

    public static int masterVolume() { return masterVolume; }
    public static int musicVolume()  { return musicVolume; }
    public static int sfxVolume()    { return sfxVolume; }
    public static boolean musicEnabled() { return musicEnabled; }
    public static boolean sfxEnabled() { return sfxEnabled; }
    public static boolean screenShake() { return screenShake; }
    public static boolean shadows() { return shadows; }
    public static boolean particles() { return particles; }
    public static boolean showDamageNumbers() { return damageNumbers; }
    public static boolean showEnemyHealthBars() { return enemyHealthBars; }
    public static boolean showMinimap() { return minimap; }
    public static boolean mouseZoom() { return mouseZoom; }
    public static float defaultZoom() { return defaultZoom; }

    public static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
}
