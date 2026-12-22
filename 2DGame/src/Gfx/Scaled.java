package Gfx;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cache gambar yang sudah diperkecil ke ukuran tampilnya. Banyak aset tile / benda aslinya sangat besar
 * (sampai 3000x3000) padahal digambar seukuran puluhan pixel; kalau diskalakan ulang tiap frame, itu pemakan FPS
 * terbesar. Di sini tiap ukuran cukup dihitung sekali, setelah itu tinggal disalin 1:1.
 *
 * HANYA untuk gambar yang isinya tidak pernah diubah setelah dibuat (aset yang di-load dari file).
 */
public final class Scaled {

    private static final int MAX_SIDE = 1024;                // batas sisi gambar cache; gambar besar tetap dicache dalam resolusi aman
    private static final long MAX_PIXELS = 24_000_000L;      // batas cache sekitar 96 MB

    /** Cache LRU berbobot piksel: buang entri tertua satu per satu, jangan kosongkan seluruh cache sekaligus. */
    private static final ReferenceQueue<BufferedImage> COLLECTED = new ReferenceQueue<>();
    private static final LinkedHashMap<CacheKey, BufferedImage> CACHE = new LinkedHashMap<>(256, 0.75f, true);
    private static long pixels = 0;

    /** Kunci lemah agar cache tidak menahan aset yang sudah tidak dipakai. */
    private static final class CacheKey extends WeakReference<BufferedImage> {
        final long sizeKey;
        final int hash;

        CacheKey(BufferedImage source, long sizeKey, ReferenceQueue<BufferedImage> queue) {
            super(source, queue);
            this.sizeKey = sizeKey;
            this.hash = 31 * System.identityHashCode(source) + Long.hashCode(sizeKey);
        }

        @Override public int hashCode() { return hash; }

        @Override public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof CacheKey)) return false;
            CacheKey other = (CacheKey) obj;
            BufferedImage source = get();
            return source != null && source == other.get() && sizeKey == other.sizeKey;
        }
    }

    private Scaled() {}

    /** Sama hasilnya dengan g.drawImage(img, x, y, w, h, null), tapi lewat cache. */
    public static void draw(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        draw(g, img, x, y, w, h, false);
    }

    static void draw(Graphics2D g, BufferedImage img, int x, int y, int w, int h, boolean shaded) {
        AffineTransform t = g.getTransform();
        double sx = Math.abs(t.getScaleX()), sy = Math.abs(t.getScaleY());
        if (t.getShearX() != 0 || t.getShearY() != 0 || w <= 0 || h <= 0 || sx <= 0 || sy <= 0) {
            g.drawImage(shaded ? SpriteCache.volume(img, w) : img, x, y, w, h, null);
            return;
        }

        // Ukuran cache TIDAK mengikuti zoom: cuma 2 tingkat (1x, atau 2x saat zoom in). Jadi scroll zoom
        // tidak membuat ulang semua gambar. Aset asli yang lebih kecil tidak perlu diperbesar di cache.
        int level = Math.max(sx, sy) > 1.05 ? 2 : 1;
        int dw = Math.max(1, Math.min(w * level, Math.max(w, img.getWidth())));
        int dh = Math.max(1, Math.min(h * level, Math.max(h, img.getHeight())));
        double fit = Math.min(1.0, MAX_SIDE / (double) Math.max(dw, dh));
        if (fit < 1.0) {
            dw = Math.max(1, (int) Math.round(dw * fit));
            dh = Math.max(1, (int) Math.round(dh * fit));
        }
        g.drawImage(get(img, dw, dh, shaded, w), x, y, w, h, null);
    }

    private static synchronized BufferedImage get(BufferedImage img, int w, int h, boolean shaded, int drawWidth) {
        removeCollected();
        long key = ((long) w << 32) | ((long) h << 1) | (shaded ? 1 : 0);
        BufferedImage out = CACHE.get(new CacheKey(img, key, null));
        if (out != null) return out;

        out = resize(img, w, h, BufferedImage.TYPE_INT_ARGB);
        if (shaded) out = SpriteCache.shade(out, drawWidth);
        out = optimize(out);

        long added = (long) w * h;
        // LRU eviction menjaga batas memori tanpa spike besar akibat CACHE.clear() dan rebuild semua sprite.
        Iterator<Map.Entry<CacheKey, BufferedImage>> it = CACHE.entrySet().iterator();
        while (pixels + added > MAX_PIXELS && it.hasNext()) {
            BufferedImage old = it.next().getValue();
            pixels -= (long) old.getWidth() * old.getHeight();
            it.remove();
        }
        if (added <= MAX_PIXELS) {
            CACHE.put(new CacheKey(img, key, COLLECTED), out);
            pixels += added;
        }
        return out;
    }

    private static void removeCollected() {
        CacheKey dead;
        while ((dead = (CacheKey) COLLECTED.poll()) != null) {
            BufferedImage removed = CACHE.remove(dead);
            if (removed != null) pixels -= (long) removed.getWidth() * removed.getHeight();
        }
        if (pixels < 0) pixels = 0;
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
