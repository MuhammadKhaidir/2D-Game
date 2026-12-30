package Gfx;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Efek tebasan / cakaran monster: bentuk bulan sabit dari noise fraktal, diberi material PBR versi 2D
 * (height map -> normal map -> cahaya dari kiri atas + kilap), lalu dikuantisasi biar tetap pixel art.
 * Tiap jenis monster punya warna dan bentuk sendiri. Frame dibuat sekali per jenis+arah, lalu dipakai ulang.
 */
public final class SlashFx {

    public enum Style {
        // tepi gelap, tengah, terang, kilap | jumlah guratan | ukuran (piksel dunia) | kekasaran tepi
        STEEL(0x39465E, 0x8FA6C4, 0xDCE9F7, 0xFFFFFF, 1, 84, 0.05f),   // goblin
        BONE (0x4A3B52, 0xA8977F, 0xEFE3C2, 0xBFF6FF, 1, 88, 0.14f),   // skeleton
        SOUL (0x102A55, 0x1F78C8, 0x6FE3F5, 0xFFFFFF, 2, 132, 0.12f),  // skeleton king
        ROT  (0x1F2A14, 0x4F6B22, 0x9CC23A, 0xE8FF8A, 1, 82, 0.22f),   // zombie, mummy
        CLAW (0x3A0E16, 0x9E2230, 0xF0E6E2, 0xFFFFFF, 3, 86, 0.06f),   // werewolf, wolf
        BLOOD(0x2A0705, 0x8C1C10, 0xE0522A, 0xFFD08A, 1, 128, 0.17f),  // orc
        DOOM (0x1C0B26, 0x6A1E5E, 0xE0437A, 0xFFD6A0, 2, 138, 0.13f);  // juggernaut, troll, tomb skull

        final int[] ramp;
        final int strokes, size;
        final float rough;

        Style(int a, int b, int c, int d, int strokes, int size, float rough) {
            ramp = new int[] { a, b, c, d };
            this.strokes = strokes;
            this.size = size;
            this.rough = rough;
        }
    }

    private static final int S = 64, FRAMES = 9, DIRS = 8;
    private static final long FRAME_NS = 33_000_000L;                  // +- 0,3 detik total

    private static final class Slash {
        final Style style;
        final double x, y;
        final int dir;
        final long born = System.nanoTime();
        Slash(Style s, double x, double y, int dir) { style = s; this.x = x; this.y = y; this.dir = dir; }
    }

    private static final CopyOnWriteArrayList<Slash> ACTIVE = new CopyOnWriteArrayList<>();
    private static final Map<Integer, BufferedImage[]> CACHE = new HashMap<>();

    private SlashFx() {}

    /** (cx, cy) = tengah badan penyerang di dunia; (dx, dy) = arah ke sasaran. */
    public static void spawn(Style style, double cx, double cy, double dx, double dy) {
        double a = Math.atan2(dy, dx);
        int dir = Math.floorMod((int) Math.round(a / (Math.PI * 2 / DIRS)), DIRS);
        double reach = style.size * 0.14;
        ACTIVE.add(new Slash(style, cx + Math.cos(a) * reach, cy + Math.sin(a) * reach, dir));
    }

    /** camX/camY = posisi dunia yang jatuh di pojok kiri atas layar. */
    public static void draw(Graphics2D g2, int camX, int camY) {
        long now = System.nanoTime();
        for (Slash s : ACTIVE) {
            int f = (int) ((now - s.born) / FRAME_NS);
            if (f >= FRAMES) { ACTIVE.remove(s); continue; }
            int size = s.style.size;
            g2.drawImage(frames(s.style, s.dir)[f],
                    (int) Math.round(s.x - camX - size / 2.0), (int) Math.round(s.y - camY - size / 2.0),
                    size, size, null);
        }
    }

    public static synchronized BufferedImage[] frames(Style st, int dir) {
        return CACHE.computeIfAbsent(st.ordinal() * DIRS + dir, k -> {
            BufferedImage[] out = new BufferedImage[FRAMES];
            for (int f = 0; f < FRAMES; f++) out[f] = render(st, dir * Math.PI * 2 / DIRS, f);
            return out;
        });
    }

    private static BufferedImage render(Style st, double angle, int frame) {
        float t = (frame + 1f) / FRAMES;
        float sweep = 1f - (float) Math.pow(1f - Math.min(1f, t / 0.55f), 3);     // ayunan cepat lalu tertahan
        float fade = Math.max(0f, (t - 0.55f) / 0.45f);                          // lalu ekornya terkikis
        double cos = Math.cos(angle), sin = Math.sin(angle);
        float[][] h = new float[S][S], along = new float[S][S], across = new float[S][S];

        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            double px = (x + 0.5) / S * 2 - 1, py = (y + 0.5) / S * 2 - 1;
            double lx = px * cos + py * sin, ly = -px * sin + py * cos;          // lokal: +x = arah serang
            double r = Math.hypot(lx, ly), a = Math.atan2(ly, lx);
            double span = 1.75;
            double u = (a + span) / (span * 2);                                  // 0 = ekor, 1 = ujung ayunan
            if (u < 0 || u > sweep) continue;
            float tail = (float) (u / Math.max(0.001f, sweep));
            if (tail < fade) continue;
            float n = fbm((float) (u * 9), (float) (r * 14) - t * 3f);
            float taper = (float) Math.pow(Math.sin(Math.PI * Math.min(0.97, 0.06 + 0.91 * tail * (1 - fade * 0.3))), 0.7);
            for (int k = 0; k < st.strokes; k++) {
                float outer = 0.90f - k * (st.strokes == 3 ? 0.19f : 0.27f);
                float width = (st.strokes == 1 ? 0.48f : st.strokes == 2 ? 0.28f : 0.15f) * taper * (0.35f + 0.65f * tail);
                float edge = outer + (n - 0.5f) * st.rough * 2;
                float d = (float) ((edge - r) / Math.max(0.001f, width));       // 0 = tepi luar, 1 = tepi dalam
                if (d < 0 || d > 1) continue;
                if (d > 0.45f && n < (d - 0.45f) * 0.9f + fade * 0.35f) continue;   // bagian dalam bergerigi
                h[y][x] = (float) Math.sin(Math.PI * Math.min(1, d * 0.85 + 0.08)) * (0.75f + 0.5f * n);
                across[y][x] = d;
                along[y][x] = tail;
            }
        }

        BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        for (int y = 1; y < S - 1; y++) for (int x = 1; x < S - 1; x++) {
            if (h[y][x] <= 0) {
                if (h[y][x - 1] > 0 || h[y][x + 1] > 0 || h[y - 1][x] > 0 || h[y + 1][x] > 0)
                    img.setRGB(x, y, ((int) (190 * (1 - fade)) << 24) | 0x120A14);   // outline gelap
                continue;
            }
            float nx = (h[y][x - 1] - h[y][x + 1]) * 2.2f, ny = (h[y - 1][x] - h[y + 1][x]) * 2.2f, nz = 1f;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            float diff = Math.max(0f, (nx * -0.55f + ny * -0.65f + nz * 0.52f) / len);
            float spec = (float) Math.pow(diff, 14);
            float emit = (1 - across[y][x]) * along[y][x];                        // tepi depan memancar
            float v = 0.22f + 0.50f * diff + 0.65f * emit;
            int c = v > 0.92f || spec > 0.72f ? st.ramp[3] : v > 0.66f ? st.ramp[2] : v > 0.40f ? st.ramp[1] : st.ramp[0];
            int alpha = (int) (255 * Math.min(1f, 0.45f + 0.75f * along[y][x]) * (1 - fade * 0.55f));
            img.setRGB(x, y, (alpha << 24) | c);
        }

        // serpihan yang terlempar dari ujung ayunan
        for (int i = 0; i < 9; i++) {
            double a = angle - 1.2 + 2.6 * hash(i, 7) * sweep;
            double r = 0.72 + 0.25 * hash(i, 13) + 0.12 * t;
            int x = (int) ((Math.cos(a) * r + 1) / 2 * S), y = (int) ((Math.sin(a) * r + 1) / 2 * S);
            if (hash(i, 19) < fade || x < 1 || y < 1 || x >= S - 2 || y >= S - 2) continue;
            int c = 0xFF000000 | st.ramp[2 + i % 2];
            img.setRGB(x, y, c);
            if (i % 3 == 0) { img.setRGB(x + 1, y, c); img.setRGB(x, y + 1, 0xFF000000 | st.ramp[1]); }
        }
        return img;
    }

    private static float hash(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0x7fffffff) / (float) 0x7fffffff;
    }

    private static float noise(float x, float y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi) + (hash(xi + 1, yi) - hash(xi, yi)) * fx;
        float b = hash(xi, yi + 1) + (hash(xi + 1, yi + 1) - hash(xi, yi + 1)) * fx;
        return a + (b - a) * fy;
    }

    private static float fbm(float x, float y) {
        return noise(x, y) * 0.6f + noise(x * 2.1f, y * 2.1f) * 0.27f + noise(x * 4.3f, y * 4.3f) * 0.13f;
    }
}
