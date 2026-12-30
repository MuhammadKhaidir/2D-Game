package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

import Object.PlayerCloth;
import Object.Weapon;

/**
 * Sprite Goblin = frame PLAYER (badan polos + baju dasar + kapak) yang diubah lewat kode jadi goblin, nggak ada art baru.
 * Gerakannya tetap sama persis dengan player:
 *
 *   idle    = FrontIdle1 dst                       (1 frame per arah)
 *   walk    = FrontWalk1..6 dst                    (6 frame)
 *   attack  = serangan player ke-3 ("Front (1..4)" dst) + baju state 3 + ayunan kapak state 3   (4 frame)
 *   dead    = CharFrontDead (1..3) dst + baju mati  (3 frame)
 *
 * Yang diubah biar kelihatan goblin (semua bisa disetel lewat konstanta di bawah):
 *   1. Kulit jadi hijau (warna kulit/rambut digeser ke hijau, bayangan & garis tepi tetap).
 *   2. Baju dasar jadi kain lusuh cokelat.
 *   3. Telinga lancip: dua di kiri-kanan kepala (hadap depan / belakang), satu di belakang kepala (hadap samping).
 *      Posisinya dicari otomatis dari kepala di tiap frame, jadi ikut naik-turun pas jalan. Frame mati tanpa telinga.
 *   4. Badan lebih pendek (SCALE), kaki tetap di tempat yang sama supaya posisi & bayangan gak geser.
 *
 * Tiap frame digabung SEKALI di sini (badan + baju + senjata, urutan lapisnya sama kayak player.draw()), jadi Goblin
 * tinggal gambar satu gambar 64x64 per frame. Satu set sprite dipakai bareng semua goblin.
 *
 * Semua array diindeks per arah: RIGHT / LEFT / UP / DOWN (sama dengan WolfSprite).
 */
public final class GoblinSprite {

    public static final int RIGHT = 0, LEFT = 1, UP = 2, DOWN = 3;
    private static final String[] DIR_NAMES = { "right", "left", "up", "down" };
    /** Awalan nama file sprite player per arah. */
    private static final String[] FILE_PREFIX = { "Right", "Left", "Back", "Front" };

    public static final int WALK_FRAMES = 6, ATTACK_FRAMES = 4, DEAD_FRAMES = 3;
    /** Ukuran asli satu frame (px). */
    public static final int SIZE = 64;

    // ── Tampilan goblin (setel di sini) ──

    /** Tinggi badan goblin dibanding player (1.0 = sama). Kaki tetap di tempat yang sama. */
    public static final double SCALE = 0.85;

    /** Warna kulit goblin: hue 0..1 (0.27 = hijau agak kekuningan). */
    private static final float SKIN_HUE = 0.27f;
    /** Warna kulit/rambut player yang digeser jadi hijau: hue oranye-merah-kuning, cukup berwarna, bukan garis tepi gelap. */
    private static final float SRC_HUE_MAX = 0.16f, SRC_HUE_WRAP = 0.96f, SRC_MIN_SAT = 0.12f, SRC_MIN_BRI = 0.30f;

    /** Pengali warna baju (merah, hijau, biru) dari terangnya baju asli: hasilnya cokelat kain lusuh. */
    private static final float[] RAG_TINT = { 1.05f, 0.78f, 0.52f };

    /** Telinga: panjang (px) dan posisi tinggi = sekian bagian dari tinggi badan, dihitung dari ujung kepala. */
    private static final int   EAR_LENGTH = 4;
    private static final float EAR_ROW    = 0.16f;
    /** Warna cadangan telinga kalau warna kulit gak ketemu. */
    private static final int FALLBACK_SKIN = 0xFF6FAE46;

    public final BufferedImage[] idle = new BufferedImage[4];
    public final BufferedImage[][] walk   = new BufferedImage[4][WALK_FRAMES];
    public final BufferedImage[][] attack = new BufferedImage[4][ATTACK_FRAMES];
    public final BufferedImage[][] dead   = new BufferedImage[4][DEAD_FRAMES];

    private static GoblinSprite instance;

    public static synchronized GoblinSprite get() {
        if (instance == null) instance = new GoblinSprite();
        return instance;
    }

    /** Nama arah ("right"/"left"/"up"/"down") buat Entity.direction. */
    public static String dirName(int dir) {
        return DIR_NAMES[dir];
    }

    private GoblinSprite() {
        // baju & senjata yang sama dengan player baru mulai game (BaseCampCloth + Battle Axe)
        PlayerCloth cloth = new PlayerCloth("BaseCampCloth", true);
        Weapon axe = new Weapon("Battle Axe", "Axe");

        for (int d = 0; d < 4; d++) {
            String dir = DIR_NAMES[d];
            String p = FILE_PREFIX[d];

            // ── idle ──
            BufferedImage body = load("/Aset/" + p + "Idle1.png");

            // titik pijakan kaki (tengah-bawah badan saat idle): badan diperkecil ke titik ini supaya kaki gak geser
            int[] box = bounds(layerOf(body));
            int feetX = (box != null) ? (box[0] + box[2]) / 2 : SIZE / 2;
            int feetY = (box != null) ? box[3] : SIZE - 1;

            idle[d] = compose(body, cloth.getIdleFrame(dir), axe, true, "idle", dir, 0, null, d, true, feetX, feetY);

            // ── walk ──
            for (int i = 0; i < WALK_FRAMES; i++) {
                body = load("/Aset/" + p + "Walk" + (i + 1) + ".png");
                walk[d][i] = compose(body, cloth.getWalkFrame(i, dir), axe, true, "walk", dir, i, null, d, true, feetX, feetY);
            }

            // ── attack: serangan player ke-3 (attackType == 3) ──
            for (int i = 0; i < ATTACK_FRAMES; i++) {
                body = load("/Aset/" + p + " (" + (i + 1) + ").png");
                attack[d][i] = compose(body, cloth.getFrame(3, i, dir), axe, false, null, dir, i, withoutArc(weaponState3(axe, d, i)),
                                       d, true, feetX, feetY);
            }

            // ── dead (badan tergeletak: gak ada telinga) ──
            for (int i = 0; i < DEAD_FRAMES; i++) {
                body = load("/Aset/Char" + p + "Dead (" + (i + 1) + ").png");
                dead[d][i] = compose(body, cloth.getDeadFrame(i, dir), null, false, null, dir, i, null, d, false, feetX, feetY);
            }
        }
    }

    /** Buang busur putih polos bawaan frame kapak: sekarang tebasannya digambar Gfx.SlashFx. */
    private static BufferedImage withoutArc(BufferedImage src) {
        if (src == null) return null;
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++) {
                int p = src.getRGB(x, y);
                boolean arc = ((p >> 16) & 255) > 236 && ((p >> 8) & 255) > 236 && (p & 255) > 236;
                out.setRGB(x, y, arc ? 0 : p);
            }
        return out;
    }

    private static BufferedImage weaponState3(Weapon w, int d, int i) {
        switch (d) {
            case RIGHT: return w.wpState3Right[i];
            case LEFT:  return w.wpState3Left[i];
            case UP:    return w.wpState3Up[i];
            default:    return w.wpState3Down[i];
        }
    }

    /**
     * Susun satu frame, urutannya sama dengan player.draw():
     *   [senjata di tangan, kalau hadap belakang] -> badan -> baju -> [senjata di tangan] / [ayunan senjata].
     *
     * Beda dari player: badan dihijaukan + dikasih telinga, baju dicokelatkan, lalu seluruh frame diperkecil ke kaki.
     *
     * @param held  true = senjata digenggam (idle / jalan, lewat HeldWeapon); false = nggak ada senjata digenggam
     * @param swing frame ayunan senjata (cuma buat animasi serang), null kalau nggak ada
     * @param ears  true = tambah telinga lancip
     */
    private static BufferedImage compose(BufferedImage body, BufferedImage cloth, Weapon weapon, boolean held,
                                         String state, String dir, int frame, BufferedImage swing,
                                         int d, boolean ears, int feetX, int feetY) {
        // badan: dihijaukan dulu, baru dikasih telinga (telinga ngambil warna kulit yang sudah hijau)
        BufferedImage bodyLayer = layerOf(body);
        greenSkin(bodyLayer);
        if (ears) addEars(bodyLayer, d);

        BufferedImage clothLayer = null;
        if (cloth != null) {
            clothLayer = layerOf(cloth);
            ragTint(clothLayer);
        }

        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        // HeldWeapon dikasih badan ASLI (bukan yang sudah hijau): dia mungkin cari titik tangan dari warna kulit player
        if (held && weapon != null) HeldWeapon.draw(g, weapon, true, state, dir, frame, body, 0, 0, SIZE);
        g.drawImage(bodyLayer, 0, 0, null);
        if (clothLayer != null) g.drawImage(clothLayer, 0, 0, null);
        if (held && weapon != null) HeldWeapon.draw(g, weapon, false, state, dir, frame, body, 0, 0, SIZE);
        if (swing != null) g.drawImage(swing, 0, 0, SIZE, SIZE, null);
        g.dispose();

        return shrink(out, feetX, feetY);
    }

    // ───────────────────────── Ubah warna ─────────────────────────

    /** Satu gambar jadi lapisan 64x64 (diskalakan persis kayak drawImage(img, 0, 0, SIZE, SIZE) di player). */
    private static BufferedImage layerOf(BufferedImage src) {
        BufferedImage layer = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = layer.createGraphics();
        g.drawImage(src, 0, 0, SIZE, SIZE, null);
        g.dispose();
        return layer;
    }

    /** Warna kulit (oranye/merah/kuning yang cukup berwarna) digeser ke hijau; terang-gelapnya dipertahankan. */
    private static void greenSkin(BufferedImage img) {
        float[] hsb = new float[3];
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int argb = img.getRGB(x, y);
                int a = argb >>> 24;
                if (a == 0) continue;
                Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, hsb);
                boolean warm = hsb[0] <= SRC_HUE_MAX || hsb[0] >= SRC_HUE_WRAP;
                if (!warm || hsb[1] < SRC_MIN_SAT || hsb[2] < SRC_MIN_BRI) continue;   // garis tepi, mata, dsb: biarin
                float s = Math.min(1f, hsb[1] * 1.3f + 0.15f);   // kulit player agak pucat: bikin lebih pekat biar hijaunya kelihatan
                float b = hsb[2] * 0.92f;
                img.setRGB(x, y, (a << 24) | (Color.HSBtoRGB(SKIN_HUE, s, b) & 0x00FFFFFF));
            }
        }
    }

    /** Baju jadi cokelat lusuh: warna asli dibuang, yang dipakai cuma terang-gelapnya. */
    private static void ragTint(BufferedImage img) {
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int argb = img.getRGB(x, y);
                int a = argb >>> 24;
                if (a == 0) continue;
                float lum = 0.30f * ((argb >> 16) & 0xFF) + 0.59f * ((argb >> 8) & 0xFF) + 0.11f * (argb & 0xFF);
                int r = clamp(lum * RAG_TINT[0]), gr = clamp(lum * RAG_TINT[1]), b = clamp(lum * RAG_TINT[2]);
                img.setRGB(x, y, (a << 24) | (r << 16) | (gr << 8) | b);
            }
        }
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : (v > 255 ? 255 : Math.round(v));
    }

    // ───────────────────────── Telinga ─────────────────────────

    /**
     * Tambah telinga lancip di kepala. Kepala dicari dari ujung atas badan: baris telinga = EAR_ROW x tinggi badan di bawahnya.
     * Hadap depan/belakang: dua telinga (kiri & kanan). Hadap samping: satu telinga di belakang kepala.
     * Telinga cuma digambar di piksel kosong (badan aslinya gak ditimpa).
     */
    private static void addEars(BufferedImage img, int d) {
        int[] box = bounds(img);
        if (box == null) return;
        int bodyH = box[3] - box[1] + 1;
        int row = box[1] + Math.max(3, Math.round(bodyH * EAR_ROW));
        if (row >= SIZE) return;

        int left = -1, right = -1;
        for (int x = 0; x < SIZE; x++) {
            if (alpha(img, x, row) > 40) {
                if (left < 0) left = x;
                right = x;
            }
        }
        if (left < 0) return;

        int skin = earColor(img, left, right, row);
        int edge = darker(skin, 0.55f);

        boolean leftEar  = (d != LEFT);    // hadap kanan: telinga cuma di belakang kepala (kiri)
        boolean rightEar = (d != RIGHT);   // hadap kiri: telinga cuma di belakang kepala (kanan)
        if (leftEar)  drawEar(img, left, row, -1, skin, edge);
        if (rightEar) drawEar(img, right, row, +1, skin, edge);
    }

    /** Satu telinga: segitiga lancip miring ke atas, menjauh dari kepala (side = -1 ke kiri, +1 ke kanan). */
    private static void drawEar(BufferedImage img, int headEdgeX, int row, int side, int fill, int edge) {
        boolean[][] shape = new boolean[SIZE][SIZE];

        for (int i = 0; i < EAR_LENGTH; i++) {
            float cy = row - i * 0.7f;                                    // naik pelan-pelan ke ujung
            float half = 1.1f * (1f - i / (float) EAR_LENGTH) + 0.3f;     // makin ke ujung makin tipis
            int x = headEdgeX + side * (1 + i);
            for (int y = Math.round(cy - half); y <= Math.round(cy + half); y++) {
                if (inside(x, y)) shape[y][x] = true;
            }
        }

        // tutup celah antara pangkal telinga dan kepala (pinggir kepala bulat, jadi di baris lain mungkin ada jarak)
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (!shape[y][x]) continue;
                for (int k = 1; k <= EAR_LENGTH; k++) {
                    int gx = x - side * k;
                    if (!inside(gx, y) || alpha(img, gx, y) > 40) break;
                    if (Math.abs(gx - headEdgeX) > EAR_LENGTH + 1) break;
                    shape[y][gx] = true;
                }
            }
        }

        // isi dulu, baru garis tepi gelap di sekelilingnya (cuma di piksel kosong)
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (shape[y][x] && alpha(img, x, y) <= 40) img.setRGB(x, y, fill);
            }
        }
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (shape[y][x]) continue;
                boolean next = (inside(x - 1, y) && shape[y][x - 1]) || (inside(x + 1, y) && shape[y][x + 1])
                            || (inside(x, y - 1) && shape[y - 1][x]) || (inside(x, y + 1) && shape[y + 1][x]);
                if (next && alpha(img, x, y) <= 40) img.setRGB(x, y, edge);
            }
        }
    }

    /** Warna isi telinga: rata-rata piksel hijau di baris telinga (kulit yang sudah dihijaukan). */
    private static int earColor(BufferedImage img, int left, int right, int row) {
        float[] hsb = new float[3];
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int x = left; x <= right; x++) {
            int argb = img.getRGB(x, row);
            if ((argb >>> 24) <= 40) continue;
            Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, hsb);
            if (Math.abs(hsb[0] - SKIN_HUE) > 0.04f) continue;   // bukan kulit hijau (mata, garis tepi, rambut): lewati
            r += (argb >> 16) & 0xFF;
            g += (argb >> 8) & 0xFF;
            b += argb & 0xFF;
            n++;
        }
        if (n == 0) return FALLBACK_SKIN;
        return 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
    }

    private static int darker(int argb, float f) {
        int r = (int) (((argb >> 16) & 0xFF) * f), g = (int) (((argb >> 8) & 0xFF) * f), b = (int) ((argb & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ───────────────────────── Ukuran ─────────────────────────

    /** Perkecil seluruh frame sebesar SCALE ke titik (feetX, feetY) = kaki, tetap tajam (tanpa dihaluskan). */
    private static BufferedImage shrink(BufferedImage src, int feetX, int feetY) {
        if (SCALE >= 0.999) return src;
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.translate(feetX, feetY);
        g.scale(SCALE, SCALE);
        g.translate(-feetX, -feetY);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    // ───────────────────────── Util gambar ─────────────────────────

    private static boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < SIZE && y < SIZE;
    }

    private static int alpha(BufferedImage img, int x, int y) {
        return img.getRGB(x, y) >>> 24;
    }

    /** Kotak piksel yang terisi: {minX, minY, maxX, maxY}, atau null kalau gambarnya kosong. */
    private static int[] bounds(BufferedImage img) {
        int minX = SIZE, minY = SIZE, maxX = -1, maxY = -1;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (alpha(img, x, y) > 20) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        return (maxX < 0) ? null : new int[] { minX, minY, maxX, maxY };
    }

    /** Muat satu PNG. Kalau gak ketemu: lapor ke log dan pakai gambar kosong (game tetap jalan). */
    private static BufferedImage load(String path) {
        try (InputStream in = GoblinSprite.class.getResourceAsStream(path)) {
            if (in != null) return ImageIO.read(in);
        } catch (IOException e) {
            // jatuh ke gambar kosong di bawah
        }
        System.err.println("[GoblinSprite] Asset GA KETEMU: " + path);
        return new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
    }
}
