package Gfx;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;

/**
 * Pintu masuk efek grafis untuk kode gambar entity / tile. Semua koordinat = "layar pra-zoom"
 * (duniaX - player.x + player.screenX), persis yang sudah dipakai kode gambar lama.
 * Kalau grafis dimatikan (F8) atau dipanggil di luar frame dunia, hasilnya sama dengan gambar biasa.
 */
public final class Fx {

    private Fx() {}

    /** renderer yang sedang merekam frame dunia; null = efek mati */
    static Renderer active;
    private static boolean flat = false;
    private static boolean unrecorded = false;

    /** Geseran (px) yang ditambahkan ke posisi sprite yang dicatat; dipakai player.draw() saat kamera diinterpolasi. */
    public static float shiftX = 0f, shiftY = 0f;

    /** true = sprite digambar tanpa bayangan / pantulan (mis. badan yang separuh tenggelam). */
    public static void unrecorded(boolean on) { unrecorded = on; }

    /** Sprite makhluk hidup: digambar apa adanya, lalu dicatat supaya punya bayangan + pantulan. */
    public static void sprite(Graphics2D g, Image img, int x, int y, int w, int h) {
        if (active != null && !unrecorded) active.record(g, img, x, y, w, h, false);
        g.drawImage(img, x, y, w, h, null);
    }

    /** Sprite yang mengapung di air: tetap dipantulkan, tapi tidak melempar bayangan siluet. */
    public static void floating(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        if (active != null) active.recordFloating(g, img, x, y, w, h);
        g.drawImage(img, x, y, w, h, null);
    }

    public static void sprite(Graphics2D g, BufferedImage img, int x, int y) {
        if (img == null) return;
        sprite(g, img, x, y, img.getWidth(), img.getHeight());
    }

    /** Benda diam (pohon, batu, rumah): diberi shading volume + rim light, lalu dicatat untuk bayangan. */
    public static void prop(Graphics2D g, Image img, int x, int y, int w, int h) {
        Renderer r = active;
        if (r == null || flat || !(img instanceof BufferedImage) || SpriteCache.shape((BufferedImage) img).ground) {
            g.drawImage(img, x, y, w, h, null);
            return;
        }
        r.record(g, img, x, y, w, h, true);
        g.drawImage(SpriteCache.volume((BufferedImage) img, w), x, y, w, h, null);
    }

    /** true selama menggambar benda yang rata di tanah (jembatan, kerikil): tanpa bayangan / volume. */
    public static void flat(boolean on) { flat = on; }

    /** Bayangan kontak di kaki. Efek mati = oval keras seperti semula (pakai warna Graphics saat ini). */
    public static void oval(Graphics2D g, int x, int y, int w, int h) {
        if (active == null || g.getColor().getRed() > 60) {
            g.fillOval(x, y, w, h);
            return;
        }
        Composite old = g.getComposite();
        float a = old instanceof AlphaComposite ? ((AlphaComposite) old).getAlpha() : 1f;
        float colorA = g.getColor().getAlpha() / 255f;
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, a * colorA * 1.5f)));
        int gx = Math.round(w * 0.18f), gy = Math.round(h * 0.22f);
        g.drawImage(SpriteCache.softOval(), x - gx, y - gy, w + gx * 2, h + gy * 2, null);
        g.setComposite(old);
    }

    /** Tile air yang barusan digambar (dipakai efek tebing, kilau, dan pantulan). */
    public static void water(Graphics2D g, int x, int y, int size) {
        if (active != null) active.waterTile(g, x, y, size);
    }

    /** Bangunan yang punya jendela / pintu menyala di malam hari. */
    public static void building(int tileIndex, int x, int y, int w, int h) {
        if (active != null) active.buildingLights(tileIndex, x, y, w, h);
    }

    /** Pendar kristal; (x, y) = koordinat DUNIA. */
    public static void crystal(int worldX, int worldY, boolean cursed) {
        if (active != null) active.crystalLight(worldX, worldY, cursed);
    }
}
