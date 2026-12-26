package Main;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import Item.ItemManager;
import Item.PotionType;

/**
 * Daftar pahlawan yang sudah didapat player + aturan gacha di Seraphine (Entitas/HeroGachaKeeper).
 * Pahlawan yang belum didapat nggak ada di dunia (gp.juggernaut / gp.nyx / gp.royalWizard = null).
 * Nambah pahlawan baru: tambah satu nilai di Hero, lalu satu case di spawn().
 */
public class HeroRoster {

    public enum Hero {
        JUGGERNAUT("Juggernaut", "Giant berserker.", "Double-click in backpack"),
        NYX("Nyx the Shadowblade", "1,800 HP / 105 DMG x2", "Double-click in backpack"),
        ELDRIN("Eldrin the Wise", "Fireball + Meteor.", "Patrols fountain - gate"),
        HELLFLAME("Hellflame", "1,500 HP / Prison + Tornado", "Double-click in backpack"),
        SWORD_TAOIST("Sword Taoist", "1,300 HP / Flying Swords", "Double-click in backpack"),
        ELF("Lyra the Elf", "1,100 HP / Healer", "Double-click in backpack"),
        KNIFE("Vex the Knife Thrower", "1,200 HP / Knife Throw", "Double-click in backpack");

        public final String title, desc, hint;
        Hero(String title, String desc, String hint) { this.title = title; this.desc = desc; this.hint = hint; }
    }

    // ---- angka gampang diubah di sini
    public static final int PULL_COST = 20;      // Coin per panggilan
    public static final int HERO_PERCENT = 10;   // peluang dapat pahlawan per panggilan (dibagi ke yang belum punya)
    public static final int PITY = 10;           // panggilan ke-10 tanpa pahlawan = pasti dapat

    /** Hasil satu panggilan. hero == null berarti cuma dapat hadiah hiburan. */
    public static final class Pull {
        public final Hero hero;
        public final String text;
        Pull(Hero hero, String text) { this.hero = hero; this.text = text; }
    }

    private final GamePanel gp;
    private final EnumSet<Hero> owned = EnumSet.noneOf(Hero.class);
    private final Random rnd = new Random();
    private int misses = 0;

    public HeroRoster(GamePanel gp) { this.gp = gp; }

    // ───────────────────────── aksesori pahlawan ─────────────────────────
    private final java.util.EnumMap<Hero, Item.HeroGear> gear = new java.util.EnumMap<>(Hero.class);

    public Item.HeroGear gear(Hero h) {
        return gear.computeIfAbsent(h, k -> k == Hero.JUGGERNAUT ? new Item.HeroGear(gp, 35, 46, 8)
                : k == Hero.NYX ? new Item.HeroGear(gp, 105, 28, 23)
                : k == Hero.ELF ? new Item.HeroGear(gp, 60, 28, 23)
                : k == Hero.KNIFE ? new Item.HeroGear(gp, 90, 28, 23)
                : k == Hero.SWORD_TAOIST ? new Item.HeroGear(gp, 60, 28, 23)
                : k == Hero.HELLFLAME ? new Item.HeroGear(gp, 200, 28, 23)
                : new Item.HeroGear(gp, 200, 28, 23));   // Eldrin: damage fireball penuh
    }

    public Entitas.Entity entity(Hero h) {
        return h == Hero.JUGGERNAUT ? gp.juggernaut : h == Hero.NYX ? gp.nyx
                : h == Hero.HELLFLAME ? gp.hellflame : h == Hero.SWORD_TAOIST ? gp.swordTaoist
                : h == Hero.ELF ? gp.elf : h == Hero.KNIFE ? gp.knifeThrower : gp.royalWizard;
    }

    /** Klik slot: ganti ke aksesori cadangan berikutnya di tas; kalau habis, slot dikosongin. */
    public void cycleGear(Hero h, int slot) {
        Item.HeroGear g = gear(h);
        String[] options = Item.HeroGear.OPTIONS[slot];
        String current = g.get(slot);
        int start = current == null ? 0 : java.util.Arrays.asList(options).indexOf(current) + 1;
        for (int i = start; i < options.length; i++) {
            if (gp.backpack.takeSpare(options[i])) {
                removeGear(h, slot);
                g.set(slot, options[i]);
                if (entity(h) != null) g.sync(entity(h));
                return;
            }
        }
        removeGear(h, slot);
    }

    /** Balikin aksesori pahlawan ke tas. */
    public void removeGear(Hero h, int slot) {
        Item.HeroGear g = gear(h);
        String name = g.get(slot);
        if (name == null) return;
        Item.Item item = Item.ItemManager.get().accessory(name);
        if (item != null) Item.ItemManager.get().add(item, 1);
        g.set(slot, null);
        if (entity(h) != null) g.sync(entity(h));
    }

    public java.util.Map<String, int[]> heroLevels() {
        java.util.Map<String, int[]> out = new java.util.HashMap<>();
        for (Hero h : Hero.values()) out.put(h.name(), new int[] { gear(h).level(), gear(h).xp() });
        return out;
    }

    public void restoreLevels(java.util.Map<String, int[]> saved) {
        for (Hero h : Hero.values()) {
            int[] v = saved == null ? null : saved.get(h.name());
            gear(h).setProgress(v == null ? 1 : v[0], v == null ? 0 : v[1]);
            if (entity(h) != null) gear(h).sync(entity(h));
        }
    }

    public java.util.Map<String, String[]> gearNames() {
        java.util.Map<String, String[]> out = new java.util.HashMap<>();
        for (Hero h : Hero.values()) {
            String[] names = new String[4];
            for (int i = 0; i < 4; i++) names[i] = gear(h).get(i);
            out.put(h.name(), names);
        }
        return out;
    }

    public void restoreGear(java.util.Map<String, String[]> saved) {
        for (Hero h : Hero.values()) {
            gear(h).clear(entity(h));
            String[] names = saved == null ? null : saved.get(h.name());
            if (names == null) continue;
            for (int i = 0; i < 4 && i < names.length; i++) gear(h).set(i, names[i]);
            if (entity(h) != null) gear(h).sync(entity(h));
        }
    }

    public static final int MAX_CALLED_HEROES = 2;

    public boolean has(Hero h) { return owned.contains(h); }
    public boolean allOwned() { return owned.size() == Hero.values().length; }

    /** Jumlah pahlawan yang sedang mengikuti player. */
    public int calledCount() {
        int count = 0;
        if (gp.juggernaut != null && gp.juggernaut.isFollowing()) count++;
        if (gp.nyx != null && gp.nyx.isFollowing()) count++;
        if (gp.hellflame != null && gp.hellflame.isFollowing()) count++;
        if (gp.swordTaoist != null && gp.swordTaoist.isFollowing()) count++;
        if (gp.elf != null && gp.elf.isFollowing()) count++;
        if (gp.knifeThrower != null && gp.knifeThrower.isFollowing()) count++;
        return count;
    }

    public boolean isCalled(Hero hero) {
        if (hero == Hero.JUGGERNAUT) return gp.juggernaut != null && gp.juggernaut.isFollowing();
        if (hero == Hero.NYX) return gp.nyx != null && gp.nyx.isFollowing();
        if (hero == Hero.HELLFLAME) return gp.hellflame != null && gp.hellflame.isFollowing();
        if (hero == Hero.SWORD_TAOIST) return gp.swordTaoist != null && gp.swordTaoist.isFollowing();
        if (hero == Hero.ELF) return gp.elf != null && gp.elf.isFollowing();
        if (hero == Hero.KNIFE) return gp.knifeThrower != null && gp.knifeThrower.isFollowing();
        return false;
    }

    /** Toggle panggil/pulang dari double-click slot backpack. */
    public boolean toggleCall(Hero hero) {
        if (hero == null || !has(hero) || !gp.inOutsideWorld()) return false;
        if (hero == Hero.JUGGERNAUT && gp.juggernaut != null && gp.juggernaut.isAlive()) {
            if (!gp.juggernaut.isFollowing() && calledCount() >= MAX_CALLED_HEROES) return false;
            gp.juggernaut.toggleCall();
            return true;
        }
        if (hero == Hero.NYX && gp.nyx != null && gp.nyx.isAlive()) {
            if (!gp.nyx.isFollowing() && calledCount() >= MAX_CALLED_HEROES) return false;
            gp.nyx.toggleCall();
            return true;
        }
        if (hero == Hero.HELLFLAME && gp.hellflame != null && gp.hellflame.isAlive()) {
            if (!gp.hellflame.isFollowing() && calledCount() >= MAX_CALLED_HEROES) return false;
            gp.hellflame.toggleCall();
            return true;
        }
        if (hero == Hero.SWORD_TAOIST && gp.swordTaoist != null && gp.swordTaoist.isAlive()) {
            if (!gp.swordTaoist.isFollowing() && calledCount() >= MAX_CALLED_HEROES) return false;
            gp.swordTaoist.toggleCall();
            return true;
        }
        if (hero == Hero.ELF && gp.elf != null && gp.elf.isAlive()) {
            if (!gp.elf.isFollowing() && calledCount() >= MAX_CALLED_HEROES) return false;
            gp.elf.toggleCall();
            return true;
        }
        if (hero == Hero.KNIFE && gp.knifeThrower != null && gp.knifeThrower.isAlive()) {
            if (!gp.knifeThrower.isFollowing() && calledCount() >= MAX_CALLED_HEROES) return false;
            gp.knifeThrower.toggleCall();
            return true;
        }
        // Eldrin tetap menjalankan tugas patroli/penjagaan otomatis.
        return false;
    }
    public int pullsUntilGuaranteed() { return PITY - misses; }
    public int getMisses() { return misses; }

    /** Game baru / sebelum load: belum punya siapa-siapa. */
    public void reset() {
        owned.clear();
        misses = 0;
        gp.juggernaut = null;
        gp.nyx = null;
        gp.royalWizard = null;
        gp.hellflame = null;
        gp.swordTaoist = null;
        gp.elf = null;
        gp.knifeThrower = null;
    }

    /** null = nggak jadi (Coin kurang atau semua pahlawan sudah didapat); Coin nggak kepotong. */
    public Pull pull() {
        ItemManager im = ItemManager.get();
        if (allOwned() || !im.remove(im.COIN, PULL_COST)) return null;

        if (misses + 1 >= PITY || rnd.nextInt(100) < HERO_PERCENT) {
            List<Hero> left = new ArrayList<>(EnumSet.complementOf(owned));
            Hero h = left.get(rnd.nextInt(left.size()));
            misses = 0;
            unlock(h);
            return new Pull(h, h.title + " joined!");
        }

        misses++;
        int roll = rnd.nextInt(100);
        if (roll < 40) { im.add(im.COIN, 5);  return new Pull(null, "Consolation: 5 Coins back."); }
        if (roll < 50) { im.add(im.COIN, 15); return new Pull(null, "Not bad: 15 Coins back."); }
        PotionType p = roll < 85 ? PotionType.SMALL_HP : PotionType.MEDIUM_HP;
        im.add(im.getPotion(p), 1);
        return new Pull(null, "Consolation: " + p.itemName + " x1.");
    }

    public void unlock(Hero h) {
        if (owned.add(h)) spawn(h);
    }

    private void spawn(Hero h) {
        switch (h) {
            case JUGGERNAUT: gp.juggernaut = Entitas.Juggernaut.spawn(gp); break;
            case NYX:        gp.nyx = Entitas.Nyx.spawn(gp); break;
            case ELDRIN:     gp.royalWizard = Entitas.RoyalWizard.spawn(gp); break;
            case HELLFLAME:  gp.hellflame = Entitas.Hellflame.spawn(gp); break;
            case SWORD_TAOIST: gp.swordTaoist = Entitas.SwordTaoist.spawn(gp); break;
            case ELF: gp.elf = Entitas.Elf.spawn(gp); break;
            case KNIFE: gp.knifeThrower = Entitas.KnifeThrower.spawn(gp); break;
        }
    }

    // ---- save / load

    public List<String> ownedNames() {
        List<String> names = new ArrayList<>();
        for (Hero h : owned) names.add(h.name());
        return names;
    }

    /** names == null (save lama) = belum punya pahlawan. */
    public void restore(List<String> names, int savedMisses) {
        reset();
        misses = Math.max(0, Math.min(PITY - 1, savedMisses));
        if (names == null) return;
        for (Hero h : Hero.values()) if (names.contains(h.name())) unlock(h);
    }
}
