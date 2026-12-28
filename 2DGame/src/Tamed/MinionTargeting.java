package Tamed;

import Entitas.Entity;
import Entitas.Juggernaut;
import Entitas.Hellflame;
import Entitas.Guardian;
import Entitas.RoyalWizard;
import Entitas.Pendekar;
import Entitas.player;
import Main.GamePanel;

public final class MinionTargeting {

    private MinionTargeting() {}

    /**
     * Pahlawan (Juggernaut / Nyx) boleh jadi sasaran monster kalau dia hidup dan satu dunia dengan player: di dunia luar,
     * atau ikut player masuk dungeon / domain (HeroEscort). Pahlawan yang nunggu di pos dunia luar nggak ikut, jadi
     * koordinatnya nggak dibandingkan dengan koordinat domain.
     */
    public static boolean heroTargetable(GamePanel gp, Entity hero) {
        if (gp == null || hero == null || hero.solidArea == null) return false;
        if (hero instanceof Pendekar) return ((Pendekar) hero).isAlive() && gp.inOutsideWorld();
        boolean alive = hero instanceof Juggernaut ? ((Juggernaut) hero).isAlive()
                : hero instanceof Entitas.Nyx ? ((Entitas.Nyx) hero).isAlive()
                : hero instanceof Entitas.SwordTaoist ? ((Entitas.SwordTaoist) hero).isAlive()
                : hero instanceof Entitas.Elf ? ((Entitas.Elf) hero).isAlive()
                : hero instanceof Entitas.KnifeThrower ? ((Entitas.KnifeThrower) hero).isAlive()
                : hero instanceof Hellflame && ((Hellflame) hero).isAlive();
        if (!alive) return false;
        return gp.inOutsideWorld() || (gp.heroEscort != null && gp.heroEscort.isEscorted(hero));
    }

    /** Monster yang kena Teriakan Tantangan cuma mengincar Juggernaut. */
    public static boolean taunted(GamePanel gp, Entity hunter) {
        return gp.juggernaut != null && gp.juggernaut.isTaunting(hunter) && heroTargetable(gp, gp.juggernaut);
    }

    /** Hero hanya boleh jadi prioritas kalau sudah berada dalam radius aggro mob. */
    public static Entity prioritizeNearbyHero(GamePanel gp, Entity hunter, Entity currentTarget) {
        return prioritizeNearbyHero(gp, hunter, currentTarget, 0.0);
    }

    public static Entity prioritizeNearbyHero(GamePanel gp, Entity hunter,
                                               Entity currentTarget, double aggroRange) {
        if (gp == null || hunter == null
                || hunter instanceof Juggernaut || hunter instanceof Entitas.Nyx || hunter instanceof Hellflame || hunter instanceof Entitas.SwordTaoist || hunter instanceof Entitas.Elf || hunter instanceof Entitas.KnifeThrower || hunter instanceof Pendekar
                || gp.tileSize <= 0 || aggroRange <= 0) return currentTarget;

        Entity hero = null;
        double heroDistance = aggroRange;

        Juggernaut juggernaut = gp.juggernaut;
        if (juggernaut != null && juggernaut != hunter && heroTargetable(gp, juggernaut)) {
            double d = distance(hunter, juggernaut);
            if (d < heroDistance) {
                heroDistance = d;
                hero = juggernaut;
            }
        }

        Entitas.Nyx nyx = gp.nyx;
        if (nyx != null && nyx != hunter && heroTargetable(gp, nyx)) {
            double d = distance(hunter, nyx);
            if (d < heroDistance) {
                heroDistance = d;
                hero = nyx;
            }
        }

        Hellflame hellflame = gp.hellflame;
        if (hellflame != null && hellflame != hunter && heroTargetable(gp, hellflame)) {
            double d = distance(hunter, hellflame);
            if (d < heroDistance) {
                heroDistance = d;
                hero = hellflame;
            }
        }

        if (gp.swordTaoist != hunter && heroTargetable(gp, gp.swordTaoist)) {
            double d = distance(hunter, gp.swordTaoist);
            if (d < heroDistance) { heroDistance = d; hero = gp.swordTaoist; }
        }
        if (gp.elf != hunter && heroTargetable(gp, gp.elf)) {
            double d = distance(hunter, gp.elf);
            if (d < heroDistance) { heroDistance = d; hero = gp.elf; }
        }
        if (gp.knifeThrower != hunter && heroTargetable(gp, gp.knifeThrower)) {
            double d = distance(hunter, gp.knifeThrower);
            if (d < heroDistance) { heroDistance = d; hero = gp.knifeThrower; }
        }

        Pendekar pendekar = gp.pendekar;
        if (pendekar != hunter && heroTargetable(gp, pendekar)) {
            double d = distance(hunter, pendekar);
            if (d < heroDistance) {
                heroDistance = d;
                hero = pendekar;
            }
        }

        return hero == null ? currentTarget : hero;
    }

    public static Entity findNearestTarget(GamePanel gp, Entity hunter) {
        return findNearestTarget(gp, hunter, 0.0);
    }

    public static Entity findNearestTarget(GamePanel gp, Entity hunter, double heroAggroRange) {
        if (gp == null || hunter == null || hunter.solidArea == null) return null;
        if (taunted(gp, hunter)) return gp.juggernaut;

        Entity nearest = null;
        double bestDistance = Double.MAX_VALUE;

        if (gp.player != null && !gp.player.isDead && gp.player.solidArea != null) {
            nearest = gp.player;
            bestDistance = distance(hunter, nearest);
        }

        // Juggernaut ikut menjadi sasaran supaya monster bisa benar-benar menguji HP dan defense tank-nya.
        if (gp.juggernaut != null && gp.juggernaut != hunter && heroTargetable(gp, gp.juggernaut)) {
            double d = distance(hunter, gp.juggernaut);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.juggernaut;
            }
        }

        // Nyx juga bisa menjadi target monster; sistem dodge dan HP ada di class Nyx.
        if (gp.nyx != null && gp.nyx != hunter && heroTargetable(gp, gp.nyx)) {
            double d = distance(hunter, gp.nyx);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.nyx;
            }
        }

        if (gp.hellflame != null && gp.hellflame != hunter && heroTargetable(gp, gp.hellflame)) {
            double d = distance(hunter, gp.hellflame);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.hellflame;
            }
        }
        if (gp.swordTaoist != null && gp.swordTaoist != hunter && heroTargetable(gp, gp.swordTaoist)) {
            double d = distance(hunter, gp.swordTaoist);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.swordTaoist;
            }
        }
        if (gp.elf != null && gp.elf != hunter && heroTargetable(gp, gp.elf)) {
            double d = distance(hunter, gp.elf);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.elf;
            }
        }
        if (gp.knifeThrower != null && gp.knifeThrower != hunter && heroTargetable(gp, gp.knifeThrower)) {
            double d = distance(hunter, gp.knifeThrower);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.knifeThrower;
            }
        }

        if (gp.pendekar != hunter && heroTargetable(gp, gp.pendekar)) {
            double d = distance(hunter, gp.pendekar);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.pendekar;
            }
        }

        if (gp.guardians != null) {
            // Guardian yang sedang diserang monster itu memprioritaskan monster penyerangnya.
            for (Guardian guardian : gp.guardians) {
                if (guardian != null && guardian.isTargeting(hunter)) return guardian;
            }
            for (Guardian guardian : gp.guardians) {
                // Guardian merah (tentara musuh) musuh player, bukan target monster
                if (guardian == null || guardian == hunter || guardian.isHostile() || guardian.isDead || guardian.life <= 0) continue;
                double d = distance(hunter, guardian);
                if (d < bestDistance) {
                    bestDistance = d;
                    nearest = guardian;
                }
            }
        }

        // Royal Wizard (penyihir baik istana): sama kayak Guardian biru, target monster. Yang lagi dia incar membalas dia.
        RoyalWizard royal = gp.royalWizard;
        if (royal != null && royal != hunter && royal.isAlive() && royal.solidArea != null && gp.inOutsideWorld()) {
            if (royal.isTargeting(hunter)) return royal;
            double d = distance(hunter, royal);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = royal;
            }
        }

        if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
            for (Entity pawn : gp.deathTotemManager.getMinions()) {
                if (!(pawn instanceof GolemMinion) || pawn == hunter || pawn.solidArea == null) continue;
                GolemMinion golem = (GolemMinion) pawn;
                if (!golem.isAlive() || golem.life <= 0) continue;

                double d = distance(hunter, golem);
                if (d < bestDistance) {
                    bestDistance = d;
                    nearest = golem;
                }
            }
        }

        return prioritizeNearbyHero(gp, hunter, nearest, heroAggroRange);
    }

    public static int centerX(Entity e) {
        return e.x + e.solidArea.x + e.solidArea.width / 2;
    }

    public static int centerY(Entity e) {
        return e.y + e.solidArea.y + e.solidArea.height / 2;
    }

    public static double distance(Entity a, Entity b) {
        return Math.hypot(centerX(a) - centerX(b), centerY(a) - centerY(b));
    }

    /** Penyerang yang damage-nya sedang diterapkan (dibaca Rib Ring milik pahlawan). */
    public static Entity lastAttacker;

    public static void applyDamage(GamePanel gp, Entity target, int damage, Entity attacker) {
        lastAttacker = attacker;
        try {
            deliver(gp, target, damage, attacker);
        } finally {
            lastAttacker = null;
        }
    }

    private static void deliver(GamePanel gp, Entity target, int damage, Entity attacker) {
        if (!(target instanceof player)) damage = Entitas.MonsterLevel.scale(attacker, damage); // player di-scale di takeDamageFrom
        if (target instanceof Guardian) {
            ((Guardian) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof RoyalWizard) {
            ((RoyalWizard) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof Pendekar) {
            ((Pendekar) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof player) {
            ((player) target).takeDamageFrom(damage, attacker);
        } else if (target instanceof GolemMinion) {
            ((GolemMinion) target).takeDamage(damage);
        } else if (target instanceof Juggernaut) {
            ((Juggernaut) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof Entitas.Nyx) {
            ((Entitas.Nyx) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof Hellflame) {
            ((Hellflame) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof Entitas.Elf) {
            ((Entitas.Elf) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof Entitas.KnifeThrower) {
            ((Entitas.KnifeThrower) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof Entitas.SwordTaoist) {
            ((Entitas.SwordTaoist) target).takeDamageFromMonster(damage, attacker);
        }
    }
}
