package SFX;

import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;

/**
 * Suara kuda, pakai file yang sudah ada di SFX:
 * - neigh.wav  : ringkik sekali tiap naik dan tiap turun kuda ({@link #neigh()}).
 * - gallop.wav : suara lari (Shift), diulang selama kuda lari ({@link #gallop(boolean)}).
 * Kerja Clip ada di thread latar supaya game tidak tersendat. Kalau gallop() berhenti dipanggil (dialog, menu, pause)
 * suara larinya mengecil sendiri lalu mati.
 */
public final class HorseSfx {

    // ===== VOLUME (dB; 0 = penuh, makin kecil makin pelan). Kurang keras atau kekencangan? Ubah angkanya di sini. =====
    private static final float GALLOP_DB = -5f;
    private static volatile boolean enabled = true;
    private static volatile float volumeOffsetDb = 0f;

    public static void configure(boolean on, float offsetDb) {
        enabled = on;
        volumeOffsetDb = offsetDb;
        if (!on) {
            wantGallop = false;
            deadline = System.nanoTime();
            ScheduledExecutorService p = pool;
            if (p != null) p.execute(() -> {
                try {
                    if (clip != null && clip.isRunning()) clip.stop();
                    running = false;
                    db = SILENT;
                } catch (Exception ignored) { }
            });
        } else if (wantGallop) {
            gallop(true);
        }
    }

    private static float gallopDb() {
        return Math.max(-80f, Math.min(6f, GALLOP_DB + volumeOffsetDb));
    }
    private static final float NEIGH_DB = -3f;
    private static final float NEIGH_BOOST_DB = 9f;          // neigh.wav aslinya pelan, dikeraskan lewat datanya
    // ===== Titik ulang gallop.wav (detik): 13 siklus lari utuh biar sambungannya nggak ada jeda. Kalau file diganti, isi 0 dan 0. =====
    private static final double LOOP_FROM = 0.54, LOOP_TO = 7.195;
    private static final int LOOP_CYCLES = 13;               // jumlah siklus lari di dalam titik ulang di atas
    /** Lama satu siklus lari di gallop.wav (detik, ~0,51). Horse memakainya supaya animasi lari secepat suaranya. */
    public static final double GALLOP_CYCLE_SEC = LOOP_TO > LOOP_FROM ? (LOOP_TO - LOOP_FROM) / LOOP_CYCLES : 0.6;

    private static final float SILENT = -80f, FADE_DB_PER_TICK = 14f;   // mati dalam ~0,15 detik
    private static final long TICK_MS = 25, KEEPALIVE_NS = 220_000_000L;

    private static final class Pcm {
        final AudioFormat format;
        final byte[] data;
        Pcm(AudioFormat format, byte[] data) { this.format = format; this.data = data; }
    }

    private static volatile boolean wantGallop;
    private static volatile long deadline;
    private static ScheduledExecutorService pool;
    private static Pcm neighPcm;
    private static boolean neighTried;

    // suara lari (dipakai thread latar saja)
    private static Clip clip;
    private static FloatControl gain;
    private static int loopFrom;
    private static float db = SILENT;
    private static boolean running, failed;

    private HorseSfx() { }

    // ============================================================= dipakai Horse

    /** Panggil tiap tick: true = kuda lagi lari (suara lari nyala), false = berhenti. */
    public static void gallop(boolean on) {
        wantGallop = on && enabled;
        if (on) {
            deadline = System.nanoTime() + KEEPALIVE_NS;
            pool();
        }
    }

    /** Ringkik sekali (naik / turun kuda). */
    public static void neigh() {
        pool().execute(() -> {
            try {
                if (!neighTried) {
                    neighTried = true;
                    neighPcm = loadFile("/SFX/neigh.wav", NEIGH_BOOST_DB);
                }
                if (!enabled || neighPcm == null) return;
                Clip c = AudioSystem.getClip();
                c.open(neighPcm.format, neighPcm.data, 0, neighPcm.data.length);
                if (c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl g = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
                    g.setValue(Math.max(g.getMinimum(), Math.min(g.getMaximum(), NEIGH_DB)));
                }
                c.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) c.close(); });
                c.start();
            } catch (Exception e) {
                // tidak ada perangkat audio: game tetap jalan tanpa suara
            }
        });
    }

    // ================================================================== dalam

    private static synchronized ScheduledExecutorService pool() {
        if (pool == null) {
            pool = Executors.newScheduledThreadPool(2, r -> {
                Thread t = new Thread(r, "suara-kuda");
                t.setDaemon(true);
                return t;
            });
            pool.scheduleAtFixedRate(HorseSfx::tick, TICK_MS, TICK_MS, TimeUnit.MILLISECONDS);
        }
        return pool;
    }

    private static void tick() {
        try {
            if (failed) return;
            boolean on = enabled && wantGallop && System.nanoTime() - deadline < 0;   // panggilan berhenti = diam
            if (!running) {
                if (on) start();
                return;
            }
            db = on ? gallopDb() : Math.max(SILENT, db - FADE_DB_PER_TICK);  // naik langsung, turun pelan
            apply();
            if (!on && db <= SILENT) {
                clip.stop();
                running = false;
            }
        } catch (Throwable t) {
            failed = true;   // tidak ada perangkat audio / file rusak: jangan dicoba terus
            System.err.println("[HorseSfx] suara lari dimatikan: " + t);
        }
    }

    private static void start() throws Exception {
        if (clip == null) {
            Pcm p = loadFile("/SFX/gallop.wav", 0f);
            if (p == null) throw new IllegalStateException("gallop.wav tidak ketemu");
            int frames = p.data.length / p.format.getFrameSize();
            int from = (int) Math.round(LOOP_FROM * p.format.getSampleRate());
            int to = (int) Math.round(LOOP_TO * p.format.getSampleRate());
            if (!(from >= 0 && to > from && to < frames)) { from = 0; to = -1; }   // titik ulang tidak cocok: putar utuh
            clip = AudioSystem.getClip();
            clip.open(p.format, p.data, 0, p.data.length);
            clip.setLoopPoints(from, to);
            loopFrom = from;
            gain = clip.isControlSupported(FloatControl.Type.MASTER_GAIN)
                    ? (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN) : null;
        }
        db = gallopDb();
        apply();
        clip.setFramePosition(loopFrom);
        clip.loop(Clip.LOOP_CONTINUOUSLY);
        running = true;
    }

    private static void apply() {
        if (gain != null) gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
    }

    /** Baca WAV apa pun (8 / 16 / 24-bit, mono / stereo) jadi PCM 16-bit supaya pasti bisa diputar; boostDb > 0 = dikeraskan. */
    private static Pcm loadFile(String path, float boostDb) {
        URL url = HorseSfx.class.getResource(path);
        if (url == null) {
            System.err.println("[HorseSfx] File tidak ditemukan: " + path);
            return null;
        }
        try (AudioInputStream src = AudioSystem.getAudioInputStream(url)) {
            AudioFormat sf = src.getFormat();
            AudioFormat pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sf.getSampleRate(), 16,
                    sf.getChannels(), sf.getChannels() * 2, sf.getSampleRate(), false);
            try (AudioInputStream in = AudioSystem.getAudioInputStream(pcm, src)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
                byte[] data = out.toByteArray();
                if (boostDb > 0f) SoundManager.boostPcm16(data, boostDb);
                return new Pcm(pcm, data);
            }
        } catch (Exception e) {
            System.err.println("[HorseSfx] Gagal load " + path + ": " + e);
            return null;
        }
    }
}
