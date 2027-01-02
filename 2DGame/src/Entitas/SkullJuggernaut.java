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
        this(gp, "skull juggernaut", "SkullJuggernaut");
        maxLife = life = 2000;   // Giant Skeleton (nerf). Troll & mata merah pakai constructor di bawah, HP-nya tidak berubah
    }

    protected SkullJuggernaut(GamePanel gp, String name, String folder) {
        super(gp, name, folder);
    }

    /** true = sheet jalan & diam rapat (banyak frame sisipan). Troll masih pakai sheet lamanya. */
    protected boolean smooth() { return true; }

    // Harus cocok dengan tools/juggernaut_tengkorak.py
    static final int FRAME_TICKS = 3, WALK_FRAMES = 20, IDLE_FRAMES = 8;
    static final double WALK_PACE = 38.08 / 60;                                   // px per tick, rata

    @Override
    protected int walkFrames() { return smooth() ? WALK_FRAMES : super.walkFrames(); }

    @Override
    protected int idleTicks() { return smooth() ? 6 : super.idleTicks(); }

    @Override
    protected int nudge() { return smooth() ? 1 : super.nudge(); }

    /** Jalan serong: arah hadap baru ganti kalau sumbu lainnya jelas lebih dominan, biar gak kedip-kedip. */
    @Override
    protected void face(double dx, double dy) {
        boolean side = "left".equals(direction) || "right".equals(direction);
        double ax = Math.abs(dx), ay = Math.abs(dy);
        if (side ? ay > ax * 1.25 : ax <= ay * 1.25) direction = dy > 0 ? "down" : "up";
        else direction = dx > 0 ? "right" : "left";
    }

    @Override
    protected boolean isNight() { return true; }        // gak peduli jam

    @Override
    protected int nightId() { return 0; }

    @Override
    protected void heal(int amount) { }

    @Override
    protected int bodyHeight() { return 80; }

    @Override
    protected boolean hideFullHpBar() { return true; }

    // Serangan = animasi skill 3 Juggernaut (Hantaman Bumi): 8 frame, frame 2 ancang-ancang ditahan, frame 5 kena tanah.
    static final int[] ATTACK_TICKS = { 6, 6, 16, 4, 4, 8, 18, 10 };   // sama dengan SMASH_FRAME_TICKS
    static final int SWING_FRAME = 3, HIT_FRAME = 5;
    private static final double RING_TILES = 1.5;                               // gelombang kejut seukuran jangkauan serang
    // mata kapak di tanah relatif titik kaki, per arah (sama dengan SMASH_POINT di Juggernaut)
    static final int[][] HIT_POINT = { { -39, 14 }, { 39, -14 }, { -55, -10 }, { 55, 10 } };

    protected int[][] hitPoint() { return HIT_POINT; }
    protected int swingFrame() { return SWING_FRAME; }
    protected int hitFrame() { return HIT_FRAME; }

    private final JuggernautImpactFx impact = new JuggernautImpactFx();

    @Override
    protected int walkFrameTicks(int f) { return FRAME_TICKS; }

    @Override
    protected double walkPace(int f, int tick) { return WALK_PACE; }

    @Override
    protected int attackFrames() { return ATTACK_TICKS.length; }

    @Override
    protected int attackFrameTicks(int f) { return ATTACK_TICKS[f]; }

    @Override
    protected boolean isHitFrame(int f) { return f == hitFrame(); }

    @Override
    protected void attackFrameStarted(int f) {
        if (f == swingFrame()) gp.playSEAt(this, "AxeSlash.wav");
        if (f != hitFrame()) return;
        int row = "up".equals(direction) ? 1 : "left".equals(direction) ? 2 : "right".equals(direction) ? 3 : 0;
        int footY = y - gp.tileSize / 3 + 45 * (gp.tileSize * 2) / 64;
        impact.start(x + gp.tileSize / 2 + hitPoint()[row][0], footY + hitPoint()[row][1], 1.5);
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
    protected int idleFrames() { return IDLE_FRAMES; }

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
