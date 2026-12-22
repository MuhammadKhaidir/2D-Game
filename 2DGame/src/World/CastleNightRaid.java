package World;

import Entitas.Entity;
import Entitas.Guardian;
import Entitas.Skeleton;
import Entitas.SkeletonKing;
import Entitas.monster;
import Main.GamePanel;

/** Serangan malam: Skeleton dan Slime masuk lewat pendekatan selatan kastil. */
public final class CastleNightRaid {

    private static final int WAVE_INTERVAL = 120; // 3 detik pada 40 FPS
    private static final int[][] SPAWN_TILES = {
        {699, 234}, {702, 237}, {698, 240}, {703, 243}, {700, 246}
    };

    private final GamePanel gp;
    private boolean active = false;
    private int waveTimer = 0;
    private int waveNumber = 0;
    private boolean bossSpawned = false;   // 1 boss per raid (per malam)

    public CastleNightRaid(GamePanel gp) {
        this.gp = gp;
    }

    /** True selama serangan malam berlangsung. */
    public boolean isActive() { return active; }

    public void update() {
        if (gp == null || gp.world == null || !gp.inOutsideWorld()) return;

        boolean night = gp.world.hour >= 18 || gp.world.hour < 6;
        if (!night) {
            active = false;
            waveTimer = 0;
            removeRaiders();
            return;
        }

        if (!hasLivingCastleGuard()) {
            removeRaiders();
            waveTimer = WAVE_INTERVAL;
            return;
        }

        cleanupFinishedRaiders();
        if (!active) {
            active = true;
            waveTimer = 0;
            waveNumber = 0;
            bossSpawned = false;
        }
        if (!bossSpawned) bossSpawned = spawnBoss();
        if (waveTimer > 0) {
            waveTimer--;
            return;
        }

        spawnWave();
        waveNumber++;
        waveTimer = WAVE_INTERVAL;
    }

    private boolean hasLivingCastleGuard() {
        if (gp.juggernaut != null && gp.juggernaut.isAlive()) return true;
        if (gp.nyx != null && gp.nyx.isAlive()) return true;
        if (gp.hellflame != null && gp.hellflame.isAlive()) return true;
        if (gp.guardians == null) return false;
        for (Guardian g : gp.guardians) {
            if (g != null && g.isStationed() && !g.isHostile() && !g.isDead && g.life > 0) return true;
        }
        return false;
    }

    private int findFreeSlot() {
        for (int i = 0; i < gp.monsters.length; i++) if (gp.monsters[i] == null) return i;
        return -1;
    }

    /** Return false kalau slot penuh / semua titik ketutup, dicoba lagi tick berikutnya. */
    private boolean spawnBoss() {
        int slot = findFreeSlot();
        if (slot < 0) return false;
        for (int[] tile : SPAWN_TILES) {
            int wx = tile[0] * gp.tileSize;
            int wy = tile[1] * gp.tileSize;
            SkeletonKing boss = new SkeletonKing(gp);
            boss.configureCastleRaid(wx, wy);
            if (gp.colision != null && gp.colision.isBlockedByWorld(boss, wx, wy)) continue;
            boss.beginSpawnAnimation();
            gp.monsters[slot] = boss;
            return true;
        }
        return false;
    }

    private void spawnWave() {
        for (int i = 0; i < SPAWN_TILES.length; i++) {
            int slot = findFreeSlot();
            if (slot < 0) return; // slot dipakai mob lain atau gelombang sebelumnya

            int wx = SPAWN_TILES[i][0] * gp.tileSize;
            int wy = SPAWN_TILES[i][1] * gp.tileSize;
            Entity raider;
            if (((waveNumber + i) & 1) == 0) {
                Skeleton skeleton = new Skeleton(gp);
                skeleton.configureCastleRaid(wx, wy);
                raider = skeleton;
            } else {
                monster slime = new monster(gp);
                slime.configureCastleRaid(wx, wy);
                raider = slime;
            }

            if (gp.colision != null && gp.colision.isBlockedByWorld(raider, wx, wy)) continue;
            gp.monsters[slot] = raider;
        }
    }

    private void cleanupFinishedRaiders() {
        for (int i = 0; i < gp.monsters.length; i++) {
            Entity e = gp.monsters[i];
            if (e instanceof Skeleton && ((Skeleton) e).isCastleRaidAnimationDone()) gp.monsters[i] = null;
            else if (e instanceof monster && ((monster) e).isCastleRaidAnimationDone()) gp.monsters[i] = null;
            else if (e instanceof SkeletonKing && ((SkeletonKing) e).isCastleRaidAnimationDone()) gp.monsters[i] = null;
        }
    }

    private void removeRaiders() {
        for (int i = 0; i < gp.monsters.length; i++) {
            Entity e = gp.monsters[i];
            if (e instanceof Skeleton && ((Skeleton) e).isCastleRaidRaider()) gp.monsters[i] = null;
            else if (e instanceof monster && ((monster) e).isCastleRaidRaider()) gp.monsters[i] = null;
            else if (e instanceof SkeletonKing && ((SkeletonKing) e).isCastleRaidRaider()) gp.monsters[i] = null;
        }
    }
}
