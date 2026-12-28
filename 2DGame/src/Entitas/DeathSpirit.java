package Entitas;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Death Manifestation (Red Skull Amulet): badan atas Red Skull melayang di belakang player.
 * Bukan bagian dari monsters[], jadi kebal: gak ada yang bisa menargetnya.
 * Gerakannya luwes: mengikuti tuannya seperti pegas, badannya condong ke arah gerak, dan di bawah pinggangnya keluar asap
 * gaib yang tertinggal jadi ekor waktu bergerak.
 */
public class DeathSpirit {
    public Item.GraveHunt grave;   // Fracture tiap serangan roh yang kena (Spine Bracelet)
    public boolean ownerFollows;   // diisi HeroGear: pemiliknya lagi ngikutin player?
    private static final int S = 192, WAIST = 124;
    private static final int[] TICKS = { 3, 3, 8, 4, 2, 9, 4, 4 };  // sama dengan PUNCH_HOLD Juggernaut
    private static final int HIT = 5;                        // frame kapak kena
    private static final int COOLDOWN = 30;
    private static final double RANGE_TILES = 6;             // radius cari musuh dari tuannya
    private static final double LEASH_TILES = 9;             // tuan / target lebih jauh dari ini = roh balik
    private static final double FLY_SPEED = 6;               // px per tick

    private final GamePanel gp;
    private final BufferedImage[][] idle = new BufferedImage[4][1], attack = new BufferedImage[4][TICKS.length];
    private double x, y;          // posisi pinggang (koordinat dunia)
    private boolean placed;
    private int frame = -1, tick, cooldown, age, row;
    private Entity target;
    private boolean attached = true;   // lagi nempel di punggung tuannya
    private boolean front;             // digambar di depan tuannya?

    // asap gaib (koordinat dunia, jadi tertinggal di belakang saat roh bergerak = ekor)
    private static final int PUFFS = 90, TAIL = 16;
    private final double[] px = new double[PUFFS], py = new double[PUFFS], pvx = new double[PUFFS], pvy = new double[PUFFS];
    private final int[] plife = new int[PUFFS], pmax = new int[PUFFS];
    private final boolean[] ember = new boolean[PUFFS];
    private final double[] tailX = new double[TAIL], tailY = new double[TAIL];
    private int next;
    private double lastX, lastY, velX, velY;     // kecepatan yang sudah dihaluskan
    private final java.util.Random rnd = new java.util.Random();

    public DeathSpirit(GamePanel gp) {
        this.gp = gp;
        load("idle", idle);
        load("attack", attack);
    }

    private void load(String name, BufferedImage[][] out) {
        try {
            BufferedImage sheet = ImageIO.read(getClass().getResourceAsStream("/Aset/RedSkullSpirit/" + name + ".png"));
            for (int d = 0; d < 4; d++)
                for (int f = 0; f < out[d].length; f++) out[d][f] = sheet.getSubimage(f * S, d * S, S, S);
        } catch (Exception e) {
            System.err.println("[DeathSpirit] sprite gagal dimuat: " + name + " - Refresh project di Eclipse");
        }
    }

    public void reset() {
        placed = false; frame = -1; target = null; cooldown = 0; attached = true;
        java.util.Arrays.fill(plife, 0);
    }

    public boolean front() { return front; }

    /** Roh punya player. */
    public void update() {
        player p = gp.player;
        if (p.isDead) { reset(); return; }
        String d = p.direction == null ? "down" : p.direction;
        update(p.x, p.y, d.equals("up") ? 1 : d.equals("left") ? 2 : d.equals("right") ? 3 : 0,
                p.getTotalDamage(), 28, 23, true, p.struck);
    }

    /**
     * Roh milik siapa pun (player / pahlawan). dir: 0 bawah, 1 atas, 2 kiri, 3 kanan.
     * locked = musuh yang terakhir dipukul tuannya; itu yang diincar duluan.
     */
    public void update(int ox, int oy, int dir, int damage, int sideGap, int waistY, boolean fromPlayer, Entity locked) {
        age++;
        int ts = gp.tileSize;
        double cx = ox + ts / 2.0, cy = oy + ts / 2.0;
        // posisi siaga di belakang punggung tuannya (x, y = posisi pinggang roh)
        double homeX = cx + (dir == 2 ? sideGap : dir == 3 ? -sideGap : 0), homeY = oy + waistY;
        if (!placed || Math.hypot(x - homeX, y - homeY) > ts * 20) {   // baru muncul / pindah map
            x = homeX;
            y = homeY;
            attached = true;
            target = null;
            frame = -1;
            placed = true;
            resetTrail();
        }
        if (frame < 0) {
            if (cooldown > 0) cooldown--;
            if (locked != null && valid(locked, cx, cy)) target = locked;
            else if (target == null || !valid(target, cx, cy)) target = nearest(cx, cy);
        }
        if (Math.hypot(x - cx, y - cy) > ts * LEASH_TILES) {           // ditinggal terlalu jauh: batal, balik
            target = null;
            frame = -1;
        }

        if (frame < 0) {
            if (target == null) {                                       // balik ke tuannya
                if (!attached && flyTo(homeX, homeY, FLY_SPEED + 3)) attached = true;
                if (attached) {                         // mengekor seperti pegas, tidak menempel kaku
                    x += (homeX - x) * 0.22;
                    y += (homeY - y) * 0.22;
                    row = dir;
                }
            } else {                                                    // samperin musuh dari sisi terdekat
                attached = false;
                double gap = target.solidArea.width / 2.0 + 24;
                double side = x < centerX(target) ? -1 : 1;
                if (flyTo(centerX(target) + side * gap, centerY(target) + 8, FLY_SPEED)) {
                    row = side < 0 ? 3 : 2;                             // hadap ke musuh
                    if (cooldown == 0) {
                        frame = 0;
                        tick = 0;
                    }
                }
            }
            front = attached ? dir == 1 : y > homeY;
            animate();
            return;
        }
        front = y > homeY;
        animate();
        if (++tick < TICKS[frame]) return;
        tick = 0;
        frame++;
        if (frame == HIT && target != null && Item.DreadGuardian.isAlive(target)
                && gp.dreadGuardian.enemies().contains(target)) {
            int before = target.life;
            if (fromPlayer) {
                target.takeDamage(damage);             // 100% damage player
            } else {                                   // 100% damage pahlawan, hadiah diatur sama kayak pukulan pahlawan
                target.noRewardKill = !ownerFollows;
                target.takeDamageFromGuardian(damage, null);
                if (target.life > 0 && !target.isDead) target.noRewardKill = false;
            }
            if (grave != null && target.life < before) grave.addFracture(target);
        }
        if (frame >= TICKS.length) { frame = -1; cooldown = COOLDOWN; }   // target tetap dikunci
    }

    private static double centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2.0; }
    private static double centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2.0; }

    /** Terbang lurus (tembus apa pun). true = sudah sampai. */
    private boolean flyTo(double tx, double ty, double speed) {
        double dx = tx - x, dy = ty - y, dist = Math.hypot(dx, dy);
        if (dist <= speed) {
            x = tx;
            y = ty;
            return true;
        }
        x += dx / dist * speed;
        y += dy / dist * speed;
        row = Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? 2 : 3) : (dy < 0 ? 1 : 0);
        return false;
    }

    /** Musuh masih hidup, ada di map ini, dan dalam radius tuannya. */
    private boolean valid(Entity e, double cx, double cy) {
        return Item.DreadGuardian.isAlive(e) && e.solidArea != null && gp.dreadGuardian.enemies().contains(e)
                && Math.hypot(centerX(e) - cx, centerY(e) - cy) <= gp.tileSize * RANGE_TILES;
    }

    private Entity nearest(double cx, double cy) {
        double best = Double.MAX_VALUE;
        Entity found = null;
        for (Entity e : gp.dreadGuardian.enemies()) {
            if (e == null || !valid(e, cx, cy)) continue;
            double d = Math.hypot(centerX(e) - x, centerY(e) - y);
            if (d < best) { best = d; found = e; }
        }
        return found;
    }

    private void resetTrail() {
        lastX = x;
        lastY = y;
        velX = velY = 0;
        java.util.Arrays.fill(plife, 0);
        java.util.Arrays.fill(tailX, x);
        java.util.Arrays.fill(tailY, y);
    }

    /** Kecepatan, ekor, dan asap. Dipanggil sekali tiap tick. */
    private void animate() {
        double dx = x - lastX, dy = y - lastY;
        lastX = x;
        lastY = y;
        velX += (dx - velX) * 0.18;
        velY += (dy - velY) * 0.18;
        for (int i = TAIL - 1; i > 0; i--) {                    // tiap ruas menyusul ruas di depannya
            tailX[i] += (tailX[i - 1] - tailX[i]) * 0.45;
            tailY[i] += (tailY[i - 1] + 2.2 - tailY[i]) * 0.45;
        }
        tailX[0] = x + Math.sin(age * 0.11) * 2;
        tailY[0] = y + 2;
        for (int i = 0; i < PUFFS; i++) {
            if (plife[i] <= 0) continue;
            plife[i]--;
            px[i] += pvx[i] + Math.sin((age + i * 13) * 0.09) * 0.25;
            py[i] += pvy[i];
        }
        boolean moving = Math.hypot(velX, velY) > 0.8;
        if (moving || age % 2 == 0) {
            int i = next;
            next = (next + 1) % PUFFS;
            px[i] = x + rnd.nextGaussian() * 9;
            py[i] = y + rnd.nextDouble() * 10;
            pvx[i] = -velX * 0.08 + (rnd.nextDouble() - 0.5) * 0.3;
            pvy[i] = 0.15 + rnd.nextDouble() * 0.3 - velY * 0.08;
            ember[i] = rnd.nextInt(6) == 0;
            if (ember[i]) pvy[i] = -0.5 - rnd.nextDouble() * 0.4;       // bara merah melayang naik
            pmax[i] = plife[i] = 24 + rnd.nextInt(24);
        }
    }

    private void drawSmoke(Graphics2D g2) {
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        for (int i = TAIL - 1; i >= 0; i--) {                   // ekor: makin ke ujung makin kecil & tipis
            float k = 1f - i / (float) TAIL;
            int r = (int) (4 + 14 * k);
            int cx = (int) tailX[i] + ox + (int) (Math.sin(age * 0.14 - i * 0.55) * i * 0.6);
            int cy = (int) tailY[i] + oy + i / 2;
            g2.setColor(new Color(36, 4, 30, (int) (130 * k)));
            g2.fillOval(cx - r, cy - r * 2 / 3, r * 2, r * 4 / 3);
            if (i % 3 == 0) {
                g2.setColor(new Color(205, 30, 55, (int) (115 * k)));
                g2.fillOval(cx - r / 2, cy - r / 3, r, r * 2 / 3);
            }
        }
        for (int i = 0; i < PUFFS; i++) {
            if (plife[i] <= 0) continue;
            float k = plife[i] / (float) pmax[i];
            int sx = (int) px[i] + ox, sy = (int) py[i] + oy;
            if (ember[i]) {
                g2.setColor(new Color(255, 70, 60, (int) (230 * k)));
                g2.fillRect(sx, sy, 3, 3);
            } else {
                int r = (int) (4 + 9 * (1 - k));                // asap mengembang sambil memudar
                g2.setColor(new Color(52, 14, 48, (int) (150 * k)));
                g2.fillOval(sx - r, sy - r, r * 2, r * 2);
                g2.setColor(new Color(165, 55, 120, (int) (95 * k)));
                g2.fillOval(sx - r / 2, sy - r / 2 - 1, r, r);
            }
        }
    }

    public void draw(Graphics2D g2) {
        if (!placed) return;
        BufferedImage img = frame < 0 ? idle[row][0] : attack[row][frame];
        if (img == null) return;
        int sx = (int) x - gp.player.x + gp.player.screenX;
        int sy = (int) y - gp.player.y + gp.player.screenY;
        int bob = (int) Math.round(Math.sin(age * 0.08) * 2);
        drawSmoke(g2);
        double lean = Math.max(-0.3, Math.min(0.3, velX * 0.05)) + Math.sin(age * 0.045) * 0.025;
        double surge = Math.max(-1, Math.min(1, velY / 5));           // ke bawah: merunduk ke depan; ke atas: memanjang
        double squash = 1 - 0.07 * surge + Math.sin(age * 0.08) * 0.012;
        AffineTransform t = new AffineTransform();
        t.translate(sx, sy + bob + Math.max(0, surge) * 3);
        t.rotate(lean);                                               // berputar di pinggang, kepala yang maju
        t.scale(1, squash);
        t.translate(-S / 2, -WAIST);
        g2.drawImage(img, t, null);
    }
}
