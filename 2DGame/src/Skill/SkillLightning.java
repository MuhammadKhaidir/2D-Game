package Skill;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import Entitas.Entity;
import Entitas.player;
import Main.GamePanel;

/**
 * Thunder Strike (tombol G) — player dorong tangan (pose pukulan yang sudah ada), lalu petir menyambar dari langit.
 *  1. Target dikunci pas sihir dilepas: musuh terdekat dalam jangkauan, atau titik di depan player kalau nggak ada musuh.
 *  2. Lingkaran peringatan berdenyut sebentar (musuh yang cepat masih bisa menghindar).
 *  3. Petir menyambar: damage ke semua musuh di radius sambaran, lalu melompat (chain) ke beberapa musuh terdekat
 *     dengan damage lebih kecil.
 *
 * Aset suara: pakai yang sudah ada. Mau ganti? Ubah dua konstanta SFX_ di bawah.
 */
public class SkillLightning extends SkillSpell {

    private static final String SFX_CAST   = "ribhavagrawal-woosh-230554.wav";
    private static final String SFX_IMPACT = "LastPunch.wav";

    private static final float LOCK_RANGE_TILES = 8f;   // jangkauan kunci target (tile)
    private static final float AIM_AHEAD_TILES  = 3.5f; // kalau nggak ada musuh: sambar sejauh ini di depan player
    private static final int   STRIKE_RADIUS = 56;      // radius sambaran (px)
    private static final int   CHAIN_COUNT = 2;         // berapa musuh lagi yang kena lompatan
    private static final float CHAIN_RANGE_TILES = 4.5f;
    private static final float CHAIN_DAMAGE = 0.6f;     // damage lompatan = 60% damage sambaran
    private static final int   WARN_FRAMES = 12;        // jeda peringatan sebelum sambar
    private static final int   STRIKE_FRAMES = 14;      // lama petir kelihatan

    private static final Color BOLT_GLOW = new Color(120, 190, 255);
    private static final Color BOLT_MID  = new Color(190, 228, 255);
    private static final Color SPARK_A   = new Color(230, 245, 255);
    private static final Color SPARK_B   = new Color(90, 160, 255);

    private boolean marked, struck;
    private float tx, ty;                  // titik sambaran (dunia)
    private int warnTimer, strikeTimer;
    private int damage;
    private final List<float[]> bolts = new ArrayList<>();   // tiap elemen: x0,y0,x1,y1,... (dunia) — batang utama + cabang
    private final List<float[]> arcs  = new ArrayList<>();   // lompatan chain: x0,y0,x1,y1 (dunia)

    public SkillLightning(GamePanel gp, player owner) {
        super(gp, owner, 36, new Color(140, 205, 255));
        cooldownMax = 320;   // 8 detik
    }

    @Override protected Color glowColor() { return BOLT_GLOW; }

    @Override
    protected void begin() {
        marked = false;
        struck = false;
        warnTimer = 0;
        strikeTimer = 0;
        bolts.clear();
        arcs.clear();
    }

    @Override
    protected void release() {
        // kunci target: musuh terdekat dari player dalam jangkauan
        float ox = ownerCx(), oy = ownerCy();
        float maxD = LOCK_RANGE_TILES * gp.tileSize;
        Entity best = null;
        double bd = maxD;
        for (Entity e : targets()) {
            float[] c = centerOf(e);
            double d = Math.hypot(c[0] - ox, c[1] - oy);
            if (d < bd) { bd = d; best = e; }
        }
        if (best != null) {
            float[] c = centerOf(best);
            tx = c[0];
            ty = c[1];
        } else {
            int[] d = dirVec();
            tx = ox + d[0] * AIM_AHEAD_TILES * gp.tileSize;
            ty = oy + d[1] * AIM_AHEAD_TILES * gp.tileSize;
        }
        damage = spellDamage(45, 4f);
        marked = true;
        warnTimer = 0;
        gp.playSE(SFX_CAST, 0.8f);
    }

    @Override
    protected void tick() {
        if (marked && !struck) {
            warnTimer++;
            if (rng.nextInt(2) == 0) {   // percikan listrik naik dari titik target
                double a = rng.nextDouble() * Math.PI * 2;
                float r = rng.nextFloat() * STRIKE_RADIUS * 0.7f;
                spawnSpark(tx + (float) Math.cos(a) * r, ty + (float) Math.sin(a) * r * 0.6f,
                        (rng.nextFloat() - .5f) * 0.6f, -0.8f - rng.nextFloat(), 2f, 10, SPARK_A, SPARK_B, 0.95f);
            }
            if (warnTimer >= WARN_FRAMES) strike();
        }
        if (struck) {
            strikeTimer++;
            if (strikeTimer % 2 == 0 && strikeTimer < STRIKE_FRAMES - 4) buildBolts();   // petir "berkedip"
            if (strikeTimer >= STRIKE_FRAMES) { struck = false; marked = false; bolts.clear(); arcs.clear(); }
        }
    }

    private void strike() {
        struck = true;
        strikeTimer = 0;
        buildBolts();
        gp.playSE(SFX_IMPACT, 0.9f);

        List<Entity> all = targets();
        Set<Entity> hit = new HashSet<>();
        Entity first = null;
        double bd = Double.MAX_VALUE;
        for (Entity e : all) {
            float[] c = centerOf(e);
            double d = Math.hypot(c[0] - tx, c[1] - ty);
            if (d <= STRIKE_RADIUS) {
                hurt(e, damage);
                hit.add(e);
                if (d < bd) { bd = d; first = e; }
            }
        }

        // lompat ke musuh terdekat berikutnya (chain)
        if (first != null) {
            float fx = tx, fy = ty;
            float chainRange = CHAIN_RANGE_TILES * gp.tileSize;
            for (int i = 0; i < CHAIN_COUNT; i++) {
                Entity next = null;
                double nd = chainRange;
                for (Entity e : all) {
                    if (hit.contains(e)) continue;
                    float[] c = centerOf(e);
                    double d = Math.hypot(c[0] - fx, c[1] - fy);
                    if (d < nd) { nd = d; next = e; }
                }
                if (next == null) break;
                float[] c = centerOf(next);
                arcs.add(new float[] { fx, fy, c[0], c[1] });
                hurt(next, Math.round(damage * CHAIN_DAMAGE));
                hit.add(next);
                fx = c[0];
                fy = c[1];
            }
        }

        // ledakan percikan di titik sambar
        for (int i = 0; i < 22; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            float sp = 1.5f + rng.nextFloat() * 4f;
            spawnSpark(tx, ty, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp * 0.7f - 0.5f,
                    2f + rng.nextFloat() * 2f, 10 + rng.nextInt(10), SPARK_A, SPARK_B, 0.9f);
        }
    }

    /** Bikin ulang bentuk petir bergerigi dari langit ke titik sambar + dua cabang kecil. */
    private void buildBolts() {
        bolts.clear();
        float topY = ty - gp.screenHeight * 0.9f;
        float topX = tx + (rng.nextFloat() - .5f) * 70f;
        int n = 11;
        float[] main = new float[(n + 1) * 2];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            float jitter = (i == 0 || i == n) ? 0f : (rng.nextFloat() - .5f) * 38f;
            main[i * 2]     = topX + (tx - topX) * t + jitter;
            main[i * 2 + 1] = topY + (ty - topY) * t;
        }
        bolts.add(main);
        for (int f = 0; f < 2; f++) {                 // cabang
            int from = 3 + rng.nextInt(n - 5);
            float x = main[from * 2], y = main[from * 2 + 1];
            float dir = rng.nextBoolean() ? 1f : -1f;
            float[] br = new float[8];
            for (int i = 0; i < 4; i++) {
                br[i * 2] = x;
                br[i * 2 + 1] = y;
                x += dir * (10f + rng.nextFloat() * 16f);
                y += 22f + rng.nextFloat() * 20f;
            }
            bolts.add(br);
        }
    }

    @Override
    protected boolean effectAlive() {
        return marked;   // marked dibalikin false pas petir selesai
    }

    @Override
    protected void drawEffect(Graphics2D g2) {
        drawSparks(g2);
        if (!marked) return;
        float cx = sx(tx), cy = sy(ty);

        if (!struck) {
            // peringatan: lingkaran berdenyut yang menyempit ke titik sambar
            float t = warnTimer / (float) WARN_FRAMES;
            float r = STRIKE_RADIUS * (1.15f - 0.35f * t);
            int a = (int) (90 + 110 * Math.abs(Math.sin(warnTimer * 0.9)));
            glow(g2, cx, cy, r, BOLT_GLOW, 0.25f + 0.25f * t);
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(new Color(BOLT_MID.getRed(), BOLT_MID.getGreen(), BOLT_MID.getBlue(), Math.min(255, a)));
            g2.draw(new Ellipse2D.Float(cx - r, cy - r * 0.62f, r * 2, r * 1.24f));
            g2.setStroke(new BasicStroke(1f));
            return;
        }

        float t = strikeTimer / (float) STRIKE_FRAMES;    // 0 -> 1
        float fade = 1f - t;

        // kilatan di titik sambar
        glow(g2, cx, cy, 110f * (1f - 0.4f * t), BOLT_GLOW, 0.85f * fade);
        glow(g2, cx, cy, 46f * (1f - 0.5f * t), Color.WHITE, 0.95f * fade);

        // cincin kejut di tanah
        float rr = STRIKE_RADIUS * (0.35f + 0.75f * t);
        g2.setStroke(new BasicStroke(Math.max(1f, 4f * fade)));
        g2.setColor(new Color(210, 235, 255, (int) (220 * fade)));
        g2.draw(new Ellipse2D.Float(cx - rr, cy - rr * 0.62f, rr * 2, rr * 1.24f));

        // petir: 3 lapis (glow lebar -> tengah -> inti putih)
        for (float[] b : bolts) drawPolyline(g2, b, 14f, new Color(BOLT_GLOW.getRed(), BOLT_GLOW.getGreen(), BOLT_GLOW.getBlue(), (int) (70 * fade + 30)));
        for (float[] b : bolts) drawPolyline(g2, b, 6f, new Color(BOLT_MID.getRed(), BOLT_MID.getGreen(), BOLT_MID.getBlue(), (int) (170 * fade + 60)));
        for (float[] b : bolts) drawPolyline(g2, b, 2.5f, new Color(255, 255, 255, (int) (200 * fade + 55)));

        // lompatan chain: garis listrik bergerigi, berkedip tiap frame
        for (float[] a : arcs) {
            float[] zig = zigzag(a[0], a[1], a[2], a[3], 6, 9f);
            drawPolyline(g2, zig, 5f, new Color(BOLT_GLOW.getRed(), BOLT_GLOW.getGreen(), BOLT_GLOW.getBlue(), (int) (110 * fade + 20)));
            drawPolyline(g2, zig, 2f, new Color(255, 255, 255, (int) (230 * fade)));
            glow(g2, sx(a[2]), sy(a[3]), 26f * fade, BOLT_GLOW, 0.7f * fade);
        }
        g2.setStroke(new BasicStroke(1f));
    }

    private float[] zigzag(float x0, float y0, float x1, float y1, int segs, float amp) {
        float[] p = new float[(segs + 1) * 2];
        for (int i = 0; i <= segs; i++) {
            float t = i / (float) segs;
            float j = (i == 0 || i == segs) ? 0f : (rng.nextFloat() - .5f) * 2f * amp;
            p[i * 2]     = x0 + (x1 - x0) * t + j;
            p[i * 2 + 1] = y0 + (y1 - y0) * t + j;
        }
        return p;
    }

    private void drawPolyline(Graphics2D g2, float[] pts, float width, Color c) {
        if (pts.length < 4) return;
        Path2D.Float path = new Path2D.Float();
        path.moveTo(sx(pts[0]), sy(pts[1]));
        for (int i = 2; i < pts.length; i += 2) path.lineTo(sx(pts[i]), sy(pts[i + 1]));
        g2.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(c);
        g2.draw(path);
    }
}
