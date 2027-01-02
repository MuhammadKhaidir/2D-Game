package bahan;

import java.awt.image.BufferedImage;

/**
 * Menggambar lantai Istana Kerajaan (jalan, paving, alun-alun, lapangan latihan, bibir batu) sebagai "kulit" RGBA per chunk,
 * dengan cara yang sama seperti {@link IceGround}: gambar {@link IceGround#PPT} piksel per tile yang di-bake sekali lalu
 * tinggal ditempel. Karena digambar per piksel (bukan per petak), batas lantainya tidak kotak-kotak: tepinya
 * berombak dan aus, batunya bentuk bebas (sel Voronoi), alun-alun benar-benar bundar, dan ada tanah / kerikil / rumput
 * yang merayap di pinggir jalan. Di bawahnya cukup rumput biasa ({@link RoyalCastle#ground} sekarang selalu -1).
 *
 * Murni fungsi dari koordinat dunia, jadi chunk bersebelahan nyambung tanpa sambungan dan hasilnya selalu sama.
 */
public final class CastleGround {

    private CastleGround() {}

    private static final int PPT = IceGround.PPT;
    private static final int B = 3;                      // pinggiran piksel di sekeliling chunk (buat bayangan & tepi)

    // ------------------------------------------------------------------ kode bahan
    private static final byte NONE = 0, ROAD = 1, COURT = 2, MARKET = 3, PLAZA = 4, CURB = 5, DIRT = 6, ARENA = 7, SH_ROAD = 8, GRIT = 9;

    private static boolean solid(byte c) { return c >= ROAD && c <= ARENA; }

    private static final int NS1 = 0x3A51, NS2 = 0x1F77, NS3 = 0x6B13, NS4 = 0x2D55, NS5 = 0x4E21, NS6 = 0x7F09, NS7 = 0x1B8D, NS8 = 0x5C33;

    // ------------------------------------------------------------------ palet (RGB)
    private static final int[] COURT_T = {0xD6CDB9, 0xCDC3AE, 0xDCD4C2, 0xE2DACA};
    private static final int[] MARKET_T = {0xD0C6B0, 0xC6BBA4, 0xD8CFBB, 0xCABFA8};
    private static final int[] CURB_T = {0x8A8376, 0x7D766A, 0x948D80};
    private static final int GROUT_COURT = 0x857C69, GROUT_CURB = 0x433F39;
    private static final int DIRT_B = 0xB08A5A, DIRT_D = 0x8F6A3E, DIRT_L = 0xC9A26C;
    private static final int MOSS = 0x5E7A3C, GRASS_A = 0x3F8F3A, GRASS_B = 0x56A24A;

    /** Jumlah baris peta (tile) tempat jalan dan lantai istana berada. */
    private static boolean touches(int col0, int row0, int size) {
        return col0 + size >= RoyalCastle.ROAD_WEST - 3 && col0 <= RoyalCastle.AVE1 + 70
            && row0 + size >= 108 && row0 <= RoyalCastle.OY1 + 3;
    }

    /** @return gambar kulit lantai chunk + tile yang tertutup penuh, atau null kalau chunk ini tidak kena lantai istana. */
    public static IceGround.Result bake(WorldGen gen, int col0, int row0, int size) {
        if (!touches(col0, row0, size)) return EnemyCastle.bakeGround(col0, row0, size);
        final int W = size * PPT, PW = W + 2 * B, TS = size + 2;

        boolean[] elig = new boolean[TS * TS];
        for (int r = 0; r < TS; r++) {
            for (int c = 0; c < TS; c++) {
                int cc = col0 - 1 + c, rr = row0 - 1 + r;
                elig[r * TS + c] = cc >= 0 && rr >= 0 && cc < WorldGen.WORLD_COLS && rr < WorldGen.WORLD_ROWS && gen.isLand(cc, rr);
            }
        }

        byte[] reg = new byte[PW * PW];
        int[] colr = new int[PW * PW];
        final int gx0 = col0 * PPT - B, gy0 = row0 * PPT - B;
        float[] o = new float[1];
        Vor vor = new Vor();
        boolean any = false;

        for (int py = 0; py < PW; py++) {
            int gy = gy0 + py;
            int tr = Math.floorDiv(gy, PPT) - (row0 - 1);
            for (int px = 0; px < PW; px++) {
                int gx = gx0 + px;
                int tc = Math.floorDiv(gx, PPT) - (col0 - 1);
                if (tr < 0 || tc < 0 || tr >= TS || tc >= TS || !elig[tr * TS + tc]) continue;
                float tx = (gx + 0.5f) / PPT, ty = (gy + 0.5f) / PPT;
                byte code = classify(tx, ty, o);
                if (code == NONE) continue;
                float s = o[0];
                float white = WorldGen.rnd(gx, gy, NS3);
                float clump = 0.6f * WorldGen.vnoise(gx * 0.07f, gy * 0.07f, NS1) + 0.4f * WorldGen.vnoise(gx * 0.19f + 4f, gy * 0.19f + 1f, NS2);
                if (code == GRIT) {          // kerikil tipis di tepi paving
                    float p = (1f - s / 0.34f) * (0.5f + 0.8f * clump);
                    if (white > p) continue;
                    colr[py * PW + px] = (white < 0.1f) ? 0xA89A7E : (clump > 0.55f ? 0x9C8F73 : 0xB3A68A);
                } else if (code != SH_ROAD && code != ROAD) {
                    float wn = 0.65f * WorldGen.vnoise(gx * 0.032f, gy * 0.032f, NS7 + 3) + 0.35f * WorldGen.vnoise(gx * 0.10f, gy * 0.10f, NS8);
                    if (code == MARKET || code == COURT) {                       // lempeng aus: kerikil & rumput menyembul
                        float wear = smooth(0.60f, 0.88f, wn);
                        if (wn > 0.80f && white < (wn - 0.80f) * 5f) continue;
                        if (white < wear * 0.8f) { colr[py * PW + px] = shoulderColor(gx, gy, white, clump); reg[py * PW + px] = GRIT; any = true; continue; }
                    } else if (code == DIRT && wn > 0.74f && white < (wn - 0.74f) * 4f) continue;
                    else if (code == CURB && wn > 0.86f && white < 0.55f) continue;   // bibir batu yang sudah runtuh
                    // tepi aus: batu di tepi sering hilang, rumput kelihatan
                    if (code == COURT && -s < 0.32f && white < 0.34f * (1f - (-s) / 0.32f) + 0.02f) continue;
                    colr[py * PW + px] = color(code, gx, gy, tx, ty, vor, white, clump, -s);
                }
                if (code == SH_ROAD) {          // bahu jalan: cuma bintik tanah, sisanya rumput asli
                    if (white > 0.30f * (1f - s / 1.25f)) continue;
                    colr[py * PW + px] = 0xFF8C7A45;
                }
                if (code == ROAD) {             // jalan utama: tanah setapak, rumput merayap dari pinggir
                    float depth = -s, n = WorldGen.vnoise(gx * 0.06f, gy * 0.06f, NS2), m = WorldGen.vnoise(gx * 0.018f, gy * 0.018f, NS6);
                    float edge = Math.max(0f, 1f - depth / 1.3f);
        // tanah setapak: cokelat hangat, rumput merayap dari pinggir
                    if (white + 0.5f * clump < edge * 1.15f) continue;
                    int rgb = mixRgb(0x9A7B48, 0xB29460, smooth(0.25f, 0.75f, m));
                    rgb = mixRgb(rgb, 0x6F8434, edge * 0.65f + 0.25f * smooth(0.62f, 0.85f, n));
                    if (white < 0.06f) rgb = shadeRgb(rgb, 0.84f); else if (white > 0.965f) rgb = shadeRgb(rgb, 1.16f);
                    vor.eval(gx + 0.5f, gy + 0.5f, 11f, 0x37);
                    if ((vor.id & 15) == 0 && vor.gap > 2.4f) rgb = shadeRgb(0xA89F84, vor.ox + vor.oy < 0 ? 1.1f : 0.88f);
                    colr[py * PW + px] = 0xFF000000 | rgb;
                }
                reg[py * PW + px] = code;
                any = true;
            }
        }
        if (!any) return null;

        int[] out = new int[W * W];
        for (int y = 0; y < W; y++) {
            for (int x = 0; x < W; x++) {
                int idx = (y + B) * PW + (x + B);
                byte c = reg[idx];
                byte up = reg[idx - PW], dn = reg[idx + PW];
                if (c == NONE) {
                    if (up == CURB) out[y * W + x] = 0x5A000000;                   // bayangan bibir batu jatuh ke rumput
                    else if (reg[idx - 2 * PW] == CURB && up == NONE) out[y * W + x] = 0x2C000000;
                    continue;
                }
                int col = colr[idx];
                if (solid(c) && c != ROAD) {
                    if (c == CURB) {
                        if (up != CURB) col = shade(col, 1.24f);                    // permukaan atas kena cahaya
                        if (dn != CURB) col = shade(col, 0.70f);                    // muka depan batu lebih gelap
                    } else {
                        if (up == CURB) col = shade(col, 0.80f);                    // teduh di bawah bibir batu
                        if (dn == NONE || dn == SH_ROAD || dn == GRIT) col = shade(col, 0.66f);   // tebal lempeng di tepi bawah
                        else if (up == NONE || up == SH_ROAD || up == GRIT) col = shade(col, 1.13f);
                    }
                    // rumput merayap ke tepi batu
                    boolean edge = reg[idx - 1] == NONE || reg[idx + 1] == NONE || up == NONE || dn == NONE;
                    if (edge && c != CURB && WorldGen.rnd(gx0 + x + B, gy0 + y + B, NS8) < 0.10f) col = WorldGen.rnd(gx0 + x + B, gy0 + y + B, NS5) < 0.5f ? 0xFF000000 | GRASS_A : 0xFF000000 | GRASS_B;
                }
                out[y * W + x] = col;
            }
        }

        boolean[] covered = new boolean[size * size];
        for (int tr = 0; tr < size; tr++) {
            for (int tc = 0; tc < size; tc++) {
                boolean full = true;
                scan:
                for (int y = tr * PPT; y < (tr + 1) * PPT; y++) {
                    int base = y * W + tc * PPT;
                    for (int x = 0; x < PPT; x++) {
                        if ((out[base + x] >>> 24) != 0xFF) { full = false; break scan; }
                    }
                }
                covered[tr * size + tc] = full;
            }
        }
        BufferedImage img = new BufferedImage(W, W, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, W, out, 0, W);
        return new IceGround.Result(img, covered);
    }

    // ================================================================== bentuk wilayah (satuan tile)

    private static float sdBox(float x, float y, float x0, float y0, float x1, float y1, float r) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f;
        float hx = (x1 - x0) * 0.5f - r, hy = (y1 - y0) * 0.5f - r;
        float qx = Math.abs(x - cx) - hx, qy = Math.abs(y - cy) - hy;
        float ox = Math.max(qx, 0f), oy = Math.max(qy, 0f);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0f) - r;
    }

    /**
     * Bahan di titik (x, y) tile. Batas wilayah digeser noise supaya berombak. o[0] = jarak bertanda ke tepi wilayah
     * (negatif = di dalam); untuk bahu jalan / kerikil = jarak keluar.
     */
    private static byte classify(float x, float y, float[] o) {
        float wx = x + 0.75f * (WorldGen.vnoise(x * 0.42f, y * 0.42f, 0x4C11) - 0.5f) + 0.07f * (WorldGen.vnoise(x * 3.1f, y * 3.1f, 0x2A7B) - 0.5f);
        float wy = y + 0.75f * (WorldGen.vnoise(x * 0.42f + 9f, y * 0.42f + 4f, 0x3D21) - 0.5f) + 0.07f * (WorldGen.vnoise(x * 3.1f + 5f, y * 3.1f + 8f, 0x5E03) - 0.5f);
        final int AV0 = RoyalCastle.AVE0, AV1 = RoyalCastle.AVE1;

        // alun-alun bundar + bibirnya
        float d = (float) Math.hypot(wx - RoyalCastle.PLAZA_X, wy - RoyalCastle.PLAZA_Y);
        if (d <= RoyalCastle.PLAZA_R) { o[0] = d - RoyalCastle.PLAZA_R; return PLAZA; }
        if (d <= RoyalCastle.PLAZA_R + 1f) { o[0] = d - RoyalCastle.PLAZA_R - 1f; return CURB; }

        // jalan utama (dalam istana, ke selatan, lalu belok ke barat)
        float sRoad = Math.min(sdBox(wx, wy, AV0, 112, AV1, RoyalCastle.OY1, 0f),
                               sdBox(wx, wy, RoyalCastle.ROAD_WEST, RoyalCastle.ROAD_ROW0, AV1, RoyalCastle.ROAD_ROW1, 0.6f));
        if (sRoad < 0f) { o[0] = sRoad; return ROAD; }

        // lapangan latihan: arena bundar + bibirnya, lalu tanah berbibir
        float ra = (float) Math.hypot(wx - RoyalCastle.RING_X, wy - RoyalCastle.RING_Y);
        if (ra <= RoyalCastle.RING_R) { o[0] = ra - RoyalCastle.RING_R; return ARENA; }
        if (ra <= RoyalCastle.RING_R + 1f) { o[0] = ra - RoyalCastle.RING_R - 1f; return CURB; }
        float sY = sdBox(wx, wy, 711, 138, 756, 194, 2.6f);
        if (sY < 0f) { o[0] = sY; return sY > -0.85f ? CURB : DIRT; }

        // pasar
        float sM = sdBox(wx, wy, 646, 138, 691, 194, 2.6f);
        if (sM < 0f) { o[0] = sM; return sM > -0.85f ? CURB : MARKET; }

        // halaman depan istana, galeri, lorong lengkung, halaman gerbang
        float sP = Math.min(Math.min(sdBox(wx, wy, 672, 112, 729, 132, 1.3f), sdBox(wx, wy, 652, 121, 749, 132, 1.3f)),
                   Math.min(Math.min(sdBox(wx, wy, 662, 132, 666, 138, 0f), sdBox(wx, wy, 734, 132, 738, 138, 0f)),
                            sdBox(wx, wy, 690, 194, 711, 205, 1.2f)));
        if (sP < 0f) { o[0] = sP; return COURT; }

        if (sRoad < 1.25f) { o[0] = sRoad; return SH_ROAD; }
        if (sP < 0.34f) { o[0] = sP; return GRIT; }
        return NONE;
    }

    // ================================================================== warna

    /** Sel Voronoi untuk batu bentuk bebas. */
    private static final class Vor {
        float gap, ox, oy, lit;         // gap = jarak ke tepi sel (piksel); (ox,oy) = dari pusat batu; lit = +1 kalau tepinya menghadap cahaya (kiri-atas)
        int id;

        void eval(float x, float y, float cs, int seed) {
            float px = x / cs, py = y / cs;
            int cx = (int) Math.floor(px), cy = (int) Math.floor(py);
            float f1 = 1e9f, f2 = 1e9f, s1x = 0, s1y = 0, s2x = 0, s2y = 0;
            int id1 = 0;
            for (int j = -1; j <= 1; j++) {
                for (int i = -1; i <= 1; i++) {
                    int ax = cx + i, ay = cy + j;
                    float sx = ax + 0.15f + 0.70f * WorldGen.rnd(ax, ay, seed), sy = ay + 0.15f + 0.70f * WorldGen.rnd(ax, ay, seed + 77);
                    float dx = (sx - px) * cs, dy = (sy - py) * cs, dd = dx * dx + dy * dy;
                    if (dd < f1) { f2 = f1; s2x = s1x; s2y = s1y; f1 = dd; s1x = dx; s1y = dy; id1 = WorldGen.h2(ax, ay, seed + 5); }
                    else if (dd < f2) { f2 = dd; s2x = dx; s2y = dy; }
                }
            }
            float ex = s2x - s1x, ey = s2y - s1y, el = (float) Math.sqrt(ex * ex + ey * ey);
            if (el < 1e-4f) el = 1e-4f;
            gap = (f2 - f1) / (2f * el);
            ox = -s1x; oy = -s1y;
            lit = -(ex + ey) / (el * 1.4142f);      // tetangga di kiri-atas -> tepi ini menghadap cahaya
            id = id1;
        }
    }

    private static int color(byte code, int gx, int gy, float tx, float ty, Vor v, float white, float clump, float depth) {
        switch (code) {
            case COURT:  return stoneColor(v, gx, gy, 15f, 0x42, COURT_T, GROUT_COURT, 0.10f, 0.22f, clump, false);
            case MARKET: return stoneColor(v, gx, gy, 14f, 0x63, MARKET_T, GROUT_COURT, 0.12f, 0.22f, clump, false);
            case CURB:   return stoneColor(v, gx, gy, 8.5f, 0x84, CURB_T, GROUT_CURB, 0.12f, 0.25f, clump, false);
            case DIRT:   return dirtColor(gx, gy, white);
            case ARENA:  return arenaColor(v, gx, gy, tx, ty, clump);
            default:     return plazaColor(v, gx, gy, tx, ty, clump);
        }
    }

    private static int stoneColor(Vor v, int gx, int gy, float cs, int seed, int[] tones, int grout, float dome, float bevel, float clump, boolean mossy) {
        v.eval(gx + 0.5f, gy + 0.5f, cs, seed);
        float e = v.gap;
        if (e < 0.75f) {
            int g = grout;
            if (mossy && clump > 0.62f && WorldGen.rnd(gx, gy, NS6) < 0.55f) g = mixRgb(g, MOSS, 0.55f);
            return 0xFF000000 | (v.lit < -0.2f ? g : shadeRgb(g, 0.9f));
        }
        int base = tones[(v.id >>> 4) % tones.length];
        float f = 1f + ((v.id & 255) / 255f - 0.5f) * 0.12f;
        f += (-(v.ox + v.oy) / (cs * 1.6f)) * dome;                       // kubah: kiri-atas terang
        if (e < 2.6f) f += bevel * v.lit * (1f - (e - 0.75f) / 1.85f);    // tepi timbul
        f *= 0.95f + 0.10f * WorldGen.vnoise(gx * 0.05f, gy * 0.05f, NS4);   // noda lapuk
        if (cs > 9f && ((v.id >>> 11) & 15) == 0 && Math.abs(WorldGen.vnoise(gx * 0.11f, gy * 0.11f, NS7) - 0.5f) < 0.018f) f *= 0.62f;   // retak halus
        int rgb = shadeRgb(base, f);
        if (mossy && clump > 0.70f && WorldGen.rnd(gx, gy, NS5) < 0.25f) rgb = mixRgb(rgb, MOSS, 0.4f);
        return 0xFF000000 | rgb;
    }

    private static int dirtColor(int gx, int gy, float white) {
        float n = 0.55f * WorldGen.vnoise(gx * 0.045f, gy * 0.045f, NS1) + 0.30f * WorldGen.vnoise(gx * 0.16f, gy * 0.16f, NS2) + 0.15f * white;
        int rgb = n < 0.30f ? mixRgb(DIRT_B, DIRT_D, 0.55f) : n > 0.70f ? mixRgb(DIRT_B, DIRT_L, 0.6f) : DIRT_B;
        float rut = WorldGen.vnoise(gx * 0.022f, gy * 0.21f, NS6);        // bekas langkah / roda memanjang
        if (rut < 0.22f) rgb = shadeRgb(rgb, 0.92f);
        if (white < 0.012f) rgb = 0x7E6A52; else if (white > 0.99f) rgb = 0xD9C18F;
        return 0xFF000000 | rgb;
    }

    private static int shoulderColor(int gx, int gy, float white, float clump) {
        int rgb = clump > 0.58f ? 0x9C7B4F : 0xA88A5C;
        if (white < 0.10f) rgb = 0x8A8070; else if (white > 0.93f) rgb = 0xB9A98A;
        return 0xFF000000 | rgb;
    }

    private static int arenaColor(Vor v, int gx, int gy, float tx, float ty, float clump) {
        float rd = (float) Math.hypot(tx - RoyalCastle.RING_X, ty - RoyalCastle.RING_Y) / RoyalCastle.RING_R;
        if (rd < 0.13f) return 0xFF000000 | (rd < 0.07f ? 0xF2D98A : 0xC9A24A);
        if (rd > 0.50f && rd < 0.60f) return 0xFF000000 | (Math.abs(rd - 0.55f) < 0.016f ? 0xE0B84A : 0xA5392F);
        return stoneColor(v, gx, gy, 13f, 0x95, COURT_T, GROUT_COURT, 0.10f, 0.22f, clump, false);
    }

    private static int plazaColor(Vor v, int gx, int gy, float tx, float ty, float clump) {
        float dx = tx - RoyalCastle.PLAZA_X, dy = ty - RoyalCastle.PLAZA_Y;
        float rd = (float) Math.hypot(dx, dy) / RoyalCastle.PLAZA_R;
        float a = (float) Math.atan2(dy, dx);
        float px = rd * RoyalCastle.PLAZA_R * PPT;                        // jarak dari pusat dalam piksel
        if (rd < 0.30f) {                                                 // cakram biru + bintang delapan
            float star = 0.11f + 0.15f * (float) Math.pow(Math.abs(Math.cos(4f * a)), 1.6);
            if (rd < 0.035f) return 0xFFF2D98A;
            if (rd < star) return 0xFF000000 | shadeRgb(0xF2D98A, 1.0f - 0.25f * (rd / star));
            int blue = 0x5C7FB8;
            return 0xFF000000 | shadeRgb(blue, 1.08f - 0.30f * rd + 0.06f * (float) Math.sin(rd * 40f));
        }
        if (rd < 0.36f) return 0xFF000000 | (rd < 0.315f || rd > 0.345f ? 0x8F6A1E : 0xC9A24A);   // pita emas
        if (rd < 0.64f) {                                                 // irisan 16 juring
            float seg = (a + (float) Math.PI) / (2f * (float) Math.PI) * 16f;
            float fs = seg - (float) Math.floor(seg);
            float arc = Math.min(fs, 1f - fs) * (2f * (float) Math.PI / 16f) * px;     // jarak (piksel) ke garis juring
            if (arc < 0.7f) return 0xFF000000 | GROUT_COURT;
            int base = (((int) Math.floor(seg)) & 1) == 0 ? 0xE2DACA : 0xD0C5AC;
            float f = 1f + (fs < 0.5f ? 0.07f : -0.05f) * (1f - Math.min(1f, arc / 3f));
            return 0xFF000000 | shadeRgb(base, f * (1.05f - 0.25f * (rd - 0.36f)));
        }
        if (rd < 0.70f) return 0xFF000000 | (Math.abs(rd - 0.67f) < 0.012f ? 0x6F6757 : 0x8F8675);   // alur gelap
        return stoneColor(v, gx, gy, 15f, 0x16, COURT_T, GROUT_COURT, 0.10f, 0.22f, clump, false);
    }

    // ================================================================== util warna

    private static int shade(int argb, float f) {
        return (argb & 0xFF000000) | shadeRgb(argb & 0xFFFFFF, f);
    }

    private static int shadeRgb(int rgb, float f) {
        int r = clamp(((rgb >> 16) & 255) * f), g = clamp(((rgb >> 8) & 255) * f), b = clamp((rgb & 255) * f);
        return r << 16 | g << 8 | b;
    }

    private static int mixRgb(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    private static float smooth(float a, float b, float x) {
        float t = (x - a) / (b - a);
        t = t < 0f ? 0f : (t > 1f ? 1f : t);
        return t * t * (3f - 2f * t);
    }

    private static int clamp(float v) { int i = (int) (v + 0.5f); return i < 0 ? 0 : (i > 255 ? 255 : i); }
}
