package Entitas;

import Main.GamePanel;
import bahan.RoyalCastle;

/**
 * Latihan tanding harian: jam 10:00 - 11:59 Juggernaut dan Nyx jalan ke ring tanding Istana Kerajaan lalu bertarung
 * habis-habisan. Cuma skill ulti yang dipakai terus-menerus (Juggernaut: loncat + lempar kapak, Nyx: Shadow Strike),
 * serangan biasa jarang sekali. Namanya juga latihan: damage ke satu sama lain dimatikan, jadi HP nggak berubah, nggak
 * ada angka damage, dan nggak ada yang bisa mati.
 *
 * Syarat mulai: keduanya hidup dan nggak lagi ikut player (yang baru dipulangkan dan masih jalan ke pos juga boleh,
 * langsung jalan ke ring tanpa mampir ke pos dulu). Kalau salah satu lagi ikut player, latihan ditunda sampai dia
 * dipulangkan; kalau sampai jam 12 masih begitu, hari itu nggak jadi latihan.
 *
 * Gangguan waktu latihan nggak membatalkan latihan:
 *  - Salah satu dipanggil player: yang satunya berdiri nunggu di tempatnya di ring. Begitu yang dipanggil dipulangkan, dia
 *    jalan langsung ke ring (bukan ke pos dulu) dan latihan lanjut.
 *  - Ada musuh asli (monster / tentara musuh): yang melihatnya melawan dulu, yang satunya nunggu. Musuh habis = langsung
 *    jalan balik ke ring dan lanjut latihan.
 * Latihan baru berakhir jam 12 atau kalau salah satu mati; saat itu keduanya pulang ke pos.
 *
 * Pengawal istana yang posnya di dalam ring (pos "ring tanding" di RoyalCastle.GUARD_POSTS) minggir ke titik aman di luar
 * ring selama latihan, lalu balik ke posnya setelah latihan selesai. Dipanggil tiap tick dari GamePanel.update().
 */
public class HeroSparring {

    public static final int START_HOUR = 10, END_HOUR = 12;   // jam game: 10:00 sampai sebelum 12:00
    private static final double SPOT_TILES = 3;                // jarak tempat berdiri masing-masing dari tengah ring
    private static final double GUARD_POST_TILES = RoyalCastle.RING_R + 2;   // pengawal yang posnya sedekat ini dari tengah ring harus minggir
    private static final double GUARD_SAFE_TILES = 10;         // titik aman pengawal: sejauh ini dari tengah ring (lempar kapak maks 7,5 tile)

    private final GamePanel gp;
    private boolean active = false;
    private Juggernaut sparJ;                                   // pasangan yang lagi latihan (kalau objeknya diganti, mis. perang kerajaan, latihan dianggap selesai)
    private Nyx sparN;

    public HeroSparring(GamePanel gp) {
        this.gp = gp;
    }

    public void update() {
        Juggernaut j = gp.juggernaut;
        Nyx n = gp.nyx;
        boolean window = gp.world != null && gp.world.hour >= START_HOUR && gp.world.hour < END_HOUR;
        boolean alive = j != null && n != null && j.isAlive() && n.isAlive();
        if (!active) {
            if (!(window && alive && j.sparOk() && n.sparOk())) return;
            active = true;
            sparJ = j;
            sparN = n;
            j.beginSpar(n, RoyalCastle.RING_X - SPOT_TILES, RoyalCastle.RING_Y);   // Juggernaut di barat ring
            n.beginSpar(j, RoyalCastle.RING_X + SPOT_TILES, RoyalCastle.RING_Y);   // Nyx di timur ring
            clearRingGuards();
        } else if (!(window && alive) || j != sparJ || n != sparN) {
            // Jam habis / salah satu mati / hero diganti. Dipanggil player atau ada musuh asli BUKAN alasan berhenti:
            // hero-nya sendiri yang nunggu / melawan dulu, lalu balik ke ring (lihat beginSpar / sparBusy di Juggernaut dan Nyx).
            active = false;
            if (sparJ != null) sparJ.endSpar();
            if (sparN != null) sparN.endSpar();
            sparJ = null;
            sparN = null;
            releaseRingGuards();
        }
    }

    /** Pengawal istana yang posnya di dalam ring minggir ke titik aman. */
    private void clearRingGuards() {
        if (gp.guardians == null) return;
        for (Guardian g : gp.guardians) {
            if (g != null && g.isStationed() && !g.isHostile()
                    && g.postWithin(RoyalCastle.RING_X, RoyalCastle.RING_Y, GUARD_POST_TILES)) {
                g.yieldFromRing(RoyalCastle.RING_X, RoyalCastle.RING_Y, GUARD_SAFE_TILES);
            }
        }
    }

    /** Latihan selesai: semua pengawal yang tadi minggir balik ke posnya. */
    private void releaseRingGuards() {
        if (gp.guardians == null) return;
        for (Guardian g : gp.guardians) if (g != null && g.isYielding()) g.endYield();
    }

    /** Petak kosong terdekat dari titik tengah (col, row) tile; dipakai buat tempat berdiri di ring. */
    static int[] freeSpot(GamePanel gp, Entity e, double col, double row) {
        int ts = gp.tileSize;
        int bx = (int) Math.round((col - 0.5) * ts), by = (int) Math.round((row - 0.5) * ts);
        for (int r = 0; r <= 6; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    int px = bx + dx * ts, py = by + dy * ts;
                    if (!gp.colision.isBlockedByWorld(e.solidArea, px, py)) return new int[] { px, py };
                }
            }
        }
        return new int[] { bx, by };
    }
}
