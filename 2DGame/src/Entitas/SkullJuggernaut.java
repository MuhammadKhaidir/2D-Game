package Entitas;

import Main.GamePanel;
import bahan.WorldGen;

/**
 * Skull Juggernaut: tengkorak raksasa berkapak. Hidup di biome terkutuk, siang & malam, satu ekor; habis mati muncul lagi.
 * Stat sama dengan Zombie Juggernaut, tapi gak nge-heal. Sprite dari tools/juggernaut_tengkorak.py.
 */
public class SkullJuggernaut extends ZombieJuggernaut {

    public SkullJuggernaut(GamePanel gp) {
        super(gp, "skull juggernaut", "SkullJuggernaut");
    }

    @Override
    protected boolean isNight() { return true; }        // gak peduli jam

    @Override
    protected int nightId() { return 0; }

    @Override
    protected void heal(int amount) { }

    @Override
    protected int bodyHeight() { return 84; }

    // Serangan = hantaman kapak ke tanah: atas kepala, turun, kena, tertahan, bangkit (tanpa ancang-ancang).
    private static final int[] ATTACK_TICKS = { 4, 3, 8, 6, 5 };

    @Override
    protected int attackFrames() { return ATTACK_TICKS.length; }

    @Override
    protected int attackFrameTicks(int f) { return ATTACK_TICKS[f]; }

    @Override
    protected boolean isHitFrame(int f) { return f == 2; }

    @Override
    protected int idleFrames() { return 4; }

    @Override
    protected int deathFrames() { return 6; }

    @Override
    protected int deathTicks() { return 8; }

    /** Cuma muncul di daratan terkutuk. */
    @Override
    protected boolean spawnAllowed(int nx, int ny) {
        float c = (nx + gp.tileSize / 2f) / gp.tileSize, r = (ny + gp.tileSize / 2f) / gp.tileSize;
        return gp.tileM.gen.curse(c, r) > WorldGen.CURSE_OWN && gp.tileM.gen.isLand((int) c, (int) r);
    }
}
