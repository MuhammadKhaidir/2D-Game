package Item;

import java.awt.Rectangle;
import java.util.IdentityHashMap;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import Entitas.Entity;
import Main.GamePanel;

/**
 * Grave Hunt: sambungan Fang Necklace (Hunt), Spine Bracelet (Fracture) dan Rib Ring / Red Skull Amulet.
 * Satu objek per pemakai (player atau pahlawan); semua stack disimpan per musuh.
 */
public class GraveHunt {
    private static final int RANGE_TILES = 6, MAX_HUNT = 3, MAX_FRACTURE = 2;
    private static final double HUNT_BONUS = 1.25, RUPTURE_PERCENT = 0.45, RUPTURE_TILES = 2;
    private static final int PER_FRACTURE = 6;            // poin pukulan per Fracture: biasa 2 (3 pukulan), ditandai 3 (2 pukulan)

    private static final class Marks { int hunt, fracture, points; }

    private static final int BURST_FRAMES = 28;
    private static final java.util.List<int[]> bursts = new java.util.ArrayList<>();   // {x, y, umur} di dunia

    /** Gambar ledakan tulang yang lagi jalan (sekali per frame). */
    public static void drawBursts(java.awt.Graphics2D g2, GamePanel gp) {
        for (java.util.Iterator<int[]> it = bursts.iterator(); it.hasNext(); ) {
            int[] b = it.next();
            Entitas.TransformFx.boneBurst(g2, b[0] - gp.player.x + gp.player.screenX,
                    b[1] - gp.player.y + gp.player.screenY, b[2] / (float) BURST_FRAMES);
            if (++b[2] >= BURST_FRAMES) it.remove();
        }
    }

    private final GamePanel gp;
    private final IntSupplier power;                      // damage pemakai, dasar ledakan
    private final BiConsumer<Entity, Integer> blast;      // cara pemakai melukai musuh (dipakai ledakan)
    private final IdentityHashMap<Entity, Marks> marks = new IdentityHashMap<>();
    private Entity mark;
    private boolean fang, spine;
    private int wait;

    public GraveHunt(GamePanel gp, IntSupplier power, BiConsumer<Entity, Integer> blast) {
        this.gp = gp;
        this.power = power;
        this.blast = blast;
    }

    /** Musuh yang sedang ditandai Hunt (null = tidak ada). */
    public Entity mark() { return mark; }
    public int hunt(Entity e) { Marks m = marks.get(e); return m == null ? 0 : m.hunt; }
    public int fracture(Entity e) { Marks m = marks.get(e); return m == null ? 0 : m.fracture; }

    /** Sekali per tick. (x, y) = tengah badan pemakai. */
    public void update(double x, double y, boolean alive, boolean fangOn, boolean spineOn) {
        fang = alive && fangOn;
        spine = alive && spineOn;
        if (!fang) mark = null;
        if (!fang && !spine) {
            marks.clear();
            return;
        }
        if (!marks.isEmpty()) marks.keySet().removeIf(e -> !living(e));    // mati = stack-nya hilang
        for (Marks m : marks.values()) {
            if (!fang) m.hunt = 0;
            if (!spine) m.fracture = m.points = 0;
        }
        if (!fang) return;
        boolean lost = mark != null && (!living(mark) || distance(mark, x, y) > RANGE_TILES * gp.tileSize);
        if (lost) mark = null;                            // pindah ke musuh terdekat saat itu juga
        if (mark == null && (lost || --wait <= 0)) {
            wait = 10;
            double best = RANGE_TILES * gp.tileSize;
            for (Entity e : gp.dreadGuardian.enemies()) {
                if (e == null || e.solidArea == null || !living(e)) continue;
                double d = distance(e, x, y);
                if (d <= best) {
                    best = d;
                    mark = e;
                }
            }
        }
    }

    /**
     * Satu pukulan dasar ke satu musuh. apply melakukan damage-nya; stack cuma naik kalau nyawa benar-benar turun.
     */
    public void strike(Entity target, int damage, boolean heavy, IntConsumer apply) {
        if ((!fang && !spine) || !valid(target)) {
            apply.accept(damage);
            return;
        }
        Marks m = marks.computeIfAbsent(target, k -> new Marks());
        boolean bonus = fang && target == mark && m.hunt >= MAX_HUNT;
        boolean rupture = spine && heavy && m.fracture >= MAX_FRACTURE;
        int before = target.life;
        apply.accept(bonus ? (int) Math.round(damage * HUNT_BONUS) : damage);
        if (target.life >= before && living(target)) return;              // ditangkis / kebal: bukan pukulan sukses

        if (fang && target == mark) m.hunt = bonus ? 0 : Math.min(MAX_HUNT, m.hunt + 1);
        if (rupture) {
            m.fracture = m.points = 0;                    // pukulan pemicu & ledakannya tidak menambah stack
            explode(target);
        } else if (spine) {
            m.points += fang && target == mark ? 3 : 2;
            if (m.points >= PER_FRACTURE) {
                m.points -= PER_FRACTURE;
                m.fracture = Math.min(MAX_FRACTURE, m.fracture + 1);
            }
        }
        if (!living(target)) marks.remove(target);
    }

    /** +1 Fracture dari luar pukulan dasar (roh Red Skull, perisai Rib Ring pecah). */
    public void addFracture(Entity target) {
        if (!spine || !valid(target)) return;
        Marks m = marks.computeIfAbsent(target, k -> new Marks());
        m.fracture = Math.min(MAX_FRACTURE, m.fracture + 1);
    }

    private void explode(Entity center) {
        double x = box(center).getCenterX(), y = box(center).getCenterY();
        int damage = (int) Math.round(power.getAsInt() * RUPTURE_PERCENT);
        for (Entity e : gp.dreadGuardian.enemies())      // enemies() = salinan daftar, tiap musuh kena sekali
            if (e != null && e.solidArea != null && living(e) && distance(e, x, y) <= RUPTURE_TILES * gp.tileSize)
                blast.accept(e, damage);
        bursts.add(new int[] { (int) x, (int) y, 0 });
        gp.playSE("GolemSmash.wav", 0.8f);
    }

    private boolean valid(Entity e) {
        return e != null && e.solidArea != null && living(e) && gp.dreadGuardian.enemies().contains(e);
    }

    private static boolean living(Entity e) { return DreadGuardian.isAlive(e) && e.life > 0; }

    private static Rectangle box(Entity e) {
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    private static double distance(Entity e, double x, double y) {
        return Math.hypot(box(e).getCenterX() - x, box(e).getCenterY() - y);
    }
}
