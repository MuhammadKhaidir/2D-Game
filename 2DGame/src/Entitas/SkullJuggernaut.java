package Entitas;

import Main.GamePanel;
import java.awt.Graphics2D;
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
    protected int bodyHeight() { return 80; }

    // Serangan = animasi skill 3 Juggernaut (Hantaman Bumi): 8 frame, frame 2 ancang-ancang ditahan, frame 5 kena tanah.
    private static final int[] ATTACK_TICKS = { 6, 6, 16, 4, 4, 8, 18, 10 };   // sama dengan SMASH_FRAME_TICKS
    private static final int SWING_FRAME = 3, HIT_FRAME = 5;
    private static final double RING_TILES = 1.5;                               // gelombang kejut seukuran jangkauan serang
    // mata kapak di tanah relatif titik kaki, per arah (sama dengan SMASH_POINT di Juggernaut)
    private static final int[][] HIT_POINT = { { -39, 14 }, { 39, -14 }, { -55, -10 }, { 55, 10 } };

    private final JuggernautImpactFx impact = new JuggernautImpactFx();

    @Override
    protected int attackFrames() { return ATTACK_TICKS.length; }

    @Override
    protected int attackFrameTicks(int f) { return ATTACK_TICKS[f]; }

    @Override
    protected boolean isHitFrame(int f) { return f == HIT_FRAME; }

    @Override
    protected void attackFrameStarted(int f) {
        if (f == SWING_FRAME) gp.playSEAt(this, "AxeSlash.wav");
        if (f != HIT_FRAME) return;
        int row = "up".equals(direction) ? 1 : "left".equals(direction) ? 2 : "right".equals(direction) ? 3 : 0;
        int footY = y - gp.tileSize / 3 + 45 * (gp.tileSize * 2) / 64;
        impact.start(x + gp.tileSize / 2 + HIT_POINT[row][0], footY + HIT_POINT[row][1], 1.5);
        gp.playSEAt(this, "GolemSmash.wav");
    }

    @Override
    protected void hitSound() { }                        // suaranya sudah dari ayunan & benturan tanah

    @Override
    public void update() {
        impact.tick();
        super.update();
    }

    /** Retakan tanah, digambar sebelum semua karakter (dipanggil TileM). */
    public void drawGroundFx(Graphics2D g2) {
        impact.drawGround(g2, impact.worldX - gp.player.x + gp.player.screenX,
                impact.worldY - gp.player.y + gp.player.screenY, gp.tileSize, RING_TILES);
    }

    @Override
    public void draw(Graphics2D g2) {
        super.draw(g2);
        impact.drawAir(g2, impact.worldX - gp.player.x + gp.player.screenX,
                impact.worldY - gp.player.y + gp.player.screenY, gp.tileSize);
    }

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
