package Main;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/** Pengaturan yang diingat antar sesi permainan. Disimpan di saves/pengaturan.properties. */
public final class GameSettings {

    private static final File FILE = new File("saves/pengaturan.properties");
    private static final String GRAPHICS = "grafik";

    private GameSettings() {}

    /** Level grafik tersimpan (index di names), atau fallback kalau belum ada / filenya rusak. */
    public static int loadGraphics(String[] names, int fallback) {
        if (!FILE.isFile()) return fallback;
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(FILE)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            return fallback;
        }
        String saved = p.getProperty(GRAPHICS, "").trim();
        for (int i = 0; i < names.length; i++) {
            if (names[i].equalsIgnoreCase(saved)) return i;
        }
        return fallback;
    }

    public static void saveGraphics(String name) {
        Properties p = new Properties();
        p.setProperty(GRAPHICS, name);
        FILE.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(FILE)) {
            p.store(out, "Pengaturan Myrkwold");
        } catch (IOException e) {
            System.out.println("[GameSettings] Gagal menyimpan pengaturan: " + e.getMessage());
        }
    }
}
