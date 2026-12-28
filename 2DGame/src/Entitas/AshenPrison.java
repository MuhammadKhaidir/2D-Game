package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import Main.GamePanel;

/**
 * Ashen Prison (skill Hellflame): langsung tanpa bola api. Sepuluh tiang arang jatuh dari atas SATU PER SATU
 * (berurutan memutar) dan menancap di tanah ngelilingi satu musuh, musuh dijepit (diam, nggak bisa gerak / nyerang),
 * tiang makin membara, terus MELEDAK: damage area ke semua musuh di sekitarnya, tiang pecah jadi serpihan,
 * bekas gosong tertinggal sebentar.
 *
 * Semua gambar dibuat lewat kode dengan blok piksel 3x3 yang nempel ke grid dunia (nggak getar waktu kamera gerak),
 * dibagi dua lapis supaya sangkar ngelilingi musuh: lapis belakang (tanah + tiang belakang) dan lapis depan
 * (tiang depan + api + serpihan). Dimiliki Hellflame, dijalankan dari Hellflame.update(), digambar lewat TileM.
 */
public class AshenPrison {

    public static final int BLAST_DAMAGE = 700;
    static final double BLAST_RADIUS_TILES = 1.6;

    private static final int BARS = 10;    // jumlah tiang sangkar

    // lama tiap tahap (tick, 40 tick = 1 detik)
    private static final int STAGGER = 4;  // jeda antar tiang mulai jatuh
    private static final int FALL = 10;    // lama satu tiang jatuh dari atas sampai nancep
    private static final int DROP = (BARS - 1) * STAGGER + FALL + 2, HOLD = 64, BURST = 42, SCORCH = 60;
    static final int JAIL_TICKS = DROP + HOLD;   // lama target dijepit sebelum meledak
    private static final int IDLE = 0, P_DROP = 1, P_HOLD = 2, P_BURST = 3, P_SCORCH = 4;

    private static final int PX = 3;       // 1 sel piksel = 3x3 layar (petak 48 = 16 sel)
    // jenis partikel
    private static final int K_EMBER = 0, K_SHARD = 1, K_SMOKE = 2, K_ASH = 3;

    private static final int CHAR0 = 0x1a1210, CHAR1 = 0x24160f, CHAR2 = 0x3f2b25, CHAR3 = 0x5a4036;

    private final GamePanel gp;
    private final Random rnd = new Random();
    private final List<double[]> parts = new ArrayList<>();   // x, y(tanah), z(tinggi), vx, vy, vz, umur, hidup, ukuran, jenis

    private int phase = IDLE, t;
    private Entity target;
    private double cx, cy;                 // titik kaki musuh yang dipenjara (dunia)
    private double rx, ry, barH;           // jari-jari sangkar (ellipse tanah) dan tinggi tiang
    private int startBar;                  // tiang pertama yang jatuh (sisanya menyusul memutar)
    private double spin;
    private int seed, baseSortY, offX, offY;
    private double blastR;
    private double gcx, gcy;               // cx, cy yang sudah di-snap ke grid (dipakai waktu menggambar)

    public AshenPrison(GamePanel gp) { this.gp = gp; }

    // ───────────────────────── Kendali ─────────────────────────

    /** Sedang berjalan (belum meledak). Bekas gosong setelah ledakan nggak dihitung. */
    public boolean isBusy() { return phase >= P_DROP && phase <= P_BURST; }

    /** Jatuhkan sangkar tiang ke sekeliling musuh t (musuh langsung dijepit). */
    public void start(Entity t) {
        cancel();
        target = t;
        sizeFor(t);
        trackTarget();
        phase = P_DROP;
        this.t = 0;
        spin = rnd.nextDouble() * Math.PI * 2;
        seed = rnd.nextInt(1000);
        startBar = rnd.nextInt(BARS);
        parts.clear();
        t.jailTicks = 3;
        gp.playSEAt((int) cx, (int) cy, "FireWhoosh.wav", 0.6f);
    }

    /** Batalkan tanpa ledakan (Hellflame gugur): musuh dilepas. */
    public void cancel() {
        release();
        phase = IDLE;
        target = null;
        parts.clear();
    }

    private void release() {
        if (target != null) target.jailTicks = 0;
    }

    private void sizeFor(Entity e) {
        int ts = gp.tileSize;
        if (e instanceof SkeletonKing) { rx = 2.1 * ts; barH = 4.3 * ts; }
        else if (e instanceof Golem || e instanceof Golemite) { rx = 1.55 * ts; barH = 3.3 * ts; }
        else { rx = 0.95 * ts; barH = 2.0 * ts; }
        ry = rx * 0.48;
    }

    private void trackTarget() {
        cx = target.x + target.solidArea.x + target.solidArea.width / 2.0;
        cy = target.y + target.solidArea.y + target.solidArea.height;
        baseSortY = target.y + gp.tileSize;
    }

    // ───────────────────────── Update ─────────────────────────

    public void update() {
        if (phase == IDLE) return;
        t++;
        spin += 0.035 + 0.07 * glow();
        updateParticles();
        switch (phase) {
            case P_DROP:
                if (!follow()) break;
                landBars();
                if (t >= DROP) go(P_HOLD);
                break;
            case P_HOLD:
                if (!follow()) break;
                holdSparks();
                if (t >= HOLD) startBurst();
                break;
            case P_BURST: updateBurst(); break;
            default: if (t >= SCORCH && parts.isEmpty()) phase = IDLE; break;
        }
    }

    private void go(int p) { phase = p; t = 0; }

    /** Ikuti musuh yang dipenjara dan tahan di tempat. false = musuh sudah mati, sangkar langsung meledak. */
    private boolean follow() {
        if (!Hellflame.isLiveEnemy(target)) { startBurst(); return false; }
        trackTarget();
        target.jailTicks = 3;
        return true;
    }

    /** Tick ke berapa tiang b mulai jatuh: berurutan memutar dari startBar. */
    private int dropStart(int b) { return ((b - startBar + BARS) % BARS) * STAGGER; }

    /** Tiang yang baru nancep: bunyi, percikan, debu. */
    private void landBars() {
        for (int b = 0; b < BARS; b++) {
            if (t != dropStart(b) + FALL) continue;
            double a = b * Math.PI * 2 / BARS;
            double bx = cx + Math.cos(a) * rx, by = cy + Math.sin(a) * ry;
            for (int i = 0; i < 7; i++) {
                double aa = rnd.nextDouble() * Math.PI * 2, sp = 0.6 + rnd.nextDouble() * 1.8;
                addPart(bx, by, 2, Math.cos(aa) * sp, Math.sin(aa) * sp * .6, 1.2 + rnd.nextDouble() * 2.2, 14 + rnd.nextInt(10), 1, K_EMBER);
            }
            for (int i = 0; i < 8; i++) {
                double aa = rnd.nextDouble() * Math.PI * 2, sp = 0.8 + rnd.nextDouble() * 1.6;
                addPart(bx, by, 1, Math.cos(aa) * sp, Math.sin(aa) * sp * .6, .25 + rnd.nextDouble() * .5, 12 + rnd.nextInt(8), 1, K_ASH);
            }
            gp.playSEAt((int) bx, (int) by, "GolemSmash.wav", 0.35f);
        }
    }

    /** Percikan api + abu yang naik di dalam sangkar selama tiang membara. */
    private void holdSparks() {
        double g = glow();
        if (rnd.nextDouble() < 0.35 + 0.6 * g) {
            double a = rnd.nextDouble() * Math.PI * 2, r = rx * (0.25 + rnd.nextDouble() * 0.65);
            addPart(cx + Math.cos(a) * r, cy + Math.sin(a) * r * .48, 0, 0, 0, .7 + rnd.nextDouble() * 1.1, 26 + rnd.nextInt(14), 1, K_EMBER);
        }
        if (rnd.nextDouble() < 0.25) {
            double a = rnd.nextDouble() * Math.PI * 2, r = rx * rnd.nextDouble();
            addPart(cx + Math.cos(a) * r, cy + Math.sin(a) * r * .48, 4, rnd.nextGaussian() * .15, 0, .35 + rnd.nextDouble() * .4, 40 + rnd.nextInt(20), 1, K_ASH);
        }
    }

    private void startBurst() {
        release();
        blastR = Math.max(BLAST_RADIUS_TILES * gp.tileSize, rx * 1.3);
        go(P_BURST);
    }

    private void updateBurst() {
        if (t == 1) {
            blast();
            gp.playSEAt((int) cx, (int) cy, "FireExplosion.wav");
            for (int i = 0; i < 28; i++) {
                double a = rnd.nextDouble() * Math.PI * 2, sp = 1.0 + rnd.nextDouble() * 2.2;
                addPart(cx, cy, rnd.nextDouble() * 24, Math.cos(a) * sp, Math.sin(a) * sp * .6, 2 + rnd.nextDouble() * 3.2,
                        26 + rnd.nextInt(20), rnd.nextInt(10) < 3 ? 2 : 1, K_EMBER);
            }
            for (int i = 0; i < BARS; i++) {                       // tiang pecah jadi serpihan arang
                double a = i * Math.PI * 2 / BARS;
                for (int k = 0; k < 3; k++) {
                    double sp = .6 + rnd.nextDouble() * 1.5;
                    addPart(cx + Math.cos(a) * rx, cy + Math.sin(a) * ry, rnd.nextDouble() * barH,
                            Math.cos(a) * sp, Math.sin(a) * sp * .6, 1 + rnd.nextDouble() * 2.6, 50 + rnd.nextInt(20),
                            rnd.nextInt(3) == 0 ? 2 : 1, K_SHARD);
                }
            }
        }
        if (t >= 5 && t <= 19 && t % 3 == 0) {                     // asap ledakan naik
            double a = rnd.nextDouble() * Math.PI * 2, r = blastR * .45 * rnd.nextDouble();
            addPart(cx + Math.cos(a) * r, cy + Math.sin(a) * r * .5, gp.tileSize * .6, rnd.nextGaussian() * .2, 0,
                    .5 + rnd.nextDouble() * .6, 40 + rnd.nextInt(24), 1, K_SMOKE);
        }
        if (t >= BURST) go(P_SCORCH);
    }

    /** Ledakan: semua musuh hidup yang kotak badannya kena lingkaran ledakan dapat BLAST_DAMAGE. */
    private void blast() {
        for (Entity m : gp.outsideMonsters()) blastHit(m);
        if (gp.guardians != null && gp.inOutsideWorld()) {          // tentara merah (kerajaan musuh) juga kena
            for (Guardian g : gp.guardians) if (g != null && g.isHostile()) blastHit(g);
        }
    }

    private void blastHit(Entity m) {
        if (!Hellflame.isLiveEnemy(m)) return;
        double bx = m.x + m.solidArea.x, by = m.y + m.solidArea.y;
        double mx = Math.max(Math.max(bx - cx, 0), cx - (bx + m.solidArea.width));
        double my = Math.max(Math.max(by - (cy - gp.tileSize / 2.0), 0), (cy - gp.tileSize / 2.0) - (by + m.solidArea.height));
        if (Math.hypot(mx, my) > blastR) return;
        int blast = gp.heroRoster.gear(Main.HeroRoster.Hero.HELLFLAME).scaleDamage(BLAST_DAMAGE);
        m.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.HELLFLAME);
        m.takeDamageFromGuardian(blast, null);
        if (m.life > 0 && !m.isDead) m.noRewardKill = false;
    }

    private void addPart(double x, double y, double z, double vx, double vy, double vz, int life, int size, int kind) {
        parts.add(new double[]{x, y, z, vx, vy, vz, 0, life, size, kind});
    }

    private void updateParticles() {
        for (Iterator<double[]> it = parts.iterator(); it.hasNext(); ) {
            double[] p = it.next();
            if (++p[6] >= p[7]) { it.remove(); continue; }
            p[0] += p[3];
            p[1] += p[4];
            p[2] += p[5];
            int kind = (int) p[9];
            if (kind == K_EMBER) p[5] -= 0.2;
            else if (kind == K_SHARD) {
                p[5] -= 0.4;
                if (p[2] < 0) {                                       // jatuh ke tanah: mantul sekali, lalu diam
                    p[2] = 0;
                    p[5] = -p[5] * 0.35;
                    p[3] *= 0.5;
                    p[4] *= 0.5;
                    if (Math.abs(p[5]) < 0.7) { p[5] = 0; p[3] = 0; p[4] = 0; }
                }
            }
        }
    }

    /** Seberapa membara tiang saat ini (0..1). */
    private double glow() {
        switch (phase) {
            case P_DROP: return 0.22 + 0.22 * Math.min(1, t / (double) DROP);
            case P_HOLD: { double p = t / (double) HOLD; return Math.min(1, 0.38 + 0.6 * p * p + 0.05 * Math.sin(t * 0.8)); }
            case P_BURST: return 1;
            default: return 0.3;
        }
    }

    // ───────────────────────── Posisi gambar (TileM) ─────────────────────────

    public boolean isVisible() {
        if (phase == IDLE || gp.player == null) return false;
        int m = gp.tileSize * 6;
        return onScreen(cx, cy, m);
    }

    private boolean onScreen(double wx, double wy, int m) {
        int sx = (int) wx - gp.player.x + gp.player.screenX, sy = (int) wy - gp.player.y + gp.player.screenY;
        return sx > -m && sx < gp.screenWidth + m && sy > -m && sy < gp.screenHeight + m;
    }

    /** Lapis belakang: tepat di belakang musuh. */
    public int sortBack() { return baseSortY - 2; }

    /** Lapis depan: tepat di depan musuh; ledakan menutupi semua yang berdiri dekat di depannya. */
    public int sortFront() {
        return phase == P_BURST ? baseSortY + gp.tileSize * 3 : baseSortY + 2;
    }

    // ───────────────────────── Gambar ─────────────────────────

    private void begin() {
        offX = gp.player.x - gp.player.screenX;
        offY = gp.player.y - gp.player.screenY;
        gcx = Math.round(cx / PX) * (double) PX;
        gcy = Math.round(cy / PX) * (double) PX;
    }

    private static final Map<Integer, Color> COLORS = new HashMap<>();

    private static Color color(int rgb, int alpha) {
        alpha = Math.max(0, Math.min(255, alpha)) & 0xF8;
        int key = (alpha << 24) | (rgb & 0xFFFFFF);
        Color c = COLORS.get(key);
        if (c == null) { c = new Color(rgb & 0xFFFFFF | (alpha << 24), true); COLORS.put(key, c); }
        return c;
    }

    /** Persegi w x h sel di titik dunia (wx, wy), nempel ke grid dunia. */
    private void cell(Graphics2D g, double wx, double wy, int w, int h) {
        int gx = Math.floorDiv((int) Math.floor(wx), PX) * PX - offX;
        int gy = Math.floorDiv((int) Math.floor(wy), PX) * PX - offY;
        g.fillRect(gx, gy, w * PX, h * PX);
    }

    private void dot(Graphics2D g, double wx, double wy, int rgb, int alpha) {
        g.setColor(color(rgb, alpha));
        cell(g, wx, wy, 1, 1);
    }

    private static int ember(double g) {
        return g < .25 ? 0x8a1f0c : g < .5 ? 0xd8381a : g < .78 ? 0xff7a1c : g < .94 ? 0xffc83c : 0xfff2b0;
    }

    private static double ease(double p) { return 1 - (1 - p) * (1 - p); }

    private static double hf(int a, int b, int c) {
        int h = a * 374761393 + b * 668265263 + c * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65536.0;
    }

    /** Elips terisi dari blok blk x blk sel (blok kasar = kelihatan lebih "piksel"). */
    private void fillEllipse(Graphics2D g, double ex, double ey, double r1, double r2, int rgb, int alpha, int blk) {
        if (r1 < PX || r2 < PX) return;
        int b = PX * blk;
        double ax = Math.round(ex / b) * (double) b, ay = Math.round(ey / b) * (double) b;
        int nx = (int) (r1 / b) + 1, ny = (int) (r2 / b) + 1;
        g.setColor(color(rgb, alpha));
        for (int j = -ny; j <= ny; j++) {
            for (int i = -nx; i <= nx; i++) {
                double dx = i * b / r1, dy = j * b / r2;
                if (dx * dx + dy * dy > 1) continue;
                cell(g, ax + i * b, ay + j * b, blk, blk);
            }
        }
    }

    /** Lingkaran kecil dari blok (bola api, asap). rBlocks dalam satuan blok. */
    private void disc(Graphics2D g, double wx, double wy, double rBlocks, int blk, int rgb, int alpha) {
        if (rBlocks < 0.5) return;
        int b = PX * blk;
        double ax = Math.round(wx / b) * (double) b, ay = Math.round(wy / b) * (double) b;
        int n = (int) Math.ceil(rBlocks);
        g.setColor(color(rgb, alpha));
        for (int j = -n; j <= n; j++) {
            for (int i = -n; i <= n; i++) {
                if (i * i + j * j > rBlocks * rBlocks + 0.4) continue;
                cell(g, ax + i * b, ay + j * b, blk, blk);
            }
        }
    }

    public void drawBack(Graphics2D g) {
        if (phase == IDLE) return;
        begin();
        switch (phase) {
            case P_DROP:
            case P_HOLD: {
                double grow = phase == P_HOLD ? 1 : ease(Math.min(1, t / 12.0));
                drawHalo(g, grow);
                drawSigil(g, grow, 255, false);
                drawLandMarks(g);
                drawBars(g, false);
                drawRing(g, false);
                break;
            }
            case P_BURST:
                if (t < 10) drawSigil(g, 1 + t * 0.03, (int) (255 * (1 - t / 10.0)), true);
                drawScorch(g, Math.min(1, t / 8.0));
                drawShock(g);
                break;
            default:
                drawScorch(g, 1 - t / (double) SCORCH);
                break;
        }
    }

    public void drawFront(Graphics2D g) {
        if (phase == IDLE) return;
        begin();
        switch (phase) {
            case P_DROP:
            case P_HOLD:
                drawBars(g, true);
                drawRing(g, true);
                break;
            case P_BURST: drawBlast(g); break;
            default: break;
        }
        drawParticles(g);
    }

    /** Cahaya oranye di tanah sekitar sangkar (3 lapis elips bertingkat). */
    private void drawHalo(Graphics2D g, double grow) {
        double fl = (0.55 + 0.45 * glow()) * (0.85 + 0.15 * Math.sin(t * 0.5));
        for (int k = 3; k >= 1; k--) {
            double s = 1.0 + k * 0.28;
            fillEllipse(g, gcx, gcy, rx * 1.22 * s * grow, ry * 1.22 * s * grow, 0xff6a1a, (int) (14 * fl * (4 - k) + 4), 2);
        }
    }

    /** Segel di tanah: cincin putus-putus yang berputar + bintang segi enam + cincin dalam. */
    private void drawSigil(Graphics2D g, double scale, int alpha, boolean flare) {
        double r1 = rx * 1.22 * scale, r2 = ry * 1.22 * scale;
        if (r1 < PX * 2) return;
        double glow = flare ? 1 : glow();
        int hot = ember(glow);
        int nx = (int) (r1 / PX) + 1, ny = (int) (r2 / PX) + 1;
        for (int j = -ny; j <= ny; j++) {
            for (int i = -nx; i <= nx; i++) {
                double dx = i * PX / r1, dy = j * PX / r2, d = Math.hypot(dx, dy);
                if (d > 1) continue;
                if (d >= 0.86) {
                    double ang = Math.atan2(dy, dx) + spin;
                    int dash = (int) Math.floor(ang * 14 / (Math.PI * 2)) & 1;
                    dot(g, gcx + i * PX, gcy + j * PX, dash == 0 ? hot : CHAR1, alpha * 9 / 10);
                } else if (d >= 0.78) {
                    dot(g, gcx + i * PX, gcy + j * PX, CHAR0, alpha * 8 / 10);
                } else if (d >= 0.34 && d < 0.40) {
                    dot(g, gcx + i * PX, gcy + j * PX, hot, alpha * 8 / 10);
                } else {
                    dot(g, gcx + i * PX, gcy + j * PX, CHAR0, alpha * 3 / 10);
                }
            }
        }
        // bintang segi enam (dua segitiga) yang berputar berlawanan arah
        double a0 = -spin * 1.3;
        for (int tri = 0; tri < 2; tri++) {
            for (int k = 0; k < 3; k++) {
                double aa = a0 + (tri * 60 + k * 120) * Math.PI / 180, bb = a0 + (tri * 60 + (k + 1) * 120) * Math.PI / 180;
                double x1 = Math.cos(aa) * 0.76 * r1, y1 = Math.sin(aa) * 0.76 * r2;
                double x2 = Math.cos(bb) * 0.76 * r1, y2 = Math.sin(bb) * 0.76 * r2;
                int steps = (int) (Math.hypot(x2 - x1, y2 - y1) / PX) + 1;
                g.setColor(color(hot, alpha * 9 / 10));
                for (int s = 0; s <= steps; s++) {
                    double f = s / (double) steps;
                    cell(g, gcx + x1 + (x2 - x1) * f, gcy + y1 + (y2 - y1) * f, 1, 1);
                }
            }
        }
    }

    /** Tanda di tanah: titik bidik merah sebelum tiang jatuh, bekas hantaman sesudah tiang nancep. */
    private void drawLandMarks(Graphics2D g) {
        for (int b = 0; b < BARS; b++) {
            double a = b * Math.PI * 2 / BARS;
            double bx = gcx + Math.cos(a) * rx, by = gcy + Math.sin(a) * ry;
            int since = phase == P_HOLD ? 99 : t - (dropStart(b) + FALL);
            if (since < 0) {                                   // belum jatuh: bidikan membesar menjelang hantaman
                double p = Math.max(0, Math.min(1, (t - dropStart(b)) / (double) FALL));
                fillEllipse(g, bx, by, PX * (1.5 + 2.5 * p), PX * (0.8 + 1.2 * p), 0xd8381a, (int) (120 + 110 * p), 1);
            } else {                                           // sudah nancep: bekas arang + kilat singkat
                fillEllipse(g, bx, by, PX * 4.5, PX * 2.2, CHAR0, 150, 1);
                if (since < 6) fillEllipse(g, bx, by, PX * (4 + since), PX * (2 + since * .5), 0xffc83c, 200 - since * 30, 1);
            }
        }
    }

    /** Tiang arang. front=true: tiang di sisi depan musuh; false: di sisi belakang. */
    private void drawBars(Graphics2D g, boolean front) {
        double glow = glow();
        int crack = ember(glow), crackDim = ember(glow * 0.75);
        boolean shudder = phase == P_HOLD && t > HOLD - 16;
        boolean white = phase == P_HOLD && t > HOLD - 8 && (t & 1) == 0;
        double dropH = barH + gp.tileSize * 3.5;               // tinggi awal tiang di atas tanah
        for (int i = 0; i < BARS; i++) {
            double a = i * Math.PI * 2 / BARS, s = Math.sin(a);
            if ((s > 0.01) != front) continue;
            int rows = (int) (barH / PX);
            double lift = 0, alpha = 1;                        // lift = jarak tiang masih melayang di atas tanah
            int since = 99;
            boolean falling = false;
            if (phase == P_DROP) {
                since = t - (dropStart(i) + FALL);
                double p = (t - dropStart(i)) / (double) FALL;
                if (p <= 0) continue;                          // belum giliran
                if (p < 1) { lift = dropH * (1 - p * p); alpha = Math.min(1, p * 6); falling = true; }
            }
            double by = gcy + s * ry - lift;
            double bx = gcx + Math.cos(a) * rx - PX * 1.5;
            if (shudder && ((t + i) / 2) % 2 == 1) bx += (i % 2 == 0 ? PX : -PX);
            if (since >= 0 && since < 4) bx += (since % 2 == 0 ? PX : -PX);   // getar sesaat setelah nancep
            double top = by - rows * PX;
            int al = (int) (255 * alpha);
            g.setColor(color(CHAR3, al)); cell(g, bx, top + PX, 1, rows - 1);
            g.setColor(color(CHAR2, al)); cell(g, bx + PX, top, 1, rows);
            g.setColor(color(CHAR1, al)); cell(g, bx + 2 * PX, top + PX, 1, rows - 1);
            int tip = white ? 0xfff2b0 : crack;
            dot(g, bx + PX, top, tip, al);
            dot(g, bx + PX, by - PX, falling ? 0xfff2b0 : tip, al);     // ujung bawah: putih panas waktu jatuh, membara waktu nancep
            if (falling) {
                dot(g, bx + PX, by, 0xffc83c, al);
                dot(g, bx + PX, by + PX, 0xff7a1c, al * 3 / 4);
            }
            dot(g, bx, by - PX, crackDim, Math.min(220, al));
            dot(g, bx + 2 * PX, by - PX, crackDim, Math.min(220, al));
            for (int r = 1; r < rows - 1; r++) {
                int fromBottom = rows - 1 - r;
                if ((fromBottom + i * 3) % 5 == 0) dot(g, bx + PX, by - (fromBottom + 1) * PX, white ? 0xfff2b0 : crack, al);
                else if ((fromBottom + i * 2) % 9 == 0) dot(g, bx, by - (fromBottom + 1) * PX, crackDim, Math.min(230, al));
                else if ((fromBottom + i) % 11 == 0) dot(g, bx + 2 * PX, by - (fromBottom + 1) * PX, crackDim, Math.min(200, al));
            }
        }
    }

    /** Cincin penghubung di ujung atas tiang (bikin kelihatan seperti sangkar). */
    private void drawRing(Graphics2D g, boolean front) {
        double alpha;
        if (phase == P_HOLD) alpha = 1;
        else if (phase == P_DROP && t > DROP - 8) alpha = (t - (DROP - 8)) / 8.0;
        else return;
        double glow = glow();
        int hot = ember(glow);
        int n = (int) (Math.PI * 2 * rx / PX);
        for (int k = 0; k < n; k++) {
            double ang = k * Math.PI * 2 / n, s = Math.sin(ang);
            if ((s > 0.01) != front) continue;
            boolean lit = ((k + t / 3) / 3) % 2 == 0;
            dot(g, gcx + Math.cos(ang) * rx, gcy + s * ry - barH, lit ? hot : CHAR1, (int) (230 * alpha));
        }
    }

    /** Ledakan: kilatan, bola api bertingkat warna yang membesar lalu mendingin dan menyusut. */
    private void drawBlast(Graphics2D g) {
        double vis = blastR * 0.8;
        double zc = gp.tileSize * 0.75 + t * 0.5;
        double fx = cx, fy = cy - zc;
        if (t <= 4) fillEllipse(g, cx, cy - gp.tileSize * 0.3, vis * 0.8, vis * 0.6, 0xfff2c0, (int) (120 * (1 - t / 4.0)), 2);
        double r = vis * ease(Math.min(1, t / 11.0));
        double fade = Math.max(0, (t - 14) / (BURST - 14.0));
        if (r < PX * 2) return;
        int b = PX * 2;
        double ax = Math.round(fx / b) * (double) b, ay = Math.round(fy / b) * (double) b;
        int n = (int) (r / b) + 2;
        int tq = t >> 1;
        for (int j = -n; j <= n; j++) {
            for (int i = -n; i <= n; i++) {
                double dx = i * b, dy = j * b / 0.9;
                double dist = Math.hypot(dx, dy);
                double ang = Math.atan2(dy, dx);
                double re = r * (1 + 0.12 * Math.sin(ang * 5 + t * 0.3) + 0.08 * Math.sin(ang * 3 - t * 0.2));
                double d = dist / re;
                if (d > 1.05) continue;
                double v = d * 0.9 + (hf(i, j, tq + seed) - 0.5) * 0.34 * d + fade * 0.85;
                if (v >= 1) continue;
                int rgb = v < .22 ? 0xfff6c8 : v < .42 ? 0xffd84a : v < .62 ? 0xff9a22 : v < .80 ? 0xe5461c : v < .92 ? 0x9c2410 : 0x3a1812;
                g.setColor(color(rgb, v > .92 ? 200 : 255));
                cell(g, ax + i * b, ay + j * b, 2, 2);
            }
        }
    }

    /** Gelombang kejut yang melebar di tanah. */
    private void drawShock(Graphics2D g) {
        for (int w = 0; w < 2; w++) {
            int tt = t - w * 4;
            if (tt <= 0) continue;
            double rr = blastR * ease(Math.min(1, tt / 14.0));
            if (rr < PX * 2) continue;
            double fade = Math.max(0, 1 - tt / (double) BURST * 1.1);
            if (fade <= 0) continue;
            int n = (int) (Math.PI * 2 * rr / PX * 1.3) + 8;
            int col = ember(Math.max(0, fade * (w == 0 ? 1.0 : 0.8)));
            g.setColor(color(col, (int) (240 * fade)));
            for (int k = 0; k < n; k++) {
                double ang = k * Math.PI * 2 / n;
                cell(g, gcx + Math.cos(ang) * rr, gcy + Math.sin(ang) * rr * 0.5, 1, 1);
                cell(g, gcx + Math.cos(ang) * (rr - PX), gcy + Math.sin(ang) * (rr - PX) * 0.5, 1, 1);
            }
        }
    }

    /** Bekas gosong di tanah: bercak gelap bertepi kasar + retakan membara yang meredup. a = 0..1. */
    private void drawScorch(Graphics2D g, double a) {
        if (a <= 0) return;
        double r1 = blastR * 0.8, r2 = r1 * 0.5;
        double heat = phase == P_BURST ? 1 : Math.max(0, 1 - t / (SCORCH * 0.8));
        int nx = (int) (r1 / PX) + 1, ny = (int) (r2 / PX) + 1;
        for (int j = -ny; j <= ny; j++) {
            for (int i = -nx; i <= nx; i++) {
                double dx = i * PX / r1, dy = j * PX / r2, d = Math.hypot(dx, dy);
                double noise = hf(i, j, seed);
                double edge = d + (noise - 0.5) * 0.35;
                if (edge > 1) continue;
                double ang = Math.atan2(dy, dx);
                boolean crack = d > 0.15 && d < 0.92 && noise > 0.3 && Math.abs(Math.sin(ang * 4.5 + seed)) < 0.07;
                if (crack && heat > 0.05) dot(g, gcx + i * PX, gcy + j * PX, ember(heat * (0.9 - d * 0.5)), (int) (255 * a));
                else dot(g, gcx + i * PX, gcy + j * PX, CHAR0, (int) ((edge < 0.55 ? 170 : 105) * a));
            }
        }
    }

    private void drawParticles(Graphics2D g) {
        for (double[] p : parts) {
            double f = p[6] / p[7];
            int size = (int) p[8], kind = (int) p[9];
            double wx = p[0], wy = p[1] - p[2];
            switch (kind) {
                case K_EMBER: {
                    int rgb = f < .3 ? 0xffe27a : f < .6 ? 0xff8a22 : f < .85 ? 0xd8381a : 0x7a1c0c;
                    g.setColor(color(rgb, f > .8 ? 170 : 255));
                    cell(g, wx, wy, size, size);
                    break;
                }
                case K_SHARD: {
                    int a = f > .75 ? (int) (255 * (1 - (f - .75) / .25)) : 255;
                    g.setColor(color(size > 1 ? CHAR2 : CHAR1, a));
                    cell(g, wx, wy, size, size);
                    if (p[6] < 9) dot(g, wx, wy, 0xff8a22, a);
                    break;
                }
                case K_SMOKE:
                    disc(g, wx, wy, 1.5 + f * 2.5, 2, f < .35 ? 0x3a2a26 : 0x645a56, (int) (150 * (1 - f)));
                    break;
                default:
                    dot(g, wx, wy, 0x9a8f88, (int) (190 * (1 - f)));
                    break;
            }
        }
    }
}
