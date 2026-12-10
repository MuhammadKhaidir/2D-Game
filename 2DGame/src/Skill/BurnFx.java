package Skill;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;

/**
 * Efek merah yang dipakai bareng: cahaya merah lembut (gradien radial) dan cahaya merah di sekeliling badan
 * karakter yang lagi kebakar (dipakai player.draw()). Nggak ada lidah api, bara, atau asap. Semua digambar pakai
 * Graphics2D, nggak ada aset baru, dan tanpa state (animasi dihitung dari `age` frame) jadi aman dipanggil dari
 * mana saja. FPS game = 40.
 */
public final class BurnFx {

    private BurnFx() { }

    public static final Color RED = new Color(205, 48, 14);

    // ───────────────────────── Warna & cahaya ─────────────────────────

    private static int a255(float a) {
        return Math.max(0, Math.min(255, Math.round(a * 255f)));
    }

    public static Color rgba(Color c, float alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a255(alpha));
    }

    /** Cahaya bulat lembut (gradien radial) di koordinat LAYAR. */
    public static void glow(Graphics2D g2, float cx, float cy, float r, Color c, float alpha) {
        if (r < 1f || alpha <= 0f) return;
        g2.setPaint(new RadialGradientPaint(cx, cy, r, new float[] { 0f, 1f },
                new Color[] { rgba(c, alpha), rgba(c, 0f) }));
        g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }

    // ───────────────────────── Karakter yang kebakar ─────────────────────────

    /**
     * Cahaya merah berdenyut di sekeliling badan yang lagi kebakar.
     *
     * @param cx     tengah badan (layar)
     * @param feetY  posisi kaki (layar)
     * @param bodyW  lebar badan (px), nggak dipakai lagi tapi tanda tangan method dibiarkan sama
     * @param bodyH  tinggi badan (px)
     * @param age    umur efek (frame), buat animasi
     * @param k      intensitas 0..1 (membesar di awal, mengecil pas mau padam)
     */
    public static void drawBody(Graphics2D g2, float cx, float feetY, float bodyW, float bodyH, int age, float k) {
        if (k <= 0.01f) return;
        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        float midY = feetY - bodyH * 0.5f;
        float flick = 0.85f + 0.15f * (float) Math.sin(age * 0.45f);
        glow(g2, cx, midY, bodyH * 1.05f * flick, RED, 0.34f * k);
        glow(g2, cx, midY, bodyH * 0.55f * flick, RED, 0.22f * k);

        if (oldAA != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA);
    }
}
