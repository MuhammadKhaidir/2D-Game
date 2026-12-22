package Entitas;

import java.util.Random;

import Main.GamePanel;
import bahan.WorldGen;

/**
 * Mummy: animasi & serangan sama dengan Zombie, tapi cuma spawn di gurun pasir (siang maupun malam),
 * di titik acak gurun mana aja (gak harus dekat player), dan diam di situ sampai didatangi.
 * Lebih tipis dari Zombie tapi lebih sakit: HP 300, damage 18. Sprite dari tools/generate_mummy.py.
 */
public class Mummy extends Zombie {

    private static final int MIN_FROM_PLAYER = 700;   // biar gak nongol di depan muka
    private final Random spot = new Random();

    public Mummy(GamePanel gp) {
        super(gp, "mummy", "/Aset/mummy_sheet.png", 2.0);
        maxLife = life = 300;
        attackDamage = 18;
    }

    @Override
    protected boolean canAppear() { return true; }

    @Override
    protected boolean staysWhenFar() { return true; }

    /** Satu titik acak di seluruh dunia per tick; ditolak kalau bukan pasir gurun, lalu coba lagi. */
    @Override
    protected void trySpawn() {
        int c = spot.nextInt(WorldGen.WORLD_COLS);
        int r = spot.nextInt(WorldGen.WORLD_ROWS);
        if (gp.tileM.gen.desert(c + 0.5f, r + 0.5f) <= WorldGen.DESERT_OWN) return;
        // cek daratan dari generator: tile yang jauh dari player belum dimuat di mapTileNum
        for (int dc = -1; dc <= 1; dc++)
            for (int dr = -1; dr <= 1; dr++)
                if (!gp.tileM.gen.isLand(c + dc, r + dr)) return;

        int nx = c * gp.tileSize + gp.tileSize / 2 - solidArea.x - solidArea.width / 2;
        int ny = r * gp.tileSize + gp.tileSize / 2 - solidArea.y - solidArea.height / 2;
        if (Math.hypot(gp.player.x - nx, gp.player.y - ny) < MIN_FROM_PLAYER || blocked(nx, ny)) return;
        appearAt(nx, ny);
    }
}
