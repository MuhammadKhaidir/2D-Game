import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.util.*;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.imageio.*;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

import Entitas.*;
import Main.GamePanel;

/**
 * Merekam animasi skill pahlawan jadi GIF looping buat halaman PAHLAWAN di backpack. Yang jalan kode game asli
 * (update + draw tiap hero), lawannya Skeleton latihan (nggak bisa mati). Jalankan lagi kalau sprite / skill berubah.
 *
 * Dari folder 2DGame (bin = hasil build Eclipse):
 *   javac -d tools/out -cp bin tools/HeroPreviewRecorder.java
 *   java -Djava.awt.headless=true -cp "bin;tools/out" HeroPreviewRecorder src/Aset/HeroPreview     (Linux/Mac: bin:tools/out)
 */
public class HeroPreviewRecorder {

    static final int W = 264, H = 198;              // ukuran GIF
    static final int VW = 396, VH = 297;            // area dunia yang direkam (skala 2/3: 1 piksel sprite = 2 piksel)
    static final int EVERY = 2;                     // ambil 1 gambar tiap 2 tick (40 tick = 1 detik)
    static final int TS = 48;

    static GamePanel gp;
    static File outDir;
    static int originX, originY;                    // pojok kiri atas area rekam (dunia)

    static final class Hit {
        final int tick, dmg, x, y;
        Hit(int tick, int dmg, int x, int y) { this.tick = tick; this.dmg = dmg; this.x = x; this.y = y; }
    }
    static final List<Hit> hits = new ArrayList<>();
    static int clock;

    /** Target latihan (digambar sebagai Skeleton): nggak bisa mati, cuma mencatat damage yang masuk. */
    static final class Dummy extends Entity {
        long total;
        Dummy(int cx, int cy) {
            super(HeroPreviewRecorder.gp);
            solidArea = new Rectangle(8, 16, 32, 32);
            x = cx - 24;
            y = cy - 32;
            life = maxLife = 1_000_000;
        }
        @Override public void takeDamageFromGuardian(int dmg, Guardian attacker) {
            total += dmg;
            hits.add(new Hit(clock, dmg, x + 24, y));
        }
    }

    public static void main(String[] args) throws Exception {
        outDir = new File(args.length > 0 ? args[0] : "src/Aset/HeroPreview");
        outDir.mkdirs();
        gp = new GamePanel();
        gp.setupGame();
        gp.guardians.clear();
        findOpenSpot();

        // Juggernaut (pos di kiri-tengah; titik di bawah = relatif area rekam)
        jugg("jugg_pukulan", 130, 160, new int[][] { { 200, 160 } }, null, 120);
        jugg("jugg_tanah", 80, 150, new int[][] { { 270, 150 }, { 310, 200 }, { 300, 100 } }, new int[] { 0, 240, 160 }, 0);
        jugg("jugg_kapak", 70, 160, new int[][] { { 250, 160 } }, new int[] { 1, 340, 160 }, 0);
        jugg("jugg_bumi", 150, 170, new int[][] { { 260, 170 }, { 250, 100 }, { 270, 240 } }, new int[] { 2, 300, 170 }, 0);
        jugg("jugg_teriak", 198, 165, new int[][] { { 60, 110 }, { 330, 110 }, { 80, 250 }, { 320, 250 } }, new int[] { 3, 300, 165 }, 0);
        nyx("nyx_tebas", 150, 165, new int[][] { { 205, 165 } }, -1, 104);
        nyx("nyx_shadow", 90, 165, new int[][] { { 230, 165 } }, 0, 0);
        nyx("nyx_frenzy", 70, 165, new int[][] { { 210, 110 }, { 300, 180 }, { 200, 240 } }, 1, 100);
        eldrin("eldrin_api", 70, 165, new int[][] { { 270, 165 }, { 320, 130 } }, 0);
        eldrin("eldrin_meteor", 55, 210, new int[][] { { 250, 150 }, { 320, 180 }, { 220, 220 } }, 1);
        hell("hell_pukul", 150, 165, new int[][] { { 200, 165 } }, -1);
        hell("hell_prison", 70, 180, new int[][] { { 260, 170 }, { 310, 210 } }, 0);
        hell("hell_tali", 80, 180, new int[][] { { 310, 180 } }, 1);
        hell("hell_tornado", 198, 236, new int[][] { { 50, 180 }, { 345, 205 }, { 115, 280 } }, 2);
        taoist("taoist_swords", 90, 180, new int[][] { { 270, 180 } }, 0);
        taoist("taoist_intent", 110, 180, new int[][] { { 250, 180 } }, 1);
        taoist("taoist_flurry", 80, 180, new int[][] { { 250, 180 } }, 2);
        vex("knife_explosive", 80, 170, new int[][] { { 270, 165 }, { 320, 225 } });
        haste("knife_haste", 80, 170, new int[][] { { 270, 165 } });
        System.exit(0);
    }

    // ───────────────────────── skenario ─────────────────────────

    static void jugg(String id, int hx, int hy, int[][] dummies, int[] cast, int fixedTicks) throws Exception {
        Juggernaut j = Juggernaut.spawn(gp);
        List<Dummy> d = stage(j, hx, hy, dummies);
        set(j, "alerted", true);
        for (String f : new String[] { "smashCooldown", "tauntCooldown", "axeCooldown" }) set(j, f, 1_000_000);
        BooleanSupplier busy = null;
        if (cast != null) {
            // buka cooldown skill yang direkam saja, biar AI nggak nyelipin skill lain
            if (cast[0] > 0) set(j, new String[] { "", "axeCooldown", "smashCooldown", "tauntCooldown" }[cast[0]], 0);
            check(j.castCommandSkill(cast[0], originX + cast[1], originY + cast[2]), id);
            Object axe = get(j, "axe");
            busy = () -> num(j, "jumpTick") > 0 || num(j, "recoverTimer") > 0 || num(j, "throwTick") > 0
                    || num(j, "smashTick") > 0 || num(j, "tauntTick") > 0 || (boolean) call(axe, "isActive");
        }
        record(id, d, j::update, busy, fixedTicks, () -> set(j, "waitTimer", 1_000_000), g -> {
            j.drawGroundFx(g);
            for (Dummy m : d) if (m.y < j.y) drawDummy(g, m, j.isTaunting(m));
            j.draw(g);
            for (Dummy m : d) if (m.y >= j.y) drawDummy(g, m, j.isTaunting(m));
        });
    }

    static void nyx(String id, int hx, int hy, int[][] dummies, int skill, int fixedTicks) throws Exception {
        Nyx n = Nyx.spawn(gp);
        List<Dummy> d = stage(n, hx, hy, dummies);
        set(n, "skillCooldown", 1_000_000);
        set(n, "frenzyCooldown", 1_000_000);
        BooleanSupplier busy = null;
        if (skill >= 0) {
            set(n, "skillCooldown", 0);
            set(n, "frenzyCooldown", 0);
            Dummy t = d.get(0);
            check(n.castCommandSkill(skill, t.x + 24, t.y + 32), id);
            if (fixedTicks == 0) busy = () -> !"NONE".equals(String.valueOf(get(n, "skill")))
                    || !((List<?>) get(n, "shurikens")).isEmpty();
        }
        Runnable step = () -> {
            n.update();
            if (skill >= 0 && "NONE".equals(String.valueOf(get(n, "skill")))) set(n, "attackCooldown", 1_000_000);
        };
        record(id, d, step, busy, fixedTicks, () -> { }, g -> {
            for (Dummy m : d) if (m.y < n.y) drawDummy(g, m, false);
            n.draw(g);
            for (Dummy m : d) if (m.y >= n.y) drawDummy(g, m, false);
        });
    }

    static void eldrin(String id, int hx, int hy, int[][] dummies, int skill) throws Exception {
        RoyalWizard w = RoyalWizard.spawn(gp);
        List<Dummy> d = stage(w, hx, hy, dummies);
        set(w, "pauseTimer", 1_000_000);
        Dummy t = d.get(0);
        check(w.castCommandSkill(skill, t.x + 24, t.y + 32), id);
        set(w, "attackCd", 1_000_000);                 // cuma satu rapalan per rekaman
        Runnable step = () -> {
            w.update();
            set(w, "attackCd", 1_000_000);             // update() mengisi ulang cooldown setelah rapalan
        };
        record(id, d, step, null, skill == 0 ? 76 : 260, () -> { }, g -> {
            w.drawGroundFx(g);
            for (Dummy m : d) if (m.y < w.y) drawDummy(g, m, false);
            w.draw(g);
            for (Dummy m : d) if (m.y >= w.y) drawDummy(g, m, false);
            w.drawSkyFx(g);
        });
    }

    static void hell(String id, int hx, int hy, int[][] dummies, int skill) throws Exception {
        Hellflame h = Hellflame.spawn(gp);
        List<Dummy> d = stage(h, hx, hy, dummies);
        set(h, "fx", (double) h.x);
        set(h, "fy", (double) h.y);
        for (String f : new String[] { "prisonCooldown", "tornadoCooldown", "pullCooldown" }) set(h, f, 1_000_000);
        BooleanSupplier busy = null;
        if (skill >= 0) {
            Dummy t = d.get(0);
            check(h.castCommandSkill(skill, t.x + 24, t.y + 32), id);
            busy = () -> num(h, "castTick") > 0 || num(h, "handTick") > 0 || num(h, "tornadoTick") > 0
                    || h.prison().isVisible();
        }
        Runnable step = () -> {
            // Ashen Prison: habis merapal cuma sangkarnya yang jalan, biar ayunan biasa nggak ikut terekam
            if (skill == 0 && num(h, "castTick") == 0) h.prison().update();
            else h.update();
        };
        record(id, d, step, busy, skill < 0 ? 116 : 0, () -> set(h, "waitTimer", 1_000_000), g -> {
            if (h.prison().isVisible()) h.prison().drawBack(g);
            for (Dummy m : d) if (m.y < h.y) drawDummy(g, m, false);
            h.draw(g);
            for (Dummy m : d) if (m.y >= h.y) drawDummy(g, m, false);
            if (h.prison().isVisible()) h.prison().drawFront(g);
            h.drawHand(g);
            h.drawTornado(g);
        });
    }

    /**
     * Skill Sword Taoist: 0 Flying Swords, 1 Sword Intent, 2 Divine Sword Flurry. Yang dijalankan cuma bagian skill-nya
     * (bukan update() penuh), jadi 4 pedang pasif nggak ikut nambah angka damage kecuali di preview Sword Intent.
     */
    static void taoist(String id, int hx, int hy, int[][] dummies, int skill) throws Exception {
        SwordTaoist s = SwordTaoist.spawn(gp);
        gp.swordTaoist = s;
        gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).setProgress(10, 0);   // semua skill kebuka
        s.hideName = true;                                   // preview hero lain juga tanpa label nama
        List<Dummy> d = stage(s, hx, hy, dummies);
        Dummy t = d.get(0);
        check(s.castCommandSkill(skill, t.x + 24, t.y + 32), id);
        gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).setProgress(1, 0);    // angka damage = angka dasar di deskripsi
        Object swords = get(s, "swords"), flurry = get(s, "flurry"), intent = get(s, "intent"), domain = get(s, "domain");
        Runnable step = () -> {
            set(s, "tick", num(s, "tick") + 1);
            invoke(intent, "update", null);
            invoke(swords, "update", t);
            invoke(domain, "update", skill == 1 ? t : null); // Sword Intent: tunjukkan bonus damage di pedang pasif
            invoke(flurry, "update", null);
        };
        BooleanSupplier busy = skill == 0 ? () -> (boolean) call(swords, "busy")
                : skill == 2 ? () -> (boolean) call(flurry, "active") : null;
        record(id, d, step, busy, skill == 1 ? 240 : 0, () -> { }, g -> {
            for (Dummy m : d) if (m.y < s.y) drawDummy(g, m, false);
            s.draw(g);
            for (Dummy m : d) if (m.y >= s.y) drawDummy(g, m, false);
            s.drawSwords(g);
        });
    }

    /** Explosive Dagger Vex: musuh kedua ada buat nunjukin ledakannya cuma kena target. */
    static void vex(String id, int hx, int hy, int[][] dummies) throws Exception {
        KnifeThrower v = KnifeThrower.spawn(gp);
        List<Dummy> d = stage(v, hx, hy, dummies);
        set(v, "cooldown", 1_000_000);                       // pisau biasa jangan ikut terekam
        set(v, "rest", 1_000_000);
        record(id, d, v::update, null, 80, () -> { }, g -> {
            for (Dummy m : d) if (m.y < v.y) drawDummy(g, m, false);
            v.draw(g);
            for (Dummy m : d) if (m.y >= v.y) drawDummy(g, m, false);
            v.drawKnives(g);
        });
    }

    /** Haste Vex: aura aktif sambil melempar pisau biasa. */
    static void haste(String id, int hx, int hy, int[][] dummies) throws Exception {
        KnifeThrower v = KnifeThrower.spawn(gp);
        List<Dummy> d = stage(v, hx, hy, dummies);
        set(v, "boomCooldown", 1_000_000);
        set(v, "rest", 1_000_000);
        gp.heroRoster.gear(Main.HeroRoster.Hero.KNIFE).setProgress(10, 0);     // skill 2 kebuka
        check(v.castCommandSkill(1, v.x, v.y), id);
        gp.heroRoster.gear(Main.HeroRoster.Hero.KNIFE).setProgress(1, 0);
        record(id, d, v::update, null, 240, () -> { }, g -> {
            v.draw(g);
            for (Dummy m : d) drawDummy(g, m, false);
            v.drawKnives(g);
        });
    }

    /** Panggil method class Entitas yang package-private; arg = musuh (boleh null) atau tanpa parameter. */
    static void invoke(Object o, String method, Entity arg) {
        try {
            java.lang.reflect.Method m;
            boolean none = false;
            try { m = o.getClass().getDeclaredMethod(method, Entity.class); }
            catch (NoSuchMethodException e) { m = o.getClass().getDeclaredMethod(method); none = true; }
            m.setAccessible(true);
            if (none) m.invoke(o); else m.invoke(o, arg);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    // ───────────────────────── panggung ─────────────────────────

    static List<Dummy> stage(Entity hero, int hx, int hy, int[][] pos) throws Exception {
        hits.clear();
        clock = 0;
        hero.x = originX + hx - 24;
        hero.y = originY + hy - 32;
        for (String f : new String[] { "homeX", "targetX" }) trySet(hero, f, hero.x);
        for (String f : new String[] { "homeY", "targetY" }) trySet(hero, f, hero.y);
        gp.player.x = originX + VW / 2 - 24;                 // player di luar area rekam (label nama nggak ikut)
        gp.player.y = originY + VH / 2 + 7 * TS;
        List<Dummy> d = new ArrayList<>();
        for (int[] p : pos) d.add(new Dummy(originX + p[0], originY + p[1]));
        gp.monsters = d.toArray(new Entity[0]);
        return d;
    }

    interface Painter { void paint(Graphics2D g); }

    static void record(String id, List<Dummy> d, Runnable update, BooleanSupplier busy, int fixedTicks,
                       Runnable calm, Painter painter) throws Exception {
        List<BufferedImage> frames = new ArrayList<>();
        int quiet = 0;
        for (clock = 0; clock < 900; clock++) {
            update.run();
            for (Dummy m : d) if (m.jailTicks > 0) m.jailTicks--;
            if (clock % EVERY == 0) frames.add(shot(painter));
            Thread.sleep(25);                                 // sebagian animasi (api, napas) pakai jam asli
            if (fixedTicks > 0) {
                if (clock >= fixedTicks) break;
            } else if (!busy.getAsBoolean()) {
                if (quiet == 0) { gp.monsters = new Entity[0]; calm.run(); }   // selesai: jangan nyerang lagi
                if (++quiet > 30) break;
            }
        }
        write(new File(outDir, id + ".gif"), frames);
        StringBuilder sb = new StringBuilder();
        for (Dummy m : d) sb.append(' ').append(m.total);
        List<Integer> each = new ArrayList<>();
        for (Hit h : hits) each.add(h.dmg);
        System.out.println("REC " + id + " frames=" + frames.size() + " perDummy=" + sb.toString().trim()
                + " hits=" + (each.size() > 12 ? each.size() + "x " + each.subList(0, 12) : each));
    }

    static BufferedImage shot(Painter painter) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.scale(W / (double) VW, H / (double) VH);
        for (int y = 0; y < VH; y += TS)
            for (int x = 0; x < VW; x += TS) {
                g.setColor(((x + y) / TS) % 2 == 0 ? new Color(74, 66, 58) : new Color(68, 60, 53));
                g.fillRect(x, y, TS, TS);
            }
        Graphics2D world = (Graphics2D) g.create();          // koordinat layar game -> area rekam
        world.translate(-(originX - gp.player.x + gp.player.screenX), -(originY - gp.player.y + gp.player.screenY));
        painter.paint(world);
        world.dispose();
        g.setFont(new Font("Monospaced", Font.BOLD, 18));
        for (Hit h : hits) {                                  // angka damage melayang
            int age = clock - h.tick;
            if (age < 0 || age > 20) continue;
            String s = String.valueOf(h.dmg);
            int x = h.x - originX - g.getFontMetrics().stringWidth(s) / 2, y = h.y - originY - age;
            g.setColor(Color.BLACK);
            g.drawString(s, x + 2, y + 2);
            g.setColor(new Color(255, 225, 90));
            g.drawString(s, x, y);
        }
        g.dispose();
        return img;
    }

    /** Target latihan digambar sebagai Skeleton (idle menghadap depan, kena hit = pose terluka), bukan boneka kayu. */
    static void drawDummy(Graphics2D g, Dummy m, boolean taunted) {
        Skeleton.preloadImages();
        int x = m.x - gp.player.x + gp.player.screenX + 24, y = m.y - gp.player.y + gp.player.screenY + 48;   // tengah-kaki
        boolean hurt = false;
        for (Hit h : hits) if (h.x == m.x + 24 && clock - h.tick >= 0 && clock - h.tick <= 4) hurt = true;
        BufferedImage img = hurt && Skeleton.S_hurtFront != null ? Skeleton.S_hurtFront : Skeleton.S_idleFront[(clock / 12) % 2];
        int size = TS * 2;                                   // sprite Skeleton 64x64 digambar 96x96 di game
        g.setColor(new Color(0, 0, 0, 90));
        g.fillOval(x - 16, y - 8, 32, 11);
        if (img != null) g.drawImage(img, x - size / 2, y - 70, size, size, null);
        if (taunted) {
            g.setColor(new Color(235, 70, 50));
            g.fillRect(x - 3, y - 98, 6, 12);
            g.fillRect(x - 3, y - 83, 6, 6);
        }
    }

    /** Cari lapangan kosong (tanpa collision) seluas area skill. */
    static void findOpenSpot() {
        Rectangle tile = new Rectangle(0, 0, TS, TS);
        for (int row = 200; row < 1200; row += 10)
            next:
            for (int col = 200; col < 1200; col += 10) {
                for (int r = -6; r <= 12; r++)
                    for (int c = -6; c <= 14; c++)
                        if (gp.colision.isBlockedByWorld(tile, (col + c) * TS, (row + r) * TS)) continue next;
                originX = col * TS;
                originY = row * TS;
                return;
            }
        throw new IllegalStateException("nggak ketemu lapangan kosong");
    }

    // ───────────────────────── GIF ─────────────────────────

    static void write(File file, List<BufferedImage> frames) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        file.delete();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file)) {
            writer.setOutput(out);
            writer.prepareWriteSequence(null);
            boolean first = true;
            for (BufferedImage f : frames) {
                IIOMetadata meta = writer.getDefaultImageMetadata(new javax.imageio.ImageTypeSpecifier(f), null);
                String format = meta.getNativeMetadataFormatName();
                IIOMetadataNode root = (IIOMetadataNode) meta.getAsTree(format);
                IIOMetadataNode gce = child(root, "GraphicControlExtension");
                gce.setAttribute("disposalMethod", "none");
                gce.setAttribute("userInputFlag", "FALSE");
                gce.setAttribute("transparentColorFlag", "FALSE");
                gce.setAttribute("delayTime", String.valueOf(EVERY * 100 / 40));
                gce.setAttribute("transparentColorIndex", "0");
                if (first) {                                     // looping selamanya
                    IIOMetadataNode app = new IIOMetadataNode("ApplicationExtension");
                    app.setAttribute("applicationID", "NETSCAPE");
                    app.setAttribute("authenticationCode", "2.0");
                    app.setUserObject(new byte[] { 1, 0, 0 });
                    child(root, "ApplicationExtensions").appendChild(app);
                    first = false;
                }
                meta.setFromTree(format, root);
                writer.writeToSequence(new IIOImage(f, null, meta), null);
            }
            writer.endWriteSequence();
        }
    }

    static IIOMetadataNode child(IIOMetadataNode root, String name) {
        for (int i = 0; i < root.getLength(); i++)
            if (root.item(i).getNodeName().equalsIgnoreCase(name)) return (IIOMetadataNode) root.item(i);
        IIOMetadataNode n = new IIOMetadataNode(name);
        root.appendChild(n);
        return n;
    }

    // ───────────────────────── reflection (atur cooldown dsb. tanpa mengubah class hero) ─────────────────────────

    static Field field(Object o, String name) throws NoSuchFieldException {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
            try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (NoSuchFieldException ignored) { }
        throw new NoSuchFieldException(name);
    }
    static Object get(Object o, String name) {
        try { return field(o, name).get(o); } catch (Exception e) { throw new RuntimeException(e); }
    }
    static int num(Object o, String name) { return (Integer) get(o, name); }
    static void set(Object o, String name, Object v) {
        try { field(o, name).set(o, v); } catch (Exception e) { throw new RuntimeException(e); }
    }
    static void trySet(Object o, String name, Object v) {
        try { field(o, name).set(o, v); } catch (NoSuchFieldException ignored) { }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    static Object call(Object o, String method) {
        try {
            var m = o.getClass().getDeclaredMethod(method);
            m.setAccessible(true);
            return m.invoke(o);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static void check(boolean ok, String id) {
        if (!ok) throw new IllegalStateException(id + ": skill ditolak");
    }
}
