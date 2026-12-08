package Skill;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.util.List;

import Entitas.Entity;
import Entitas.player;
import Main.GamePanel;

/**
 * Fireball (tombol F) — player dorong tangan (pose pukulan yang sudah ada), bola api melesat lurus ke arah hadap.
 * Meledak kalau kena musuh / tembok / mentok jarak maksimal, dan semua musuh di radius ledakan kena damage.
 *
 * Aset suara: pakai yang sudah ada. Mau ganti? Ubah dua konstanta SFX_ di bawah.
 */
public class SkillFire extends SkillSpell {

    private static final String SFX_CAST   = "ribhavagrawal-woosh-230554.wav";
    private static final String SFX_IMPACT = "GolemSmash.wav";

    private static final float SPEED = 9f;            // px per frame
    private static final float RANGE_TILES = 9f;      // jarak maksimal (tile)
    private static final int   BLAST_RADIUS = 84;     // radius ledakan (px)
    private static final int   BLAST_FRAMES = 16;     // lama ring ledakan

    private static final Color FIRE_Y = new Color(255, 225, 110);
    private static final Color FIRE_O = new Color(255, 140, 30);
    private static final Color FIRE_R = new Color(190, 40, 10);
    private static final Color SMOKE  = new Color(70, 60, 60);

    private boolean flying, blasting;
    private float px, py, dx, dy, travelled;
    private float bx, by;          // titik ledakan
    private int blastTimer;
    private int damage;

    public SkillFire(GamePanel gp, player owner) {
        super(gp, owner, 28, new Color(255, 140, 30));
        cooldownMax = 200;   // 5 detik
    }

    @Override protected Color glowColor() { return FIRE_O; }

    @Override
    protected void begin() {
        flying = false;
        blasting = false;
    }

    @Override
    protected void release() {
        int[] d = dirVec();
        dx = d[0];
        dy = d[1];
        px = ownerCx() + dx * 22f;
        py = ownerCy() + dy * 22f - 4f;
        travelled = 0f;
        damage = spellDamage(30, 3f);
        flying = true;
        gp.playSE(SFX_CAST, 0.8f);
        // percikan awal di telapak tangan
        for (int i = 0; i < 8; i++) {
            spawnSpark(px, py, dx * 2f + (rng.nextFloat() - .5f) * 3f, dy * 2f + (rng.nextFloat() - .5f) * 3f,
                    2.5f, 10 + rng.nextInt(6), FIRE_Y, FIRE_R, 0.9f);
        }
    }

    @Override
    protected void tick() {
        if (flying) {
            px += dx * SPEED;
            py += dy * SPEED;
            travelled += SPEED;

            // ekor api + jelaga
            for (int i = 0; i < 2; i++) {
                spawnSpark(px - dx * 6f, py - dy * 6f,
                        -dx * 0.8f + (rng.nextFloat() - .5f) * 1.6f, -dy * 0.8f + (rng.nextFloat() - .5f) * 1.6f - 0.15f,
                        3f + rng.nextFloat() * 3f, 12 + rng.nextInt(8), FIRE_Y, FIRE_R, 0.92f);
            }
            if (rng.nextInt(3) == 0) {
                spawnSpark(px - dx * 8f, py - dy * 8f, (rng.nextFloat() - .5f) * 0.8f, -0.5f - rng.nextFloat() * 0.5f,
                        3f, 20, SMOKE, SMOKE, 0.95f);
            }

            Rectangle box = new Rectangle((int) px - 11, (int) py - 11, 22, 22);
            boolean hitEnemy = false;
            for (Entity e : targets()) {
                if (box.intersects(boxOf(e))) { hitEnemy = true; break; }
            }
            boolean hitWall = !hitEnemy && blockedAt(px, py);
            if (hitEnemy || hitWall || travelled >= RANGE_TILES * gp.tileSize) {
                // kalau nabrak tembok, ledakan digeser sedikit ke belakang biar nggak "di dalam" tembok
                explode(hitWall ? px - dx * SPEED : px, hitWall ? py - dy * SPEED : py);
            }
        }
        if (blasting) {
            blastTimer++;
            if (blastTimer >= BLAST_FRAMES) blasting = false;
        }
    }

    private void explode(float x, float y) {
        flying = false;
        blasting = true;
        blastTimer = 0;
        bx = x;
        by = y;

        List<Entity> all = targets();
        for (Entity e : all) {
            float[] c = centerOf(e);
            if (Math.hypot(c[0] - bx, c[1] - by) <= BLAST_RADIUS) hurt(e, damage);
        }

        gp.playSE(SFX_IMPACT, 0.6f);
        for (int i = 0; i < 30; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            float sp = 1.5f + rng.nextFloat() * 4.5f;
            spawnSpark(bx, by, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp,
                    2.5f + rng.nextFloat() * 3.5f, 14 + rng.nextInt(14), FIRE_Y, FIRE_R, 0.9f);
        }
        for (int i = 0; i < 8; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            spawnSpark(bx, by, (float) Math.cos(a) * 1.2f, (float) Math.sin(a) * 1.2f - 0.4f,
                    5f + rng.nextFloat() * 3f, 28 + rng.nextInt(10), SMOKE, SMOKE, 0.94f);
        }
    }

    @Override
    protected boolean effectAlive() {
        return flying || blasting;
    }

    @Override
    protected void drawEffect(Graphics2D g2) {
        drawSparks(g2);

        if (flying) {
            float cx = sx(px), cy = sy(py);
            float f = 0.9f + rng.nextFloat() * 0.25f;
            glow(g2, cx, cy, 34f * f, FIRE_O, 0.45f);
            glow(g2, cx, cy, 20f * f, FIRE_Y, 0.85f);
            g2.setColor(new Color(255, 250, 220));
            float r = 5.5f * f;
            g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
        }

        if (blasting) {
            float t = blastTimer / (float) BLAST_FRAMES;       // 0 -> 1
            float cx = sx(bx), cy = sy(by);
            glow(g2, cx, cy, BLAST_RADIUS * (0.7f + 0.5f * t), FIRE_O, 0.8f * (1f - t));
            glow(g2, cx, cy, BLAST_RADIUS * 0.45f * (1f - t * 0.5f), Color.WHITE, 0.9f * (1f - t) * (1f - t));

            float rr = BLAST_RADIUS * (0.3f + 0.7f * t);
            g2.setStroke(new BasicStroke(Math.max(1f, 5f * (1f - t))));
            g2.setColor(new Color(255, 190, 70, (int) (230 * (1f - t))));
            g2.draw(new Ellipse2D.Float(cx - rr, cy - rr, rr * 2, rr * 2));
            g2.setStroke(new BasicStroke(1f));
        }
    }
}
