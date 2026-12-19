package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import Object.Weapon;

/**
 * Animasi serang Nyx, diambil dari serangan player: state 1 (tusuk) lalu state 4 (tebas dari atas), berurutan kayak combo player.
 *
 * Badan = frame serang badan polos player yang sudah didandani NyxLook (look.attack1 / look.attack4), pedang = frame serang
 * "Basic Sword" yang sama persis dipakai player. Ukuran dan posisi gambar sama kayak player pas nyerang (2 petak).
 * Waktu pakai hitungan tick player: 1 frame = 5 tick, 1 state = 19 tick (WINDUP 4 + HIT 5 + RECOVER 10), 40 tick = 1 detik.
 *
 * Arah: "down" / "up" / "left" / "right". Belum ada AI / damage / suara: cuma animasi.
 */
final class NyxAttack {

    /** true = Nyx nyerang sendiri tiap jeda (biar animasinya kelihatan selama belum ada AI). Ganti false kalau udah dipicu dari luar. */
    private static final boolean DEMO_LOOP = true;

    private static final long TICK_NS = 25_000_000L;   // 1 tick = 1/40 detik
    private static final int FRAME_TICKS = 5;          // sama kayak player: attackFrameIndex = attackTotalTimer / 5
    private static final int STATE_TICKS = 19;         // sama kayak player: WINDUP 4 + HIT 5 + RECOVER 10 (pegang senjata)
    private static final int PAUSE_TICKS = 60;         // jeda antar combo (demo)
    private static final int[] COMBO = { 1, 4 };       // urutan state serang player yang dipakai

    private long startNs = -1;
    private long endNs = System.nanoTime();
    private String dir = "down";

    /** Mulai combo serang menghadap dir. */
    void start(String dir) {
        this.dir = dir;
        this.startNs = System.nanoTime();
    }

    boolean active() {
        return startNs >= 0;
    }

    /** Gambar frame serang kalau lagi nyerang. Return true = sudah digambar (jangan gambar idle lagi). */
    boolean draw(Graphics2D g2, NyxLook look, int x, int y, int size) {
        long now = System.nanoTime();
        if (!active()) {
            if (!DEMO_LOOP || now - endNs < PAUSE_TICKS * TICK_NS) return false;
            start("down");
        }
        long tick = (now - startNs) / TICK_NS;
        int step = (int) (tick / STATE_TICKS);
        if (step >= COMBO.length) {
            startNs = -1;
            endNs = now;
            return false;
        }
        int state = COMBO[step];
        int frame = Math.min(3, (int) (tick % STATE_TICKS) / FRAME_TICKS);
        int d = dir.equals("up") ? 1 : dir.equals("left") ? 2 : dir.equals("right") ? 3 : 0;   // urutan sama kayak NyxLook

        BufferedImage body = (state == 1 ? look.attack1 : look.attack4)[d][frame];
        Gfx.Fx.sprite(g2, body, x, y, size, size);

        Weapon w = Nyx.sword();
        BufferedImage[][] set = state == 1
            ? new BufferedImage[][] { w.wpState1Down, w.wpState1Up, w.wpState1Left, w.wpState1Right }
            : new BufferedImage[][] { w.wpState4Down, w.wpState4Up, w.wpState4Left, w.wpState4Right };
        BufferedImage blade = set[d][frame];
        if (blade != null) g2.drawImage(blade, x, y, size, size, null);   // sama kayak player: di atas badan
        return true;
    }
}
