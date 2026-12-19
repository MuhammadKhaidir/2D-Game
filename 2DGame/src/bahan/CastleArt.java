package bahan;

import java.awt.image.BufferedImage;
import java.util.Random;

import bahan.Sprite3D.Hit;
import bahan.Sprite3D.Tex;

/**
 * Gambar Istana Kerajaan dan isi halamannya. Semua benda dirakit sebagai model 3D kecil lalu dipotret oleh
 * {@link Sprite3D} (kamera oblique, matahari dari kiri-atas, bayangan jatuh + ambient occlusion), jadi sprite 2D yang
 * bervolume. Ukuran tiap gambar harus cocok dengan layout di {@link RoyalCastle}: 16 piksel seni = 1 tile, diperbesar
 * {@link #Z}x (tile 48 px); istana sendiri 12 piksel seni per tile, diperbesar 4x.
 */
public final class CastleArt {

    public static final int Z = 3;

    // ------------------------------------------------------------------ palet
    private static final int ST = 0xC4BAA6, ST_LT = 0xDDD5C3, ST_DK = 0x948B7A, ST_FLOOR = 0xB4AA95;
    private static final int ROOF = 0x3F62B4, ROOF_D = 0x2B4890;
    private static final int GOLD = 0xE9BA3B, GOLD_D = 0xA9771B, GOLD_HI = 0xFFE58A;
    private static final int RED = 0xB5352B, RED_D = 0x7E211C;
    private static final int WOOD = 0x8A5A2B, WOOD_D = 0x5B3818, WOOD_HI = 0xB07A43;
    private static final int GLOW = 0xFFD27A, GLOW_HI = 0xFFF4C8, WIN = 0x1D2536;
    private static final int WATER = 0x3F7FC8, WATER_HI = 0x8CC4F0, WATER_D = 0x2A5C9A;
    private static final int LEAF = 0x3F8F3A, LEAF_D = 0x2A6428, IRON = 0x3A3D44, STEEL = 0xC9D0D8;

    public final BufferedImage castle = castle();
    public final BufferedImage[] colonnade = {colonnade(false), colonnade(true)};
    public final BufferedImage[] arch = {arch(0xE86A9A), arch(0xF2D04A)};
    public final BufferedImage[] stall = {stall(0), stall(1), stall(2), stall(3)};
    public final BufferedImage[] crates = {crates(0), crates(1)};
    public final BufferedImage gatehouse = gatehouse();
    public final BufferedImage tower = tower();
    public final BufferedImage[] sentry = {sentry(false), sentry(true)};
    public final BufferedImage[] fountain = {fountain(0), fountain(1), fountain(2), fountain(3)};
    public final BufferedImage[] portal = PortalArt.frames();   // gerbang portal: 12 frame animasi (lihat PortalArt)
    public final BufferedImage[] lamp = {lamp(false), lamp(true)};
    public final BufferedImage dummy = dummy();
    public final BufferedImage target = target();
    public final BufferedImage[] rack = {rack(false), rack(true)};
    public final BufferedImage bridge = bridge();

    public BufferedImage image(int kind, int v) {
        switch (kind) {
            case RoyalCastle.K_CASTLE:    return castle;
            case RoyalCastle.K_COLONNADE: return colonnade[v & 1];
            case RoyalCastle.K_ARCH:      return arch[v & 1];
            case RoyalCastle.K_STALL:     return stall[v & 3];
            case RoyalCastle.K_CRATES:    return crates[v & 1];
            case RoyalCastle.K_GATEHOUSE: return gatehouse;
            case RoyalCastle.K_TOWER:     return tower;
            case RoyalCastle.K_SENTRY:    return sentry[v & 1];
            case RoyalCastle.K_FOUNTAIN:  return fountain[0];
            case RoyalCastle.K_PORTAL:    return portal[0];
            case RoyalCastle.K_LAMP:      return lamp[v & 1];
            case RoyalCastle.K_DUMMY:     return dummy;
            case RoyalCastle.K_TARGET:    return target;
            case RoyalCastle.K_RACK:      return rack[v & 1];
            case RoyalCastle.K_BRIDGE:    return bridge;
            default:                      return null;
        }
    }

    /** Frame portal saat ini (berganti tiap 100 ms, satu putaran 1,2 detik). */
    public BufferedImage portalFrame() {
        return portal[(int) ((System.nanoTime() / 100_000_000L) % portal.length)];
    }

    /** Frame air mancur saat ini (4 frame, berganti tiap 160 ms). */
    public BufferedImage fountainFrame() {
        return fountain[(int) ((System.nanoTime() / 160_000_000L) & 3)];
    }

    // ================================================================== bahan tekstur

    private static int emit(int rgb) { return (Sprite3D.EMIT << 24) | (rgb & 0xFFFFFF); }

    private static int mul(int c, double f) { return Sprite3D.mul(c, f); }

    /** Tembok bata batu; makin dekat tanah makin kusam. */
    private static Tex stone(int base, int seed) {
        return h -> {
            int c = Sprite3D.brick(h.u, h.v, base, seed, 11, 6);
            if (h.py < 20 && h.ny < 0.8) c = mul(c, 0.76 + 0.24 * Math.max(0, h.py) / 20);
            return c;
        };
    }

    private static Tex wood(int base, int seed) { return h -> Sprite3D.planks(h.u, h.v, base, seed, 5); }

    private static Tex roof(int base, int seed) { return h -> Sprite3D.shingles(h.u, h.v, base, seed, 8, 4); }

    private static Tex solid(int rgb) { final int c = 0xFF000000 | rgb; return h -> c; }

    /** Lapisan hiasan di atas tekstur dasar; hiasan mengembalikan 0 kalau tidak mengenai titik itu. */
    private static Tex layer(Tex base, Tex... over) {
        return h -> {
            for (Tex o : over) { int c = o.at(h); if (c != 0) return c; }
            return base.at(h);
        };
    }

    interface Fill { int c(double x, double y, double dTop, double dSide, Hit h); }

    /** Bukaan (jendela / pintu / lorong) di muka depan: persegi + setengah elips di atas, berbingkai. Koordinat pakai h.u dan tinggi dunia. */
    private static Tex opening(double cx, double y0, double w, double hh, double arcH, double fw, int frame, Fill f) {
        return h -> {
            if (h.nz > -0.30) return 0;
            double x = h.u - cx, y = h.py - y0, hw = w / 2, ay = y - hh;
            boolean rect = Math.abs(x) <= hw && y >= 0 && y <= hh;
            double e = arcH > 0 && ay > 0 ? Math.sqrt((x / hw) * (x / hw) + (ay / arcH) * (ay / arcH)) : 9;
            if (rect || e <= 1) {
                double dTop = e <= 1 && ay > 0 ? (1 - e) * Math.min(hw, arcH) : hh - y;
                return f.c(x, y, dTop, hw + x, h);
            }
            double ew = arcH > 0 && ay > 0 ? Math.sqrt((x / (hw + fw)) * (x / (hw + fw)) + (ay / (arcH + fw)) * (ay / (arcH + fw))) : 9;
            boolean fr = (Math.abs(x) <= hw + fw && y >= -fw * 0.6 && y <= hh) || ew <= 1 || (arcH <= 0 && Math.abs(x) <= hw + fw && y <= hh + fw);
            if (!fr) return 0;
            double lit = y < 0 ? 1.12 : (x < -hw ? 1.06 : (x > hw ? 0.86 : 1.0));
            return mul(0xFF000000 | frame, lit);
        };
    }

    private static Tex window(double cx, double y0, double w, double hh, boolean glow) {
        return opening(cx, y0, w, hh, w / 2, 1.5, ST_LT, (x, y, dTop, dSide, h) -> {
            double sh = 1;
            if (dTop < 2.2) sh *= 0.55;
            if (dSide < 1.6) sh *= 0.72;
            if (glow) {
                double k = 0.80 + 0.20 * Math.min(1, y / Math.max(1, hh)) ;
                boolean mullion = Math.abs(x) < 0.55 || Math.abs(y - hh * 0.58) < 0.55;
                int c = mullion ? 0x7A5624 : mul(0xFF000000 | GLOW, k * sh + 0.1);
                return emit(c);
            }
            return mul(0xFF000000 | WIN, (0.8 + 0.5 * (1 - y / Math.max(1, hh))) * sh + (y < 1 ? 0.6 : 0));
        });
    }

    /** Pintu kayu berpaku + bingkai batu berlengkung. */
    private static Tex door(double cx, double y0, double w, double hh, double arcH) {
        return opening(cx, y0, w, hh, arcH, 3.0, ST_LT, (x, y, dTop, dSide, h) -> {
            double sh = dTop < 3 ? 0.55 + 0.15 * dTop : 1;
            if (dSide < 2) sh *= 0.75;
            int c = Sprite3D.planks(h.u, h.py, WOOD_D, 7, 6);
            if (Math.abs(x) < 0.8) c = 0xFF1A120A;
            double band = (y % 22);
            if (band > 6 && band < 9.5 && y > 4) c = mul(0xFF000000 | IRON, 1.0 + (band < 7 ? 0.3 : 0));
            if (Math.abs(Math.abs(x) - 4.5) < 1.6 && Math.abs(y - hh * 0.45) < 1.6) c = mul(0xFF000000 | GOLD, 1.0);
            return mul(c, sh);
        });
    }

    /** Panji kerajaan: papan tipis menempel di tembok, bawahnya runcing, mahkota emas. */
    private static Tex bannerTex(double w, double hh, double x0, double yTop) {
        return h -> {
            double x = h.px - x0, y = yTop - h.py;          // y ke bawah dari tepi atas
            if (h.nz > -0.5 && h.ny < 0.5) return mul(0xFF000000 | RED_D, 0.8);
            double tip = hh - Math.abs(x - w / 2) * 0.55;
            if (y > tip) return Sprite3D.CUT;
            int c = mul(0xFF000000 | RED, 0.95 + 0.07 * Math.sin(x * 1.1));
            if (x < 1.2 || x > w - 1.6 || y < 1.4) c = mul(0xFF000000 | GOLD, 0.95);
            double cx = x - w / 2, cy = y - hh * 0.38;
            boolean crown = (Math.abs(cx) <= 3.2 && cy >= 0 && cy <= 2.4) || (Math.abs(cx) <= 3.2 && cy < 0 && cy > -3.2 && (Math.abs(Math.abs(cx) - 2.6) < 0.7 || Math.abs(cx) < 0.7));
            if (crown) c = mul(0xFF000000 | GOLD_HI, 1.0);
            return c;
        };
    }

    /** Hiasan yang dipasang di muka depan: tembok luar menyala kuning (lentera) dll. */
    private static Tex roseWindow(double cx, double cy, double r) {
        return h -> {
            if (h.nz > -0.30) return 0;
            double x = h.u - cx, y = h.py - cy, d = Math.hypot(x, y);
            if (d > r + 1.8) return 0;
            if (d > r) return mul(0xFF000000 | GOLD, y > 0 ? 1.1 : 0.7);
            if (d < 2.6) return emit(GLOW_HI);
            boolean spoke = Math.abs(x) < 0.9 || Math.abs(y) < 0.9 || Math.abs(Math.abs(x) - Math.abs(y)) < 0.8;
            if (spoke) return mul(0xFF000000 | 0xD24848, 0.9);
            double a = Math.atan2(y, x);
            int c = ((int) Math.floor((a + Math.PI) / (Math.PI / 4)) & 1) == 0 ? 0x3060B8 : 0x4A86E0;
            return emit(mul(0xFF000000 | c, 0.75 + 0.3 * (1 - d / r)));
        };
    }

    // ================================================================== bahan model

    /** Merlon (gigi tembok) sepanjang sumbu x. */
    private static void merlons(Sprite3D s, double x0, double x1, double y, double z, double depth, int seed) {
        Tex t = stone(ST_LT, seed);
        for (double x = x0; x + 6 <= x1 + 0.01; x += 11) s.box(x, y, z, x + 6, y + 6, z + depth).tex(t);
    }

    /** Menara bundar beratap kerucut, lengkap lis emas di bawah atap. */
    private static void roundTower(Sprite3D s, double cx, double cz, double r, double y0, double y1, double coneH, int seed, Tex wallDecor) {
        s.cyl(cx, cz, r, y0, y1).tex(wallDecor != null ? wallDecor : stone(ST, seed));
        s.frustum(cx, cz, r + 1.6, r + 2.4, y1 - 1, y1 + 3).color(ST_LT);
        s.frustum(cx, cz, r + 3.6, r + 3.6, y1 + 3, y1 + 5).tex(solid(GOLD)).metal(0.4);
        s.cone(cx, cz, r + 4.5, y1 + 5, y1 + 5 + coneH).tex(roof(ROOF, seed + 1));
        s.ball(cx, y1 + 5 + coneH + 1.5, cz, 2.0).color(GOLD).metal(0.8);
    }

    private static void flag(Sprite3D s, double x, double y, double z, boolean right) {
        s.cyl(x, z, 0.6, y, y + 15).color(IRON);
        final double d = right ? 1 : -1;
        s.box(Math.min(x, x + d * 12), y + 8, z - 0.4, Math.max(x, x + d * 12), y + 15, z + 0.4).tex(h -> {
            double k = (h.px - x) * d / 12.0, up = h.py - (y + 8);
            if (up > 7 - 3.4 * k) return Sprite3D.CUT;
            if (h.ny > 0.5 || Math.abs(h.nx) > 0.5) return mul(0xFF000000 | RED_D, 0.9);
            return mul(0xFF000000 | RED, 0.9 + 0.12 * Math.sin(k * 7));
        }).noOutline();
    }

    private static BufferedImage done(Sprite3D s, int zoom) { return s.render(zoom); }

    // ================================================================== istana 420 x 288 (diperbesar 4x, 35 x 24 tile)

    private static void torch(Sprite3D s, double x, double y, double z) {
        s.box(x - 0.8, y, z - 0.8, x + 0.8, y + 6, z + 0.8).color(IRON);
        s.box(x - 1.6, y + 6, z - 1.6, x + 1.6, y + 7, z + 1.6).color(IRON);
        s.ball(x, y + 9, z, 2.3).tex(h -> emit(h.py > y + 9 ? 0xFFC24D : 0xFF7A2B)).noOutline();
        s.glow(x, y + 9, z, 13, 0x66FFAA40);
    }

    private static BufferedImage castle() {
        Sprite3D s = new Sprite3D(420, 288, 262);
        s.aoRange = 14;
        s.floor(-20, 440, -60, 170);

        // fondasi + tangga + karpet merah
        s.box(2, 0, -8, 418, 9, 112).tex(h -> h.ny > 0.8 ? Sprite3D.brick(h.u, h.v, ST_FLOOR, 4, 14, 7) : stone(ST_DK, 3).at(h));
        Tex stepTex = h -> {
            if (h.ny > 0.8 && Math.abs(h.px - 208) < 15) {
                if (Math.abs(h.px - 208) > 13) return mul(0xFF000000 | GOLD, 0.95);
                return mul(0xFF000000 | RED, 0.92 + 0.08 * Math.sin(h.pz * 1.3));
            }
            return h.ny > 0.8 ? Sprite3D.brick(h.u, h.v, ST_LT, 6, 14, 7) : stone(ST, 5).at(h);
        };
        s.box(160, 0, -26, 256, 3, -8).tex(stepTex);
        s.box(166, 0, -20, 250, 6, -8).tex(stepTex);
        s.box(172, 0, -14, 244, 9, -8).tex(stepTex);

        // sayap kiri & kanan
        for (int side = 0; side < 2; side++) {
            double x0 = side == 0 ? 30 : 286;
            Tex wallT = layer(stone(ST, 10 + side),
                window(x0 + 26, 62, 8, 16, side == 0), window(x0 + 50, 62, 8, 16, side == 1),
                window(x0 + 26, 26, 8, 16, side == 1), window(x0 + 50, 26, 8, 16, side == 0));
            if (side == 1) wallT = layer(stone(ST, 11),
                window(x0 + 50, 62, 8, 16, true), window(x0 + 74, 62, 8, 16, false),
                window(x0 + 50, 26, 8, 16, false), window(x0 + 74, 26, 8, 16, true));
            else wallT = layer(stone(ST, 10),
                window(x0 + 26, 62, 8, 16, true), window(x0 + 50, 62, 8, 16, false),
                window(x0 + 26, 26, 8, 16, false), window(x0 + 50, 26, 8, 16, true));
            s.box(x0, 9, 0, x0 + 100, 98, 46).tex(wallT);
            merlons(s, x0 + 2, x0 + 98, 98, 0, 3.5, 20 + side);
            merlons(s, x0 + 2, x0 + 98, 98, 42.5, 3.5, 22 + side);
            s.box(x0 - 1, 94, -1.5, x0 + 101, 98, 47.5).tex(stone(ST_LT, 30 + side));   // lis atas tembok
        }

        // bangunan inti (keep): tembok, gerbang, jendela mawar, panji
        Tex keepT = layer(stone(ST, 40),
            door(208, 9, 44, 44, 22),
            roseWindow(208, 114, 12),
            window(160, 92, 9, 17, true), window(182, 92, 9, 17, false),
            window(234, 92, 9, 17, false), window(256, 92, 9, 17, true),
            window(160, 46, 9, 17, false), window(256, 46, 9, 17, true));
        s.box(128, 9, 0, 288, 140, 66).tex(keepT);
        s.box(125, 136, -4, 291, 141, 70).tex(stone(ST_LT, 41));                 // lis bawah atap
        s.hip(120, 296, -8, 74, 141, 177, 62, 30).tex(roof(ROOF, 42));
        for (int i = 0; i < 3; i++) {                                            // jendela loteng
            double dx = 168 + i * 40;
            s.gable(dx - 9, dx + 9, -5, 16, 160, 172, false).tex(roof(ROOF_D, 43 + i));
            s.box(dx - 7, 150, -4, dx + 7, 160, 12).tex(layer(stone(ST_LT, 44), window(dx, 150.5, 6, 6, true)));
        }
        s.box(133, 90, -1.3, 147, 130, 0).tex(bannerTex(14, 40, 133, 130)).noOutline();
        s.box(269, 90, -1.3, 283, 130, 0).tex(bannerTex(14, 40, 269, 130)).noOutline();
        s.box(131, 130, -2.0, 149, 132, 0).color(GOLD).metal(0.5);
        s.box(267, 130, -2.0, 285, 132, 0).color(GOLD).metal(0.5);
        torch(s, 168, 48, -1.6);
        torch(s, 248, 48, -1.6);

        // menara-menara
        Tex slit1 = layer(stone(ST, 50), window(0, 40, 7, 14, true), window(0, 88, 7, 14, false), window(0, 128, 7, 14, true));
        Tex slit2 = layer(stone(ST, 51), window(0, 40, 7, 14, false), window(0, 88, 7, 14, true), window(0, 128, 7, 14, false));
        roundTower(s, 112, 24, 21, 9, 172, 44, 60, slit1);
        roundTower(s, 308, 24, 21, 9, 172, 44, 61, slit2);
        Tex cor1 = layer(stone(ST, 52), window(0, 32, 7, 14, false), window(0, 72, 7, 14, true));
        Tex cor2 = layer(stone(ST, 53), window(0, 32, 7, 14, true), window(0, 72, 7, 14, false));
        roundTower(s, 25, 26, 21, 9, 128, 38, 62, cor1);
        roundTower(s, 395, 26, 21, 9, 128, 38, 63, cor2);
        Tex mid = layer(stone(ST, 54), window(0, 176, 9, 16, true));
        roundTower(s, 208, 30, 22, 9, 206, 28, 64, mid);

        flag(s, 208, 8 + 206 + 28 + 5 - 4, 30, true);
        flag(s, 112, 172 + 44 + 5 - 3, 24, true);
        flag(s, 308, 172 + 44 + 5 - 3, 24, false);
        flag(s, 25, 128 + 38 + 5 - 3, 26, true);
        flag(s, 395, 128 + 38 + 5 - 3, 26, false);
        return done(s, 4);
    }

    // ================================================================== pembantu bentuk datar (perisai, cakram)

    /** Papan tipis berbentuk bebas (bentuk ditentukan tekstur lewat CUT), menghadap depan. */
    private static Sprite3D.Shape bill(Sprite3D s, double cx, double cy, double z, double w, double hh, Tex t) {
        return s.box(cx - w / 2, cy - hh / 2, z - 0.7, cx + w / 2, cy + hh / 2, z + 0.7).tex(t);
    }

    /** Perisai layang: warna dasar, salib emas, tepi emas. */
    private static Tex shieldTex(double cx, double cy, double w, double hh, int color) {
        return h -> {
            if (h.nz > -0.5) return mul(0xFF000000 | GOLD_D, 0.8);
            double x = Math.abs(h.px - cx), y = (h.py - cy) / (hh / 2);       // y -1 bawah .. 1 atas
            double half = (w / 2) * (y > 0 ? 1.0 : 1.0 - 0.55 * (-y) * (-y));
            if (x > half || y < -1) return Sprite3D.CUT;
            if (x > half - 1.3 || y > 1 - 2.0 / hh || y < -1 + 1.8 / hh) return mul(0xFF000000 | GOLD, 0.95);
            if (x < 0.9 || Math.abs(y - 0.25) < 0.1) return mul(0xFF000000 | GOLD_HI, 0.9);
            return mul(0xFF000000 | color, 0.9 + 0.2 * (1 - (x / (w / 2))));
        };
    }

    private static Tex discTex(double cx, double cy, double r, int color, int rim) {
        return h -> {
            double d = Math.hypot(h.px - cx, h.py - cy);
            if (d > r) return Sprite3D.CUT;
            if (h.nz > -0.5) return mul(0xFF000000 | rim, 0.7);
            if (d > r - 1.5) return mul(0xFF000000 | rim, 1.0);
            if (d < 2.0) return mul(0xFF000000 | GOLD, 1.0);
            return mul(0xFF000000 | color, 1.0 - 0.15 * d / r + 0.1);
        };
    }

    private static void ringMerlons(Sprite3D s, double cx, double cz, double r, double y, int n, int seed) {
        Tex t = stone(ST_LT, seed);
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            double px = cx + Math.sin(a) * r, pz = cz - Math.cos(a) * r;
            s.obox(px, pz, 3.2, 1.8, a, y, y + 6).tex(t);
        }
    }

    // ================================================================== gerbang + menara jaga 336 x 144 (21 x 9 tile)

    private static BufferedImage gatehouse() {
        Sprite3D s = new Sprite3D(336, 144, 138);
        s.aoRange = 12;
        s.floor(-10, 100, -40, 100);
        s.floor(236, 350, -40, 100);
        s.floor(100, 236, -40, 13);                                              // lorong dibiarkan kosong supaya jalan tetap terlihat
        // dinding penghubung di atas jalan (lorong lengkung tembus)
        Tex wallT = layer(stone(ST, 70),
            opening(168, 0, 112, 50, 28, 4.0, ST_LT, (x, y, dTop, dSide, h) ->
                (dTop < 13 && (Math.abs(x) % 7 < 2.0 || (y % 11) < 2.0)) ? mul(0xFF000000 | IRON, 0.9) : Sprite3D.CUT),
            h -> {      // sisi belakang lorong ikut berlubang
                if (h.nz < 0.30) return 0;
                double x = h.px - 168, y = h.py, ay = y - 50;
                boolean in = Math.abs(x) <= 56 && (y <= 50 || (ay > 0 && (x / 56) * (x / 56) + (ay / 28) * (ay / 28) <= 1));
                return in ? Sprite3D.CUT : 0;
            },
            h -> h.inside && h.ny > 0.5 ? Sprite3D.CUT : 0,
            crest(168, 84, 15, 13));
        s.box(88, 0, 14, 248, 98, 44).tex(wallT);
        s.box(86, 94, 12, 250, 99, 46).tex(stone(ST_LT, 71));
        merlons(s, 90, 246, 99, 12, 3.5, 72);
        merlons(s, 90, 246, 99, 42.5, 3.5, 73);
        // dua bastion bulat + menara kecil beratap kerucut
        for (int side = 0; side < 2; side++) {
            double cx = side == 0 ? 56 : 280;
            Tex t = layer(stone(ST, 74 + side), door(0, 0, 16, 20, 8),
                window(-22, 36, 6, 12, side == 0), window(22, 36, 6, 12, side == 1));
            s.cyl(cx, 38, 38, 0, 64).tex(t);
            s.frustum(cx, 38, 40, 40, 62, 66).color(ST_LT);
            ringMerlons(s, cx, 38, 37.2, 66, 14, 76 + side);
            roundTower(s, cx, 38, 19, 66, 84, 22, 78 + side, layer(stone(ST, 80 + side), window(0, 70, 6, 11, true)));
            flag(s, cx, 84 + 5 + 22 - 2, 38, side == 0);
            torch(s, side == 0 ? 100 : 236, 22, 8);
        }
        return done(s, Z);
    }

    /** Lambang perisai biru + salib emas di dinding. */
    private static Tex crest(double cx, double y0, double w, double hh) {
        return h -> {
            if (h.nz > -0.5) return 0;
            double x = h.u - cx, y = h.py - y0;
            if (Math.abs(x) > w / 2 + 1.5 || y < -1.5 || y > hh + 1.5) return 0;
            double half = w / 2 * (y > hh * 0.45 ? 1.0 : 0.25 + 0.75 * (y / (hh * 0.45)));
            if (Math.abs(x) > half + 1.4 || y < -1.2) return 0;
            if (Math.abs(x) > half - 0.2 || y > hh || y < 0.2) return mul(0xFF000000 | GOLD, 0.95);
            if (Math.abs(x) < 1.1 || Math.abs(y - hh * 0.62) < 1.1) return mul(0xFF000000 | GOLD_HI, 0.95);
            return mul(0xFF000000 | ROOF, 1.0);
        };
    }

    // ================================================================== menara jaga sudut 64 x 112 (4 x 7 tile)

    private static BufferedImage tower() {
        Sprite3D s = new Sprite3D(64, 112, 104);
        s.aoRange = 10;
        s.floor(-10, 80, -30, 60);
        s.frustum(32, 21, 24, 23, 0, 4).tex(stone(ST_DK, 90));
        Tex t = layer(stone(ST, 91), door(0, 4, 15, 17, 7.5), window(0, 28, 5, 10, true), window(-14, 22, 4, 9, false), window(14, 22, 4, 9, false));
        roundTower(s, 32, 21, 20, 4, 46, 28, 92, t);
        flag(s, 32, 4 + 46 + 5 + 28 - 1, 21, true);
        return done(s, Z);
    }

    // ================================================================== pos penjaga 48 x 64 (3 x 4 tile)

    private static BufferedImage sentry(boolean wooden) {
        Sprite3D s = new Sprite3D(48, 64, 58);
        s.aoRange = 9;
        s.floor(-6, 54, -20, 40);
        int roofC = wooden ? RED : ROOF;
        Tex walls = wooden ? wood(WOOD, 100) : stone(ST, 101);
        Tex wallT = layer(walls, h -> {
            if (h.nz > -0.5) return 0;
            if (Math.abs(h.px - 24) <= 9 && h.py >= 13 && h.py <= 25) {
                double d = h.py > 22 ? 0.5 : 1;
                return mul(0xFF000000 | (h.py < 17 ? 0x4A3A2A : WIN), d);
            }
            if (Math.abs(h.px - 24) <= 10.5 && h.py >= 11.5 && h.py <= 26.5) return mul(0xFF000000 | (wooden ? WOOD_HI : ST_LT), 1.0);
            return 0;
        });
        s.box(6, 0, 2, 42, 30, 26).tex(wallT);
        s.box(4, 28, 0, 44, 32, 28).tex(wooden ? solid(WOOD_D) : stone(ST_LT, 102));
        s.hip(1, 47, -3, 31, 32, 50, 21, 12).tex(roof(roofC, 103));
        s.ball(24, 52, 16, 1.8).color(GOLD).metal(0.8);
        bill(s, 24, 7, -0.8, 11, 13, shieldTex(24, 7, 11, 13, 0x2E6DB4));
        s.cyl(40, 2, 0.9, 0, 30).tex(solid(WOOD_D));
        s.cone(40, 2, 1.8, 30, 37).color(STEEL).metal(0.9);
        return done(s, Z);
    }

    // ================================================================== galeri berpilar 96 x 64 (6 x 4 tile)

    private static void pillar(Sprite3D s, double x, double z, double hgt) {
        s.box(x - 6.5, 0, z - 6.5, x + 6.5, 4, z + 6.5).tex(stone(ST_LT, 110));
        s.cyl(x, z, 4.6, 4, hgt - 4).tex(h -> {
            int c = mul(0xFF000000 | ST, 1.0);
            double fl = Math.sin(h.u * 1.9);
            return mul(c, 1.0 + 0.06 * fl);
        });
        s.box(x - 7, hgt - 4, z - 7, x + 7, hgt, z + 7).tex(stone(ST_LT, 111));
    }

    private static BufferedImage colonnade(boolean endCap) {
        Sprite3D s = new Sprite3D(96, 64, 61);
        s.aoRange = 10;
        s.floor(-10, 106, -20, 50);
        double[] xs = endCap ? new double[] {8, 56, 88} : new double[] {8, 56};
        for (double x : xs) pillar(s, x, 8, 30);
        s.box(0, 30, 0, 96, 34, 17).tex(stone(ST_LT, 112));                    // balok di atas pilar
        s.box(0, 34, -2, 96, 36, 18).tex(solid(GOLD)).metal(0.4);
        s.gable(-1, 97, -3, 19, 36, 47, true).tex(roof(ROOF, 113));
        s.box(-1, 46.5, 6, 97, 48.5, 10).tex(solid(GOLD)).metal(0.4);
        for (double lx : new double[] {32, 80}) {
            if (endCap && lx == 80) continue;
            s.cyl(lx, 8, 0.4, 24, 30).color(IRON);
            s.box(lx - 2.6, 17, 8 - 2.6, lx + 2.6, 24, 8 + 2.6).tex(h -> emit(h.ny > 0.5 ? GLOW_HI : GLOW)).noOutline();
            s.cone(lx, 8, 3.8, 24, 28).color(IRON);
            s.glow(lx, 21, 8, 14, 0x55FFD27A);
        }
        return done(s, Z);
    }

    // ================================================================== lorong lengkung 64 x 64 (4 x 4 tile)

    private static BufferedImage arch(int flower) {
        Sprite3D s = new Sprite3D(64, 64, 61);
        s.aoRange = 8;
        s.floor(-10, 74, -20, 40);
        Random rnd = new Random(flower);
        for (int x : new int[] {3, 53}) {
            s.box(x, 0, 3, x + 8, 5, 11).tex(stone(ST_DK, 120));
            s.box(x + 1, 5, 4, x + 7, 33, 10).tex(wood(WOOD, 121));
        }
        for (double t = 0; t <= 1.0001; t += 0.022) {
            double x = (1 - t) * (1 - t) * 8 + 2 * (1 - t) * t * 32 + t * t * 56;
            double y = (1 - t) * (1 - t) * 32 + 2 * (1 - t) * t * 66 + t * t * 32;
            s.ball(x, y, 7, 3.1).tex(h -> Sprite3D.planks(h.u * 0.7 + h.py * 0.4, h.v, WOOD, 122, 5));
        }
        for (int i = 0; i < 56; i++) {
            double t = rnd.nextDouble(), x, y;
            if (i < 34) { x = (1 - t) * (1 - t) * 8 + 2 * (1 - t) * t * 32 + t * t * 56; y = (1 - t) * (1 - t) * 32 + 2 * (1 - t) * t * 66 + t * t * 32; }
            else { x = (i & 1) == 0 ? 7 : 57; y = 6 + rnd.nextDouble() * 28; }
            x += rnd.nextDouble() * 5 - 2.5; y += rnd.nextDouble() * 5 - 2.5;
            s.ball(x, y, 7 + rnd.nextDouble() * 4 - 4, 1.7).color(rnd.nextBoolean() ? LEAF : LEAF_D);
            if (rnd.nextDouble() < 0.4) s.ball(x + 1, y + 1, 4.5, 1.5).color(flower).metal(0.2);
        }
        return done(s, Z);
    }

    // ================================================================== kios pasar 64 x 64 (4 x 4 tile)

    private static BufferedImage stall(int v) {
        Sprite3D s = new Sprite3D(64, 64, 58);
        s.aoRange = 8;
        s.floor(-10, 74, -20, 40);
        int[] cloth = {0xC0392B, 0x2E6DB4, 0x2E8B57, 0xD4A017};
        int c = cloth[v];
        s.box(6, 4, 17, 58, 34, 18).tex(h -> mul(0xFF000000 | c, 0.55 + 0.08 * Math.sin(h.u * 1.2)));   // kain belakang
        for (double x : new double[] {3, 57}) { s.box(x, 0, 14, x + 4, 46, 18).tex(wood(WOOD, 130)); s.box(x, 0, 2, x + 4, 42, 6).tex(wood(WOOD, 131)); }
        s.box(2, 0, 3, 62, 17, 17).tex(h -> h.ny > 0.8 ? mul(Sprite3D.planks(h.u, h.v, WOOD_HI, 132, 8), 1.0) : Sprite3D.planks(h.u, h.v, WOOD, 133, 7));
        Random rnd = new Random(31 + v);
        switch (v) {
            case 0:
                for (int b = 0; b < 3; b++) {
                    double bx = 14 + b * 18;
                    s.frustum(bx, 10, 7, 5, 17, 22).tex(wood(0xC8954E, 134));
                    int fruit = new int[] {0xE03C31, 0xF39C12, 0x7DBE3C}[b];
                    for (int k = 0; k < 6; k++) s.ball(bx - 4 + (k % 3) * 4, 23.5 + (k / 3) * 1.5, 9 + (k / 3) * 3 - 1.5, 2.3).color(fruit).metal(0.5);
                }
                break;
            case 1:
                for (int b = 0; b < 4; b++) {
                    double bx = 11 + b * 14, hh = 9 + rnd.nextInt(4);
                    s.ball(bx, 17 + hh * 0.5, 10, 4.6).tex(solid(0xB5652F)).metal(0.25);
                    s.frustum(bx, 10, 2.4, 3.4, 17 + hh * 0.5 + 3, 17 + hh + 3).color(0xB5652F);
                }
                break;
            case 2:
                int[] rolls = {0x8E44AD, 0xE74C3C, 0x16A085, 0xF1C40F, 0x3498DB};
                for (int b = 0; b < 5; b++) s.cyl(10 + b * 11, 10, 4.2, 17, 17 + 11 + (b % 2) * 3).tex(h -> mul(0xFF000000 | rolls[(int) Math.floor((h.px - 5) / 11) % 5 < 0 ? 0 : (int) Math.floor((h.px - 5) / 11) % 5], 1.0 + 0.1 * Math.sin(h.u * 2)));
                break;
            default:
                for (int b = 0; b < 3; b++) {
                    s.box(10 + b * 8 - 0.6, 17, 8, 10 + b * 8 + 0.6, 34, 9.2).tex(solid(STEEL)).metal(0.9);
                    s.box(10 + b * 8 - 2.5, 24, 7.6, 10 + b * 8 + 2.5, 25.6, 9.6).color(GOLD).metal(0.5);
                }
                bill(s, 46, 25, 5, 14, 15, shieldTex(46, 25, 14, 15, 0x2E6DB4));
        }
        // tenda bergaris + pinggiran bergelombang
        final int c2 = c;
        Tex stripes = h -> ((int) Math.floor(h.px / 8) & 1) == 0 ? mul(0xFF000000 | c2, 1.0) : mul(0xFFF4EFE6, 1.0);
        s.gable(-1, 65, -3, 21, 41, 50, true).tex(stripes);
        for (int i = 0; i < 9; i++) {
            double x = 4 + i * 7.1;
            s.ball(x, 40.3, -2.4, 3.6).tex(h -> ((int) Math.floor(h.px / 8) & 1) == 0 ? mul(0xFF000000 | c2, 1.0) : mul(0xFFF4EFE6, 1.0));
        }
        s.box(-1, 49, 7, 65, 51, 11).tex(solid(WOOD_D));
        return done(s, Z);
    }

    // ================================================================== peti & tong 32 x 32

    private static void barrel(Sprite3D s, double cx, double cz, double r, double y0, double hh) {
        Tex wd = h -> Sprite3D.planks(h.u, h.v, WOOD, 140, 4);
        s.frustum(cx, cz, r * 0.86, r, y0, y0 + hh * 0.5).tex(wd);
        s.frustum(cx, cz, r, r * 0.86, y0 + hh * 0.5, y0 + hh).tex(wd);
        s.frustum(cx, cz, r * 0.82, r * 0.82, y0 + hh - 0.1, y0 + hh).tex(h -> mul(0xFF000000 | WOOD_D, 1.1));
        for (double f : new double[] {0.16, 0.84}) s.frustum(cx, cz, r * 1.03 * (f < 0.5 ? 0.92 : 0.92) + 0.4, r * 1.03 * 0.92 + 0.4, y0 + hh * f - 0.8, y0 + hh * f + 0.8).color(IRON);
    }

    private static void crate(Sprite3D s, double x, double z, double sz, double y0, int seed) {
        Tex t = h -> {
            int c = Sprite3D.planks(h.u + 3, h.v, WOOD_HI, seed, 6);
            double u = h.u - x, v = h.v - y0;
            if (h.nz < -0.5 && (Math.abs(u - v) < 1.2 || Math.abs(u + v - sz) < 1.2)) c = mul(0xFF000000 | WOOD_D, 1.0);
            if (h.nz < -0.5 && (u < 1.4 || u > sz - 1.4 || v < 1.4 || v > sz - 1.4)) c = mul(0xFF000000 | WOOD_D, 1.15);
            return c;
        };
        s.box(x, y0, z, x + sz, y0 + sz, z + sz).tex(t);
    }

    private static BufferedImage crates(int v) {
        Sprite3D s = new Sprite3D(32, 32, 27);
        s.aoRange = 7;
        s.floor(-8, 40, -16, 30);
        if (v == 0) { crate(s, 2, 2, 16, 0, 1); crate(s, 5.5, 4, 11, 16, 2); barrel(s, 24, 9, 6, 0, 17); }
        else {
            barrel(s, 8, 9, 6, 0, 17); barrel(s, 19, 6, 6, 0, 15);
            s.ball(25, 5, 12, 5.4).tex(h -> mul(0xFFD8C08A, 0.95 + 0.1 * Math.sin(h.u * 1.5 + h.py * 0.9)));
            s.cone(25, 12, 2.2, 8.5, 12).color(0x8A7448);
        }
        return done(s, Z);
    }

    // ================================================================== air mancur 80 x 80 (5 x 5 tile), 4 frame

    private static BufferedImage fountain(int f) {
        Sprite3D s = new Sprite3D(80, 80, 74);
        s.aoRange = 10;
        s.floor(-10, 90, -20, 80);
        final double cx = 40, cz = 34;
        // kolam: dinding batu, bibir, air beriak
        s.frustum(cx, cz, 34, 34, 0, 9).tex(stone(ST, 150));
        s.frustum(cx, cz, 35.4, 35.4, 8, 11).tex(stone(ST_LT, 151));
        s.frustum(cx, cz, 31, 31, 10.5, 11.5).tex(h -> {
            double d = Math.hypot(h.px - cx, (h.pz - cz));
            double k = 0;
            for (int i = 0; i < 3; i++) {
                double rr = (((f + i * 1.33) % 4) / 4.0) * 29;
                k = Math.max(k, 1 - Math.min(1, Math.abs(d - rr) / 1.2));
            }
            double base = 0.9 + 0.12 * Math.sin(h.px * 0.5 + h.pz * 0.7);
            int c = Sprite3D.mix(0xFF000000 | WATER_D, 0xFF000000 | WATER, 0.55 + 0.4 * (1 - d / 31));
            c = Sprite3D.mix(c, 0xFF000000 | WATER_HI, k * 0.65);
            return mul(c, base);
        });
        // tiang tengah + dua mangkuk bertingkat
        s.cyl(cx, cz, 5.2, 11, 30).tex(stone(ST, 152));
        s.frustum(cx, cz, 5, 15, 25, 31).tex(stone(ST_LT, 153));
        s.frustum(cx, cz, 13.5, 13.5, 31, 32).tex(h -> {
            double d = Math.hypot(h.px - cx, h.pz - cz);
            return Sprite3D.mix(0xFF000000 | WATER_D, 0xFF000000 | WATER, 0.6 + 0.3 * Math.sin(d * 0.9 - f * 1.6));
        });
        s.cyl(cx, cz, 2.5, 32, 42).tex(stone(ST, 154));
        s.frustum(cx, cz, 3, 8.5, 38, 44).tex(stone(ST_LT, 155));
        s.frustum(cx, cz, 7, 7, 44, 44.8).color(WATER);
        s.cone(cx, cz, 2.0, 44, 49).color(GOLD).metal(0.8);
        s.ball(cx, 50, cz, 1.8).color(GOLD).metal(0.9);
        // pancuran: butir air bergerak tiap frame
        for (int side = -1; side <= 1; side += 2) {
            for (int k = 0; k < 6; k++) {
                double t = ((k + f * 0.5) % 6) / 6.0;
                final int dropColor = k % 2 == 0 ? 0xFFFFFF : WATER_HI;
                s.ball(cx + side * (4 + t * 20), 45 + 8 * t - 36 * t * t, cz, 1.25).tex(h -> emit(dropColor)).noOutline();
                double t2 = ((k + f * 0.5 + 3) % 6) / 6.0;
                s.ball(cx + side * (2 + t2 * 10), 46 + 10 * t2 - 30 * t2 * t2, cz, 1.0).tex(h -> emit(0xDDF0FF)).noOutline();
            }
        }
        for (int k = 0; k < 4; k++) s.ball(cx, 50 + ((k * 2 + f * 2) % 8), cz, 1.1).tex(h -> emit(0xFFFFFF)).noOutline();
        return done(s, Z);
    }

    // ================================================================== lampu / panji 16 x 48 (1 x 3 tile)

    private static BufferedImage lamp(boolean banner) {
        Sprite3D s = new Sprite3D(16, 48, 44);
        s.aoRange = 6;
        s.floor(-6, 22, -10, 20);
        s.box(4, 0, 4, 12, 3, 12).tex(stone(ST_LT, 160));
        s.frustum(8, 8, 2.6, 2.0, 3, 6).tex(stone(ST, 161));
        if (!banner) {
            s.cyl(8, 8, 1.1, 6, 31).color(IRON).metal(0.3);
            s.frustum(8, 8, 3, 1.4, 30, 33).color(IRON);
            s.box(4.6, 33, 4.6, 11.4, 42, 11.4).tex(h -> {
                double u = h.u, v = h.py;
                boolean bar = Math.abs(((u - 4.6) % 6.8)) < 0.7 || v < 34 || v > 41;
                return bar ? mul(0xFF000000 | IRON, 1.0) : emit(h.py > 38 ? GLOW_HI : GLOW);
            }).noOutline();
            s.cone(8, 8, 5.6, 42, 46.5).color(IRON);
            s.ball(8, 47, 8, 1.1).color(GOLD).metal(0.7);
            s.glow(8, 37, 8, 12, 0x55FFD27A);
        } else {
            s.cyl(8, 8, 0.9, 6, 42).tex(solid(WOOD_D));
            s.ball(8, 43, 8, 1.5).color(GOLD).metal(0.8);
            s.box(2, 36, 7.4, 14, 37.4, 8.6).color(IRON);
            s.box(3, 12, 6.4, 13, 37, 7.4).tex(bannerTex(10, 25, 3, 37)).noOutline();
        }
        return done(s, Z);
    }

    // ================================================================== orang-orangan latihan 32 x 48

    private static BufferedImage dummy() {
        Sprite3D s = new Sprite3D(32, 48, 44);
        s.aoRange = 7;
        s.floor(-6, 40, -12, 24);
        s.box(8, 0, 6, 24, 3, 18).tex(wood(WOOD_D, 170));
        s.cyl(16, 12, 2.1, 3, 33).tex(wood(WOOD, 171));
        s.box(3, 22, 10.2, 29, 25.2, 13.8).tex(wood(WOOD_HI, 172));              // palang tangan
        Tex hay = h -> {
            int c = mul(0xFF000000 | 0xD8B46A, 0.9 + 0.12 * Math.sin(h.u * 1.7 + h.py * 0.5));
            if (h.py > 22.2 && h.py < 24.2 || h.py > 15.2 && h.py < 17) c = mul(0xFF000000 | 0x8A6A3A, 1.0);
            if (h.py > 18.5 && h.py < 21.5) c = mul(0xFF000000 | RED, 1.0);        // sabuk merah
            return c;
        };
        s.frustum(16, 12, 7.5, 7.5, 14, 33).tex(hay);
        s.ball(16, 37, 12, 5.6).tex(h -> {
            if (h.nz < -0.35 && Math.abs(h.px - 16) < 4 && Math.abs(Math.abs(h.px - 16) - Math.abs(h.py - 38)) < 0.9 && Math.abs(h.py - 38) < 3.6) return mul(0xFF000000 | RED, 1.0);
            return mul(0xFF000000 | 0xD8B46A, 0.95);
        });
        return done(s, Z);
    }

    // ================================================================== papan panahan 32 x 48

    private static BufferedImage target() {
        Sprite3D s = new Sprite3D(32, 48, 44);
        s.aoRange = 7;
        s.floor(-6, 40, -12, 24);
        s.obox(9, 12, 1.4, 1.4, 0.0, 0, 28).tex(wood(WOOD, 180));
        s.obox(23, 12, 1.4, 1.4, 0.0, 0, 28).tex(wood(WOOD, 181));
        s.box(8, 3, 11, 24, 5, 13).tex(wood(WOOD_D, 182));
        final double cy = 29;
        bill(s, 16, cy, -1.0, 26, 26, h -> {
            double d = Math.hypot(h.px - 16, h.py - cy);
            if (d > 13) return Sprite3D.CUT;
            if (h.nz > -0.5) return mul(0xFF000000 | WOOD_D, 0.8);
            int[] ring = {0xF4EFE6, 0xB5352B, 0xF4EFE6, 0xB5352B, GOLD};
            int i = (int) Math.min(4, d / 2.6);
            int c = ring[i];
            if (d > 12) c = 0x5B3818;
            return mul(0xFF000000 | c, 1.0);
        });
        // anak panah menancap
        s.box(19, cy + 3 - 0.5, -9, 20, cy + 4, -0.5).color(WOOD_D);
        s.box(18.4, cy + 2, -10.5, 20.6, cy + 5, -9).color(0xF4EFE6);
        return done(s, Z);
    }

    // ================================================================== rak senjata 48 x 32

    private static BufferedImage rack(boolean shields) {
        Sprite3D s = new Sprite3D(48, 32, 28);
        s.aoRange = 7;
        s.floor(-6, 54, -12, 24);
        for (double x : new double[] {3, 42}) s.box(x, 0, 4, x + 3, 25, 8).tex(wood(WOOD, 190));
        s.box(2, 6, 3, 46, 9, 9).tex(wood(WOOD_HI, 191));
        s.box(2, 17, 3, 46, 20, 9).tex(wood(WOOD, 192));
        if (!shields) {
            for (int i = 0; i < 5; i++) {
                double x = 9 + i * 7;
                if ((i & 1) == 0) {
                    s.box(x - 1.1, 8, 5.0, x + 1.1, 29, 7.0).tex(solid(STEEL)).metal(0.9);
                    s.box(x - 0.5, 29, 5.4, x + 0.5, 31, 6.6).tex(solid(STEEL)).metal(0.9);
                    s.box(x - 3.2, 18, 5, x + 3.2, 19.8, 7).color(GOLD).metal(0.6);
                    s.cyl(x, 6, 1.1, 5, 18).tex(solid(WOOD_D));
                } else {
                    s.cyl(x, 6, 1.1, 2, 30).tex(solid(WOOD_D));
                    s.cone(x, 6, 2.6, 28, 34).color(STEEL).metal(0.9);
                }
            }
        } else {
            int[] cols = {0x2E6DB4, RED, 0x2E6DB4};
            for (int i = 0; i < 3; i++) {
                double x = 12 + i * 12;
                bill(s, x, 14, 2.5, 11, 12, discTex(x, 14, 5.8, cols[i], GOLD_D));
            }
        }
        return done(s, Z);
    }

    // ================================================================== jembatan batu 176 x (16 * BRIDGE_ROWS), tampak dari atas

    private static BufferedImage bridge() {
        final int H = RoyalCastle.BRIDGE_ROWS * 16;
        Sprite3D s = new Sprite3D(176, H, H);
        s.topDown = true;
        s.groundSun = true;
        s.aoRange = 10;
        s.groundAo = 0.6;
        s.floor(-10, 190, -10, H + 10);
        s.box(30, 0, -2, 146, 5, H + 2).tex(h -> Sprite3D.brick(h.u, h.v, 0xB7AE9C, 200, 16, 8));
        for (int x : new int[] {18, 144}) {
            s.box(x, 0, -2, x + 14, 15, H + 2).tex(h -> {
                if (h.ny > 0.8) return mul(Sprite3D.brick(h.u + 3, h.v, ST_LT, 201, 14, 8), 1.12);
                return stone(ST, 202).at(h);
            });
            for (int y = 0; y < H; y += 48) {
                double py = Math.min(y, H - 18);
                s.box(x - 3, 0, py, x + 17, 19, py + 18).tex(h -> h.ny > 0.8 ? mul(Sprite3D.brick(h.u, h.v, ST_LT, 203, 10, 6), 1.1) : stone(ST_LT, 204).at(h));
                if (y == 0 || y + 48 >= H) {
                    s.box(x + 3, 19, py + 4, x + 11, 25, py + 12).tex(h -> emit(h.ny > 0.5 ? GLOW_HI : GLOW)).noOutline();
                    s.glow(x + 7, 23, py + 8, 15, 0x66FFD27A);
                }
            }
        }
        return done(s, Z);
    }
}
