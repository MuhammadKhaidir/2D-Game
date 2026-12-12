package Entitas;

import java.awt.image.BufferedImage;

/**
 * Pintu kecil ke sprite Guardian dan Wizard buat arena perang ({@link World.WarArena}).
 * GuardianLook / WizardLook / RoyalWizardLook itu package-private, jadi arena (package World) lewat sini.
 * Semua frame dipakai bareng dengan entity aslinya (nggak ada gambar baru yang dibuat).
 *
 * Arah: 0 = bawah, 1 = atas, 2 = kiri, 3 = kanan (sama dengan semua Look).
 */
public final class WarSprites {

    public static final int KNIGHT_GOOD = 0;   // Guardian biru (Kerajaan Baik)
    public static final int KNIGHT_EVIL = 1;   // Guardian merah (Kerajaan Musuh)
    public static final int WIZARD_GOOD = 2;   // Royal Wizard (jubah biru)
    public static final int WIZARD_EVIL = 3;   // Wizard api (jubah ungu)

    public static final int WALK_FRAMES = 6;
    public static final int ATTACK_FRAMES = 4;
    public static final int DEAD_FRAMES = 3;

    private WarSprites() {}

    public static boolean isWizard(int kind) {
        return kind == WIZARD_GOOD || kind == WIZARD_EVIL;
    }

    public static BufferedImage walk(int kind, int dir, int frame) {
        int f = Math.floorMod(frame, WALK_FRAMES);
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().walk[dir][f];
            case KNIGHT_EVIL: return GuardianLook.getHostile().walk[dir][f];
            case WIZARD_GOOD: return RoyalWizardLook.get().walk[dir][f];
            default:          return WizardLook.get().walk[dir][f];
        }
    }

    public static BufferedImage idle(int kind, int dir) {
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().idle[dir][0];
            case KNIGHT_EVIL: return GuardianLook.getHostile().idle[dir][0];
            case WIZARD_GOOD: return RoyalWizardLook.get().idle[dir];
            default:          return WizardLook.get().idle[dir][0];
        }
    }

    /** Frame serang (ksatria: tusuk / tebas lewat style 0..1) atau frame cast (wizard, style diabaikan). frame 0..3. */
    public static BufferedImage attack(int kind, int dir, int style, int frame) {
        int f = Math.max(0, Math.min(ATTACK_FRAMES - 1, frame));
        int s = style & 1;
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().attack[dir][s][f];
            case KNIGHT_EVIL: return GuardianLook.getHostile().attack[dir][s][f];
            case WIZARD_GOOD: return RoyalWizardLook.get().cast[dir][f];
            default:          return WizardLook.get().cast[dir][f];
        }
    }

    /** Pedang + efek tebasan yang digambar di atas badan ksatria. Wizard: null. */
    public static BufferedImage blade(int kind, int dir, int style, int frame) {
        int f = Math.max(0, Math.min(ATTACK_FRAMES - 1, frame));
        int s = style & 1;
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().swordFx[dir][s][f];
            case KNIGHT_EVIL: return GuardianLook.getHostile().swordFx[dir][s][f];
            default:          return null;
        }
    }

    /** Frame mati wizard (frame 0..2). Ksatria nggak punya frame mati: dikembalikan frame diam (arena memutarnya sendiri). */
    public static BufferedImage dead(int kind, int dir, int frame) {
        int f = Math.max(0, Math.min(DEAD_FRAMES - 1, frame));
        switch (kind) {
            case WIZARD_GOOD: return RoyalWizardLook.get().dead[dir][f];
            case WIZARD_EVIL: return WizardLook.get().dead[dir][f];
            default:          return idle(kind, dir);
        }
    }

    /** Versi putih frame (kilat kena pukul), sama kayak yang dipakai Guardian / Wizard. */
    public static BufferedImage white(BufferedImage img) {
        return HitFlash.whiteVersion(img);
    }
}
