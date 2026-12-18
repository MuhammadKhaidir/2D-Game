package SFX;

import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

import Entitas.Entity;
import Main.GamePanel;

/**
 * Suara monster dan transformasi (file di /SFX/monster dan /SFX/transform).
 *
 * - Tiap file dibaca sekali lalu Clip-nya dipakai ulang (maksimal 3 suara sama sekaligus).
 * - Suara monster makin pelan kalau jauh dari player, dan tidak dimainkan kalau terlalu jauh.
 * - Kalau ada nama_1.wav / nama_2.wav, dipilih acak biar tidak monoton.
 * - File yang tidak ada dilewati diam-diam. Ikut tombol SFX di menu.
 */
public final class Sfx {

    /** Apa yang sedang dilakukan monster; dipakai watch() untuk tahu kapan harus bersuara. */
    public enum Mood { GONE, CALM, HUNT, ATTACK, DYING }

    private static final float MONSTER_DB = -7f;      // volume dasar suara monster (besarin kalau kurang keras)
    private static final float IDLE_DB = -14f;        // gumaman pas monster santai
    private static final float TRANSFORM_DB = -3f;    // volume suara transformasi
    private static final int HEARING_RANGE = 620;     // pixel; lebih jauh dari ini tidak kedengaran
    private static final int HOWL_RANGE = 1300;       // lolongan terdengar dari jauh (serigala muncul di luar layar)
    private static final int VOICES = 3;
    private static final int MAX_OPEN = 24;           // batas total jalur audio (perangkat suara ada batasnya)
    private static final List<Clip> OPEN = new ArrayList<>();   // paling lama dipakai di depan

    private static final class Sound {
        AudioFormat format;
        byte[] data;
        final List<Clip> clips = new ArrayList<>();
        long lastPlayed;
        int next;
    }

    private static final class Memory {
        Mood mood;
        long nextIdle, lastAggro, lastAttack, lastHurt;
    }

    private static final Map<String, Sound> SOUNDS = new HashMap<>();
    private static final Map<Object, Memory> MEMORY = new WeakHashMap<>();
    private static final Random RANDOM = new Random();
    static Consumer<String> trace;   // buat debug: dipanggil tiap suara mau dimainkan

    private Sfx() { }

    // ============================================================= dipakai game

    /** Suara transformasi player, mis. "werewolf_in". */
    public static void transform(GamePanel gp, String name) {
        for (Map.Entry<String, Sound> entry : SOUNDS.entrySet()) {   // potong suara transformasi sebelumnya
            if (!entry.getKey().startsWith("transform/") || entry.getValue() == null) continue;
            for (Clip clip : entry.getValue().clips) {
                if (clip.isRunning()) clip.stop();
            }
        }
        if (muted(gp)) return;
        if (gp != null) {
            String key = "transform/" + name;
            if (exists(key + "_1")) key += RANDOM.nextBoolean() && exists(key + "_2") ? "_2" : "_1";
            if (trace != null) trace.accept(key);
            gp.playSE(key + ".wav", TRANSFORM_DB);
        }
    }

    /** Panggil sekali tiap update monster: bersuara saat mulai mengejar, menyerang, muncul, atau sesekali bergumam. */
    public static void watch(GamePanel gp, Entity e, String kind, Mood mood) {
        Memory m = memory(e);
        long now = System.currentTimeMillis();
        Mood before = m.mood;
        m.mood = mood;
        if (before == null) {   // pertama kali dilihat: jangan langsung ribut
            m.nextIdle = now + 3000 + RANDOM.nextInt(12000);
            return;
        }
        boolean angry = mood == Mood.HUNT || mood == Mood.ATTACK;
        boolean wasAngry = before == Mood.HUNT || before == Mood.ATTACK;
        if (before == Mood.GONE && mood != Mood.GONE) {
            howl(gp, e, kind);                                             // baru muncul (serigala malam)
        } else if (angry && !wasAngry && now - m.lastAggro > 7000) {
            if (near(gp, e, kind + "_aggro", MONSTER_DB)) m.lastAggro = now;
        } else if (mood == Mood.ATTACK && before != Mood.ATTACK && now - m.lastAttack > 450) {
            if (near(gp, e, kind + "_attack", MONSTER_DB)) m.lastAttack = now;
        }
        if (mood == Mood.CALM && now >= m.nextIdle) {
            if (kind.endsWith("wolf")) {   // serigala & werewolf: sesekali melolong, bukan menggeram
                m.nextIdle = now + 20000 + RANDOM.nextInt(25000);
                howl(gp, e, kind);
            } else {
                m.nextIdle = now + 10000 + RANDOM.nextInt(14000);
                near(gp, e, kind + "_idle", IDLE_DB);
            }
        }
    }

    /** Panggil setelah HP monster dikurangi. */
    public static void hit(GamePanel gp, Entity e, String kind, boolean dead) {
        Memory m = memory(e);
        long now = System.currentTimeMillis();
        if (dead) {
            if (m.mood != Mood.DYING) near(gp, e, kind + "_death", MONSTER_DB + 1);
            m.mood = Mood.DYING;
        } else if (now - m.lastHurt > 280) {
            if (near(gp, e, kind + "_hurt", MONSTER_DB)) m.lastHurt = now;
        }
    }

    // ================================================================== dalam

    private static Memory memory(Object key) {
        Memory m = MEMORY.get(key);
        if (m == null) MEMORY.put(key, m = new Memory());
        return m;
    }

    private static boolean muted(GamePanel gp) {
        return gp == null || (gp.mainMenu != null && !gp.mainMenu.sfxOn);
    }

    /** Mainkan dari posisi monster; false = tidak jadi (terlalu jauh / dimatikan / file tidak ada). */
    private static void howl(GamePanel gp, Entity e, String kind) {
        within(gp, e, kind + "_howl", MONSTER_DB, HOWL_RANGE);
    }

    private static boolean near(GamePanel gp, Entity e, String name, float baseDb) {
        return within(gp, e, name, baseDb, HEARING_RANGE);
    }

    private static boolean within(GamePanel gp, Entity e, String name, float baseDb, int range) {
        if (muted(gp) || gp.player == null || gp.gameState == GamePanel.GameState.INSIDE) return false;
        double distance = Math.hypot(e.x - gp.player.x, e.y - gp.player.y);
        if (distance > range) return false;
        String key = "monster/" + name;
        if (exists(key + "_1")) key += RANDOM.nextBoolean() && exists(key + "_2") ? "_2" : "_1";
        if (trace != null) trace.accept(key);
        gp.playSE(key + ".wav", baseDb - (float) (16 * distance / range));
        return true;
    }

    /** Tutup clip yang paling lama nganggur kalau sudah terlalu banyak yang terbuka. */
    private static void makeRoom() {
        for (Iterator<Clip> it = OPEN.iterator(); OPEN.size() >= MAX_OPEN && it.hasNext(); ) {
            Clip old = it.next();
            if (old.isRunning()) continue;
            it.remove();
            for (Sound s : SOUNDS.values()) {
                if (s != null) s.clips.remove(old);
            }
            old.close();
        }
    }

    private static boolean play(String name, float db) {
        String key = name;
        if (exists(name + "_1")) key = name + (RANDOM.nextBoolean() && exists(name + "_2") ? "_2" : "_1");
        Sound s = load(key);
        if (s == null) return false;
        long now = System.currentTimeMillis();
        if (now - s.lastPlayed < 110) return false;   // beberapa monster bersamaan: jangan menumpuk
        s.lastPlayed = now;
        if (trace != null) trace.accept(key);
        try {
            Clip clip = null;
            for (Clip c : s.clips) {
                if (!c.isRunning()) { clip = c; break; }
            }
            if (clip == null && s.clips.size() < VOICES) {
                makeRoom();
                clip = AudioSystem.getClip();
                clip.open(s.format, s.data, 0, s.data.length);
                s.clips.add(clip);
            }
            if (clip == null) {
                clip = s.clips.get(s.next++ % s.clips.size());
                clip.stop();
            }
            OPEN.remove(clip);   // pindah ke belakang antrean (baru saja dipakai)
            OPEN.add(clip);
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
            }
            clip.flush();
            clip.setFramePosition(0);
            clip.start();
        } catch (Exception ex) {
            // tidak ada perangkat audio: game tetap jalan tanpa suara
        }
        return true;
    }

    private static boolean exists(String key) {
        return load(key) != null;
    }

    private static Sound load(String key) {
        if (SOUNDS.containsKey(key)) return SOUNDS.get(key);
        Sound s = null;
        URL url = Sfx.class.getResource("/SFX/" + key + ".wav");
        if (url != null) {
            try (AudioInputStream in = AudioSystem.getAudioInputStream(url)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
                s = new Sound();
                s.format = in.getFormat();
                s.data = out.toByteArray();
            } catch (Exception ex) {
                System.err.println("[Sfx] Gagal load: " + key + " (" + ex.getMessage() + ")");
            }
        }
        SOUNDS.put(key, s);   // null juga disimpan supaya tidak dicari terus
        return s;
    }
}
