package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.IdentityHashMap;
import javax.imageio.ImageIO;

/**
 * Tampilan Juggernaut: pose dan animasi ditiru PERSIS dari sprite player (tanpa file gambar baru), lalu seluruh
 * badannya diwarnai jadi zirah baja gelap, dikasih helm tertutup berjambul emas dan pelindung bahu besar.
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan.
 */
final class JuggernautLook {

    static final int WALK_FRAMES = 6;
    static final int PUNCH_FRAMES = 8;                  // 4 frame pukulan ke-3 + 4 frame pukulan ke-4 player
    private static final int SRC = 64;
    private static final int DOWN = 0, UP = 1, LEFT = 2, RIGHT = 3;

    private static final int OUT = 0x121419, DARK = 0x2B303B, MID = 0x565F6E, LIGHT = 0x98A2B3;
    private static final int GOLD = 0xC9962F, GOLD_L = 0xFFD66B, VISOR = 0x7FE8FF;

    private static JuggernautLook instance;

    final BufferedImage[][] walk = new BufferedImage[4][WALK_FRAMES];
    final BufferedImage[] idle = new BufferedImage[4];
    final BufferedImage[][] jump = new BufferedImage[4][2];
    final BufferedImage[][] punch = new BufferedImage[4][PUNCH_FRAMES];
    private final IdentityHashMap<BufferedImage, BufferedImage[]> eyeVariants = new IdentityHashMap<>();

    static synchronized JuggernautLook get() {
        if (instance == null) instance = new JuggernautLook();
        return instance;
    }

    private JuggernautLook() {
        String[] side = { "Front", "Back", "Left", "Right" };
        for (int d = 0; d < 4; d++) {
            String s = side[d];
            for (int i = 0; i < WALK_FRAMES; i++)
                walk[d][i] = compose(load("/Aset/" + s + "Walk" + (i + 1) + ".png"),
                        load("/Aset/Cloth" + s + "Walk (" + (i + 1) + ").png"), d);
            for (int i = 0; i < 2; i++)                                 // frame lompat player
                jump[d][i] = compose(load("/Aset/Jump" + s + (i + 1) + ".png"),   // 0 = jongkok, 1 = di udara; nomor file bajunya kebalik
                        load("/Aset/Cloth" + s + "Jump (" + (2 - i) + ").png"), d);
            for (int i = 0; i < PUNCH_FRAMES; i++) {
                BufferedImage body = compose(load("/Aset/" + s + " (" + (i + 1) + ").png"),
                        load("/Aset/BaseCloth" + s + " (" + (i + 1) + ").png"), d);
                // Battle Axe player: state 3/4 memakai AxeSwing frame 1-8 untuk empat arah.
                BufferedImage axe = load("/Aset/" + s + "AxeSwing (" + (i + 1) + ").png");
                punch[d][i] = overlay(body, axe);
            }
            idle[d] = compose(load("/Aset/" + s + "Idle1.png"), load("/Aset/Cloth" + s + "Idle.png"), d);
        }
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

        int visorColor = 0xFF000000 | VISOR;
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                if (source.getRGB(x, y) != visorColor) continue;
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

    /** Mencampur warna api ke pixel helm tanpa membuat pixel logam di sekitarnya transparan. */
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

    private static BufferedImage load(String path) {
        try (InputStream is = JuggernautLook.class.getResourceAsStream(path)) {
            if (is == null) throw new IOException("tidak ada");
            return ImageIO.read(is);
        } catch (IOException | RuntimeException e) {
            System.err.println("[Juggernaut] sprite player nggak ketemu: " + path);
            return new BufferedImage(SRC, SRC, BufferedImage.TYPE_INT_ARGB);
        }
    }

    private static BufferedImage compose(BufferedImage body, BufferedImage cloth, int dir) {
        BufferedImage out = new BufferedImage(SRC, SRC, BufferedImage.TYPE_INT_ARGB);
        int top = -1;
        for (int y = 0; y < SRC; y++) {
            for (int x = 0; x < SRC; x++) {
                int b = argb(body, x, y), c = argb(cloth, x, y);
                if ((b >>> 24) != 0 && top < 0) top = y;
                if ((c >>> 24) != 0) out.setRGB(x, y, steel(c, true));
                else if ((b >>> 24) != 0) out.setRGB(x, y, steel(b, false));
            }
        }
        if (top < 0) return out;

        // titik tengah kepala
        int min = SRC, max = 0;
        for (int y = top; y < top + 8; y++)
            for (int x = 0; x < SRC; x++)
                if ((argb(body, x, y) >>> 24) != 0) { min = Math.min(min, x); max = Math.max(max, x); }
        int cx = (min + max + 1) / 2;

        for (int y = 0; y < top + 10; y++)                  // kepala player dibuang, diganti helm yang lebih kecil
            for (int x = 0; x < SRC; x++) out.setRGB(x, y, 0);
        pauldrons(out, dir, cx, top + 11);
        helm(out, dir, cx, top + 1);
        if (dir == DOWN) {                                  // lambang emas di dada
            fill(out, cx - 1, top + 14, 2, 5, GOLD);
            fill(out, cx - 2, top + 15, 4, 2, GOLD);
            fill(out, cx - 1, top + 15, 2, 2, GOLD_L);
        }
        return out;
    }

    private static BufferedImage overlay(BufferedImage base, BufferedImage layer) {
        BufferedImage out = new BufferedImage(SRC, SRC, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.drawImage(base, 0, 0, null);
        g2.drawImage(layer, 0, 0, null);
        g2.dispose();
        return out;
    }

    private static int argb(BufferedImage img, int x, int y) {
        return x < img.getWidth() && y < img.getHeight() ? img.getRGB(x, y) : 0;
    }

    /** Warna asli player -> baja: baju jadi pelat (lebih terang), badan jadi zirah dalam yang gelap. */
    private static int steel(int c, boolean plate) {
        int lum = (((c >> 16) & 0xFF) * 30 + ((c >> 8) & 0xFF) * 59 + (c & 0xFF) * 11) / 100;
        int to;
        if (lum < 36) to = OUT;
        else if (plate) to = lum < 80 ? DARK : lum < 150 ? MID : LIGHT;
        else to = lum < 110 ? DARK : MID;
        return 0xFF000000 | to;
    }

    private static void fill(BufferedImage img, int x, int y, int w, int h, int rgb) {
        for (int j = y; j < y + h; j++)
            for (int i = x; i < x + w; i++)
                if (i >= 0 && j >= 0 && i < SRC && j < SRC) img.setRGB(i, j, 0xFF000000 | rgb);
    }

    /** Pelindung bahu kecil. Depan / belakang: dua sisi. Samping: satu, di tengah badan. */
    private static void pauldrons(BufferedImage img, int dir, int cx, int y) {
        if (dir == DOWN || dir == UP) {
            pad(img, cx - 8, y);
            pad(img, cx + 2, y);
        } else {
            pad(img, cx - (dir == RIGHT ? 4 : 2), y);
        }
    }

    private static void pad(BufferedImage img, int x, int y) {
        fill(img, x + 1, y, 4, 1, OUT);
        fill(img, x, y + 1, 6, 3, OUT);
        fill(img, x + 1, y + 1, 4, 2, MID);
        fill(img, x + 2, y + 1, 2, 1, LIGHT);
        fill(img, x + 1, y + 2, 4, 1, GOLD);
    }

    /** Helm baja tertutup: celah mata menyala + jambul emas + tanduk kecil. */
    private static void helm(BufferedImage img, int dir, int cx, int y) {
        fill(img, cx - 3, y, 6, 1, OUT);
        fill(img, cx - 5, y + 1, 10, 9, OUT);
        fill(img, cx - 4, y + 1, 8, 8, MID);
        fill(img, cx - 3, y + 1, 2, 2, LIGHT);
        fill(img, cx + 2, y + 2, 2, 7, DARK);
        fill(img, cx - 4, y + 7, 8, 2, DARK);
        fill(img, cx - 1, y - 2, 2, 4, GOLD);              // jambul
        fill(img, cx - 1, y - 2, 1, 2, GOLD_L);

        // tanduk di kiri-kanan helm
        fill(img, cx - 6, y + 1, 1, 3, GOLD);
        fill(img, cx - 6, y, 1, 1, GOLD_L);
        fill(img, cx + 5, y + 1, 1, 3, GOLD);
        fill(img, cx + 5, y, 1, 1, GOLD_L);

        if (dir == DOWN) {
            fill(img, cx - 3, y + 4, 6, 2, OUT);
            fill(img, cx - 3, y + 4, 2, 1, VISOR);
            fill(img, cx + 1, y + 4, 2, 1, VISOR);
            fill(img, cx - 1, y + 6, 2, 3, OUT);
        } else if (dir == LEFT) {
            fill(img, cx - 4, y + 4, 4, 2, OUT);
            fill(img, cx - 3, y + 4, 2, 1, VISOR);
        } else if (dir == RIGHT) {
            fill(img, cx, y + 4, 4, 2, OUT);
            fill(img, cx + 1, y + 4, 2, 1, VISOR);
        } else {
            fill(img, cx - 1, y + 2, 2, 7, DARK);
        }
    }
}
