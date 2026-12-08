package Entitas;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Tampilan Guardian: ksatria penjaga berbaju plat biru-baja, jubah biru kerajaan, hiasan emas, jambul merah di helm,
 * perisai layang di satu tangan dan pedang di tangan satunya.
 *
 * Sprite TIDAK digambar ulang dari nol dan TIDAK memakai armor player: pose, ukuran, dan animasi jalan diambil dari
 * frame badan polos player (FrontWalk1..6, FrontIdle1.. dst), lalu tiap bagian badan diganti material (baja, emas, kain,
 * kulit) lewat kode, dan bagian yang nggak ada di badan polos (jambul, bahu plat, jubah, perisai, pedang) digambar
 * sebagai pixel art kecil di atasnya. Nada terang/gelap badan polos (3 tingkat + outline) dipakai sebagai shading.
 *
 * Arah: 0 = depan (down), 1 = belakang (up), 2 = kiri, 3 = kanan (sama dengan indeks DIRS di Guardian).
 */
final class GuardianLook {

    private static GuardianLook instance, hostileInstance;

    /** walk[arah][frame 0..5], idle[arah][frame 0..1]. Dibuat sekali, dipakai bareng semua Guardian. */
    final BufferedImage[][] walk = new BufferedImage[4][6];
    final BufferedImage[][] idle = new BufferedImage[4][2];

    /**
     * Animasi serang, urutan dan frame-nya sama persis dengan serangan player (FrontAttack/FrontSwing 1..4 dst):
     * attack[arah][gaya 0..1][frame 0..3]. Gaya 0 = tusuk (sama kayak attackType 1 player), gaya 1 = tebas (attackType 2).
     * Badan Guardian-nya saja; pedangnya ada di {@link #swordFx} dan digambar di atas badan, urutan gambar sama kayak player.
     */
    final BufferedImage[][][] attack = new BufferedImage[4][2][4];
    /** Pedang + efek tebasan per frame serang (SwordFront/SwingFront 1..4 dst, dipakai juga oleh senjata "Sword" player). */
    final BufferedImage[][][] swordFx = new BufferedImage[4][2][4];

    static synchronized GuardianLook get() {
        if (instance == null) instance = new GuardianLook(false);
        return instance;
    }

    /** Guardian merah (tentara musuh): bentuk dan animasi sama persis dengan yang biru, cuma warnanya yang ditukar. */
    static synchronized GuardianLook getHostile() {
        if (hostileInstance == null) hostileInstance = new GuardianLook(true);
        return hostileInstance;
    }

    private GuardianLook(boolean hostile) {
        String[] prefix = { "Front", "Back", "Left", "Right" };
        for (int d = 0; d < 4; d++) {
            for (int i = 0; i < walk[d].length; i++)
                walk[d][i] = tint(new Painter(load("/Aset/" + prefix[d] + "Walk" + (i + 1) + ".png"), d, i, true, false).paint(), hostile);
            for (int i = 0; i < idle[d].length; i++)
                idle[d][i] = tint(new Painter(load("/Aset/" + prefix[d] + "Idle" + (i + 1) + ".png"), d, i, false, false).paint(), hostile);
            String[] body = { prefix[d] + "Attack", prefix[d] + "Swing" };
            String[] blade = { "Sword" + prefix[d], "Swing" + prefix[d] };
            for (int st = 0; st < 2; st++) {
                for (int i = 0; i < 4; i++) {
                    attack[d][st][i] = tint(new Painter(load("/Aset/" + body[st] + " (" + (i + 1) + ").png"), d, i, false, true).paint(), hostile);
                    swordFx[d][st][i] = load("/Aset/" + blade[st] + " (" + (i + 1) + ").png");
                }
            }
        }
    }

    /**
     * Tukar warna palet biru ke palet merah di satu frame (persis, warna per warna). Semua pixel hasil Painter datang dari
     * palet di bawah, jadi cukup tabel pengganti; emas, kayu, dan kulit nggak ikut berubah. Frame yang bukan hostile dibiarkan.
     */
    private static BufferedImage tint(BufferedImage img, boolean hostile) {
        if (!hostile) return img;
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < px.length; i++) {
            int a = px[i] >>> 24;
            if (a == 0) continue;
            Integer to = HOSTILE_MAP.get(px[i] & 0xFFFFFF);
            if (to != null) px[i] = (a << 24) | to;
        }
        img.setRGB(0, 0, w, h, px, 0, w);
        return img;
    }

    private static BufferedImage load(String path) {
        try {
            return ImageIO.read(GuardianLook.class.getResourceAsStream(path));
        } catch (IOException | RuntimeException e) {
            System.err.println("[Guardian] sprite badan nggak ketemu: " + path);
            return new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        }
    }

    // =====================================================================  palet

    private static final int OUT = 0x0F1330;                                           // outline
    private static final int[] STEEL = { 0x232B52, 0x4B5A92, 0x7E92CC, 0xB4C6EE, 0xF0F5FF };
    private static final int[] GOLD = { 0x6B4A10, 0xB8841E, 0xE9BE45, 0xFFEE96 };
    private static final int[] CLOTH = { 0x0F1C55, 0x1A3792, 0x2E5BD1, 0x5E92F5 };     // biru kerajaan (jubah, tabard, perisai)
    private static final int[] RED = { 0x5A0E12, 0x9E1B22, 0xD63640, 0xFF7D74 };       // jambul
    private static final int[] WOOD = { 0x40291A, 0x6B4524, 0x9A6B38 };
    private static final int[] LEATHER = { 0x24160E, 0x4A301C, 0x7A5030 };
    private static final int GLOW = 0x8FF6FF, VOID = 0x07091A;

    // ---- palet merah (tentara musuh): plat merah tua, kain merah anggur, jambul hitam, mata menyala oranye
    private static final int H_OUT = 0x1E0608;
    private static final int[] H_STEEL = { 0x3A0C12, 0x7E1B24, 0xC23A3E, 0xEF7C70, 0xFFEBE4 };
    private static final int[] H_CLOTH = { 0x1A0608, 0x3C0D12, 0x661820, 0x93262E };
    private static final int[] H_PLUME = { 0x07070B, 0x1D1E27, 0x3B3D4C, 0x6C7088 };
    private static final int H_GLOW = 0xFFB347, H_VOID = 0x1A0508;

    /** Warna palet biru -> warna palet merah, dipakai {@link #tint}. */
    private static final Map<Integer, Integer> HOSTILE_MAP = new HashMap<>();
    static {
        HOSTILE_MAP.put(OUT, H_OUT);
        for (int i = 0; i < STEEL.length; i++) HOSTILE_MAP.put(STEEL[i], H_STEEL[i]);
        for (int i = 0; i < CLOTH.length; i++) HOSTILE_MAP.put(CLOTH[i], H_CLOTH[i]);
        for (int i = 0; i < RED.length; i++) HOSTILE_MAP.put(RED[i], H_PLUME[i]);   // jambul merah jadi hitam
        HOSTILE_MAP.put(GLOW, H_GLOW);
        HOSTILE_MAP.put(VOID, H_VOID);
    }

    private static int steel(int s) { return STEEL[Math.max(0, Math.min(4, s))]; }
    private static int gold(int s) { return GOLD[Math.max(0, Math.min(3, s))]; }
    private static int cloth(int s) { return CLOTH[Math.max(0, Math.min(3, s))]; }
    private static int red(int s) { return RED[Math.max(0, Math.min(3, s))]; }
    private static int leather(int s) { return LEATHER[Math.max(0, Math.min(2, s))]; }

    /** Huruf di pixel art -> warna. '.' dan spasi = kosong. */
    private static int pal(char c) {
        switch (c) {
            case 'o': return OUT;
            case '0': case '1': case '2': case '3': case '4': return STEEL[c - '0'];
            case 'g': return GOLD[0];
            case 'G': return GOLD[1];
            case 'y': return GOLD[2];
            case 'Y': return GOLD[3];
            case 'a': return CLOTH[0];
            case 'b': return CLOTH[1];
            case 'B': return CLOTH[2];
            case 'l': return CLOTH[3];
            case 'r': return RED[0];
            case 'R': return RED[1];
            case 'P': return RED[2];
            case 'q': return RED[3];
            case 'w': return WOOD[0];
            case 'W': return WOOD[1];
            case 'x': return WOOD[2];
            case 't': return LEATHER[0];
            case 'T': return LEATHER[1];
            case 'u': return LEATHER[2];
            case 'e': return GLOW;
            case 'v': return VOID;
            default: return -1;
        }
    }

    // =====================================================================  pixel art bagian tambahan

    /** Jambul (tampak depan / belakang): 6 lebar, nempel di kubah helm. */
    private static final String[] PLUME_FB = {
        "..oo..",
        ".orro.",
        ".oRRo.",
        "orRPRo",
        "orRPRo",
        "orRRRo",
    };

    /** Jambul tampak samping (menghadap kiri; ekornya ke kanan). Dibalik untuk menghadap kanan. */
    private static final String[] PLUME_SIDE = {
        "...oooo.....",
        "..orRPRoo...",
        ".orRPPPRRo..",
        ".orRRRRRRRo.",
        "..oooooorRRo",
        "........orRo",
        ".........oRo",
        ".........oro",
        "..........oo",
    };

    /** Bahu plat (6x5), cahaya dari kiri-atas. */
    private static final String[] PAULDRON = {
        ".oooo.",
        "o4322o",
        "o3221o",
        "o2211o",
        ".oGGo.",
    };

    /** Pedang dipegang tegak (mata ke atas), lebar 5, bilah di kolom tengah: bilah baja, pelindung emas, gagang kayu. */
    private static final String[] SWORD = {
        "..o..",
        ".o4o.",
        ".o4o.",
        ".o3o.",
        ".o3o.",
        ".o3o.",
        ".o3o.",
        ".o3o.",
        ".o2o.",
        ".o2o.",
        ".o2o.",
        ".o2o.",
        ".o1o.",
        ".o1o.",
        "oyYyo",
        "oGgGo",
        ".owo.",
        ".oWo.",
        ".owo.",
        ".oyo.",
        "..o..",
    };

    /** Genggaman tangan di gagang pedang (5x3). */
    private static final String[] FIST = {
        ".ooo.",
        "o321o",
        ".ooo.",
    };

    /** Perisai layang tampak muka (7x11): bingkai emas, medan biru, salib emas. */
    private static final String[] SHIELD = {
        ".ooooo.",
        "oyyyyyo",
        "oBlYBbo",
        "oBYYYbo",
        "oBlYBbo",
        "oBlBBbo",
        "oBBBbbo",
        ".oBBbo.",
        ".obbbo.",
        "..obo..",
        "...o...",
    };

    /** Perisai tampak samping (menghadap penonton), lebih pendek supaya kaki masih kelihatan (7x9). */
    private static final String[] SHIELD_SHORT = {
        ".ooooo.",
        "oyyyyyo",
        "oBlYBbo",
        "oBYYYbo",
        "oBlYBbo",
        "oBBBbbo",
        ".oBBbo.",
        ".obbbo.",
        "..ooo..",
    };

    /** Perisai dari belakang (tampak pinggir, 3x9). */
    private static final String[] SHIELD_EDGE = {
        "oooo",
        "oyyo",
        "oBlo",
        "oBBo",
        "oBbo",
        "obbo",
        "oyyo",
        ".oo.",
    };

    // =====================================================================  pelukis satu frame

    private static final class Painter {
        final int dir, frame;
        final boolean walking;
        final boolean attacking;      // frame serang: pedang datang dari overlay SwordFx, jadi nggak digambar di sini
        final int w, h;
        final int[] src;
        final int[] out;
        int top = -1, bot = -1;
        final int[] minX, maxX;

        Painter(BufferedImage img, int dir, int frame, boolean walking, boolean attacking) {
            this.dir = dir;
            this.frame = frame;
            this.walking = walking;
            this.attacking = attacking;
            w = img.getWidth();
            h = img.getHeight();
            src = img.getRGB(0, 0, w, h, null, 0, w);
            out = new int[w * h];
            minX = new int[h];
            maxX = new int[h];
            for (int y = 0; y < h; y++) {
                minX[y] = w;
                maxX[y] = -1;
                for (int x = 0; x < w; x++) {
                    if ((src[y * w + x] >>> 24) == 0) continue;
                    if (top < 0) top = y;
                    bot = y;
                    minX[y] = Math.min(minX[y], x);
                    maxX[y] = Math.max(maxX[y], x);
                }
            }
        }

        // ---- util

        int L(int ry) { return minX[clampRow(ry)]; }
        int R(int ry) { return maxX[clampRow(ry)]; }
        int clampRow(int ry) { return Math.max(top, Math.min(bot, top + ry)); }
        int Y(int ry) { return top + ry; }

        void put(int x, int y, int rgb) {
            if (x < 0 || y < 0 || x >= w || y >= h) return;
            out[y * w + x] = 0xFF000000 | rgb;
        }

        void stamp(String[] art, int x0, int y0, boolean flip) {
            for (int j = 0; j < art.length; j++) {
                String row = art[j];
                int n = row.length();
                for (int i = 0; i < n; i++) {
                    int rgb = pal(row.charAt(flip ? n - 1 - i : i));
                    if (rgb >= 0) put(x0 + i, y0 + j, rgb);
                }
            }
        }

        static int tone(int argb) {
            int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
            int lum = (r * 3 + g * 6 + b) / 10;
            return lum < 60 ? 0 : lum < 130 ? 1 : lum < 195 ? 2 : lum < 240 ? 3 : 4;
        }

        // ---- lukis

        BufferedImage paint() {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            if (top < 0) return img;
            final int bodyH = bot - top + 1;
            final boolean front = dir == 0, back = dir == 1, side = dir >= 2;
            final boolean faceLeft = dir == 2;

            // 1. pedang yang dipegang (di belakang badan; badan menimpa kalau tumpang tindih). Waktu menyerang pedangnya
            //    datang dari overlay SwordFx, jadi di sini nggak digambar.
            int poleX = front || faceLeft ? L(17) - 2 : R(17) + 2;
            if (!attacking) sword(poleX, bodyH);

            // 2. badan: tiap pixel badan polos diganti material menurut baris + arah
            for (int ry = 0; ry < bodyH; ry++) {
                int y = top + ry;
                int l = minX[y], r = maxX[y], rw = r - l + 1;
                int a = (l + r) / 2, b = rw % 2 == 0 ? a + 1 : a;
                for (int x = l; x <= r; x++) {
                    int argb = src[y * w + x];
                    if ((argb >>> 24) == 0) continue;
                    int t = tone(argb);
                    boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1
                            || (src[y * w + x - 1] >>> 24) == 0 || (src[y * w + x + 1] >>> 24) == 0
                            || (src[(y - 1) * w + x] >>> 24) == 0 || (src[(y + 1) * w + x] >>> 24) == 0;
                    if (t == 0 && ry <= 11 && !edge) t = 1;      // garis hitam di dalam kepala bukan outline
                    int s = t == 4 ? 3 : t;
                    int u = x - l, dr = r - x;
                    int uf = faceLeft ? u : dr, ub = rw - 1 - uf;      // jarak dari sisi muka (tampak samping)
                    boolean mid = x == a || x == b;
                    int rgb = ry <= 11
                            ? head(ry, t, s, u, dr, rw, uf, ub, mid, front, back)
                            : bodyPix(ry, bodyH, t, s, u, dr, mid, front, back);
                    put(x, y, rgb);
                }
            }

            // 3. tambahan di atas badan
            int hl = L(5), hr = R(5), ha = (hl + hr) / 2;
            if (front || back) {
                stamp(PLUME_FB, L(0), Y(-6), false);
                if (back) {            // jambul memanjang ke belakang helm
                    for (int ry = 0; ry <= 8; ry++) {
                        int yy = Y(ry);
                        int xa = (L(ry) + R(ry)) / 2, xb = (R(ry) - L(ry)) % 2 == 1 ? xa + 1 : xa;
                        put(xa, yy, red(2));
                        put(xb, yy, red(xa == xb ? 2 : 1));
                    }
                }
                pauldrons(front);
            } else {
                int px = faceLeft ? L(0) + 1 : R(0) - 10;
                stamp(PLUME_SIDE, px, Y(-5), !faceLeft);
                capeSide(faceLeft);
            }

            if (front) frontKit(bodyH, poleX);
            else if (back) backKit(bodyH, poleX);
            else sideKit(bodyH, poleX, faceLeft);

            img.setRGB(0, 0, w, h, out, 0, w);
            return img;
        }

        // ---- kepala (baris 0..11 dari ujung kepala)

        int head(int ry, int t, int s, int u, int dr, int rw, int uf, int ub, boolean mid, boolean front, boolean back) {
            if (t == 0 && ry != 8 && ry != 9) return OUT;
            if (ry == 4) return gold(s);                                   // pita emas di dahi
            if (back) {
                if (ry <= 3) return steel(s + (ry <= 1 ? 1 : 0));
                if (ry == 9) return steel(1);
                return steel(s);
            }
            if (front) {
                if (ry <= 3) return steel(s + (ry <= 1 ? 1 : 0));
                if (ry <= 6) return steel(mid ? s + 1 : s);                // batang hidung (tengah lebih terang)
                if (ry == 7) return (u == 0 || dr == 0 || mid) ? steel(s) : steel(s - 1);
                if (ry == 8) {                                             // celah visor + mata menyala
                    if (u == 0 || dr == 0) return steel(s - 1);
                    if (mid) return steel(3);
                    return (u <= 3 || dr <= 3) ? GLOW : VOID;
                }
                if (ry == 9) return (u == 0 || dr == 0) ? steel(s) : mid ? steel(3) : steel(1);
                if (ry == 10) return (u == 2 || dr == 2) ? steel(0) : steel(s);
                return steel(s - 1);
            }
            // samping: pelat muka dengan celah visor satu baris, sisanya baja polos
            if (ry <= 3) return steel(s + (ry <= 1 ? 1 : 0));
            if (ry == 7 && uf <= 4) return uf == 1 || uf == 2 ? GLOW : VOID;
            if (ry >= 5 && ry <= 9 && uf == 5) return steel(1);              // sambungan pelat muka
            if (ry <= 6) return steel(ub <= 2 ? s - 1 : s);
            if (ry <= 10) return steel(Math.max(2, s) - (ub <= 2 ? 1 : 0));
            return steel(s - 1);
        }

        // ---- badan (baris 12 ke bawah)

        int bodyPix(int ry, int bodyH, int t, int s, int u, int dr, boolean mid, boolean front, boolean back) {
            if (t == 0) return OUT;
            if (ry == 12) return gold(s);                                  // kerah / gorget emas
            boolean arm = (front || back) && (u <= 2 || dr <= 2);
            if (ry >= bodyH - 3) return steel(s - 1);                      // sepatu besi gelap
            if (arm) {
                if (ry <= 17) return steel(s);                             // lengan atas (sebagian ketutup bahu)
                if (ry == 18) return gold(s);                              // manset emas
                if (ry <= 21) return steel(s - 1);                         // sarung tangan baja
            }
            if (ry == 20) return leather(s - 1);                           // ikat pinggang
            if (ry == 21 && !arm) return steel(s - 1);                     // ujung baju plat
            return steel(s);
        }

        // ---- bahu plat

        void pauldrons(boolean front) {
            int l = L(14), r = R(14);
            stamp(PAULDRON, l - 1, Y(12), false);
            stamp(PAULDRON, r - 4, Y(12), false);
        }

        // ---- perlengkapan tampak depan

        void frontKit(int bodyH, int poleX) {
            int l = L(18), r = R(18);
            int c = (L(19) + R(19)) / 2;
            // lambang emas di dada
            put(c, Y(15), gold(2));
            put(c - 1, Y(16), gold(2)); put(c, Y(16), gold(3)); put(c + 1, Y(16), gold(2));
            put(c, Y(17), gold(2));
            // gesper emas
            put(c, Y(20), gold(2)); put(c + 1, Y(20), gold(3)); put(c - 1, Y(20), gold(1));
            // tabard biru dari ikat pinggang sampai paha
            String[] tabard = {
                "obBBbo",
                "obBlbo",
                "obBBbo",
                "obBbbo",
                "oGyyGo",
                ".o..o.",
            };
            stamp(tabard, c - 2, Y(21), false);
            // genggaman di pedang
            if (!attacking) stamp(FIST, poleX - 1, Y(19), false);
            // perisai di sisi kanan layar
            stamp(SHIELD, r - 3, Y(15), false);
        }

        // ---- perlengkapan tampak belakang

        void backKit(int bodyH, int poleX) {
            int l = L(16), r = R(16);
            int c = (L(18) + R(18)) / 2;
            // jubah menutup punggung
            for (int ry = 13; ry <= 25; ry++) {
                int flare = ry >= 21 ? 1 : 0;
                int cl = L(ry) + 3 - flare, cr = R(ry) - 3 + flare;
                if (ry >= 21) { cl = Math.min(cl, c - 4); cr = Math.max(cr, c + 4); }
                for (int x = cl; x <= cr; x++) {
                    int idx = x - cl, wd = cr - cl + 1;
                    int shade = idx * 4 < wd ? 3 : idx * 2 < wd ? 2 : 1;
                    if (idx == wd / 3 || idx == (2 * wd) / 3 + 1) shade = Math.max(0, shade - 1);
                    int rgb = cloth(shade);
                    if (ry == 25) rgb = gold(idx % 2 == 0 ? 1 : 2);
                    if (x == cl || x == cr) rgb = OUT;
                    put(x, Y(ry), rgb);
                }
            }
            // lambang di jubah
            put(c, Y(16), gold(2));
            put(c - 1, Y(17), gold(2)); put(c, Y(17), gold(3)); put(c + 1, Y(17), gold(2));
            put(c, Y(18), gold(2));
            // sisi perisai kelihatan di lengan kiri layar
            stamp(SHIELD_EDGE, l - 2, Y(15), false);
        }

        // ---- perlengkapan tampak samping

        void sideKit(int bodyH, int poleX, boolean faceLeft) {
            int c = (L(17) + R(17)) / 2;
            int fx = faceLeft ? L(17) : R(17);
            // bahu plat di sisi dekat penonton, lalu genggaman di pedang (depan badan)
            stamp(PAULDRON, c - 3, Y(12), false);
            if (!attacking) stamp(FIST, faceLeft ? poleX - 1 : poleX - 3, Y(19), false);
            // perisai menghadap penonton, menutup dada
            stamp(SHIELD_SHORT, c - 3, Y(15), false);
        }

        /** Jubah tampak samping: pita biru dari bahu, menjuntai di sisi belakang badan. */
        void capeSide(boolean faceLeft) {
            int dirx = faceLeft ? 1 : -1;
            int e = faceLeft ? 0 : w;
            for (int ry = 13; ry <= 21; ry++) e = faceLeft ? Math.max(e, R(ry)) : Math.min(e, L(ry));
            int sway = walking && (frame == 1 || frame == 4) ? 1 : 0;
            for (int ry = 13; ry <= 24; ry++) {
                int len = ry <= 14 ? 1 : ry <= 22 ? 2 : 2 + sway;
                for (int k = 1; k <= len; k++) {
                    int rgb = k == len ? OUT : (ry == 24 ? gold(2) : cloth(k == 1 ? 2 : 1));
                    put(e + dirx * k, Y(ry), rgb);
                }
            }
        }

        // ---- pedang (dipegang tegak di sisi badan)

        void sword(int poleX, int bodyH) {
            stamp(SWORD, poleX - 2, Y(0), false);
        }
    }
}
