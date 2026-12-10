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
 * CHARGE: tahan F buat ngumpulin tenaga (player diam, pose ditahan). Makin lama ditahan (sampai MAX_CHARGE) makin gede
 * bola api + ledakannya dan makin sakit damage-nya. Lepas F = sihir ditembakkan. Tap cepat = Fireball biasa (kekuatan minimum).
 * Cooldown baru jalan setelah sihir dilepas.
 *
 * Aset suara: pakai yang sudah ada. Mau ganti? Ubah dua konstanta SFX_ di bawah.
 */
public class SkillFire extends SkillSpell {

    private static final String SFX_CAST   = "FireWhoosh.wav";
    private static final String SFX_IMPACT = "FireExplosion.wav";

    // ── Charge ──
    private static final int   MAX_CHARGE    = 100;     // frame sampai tenaga penuh (2 detik di 40 FPS); ditahan lebih lama nggak nambah lagi
    private static final int   MIN_DAMAGE    = 30;     // damage minimum pas tap...
    private static final int   MAX_DAMAGE    = 120;    // ...sampai charge penuh
    private static final float MIN_ATK_MULT  = 3f;     // pengali ATK player pas tap...
    private static final float MAX_ATK_MULT  = 9f;     // ...sampai charge penuh
    private static final float SIZE_BOOST    = 1.1f;   // bola api +110% di charge penuh
    private static final float BLAST_BOOST    = 1.0f;  // radius ledakan +100% di charge penuh (84 -> 168 px)
    private static final int   BAR_OFFSET    = 28;

    // ── Tanah terbakar (bekas ledakan) ──
    private static final float GROUND_RADIUS    = 0.85f;   // radius api tanah = 85% radius ledakan
    private static final int   GROUND_LIFE_MIN  = 100;     // lama menyala pas tap: 2,5 detik...
    private static final int   GROUND_LIFE_MAX  = 240;     // ...sampai charge penuh: 6 detik
    private static final float GROUND_DMG_FRAC  = 0.06f;   // damage ke musuh di tanah terbakar tiap 0,5 detik = 6% damage tembakan     // posisi bar di bawah player (sama kayak bar cooldown)

    private static final float SPEED = 9f;            // px per frame
    private static final float RANGE_TILES = 9f;      // jarak maksimal (tile)
    private static final int   BLAST_RADIUS = 84;     // radius ledakan dasar (px)
    private static final int   BLAST_FRAMES = 16;     // lama ring ledakan dasar

    private static final Color FIRE_Y = new Color(255, 225, 110);
    private static final Color FIRE_O = new Color(255, 140, 30);
    private static final Color FIRE_R = new Color(190, 40, 10);
    private static final Color SMOKE  = new Color(70, 60, 60);

    private boolean charging;       // lagi nahan F buat ngecas
    private int charge;             // 0..MAX_CHARGE
    private int maxFlash;           // kilatan sebentar pas tenaga baru penuh
    private float power;            // kekuatan tembakan yang sudah dilepas, 0..1

    private boolean flying, blasting;
    private float px, py, dx, dy, travelled;
    private float bx, by;          // titik ledakan
    private int blastTimer, blastFrames;
    private float blastR;          // radius ledakan tembakan ini
    private int damage;

    public SkillFire(GamePanel gp, player owner) {
        super(gp, owner, BAR_OFFSET, new Color(255, 140, 30));
        cooldownMax = 200;   // 5 detik (dihitung sejak sihir dilepas)
    }

    @Override protected Color glowColor() { return FIRE_O; }

    // ───────────────────────── Charge ─────────────────────────

    /** F lagi ditahan? (fokus window hilang = dianggap dilepas, jadi nggak nyangkut kalau Alt-Tab) */
    private boolean keyHeld() {
        return gp.KeyH.fHeld && gp.isFocusOwner();
    }

    private float chargeT() {
        return Math.min(1f, charge / (float) MAX_CHARGE);
    }

    @Override
    public void update() {
        if (!isActive) charging = false;
        if (gp.KeyH.fHeld && !gp.isFocusOwner()) gp.KeyH.fHeld = false; // keyReleased nggak bakal dateng kalau fokus pindah
        int cd = cooldown;
        super.update();
        if (charging) cooldown = cd;   // cooldown nggak jalan selama ngecas
    }

    /** Dipanggil SkillSpell tiap frame di titik "dorong tangan": true = tahan terus & tambah tenaga. */
    @Override
    protected boolean holdCast() {
        if (!keyHeld()) return false;            // dilepas / cuma ditap -> tembak sekarang
        if (!charging) { charging = true; charge = 0; maxFlash = 0; }
        if (charge < MAX_CHARGE) {
            charge++;
            if (charge == MAX_CHARGE) {          // tenaga penuh: kilatan + percikan
                maxFlash = 14;
                float[] h = handWorld();
                for (int i = 0; i < 14; i++) {
                    double a = rng.nextDouble() * Math.PI * 2;
                    float sp = 1.5f + rng.nextFloat() * 2.5f;
                    spawnSpark(h[0], h[1], (float) Math.cos(a) * sp, (float) Math.sin(a) * sp,
                            2.5f, 14 + rng.nextInt(6), FIRE_Y, FIRE_R, 0.9f);
                }
            }
        }
        gather();
        return true;
    }

    /** Titik tangan di koordinat dunia (tempat bola api muncul). */
    private float[] handWorld() {
        int[] d = dirVec();
        return new float[] { ownerCx() + d[0] * 22f, ownerCy() + d[1] * 22f - 4f };
    }

    /** Percikan api tersedot ke tangan; makin kuat charge makin banyak & makin jauh asalnya. */
    private void gather() {
        float t = chargeT();
        float[] h = handWorld();
        int n = 1 + (int) (t * 2.5f);
        for (int i = 0; i < n; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            float dist = 24f + 26f * t + rng.nextFloat() * 8f;
            float cx = (float) Math.cos(a), cy = (float) Math.sin(a);
            spawnSpark(h[0] + cx * dist, h[1] + cy * dist, -cx * dist / 9f, -cy * dist / 9f,
                    2f + 2f * t + rng.nextFloat(), 9, FIRE_Y, FIRE_R, 1f);
        }
    }

    /** Batalin ngecas yang belum dilepas (player mati / mulai cutscene): nggak jadi nembak, cooldown balik. */
    public void cancelCharge() {
        if (!isActive || castTimer >= castReleaseAt) return;
        charging = false;
        charge = 0;
        maxFlash = 0;
        castTimer = castLockFrames;
        cooldown = 0;
        sparks.clear();
        isActive = false;
        activeTimer = 0;
    }

    @Override protected boolean suppressCooldownBar() { return charging; }

    // ───────────────────────── Sihir ─────────────────────────

    @Override
    protected void begin() {
        flying = false;
        blasting = false;
        charging = false;
        charge = 0;
        maxFlash = 0;
        power = 0f;
    }

    @Override
    protected void release() {
        power = charging ? chargeT() : 0f;
        charging = false;
        charge = 0;
        cooldown = cooldownMax;   // cooldown mulai dihitung dari sini

        int[] d = dirVec();
        dx = d[0];
        dy = d[1];
        px = ownerCx() + dx * 22f;
        py = ownerCy() + dy * 22f - 4f;
        travelled = 0f;
        damage = spellDamage(Math.round(MIN_DAMAGE + (MAX_DAMAGE - MIN_DAMAGE) * power),
                MIN_ATK_MULT + (MAX_ATK_MULT - MIN_ATK_MULT) * power);
        flying = true;
        gp.playSE(SFX_CAST, 0.8f + 3.2f * power);
        // percikan awal di telapak tangan
        int n = 8 + (int) (10 * power);
        for (int i = 0; i < n; i++) {
            spawnSpark(px, py, dx * 2f + (rng.nextFloat() - .5f) * 3f, dy * 2f + (rng.nextFloat() - .5f) * 3f,
                    2.5f * fireScale(), 10 + rng.nextInt(6), FIRE_Y, FIRE_R, 0.9f);
        }
    }

    private float fireScale() {
        return 1f + SIZE_BOOST * power;
    }

    @Override
    protected void tick() {
        if (maxFlash > 0) maxFlash--;
        float fs = fireScale();
        if (flying) {
            px += dx * SPEED;
            py += dy * SPEED;
            travelled += SPEED;

            // ekor api + jelaga (makin gede kalau charge-nya penuh)
            int tail = 2 + (int) (2 * power);
            for (int i = 0; i < tail; i++) {
                spawnSpark(px - dx * 6f * fs, py - dy * 6f * fs,
                        -dx * 0.8f + (rng.nextFloat() - .5f) * 1.6f * fs, -dy * 0.8f + (rng.nextFloat() - .5f) * 1.6f * fs - 0.15f,
                        (3f + rng.nextFloat() * 3f) * fs, 12 + rng.nextInt(8) + (int) (6 * power), FIRE_Y, FIRE_R, 0.92f);
            }
            if (rng.nextInt(3) == 0) {
                spawnSpark(px - dx * 8f * fs, py - dy * 8f * fs, (rng.nextFloat() - .5f) * 0.8f, -0.5f - rng.nextFloat() * 0.5f,
                        3f * fs, 20, SMOKE, SMOKE, 0.95f);
            }

            int half = Math.round(11f * fs);
            Rectangle box = new Rectangle((int) px - half, (int) py - half, half * 2, half * 2);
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
            if (blastTimer >= blastFrames) blasting = false;
        }
    }

    private void explode(float x, float y) {
        flying = false;
        blasting = true;
        blastTimer = 0;
        blastFrames = BLAST_FRAMES + (int) (10 * power);
        blastR = BLAST_RADIUS * (1f + BLAST_BOOST * power);
        bx = x;
        by = y;

        List<Entity> all = targets();
        for (Entity e : all) {
            float[] c = centerOf(e);
            if (Math.hypot(c[0] - bx, c[1] - by) <= blastR) hurt(e, damage);
        }

        spawnGroundFire();   // tanahnya ikut kebakar
        gp.playSE(SFX_IMPACT, 0.6f + 4.4f * power);
        float fs = fireScale();
        int fire = 30 + (int) (60 * power);
        for (int i = 0; i < fire; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            float sp = (1.5f + rng.nextFloat() * 4.5f) * (1f + 0.7f * power);
            spawnSpark(bx, by, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp,
                    (2.5f + rng.nextFloat() * 3.5f) * (0.8f + 0.5f * power), 14 + rng.nextInt(14) + (int) (8 * power), FIRE_Y, FIRE_R, 0.9f);
        }
        int smoke = 8 + (int) (14 * power);
        for (int i = 0; i < smoke; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            spawnSpark(bx, by, (float) Math.cos(a) * 1.2f * fs, (float) Math.sin(a) * 1.2f * fs - 0.4f,
                    (5f + rng.nextFloat() * 3f) * fs, 28 + rng.nextInt(10), SMOKE, SMOKE, 0.94f);
        }
    }

    /** Tanah di titik ledakan menyala; musuh yang berdiri di dalamnya kena api tiap 0,5 detik. Player sendiri aman. */
    private void spawnGroundFire() {
        if (gp.fireGround == null) return;
        final int tick = Math.max(2, Math.round(damage * GROUND_DMG_FRAC));
        int life = Math.round(GROUND_LIFE_MIN + (GROUND_LIFE_MAX - GROUND_LIFE_MIN) * power);
        gp.fireGround.add(bx, by, blastR * GROUND_RADIUS, power, life, p -> {
            for (Entity e : targets()) {
                float[] c = centerOf(e);
                if (p.contains(c[0], c[1], 0f)) hurt(e, tick);
            }
        });
    }

    @Override
    protected boolean effectAlive() {
        return charging || flying || blasting;
    }

    // ───────────────────────── Gambar ─────────────────────────

    @Override
    protected void drawEffect(Graphics2D g2) {
        drawSparks(g2);

        if (charging) drawCharge(g2);

        if (flying) {
            float fs = fireScale();
            float cx = sx(px), cy = sy(py);
            float f = 0.9f + rng.nextFloat() * 0.25f;
            glow(g2, cx, cy, 34f * f * fs, FIRE_O, 0.45f);
            glow(g2, cx, cy, 20f * f * fs, FIRE_Y, 0.85f);
            g2.setColor(new Color(255, 250, 220));
            float r = 5.5f * f * fs;
            g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
        }

        if (blasting) {
            float t = blastTimer / (float) blastFrames;       // 0 -> 1
            float cx = sx(bx), cy = sy(by);
            glow(g2, cx, cy, blastR * (0.7f + 0.5f * t), FIRE_O, 0.8f * (1f - t));
            glow(g2, cx, cy, blastR * 0.45f * (1f - t * 0.5f), Color.WHITE, 0.9f * (1f - t) * (1f - t));
            if (power > 0f) glow(g2, cx, cy, blastR * (0.5f + 0.5f * t), FIRE_R, 0.55f * power * (1f - t));

            float rr = blastR * (0.3f + 0.7f * t);
            g2.setStroke(new BasicStroke(Math.max(1f, (5f + 3f * power) * (1f - t))));
            g2.setColor(new Color(255, 190, 70, (int) (230 * (1f - t))));
            g2.draw(new Ellipse2D.Float(cx - rr, cy - rr, rr * 2, rr * 2));

            if (power > 0.3f) {   // ledakan kuat: ring kedua menyusul
                float t2 = Math.max(0f, (t - 0.2f) / 0.8f);
                float r2 = blastR * (0.2f + 0.8f * t2);
                g2.setStroke(new BasicStroke(Math.max(1f, 4f * (1f - t2))));
                g2.setColor(new Color(255, 120, 40, (int) (200 * (1f - t2))));
                g2.draw(new Ellipse2D.Float(cx - r2, cy - r2, r2 * 2, r2 * 2));
            }
            g2.setStroke(new BasicStroke(1f));
        }
    }

    /** Bola api yang membesar di tangan + bar charge di bawah player. */
    private void drawCharge(Graphics2D g2) {
        float t = chargeT();
        boolean full = charge >= MAX_CHARGE;
        float[] h = handWorld();
        float cx = sx(h[0]), cy = sy(h[1]);
        float f = 0.9f + rng.nextFloat() * 0.25f;
        float pulse = full ? 1f + 0.18f * (float) Math.sin(activeTimer * 0.6) : 1f;
        float r = (12f + 30f * t) * f * pulse;
        glow(g2, cx, cy, r * 1.6f, FIRE_R, 0.30f + 0.25f * t);
        glow(g2, cx, cy, r, FIRE_O, 0.65f);
        glow(g2, cx, cy, r * 0.55f, FIRE_Y, 0.9f);
        g2.setColor(new Color(255, 250, 220));
        float core = r * 0.2f;
        g2.fill(new Ellipse2D.Float(cx - core, cy - core, core * 2, core * 2));

        if (maxFlash > 0) {   // ring kilat sebentar pas tenaga baru penuh
            float k = 1f - maxFlash / 14f;
            float rr = 14f + 40f * k;
            g2.setStroke(new BasicStroke(1f + 3f * (1f - k)));
            g2.setColor(new Color(255, 240, 180, (int) (220 * (1f - k))));
            g2.draw(new Ellipse2D.Float(cx - rr, cy - rr, rr * 2, rr * 2));
            g2.setStroke(new BasicStroke(1f));
        }

        int bw = gp.tileSize, bh = 4;
        int bx0 = owner.screenX, by0 = owner.screenY + gp.tileSize + BAR_OFFSET;
        g2.setColor(new Color(0, 0, 0, 170));
        g2.fillRect(bx0 - 1, by0 - 1, bw + 2, bh + 2);
        g2.setColor(full && (activeTimer / 4) % 2 == 0 ? Color.WHITE : lerp(FIRE_Y, FIRE_R, t, 1f));
        g2.fillRect(bx0, by0, Math.max(1, (int) (bw * t)), bh);
    }
}
