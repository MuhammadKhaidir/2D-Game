package Entitas;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Kapak lempar Juggernaut (konsep Executioner di Clash Royale): kapak melesat lurus sambil berputar, berbalik di ujung
 * jangkauan (atau kalau nabrak tembok / pohon), lalu terbang kembali ke tangan Juggernaut yang posisinya diikuti terus.
 * Gambarnya kapak Battle Axe yang sama dengan yang dipegang player dan Juggernaut (layer AxeSwing), selama berputar
 * dikelilingi efek whirlwind: corong angin di tanah, busur angin berputar di sekitar kapak, dan debu yang terbawa angin.
 *
 * Setiap musuh yang tersapu (radius HIT_TILES, diukur ke tepi badan) kena DAMAGE area dan terpental menjauhi Juggernaut,
 * kecuali boss (lihat isBoss). Satu musuh kena maksimal sekali di jalan pergi dan sekali di jalan pulang.
 * Kill dari kapak tidak memberi reward ke player (sama seperti hantaman Juggernaut yang lain, lihat Juggernaut.hurt).
 *
 * Dikelola oleh Juggernaut: launch() waktu kapak lepas, update() tiap tick, draw() bareng badannya.
 */
final class JuggernautAxe {

    // ---- angka gampang diubah di sini
    static final int DAMAGE = 300;                          // damage tiap sapuan (jalan pergi & pulang dihitung terpisah)
    static final double HIT_TILES = 1.05;                   // radius sapuan kapak, diukur ke tepi badan musuh
    private static final double OUT_SPEED = 15.0;           // px per tick waktu baru dilempar (FPS 40)
    private static final double TURN_SPEED = 3.0;           // makin lambat sampai segini di ujung jangkauan
    private static final double BACK_SPEED_START = 3.0;     // laju awal waktu berbalik, lalu makin cepat
    private static final double BACK_SPEED_MAX = 15.0;
    private static final double BACK_ACCEL = 0.5;
    private static final double SPIN = 0.65;                // radian per tick (sekitar 4 putaran per detik)
    private static final double LIFT_TILES = 0.45;          // tinggi terbang di atas tanah
    private static final double CATCH_TILES = 0.55;         // sedekat ini ke badan Juggernaut = tertangkap
    private static final double WALL_FREE_TILES = 1.0;      // awal lemparan bebas cek tembok (kalau Juggernaut mepet tembok)
    private static final double LOST_TILES = 40;            // Juggernaut pindah sejauh ini (warp) = kapak langsung dianggap balik
    private static final int MAX_TICKS = 300;               // pengaman: terbang selama ini = dianggap balik
    private static final double KNOCK_TILES = 1.7;          // total jarak terpental
    private static final int KNOCK_TICKS = 12;              // lama terpental (makin lama makin pelan)
    private static final int TRAIL = 6;                     // jumlah bayangan di belakang kapak
    private static final Rectangle WALL_BOX = new Rectangle(-6, -6, 12, 12);

    // ---- gambar kapak (layer kapak player; dipakai juga Juggernaut lewat JuggernautLook)
    private static final String SPRITE_PATH = "/Aset/RightAxeSwing (4).png";   // frame kapak bersih, tanpa busur tebasan
    private static final double SIZE_MUL = 1.4;             // ukuran kapak terbang dibanding kapak di tangan (1.0 = sama)
    private static BufferedImage spriteImg;

    // ---- whirlwind
    private static final double WIND_SPIN = 0.38;           // radian per tick, kecepatan putar busur angin
    private static final int FUNNEL_RINGS = 5;              // jumlah cincin corong angin di tanah
    private static final int WIND_ARCS = 3;                 // jumlah lapis busur angin di sekeliling kapak
    private static final int TAIL_SEGS = 5;                 // tiap busur punya ekor sepanjang ini segmen (makin ujung makin pudar)
    private static final double TAIL_STEP = 0.28;           // radian per segmen ekor
    private static final int WIND_MAX = 48;                 // batas partikel debu angin
    private static final BasicStroke[] TAIL_STROKE = new BasicStroke[TAIL_SEGS];
    private static final BasicStroke FUNNEL_STROKE = new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    static {
        for (int i = 0; i < TAIL_SEGS; i++)
            TAIL_STROKE[i] = new BasicStroke(Math.max(1f, 3.4f - i * 0.6f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    private enum Phase { IDLE, OUT, BACK }

    /** Musuh yang lagi terpental: digeser sedikit demi sedikit searah (ux, uy), berhenti kalau mentok tembok. */
    private static final class Push {
        final Entity e;
        double ux, uy, ax, ay, carry;
        int tick;

        Push(Entity e, double ux, double uy) {
            this.e = e;
            reset(ux, uy);
        }

        void reset(double ux, double uy) {
            this.ux = ux;
            this.uy = uy;
            ax = ay = carry = 0;
            tick = 0;
        }
    }

    private final GamePanel gp;
    private final Random rnd = new Random();
    private Phase phase = Phase.IDLE;
    private double x, y;                                    // titik tengah kapak di tanah (koordinat dunia)
    private double dirX, dirY;                              // arah lempar (vektor satuan)
    private double range, travelled;
    private double backSpeed;
    private double angle;
    private int age;
    private final IdentityHashMap<Entity, Boolean> hitOut = new IdentityHashMap<>();
    private final IdentityHashMap<Entity, Boolean> hitBack = new IdentityHashMap<>();
    private final double[][] trail = new double[TRAIL][3];  // x, y, sudut (yang terbaru di index trailHead - 1)
    private int trailHead = 0, trailLen = 0;
    private final List<Push> pushes = new ArrayList<>();
    private final List<double[]> sparks = new ArrayList<>(); // x, y, vx, vy, sisa umur
    private final List<double[]> wind = new ArrayList<>();   // pusat x, pusat y (dunia), sudut, radius, sisa umur, umur awal
    private int catchFx = 0;
    private double catchX, catchY;
    private int hitSoundCooldown = 0;

    JuggernautAxe(GamePanel gp) {
        this.gp = gp;
    }

    boolean isActive() { return phase != Phase.IDLE; }

    /** Boss tidak ikut terpental. Golem juga: dia berat dan memang sengaja tanpa knockback (lihat Golem.java). */
    static boolean isBoss(Entity e) {
        return e instanceof SkeletonKing || e instanceof Golem;
    }

    /** Lepaskan kapak dari (sx, sy), melesat searah (dx, dy) sejauh rangePx sebelum berbalik. */
    void launch(double sx, double sy, double dx, double dy, double rangePx) {
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) { dx = 0; dy = 1; len = 1; }
        x = sx;
        y = sy;
        dirX = dx / len;
        dirY = dy / len;
        range = Math.max(gp.tileSize, rangePx);
        travelled = 0;
        backSpeed = BACK_SPEED_START;
        angle = Math.atan2(dirY, dirX);
        age = 0;
        trailLen = 0;
        hitOut.clear();
        hitBack.clear();
        phase = Phase.OUT;
        gp.playSE("ribhavagrawal-woosh-230554.wav", 0.9f);
    }

    /** Batalkan semuanya (Juggernaut mati / respawn). */
    void cancel() {
        phase = Phase.IDLE;
        pushes.clear();
        sparks.clear();
        wind.clear();
        hitOut.clear();
        hitBack.clear();
        trailLen = 0;
        catchFx = 0;
    }

    /** Satu tick. True kalau kapak baru saja kembali ke tangan Juggernaut (waktunya mulai cooldown). */
    boolean update(Juggernaut owner) {
        updatePushes();
        updateSparks();
        updateWind();
        if (catchFx > 0) catchFx--;
        if (hitSoundCooldown > 0) hitSoundCooldown--;
        if (phase == Phase.IDLE) return false;

        int ts = gp.tileSize;
        age++;
        angle += SPIN;
        trail[trailHead][0] = x;
        trail[trailHead][1] = y;
        trail[trailHead][2] = angle;
        trailHead = (trailHead + 1) % TRAIL;
        trailLen = Math.min(TRAIL, trailLen + 1);

        double ox = owner.bodyCenterX(), oy = owner.bodyCenterY();
        if (age > MAX_TICKS) return caught(ox, oy, true);

        if (phase == Phase.OUT) {
            double p = Math.min(1.0, travelled / range);
            double speed = TURN_SPEED + (OUT_SPEED - TURN_SPEED) * Math.pow(1 - p, 1.2);
            double nx = x + dirX * speed, ny = y + dirY * speed;
            if (travelled > WALL_FREE_TILES * ts && gp.colision.isBlockedByWorld(WALL_BOX, (int) nx, (int) ny)) {
                turnBack();                                  // nabrak tembok / pohon: langsung balik
            } else {
                x = nx;
                y = ny;
                travelled += speed;
                if (travelled >= range) turnBack();
            }
        } else {
            double dx = ox - x, dy = oy - y, d = Math.hypot(dx, dy);
            if (d > LOST_TILES * ts) return caught(ox, oy, true);
            if (d <= CATCH_TILES * ts) return caught(ox, oy, false);
            double step = Math.min(backSpeed, d);
            x += dx / d * step;
            y += dy / d * step;
            backSpeed = Math.min(BACK_SPEED_MAX, backSpeed + BACK_ACCEL);
        }
        spawnWind();
        sweep(owner);
        return false;
    }

    private void turnBack() {
        phase = Phase.BACK;
        backSpeed = BACK_SPEED_START;
        spawnSparks(x, y, 5);
    }

    private boolean caught(double ox, double oy, boolean silent) {
        phase = Phase.IDLE;
        trailLen = 0;
        if (!silent) {
            catchFx = 10;
            catchX = ox;
            catchY = oy;
            gp.playSE("AxeSlash.wav", 0.5f);
        }
        return true;
    }

    // =====================================================================  damage + knockback

    /** Semua musuh yang tepi badannya dalam HIT_TILES dari kapak dan belum kena di jalan ini: damage + terpental. */
    private void sweep(Juggernaut owner) {
        IdentityHashMap<Entity, Boolean> done = phase == Phase.OUT ? hitOut : hitBack;
        double reach = HIT_TILES * gp.tileSize;
        boolean any = false;
        for (Entity e : owner.liveEnemies()) {
            if (done.containsKey(e) || edgeDistance(e) > reach) continue;
            done.put(e, Boolean.TRUE);
            double hx = centerX(e), hy = centerY(e);
            owner.axeHurt(e, DAMAGE);
            any = true;
            spawnSparks(hx, hy, 7);
            if (!isBoss(e) && RoyalWizard.isLive(e)) startPush(e, owner);
        }
        if (any && hitSoundCooldown == 0) {
            gp.playSE("AxeSlash.wav", 0.8f);
            hitSoundCooldown = 6;
        }
    }

    /** Terpental menjauhi Juggernaut, dibelokkan sedikit mengikuti letak musuh terhadap kapak (yang di samping jalur terlempar ke samping). */
    private void startPush(Entity e, Juggernaut owner) {
        double ex = centerX(e), ey = centerY(e);
        double ax = ex - owner.bodyCenterX(), ay = ey - owner.bodyCenterY();
        double bx = ex - x, by = ey - y;
        double al = Math.hypot(ax, ay), bl = Math.hypot(bx, by);
        double ux = 0, uy = 0;
        if (al > 1e-3) { ux += ax / al * 0.6; uy += ay / al * 0.6; }
        if (bl > 1e-3) { ux += bx / bl * 0.4; uy += by / bl * 0.4; }
        double n = Math.hypot(ux, uy);
        if (n < 1e-3) { ux = dirX; uy = dirY; n = 1; }   // tepat di titik tengah: dorong searah lemparan
        ux /= n;
        uy /= n;
        for (Push p : pushes) {
            if (p.e == e) { p.reset(ux, uy); return; }
        }
        pushes.add(new Push(e, ux, uy));
    }

    private void updatePushes() {
        if (pushes.isEmpty()) return;
        double total = KNOCK_TILES * gp.tileSize;
        double weights = KNOCK_TICKS * (KNOCK_TICKS + 1) / 2.0;
        for (int i = pushes.size() - 1; i >= 0; i--) {
            Push p = pushes.get(i);
            if (p.tick >= KNOCK_TICKS || !RoyalWizard.isLive(p.e)) { pushes.remove(i); continue; }
            double dist = total * (KNOCK_TICKS - p.tick) / weights + p.carry;   // awalnya kencang, makin lama makin pelan
            p.tick++;
            int steps = (int) dist;
            p.carry = dist - steps;
            for (int s = 0; s < steps; s++) {
                if (!stepPush(p)) { pushes.remove(i); break; }
            }
        }
    }

    /** Geser satu piksel. Kena tembok di diagonal = coba geser lurus di salah satu sumbu (meluncur di tembok). False = mentok. */
    private boolean stepPush(Push p) {
        p.ax += p.ux;
        p.ay += p.uy;
        int mx = (int) p.ax, my = (int) p.ay;
        p.ax -= mx;
        p.ay -= my;
        if (mx == 0 && my == 0) return true;
        Entity e = p.e;
        if (!gp.colision.isBlockedByWorld(e, e.x + mx, e.y + my)) { e.x += mx; e.y += my; return true; }
        if (mx != 0 && !gp.colision.isBlockedByWorld(e, e.x + mx, e.y)) { e.x += mx; return true; }
        if (my != 0 && !gp.colision.isBlockedByWorld(e, e.x, e.y + my)) { e.y += my; return true; }
        return false;
    }

    private double edgeDistance(Entity e) {
        int left = e.x + e.solidArea.x, top = e.y + e.solidArea.y;
        double nx = Math.max(left, Math.min(x, left + e.solidArea.width));
        double ny = Math.max(top, Math.min(y, top + e.solidArea.height));
        return Math.hypot(nx - x, ny - y);
    }

    private static double centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2.0; }

    private static double centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2.0; }

    // =====================================================================  efek

    private void spawnSparks(double wx, double wy, int count) {
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, v = 2 + rnd.nextDouble() * 3.5;
            sparks.add(new double[] { wx, wy, Math.cos(a) * v, Math.sin(a) * v, 9 + rnd.nextInt(7) });
        }
    }

    private void updateSparks() {
        for (int i = sparks.size() - 1; i >= 0; i--) {
            double[] s = sparks.get(i);
            s[0] += s[2];
            s[1] += s[3];
            s[2] *= 0.86;
            s[3] *= 0.86;
            if (--s[4] <= 0) sparks.remove(i);
        }
    }

    /** Debu yang tersedot angin: lahir di sekitar kapak, tinggal di tempat lahirnya sambil berputar, melebar, dan naik. */
    private void spawnWind() {
        double reach = HIT_TILES * gp.tileSize;
        for (int i = 0; i < 2 && wind.size() < WIND_MAX; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = reach * (0.3 + rnd.nextDouble() * 0.5);
            int life = 12 + rnd.nextInt(8);
            wind.add(new double[] { x, y, a, r, life, life });
        }
    }

    private void updateWind() {
        for (int i = wind.size() - 1; i >= 0; i--) {
            double[] w = wind.get(i);
            w[2] += 0.32;                                    // sudut: searah putaran kapak
            w[3] += 1.1;                                     // radius: makin lama makin melebar
            if (--w[4] <= 0) wind.remove(i);
        }
    }

    /** Perlu digambar? (kapak lagi terbang / ada percikan / angin, dan posisinya masuk layar). Dipakai Juggernaut.isOnScreen. */
    boolean isVisible() {
        if (phase == Phase.IDLE && sparks.isEmpty() && wind.isEmpty() && catchFx == 0) return false;
        int ts = gp.tileSize;
        int sx = (int) x - gp.player.x + gp.player.screenX, sy = (int) y - gp.player.y + gp.player.screenY;
        return sx > -2 * ts && sx < gp.screenWidth + 2 * ts && sy > -2 * ts && sy < gp.screenHeight + 2 * ts;
    }

    void draw(Graphics2D g2) {
        int ts = gp.tileSize;
        int offX = gp.player.screenX - gp.player.x, offY = gp.player.screenY - gp.player.y;
        int lift = (int) (LIFT_TILES * ts);
        int sx = (int) Math.round(x) + offX, sy = (int) Math.round(y) + offY;

        if (phase != Phase.IDLE) {
            g2.setColor(new Color(0, 0, 0, 90));                    // bayangan di tanah
            Gfx.Fx.oval(g2, sx - ts / 3, sy - ts / 10, ts * 2 / 3, ts / 4);
            drawFunnel(g2, sx, sy, lift);                           // corong angin di tanah (di belakang kapak)
        }
        drawWindDust(g2, offX, offY);

        if (phase != Phase.IDLE) {
            Composite oldComposite = g2.getComposite();
            Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            BufferedImage img = sprite();
            double scale = ts * 2 * Juggernaut.SCALE / 64.0 * SIZE_MUL;   // 1 px sprite player = segini px layar (ukuran kapak di tangan x SIZE_MUL)
            for (int i = 0; i < trailLen - 1; i++) {                 // bayangan putaran di belakang kapak
                double[] t = trail[Math.floorMod(trailHead - trailLen + i, TRAIL)];
                float alpha = 0.10f + 0.22f * (i + 1) / trailLen;
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
                drawSprite(g2, img, (int) Math.round(t[0]) + offX, (int) Math.round(t[1]) + offY - lift, t[2], scale);
            }
            g2.setComposite(oldComposite);
            drawSprite(g2, img, sx, sy - lift, angle, scale);
            if (oldHint != null) g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
            drawWindArcs(g2, sx, sy - lift);                         // busur angin berputar di sekeliling kapak (di depan kapak)
        }

        for (double[] s : sparks) {
            int a = (int) Math.min(255, s[4] * 28);
            int px = (int) s[0] + offX, py = (int) s[1] + offY - (int) (LIFT_TILES * ts * 0.6);
            g2.setColor(new Color(255, 226, 140, a));
            g2.fillRect(px - 1, py - 1, 3, 3);
        }

        if (catchFx > 0) {                                           // cincin emas waktu kapak tertangkap
            int r = (10 - catchFx) * 3 + 8;
            int cx = (int) catchX + offX, cy = (int) catchY + offY - ts / 4;
            Stroke oldStroke = g2.getStroke();
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(new Color(255, 214, 107, catchFx * 24));
            g2.drawOval(cx - r, cy - r * 2 / 3, r * 2, r * 4 / 3);
            g2.setStroke(oldStroke);
        }
    }

    private void drawSprite(Graphics2D g2, BufferedImage img, int cx, int cy, double rot, double scale) {
        AffineTransform at = new AffineTransform();
        at.translate(cx, cy);
        at.rotate(rot);
        at.scale(scale, scale);
        at.translate(-img.getWidth() / 2.0, -img.getHeight() / 2.0);
        g2.drawImage(img, at, null);
    }

    // =====================================================================  whirlwind

    /** Corong angin: cincin lonjong bertumpuk dari tanah sampai setinggi kapak, makin ke atas makin lebar, tiap cincin berputar. */
    private void drawFunnel(Graphics2D g2, int sx, int sy, int lift) {
        double reach = HIT_TILES * gp.tileSize;
        double spin = age * WIND_SPIN;
        Stroke oldStroke = g2.getStroke();
        g2.setStroke(FUNNEL_STROKE);
        for (int k = 0; k < FUNNEL_RINGS; k++) {
            double f = k / (double) (FUNNEL_RINGS - 1);              // 0 = dasar, 1 = puncak
            int rx = (int) (reach * (0.5 + 0.8 * f));
            int ry = Math.max(2, rx * 2 / 5);
            int cy = sy - (int) ((lift + gp.tileSize * 0.3) * f);
            int start = (int) Math.toDegrees(-spin * (1.0 + 0.25 * k)) + k * 47;
            g2.setColor(new Color(220, 234, 248, (int) (150 - 70 * f)));
            g2.drawArc(sx - rx, cy - ry, rx * 2, ry * 2, start, 110);
            g2.drawArc(sx - rx, cy - ry, rx * 2, ry * 2, start + 180, 110);
        }
        g2.setStroke(oldStroke);
    }

    /** Busur angin melingkar di sekitar kapak, dua per lapis. Kepalanya terang, ekornya memudar ke belakang arah putar. */
    private void drawWindArcs(Graphics2D g2, int cx, int cy) {
        double reach = HIT_TILES * gp.tileSize;
        double spin = age * WIND_SPIN;
        int stepDeg = (int) Math.round(Math.toDegrees(TAIL_STEP)) + 2;       // +2 derajat tumpang tindih biar nggak bolong
        Stroke oldStroke = g2.getStroke();
        for (int ring = 0; ring < WIND_ARCS; ring++) {
            int r = (int) (reach * (0.55 + 0.22 * ring));
            double head = spin * (1.0 + 0.35 * ring) + ring * 0.9;          // sudut kepala (rad, searah jarum jam di layar)
            for (int side = 0; side < 2; side++) {
                double h = head + side * Math.PI;
                for (int seg = 0; seg < TAIL_SEGS; seg++) {
                    int alpha = 190 - seg * 38 - ring * 22;
                    if (alpha <= 0) continue;
                    int start = (int) Math.round(-Math.toDegrees(h - seg * TAIL_STEP));   // drawArc: berlawanan jarum jam, jadi dibalik
                    g2.setStroke(TAIL_STROKE[seg]);
                    g2.setColor(new Color(218, 236, 252, alpha));
                    g2.drawArc(cx - r, cy - r, r * 2, r * 2, start, stepDeg);
                }
            }
        }
        g2.setStroke(oldStroke);
    }

    /** Debu angin: berputar di bidang tanah (lonjong), melebar, naik, lalu pudar. */
    private void drawWindDust(Graphics2D g2, int offX, int offY) {
        double rise = gp.tileSize * 0.6;
        for (double[] w : wind) {
            double life = w[4] / w[5];                                       // 1 -> 0
            int px = (int) Math.round(w[0] + Math.cos(w[2]) * w[3]) + offX;
            int py = (int) Math.round(w[1] + Math.sin(w[2]) * w[3] * 0.45) + offY - (int) ((1 - life) * rise);
            int a = (int) (life * 210);
            g2.setColor(new Color(236, 244, 252, a));
            int size = life > 0.5 ? 3 : 2;
            g2.fillRect(px - 1, py - 1, size, size);
        }
    }

    // =====================================================================  sprite (kapak yang sama dengan yang dipegang player / Juggernaut)

    private static synchronized BufferedImage sprite() {
        if (spriteImg == null) spriteImg = loadSprite();
        return spriteImg;
    }

    /** Ambil kapaknya saja dari layer player (dipotong rapat ke pixel yang terisi). Titik putar = tengah gambar hasil potongan. */
    private static BufferedImage loadSprite() {
        try (InputStream is = JuggernautAxe.class.getResourceAsStream(SPRITE_PATH)) {
            if (is == null) throw new IOException("tidak ada");
            BufferedImage src = ImageIO.read(is);
            int minX = src.getWidth(), minY = src.getHeight(), maxX = -1, maxY = -1;
            for (int yy = 0; yy < src.getHeight(); yy++) {
                for (int xx = 0; xx < src.getWidth(); xx++) {
                    if ((src.getRGB(xx, yy) >>> 24) == 0) continue;
                    minX = Math.min(minX, xx);
                    minY = Math.min(minY, yy);
                    maxX = Math.max(maxX, xx);
                    maxY = Math.max(maxY, yy);
                }
            }
            if (maxX < 0) throw new IOException("gambar kosong");
            int w = maxX - minX + 1, h = maxY - minY + 1;
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            for (int yy = 0; yy < h; yy++)
                for (int xx = 0; xx < w; xx++) out.setRGB(xx, yy, src.getRGB(minX + xx, minY + yy));
            return out;
        } catch (IOException | RuntimeException e) {
            System.err.println("[JuggernautAxe] sprite kapak nggak ketemu: " + SPRITE_PATH);
            BufferedImage fallback = new BufferedImage(12, 20, BufferedImage.TYPE_INT_ARGB);   // gagang coklat + mata kapak abu-abu
            for (int yy = 0; yy < 20; yy++) {
                fallback.setRGB(6, yy, 0xFF7A5638);
                if (yy >= 2 && yy <= 9) for (int xx = 1; xx < 6; xx++) fallback.setRGB(xx, yy, 0xFF98A2B3);
            }
            return fallback;
        }
    }
}
