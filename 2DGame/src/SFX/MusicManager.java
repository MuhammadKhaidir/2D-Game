package SFX;

import javax.sound.sampled.*;
import java.io.IOException;
import java.net.URL;

public class MusicManager {
    /** Buka file + Clip bisa makan puluhan ms, jadi dikerjakan di thread sendiri supaya game nggak tersendat. */
    private final java.util.concurrent.ThreadPoolExecutor seQueue = new java.util.concurrent.ThreadPoolExecutor(
            1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(8),            // kalau antre kepanjangan, suara paling lama dibuang
            r -> { Thread t = new Thread(r, "suara-efek"); t.setDaemon(true); return t; },
            new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());

    private Clip clip;
    private FloatControl volumeControl;
    private float musicDb = -10.0f; // volume BGM terakhir (dari setVolume), dipakai ulang tiap ganti lagu
    private volatile String wantedGenerated = null; // id lagu hasil sintesis yang sedang diminta (null = tidak ada)

    public MusicManager() {
        BiomeMusic.preload(); // lagu gurun / terkutuk / kuil dirender di thread latar, supaya pergantian area tidak tersendat
    }

 // TAMBAHKAN METHOD INI DI DALAM MUSICMANAGER
    public void playSE(String fileName) {
        seQueue.execute(() -> playNow(fileName));
    }

    private void playNow(String fileName) {
        try {
            // Ambil resource langsung (JANGAN panggil stop() biar BGM gak mati)
            URL url = getClass().getResource("/SFX/" + fileName);
            if (url == null) {
                System.err.println("[MusicManager] File SE tidak ditemukan: " + fileName);
                return;
            }

            AudioInputStream ais = AudioSystem.getAudioInputStream(url);
            Clip seClip = AudioSystem.getClip(); // Menggunakan variabel lokal agar tidak menabrak Clip BGM
            seClip.open(ais);

            // Set volume khusus SE (opsional)
            if (seClip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gainControl = (FloatControl) seClip.getControl(FloatControl.Type.MASTER_GAIN);
                gainControl.setValue(-10.0f); // Turunin dikit biar gak budek
            }

            closeWhenDone(seClip); // tutup Clip setelah selesai supaya tidak bocor
            seClip.start(); // JALANKAN SEKALI SAJA (Jangan di-loop!)
            
        } catch (Exception e) {
            System.err.println("[MusicManager] Error muter SE: " + e.getMessage());
        }
    }
    public void playSE(String fileName, float volume) {
        seQueue.execute(() -> playNow(fileName, volume));
    }

    private void playNow(String fileName, float volume) {
        try {
            URL url = getClass().getResource("/SFX/" + fileName);
            if (url == null) {
                System.err.println("[MusicManager] File SE tidak ditemukan: " + fileName);
                return;
            }

            AudioInputStream ais = AudioSystem.getAudioInputStream(url);
            Clip seClip = AudioSystem.getClip(); 
            seClip.open(ais);

            if (seClip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gainControl = (FloatControl) seClip.getControl(FloatControl.Type.MASTER_GAIN);
                
                // Batasi input agar tidak melampaui batas minimum/maksimum Java API
                if (volume > 6.0f) volume = 6.0f;      // 6.0f adalah volume paling keras di Java
                if (volume < -80.0f) volume = -80.0f;  // -80.0f artinya mute total
                
                gainControl.setValue(volume); 
            }

            closeWhenDone(seClip); // tutup Clip setelah selesai supaya tidak bocor
            seClip.start(); 
            
        } catch (Exception e) {
            System.err.println("[MusicManager] Error muter SE: " + e.getMessage());
        }
    }

    public void play(String fileName) {
        if (fileName != null && fileName.startsWith(BiomeMusic.PREFIX)) {
            playGenerated(fileName);
            return;
        }
        try {
            stop(); // Stop dulu kalau ada yang lagi main

            URL url = getClass().getResource("/SFX/" + fileName);
            if (url == null) {
                System.err.println("[MusicManager] File tidak ditemukan: " + fileName);
                return;
            }

            AudioInputStream ais = AudioSystem.getAudioInputStream(url);
            clip = AudioSystem.getClip();
            clip.open(ais);

            // Set volume (opsional)
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                volumeControl = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                // volume terakhir yang diatur player (default -10 dB). Dulu selalu di-reset ke -10 tiap ganti lagu,
                // sekarang lagu ikut ganti tiap pindah area jadi slider volume ikut ke-reset kalau gak diingat.
                volumeControl.setValue(Math.max(volumeControl.getMinimum(), Math.min(volumeControl.getMaximum(), musicDb)));
            }

            // LOOP TERUS MENERUS
            clip.loop(Clip.LOOP_CONTINUOUSLY);
            clip.start();

        } catch (IllegalArgumentException e) {
            // Tidak ada perangkat audio: lewati musik, jangan sampai game ikut crash
            System.err.println("[MusicManager] Perangkat audio tidak tersedia, musik dilewati: " + fileName);
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException e) {
            e.printStackTrace();
        }
    }

    /**
     * Lagu hasil sintesis ({@link BiomeMusic}). Kalau belum selesai dirender, game tidak menunggu: lagu dimulai
     * begitu siap, asalkan lagu itu masih yang diminta (pemain belum pindah area lagi).
     */
    private void playGenerated(final String id) {
        stop();
        wantedGenerated = id;
        Thread t = new Thread(() -> {
            byte[] pcm = BiomeMusic.get(id);
            if (pcm == null) return;
            synchronized (MusicManager.this) {
                if (!id.equals(wantedGenerated)) return; // sudah ganti area / dihentikan selagi dirender
                try {
                    AudioFormat fmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, BiomeMusic.RATE, 16, 2, 4, BiomeMusic.RATE, false);
                    Clip c = AudioSystem.getClip();
                    c.open(fmt, pcm, 0, pcm.length);
                    clip = c;
                    if (c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                        volumeControl = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
                        volumeControl.setValue(Math.max(volumeControl.getMinimum(), Math.min(volumeControl.getMaximum(), musicDb)));
                    }
                    c.loop(Clip.LOOP_CONTINUOUSLY);
                    c.start();
                } catch (IllegalArgumentException | IllegalStateException e) {
                    System.err.println("[MusicManager] Perangkat audio tidak tersedia, musik dilewati: " + id);
                } catch (LineUnavailableException e) {
                    e.printStackTrace();
                }
            }
        }, "biome-music-play");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Setiap Clip menahan satu thread "Direct Clip" dan memori audio. Tanpa close(),
     * pemanggilan playSE() berulang (langkah Golem, pukulan, dll) menumpuk sampai memori habis.
     */
    private static void closeWhenDone(final Clip c) {
        c.addLineListener(new LineListener() {
            @Override
            public void update(LineEvent ev) {
                if (ev.getType() == LineEvent.Type.STOP) {
                    c.close();
                }
            }
        });
    }

    public synchronized void stop() {
        wantedGenerated = null;
        if (clip != null) {
            if (clip.isRunning()) clip.stop();
            clip.close();
        }
    }

    public void setVolume(float db) {
        // db: -80.0f (mute) sampai 6.0f (max)
        musicDb = db;
        if (volumeControl != null) {
            volumeControl.setValue(db);
        }
    }

    public boolean isPlaying() {
        return wantedGenerated != null || (clip != null && clip.isRunning());
    }
}