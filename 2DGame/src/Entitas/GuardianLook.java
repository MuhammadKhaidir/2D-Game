package Entitas;

import java.awt.image.BufferedImage;

/**
 * Tampilan Guardian = sprite pasukan perang ({@link WarLook}): swordsman, shield man, mage. Biru = penjaga, merah = musuh.
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan (sama dengan indeks DIRS di Guardian).
 */
final class GuardianLook {

    private static final GuardianLook[][] CACHE = new GuardianLook[3][2];

    final BufferedImage[][] walk, idle = new BufferedImage[4][1], dead;
    final BufferedImage[][][] attack, swordFx;

    private GuardianLook(WarLook w) {
        walk = w.walk;
        attack = w.attack;
        swordFx = w.swordFx;      // cuma swordsman yang punya; lainnya null
        dead = w.dead;
        for (int d = 0; d < 4; d++) idle[d][0] = w.idle[d];
    }

    static synchronized GuardianLook of(int role, boolean hostile) {
        int s = hostile ? 1 : 0;
        if (CACHE[role][s] == null) CACHE[role][s] = new GuardianLook(WarLook.get(role, hostile));
        return CACHE[role][s];
    }

    /** Swordsman biru / merah (dipakai arena untuk Panglima dan wujud Guardian di MobForm). */
    static GuardianLook get() { return of(WarLook.SWORDSMAN, false); }

    static GuardianLook getHostile() { return of(WarLook.SWORDSMAN, true); }
}
