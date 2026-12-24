package Entitas;

import Main.GamePanel;
import bahan.WorldGen;

/**
 * Troll: gerak, serangan, dan efek sama dengan Skull Juggernaut; badannya beda (tools/generate_troll.py).
 * Hidup di daratan biasa (bukan biome terkutuk), siang & malam, satu ekor.
 */
public class Troll extends SkullJuggernaut {

    public Troll(GamePanel gp) {
        super(gp, "troll", "Troll");
        camped = true;
    }

    // ujung pentungan di tanah per arah (depan, belakang, kiri, kanan): efek hantaman ikut ayunan lurus
    private static final int[][] TITIK_PUKUL = { { -21, 18 }, { 21, -18 }, { -70, -5 }, { 70, 5 } };

    @Override
    protected int[][] hitPoint() { return TITIK_PUKUL; }

    // attack troll 7 frame: ancang-ancang ditahan lama (frame 2), ayunan nyentak (frame 3), kena (frame 4)
    private static final int[] PUKUL_TICKS = { 8, 10, 26, 3, 8, 22, 14 };

    @Override
    protected int attackFrames() { return PUKUL_TICKS.length; }

    @Override
    protected int attackFrameTicks(int f) { return PUKUL_TICKS[f]; }

    @Override
    protected int swingFrame() { return 3; }

    @Override
    protected int hitFrame() { return 4; }

    @Override
    protected boolean spawnAllowed(int nx, int ny) {
        float c = (nx + gp.tileSize / 2f) / gp.tileSize, r = (ny + gp.tileSize / 2f) / gp.tileSize;
        return gp.tileM.gen.curse(c, r) <= WorldGen.CURSE_OWN && gp.tileM.gen.isLand((int) c, (int) r);
    }
}
