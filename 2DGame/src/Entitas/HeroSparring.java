package Entitas;

import Main.GamePanel;
import bahan.RoyalCastle;

/**
 * Latihan tanding harian: jam 10:00 - 11:59 Juggernaut dan Nyx jalan ke ring tanding Istana Kerajaan lalu bertarung
 * habis-habisan. Cuma skill ulti yang dipakai terus-menerus (Juggernaut: loncat + lempar kapak, Nyx: Shadow Strike),
 * serangan biasa jarang sekali. Namanya juga latihan: damage ke satu sama lain dimatikan, jadi HP nggak berubah, nggak
 * ada angka damage, dan nggak ada yang bisa mati.
 *
 * Syarat mulai: keduanya hidup dan lagi di pos istana (bukan ikut player). Kalau salah satu lagi ikut player, latihan
 * ditunda; kalau sampai jam 12 masih begitu, hari itu nggak jadi latihan. Latihan juga batal kalau salah satu dipanggil
 * ikut player di tengah jalan. Jam 12 (atau batal) = keduanya pulang ke pos. Dipanggil tiap tick dari GamePanel.update().
 */
public class HeroSparring {

    public static final int START_HOUR = 10, END_HOUR = 12;   // jam game: 10:00 sampai sebelum 12:00
    private static final double SPOT_TILES = 3;                // jarak tempat berdiri masing-masing dari tengah ring

    private final GamePanel gp;
    private boolean active = false;

    public HeroSparring(GamePanel gp) {
        this.gp = gp;
    }

    public void update() {
        Juggernaut j = gp.juggernaut;
        Nyx n = gp.nyx;
        boolean window = gp.world != null && gp.world.hour >= START_HOUR && gp.world.hour < END_HOUR;
        boolean ready = window && j != null && n != null && j.sparOk() && n.sparOk();
        if (!active) {
            if (!ready) return;
            active = true;
            j.beginSpar(n, RoyalCastle.RING_X - SPOT_TILES, RoyalCastle.RING_Y);   // Juggernaut di barat ring
            n.beginSpar(j, RoyalCastle.RING_X + SPOT_TILES, RoyalCastle.RING_Y);   // Nyx di timur ring
        } else if (!ready) {
            active = false;
            if (j != null) j.endSpar();
            if (n != null) n.endSpar();
        }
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
