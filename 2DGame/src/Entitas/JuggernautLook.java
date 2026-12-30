package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.IdentityHashMap;

import javax.imageio.ImageIO;

/**
 * Tampilan Juggernaut: berserker Viking raksasa (rambut pirang panjang, janggut kepang, lengan terbuka bertato, zirah kulit,
 * mantel bulu, sabuk besar, kapak dua mata). Sprite sheet-nya ada di src/Aset/Juggernaut, dibuat oleh
 * tools/generate_juggernaut.py. Tiap sheet: baris = arah, kolom = frame, satu frame 192x192 digambar 1:1 (piksel sprite 2x2, badan setinggi HEIGHT).
 * Set "Empty" = tanpa kapak di tangan (dipakai selagi kapaknya dilempar).
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan.
 */
final class JuggernautLook {

    static final int SIZE = 192;                        // ukuran satu frame
    static final int FOOT_X = 96, FOOT_Y = 156;         // titik telapak kaki di dalam frame
    static final int HEIGHT = 78;                       // tinggi badan dari kaki ke ubun-ubun (sprite sudah diperkecil, pikselnya 2x2)

    static final int IDLE_FRAMES = 4;
    static final int WALK_FRAMES = 6;
    static final int RUN_FRAMES = 8;
    static final int JUMP_FRAMES = 3;                   // jongkok, di udara, hantam tanah
    static final int PUNCH_FRAMES = 8;                  // satu tebasan kanan ke kiri; ancang-ancang 0-3, hantaman di frame 5
    static final int THROW_SWING_FRAMES = 4;          // ayunan lempar kapak
    static final int DEATH_FRAMES = 6;
    static final int TAUNT_FRAMES = 4;                  // ancang-ancang (0-1), teriak (2-3)
    static final int SMASH_FRAMES = 8;                  // Hantaman Bumi: angkat ke belakang (0-2), ayun (3-4), kena (5), tahan, bangkit

    private static JuggernautLook instance;

    final BufferedImage[][] idleAnim = load("idle", IDLE_FRAMES);
    final BufferedImage[][] walk = load("walk", WALK_FRAMES);
    final BufferedImage[][] run = load("run", RUN_FRAMES);
    final BufferedImage[][] runShort = load("run_short", RUN_FRAMES);
    final BufferedImage[][] runLong = load("run_long", RUN_FRAMES);
    final BufferedImage[][] jump = load("jump", JUMP_FRAMES);
    final BufferedImage[][] punch = load("attack", PUNCH_FRAMES);
    final BufferedImage[][] throwSwing = load("throw", THROW_SWING_FRAMES);
    final BufferedImage[][] throwSwingEmpty = load("throw_empty", THROW_SWING_FRAMES);
    final BufferedImage[][] death = load("death", DEATH_FRAMES);
    final BufferedImage[][] smash = load("smash", SMASH_FRAMES);   // nggak ada versi "empty": cuma dipakai selagi kapak di tangan
    final BufferedImage[][] taunt = load("taunt", TAUNT_FRAMES);
    final BufferedImage[][] tauntEmpty = load("taunt_empty", TAUNT_FRAMES);
    final BufferedImage[][] idleEmpty = load("idle_empty", IDLE_FRAMES);
    final BufferedImage[][] walkEmpty = load("walk_empty", WALK_FRAMES);
    final BufferedImage[][] runEmpty = load("run_empty", RUN_FRAMES);
    final BufferedImage[][] runShortEmpty = load("run_short_empty", RUN_FRAMES);
    final BufferedImage[][] runLongEmpty = load("run_long_empty", RUN_FRAMES);
    final BufferedImage[][] jumpEmpty = load("jump_empty", JUMP_FRAMES);
    final BufferedImage[][] punchEmpty = load("attack_empty", PUNCH_FRAMES);
    final BufferedImage[] idle = { idleAnim[0][0], idleAnim[1][0], idleAnim[2][0], idleAnim[3][0] };

    private final IdentityHashMap<BufferedImage, BufferedImage[]> eyeVariants = new IdentityHashMap<>();
    private static final int EYE = 0xFF7FE8FF;          // warna mata di sprite (harus sama dengan generator)

    static synchronized JuggernautLook get() {
        if (instance == null) instance = new JuggernautLook();
        return instance;
    }

    private static BufferedImage[][] load(String name, int frames) {
        String path = "/Aset/Juggernaut/" + name + ".png";
        BufferedImage sheet = null;
        try (InputStream is = JuggernautLook.class.getResourceAsStream(path)) {
            if (is != null) sheet = ImageIO.read(is);
        } catch (IOException e) {
            sheet = null;
        }
        if (sheet == null) System.err.println("[Juggernaut] sprite nggak ketemu: " + path + " (Refresh project di Eclipse)");

        BufferedImage[][] out = new BufferedImage[4][frames];
        for (int d = 0; d < 4; d++)
            for (int f = 0; f < frames; f++) {
                out[d][f] = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
                if (sheet == null) continue;
                Graphics2D g2 = out[d][f].createGraphics();
                g2.drawImage(sheet, 0, 0, SIZE, SIZE, f * SIZE, d * SIZE, (f + 1) * SIZE, (d + 1) * SIZE, null);
                g2.dispose();
            }
        return out;
    }

    /** Mengambil sprite dengan mata merah atau mata berapi; varian disimpan agar tidak dibuat ulang tiap frame. */
    BufferedImage withEyeMode(BufferedImage source, int mode, int phase) {
        if (source == null || mode <= 0) return source;
        BufferedImage[] variants = eyeVariants.get(source);
        if (variants == null) {
            variants = new BufferedImage[4];
            variants[0] = recolorEyes(source, false, 0);
            for (int i = 0; i < 3; i++) variants[i + 1] = recolorEyes(source, true, i);
            eyeVariants.put(source, variants);
        }
        return mode == 1 ? variants[0] : variants[1 + Math.floorMod(phase, 3)];
    }

    private static BufferedImage recolorEyes(BufferedImage source, boolean flame, int phase) {
        BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = result.createGraphics();
        g2.drawImage(source, 0, 0, null);
        g2.dispose();

        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                if (source.getRGB(x, y) != EYE) continue;
                if (!flame) {
                    result.setRGB(x, y, 0xFFFF3030);
                    continue;
                }
                int core = phase == 1 ? 0xFFFF5A1F : phase == 2 ? 0xFFFF281B : 0xFFFF3C1B;
                int upper = phase == 1 ? 0xFFFFC34A : phase == 2 ? 0xFFFF5420 : 0xFFFF8A28;
                result.setRGB(x, y, core);
                blendPixel(result, x, y - 1, upper, 175);
                if (((x + phase) & 1) == 0) blendPixel(result, x, y - 2, 0xFFFF6B22, 115);
                blendPixel(result, x, y + 1, 0xFFFF401B, 155);
                if ((x + y + phase) % 3 == 0) blendPixel(result, x - 1, y, 0xFFFF4A20, 95);
            }
        }
        return result;
    }

    /** Mencampur warna api ke pixel muka tanpa membuat pixel di sekitarnya transparan. */
    private static void blendPixel(BufferedImage image, int x, int y, int rgb, int alpha) {
        if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) return;
        int base = image.getRGB(x, y);
        int baseAlpha = base >>> 24;
        int inverse = 255 - alpha;
        int r = ((((rgb >> 16) & 0xFF) * alpha) + (((base >> 16) & 0xFF) * inverse)) / 255;
        int g = ((((rgb >> 8) & 0xFF) * alpha) + (((base >> 8) & 0xFF) * inverse)) / 255;
        int b = (((rgb & 0xFF) * alpha) + ((base & 0xFF) * inverse)) / 255;
        if (baseAlpha == 0) baseAlpha = alpha;
        image.setRGB(x, y, (baseAlpha << 24) | (r << 16) | (g << 8) | b);
    }
}
