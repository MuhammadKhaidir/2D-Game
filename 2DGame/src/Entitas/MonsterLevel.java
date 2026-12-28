package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

import Main.GamePanel;

/** Level monster tanpa batas, makin jauh dari rumah makin tinggi. Lv 1 = stat asli. */
public final class MonsterLevel {
    // ---- angka gampang diubah di sini
    public static final int DOMAIN_MAX = 5;                // level acak di domain (bukan berdasar jarak)
    public static final int PIXELS_PER_LEVEL = 1000;         // tiap 1000 px (jarak X + jarak Y) dari rumah, naik 1 level
    public static final int HOME_X = 1100, HOME_Y = 900;    // depan pintu rumah utama
    private static final double HP_PER_LEVEL = 0.01;       // +1% per level
    private static final double DAMAGE_PER_LEVEL = 0.01;   // +1% per level

    private static final double EXP_PER_LEVEL = 0.01;      // +1% per level

    private static final java.util.Random RNG = new java.util.Random();
    private static final Color[] COLORS = { new Color(220, 220, 220), new Color(130, 230, 130),
            new Color(110, 180, 255), new Color(200, 130, 255), new Color(255, 90, 80) };
    private static final Font FONT = new Font("Monospaced", Font.BOLD, 11);

    private MonsterLevel() { }

    /** Dipanggil tiap frame: kasih level ke monster baru / yang baru hidup lagi. */
    public static void tick(GamePanel gp) {
        if (gp.dreadGuardian == null) return;
        for (Entity e : gp.dreadGuardian.enemies()) {
            if (e == null || e instanceof Dummy) continue;
            if (!Item.DreadGuardian.isAlive(e) || e.life <= 0) {
                e.levelDead = true;                              // nanti respawn = level diacak lagi
                continue;
            }
            if (e.monsterLevel == 0 || e.levelDead) {
                if (e.monsterLevel > 0 && e.maxLife == e.levelMaxLife) e.maxLife = e.levelBaseLife;
                if (e.monsterLevel > 0 && e.getExpValue == e.levelExp) e.getExpValue = e.levelBaseExp;
                e.monsterLevel = levelFor(gp, e);
                e.levelDead = false;
                e.levelMaxLife = -1;
                e.levelExp = -1;
            }
            if (e.getExpValue != e.levelExp) {                   // XP ikut naik sesuai level
                e.levelBaseExp = e.getExpValue;
                e.levelExp = (int) Math.round(e.getExpValue * (1 + EXP_PER_LEVEL * (e.monsterLevel - 1)));
                e.getExpValue = e.levelExp;
            }
            if (e.maxLife != e.levelMaxLife) {                   // baru diacak, atau class-nya nge-set ulang HP
                double ratio = e.maxLife > 0 ? Math.min(1.0, e.life / (double) e.maxLife) : 1.0;
                e.levelBaseLife = e.maxLife;
                e.levelMaxLife = (int) Math.round(e.maxLife * (1 + HP_PER_LEVEL * (e.monsterLevel - 1)));
                e.maxLife = e.levelMaxLife;
                e.life = Math.max(1, (int) Math.round(e.maxLife * ratio));
            }
        }
    }

    /** Dunia luar: makin jauh dari rumah makin tinggi. Domain / dungeon (koordinat sendiri): acak. */
    private static int levelFor(GamePanel gp, Entity e) {
        if (gp.gameState == GamePanel.GameState.DOMAIN) return 1 + RNG.nextInt(DOMAIN_MAX);
        int pixels = Math.abs(e.x - HOME_X) + Math.abs(e.y - HOME_Y);
        return 1 + pixels / PIXELS_PER_LEVEL;
    }

    /** Damage pukulan monster sesuai levelnya. attacker tanpa level (null / bukan monster) = apa adanya. */
    public static int scale(Entity attacker, int damage) {
        if (attacker == null || attacker.monsterLevel <= 1) return damage;
        return (int) Math.round(damage * (1 + DAMAGE_PER_LEVEL * (attacker.monsterLevel - 1)));
    }

    /** Tulisan "Lv n" di bawah kaki monster. */
    public static void drawLabels(Graphics2D g2, GamePanel gp) {
        if (gp.dreadGuardian == null) return;
        Font old = g2.getFont();
        g2.setFont(FONT);
        for (Entity e : gp.dreadGuardian.enemies()) {
            if (e == null || e.monsterLevel == 0 || e.solidArea == null || !Item.DreadGuardian.isAlive(e) || e.life <= 0) continue;
            int sx = e.x - gp.player.x + gp.player.screenX + e.solidArea.x + e.solidArea.width / 2;
            int sy = e.y - gp.player.y + gp.player.screenY + e.solidArea.y + e.solidArea.height + 12;
            if (sx < -40 || sy < -20 || sx > gp.screenWidth + 40 || sy > gp.screenHeight + 20) continue;
            String text = "Lv " + e.monsterLevel;
            int tx = sx - g2.getFontMetrics().stringWidth(text) / 2;
            g2.setColor(new Color(0, 0, 0, 180));
            g2.drawString(text, tx + 1, sy + 1);
            g2.setColor(COLORS[Math.min(e.monsterLevel, COLORS.length) - 1]);
            g2.drawString(text, tx, sy);
        }
        g2.setFont(old);
    }
}
