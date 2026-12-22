package Skill;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Entitas.Entity;
import Entitas.Guardian;
import Entitas.player;
import Main.GamePanel;
import World.DomainManager;

/**
 * Dasar semua sihir (Fireball, Thunder Strike, ...).
 *
 * Alur sihir:  tekan tombol -> POSE CAST (pose pukulan player yang sudah ada, frame 0..3, cuma gerak & serang dikunci
 * sebentar) -> pada frame castReleaseAt sihir DILEPAS (release()) -> efek sihir jalan sendiri sampai habis (tick() /
 * drawEffect()) -> skill selesai.
 *
 * Semua visual digambar pakai Graphics2D, jadi nggak butuh aset baru. FPS game = 40.
 */
public abstract class SkillSpell extends Skill {

    // ── Pose cast (frame) ──
    protected int castTimer = 0;
    protected int castLockFrames = 16;   // lama pose cast (gerak & serang dikunci)
    protected int castReleaseAt = 9;     // frame sihir dilepas (pose sudah di frame "dorong tangan")

    private final int barOffset;
    private final Color barColor;

    protected final Random rng = new Random();

    protected SkillSpell(GamePanel gp, player owner, int barOffset, Color barColor) {
        super(gp, owner);
        this.barOffset = barOffset;
        this.barColor = barColor;
        activeDuration = 1200; // cuma pengaman (30 detik); skill selesai sendiri begitu efeknya habis
    }

    // ───────────────────────── Hook buat subclass ─────────────────────────

    protected abstract void begin();                    // reset state pas cast mulai
    protected abstract void release();                  // sihir dilepas
    protected abstract void tick();                     // update efek tiap frame
    protected abstract boolean effectAlive();           // efek masih ada? (cast selesai + efek habis => skill selesai)
    protected abstract void drawEffect(Graphics2D g2);  // gambar efek di dunia
    protected abstract Color glowColor();               // warna cahaya di tangan pas ngecas

    /** Dipanggil tiap frame tepat sebelum sihir dilepas. True = tahan pose cast (sihir yang bisa di-charge); default: langsung lepas. */
    protected boolean holdCast() { return false; }

    /** True = bar cooldown disembunyikan (misal lagi ngecas, bar-nya diganti bar charge). */
    protected boolean suppressCooldownBar() { return false; }

    // ───────────────────────── Siklus skill ─────────────────────────

    @Override
    public void activate() {
        if (!owner.canCastSpell()) return;   // mati / berenang / lompat / lagi nyerang / wujud ras / SkillV
        super.activate();
    }

    @Override
    protected final void onActivate() {
        castTimer = 0;
        sparks.clear();
        begin();
    }

    @Override
    protected final void onActiveUpdate() {
        if (castTimer < castLockFrames) {
            if (castTimer == castReleaseAt - 1 && holdCast()) {
                // pose ditahan di frame "dorong tangan" selama holdCast() true (Fireball: ngumpulin tenaga)
            } else {
                castTimer++;
                if (castTimer == castReleaseAt) release();
            }
        }
        tick();
        tickSparks();
        if (castTimer >= castLockFrames && !effectAlive() && sparks.isEmpty()) {
            isActive = false;
            activeTimer = 0;
        }
    }

    @Override
    protected void onEnd() {
        sparks.clear();
    }

    /** True selama pose cast (player.update ngunci gerak & serang). */
    public boolean isCastLocked() {
        return isActive && castTimer < castLockFrames;
    }

    /** Frame pukulan (0-3) buat pose cast; -1 kalau lagi nggak ngecas. player.draw() yang menggambarnya. */
    public int getCastPoseFrame() {
        if (!isCastLocked()) return -1;
        if (castTimer < castReleaseAt) return Math.min(2, castTimer * 3 / castReleaseAt);
        return 3;
    }

    // ───────────────────────── Gambar ─────────────────────────

    @Override
    public void draw(Graphics2D g2) {
        if (isActive) {
            Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (isCastLocked()) drawHandGlow(g2);
            drawEffect(g2);
            if (oldAA != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA);
        }
        drawCooldownBar(g2);
    }

    @Override
    protected void onDraw(Graphics2D g2) { /* semua digambar di draw() */ }

    /** Bola cahaya di depan tangan player: membesar pas ngumpulin tenaga, memudar sesudah dilepas. */
    private void drawHandGlow(Graphics2D g2) {
        float t = castTimer < castReleaseAt
                ? castTimer / (float) castReleaseAt
                : 1f - (castTimer - castReleaseAt) / (float) Math.max(1, castLockFrames - castReleaseAt);
        int[] d = dirVec();
        float cx = owner.screenX + gp.tileSize / 2f + d[0] * 20f;
        float cy = owner.screenY + gp.tileSize / 2f + d[1] * 20f - 4f;
        float flicker = 0.9f + rng.nextFloat() * 0.2f;
        glow(g2, cx, cy, (10f + 22f * t) * flicker, glowColor(), 0.55f * Math.max(0f, t));
        glow(g2, cx, cy, (4f + 8f * t) * flicker, Color.WHITE, 0.9f * Math.max(0f, t));
    }

    private void drawCooldownBar(Graphics2D g2) {
        if (cooldown <= 0 || suppressCooldownBar()) return; // bar cuma muncul pas cooldown, biar layar nggak penuh bar
        int bw = gp.tileSize, bh = 3;
        int bx = owner.screenX, by = owner.screenY + gp.tileSize + barOffset;
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRect(bx, by, bw, bh);
        g2.setColor(barColor);
        g2.fillRect(bx, by, (int) (bw * getCooldownPercent()), bh);
    }

    // ───────────────────────── Helper umum ─────────────────────────

    /** Vektor arah hadap player: {dx, dy}. */
    protected int[] dirVec() {
        String d = owner.direction;
        if ("up".equals(d))    return new int[] { 0, -1 };
        if ("left".equals(d))  return new int[] { -1, 0 };
        if ("right".equals(d)) return new int[] { 1, 0 };
        return new int[] { 0, 1 };
    }

    /** Titik tengah player di koordinat dunia. */
    protected float ownerCx() { return owner.x + owner.solidArea.x + owner.solidArea.width / 2f; }
    protected float ownerCy() { return owner.y + owner.solidArea.y + owner.solidArea.height / 2f; }

    /** Koordinat dunia -> layar. */
    protected float sx(float wx) { return wx - owner.x + owner.screenX; }
    protected float sy(float wy) { return wy - owner.y + owner.screenY; }

    /** Damage sihir: minimal `base`, atau ATK player x `mult` kalau itu lebih besar (jadi tetap berguna pas player makin kuat). */
    protected int spellDamage(int base, float mult) {
        return Math.max(base, Math.round(owner.getTotalDamage() * mult));
    }

    /** Semua target yang bisa kena sihir: monster dunia luar, Guardian merah (musuh), dan monster domain yang lagi aktif. */
    protected List<Entity> targets() {
        List<Entity> out = new ArrayList<>();
        for (Entity m : gp.outsideMonsters()) {
            if (m != null && !m.isDead) out.add(m);
        }
        if (gp.inOutsideWorld() && gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g != null && !g.isDead && g.isHostile()) out.add(g);   // Guardian biru itu sekutu, jangan kena
            }
        }
        DomainManager dm = gp.domainManager;
        if (dm != null && gp.gameState == GamePanel.GameState.DOMAIN) {
            addLiving(out, dm.getSkeletons());
            addLiving(out, dm.getGolemites());
            addLiving(out, dm.getGolems());
            addLiving(out, dm.getDrownedSoldiers());
            addLiving(out, dm.getRoomSkeletons());
            if (dm.getBossSkeleton() != null && !dm.getBossSkeleton().isDead) out.add(dm.getBossSkeleton());
        }
        return out;
    }

    private static void addLiving(List<Entity> out, List<? extends Entity> src) {
        if (src == null) return;
        for (Entity e : src) {
            if (e != null && !e.isDead) out.add(e);
        }
    }

    protected Rectangle boxOf(Entity e) {
        if (e instanceof Guardian) return ((Guardian) e).getHitBox();
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    protected float[] centerOf(Entity e) {
        Rectangle b = boxOf(e);
        return new float[] { (float) b.getCenterX(), (float) b.getCenterY() };
    }

    protected void hurt(Entity e, int dmg) {
        if (e == null || e.isDead || dmg <= 0) return;
        e.takeDamage(dmg, owner);
    }

    /** True kalau titik dunia (wx, wy) nabrak collision dunia. Air nggak menghalangi sihir (bisa nembak lewat sungai). */
    protected boolean blockedAt(float wx, float wy) {
        Rectangle box = new Rectangle((int) wx - 5, (int) wy - 5, 10, 10);
        switch (gp.gameState) {
            case INSIDE: return gp.houseManager != null && gp.houseManager.checkCollision(box);
            case DOMAIN: return gp.domainManager != null && gp.domainManager.checkCollision(box);
            default:
                for (Rectangle obj : gp.objCol.objects.near(box)) {
                    if (box.intersects(obj) && !gp.waterBoxes.contains(obj)) return true;
                }
                return false;
        }
    }

    // ───────────────────────── Partikel ─────────────────────────

    protected static final class Spark {
        float x, y, vx, vy, size, drag;
        int life, maxLife;
        Color c0, c1;   // warna awal -> akhir (di-lerp sesuai umur)
    }

    protected final List<Spark> sparks = new ArrayList<>();
    private static final int MAX_SPARKS = 260;

    protected void spawnSpark(float x, float y, float vx, float vy, float size, int life, Color c0, Color c1, float drag) {
        if (sparks.size() >= MAX_SPARKS) return;
        Spark s = new Spark();
        s.x = x; s.y = y; s.vx = vx; s.vy = vy;
        s.size = size; s.maxLife = s.life = Math.max(1, life);
        s.c0 = c0; s.c1 = c1; s.drag = drag;
        sparks.add(s);
    }

    private void tickSparks() {
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark s = sparks.get(i);
            s.x += s.vx;
            s.y += s.vy;
            s.vx *= s.drag;
            s.vy *= s.drag;
            if (--s.life <= 0) sparks.remove(i);
        }
    }

    protected void drawSparks(Graphics2D g2) {
        for (Spark s : sparks) {
            float age = 1f - s.life / (float) s.maxLife;          // 0 baru lahir -> 1 mau mati
            float a = Math.max(0f, 1f - age * age);
            Color c = lerp(s.c0, s.c1, age, a);
            float r = s.size * (1f - 0.55f * age);
            g2.setColor(c);
            g2.fill(new Ellipse2D.Float(sx(s.x) - r, sy(s.y) - r, r * 2, r * 2));
        }
    }

    protected static Color lerp(Color a, Color b, float t, float alpha) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (a.getRed()   + (b.getRed()   - a.getRed())   * t);
        int g = (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t);
        int bl = (int) (a.getBlue() + (b.getBlue()  - a.getBlue())  * t);
        return new Color(r, g, bl, Math.max(0, Math.min(255, (int) (alpha * 255))));
    }

    /** Cahaya bulat lembut (gradien radial) di koordinat LAYAR. */
    protected void glow(Graphics2D g2, float cx, float cy, float r, Color c, float alpha) {
        if (r < 1f || alpha <= 0f) return;
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        g2.setPaint(new RadialGradientPaint(cx, cy, r, new float[] { 0f, 1f },
                new Color[] { new Color(c.getRed(), c.getGreen(), c.getBlue(), a),
                              new Color(c.getRed(), c.getGreen(), c.getBlue(), 0) }));
        g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }
}
