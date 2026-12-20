package Tamed;

import Entitas.Entity;
import Entitas.Juggernaut;
import Entitas.Guardian;
import Entitas.RoyalWizard;
import Entitas.player;
import Main.GamePanel;

public final class MinionTargeting {

    private static final double HERO_PRIORITY_RADIUS_TILES = 5.0;
    private static final double HERO_PRIORITY_MARGIN_TILES = 4.0;

    private MinionTargeting() {}

    /**
     * Kalau pahlawan sudah dekat dengan monster, jangan selalu mengutamakan player
     * hanya karena jaraknya beberapa langkah lebih dekat. Di luar radius prioritas,
     * perilaku target terdekat tetap dipakai seperti sebelumnya.
     */
    public static Entity prioritizeNearbyHero(GamePanel gp, Entity hunter, Entity currentTarget) {
        if (gp == null || hunter == null || !gp.inOutsideWorld()
                || hunter instanceof Juggernaut || hunter instanceof Entitas.Nyx
                || gp.tileSize <= 0) return currentTarget;

        Entity hero = null;
        double heroDistance = gp.tileSize * HERO_PRIORITY_RADIUS_TILES;

        Juggernaut juggernaut = gp.juggernaut;
        if (juggernaut != null && juggernaut != hunter && juggernaut.isAlive()
                && juggernaut.solidArea != null) {
            double d = distance(hunter, juggernaut);
            if (d < heroDistance) {
                heroDistance = d;
                hero = juggernaut;
            }
        }

        Entitas.Nyx nyx = gp.nyx;
        if (nyx != null && nyx != hunter && nyx.isAlive() && nyx.solidArea != null) {
            double d = distance(hunter, nyx);
            if (d < heroDistance) {
                heroDistance = d;
                hero = nyx;
            }
        }

        if (hero == null) return currentTarget;
        if (currentTarget == null || currentTarget.solidArea == null) return hero;

        double currentDistance = distance(hunter, currentTarget);
        double allowedMargin = gp.tileSize * HERO_PRIORITY_MARGIN_TILES;
        return heroDistance <= currentDistance + allowedMargin ? hero : currentTarget;
    }

    public static Entity findNearestTarget(GamePanel gp, Entity hunter) {
        if (gp == null || hunter == null || hunter.solidArea == null) return null;

        Entity nearest = null;
        double bestDistance = Double.MAX_VALUE;

        if (gp.player != null && !gp.player.isDead && gp.player.solidArea != null) {
            nearest = gp.player;
            bestDistance = distance(hunter, nearest);
        }

        // Juggernaut ikut menjadi sasaran supaya monster bisa benar-benar menguji HP dan defense tank-nya.
        if (gp.inOutsideWorld() && gp.juggernaut != null && gp.juggernaut != hunter
                && gp.juggernaut.isAlive() && gp.juggernaut.solidArea != null) {
            double d = distance(hunter, gp.juggernaut);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.juggernaut;
            }
        }

        // Nyx juga bisa menjadi target monster; sistem dodge dan HP ada di class Nyx.
        if (gp.inOutsideWorld() && gp.nyx != null && gp.nyx != hunter
                && gp.nyx.isAlive() && gp.nyx.solidArea != null) {
            double d = distance(hunter, gp.nyx);
            if (d < bestDistance) {
                bestDistance = d;
                nearest = gp.nyx;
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

        return prioritizeNearbyHero(gp, hunter, nearest);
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

    public static void applyDamage(GamePanel gp, Entity target, int damage, Entity attacker) {
        if (target instanceof Guardian) {
            ((Guardian) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof RoyalWizard) {
            ((RoyalWizard) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof player) {
            ((player) target).takeDamageFrom(damage, attacker);
        } else if (target instanceof GolemMinion) {
            ((GolemMinion) target).takeDamage(damage);
        } else if (target instanceof Juggernaut) {
            ((Juggernaut) target).takeDamageFromMonster(damage, attacker);
        } else if (target instanceof Entitas.Nyx) {
            ((Entitas.Nyx) target).takeDamageFromMonster(damage, attacker);
        }
    }
}
