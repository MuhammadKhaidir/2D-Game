package Entitas;

import Gfx.SlashFx;

/** Memunculkan efek tebasan sesuai jenis monsternya, mengarah ke sasaran. */
final class MonsterSlash {

    private MonsterSlash() {}

    static void spawn(Entity src, Entity target) {
        if (target == null) return;
        SlashFx.Style st;
        if (src instanceof Troll || src instanceof ZombieJuggernaut || src instanceof TombSkullJuggernaut) st = SlashFx.Style.DOOM;
        else if (src instanceof SkeletonKing) st = SlashFx.Style.SOUL;
        else if (src instanceof Skeleton) st = SlashFx.Style.BONE;
        else if (src instanceof Zombie) st = SlashFx.Style.ROT;
        else if (src instanceof Goblin) st = SlashFx.Style.STEEL;
        else if (src instanceof Orc) st = SlashFx.Style.BLOOD;
        else st = SlashFx.Style.CLAW;                                        // werewolf, wolf
        double cx = center(src, true), cy = center(src, false);
        SlashFx.spawn(st, cx, cy, center(target, true) - cx, center(target, false) - cy);
    }

    private static double center(Entity e, boolean horizontal) {
        if (e.solidArea == null) return (horizontal ? e.x : e.y) + 24;
        return horizontal ? e.x + e.solidArea.x + e.solidArea.width / 2.0 : e.y + e.solidArea.y + e.solidArea.height / 2.0;
    }
}
