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
        JUGGERNAUT("Juggernaut", "Berserker raksasa.", "Double-click di backpack"),
        NYX("Nyx the Shadowblade", "1,800 HP / 105 DMG x2", "Double-click di backpack"),
        ELDRIN("Eldrin the Wise", "Bola api + Meteor.", "Patroli air mancur - gerbang"),
        HELLFLAME("Hellflame", "1,500 HP / Prison + Tornado", "Double-click di backpack");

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

    public static final int MAX_CALLED_HEROES = 2;

    public boolean has(Hero h) { return owned.contains(h); }
    public boolean allOwned() { return owned.size() == Hero.values().length; }

    /** Jumlah pahlawan yang sedang mengikuti player. */
    public int calledCount() {
        int count = 0;
        if (gp.juggernaut != null && gp.juggernaut.isFollowing()) count++;
        if (gp.nyx != null && gp.nyx.isFollowing()) count++;
        if (gp.hellflame != null && gp.hellflame.isFollowing()) count++;
        return count;
    }

    public boolean isCalled(Hero hero) {
        if (hero == Hero.JUGGERNAUT) return gp.juggernaut != null && gp.juggernaut.isFollowing();
        if (hero == Hero.NYX) return gp.nyx != null && gp.nyx.isFollowing();
        if (hero == Hero.HELLFLAME) return gp.hellflame != null && gp.hellflame.isFollowing();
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
            return new Pull(h, h.title + " bergabung!");
        }

        misses++;
        int roll = rnd.nextInt(100);
        if (roll < 40) { im.add(im.COIN, 5);  return new Pull(null, "Hiburan: 5 Coin kembali."); }
        if (roll < 50) { im.add(im.COIN, 15); return new Pull(null, "Lumayan: 15 Coin kembali."); }
        PotionType p = roll < 85 ? PotionType.SMALL_HP : PotionType.MEDIUM_HP;
        im.add(im.getPotion(p), 1);
        return new Pull(null, "Hiburan: " + p.itemName + " x1.");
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
