package Entitas;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * Tampilan Hellflame dari sprite sheet /Aset/Hellflame/(aksi)/(arah)/ (frame 64x64 berderet mendatar).
 * Api kepala dan trail serang sudah menyatu di gambarnya.
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan.
 */
final class HellflameLook {

    private static HellflameLook instance;
    private static final int SIZE = 64;

    /** [arah][frame]. attack1 = merapal (cast), attack3 = attack_1, attack4 = attack_2. */
    final BufferedImage[][] idle = new BufferedImage[4][];
    final BufferedImage[][] walk = new BufferedImage[4][];
    final BufferedImage[][] attack1 = new BufferedImage[4][];
    final BufferedImage[][] attack3 = new BufferedImage[4][];
    final BufferedImage[][] attack4 = new BufferedImage[4][];

    static synchronized HellflameLook get() {
        if (instance == null) instance = new HellflameLook();
        return instance;
    }

    private HellflameLook() {
        String[] dirs = { "depan", "belakang", "kiri", "kanan" };
        for (int d = 0; d < 4; d++) {
            idle[d] = sheet("idle", dirs[d], 2);
            walk[d] = sheet("walk", dirs[d], 6);
            attack1[d] = sheet("cast", dirs[d], 4);
            attack3[d] = sheet("attack_1", dirs[d], 4);
            attack4[d] = sheet("attack_2", dirs[d], 4);
        }
    }

    private static BufferedImage[] sheet(String action, String dir, int frames) {
        String path = "/Aset/Hellflame/" + action + "/" + dir + "/" + action + "_" + dir + "_01-gabung.png";
        BufferedImage img = null;
        try (InputStream in = HellflameLook.class.getResourceAsStream(path)) {
            if (in != null) img = ImageIO.read(in);
        } catch (IOException e) {
            // jatuh ke gambar kosong di bawah
        }
        if (img == null) {
            System.err.println("[HellflameLook] Asset GA KETEMU: " + path);
            img = new BufferedImage(SIZE * frames, SIZE, BufferedImage.TYPE_INT_ARGB);
        }
        BufferedImage[] out = new BufferedImage[frames];
        for (int i = 0; i < frames; i++) out[i] = img.getSubimage(i * SIZE, 0, SIZE, SIZE);
        return out;
    }
}
