package World;

import java.awt.Rectangle;

import Main.GamePanel;
import bahan.DesertTempleArt;
import bahan.WorldGen;

/**
 * Kuil Gurun: bangunan khas biome gurun pasir yang bisa dimasuki.
 *
 *  - Eksteriornya adalah hiasan besar di chunk gurun ({@link WorldGen#K_TEMPLE}, gambar {@link DesertTempleArt#exterior()}).
 *    Tembok pylon-nya solid lewat {@link #registerCollisions(GamePanel)}; pemain tidak bisa menembusnya.
 *  - Tekan E di depan pintu (di bawah tangga) untuk masuk. Interiornya sebuah "rumah" biasa ({@link HouseData}) dengan latar
 *    gambar buatan kode ({@link DesertTempleArt#interior()}). Keluar: jalan ke celah pintu di bawah, atau tekan ESC.
 *
 * Semua koordinat di sini harus cocok dengan gambar di DesertTempleArt (1 piksel seni = {@link DesertTempleArt#Z} px).
 */
public final class DesertTemple {

    private DesertTemple() {}

    public static final String ID = "Desert Temple";

    private static final int Z = DesertTempleArt.Z;

    // ------------------------------------------------------------------ eksterior

    /** Pojok kiri-atas gambar kuil di dunia (px). */
    private static int worldX(GamePanel gp) { return WorldGen.TEMPLE_COL * gp.tileSize; }
    private static int worldY(GamePanel gp) { return WorldGen.TEMPLE_ROW * gp.tileSize; }

    /** Pasang tembok kuil ke daftar collision dunia (aman dipanggil berulang). */
    public static void registerCollisions(GamePanel gp) {
        int wx = worldX(gp), wy = worldY(gp);
        // pylon + gerbang: dari y = 120 sampai kaki tangga (piksel seni). Bagian atas (puncak piramida) tidak solid.
        Rectangle body = new Rectangle(wx + 8 * Z, wy + 120 * Z, 224 * Z, 66 * Z);
        if (!gp.objCol.objects.contains(body)) gp.objCol.objects.add(body);
    }

    // ------------------------------------------------------------------ interior

    public static HouseData create(GamePanel gp) {
        int ts = gp.tileSize;
        int wx = worldX(gp), wy = worldY(gp);
        int w = WorldGen.TEMPLE_COLS * ts, h = WorldGen.TEMPLE_ROWS * ts;

        // area tekan [E]: di depan tangga / pintu (tengah gambar, sedikit di bawah kaki bangunan)
        int doorCx = wx + 120 * Z;
        Rectangle door = new Rectangle(doorCx - 72, wy + h - 60, 144, 90);

        HouseData temple = new HouseData(ID, wx, wy, w, h, door,
                432, 480)                                   // spawn: di karpet, agak jauh dari pintu keluar
            .setFloor(18, 13, 12)                           // 18 x 13 tile = 864 x 624 px (ukuran gambar interior)
            .setExit(doorCx - 24, wy + h + 30)              // muncul di depan tangga
            .setBackgroundImage(DesertTempleArt.interior())
            .disableAutoWalls()
            // dinding belakang
            .addCollision(0, 0, 864, 168)
            // panggung altar + peti emas
            .addCollision(282, 168, 300, 132)
            // dua perapian di kiri-kanan altar
            .addCollision(216, 198, 48, 42)
            .addCollision(603, 198, 48, 42)
            // dinding kiri & kanan
            .addCollision(0, 0, 42, 624)
            .addCollision(822, 0, 42, 624)
            // dinding bawah dengan celah pintu di tengah (x 372..492)
            .addCollision(0, 576, 372, 48)
            .addCollision(492, 576, 372, 48)
            // guci di sudut bawah
            .addCollision(60, 540, 48, 36)
            .addCollision(762, 540, 48, 36)
            // keluar otomatis begitu menginjak celah pintu
            .setExitZone(372, 590, 120, 34);
        // empat pilar (batang + dasar), posisi harus sama dengan DesertTempleArt.interior()
        int[][] pillars = { {28, 76}, {28, 128}, {240, 76}, {240, 128} };
        for (int[] p : pillars) temple.addCollision((p[0] + 2) * Z, (p[1] + 8) * Z, 16 * Z, 36 * Z);
        return temple;
    }
}
