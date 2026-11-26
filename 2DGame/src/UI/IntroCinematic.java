package UI;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import Main.GamePanel;

/**
 * Intro sinematik 35 detik "THE UNWRITTEN MAP".
 * Dipakai oleh MainMenu (state CINEMATIC) sebelum teks opening.
 *
 * Semua visual dipakai dari aset game (sprite badan + baju, rowboat.png, Rock4_2.png,
 * tile rumput, warna DeepWater). Dunia digambar di kanvas virtual 256x144 dengan 1 unit = 3 px
 * (sama dengan gp.scale), lalu di-letterbox 16:9 di tengah layar 4:3 game.
 */
public class IntroCinematic {

    public static final double DURATION = 35.0;
    private static final int U = 3, VW = 256, VH = 144;
    private static final int OY = 72; // (576 - 432) / 2 -> bar hitam atas & bawah
    private static final String[] DIRS = {"Front", "Back", "Left", "Right"}; // 0 down, 1 up, 2 left, 3 right

    private final GamePanel gp;
    private int frame;
    private double T;
    public boolean done = true;

    private BufferedImage boat, rock, grass, mapImg;
    private int waterRGB = 0x1050AA;
    private final BufferedImage[][] body = new BufferedImage[4][7];
    private final BufferedImage[][] cloth = new BufferedImage[4][7];
    private final BufferedImage[] deadBody = new BufferedImage[3], deadCloth = new BufferedImage[3];
    private Path2D islandShape;
    private Clip clip;
    private double zcx = VW / 2.0, zcy = VH / 2.0, zs = 1;

    public IntroCinematic(GamePanel gp) {
        this.gp = gp;
        boat = img("rowboat");
        rock = img("Rock4_2");
        grass = img("Grass (1)");
        BufferedImage w = img("DeepWater");
        if (w != null) waterRGB = w.getRGB(8, 8) & 0xFFFFFF;
        for (int d = 0; d < 4; d++) {
            body[d][0] = img(DIRS[d] + "Idle1");
            cloth[d][0] = img("Cloth" + DIRS[d] + "Idle");
            for (int i = 1; i <= 6; i++) {
                body[d][i] = img(DIRS[d] + "Walk" + i);
                cloth[d][i] = img("Cloth" + DIRS[d] + "Walk (" + i + ")");
            }
        }
        for (int i = 0; i < 3; i++) {
            deadBody[i] = img("CharRightDead (" + (i + 1) + ")");
            deadCloth[i] = img("CharDeadRightCloth (" + (i + 1) + ")");
        }
        buildMap();
        buildIsland();
    }

    // ===================================================== lifecycle
    public void start() {
        frame = 0; T = 0; done = false;
        startAudio();
    }

    public void skip() { done = true; stopAudio(); }

    public void update() {
        if (done) return;
        frame++;
        T = frame / (double) gp.FPS;
        if (T >= DURATION) skip();
    }

    // ===================================================== helpers
    private BufferedImage img(String n) {
        try (InputStream in = getClass().getResourceAsStream("/Aset/" + n + ".png")) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception e) { return null; }
    }

    private static double cl(double v) { return Math.max(0, Math.min(1, v)); }
    private static double ss(double a, double b, double t) { return cl((t - a) / (b - a)); }
    private static double hs(double x, double y) {
        double n = Math.sin(x * 127.1 + y * 311.7) * 43758.5453;
        return n - Math.floor(n);
    }

    private void R(Graphics2D g, double x, double y, double w, double h, int rgb, double a) {
        if (a <= 0) return;
        g.setColor(new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) Math.round(255 * Math.min(1, a))));
        int x0 = (int) Math.round(x * U), y0 = (int) Math.round(y * U);
        g.fillRect(x0, y0, Math.max(1, (int) Math.round((x + w) * U) - x0), Math.max(1, (int) Math.round((y + h) * U) - y0));
    }
    private void R(Graphics2D g, double x, double y, double w, double h, int rgb) { R(g, x, y, w, h, rgb, 1); }

    private void disc(Graphics2D g, double x, double y, int r, int rgb, double a) {
        for (int j = -r; j <= r; j++) {
            int w = (int) Math.round(Math.sqrt(r * r - j * j));
            R(g, x - w, y + j, w * 2 + 1, 1, rgb, a);
        }
    }

    private void blk(Graphics2D g, double a) { R(g, 0, 0, VW, VH, 0x000000, cl(a)); }

    private int shade(int rgb, double f) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * f), gg = (int) Math.min(255, ((rgb >> 8) & 255) * f), b = (int) Math.min(255, (rgb & 255) * f);
        return (r << 16) | (gg << 8) | b;
    }

    /** Karakter asli game (badan + baju). x,fy = tengah kaki (unit virtual); size 16 unit = 1 tile (48 px). */
    private void hero(Graphics2D g, double x, double fy, int dir, boolean walk, double size, double alpha) {
        int fi = walk ? 1 + (frame / 5) % 6 : 0;
        drawSprite(g, body[dir][fi], cloth[dir][fi], x, fy, size, alpha);
    }

    private void drawSprite(Graphics2D g, BufferedImage b, BufferedImage c, double x, double fy, double size, double alpha) {
        if (b == null) return;
        int s = (int) Math.round(size * U);
        int px = (int) Math.round(x * U - s / 2.0), py = (int) Math.round(fy * U - s * 0.9);
        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive((float) cl(alpha)));
        g.drawImage(b, px, py, s, s, null);
        if (c != null) g.drawImage(c, px, py, s, s, null);
        g.setComposite(old);
    }

    private void boatSprite(Graphics2D g, double x, double y, double ang, double sc, int part) {
        if (boat == null) return;
        Graphics2D h = (Graphics2D) g.create();
        h.translate(x * U, y * U);
        h.rotate(ang);
        h.scale(sc, sc);
        h.translate(-boat.getWidth() / 2.0, -boat.getHeight() / 2.0);
        if (part == 1) h.clipRect(0, 0, boat.getWidth(), 126);
        if (part == 2) h.clipRect(0, 120, boat.getWidth(), boat.getHeight());
        h.drawImage(boat, 0, 0, null);
        h.dispose();
    }

    private void rockSprite(Graphics2D g, double x, double y, double size) {
        if (rock == null) { disc(g, x, y, (int) (size / 2), 0x4a4c5c, 1); return; }
        int s = (int) Math.round(size * U);
        g.drawImage(rock, (int) Math.round(x * U - s / 2.0), (int) Math.round(y * U - s / 2.0), s, s, null);
    }

    private static final String[] GL = {"..###..", ".#...#.", "#..#..#", "#.###.#", "#..#..#", ".#...#.", "..###.."};
    private void glyph(Graphics2D g, double x, double y, int rgb, double a) {
        for (int j = 0; j < 7; j++) for (int i = 0; i < 7; i++) if (GL[j].charAt(i) == '#') R(g, x + i, y + j, 1, 1, rgb, a);
    }

    // ===================================================== pre-render
    private void buildMap() {
        int W = 192, H = 120;
        mapImg = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int c = 0xc8a868;
            if (hs(x, y * 3.1) > .93) c = 0xb99a5a; else if (hs(x * 2.3, y) > .94) c = 0xd6b97c;
            if (y % 7 == 5 && ((x + (y / 7 % 2) * 5) % 10) < 3) c = 0xa98c52;
            mapImg.setRGB(x, y, c);
        }
        int[][] isl = {{56, 80, 22, 13}, {96, 48, 18, 11}, {136, 80, 19, 14}, {160, 32, 16, 10}, {32, 56, 8, 6}, {84, 100, 10, 6}, {21, 19, 6, 5}};
        for (int[] a : isl) for (int y = -a[3] - 3; y <= a[3] + 3; y++) for (int x = -a[2] - 3; x <= a[2] + 3; x++) {
            double d = Math.pow(x / (double) a[2], 2) + Math.pow(y / (double) a[3], 2);
            double n = hs(a[0] + x, a[1] + y) * .35 + hs((a[0] + x) >> 2, (a[1] + y) >> 2) * .5;
            int px = a[0] + x, py = a[1] + y;
            if (d < .8 + n * .8 && px >= 0 && py >= 0 && px < W && py < H) mapImg.setRGB(px, py, d > .55 + n * .4 ? 0x4e3a1e : 0x8a6d3c);
        }
        for (int i = 0; i < W; i++) for (int j = 0; j < 3; j++) { mapImg.setRGB(i, j, 0x5a4220); mapImg.setRGB(i, H - 1 - j, 0x5a4220); }
        for (int j = 0; j < H; j++) for (int i = 0; i < 3; i++) { mapImg.setRGB(i, j, 0x5a4220); mapImg.setRGB(W - 1 - i, j, 0x5a4220); }
        for (int i = 0; i < 5; i++) { mapImg.setRGB(134 + i, 78 + i, 0x7a1f1a); mapImg.setRGB(138 - i, 78 + i, 0x7a1f1a); }
        for (int j = 0; j < 7; j++) for (int i = 0; i < 7; i++) if (GL[j].charAt(i) == '#') mapImg.setRGB(35 + i, 16 + j, 0x7a1f1a);
        for (int i = 0; i < 16; i++) { mapImg.setRGB(168, 96 + i, 0x4e3a1e); mapImg.setRGB(160 + i, 104, 0x4e3a1e); }
    }

    private void buildIsland() {
        islandShape = new Path2D.Double();
        for (int i = 0; i <= 180; i++) {
            double a = i / 180.0 * Math.PI * 2;
            double r = 1 + .12 * Math.sin(3 * a + 1) + .08 * Math.sin(5 * a + 2) + .05 * Math.sin(9 * a);
            double x = (128 + 62 * r * Math.cos(a)) * U, y = (72 + 36 * r * Math.sin(a)) * U;
            if (i == 0) islandShape.moveTo(x, y); else islandShape.lineTo(x, y);
        }
        islandShape.closePath();
    }

    // ===================================================== draw
    public void draw(Graphics2D g2) {
        if (done) return;
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

        Graphics2D g = (Graphics2D) g2.create();
        g.translate((gp.screenWidth - VW * U) / 2, OY);
        g.clipRect(0, 0, VW * U, VH * U);
        zcx = VW / 2.0; zcy = VH / 2.0; zs = 1;
        // layer dunia (kena zoom/shake) digambar di g2 yang sudah di-transform di bawah
        Graphics2D w = (Graphics2D) g.create();
        if (T < 6) s1(w, T);
        else if (T < 11) s2(w, T - 6);
        else if (T < 17) s3(w, T - 11);
        else if (T < 24) s4(w, T - 17);
        else isle(w, T);
        w.dispose();
        title(g);
        if (T >= 34.95) blk(g, 1);
        g.dispose();

        if (T < 3) { // petunjuk skip
            g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
            g2.setColor(new Color(255, 255, 255, (int) (110 * (1 - T / 3))));
            g2.drawString("[ESC] Skip", gp.screenWidth - 90, gp.screenHeight - 14);
        }
    }

    /** Terapkan zoom ke g (dipanggil di awal tiap scene sebelum menggambar dunia). */
    private void cam(Graphics2D g, double cx, double cy, double s) {
        g.translate(VW * U / 2.0, VH * U / 2.0);
        g.scale(s, s);
        g.translate(-cx * U, -cy * U);
    }

    private void title(Graphics2D g) {
        double a = ss(23.4, 24.2, T) * (1 - ss(24.8, 25.4, T));
        if (a <= 0) return;
        g.setFont(new Font("Monospaced", Font.BOLD, 34));
        String s = "THE UNWRITTEN MAP";
        int x = (VW * U - g.getFontMetrics().stringWidth(s)) / 2;
        g.setColor(new Color(217, 201, 160, (int) (255 * a)));
        g.drawString(s, x, VH * U / 2);
    }

    // ---------------------------------------------------- SCENE 1 (0-6): rumah, papan lantai, peta
    private void room(Graphics2D g) {
        R(g, 0, 0, VW, VH, 0x171019);
        R(g, 0, 0, VW, 90, 0x2a1e22);
        for (int x = 0; x < VW; x += 21) R(g, x, 0, 1, 90, 0x1d1417);
        for (int y = 11; y < 90; y += 13) R(g, 0, y, VW, 1, 0x1d1417);
        R(g, 0, 90, VW, VH - 90, 0x3e2815);
        for (int y = 90, r = 0; y < VH; y += 9, r++) {
            R(g, 0, y, VW, 1, 0x25170b);
            for (int x = (r % 2) * 18; x < VW; x += 36) R(g, x, y, 1, 9, 0x25170b);
        }
        R(g, 188, 20, 32, 36, 0x07101f); R(g, 203, 20, 2, 36, 0x1d1417); R(g, 188, 37, 32, 2, 0x1d1417);
        R(g, 191, 25, 1, 1, 0xffffff); R(g, 213, 45, 1, 1, 0xaaaabb);
        R(g, 185, 17, 38, 3, 0x3a2618); R(g, 185, 56, 38, 3, 0x3a2618);
        R(g, 11, 67, 45, 21, 0x34202a); R(g, 11, 64, 45, 4, 0x4a2c36); R(g, 11, 83, 45, 8, 0x24161a);
        R(g, 88, 56, 29, 2, 0x4a2e16);
        R(g, 152, 90, 40, 4, 0x5a3a1c); R(g, 155, 94, 3, 19, 0x4a2e16); R(g, 186, 94, 3, 19, 0x4a2e16);
        R(g, 160, 85, 5, 5, 0x8a8a90); R(g, 179, 85, 5, 5, 0x8a8a90);
        R(g, 120, 99, 18, 3, 0x5a3a1c); R(g, 120, 80, 3, 24, 0x4a2e16); R(g, 120, 102, 2, 11, 0x4a2e16); R(g, 134, 102, 2, 11, 0x4a2e16);
        int[][] cs = {{94, 50}, {104, 50}, {170, 83}};
        for (int[] c : cs) { R(g, c[0] - 1, c[1], 3, 7, 0xe8dcc0); R(g, c[0], c[1] - 3, 1, 3, ((int) (T * 9) % 2 == 0) ? 0xffd45a : 0xff9a3c); }
        R(g, 77, 107, 38, 5, 0x120a05);
    }

    private void lights(Graphics2D g) {
        R(g, -20, -20, VW + 40, VH + 40, 0x050716, .4);
        double f = (Math.sin(T * 17) + Math.sin(T * 7.3)) * .5;
        int[][] cs = {{94, 47}, {104, 47}, {170, 80}};
        for (int[] c : cs) for (int k = 3; k > 0; k--) disc(g, c[0], c[1], (int) ((56 + f * 3) * k / 3), 0xff9a3c, .05 + f * .008);
    }

    private void s1(Graphics2D g, double t) {
        boolean zoom = t >= 2.4 && t < 4;
        if (zoom) cam(g, 150, 98, 2.0);
        else if (t < 2.4) cam(g, 84, 96, 1.7);
        else cam(g, 112, 96, 1.7);
        room(g);
        if (t < 2.4) {
            double l = ss(.8, 1.5, t) * 6;
            R(g, 80 + ss(1.2, 1.8, t) * 18, 107 - l, 24, 3, 0x6a4624);
            R(g, 70, 107, 14, 3, 0x5a6a3a);
            if (t > 1.5) { double u = ss(1.5, 2.2, t) * 5; R(g, 90, 105 - u, 8, 3, 0xd6b97c); R(g, 90, 105 - u, 2, 3, 0x8a6a3a); }
            hero(g, 66, 118, 3, false, 40, 1);
        } else if (t >= 4) {
            hero(g, 100, 118, 3, false, 40, 1);
            double w = 5 + ss(4.2, 5.4, t) * 27;
            R(g, 113, 96, w, 12, 0xd6b97c); R(g, 113, 96, w, 1, 0x8a6a3a); R(g, 113, 107, w, 1, 0x8a6a3a);
            if (w > 16) R(g, 118, 99, 3, 3, 0x7a1f1a);
        }
        lights(g);
        // reset zoom agar overlay fade tidak ikut ter-zoom
        double dip = Math.max(Math.max(1 - ss(0, .7, t), cl(1 - Math.abs(t - 2.4) / .18)), Math.max(cl(1 - Math.abs(t - 4) / .18), ss(5.6, 6, t)));
        fadeAfter(g, dip);
    }

    private void fadeAfter(Graphics2D g, double a) { // gambar hitam menutupi seluruh kanvas walau g sedang ter-transform
        if (a <= 0) return;
        g.setTransform(new AffineTransform());
        g.setClip(null);
        g.setColor(new Color(0, 0, 0, (int) (255 * cl(a))));
        g.fillRect(-gp.screenWidth, -gp.screenHeight, gp.screenWidth * 3, gp.screenHeight * 3);
    }

    // ---------------------------------------------------- SCENE 2 (6-11): peta
    private void s2(Graphics2D g, double t) {
        cam(g, VW / 2.0, VH / 2.0, 1 + t * .015);
        R(g, -20, -20, VW + 40, VH + 40, 0x0a0806);
        g.drawImage(mapImg, 32 * U, 12 * U, 192 * U, 120 * U, null);
        if (t > 1.6) {
            double r = 12 + Math.sin(t * 5) * 2, cx = 60, cy = 31;
            R(g, cx - r, cy - r, 2 * r, 1, 0xe04030); R(g, cx - r, cy + r, 2 * r, 1, 0xe04030);
            R(g, cx - r, cy - r, 1, 2 * r, 0xe04030); R(g, cx + r, cy - r, 1, 2 * r, 0xe04030);
        }
        double u = ss(2.8, 4.4, t);
        int n = 0;
        for (double k = 0; k < u; k += .018, n++) {
            if (n % 2 == 1) continue;
            double m = 1 - k;
            R(g, m * m * 168 + 2 * m * k * 104 + k * k * 53, m * m * 92 + 2 * m * k * 88 + k * k * 31, 2, 2, 0x7a1f1a);
        }
        R(g, 0, 0, VW, 12, 0x000000, .55); R(g, 0, VH - 12, VW, 12, 0x000000, .55);
        R(g, 0, 0, 32, VH, 0x000000, .55); R(g, VW - 32, 0, 32, VH, 0x000000, .55);
        R(g, 0, 0, VW, VH, 0x2a1400, .1 + .04 * Math.sin(T * 13));
        fadeAfter(g, Math.max(1 - ss(0, .5, t), ss(4.5, 5, t)));
    }

    // ---------------------------------------------------- laut
    private void sea(Graphics2D g, double t, double amp, double dark, boolean foam) {
        R(g, -10, -10, VW + 20, VH + 20, shade(waterRGB, 1 - dark));
        int c2 = shade(waterRGB, (1 - dark) * 1.35);
        for (int y = 0; y < VH; y += 4) for (int x = -12; x < VW + 12; x += 11) {
            double xx = x + Math.sin(y * .4 + t * (1 + amp)) * amp * 3 + ((y / 4) % 2) * 5 + (t * (5 + amp * 8)) % 11;
            R(g, xx, y, 4 + amp * 2.4, 1, c2);
            if (foam && y % 8 == 0) R(g, xx + 2, y - 1, 5, 1, 0xcfe0f0, .5);
        }
    }

    private void s3(Graphics2D g, double t) {
        sea(g, t, .3, .35 + .35 * t / 6, false);
        R(g, 27, 21, 13, 3, 0x18281f, .9); R(g, 30, 19, 7, 3, 0x18281f, .9); R(g, 24, 24, 19, 1, 0xcfe0f0, .3);
        double bx = 143 - t * 3.7 + Math.sin(t * 2) * .6, by = 90 - t * 1.2 + Math.sin(t * 2.4) * .9;
        for (int i = 0; i < 8; i++) R(g, bx + 7 + i * 1.2, by + 12 + i * 3, 2, 1, 0xcfe0f0, .5 - i * .05);
        boatSprite(g, bx, by, 1.88, .36, 0);
        hero(g, bx, by + 6, 1, (int) (t * 2.2) % 2 == 0, 16, 1);
        for (int i = 0; i < 3; i++) disc(g, ((i * 88 + t * 10) % 368) - 56, 32 + i * 40, 24, 0x02040a, .1 + .1 * t / 6);
        R(g, 0, 0, VW, VH, 0x030612, .1 + .35 * t / 6);
        if (t > 3) for (int i = 0; i < 14; i++) R(g, ((hs(i, 9) * VW - t * 72) % VW + VW) % VW, hs(i, 8) * VH, 5 + t, 1, 0xcfe0f0, .35);
        fadeAfter(g, 1 - ss(0, .6, t));
    }

    private void bolt(Graphics2D g) {
        double x = 160; int y = 0;
        while (y < 72) {
            double nx = x + (hs(x, y) - .5) * 20;
            R(g, Math.min(x, nx), y, Math.abs(nx - x) + 2, 2, 0xffffff);
            y += 6; R(g, nx, y - 6, 2, 6, 0xffffff); x = nx;
        }
    }

    // ---------------------------------------------------- SCENE 4 (17-24): badai & karam
    private void s4(Graphics2D g, double t) {
        double c = t - 4.4;
        if (c > 0 && c < .5) cam(g, 128 + Math.sin(t * 90) * 2.4, 72 + Math.cos(t * 70) * 1.6, 1.05);
        double amp = .8 + t * .22;
        sea(g, t * 1.6, amp, .62, true);
        for (int j = 0; j < 3; j++) {
            double y = VH + 24 - ((t * 36 + j * 52) % (VH + 48));
            for (int x = 0; x < VW; x += 3) { double yy = y + Math.sin(x * .06 + j) * 4; R(g, x, yy, 3, 5, 0x1f4a88); R(g, x, yy, 3, 2, 0xdbe9f7); }
        }
        R(g, 8, 17, 51, 8, 0x0f1a16); R(g, 18, 12, 29, 6, 0x16231c); R(g, 24, 9, 10, 4, 0x16231c);
        double[][] rk = {{56, 43, 26}, {74, 44, 30}, {86, 38, 20}, {64, 58, 20}};
        for (double[] r : rk) rockSprite(g, r[0], r[1], r[2]);
        if (c < 0) {
            double bx = 120 - 9.6 * t + Math.sin(t * 9) * 1.2, by = 82 - 7.2 * t + Math.sin(t * 5) * 1.6;
            boatSprite(g, bx, by, 2.0 + Math.sin(t * 4) * .08, .36, 0);
            hero(g, bx, by + 6, 1, (int) (t * 3) % 2 == 0, 16, 1);
        } else {
            boatSprite(g, 78 - c * 8, 54 + c * 5, 2.2 - c * .3, .36, 1);
            boatSprite(g, 78 + c * 7, 54 + c * 3, 1.8 + c * .4, .36, 2);
            double a = 1 - ss(.8, 1.4, c);
            if (a > 0) hero(g, 78 - c * 6, 50 - 10 * c + 13 * c * c, 1, false, 16, a);
            for (int k = 0; k < 3; k++) {
                double r = (c - k * .3) * 13;
                if (r > 0 && r < 24) { double x = 74 - c * 3, y = 56; R(g, x - r, y - r / 2, 2 * r, 1, 0xcfe0f0, .4); R(g, x - r, y + r / 2, 2 * r, 1, 0xcfe0f0, .4); R(g, x - r, y - r / 2, 1, r, 0xcfe0f0, .4); R(g, x + r, y - r / 2, 1, r, 0xcfe0f0, .4); }
            }
            if (c < 1) for (int i = 0; i < 14; i++) R(g, 78 + (hs(i, 5) - .5) * c * 36, 50 + (hs(i, 6) - .8) * c * 24 + c * c * 16, 2, 2, 0xe8f0ff, 1 - c);
        }
        R(g, 0, 0, VW, VH, 0x02040c, .35);
        for (int i = 0; i < 110; i++) {
            double x = ((hs(i, 1) * VW - t * 56) % VW + VW) % VW, y = (hs(i, 2) * VH + t * 190 * (.7 + hs(i, 3) * .6)) % VH;
            R(g, x, y, 1, 3, 0xa8bcdc, .5);
        }
        double fl = 0;
        for (double L : new double[]{.25, 2.1, 3.6}) { double d = t - L; if (d >= 0 && d < .6) { fl = Math.max(fl, Math.pow(1 - d / .6, 2)); if (d < .2) bolt(g); } }
        R(g, 0, 0, VW, VH, 0xe8f0ff, .55 * fl);
        fadeAfter(g, ss(5.6, 7, t));
    }

    // ---------------------------------------------------- SCENE 5-6 (24-35): pulau
    private void isle(Graphics2D g, double T) {
        double t = T - 24;
        if (T > 32.4) { double e = ss(32.4, 34.9, T); e = e * e * (3 - 2 * e); cam(g, 166.5, 91.5, 1 + e * 6.5); }
        sea(g, T, .3, -.1, false);
        Shape sand = AffineTransform.getTranslateInstance(128 * U, 72 * U).createTransformedShape(
                AffineTransform.getScaleInstance(1.1, 1.1).createTransformedShape(AffineTransform.getTranslateInstance(-128 * U, -72 * U).createTransformedShape(islandShape)));
        Shape inner = AffineTransform.getTranslateInstance(128 * U, 72 * U).createTransformedShape(
                AffineTransform.getScaleInstance(.9, .9).createTransformedShape(AffineTransform.getTranslateInstance(-128 * U, -72 * U).createTransformedShape(islandShape)));
        g.setColor(new Color(0x4a7a8c)); g.setComposite(AlphaComposite.SrcOver.derive(.4f));
        g.setStroke(new BasicStroke(14)); g.draw(islandShape); g.setComposite(AlphaComposite.SrcOver);
        g.setColor(new Color(0x585560)); g.fill(sand);
        g.setColor(new Color(0xa8946a)); g.fill(islandShape);
        if (grass != null) { g.setPaint(new TexturePaint(grass, new Rectangle(0, 0, 192, 192))); g.fill(inner); }
        else { g.setColor(new Color(0x3f6b30)); g.fill(inner); }
        for (int i = 0; i < 16; i++) { double a = i / 16.0 * Math.PI * 2 + .2, r = 1.07 + .06 * hs(i, 1); rockSprite(g, 128 + 62 * r * Math.cos(a), 72 + 36 * r * Math.sin(a), 8 + 5 * hs(i, 2)); }
        double[][] tr = {{96, 64}, {108, 54}, {148, 60}, {160, 74}, {90, 82}};
        for (double[] p : tr) { disc(g, p[0] + 2, p[1] + 3, 7, 0x2a4a24, .5); disc(g, p[0], p[1], 7, 0x1f3f22, 1); disc(g, p[0] - 1, p[1] - 1, 4, 0x2f5a2a, 1); R(g, p[0] - 3, p[1] - 3, 2, 2, 0x4d7a35); }
        // batu berukir simbol peta
        R(g, 159, 86, 13, 11, 0x4a4852); R(g, 158, 85, 13, 11, 0x6d6b76); R(g, 159, 85, 11, 2, 0x8a8896); R(g, 158, 94, 4, 1, 0x3f6b30);
        glyph(g, 161, 87, 0x25232c, 1);
        if (T > 33.2) glyph(g, 161, 87, 0x7fe0d0, .35 + .35 * Math.sin(T * 5));
        // perahu rusak di tepi pantai
        boatSprite(g, 86, 108, 1.45, .3, 1);
        R(g, 94, 112, 8, 2, 0x5a3a1c); R(g, 76, 114, 10, 1, 0x8a6a3a);
        // karakter
        if (T < 27.4) {
            drawSprite(g, deadBody[2], deadCloth[2], 118, 90 + Math.sin(t * 2) * .4, 30, 1); // frame terbaring
        } else {
            double x = 118, y = 86 + (1 - ss(27.4, 28.8, T)) * 2; int d = 0; boolean wk = false;
            if (T >= 28.9 && T < 29.7) d = 3; else if (T >= 29.7 && T < 30.5) d = 2;
            if (T >= 30.8) { double w = ss(30.8, 32.6, T); x = 118 + w * 34; y = 86 + w * 10; d = 3; wk = w < 1; }
            hero(g, x, y + 2, d, wk, 24, 1);
        }
        for (int i = 0; i < 3; i++) disc(g, ((T * 4 + i * 104) % 368) - 56, 32 + i * 44, 27, 0x101820, .12);
        R(g, 0, 0, VW, VH, 0x7d8a9a, .28);
        fadeAfter(g, 1 - ss(25, 26.8, T));
    }

    // ===================================================== audio (disintesis, tanpa file tambahan)
    private static double env(double t, double... p) {
        if (t <= p[0]) return p[1];
        for (int i = 2; i < p.length; i += 2) if (t <= p[i]) return p[i - 1] + (p[i + 1] - p[i - 1]) * (t - p[i - 2]) / (p[i] - p[i - 2]);
        return p[p.length - 1];
    }

    private void startAudio() {
        if (gp.mainMenu != null && !gp.mainMenu.sfxOn) return;
        new Thread(() -> {
            try {
                final int SR = 22050, N = (int) (DURATION * SR);
                byte[] pcm = new byte[N * 2];
                java.util.Random rnd = new java.util.Random(7);
                double lp1 = 0, lp2 = 0, lp3 = 0;
                double[] th = {17.6, 19.5, 21.0};
                for (int i = 0; i < N; i++) {
                    double t = i / (double) SR, n = rnd.nextDouble() * 2 - 1;
                    lp1 += (n - lp1) * .02;           // laut (rendah)
                    lp2 += (n - lp2) * .25;
                    double rain = n - lp2;            // hujan (tinggi)
                    lp3 += (n - lp3) * .08;
                    double wind = lp3 - lp1;          // angin (tengah)
                    double s = lp1 * 5 * env(t, 0, .02, 11, .1, 17, .2, 24, .3, 28, .1, 35, .08)
                            + rain * env(t, 0, 0, 17, 0, 19, .22, 24, .28, 26, .18, 28, 0)
                            + wind * 2.2 * env(t, 0, 0, 11, .03, 17, .12, 22, .2, 25, .06, 30, .03)
                            + .05 * (Math.sin(2 * Math.PI * 55 * t) + .6 * Math.sin(2 * Math.PI * 82.5 * t)) * env(t, 0, .6, 17, 1, 24, .4, 26, .8, 35, 1);
                    for (double x : th) if (t > x && t < x + 2.4) s += lp1 * 14 * Math.exp(-(t - x) * 2.2);
                    if (t > 21.4 && t < 22.1) s += (n * .5 + lp1 * 4) * Math.exp(-(t - 21.4) * 7);
                    if (t > 33 && t < 35) s += .18 * Math.sin(2 * Math.PI * 220 * t) * Math.exp(-(t - 33) * 2.2);
                    short v = (short) (Math.max(-1, Math.min(1, s * .8)) * 30000);
                    pcm[2 * i] = (byte) (v & 255); pcm[2 * i + 1] = (byte) (v >> 8);
                }
                if (done) return;
                clip = AudioSystem.getClip();
                clip.open(new AudioFormat(SR, 16, 1, true, false), pcm, 0, pcm.length);
                clip.start();
            } catch (Exception ignored) { }
        }, "intro-audio").start();
    }

    private void stopAudio() {
        try { if (clip != null) { clip.stop(); clip.close(); clip = null; } } catch (Exception ignored) { }
    }
}
