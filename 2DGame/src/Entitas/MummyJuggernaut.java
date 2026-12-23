package Entitas;

import Main.GamePanel;
import bahan.WorldGen;

/**
 * Mummy Juggernaut: badan Juggernaut penuh perban, tanpa kapak (tinju). Hidup di gurun, siang & malam,
 * satu ekor; habis mati muncul lagi. Stat sama dengan Zombie Juggernaut, tapi gak nge-heal.
 * Sprite dari tools/generate_mummy_juggernaut.py.
 */
public class MummyJuggernaut extends ZombieJuggernaut {

    public MummyJuggernaut(GamePanel gp) {
        super(gp, "mummy juggernaut", "MummyJuggernaut");
    }

    @Override
    protected boolean isNight() { return true; }        // gak peduli jam

    @Override
    protected int nightId() { return 0; }

    @Override
    protected void heal(int amount) { }

    @Override
    protected int deathTicks() { return 9; }            // lebih pelan biar rontoknya keliatan

    @Override
    protected int lieTicks() { return 0; }              // udah jadi pasir, gak ada mayat

    @Override
    protected int fadeOutTicks() { return 18; }         // bayangannya cepet ilang

    /** Cuma muncul di pasir gurun (di sekitar player yang lagi ada di gurun). */
    @Override
    protected boolean spawnAllowed(int nx, int ny) {
        float c = (nx + gp.tileSize / 2f) / gp.tileSize, r = (ny + gp.tileSize / 2f) / gp.tileSize;
        return gp.tileM.gen.desert(c, r) > WorldGen.DESERT_OWN && gp.tileM.gen.isLand((int) c, (int) r);
    }
}
