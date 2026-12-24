package Entitas;

import java.awt.Rectangle;

import Main.GamePanel;

/**
 * Gerak penyerbu kastil (Skeleton dan Slime). Logikanya sama kayak Guardian.chaseStep waktu ngejar musuh:
 * lurus ke target dulu (tiap sumbu dicek sendiri, jadi kalau satu sumbu mentok dia tetap nyusur di sumbu satunya),
 * dan kalau buntu total dia belok DIAGONAL memutari halangan: coba serong 45, 90, lalu 135 derajat ke satu sisi, baru sisi
 * satunya. Sisi yang berhasil diingat (detourSide) dan dipertahankan DETOUR_HOLD tick, supaya nggak bolak-balik di tepi objek.
 *
 * Halangan = collision dunia (pohon, batu, tembok, air, badan Guardian) + badan player + monster lain (sesama penyerbu saling
 * tembus, kayak sesama Guardian, supaya kerumunan nggak saling kunci). Kalau badannya sudah
 * terlanjur numpuk dengan yang lain, dia tetap boleh gerak asal menjauh, jadi nggak pernah nyangkut selamanya.
 */
public final class RaiderPathing {

    private static final int DETOUR_HOLD = 30;      // bertahan di sisi belok yang sama segini tick sampai jalur lurus bebas
    private static final int CLEAR_LOOKAHEAD = 6;   // jalur lurus dianggap bebas kalau 6 piksel ke depan (tiap sumbu) kosong
    private static final double MIN_AXIS_SHARE = 0.25;   // sumbu dihitung di cek jalur lurus kalau >= 25% dari panjang vektor ke target

    private final GamePanel gp;
    private final Entity self;

    private double accX = 0, accY = 0;   // sisa pecahan piksel (speed 1.5 dst.), ditabung ke tick berikutnya
    private int detourTicks = 0;         // > 0 = lagi komit memutari halangan
    private int detourSide = 1;          // sisi belok: +1 / -1

    /** Arah gerak terakhir yang berhasil (lurus ke target, atau serong kalau lagi memutar). Dipakai pemanggil buat menghadap. */
    public int faceDX = 0, faceDY = 0;

    public RaiderPathing(GamePanel gp, Entity self) {
        this.gp = gp;
        this.self = self;
    }

    /**
     * Satu langkah ke target. (tx, ty) = vektor dari penyerbu ke target, speed = piksel per tick.
     * Return false = buntu di semua arah (pemanggil sebaiknya diam / animasi idle, dicoba lagi di tick berikutnya).
     */
    public boolean step(int tx, int ty, double speed) {
        if (detourTicks > 0) {
            // Lagi memutar: tetap di sisi yang sama sampai jalur lurus benar-benar bebas di KEDUA sumbu.
            if (straightClear(tx, ty) && moveToward(tx, ty, speed, false)) {
                detourTicks = 0;
                faceDX = tx;
                faceDY = ty;
                return true;
            }
            detourTicks--;
        } else {
            if (moveToward(tx, ty, speed, false)) {
                faceDX = tx;
                faceDY = ty;
                return true;
            }
            // Mulai memutar. Sisi pertama = yang gesernya searah offset target; target lurus sejajar = pakai sisi yang diingat.
            int pref = Integer.signum(tx) * Integer.signum(ty) * (Math.abs(tx) >= Math.abs(ty) ? 1 : -1);
            if (pref != 0) detourSide = pref;
        }
        for (int pass = 0; pass < 2; pass++) {
            int side = pass == 0 ? detourSide : -detourSide;
            for (int deg = 45; deg <= 135; deg += 45) {
                double a = Math.toRadians(deg * side);
                int vx = (int) Math.round(tx * Math.cos(a) - ty * Math.sin(a));
                int vy = (int) Math.round(tx * Math.sin(a) + ty * Math.cos(a));
                if (moveToward(vx, vy, speed, true)) {
                    detourSide = side;
                    detourTicks = DETOUR_HOLD;
                    faceDX = vx;
                    faceDY = vy;
                    return true;
                }
            }
        }
        detourTicks = 0;
        return false;
    }

    /** True kalau jalur lurus ke target bebas di KEDUA sumbu sejauh CLEAR_LOOKAHEAD piksel (bukan cuma salah satu sumbu). */
    private boolean straightClear(int tx, int ty) {
        // Sumbu yang cuma nyumbang sedikit ke arah target (misal target hampir lurus horizontal, ty = -4) nggak ikut dicek,
        // kalau nggak, halangan kecil di sumbu itu bikin jalur lurus selalu dianggap buntu dan penyerbu mundur terus.
        double len = Math.hypot(tx, ty);
        int sx = Math.abs(tx) >= len * MIN_AXIS_SHARE ? Integer.signum(tx) : 0;
        int sy = Math.abs(ty) >= len * MIN_AXIS_SHARE ? Integer.signum(ty) : 0;
        return (sx == 0 || !blockedAt(self.x + sx * CLEAR_LOOKAHEAD, self.y))
                && (sy == 0 || !blockedAt(self.x, self.y + sy * CLEAR_LOOKAHEAD));
    }

    /**
     * Satu tick jalan ke arah (tx, ty). Tiap sumbu dicek sendiri, jadi kalau satu sumbu mentok tetap meluncur di sumbu satunya.
     * strict = true (dipakai buat percobaan belok): semua sumbu yang berarti harus bebas, nggak boleh cuma menyelip di satu sumbu.
     * Tanpa ini, belok serong 45 derajat yang satu sumbunya mentok cuma menggeser penyerbu menyusur tembok, dianggap "berhasil",
     * dan sisi belok satunya nggak pernah dicoba (penyerbu goyang bolak-balik 1 piksel di tempat).
     */
    private boolean moveToward(int tx, int ty, double speed, boolean strict) {
        double len = Math.hypot(tx, ty);
        if (len < 1) return false;
        if (strict) {
            int sx = Math.abs(tx) >= len * MIN_AXIS_SHARE ? Integer.signum(tx) : 0;
            int sy = Math.abs(ty) >= len * MIN_AXIS_SHARE ? Integer.signum(ty) : 0;
            if ((sx != 0 && blockedAt(self.x + sx, self.y)) || (sy != 0 && blockedAt(self.x, self.y + sy))) return false;
        }
        double step = Math.min(speed, len);
        accX += tx / len * step;
        accY += ty / len * step;
        int mx = (int) accX, my = (int) accY;      // dibulatkan ke arah nol, jadi nggak pernah kebablasan
        accX -= mx;
        accY -= my;
        if (mx == 0 && my == 0) {                  // jalan pelan, belum genap 1 piksel: bukan mentok, KECUALI piksel berikutnya memang buntu
            boolean free = (tx != 0 && !blockedAt(self.x + Integer.signum(tx), self.y))
                    || (ty != 0 && !blockedAt(self.x, self.y + Integer.signum(ty)));
            if (!free) {
                accX = 0;
                accY = 0;
                return false;
            }
            return true;
        }
        int movedX = stepAxis(mx, true), movedY = stepAxis(my, false);
        if (movedX == 0 && movedY == 0) {
            accX = 0;
            accY = 0;
            return false;
        }
        return true;
    }

    /** Geser satu sumbu `amount` piksel, satu per satu, berhenti di piksel terakhir yang masih bebas. Return jarak yang berhasil. */
    private int stepAxis(int amount, boolean horizontal) {
        int sign = Integer.signum(amount), moved = 0;
        for (int i = 0; i < Math.abs(amount); i++) {
            int nx = horizontal ? self.x + sign : self.x, ny = horizontal ? self.y : self.y + sign;
            if (blockedAt(nx, ny)) break;
            self.x = nx;
            self.y = ny;
            moved += sign;
        }
        return moved;
    }

    private boolean blockedAt(int nx, int ny) {
        return gp.colision.isBlockedByWorld(self, nx, ny) || blockedByBodies(nx, ny);
    }

    /** True kalau penyerbu, andai berdiri di (nx, ny), nabrak badan player atau monster hidup lain (selain sesama penyerbu). */
    private boolean blockedByBodies(int nx, int ny) {
        Rectangle cur = box(self, self.x, self.y);
        Rectangle next = box(self, nx, ny);
        if (!gp.player.isDead && bodyHits(cur, next, box(gp.player, gp.player.x, gp.player.y))) return true;
        if (!gp.inOutsideWorld()) {                           // di dalam rumah / domain: yang jadi penghalang monster domain
            for (Entity m : gp.heroEscort.domainMonsters()) {
                if (m != self && bodyHits(cur, next, box(m, m.x, m.y))) return true;
            }
            return false;
        }
        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (m == null || m == self || m.isDead || m.life <= 0 || m.solidArea == null) continue;
                if (m instanceof Golem && !((Golem) m).isAlive()) continue;
                if (isRaider(m)) continue;   // sesama penyerbu saling tembus (kayak sesama Guardian), jadi kerumunan nggak saling kunci
                if (bodyHits(cur, next, box(m, m.x, m.y))) return true;
            }
        }
        return false;
    }

    private static boolean isRaider(Entity e) {
        return (e instanceof Skeleton && ((Skeleton) e).isCastleRaidRaider())
                || (e instanceof monster && ((monster) e).isCastleRaidRaider())
                || (e instanceof SkeletonKing && ((SkeletonKing) e).isCastleRaidRaider())
                || (e instanceof ZombieJuggernaut && ((ZombieJuggernaut) e).isCastleRaidRaider());
    }

    private static Rectangle box(Entity e, int worldX, int worldY) {
        return new Rectangle(worldX + e.solidArea.x, worldY + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    /** Nabrak kalau kotak berikutnya tumpang tindih; kalau sudah terlanjur numpuk, cuma yang makin mendekat yang dihitung nabrak. */
    private static boolean bodyHits(Rectangle cur, Rectangle next, Rectangle other) {
        if (!next.intersects(other)) return false;
        if (!cur.intersects(other)) return true;
        double dn = Math.hypot(next.getCenterX() - other.getCenterX(), next.getCenterY() - other.getCenterY());
        double dc = Math.hypot(cur.getCenterX() - other.getCenterX(), cur.getCenterY() - other.getCenterY());
        return dn < dc;
    }
}
