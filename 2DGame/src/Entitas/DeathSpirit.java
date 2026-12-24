package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Death Manifestation (Red Skull Amulet): badan atas Red Skull melayang di belakang player.
 * Bukan bagian dari monsters[], jadi kebal: gak ada yang bisa menargetnya.
 */
public class DeathSpirit {
    private static final int S = 192, WAIST = 124;
    private static final int[] TICKS = { 6, 14, 4, 5, 14 };  // lama tiap frame ayunan
    private static final int HIT = 4;                        // frame kapak menghantam
    private static final int COOLDOWN = 30;
    private static final double RANGE_TILES = 2.5;           // jarak musuh dari player

    private final GamePanel gp;
    private final BufferedImage[][] idle = new BufferedImage[4][1], attack = new BufferedImage[4][TICKS.length];
    private double x, y;          // posisi pinggang (koordinat dunia)
    private boolean placed;
    private int frame = -1, tick, cooldown, age, row;
    private Entity target;

    public DeathSpirit(GamePanel gp) {
        this.gp = gp;
        load("idle", idle);
        load("attack", attack);
    }

    private void load(String name, BufferedImage[][] out) {
        try {
            BufferedImage sheet = ImageIO.read(getClass().getResourceAsStream("/Aset/RedSkullSpirit/" + name + ".png"));
            for (int d = 0; d < 4; d++)
                for (int f = 0; f < out[d].length; f++) out[d][f] = sheet.getSubimage(f * S, d * S, S, S);
        } catch (Exception e) {
            System.err.println("[DeathSpirit] sprite gagal dimuat: " + name + " - Refresh project di Eclipse");
        }
    }

    public void reset() { placed = false; frame = -1; target = null; cooldown = 0; }

    public void update() {
        player p = gp.player;
        if (p.isDead) { reset(); return; }
        age++;
        int ts = gp.tileSize;
        String dir = p.direction == null ? "down" : p.direction;
        // di belakang punggung player, hadap kiri/kanan ada jarak sedikit (x, y = posisi pinggang roh)
        x = p.x + ts / 2.0 + (dir.equals("left") ? 28 : dir.equals("right") ? -28 : 0);
        y = p.y + 23;
        placed = true;

        if (frame < 0) {
            row = dir.equals("up") ? 1 : dir.equals("left") ? 2 : dir.equals("right") ? 3 : 0;
            if (cooldown > 0) { cooldown--; return; }
            target = nearest();
            if (target == null) return;
            double dx = centerX(target) - x, dy = centerY(target) - p.y - ts / 2.0;
            row = Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? 2 : 3) : (dy < 0 ? 1 : 0);
            frame = 0;
            tick = 0;
            return;
        }
        if (++tick < TICKS[frame]) return;
        tick = 0;
        frame++;
        if (frame == HIT && target != null && Item.DreadGuardian.isAlive(target)
                && gp.dreadGuardian.enemies().contains(target)) {
            target.takeDamage(p.getTotalDamage());   // 100% damage player
        }
        if (frame >= TICKS.length) { frame = -1; target = null; cooldown = COOLDOWN; }
    }

    private static double centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2.0; }
    private static double centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2.0; }

    private Entity nearest() {
        double px = gp.player.x + gp.tileSize / 2.0, py = gp.player.y + gp.tileSize / 2.0;
        double best = gp.tileSize * RANGE_TILES;
        Entity found = null;
        for (Entity e : gp.dreadGuardian.enemies()) {
            if (!Item.DreadGuardian.isAlive(e) || e.solidArea == null) continue;
            double d = Math.hypot(centerX(e) - px, centerY(e) - py);
            if (d < best) { best = d; found = e; }
        }
        return found;
    }

    public void draw(Graphics2D g2) {
        if (!placed) return;
        BufferedImage img = frame < 0 ? idle[row][0] : attack[row][frame];
        if (img == null) return;
        int sx = (int) x - gp.player.x + gp.player.screenX;
        int sy = (int) y - gp.player.y + gp.player.screenY;
        int bob = (int) Math.round(Math.sin(age * 0.08) * 2);
        g2.drawImage(img, sx - S / 2, sy - WAIST + bob, null);
    }
}
