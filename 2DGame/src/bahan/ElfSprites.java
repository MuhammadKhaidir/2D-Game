package bahan;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Sprite pixel art hutan elf, digambar lewat kode (tidak butuh file aset). */
public final class ElfSprites {

    public final BufferedImage[] mushroom = new BufferedImage[3], flower = new BufferedImage[3];
    public final BufferedImage glow;

    private static final int[][] LEAF = {
        {0x0F3D4A, 0x177A74, 0x2FB89A, 0x8CF5CE},   // toska
        {0x2A2157, 0x4B3D99, 0x7B68D6, 0xC9BBFF},   // ungu bulan
        {0x123F63, 0x1E6E9E, 0x3FA9D0, 0xA9EEFF},   // biru
    };

    public ElfSprites() {
        for (int i = 0; i < 3; i++) {
            mushroom[i] = mushroom(LEAF[i]);
            flower[i] = flower(LEAF[i]);
        }
        glow = new BufferedImage(32, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 32; x++) {
                double d = Math.hypot((x - 15.5) / 16, (y - 7.5) / 8);
                if (d < 1) glow.setRGB(x, y, ((int) ((1 - d) * 120) << 24) | 0x7FFFE0);
            }
        }
    }

    private static void disc(Graphics2D g, int rgb, int cx, int cy, int rx, int ry) {
        g.setColor(new Color(rgb));
        for (int y = -ry; y <= ry; y++) {
            int half = (int) Math.round(rx * Math.sqrt(1 - (double) y * y / (ry * ry)));
            g.fillRect(cx - half, cy + y, half * 2 + 1, 1);
        }
    }

    private static BufferedImage mushroom(int[] leaf) {
        BufferedImage img = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0xD8E6DA));
        g.fillRect(10, 12, 4, 10);
        g.fillRect(17, 17, 2, 5);
        disc(g, leaf[2], 12, 10, 9, 5);
        disc(g, leaf[2], 18, 16, 4, 2);
        g.setColor(new Color(leaf[3]));
        g.fillRect(7, 8, 3, 2);
        g.fillRect(14, 7, 2, 2);
        g.fillRect(12, 11, 2, 1);
        g.dispose();
        return img;
    }

    private static BufferedImage flower(int[] leaf) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        int[][] at = {{3, 9}, {8, 5}, {12, 10}};
        for (int[] p : at) {
            g.setColor(new Color(0x3FA57A));
            g.fillRect(p[0], p[1], 1, 15 - p[1]);
            g.setColor(new Color(leaf[3]));
            g.fillRect(p[0] - 1, p[1], 3, 1);
            g.fillRect(p[0], p[1] - 1, 1, 3);
            g.setColor(new Color(0xFFF3B0));
            g.fillRect(p[0], p[1], 1, 1);
        }
        g.dispose();
        return img;
    }
}
