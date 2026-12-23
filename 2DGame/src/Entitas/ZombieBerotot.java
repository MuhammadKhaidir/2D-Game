package Entitas;

import Main.GamePanel;

/**
 * Zombie berotot: tier di atas Zombie (tanpa baju, badan berotot, ukuran sama). Perilaku & animasi sama persis.
 * Stat dari Zombie biasa: HP 3x (1200), damage 2x (30), exp 3x (90). Sprite dari tools/generate_zombie_berotot.py.
 */
public class ZombieBerotot extends Zombie {

    public ZombieBerotot(GamePanel gp) {
        super(gp, "zombie berotot", "/Aset/zombie_berotot_sheet.png", 2.0);
        maxLife = life = maxLife * 3;
        attackDamage *= 2;
        getExpValue *= 3;
    }
}
