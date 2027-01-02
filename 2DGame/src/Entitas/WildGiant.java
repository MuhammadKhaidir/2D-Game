package Entitas;

import Main.GamePanel;
import bahan.WorldGen;

/** Giant Skeleton yang berkeliaran di daratan atas (lihat WildSpawns). */
public class WildGiant extends SkullJuggernaut {
    public WildGiant(GamePanel gp) {
        super(gp);
        camped = true;
    }

    @Override
    protected boolean spawnAllowed(int nx, int ny) {
        float c = (nx + gp.tileSize / 2f) / gp.tileSize, r = (ny + gp.tileSize / 2f) / gp.tileSize;
        return gp.tileM.gen.curse(c, r) <= WorldGen.CURSE_OWN && gp.tileM.gen.isLand((int) c, (int) r);
    }
}
