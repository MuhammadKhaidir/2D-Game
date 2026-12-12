package Gfx;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Cache gambar yang sudah diperkecil ke ukuran tampilnya. Banyak aset tile / benda aslinya sangat besar
 * (sampai 3000x3000) padahal digambar seukuran puluhan pixel; kalau diskalakan ulang tiap frame, itu pemakan FPS
 * terbesar. Di sini tiap ukuran cukup dihitung sekali, setelah itu tinggal disalin 1:1.
 *
 * HANYA untuk gambar yang isinya tidak pernah diubah setelah dibuat (aset yang di-load dari file).
 */
public final class Scaled {

    private static final int MAX_SIDE = 768;                 // lebih besar dari ini: gambar langsung saja
    private static final long MAX_PIXELS = 24_000_000L;      // batas memori (~96 MB), lewat itu cache dikosongkan

    private static final Map<BufferedImage, Map<Long, BufferedImage>> CACHE = new IdentityHashMap<>();
    private static long pixels = 0;

    private Scaled() {}

    /** Sama hasilnya dengan g.drawImage(img, x, y, w, h, null), tapi lewat cache. */
    public static void draw(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        draw(g, img, x, y, w, h, false);
    }

    static void draw(Graphics2D g, BufferedImage img, int x, int y, int w, int h, boolean shaded) {
        AffineTransform t = g.getTransform();
        double sx = t.getScaleX(), sy = t.getScaleY();
        int dw = (int) Math.round(w * sx), dh = (int) Math.round(h * sy);
        if (t.getShearX() != 0 || t.getShearY() != 0 || dw <= 0 || dh <= 0 || dw > MAX_SIDE || dh > MAX_SIDE) {
            g.drawImage(shaded ? SpriteCache.volume(img, w) : img, x, y, w, h, null);
            return;
        }
        g.drawImage(get(img, dw, dh, shaded), x, y, w, h, null);
    }

    private static BufferedImage get(BufferedImage img, int w, int h, boolean shaded) {
        Long key = ((long) w << 32) | ((long) h << 1) | (shaded ? 1 : 0);
        Map<Long, BufferedImage> sizes = CACHE.get(img);
        BufferedImage out = sizes == null ? null : sizes.get(key);
        if (out != null) return out;

        out = resize(img, w, h, BufferedImage.TYPE_INT_ARGB);
        if (shaded) out = SpriteCache.shade(out, w);
        out = optimize(out);

        pixels += (long) w * h;
        if (pixels > MAX_PIXELS) {
            CACHE.clear();
            pixels = (long) w * h;
        }
        CACHE.computeIfAbsent(img, k -> new HashMap<>()).put(key, out);
        return out;
    }

    private static BufferedImage resize(BufferedImage src, int w, int h, int type) {
        BufferedImage out = new BufferedImage(w, h, type);
        Graphics2D g = out.createGraphics();                 // default = nearest neighbor, sama seperti waktu di layar
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /** Tanpa pixel transparan: simpan sebagai RGB (paling cepat disalin). Selain itu ARGB premultiplied. */
    private static BufferedImage optimize(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        int type = BufferedImage.TYPE_INT_RGB;
        for (int c : px)
            if ((c >>> 24) != 255) { type = BufferedImage.TYPE_INT_ARGB_PRE; break; }
        return resize(img, w, h, type);
    }
}
