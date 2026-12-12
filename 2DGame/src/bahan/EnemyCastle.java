package bahan;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import Main.GamePanel;

/** Kerajaan Musuh di selatan sungai: benteng bertembok dikelilingi parit, masuk lewat jembatan selatan, dijaga Guardian merah. */
public final class EnemyCastle {
    public static final int X0 = 486, Y0 = 664, SIZE = 48;   // pojok kiri-atas + lebar benteng (tile)
    private static final int MARGIN = 6;                     // tanah lapang di luar tembok
    private static final int TINT = 20;                      // jenis bangunan istana + 20 = versi musuhnya
    static final int K_WALL = 80, K_SIDE = 81, K_BRIDGE = RoyalCastle.K_BRIDGE + TINT;

    // pulau (benteng + tanah lapang), parit, dan jembatan
    private static final int I0 = X0 - MARGIN, J0 = Y0 - MARGIN, I1 = X0 + SIZE + MARGIN, J1 = Y0 + SIZE + MARGIN;
    private static final int MOAT = RoyalCastle.MOAT;        // sama dengan istana, biar gambar jembatannya pas
    private static final int BRIDGE_COL = X0 + 19, BRIDGE_ROW = J1 - 1;

    /** {kolom, baris (relatif X0,Y0), arah hadap}. Pos pertama = Panglima. */
    public static final int[][] GUARD_POSTS = {
        {24, 29, 0}, {21, 31, 0}, {27, 31, 0}, {9, 33, 3}, {38, 33, 2}, {14, 38, 0},
        {34, 38, 0}, {22, 42, 0}, {26, 42, 0}, {22, 50, 0}, {26, 50, 0}};

    private static final List<int[]> LAYOUT = new ArrayList<>();   // {jenis, kolom, baris, lebar, tinggi, variasi}

    private static void add(int k, int c, int r, int w, int h) { LAYOUT.add(new int[] {k, c, r, w, h, k == K_WALL ? w : k == K_SIDE ? h : 0}); }
    private static void royal(int k, int c, int r, int w, int h) { add(k + TINT, c, r, w, h); }

    static {
        royal(RoyalCastle.K_BRIDGE, 19, SIZE + MARGIN - 1, 11, RoyalCastle.BRIDGE_ROWS);
        for (int c = 0; c < SIZE; c += 8) add(K_WALL, c, -1, 8, 4);          // potongan besar = lebih sedikit gambar
        for (int c : new int[] {0, 7, 34, 41}) add(K_WALL, c, 44, 7, 4);     // tengahnya ditutup gerbang
        for (int r = 1; r < 45; r += 11) { add(K_SIDE, 0, r, 2, 11); add(K_SIDE, SIZE - 2, r, 2, 11); }
        royal(RoyalCastle.K_CASTLE, 7, 3, 35, 24);
        royal(RoyalCastle.K_GATEHOUSE, 14, 39, 21, 9);
        for (int c : new int[] {-1, 45}) { royal(RoyalCastle.K_TOWER, c, -3, 4, 7); royal(RoyalCastle.K_TOWER, c, 42, 4, 7); }
        royal(RoyalCastle.K_SENTRY, 14, 28, 3, 4);
        royal(RoyalCastle.K_SENTRY, 31, 28, 3, 4);
        for (int r : new int[] {29, 35}) { royal(RoyalCastle.K_LAMP, 19, r, 1, 3); royal(RoyalCastle.K_LAMP, 29, r, 1, 3); }
        royal(RoyalCastle.K_RACK, 5, 32, 3, 2);
        royal(RoyalCastle.K_RACK, 5, 36, 3, 2);
        royal(RoyalCastle.K_RACK, 40, 32, 3, 2);
        royal(RoyalCastle.K_DUMMY, 39, 36, 2, 3);
        royal(RoyalCastle.K_DUMMY, 42, 36, 2, 3);
    }

    public static boolean isKind(int k) {
        return (k >= RoyalCastle.K_CASTLE + TINT && k <= K_BRIDGE) || k == K_WALL || k == K_SIDE;
    }

    /** Digambar rata di bawah semua objek berdiri. */
    static boolean isFlat(int k) { return k == K_BRIDGE || k == K_SIDE; }

    public static boolean inGrounds(float x, float y) {
        return x >= I0 - MOAT - 2 && x < I1 + MOAT + 2 && y >= J0 - MOAT - 2 && y < J1 + MOAT + 8;
    }

    /** 1 = darat (pulau / jembatan), 0 = air parit, -1 = pakai aturan dunia biasa. */
    static int land(float x, float y) {
        if (!inGrounds(x, y)) return -1;
        int end = BRIDGE_ROW + RoyalCastle.BRIDGE_ROWS;
        if (x >= BRIDGE_COL + 2 && x < BRIDGE_COL + 9 && y >= BRIDGE_ROW && y < end) return 1;
        if (x >= BRIDGE_COL && x < BRIDGE_COL + 11 && y >= end - 1 && y < end + 5) return 1;   // daratan di ujung jembatan
        if (RoyalCastle.sdRoundBox(x, y, I0, J0, I1, J1, 5f) <= 0f) return 1;
        float wob = (WorldGen.fbm(x * 0.09f + 5f, y * 0.09f + 3f, 7771, 2) - 0.5f) * 4f;
        return RoyalCastle.sdRoundBox(x, y, I0 - MOAT, J0 - MOAT, I1 + MOAT, J1 + MOAT, 14f) + wob < 0f ? 0 : -1;
    }

    /** Lantai tanah gelap + jalan ke gerbang, di-bake sekali per chunk (tanpa garis kotak-kotak). */
    static IceGround.Result bakeGround(int col0, int row0, int size) {
        if (col0 + size <= X0 || col0 >= X0 + SIZE || row0 + size <= Y0 || row0 >= Y0 + SIZE) return null;
        final int P = IceGround.PPT, W = size * P;
        int[] out = new int[W * W];
        for (int y = 0; y < W; y++) {
            for (int x = 0; x < W; x++) {
                int gx = col0 * P + x, gy = row0 * P + y;
                float tx = gx / (float) P - X0, ty = gy / (float) P - Y0;   // tile relatif benteng
                if (tx < 1 || tx >= SIZE - 1 || ty < 1 || ty >= SIZE - 1) continue;
                float n = 0.65f * WorldGen.vnoise(gx * 0.03f, gy * 0.03f, 911) + 0.35f * WorldGen.vnoise(gx * 0.11f, gy * 0.11f, 912);
                boolean road = ty > 26 && Math.abs(tx - 24.5f) < 3f + (n - 0.5f) * 2f;
                float grain = WorldGen.rnd(gx, gy, 913);
                int d = (int) ((n - 0.5f) * 34) + (grain < 0.025f ? 18 : grain > 0.97f ? -14 : 0);
                int base = road ? 0x6E5D4E : 0x4E433D;
                out[y * W + x] = 0xFF000000 | (((base >> 16) & 255) + d) << 16 | (((base >> 8) & 255) + d) << 8 | ((base & 255) + d);
            }
        }
        boolean[] covered = new boolean[size * size];
        for (int r = 0; r < size; r++)
            for (int c = 0; c < size; c++) {
                int tx = col0 + c - X0, ty = row0 + r - Y0;
                covered[r * size + c] = tx >= 1 && tx < SIZE - 1 && ty >= 1 && ty < SIZE - 1;
            }
        BufferedImage img = new BufferedImage(W, W, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, W, out, 0, W);
        return new IceGround.Result(img, covered);
    }

    static void populate(List<WorldGen.Spawn> out, int col0, int row0, int size, int ts) {
        if (col0 + size < I0 - MOAT - 2 || col0 > I1 + MOAT + 2 || row0 + size < J0 - MOAT - 2 || row0 > J1 + MOAT + 8) return;
        out.removeIf(s -> s.x + s.w > (I0 - MOAT - 2) * ts && s.x < (I1 + MOAT + 2) * ts
                && s.y + s.h > (J0 - MOAT - 2) * ts && s.y < (J1 + MOAT + 8) * ts);
        for (int[] p : LAYOUT) {
            int c = X0 + p[1], r = Y0 + p[2], mc = c + p[3] / 2, mr = r + p[4] / 2;
            if (mc < col0 || mc >= col0 + size || mr < row0 || mr >= row0 + size) continue;
            out.add(new WorldGen.Spawn(p[0], c * ts, r * ts, p[3] * ts, p[4] * ts, 0, p[5]));
        }
    }

    public static void registerCollisions(GamePanel gp) {
        int ts = gp.tileSize;
        for (int[] p : LAYOUT) {
            float[][] solids = p[0] == K_WALL ? new float[][] {{0, 2, p[3], 2}}
                    : p[0] == K_SIDE ? new float[][] {{0, 0, 2, p[4]}} : RoyalCastle.solids(p[0] - TINT, p[5]);
            for (float[] s : solids) {
                Rectangle r = new Rectangle(Math.round((X0 + p[1] + s[0]) * ts), Math.round((Y0 + p[2] + s[1]) * ts),
                                            Math.round(s[2] * ts), Math.round(s[3] * ts));
                if (!gp.objCol.objects.contains(r)) gp.objCol.objects.add(r);
            }
        }
    }

    // ------------------------------------------------------------------ gambar

    private static final Map<Integer, BufferedImage> CACHE = new ConcurrentHashMap<>();

    static BufferedImage image(CastleArt cas, int k, int v) {
        return CACHE.computeIfAbsent(k * 100 + v, key -> k >= K_WALL ? paint(k, v) : tint(cas.image(k - TINT, v)));
    }

    /** Bangunan istana diwarnai ulang: biru jadi merah darah, batu jadi gelap, emas tetap. */
    private static BufferedImage tint(BufferedImage src) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = src.getRGB(0, 0, w, h, null, 0, w);
        float[] c = new float[3];
        for (int i = 0; i < px.length; i++) {
            int a = px[i] >>> 24;
            if (a == 0) continue;
            Color.RGBtoHSB((px[i] >> 16) & 255, (px[i] >> 8) & 255, px[i] & 255, c);
            if (c[0] > 0.48f && c[0] < 0.78f && c[1] > 0.2f) { c[0] = 0.99f; c[2] *= 0.8f; }
            else if (!(c[0] > 0.07f && c[0] < 0.18f && c[1] > 0.55f)) { c[1] *= 0.6f; c[2] *= 0.45f; }
            px[i] = a << 24 | (Color.HSBtoRGB(c[0], c[1], c[2]) & 0xFFFFFF);
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, px, 0, w);
        return out;
    }

    private static void block(Graphics2D g, int x, int y, int w, int h, int rgb) {
        g.setColor(new Color(0x17131A));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(rgb));
        g.fillRect(x + 1, y + 1, w - 2, h - 2);
    }

    /** Tembok depan (lebar n tile) atau tembok samping (panjang n tile). */
    private static BufferedImage paint(int k, int n) {
        int w = k == K_WALL ? n * 16 : 32, h = k == K_WALL ? 64 : n * 16;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        if (k == K_WALL) {
            block(g, 0, 8, w, 18, 0x554C58);                                  // lantai atas
            for (int x = 2; x < w; x += 16) block(g, x, 0, 12, 12, 0x6A606C); // gigi tembok
            for (int y = 24; y < 64; y += 8)
                for (int x = (y / 8) % 2 * -8; x < w; x += 16) block(g, x, y, 16, 8, 0x40383F);
            g.setColor(new Color(0x8E1B22));
            g.fillRect(0, 26, w, 3);                                          // garis panji merah
        } else {
            block(g, 0, 0, 32, h, 0x554C58);
            for (int y = 2; y < h; y += 16) { block(g, 0, y, 9, 11, 0x6A606C); block(g, 23, y, 9, 11, 0x6A606C); }
        }
        g.dispose();
        return im;
    }
}
