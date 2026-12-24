package Entitas;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import Main.GamePanel;
import bahan.WaterCollision;

/**
 * Berenang untuk player. Jalan ke air = otomatis berenang.
 *
 * Frame dibuat saat game jalan dari sprite player sendiri (badan + baju / armor yang sedang dipakai):
 * badan atas muncul di permukaan, lengan digambar per kayuhan, kaki dan kayuhan bawah air terlihat samar.
 * Jadi tidak perlu file gambar baru dan armor baru otomatis ikut.
 */
public final class Swimming {

    private static final int CANVAS = 64;       // ukuran asli sprite player
    private static final int WATERLINE = 34;    // baris sprite yang jadi permukaan air
    private static final int SHOULDER = 29;
    private static final int NECK = 28;         // di atas baris ini (kepala) tidak ikut dimiringkan
    private static final int CENTER = 32;
    private static final int FRAMES = 8;
    private static final float SCALE = 1.5f;    // 64 px digambar 96 px
    /** posisi permukaan air relatif ke screenY player */
    static final int SURFACE = 42;
    private static final int FEET_Y = 44;       // titik pijak untuk cek "ada di air"
    private static final int ENTER_TICKS = 16;
    private static final int FALL_TICKS = 7;      // kecebur dari lompatan: badan masih jatuh menembus air
    private static final int PLUNGE_TICKS = 26;   // total sampai badan muncul lagi

    private final player p;
    private final GamePanel gp;
    private final Random rnd = new Random();

    private boolean inWater = false;
    private boolean moving = false, sprinting = false;
    private float phase = 0f;
    private int tick = 0;
    private int enterTimer = 0;
    private int plungeTick = -1;   // >= 0 selama animasi kecebur dari lompatan

    private static final int DROP = 0, RIPPLE = 1, FOAM = 2, BUBBLE = 3;

    private static final class Bit {
        int type;
        float x, y, z, vx, vy, vz;
        int age, life;
    }

    private final List<Bit> bits = new ArrayList<>();

    private static final class Frame {
        BufferedImage above;   // bagian di atas air
        BufferedImage under;   // kaki + kayuhan bawah air (samar)
        int left = CENTER - 5, right = CENTER + 5;   // lebar badan di permukaan
    }

    private final Map<String, Frame> cache = new HashMap<>();

    public Swimming(player p, GamePanel gp) {
        this.p = p;
        this.gp = gp;
    }

    // ============================================================= keadaan

    public boolean isActive() {
        return inWater && canSwimNow();
    }

    private boolean canSwimNow() {
        return canBeInWater() && !p.isJumping();
    }

    private boolean canBeInWater() {
        return gp.gameState == GamePanel.GameState.OUTSIDE && !p.isDead && !p.scripted
                && !(gp.rowboat != null && gp.rowboat.isMounted())
                && !(gp.horse != null && gp.horse.isMounted());
    }

    private boolean onBridge() {
        return gp.tileM != null && gp.tileM.isOnBridgeDeck(p.x + gp.tileSize / 2, p.y + FEET_Y);
    }

    /**
     * Boleh ditembus player? Hanya kotak air. Dari atas jembatan pagarnya tetap menahan, dan skill yang lagi
     * jalan di darat tidak bisa menyeberang ke air. Yang sudah di air / sudah menempel air selalu boleh,
     * supaya tidak pernah nyangkut.
     */
    public boolean passes(Rectangle box) {
        if (!gp.waterBoxes.contains(box)) return false;
        Rectangle s = p.solidArea;
        boolean touching = box.intersects(new Rectangle(p.x + s.x, p.y + s.y, s.width, s.height));
        // Di atas kuda: air jadi tembok (kuda tidak bisa berenang), kecuali sudah terlanjur menempel supaya tidak nyangkut.
        if (gp.horse != null && gp.horse.isMounted()) return touching;
        if (inWater || touching) return true;
        return !onBridge() && !busyWithSkill();
    }

    private boolean busyWithSkill() {
        Skill.SkillManager m = p.skillManager;
        return m != null && (m.skillZ.isActive || m.skillX.isActive || m.skillV.isActive || m.skillMaw.isActive);
    }

    private boolean overWater() {
        if (gp.tileM == null || gp.tileM.gen == null || onBridge()) return false;
        int ts = gp.tileSize;
        int wx = p.x + ts / 2, wy = p.y + FEET_Y;
        int col = Math.floorDiv(wx, ts), row = Math.floorDiv(wy, ts);
        if (col < 0 || row < 0 || col >= gp.maxWorldCol || row >= gp.maxWorldRow) return false;
        int tile = gp.tileM.gen.baseTile(col, row);
        return WaterCollision.isWaterAt(tile, (wx - col * ts) / (float) ts, (wy - row * ts) / (float) ts);
    }

    /** Dipanggil tiap update, sebelum input diproses: tentukan masuk / keluar air. */
    void refresh() {
        boolean now = canSwimNow() && overWater();
        if (now && !inWater) {
            enter();
            enterTimer = ENTER_TICKS;
        } else if (!now && inWater) {
            inWater = false;
            plungeTick = -1;
            if (canSwimNow()) {          // naik ke darat: air menetes dari badan
                for (int i = 0; i < 12; i++) {
                    Bit b = bit(DROP, rnd.nextFloat() * 20 - 10, 2, 12 + rnd.nextInt(12));
                    b.z = 8 + rnd.nextFloat() * 22;
                }
            }
        }
        if (inWater) {   // jangan sampai berenang keluar dari tepi peta
            p.x = Math.max(0, Math.min(gp.maxWorldCol * gp.tileSize - gp.tileSize, p.x));
            p.y = Math.max(0, Math.min(gp.maxWorldRow * gp.tileSize - gp.tileSize, p.y));
        }
    }

    private void enter() {
        inWater = true;
        phase = 0f;
        plungeTick = -1;
        p.cancelAttack();
        burst(22, 0, 0, 2.4f);
        ripple(0, 0, 40);
        ripple(0, 0, 28);
        gp.playSE("fishing/splash.wav");
    }

    /**
     * Dipanggil saat fase melayang lompatan selesai. Kalau jatuhnya di air, player langsung kecebur
     * (tanpa pose mendarat di atas air) dan hasilnya true.
     */
    boolean plunge() {
        if (!canBeInWater() || !overWater()) return false;
        enter();
        enterTimer = 0;
        plungeTick = 0;
        burst(24, 0, 0, 4.2f);   // cipratan lebih besar daripada masuk air sambil jalan
        ripple(0, 0, 52);
        return true;
    }

    /** True selama badan masih jatuh menembus permukaan (digambar dengan pose melayang). */
    boolean isPlungeFalling() {
        return plungeTick >= 0 && plungeTick <= FALL_TICKS;
    }

    /** Geser vertikal badan selama kecebur, piksel layar. Positif = lebih dalam, negatif = masih di atas. */
    int plungeDepth() {
        if (plungeTick < 0) return 0;
        if (plungeTick <= FALL_TICKS) {                 // jatuh, makin cepat: dari tinggi lompat sampai tenggelam
            float k = plungeTick / (float) FALL_TICKS;
            return Math.round(-16 + 68 * k * k);
        }
        float u = (plungeTick - FALL_TICKS) / (float) (PLUNGE_TICKS - FALL_TICKS);
        if (u < 0.25f) return 42;                       // sebentar di bawah air
        float v = (u - 0.25f) / 0.75f;                  // muncul lagi, mantul sedikit di permukaan
        return (int) Math.round(42 * (1 - v) * (1 - v) - 6 * Math.sin(Math.PI * v));
    }

    /** Dipanggil tiap update (juga di darat, supaya cipratan yang tersisa selesai). */
    void tick() {
        tick++;
        if (plungeTick >= 0) {
            plungeTick++;
            if (plungeTick == 4) { burst(26, 0, 0, 3.2f); ripple(0, 0, 36); }   // air menutup di atas badan
            if (plungeTick > FALL_TICKS && plungeTick < 16 && plungeTick % 2 == 0)
                bit(BUBBLE, rnd.nextFloat() * 24 - 12, rnd.nextFloat() * 6 - 2, 16).vy = -0.3f;
            if (plungeTick == 16) { burst(12, 0, 0, 2.0f); ripple(0, 0, 40); }  // kepala nongol
            if (plungeTick >= PLUNGE_TICKS) plungeTick = -1;
        }
        for (Iterator<Bit> it = bits.iterator(); it.hasNext();) {
            Bit b = it.next();
            if (++b.age >= b.life) { it.remove(); continue; }
            b.x += b.vx;
            b.y += b.vy;
            if (b.type == DROP) {
                b.z += b.vz;
                b.vz -= 0.28f;
                if (b.z < 0) it.remove();
            }
        }
    }

    /** Majukan animasi kayuhan sesuai gerakan frame ini. */
    void animate(boolean isMoving, boolean isSprint) {
        if (!isActive()) return;
        moving = isMoving;
        sprinting = isSprint;
        if (enterTimer > 0) enterTimer--;
        float before = phase;
        phase = (phase + (moving ? (sprinting ? 1f / 18f : 1f / 28f) : 1f / 48f)) % 1f;

        int fx = 0, fy = 0;
        if ("left".equals(p.direction)) fx = -1;
        else if ("right".equals(p.direction)) fx = 1;
        else if ("up".equals(p.direction)) fy = -1;
        else fy = 1;

        if (moving) {
            // cipratan saat tangan masuk air (dua tangan bergantian)
            for (int arm = 0; arm < 2; arm++) {
                float a = (before + arm * 0.5f) % 1f, b = (phase + arm * 0.5f) % 1f;
                if (a < 0.5f && b >= 0.5f) {
                    float side = arm == 0 ? -1 : 1;
                    float sx = fx != 0 ? fx * 15 : side * 11;
                    float sy = fx != 0 ? (arm == 0 ? -3 : 4) : fy * 9;
                    burst(sprinting ? 9 : 5, sx, sy, sprinting ? 2.0f : 1.4f);
                }
            }
            if (tick % 3 == 0) {   // buih ekor berbentuk V
                for (int side = -1; side <= 1; side += 2) {
                    Bit b = bit(FOAM, -fx * 12 + side * Math.abs(fy) * 9, -fy * 8 + side * Math.abs(fx) * 5, 22);
                    b.vx = -fx * 0.35f + side * Math.abs(fy) * 0.45f;
                    b.vy = -fy * 0.35f + side * Math.abs(fx) * 0.30f;
                }
            }
            if (sprinting && tick % 3 == 1) burst(3, -fx * 17, -fy * 11, 1.8f);   // tendangan kaki
            if (tick % (sprinting ? 8 : 13) == 0) ripple(-fx * 6, -fy * 4, 26);
        } else {
            if (tick % 30 == 0) ripple(0, 0, 36);
            if (tick % 22 == 0) bit(BUBBLE, rnd.nextFloat() * 22 - 11, rnd.nextFloat() * 6, 18).vy = -0.15f;
        }
    }

    private Bit bit(int type, float dx, float dy, int life) {
        Bit b = new Bit();
        b.type = type;
        b.x = p.x + gp.tileSize / 2f + dx;
        b.y = p.y + SURFACE + dy;
        b.life = life;
        if (bits.size() < 220) bits.add(b);
        return b;
    }

    private void burst(int n, float dx, float dy, float power) {
        for (int i = 0; i < n; i++) {
            Bit b = bit(DROP, dx + rnd.nextFloat() * 8 - 4, dy + rnd.nextFloat() * 4 - 2, 30);
            b.vx = (rnd.nextFloat() - 0.5f) * power;
            b.vy = (rnd.nextFloat() - 0.5f) * power * 0.4f;
            b.vz = 0.8f + rnd.nextFloat() * power * 1.2f;
        }
    }

    private void ripple(float dx, float dy, int life) {
        bit(RIPPLE, dx, dy, life);
    }

    // =============================================================== gambar

    /** Efek di belakang badan: riak, buih, dan setengah lingkar buih bagian belakang. */
    void drawBack(Graphics2D g2) {
        drawBits(g2, false);
        foamRing(g2, false);
    }

    /** Efek di depan badan. */
    void drawFront(Graphics2D g2) {
        foamRing(g2, true);
        drawBits(g2, true);
    }

    /** Sisa cipratan setelah naik ke darat. */
    void drawLeftovers(Graphics2D g2) {
        if (!bits.isEmpty()) drawBits(g2, true);
    }

    /** Badan manusia yang sedang berenang. */
    void drawSwimmer(Graphics2D g2) {
        Frame f = frame();
        int size = Math.round(CANVAS * SCALE);
        int x = p.screenX + gp.tileSize / 2 - size / 2;
        int y = p.screenY + SURFACE - Math.round(WATERLINE * SCALE);
        Shape old = g2.getClip();
        // baru nyebur: badan tenggelam sebentar lalu muncul lagi
        int dip = enterTimer > 0 ? (int) Math.round(Math.sin(Math.PI * enterTimer / ENTER_TICKS) * 22) : plungeDepth();
        g2.drawImage(f.under, x, y + bob() + Math.max(0, plungeDepth()) / 4, size, size, null);
        g2.clipRect(-20000, -20000, 40000, 20000 + p.screenY + SURFACE + 1);
        Gfx.Fx.floating(g2, f.above, x, y + bob() + dip, size, size);
        g2.setClip(old);
    }

    private int bob() {
        double speed = moving ? 2 : 1;
        return (int) Math.round(Math.sin(phase * Math.PI * 2 * speed) * 1.6);
    }

    private void foamRing(Graphics2D g2, boolean front) {
        boolean human = !p.isRaceFormActive();
        Frame f = human ? frame() : null;
        float left = human ? f.left : CENTER - 11, right = human ? f.right : CENTER + 11;
        float cx = p.screenX + gp.tileSize / 2f + ((left + right + 1) / 2f - CENTER) * SCALE;
        float cy = p.screenY + SURFACE + (human ? bob() * 0.5f : 0);
        float rx = ((right - left) / 2f + 3.5f) * SCALE, ry = 5.5f;
        for (int i = 0; i < 28; i++) {
            double a = i / 28.0 * Math.PI * 2;
            double s = Math.sin(a);
            if ((s > 0) != front) continue;
            if ((i + tick / 5) % 4 == 0) continue;
            float wobble = (float) Math.sin(tick * 0.25 + i * 1.7) * 1.2f;
            int px = Math.round(cx + (float) Math.cos(a) * (rx + wobble));
            int py = Math.round(cy + (float) s * ry);
            g2.setColor(front ? new Color(240, 252, 255, 225) : new Color(190, 230, 250, 160));
            g2.fillRect(px - 1, py - 1, 3, 2);
        }
    }

    private void drawBits(Graphics2D g2, boolean front) {
        Composite old = g2.getComposite();
        Stroke stroke = g2.getStroke();
        g2.setStroke(new BasicStroke(1.5f));
        for (Bit b : bits) {
            boolean isFront = b.type == DROP;
            if (isFront != front) continue;
            float k = b.age / (float) b.life;
            int sx = Math.round(b.x - p.x + p.screenX);
            int sy = Math.round(b.y - p.y + p.screenY - b.z);
            float alpha = Math.max(0f, 1f - k);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, b.type == DROP ? Math.min(1f, alpha * 1.6f) : alpha * 0.8f));
            switch (b.type) {
                case DROP:
                    g2.setColor(new Color(225, 246, 255));
                    g2.fillRect(sx, sy, 3, 3);
                    break;
                case RIPPLE: {
                    int w = 22 + Math.round(k * 46);
                    g2.setColor(new Color(200, 235, 255));
                    g2.drawOval(sx - w / 2, sy - w / 6, w, w / 3);
                    break;
                }
                case FOAM:
                    g2.setColor(new Color(232, 248, 255));
                    g2.fillRect(sx - 2, sy, k < 0.5f ? 5 : 3, 2);
                    break;
                default:
                    g2.setColor(new Color(215, 242, 255));
                    g2.drawOval(sx - 2, sy - 2, 4, 4);
            }
        }
        g2.setStroke(stroke);
        g2.setComposite(old);
    }

    // ======================================================== pembuatan frame

    private Frame frame() {
        String dir = p.direction;
        if (!"up".equals(dir) && !"left".equals(dir) && !"right".equals(dir)) dir = "down";
        int index = (int) (phase * FRAMES) % FRAMES;
        String key = System.identityHashCode(p.currentArmor) + ":" + System.identityHashCode(p.currentCloth)
                + ":" + p.hasSkullHead() + ":" + dir + (moving ? "s" : "t") + index;
        Frame f = cache.get(key);
        if (f == null) {
            if (cache.size() > 256) cache.clear();
            f = build(dir, moving, index);
            cache.put(key, f);
        }
        return f;
    }

    /** Badan + pakaian satu pose (urutan lapisan sama dengan gambar jalan biasa). */
    private BufferedImage compose(String dir, boolean walk, int walkIndex) {
        BufferedImage out = new BufferedImage(CANVAS, CANVAS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        BufferedImage body;
        switch (dir) {
            case "up":    body = walk ? p.walkBackFrames[walkIndex] : p.idleBackFrames[0]; break;
            case "left":  body = walk ? p.walkLeftFrames[walkIndex] : p.idleLeftFrames[0]; break;
            case "right": body = walk ? p.walkRightFrames[walkIndex] : p.idleRightFrames[0]; break;
            default:      body = walk ? p.walkFrontFrames[walkIndex] : p.idleFrontFrames[0];
        }
        g.drawImage(body, 0, 0, CANVAS, CANVAS, null);
        String state = walk ? "walk" : "idle";
        if (p.currentArmor != null) {
            g.drawImage(p.currentArmor.getBody(state, walk ? walkIndex : 0, dir), 0, 0, CANVAS, CANVAS, null);
        } else if (p.currentCloth != null) {
            BufferedImage cloth = walk ? p.currentCloth.getWalkFrame(walkIndex, dir) : p.currentCloth.getIdleFrame(dir);
            g.drawImage(cloth, 0, 0, CANVAS, CANVAS, null);
        }
        g.drawImage(p.headLayer(state, walk ? walkIndex : 0, dir), 0, 0, CANVAS, CANVAS, null);
        g.dispose();
        return out;
    }

    /** Warna terang yang paling sering muncul di area [x0..x1) x [y0..y1). */
    private static int dominant(BufferedImage img, int x0, int x1, int y0, int y1, int minLuma, int fallback) {
        Map<Integer, Integer> count = new HashMap<>();
        int best = fallback, bestN = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int c = img.getRGB(x, y);
                if ((c >>> 24) < 200) continue;
                int luma = (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
                if (luma < minLuma) continue;   // garis tepi
                int n = count.merge(c, 1, Integer::sum);
                if (n > bestN) { bestN = n; best = c; }
            }
        }
        return best;
    }

    private Frame build(String dir, boolean stroke, int index) {
        Frame f = new Frame();
        float t = index / (float) FRAMES;
        BufferedImage torso = compose(dir, false, 0);
        BufferedImage legs = compose(dir, true, (index * 6 / FRAMES) % 6);
        BufferedImage skinSource = dir.equals("down") ? p.idleFrontFrames[0] : p.idleBackFrames[0];
        int skin = dominant(skinSource, 24, 40, 15, 40, 55, 0xFFE8B48C);
        int sleeve = skin;
        if (p.currentArmor != null) {
            BufferedImage a = p.currentArmor.getBody("idle", 0, dir);
            if (a != null) sleeve = dominant(a, 0, CANVAS, 0, CANVAS, 32, skin);
        } else if (p.currentCloth != null) {
            BufferedImage c = p.currentCloth.getIdleFrame(dir);
            if (c != null) sleeve = dominant(c, 20, 44, SHOULDER - 1, WATERLINE + 1, 55, skin);
        }

        // armor satu set sudah termasuk sarung tangan, jadi lengan bawah ikut warna armor
        int forearm = p.currentArmor != null ? shade(sleeve, 1.3f) : skin;

        boolean side = dir.equals("left") || dir.equals("right");
        int facing = dir.equals("left") ? -1 : 1;
        float lean = side && stroke ? 0.65f : (side ? 0.16f : 0f);

        f.above = new BufferedImage(CANVAS, CANVAS, BufferedImage.TYPE_INT_ARGB);
        f.under = new BufferedImage(CANVAS, CANVAS, BufferedImage.TYPE_INT_ARGB);

        // kaki di bawah air: samar, bergoyang; kalau berenang menyamping kakinya terseret ke belakang
        for (int y = WATERLINE; y < CANVAS; y++) {
            int depth = y - WATERLINE;
            int ny = WATERLINE + Math.round(depth * (side ? 0.55f : 0.75f));
            int shift = (int) Math.round(Math.sin(y * 0.9 + t * Math.PI * 4) * 0.9);
            if (side && stroke) shift -= facing * Math.round(depth * 0.85f);
            for (int x = 0; x < CANVAS; x++) {
                int c = legs.getRGB(x, y);
                if ((c >>> 24) > 128) plot(f.under, x + shift, ny, watery(c, 135 - depth * 6));
            }
        }

        // lengan di belakang badan
        List<float[]> front = new ArrayList<>();
        for (int arm = 0; arm < 2; arm++) {
            int sgn = arm == 0 ? -1 : 1;
            float shX, shY = SHOULDER + 0.5f;
            if (side) shX = CENTER + facing * ((WATERLINE - SHOULDER) * lean) - (arm == 0 ? facing * 1.5f : 0);
            else shX = CENTER + sgn * 4.5f;
            float ex, ey, hx, hy;
            boolean underwater = false, behind;

            if (!stroke) {                       // mengambang: tangan mengayuh pelan di permukaan
                float s = (float) Math.sin(t * Math.PI * 2 + (side ? arm * Math.PI : 0));
                float out = side ? facing * (4 + 2.5f * s) : sgn * (5.5f + 2f * s);
                hx = shX + out;
                hy = WATERLINE - 1.5f + (float) Math.sin(t * Math.PI * 4) * 0.8f;
                ex = shX + out * 0.45f;
                ey = SHOULDER + 3;
                behind = side && arm == 0;
            } else {
                float q = (t + arm * 0.5f) % 1f;
                boolean recover = q < 0.5f;
                float s = recover ? q * 2f : (q - 0.5f) * 2f;
                float arc = (float) Math.sin(Math.PI * s);
                underwater = !recover;
                if (side) {                      // gaya bebas dilihat dari samping
                    if (recover) {
                        double a = Math.PI * (1 - s);
                        hx = shX + facing * (float) Math.cos(a) * 12f;
                        hy = WATERLINE - 1.5f - arc * 3.5f;    // lewat di bawah dagu, muka tetap kelihatan
                        ex = shX + facing * (float) Math.cos(a) * 5f - facing * arc * 2f;
                        ey = shY - arc * 3f;
                    } else {
                        hx = shX + facing * (12f - 22f * s);
                        hy = WATERLINE + arc * 6f;
                        ex = (shX + hx) / 2f;
                        ey = (shY + hy) / 2f + 2f;
                    }
                    behind = arm == 0;
                } else if (dir.equals("down")) { // berenang ke arah kamera
                    if (recover) {
                        hx = shX + sgn * (2f + 6f * arc);
                        hy = lerp(WATERLINE - 3, WATERLINE + 1, s) - 10f * arc;
                        ex = shX + sgn * (3f + 3.5f * arc);
                        ey = shY + 1.5f - 6f * arc;
                    } else {
                        hx = shX + sgn * (2f - 4f * arc);
                        hy = lerp(WATERLINE + 2, WATERLINE - 1, s) + 5f * arc;
                        ex = shX + sgn * 2.5f;
                        ey = (shY + hy) / 2f;
                    }
                    behind = false;
                } else {                         // membelakangi kamera
                    if (recover) {
                        hx = shX + sgn * (3f + 6f * arc);
                        hy = lerp(WATERLINE - 1, WATERLINE - 11, s) - 5f * arc;
                        ex = shX + sgn * (4f + 3f * arc);
                        ey = shY + 1f - 6f * arc;
                    } else {
                        hx = shX + sgn * (3f + 2f * arc);
                        hy = lerp(WATERLINE - 11, WATERLINE - 1, s);
                        ex = shX + sgn * 3.5f;
                        ey = (shY + hy) / 2f + 1f;
                    }
                    behind = !recover || s > 0.6f;
                }
            }
            float[] a = {shX, shY, ex, ey, hx, hy, side && arm == 0 ? 1 : 0, underwater ? 1 : 0};
            if (underwater) {
                BufferedImage tmp = new BufferedImage(CANVAS, CANVAS, BufferedImage.TYPE_INT_ARGB);
                arm(tmp, a, sleeve, forearm);
                for (int y = 0; y < CANVAS; y++) {
                    for (int x = 0; x < CANVAS; x++) {
                        int c = tmp.getRGB(x, y);
                        if ((c >>> 24) > 128) plot(f.under, x, y, watery(c, 150));
                    }
                }
            } else if (behind) {
                arm(f.above, a, sleeve, forearm);
            } else {
                front.add(a);
            }
        }

        // badan atas (di atas permukaan air), condong ke depan saat berenang menyamping
        int minX = CANVAS, maxX = 0;
        for (int y = 0; y < WATERLINE; y++) {
            int shift = facing * Math.round((WATERLINE - Math.max(y, NECK)) * lean);   // badan condong, kepala utuh
            for (int x = 0; x < CANVAS; x++) {
                int c = torso.getRGB(x, y);
                if ((c >>> 24) <= 128) continue;
                if (y >= WATERLINE - 2) c = wet(c);
                plot(f.above, x + shift, y, c);
                if (y >= WATERLINE - 3) {
                    minX = Math.min(minX, x + shift);
                    maxX = Math.max(maxX, x + shift);
                }
            }
        }
        if (maxX >= minX) { f.left = minX; f.right = maxX; }

        for (float[] a : front) arm(f.above, a, sleeve, forearm);
        // potong semua yang di bawah garis air
        for (int y = WATERLINE + 1; y < CANVAS; y++) {
            for (int x = 0; x < CANVAS; x++) f.above.setRGB(x, y, 0);
        }
        return f;
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static void plot(BufferedImage img, int x, int y, int argb) {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) img.setRGB(x, y, argb);
    }

    /** Lengan pixel-art: lengan atas warna baju, lengan bawah + tangan, lalu garis tepi. */
    private static void arm(BufferedImage img, float[] a, int sleeve, int skin) {
        boolean far = a[6] > 0;
        int upper = shade(sleeve, far ? 0.70f : 0.95f);
        int fore = shade(skin, far ? 0.74f : 1.0f);
        int[] mask = new int[CANVAS * CANVAS];
        limb(mask, a[0], a[1], a[2], a[3], upper);
        limb(mask, a[2], a[3], a[4], a[5], fore);
        for (int dy = 0; dy < 2; dy++) {   // telapak tangan
            for (int dx = 0; dx < 2; dx++) put(mask, Math.round(a[4] - 0.5f) + dx, Math.round(a[5] - 0.5f) + dy, shade(fore, 0.94f));
        }
        int edge = shade(skin, 0.38f);
        for (int y = 1; y < CANVAS - 1; y++) {
            for (int x = 1; x < CANVAS - 1; x++) {
                int k = y * CANVAS + x;
                if (mask[k] != 0) img.setRGB(x, y, mask[k]);
                else if (mask[k - 1] != 0 || mask[k + 1] != 0 || mask[k - CANVAS] != 0 || mask[k + CANVAS] != 0) img.setRGB(x, y, edge);
            }
        }
    }

    private static void limb(int[] mask, float x0, float y0, float x1, float y1, int color) {
        int steps = Math.max(1, (int) (Math.hypot(x1 - x0, y1 - y0) * 2));
        for (int i = 0; i <= steps; i++) {
            float x = lerp(x0, x1, i / (float) steps), y = lerp(y0, y1, i / (float) steps);
            int ix = (int) Math.floor(x - 0.5f), iy = (int) Math.floor(y - 0.5f);
            put(mask, ix, iy, color);
            put(mask, ix + 1, iy, color);
            put(mask, ix, iy + 1, shade(color, 0.82f));
            put(mask, ix + 1, iy + 1, shade(color, 0.82f));
        }
    }

    private static void put(int[] mask, int x, int y, int color) {
        if (x >= 0 && y >= 0 && x < CANVAS && y < CANVAS) mask[y * CANVAS + x] = color;
    }

    private static int shade(int c, float f) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * f));
        int g = Math.min(255, (int) (((c >> 8) & 255) * f));
        int b = Math.min(255, (int) ((c & 255) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Warna benda yang terlihat dari balik air. */
    private static int watery(int c, int alpha) {
        int r = (((c >> 16) & 255) * 2 + 50 * 3) / 5;
        int g = (((c >> 8) & 255) * 2 + 140 * 3) / 5;
        int b = ((c & 255) * 2 + 200 * 3) / 5;
        return (Math.max(0, Math.min(255, alpha)) << 24) | (r << 16) | (g << 8) | b;
    }

    /** Baris tepat di permukaan: basah, sedikit kebiruan. */
    private static int wet(int c) {
        int r = (((c >> 16) & 255) * 3 + 120) / 4;
        int g = (((c >> 8) & 255) * 3 + 200) / 4;
        int b = ((c & 255) * 3 + 235) / 4;
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}
