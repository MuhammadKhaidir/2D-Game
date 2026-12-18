package SFX;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.sound.sampled.*;

import Main.GameSettings;

/** BGM + SFX terpusat. Semua clip SFX aktif bisa dihentikan saat mute dan gain slider diterapkan live. */
public class MusicManager {
    private final java.util.concurrent.ThreadPoolExecutor seQueue = new java.util.concurrent.ThreadPoolExecutor(
            1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(24),
            r -> { Thread t = new Thread(r, "suara-efek"); t.setDaemon(true); return t; },
            new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());

    private Clip clip;
    private FloatControl volumeControl;
    private String currentTrack;
    private volatile String wantedGenerated = null;
    private volatile int masterPercent = GameSettings.masterVolume();
    private volatile int musicPercent = GameSettings.musicVolume();
    private volatile int sfxPercent = GameSettings.sfxVolume();
    private volatile boolean musicEnabled = GameSettings.musicEnabled();
    private volatile boolean sfxEnabled = GameSettings.sfxEnabled();
    private volatile String customMusicPath = GameSettings.loadString("audio.customMusic", "");
    private final Map<Clip, Float> activeSE = new IdentityHashMap<>();

    public MusicManager() { BiomeMusic.preload(); }

    private static float percentDb(int percent) {
        if (percent <= 0) return -80f;
        return (float) (20.0 * Math.log10(percent / 100.0));
    }

    private float masterDb() { return percentDb(masterPercent); }
    private float musicGainDb() { return Math.max(-80f, -10f + masterDb() + percentDb(musicPercent) - percentDb(75)); }
    private float sfxGainDb(float baseDb) {
        if (!sfxEnabled || sfxPercent <= 0 || masterPercent <= 0) return -80f;
        return Math.max(-80f, Math.min(6f, baseDb + masterDb() + percentDb(sfxPercent) - percentDb(85)));
    }

    public synchronized void setMasterVolume(int percent) {
        masterPercent = GameSettings.clamp(percent, 0, 100);
        GameSettings.saveInt("audio.master", masterPercent);
        applyMusicVolume();
        applySEVolumes();
        if (masterPercent == 0) {
            stop();
            stopAllSE();
        }
    }
    public synchronized void setMusicVolume(int percent) {
        musicPercent = GameSettings.clamp(percent, 0, 100);
        GameSettings.saveInt("audio.music", musicPercent);
        applyMusicVolume();
        if (musicPercent == 0) stop();
    }
    public synchronized void setSfxVolume(int percent) {
        sfxPercent = GameSettings.clamp(percent, 0, 100);
        GameSettings.saveInt("audio.sfx", sfxPercent);
        if (sfxPercent == 0) stopAllSE();
        else applySEVolumes();
    }
    public synchronized void setMusicEnabled(boolean enabled) {
        musicEnabled = enabled;
        GameSettings.saveBoolean("audio.music.enabled", enabled);
        if (!enabled) stop();
    }
    public synchronized void setSfxEnabled(boolean enabled) {
        sfxEnabled = enabled;
        GameSettings.saveBoolean("audio.sfx.enabled", enabled);
        if (!enabled) stopAllSE();
    }
    public boolean isMusicEnabled() { return musicEnabled && masterPercent > 0 && musicPercent > 0; }
    public boolean isSfxEnabled() { return sfxEnabled && masterPercent > 0 && sfxPercent > 0; }

    public synchronized void setCustomMusicPath(String path) {
        customMusicPath = path == null || path.trim().isEmpty() ? "" : new File(path).getPath();
        GameSettings.saveString("audio.customMusic", customMusicPath);
        stop();
        currentTrack = null;
    }
    public String customMusicPath() { return customMusicPath == null || customMusicPath.isEmpty() ? null : customMusicPath; }
    public String customMusicName() {
        String path = customMusicPath();
        return path == null ? null : new File(path).getName();
    }

    public void playSE(String fileName) { playSE(fileName, -10.0f); }
    public void playSE(String fileName, float baseDb) {
        if (!isSfxEnabled() || fileName == null) return;
        try {
            seQueue.execute(() -> playNow(fileName, baseDb));
        } catch (java.util.concurrent.RejectedExecutionException ignored) { }
    }

    private void playNow(String fileName, float baseDb) {
        if (!isSfxEnabled()) return; // cek lagi di thread worker: queue lama tidak boleh bunyi setelah mute
        Clip seClip = null;
        try {
            URL url = getClass().getResource("/SFX/" + fileName);
            if (url == null) {
                System.err.println("[MusicManager] File SE tidak ditemukan: " + fileName);
                return;
            }
            try (AudioInputStream ais = AudioSystem.getAudioInputStream(url)) {
                seClip = AudioSystem.getClip();
                seClip.open(ais);
            }
            synchronized (activeSE) {
                if (!isSfxEnabled()) { seClip.close(); return; }
                applyGain(seClip, sfxGainDb(baseDb));
                final Clip tracked = seClip;
                activeSE.put(tracked, baseDb);
                tracked.addLineListener(ev -> {
                    if (ev.getType() == LineEvent.Type.STOP) {
                        synchronized (activeSE) { activeSE.remove(tracked); }
                        tracked.close();
                    }
                });
                tracked.start();
            }
        } catch (Exception e) {
            if (seClip != null) try { seClip.close(); } catch (Exception ignored) { }
            System.err.println("[MusicManager] Error memutar SE " + fileName + ": " + e.getMessage());
        }
    }

    private static void applyGain(Clip c, float db) {
        if (c != null && c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl g = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
            g.setValue(Math.max(g.getMinimum(), Math.min(g.getMaximum(), db)));
        }
    }

    private void applySEVolumes() {
        synchronized (activeSE) {
            for (Map.Entry<Clip, Float> e : activeSE.entrySet()) {
                if (e.getKey().isOpen()) applyGain(e.getKey(), sfxGainDb(e.getValue()));
            }
        }
    }

    public void stopAllSE() {
        seQueue.getQueue().clear();
        synchronized (activeSE) {
            for (Clip c : new ArrayList<>(activeSE.keySet())) {
                try { if (c.isRunning()) c.stop(); c.close(); } catch (Exception ignored) { }
            }
            activeSE.clear();
        }
    }

    public synchronized void play(String fileName) {
        if (!isMusicEnabled() || fileName == null) { stop(); return; }
        String custom = customMusicPath();
        String chosen = custom != null ? custom : fileName;
        if (chosen.equals(currentTrack) && isPlaying()) return;
        stop();

        if (custom == null && chosen.startsWith(BiomeMusic.PREFIX)) {
            playGenerated(chosen);
            currentTrack = chosen;
            return;
        }
        try {
            AudioInputStream ais;
            File external = custom == null ? new File(chosen) : new File(custom);
            if (external.isFile()) ais = AudioSystem.getAudioInputStream(external);
            else {
                URL url = getClass().getResource("/SFX/" + chosen);
                if (url == null) {
                    System.err.println("[MusicManager] File musik tidak ditemukan: " + chosen);
                    return;
                }
                ais = AudioSystem.getAudioInputStream(url);
            }
            try (AudioInputStream in = ais) {
                clip = AudioSystem.getClip();
                clip.open(in);
            }
            volumeControl = clip.isControlSupported(FloatControl.Type.MASTER_GAIN)
                    ? (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN) : null;
            applyMusicVolume();
            clip.loop(Clip.LOOP_CONTINUOUSLY);
            clip.start();
            currentTrack = chosen;
        } catch (IllegalArgumentException e) {
            System.err.println("[MusicManager] Perangkat audio tidak tersedia: " + e.getMessage());
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException e) {
            System.err.println("[MusicManager] Gagal memuat musik " + chosen + ": " + e.getMessage());
        }
    }

    private synchronized void playGenerated(final String id) {
        wantedGenerated = id;
        Thread t = new Thread(() -> {
            byte[] pcm = BiomeMusic.get(id);
            if (pcm == null) return;
            synchronized (MusicManager.this) {
                if (!id.equals(wantedGenerated) || !isMusicEnabled()) return;
                try {
                    AudioFormat fmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,
                            BiomeMusic.RATE, 16, 2, 4, BiomeMusic.RATE, false);
                    Clip c = AudioSystem.getClip();
                    c.open(fmt, pcm, 0, pcm.length);
                    clip = c;
                    volumeControl = c.isControlSupported(FloatControl.Type.MASTER_GAIN)
                            ? (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN) : null;
                    applyMusicVolume();
                    c.loop(Clip.LOOP_CONTINUOUSLY);
                    c.start();
                } catch (Exception e) {
                    System.err.println("[MusicManager] Gagal memutar musik sintetis: " + e.getMessage());
                }
            }
        }, "biome-music-play");
        t.setDaemon(true);
        t.start();
    }

    private void applyMusicVolume() {
        if (!isMusicEnabled()) {
            if (clip != null && clip.isRunning()) clip.stop();
            return;
        }
        if (volumeControl != null) {
            volumeControl.setValue(Math.max(volumeControl.getMinimum(), Math.min(volumeControl.getMaximum(), musicGainDb())));
        }
    }

    public synchronized void stop() {
        wantedGenerated = null;
        currentTrack = null;
        if (clip != null) {
            try { if (clip.isRunning()) clip.stop(); clip.close(); } catch (Exception ignored) { }
        }
        clip = null;
        volumeControl = null;
    }

    public boolean isPlaying() { return wantedGenerated != null || (clip != null && clip.isRunning()); }
}
