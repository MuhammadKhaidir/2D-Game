package Entitas;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import Main.GamePanel;

/**
 * Pahlawan yang lagi dipanggil (J) ikut player masuk rumah, domain, room boss, dan ikut keluar lagi.
 *
 * Dunia dalam (rumah / domain) punya koordinat sendiri dan nggak ada monster dunia luar. Di dalam, pahlawan ikut jalan di
 * belakang player (lewat update() masing-masing, yang sudah memakai tabrakan dunia dalam lewat Collision) dan di domain
 * menyerang monster domain yang AGRESIF (nyerang duluan): Skeleton, Skeleton King, Drowned Soldier. Golem & Golemite pasif
 * sampai dipukul, jadi baru diserang kalau sudah ngamuk (ngejar / mukul).
 * Pahlawan yang ikut itu diperlakukan sama kayak player: monster domain juga bisa mengincar dan melukai mereka
 * (lihat MinionTargeting.heroTargetable). Kalau gugur di dalam, badannya tetap di dunia dalam sampai bangkit lagi
 * (timer respawn tetap jalan); kalau player keluar duluan, dia langsung dikirim pulang ke posnya dan bangkit di sana.
 * Pahlawan yang lagi di pos (nggak dipanggil) diam di dunia luar menunggu.
 *
 * Tiap pindah tempat (rumah / domain / room / keluar) pahlawan yang ikut langsung dimunculkan di dekat player.
 */
public final class HeroEscort {

    private final GamePanel gp;
    private String lastPlace = "out";
    /** Pahlawan ini lagi ikut player di dunia dalam (termasuk yang gugur di dalam dan belum bangkit). */
    private boolean jugIn, nyxIn, hfIn, stIn, elfIn, knifeIn;

    public HeroEscort(GamePanel gp) {
        this.gp = gp;
    }

    /** Tempat player sekarang, dipakai buat mendeteksi pindah dunia. */
    private String place() {
        switch (gp.gameState) {
            case INSIDE: return "house:" + gp.houseManager.activeHouseId();
            case DOMAIN: return "domain:" + gp.domainManager.getActiveDomainId() + (gp.domainManager.isInRoom() ? ":room" : "");
            default: return "out";
        }
    }

    /** Tiap frame, sesudah houseManager / domainManager update (pindah dunia terjadi di situ). */
    public void update() {
        String now = place();
        if (!now.equals(lastPlace)) {
            lastPlace = now;
            arrive();
        }
        if (gp.inOutsideWorld()) return;    // di luar: GamePanel yang menggerakkan mereka
        jugIn = stays(jugIn, gp.juggernaut != null && gp.juggernaut.isFollowing(), gp.juggernaut != null && gp.juggernaut.isAlive());
        nyxIn = stays(nyxIn, gp.nyx != null && gp.nyx.isFollowing(), gp.nyx != null && gp.nyx.isAlive());
        hfIn = stays(hfIn, gp.hellflame != null && gp.hellflame.isFollowing(), gp.hellflame != null && gp.hellflame.isAlive());
        stIn = stays(stIn, gp.swordTaoist != null && gp.swordTaoist.isFollowing(), gp.swordTaoist != null && gp.swordTaoist.isAlive());
        elfIn = stays(elfIn, gp.elf != null && gp.elf.isFollowing(), gp.elf != null && gp.elf.isAlive());
        knifeIn = stays(knifeIn, gp.knifeThrower != null && gp.knifeThrower.isFollowing(), gp.knifeThrower != null && gp.knifeThrower.isAlive());
        if (gp.isWorldFrozen()) return;
        if (jugIn) gp.juggernaut.update();    // yang gugur juga di-update: timer bangkit & animasi roboh tetap jalan
        if (nyxIn) gp.nyx.update();
        if (hfIn) gp.hellflame.update();
        if (stIn) gp.swordTaoist.update();
        if (elfIn) gp.elf.update();
        if (knifeIn) gp.knifeThrower.update();
    }

    /** Masih ikut kalau lagi ikut jalan; yang gugur di dalam tetap "di dalam" sampai bangkit (setelah bangkit dia di pos dunia luar). */
    private static boolean stays(boolean was, boolean following, boolean alive) {
        return following || (was && !alive);
    }

    /** Pahlawan ini lagi ikut player di dunia dalam, jadi koordinatnya sekarang koordinat dunia dalam (dipakai buat target monster domain). */
    public boolean isEscorted(Entity hero) {
        if (hero == null || gp.inOutsideWorld()) return false;
        if (hero == gp.juggernaut) return jugIn;
        if (hero == gp.nyx) return nyxIn;
        if (hero == gp.hellflame) return hfIn;
        if (hero == gp.swordTaoist) return stIn;
        if (hero == gp.elf) return elfIn;
        if (hero == gp.knifeThrower) return knifeIn;
        return false;
    }

    /** Pahlawan yang ikut dan ikut digambar di dunia dalam (rumah / domain), termasuk yang baru gugur. */
    public List<Entity> followers() {
        List<Entity> out = new ArrayList<>(3);
        if (gp.inOutsideWorld()) return out;
        if (jugIn && gp.juggernaut != null) out.add(gp.juggernaut);
        if (nyxIn && gp.nyx != null) out.add(gp.nyx);
        if (hfIn && gp.hellflame != null) out.add(gp.hellflame);
        if (stIn && gp.swordTaoist != null) out.add(gp.swordTaoist);
        if (elfIn && gp.elf != null) out.add(gp.elf);
        if (knifeIn && gp.knifeThrower != null) out.add(gp.knifeThrower);
        return out;
    }

    /** Semua monster domain yang masih hidup (jadi penghalang jalan pahlawan). Kosong di luar domain. */
    public List<Entity> domainMonsters() {
        List<Entity> out = new ArrayList<>();
        if (gp.gameState != GamePanel.GameState.DOMAIN || gp.domainManager == null) return out;
        World.DomainManager dm = gp.domainManager;
        add(out, dm.getSkeletons());
        add(out, dm.getRoomSkeletons());
        add(out, dm.getGolemites());
        add(out, dm.getGolems());
        add(out, dm.getDrownedSoldiers());
        Entity boss = dm.getBossSkeleton();
        if (boss != null && RoyalWizard.isLive(boss)) out.add(boss);
        return out;
    }

    /** Monster domain yang diserang pahlawan: yang agresif (nyerang duluan) atau lagi ngamuk. */
    public List<Entity> domainEnemies() {
        List<Entity> all = domainMonsters();
        all.removeIf(e -> !aggressive(e));
        return all;
    }

    private static void add(List<Entity> out, List<? extends Entity> src) {
        for (Entity e : src) if (e != null && RoyalWizard.isLive(e)) out.add(e);
    }

    private static boolean aggressive(Entity e) {
        if (e instanceof Golem) return ((Golem) e).isEnraged();
        if (e instanceof Golemite) return ((Golemite) e).isEnraged();
        return true;     // Skeleton, Skeleton King, Drowned Soldier: nyerang duluan
    }

    private void arrive() {
        List<int[]> taken = new ArrayList<>(2);
        // Yang gugur di tempat lama nggak ikut pindah: badannya dikirim pulang ke pos (jangan nongol di koordinat tempat lama).
        boolean jugFallen = jugIn && gp.juggernaut != null && !gp.juggernaut.isAlive();
        boolean nyxFallen = nyxIn && gp.nyx != null && !gp.nyx.isAlive();
        boolean hfFallen = hfIn && gp.hellflame != null && !gp.hellflame.isAlive();
        boolean stFallen = stIn && gp.swordTaoist != null && !gp.swordTaoist.isAlive();
        boolean elfFallen = elfIn && gp.elf != null && !gp.elf.isAlive();
        boolean knifeFallen = knifeIn && gp.knifeThrower != null && !gp.knifeThrower.isAlive();
        jugIn = gp.juggernaut != null && gp.juggernaut.isFollowing();
        nyxIn = gp.nyx != null && gp.nyx.isFollowing();
        hfIn = gp.hellflame != null && gp.hellflame.isFollowing();
        stIn = gp.swordTaoist != null && gp.swordTaoist.isFollowing();
        elfIn = gp.elf != null && gp.elf.isFollowing();
        knifeIn = gp.knifeThrower != null && gp.knifeThrower.isFollowing();
        if (jugFallen) gp.juggernaut.escortLeaveDead();
        if (nyxFallen) gp.nyx.escortLeaveDead();
        if (hfFallen) gp.hellflame.escortLeaveDead();
        if (stFallen) gp.swordTaoist.escortLeaveDead();
        if (elfFallen) gp.elf.escortLeaveDead();
        if (knifeFallen) gp.knifeThrower.escortLeaveDead();
        if (jugIn) {
            int[] s = spot(gp.juggernaut.solidArea, taken);
            gp.juggernaut.escortArrive(s[0], s[1]);
            taken.add(s);
        }
        if (nyxIn) {
            int[] s = spot(gp.nyx.solidArea, taken);
            gp.nyx.escortArrive(s[0], s[1]);
            taken.add(s);
        }
        if (hfIn) {
            int[] s = spot(gp.hellflame.solidArea, taken);
            gp.hellflame.escortArrive(s[0], s[1]);
            taken.add(s);
        }
        if (stIn) {
            int[] s = spot(gp.swordTaoist.solidArea, taken);
            gp.swordTaoist.escortArrive(s[0], s[1]);
            taken.add(s);
        }
        if (elfIn) {
            int[] s = spot(gp.elf.solidArea, taken);
            gp.elf.escortArrive(s[0], s[1]);
            taken.add(s);
        }
        if (knifeIn) {
            int[] s = spot(gp.knifeThrower.solidArea, taken);
            gp.knifeThrower.escortArrive(s[0], s[1]);
            taken.add(s);
        }
    }

    /** Titik bebas terdekat di sekitar player (nggak menembus tembok, nggak numpuk dengan pahlawan lain); mentok: di tempat player. */
    private int[] spot(Rectangle solid, List<int[]> taken) {
        int ts = gp.tileSize;
        double[] rings = { 1.5, 2, 1, 2.5, 3, 4 };
        for (double ring : rings) {
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8;
                int nx = gp.player.x + (int) (Math.cos(a) * ring * ts), ny = gp.player.y + (int) (Math.sin(a) * ring * ts);
                if (gp.colision.isBlockedByWorld(solid, nx, ny)) continue;
                boolean crowded = false;
                for (int[] t : taken) if (Math.hypot(t[0] - nx, t[1] - ny) < ts) { crowded = true; break; }
                if (!crowded) return new int[] { nx, ny };
            }
        }
        return new int[] { gp.player.x, gp.player.y };
    }
}
