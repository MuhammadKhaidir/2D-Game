package bahan;

import java.util.ArrayList;
import java.util.List;

/**
 * Generator dunia (murni fungsi dari koordinat + SEED, tidak menyimpan apa-apa).
 *
 * Peta lama (map01.txt, "core") tetap seperti aslinya. Generator ini cuma mengurus:
 *  - area BARU di luar peta lama (timur & selatan), termasuk laut pembatas di tepi dunia,
 *  - biome es: seberapa "bersalju" suatu titik (ice()), danau/sungai beku (depth()),
 *  - sebaran pohon / batu / kristal / semak per chunk (populate()).
 *
 * Karena semuanya murni fungsi, sebuah chunk bisa dibuang lalu dibuat lagi dan hasilnya sama persis,
 * dan hasilnya tidak tergantung urutan chunk dimuat. Koordinat di sini satuan TILE (boleh pecahan).
 */
public final class WorldGen {

    // ------------------------------------------------------------------ ukuran dunia (tile)
    /**
     * Ukuran dunia: 2400 x 2800 tile (sekitar 5,8x luas versi 980 x 1180). Tambahan lahan ada di timur & selatan,
     * pojok kiri-atas tetap, jadi semua koordinat lama (bangunan, save) masih pas. Pita biome terkutuk + jurang
     * selalu mengikuti tepi dunia, jadi ikut bergeser ke tepi yang baru.
     */
    public static final int WORLD_COLS = 3000;
    /** Ujung timur daratan lama (tempat jurang Cursed Land). Di timurnya samudra luas + hutan elf. */
    public static final int LAND_COLS = 2400;
    /** Pulau Hutan Elf: pusat & jari-jari (tile). Sejajar muara sungai timur, jadi bisa dicapai pakai Rowboat. */
    public static final float ELF_CX = 2720f, ELF_CY = 430f, ELF_RX = 140f, ELF_RY = 120f;
    public static final int TILE_ELF = 163;
    public static final int K_EMUSH = 31, K_EFLOWER = 32, K_EGLOW = 33;
    /** Pulau Electro: samudra timur, di selatan muara sungai (berlayar dari pantai Cursed Land, sama kayak Hutan Elf). */
    public static final float ELECTRO_CX = 2720f, ELECTRO_CY = 1400f, ELECTRO_RX = 140f, ELECTRO_RY = 120f;
    public static final int TILE_ELECTRO = 164;
    public static final int K_ZCRYSTAL = 34, K_ZROCK = 35, K_ZSPARK = 38, K_ZGLOW = 39;
    public static final int WORLD_ROWS = 2800;

    /** Sel di timur daratan lama yang termasuk wilayah Electro (separuh selatan); separuh utara milik Hutan Elf. */
    public static boolean isElectro(int c, int r) {
        return c >= LAND_COLS && r > (ELF_CY + ELECTRO_CY) / 2f;
    }
    /** Ukuran dunia sebelum diperluas. Dipakai supaya bentuk area lama (sungai, peta intro) tidak ikut berubah. */
    public static final int OLD_COLS = 980;
    public static final int OLD_ROWS = 1180;
    /** Mulai baris ini, pantai selatan peta lama dibentuk ulang menjadi teluk dan pulau. */
    private static final int COAST_RESHAPE_START = 164;
    /** Awal sungai berkelok dari teluk tengah menuju sisi timur dunia. */
    private static final float CENTRAL_RIVER_START_X = 430f;
    /** Pantai timur teluk tengah: sampai kolom ini lebar sungai = lebar teluk, dari sini baru menyempit pelan-pelan. */
    private static final float CENTRAL_RIVER_MOUTH_X = 478f;
    /** Setengah lebar (tile) di mulut sungai. Teluk di kirinya tingginya sekitar 275 tile, jadi sungai dimulai selebar itu. */
    private static final float CENTRAL_RIVER_MOUTH_HALF = 135f;
    /**
     * Setengah lebar (tile) di ujung timur dunia, bagian tersempit sungai. Lebar total = 2x ini. Berenang jalan 62% kecepatan
     * jalan biasa, jadi 44 tile kira-kira 45 detik tanpa sprint: ubah angka ini kalau mau lebih lebar / sempit di ujung timur.
     */
    private static final float CENTRAL_RIVER_END_HALF = 22f;
    /** Baris pertama daratan di area utara-baru (timur peta lama). Sambung dengan garis pantai peta lama. */
    public static final int NORTH_COAST_ROW = 7;

    public static final long SEED = 20261026L;
    private static final int S = (int) (SEED ^ (SEED >>> 32));

    // ------------------------------------------------------------------ tile index
    /**
     * Varian rumput untuk area baru (dan pengganti tile salju lama). Gambarnya sama dengan tile 4 / 6 / 10 tapi
     * TIDAK ditandai collision (rumput lama 0/4/6/10 ditandai collision, dan itu mengganggu pathfinding monster).
     */
    public static final int[] GRASS = {76, 77, 78};
    /** Tile tepi pantai (air + daratan di sisinya). Versi saljunya = 140 + posisi di array ini. */
    public static final int[] SHORE_BASE = {14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 57, 59};
    public static final int SNOW_SHORE_FIRST = 140;
    /** Tile "permukaan" untuk minimap / pewarnaan rata-rata: salju dan es. */
    public static final int TILE_SNOW = 100;
    public static final int TILE_ICE = 131;
    /** Tile "permukaan" biome terkutuk (khusus minimap) dan tile jurang di ujung dunia (collision). */
    public static final int TILE_CURSED = 160;
    public static final int TILE_VOID = 161;
    /** Tile "permukaan" biome gurun (khusus minimap). */
    public static final int TILE_SAND = 162;

    // ------------------------------------------------------------------ jenis objek hasil populate()
    public static final int K_OAK = 0;          // pohon biasa (pohon tebang, rangka animasi yang sama dengan peta lama)
    public static final int K_OAK_FROST = 1;    // pohon biasa bersalju tipis
    public static final int K_PINE = 2;         // cemara bersalju
    public static final int K_DEAD = 3;         // pohon mati / beku
    public static final int K_ICE_ROCK = 4;     // batu es (bisa dihancurkan)
    public static final int K_CRYSTAL = 5;      // kristal es (bisa dihancurkan)
    public static final int K_ROCK = 6;         // batu biasa (hutan)
    public static final int K_BUSH = 7;         // semak hijau (hiasan)
    public static final int K_BUSH_SNOW = 8;    // semak bersalju (hiasan)
    public static final int K_GLOW = 9;         // cahaya lembut di bawah kristal (hiasan datar)
    public static final int K_TUFT = 10;        // rumpun rumput kering yang menyembul dari salju (hiasan)
    public static final int K_PEBBLE = 11;      // kerikil bersalju (hiasan)
    public static final int K_SHARD = 12;       // pecahan es kecil (hiasan)
    public static final int K_DRIFT = 13;       // gundukan salju rendah (hiasan)
    // ---- biome terkutuk
    public static final int K_CTREE = 14;       // pohon kutukan yang meliuk (pohon tebang)
    public static final int K_COBSIDIAN = 15;   // batu obsidian (bisa dihancurkan)
    public static final int K_CCRYSTAL = 16;    // kristal kutukan ungu (bisa dihancurkan)
    public static final int K_TOMB = 17;        // nisan (bisa dihancurkan, jatuh tulang)
    public static final int K_CGLOW = 18;       // cahaya ungu di bawah kristal kutukan (hiasan datar)
    public static final int K_THORN = 19;       // semak duri hitam (hiasan)
    public static final int K_BONES = 20;       // tumpukan tulang (hiasan datar)
    public static final int K_WITHER = 21;      // pohon biasa yang layu terkena kutukan (pohon tebang)
    // ---- biome gurun
    public static final int K_CACTUS = 22;      // kaktus (bisa dihancurkan)
    public static final int K_SANDROCK = 23;    // batu pasir (bisa dihancurkan)
    public static final int K_PALM = 24;        // pohon palem di oasis (pohon tebang)
    public static final int K_DBUSH = 25;       // semak / gulma kering (hiasan)
    public static final int K_DUNE = 26;        // gundukan pasir (hiasan datar)
    public static final int K_SKULL = 27;       // tengkorak / tulang rusuk (hiasan datar)
    public static final int K_TEMPLE = 28;      // kuil gurun (hiasan besar; collision & pintunya diurus World.DesertTemple)

    /** Kuil gurun: pojok kiri-atas dan ukuran (tile). Harus cocok dengan gambar {@link DesertTempleArt} (720 x 576 px). */
    public static final int TEMPLE_COL = 738, TEMPLE_ROW = 815, TEMPLE_COLS = 15, TEMPLE_ROWS = 12;
    /** Jarak bebas objek lain di sekeliling kuil (tile). */
    private static final int TEMPLE_CLEAR = 3;

    /** Satu objek hasil populate(): posisi kiri-atas dalam piksel dunia. */
    public static final class Spawn {
        public final int kind, x, y, w, h, hp, variant;
        Spawn(int kind, int x, int y, int w, int h, int hp, int variant) {
            this.kind = kind; this.x = x; this.y = y; this.w = w; this.h = h; this.hp = hp; this.variant = variant;
        }
    }

    // ------------------------------------------------------------------ parameter biome es
    /** Lebar pinggiran salju yang memudar ke hutan (tile). */
    private static final float FADE = 14f;
    private static final float WARP_AMP = 34f;
    private static final float CORNER_R = 22f;
    /** Salju dianggap "milik generator" (objek lama di sini dibuang) kalau ice() di atas ini. */
    public static final float OWN_ICE = 0.62f;
    /** Pohon lama dengan ice() di atas ini diberi salju tipis. */
    public static final float FROST_ICE = 0.20f;

    // ------------------------------------------------------------------ parameter biome terkutuk
    /**
     * Lebar jurang di ujung dunia (tile). Di sinilah dunia berakhir: tile-nya gelap dan tidak bisa dilewati,
     * jadi player berhenti di tepinya dan kamera ikut berhenti di ujung dunia (lihat GamePanel.camX()).
     */
    public static final int VOID_W = 3;
    /** Jarak (tile) dari tepi dunia ke garis tengah peralihan biome terkutuk, dan lebar peralihannya. */
    private static final float CURSE_RIM = 62f;
    private static final float CURSE_FADE = 34f;
    private static final float CURSE_WARP = 22f;
    /** Di titik dengan curse() di atas ini selalu daratan (supaya pita terkutuk menyambung sampai jurang). */
    private static final float CURSE_LAND = 0.06f;
    /** Pohon biasa dengan curse() di atas ini mulai layu; di atas CURSE_OWN semua objek memakai jenis terkutuk. */
    public static final float CURSE_WITHER = 0.10f;
    public static final float CURSE_OWN = 0.46f;
    /** Peluang tiap kotak 4x4 tile di inti biome terkutuk diisi pohon layu: dasar + tambahan di area "grove" tinggi. Kecilkan kalau kebanyakan. */
    private static final float CURSED_WITHER_BASE = 0.03f;
    private static final float CURSED_WITHER_GROVE = 0.07f;
    /** Tepi utara terkutuk mulai dari kolom ini ke timur; tepi barat terkutuk mulai dari baris ini ke selatan. */
    private static final int NORTH_CURSE_COL = 343;
    private static final int WEST_CURSE_ROW = 470;
    // ------------------------------------------------------------------ parameter biome gurun
    /** Lebar pinggiran pasir yang memudar ke hutan (tile). */
    private static final float DESERT_FADE = 18f;
    /** Pusat & jari-jari gurun (tile). Di tenggara, jauh dari pita terkutuk di tepi dunia dan dari biome es. */
    private static final float DESERT_CX = 715f, DESERT_CY = 800f, DESERT_RX = 165f, DESERT_RY = 195f;
    /** Pasir dianggap "milik gurun" (semua objek memakai jenis gurun) kalau desert() di atas ini. */
    public static final float DESERT_OWN = 0.50f;
    /** Peluang tiap kotak 4x4 tile di dalam gurun diisi masing-masing objek (kaktus bergerombol di area "grove" tinggi). */
    private static final float CACTUS_BASE = 0.050f, CACTUS_GROVE = 0.100f;
    private static final float SANDROCK_P = 0.035f;
    /** Tembok barat lama (di bawah peta lama) berhenti di baris ini; lebih ke selatan itu tepi barat yang terkutuk. */
    public static final int WEST_WALL_END_ROW = WEST_CURSE_ROW - 40;

    private final int[][] core;
    private final int coreCols, coreRows;
    /** isLand() untuk seluruh dunia, dihitung sekali di konstruktor (geometri pantai pakai banyak noise; dipanggil jutaan kali). */
    private final boolean[] land;

    /**
     * @param core tile peta lama [kolom][baris] (sesudah dibereskan, lihat TileM)
     */
    public WorldGen(int[][] core, int coreCols, int coreRows) {
        this.core = core;
        this.coreCols = coreCols;
        this.coreRows = coreRows;
        this.land = new boolean[WORLD_COLS * WORLD_ROWS];
        // Tiap sel murni fungsi dari koordinatnya, jadi baris boleh dihitung paralel (tiap baris menulis sel miliknya sendiri).
        java.util.stream.IntStream.range(0, WORLD_ROWS).parallel().forEach(r -> {
            for (int c = 0; c < WORLD_COLS; c++) land[r * WORLD_COLS + c] = computeLand(c, r);
        });
    }

    public int coreCols() { return coreCols; }
    public int coreRows() { return coreRows; }

    // ================================================================== noise

    static int h2(int x, int y, int s) {
        int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ s * 0x9E3779B1;
        h ^= h >>> 15; h *= 0x85ebca6b;
        h ^= h >>> 13; h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return h;
    }

    /** angka acak 0..1 untuk satu titik kisi */
    static float rnd(int x, int y, int s) {
        return (h2(x, y, s) >>> 8) / 16777216f;
    }

    static float vnoise(float x, float y, int s) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        float u = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f);
        float v = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f);
        float a = rnd(xi, yi, s), b = rnd(xi + 1, yi, s), c = rnd(xi, yi + 1, s), d = rnd(xi + 1, yi + 1, s);
        float top = a + (b - a) * u, bot = c + (d - c) * u;
        return top + (bot - top) * v;
    }

    static float fbm(float x, float y, int s, int oct) {
        float sum = 0f, amp = 0.5f, norm = 0f;
        for (int i = 0; i < oct; i++) {
            sum += amp * vnoise(x, y, s + i * 101);
            norm += amp;
            x = x * 2.03f + 17.1f;
            y = y * 2.03f + 9.7f;
            amp *= 0.5f;
        }
        return sum / norm;
    }

    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }

    static float smooth(float t) { t = clamp01(t); return t * t * (3f - 2f * t); }

    private static float sdRoundBox(float x, float y, float x0, float y0, float x1, float y1, float r) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f;
        float hx = (x1 - x0) * 0.5f - r, hy = (y1 - y0) * 0.5f - r;
        float qx = Math.abs(x - cx) - hx, qy = Math.abs(y - cy) - hy;
        float ox = Math.max(qx, 0f), oy = Math.max(qy, 0f);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0f) - r;
    }

    // ================================================================== biome es

    /**
     * Seberapa bersalju titik (tx, ty): pusat pulau salju putih, tepi pantainya memudar halus.
     * Bentuk biome mengikuti pulau, bukan dua kotak besar yang saling menempel.
     */
    public float ice(float tx, float ty) {
        return smooth((FADE - Math.min(snowIslandDistance(tx, ty), blobDistance(tx, ty, TUNDRAS))) / FADE);
    }

    /** Jarak bertanda ke pantai pulau salju; negatif = daratan, positif = laut. */
    private float snowIslandDistance(float x, float y) {
        // Batas murah: di luar kotak ini jaraknya pasti lebih besar dari fade salju.
        if (x < -90f || x > 126f || y < 200f || y > 420f) return 1000f;
        return organicEllipseDistance(x, y, 18f, 310f, 82f, 94f, S + 61, 9f);
    }

    /** Elips yang garis pantainya digeser noise bertingkat, bukan tepi geometris yang kaku. */
    private float organicEllipseDistance(float x, float y, float cx, float cy,
                                         float rx, float ry, int seed, float warp) {
        float wx = x + warp * (fbm(x * 0.028f, y * 0.028f, seed, 3) - 0.5f) * 2f;
        float wy = y + warp * (fbm(x * 0.028f + 37.7f, y * 0.028f + 11.1f, seed + 1, 3) - 0.5f) * 2f;
        float radial = (float) Math.sqrt(((wx - cx) / rx) * ((wx - cx) / rx)
                                      + ((wy - cy) / ry) * ((wy - cy) / ry)) - 1f;
        float detail = (fbm(x * 0.075f + 53f, y * 0.075f + 23f, seed + 2, 2) - 0.5f) * 0.18f;
        return (radial + detail) * Math.min(rx, ry);
    }

    /**
     * Kedalaman es beku (danau + sungai): > 0 berarti di dalam danau/sungai beku, makin besar makin ke tengah.
     * Cuma bermakna di tengah biome es; di pinggiran dikecilkan supaya danau tidak terpotong tiba-tiba.
     */
    public float depth(float tx, float ty, float iceHere) {
        float lake = fbm(tx * 0.050f + 100f, ty * 0.050f + 100f, S + 11, 4);
        float lakeD = (lake - 0.605f) * 7f;
        float rv = fbm(tx * 0.027f + 300f, ty * 0.027f + 300f, S + 12, 3);
        float riverD = (0.020f - Math.abs(rv - 0.5f)) * 17f;
        float d = Math.max(lakeD, riverD);
        return d - 6f * Math.max(0f, 0.93f - iceHere);
    }

    public float depth(float tx, float ty) {
        return depth(tx, ty, ice(tx, ty));
    }

    // ================================================================== wilayah baru (salju & gurun tambahan)

    /** {cx, cy, rx, ry, seed}: padang salju tambahan di wilayah baru. Tambah baris kalau mau lebih banyak. */
    private static final float[][] TUNDRAS = {
        {1700f,  700f, 300f, 240f, 161f},
        { 500f, 2100f, 280f, 250f, 162f},
        {1900f, 2380f, 260f, 220f, 163f},
    };
    /** {cx, cy, rx, ry, seed}: gurun tambahan di wilayah baru. */
    private static final float[][] NEW_DESERTS = {
        {1500f, 1850f, 340f, 290f, 165f},
        {1950f, 1300f, 240f, 210f, 166f},
    };

    /** Jarak bertanda ke blob terdekat; 1000 kalau jauh dari semuanya (hemat noise). */
    private float blobDistance(float x, float y, float[][] blobs) {
        float best = 1000f;
        for (float[] b : blobs) {
            if (Math.abs(x - b[0]) > b[2] * 1.3f + 60f || Math.abs(y - b[1]) > b[3] * 1.3f + 60f) continue;
            best = Math.min(best, organicEllipseDistance(x, y, b[0], b[1], b[2], b[3], S + (int) b[4], 30f));
        }
        return best;
    }

    // ================================================================== biome gurun

    /**
     * Seberapa gurun titik (tx, ty): 0 = hutan biasa, 1 = tengah gurun pasir. Bentuknya blob organik (bukan elips kaku),
     * tepinya memudar halus. Murni fungsi koordinat, tidak tergantung daratan/laut.
     */
    public float desert(float tx, float ty) {
        float d = blobDistance(tx, ty, NEW_DESERTS);
        if (tx >= 500f && tx <= 960f && ty >= 560f && ty <= 1050f) {          // gurun pertama
            d = Math.min(d, organicEllipseDistance(tx, ty, DESERT_CX, DESERT_CY, DESERT_RX, DESERT_RY, S + 151, 14f));
        }
        if (d >= DESERT_FADE) return 0f;
        return smooth((DESERT_FADE - d) / DESERT_FADE);
    }

    /** true kalau ada sel bukan-daratan (air) dalam jarak catur r tile dari (c, r): dipakai menaruh palem di tepi oasis. */
    private boolean waterWithin(int c, int r, int rad) {
        for (int dy = -rad; dy <= rad; dy += 2) {
            for (int dx = -rad; dx <= rad; dx += 2) {
                if (!isLand(c + dx, r + dy)) return true;
            }
        }
        return false;
    }

    // ================================================================== daratan / laut

    public boolean inCore(int c, int r) {
        return c >= 0 && r >= 0 && c < coreCols && r < coreRows;
    }

    /** true kalau sel (c, r) daratan (bukan air). Dipakai buat memilih tile tepi pantai. */
    public boolean isLand(int c, int r) {
        if (c < 0 || r < 0) return true; // di luar sisi barat/utara tidak terlihat
        if (c >= WORLD_COLS || r >= WORLD_ROWS) return false;
        return land[r * WORLD_COLS + c];
    }

    /** Bentuk daratan sebenarnya (geometri). isLand() cuma membaca hasilnya dari cache. */
    private boolean computeLand(int c, int r) {
        if (inCore(c, r)) {
            if (WaterCollision.isWaterTile(core[c][r])) return false;
            if (r < COAST_RESHAPE_START) return true; // kota, jalan, dan bagian utara tetap utuh
            float x = c + 0.5f, y = r + 0.5f;
            return inMainlandCore(c, r) || snowIslandDistance(x, y) <= 0f || inMinorIsland(x, y);
        }

        float x = c + 0.5f, y = r + 0.5f;
        // Istana Kerajaan: pulau + parit keliling + jembatan (menimpa aturan di bawah)
        if (c >= LAND_COLS) {
            float d = isElectro(c, r)
                    ? organicEllipseDistance(x, y, ELECTRO_CX, ELECTRO_CY, ELECTRO_RX, ELECTRO_RY, S + 201, 55f)
                    : organicEllipseDistance(x, y, ELF_CX, ELF_CY, ELF_RX, ELF_RY, S + 191, 55f);
            return d + (fbm(x * 0.03f, y * 0.03f, S + 192, 3) - 0.5f) * 80f < 0f;
        }
        int castle = RoyalCastle.land(x, y);
        if (castle >= 0) return castle == 1;
        int enemy = EnemyCastle.land(x, y);
        if (enemy >= 0) return enemy == 1;
        // Sungai diproses sebelum biome tepi supaya tetap membelah daratan sampai sisi timur.
        // Pulau-pulau teluk tidak ikut terhapus oleh mulut sungai yang lebar (mereka bagian dari teluk di kirinya).
        if (inCentralRiver(x, y) && !inBayIsland(x, y)) return false;
        // pita biome terkutuk di tepi dunia selalu daratan, sampai jurang di ujungnya
        float coast = (x > 650f && y > 650f && x < 1650f && y < 2000f) ? 1000f : edgeDistance(x, y);
        if (coast <= 0f) return false;                 // samudra di luar garis pantai
        if (coast < CURSE_RIM + CURSE_WARP) return true;

        if (c >= coreCols && r < NORTH_COAST_ROW) return false;
        if (inLake(x, y)) return false;
        return inMainlandExtension(c, r) || inEastLand(c, r) || inSouthLand(c, r)
                || snowIslandDistance(x, y) <= 0f
                || inGreenIsland(x, y) || inMinorIsland(x, y) || inBayIsland(x, y);
    }

    /** Garis tengah sungai dibuat dari beberapa gelombang dan noise, bukan garis lurus. */
    private float centralRiverY(float x) {
        float broad = (fbm(x * 0.010f + 19f, 6.4f, S + 171, 3) - 0.5f) * 44f;
        float bends = 18f * (float) Math.sin(x * 0.015f + 0.8f)
                    + 10f * (float) Math.sin(x * 0.037f + 2.2f);
        return 430f + broad + bends;
    }

    /** Jalur sungai menyatu dengan teluk tengah lalu memotong daratan timur sampai tepi dunia. */
    private boolean inCentralRiver(float x, float y) {
        if (x < CENTRAL_RIVER_START_X || y < 120f || y > 760f) return false;
        return Math.abs(y - centralRiverY(x)) <= centralRiverHalfWidth(x);
    }

    /**
     * Setengah lebar sungai di kolom x (tile). Dari kolom awal sampai pantai timur teluk lebarnya tetap selebar teluk,
     * lalu menyempit pelan-pelan dengan kurva mulus (landai di kedua ujung, tidak ada leher mendadak) sampai ujung timur.
     * Gelombang kecil ikut mengecil di dekat mulut supaya tepi sungai nyambung halus dengan pantai teluk.
     */
    private float centralRiverHalfWidth(float x) {
        float t = clamp01((x - CENTRAL_RIVER_MOUTH_X) / (OLD_COLS - CENTRAL_RIVER_MOUTH_X));
        float k = smooth(t);
        float half = CENTRAL_RIVER_MOUTH_HALF + (CENTRAL_RIVER_END_HALF - CENTRAL_RIVER_MOUTH_HALF) * k;
        float wobble = 3.5f * (float) Math.sin(x * 0.026f + 0.7f) + 1.5f * (float) Math.sin(x * 0.061f + 1.9f);
        return half + wobble * k;
    }

    /**
     * Daratan utama bagian utara sungai. Dipakai agar Guardian hanya spawn dan patroli di daratan atas,
     * bukan pulau kecil atau daratan selatan.
     */
    public boolean isUpperMainland(int c, int r) {
        if (c >= LAND_COLS || !isLand(c, r) || isVoid(c, r)) return false;
        float x = c + 0.5f, y = r + 0.5f;
        if (y >= centralRiverY(x)) return false;
        if (inCore(c, r)) return r < COAST_RESHAPE_START || inMainlandCore(c, r);
        return inMainlandExtension(c, r) || inEastLand(c, r);
    }

    /**
     * Daratan di seberang sungai (selatan): benua selatan dan daratan timur di bawah garis tengah sungai. Dipakai untuk
     * spawn dan patroli Guardian merah (tentara musuh), supaya mereka nggak turun ke sungai atau ke pulau teluk.
     */
    public boolean isLowerMainland(int c, int r) {
        if (c >= LAND_COLS || !isLand(c, r) || isVoid(c, r) || inCore(c, r)) return false;
        float x = c + 0.5f, y = r + 0.5f;
        if (y <= centralRiverY(x)) return false;
        return inEastLand(c, r) || inSouthLand(c, r);
    }

    /** Garis pantai utama: beberapa teluk besar dan tanjung, lalu dipecah lagi oleh noise 2D. */
    private float mainlandSouthEdge(float x) {
        float broad = (fbm(x * 0.022f + 4f, 12.3f, S + 41, 3) - 0.5f) * 34f;
        float detail = (vnoise(x * 0.075f + 9f, 3.1f, S + 42) - 0.5f) * 14f;
        float waves = 9f * (float) Math.sin(x * 0.035f) + 5f * (float) Math.sin(x * 0.091f + 1.2f);
        float bayWest = 28f * (float) Math.exp(-Math.pow((x - 82f) / 25f, 2));
        float bayCenter = 22f * (float) Math.exp(-Math.pow((x - 166f) / 22f, 2));
        float peninsula = 14f * (float) Math.exp(-Math.pow((x - 215f) / 18f, 2));
        return 164f + 0.43f * x + waves + broad + detail - bayWest - bayCenter + peninsula;
    }

    /** Gerigi pantai skala menengah-kecil agar garis pantai tidak tampak seperti satu garis lurus. */
    private float mainlandCoastWarp(float x, float y) {
        float broad = (fbm(x * 0.038f + 2f, y * 0.026f + 7f, S + 45, 3) - 0.5f) * 18f;
        float detail = (vnoise(x * 0.11f + 3f, y * 0.09f + 5f, S + 46) - 0.5f) * 5f;
        return broad + detail;
    }

    private boolean inMainlandCore(int c, int r) {
        return r < mainlandSouthEdge(c) + mainlandCoastWarp(c, r);
    }

    /**
     * Sambungan daratan utama ke timur. Dulu berhenti di pantai timur (kolom sekitar 286); sekarang terus sampai ke tepi
     * dunia, di mana biome terkutuk mengambil alih. Pantai selatannya melanjutkan garis pantai peta lama.
     */
    private boolean inMainlandExtension(int c, int r) {
        float x = c - (coreCols - 1f);
        float south = mainlandSouthEdge(coreCols - 1f)
                    + 0.10f * x
                    + 7f * (float) Math.sin(x * 0.035f)
                    + mainlandCoastWarp(c, r);
        return r < south;
    }

    /** Pantai barat daratan timur (sisi timur teluk tengah), sebagai fungsi baris. */
    private float eastShore(float r) {
        return 478f + 26f * (float) Math.sin(r * 0.019f + 1.1f)
                + (fbm(r * 0.016f + 6f, 3.3f, S + 101, 3) - 0.5f) * 80f
                + 9f * (float) Math.sin(r * 0.071f);
    }

    /** Pantai utara daratan selatan (sisi selatan teluk tengah), sebagai fungsi kolom. */
    private float southShore(float c) {
        return 566f + 24f * (float) Math.sin(c * 0.016f + 0.4f)
                + (fbm(c * 0.015f + 11f, 8.1f, S + 102, 3) - 0.5f) * 90f
                + 7f * (float) Math.sin(c * 0.067f + 2f);
    }

    /** Daratan timur: lajur lebar dari daratan utama ke selatan, di timur teluk tengah. */
    private boolean inEastLand(int c, int r) {
        if (r < 150) return false;
        return c >= eastShore(r) + mainlandCoastWarp(c, r) * 0.6f;
    }

    /** Daratan selatan: benua luas di selatan teluk tengah, menyambung ke daratan timur. */
    private boolean inSouthLand(int c, int r) {
        if (r < 440) return false;
        return r >= southShore(c) + mainlandCoastWarp(c, r) * 0.6f;
    }

    /** {cx, cy, rx, ry, warp, seed}: pulau-pulau baru di teluk tengah (selain pulau hijau dan pulau kecil yang lama). */
    private static final float[][] BAY_ISLANDS = {
        {330f, 440f, 52f, 36f, 8f, 91f},
        {150f, 478f, 34f, 20f, 6f, 92f},
        {420f, 352f, 30f, 24f, 6f, 93f},
        { 92f, 508f, 24f, 15f, 5f, 94f},
        {255f, 503f, 30f, 17f, 5f, 95f},
        {436f, 478f, 22f, 20f, 5f, 96f},
        {362f, 338f, 16f, 12f, 4f, 97f},
    };

    private boolean inBayIsland(float x, float y) {
        for (float[] i : BAY_ISLANDS) {
            if (Math.abs(x - i[0]) > i[2] * 1.5f + 14f || Math.abs(y - i[1]) > i[3] * 1.5f + 14f) continue;
            if (organicEllipseDistance(x, y, i[0], i[1], i[2], i[3], S + (int) i[5], i[4]) < 0f) return true;
        }
        return false;
    }

    /** {cx, cy, rx, ry, warp, seed}: danau air tawar di daratan baru (jauh dari pita terkutuk dan biome es). */
    private static final float[][] LAKES = {
        {330f, 170f, 26f, 16f, 4f, 111f},
        {420f, 232f, 20f, 20f, 4f, 112f},
        {505f, 378f, 24f, 28f, 4f, 113f},
        {498f, 468f, 20f, 24f, 4f, 114f},
        {110f, 690f, 28f, 16f, 4f, 115f},
        {292f, 652f, 24f, 20f, 4f, 116f},
        {204f, 738f, 26f, 13f, 4f, 117f},
        {420f, 690f, 30f, 20f, 4f, 118f},
        {528f, 640f, 16f, 14f, 3f, 119f},
        // oasis di dalam gurun
        {690f, 770f, 24f, 15f, 4f, 121f},
        {800f, 880f, 18f, 12f, 3f, 122f},
        {635f, 890f, 14f, 10f, 3f, 123f},
    };

    private boolean inLake(float x, float y) {
        for (float[] l : LAKES) {
            if (Math.abs(x - l[0]) > l[2] * 1.5f + 10f || Math.abs(y - l[1]) > l[3] * 1.5f + 10f) continue;
            if (organicEllipseDistance(x, y, l[0], l[1], l[2], l[3], S + (int) l[5], l[4]) < 0f) return true;
        }
        return inNewLake(x, y);
    }

    private static final int LAKE_CELL = 150;

    /** Danau acak (tapi tetap, dari SEED) di wilayah baru: paling banyak satu per kotak LAKE_CELL tile. */
    private boolean inNewLake(float x, float y) {
        int gx = (int) x / LAKE_CELL, gy = (int) y / LAKE_CELL;
        if (gx * LAKE_CELL < OLD_COLS && gy * LAKE_CELL < OLD_ROWS) return false;   // area lama tidak disentuh
        if (rnd(gx, gy, S + 181) > 0.65f) return false;
        float size = rnd(gx, gy, S + 184);
        float rx = 8f + size * size * 28f, ry = rx * (0.55f + rnd(gx, gy, S + 185) * 0.5f);
        float m = rx * 1.5f + 8f;                                                    // supaya tidak terpotong batas kotak
        float cx = gx * LAKE_CELL + m + rnd(gx, gy, S + 182) * (LAKE_CELL - 2f * m);
        float cy = gy * LAKE_CELL + m + rnd(gx, gy, S + 183) * (LAKE_CELL - 2f * m);
        if (Math.abs(x - cx) > rx * 1.5f + 8f || Math.abs(y - cy) > ry * 1.5f + 8f) return false;
        return organicEllipseDistance(x, y, cx, cy, rx, ry, S + 186 + gx * 31 + gy, 4f) < 0f;
    }

    // ================================================================== biome terkutuk

    /**
     * Jarak (tile) dari titik ke tepi dunia "terkutuk" terdekat. Tepi terkutuk: timur, selatan, utara di timur peta lama,
     * dan barat di selatan teluk. Tepi barat / utara peta lama sengaja tidak termasuk (itu laut dan tembok buatan tangan,
     * tetap utuh). Memakai "soft minimum" supaya pojok-pojoknya membulat, bukan siku tajam.
     */
    public float edgeDistance(float tx, float ty) {
        // jarak bertanda ke garis pantai benua: positif = darat. Sisi barat hanya di selatan teluk, utara hanya di timur peta lama.
        double dE = 2140.0 - tx;
        double dS = 2520.0 - ty;
        double dN = ty - 180.0 + 700.0 * (1.0 - smooth((tx - 420f) / 260f));
        double dW = tx - 230.0 + 700.0 * (1.0 - smooth((ty - 560f) / 260f));
        final double k = 240.0;   // makin besar, pojok benua makin bulat
        double d = -k * Math.log(Math.exp(-dE / k) + Math.exp(-dS / k) + Math.exp(-dN / k) + Math.exp(-dW / k));
        // noise bertingkat: teluk & tanjung besar, lekuk sedang, gerigi kecil
        float big = fbm(tx * 0.0042f + 31f, ty * 0.0042f + 77f, S + 201, 3) - 0.5f;
        float mid = fbm(tx * 0.022f + 5f, ty * 0.022f + 13f, S + 202, 3) - 0.5f;
        float fine = vnoise(tx * 0.11f, ty * 0.11f, S + 203) - 0.5f;
        // istana kerajaan: daratan di sekelilingnya dipertahankan, jauh dari pantai dan kutukan
        float castle = (float) (200.0 * (1.8 - Math.hypot((tx - 700f) / 90.0, (ty - 150f) / 90.0)));
        float base = Math.max(Math.max((float) d + big * 720f, castle), Village.coastBump(tx, ty));
        return base + mid * 190f + fine * 9f;
    }

    /**
     * Seberapa terkutuk titik (tx, ty): 0 = hutan biasa, 1 = tengah biome terkutuk. Berupa pita selebar sekitar 85 tile di
     * sepanjang tepi dunia, batasnya digeser noise supaya tidak lurus, dan memudar halus ke dalam.
     */
    public float curse(float tx, float ty) {
        if (tx >= LAND_COLS) return 0f;
        // jauh dari semua pantai: jelas 0 (hemat noise)
        if (tx > 650f && ty > 650f && tx < 1650f && ty < 2000f) return 0f;
        float d = edgeDistance(tx, ty);
        float warp = (fbm(tx * 0.018f + 70f, ty * 0.018f + 40f, S + 91, 3) - 0.5f) * 2f * CURSE_WARP;
        return smooth((CURSE_RIM + warp - d) / CURSE_FADE);
    }

    /**
     * true kalau sel (c, r) adalah jurang di ujung dunia: pita {@link #VOID_W} tile paling luar di tepi terkutuk,
     * hanya di sel yang daratan (di laut tetap laut).
     */
    public boolean isVoid(int c, int r) {
        return false;   // ujung dunia sekarang berupa samudra, bukan jurang
    }

    /** Jurang sebagai rectangle collision (piksel dunia): sel jurang digabung per baris, lalu antar baris yang sama. */
    public java.util.List<java.awt.Rectangle> voidBlockers(int tileSize) {
        java.util.List<java.awt.Rectangle> out = new ArrayList<>();
        java.util.List<int[]> open = new ArrayList<>();      // {c0, c1, row0, rows} yang masih bisa dilebarkan ke bawah
        for (int r = 0; r <= WORLD_ROWS; r++) {
            java.util.List<int[]> now = new ArrayList<>();
            int c = 0;
            while (r < WORLD_ROWS && c < WORLD_COLS) {
                if (!isVoid(c, r)) { c++; continue; }
                int c1 = c;
                while (c1 < WORLD_COLS && isVoid(c1, r)) c1++;
                now.add(new int[] {c, c1, r, 1});
                c = c1;
            }
            java.util.List<int[]> next = new ArrayList<>();
            for (int[] o : open) {
                int[] same = null;
                for (int[] n : now) if (n[0] == o[0] && n[1] == o[1] && n[3] == 1 && n[2] == r) { same = n; break; }
                if (same != null) { o[3]++; next.add(o); now.remove(same); }
                else out.add(new java.awt.Rectangle(o[0] * tileSize, o[2] * tileSize, (o[1] - o[0]) * tileSize, o[3] * tileSize));
            }
            next.addAll(now);
            open = next;
        }
        return out;
    }

    /** Pulau hijau tenggara: dua massa tanah yang menyatu, dengan satu ceruk laut di sisi barat. */
    private boolean inGreenIsland(float x, float y) {
        if (x < 220f || x > 350f || y < 260f || y > 400f) return false;
        float lobeA = organicEllipseDistance(x, y, 285f, 330f, 43f, 56f, S + 71, 7f);
        float lobeB = organicEllipseDistance(x, y, 306f, 350f, 26f, 33f, S + 72, 5f);
        boolean westCove = organicEllipseDistance(x, y, 250f, 315f, 13f, 26f, S + 73, 3f) < 0f;
        return Math.min(lobeA, lobeB) < 0f && !westCove;
    }

    /** Pulau-pulau kecil di teluk: sengaja mungil, lebih cocok menjadi landmark daripada hutan baru. */
    private boolean inMinorIsland(float x, float y) {
        boolean first = Math.abs(x - 143f) < 15f && Math.abs(y - 303f) < 14f;
        boolean second = Math.abs(x - 203f) < 17f && Math.abs(y - 388f) < 14f;
        boolean third = Math.abs(x - 230f) < 17f && Math.abs(y - 292f) < 22f;
        if (!first && !second && !third) return false;
        return organicEllipseDistance(x, y, 143f, 303f, 10f, 9f, S + 81, 3f) < 0f
            || organicEllipseDistance(x, y, 203f, 388f, 12f, 9f, S + 82, 3f) < 0f
            || organicEllipseDistance(x, y, 230f, 292f, 12f, 17f, S + 83, 4f) < 0f;
    }

    /** Tile dasar sel (c, r): peta lama kalau di dalam core, selain itu hasil generator. */
    /** Dataran biasa: daratan yang bukan salju, gurun, biome terkutuk, atau wilayah kastil. */
    public boolean isPlains(int c, int r) {
        if (c < 0 || r < 0 || c >= LAND_COLS || !isLand(c, r) || isVoid(c, r)) return false;
        float x = c + 0.5f, y = r + 0.5f;
        return ice(x, y) < FROST_ICE && desert(x, y) < 0.1f && curse(x, y) < CURSE_WITHER
                && RoyalCastle.land(x, y) < 0 && EnemyCastle.land(x, y) < 0;
    }

    public int baseTile(int c, int r) {
        return inCore(c, r) ? core[c][r] : groundTile(c, r);
    }

    /** Tile yang boleh ditutupi salju (rumput biasa). Jalan, air, rumah, dll tidak ikut tertutup. */
    public static boolean isGrassLike(int t) {
        return t == 0 || t == 4 || t == 6 || t == 10 || t == 62 || t == 67 || t == 68 || (t >= 76 && t <= 78);
    }

    /** true kalau sel ini bagian dari laut pembatas (area baru saja). */
    public boolean isSea(int c, int r) {
        return !inCore(c, r) && !isLand(c, r);
    }

    /** Tile dasar sel di luar peta lama: rumput (varian acak) atau air + tepi pantainya. */
    public int groundTile(int c, int r) {
        if (c >= WORLD_COLS || r >= WORLD_ROWS) return 2;
        if (isLand(c, r)) {
            if (isVoid(c, r)) return TILE_VOID;
            int castle = RoyalCastle.ground(c, r);
            return castle >= 0 ? castle : GRASS[(h2(c, r, 7) >>> 4) % 3];
        }
        return waterTile(c, r);
    }

    private int waterTile(int c, int r) {
        boolean n = isLand(c, r - 1), s = isLand(c, r + 1), w = isLand(c - 1, r), e = isLand(c + 1, r);
        int cnt = (n ? 1 : 0) + (s ? 1 : 0) + (w ? 1 : 0) + (e ? 1 : 0);
        int t;
        if (cnt == 0) {
            if (isLand(c + 1, r - 1)) t = 16;
            else if (isLand(c - 1, r - 1)) t = 20;
            else if (isLand(c - 1, r + 1)) t = 22;
            else if (isLand(c + 1, r + 1)) t = 23;
            else t = (((h2(c, r, 9) >>> 5) % 100) < 6) ? 1 : 2;
        } else if (cnt == 1) {
            t = n ? 18 : (s ? 17 : (w ? 21 : 14));
        } else if (cnt == 2 && n && e) t = 15;
        else if (cnt == 2 && n && w) t = 19;
        else if (cnt == 2 && s && e) t = 57;
        else if (cnt == 2 && s && w) t = 59;
        else t = n ? 18 : (s ? 17 : (w ? 21 : 14));     // kombinasi yang tidak ada tile-nya: ambil satu sisi
        return coldShore(c, r, t);
    }

    /** Di biome es, tepi pantai memakai tile versi salju (darat di tepinya putih, bukan hijau). */
    private int coldShore(int c, int r, int t) {
        if (t == 1 || t == 2) return t;
        if (ice(c + 0.5f, r + 0.5f) <= 0.5f) return t;
        for (int i = 0; i < SHORE_BASE.length; i++) if (SHORE_BASE[i] == t) return SNOW_SHORE_FIRST + i;
        return t;
    }

    /** Tile semantik sel (c, r) untuk minimap: rumput / air / salju / es. Tidak tergantung chunk sudah dimuat atau belum. */
    public int surfaceTile(int c, int r) {
        int base = inCore(c, r) ? core[c][r] : groundTile(c, r);
        if (WaterCollision.isWaterTile(base) || base >= SNOW_SHORE_FIRST) return base;
        boolean grassLike = isGrassLike(base);
        if (!grassLike) return base;
        if (c >= LAND_COLS) return isElectro(c, r) ? TILE_ELECTRO : TILE_ELF;
        if (curse(c + 0.5f, r + 0.5f) > 0.5f) return TILE_CURSED;
        if (desert(c + 0.5f, r + 0.5f) > 0.5f) return TILE_SAND;
        float i = ice(c + 0.5f, r + 0.5f);
        if (i > 0.5f) return depth(c + 0.5f, r + 0.5f, i) > 0f && i > 0.82f ? TILE_ICE : TILE_SNOW;
        return (base == 67 || base == 68) ? GRASS[(h2(c, r, 7) >>> 4) % 3] : base;
    }

    // ================================================================== sebaran objek

    private static final int SLOT = 4;   // satu objek paling banyak per kotak 4 x 4 tile

    /**
     * Objek di satu chunk (kolom col0.., baris row0.., ukuran size tile).
     * Kotak-kotak 4x4 tile dibagi global (bukan per chunk), jadi hasilnya sama di mana pun batas chunk-nya.
     */
    public List<Spawn> populate(int col0, int row0, int size, int tileSize) {
        List<Spawn> out = new ArrayList<>();
        int sx0 = Math.floorDiv(col0, SLOT), sy0 = Math.floorDiv(row0, SLOT);
        int sx1 = Math.floorDiv(col0 + size - 1, SLOT), sy1 = Math.floorDiv(row0 + size - 1, SLOT);
        for (int sy = sy0; sy <= sy1; sy++) {
            for (int sx = sx0; sx <= sx1; sx++) {
                float fx = (sx * SLOT + 0.5f + rnd(sx, sy, S + 21) * (SLOT - 1f));
                float fy = (sy * SLOT + 0.5f + rnd(sx, sy, S + 22) * (SLOT - 1f));
                int c = (int) fx, r = (int) fy;
                if (c < col0 || c >= col0 + size || r < row0 || r >= row0 + size) continue;   // dimiliki chunk tetangga
                placeSlot(out, sx, sy, fx, fy, c, r, tileSize);
            }
        }
        // kuil gurun: kosongkan lahan di sekelilingnya, gambarnya ikut chunk yang memuat titik tengahnya
        final int tl = (TEMPLE_COL - TEMPLE_CLEAR) * tileSize, tt = (TEMPLE_ROW - TEMPLE_CLEAR) * tileSize;
        final int tr = (TEMPLE_COL + TEMPLE_COLS + TEMPLE_CLEAR) * tileSize, tb = (TEMPLE_ROW + TEMPLE_ROWS + TEMPLE_CLEAR) * tileSize;
        out.removeIf(s -> s.x < tr && s.x + s.w > tl && s.y < tb && s.y + s.h > tt);
        int mc = TEMPLE_COL + TEMPLE_COLS / 2, mr = TEMPLE_ROW + TEMPLE_ROWS / 2;
        if (mc >= col0 && mc < col0 + size && mr >= row0 && mr < row0 + size) {
            out.add(new Spawn(K_TEMPLE, TEMPLE_COL * tileSize, TEMPLE_ROW * tileSize, TEMPLE_COLS * tileSize, TEMPLE_ROWS * tileSize, 0, 0));
        }
        // Istana Kerajaan: bersihkan pohon di pulau & jalan utama, lalu taruh bangunan-bangunannya
        RoyalCastle.populate(out, col0, row0, size, tileSize);
        EnemyCastle.populate(out, col0, row0, size, tileSize);
        // desa-desa tim baik: buang pohon di area desa, lalu taruh rumah, ladang, dll.
        Village.populate(this, out, col0, row0, size, tileSize);
        return out;
    }

    private boolean buildableLand(int c, int r) {
        if (c < 3 || r < 3) return false;
        // jangan menaruh objek di dekat jurang (dan di luar dunia)
        for (int d = -1; d <= 1; d++) {
            if (isVoid(c + 3 * d, r) || isVoid(c, r + 3 * d) || isVoid(c + 3 * d, r + 3 * d) || isVoid(c + 3 * d, r - 3 * d)) return false;
        }
        if (c >= WORLD_COLS - VOID_W - 2 || r >= WORLD_ROWS - VOID_W - 2) return false;
        if (c >= coreCols && r < NORTH_COAST_ROW + 2 && curse(c + 0.5f, r + 0.5f) <= CURSE_LAND) return false;
        // sel di sekitar harus darat (jangan numpuk di pinggir laut)
        return isLand(c, r) && isLand(c - 1, r) && isLand(c + 1, r) && isLand(c, r - 1) && isLand(c, r + 1);
    }

    /** Hutan elf: pohon rapat, jamur & bunga bercahaya. Bagian tengah dibiarkan lapang. */
    private void placeElf(List<Spawn> out, int sx, int sy, float fx, float fy, int ts) {
        if (Math.hypot(fx - ELF_CX, fy - ELF_CY) < 14) return;
        float roll = rnd(sx, sy, S + 193), size = rnd(sx, sy, S + 194);
        int px = (int) (fx * ts), py = (int) (fy * ts), v = (int) (rnd(sx, sy, S + 195) * 3f);
        if (roll < 0.50f) {
            int w = 180 + (int) (size * 80);
            out.add(new Spawn(K_OAK, px - w / 2, py - w + 40, w, w, 500, 0));
        } else if (roll < 0.66f) {
            int w = 64 + (int) (size * 40);
            out.add(new Spawn(K_EGLOW, px - w, py - w / 2 - 12, w * 2, w, 0, 0));
            out.add(new Spawn(K_EMUSH, px - w / 2, py - w, w, w, 0, v));
        } else if (roll < 0.88f) {
            out.add(new Spawn(K_EFLOWER, px - 32, py - 32, 64, 64, 0, v));
        }
    }

    /** Electro Island: kristal & batu bermuatan, urat listrik di tanah. Bagian tengah dibiarkan lapang. */
    private void placeElectro(List<Spawn> out, int sx, int sy, float fx, float fy, int ts) {
        if (Math.hypot(fx - ELECTRO_CX, fy - ELECTRO_CY) < 14) return;
        float roll = rnd(sx, sy, S + 203), size = rnd(sx, sy, S + 204);
        int px = (int) (fx * ts), py = (int) (fy * ts), v = (int) (rnd(sx, sy, S + 205) * 3f);
        if (roll < 0.03f) {                       // sengaja jarang: kristal ~3%, batu ~2.5%, tunas ~5%
            int w = 132 + (int) (size * 24);
            out.add(new Spawn(K_ZGLOW, px - w, py - w / 2 - 8, w * 2, w, 0, 0));
            out.add(new Spawn(K_ZCRYSTAL, px - w / 2, py - w + 20, w, w, 900, v));
        } else if (roll < 0.055f) {
            int w = 108 + (int) (size * 24);
            out.add(new Spawn(K_ZROCK, px - w / 2, py - w + 20, w, w, 900, v));
        } else if (roll < 0.105f) {
            out.add(new Spawn(K_ZSPARK, px - 30, py - 30, 60, 60, 0, v));
        }
    }

    private void placeSlot(List<Spawn> out, int sx, int sy, float fx, float fy, int c, int r, int ts) {
        if (!buildableLand(c, r)) return;
        if (c >= LAND_COLS) {
            if (isElectro(c, r)) placeElectro(out, sx, sy, fx, fy, ts);
            else placeElf(out, sx, sy, fx, fy, ts);
            return;
        }
        float ice = ice(fx, fy);
        if (inCore(c, r)) {
            // peta lama: di luar area es objeknya milik peta lama; di dalam area es, jalan tanah / jembatan dll dibiarkan
            if (ice <= OWN_ICE) return;
            int t = core[c][r];
            if (!isGrassLike(t) || t == 62) return;
        }
        float dep = depth(fx, fy, ice);
        if (ice > 0.82f && dep > -0.35f) return;            // jangan di atas / dekat danau & sungai beku

        float roll = rnd(sx, sy, S + 23);
        float roll2 = rnd(sx, sy, S + 24);
        float roll3 = rnd(sx, sy, S + 25);
        int px = (int) (fx * ts), py = (int) (fy * ts);

        float grove = fbm(fx * 0.06f, fy * 0.06f, S + 31, 3);

        // ---- biome terkutuk: bagian dalamnya cuma tanah, tanpa kristal / nisan / duri. Satu-satunya objek di sini
        // pohon layu beranimasi idle (sama dengan yang di pinggiran), disebar JARANG: kebanyakan sendirian,
        // sesekali agak bergerombol di tempat yang "grove"-nya tinggi.
        float cs = curse(fx, fy);
        if (cs > CURSE_OWN) {
            float p = CURSED_WITHER_BASE + CURSED_WITHER_GROVE * smoothstep(0.56f, 0.72f, grove);
            if (roll < p) {
                int w = 170 + (int) (roll2 * 30);
                out.add(new Spawn(K_WITHER, px - w / 2, py - w + 40, w, w, roll3 < 0.2f ? 800 : 500, 0));
            }
            return;
        }

        // ---- biome gurun: kaktus, batu pasir, semak kering, bukit pasir, tengkorak; palem di tepi oasis
        float ds = desert(fx, fy);
        if (ds > DESERT_OWN) {
            placeDesert(out, sx, sy, c, r, px, py, roll, roll2, roll3, grove);
            return;
        }

        // ---- kristal: bergerombol di "ladang kristal" (cuma di tengah biome es)
        if (ice > 0.9f) {
            float cf = fbm(fx * 0.035f + 55f, fy * 0.035f + 55f, S + 32, 3);
            if (cf > 0.60f && roll < 0.38f) {
                int n = 1 + (int) (roll2 * 3.2f);                    // 1..4 kristal
                for (int i = 0; i < n; i++) {
                    float a = (float) (i * 2.4 + roll3 * 6.0);
                    int w = 78 + (int) (rnd(sx + i, sy, S + 33) * 52);
                    int cx = px + (int) (Math.cos(a) * (i == 0 ? 0 : 54));
                    int cy = py + (int) (Math.sin(a) * (i == 0 ? 0 : 36));
                    int v = (int) (rnd(sx, sy + i, S + 34) * 3f);
                    out.add(new Spawn(K_GLOW, cx - 60, cy - 36, 160, 110, 0, 0));
                    out.add(new Spawn(K_CRYSTAL, cx - w / 2, cy - w + 20, w, (int) (w * 1.25f), 500, 0));
                }
                return;
            }
        }

        // ---- batu
        float rockP = 0.028f + 0.060f * smoothstep(0.58f, 0.74f, fbm(fx * 0.05f + 9f, fy * 0.05f + 9f, S + 35, 2));
        if (roll < rockP) {
            int w = 92 + (int) (roll2 * 46);
            if (ice > 0.45f) out.add(new Spawn(K_ICE_ROCK, px - w / 2, py - (int) (w * 0.85f) / 2, w, (int) (w * 0.846f), 900, (int) (roll3 * 3f)));
            else out.add(new Spawn(K_ROCK, px - 60, py - 60, 120, 120, 800, 0));
            return;
        }

        // ---- pohon: rapat di rimba, jarang di padang; di es lebih jarang lagi (tundra luas)
        float forestP = 0.15f + 0.50f * smoothstep(0.40f, 0.64f, grove);
        float iceP = 0.13f + 0.50f * smoothstep(0.46f, 0.68f, grove);
        float treeP = forestP + (iceP - forestP) * smooth((ice - 0.25f) / 0.5f);
        treeP *= 1f - 0.85f * smooth(ds / DESERT_OWN);       // pinggiran gurun: hutan menjarang
        if (roll < rockP + treeP) {
            int w = 170 + (int) (roll2 * 30);
            int hp = roll3 < 0.2f ? 800 : 500;
            if (ice < 0.12f) {
                // pinggiran biome terkutuk: makin ke dalam makin banyak pohon yang layu
                boolean wither = cs > CURSE_WITHER && rnd(sx, sy, S + 139) < smooth((cs - CURSE_WITHER) / 0.30f);
                out.add(new Spawn(wither ? K_WITHER : K_OAK, px - w / 2, py - w + 40, w, w, hp, 0));
            } else if (ice < 0.55f) {
                float pFrost = smooth((ice - 0.12f) / 0.30f);
                float k = rnd(sx, sy, S + 26);
                if (ice > 0.30f && k < 0.30f * smooth((ice - 0.30f) / 0.25f)) addPine(out, px, py, roll2, roll3);
                else if (k < 0.30f + 0.70f * pFrost) out.add(new Spawn(K_OAK_FROST, px - w / 2, py - w + 40, w, w, hp, 0));
                else out.add(new Spawn(K_OAK, px - w / 2, py - w + 40, w, w, hp, 0));
            } else {
                float k = rnd(sx, sy, S + 27);
                float nearLake = ice > 0.8f && dep > -1.2f ? 0.18f : 0f;
                if (k < 0.12f + nearLake) {
                    int dw = 140 + (int) (roll2 * 40);
                    int dh = (int) (dw * 1.238f);
                    out.add(new Spawn(K_DEAD, px - dw / 2, py - dh + 38, dw, dh, 400, (int) (roll3 * 2f)));
                } else if (k < 0.20f + nearLake && ice < 0.75f) {
                    out.add(new Spawn(K_OAK_FROST, px - w / 2, py - w + 40, w, w, hp, 0));
                } else addPine(out, px, py, roll2, roll3);
            }
            return;
        }

        // ---- semak (hiasan, tanpa collision)
        float bushP = (0.10f + 0.12f * smooth((ice - 0.4f) / 0.4f)) * (1f - smooth(ds / DESERT_OWN));
        if (roll < rockP + treeP + bushP) {
            int w = 82 + (int) (roll2 * 26);
            // pinggiran biome terkutuk: tempat yang tadinya semak duri sekarang dikosongkan
            if (cs > CURSE_WITHER && rnd(sx, sy, S + 140) < smooth((cs - CURSE_WITHER) / 0.25f)) return;
            out.add(new Spawn(ice > 0.4f ? K_BUSH_SNOW : K_BUSH, px - w / 2, py - w / 2, w, w, 0, 0));
            return;
        }

        // ---- hiasan tanah di biome es: gundukan salju, kerikil, pecahan es, rumput kering
        if (ice > 0.45f) {
            float dRoll = rnd(sx, sy, S + 28);
            if (dRoll < 0.34f * smooth((ice - 0.45f) / 0.25f)) {
                float pick = rnd(sx, sy, S + 29);
                int v = (int) (roll3 * 2f) & 1;
                if (pick < 0.38f) { int w = 96 + (int) (roll2 * 50); out.add(new Spawn(K_DRIFT, px - w / 2, py - w / 4, w, (int) (w * 0.5f), 0, v)); }
                else if (pick < 0.62f) { int w = 46 + (int) (roll2 * 22); out.add(new Spawn(K_PEBBLE, px - w / 2, py - (int) (w * 0.65f) / 2, w, (int) (w * 0.65f), 0, v)); }
                else if (pick < 0.80f) { int w = 44 + (int) (roll2 * 26); out.add(new Spawn(K_SHARD, px - w / 2, py - (int) (w * 1.22f) + 12, w, (int) (w * 1.22f), 0, v)); }
                else { int w = 48 + (int) (roll2 * 24); out.add(new Spawn(K_TUFT, px - w / 2, py - (int) (w * 0.94f) + 10, w, (int) (w * 0.94f), 0, v)); }
            }
        }
    }

    /** Isi satu kotak 4x4 tile di dalam gurun. */
    private void placeDesert(List<Spawn> out, int sx, int sy, int c, int r, int px, int py,
                             float roll, float roll2, float roll3, float grove) {
        int v = (int) (roll3 * 3f);
        // tepi oasis: palem (pohon tebang) dan rumput hijau yang dibiarkan oleh DesertGround
        if (waterWithin(c, r, 7)) {
            if (roll < 0.34f) {
                int w = 150 + (int) (roll2 * 40);
                int h = (int) (w * 1.273f);
                out.add(new Spawn(K_PALM, px - w / 2, py - h + 34, w, h, 600, v & 1));
            } else if (roll < 0.52f) {
                int w = 82 + (int) (roll2 * 26);
                out.add(new Spawn(K_BUSH, px - w / 2, py - w / 2, w, w, 0, 0));
            }
            return;
        }
        float cactusP = CACTUS_BASE + CACTUS_GROVE * smoothstep(0.52f, 0.70f, grove);
        if (roll < cactusP) {
            int w = 84 + (int) (roll2 * 22);
            int h = (int) (w * (v == 2 ? 1.05f : 1.43f));
            out.add(new Spawn(K_CACTUS, px - w / 2, py - h + 22, w, h, 400, v));
            return;
        }
        float p = cactusP;
        float rockP = SANDROCK_P + 0.035f * smoothstep(0.55f, 0.72f, fbm(c * 0.05f + 9f, r * 0.05f + 9f, S + 36, 2));
        if (roll < p + rockP) {
            int w = 92 + (int) (roll2 * 46);
            out.add(new Spawn(K_SANDROCK, px - w / 2, py - (int) (w * 0.85f) / 2, w, (int) (w * 0.875f), 900, v));
            return;
        }
        p += rockP;
        if (roll < p + 0.10f) {
            int w = 64 + (int) (roll2 * 30);
            out.add(new Spawn(K_DBUSH, px - w / 2, py - (int) (w * 0.75f) + 14, w, (int) (w * 0.75f), 0, v & 1));
            return;
        }
        p += 0.10f;
        if (roll < p + 0.02f) {
            int w = 54 + (int) (roll2 * 18);
            out.add(new Spawn(K_SKULL, px - w / 2, py - (int) (w * 0.55f) / 2, w, (int) (w * 0.55f), 0, v & 1));
            return;
        }
        p += 0.02f;
        float dRoll = rnd(sx, sy, S + 38);
        if (dRoll < 0.34f) {
            int w = 130 + (int) (roll2 * 70);
            out.add(new Spawn(K_DUNE, px - w / 2, py - w / 8, w, (int) (w * 0.35f), 0, v & 1));
        }
    }

    private void addPine(List<Spawn> out, int px, int py, float rA, float rB) {
        int v = (int) (rB * 3f);
        int w = 150 + (int) (rA * 46);
        int h = (int) (w * 1.3125f);
        out.add(new Spawn(K_PINE, px - w / 2, py - h + 30, w, h, 600, v));
    }

    private static float smoothstep(float a, float b, float x) {
        return smooth((x - a) / (b - a));
    }
}
