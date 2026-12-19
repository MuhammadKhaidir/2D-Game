package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import Object.Weapon;

/** Combo dua tebasan Nyx: frame dan arah mengikuti animasi serangan player. */
final class NyxAttack {

    private static final int FRAME_TICKS = 5;
    private static final int STATE_TICKS = 19;
    private static final int TOTAL_TICKS = STATE_TICKS * 2;

    private boolean active;
    private boolean firstHit, secondHit;
    private int tick;
    private String dir = "down";

    void start(String direction) {
        dir = direction == null ? "down" : direction;
        tick = 0;
        firstHit = false;
        secondHit = false;
        active = true;
    }

    boolean active() { return active; }

    /** Tick combat; mengembalikan jumlah hit yang jatuh pada tick ini. */
    int update() {
        if (!active) return 0;
        tick++;
        int hits = 0;
        if (!firstHit && tick >= 10) { firstHit = true; hits++; }
        if (!secondHit && tick >= 29) { secondHit = true; hits++; }
        if (tick >= TOTAL_TICKS) active = false;
        return hits;
    }

    void cancel() {
        active = false;
        tick = 0;
        firstHit = false;
        secondHit = false;
    }

    /** Gambar frame serangan yang sesuai dengan tick combat saat ini. */
    boolean draw(Graphics2D g2, NyxLook look, int x, int y, int size) {
        if (!active) return false;
        int step = tick / STATE_TICKS;
        int state = step == 0 ? 1 : 4;
        int frame = Math.min(3, (tick % STATE_TICKS) / FRAME_TICKS);
        int d = "up".equals(dir) ? 1 : "left".equals(dir) ? 2 : "right".equals(dir) ? 3 : 0;

        BufferedImage body = (state == 1 ? look.attack1 : look.attack4)[d][frame];
        Gfx.Fx.sprite(g2, body, x, y, size, size);

        Weapon w = Nyx.sword();
        BufferedImage[][] set = state == 1
                ? new BufferedImage[][] { w.wpState1Down, w.wpState1Up, w.wpState1Left, w.wpState1Right }
                : new BufferedImage[][] { w.wpState4Down, w.wpState4Up, w.wpState4Left, w.wpState4Right };
        BufferedImage blade = set[d][frame];
        if (blade != null) g2.drawImage(blade, x, y, size, size, null);
        return true;
    }
}
