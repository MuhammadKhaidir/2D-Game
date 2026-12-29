package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

import Item.ArmorSet;
import Object.PlayerArmor;
import Object.Weapon;

/**
 * Pasukan Perang, dirakit dari sprite yang sudah ada (nggak ada gambar baru), cuma diwarnai warna pasukan:
 * swordsman = badan player + armor Dread + IronHelm + pedang, shield man = badan + armor besi + IronHelm + HeavyShield,
 * mage = badan player + baju player + WizHat. Arah: 0 bawah, 1 atas, 2 kiri, 3 kanan.
 */
final class WarLook {

    static final int SWORDSMAN = 0, SHIELDMAN = 1, MAGE = 2;

    final BufferedImage[][] walk = new BufferedImage[4][6];
    final BufferedImage[] idle = new BufferedImage[4];
    final BufferedImage[][][] attack = new BufferedImage[4][2][4];
    final BufferedImage[][][] swordFx = new BufferedImage[4][2][4];
    final BufferedImage[][] dead = new BufferedImage[4][3];

    private static final WarLook[][] CACHE = new WarLook[3][2];

    static synchronized WarLook get(int role, boolean evil) {
        int s = evil ? 1 : 0;
        if (CACHE[role][s] == null) CACHE[role][s] = new WarLook(role, evil);
        return CACHE[role][s];
    }

    private static final String[] PREFIX = { "Front", "Back", "Left", "Right" };
    private static final String[] DIR = { "down", "up", "left", "right" };

    private final int role;
    private final float hue;
    private final PlayerArmor armor;
    private final Weapon sword;
    private final BufferedImage shield;
    private final BufferedImage[] hat = new BufferedImage[4];   // per arah, sudah dipotong rapat

    private WarLook(int role, boolean evil) {
        this.role = role;
        hue = evil ? 0.99f : 0.61f;          // hue dipakai tint() di bawah
        armor = role == MAGE ? null : PlayerArmor.of(role == SWORDSMAN ? ArmorSet.DREAD : ArmorSet.IRON);
        sword = role == SWORDSMAN ? new Weapon("Town Sword", "Sword") : null;
        shield = role == SHIELDMAN ? tint(read("HeavyShield"), true) : null;
        if (role == MAGE) loadHat();

        for (int d = 0; d < 4; d++) {
            String p = PREFIX[d];
            for (int i = 0; i < 6; i++)
                walk[d][i] = stand("walk", d, i, p + "Walk" + (i + 1), "Cloth" + p + "Walk (" + (i + 1) + ")");
            idle[d] = stand("idle", d, 0, p + "Idle1", "Cloth" + p + "Idle");
            for (int st = 0; st < 2; st++)
                for (int i = 0; i < 4; i++) {
                    if (role == MAGE) {                  // dorong tangan = serangan tanpa senjata
                        attack[d][st][i] = compose("atk3", d, i, p + " (" + (i + 1) + ")", "BaseCloth" + p + " (" + (i + 1) + ")");
                    } else if (role == SHIELDMAN) {      // hantam perisai: sel perisai pas dengan frame serangan 2
                        BufferedImage out = compose("atk2", d, i, p + "Swing (" + (i + 1) + ")", null);
                        int row = d == 1 ? 5 : d == 3 ? 6 : d == 2 ? 7 : 4;
                        draw(out, shield.getSubimage((4 + i) * 64, row * 64, 64, 64), 0, 0);
                        attack[d][st][i] = out;
                    } else {
                        attack[d][st][i] = compose(st == 0 ? "atk1" : "atk2", d, i,
                                p + (st == 0 ? "Attack" : "Swing") + " (" + (i + 1) + ")", null);
                        swordFx[d][st][i] = read((st == 0 ? "Sword" + p : "Swing" + p) + " (" + (i + 1) + ")");
                    }
                }
            for (int i = 0; i < 3; i++)
                dead[d][i] = compose("dead", d, i, "Char" + p + "Dead (" + (i + 1) + ")", "CharDead" + p + "Cloth (" + (i + 1) + ")");
        }
    }

    /** Diam / jalan: badan + pakaian, plus pedang atau perisai di tangan. */
    private BufferedImage stand(String state, int d, int frame, String body, String cloth) {
        BufferedImage skin = read(body);
        BufferedImage worn = compose(state, d, frame, body, cloth);
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        boolean behind = d == 1 || d == 2;               // tangan kanan ada di sisi jauh
        if (sword != null) HeldWeapon.draw(g, sword, true, state, DIR[d], frame, skin, 0, 0, 64);
        if (shield != null && behind) shieldInHand(g, skin, d);
        g.drawImage(worn, 0, 0, null);
        if (sword != null) HeldWeapon.draw(g, sword, false, state, DIR[d], frame, skin, 0, 0, 64);
        if (shield != null && !behind) shieldInHand(g, skin, d);
        g.dispose();
        return out;
    }

    private void shieldInHand(Graphics2D g, BufferedImage skin, int d) {
        int[] col = { 0, 2, 1, 6 };
        BufferedImage cell = shield.getSubimage(col[d] * 64, 0, 64, 64);
        java.awt.Rectangle b = Townsfolk.opaque(cell);
        int[] h = Townsfolk.hand(skin, DIR[d]);
        g.drawImage(cell.getSubimage(b.x, b.y, b.width, b.height), h[0] - b.width / 2, h[1] - b.height / 2, null);
    }

    private BufferedImage compose(String state, int d, int frame, String body, String cloth) {
        BufferedImage skin = read(body);
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        draw(out, skin, 0, 0);
        if (armor != null) {
            armorAndHelm(out, skin, state, d, frame);
        } else {
            draw(out, tint(read(cloth), true), 0, 0);
            if (!"dead".equals(state)) {                  // topi ikut geseran kepala dibanding pose diam
                int[] o = headShift(read(PREFIX[d] + "Idle1"), skin);
                // pinggiran topi duduk di dahi (6 baris di bawah ubun-ubun), mata tetap kelihatan
                int[] head = headTop(read(PREFIX[d] + "Idle1"));
                draw(out, hat[d], head[0] - hat[d].getWidth() / 2 + o[0], head[1] + 7 - hat[d].getHeight() + o[1]);
            }
        }
        return out;
    }

    /**
     * Sel WizHat.png (64x64) yang dipakai: depan / belakang = kerucut tegak simetris (kolom 0 baris 4),
     * samping = ujungnya rebah ke belakang (kolom 6 baris 0, dicermin buat hadap kiri).
     */
    private void loadHat() {
        BufferedImage sheet = read("WizHat");
        BufferedImage upright = trim(sheet.getSubimage(0, 4 * 64, 64, 64));
        BufferedImage side = trim(sheet.getSubimage(6 * 64, 0, 64, 64));
        BufferedImage mirror = new BufferedImage(side.getWidth(), side.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = mirror.createGraphics();
        g.drawImage(side, side.getWidth(), 0, -side.getWidth(), side.getHeight(), null);
        g.dispose();
        hat[0] = hat[1] = tintHat(upright);
        hat[2] = tintHat(mirror);
        hat[3] = tintHat(side);
    }

    /** Buang bayangan tembus pandang di bawah topi, lalu potong rapat. */
    private static BufferedImage trim(BufferedImage cell) {
        BufferedImage clean = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++)
            for (int x = 0; x < 64; x++)
                if ((cell.getRGB(x, y) >>> 24) > 240) clean.setRGB(x, y, cell.getRGB(x, y));
        java.awt.Rectangle b = Townsfolk.opaque(clean);
        return clean.getSubimage(b.x, b.y, b.width, b.height);
    }

    /** Kain topi ikut warna pasukan (digelapkan dikit), pita merahnya jadi emas. */
    private BufferedImage tintHat(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        float[] c = new float[3];
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++) {
                int p = src.getRGB(x, y);
                if ((p >>> 24) == 0) continue;
                Color.RGBtoHSB(p >> 16 & 255, p >> 8 & 255, p & 255, c);
                boolean band = c[1] > 0.4f && (c[0] > 0.85f || c[0] < 0.05f);
                int rgb = band ? Color.HSBtoRGB(0.12f, 0.8f, Math.min(1f, c[2] * 1.25f))
                        : Color.HSBtoRGB(hue, Math.max(0.7f, c[1]), c[2] * 0.78f);
                out.setRGB(x, y, c[2] < 0.3f ? 0xFF161420 : rgb);
            }
        return out;
    }

    /** {tengah x, baris teratas} kepala di frame diam. */
    private static int[] headTop(BufferedImage idle) {
        int top = Townsfolk.opaque(idle).y;
        java.awt.Rectangle head = Townsfolk.opaque(idle.getSubimage(0, top, 64, 8));
        return new int[] { head.x + head.width / 2, top };
    }

    /** Zirah dipotong pas siluet badan (tanpa bagian yang menonjol) + helm terbuka IronHelm. */
    private void armorAndHelm(BufferedImage out, BufferedImage skin, String state, int d, int frame) {
        BufferedImage torso = armor.getBody(state, frame, DIR[d]);
        if (torso != null) {
            BufferedImage fit = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 64; y++)
                for (int x = 0; x < 64; x++)
                    if ((skin.getRGB(x, y) >>> 24) > 128) fit.setRGB(x, y, torso.getRGB(x, y));
            draw(out, steel(fit), 0, 0);
        }
        if ("dead".equals(state)) return;
        String p = PREFIX[d];
        if ("walk".equals(state)) {                      // jalan punya gambar helm per frame
            draw(out, helm(p + "Walk (" + (frame + 1) + ")"), 0, 0);
        } else {                                         // diam / serang: helm diam ikut geseran kepala
            int[] o = headShift(read(p + "Idle1"), skin);
            draw(out, helm(p + "Idle (1)"), o[0], o[1]);
        }
    }

    /** IronHelm itu 128x128 (2x sprite badan) dan bawa gambar muka sendiri: dikecilkan, mukanya dibuang. */
    private BufferedImage helm(String name) {
        BufferedImage big = read("IronHelm" + name);
        BufferedImage small = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++)
            for (int x = 0; x < 64; x++) {
                int p = big.getRGB(x * 2, y * 2), r = p >> 16 & 255, b = p & 255;
                if ((p >>> 24) > 128 && r - b <= 28) small.setRGB(x, y, p | 0xFF000000);
            }
        return small;                                    // baja asli, nggak diwarnai
    }

    /** Warna zirah disamakan dengan baja helm; bagian yang berwarna (merah / emas) jadi warna pasukan. */
    private BufferedImage steel(BufferedImage src) {
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        float[] c = new float[3];
        for (int y = 0; y < 64; y++)
            for (int x = 0; x < 64; x++) {
                int p = src.getRGB(x, y);
                if ((p >>> 24) == 0) continue;
                Color.RGBtoHSB(p >> 16 & 255, p >> 8 & 255, p & 255, c);
                if (c[2] > 0.18f) {
                    int rgb = c[1] > 0.45f ? Color.HSBtoRGB(hue, 0.75f, Math.min(1f, c[2] * 1.15f))
                            // Dread gelap, jadi diterangkan lebih banyak biar setara besi / helm
                            : Color.HSBtoRGB(0.12f, 0.07f, Math.min(0.92f, c[2] * (role == SWORDSMAN ? 1.55f : 1.05f)));
                    p = 0xFF000000 | rgb;
                }
                out.setRGB(x, y, p);
            }
        return out;
    }

    private static int[] headShift(BufferedImage idle, BufferedImage skin) {
        int bx = 0, by = 0;
        long best = Long.MIN_VALUE;
        for (int dy = -8; dy <= 20; dy++)
            for (int dx = -14; dx <= 14; dx++) {
                long score = 0;
                for (int y = 15; y <= 25; y++)
                    for (int x = 25; x <= 39; x++) {
                        int p = idle.getRGB(x, y);
                        if ((p >>> 24) < 128) continue;
                        score += skin.getRGB(x + dx, y + dy) == p ? 300 : (skin.getRGB(x + dx, y + dy) >>> 24) < 128 ? -100 : 0;
                    }
                score -= Math.abs(dx) + Math.abs(dy);
                if (score > best) { best = score; bx = dx; by = dy; }
            }
        return new int[] { bx, by };
    }

    /**
     * Ganti warna ke warna pasukan, terang-gelapnya tetap. Piksel berwarna dipindah hue-nya; abu-abu dikasih semburat.
     * cloth = kain / topi: abu-abunya diwarnai penuh.
     */
    private BufferedImage tint(BufferedImage src, boolean cloth) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        float[] c = new float[3];
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++) {
                int p = src.getRGB(x, y);
                if ((p >>> 24) == 0) continue;
                Color.RGBtoHSB(p >> 16 & 255, p >> 8 & 255, p & 255, c);
                if (c[2] > 0.18f && !(c[2] > 0.95f && c[1] < 0.05f)) {   // putih polos = efek tebasan, dibiarkan
                    float sat = c[1] > 0.3f ? c[1] : cloth ? 0.65f : 0.28f;
                    p = (p & 0xFF000000) | (Color.HSBtoRGB(hue, sat, c[2]) & 0xFFFFFF);
                }
                out.setRGB(x, y, p);
            }
        return out;
    }

    private static void draw(BufferedImage on, BufferedImage img, int x, int y) {
        Graphics2D g = on.createGraphics();
        g.drawImage(img, x, y, null);
        g.dispose();
    }

    private static BufferedImage read(String name) {
        try (InputStream in = WarLook.class.getResourceAsStream("/Aset/" + name + ".png")) {
            if (in != null) return ImageIO.read(in);
        } catch (IOException e) {
            e.printStackTrace();
        }
        System.err.println("[WarLook] sprite nggak ketemu: " + name);
        return new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
    }
}
