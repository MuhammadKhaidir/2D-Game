package Entitas;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import Main.GamePanel;

/**
 * Tebasan raksasa Panglima Merah: bulan sabit merah-putih selebar ~3,5 tile yang melaju lurus ke arah hadap Panglima sejauh
 * {@link #RANGE_TILES} tile, menembus apa saja, dan melukai player / pahlawan / pasukan biru yang dilewatinya saat perang.
 * Dibuat oleh Guardian.updateGiantSlash(). Daftar tebasan yang hidup disimpan statis: di-update dari GamePanel.update(),
 * digambar lewat draw list TileM (Y-sort) supaya urutan tumpukannya benar.
 */
public final class GiantSlash {

    public static final int DAMAGE = 500;        // damage ke player (sebelum DEF / armor) dan ke Juggernaut / Nyx / Hellflame
    static final int SPEED = 10;                 // piksel per tick (40 tick = 1 detik)
    static final int RANGE_TILES = 9;            // jarak tempuh
    private static final int GROW_TICKS = 6;     // membesar waktu baru keluar
    private static final int FADE_TICKS = 14;    // memudar di ujung jarak
    private static final double DEPTH_TILES = 1.4, SPAN_TILES = 3.5;   // tebal (searah laju) dan lebar (melintang) tebasan

    private static final List<GiantSlash> ACTIVE = new CopyOnWriteArrayList<>();
    private static BufferedImage[] sprite;       // indeks arah Guardian: 0 bawah, 1 atas, 2 kiri, 3 kanan

    private final GamePanel gp;
    private final Guardian owner;
    private final int dir;
    private final int travelTicks;
    private double px, py;                       // titik tengah di dunia
    private int age = 0;
    private boolean hitPlayer, hitJuggernaut, hitNyx, hitHellflame;
    private boolean hitPendekar;
    private final Set<Guardian> hitGuardians = new HashSet<>();

    private GiantSlash(GamePanel gp, Guardian owner, int dir, double px, double py) {
        this.gp = gp;
        this.owner = owner;
        this.dir = dir;
        this.px = px;
        this.py = py;
        this.travelTicks = RANGE_TILES * gp.tileSize / SPEED;
    }

    // ---------------------------------------------------------------- daftar tebasan

    /** Keluarkan tebasan dari depan Guardian ke arah hadapnya (0 bawah, 1 atas, 2 kiri, 3 kanan). */
    static void spawn(GamePanel gp, Guardian owner, int dir) {
        int ts = gp.tileSize;
        double cx = owner.x + owner.solidArea.x + owner.solidArea.width / 2.0;
        double cy = owner.y + owner.solidArea.y + owner.solidArea.height / 2.0;
        double front = ts * 0.9;
        ACTIVE.add(new GiantSlash(gp, owner, dir, cx + dx(dir) * front, cy + dy(dir) * front));
    }

    public static void updateAll(GamePanel gp) {
        if (!gp.inOutsideWorld()) { ACTIVE.clear(); return; }
        for (GiantSlash s : ACTIVE) {
            s.update();
            if (s.age >= s.travelTicks + FADE_TICKS) ACTIVE.remove(s);
        }
    }

    public static void clear() { ACTIVE.clear(); }

    public static int count() { return ACTIVE.size(); }

    public static GiantSlash at(int i) {
        try { return ACTIVE.get(i); } catch (IndexOutOfBoundsException e) { return null; }
    }

    private static int dx(int dir) { return dir == 2 ? -1 : dir == 3 ? 1 : 0; }

    private static int dy(int dir) { return dir == 0 ? 1 : dir == 1 ? -1 : 0; }

    // ---------------------------------------------------------------- logika

    private void update() {
        age++;
        if (age <= travelTicks) {
            px += dx(dir) * SPEED;
            py += dy(dir) * SPEED;
            if (SwordTaoist.intercepts(gp, hitBox())) {   // Sword Domain: tebasan hancur
                ACTIVE.remove(this);
                return;
            }
            checkHits();
        }
    }

    private Rectangle hitBox() {
        int ts = gp.tileSize;
        int depth = (int) (ts * DEPTH_TILES), span = (int) (ts * SPAN_TILES);
        int w = dir < 2 ? span : depth, h = dir < 2 ? depth : span;
        return new Rectangle((int) px - w / 2, (int) py - h / 2, w, h);
    }

    private static Rectangle box(Entity e) {
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    private void checkHits() {
        Rectangle hb = hitBox();
        player p = gp.player;
        if (!hitPlayer && p != null && !p.isDead && p.solidArea != null && hb.intersects(box(p))) {
            hitPlayer = true;
            owner.hurt(p, DAMAGE);
        }
        Juggernaut j = gp.juggernaut;
        if (!hitJuggernaut && j != null && j.isAlive() && j.solidArea != null && hb.intersects(box(j))) {
            hitJuggernaut = true;
            owner.hurt(j, DAMAGE);
        }
        Nyx n = gp.nyx;
        if (!hitNyx && n != null && n.isAlive() && n.solidArea != null && hb.intersects(box(n))) {
            hitNyx = true;
            owner.hurt(n, DAMAGE);
        }
        Hellflame hf = gp.hellflame;
        if (!hitHellflame && hf != null && hf.isAlive() && hf.solidArea != null && hb.intersects(box(hf))) {
            hitHellflame = true;
            owner.hurt(hf, DAMAGE);
        }
        Pendekar pd = gp.pendekar;
        if (!hitPendekar && pd.isAlive() && hb.intersects(box(pd))) {
            hitPendekar = true;
            owner.hurt(pd, DAMAGE);
        }
        // Panglima juga harus bisa membelah barisan Guardian biru saat perang; di luar perang perilaku lama tetap sama.
        if (gp.kingdomWar != null && gp.kingdomWar.isBattleActive() && gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g == null || g.isHostile() || g.isDead || g.life <= 0 || g.solidArea == null
                        || hitGuardians.contains(g) || !hb.intersects(box(g))) continue;
                hitGuardians.add(g);
                owner.hurt(g, DAMAGE);
            }
        }
    }

    // ---------------------------------------------------------------- gambar

    public int getSortY() { return (int) py + gp.tileSize / 2; }

    public boolean isOnScreen() {
        int ts = gp.tileSize;
        int sx = (int) px - gp.player.x + gp.player.screenX, sy = (int) py - gp.player.y + gp.player.screenY;
        return sx > -4 * ts && sx < gp.screenWidth + 4 * ts && sy > -4 * ts && sy < gp.screenHeight + 4 * ts;
    }

    public void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        double sc = ts / 16.0;
        BufferedImage img = sprites()[dir];
        double grow = Math.min(1.0, 0.4 + 0.6 * (age + 1) / GROW_TICKS);
        int w = (int) (img.getWidth() * sc * grow), h = (int) (img.getHeight() * sc * grow);
        float fade = age <= travelTicks ? 1f : Math.max(0f, 1f - (age - travelTicks) / (float) FADE_TICKS);
        int cx = (int) px - gp.player.x + gp.player.screenX, cy = (int) py - gp.player.y + gp.player.screenY;

        Composite old = g2.getComposite();
        for (int k = 3; k >= 0; k--) {                    // jejak di belakang: makin jauh makin pudar
            double back = k * ts * 0.38;
            int ox = (int) (-dx(dir) * back), oy = (int) (-dy(dir) * back);
            float a = (k == 0 ? 1f : 0.42f / k) * fade;
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a))));
            Gfx.Fx.sprite(g2, img, cx + ox - w / 2, cy + oy - h / 2, w, h);
        }
        g2.setComposite(old);
    }

    // ---------------------------------------------------------------- sprite (digambar lewat kode, tanpa file gambar)

    private static final int ART_W = 22, ART_H = 56;      // ukuran gambar arah kanan, dalam "piksel seni" (1 piksel seni = tile / 16)

    private static synchronized BufferedImage[] sprites() {
        if (sprite != null) return sprite;
        BufferedImage right = new BufferedImage(ART_W, ART_H, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < ART_H; y++) {
            for (int x = 0; x < ART_W; x++) {
                double ox = (x + 0.5 + 6) / 28.0, oy = (y + 0.5 - 28) / 28.0;     // elips luar: sisi depan sabit
                double ix = (x + 0.5 + 14) / 28.0, iy = (y + 0.5 - 28) / 25.0;    // elips dalam: bagian yang "digigit" = sisi tajam
                double t = ox * ox + oy * oy, u = ix * ix + iy * iy;
                if (t > 1.0 || u <= 1.0) continue;
                double dOuter = 1.0 - t, dInner = u - 1.0;
                int rgb;
                if (dOuter < 0.07) rgb = 0x7A0A1E;                 // garis tepi merah tua
                else if (dInner < 0.05) rgb = 0xFFFFFF;            // mata pisau
                else if (dInner < 0.16) rgb = 0xFFD6DC;
                else if (dOuter < 0.20) rgb = 0xD0182E;
                else rgb = 0xFF5A6E;
                right.setRGB(x, y, 0xFF000000 | rgb);
            }
        }
        BufferedImage left = new BufferedImage(ART_W, ART_H, BufferedImage.TYPE_INT_ARGB);
        BufferedImage down = new BufferedImage(ART_H, ART_W, BufferedImage.TYPE_INT_ARGB);
        BufferedImage up = new BufferedImage(ART_H, ART_W, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < ART_H; y++) {
            for (int x = 0; x < ART_W; x++) {
                int c = right.getRGB(x, y);
                left.setRGB(ART_W - 1 - x, y, c);
                down.setRGB(y, x, c);
                up.setRGB(y, ART_W - 1 - x, c);
            }
        }
        sprite = new BufferedImage[] { down, up, left, right };
        return sprite;
    }
}
