package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;

import Main.GamePanel;
import bahan.WorldGen;

/**
 * Warga elf netral di pulau Hutan Elf, masing-masing punya kegiatan. Cuma sprite: nggak punya stat,
 * bisa ditembus, nggak bisa diserang. Beda dengan Lyra (hero elf, Elf.java).
 */
public class ElfVillager {

    private enum Job { WANDER, IDLE, SLEEP, FISH, HUNT, SPAR, CHAT }

    // ---- angka gampang diubah di sini (40 tick = 1 detik)
    private static final int FISHERS = 5, HUNTERS = 5, SPAR_PAIRS = 3, CHAT_PAIRS = 3, SLEEPERS = 3, IDLERS = 2, WANDERERS = 3;
    private static final int WANDER_TILES = 6, LINE_TICKS = 140, CHAT_REST = 240;

    private static final String[][] TALKS = {
        { "Did you hear the old oak whisper last night?", "It always whispers before the rain.", "Then I should bring my cloak." },
        { "The moon mushrooms are glowing brighter.", "A good sign. The forest is happy.", "Or they are just hungry." },
        { "A human crossed the sea by rowboat.", "Friend or foe?", "Too early to tell. Be polite." },
        { "Your aim has improved.", "I missed only twice today!", "Yesterday it was twenty." },
        { "The fish are shy this morning.", "Sing to them.", "I did. They swam away." },
        { "Those slimes are back again.", "They never learn.", "Neither do you. Watch your boots." },
        { "Lyra left to travel with strangers.", "She has a healer's heart.", "I hope she writes home." } };

    private static final PlayerLook[] LOOKS = { PlayerLook.ELF_LEAF, PlayerLook.ELF_MOON, PlayerLook.ELF_BARK,
            PlayerLook.ELF_TEAL, PlayerLook.ELF_DUSK };
    private static final String[] DIRS = { "down", "up", "left", "right" };
    private static final Map<String, BufferedImage> IMAGES = new HashMap<>();

    private final GamePanel gp;
    private final Job job;
    private final PlayerLook look;
    private final Random rnd;
    private int homeX, homeY;
    public int x, y;
    private String dir = "down";
    private boolean walking, placed;
    private int timer, tick;
    private ElfVillager partner;        // pasangan ngobrol / latihan
    private boolean leader;             // yang pegang jam pasangan
    private int talk, line = -1;

    private ElfVillager(GamePanel gp, Job job, int x, int y, PlayerLook look, long seed) {
        this.gp = gp;
        this.job = job;
        this.x = homeX = x;
        this.y = homeY = y;
        this.look = look;
        rnd = new Random(seed);
        timer = rnd.nextInt(120);
        tick = rnd.nextInt(400);
    }

    private static ElfVillager add(GamePanel gp, List<ElfVillager> list, Job job, double col, double row) {
        ElfVillager v = new ElfVillager(gp, job, (int) (col * gp.tileSize), (int) (row * gp.tileSize),
                LOOKS[list.size() % LOOKS.length], list.size() * 7919L + 17);
        list.add(v);
        return v;
    }

    public static List<ElfVillager> spawnAll(GamePanel gp) {
        List<ElfVillager> list = new ArrayList<>();
        double cx = WorldGen.ELF_CX, cy = WorldGen.ELF_CY;

        // pemancing: pantai barat (sisi tempat perahu datang), menghadap laut
        for (int i = 0; i < FISHERS; i++) {
            int r = (int) cy + (i - FISHERS / 2) * 9, c = (int) cx;
            while (gp.tileM.gen.isLand(c - 1, r)) c--;
            add(gp, list, Job.FISH, c, r).dir = "left";
        }
        // pemburu: di lingkar hutan sekeliling lapangan, masing-masing dengan slime-nya
        for (int i = 0; i < HUNTERS; i++) {
            double a = i * Math.PI * 2 / HUNTERS + 0.4;
            add(gp, list, Job.HUNT, cx + Math.cos(a) * 19, cy + Math.sin(a) * 17).dir = "right";
        }
        // sisanya di lapangan tengah (radius 14 tile nggak ada pohon)
        int[][] spar = { {-7, -4}, {-1, -7}, {5, -4} }, chat = { {-8, 3}, {-1, 6}, {6, 3} };
        for (int i = 0; i < SPAR_PAIRS; i++) pair(gp, list, Job.SPAR, cx + spar[i % 3][0], cy + spar[i % 3][1], 1.0, i);
        for (int i = 0; i < CHAT_PAIRS; i++) pair(gp, list, Job.CHAT, cx + chat[i % 3][0], cy + chat[i % 3][1], 1.3, i);
        for (int i = 0; i < SLEEPERS; i++) add(gp, list, Job.SLEEP, cx - 4 + i * 3.5, cy + 10);
        for (int i = 0; i < IDLERS; i++) add(gp, list, Job.IDLE, cx - 2 + i * 4, cy);
        for (int i = 0; i < WANDERERS; i++) add(gp, list, Job.WANDER, cx - 6 + i * 6, cy - 11);
        return list;
    }

    private static void pair(GamePanel gp, List<ElfVillager> list, Job job, double col, double row, double gap, int i) {
        ElfVillager a = add(gp, list, job, col, row), b = add(gp, list, job, col + gap, row);
        a.dir = "right";
        b.dir = "left";
        a.partner = b;
        b.partner = a;
        a.leader = true;
        a.tick = i * 50;
        a.talk = i * 2;
    }

    /** Kaki di darat dan nggak numpuk pohon / benda padat. */
    private boolean free(int nx, int ny) {
        int ts = gp.tileSize;
        if (!gp.tileM.gen.isLand((nx + ts / 2) / ts, (ny + ts * 3 / 4) / ts)) return false;
        Rectangle feet = new Rectangle(nx + 8, ny + 16, 32, 32);
        for (Rectangle obj : gp.objCol.objects.near(feet))
            if (feet.intersects(obj)) return false;
        return true;
    }

    public void update() {
        // yang jauh dari layar nggak usah dihitung (collision pohon di sana juga belum dimuat)
        if (Math.abs(x - gp.player.x) > gp.screenWidth || Math.abs(y - gp.player.y) > gp.screenHeight) return;
        tick++;
        if (!placed && (job == Job.HUNT || job == Job.WANDER)) unstick();
        placed = true;
        if (job == Job.WANDER) wander();
        if (job == Job.CHAT && leader) converse();
    }

    private void wander() {
        if (--timer <= 0) {
            walking = !walking;
            timer = 40 + rnd.nextInt(walking ? 100 : 160);
            dir = DIRS[rnd.nextInt(4)];
            int max = WANDER_TILES * gp.tileSize;
            if (walking && Math.abs(x - homeX) > max) dir = x > homeX ? "left" : "right";
            else if (walking && Math.abs(y - homeY) > max) dir = y > homeY ? "up" : "down";
        }
        if (!walking) return;
        int nx = x + ("left".equals(dir) ? -1 : "right".equals(dir) ? 1 : 0);
        int ny = y + ("up".equals(dir) ? -1 : "down".equals(dir) ? 1 : 0);
        if (free(nx, ny)) {
            x = nx;
            y = ny;
        } else {
            walking = false;
            timer = 20;
        }
    }

    private void converse() {
        if (--timer > 0) return;
        line++;
        if (line >= TALKS[talk % TALKS.length].length) {
            line = -1;
            talk++;
            timer = CHAT_REST;
        } else timer = LINE_TICKS;
    }

    /** Spawn kebetulan di dalam pohon: geser ke tempat kosong terdekat. */
    private void unstick() {
        if (free(x, y)) return;
        int ts = gp.tileSize;
        for (int ring = 1; ring <= 6; ring++)
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                int nx = x + (int) (Math.cos(a) * ring * ts), ny = y + (int) (Math.sin(a) * ring * ts);
                if (free(nx, ny)) {
                    x = homeX = nx;
                    y = homeY = ny;
                    return;
                }
            }
    }

    public boolean isOnScreen() {
        int m = gp.tileSize * 4;
        return Math.abs(x - gp.player.x) < gp.screenWidth / 2 + m && Math.abs(y - gp.player.y) < gp.screenHeight / 2 + m;
    }

    public int getSortY() { return y + gp.tileSize; }

    public void draw(Graphics2D g2) {
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        String state = "idle", face = dir;
        int frame = 0;
        if (walking) {
            state = "walk";
            frame = tick / 8 % 6;
        } else if (job == Job.SLEEP) {
            state = "dead";
            face = "down";
            frame = 2;
        } else if (job == Job.SPAR) {                      // gantian mukul: pemimpin dulu, lalu pasangannya
            int t = (leader ? tick : partner.tick) % 100 - (leader ? 0 : 50);
            if (t >= 0 && t < 24) {
                state = "punch";
                frame = t / 6;
                sx += ("right".equals(dir) ? 1 : -1) * (t >= 12 ? 8 : 0);
            }
        } else if (job == Job.HUNT) {
            int t = tick % 440;
            if (t < 240 && t % 60 < 24) {
                state = "punch";
                frame = t % 60 / 6;
            }
        }
        int ts = gp.tileSize;
        if (job == Job.SLEEP) shadow(g2, sx + ts / 2, sy + 50, ts + 12, ts / 3);   // rebahan: bayangannya lebih lebar
        else shadow(g2, sx + ts / 2, sy + 50, ts - 20, ts / 4);                    // sama kayak bayangan player
        look.draw(g2, gp, sx, sy, state, face, frame);
        if (job == Job.HUNT) drawSlime(g2, sx + gp.tileSize - 18, sy);
        else if (job == Job.FISH) drawRod(g2, sx, sy);
        else if (job == Job.SPAR && "punch".equals(state) && frame == 2) spark(g2, sx + ("right".equals(dir) ? 56 : -8), sy + 28);
    }

    /** Siklus 440 tick: dipukul 4 kali, mati, hilang sebentar, muncul lagi. */
    private void drawSlime(Graphics2D g2, int sx, int sy) {
        int t = tick % 440;
        String name;
        if (t < 240) {
            int h = t % 60 - 12;                         // pukulan kena di frame ke-3
            name = h >= 0 && h < 28 ? "slime_hit_left_" + (1 + h / 4) : "slime_idle_left_" + (1 + t / 6 % 8);
            if (h >= 0 && h < 8) spark(g2, sx + 4, sy + 24);
        } else if (t < 290) name = "slime_death_left_" + (1 + (t - 240) / 5);
        else if (t < 400) return;
        else name = "slime_idle_left_" + (1 + t / 6 % 8);
        BufferedImage img = image(name);
        if (img == null) return;
        shadow(g2, sx + 24, sy + 49, 34, 10);
        Gfx.Fx.sprite(g2, img, sx, sy + 8, 48, 48);
    }

    private void drawRod(Graphics2D g2, int sx, int sy) {
        int t = tick % 320;
        boolean bite = t > 270;
        int hx = sx + 14, hy = sy + 34, tipX = sx - 30, tipY = sy + 2;
        int bx = sx - 70, by = sy + 46 + (bite ? (t / 4 % 2) * 6 : t / 30 % 2 * 2);
        Stroke old = g2.getStroke();
        g2.setStroke(new BasicStroke(3f));
        g2.setColor(new Color(0x6B4A2E));
        g2.drawLine(hx, hy, tipX, tipY);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(new Color(230, 240, 240, 200));
        g2.drawLine(tipX, tipY, bx, by);
        g2.setColor(new Color(0xD8433C));
        g2.fillRect(bx - 3, by - 3, 6, 4);
        g2.setColor(Color.WHITE);
        g2.fillRect(bx - 3, by + 1, 6, 3);
        if (bite) {
            g2.drawOval(bx - 12, by - 1, 24, 8);
            BufferedImage fish = image("fish_jump_a");
            if (fish != null && t > 295) g2.drawImage(fish, bx - 16, by - 34, 32, 32, null);
        }
        g2.setStroke(old);
    }

    /** Bayangan oval di tanah, digambar sebelum sprite-nya. */
    private static void shadow(Graphics2D g2, int cx, int cy, int w, int h) {
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, cx - w / 2, cy - h / 2, w, h);
    }

    private static void spark(Graphics2D g2, int cx, int cy) {
        g2.setColor(new Color(255, 240, 160));
        g2.fillRect(cx - 2, cy - 8, 4, 16);
        g2.fillRect(cx - 8, cy - 2, 16, 4);
        g2.setColor(Color.WHITE);
        g2.fillRect(cx - 3, cy - 3, 6, 6);
    }

    /** Balon obrolan & Zzz, digambar di atas semua karakter. */
    public void drawOverlay(Graphics2D g2) {
        if (!isOnScreen()) return;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        if (job == Job.SLEEP) {
            g2.setColor(new Color(220, 240, 255));
            for (int i = 0; i < 3; i++) {
                int p = (tick + i * 40) % 120;
                g2.setFont(new Font("Dialog", Font.BOLD, 10 + p / 20));
                g2.drawString("z", sx + 40 + p / 8, sy + 24 - p / 4);
            }
        }
        if (job != Job.CHAT) return;
        ElfVillager lead = leader ? this : partner;
        if (lead.line < 0 || (lead.line % 2 == 0) != leader) return;   // cuma yang lagi ngomong
        String text = TALKS[lead.talk % TALKS.length][lead.line];
        g2.setFont(new Font("Dialog", Font.PLAIN, 12));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 16, bx = sx + gp.tileSize / 2 - w / 2, by = sy - 30;
        g2.setColor(new Color(20, 40, 36, 220));
        g2.fillRoundRect(bx, by, w, 22, 10, 10);
        g2.setColor(new Color(150, 240, 200));
        g2.drawRoundRect(bx, by, w, 22, 10, 10);
        g2.setColor(Color.WHITE);
        g2.drawString(text, bx + 8, by + 15);
    }

    private static BufferedImage image(String name) {
        return IMAGES.computeIfAbsent(name, n -> {
            try (InputStream in = ElfVillager.class.getResourceAsStream("/Aset/" + n + ".png")) {
                return in == null ? null : ImageIO.read(in);
            } catch (IOException e) {
                e.printStackTrace();
                return null;
            }
        });
    }
}
