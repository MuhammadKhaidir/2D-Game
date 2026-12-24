package Item;

import java.awt.Color;
import java.awt.Graphics2D;

import Entitas.DeathSpirit;
import Entitas.Entity;
import Entitas.player;
import Main.GamePanel;

/** Aksesori yang dipegang satu pahlawan. Stat & pasifnya sama dengan punya player. */
public class HeroGear {
    public static final String[] SLOT_NAMES = { "Ring", "Bracelet", "Necklace", "Belt" };
    public static final String[][] OPTIONS = {
        { "Rib Ring" }, { "Spine Bracelet" }, { "Fang Necklace", "Red Skull Amulet" }, {} };

    private final GamePanel gp;
    private final int damage, sideGap, waistY;   // damage pahlawan & posisi roh
    private final String[] slots = new String[4];
    private int bonusHp, shield, timer;
    private DeathSpirit spirit;

    // ───────────────────────── level pahlawan ─────────────────────────
    public static final int MAX_LEVEL = 10;
    private static final int[] SKILL_LEVEL = { 1, 3, 5, 7 };   // level buat buka skill ke-1, 2, 3, 4
    private static final int XP_RADIUS_TILES = 10;
    private int level = 1, xp;
    private final java.util.Set<Entity> watched = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public int level() { return level; }
    public int xp() { return xp; }
    public int xpNeeded() { return level * 100; }
    public static int skillLevel(int index) { return SKILL_LEVEL[Math.min(index, SKILL_LEVEL.length - 1)]; }
    public boolean unlocked(int index) { return level >= skillLevel(index); }

    public void setProgress(int level, int xp) {
        this.level = Math.max(1, Math.min(MAX_LEVEL, level));
        this.xp = xp;
        watched.clear();
    }

    /** Musuh di sekitar pahlawan yang tadinya hidup lalu mati = XP (siapa pun yang membunuh). */
    private void gainXp(Entity hero, String name) {
        for (java.util.Iterator<Entity> it = watched.iterator(); it.hasNext(); ) {
            Entity e = it.next();
            if (DreadGuardian.isAlive(e) && e.life > 0) continue;
            it.remove();
            if (level >= MAX_LEVEL) continue;
            xp += Math.max(10, e.getExpValue);
            while (level < MAX_LEVEL && xp >= xpNeeded()) {
                xp -= xpNeeded();
                level++;
                if (gp.speechBubble != null) gp.speechBubble.show(name + " LEVEL " + level + "!");
            }
        }
        double range = XP_RADIUS_TILES * gp.tileSize;
        for (Entity e : gp.dreadGuardian.enemies())
            if (e != null && DreadGuardian.isAlive(e) && e.life > 0 && Math.hypot(e.x - hero.x, e.y - hero.y) <= range) watched.add(e);
    }
    public Entity struck;   // musuh terakhir yang dipukul pahlawan ini

    public HeroGear(GamePanel gp, int damage, int sideGap, int waistY) {
        this.gp = gp;
        this.damage = damage;
        this.sideGap = sideGap;
        this.waistY = waistY;
    }

    public String get(int slot) { return slots[slot]; }
    public void set(int slot, String name) { slots[slot] = name; }

    private boolean ring()   { return "Rib Ring".equals(slots[0]); }
    private boolean amulet() { return "Red Skull Amulet".equals(slots[2]); }
    private int defense()    { return (ring() ? player.RIB_RING_DEF : 0) + (amulet() ? player.AMULET_DEF : 0); }

    /** Samain Max HP dengan isi slot. Gak nambah darah (biar gak bisa dipakai buat heal gratis). */
    public void sync(Entity hero) {
        int hp = (ring() ? player.RIB_RING_HP : 0) + (amulet() ? player.AMULET_HP : 0);
        hero.maxLife += hp - bonusHp;
        bonusHp = hp;
        if (hero.life > hero.maxLife) hero.life = hero.maxLife;
        if (!ring()) { shield = 0; timer = 0; }
        if (!amulet() && spirit != null) spirit.reset();
    }

    /** Dipanggil save / load: lepas semua dulu. */
    public void clear(Entity hero) {
        java.util.Arrays.fill(slots, null);
        if (hero != null) sync(hero);
    }

    /** Damage masuk: dikurangi DEF, lalu perlindungan tulang (Grave Shelter). */
    public int reduce(int dmg) {
        if (defense() > 0) dmg = Math.max(1, dmg - defense());
        timer = 0;
        if (shield > 0) {
            dmg = Math.max(0, dmg - shield);
            shield = 0;
        }
        return dmg;
    }

    /** dir: 0 bawah, 1 atas, 2 kiri, 3 kanan. */
    public void update(Entity hero, boolean alive, int dir, String name, boolean fighting) {
        sync(hero);
        if (alive && fighting) gainXp(hero, name);
        else watched.clear();
        if (!alive) {
            shield = 0;
            timer = 0;
            if (spirit != null) spirit.reset();
            return;
        }
        if (ring() && shield == 0 && ++timer >= 6 * 60) {
            shield = (int) Math.round(hero.maxLife * 0.10);
            timer = 0;
        }
        if (amulet()) {
            if (spirit == null) spirit = new DeathSpirit(gp);
            spirit.update(hero.x, hero.y, dir, damage, sideGap, waistY, false, struck);
        }
    }

    public void draw(Graphics2D g2, Entity hero, boolean alive, int dir, Runnable body) {
        boolean ghost = alive && amulet() && spirit != null;
        boolean front = ghost && spirit.front();
        if (ghost && !front) spirit.draw(g2);
        body.run();
        if (front) spirit.draw(g2);
        if (alive && shield > 0) {
            g2.setColor(new Color(235, 225, 195));
            g2.fillRect(hero.x - gp.player.x + gp.player.screenX, hero.y - gp.player.y + gp.player.screenY - barOffset(), 40, 4);
        }
    }

    private int barOffset() { return waistY < 20 ? 62 : 22; }   // Juggernaut lebih tinggi
}
