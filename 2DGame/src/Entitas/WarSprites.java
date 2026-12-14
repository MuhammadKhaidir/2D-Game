package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Pintu kecil ke sprite Guardian, Wizard, dan Juggernaut buat arena perang ({@link World.WarArena}).
 * GuardianLook / WizardLook / RoyalWizardLook / JuggernautLook itu package-private, jadi arena (package World) lewat sini.
 * Semua frame dipakai bareng dengan entity aslinya (nggak ada gambar baru yang dibuat).
 *
 * Arah: 0 = bawah, 1 = atas, 2 = kiri, 3 = kanan (sama dengan semua Look).
 */
public final class WarSprites {

    public static final int KNIGHT_GOOD = 0;   // Guardian biru (Kerajaan Baik)
    public static final int KNIGHT_EVIL = 1;   // Guardian merah (Kerajaan Musuh)
    public static final int WIZARD_GOOD = 2;   // Royal Wizard (jubah biru)
    public static final int WIZARD_EVIL = 3;   // Wizard api (jubah ungu)
    public static final int JUGGERNAUT = 4;    // Juggernaut (jagoan Kerajaan Baik): zirah baja + kapak, animasi pukul dari JuggernautLook
    public static final int PANGLIMA = 5;      // Panglima Merah (jagoan Kerajaan Musuh): Guardian merah yang lebih besar

    public static final int WALK_FRAMES = 6;
    public static final int ATTACK_FRAMES = 4;
    public static final int JUGGERNAUT_ATTACK_FRAMES = JuggernautLook.PUNCH_FRAMES;   // 8 (ayunan kapak)
    public static final int DEAD_FRAMES = 3;

    private WarSprites() {}

    public static boolean isWizard(int kind) {
        return kind == WIZARD_GOOD || kind == WIZARD_EVIL;
    }

    public static boolean isHero(int kind) {
        return kind == JUGGERNAUT || kind == PANGLIMA;
    }

    /** Jumlah frame serang: Juggernaut 8 (ayunan kapak), sisanya 4. */
    public static int attackFrames(int kind) {
        return kind == JUGGERNAUT ? JUGGERNAUT_ATTACK_FRAMES : ATTACK_FRAMES;
    }

    public static BufferedImage walk(int kind, int dir, int frame) {
        int f = Math.floorMod(frame, WALK_FRAMES);
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().walk[dir][f];
            case KNIGHT_EVIL:
            case PANGLIMA:    return GuardianLook.getHostile().walk[dir][f];
            case JUGGERNAUT:  return JuggernautLook.get().walk[dir][f];
            case WIZARD_GOOD: return RoyalWizardLook.get().walk[dir][f];
            default:          return WizardLook.get().walk[dir][f];
        }
    }

    /** Di arena Juggernaut selalu menyerbu, jadi geraknya pakai frame lari. */
    public static BufferedImage juggernautRun(int dir, int frame) {
        return JuggernautLook.get().run[dir][Math.floorMod(frame, JuggernautLook.RUN_FRAMES)];
    }

    public static BufferedImage idle(int kind, int dir) {
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().idle[dir][0];
            case KNIGHT_EVIL:
            case PANGLIMA:    return GuardianLook.getHostile().idle[dir][0];
            case JUGGERNAUT:  return JuggernautLook.get().idle[dir];
            case WIZARD_GOOD: return RoyalWizardLook.get().idle[dir];
            default:          return WizardLook.get().idle[dir][0];
        }
    }

    /** Frame serang (ksatria: tusuk / tebas lewat style 0..1) atau frame cast (wizard, style diabaikan). frame 0..3 (Juggernaut 0..7). */
    public static BufferedImage attack(int kind, int dir, int style, int frame) {
        int f = Math.max(0, Math.min(attackFrames(kind) - 1, frame));
        int s = style & 1;
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().attack[dir][s][f];
            case KNIGHT_EVIL:
            case PANGLIMA:    return GuardianLook.getHostile().attack[dir][s][f];
            case JUGGERNAUT:  return JuggernautLook.get().punch[dir][f];
            case WIZARD_GOOD: return RoyalWizardLook.get().cast[dir][f];
            default:          return WizardLook.get().cast[dir][f];
        }
    }

    /** Pedang + efek tebasan yang digambar di atas badan ksatria / Panglima. Wizard dan Juggernaut (kapaknya sudah menyatu di frame): null. */
    public static BufferedImage blade(int kind, int dir, int style, int frame) {
        int f = Math.max(0, Math.min(ATTACK_FRAMES - 1, frame));
        int s = style & 1;
        switch (kind) {
            case KNIGHT_GOOD: return GuardianLook.get().swordFx[dir][s][f];
            case KNIGHT_EVIL:
            case PANGLIMA:    return GuardianLook.getHostile().swordFx[dir][s][f];
            default:          return null;
        }
    }

    /** Frame lompat Juggernaut: 0 = jongkok (ancang-ancang / habis mendarat), 1 = di udara. Selain Juggernaut: frame diam. */
    public static BufferedImage jump(int kind, int dir, int frame) {
        if (kind != JUGGERNAUT) return idle(kind, dir);
        return JuggernautLook.get().jump[dir][frame & 1];
    }

    /** Mata Juggernaut waktu HP tipis: mode 1 = merah (HP < 50%), mode 2 = berapi (HP < 20%), 0 = biasa. */
    public static BufferedImage juggernautEyes(BufferedImage img, int mode, int phase) {
        return JuggernautLook.get().withEyeMode(img, mode, phase);
    }

    /** Kapak Juggernaut yang sama dengan yang dilempar di dunia (sudah dipotong rapat, titik putar = tengah gambar). */
    public static BufferedImage axe() {
        return JuggernautAxe.sprite();
    }

    /** Efek hantaman lompat Juggernaut (retakan tanah, gelombang kejut, debu, batu). Pintu ke JuggernautImpactFx yang package-private. */
    public static final class Impact {
        private final JuggernautImpactFx fx = new JuggernautImpactFx();

        public void start(int x, int y) { fx.start(x, y); }
        public void tick() { fx.tick(); }
        public boolean active() { return fx.active(); }
        public int x() { return fx.worldX; }
        public int y() { return fx.worldY; }
        /** Lapisan tanah: digambar sebelum semua karakter. (cx, cy) = titik mendarat di layar. */
        public void drawGround(Graphics2D g2, int cx, int cy, int ts, double radiusTiles) { fx.drawGround(g2, cx, cy, ts, radiusTiles); }
        /** Lapisan udara: digambar setelah karakter. */
        public void drawAir(Graphics2D g2, int cx, int cy, int ts) { fx.drawAir(g2, cx, cy, ts); }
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
