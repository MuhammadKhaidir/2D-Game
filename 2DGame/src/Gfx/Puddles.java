package Gfx;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import Entitas.Entity;
import Main.GamePanel;

/**
 * Genangan air saat hujan (dunia luar) + cipratan kalau diinjek player / monster.
 *
 *  - Genangan muncul pelan-pelan di tile rumput selama hujan, lalu mengering setelah hujan berhenti.
 *  - Digambar di tanah (di bawah objek & entity), gaya pixel 3px biar cocok sama art game.
 *  - Player / monster yang kakinya masuk genangan: cipratan tetesan + riak (lebih besar buat monster gede).
 *
 * update() jalan di thread game, draw*() di thread gambar, jadi semuanya synchronized.
 */
public final class Puddles {

    private static final int MAX_PUDDLES = 40;
    private static final int CELL = 3;                 // 1 "pixel art" = 3px (originalTileSize 16 x scale 3)
    private static final float GRAVITY = 520f;

    private static final int EDGE = argb(120, 52, 66, 58);
    private static final int MID  = argb(150, 84, 128, 176);
    private static final int CORE = argb(165, 108, 156, 206);
    private static final int HL   = argb(190, 214, 234, 252);

    private static int argb(int a, int r, int g, int b) { return (a << 24) | (r << 16) | (g << 8) | b; }

    private static final class Puddle {
        float x, y, rx, ry;          // pusat (dunia) + jari-jari
        float fill;                  // 0 kosong .. 1 penuh
        float nextDrip;              // timer riak tetesan hujan
        BufferedImage img;           // sprite penuh
    }

    private static final class Ring {
        float x, y, age, life, maxW;
    }

    private static final class Drop {
        float x, y, h, vx, vy, vh, life, age;
        boolean white;
    }

    private static final class Foot {   // jejak kaki per entity
        float x, y, stride;
        boolean inside;
    }

    private final GamePanel gp;
    private final Random rnd = new Random();
    private final List<Puddle> puddles = new ArrayList<>();
    private final List<Ring> rings = new ArrayList<>();
    private final List<Drop> drops = new ArrayList<>();
    private Map<Object, Foot> feet = new IdentityHashMap<>();
    private float spawnTimer = 0f;

    public Puddles(GamePanel gp) { this.gp = gp; }

    public synchronized void clear() {
        puddles.clear(); rings.clear(); drops.clear(); feet.clear();
    }

    // ================================================================ update

    public synchronized void update(boolean raining) {
        final float dt = 1f / Math.max(1, gp.FPS);

        // ---- genangan: tumbuh pas hujan, mengering pas cerah
        for (int i = puddles.size() - 1; i >= 0; i--) {
            Puddle p = puddles.get(i);
            if (raining) {
                p.fill = Math.min(1f, p.fill + dt / 3.0f);
                p.nextDrip -= dt;
                if (p.nextDrip <= 0 && p.fill > 0.6f) {
                    p.nextDrip = 0.25f + rnd.nextFloat() * 0.6f;
                    addRing(p.x + (rnd.nextFloat() - 0.5f) * p.rx * 1.2f,
                            p.y + (rnd.nextFloat() - 0.5f) * p.ry * 1.1f, 12 + rnd.nextFloat() * 10, 0.45f);
                }
            } else {
                p.fill -= dt / 35f;
            }
            float dx = p.x - gp.player.x, dy = p.y - gp.player.y;
            if (p.fill <= 0f && !raining || dx * dx + dy * dy > 1300f * 1300f) puddles.remove(i);
        }

        if (raining) spawn(dt);

        // ---- injakan kaki (player + monster)
        Map<Object, Foot> next = new IdentityHashMap<>();
        if (!puddles.isEmpty()) {
            if (!gp.player.isSwimming()) step(gp.player, next);
            for (Entity m : gp.monsters) {
                if (m != null && !m.isDead) step(m, next);
            }
        }
        feet = next;

        // ---- riak
        for (int i = rings.size() - 1; i >= 0; i--) {
            Ring r = rings.get(i);
            r.age += dt;
            if (r.age >= r.life) rings.remove(i);
        }
        // ---- tetesan cipratan
        for (int i = drops.size() - 1; i >= 0; i--) {
            Drop d = drops.get(i);
            d.age += dt;
            d.x += d.vx * dt;
            d.y += d.vy * dt;
            d.h += d.vh * dt;
            d.vh -= GRAVITY * dt;
            if (d.h < 0f || d.age >= d.life) drops.remove(i);
        }
    }

    private void spawn(float dt) {
        spawnTimer -= dt;
        if (spawnTimer > 0 || puddles.size() >= MAX_PUDDLES) return;
        spawnTimer = 0.1f + rnd.nextFloat() * 0.12f;

        float ox = gp.player.x - gp.player.screenX, oy = gp.player.y - gp.player.screenY;
        float x0 = ox + gp.viewMinX() - 60, x1 = ox + gp.viewMaxX() + 60;
        float y0 = oy + gp.viewMinY() - 60, y1 = oy + gp.viewMaxY() + 60;

        for (int attempt = 0; attempt < 6; attempt++) {
            float wx = x0 + rnd.nextFloat() * (x1 - x0), wy = y0 + rnd.nextFloat() * (y1 - y0);
            if (!isGround((int) wx, (int) wy)) continue;
            boolean tooClose = false;
            for (Puddle q : puddles) {
                float dx = q.x - wx, dy = q.y - wy;
                if (dx * dx + dy * dy < 80f * 80f) { tooClose = true; break; }
            }
            if (tooClose) continue;
            Puddle p = new Puddle();
            p.x = wx; p.y = wy;
            p.rx = 22 + rnd.nextFloat() * 22;
            p.ry = p.rx * (0.5f + rnd.nextFloat() * 0.12f);
            p.fill = 0f;
            p.nextDrip = rnd.nextFloat() * 0.6f;
            p.img = makeSprite(p.rx, p.ry, rnd.nextLong());
            puddles.add(p);
            return;
        }
    }

    /** true kalau titik dunia ini rumput polos: 3x3 tile sekitarnya rumput semua (jauh dari air / jalan / salju). */
    private boolean isGround(int wx, int wy) {
        int ts = gp.tileSize;
        int col = Math.floorDiv(wx, ts), row = Math.floorDiv(wy, ts);
        if (col < 1 || row < 1 || col >= gp.maxWorldCol - 1 || row >= gp.maxWorldRow - 1) return false;
        int[][] map = gp.tileM.mapTileNum;
        for (int dc = -1; dc <= 1; dc++) {
            for (int dr = -1; dr <= 1; dr++) {
                int t = map[col + dc][row + dr];
                if (t != 0 && t != 4 && t != 6 && t != 10) return false;   // cuma tile Grass (1..4)
            }
        }
        if (gp.tileM.chunks != null && gp.tileM.chunks.isCovered(col, row)) return false;   // ketutup salju / es
        if (gp.tileM.gen != null) {
            float cx = col + 0.5f, cy = row + 0.5f;
            if (gp.tileM.gen.ice(cx, cy) > 0.05f) return false;      // biome es
            if (gp.tileM.gen.curse(cx, cy) > 0.05f) return false;    // biome terkutuk
            if (gp.tileM.gen.desert(cx, cy) > 0.30f) return false;   // gurun: pasir langsung menyerap hujan
        }
        return true;
    }

    private Puddle puddleAt(float fx, float fy) {
        for (Puddle p : puddles) {
            if (p.fill < 0.45f) continue;
            float dx = (fx - p.x) / (p.rx * 0.85f), dy = (fy - p.y) / (p.ry * 0.85f);
            if (dx * dx + dy * dy < 1f) return p;
        }
        return null;
    }

    private void step(Entity e, Map<Object, Foot> out) {
        float fx = e.x + e.solidArea.x + e.solidArea.width / 2f;
        float fy = e.y + e.solidArea.y + e.solidArea.height;
        Foot f = feet.get(e);
        boolean fresh = f == null;
        if (fresh) { f = new Foot(); f.x = fx; f.y = fy; }
        float dist = (float) Math.hypot(fx - f.x, fy - f.y);
        f.x = fx; f.y = fy;

        Puddle p = puddleAt(fx, fy);
        float size = Math.max(0.8f, Math.min(1.9f, e.solidArea.width / 40f));   // golem = cipratan gede
        if (p != null) {
            if (!f.inside && !fresh && dist > 0.3f) {   // nyemplung (cuma kalau lagi gerak)
                splash(fx, fy, 1f, size);               // baru nyemplung
                f.stride = 0f;
            } else if (dist > 0.3f) {
                f.stride += dist;
                if (f.stride >= 16f * size) {           // tiap beberapa langkah
                    splash(fx, fy, 0.55f, size);
                    f.stride = 0f;
                }
            }
            f.inside = true;
        } else {
            f.inside = false;
            f.stride = 0f;
        }
        out.put(e, f);
    }

    private void splash(float x, float y, float strength, float size) {
        addRing(x, y, (26f + 14f * strength) * size, 0.5f);
        if (strength > 0.8f) addRing(x, y, 16f * size, 0.35f);
        int n = Math.round((4 + 5 * strength) * size);
        for (int i = 0; i < n && drops.size() < 240; i++) {
            Drop d = new Drop();
            float a = rnd.nextFloat() * 6.2832f;
            float sp = (18f + rnd.nextFloat() * 46f) * size;
            d.x = x + (rnd.nextFloat() - 0.5f) * 8f;
            d.y = y;
            d.vx = (float) Math.cos(a) * sp;
            d.vy = (float) Math.sin(a) * sp * 0.35f;     // gerak ke kedalaman lebih kecil dari ke samping
            d.h = 3f + rnd.nextFloat() * 5f;
            d.vh = (95f + rnd.nextFloat() * 80f) * (0.8f + 0.3f * strength) * (0.85f + 0.15f * size);
            d.life = 0.8f;
            d.white = rnd.nextFloat() < 0.35f;
            drops.add(d);
        }
    }

    private void addRing(float x, float y, float maxW, float life) {
        if (rings.size() >= 120) return;
        Ring r = new Ring();
        r.x = x; r.y = y; r.maxW = maxW; r.life = life;
        rings.add(r);
    }

    // ================================================================ sprite genangan

    /** Bentuk bulat tak beraturan, pixel 3px: tepi basah gelap -> air -> kilau langit. */
    private static BufferedImage makeSprite(float rx, float ry, long seed) {
        Random r = new Random(seed);
        int cw = Math.max(8, Math.round(rx * 2 / CELL)), ch = Math.max(5, Math.round(ry * 2 / CELL));
        float a1 = r.nextFloat() * 6.28f, a2 = r.nextFloat() * 6.28f, a3 = r.nextFloat() * 6.28f;
        float hlU = -0.45f + r.nextFloat() * 0.25f;
        BufferedImage img = new BufferedImage(cw * CELL, ch * CELL, BufferedImage.TYPE_INT_ARGB);
        for (int j = 0; j < ch; j++) {
            for (int i = 0; i < cw; i++) {
                float u = (i + 0.5f - cw / 2f) / (cw / 2f), v = (j + 0.5f - ch / 2f) / (ch / 2f);
                float ang = (float) Math.atan2(v, u), rad = (float) Math.sqrt(u * u + v * v);
                float edge = 0.86f + 0.10f * (float) Math.sin(2 * ang + a1)
                        + 0.06f * (float) Math.sin(3 * ang + a2) + 0.04f * (float) Math.sin(5 * ang + a3);
                if (rad >= edge) continue;
                int c = rad > edge - 0.18f ? EDGE : rad > edge - 0.38f ? MID : CORE;
                if (Math.abs(v + 0.32f) < 0.11f && u > hlU && u < hlU + 0.42f && rad < edge - 0.3f) c = HL;
                else if (Math.abs(v - 0.28f) < 0.09f && u > 0.25f && u < 0.5f && rad < edge - 0.3f) c = HL;
                for (int py = 0; py < CELL; py++) {
                    for (int px = 0; px < CELL; px++) img.setRGB(i * CELL + px, j * CELL + py, c);
                }
            }
        }
        return img;
    }

    // ================================================================ gambar

    /** Genangan + riak di tanah. Panggil dengan transform dunia aktif, sebelum objek & entity digambar. */
    public synchronized void drawGround(Graphics2D g) {
        if (puddles.isEmpty() && rings.isEmpty()) return;
        float ox = gp.player.x - gp.player.screenX, oy = gp.player.y - gp.player.screenY;
        int vx0 = gp.viewMinX(), vx1 = gp.viewMaxX(), vy0 = gp.viewMinY(), vy1 = gp.viewMaxY();

        Composite oc = g.getComposite();
        Object oh = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        for (Puddle p : puddles) {
            if (p.fill <= 0f) continue;
            float sx = p.x - ox, sy = p.y - oy;
            if (sx + p.rx < vx0 || sx - p.rx > vx1 || sy + p.ry < vy0 || sy - p.ry > vy1) continue;
            float s = 0.4f + 0.6f * p.fill;
            int w = Math.round(p.img.getWidth() * s), h = Math.round(p.img.getHeight() * s);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, p.fill * 2f)));
            g.drawImage(p.img, Math.round(sx - w / 2f), Math.round(sy - h / 2f), w, h, null);
        }

        Stroke os = g.getStroke();
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(225, 240, 255));
        for (Ring r : rings) {
            float k = r.age / r.life;
            int w = Math.max(3, Math.round(3 + k * r.maxW));
            int sx = Math.round(r.x - ox), sy = Math.round(r.y - oy);
            if (sx < vx0 - 60 || sx > vx1 + 60 || sy < vy0 - 60 || sy > vy1 + 60) continue;
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, (1f - k) * 0.75f)));
            g.drawOval(sx - w / 2, sy - w / 5, w, Math.max(2, w * 2 / 5));
        }
        g.setStroke(os);
        g.setComposite(oc);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                oh != null ? oh : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    }

    /** Tetesan cipratan yang melompat di atas tanah. Panggil dengan transform dunia aktif, SETELAH entity digambar. */
    public synchronized void drawSplash(Graphics2D g) {
        if (drops.isEmpty()) return;
        float ox = gp.player.x - gp.player.screenX, oy = gp.player.y - gp.player.screenY;
        Composite oc = g.getComposite();
        for (Drop d : drops) {
            float fade = Math.min(1f, (d.life - d.age) * 3f);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, fade) * 0.9f));
            g.setColor(d.white ? new Color(250, 253, 255) : new Color(170, 208, 244));
            int sx = Math.round(d.x - ox), sy = Math.round(d.y - oy - d.h);
            g.fillRect(sx - 1, sy - 1, CELL, CELL);
        }
        g.setComposite(oc);
    }
}
