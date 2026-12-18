package UI;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import Main.GamePanel;
import bahan.WaterCollision;
import bahan.WorldGen;

/**
 * Intro sinematik "THE UNWRITTEN MAP" (35 detik), diputar oleh MainMenu (state CINEMATIC) setelah New Game.
 *
 * Semua visual diambil dari game itu sendiri:
 *  - interior   : rumah kabin asli "Rumah Penyihir" (HouseManager.drawPreview: GIF interior beranimasi, perapian, kamar, meja studi)
 *  - laut/pantai: tile dunia asli lewat TileM.drawTileAt -> air beranimasi WaterAnimator + buih pantai, tepat di pesisir barat
 *                 tempat player spawn (kolom 6..8, baris 9..20)
 *  - peta       : siluet dunia asli (WorldGen.isLand / tile inti), pojok barat laut = daerah spawn
 *  - karakter   : sprite badan + baju yang sama dengan player; perahu: rowboat.png ukuran asli; batu berukir: Rock4_2
 * Layar game 4:3 (768x576), jadi intro di-letterbox 16:9 (768x432). Skala 1 tile = 48 px, sama dengan game.
 */
public class IntroCinematic {

    public static final double DURATION = 35.0;
    private static final int VW = 768, VH = 432, OY = 72, TS = 48;
    private static final String[] DIRS = {"Front", "Back", "Left", "Right"}; // 0 down, 1 up, 2 left, 3 right
    private static final double ROW = 14.5;      // baris pelayaran (pesisir barat, dekat spawn)
    private static final double STONE_C = 10.5, STONE_R = 12.7; // batu berukir (tile)
    private static final double HERO_BOAT = 100;   // ukuran sprite pemain di atas perahu (menyesuaikan lebar perahu 112 px)

    private final GamePanel gp;
    private int frame;
    private double T;
    public boolean done = true;

    private BufferedImage boat, rock;
    private final BufferedImage[][] body = new BufferedImage[4][7];
    private final BufferedImage[][] cloth = new BufferedImage[4][7];
    private final BufferedImage[] deadBody = new BufferedImage[3], deadCloth = new BufferedImage[3];
    private BufferedImage mapImg;
    private int lastOX, lastOY;
    private Clip clip;

    public IntroCinematic(GamePanel gp) {
        this.gp = gp;
        boat = img("rowboat");
        rock = img("Rock4_2");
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
    }

    // ===================================================== lifecycle
    public void start() {
        try { ensureMap(); } catch (Exception ignored) { }
        frame = 0; T = 0; done = false;
        startAudio();
    }

    public void skip() { done = true; stopAudio(); }

    public void muteAudio() { stopAudio(); }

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
    private static double sm(double e) { return e * e * (3 - 2 * e); }
    private static double hs(double x, double y) {
        double n = Math.sin(x * 127.1 + y * 311.7) * 43758.5453;
        return n - Math.floor(n);
    }

    private void R(Graphics2D g, double x, double y, double w, double h, int rgb, double a) {
        if (a <= 0) return;
        g.setColor(new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) Math.round(255 * Math.min(1, a))));
        int x0 = (int) Math.round(x), y0 = (int) Math.round(y);
        g.fillRect(x0, y0, Math.max(1, (int) Math.round(x + w) - x0), Math.max(1, (int) Math.round(y + h) - y0));
    }
    private void R(Graphics2D g, double x, double y, double w, double h, int rgb) { R(g, x, y, w, h, rgb, 1); }

    private void disc(Graphics2D g, double x, double y, int r, int rgb, double a) {
        for (int j = -r; j <= r; j += 3) {
            int w = (int) Math.round(Math.sqrt((double) r * r - (double) j * j));
            R(g, x - w, y + j, w * 2 + 1, 3, rgb, a);
        }
    }

    /** Hitam menutupi seluruh layar walau g sedang ter-zoom / ter-transform. */
    private void fadeAfter(Graphics2D g, double a) {
        if (a <= 0) return;
        g.setTransform(new AffineTransform());
        g.setClip(null);
        g.setColor(new Color(0, 0, 0, (int) (255 * cl(a))));
        g.fillRect(-gp.screenWidth, -gp.screenHeight, gp.screenWidth * 3, gp.screenHeight * 3);
    }

    private void zoom(Graphics2D g, double cx, double cy, double s) {
        g.translate(VW / 2.0, VH / 2.0);
        g.scale(s, s);
        g.translate(-cx, -cy);
    }

    /** Karakter asli game (badan + baju). x,fy = tengah kaki (px), size = sisi sprite (48 = ukuran di game). */
    private void hero(Graphics2D g, double x, double fy, int dir, boolean walk, double size) {
        int fi = walk ? 1 + (frame / 5) % 6 : 0;
        sprite(g, body[dir][fi], cloth[dir][fi], x, fy, size, 1);
    }

    private void sprite(Graphics2D g, BufferedImage b, BufferedImage c, double x, double fy, double size, double alpha) {
        if (b == null) return;
        int s = (int) Math.round(size);
        int px = (int) Math.round(x - s / 2.0), py = (int) Math.round(fy - s * 0.9);
        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive((float) cl(alpha)));
        g.drawImage(b, px, py, s, s, null);
        if (c != null) g.drawImage(c, px, py, s, s, null);
        g.setComposite(old);
    }

    private void boatSprite(Graphics2D g, double x, double y, double ang, double sc, int part) {
        if (boat == null) return;
        Graphics2D h = (Graphics2D) g.create();
        h.translate(x, y);
        h.rotate(ang);
        h.scale(sc, sc);
        h.translate(-boat.getWidth() / 2.0, -boat.getHeight() / 2.0);
        if (part == 1) h.clipRect(0, 0, boat.getWidth(), 126);
        if (part == 2) h.clipRect(0, 120, boat.getWidth(), boat.getHeight());
        h.drawImage(boat, 0, 0, null);
        h.dispose();
    }

    /** Perahu + pemain sebagai satu kesatuan (dipakai saat berlayar dan tenggelam). */
    private void boatAndHero(Graphics2D g, double x, double y, double ang, double sc, double alpha) {
        Graphics2D h = (Graphics2D) g.create();
        h.setComposite(AlphaComposite.SrcOver.derive((float) cl(alpha)));
        boatSprite(h, x, y, ang, sc, 0);
        double hsz = HERO_BOAT * sc;
        sprite(h, body[3][0], cloth[3][0], x, y + hsz * .4, hsz, alpha);
        h.dispose();
    }

    private void plank(Graphics2D g, double x, double y, double ang, double len, double a) {
        Graphics2D h = (Graphics2D) g.create();
        h.setComposite(AlphaComposite.SrcOver.derive((float) cl(a)));
        h.translate(x, y); h.rotate(ang);
        h.setColor(new Color(0x4a2e16)); h.fillRect((int) (-len / 2), -5, (int) len, 10);
        h.setColor(new Color(0x7a5230)); h.fillRect((int) (-len / 2), -3, (int) len, 5);
        h.dispose();
    }

    private void centered(Graphics2D g, BufferedImage im, double cx, double cy, double w, double h) {
        if (im == null) { disc(g, cx, cy, (int) (w / 2), 0x4a4c5c, 1); return; }
        g.drawImage(im, (int) Math.round(cx - w / 2), (int) Math.round(cy - h / 2), (int) Math.round(w), (int) Math.round(h), null);
    }

    private static final String[] GL = {"..###..", ".#...#.", "#..#..#", "#.###.#", "#..#..#", ".#...#.", "..###.."};
    private void glyph(Graphics2D g, double x, double y, int s, int rgb, double a) {
        for (int j = 0; j < 7; j++) for (int i = 0; i < 7; i++) if (GL[j].charAt(i) == '#') R(g, x + i * s, y + j * s, s, s, rgb, a);
    }

    /** Gambar tile dunia asli (air beranimasi + pantai). Pusat kamera dalam satuan tile; ts = ukuran tile di layar. */
    private void terrain(Graphics2D g, double camCol, double camRow, int ts) {
        lastOX = (int) Math.round(VW / 2.0 - camCol * ts);
        lastOY = (int) Math.round(VH / 2.0 - camRow * ts);
        int c0 = (int) Math.floor(-lastOX / (double) ts), c1 = (int) Math.floor((VW - lastOX) / (double) ts);
        int r0 = (int) Math.floor(-lastOY / (double) ts), r1 = (int) Math.floor((VH - lastOY) / (double) ts);
        if (gp.tileM.waterAnim != null) gp.tileM.waterAnim.beginFrame();
        for (int r = r0; r <= r1; r++) for (int c = c0; c <= c1; c++)
            gp.tileM.drawTileAt(g, c, r, lastOX + c * ts, lastOY + r * ts, ts);
    }
    private double wx(double col, int ts) { return lastOX + col * ts; }
    private double wy(double row, int ts) { return lastOY + row * ts; }

    // ===================================================== draw
    public void draw(Graphics2D g2) {
        if (done) return;
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

        Graphics2D g = (Graphics2D) g2.create();
        g.translate((gp.screenWidth - VW) / 2, OY);
        g.clipRect(0, 0, VW, VH);
        Graphics2D w = (Graphics2D) g.create();
        try {
            if (T < 5) s1(w, T);
            else if (T < 11) s2(w, T - 5);
            else if (T < 17) s3(w, T - 11);
            else if (T < 24) s4(w, T - 17);
            else isle(w, T);
        } finally { w.dispose(); }
        title(g);
        if (T >= 34.95) { g.setColor(Color.BLACK); g.fillRect(0, 0, VW, VH); }
        g.dispose();

        if (T < 3) {
            g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
            g2.setColor(new Color(255, 255, 255, (int) (110 * (1 - T / 3))));
            g2.drawString("[ESC] Skip", gp.screenWidth - 90, gp.screenHeight - 14);
        }
    }

    private void title(Graphics2D g) {
        double a = ss(23.4, 24.2, T) * (1 - ss(24.8, 25.4, T));
        if (a <= 0) return;
        g.setFont(new Font("Monospaced", Font.BOLD, 34));
        String s = "THE UNWRITTEN MAP";
        g.setColor(new Color(217, 201, 160, (int) (255 * a)));
        g.drawString(s, (VW - g.getFontMetrics().stringWidth(s)) / 2, VH / 2);
    }

    // ---------------------------------------------------- SCENE 1 (0-5): rumah kabin asli (Rumah Penyihir, GIF beranimasi)
    private void s1(Graphics2D g, double t) {
        int shot = t < 2.6 ? 0 : t < 3.8 ? 1 : 2;
        switch (shot) {
            case 0: zoom(g, 556, 545, 2.5); break;       // papan lantai di ruang tengah, peta ditemukan
            case 1: zoom(g, 165, 250, 2.0); break;       // kamar tidur teman: kasur rapi, tak ada orang
            default: zoom(g, 790, 330, 2.0);             // meja studi: bangku kosong
        }
        g.setColor(new Color(15, 10, 8));
        g.fillRect(-600, -600, 2400, 2200);
        gp.houseManager.drawPreview(g, "Rumah Penyihir");
        R(g, -600, -600, 2400, 2200, 0x050716, .32);                   // malam
        double f = (Math.sin(T * 17) + Math.sin(T * 7.3)) * .5;        // kedip cahaya perapian
        for (int k = 4; k > 0; k--) disc(g, 612, 350, (int) ((320 + f * 10) * k / 4), 0xff9a3c, .045 + f * .005);
        double[][] candles = {{210, 232}, {790, 322}, {684, 450}};
        for (double[] c : candles) for (int k = 3; k > 0; k--) disc(g, c[0], c[1], (int) ((95 + f * 4) * k / 3), 0xffc060, .05);
        if (shot == 0) {
            double l = ss(.8, 1.5, t) * 26;
            R(g, 556, 546, 96, 14, 0x120a05);                                 // celah di bawah papan
            R(g, 560 + ss(1.2, 1.8, t) * 70, 546 - l, 80, 8, 0x6a4624);        // papan terangkat
            if (t > 1.5) { double u = ss(1.5, 2.2, t) * 22; R(g, 580, 538 - u, 36, 12, 0xd6b97c); R(g, 580, 538 - u, 6, 12, 0x8a6a3a); }
            hero(g, 520, 574, 3, false, TS);
        }
        fadeAfter(g, Math.max(Math.max(1 - ss(0, .7, t), cl(1 - Math.abs(t - 2.6) / .15)), Math.max(cl(1 - Math.abs(t - 3.8) / .15), ss(4.6, 5, t))));
    }

    // ---------------------------------------------------- SCENE 2 (5-11): peta dunia asli (langsung ditampilkan)
    private void ensureMap() {
        if (mapImg != null) return;
        final int S = 4, w = WorldGen.WORLD_COLS / S, h = WorldGen.WORLD_ROWS / S;
        WorldGen gen = gp.tileM.gen;
        int[][] m = gp.tileM.mapTileNum;
        boolean[][] land = new boolean[w][h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int cx = x * S + 2, cy = y * S + 2;
            land[x][y] = gen.inCore(cx, cy) ? !WaterCollision.isWaterTile(m[cx][cy]) : gen.isLand(cx, cy);
        }
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = 0;
            if (land[x][y]) {
                boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1 || !land[x - 1][y] || !land[x + 1][y] || !land[x][y - 1] || !land[x][y + 1];
                c = 0xFF000000 | (edge ? 0x4e3a1e : (hs(x, y) > .8 ? 0x7a5d33 : 0x8a6d3c));
            } else if ((x + y * 2) % 7 == 0) c = 0xFF000000 | 0xa98c52;   // arsiran laut
            im.setRGB(x, y, c);
        }
        mapImg = im;
    }

    private void s2(Graphics2D g, double t) {
        final int PW = 528, PH = 693, K = 3, MX = 24, MY = 24;
        double e = sm(ss(.4, 3.4, t));
        zoom(g, 264 + (150 - 264) * e, 477 + (95 - 477) * e, 1 + e);
        R(g, -200, -200, PW + 400, PH + 400, 0x0a0806);
        R(g, 0, 0, PW, PH, 0xc8a868);
        for (int i = 0; i < 700; i++) R(g, hs(i, 1) * PW, hs(i, 2) * PH, 6, 3, hs(i, 3) > .5 ? 0xb99a5a : 0xd6b97c, .7);
        R(g, 0, 0, PW, 9, 0x5a4220); R(g, 0, PH - 9, PW, 9, 0x5a4220); R(g, 0, 0, 9, PH, 0x5a4220); R(g, PW - 9, 0, 9, PH, 0x5a4220);
        if (mapImg != null) g.drawImage(mapImg, MX, MY, mapImg.getWidth() * K, mapImg.getHeight() * K, null);
        double rx = MX + 7 * K, ry = MY + 6 * K;                                    // daerah spawn (pojok barat laut)
        if (t > 2.4) {
            double r = 30 + Math.sin(t * 5) * 3;
            R(g, rx - r, ry - r, 2 * r, 3, 0xe04030); R(g, rx - r, ry + r, 2 * r, 3, 0xe04030);
            R(g, rx - r, ry - r, 3, 2 * r, 0xe04030); R(g, rx + r, ry - r, 3, 2 * r, 0xe04030);
        }
        glyph(g, MX + 17 * K, MY + 3 * K, 3, 0x7a1f1a, 1);
        double[][] wp = {{14, 660}, {14, 72}, {30, 56}, {40, 48}};
        double tot = 0; for (int i = 1; i < wp.length; i++) tot += Math.hypot(wp[i][0] - wp[i - 1][0], wp[i][1] - wp[i - 1][1]);
        double lim = tot * ss(3.6, 5.2, t), acc = 0;
        for (int i = 1; i < wp.length && acc < lim; i++) {
            double L = Math.hypot(wp[i][0] - wp[i - 1][0], wp[i][1] - wp[i - 1][1]);
            for (double d = 0; d < L && acc + d < lim; d += 14) R(g, wp[i - 1][0] + (wp[i][0] - wp[i - 1][0]) * d / L, wp[i - 1][1] + (wp[i][1] - wp[i - 1][1]) * d / L, 6, 6, 0x7a1f1a);
            acc += L;
        }
        R(g, 0, 0, PW, PH, 0x2a1400, .1 + .04 * Math.sin(T * 13));
        fadeAfter(g, Math.max(1 - ss(0, .5, t), ss(5.5, 6, t)));
    }

    // ---------------------------------------------------- SCENE 3-4: laut asli (WaterAnimator) menuju pesisir barat
    private void wake(Graphics2D g, double bx, double by, double a) {
        for (int i = 0; i < 12; i++) R(g, bx - 135 - i * 26 - hs(i, 1) * 8, by - 4 + Math.sin(T * 3 + i) * 3 + (i % 2) * 14 - 7, 22, 4, 0xecf8fd, a * (.6 - i * .04));
    }

    private void s3(Graphics2D g, double t) {
        double cc = -14 + 2.0 * t;
        terrain(g, cc, ROW + Math.sin(t * 2.4) * .03, TS);
        wake(g, VW / 2.0, VH / 2.0, 1);
        boatAndHero(g, VW / 2.0, VH / 2.0 + Math.sin(t * 2.4) * 2, -Math.PI / 2, 1, 1);
        R(g, 0, 0, VW, VH, 0x030612, .05 + .4 * t / 6);
        if (t > 3) for (int i = 0; i < 14; i++) R(g, ((hs(i, 9) * VW - t * 260) % VW + VW) % VW, hs(i, 8) * VH, 18 + t * 2, 3, 0xcfe0f0, .35);
        fadeAfter(g, 1 - ss(0, .6, t));
    }

    private void bolt(Graphics2D g) {
        double x = 520; int y = 0;
        while (y < 260) {
            double nx = x + (hs(x, y) - .5) * 70;
            R(g, Math.min(x, nx), y, Math.abs(nx - x) + 6, 6, 0xffffff);
            y += 18; R(g, nx, y - 18, 6, 18, 0xffffff); x = nx;
        }
    }

    private void s4(Graphics2D g, double t) {
        final double SS = 3.6, SE = 5.9;                       // mulai & selesai tenggelam
        double cc = -2.0 + 1.0 * Math.min(t, SS);
        terrain(g, cc, ROW + Math.sin(t * 5) * .04, TS);
        double sk = ss(SS, SE, t);
        double bx = VW / 2.0, by = VH / 2.0 + Math.sin(t * 5) * 3 * (1 - sk) + sk * 16;
        if (t < SS) wake(g, bx, by, 1);
        double roll = (.05 + .10 * ss(1.5, SS, t)) * (1 - sk);
        double ang = -Math.PI / 2 + Math.sin(t * 4.2) * roll + sk * .5;
        double alpha = 1 - sm(ss(SS + .5, SE, t));
        // papan-papan yang terlepas mengambang
        for (int i = 0; i < 3; i++) {
            double pa = ss(SS + 1.0, SS + 2.0, t);
            if (pa > 0) plank(g, bx + (i - 1) * 70 + Math.sin(t * 1.5 + i) * 10 + (t - SS) * 14, by + (i % 2 == 0 ? -40 : 46) + Math.sin(t * 2 + i) * 4, .4 * i - .3 + Math.sin(t * 1.3 + i) * .1, 64 - i * 10, pa);
        }
        boatAndHero(g, bx, by, ang, 1 - .3 * sk, alpha);
        // ombak besar menghantam & percikan
        if (t > 2.6 && t < 3.9) {
            double w = ss(2.6, 3.9, t);
            for (int i = 0; i < 34; i++) R(g, bx - 170 + i * 10 + (hs(i, 4) - .5) * 40 * w, by - 70 - Math.sin(w * Math.PI) * 60 * hs(i, 7) + w * 30, 8, 8, 0xe8f0ff, (1 - w) * .9);
        }
        // gelembung & riak saat tenggelam
        if (t > SS) {
            double d = t - SS;
            g.setStroke(new BasicStroke(4));
            for (int k = 0; k < 4; k++) {
                double r = (d - k * .55) * 70;
                if (r > 0 && r < 240) { g.setColor(new Color(236, 248, 253, (int) (140 * (1 - r / 240)))); g.drawOval((int) (bx - r), (int) (by - r * .55), (int) (r * 2), (int) (r * 1.1)); }
            }
            for (int i = 0; i < 18; i++) {
                double ph = (d * .5 + hs(i, 1)) % 1;
                R(g, bx + (hs(i, 2) - .5) * 150, by + (hs(i, 3) - .5) * 50 - ph * 60, 5 + hs(i, 5) * 6, 5 + hs(i, 5) * 6, 0xe8f6ff, (1 - ph) * .8 * ss(SS, SS + .6, t) * (1 - ss(SE, SE + .6, t)));
            }
        }
        for (int j = 0; j < 3; j++) {
            double y = VH + 90 - ((t * 190 + j * 150) % (VH + 180));
            double ba = .3 + .3 * ss(0, 4, t);
            for (int x = 0; x < VW; x += 12) { double yy = y + Math.sin(x * .02 + j) * 14; R(g, x, yy, 12, 12, 0x1f4a88, ba); R(g, x, yy, 12, 5, 0xdbe9f7, ba + .2); }
        }
        R(g, 0, 0, VW, VH, 0x02040c, .5);
        for (int i = 0; i < 130; i++) {
            double x = ((hs(i, 1) * VW - t * 220) % VW + VW) % VW, y = (hs(i, 2) * VH + t * 700 * (.7 + hs(i, 3) * .6)) % VH;
            R(g, x, y, 3, 12, 0xa8bcdc, .5);
        }
        double fl = 0;
        for (double L : new double[]{.25, 2.1, 3.6}) { double d = t - L; if (d >= 0 && d < .6) { fl = Math.max(fl, Math.pow(1 - d / .6, 2)); if (d < .2) bolt(g); } }
        R(g, 0, 0, VW, VH, 0xe8f0ff, .55 * fl);
        fadeAfter(g, ss(5.6, 7, t));
    }

    // ---------------------------------------------------- SCENE 5-6 (24-35): pesisir barat tempat player spawn
    private void isle(Graphics2D g, double T) {
        boolean wide = T < 28.2;
        int ts = wide ? 24 : TS;
        double camC = wide ? 8.0 : 9.0, camR = wide ? 14.0 : 13.3;
        double sx = 0, sy = 0;
        Graphics2D zg = g;
        if (T > 32.4) { // zoom ke batu: pusat zoom = posisi batu di layar
            sx = VW / 2.0 + (STONE_C - camC) * ts; sy = VH / 2.0 + (STONE_R - camR) * ts;
            double e = sm(ss(32.4, 34.9, T));
            zoom(g, sx, sy, 1 + e * 5.5);
        }
        terrain(zg, camC, camR, ts);
        double k = ts / 48.0;
        // serpihan perahu yang ikut hanyut & terdampar di dekat pantai
        Graphics2D bg = (Graphics2D) g.create();
        bg.translate(wx(4.3, ts), wy(15.3, ts)); bg.rotate(-.9); bg.scale(k, k);
        if (boat != null) { bg.translate(-56, -123); bg.clipRect(0, 20, 112, 120); bg.drawImage(boat, 0, 0, null); }
        bg.dispose();
        plank(g, wx(3.2, ts), wy(15.9, ts), .3, 64 * k, 1);
        plank(g, wx(5.0, ts), wy(13.2, ts), -.5, 48 * k, 1);
        plank(g, wx(2.4, ts), wy(14.0, ts), 1.1, 56 * k, 1);
        // batu berukir simbol peta
        double stx = wx(STONE_C, ts), sty = wy(STONE_R, ts);
        centered(g, rock, stx, sty, 84 * k, 84 * k);
        glyph(g, stx - 10.5 * k, sty - 10.5 * k, Math.max(1, (int) Math.round(3 * k)), 0x25232c, .9);
        if (T > 33.2) glyph(g, stx - 10.5 * k, sty - 10.5 * k, Math.max(1, (int) Math.round(3 * k)), 0x7fe0d0, .35 + .35 * Math.sin(T * 5));
        // karakter
        double hxC = 8.2, hyC = 13.6;
        if (T < 27.0) {
            double lie = ts * 1.25;
            sprite(g, deadBody[2], deadCloth[2], wx(hxC, ts), wy(hyC, ts) + 8 * k + Math.sin(T * 2) * k, lie, 1);
        } else {
            int d = 0; boolean wk = false;
            double x = hxC, y = hyC + (1 - ss(27.0, 28.2, T)) * .12;
            if (T >= 28.6 && T < 29.4) d = 3; else if (T >= 29.4 && T < 30.2) d = 2;
            if (T >= 30.8) { double w = ss(30.8, 32.6, T); x = hxC + w * 1.0; y = hyC - w * .1; d = 3; wk = w < 1; }
            hero(g, wx(x, ts), wy(y, ts) + 20 * k, d, wk, ts);
        }
        R(g, -2000, -2000, 5000, 5000, 0x7d8a9a, .2);
        fadeAfter(g, 1 - ss(25, 26.8, T));
    }

    // ===================================================== audio (disintesis, tanpa file tambahan)
    private static double env(double t, double... p) {
        if (t <= p[0]) return p[1];
        for (int i = 2; i < p.length; i += 2) if (t <= p[i]) return p[i - 1] + (p[i + 1] - p[i - 1]) * (t - p[i - 2]) / (p[i] - p[i - 2]);
        return p[p.length - 1];
    }

    private void startAudio() {
        if (!gp.isSfxEnabled()) return;
        new Thread(() -> {
            try {
                final int SR = 22050, N = (int) (DURATION * SR);
                byte[] pcm = new byte[N * 2];
                java.util.Random rnd = new java.util.Random(7);
                double lp1 = 0, lp2 = 0, lp3 = 0;
                double[] th = {17.6, 19.5, 21.0};
                for (int i = 0; i < N; i++) {
                    double t = i / (double) SR, n = rnd.nextDouble() * 2 - 1;
                    lp1 += (n - lp1) * .02;
                    lp2 += (n - lp2) * .25;
                    double rain = n - lp2;
                    lp3 += (n - lp3) * .08;
                    double wind = lp3 - lp1;
                    double s = lp1 * 5 * env(t, 0, .02, 11, .1, 17, .2, 24, .3, 28, .1, 35, .08)
                            + rain * env(t, 0, 0, 17, 0, 19, .22, 24, .28, 26, .18, 28, 0)
                            + wind * 2.2 * env(t, 0, 0, 11, .03, 17, .12, 22, .2, 25, .06, 30, .03)
                            + .05 * (Math.sin(2 * Math.PI * 55 * t) + .6 * Math.sin(2 * Math.PI * 82.5 * t)) * env(t, 0, .6, 17, 1, 24, .4, 26, .8, 35, 1)
                            + (t < 6 ? .03 * (n * .6 + lp1 * 2) * (.5 + .5 * Math.sin(t * 13)) : 0); // api unggun berderak
                    for (double x : th) if (t > x && t < x + 2.4) s += lp1 * 14 * Math.exp(-(t - x) * 2.2);
                    if (t > 19.6 && t < 21.0) s += (n * .25 + lp1 * 5) * Math.exp(-(t - 19.6) * 2.5);   // ombak besar menelan perahu
                    if (t > 33 && t < 35) s += .18 * Math.sin(2 * Math.PI * 220 * t) * Math.exp(-(t - 33) * 2.2);
                    short v = (short) (Math.max(-1, Math.min(1, s * .8)) * 30000);
                    pcm[2 * i] = (byte) (v & 255); pcm[2 * i + 1] = (byte) (v >> 8);
                }
                if (done) return;
                clip = AudioSystem.getClip();
                clip.open(new AudioFormat(SR, 16, 1, true, false), pcm, 0, pcm.length);
                if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                    float db = gp.sfxVolumeOffsetDb();
                    gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
                }
                clip.start();
            } catch (Exception ignored) { }
        }, "intro-audio").start();
    }

    private void stopAudio() {
        try { if (clip != null) { clip.stop(); clip.close(); clip = null; } } catch (Exception ignored) { }
    }
}