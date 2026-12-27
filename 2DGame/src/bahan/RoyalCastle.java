package bahan;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import Main.GamePanel;

/**
 * Istana Kerajaan di wilayah kita (daratan atas, timur laut peta).
 *
 *  - Kompleksnya sebuah pulau persegi besar ({@link #X0}..{@link #X1} x {@link #Y0}..{@link #Y1} tile) yang dikelilingi
 *    parit air selebar {@link #MOAT} tile. Satu-satunya jalan darat: jembatan batu di selatan, lalu jalan utama
 *    yang turun ke selatan dan belok ke barat.
 *  - Isi halaman: istana di utara, galeri berpilar + lorong lengkung, alun-alun dengan air mancur, pasar (kios),
 *    lapangan latihan (orang-orangan, papan panahan, rak senjata, ring tanding), gerbang + menara jaga, pos penjaga, lampu.
 *  - Air/darat lewat {@link #land(float, float)} (dipanggil WorldGen.computeLand), lantai lewat {@link #ground(int, int)},
 *    bangunan berupa hiasan chunk ({@link #populate}), gambarnya {@link CastleArt}, collision lewat {@link #registerCollisions}.
 */
public final class RoyalCastle {

    private RoyalCastle() {}

    // ------------------------------------------------------------------ area (tile)
    public static final int X0 = 640, Y0 = 95, X1 = 760, Y1 = 205;   // pulau istana
    public static final int MOAT = 14;                                // lebar parit (lebar, biar benar-benar dikelilingi air)
    public static final int BRIDGE_ROWS = MOAT + 5;                   // tinggi jembatan (tile), dari tepi pulau sampai seberang parit
    public static final int AVE0 = 697, AVE1 = 704;                   // jalan utama (kolom, eksklusif di kanan)
    static final int ROAD_ROW0 = 240, ROAD_ROW1 = 247, ROAD_WEST = 455;  // jalan utama ke barat

    // lingkar kedua: tempat desa warga, mengelilingi parit istana, dibatasi parit luar (lebar sama: MOAT)
    public static final int OX0 = 588, OY0 = 41, OX1 = 812, OY1 = 259;   // tepi dalam parit luar
    static final float PLAZA_X = 700.5f, PLAZA_Y = 150.5f, PLAZA_R = 10.5f;
    public static final float RING_X = 733.5f, RING_Y = 176.5f, RING_R = 6f;

    // ------------------------------------------------------------------ tile lantai
    public static final int TILE_PAVE = 170, TILE_ROAD = 171, TILE_DIRT = 172, TILE_CURB = 173, TILE_PLAZA = 174;
    public static final int TILE_FIRST = TILE_PAVE, TILE_LAST = TILE_PLAZA;

    // ------------------------------------------------------------------ jenis hiasan (lanjutan WorldGen.K_*)
    public static final int K_CASTLE = 40, K_COLONNADE = 41, K_ARCH = 42, K_STALL = 43, K_CRATES = 44, K_GATEHOUSE = 45,
            K_TOWER = 46, K_SENTRY = 47, K_FOUNTAIN = 48, K_LAMP = 49, K_DUMMY = 50, K_TARGET = 51, K_RACK = 52, K_BRIDGE = 53, K_PORTAL = 54;

    public static boolean isKind(int k) { return k >= K_CASTLE && k <= K_PORTAL; }

    /**
     * Pos Pengawal Istana {kolom, baris, arah hadap}: arah 0 = bawah, 1 = atas, 2 = kiri, 3 = kanan (urutan Guardian.DIRS).
     * Tiap pos sudah dicek tidak menempel tembok / pilar / kios (lihat solids()).
     */
    public static final int[][] GUARD_POSTS = {
        {696, 120, 0}, {704, 120, 0},                       // kaki tangga istana, mengapit karpet merah
        {681, 119, 0}, {719, 119, 0},                       // samping pos jaga di sisi istana
        {696, 124, 3}, {704, 124, 2}, {696, 134, 3}, {704, 134, 2},   // barisan kehormatan di jalan utama
        {693, 151, 0}, {707, 151, 0},                       // alun-alun / air mancur
        {661, 138, 0}, {738, 138, 0},                       // ujung lorong lengkung
        {687, 158, 2}, {687, 176, 2},                       // pasar
        {726, 146, 1}, {745, 150, 3}, {733, 176, 0},        // lapangan latihan: orang-orangan, panahan, ring tanding
        {697, 190, 0}, {703, 190, 0},                       // di balik gerbang
        {697, 203, 0}, {703, 203, 0},                       // depan gerbang
        {697, 221, 0}, {703, 221, 0},                       // ujung jembatan
        {696, 226, 0}, {704, 226, 0},                       // pos jaga di seberang parit
        {644, 103, 0}, {756, 103, 0}, {644, 203, 0}, {756, 203, 0},   // pintu menara sudut
    };

    // ================================================================== layout: {kind, col, row, w, h, variant}

    private static final List<int[]> LAYOUT = new ArrayList<>();

    private static void add(int k, int c, int r, int w, int h, int v) { LAYOUT.add(new int[] {k, c, r, w, h, v}); }

    static {
        add(K_CASTLE, 683, 96, 35, 24, 0);                           // digambar 4x (lebih besar dari bangunan lain)
        // galeri berpilar di kiri-kanan depan istana (lorong beratap)
        for (int i = 0; i < 3; i++) {
            add(K_COLONNADE, 658 + i * 6, 122, 6, 4, i == 2 ? 1 : 0);
            add(K_COLONNADE, 724 + i * 6, 122, 6, 4, i == 2 ? 1 : 0);
        }
        // lorong lengkung dari galeri ke pasar dan ke lapangan latihan
        for (int i = 0; i < 3; i++) {
            add(K_ARCH, 662, 127 + i * 3, 4, 4, 0);
            add(K_ARCH, 734, 127 + i * 3, 4, 4, 1);
        }
        // pasar: 4 baris kios, tiap baris 5 kios
        int[] stallRows = {141, 152, 163, 174};
        for (int ri = 0; ri < stallRows.length; ri++)
            for (int ci = 0; ci < 5; ci++) add(K_STALL, 649 + ci * 7, stallRows[ri], 4, 4, (ri * 5 + ci) % 4);
        int[][] crates = {{654, 147}, {675, 148}, {668, 158}, {681, 169}, {660, 180}, {686, 182}, {650, 187}, {664, 188}, {678, 188}};
        for (int i = 0; i < crates.length; i++) add(K_CRATES, crates[i][0], crates[i][1], 2, 2, i & 1);
        // alun-alun
        add(K_FOUNTAIN, 698, 148, 5, 5, 0);
        // gerbang portal di jalan utama, antara istana dan air mancur (7 x 9 tile, animasi; art: PortalArt)
        add(K_PORTAL, 697, 134, 7, 9, 0);
        // lapangan latihan
        for (int i = 0; i < 6; i++) add(K_DUMMY, 715 + i * 4, 140, 2, 3, 0);
        for (int i = 0; i < 4; i++) add(K_TARGET, 750, 143 + i * 6, 2, 3, 0);
        add(K_RACK, 714, 151, 3, 2, 0);
        add(K_RACK, 714, 157, 3, 2, 1);
        add(K_RACK, 714, 163, 3, 2, 0);
        add(K_RACK, 744, 187, 3, 2, 1);
        add(K_RACK, 720, 187, 3, 2, 0);
        // gerbang + menara jaga di ujung jembatan, menara di sudut pulau
        add(K_GATEHOUSE, 690, 194, 21, 9, 0);
        add(K_TOWER, 642, 96, 4, 7, 0);
        add(K_TOWER, 754, 96, 4, 7, 0);
        add(K_TOWER, 642, 196, 4, 7, 0);
        add(K_TOWER, 754, 196, 4, 7, 0);
        // pos penjaga
        add(K_SENTRY, 678, 116, 3, 4, 0);
        add(K_SENTRY, 720, 116, 3, 4, 0);
        add(K_SENTRY, 692, Y1 + MOAT + 5, 3, 4, 1);
        add(K_SENTRY, 705, Y1 + MOAT + 5, 3, 4, 1);
        add(K_SENTRY, 452, 235, 3, 4, 1);
        // jembatan batu di atas parit
        add(K_BRIDGE, 695, Y1 - 1, 11, BRIDGE_ROWS, 0);
        // lingkar luar: gerbang + jembatan selatan, menara sudut, dan menara pengapit gerbang barat
        add(K_GATEHOUSE, 690, OY1 - 11, 21, 9, 0);
        add(K_BRIDGE, 695, OY1 - 1, 11, BRIDGE_ROWS, 0);
        for (int c : new int[] {OX0 + 6, OX1 - 10})
            for (int r : new int[] {OY0 + 4, OY1 - 12}) add(K_TOWER, c, r, 4, 7, 0);
        add(K_TOWER, OX0 + 2, ROAD_ROW0 - 8, 4, 7, 0);
        add(K_TOWER, OX0 + 2, ROAD_ROW1 + 1, 4, 7, 0);
        // lampu & panji di sepanjang jalan utama
        int[] aveLamps = {128, 134, 165, 172, 179, 186};
        for (int i = 0; i < aveLamps.length; i++) {
            add(K_LAMP, 694, aveLamps[i], 1, 3, i & 1);
            add(K_LAMP, 706, aveLamps[i], 1, 3, i & 1);
        }
        for (int r = Y1 + MOAT + 11; r <= ROAD_ROW0 - 4; r += 6) { add(K_LAMP, 695, r, 1, 3, 0); add(K_LAMP, 705, r, 1, 3, 0); }
        for (int c = 466, i = 0; c <= 690; c += 14, i++) {
            add(K_LAMP, c, ROAD_ROW0 - 3, 1, 3, i & 1);
            add(K_LAMP, c + 7, ROAD_ROW1, 1, 3, (i + 1) & 1);
        }
        // semak taman di samping & belakang istana
        for (int r = 99; r <= 114; r += 5)
            for (int c = 650; c <= 752; c += 6) {
                if (c > 674 && c < 724) continue;                    // tanah istana
                if ((c < 648 || c > 750) && r < 104) continue;       // menara sudut
                add(WorldGen.K_BUSH, c + ((r * 7 + c) % 3), r, 1, 1, 0);
            }
    }

    // ================================================================== air / darat

    static float sdRoundBox(float x, float y, float x0, float y0, float x1, float y1, float r) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f;
        float hx = (x1 - x0) * 0.5f - r, hy = (y1 - y0) * 0.5f - r;
        float qx = Math.abs(x - cx) - hx, qy = Math.abs(y - cy) - hy;
        float ox = Math.max(qx, 0f), oy = Math.max(qy, 0f);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0f) - r;
    }

    /** true kalau titik (tile) ada di pulau + parit + jembatan istana (dipakai banner area). */
    public static boolean inGrounds(float x, float y) {
        return x >= OX0 - MOAT - 2 && x < OX1 + MOAT + 2 && y >= OY0 - MOAT - 2 && y < OY1 + MOAT + 6;
    }

    /** 1 = pasti darat (pulau / jembatan), 0 = air parit, -1 = bukan urusan istana (pakai aturan biasa). */
    static int land(float x, float y) {
        if (!inGrounds(x, y)) return -1;
        if (x >= AVE0 && x < AVE1 && y >= Y1 - 1 && y < Y1 - 1 + BRIDGE_ROWS) return 1;   // jembatan
        if (sdRoundBox(x, y, X0, Y0, X1, Y1, 5f) <= 0f) return 1;                    // pulau
        float wob = (WorldGen.fbm(x * 0.09f + 5f, y * 0.09f + 3f, 7771, 2) - 0.5f) * 4f;
        if (sdRoundBox(x, y, X0 - MOAT, Y0 - MOAT, X1 + MOAT, Y1 + MOAT, 14f) + wob < 0f) return 0;   // parit dalam
        if (sdRoundBox(x, y, OX0, OY0, OX1, OY1, 18f) + wob <= 0f) return 1;                          // lingkar desa
        if (x >= AVE0 && x < AVE1 && y >= OY1 - 1 && y < OY1 - 1 + BRIDGE_ROWS) return 1;             // jembatan gerbang selatan
        if (x < OX0 + 1 && y >= ROAD_ROW0 && y < ROAD_ROW1) return 1;                                 // tanggul jalan gerbang barat
        return sdRoundBox(x, y, OX0 - MOAT, OY0 - MOAT, OX1 + MOAT, OY1 + MOAT, 30f) + wob < 0f ? 0 : -1;
    }

    private static boolean inRoad(int c, int r) {
        return (c >= AVE0 && c < AVE1 && r >= Y1 - 1 && r < OY1 + BRIDGE_ROWS)
            || (r >= ROAD_ROW0 && r < ROAD_ROW1 && c >= ROAD_WEST && c < AVE1);
    }

    private static boolean inRect(int c, int r, int c0, int r0, int c1, int r1) {
        return c >= c0 && c < c1 && r >= r0 && r < r1;
    }

    /**
     * Tile lantai istana di sel darat (c, r). Sekarang selalu -1 (rumput biasa): jalan, paving, alun-alun, dan lapangan
     * latihan digambar per piksel oleh {@link CastleGround} supaya tepinya tidak kotak-kotak. Aturan wilayahnya
     * (kotak jalan / pasar / lapangan, lingkaran alun-alun & arena) ada di {@link CastleGround#classify}.
     */
    static int ground(int c, int r) {
        return -1;
    }

    // ================================================================== objek

    /** Buang pohon/batu di area istana & jalan, lalu tambahkan bangunan yang titik tengahnya ada di chunk ini. */
    static void populate(List<WorldGen.Spawn> out, int col0, int row0, int size, int ts) {
        if (col0 + size < ROAD_WEST - 4 || col0 > OX1 + MOAT + 4 || row0 + size < OY0 - MOAT - 4 || row0 > OY1 + MOAT + 8) return;
        out.removeIf(s -> {
            int c0 = Math.floorDiv(s.x, ts) - 1, r0 = Math.floorDiv(s.y, ts) - 1;
            int c1 = Math.floorDiv(s.x + s.w - 1, ts) + 1, r1 = Math.floorDiv(s.y + s.h - 1, ts) + 1;
            if (c1 >= X0 - MOAT - 3 && c0 < X1 + MOAT + 3 && r1 >= Y0 - MOAT - 3 && r0 < Y1 + MOAT + 4) return true;
            for (int r = r0; r <= r1; r++) for (int c = c0; c <= c1; c++) if (inRoad(c, r)) return true;
            return false;
        });
        for (int[] p : LAYOUT) {
            int mc = p[1] + p[3] / 2, mr = p[2] + p[4] / 2;
            if (mc < col0 || mc >= col0 + size || mr < row0 || mr >= row0 + size) continue;
            out.add(new WorldGen.Spawn(p[0], p[1] * ts, p[2] * ts, p[3] * ts, p[4] * ts, 0, p[5]));
        }
    }

    /** Kotak solid tiap jenis bangunan, {x, y, w, h} dalam tile relatif ke pojok kiri-atas gambarnya. */
    static float[][] solids(int k, int v) {
        switch (k) {
            case K_CASTLE:    return new float[][] {{0.3f, 10f, 34.4f, 13.6f}};
            case K_COLONNADE: return v == 1
                    ? new float[][] {{0.15f, 3.55f, 0.7f, 0.4f}, {3.15f, 3.55f, 0.7f, 0.4f}, {5.15f, 3.55f, 0.7f, 0.4f}}
                    : new float[][] {{0.15f, 3.55f, 0.7f, 0.4f}, {3.15f, 3.55f, 0.7f, 0.4f}};
            case K_ARCH:      return new float[][] {{0.1f, 3.5f, 0.55f, 0.4f}, {3.35f, 3.5f, 0.55f, 0.4f}};
            case K_STALL:     return new float[][] {{0.2f, 2.5f, 3.6f, 1.2f}};
            case K_CRATES:    return new float[][] {{0.1f, 1.0f, 1.8f, 0.9f}};
            case K_GATEHOUSE: return new float[][] {{0.2f, 6.2f, 6.6f, 2.6f}, {14.2f, 6.2f, 6.6f, 2.6f}};
            case K_TOWER:     return new float[][] {{0.4f, 4.6f, 3.2f, 2.2f}};
            case K_SENTRY:    return new float[][] {{0.2f, 2.5f, 2.6f, 1.3f}};
            case K_FOUNTAIN:  return new float[][] {{0.3f, 1.9f, 4.4f, 2.9f}};
            case K_PORTAL:    return new float[][] {{0.7f, 5.9f, 5.6f, 2.7f}};
            case K_LAMP:      return new float[][] {{0.3f, 2.55f, 0.4f, 0.35f}};
            case K_DUMMY:     return new float[][] {{0.6f, 2.5f, 0.8f, 0.4f}};
            case K_TARGET:    return new float[][] {{0.3f, 2.4f, 1.4f, 0.5f}};
            case K_RACK:      return new float[][] {{0.1f, 1.2f, 2.8f, 0.7f}};
            case K_BRIDGE:    return new float[][] {{1.1f, 0.3f, 0.9f, BRIDGE_ROWS - 0.6f}, {9.0f, 0.3f, 0.9f, BRIDGE_ROWS - 0.6f}};
            default:          return new float[0][];
        }
    }

    /** Pasang semua tembok bangunan istana ke collision dunia (aman dipanggil berulang). */
    public static void registerCollisions(GamePanel gp) {
        int ts = gp.tileSize;
        for (int[] p : LAYOUT) {
            for (float[] s : solids(p[0], p[5])) {
                Rectangle r = new Rectangle(Math.round((p[1] + s[0]) * ts), Math.round((p[2] + s[1]) * ts),
                                            Math.round(s[2] * ts), Math.round(s[3] * ts));
                if (!gp.objCol.objects.contains(r)) gp.objCol.objects.add(r);
            }
        }
    }

    // ================================================================== tekstur lantai 16 x 16

    public static BufferedImage tileImage(int id) {
        BufferedImage im = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int n = (WorldGen.h2(x, y, id * 31) >>> 8) & 0xFF;          // noise per piksel 0..255
                int rgb;
                switch (id) {
                    case TILE_PAVE: {   // ubin batu krem, 8 x 8 berselang, tiap ubin menonjol (tepi kiri-atas terang, kanan-bawah gelap)
                        int ox = (y / 8) % 2 == 0 ? 0 : 4;
                        int lx = (x + ox) % 8, ly = y % 8;
                        boolean mortar = ly == 7 || lx == 7;
                        int slab = ((x + ox) / 8 + (y / 8) * 3) % 3;
                        int base = slab == 0 ? 0xD6CDB9 : slab == 1 ? 0xCDC3AE : 0xDCD4C2;
                        if (mortar) { rgb = ly == 7 && lx != 7 ? 0x7F7664 : 0x9C927F; break; }
                        rgb = shade(base, n, 10);
                        if (lx == 0 || ly == 0) rgb = lighten(rgb, 22);
                        else if (lx == 6 || ly == 6) rgb = lighten(rgb, -20);
                        else if (lx == 1 && ly == 1) rgb = lighten(rgb, 10);
                        break;
                    }
                    case TILE_ROAD: {   // batu bulat (cobblestone) abu kecokelatan
                        int ox = (y / 4) % 2 == 0 ? 0 : 2;
                        int cx = (x + ox) % 4, cy = y % 4;
                        boolean mortar = cx == 3 || cy == 3;
                        int stone = WorldGen.h2((x + ox) / 4, y / 4, 99) >>> 29;
                        int base = stone < 3 ? 0xA59C8C : stone < 6 ? 0x968C7B : 0xB3A996;
                        rgb = mortar ? 0x5F574C : (cx == 0 && cy == 0 ? lighten(base, 26) : cx == 2 || cy == 2 ? shade(base, 40, 0) - 0x0D0D0D : base);
                        break;
                    }
                    case TILE_DIRT:     // tanah padat lapangan latihan
                        rgb = n < 30 ? 0x8F6A3E : n > 230 ? 0xC9A26C : shade(0xB08A5A, n, 14);
                        break;
                    case TILE_CURB: {   // batu tepi gelap, bibir atas terang dan sisi bawah gelap
                        int lx = (x + ((y / 8) % 2) * 5) % 10, ly = y % 8;
                        boolean mortar = ly == 7 || lx == 9;
                        rgb = mortar ? 0x4E4A44 : shade(0x857E72, n, 12);
                        if (!mortar && ly == 0) rgb = 0xA8A196;
                        else if (!mortar && ly == 1) rgb = 0x9C958A;
                        else if (!mortar && ly == 6) rgb = lighten(rgb, -22);
                        else if (!mortar && lx == 0) rgb = lighten(rgb, 12);
                        break;
                    }
                    default: {          // alun-alun: belah ketupat krem / biru, tiap keping bertepi timbul
                        int dx = Math.abs(x - 8), dy = Math.abs(y - 8);
                        int d = dx + dy;
                        if (d == 7 || d == 8) rgb = 0x8F8675;
                        else if (d < 7) {
                            rgb = d < 3 ? 0x5C7FB8 : shade(0xE0D7C3, n, 8);
                            if (d == 6) rgb = lighten(rgb, (x < 8 ? 14 : -18));
                            else if (d == 2) rgb = lighten(rgb, (x < 8 ? 18 : -14));
                        } else rgb = shade(0xC9BEA6, n, 8);
                    }
                }
                im.setRGB(x, y, 0xFF000000 | rgb);
            }
        }
        return im;
    }

    private static int shade(int rgb, int n, int amp) {
        int d = (n * amp) / 255 - amp / 2;
        return lighten(rgb, d);
    }

    private static int lighten(int rgb, int d) {
        int r = Math.max(0, Math.min(255, ((rgb >> 16) & 0xFF) + d));
        int g = Math.max(0, Math.min(255, ((rgb >> 8) & 0xFF) + d));
        int b = Math.max(0, Math.min(255, (rgb & 0xFF) + d));
        return r << 16 | g << 8 | b;
    }
}
