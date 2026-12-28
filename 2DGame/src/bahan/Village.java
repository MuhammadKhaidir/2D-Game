package bahan;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;
import Object.breakable;

/**
 * Desa-desa di wilayah tim baik (daratan utara sungai): {@link #SITES}. Tiap desa punya tema (tani, penebang, kebun + kincir, nelayan,
 * tambang, kota pasar, pos jaga, dusun kecil) dan isinya (rumah, lumbung, ladang, pagar, kincir, perahu, tenda, dst.) disusun
 * otomatis dari {@code seed} tiap desa, jadi hasilnya selalu sama. Tidak ada NPC: ini murni dekorasi + collision.
 *
 *  - Layout: {@link #layout(WorldGen)}. Titik pusat tiap desa ({@link Site}) sudah dicek bebas dari air, biome es / kutukan / gurun,
 *    istana, dan jalan utama. Tiap benda dicek lagi satu per satu ke {@link WorldGen#isLand}, jadi aman kalau peta berubah.
 *  - Pohon / batu / semak hasil generator di area desa dibuang lewat {@link #populate}; di peta lama (core, tiga dusun) pohon-pohon lama
 *    dibuang lewat {@link #registerCollisions} (dipanggil sekali di GamePanel.setupGame setelah semua objek lama dipasang).
 *  - Gambar benda: {@link VillageArt}. Ukuran gambar + kotak collision tiap jenis: {@link VillageArt#spec(int)}.
 */
public final class Village {

    private Village() {}

    // ------------------------------------------------------------------ jenis hiasan (lanjutan WorldGen.K_*, RoyalCastle 40..53, EnemyCastle 60..81)
    public static final int K_COTTAGE = 90, K_LONGHOUSE = 91, K_INN = 92, K_BARN = 93, K_WINDMILL = 94, K_WELL = 95, K_HAYSTACK = 96,
            K_FENCE_H = 97, K_FENCE_V = 98, K_FIELD = 99, K_SCARECROW = 100, K_LOGCABIN = 101, K_LOGPILE = 102, K_TENT = 103,
            K_WATCHTOWER = 104, K_PALISADE = 105, K_FISHHUT = 106, K_DRYRACK = 107, K_BOAT = 108, K_MINE = 109, K_ORECART = 110,
            K_ROCKPILE = 111, K_HIVE = 112, K_LAMPPOST = 113, K_CAMPFIRE = 114, K_APPLETREE = 115, K_FLOWERS = 116, K_DIRT = 117,
            K_SIGNPOST = 118, K_STALL = 119, K_CRATES = 120, K_CHAPEL = 121;
    public static final int K_FIRST = K_COTTAGE, K_LAST = K_CHAPEL;

    public static boolean isKind(int k) { return k >= K_FIRST && k <= K_LAST; }

    /** Digambar rata di tanah (ladang, bunga, jalan tanah): tanpa bayangan / volume, selalu di bawah benda berdiri. */
    public static boolean isFlat(int k) {
        VillageArt.Spec sp = VillageArt.spec(k);
        return sp != null && sp.flat;
    }

    /** Urutan gambar benda rata (makin kecil makin bawah): jalan tanah, lalu ladang, lalu bunga. */
    public static int flatOrder(int k) { return k == K_DIRT ? -1_000_000 : k == K_FIELD ? -999_900 : -999_800; }

    // ------------------------------------------------------------------ tema
    private static final int FARM = 0, LUMBER = 1, ORCHARD = 2, FISH = 3, QUARRY = 4, TOWN = 5, OUTPOST = 6, HAMLET = 7;

    /** Satu desa: pusat (tile) dan setengah lebar / tinggi area desa (tile, elips). */
    /** Nilai "daratan" di sekitar desa: dipakai garis pantai supaya desa tidak tenggelam. */
    static float coastBump(float x, float y) {
        float best = -1000f;
        for (Site s : SITES) {
            double e = Math.hypot((x - s.cx) / s.rx, (y - s.cy) / s.ry);
            best = Math.max(best, (float) (200.0 * (1.8 - e)));
        }
        return best;
    }

    static final class Site {
        final String name;
        final int theme, cx, cy, rx, ry;
        final long seed;
        Site(String name, int theme, int cx, int cy, int rx, int ry) {
            this.name = name; this.theme = theme; this.cx = cx; this.cy = cy; this.rx = rx; this.ry = ry;
            this.seed = name.hashCode() * 31L + theme;
        }
        boolean core() { return cx < 243; }
    }

    static final Site[] SITES = {
        new Site("Sukamaju",      FARM,    290,  62, 24, 20),   // desa tani di barat laut
        new Site("Karang Kayu",   LUMBER,  402,  78, 24, 20),   // desa penebang kayu
        new Site("Angin Barat",   ORCHARD, 506,  82, 24, 20),   // kincir angin + kebun apel
        new Site("Telaga Biru",   FISH,    295, 171, 22, 18),   // nelayan, tepi danau barat
        new Site("Batu Besar",    QUARRY,  478, 126, 24, 20),   // tambang batu
        new Site("Simpang Lima",  TOWN,    546, 202, 26, 22),   // kota pasar di dekat jalan utama
        new Site("Tepi Danau",    FISH,    445, 216, 22, 18),   // nelayan, tepi danau timur
        new Site("Pantai Karang", FISH,    574, 294, 22, 18),   // nelayan, pantai sungai
        new Site("Muara Indah",   FISH,    745, 321, 22, 18),   // nelayan, muara sungai
        new Site("Pos Garuda",    OUTPOST, 858, 110, 24, 20),   // pos jaga timur laut
        new Site("Lembah Hijau",  ORCHARD, 858, 214, 24, 20),   // kebun + kincir timur
        new Site("Sawah Timur",   FARM,    846, 326, 24, 20),   // desa tani timur
        new Site("Dusun Pagi",    HAMLET,  195,  31, 17, 14),   // dusun kecil di peta lama
        new Site("Dusun Senja",   HAMLET,  222, 118, 17, 14),
        new Site("Dusun Selatan", HAMLET,  138, 166, 17, 14),
        // desa sekitar Istana Kerajaan, tersambung jalan tanah (lihat ROUTES). Urutannya sama dengan ROUTES.
        new Site("Mekar Sari",    FARM,    606, 150, 17, 24),   // lingkar desa, barat istana
        new Site("Harapan Jaya",  ORCHARD, 794, 160, 17, 24),   // lingkar desa, timur istana
        new Site("Sumber Rejeki", TOWN,    700,  60, 26, 17),   // lingkar desa, utara istana
    };

    // ================================================================== jalur desa <-> kerajaan

    /** Indeks desa kerajaan pertama di {@link #SITES}. */
    private static final int FIRST_ROYAL = 15;

    /** Jalur tiap desa kerajaan {kolom, baris}: dari alun-alun desa sampai nempel jalan utama istana. */
    private static final double[][][] ROUTES = {
        { {610.5, 151.5}, {610.5, 243.5} },                                   // Mekar Sari
        { {798.5, 161.5}, {798.5, 243.5}, {704, 243.5} },                     // Harapan Jaya
        { {704.5, 61.5}, {610.5, 61.5}, {610.5, 243.5} },                     // Sumber Rejeki (lewat Mekar Sari)
    };

    /** Lanjutan bersama: jalan utama -> jembatan -> gerbang -> lorong timur pasar. */
    private static final double[][] TO_MARKET = { {700.5, 243.5}, {700.5, 170}, {684.5, 170} };

    /** Jumlah desa yang punya jalur ke kerajaan. */
    public static int routeCount() { return ROUTES.length; }

    /** Nama desa di jalur ke-i. */
    public static String routeName(int i) { return SITES[FIRST_ROYAL + i].name; }

    /** Titik-titik jalan (tile) dari desa ke-i sampai pasar kerajaan. Buat pulang: dibaca terbalik. Untuk dipakai AI NPC. */
    public static List<double[]> route(int i) {
        List<double[]> out = new ArrayList<>();
        for (double[] p : ROUTES[i]) out.add(p.clone());
        for (double[] p : TO_MARKET) out.add(p.clone());
        return out;
    }

    /** Jarak (tile) titik ke jalur desa terdekat. */
    private static double routeDistance(double x, double y) {
        double best = 1e9;
        for (double[][] rt : ROUTES)
            for (int i = 1; i < rt.length; i++)
                best = Math.min(best, java.awt.geom.Line2D.ptSegDist(rt[i - 1][0], rt[i - 1][1], rt[i][0], rt[i][1], x, y));
        return best;
    }

    /** true kalau tile (c, r) ada di dalam salah satu desa (+ pinggiran). Dipakai supaya makhluk tidak muncul di tengah bangunan. */
    public static boolean inside(int c, int r) {
        for (Site s : SITES) {
            double dx = (c + 0.5 - s.cx) / (s.rx + 3.0), dy = (r + 0.5 - s.cy) / (s.ry + 3.0);
            if (dx * dx + dy * dy <= 1) return true;
        }
        return false;
    }

    // ================================================================== layout

    /** Satu benda di desa: pojok kiri-atas gambar (tile) dan variasi. */
    static final class Placed {
        final int kind, v;
        final double col, row;
        final VillageArt.Spec spec;
        Placed(int kind, int v, double col, double row) { this.kind = kind; this.v = v; this.col = col; this.row = row; this.spec = VillageArt.spec(kind); }
    }

    private static WorldGen cachedGen;
    private static List<List<Placed>> cachedLayout;

    /** Layout semua desa (di-cache per WorldGen; dihitung sekali). Indeks sejajar dengan {@link #SITES}. */
    static synchronized List<List<Placed>> layout(WorldGen gen) {
        if (cachedLayout == null || cachedGen != gen) {
            List<List<Placed>> all = new ArrayList<>();
            for (Site s : SITES) all.add(new Builder(gen, s).build());
            cachedLayout = all;
            cachedGen = gen;
        }
        return cachedLayout;
    }

    private static final class Builder {
        final WorldGen gen;
        final Site s;
        final Random rnd;
        final double cx, cy;
        final List<Placed> out = new ArrayList<>();
        final List<double[]> occ = new ArrayList<>();      // kotak terpakai {x, y, w, h} (tile)
        final List<double[]> doors = new ArrayList<>();    // titik depan pintu {x, y}

        Builder(WorldGen gen, Site s) {
            this.gen = gen;
            this.s = s;
            this.rnd = new Random(s.seed);
            this.cx = s.cx + 0.5;
            this.cy = s.cy + 0.5;
        }

        // ---------------------------------------------------------------- dasar
        boolean land(double x, double y) {
            int c = (int) Math.floor(x), r = (int) Math.floor(y);
            return gen.isLand(c, r) && !gen.isVoid(c, r);
        }

        boolean landSafe(double x, double y) {
            return land(x, y) && land(x - 1, y) && land(x + 1, y) && land(x, y - 1) && land(x, y + 1);
        }

        boolean inEllipse(double x, double y, double pad) {
            double dx = (x - cx) / (s.rx + pad), dy = (y - cy) / (s.ry + pad);
            return dx * dx + dy * dy <= 1.0;
        }

        /** Kotak solid gabungan {x, y, w, h} relatif pojok gambar, atau null kalau tidak punya (benda rata). */
        static double[] solidBox(VillageArt.Spec sp) {
            if (sp.solids.length == 0) return null;
            double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
            for (float[] f : sp.solids) { x0 = Math.min(x0, f[0]); y0 = Math.min(y0, f[1]); x1 = Math.max(x1, f[0] + f[2]); y1 = Math.max(y1, f[1] + f[3]); }
            return new double[] {x0, y0, x1 - x0, y1 - y0};
        }

        /** Kotak terpakai (tile) kalau benda ini ditaruh dengan pojok kiri-atas (col, row). */
        double[] occRect(int kind, double col, double row) {
            VillageArt.Spec sp = VillageArt.spec(kind);
            double[] sb = solidBox(sp);
            if (sb == null) return new double[] {col, row, sp.wt, sp.ht};          // lahan / bunga: seluruh gambar
            double up = sp.ht >= 4 ? 0.45 * sp.ht : 0.2 * sp.ht;                    // atap / daun menjorok ke atas
            double top = Math.max(0, sb[1] - up);
            return new double[] {col + sb[0] - 0.35, row + top, sb[2] + 0.7, sb[1] + sb[3] - top};
        }

        boolean fits(int kind, double col, double row, double margin, boolean needSafe) {
            double[] r = occRect(kind, col, row);
            double x0 = r[0] - margin, y0 = r[1] - margin, x1 = r[0] + r[2] + margin, y1 = r[1] + r[3] + margin;
            for (double fx : new double[] {r[0], r[0] + r[2] / 2, r[0] + r[2]})
                for (double fy : new double[] {r[1], r[1] + r[3] / 2, r[1] + r[3]})
                    if (!inEllipse(fx, fy, 0)) return false;
            for (double y = r[1]; y <= r[1] + r[3] + 0.01; y += Math.max(0.5, r[3] / Math.max(1, Math.ceil(r[3]))))
                for (double x = r[0]; x <= r[0] + r[2] + 0.01; x += Math.max(0.5, r[2] / Math.max(1, Math.ceil(r[2]))))
                    if (!(needSafe ? landSafe(x, y) : land(x, y))) return false;
            for (double[] o : occ) if (x0 < o[0] + o[2] && x1 > o[0] && y0 < o[1] + o[3] && y1 > o[1]) return false;
            return true;
        }

        Placed add(int kind, int v, double col, double row) {
            col = Math.round(col * 2) / 2.0;
            row = Math.round(row * 2) / 2.0;
            Placed p = new Placed(kind, v, col, row);
            out.add(p);
            return p;
        }

        void reserve(Placed p) { occ.add(occRect(p.kind, p.col, p.row)); }

        /** Taruh benda dengan titik "kaki" (tengah-bawah kotak solid) di (fx, fy). Kembali null kalau tidak muat. */
        Placed at(int kind, int v, double fx, double fy, double margin) {
            VillageArt.Spec sp = VillageArt.spec(kind);
            double[] sb = solidBox(sp);
            double col, row;
            if (sb == null) { col = fx - sp.wt / 2.0; row = fy - sp.ht / 2.0; }
            else { col = fx - (sb[0] + sb[2] / 2); row = fy - (sb[1] + sb[3]); }
            col = Math.round(col * 2) / 2.0;
            row = Math.round(row * 2) / 2.0;
            if (!fits(kind, col, row, margin, !isFlat(kind) && kind != K_BOAT)) return null;
            Placed p = add(kind, v, col, row);
            reserve(p);
            if (isDoorKind(kind)) {
                double[] b = solidBox(sp);
                double dx = col + b[0] + b[2] / 2, dy = row + b[1] + b[3];
                doors.add(new double[] {dx, dy + 0.9});
                occ.add(new double[] {dx - 2.2, dy, 4.4, 1.8});   // halaman depan pintu: jangan ditutup kios / rak / rumah lain
            }
            return p;
        }

        /** Titik acak di elips (sebagian pusat): fraksi radius dari fMin..fMax; northOnly = hanya sisi utara + sayap (supaya pintu menghadap alun-alun). */
        double[] sample(double fMin, double fMax, boolean northOnly) {
            for (int i = 0; i < 20; i++) {
                double a = rnd.nextDouble() * Math.PI * 2, f = fMin + rnd.nextDouble() * (fMax - fMin);
                double x = cx + Math.cos(a) * f * s.rx, y = cy + Math.sin(a) * f * s.ry;
                if (northOnly && y > cy + 2.0) continue;
                return new double[] {x, y};
            }
            return new double[] {cx, cy - 6};
        }

        Placed ring(int kind, int v, double fMin, double fMax, double margin, boolean northOnly, int tries) {
            for (int i = 0; i < tries; i++) {
                double[] p = sample(fMin, fMax, northOnly);
                Placed r = at(kind, v, p[0], p[1], margin);
                if (r != null) return r;
            }
            return null;
        }

        void many(int kind, int nv, int count, double fMin, double fMax, double margin, boolean northOnly) {
            for (int i = 0; i < count; i++) ring(kind, nv <= 1 ? 0 : rnd.nextInt(nv), fMin, fMax, margin, northOnly, 70);
        }

        /** Di dekat benda p (offset dalam tile dari titik kakinya). */
        Placed near(Placed p, int kind, int v, double dx, double dy, double margin) {
            if (p == null) return null;
            double[] sb = solidBox(p.spec);
            double fx = p.col + sb[0] + sb[2] / 2 + dx, fy = p.row + sb[1] + sb[3] + dy;
            return at(kind, v, fx, fy, margin);
        }

        void nearAny(Placed p, int kind, int nv, int count, double rMin, double rMax, double margin) {
            if (p == null) return;
            for (int i = 0; i < count; i++) {
                for (int t = 0; t < 40; t++) {
                    double a = rnd.nextDouble() * Math.PI * 2, d = rMin + rnd.nextDouble() * (rMax - rMin);
                    if (near(p, kind, nv <= 1 ? 0 : rnd.nextInt(nv), Math.cos(a) * d, Math.sin(a) * d * 0.7, margin) != null) break;
                }
            }
        }

        static boolean isDoorKind(int k) {
            return k == K_COTTAGE || k == K_LONGHOUSE || k == K_INN || k == K_BARN || k == K_LOGCABIN || k == K_FISHHUT || k == K_CHAPEL || k == K_MINE || k == K_TENT;
        }

        // ---------------------------------------------------------------- bentuk umum
        void plazaCenter(int kind, int v) {
            Placed c = at(kind, v, cx, cy, 0);
            if (c == null) { c = at(kind, v, cx, cy + 1, 0); }
        }

        void lamps(double[][] offsets) {
            for (double[] o : offsets) at(K_LAMPPOST, 0, cx + o[0], cy + o[1], 0.2);
        }

        /** Ladang 8 x 4 tile + pagar (utara, barat, timur; selatan dibuka sebagai pintu masuk) + orang-orangan. */
        boolean field(int v, double fMin, double fMax, boolean fence) {
            for (int t = 0; t < 90; t++) {
                double a = rnd.nextDouble() * Math.PI * 2, f = fMin + rnd.nextDouble() * (fMax - fMin);
                double x = cx + Math.cos(a) * f * s.rx, y = cy + Math.sin(a) * f * s.ry;
                if (y < cy + 2) continue;                       // ladang di sisi selatan / sayap bawah
                double col = Math.round(x - 4), row = Math.round(y - 2);
                if (!fits(K_FIELD, col, row, fence ? 2.2 : 1.0, false)) continue;
                Placed fl = add(K_FIELD, v, col, row);
                reserve(fl);
                occ.add(new double[] {col - 1.2, row - 2, 10.4, 7});   // ruang pagar + jalan di sekelilingnya
                if (fence) {
                    for (int i = 0; i < 2; i++) addFence(K_FENCE_H, col + i * 4, row - 1.7);
                    for (int side = 0; side < 2; side++) {
                        double fx = side == 0 ? col - 0.45 : col + 8 - 0.55;
                        addFence(K_FENCE_V, fx, row - 1.55);
                        addFence(K_FENCE_V, fx, row + 0.65);
                    }
                }
                add(K_SCARECROW, 0, col + 3, row + 0.4);
                return true;
            }
            return false;
        }

        /** Potongan pagar: hanya dipasang kalau kakinya di daratan dan masih di dalam desa. */
        void addFence(int kind, double col, double row) {
            double[] sb = solidBox(VillageArt.spec(kind));
            double fx = col + sb[0] + sb[2] / 2, fy = row + sb[1] + sb[3] / 2;
            if (land(fx, fy) && land(fx - 1, fy) && land(fx + 1, fy) && land(fx, fy - 1) && land(fx, fy + 1) && inEllipse(fx, fy, 0.5)) add(kind, 0, col, row);
        }

        /** Kebun: baris pohon buah (kolom x baris) di sisi selatan. */
        void orchard(int cols, int rows, int variant) {
            for (int t = 0; t < 80; t++) {
                double col0 = cx - s.rx * 0.8 + rnd.nextDouble() * s.rx * 0.9, row0 = cy + 3 + rnd.nextDouble() * (s.ry * 0.35);
                int placedN = 0;
                List<Placed> trees = new ArrayList<>();
                for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) {
                    double fx = col0 + c * 5, fy = row0 + r * 4.2 + (c % 2) * 0.6;
                    if (at(K_APPLETREE, rnd.nextInt(8) == 0 ? (variant + 1) % 3 : variant, fx, fy, 0.1) != null) placedN++;
                }
                if (placedN >= cols * rows / 2) return;
            }
        }

        /** Pagar kayu runcing mengitari sisi utara + sayap (gerbang selatan dibiarkan terbuka). */
        void palisadeArc() {
            double rr = 0.88;
            for (int i = 0; i < 18; i++) {
                double a = Math.PI * (1.0 + i / 17.0);   // setengah lingkaran utara
                double x = cx + Math.cos(a) * s.rx * rr, y = cy + Math.sin(a) * s.ry * rr + 4;
                Placed p = at(K_PALISADE, 0, x, y, -0.3);
                if (p == null) at(K_PALISADE, 0, x, y + 1, -0.3);
            }
        }

        /** Perahu terdampar di tepi air terdekat (kaki perahu dalam 1-5 tile dari air). */
        void boats(int count) {
            int placed = 0;
            for (int t = 0; t < 400 && placed < count; t++) {
                double[] p = sample(0.15, 1.0, false);
                boolean water = false;
                for (int d = 2; d <= 5 && !water; d++) for (int a = 0; a < 8 && !water; a++)
                    if (!land(p[0] + Math.cos(a * Math.PI / 4) * d, p[1] + Math.sin(a * Math.PI / 4) * d)) water = true;
                if (!water) continue;
                if (at(K_BOAT, rnd.nextInt(2), p[0], p[1], 1.2) != null) placed++;
            }
        }

        // ---------------------------------------------------------------- jalan tanah
        void dirtPath(double x0, double y0, double x1, double y1) {
            double len = Math.hypot(x1 - x0, y1 - y0);
            int n = (int) Math.ceil(len / 1.7);
            for (int i = 0; i <= n; i++) {
                double t = n == 0 ? 0 : (double) i / n;
                double x = x0 + (x1 - x0) * t + (rnd.nextDouble() - 0.5) * 0.5, y = y0 + (y1 - y0) * t + (rnd.nextDouble() - 0.5) * 0.5;
                if (land(x, y) && inEllipse(x, y, 1.0)) add(K_DIRT, rnd.nextInt(3), x - 1.5, y - 1.5);
            }
        }

        void paths() {
            // alun-alun: beberapa lingkaran bercak tanah di pusat
            for (int ring = 0; ring <= 2; ring++) {
                int n = ring == 0 ? 1 : ring * 6;
                for (int i = 0; i < n; i++) {
                    double a = i * Math.PI * 2 / n + ring, r = ring * 2.3;
                    double x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r * 0.8;
                    if (land(x, y)) add(K_DIRT, rnd.nextInt(3), x - 1.5, y - 1.5);
                }
            }
            for (double[] d : doors) dirtPath(d[0], d[1], cx, cy + 0.4);
            dirtPath(cx, cy, cx, cy + s.ry - 2.5);   // jalan keluar ke selatan
        }

        void flowers(int count) {
            for (int i = 0; i < count; i++) {
                if (out.isEmpty()) return;
                Placed host = null;
                for (int t = 0; t < 12 && host == null; t++) { Placed p = out.get(rnd.nextInt(out.size())); if (isDoorKind(p.kind)) host = p; }
                if (host == null) return;
                double[] sb = solidBox(host.spec);
                double side = rnd.nextBoolean() ? -1 : 1;
                double x = host.col + sb[0] + sb[2] / 2 + side * (sb[2] / 2 + 1.1), y = host.row + sb[1] + sb[3] + 0.4;
                if (land(x, y) && land(x, y - 1) && inEllipse(x, y, 0)) add(K_FLOWERS, rnd.nextInt(3), x - 1, y - 1);
            }
        }

        // ---------------------------------------------------------------- resep per tema
        List<Placed> build() {
            // desa kerajaan: kosongkan koridor jalur supaya tidak ketutup bangunan / ladang
            for (int i = 0; i < ROUTES.length; i++)
                for (int k = 1; k < ROUTES[i].length; k++) {
                    double[] a = ROUTES[i][k - 1], b = ROUTES[i][k];
                    occ.add(new double[] {Math.min(a[0], b[0]) - 2, Math.min(a[1], b[1]) - 2,
                                          Math.abs(a[0] - b[0]) + 4, Math.abs(a[1] - b[1]) + 4});
                }
            switch (s.theme) {
                case FARM: farm(); break;
                case LUMBER: lumber(); break;
                case ORCHARD: orchardVillage(); break;
                case FISH: fishing(); break;
                case QUARRY: quarry(); break;
                case TOWN: town(); break;
                case OUTPOST: outpost(); break;
                default: hamlet();
            }
            flowers(s.theme == HAMLET ? 3 : 5);
            at(K_SIGNPOST, 0, cx + 3, cy + s.ry - 3.5, 0.5);
            paths();
            for (int i = 0; i < ROUTES.length; i++)
                if (SITES[FIRST_ROYAL + i] == s) dirtPath(cx, cy + 0.4, ROUTES[i][0][0], ROUTES[i][0][1]);
            return out;
        }

        void farm() {
            plazaCenter(K_WELL, 0);
            lamps(new double[][] {{-5, -1}, {5, -1}});
            Placed barn = ring(K_BARN, 0, 0.45, 0.8, 1.0, true, 120);
            many(K_COTTAGE, 6, 5, 0.3, 0.85, 0.9, true);
            nearAny(barn, K_HAYSTACK, 2, 2, 5, 7, 0.4);
            for (int i = 0; i < 4; i++) field(i, 0.35, 0.8, true);
        }

        void lumber() {
            plazaCenter(K_CAMPFIRE, 0);
            lamps(new double[][] {{-5, -1}, {5, -1}});
            ring(K_LONGHOUSE, 1, 0.4, 0.75, 1.0, true, 100);
            List<Placed> cabins = new ArrayList<>();
            for (int i = 0; i < 6; i++) { Placed p = ring(K_LOGCABIN, i % 2, 0.3, 0.85, 0.9, true, 80); if (p != null) cabins.add(p); }
            for (Placed c : cabins) if (rnd.nextBoolean()) nearAny(c, K_LOGPILE, 1, 1, 3.8, 5.5, 0.3);
            many(K_LOGPILE, 1, 3, 0.35, 0.9, 0.5, false);
            many(K_CRATES, 2, 3, 0.2, 0.6, 0.4, false);
            many(K_TENT, 2, 2, 0.45, 0.85, 0.8, false);
        }

        void orchardVillage() {
            plazaCenter(K_WELL, 0);
            Placed mill = at(K_WINDMILL, 0, cx - 2, cy - 7, 1.2);
            lamps(new double[][] {{-5, -1}, {5, -1}});
            many(K_COTTAGE, 6, 4, 0.35, 0.85, 0.9, true);
            orchard(4, 3, s.cx % 3);
            many(K_HIVE, 2, 3, 0.4, 0.85, 0.6, false);
            many(K_HAYSTACK, 2, 2, 0.4, 0.8, 0.5, false);
            field(3, 0.5, 0.85, true);
            if (mill == null) ring(K_WINDMILL, 0, 0.5, 0.8, 1.0, true, 60);
        }

        void fishing() {
            plazaCenter(K_CAMPFIRE, 0);
            lamps(new double[][] {{-5, -1}, {5, -1}});
            for (int i = 0; i < 5; i++) ring(K_FISHHUT, i % 2, 0.3, 0.9, 0.9, false, 90);
            many(K_COTTAGE, 6, 2, 0.35, 0.8, 0.9, true);
            many(K_DRYRACK, 1, 3, 0.3, 0.8, 0.6, false);
            many(K_CRATES, 2, 3, 0.2, 0.8, 0.4, false);
            boats(3);
        }

        void quarry() {
            plazaCenter(K_CAMPFIRE, 0);
            lamps(new double[][] {{-5, -1}, {5, -1}, {0, 5}});
            at(K_MINE, 0, cx + 1, cy - 9, 1.2);
            many(K_COTTAGE, 6, 3, 0.45, 0.85, 0.9, true);
            ring(K_LONGHOUSE, 0, 0.5, 0.85, 1.0, true, 80);
            many(K_ORECART, 1, 2, 0.25, 0.6, 0.6, false);
            many(K_ROCKPILE, 2, 5, 0.3, 0.9, 0.6, false);
            many(K_CRATES, 2, 3, 0.2, 0.7, 0.4, false);
            many(K_TENT, 3, 2, 0.5, 0.9, 0.8, false);
        }

        void town() {
            plazaCenter(K_WELL, 0);
            lamps(new double[][] {{-6, -2}, {6, -2}, {-6, 3}, {6, 3}});
            at(K_INN, 0, cx - 7, cy - 6, 1.0);
            at(K_CHAPEL, 0, cx + 9, cy - 6, 1.0);
            many(K_COTTAGE, 6, 6, 0.35, 0.9, 0.9, true);
            for (int i = 0; i < 4; i++) ring(K_STALL, i, 0.22, 0.42, 0.6, false, 60);
            many(K_CRATES, 2, 3, 0.2, 0.5, 0.4, false);
            field(2, 0.55, 0.9, true);
            ring(K_BARN, 0, 0.55, 0.9, 1.0, false, 60);
        }

        void outpost() {
            plazaCenter(K_CAMPFIRE, 0);
            lamps(new double[][] {{-5, -1}, {5, -1}});
            palisadeArc();
            at(K_WATCHTOWER, 0, cx - s.rx * 0.72, cy + 2, 1.0);
            at(K_WATCHTOWER, 0, cx + s.rx * 0.72, cy + 2, 1.0);
            ring(K_LONGHOUSE, 1, 0.3, 0.6, 1.0, true, 100);
            many(K_TENT, 3, 5, 0.25, 0.7, 0.8, false);
            many(K_LOGPILE, 1, 2, 0.3, 0.7, 0.5, false);
            many(K_CRATES, 2, 3, 0.2, 0.6, 0.4, false);
            many(K_ROCKPILE, 2, 2, 0.4, 0.8, 0.6, false);
        }

        void hamlet() {
            plazaCenter(K_WELL, 0);
            lamps(new double[][] {{-4, -1}, {4, -1}});
            many(K_COTTAGE, 6, 3, 0.35, 0.85, 0.9, true);
            field(s.cy % 4, 0.45, 0.85, true);
            many(K_HAYSTACK, 2, 1, 0.4, 0.8, 0.5, false);
            many(K_HIVE, 2, 1, 0.4, 0.8, 0.5, false);
        }
    }

    // ================================================================== dipakai dunia

    /**
     * Buang pohon / batu / semak hasil generator di area desa, lalu tambahkan benda desa yang titik tengahnya ada di chunk ini.
     * Dipanggil WorldGen.populate (peta lama tidak punya objek hasil generator, jadi di sana tidak ada yang dibuang).
     */
    static void populate(WorldGen gen, List<WorldGen.Spawn> out, int col0, int row0, int size, int ts) {
        List<List<Placed>> all = null;
        // bersihkan pohon di sepanjang jalur desa, lalu pasang bercak jalan tanah
        out.removeIf(sp -> routeDistance((sp.x + sp.w / 2.0) / ts, (sp.y + sp.h - 40.0) / ts) < 4
                || routeDistance((sp.x + sp.w / 2.0) / ts, (sp.y + sp.h / 2.0) / ts) < 3);
        routeDirt(out, col0, row0, size, ts);
        for (int i = 0; i < SITES.length; i++) {
            Site s = SITES[i];
            if (col0 + size < s.cx - s.rx - 8 || col0 > s.cx + s.rx + 8 || row0 + size < s.cy - s.ry - 8 || row0 > s.cy + s.ry + 8) continue;
            if (all == null) all = layout(gen);
            final double rx = s.rx + 3.0, ry = s.ry + 3.0, cx = s.cx + 0.5, cy = s.cy + 0.5;
            out.removeIf(sp -> {
                double fx = (sp.x + sp.w / 2.0) / ts, fy = (sp.y + sp.h - 40.0) / ts;      // pangkal pohon / batu
                double dx = (fx - cx) / rx, dy = (fy - cy) / ry;
                if (dx * dx + dy * dy <= 1) return true;
                double mx = (sp.x + sp.w / 2.0) / ts, my = (sp.y + sp.h / 2.0) / ts;      // tengah gambar (kanopi pohon besar)
                dx = (mx - cx) / rx; dy = (my - cy) / ry;
                return dx * dx + dy * dy <= 1;
            });
            for (Placed p : all.get(i)) {
                double mc = p.col + p.spec.wt / 2.0, mr = p.row + p.spec.ht / 2.0;
                if (mc < col0 || mc >= col0 + size || mr < row0 || mr >= row0 + size) continue;
                out.add(new WorldGen.Spawn(p.kind, (int) Math.round(p.col * ts), (int) Math.round(p.row * ts), p.spec.wt * ts, p.spec.ht * ts, 0, p.v));
            }
        }
    }

    /** Jalan tanah antar desa dan istana (cuma bagian yang titik tengahnya ada di chunk ini). */
    private static void routeDirt(List<WorldGen.Spawn> out, int col0, int row0, int size, int ts) {
        VillageArt.Spec sp = VillageArt.spec(K_DIRT);
        for (double[][] rt : ROUTES)
            for (int i = 1; i < rt.length; i++) {
                double x0 = rt[i - 1][0], y0 = rt[i - 1][1], x1 = rt[i][0], y1 = rt[i][1];
                int n = (int) Math.ceil(Math.hypot(x1 - x0, y1 - y0) / 1.3);
                for (int k = 0; k <= n; k++) {
                    double x = x0 + (x1 - x0) * k / n, y = y0 + (y1 - y0) * k / n;
                    if (x < col0 || x >= col0 + size || y < row0 || y >= row0 + size) continue;
                    out.add(new WorldGen.Spawn(K_DIRT, (int) ((x - sp.wt / 2.0) * ts), (int) ((y - sp.ht / 2.0) * ts),
                                               sp.wt * ts, sp.ht * ts, 0, k % 3));
                }
            }
    }

    /** Pasang collision semua desa dan buang pohon peta lama di dusun-dusun core. Aman dipanggil berulang. */
    /** Titik depan pintu rumah (tile) di desa lingkar ke-i (0..2), dipakai warga buat pulang. */
    public static List<double[]> homeDoors(WorldGen gen, int i) {
        List<double[]> out = new ArrayList<>();
        for (Placed p : layout(gen).get(FIRST_ROYAL + i)) {
            if (p.kind != K_COTTAGE && p.kind != K_LONGHOUSE && p.kind != K_INN && p.kind != K_CHAPEL) continue;
            double[] sb = Builder.solidBox(p.spec);
            out.add(new double[] { p.col + sb[0] + sb[2] / 2, p.row + sb[1] + sb[3] + 0.5 });
        }
        return out;
    }

    public static void registerCollisions(GamePanel gp) {
        WorldGen gen = gp.tileM.gen;
        if (gen == null) return;
        int ts = gp.tileSize;
        List<List<Placed>> all = layout(gen);
        for (int i = 0; i < SITES.length; i++) {
            Site s = SITES[i];
            if (s.core()) clearOldObjects(gp, s);
            for (Placed p : all.get(i)) {
                for (float[] f : p.spec.solids) {
                    Rectangle r = new Rectangle((int) Math.round((p.col + f[0]) * ts), (int) Math.round((p.row + f[1]) * ts),
                                                Math.round(f[2] * ts), Math.round(f[3] * ts));
                    if (!gp.objCol.objects.contains(r)) gp.objCol.objects.add(r);
                }
            }
        }
    }

    /** Pohon / batu peta lama (tersimpan di tileM.breakables) yang ada di area dusun dibuang: collision-nya ikut hilang. */
    private static void clearOldObjects(GamePanel gp, Site s) {
        breakable[] bs = gp.tileM.breakables;
        if (bs == null) return;
        int ts = gp.tileSize;
        double rx = s.rx + 2.0, ry = s.ry + 2.0, cx = s.cx + 0.5, cy = s.cy + 0.5;
        for (int i = 0; i < bs.length; i++) {
            breakable b = bs[i];
            if (b == null || b.destroyed) continue;
            double fx = (b.worldX + b.width / 2.0) / ts, fy = (b.worldY + b.height * 0.8) / ts;
            double dx = (fx - cx) / rx, dy = (fy - cy) / ry;
            if (dx * dx + dy * dy > 1) continue;
            b.unregister();
            bs[i] = null;
        }
    }
}
