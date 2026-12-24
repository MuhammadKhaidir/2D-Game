package Entitas;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Kepala player jadi tengkorak mata merah selama Red Skull Amulet dipakai.
 * Layer 64x64 per frame, sejajar sama sprite body (sama kayak layer "head" armor).
 * Sprite dibikin oleh tools/generate_kepala_tengkorak.py.
 */
final class RedSkullHead {
    private static final Map<String, BufferedImage> CACHE = new HashMap<>();

    private RedSkullHead() { }

    /** state & arah sama kayak PlayerArmor; null kalau arahnya gak punya sprite (mis. "emote"). */
    static BufferedImage get(String state, int frameIndex, String direction) {
        String key = state + "_" + direction + "_" + (frameIndex + 1);
        if (CACHE.containsKey(key)) return CACHE.get(key);
        BufferedImage img = null;
        try {
            java.net.URL url = RedSkullHead.class.getResource("/Aset/RedSkullHead/head_" + key + ".png");
            if (url != null) img = ImageIO.read(url);
            else System.err.println("[RedSkullHead] sprite gak ketemu: " + key + " - Refresh project di Eclipse");
        } catch (Exception e) {
            System.err.println("[RedSkullHead] gagal baca: " + key);
        }
        CACHE.put(key, img);
        return img;
    }
}
