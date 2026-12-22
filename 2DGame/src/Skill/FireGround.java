package Skill;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

import Main.GamePanel;

/**
 * Tanah terbakar: bekas ledakan Fireball (sihir F player dan Wizard) yang tetap "panas" beberapa detik.
 *
 * Satu "patch" = lingkaran di tanah. Urutannya: tanah membara merah dari tengah keluar -> bara merahnya
 * meredup -> tersisa bekas gosong yang memudar pelan. Nggak ada lidah api, bara melayang, atau asap.
 *
 * Patch cuma urusan tampilan + jam. Siapa yang kena panasnya diurus pemilik patch lewat `Tick`: dipanggil tiap
 * TICK_FRAMES frame (0,5 detik) selama tanah masih membara. Jadi tanah Wizard bisa bakar player, tanah Fireball
 * player bakar musuh, tanpa FireGround perlu tau daftar target.
 *
 * Digambar di lapisan tanah (di bawah karakter, di atas tile) — lihat hook GamePanel. Patch hilang kalau player
 * pindah dunia (keluar-masuk rumah / domain) dan nggak pernah muncul di atas air.
 */
public final class FireGround {

    /** Dipanggil tiap TICK_FRAMES selama tanah membara. Di sini pemilik patch ngasih damage / bakar target di dalam patch. */
    public interface Tick { void onTick(Patch p); }

    public static final int TICK_FRAMES = 20;           // 0,5 detik (FPS game = 40)
    private static final int GROW_FRAMES = 14;          // bara merah menyebar dari tengah
    private static final int FADE_FRAMES = 36;          // bara merah meredup pelan sebelum padam
    private static final int SCORCH_EXTRA = 100;        // bekas gosong bertahan segini lama setelah bara padam
    private static final int MAX_PATCHES = 14;

    private static final Color DARK = new Color(24, 12, 7);

    // ───────────────────────── Patch ─────────────────────────

    public static final class Patch {
        public final float x, y;        // pusat (koordinat dunia)
        public final float radius;      // radius tanah terbakar (px); dipakai juga buat nentuin siapa yang kena
        public final float power;       // 0..1, kuat tembakan asalnya
        public final int life;          // lama tanah membara (frame)
        public int age;
        final Tick hook;

        // bentuk acak tetap (dibuat sekali, jadi bekas gosong nggak "loncat-loncat" tiap frame)
        final int nBlobs;
        final float[] sbx, sby, sbr;

        Patch(float x, float y, float radius, float power, int life, Tick hook) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.power = power;
            this.life = Math.max(1, life);
            this.hook = hook;

            Random rnd = new Random(Double.doubleToLongBits(x * 31.7 + y) ^ System.nanoTime());

            nBlobs = 8;   // bercak gosong tidak beraturan, biar bukan lingkaran sempurna
            sbx = new float[nBlobs]; sby = new float[nBlobs]; sbr = new float[nBlobs];
            for (int i = 0; i < nBlobs; i++) {
                double ang = rnd.nextDouble() * Math.PI * 2;
                float d = radius * (0.15f + 0.55f * rnd.nextFloat());
                sbx[i] = (float) Math.cos(ang) * d;
                sby[i] = (float) Math.sin(ang) * d;
                sbr[i] = radius * (0.32f + 0.22f * rnd.nextFloat());
            }
        }

        public boolean isBurning() { return age < life; }

        /** Titik dunia (wx, wy) ada di dalam tanah terbakar? `pad` melebarkan area (misal setengah lebar badan target). */
        public boolean contains(float wx, float wy, float pad) {
            return Math.hypot(wx - x, wy - y) <= radius * 0.9f + pad;
        }

        /** Gambar patch di titik layar (cx, cy). Antialiasing sudah dinyalakan pemanggil. */
        void draw(Graphics2D g2, float cx, float cy) {
            boolean burning = age < life;
            float grow = Math.min(1f, age / (float) GROW_FRAMES);
            float fade = burning ? Math.min(1f, (life - age) / (float) FADE_FRAMES) : 0f;
            float scorchK = burning ? 1f : Math.max(0f, 1f - (age - life) / (float) SCORCH_EXTRA);
            float R = radius;

            // 1. bekas gosong (paling bawah)
            float sk = scorchK * Math.min(1f, age / 8f) * (0.55f + 0.45f * power);
            BurnFx.glow(g2, cx, cy, R * 0.95f, DARK, 0.40f * sk);
            for (int i = 0; i < nBlobs; i++) BurnFx.glow(g2, cx + sbx[i], cy + sby[i], sbr[i], DARK, 0.34f * sk);

            // 2. tanah membara merah, berdenyut pelan
            if (burning) {
                float flick = 0.88f + 0.12f * (float) Math.sin(age * 0.31f);
                float glowK = grow * Math.min(1f, fade * 1.5f);
                BurnFx.glow(g2, cx, cy, R * 1.05f * flick, BurnFx.RED, 0.40f * glowK);
                BurnFx.glow(g2, cx, cy, R * 0.60f * flick, BurnFx.RED, 0.30f * glowK);
            }
        }
    }

    // ───────────────────────── Manager ─────────────────────────

    private final GamePanel gp;
    // CopyOnWrite: thread update nambah/hapus patch, thread gambar cuma baca (patch sedikit, jadi murah)
    private final List<Patch> patches = new CopyOnWriteArrayList<>();
    private String lastCtx = "";

    public FireGround(GamePanel gp) {
        this.gp = gp;
    }

    /** Nama "dunia" sekarang: luar / rumah / domain tertentu. Patch cuma hidup di dunia tempat dia lahir. */
    private String world() {
        String dom = gp.domainManager != null ? gp.domainManager.getActiveDomainId() : null;
        return gp.gameState.name() + ":" + (dom == null ? "" : dom);
    }

    private boolean inWorldState() {
        return gp.gameState == GamePanel.GameState.OUTSIDE
                || gp.gameState == GamePanel.GameState.INSIDE
                || gp.gameState == GamePanel.GameState.DOMAIN;
    }

    private boolean overWater(float x, float y) {
        if (gp.gameState != GamePanel.GameState.OUTSIDE || gp.waterBoxes == null) return false;
        Rectangle probe = new Rectangle((int) x - 6, (int) y - 6, 12, 12);
        for (Rectangle r : gp.objCol.objects.near(probe)) {
            if (r.intersects(probe) && gp.waterBoxes.contains(r)) return true;
        }
        return false;
    }

    /**
     * Nyalakan tanah di (x, y) dunia. radius px, power 0..1, life = lama membara (frame).
     * Null kalau titiknya di atas air (api padam). `hook` boleh null (cuma hiasan).
     */
    public Patch add(float x, float y, float radius, float power, int life, Tick hook) {
        if (radius < 8f || overWater(x, y)) return null;
        if (inWorldState()) lastCtx = world();
        while (patches.size() >= MAX_PATCHES) patches.remove(0);
        Patch p = new Patch(x, y, radius, Math.max(0f, Math.min(1f, power)), life, hook);
        patches.add(p);
        return p;
    }

    public void clear() {
        patches.clear();
    }

    public void update() {
        if (patches.isEmpty()) return;
        if (inWorldState()) {   // state lain (DIALOG dll) nggak dianggap pindah dunia
            String w = world();
            if (!w.equals(lastCtx)) {
                patches.clear();   // pindah dunia: tanah terbakar di dunia lama lenyap
                lastCtx = w;
                return;
            }
        }
        for (int i = patches.size() - 1; i >= 0; i--) {
            Patch p = patches.get(i);
            p.age++;
            if (p.hook != null && p.age < p.life && p.age % TICK_FRAMES == 0) p.hook.onTick(p);
            if (p.age >= p.life + SCORCH_EXTRA) patches.remove(i);
        }
    }

    public void draw(Graphics2D g2) {
        if (patches.isEmpty() || gp.player == null) return;
        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (Patch p : patches) {
            float cx = p.x - gp.player.x + gp.player.screenX;
            float cy = p.y - gp.player.y + gp.player.screenY;
            float m = p.radius * 1.1f;   // margin: cahaya merah sedikit melebar dari lingkaran
            if (cx + m < 0 || cx - m > gp.screenWidth || cy + m < 0 || cy - m > gp.screenHeight) continue;
            p.draw(g2, cx, cy);
        }
        if (oldAA != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA);
    }
}
