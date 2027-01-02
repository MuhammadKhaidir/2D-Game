package Gfx;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import Entitas.Entity;
import Main.GamePanel;
import Main.GameSettings;

/**
 * Mesin grafis "2.5D". Urutan satu frame:
 *   begin()   -> dunia digambar ke buffer sendiri
 *   water()   -> tanah terlihat timbul (tebing), kilau air, pantulan
 *   shadows() -> bayangan siluet mengikuti matahari / bulan / lampu
 *   end()     -> peta cahaya, bloom, blur kedalaman, color grading, vinyet
 *   overlay() -> partikel yang harus tetap menyala
 */
public final class Renderer {

    /** Level grafik, dari paling ringan. LOW = tampilan asli tanpa mesin cahaya. */
    public static final int LOW = 0, MEDIUM = 1, HIGH = 2, ULTRA = 3;
    private static final String[] NAMES = {"LOW", "MEDIUM", "HIGH", "ULTRA"};

    private static final int CELL = 4;   // 1 sel peta cahaya = 4x4 piksel buffer

    private final GamePanel gp;
    private int quality = GameSettings.loadGraphics(NAMES, HIGH);
    private long toastUntil = 0;

    // buffer utama
    private BufferedImage scene;
    private int[] pix;
    private int bw, bh;
    private Graphics2D sceneG, screenG;

    // bayangan & pantulan (setengah resolusi)
    private BufferedImage shadowImg, reflImg;
    private int[] shadowPix, reflPix;
    private byte[] mask, blurA, blurB;
    private int hw, hh;

    // peta cahaya (resolusi 1/4)
    private int lw, lh;
    private int[] mR, mG, mB, aR, aG, aB, dR, dG, dB, tmp, bR, bG, bB;
    private final int[] lutR = new int[768], lutG = new int[768], lutB = new int[768];
    private float[] cloud;

    private static final class Caster {
        BufferedImage img;
        float x, y, w, h, alpha;
        boolean prop, floating;
    }

    private List<Caster> casters = new ArrayList<>(), lastCasters = new ArrayList<>();
    private List<Light> lights = new ArrayList<>(), lastLights = new ArrayList<>();
    private int[] water = new int[3 * 512];
    private int waterCount = 0;

    private final Sky sky = new Sky();
    private final Particles particles = new Particles();
    private final AffineTransform worldTx = new AffineTransform();
    private float offX, offY;
    private String lastScene = "";
    private long lastNanos = 0;
    private float dt = 0.025f, time = 0, flash = 0;
    private boolean outside, underwater, raining;
    private float wet = 0f;   // 0 cerah .. 1 hujan, berubah pelan supaya warna langit tidak meloncat

    public Renderer(GamePanel gp) { this.gp = gp; }

    public boolean enabled() { return quality != LOW; }

    public int quality() { return quality; }

    public static String qualityName(int q) { return NAMES[q]; }

    public boolean has(GfxOption o) { return enabled() && o.on(quality); }

    /** Centang / hapus centang satu efek. Dari LOW, mencentang otomatis menyalakan mesin cahaya. */
    public void toggle(GfxOption o) {
        boolean next = !has(o);
        if (!enabled()) {
            setQuality(MEDIUM);
            for (GfxOption x : GfxOption.values()) x.set(false);
        }
        o.set(next);
    }

    /** F8: ULTRA -> HIGH -> MEDIUM -> LOW -> ULTRA */
    public void cycleQuality() {
        setQuality((quality + NAMES.length - 1) % NAMES.length);
        toastUntil = System.currentTimeMillis() + 2200;
    }

    /** Ganti level grafik (LOW..ULTRA) dan simpan pilihannya. */
    public void setQuality(int q) {
        quality = Math.max(LOW, Math.min(ULTRA, q));
        lastCasters.clear();
        lastLights.clear();
        particles.clear();
        GameSettings.saveGraphics(NAMES[quality]);
        GfxOption.applyPreset(quality);
    }

    // ================================================================ frame

    /** Mulai frame dunia. Kembalikan Graphics yang harus dipakai menggambar dunia. */
    /**
     * MEDIUM & HIGH: dunia digambar LANGSUNG ke layar (dibantu GPU), cahaya & bayangan ditempel sebagai lapisan kecil.
     * Cuma ULTRA yang masih menghitung tiap pixel di CPU.
     */
    private boolean direct;
    private final AffineTransform baseTx = new AffineTransform();
    private BufferedImage tintImg;
    private int[] tintPix;

    public Graphics2D begin(Graphics2D screen) {
        Fx.active = null;
        if (!enabled()) return screen;
        screenG = screen;
        // dunia dirender di resolusi asli game; pembesaran layar (125% / 150%) dikerjakan GPU, jadi tetap ringan
        direct = !(has(GfxOption.BLOOM) || has(GfxOption.REFLECTION) || has(GfxOption.BLUR));
        baseTx.setTransform(screen.getTransform());
        int ss = direct ? 1 : gp.frameScale;
        if (scene == null || bw != gp.screenWidth * ss) allocate(gp.screenWidth * ss, gp.screenHeight * ss);

        long now = System.nanoTime();
        dt = lastNanos == 0 ? 0.025f : Math.min(0.06f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        time += dt;

        outside = gp.gameState == GamePanel.GameState.OUTSIDE;
        boolean domain = gp.gameState == GamePanel.GameState.DOMAIN;
        underwater = domain && gp.domainManager.isWaterDomain();
        String id = gp.gameState + (underwater ? "w" : "") + (domain && gp.domainManager.isInRoom() ? "r" : "");
        if (!id.equals(lastScene)) {   // pindah tempat: catatan frame lama tidak berlaku
            lastScene = id;
            casters.clear(); lastCasters.clear(); lights.clear(); lastLights.clear();
            particles.clear();
        }
        raining = outside && gp.world.isRaining && gp.snow.intensity() < 0.5f;
        wet += ((raining ? 1f : 0f) - wet) * Math.min(1f, dt * 1.2f);
        if (!outside) wet = 0f;
        updateSky();

        offX = gp.player.x - gp.player.screenX;
        offY = gp.player.y - gp.player.screenY;
        casters.clear();
        lights.clear();
        waterCount = 0;

        if (direct) {
            worldTx.setToIdentity();
            Fx.active = this;
            return screen;
        }
        sceneG = scene.createGraphics();
        sceneG.setColor(Color.BLACK);
        sceneG.fillRect(0, 0, bw, bh);
        sceneG.scale(ss, ss);
        worldTx.setToScale(ss, ss);
        Fx.active = this;
        return sceneG;
    }

    private void allocate(int w, int h) {
        bw = w; bh = h;
        scene = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        pix = ((DataBufferInt) scene.getRaster().getDataBuffer()).getData();
        hw = (w + 1) / 2; hh = (h + 1) / 2;
        shadowImg = new BufferedImage(hw, hh, BufferedImage.TYPE_INT_ARGB_PRE);
        shadowPix = ((DataBufferInt) shadowImg.getRaster().getDataBuffer()).getData();
        reflImg = new BufferedImage(hw, hh, BufferedImage.TYPE_INT_ARGB_PRE);
        reflPix = ((DataBufferInt) reflImg.getRaster().getDataBuffer()).getData();
        mask = new byte[w * h];
        blurA = new byte[hw * hh];
        blurB = new byte[hw * hh];
        lw = w / CELL + 2; lh = h / CELL + 2;
        int n = lw * lh;
        tintImg = new BufferedImage(lw, lh, BufferedImage.TYPE_INT_ARGB);
        tintPix = ((DataBufferInt) tintImg.getRaster().getDataBuffer()).getData();
        mR = new int[n]; mG = new int[n]; mB = new int[n];
        aR = new int[n]; aG = new int[n]; aB = new int[n];
        dR = new int[n]; dG = new int[n]; dB = new int[n];
        bR = new int[n]; bG = new int[n]; bB = new int[n];
        tmp = new int[n];
    }

    private void updateSky() {
        if (outside) {
            sky.set(gp.world.hour + gp.world.minute / 60f);
            float snow = gp.snow.intensity(), curse = gp.curse.intensity();
            tint(0.90f, 0.98f, 1.10f, snow * 0.7f);
            float dim = 1f - 0.13f * snow * (1f - sky.night);
            sky.r *= dim; sky.g *= dim; sky.b *= dim;
            tint(0.88f, 0.74f, 1.06f, curse * 0.8f);
            tint(0.72f, 0.78f, 0.90f, wet);
            sky.shadowAlpha *= 1f - 0.55f * wet;
            sky.golden *= 1f - 0.85f * wet;
            sky.night = Math.max(sky.night, 0.18f * wet);
        } else if (underwater) {
            sky.indoor(0.82f, 0.96f, 1.10f, 0.4f);
        } else if (gp.gameState == GamePanel.GameState.INSIDE) {
            sky.indoor(0.84f, 0.74f, 0.68f, 0.55f);
        } else {
            sky.indoor(0.80f, 0.80f, 0.96f, 0.75f);
        }
    }

    private void tint(float r, float g, float b, float k) {
        sky.r *= 1 + (r - 1) * k;
        sky.g *= 1 + (g - 1) * k;
        sky.b *= 1 + (b - 1) * k;
    }

    // ============================================================ pencatatan

    void recordFloating(Graphics2D g, Image img, int x, int y, int w, int h) {
        int before = casters.size();
        record(g, img, x, y, w, h, false);
        if (casters.size() > before) casters.get(before).floating = true;
    }

    void record(Graphics2D g, Image img, int x, int y, int w, int h, boolean prop) {
        if (!(img instanceof BufferedImage) || w == 0 || h == 0) return;
        Composite c = g.getComposite();
        float a = c instanceof AlphaComposite ? ((AlphaComposite) c).getAlpha() : 1f;
        if (a < 0.05f) return;
        Caster k = new Caster();
        k.img = (BufferedImage) img;
        k.x = x + offX; k.y = y + offY; k.w = w; k.h = h;
        k.alpha = a;
        k.prop = prop;
        casters.add(k);
    }

    void waterTile(Graphics2D g, int x, int y, int size) {
        if (waterCount * 3 + 3 > water.length) water = Arrays.copyOf(water, water.length * 2);
        water[waterCount * 3] = x;
        water[waterCount * 3 + 1] = y;
        water[waterCount * 3 + 2] = size;
        waterCount++;
    }

    void buildingLights(int tile, int x, int y, int w, int h) {
        float wx = x + offX, wy = y + offY;
        float n = sky.night;
        if (n < 0.05f) return;
        float flicker = flicker(wx);
        switch (tile) {
            case 11:   // rumah dekat spawn
                add(wx + w * 0.34f, wy + h * 0.68f, 130, 0.50f * n * flicker, 0xFFB45A, 0.30f, true, false);
                add(wx + w * 0.66f, wy + h * 0.68f, 130, 0.50f * n * flicker, 0xFFB45A, 0.30f, true, false);
                break;
            case 63:   // biara
                add(wx + w * 0.5f, wy + h * 0.72f, 190, 1.1f * n * flicker, 0xFFD48A, 0.55f, true, false);
                break;
            case 70:   // rumah penyihir
                add(wx + w * 0.5f, wy + h * 0.68f, 250, 1.15f * n * flicker, 0x8CFF9A, 0.6f, true, true);
                break;
            case 72:   // tambang golem
                add(wx + w * 0.5f, wy + h * 0.7f, 220, 1.2f * n * flicker, 0xFF8A3A, 0.55f, true, true);
                break;
            default:
                break;
        }
    }

    void crystalLight(int x, int y, boolean cursed) {
        float pulse = 0.8f + 0.2f * (float) Math.sin(time * 2.2 + x * 0.01);
        add(x, y, 120, (0.3f + 0.75f * sky.night) * pulse, cursed ? 0xB060FF : 0x60D8FF, 0.45f, true, false);
    }

    private void add(float x, float y, float radius, float power, int rgb, float halo, boolean casts, boolean fire) {
        if (power > 0.03f) lights.add(new Light(x, y, radius, power, rgb, halo, casts, fire));
    }

    private float flicker(float seed) {
        return 0.92f + 0.05f * (float) Math.sin(time * 9.0 + seed) + 0.03f * (float) Math.sin(time * 23.0 + seed * 3);
    }

    // ================================================================== air

    /** Panggil setelah tile dasar digambar, dengan transform dunia aktif. */
    public void water(Graphics2D g) {
        if (Fx.active != this) return;
        takeWorld(g);
        if (direct || waterCount == 0 || !has(GfxOption.REFLECTION)) return;   // jalur GPU: air cukup dari WaterAnimator
        double k = worldTx.getScaleX();
        double tx = worldTx.getTranslateX(), ty = worldTx.getTranslateY();
        Arrays.fill(mask, (byte) 0);
        int minX = bw, maxX = 0, minY = bh, maxY = 0;
        for (int i = 0; i < waterCount; i++) {
            int x0 = Math.max(0, (int) Math.floor(water[i * 3] * k + tx));
            int y0 = Math.max(0, (int) Math.floor(water[i * 3 + 1] * k + ty));
            int x1 = Math.min(bw, (int) Math.ceil((water[i * 3] + water[i * 3 + 2]) * k + tx));
            int y1 = Math.min(bh, (int) Math.ceil((water[i * 3 + 1] + water[i * 3 + 2]) * k + ty));
            if (x0 >= x1 || y0 >= y1) continue;
            minX = Math.min(minX, x0); maxX = Math.max(maxX, x1);
            minY = Math.min(minY, y0); maxY = Math.max(maxY, y1);
            for (int y = y0; y < y1; y++) {
                for (int p = y * bw + x0, e = y * bw + x1; p < e; p++) {
                    int c = pix[p];
                    int r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255;
                    if ((b > r + 40 && b >= gg - 6) || (r > 140 && gg > 185 && b > 205 && b >= r)) mask[p] = 1;
                }
            }
        }
        if (minX >= maxX) return;
        boolean reflect = quality >= HIGH && drawReflections();
        shadeWater(minX, minY, maxX, maxY, k, tx, ty, reflect);
    }

    private boolean drawReflections() {
        Arrays.fill(reflPix, 0);
        Graphics2D r = reflImg.createGraphics();
        boolean any = false;
        Point2D.Float foot = new Point2D.Float();
        for (Caster c : lastCasters) {
            SpriteCache.Shape s = SpriteCache.shape(c.img);
            if (s.silhouette == null) continue;
            float sx = c.w / c.img.getWidth(), sy = c.h / c.img.getHeight();
            foot.setLocation(c.x - offX + s.footX * sx, c.y - offY + s.footY * sy);
            worldTx.transform(foot, foot);
            if (!nearWater((int) foot.x, (int) foot.y)) continue;
            double k = worldTx.getScaleX() * 0.5;
            AffineTransform at = new AffineTransform(sx * k, 0, 0, -sy * k * 0.8,
                    foot.x * 0.5 - s.footX * sx * k, foot.y * 0.5 + s.footY * sy * k * 0.8);
            r.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, c.alpha));
            r.drawImage(c.img, at, null);
            any = true;
        }
        r.dispose();
        return any;
    }

    private boolean nearWater(int x, int y) {
        for (int dy = 4; dy <= 100; dy += 16) {
            for (int dx = -24; dx <= 24; dx += 24) {
                int px = x + dx, py = y + dy;
                if (px >= 0 && py >= 0 && px < bw && py < bh && mask[py * bw + px] != 0) return true;
            }
        }
        return false;
    }

    private void shadeWater(int x0, int y0, int x1, int y1, double k, double tx, double ty, boolean reflect) {
        final int cliff = Math.max(4, (int) Math.round(11 * k));
        final int shade = Math.max(4, (int) Math.round(13 * k));
        final int minRun = Math.max(5, (int) Math.round(9 * k));
        final int lip = Math.max(1, (int) Math.round(3 * k));
        final double inv = 1.0 / k;
        final float t = time;
        final int glint = (int) (30 + 50 * sky.golden + 25 * sky.night);

        // 1) kilau dan pantulan (per baris, bisa paralel). Semuanya per BLOK 6 px dunia, sama dengan blok air di WaterAnimator,
        //    jadi pantulan jadi mozaik dan kilau jadi kotak (pixel art), bukan gradasi halus.
        final int blkPx = Math.max(1, (int) Math.round(6 * k));
        IntStream.range(y0, y1).parallel().forEach(y -> {
            double wy = (y - ty) * inv + offY;
            int wby = (int) Math.floor(wy / 6);
            int yq = (int) Math.round(((wby * 6 + 3) - offY) * k + ty);
            int wave = (int) Math.round(Math.sin((wby * 6 + 3) * 0.16 + t * 2.4) * 0.9) * blkPx;
            for (int x = x0, p = y * bw + x0; x < x1; x++, p++) {
                if (mask[p] == 0) continue;
                int c = pix[p];
                int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                double wx = (x - tx) * inv + offX;
                int wbx = (int) Math.floor(wx / 6);
                if (reflect && yq >= 0) {
                    int xq = (int) Math.round(((wbx * 6 + 3) - offX) * k + tx);
                    int sx = (xq + wave) >> 1;
                    int ry = yq >> 1;
                    if (sx >= 0 && sx < hw && ry * hw + sx < reflPix.length) {
                        int q = reflPix[ry * hw + sx];
                        int a = (q >>> 24) * 105 >> 8;
                        if (a > 0) {
                            int qa = q >>> 24;   // premultiplied
                            int qr = ((q >> 16) & 255) * 255 / qa, qg = ((q >> 8) & 255) * 255 / qa, qb = (q & 255) * 255 / qa;
                            r += ((qr * 3 >> 2) - r) * a >> 8;
                            g += ((qg * 7 >> 3) - g) * a >> 8;
                            b += (qb - b) * a >> 8;
                        }
                    }
                }
                int hash = (wbx * 73856093) ^ (wby * 19349663);
                if (((hash >>> 8) & 511) < 6) {
                    float tw = (float) Math.sin(t * 3.1 + (hash & 1023) * 0.0123f);
                    if (tw > 0.55f) {
                        int add = (int) ((tw - 0.55f) * 2.2f * glint) + 20;
                        r = Math.min(255, r + add);
                        g = Math.min(255, g + add);
                        b = Math.min(255, b + add);
                    }
                }
                pix[p] = (r << 16) | (g << 8) | b;
            }
        });

        // 2) tebing: air yang berada tepat di bawah daratan jadi dinding tanah + bayangan (tanah tampak timbul)
        for (int x = x0; x < x1; x++) {
            int run = y0 == 0 ? minRun : 0;
            int depth = -1, base = 0;
            for (int y = Math.max(0, y0 - minRun - 2), p = y * bw + x; y < y1; y++, p += bw) {
                if (mask[p] == 0) {
                    run++;
                    depth = -1;
                    continue;
                }
                if (run >= minRun) {
                    depth = 0;
                    base = y >= lip + 1 ? pix[p - bw] : 0x6A5030;
                    for (int j = 1; j <= lip && y - j >= 0; j++) pix[p - bw * j] = mix(pix[p - bw * j], 0xFFF2B8, 46);
                }
                run = 0;
                if (depth < 0) continue;
                if (depth < cliff) {
                    int ax = (int) Math.floor(((x - tx) * inv + offX) / 4);
                    int ay = (int) (depth * inv / 4);
                    int noise = ((ax * 31 + ay * 17) ^ (ax * ax * 7)) & 15;
                    int col = mix(base, 0x4A2E22, 170);
                    int f = 292 - depth * 150 / cliff + (noise - 7) * 5;
                    pix[p] = scale(col, f);
                } else if (depth < cliff + Math.max(1, lip - 1)) {
                    pix[p] = mix(pix[p], 0xD8F4FF, 120);
                } else if (depth < cliff + shade) {
                    pix[p] = scale(pix[p], 165 + (depth - cliff) * 91 / shade);
                } else {
                    depth = -1;
                    continue;
                }
                depth++;
            }
        }
    }

    private static int mix(int a, int b, int t) {
        int rb = (a & 0xFF00FF) + ((((b & 0xFF00FF) - (a & 0xFF00FF)) * t) >> 8) & 0xFF00FF;
        int g = (a & 0x00FF00) + ((((b & 0x00FF00) - (a & 0x00FF00)) * t) >> 8) & 0x00FF00;
        return rb | g;
    }

    private static int scale(int c, int f) {
        int r = Math.min(255, ((c >> 16) & 255) * f >> 8);
        int g = Math.min(255, ((c >> 8) & 255) * f >> 8);
        int b = Math.min(255, (c & 255) * f >> 8);
        return (r << 16) | (g << 8) | b;
    }

    // ============================================================= bayangan

    /** Panggil setelah lantai / benda rata digambar dan SEBELUM benda berdiri, dengan transform dunia aktif. */
    public void shadows(Graphics2D g) {
        if (Fx.active != this || !GameSettings.shadows()) return;
        takeWorld(g);
        if (lastCasters.isEmpty()) return;
        Arrays.fill(shadowPix, 0);
        Graphics2D s = shadowImg.createGraphics();
        SpriteCache.smooth(s);
        double k = worldTx.getScaleX() * 0.5;
        Point2D.Float foot = new Point2D.Float();
        for (Caster c : lastCasters) {
            SpriteCache.Shape sh = SpriteCache.shape(c.img);
            if (sh.silhouette == null || c.floating) continue;
            float sx = c.w / c.img.getWidth(), sy = c.h / c.img.getHeight();
            float fwx = c.x + sh.footX * sx, fwy = c.y + sh.footY * sy;
            foot.setLocation(fwx - offX, fwy - offY);
            worldTx.transform(foot, foot);
            double hx = foot.x * 0.5, hy = foot.y * 0.5;
            float reach = Math.abs(c.h) * (float) worldTx.getScaleX() * 1.6f;
            if (foot.x < -reach || foot.x > bw + reach || foot.y < -reach || foot.y > bh + reach) continue;

            // bayangan matahari / bulan
            cast(s, sh, sx, sy, k, hx, hy, sky.shadowKx, sky.shadowKy, sky.shadowAlpha * c.alpha);

            // bayangan dari lampu terkuat di dekatnya: menjauh dari lampu
            Light best = null;
            float bestF = 0.12f, bdx = 0, bdy = 0;
            for (Light l : lastLights) {
                if (!l.casts) continue;
                float dx = fwx - l.x, dy = fwy - l.y;
                float d2 = dx * dx + dy * dy * 1.6f;
                if (d2 >= l.radius * l.radius || d2 < 26 * 26) continue;
                float f = l.power * (1f - d2 / (l.radius * l.radius));
                if (f > bestF) { bestF = f; best = l; bdx = dx; bdy = dy; }
            }
            if (best != null) {
                float d = (float) Math.sqrt(bdx * bdx + bdy * bdy);
                float len = 0.55f + 0.9f * Math.min(1f, d / best.radius);
                float kx = bdx / d * len, ky = bdy / d * len * 0.8f;
                if (Math.abs(ky) < 0.16f) ky = ky < 0 ? -0.16f : 0.16f;
                cast(s, sh, sx, sy, k, hx, hy, kx, ky, Math.min(0.5f, bestF * 0.6f) * c.alpha);
            }
        }
        s.dispose();
        applyShadows(g);
    }

    /** Transform dunia terhadap buffer cahaya (di jalur GPU, skala frame dikeluarkan dulu). */
    private void takeWorld(Graphics2D g) {
        worldTx.setTransform(g.getTransform());
        if (!direct) return;
        try {
            worldTx.preConcatenate(baseTx.createInverse());
        } catch (java.awt.geom.NoninvertibleTransformException e) {
            worldTx.setToIdentity();
        }
    }

    /** Tempel gambar kecil ke layar (koordinat layar, diperhalus). */
    private void stamp(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        AffineTransform t = g.getTransform();
        Object hint = g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
        g.setTransform(baseTx);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, x, y, w, h, null);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                hint != null ? hint : java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setTransform(t);
    }

    /** Proyeksikan siluet ke tanah: titik setinggi H di atas kaki jatuh di kaki + (H*kx, H*ky). */
    private static void cast(Graphics2D g, SpriteCache.Shape sh, float sx, float sy, double k,
                             double footX, double footY, float kx, float ky, float alpha) {
        if (alpha < 0.03f) return;
        double a = sx * sh.toSource * k;              // lebar per piksel siluet
        double v = sy * sh.toSource * k;              // tinggi per piksel siluet
        double fu = sh.footX / sh.toSource, fv = sh.footY / sh.toSource;
        AffineTransform at = new AffineTransform(a, 0, -v * kx, -v * ky,
                footX - a * fu + v * kx * fv, footY + v * ky * fv);
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha)));
        g.drawImage(sh.silhouette, at, null);
    }

    private void applyShadows(Graphics2D layar) {
        final int cap = 150;
        for (int i = 0; i < shadowPix.length; i++) blurA[i] = (byte) Math.min(cap, shadowPix[i] >>> 24);
        // blur 3x3 terpisah supaya tepi bayangan lembut
        for (int y = 0; y < hh; y++) {
            int row = y * hw;
            for (int x = 0; x < hw; x++) {
                int l = blurA[row + Math.max(0, x - 1)] & 255, c = blurA[row + x] & 255, r = blurA[row + Math.min(hw - 1, x + 1)] & 255;
                blurB[row + x] = (byte) ((l + 2 * c + r) >> 2);
            }
        }
        for (int y = 0; y < hh; y++) {
            int up = Math.max(0, y - 1) * hw, row = y * hw, dn = Math.min(hh - 1, y + 1) * hw;
            for (int x = 0; x < hw; x++) {
                blurA[row + x] = (byte) (((blurB[up + x] & 255) + 2 * (blurB[row + x] & 255) + (blurB[dn + x] & 255)) >> 2);
            }
        }
        if (direct) {
            for (int i = 0; i < shadowPix.length; i++) {
                int a = blurA[i] & 255;   // ARGB premultiplied, bayangan sedikit biru
                shadowPix[i] = (a << 24) | ((a * 8 >> 8) << 8) | (a * 30 >> 8);
            }
            stamp(layar, shadowImg, 0, 0, hw * 2, hh * 2);
            return;
        }
        IntStream.range(0, bh).parallel().forEach(y -> {
            int row = (y >> 1) * hw;
            for (int x = 0, p = y * bw; x < bw; x++, p++) {
                int a = blurA[row + (x >> 1)] & 255;
                if ((x & 1) != 0 && (x >> 1) + 1 < hw) a = (a + (blurA[row + (x >> 1) + 1] & 255)) >> 1;
                if (a == 0) continue;
                int c = pix[p];
                int r = ((c >> 16) & 255) * (256 - a) >> 8;
                int g = ((c >> 8) & 255) * (256 - (a * 236 >> 8)) >> 8;
                int b = (c & 255) * (256 - (a * 190 >> 8)) >> 8;    // bayangan sedikit biru
                pix[p] = (r << 16) | (g << 8) | b;
            }
        });
    }

    // ============================================================= cahaya

    /** Selesaikan frame: terapkan cahaya + pasca-proses lalu tempel ke layar. */
    public void end() {
        if (Fx.active != this) return;
        Fx.active = null;
        if (!direct) sceneG.dispose();

        gatherLights();
        flash = particles.lightning(raining, dt);
        spawnParticles();
        particles.update(dt);
        buildLightMap();
        if (direct) {
            tint();
        } else {
            if (has(GfxOption.BLOOM) || has(GfxOption.BLUR)) {
                downsample();
                buildBloom();
            }
            buildGrade();
            composite();
            screenG.drawImage(scene, 0, 0, gp.screenWidth, gp.screenHeight, null);
        }

        List<Caster> c = lastCasters; lastCasters = casters; casters = c;
        List<Light> l = lastLights; lastLights = lights; lights = l;
    }

    /** Peta cahaya (kali + tambah) didekati dengan satu lapisan transparan kecil yang diperbesar GPU. */
    private void tint() {
        for (int k = 0; k < mR.length; k++) {
            float r = mR[k] / 256f, g = mG[k] / 256f, b = mB[k] / 256f;
            float a = Math.max(0.08f, Math.min(0.85f, 1f - (r + g + b) / 3f));
            int cr = tintChannel(r, aR[k], a), cg = tintChannel(g, aG[k], a), cb = tintChannel(b, aB[k], a);
            tintPix[k] = ((int) (a * 255) << 24) | (cr << 16) | (cg << 8) | cb;
        }
        stamp(screenG, tintImg, -CELL / 2, -CELL / 2, lw * CELL, lh * CELL);
    }

    /** Pas untuk warna dasar setengah terang (0,45): hasil = dasar x kali + tambah. */
    private static int tintChannel(float mul, int add, float a) {
        float c = (add / 255f + 0.45f * (mul - (1f - a))) / a;
        return c <= 0 ? 0 : c >= 1 ? 255 : (int) (c * 255);
    }

    private void gatherLights() {
        float n = sky.night;
        int ts = gp.tileSize;
        float px = gp.player.x + ts / 2f, py = gp.player.y + ts * 0.7f;
        add(px, py, 270, 1.05f * n * flicker(1), 0xFFC078, 0.22f, true, false);

        Entitas.TransformFx morph = gp.player.transformFx;
        if (morph.isPlaying()) add(px, py, morph.lightRadius(), morph.lightPower(), morph.lightColor(), 0.35f, false, false);

        if (gp.player.skillManager != null) {
            if (gp.player.skillManager.skillZ.isActive) add(px, py, 320, 0.9f, 0x70C8FF, 0.5f, true, false);
            if (gp.player.skillManager.skillX.isActive) add(px, py, 320, 0.9f, 0xFFA040, 0.5f, true, true);
            if (gp.player.skillManager.skillC.isActive) add(px, py, 360, 0.9f, 0xB070FF, 0.5f, true, false);
        }

        if (outside) {
            for (Entity e : gp.npc) {
                if (e != null && !e.isDead) add(e.x + ts / 2f, e.y + ts * 0.8f, 125, 0.48f * n * flicker(e.x), 0xFFB060, 0.2f, true, false);
            }
            for (Entity e : gp.monsters) {
                if (e != null && !e.isDead && e.isHit) add(e.x + ts / 2f, e.y + ts / 2f, 130, 0.8f, 0xFF7050, 0.6f, false, false);
            }
            float pulse = 0.8f + 0.2f * (float) Math.sin(time * 2.0);
            add(World.RaceAltar.WORLD_X + World.RaceAltar.DRAW_W / 2f, World.RaceAltar.WORLD_Y + 24, 150,
                    (0.2f + 0.8f * n) * pulse, 0xB88CFF, 0.5f, true, false);
            add(World.WaterPortal.OUT_X, World.WaterPortal.OUT_Y, 210, (0.25f + 0.85f * n) * pulse, 0x48D8FF, 0.5f, true, false);
            for (Item.DropItem d : gp.drops) add(d.x + 16, d.y + 16, 70, 0.35f + 0.5f * n, 0xFFDC70, 0.55f, false, false);
        } else if (underwater) {
            for (Entity e : gp.domainManager.getDrownedSoldiers()) {
                if (e != null) add(e.x + ts / 2f, e.y + ts / 2f, 150, 0.55f, 0x50FFD0, 0.35f, true, false);
            }
        } else if (gp.gameState == GamePanel.GameState.INSIDE) {
            add(px - 190, py - 130, 330, 0.75f * flicker(7), 0xFFA050, 0.15f, true, false);
            add(px + 210, py - 90, 300, 0.45f * flicker(19), 0xFFD090, 0.10f, true, false);
        } else {
            for (Entity e : gp.domainManager.getSkeletons()) {
                if (e != null && !e.isDead) add(e.x + ts / 2f, e.y + ts / 2f, 130, 0.65f, 0x70E8D0, 0.35f, false, false);
            }
            for (Entity e : gp.domainManager.getRoomSkeletons()) {
                if (e != null && !e.isDead) add(e.x + ts / 2f, e.y + ts / 2f, 130, 0.65f, 0x70E8D0, 0.35f, false, false);
            }
            Entity boss = gp.domainManager.getBossSkeleton();
            if (boss != null && !boss.isDead) add(boss.x + ts, boss.y + ts, 330, 0.95f * flicker(3), 0xFF5038, 0.45f, true, true);
            Entity dm = gp.domainManager.darkMerchant;
            if (dm != null) add(dm.x + ts / 2f, dm.y + ts / 2f, 210, 0.9f * flicker(5), 0xB868FF, 0.45f, true, false);
        }
    }

    private void spawnParticles() {
        if (!GameSettings.particles()) {
            particles.clear();
            return;
        }
        float s = (float) worldTx.getScaleX();
        float vx0 = (float) (-worldTx.getTranslateX() / s) + offX, vy0 = (float) (-worldTx.getTranslateY() / s) + offY;
        float vw = bw / s, vh = bh / s;
        if (outside) {
            float calm = 1f - Math.max(gp.snow.intensity(), gp.curse.intensity());
            if (!raining && calm > 0.6f) {
                if (sky.night > 0.55f && particles.count(Particles.FIREFLY) < 34 && particles.random() < 0.25f) {
                    particles.add(Particles.FIREFLY, vx0 + particles.random() * vw, vy0 + particles.random() * vh,
                            particles.random() * 12 - 6, particles.random() * 10 - 5, 4 + particles.random() * 5);
                }
                if (sky.sun > 0.6f && particles.count(Particles.POLLEN) < 45 && particles.random() < 0.35f) {
                    particles.add(Particles.POLLEN, vx0 + particles.random() * vw, vy0 + particles.random() * vh,
                            6 + particles.random() * 14, -3 + particles.random() * 8, 3 + particles.random() * 4);
                }
                if (!casters.isEmpty() && particles.count(Particles.LEAF) < 16 && particles.random() < 0.09f) {
                    Caster c = casters.get((int) (particles.random() * casters.size()));
                    if (c.prop && c.w >= 150 && c.h <= c.w * 1.15f) {   // seukuran pohon
                        Particles.P p = particles.add(Particles.LEAF, c.x + c.w * (0.25f + particles.random() * 0.5f),
                                c.y + c.h * (0.2f + particles.random() * 0.3f),
                                8 + particles.random() * 16, 24 + particles.random() * 20, 4.5f);
                        p.floor = c.y + c.h * (0.9f + particles.random() * 0.15f);
                    }
                }
            }
            if (raining) {
                for (int i = 0; i < 3; i++) {
                    particles.add(Particles.SPLASH, vx0 + particles.random() * vw, vy0 + particles.random() * vh, 0, 0, 0.35f);
                }
            }
        } else if (particles.count(Particles.POLLEN) < 30 && particles.random() < 0.2f) {
            particles.add(Particles.POLLEN, vx0 + particles.random() * vw, vy0 + particles.random() * vh,
                    -5 + particles.random() * 10, underwater ? -22 : -6, 3 + particles.random() * 3);
        }
        for (Light l : lights) {
            if (l.fire && particles.count(Particles.EMBER) < 40 && particles.random() < 0.12f) {
                particles.add(Particles.EMBER, l.x + particles.random() * 40 - 20, l.y + particles.random() * 16,
                        particles.random() * 16 - 8, -22 - particles.random() * 28, 1.2f + particles.random() * 1.4f);
            }
        }
        for (Particles.P p : particles.list) {
            if (p.kind == Particles.FIREFLY) {
                float f = Math.min(1f, Math.min(p.age, p.life - p.age)) * (0.55f + 0.45f * (float) Math.sin(p.age * 4f + p.phase));
                add(p.x, p.y, 46, 0.55f * Math.max(0, f), 0xA8FF60, 0.2f, false, false);
            }
        }
    }

    private void buildCloud() {
        // value noise yang bisa diulang (256 x 256) untuk bayangan awan
        cloud = new float[256 * 256];
        java.util.Random rnd = new java.util.Random(99);
        for (int octave = 0, cells = 5; octave < 3; octave++, cells *= 2) {
            float[] g = new float[cells * cells];
            for (int i = 0; i < g.length; i++) g[i] = rnd.nextFloat();
            float amp = 0.57f / (1 << octave);
            for (int y = 0; y < 256; y++) {
                float fy = y * cells / 256f;
                int y0 = (int) fy;
                float ty = Sky.smooth(fy - y0);
                for (int x = 0; x < 256; x++) {
                    float fx = x * cells / 256f;
                    int x0 = (int) fx;
                    float tx = Sky.smooth(fx - x0);
                    int x1 = (x0 + 1) % cells, y1 = (y0 + 1) % cells;
                    float a = g[y0 * cells + x0] + (g[y0 * cells + x1] - g[y0 * cells + x0]) * tx;
                    float b = g[y1 * cells + x0] + (g[y1 * cells + x1] - g[y1 * cells + x0]) * tx;
                    cloud[y * 256 + x] += (a + (b - a) * ty) * amp;
                }
            }
        }
    }

    private void buildLightMap() {
        if (cloud == null) buildCloud();
        float s = (float) worldTx.getScaleX();
        float tx = (float) worldTx.getTranslateX(), ty = (float) worldTx.getTranslateY();
        float cloudAmt = outside ? 0.30f * sky.sun * (1f - wet) + 0.22f * wet : 0f;
        float rays = outside && has(GfxOption.SUN_RAYS) ? sky.golden : 0f;
        boolean fog = outside && has(GfxOption.FOG), moody = outside && has(GfxOption.MOODY);
        float vig = has(GfxOption.VIGNETTE) ? 0.22f + 0.26f * sky.night : 0f;
        float flashR = flash * 0.75f, flashB = flash * 0.95f;

        for (int j = 0; j < lh; j++) {
            float by = j * CELL;
            float wy = (by - ty) / s + offY;
            float ny = by / bh;
            for (int i = 0; i < lw; i++) {
                float bx = i * CELL;
                float wx = (bx - tx) / s + offX;
                float nx = bx / bw;
                float shade = 1f;
                if (cloudAmt > 0.01f) {
                    int u = (int) Math.floor((wx + time * 34f) / 7f) & 255;
                    int v = (int) Math.floor((wy + time * 13f) / 7f) & 255;
                    shade = 1f - cloudAmt * Sky.smooth((cloud[v * 256 + u] - 0.46f) * 3.6f) + cloudAmt * 0.12f;
                }
                float r = sky.r * shade + flashR, g = sky.g * shade + flashR, b = sky.b * shade + flashB;
                float hr = 0, hg = 0, hb = 0;
                if (underwater) {   // jaring cahaya air
                    double c1 = Math.sin(wx * 0.031 + time * 1.3 + Math.sin(wy * 0.022 + time * 0.7) * 2);
                    double c2 = Math.sin(wy * 0.037 - time * 1.1 + Math.sin(wx * 0.019 - time * 0.5) * 2);
                    float ca = (float) Math.pow(Math.max(0, 1 - Math.abs(c1 + c2) * 0.8), 3) * 0.30f;
                    g += ca; b += ca * 0.9f; r += ca * 0.4f;
                }
                if (rays > 0.02f) {   // berkas sinar miring saat fajar / senja
                    float d = nx * 9f + ny * 5f * (sky.shadowKx > 0 ? 1f : -1f);
                    float band = (float) (Math.sin(d + time * 0.35) * Math.sin(d * 2.3 - time * 0.22));
                    float ray = Math.max(0f, band) * rays * Math.max(0f, 1f - ny * 0.85f);
                    hr += ray * 62; hg += ray * 40; hb += ray * 14;
                }
                if (outside) {   // kabut jarak di bagian atas layar
                    float haze = Math.max(0f, 1f - ny / 0.42f);
                    haze *= haze * (0.35f + 0.65f * sky.sun);
                    hr += haze * 14; hg += haze * 22; hb += haze * 34;
                }
                if (fog) {   // kabut: menebal ke atas, bergulung pelan
                    float roll = 0.75f + 0.25f * (float) Math.sin(wx * 0.006 + wy * 0.009 + time * 0.25);
                    float d = (0.35f + 0.65f * Math.max(0f, 1f - ny)) * roll * (1f - 0.55f * sky.night);
                    r *= 1f - 0.16f * d; g *= 1f - 0.12f * d; b *= 1f - 0.14f * d;
                    hr += d * 24; hg += d * 34; hb += d * 32;
                }
                if (moody) {   // mendung kehijauan ala shader Photon
                    r *= 0.84f; g *= 0.95f; b *= 0.89f;
                    hg += 5; hb += 3;
                }
                float dx = nx - 0.5f, dy = ny - 0.5f;
                float edge = Math.max(0f, (dx * dx + dy * dy) * 2f - 0.12f);
                float v = 1f - vig * Math.min(1f, edge * 1.25f);
                int k = j * lw + i;
                mR[k] = (int) (r * v * 256); mG[k] = (int) (g * v * 256); mB[k] = (int) (b * v * 256);
                aR[k] = (int) (hr * v); aG[k] = (int) (hg * v); aB[k] = (int) (hb * v);
            }
        }

        float haloScale = 0.25f + 0.75f * sky.night;
        for (Light l : lights) {
            float lx = (l.x - offX) * s + tx, ly = (l.y - offY) * s + ty, rad = l.radius * s;
            int i0 = Math.max(0, (int) ((lx - rad) / CELL)), i1 = Math.min(lw - 1, (int) ((lx + rad) / CELL) + 1);
            int j0 = Math.max(0, (int) ((ly - rad) / CELL)), j1 = Math.min(lh - 1, (int) ((ly + rad) / CELL) + 1);
            float inv = 1f / (rad * rad);
            for (int j = j0; j <= j1; j++) {
                float dy = (j * CELL - ly) * 1.28f;   // jangkauan lonjong = kesan bidang tanah miring
                for (int i = i0; i <= i1; i++) {
                    float dx = i * CELL - lx;
                    float f = 1f - (dx * dx + dy * dy) * inv;
                    if (f <= 0) continue;
                    float f2 = f * f * l.power * 256f;
                    float h = f * f * f * f * l.halo * l.power * haloScale * 52f;
                    int k = j * lw + i;
                    mR[k] += (int) (l.r * f2); mG[k] += (int) (l.g * f2); mB[k] += (int) (l.b * f2);
                    aR[k] += (int) (l.r * h); aG[k] += (int) (l.g * h); aB[k] += (int) (l.b * h);
                }
            }
        }
        for (int k = 0; k < mR.length; k++) {
            if (mR[k] > 345) mR[k] = 345;
            if (mG[k] > 345) mG[k] = 345;
            if (mB[k] > 345) mB[k] = 345;
        }
    }

    /** Versi kecil dari dunia yang sudah diterangi: bahan bloom dan blur kedalaman. */
    private void downsample() {
        IntStream.range(0, lh).parallel().forEach(j -> {
            int y0 = Math.min(bh - 1, Math.max(0, j * CELL - 1)), y1 = Math.min(bh - 1, j * CELL + 1);
            for (int i = 0; i < lw; i++) {
                int x0 = Math.min(bw - 1, Math.max(0, i * CELL - 1)), x1 = Math.min(bw - 1, i * CELL + 1);
                int a = pix[y0 * bw + x0], b = pix[y0 * bw + x1], c = pix[y1 * bw + x0], d = pix[y1 * bw + x1];
                int rb = ((a >> 2) & 0x3F3F3F) + ((b >> 2) & 0x3F3F3F) + ((c >> 2) & 0x3F3F3F) + ((d >> 2) & 0x3F3F3F);
                int k = j * lw + i;
                dR[k] = Math.min(255, (((rb >> 16) & 255) * mR[k] >> 8) + aR[k]);
                dG[k] = Math.min(255, (((rb >> 8) & 255) * mG[k] >> 8) + aG[k]);
                dB[k] = Math.min(255, ((rb & 255) * mB[k] >> 8) + aB[k]);
            }
        });
    }

    private void buildBloom() {
        float snow = outside ? gp.snow.intensity() : 0f;   // salju sudah putih: bloom ditahan biar detailnya tidak hilang
        int threshold = (int) (188 - 70 * sky.night + 55 * snow * (1f - sky.night));
        int strength = (int) (110 + 150 * sky.night + 50 * sky.golden);
        for (int k = 0; k < dR.length; k++) {
            int l = (dR[k] * 77 + dG[k] * 150 + dB[k] * 29) >> 8;
            int over = l - threshold;
            int f = over <= 0 ? 0 : over * strength / Math.max(1, 255 - threshold);
            bR[k] = dR[k] * f >> 8; bG[k] = dG[k] * f >> 8; bB[k] = dB[k] * f >> 8;
        }
        for (int pass = 0; pass < 2; pass++) { blur(bR, 4); blur(bG, 4); blur(bB, 4); }
        if (has(GfxOption.BLOOM)) for (int k = 0; k < aR.length; k++) {
            aR[k] += bR[k] * 3 >> 2; aG[k] += bG[k] * 3 >> 2; aB[k] += bB[k] * 3 >> 2;
        }
        if (has(GfxOption.BLUR)) { blur(dR, 1); blur(dG, 1); blur(dB, 1); }
    }

    private void blur(int[] a, int r) {
        int div = 2 * r + 1;
        for (int y = 0; y < lh; y++) {
            int row = y * lw, sum = 0;
            for (int i = -r; i <= r; i++) sum += a[row + Math.max(0, Math.min(lw - 1, i))];
            for (int x = 0; x < lw; x++) {
                tmp[row + x] = sum / div;
                sum += a[row + Math.min(lw - 1, x + r + 1)] - a[row + Math.max(0, x - r)];
            }
        }
        for (int x = 0; x < lw; x++) {
            int sum = 0;
            for (int i = -r; i <= r; i++) sum += tmp[Math.max(0, Math.min(lh - 1, i)) * lw + x];
            for (int y = 0; y < lh; y++) {
                a[y * lw + x] = sum / div;
                sum += tmp[Math.min(lh - 1, y + r + 1) * lw + x] - tmp[Math.max(0, y - r) * lw + x];
            }
        }
    }

    /** Kurva kontras per kanal + warna bayangan (malam kebiruan, senja hangat). */
    private void buildGrade() {
        float contrast = 0.20f + 0.08f * sky.golden;
        for (int i = 0; i < lutR.length; i++) {
            float v = i / 255f;
            if (v > 0.82f) v = 0.82f + 0.18f * (float) (1 - Math.exp(-(v - 0.82f) / 0.18f));   // highlight tidak langsung putih
            float c = v + (v * v * (3 - 2 * v) - v) * contrast;
            float dark = (1 - Math.min(1, v)) * (1 - Math.min(1, v));
            float r = c + dark * (0.012f * sky.golden - 0.004f * sky.night);
            float g = c + dark * 0.004f;
            float b = c + dark * (0.014f + 0.030f * sky.night);
            lutR[i] = Math.max(0, Math.min(255, Math.round(r * 255)));
            lutG[i] = Math.max(0, Math.min(255, Math.round(g * 255)));
            lutB[i] = Math.max(0, Math.min(255, Math.round(b * 255)));
        }
    }

    private void composite() {
        final float dry = 294 - 30 * sky.night;
        final int sat = (int) (dry + (218 - dry) * wet);
        final boolean dof = has(GfxOption.BLUR);
        final float dofTop = outside ? 0.30f : 0.16f, dofBot = outside ? 0.84f : 0.90f;
        final int bands = Math.max(1, Math.min(16, Runtime.getRuntime().availableProcessors() * 2));
        IntStream.range(0, bands).parallel().forEach(band -> {
            int[][] src = {mR, mG, mB, aR, aG, aB, dR, dG, dB};
            int[][] row = new int[9][lw];
            int from = bh * band / bands, to = bh * (band + 1) / bands;
            for (int y = from; y < to; y++) {
                float ny = y / (float) bh;
                int w = 0;
                if (dof) {
                    if (ny < dofTop) w = (int) (235 * Sky.smooth((dofTop - ny) / dofTop));
                    else if (ny > dofBot) w = (int) (200 * Sky.smooth((ny - dofBot) / (1 - dofBot)));
                }
                int j = y / CELL, fy = y % CELL;
                int channels = w > 0 ? 9 : 6;
                for (int ch = 0; ch < channels; ch++) {
                    int[] s = src[ch], d = row[ch];
                    for (int i = 0, a = j * lw, b = a + lw; i < lw; i++, a++, b++) d[i] = s[a] * (CELL - fy) + s[b] * fy;
                }
                int p = y * bw;
                int[] m0 = row[0], m1 = row[1], m2 = row[2], a0 = row[3], a1 = row[4], a2 = row[5];
                // interpolasi antar sel dihitung bertahap (tambah selisih per pixel), bukan dikali ulang tiap pixel
                int v0 = 0, v1 = 0, v2 = 0, v3 = 0, v4 = 0, v5 = 0, s0 = 0, s1 = 0, s2 = 0, s3 = 0, s4 = 0, s5 = 0;
                for (int x = 0; x < bw; x++, p++) {
                    int i = x / CELL, f = x % CELL, g0 = CELL - f;
                    if (f == 0) {
                        v0 = m0[i] * CELL; s0 = m0[i + 1] - m0[i];
                        v1 = m1[i] * CELL; s1 = m1[i + 1] - m1[i];
                        v2 = m2[i] * CELL; s2 = m2[i + 1] - m2[i];
                        v3 = a0[i] * CELL; s3 = a0[i + 1] - a0[i];
                        v4 = a1[i] * CELL; s4 = a1[i + 1] - a1[i];
                        v5 = a2[i] * CELL; s5 = a2[i + 1] - a2[i];
                    }
                    int c = pix[p];
                    int r = (((c >> 16) & 255) * (v0 >> 4) >> 8) + (v3 >> 4);
                    int g = (((c >> 8) & 255) * (v1 >> 4) >> 8) + (v4 >> 4);
                    int b = ((c & 255) * (v2 >> 4) >> 8) + (v5 >> 4);
                    v0 += s0; v1 += s1; v2 += s2; v3 += s3; v4 += s4; v5 += s5;
                    if (w > 0) {
                        r += (((row[6][i] * g0 + row[6][i + 1] * f) >> 4) - r) * w >> 8;
                        g += (((row[7][i] * g0 + row[7][i + 1] * f) >> 4) - g) * w >> 8;
                        b += (((row[8][i] * g0 + row[8][i + 1] * f) >> 4) - b) * w >> 8;
                    }
                    r = lutR[Math.min(767, Math.max(0, r))];
                    g = lutG[Math.min(767, Math.max(0, g))];
                    b = lutB[Math.min(767, Math.max(0, b))];
                    int l = (r * 77 + g * 150 + b * 29) >> 8;
                    r = l + ((r - l) * sat >> 8);
                    g = l + ((g - l) * sat >> 8);
                    b = l + ((b - l) * sat >> 8);
                    r = r < 0 ? 0 : (r > 255 ? 255 : r);
                    g = g < 0 ? 0 : (g > 255 ? 255 : g);
                    b = b < 0 ? 0 : (b > 255 ? 255 : b);
                    pix[p] = (r << 16) | (g << 8) | b;
                }
            }
        });
    }

    // ============================================================ lapisan atas

    /** Partikel menyala; panggil setelah end() dengan transform dunia aktif di Graphics layar. */
    public void overlay(Graphics2D g) {
        if (enabled() && GameSettings.particles()) particles.draw(g, offX, offY);
    }

    /** Hujan (koordinat layar), panggil setelah end(). */
    public void weather(Graphics2D g) {
        if (enabled() && GameSettings.particles() && raining)
            particles.rain(g, gp.screenWidth, gp.screenHeight, dt);
    }

    /** Tulisan singkat setelah F8 ditekan. */
    public void toast(Graphics2D g) {
        if (System.currentTimeMillis() > toastUntil) return;
        String text = "Grafik: " + NAMES[quality] + "   [F8]";
        g.setFont(new Font("Arial", Font.BOLD, 14));
        int w = g.getFontMetrics().stringWidth(text);
        int x = (gp.screenWidth - w) / 2, y = 34;
        g.setColor(new Color(0, 0, 0, 175));
        g.fillRoundRect(x - 12, y - 18, w + 24, 27, 12, 12);
        g.setColor(new Color(255, 232, 160));
        g.drawString(text, x, y);
    }
}
