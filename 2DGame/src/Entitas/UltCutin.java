package Entitas;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * Cut-in ultimate hero: pecahan abstrak melesat dari kanan berisi pose hero, plus efek di pinggir layar.
 * Cuma gambar di layar: nggak nge-freeze dunia, nggak nyentuh kamera / input.
 * Kalau beberapa hero ulti barengan, mereka antre: ulti berikutnya baru keluar setelah cut-in sebelumnya selesai.
 */
public final class UltCutin {

    private static final int LIFE = 100, SLIDE = 14;   // tick
    private static final int HOLD = 40;   // game beku 1 detik (40 tick) sebelum ultinya keluar

    private static final class Entry {
        final Object owner;
        final String hero, skill;
        final BufferedImage pose, face;
        final Color cloth;
        final BooleanSupplier cast;     // true = ultinya benar-benar keluar
        boolean done;   // ultinya sudah dikeluarkan

        Entry(Object owner, String hero, String skill, BufferedImage pose, BufferedImage face, Color cloth, BooleanSupplier cast) {
            this.owner = owner; this.hero = hero; this.skill = skill;
            this.pose = pose; this.face = face; this.cloth = cloth; this.cast = cast;
        }
    }

    private static final ArrayDeque<Entry> QUEUE = new ArrayDeque<>();
    private static Entry now;
    private static int age;
    private static BufferedImage buffer;

    private UltCutin() {}

    /** Daftarkan ulti. Kalau nggak ada yang lagi tampil, langsung keluar di tick ini juga. */
    static void request(Object owner, String hero, String skill, BufferedImage pose, BufferedImage face, Color cloth, BooleanSupplier cast) {
        if (has(owner)) return;
        QUEUE.add(new Entry(owner, hero, skill, pose, face, cloth, cast));
        next();
    }

    /** Hero ini lagi antre atau cut-innya lagi tampil. */
    static boolean has(Object owner) {
        if (now != null && now.owner == owner) return true;
        for (Entry e : QUEUE) if (e.owner == owner) return true;
        return false;
    }

    /** Cut-in masih main dan ultinya belum keluar: game dibekukan. */
    public static boolean holding() { return now != null && !now.done; }

    /** Hero ini sudah minta ulti tapi ultinya belum keluar. */
    static boolean pending(Object owner) {
        if (now != null && now.owner == owner && !now.done) return true;
        for (Entry e : QUEUE) if (e.owner == owner) return true;
        return false;
    }

    public static void clear() {
        QUEUE.clear();
        now = null;
    }

    public static void tick() {
        if (now != null) {
            if (++age >= HOLD && !now.done) { now.done = true; now.cast.getAsBoolean(); }
            if (age >= LIFE) now = null;
        }
        next();
    }

    private static void next() {
        if (now != null) return;
        now = QUEUE.poll();
        age = 0;
    }

    private static final Color INK = new Color(14, 6, 10), HOT = new Color(255, 122, 36), GOLD = new Color(255, 214, 110);

    public static void draw(Graphics2D g2, int screenW, int screenH) {
        if (now == null) return;
        int w = screenW / 2, h = screenH / 2;                       // digambar setengah resolusi lalu diperbesar: tetap kasar pixel
        if (buffer == null || buffer.getWidth() != w || buffer.getHeight() != h)
            buffer = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        double in = Math.min(1, age / (double) SLIDE), out = Math.min(1, (LIFE - age) / (double) SLIDE);
        double k = 1 - Math.pow(1 - Math.min(in, out), 3);          // melesat masuk, ngerem, lalu melesat keluar
        paint(now, w, h, k);
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(buffer, 0, 0, screenW, screenH, null);
        g.dispose();
    }

    private static Color a(Color c, double alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) Math.max(0, Math.min(255, alpha)));
    }

    /** Pecahan tajam miring tak beraturan; tepinya berubah tiap beberapa tick biar "hidup". */
    private static Polygon shard(int w, int h, double cx, double grow, int seed) {
        Random r = new Random(seed * 31L + age / 5);
        int n = 9;
        Polygon p = new Polygon();
        for (int i = 0; i <= n; i++) {                               // sisi kiri, atas ke bawah
            double t = i / (double) n, spike = (i % 2 == 0 ? 20 : -6) + r.nextInt(12);
            p.addPoint((int) (cx + (0.5 - t) * w * 0.12 - w * grow * (0.35 + 0.65 * Math.sin(Math.PI * (0.12 + 0.76 * t))) - spike),
                    (int) (t * h * 1.04 - h * 0.02 + r.nextInt(7)));
        }
        for (int i = n; i >= 0; i--) {                               // sisi kanan, bawah ke atas
            double t = i / (double) n, spike = (i % 2 == 1 ? 18 : -6) + r.nextInt(12);
            p.addPoint((int) (cx + (0.5 - t) * w * 0.12 + w * grow * 0.8 + spike), (int) (t * h * 1.04 - h * 0.02));
        }
        return p;
    }

    private static void paint(Entry e, int w, int h, double k) {
        Graphics2D g = buffer.createGraphics();
        g.setBackground(new Color(0, 0, 0, 0));
        g.clearRect(0, 0, w, h);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

        // ---- efek pinggir layar: tengah (player) dibiarkan bersih
        for (int i = 0; i < 14; i++) {                               // pendar warna hero di kiri dan kanan
            int band = w / 70 + 1;
            g.setColor(a(e.cloth.brighter(), k * (95 - i * 6.5)));
            g.fillRect(i * band, 0, band, h);
            g.fillRect(w - (i + 1) * band, 0, band, h);
        }
        Random r = new Random(age / 3 * 977L);
        for (int i = 0; i < 34; i++) {                               // garis kecepatan ala manga
            boolean left = i % 2 == 0;
            int y = r.nextInt(h), len = (int) ((w * 0.07 + r.nextInt(w / 6)) * k), th = 1 + r.nextInt(4);
            int x = left ? 0 : w;
            g.setColor(a(i % 3 == 0 ? Color.WHITE : i % 3 == 1 ? GOLD : HOT, k * (120 + r.nextInt(110))));
            g.fillPolygon(new int[] { x, left ? len : w - len, x }, new int[] { y - th, y, y + th }, 3);
        }
        for (int i = 0; i < 40; i++) {                               // bara naik
            int side = i % 2 == 0 ? (i * 37) % (w / 4) : w - 1 - (i * 53) % (w / 4);
            int y = h - (age * (2 + i % 4) + i * 29) % h, s = 1 + i % 3;
            g.setColor(a(i % 4 == 0 ? GOLD : HOT, k * 220));
            g.fillRect(side + (int) (Math.sin(age * 0.2 + i) * 3), y, s, s + i % 2 * 2);
        }

        // ---- pecahan abstrak berlapis di kanan
        double cx = w * 0.80 + (1 - k) * w * 0.5;
        g.setColor(a(HOT, 150 * k));
        g.fillPolygon(shard(w, h, cx - 14, 0.19, 1));
        g.setColor(a(INK, 245 * k));
        g.fillPolygon(shard(w, h, cx - 4, 0.18, 2));
        Polygon core = shard(w, h, cx + 4, 0.15, 3);
        g.setColor(a(e.cloth, 255 * k));
        g.fillPolygon(core);
        g.setStroke(new BasicStroke(2f));
        g.setColor(a(Color.WHITE, 230 * k));
        g.drawPolygon(shard(w, h, cx - 8, 0.185, 4));                // garis putih lepas, kayak coretan energi

        Graphics2D in = (Graphics2D) g.create();
        in.clip(core);
        for (int i = 0; i < 12; i++) {                               // sabetan miring di dalam pecahan
            int y = (i * 43 + age * 11) % (h + 120) - 60;
            in.setColor(a(i % 3 == 0 ? GOLD : HOT, k * (i % 3 == 0 ? 120 : 70)));
            int x0 = (int) (cx - w * 0.25), x1 = (int) (cx + w * 0.25), t = 3 + i % 4 * 3;
            in.fillPolygon(new int[] { x0, x1, x1, x0 }, new int[] { y + 70, y - 30, y - 30 + t, y + 70 + t / 3 }, 4);
        }
        in.dispose();

        // ---- pose hero besar, keluar dari pecahan
        BufferedImage pose = trim(e.pose);
        int zoom = Math.max(1, (int) (h * 0.5f / pose.getHeight()));
        int pw = pose.getWidth() * zoom, ph = pose.getHeight() * zoom;
        int px = (int) (cx - pw / 2.0 + (1 - k) * w * 0.2), py = (int) (h * 0.80) - ph - age / 12;
        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) k));
        g.drawImage(pose, px, py, pw, ph, null);

        g.setComposite(old);

        // ---- nama skill
        int by = (int) (h * 0.80), bx = (int) (cx - w * 0.22);
        g.setColor(a(INK, 235 * k));
        g.fillPolygon(new int[] { bx - 16, w, w, bx - 2 }, new int[] { by, by - 12, by + 30, by + 36 }, 4);
        g.setColor(a(HOT, 255 * k));
        g.fillPolygon(new int[] { bx - 22, w, w, bx - 18 }, new int[] { by - 4, by - 17, by - 13, by - 1 }, 4);
        if (k > 0.6) {
            int tx = (int) (cx - w * 0.02);
            text(g, e.skill, tx, by + 14, 20, GOLD);
            text(g, e.hero, tx, by + 27, 11, Color.WHITE);
        }
        if (age < 7) {                                               // kilatan waktu muncul
            g.setColor(a(Color.WHITE, 150 - age * 22));
            g.fillRect(0, 0, w, h);
        }
        g.dispose();
    }

    /** Buang pinggiran transparan supaya semua hero tampil sama besar. */
    private static BufferedImage trim(BufferedImage img) {
        int x0 = img.getWidth(), y0 = img.getHeight(), x1 = -1, y1 = -1;
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++)
                if ((img.getRGB(x, y) >>> 24) > 20) {
                    x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
                }
        return x1 < 0 ? img : img.getSubimage(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    private static void text(Graphics2D g, String s, int cx, int y, int size, Color color) {
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD | Font.ITALIC, size));
        FontMetrics fm = g.getFontMetrics();
        int x = Math.min(cx - fm.stringWidth(s) / 2, buffer.getWidth() - fm.stringWidth(s) - 6);   // nama panjang digeser, nggak kepotong
        g.setColor(Color.BLACK);
        g.drawString(s, x + 2, y + 2);
        g.setColor(color);
        g.drawString(s, x, y);
    }
}
