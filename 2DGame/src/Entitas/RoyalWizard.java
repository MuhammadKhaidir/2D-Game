package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;

import Main.GamePanel;

/**
 * Royal Wizard: penyihir BAIK penjaga Istana Kerajaan. Dia tidak menyerang dan tidak bisa dipukul, kerjanya cuma patroli
 * bolak-balik di jalan utama istana: dari sisi selatan air mancur di alun-alun sampai gerbang / awal jembatan, berhenti
 * sebentar di tiap ujung (memandangi air mancur, memandangi parit dan jembatan), lalu jalan lagi.
 *
 * Tampilan: jubah biru kerajaan, topi lancip biru, janggut putih panjang. Semua frame dibuat dari frame badan player lewat
 * kode, lihat {@link RoyalWizardLook}. Bukan Wizard api musuh di biome terkutuk ({@link Wizard}): ini kelas terpisah.
 *
 * Badannya padat: player dan monster nggak bisa menembusnya (lihat Collision.blockedByRoyalWizard). Sebaliknya dia nggak
 * menembus player / Guardian / monster: kalau ada yang menghalangi dia berdiri diam (animasi IDLE, bukan jalan di tempat),
 * kalau masih terhalang dia geser ke lajur lain di jalan yang lebar itu, lalu balik ke tengah jalan setelah lewat.
 *
 * Bukan Entity biasa (nggak masuk monsters[] / npc[]), jadi nggak ikut hitungan quest dan nggak disimpan di save: selalu
 * dibuat ulang di ujung air mancur lewat gp.setupGame(). Dirender lewat TileM (tipe 11) dan diupdate di GamePanel.update().
 */
public class RoyalWizard extends Entity {

    // ---- rute patroli (tile). Lurus di tengah jalan utama istana (kolom 697..703 => tengahnya 700).
    /** Kolom tengah jalan utama. */
    public static final int ROUTE_COL = (bahan.RoyalCastle.AVE0 + bahan.RoyalCastle.AVE1) / 2;
    /** Ujung utara rute: tepat di sisi selatan air mancur (air mancur menempati baris 148..153). */
    public static final int FOUNTAIN_ROW = 154;
    /** Ujung selatan rute: di atas jembatan, sedikit setelah gerbang (gerbang selesai di baris Y1, jembatan mulai di Y1 - 1). */
    public static final int GATE_ROW = bahan.RoyalCastle.Y1 + 1;

    // ---- angka gampang diubah di sini
    private static final double WALK_SPEED = 1.5;     // piksel per tick (60 tick = 1 detik), pelan karena dia cuma jalan-jalan
    private static final int PAUSE_FOUNTAIN = 420;    // berhenti di air mancur: 7 detik
    private static final int PAUSE_GATE = 300;        // berhenti di gerbang: 5 detik
    private static final int BLOCK_WAIT = 45;         // terhalang segini tick = coba geser lajur
    private static final int BLOCK_GIVEUP = 600;      // terhalang segini tick (10 detik) = putar balik
    private static final int RETURN_DELAY = 150;      // jalan lancar segini tick di lajur samping = balik ke tengah jalan
    private static final int LANE_SHIFT = 2;          // lajur samping: 2 tile di kiri / kanan tengah jalan (jalan lebarnya 7 tile)
    private static final int NEAR_TILES = 36;         // lebih dekat dari ini = collision dunia dicek; jauh = cukup ikuti rute lurus
    private static final int TAG_TILES = 5;           // nama muncul kalau player sedekat ini
    private static final int STILL_GRACE = 4;         // posisi nggak bergeser lebih dari segini tick = animasi IDLE
    // Hadap 8 arah kayak player (sama kayak Guardian): serong = hadap kiri / kanan, atas / bawah cuma kalau hampir lurus vertikal.
    private static final double FACE_VERT_ENTER = 0.35;
    private static final double FACE_VERT_LEAVE = 0.5;

    private enum State { PAUSE, WALK }

    private final Random rnd = new Random();
    private final RoyalWizardLook look = RoyalWizardLook.get();

    private State state = State.PAUSE;
    private boolean toGate = true;          // arah patroli: true = menuju gerbang (selatan), false = balik ke air mancur (utara)
    private int pauseTimer = 120;
    private int laneOffset = 0;             // 0 = tengah jalan, +-LANE_SHIFT = lagi menghindari yang menghalangi
    private int blockedTicks = 0;           // berturut-turut: ingin jalan tapi mentok
    private int clearTicks = 0;             // berturut-turut: jalan lancar
    private int stillTicks = 0;             // berturut-turut: posisi nggak bergeser sama sekali
    private int dir = 1;                    // 0 = bawah, 1 = atas, 2 = kiri, 3 = kanan (indeks look)
    private boolean moving = false;
    private int animTick = 0;
    private double accX = 0, accY = 0;      // sisa pecahan piksel (kecepatan 1.5 px/tick)
    private double slideAcc = 0;            // sisa pecahan piksel waktu meluncur di samping benda yang menghalangi

    public RoyalWizard(GamePanel gp) {
        super(gp);
        int ts = gp.tileSize;
        this.name = "Eldrin the Wise";
        this.x = ROUTE_COL * ts;
        this.y = FOUNTAIN_ROW * ts;
        this.solidArea = new Rectangle(8, 16, 32, 32);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
    }

    /** Satu Royal Wizard, mulai di ujung air mancur. Cara pakainya: gp.royalWizard = RoyalWizard.spawn(gp). */
    public static RoyalWizard spawn(GamePanel gp) {
        RoyalWizard w = new RoyalWizard(gp);
        System.out.println("[RoyalWizard] patroli di kolom " + ROUTE_COL + ", baris " + FOUNTAIN_ROW + " (air mancur) sampai " + GATE_ROW + " (gerbang / jembatan)");
        return w;
    }

    // =====================================================================  logika

    public void update() {
        int ox = x, oy = y;
        animTick++;
        updateLogic();
        // Animasi jalan cuma kalau posisinya benar-benar bergeser. Menabrak / nyangkut / diam di tempat = IDLE, bukan jalan di tempat.
        stillTicks = (x != ox || y != oy) ? 0 : stillTicks + 1;
        if (stillTicks > STILL_GRACE) moving = false;
    }

    private void updateLogic() {
        int ts = gp.tileSize;
        boolean near = Math.abs(x - gp.player.x) < NEAR_TILES * ts && Math.abs(y - gp.player.y) < NEAR_TILES * ts;

        if (state == State.PAUSE) {
            moving = false;
            if (--pauseTimer <= 0) { state = State.WALK; blockedTicks = 0; clearTicks = 0; }
            return;
        }

        // Jauh dari player nggak ada yang bisa menghalangi, jadi selalu di tengah jalan.
        if (!near) laneOffset = 0;

        int targetX = (ROUTE_COL + laneOffset) * ts;
        int targetY = (toGate ? GATE_ROW : FOUNTAIN_ROW) * ts;
        int tx = targetX - x, ty = targetY - y;
        if (Math.abs(tx) <= 2 && Math.abs(ty) <= 2) { arrive(); return; }

        moving = moveToward(tx, ty, WALK_SPEED, near);
        if (moving) {
            blockedTicks = 0;
            if (laneOffset != 0 && ++clearTicks > RETURN_DELAY) { laneOffset = 0; clearTicks = 0; }
            return;
        }

        clearTicks = 0;
        blockedTicks++;
        if (blockedTicks >= BLOCK_GIVEUP) {        // buntu lama (misal ada benda baru yang menutup jalan): putar balik saja
            toGate = !toGate;
            laneOffset = 0;
            blockedTicks = 0;
        } else if (blockedTicks >= BLOCK_WAIT && (blockedTicks - BLOCK_WAIT) % 30 == 0) {
            pickLane();                            // kalau dua lajur samping penuh, dicoba lagi tiap setengah detik
        }
    }

    /** Sampai di ujung rute: berdiri, hadap ke air mancur (utara) atau ke jembatan (selatan), lalu nanti balik. */
    private void arrive() {
        state = State.PAUSE;
        moving = false;
        accX = 0;
        accY = 0;
        pauseTimer = toGate ? PAUSE_GATE : PAUSE_FOUNTAIN;
        dir = toGate ? 0 : 1;
        toGate = !toGate;
    }

    /** Ada yang menghalangi cukup lama: geser ke lajur samping (atau balik ke tengah) yang kosong. */
    private void pickLane() {
        int[] options = laneOffset == 0
                ? (rnd.nextBoolean() ? new int[] { -LANE_SHIFT, LANE_SHIFT } : new int[] { LANE_SHIFT, -LANE_SHIFT })
                : new int[] { 0, -laneOffset };
        for (int off : options) {
            int lx = (ROUTE_COL + off) * gp.tileSize;
            if (!blockedAt(lx, y, true)) {
                laneOffset = off;
                blockedTicks = 0;
                return;
            }
        }
        // dua sisi sama-sama penuh: tunggu dulu, nanti dicoba lagi
    }

    // =====================================================================  gerak + collision

    /** Kotak badan (solidArea di posisi dunia), dipakai Collision supaya player dan monster nggak bisa menembusnya. */
    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    /** True kalau Royal Wizard nggak bisa berdiri di (nx, ny): dekat player = collision dunia + badan player / Guardian / monster. */
    private boolean blockedAt(int nx, int ny, boolean near) {
        if (!near) return false;
        return gp.colision.isBlockedByWorld(solidArea, nx, ny) || blockedByBodies(nx, ny);
    }

    private boolean blockedByBodies(int nx, int ny) {
        if (!gp.inOutsideWorld()) return false;
        Rectangle cur = getBodyBox();
        Rectangle next = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        if (!gp.player.isDead && bodyHits(cur, next, boxOf(gp.player))) return true;
        if (gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g == null || g.isDead) continue;
                if (bodyHits(cur, next, g.getBodyBox())) return true;
            }
        }
        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (m == null || m.isDead || m.life <= 0 || m.solidArea == null) continue;
                if (m instanceof Golem && !((Golem) m).isAlive()) continue;
                if (bodyHits(cur, next, boxOf(m))) return true;
            }
        }
        return false;
    }

    private static Rectangle boxOf(Entity e) {
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    /** Menabrak kalau kotak berikutnya numpuk dengan `other`. Kalau sudah terlanjur numpuk, boleh gerak asal menjauh (nggak pernah nyangkut). */
    private static boolean bodyHits(Rectangle cur, Rectangle next, Rectangle other) {
        if (!next.intersects(other)) return false;
        if (!cur.intersects(other)) return true;
        double dn = Math.hypot(next.getCenterX() - other.getCenterX(), next.getCenterY() - other.getCenterY());
        double dc = Math.hypot(cur.getCenterX() - other.getCenterX(), cur.getCenterY() - other.getCenterY());
        return dn < dc;
    }

    /**
     * Satu tick jalan ke arah (tx, ty) dengan kecepatan `speed` px/tick. Lurus ke tujuan (serong kalau pindah lajur), sisa
     * pecahan piksel ditabung di accX / accY. Tiap sumbu dicek sendiri, jadi kalau satu sumbu mentok dia tetap meluncur di
     * sumbu satunya. Return false = mentok total.
     */
    private boolean moveToward(int tx, int ty, double speed, boolean near) {
        double len = Math.hypot(tx, ty);
        if (len < 1) return false;
        double step = Math.min(speed, len);
        accX += tx / len * step;
        accY += ty / len * step;
        int mx = (int) accX, my = (int) accY;     // dibulatkan ke arah nol, jadi nggak pernah kebablasan
        accX -= mx;
        accY -= my;
        if (mx == 0 && my == 0) {                 // belum genap 1 piksel: bukan mentok, KECUALI piksel berikutnya memang buntu
            boolean free = (tx != 0 && !blockedAt(x + Integer.signum(tx), y, near))
                    || (ty != 0 && !blockedAt(x, y + Integer.signum(ty), near));
            if (!free) {
                accX = 0;
                accY = 0;
                return false;
            }
            faceToward(tx, ty);
            return true;
        }
        int movedX = stepAxis(mx, true, near), movedY = stepAxis(my, false, near);
        boolean blockedX = mx != 0 && movedX == 0, blockedY = my != 0 && movedY == 0;
        if (blockedX != blockedY) {
            // Satu sumbu mentok (misal player berdiri tepat di depan): luncur di sumbu satunya dengan kecepatan PENUH, bukan
            // cuma sebesar komponen serongnya, kalau nggak sisa pecahan pikselnya nggak pernah genap dan dia nggak bakal geser.
            boolean horizontal = blockedY;
            int rest = horizontal ? tx : ty;
            if (rest != 0) {
                slideAcc += speed;
                int whole = (int) slideAcc;
                slideAcc -= whole;
                int got = stepAxis(Integer.signum(rest) * Math.min(whole, Math.abs(rest)), horizontal, near);
                if (horizontal) movedX += got; else movedY += got;
            }
        }
        if (blockedX) accX = 0;
        if (blockedY) accY = 0;
        if (movedX == 0 && movedY == 0) {
            accX = 0;
            accY = 0;
            return false;
        }
        // Hadap ikut ARAH TUJUAN, bukan piksel yang kebetulan bergerak di tick ini (supaya jalan serong nggak kedip-kedip).
        // Cuma kalau satu sumbu benar-benar mentok, hadap ikut sumbu yang jalan (sama kayak player.moveWithCollision()).
        if (blockedX && !blockedY) faceToward(0, ty);
        else if (blockedY && !blockedX) faceToward(tx, 0);
        else faceToward(tx, ty);
        return true;
    }

    /** Geser satu sumbu `amount` piksel, satu per satu, berhenti di piksel terakhir yang masih bebas. Return jarak yang berhasil. */
    private int stepAxis(int amount, boolean horizontal, boolean near) {
        int sign = Integer.signum(amount), moved = 0;
        for (int i = 0; i < Math.abs(amount); i++) {
            int nx = horizontal ? x + sign : x, ny = horizontal ? y : y + sign;
            if (blockedAt(nx, ny, near)) break;
            x = nx;
            y = ny;
            moved += sign;
        }
        return moved;
    }

    /** Hadap ke arah vektor (vx, vy) dengan aturan 8 arah kayak player, dengan histeresis di batas sektor. */
    private void faceToward(double vx, double vy) {
        double ax = Math.abs(vx), ay = Math.abs(vy);
        if (ax == 0 && ay == 0) return;
        boolean vertical = dir < 2;
        if (vertical) {
            if (ax > ay * FACE_VERT_LEAVE) vertical = false;
        } else if (ax < ay * FACE_VERT_ENTER) {
            vertical = true;
        }
        if (vertical) dir = vy > 0 ? 0 : 1;
        else dir = vx > 0 ? 3 : 2;
    }

    // =====================================================================  gambar

    public int getSortY() { return y + gp.tileSize; }

    public boolean isOnScreen() {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -2 * ts && sx < gp.screenWidth + 2 * ts && sy > -2 * ts && sy < gp.screenHeight + 2 * ts;
    }

    public void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;   // persis kayak player.draw()

        int shadowW = ts - 20, shadowH = ts / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        BufferedImage img;
        int bob = 0;
        if (moving) {
            img = look.walk[dir][(animTick / 7) % RoyalWizardLook.WALK_FRAMES];
        } else {
            img = look.idle[dir];
            bob = (animTick / 24) % 2;   // tarikan napas: naik-turun 1 piksel
        }
        Gfx.Fx.sprite(g2, img, drawX, drawY + bob, size, size);

        int dx = x - gp.player.x, dy = y - gp.player.y;
        if (Math.abs(dx) < TAG_TILES * ts && Math.abs(dy) < TAG_TILES * ts) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            int tx = drawX + (size - fm.stringWidth(name)) / 2, ty = drawY - 2;   // di atas ujung topi
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(name, tx + 1, ty + 1);
            g2.setColor(new Color(160, 215, 255));
            g2.drawString(name, tx, ty);
        }
    }
}
