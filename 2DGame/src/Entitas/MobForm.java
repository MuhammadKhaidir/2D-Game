package Entitas;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Dev Mode "Morph": player digambar sebagai hero / monster lain (bos tidak termasuk).
 * Cuma tampilan + animasi. Gerak, serang, HP, dan damage tetap punya player.
 * Arah frame: 0 bawah, 1 atas, 2 kiri, 3 kanan.
 */
public final class MobForm {

    public static final String[] HEROES = { "Pendekar", "Juggernaut", "Nyx", "Hellflame", "Sword Taoist", "Royal Wizard", "Guardian (biru)" };
    public static final String[] MONSTERS = { "Slime", "Goblin", "Orc", "Wolf", "Werewolf", "Skeleton", "Golem", "Golemite",
            "Zombie", "Zombie Berotot", "Mummy", "Zombie Juggernaut", "Mummy Juggernaut", "Skull Juggernaut",
            "Red Skull Juggernaut", "Drowned Soldier", "Wizard", "Guardian (merah)", "Monster Batu" };

    public final String name;
    private final GamePanel gp;
    private BufferedImage[][] idle, walk;
    private final List<BufferedImage[][]> attacks = new ArrayList<>();
    private double tiles = 2;            // lebar frame diam di layar (dalam tile)
    private int footX, footY;            // titik telapak kaki di dalam frame
    private int clock, variant = -1;
    private boolean wasAttacking;

    public MobForm(GamePanel gp, String name) {
        this.gp = gp;
        this.name = name;
        load();
        findFoot(idle[0][0]);
    }

    private void load() {
        switch (name) {
            case "Pendekar":
                idle = sheet("/Aset/Pendekar/idle.png", 192);
                walk = sheet("/Aset/Pendekar/jalan.png", 192);
                for (String a : new String[] { "pukul_kanan", "pukul", "uppercut" })
                    attacks.add(sheet("/Aset/Pendekar/" + a + ".png", 192));
                tiles = 2;
                break;
            case "Juggernaut": {
                JuggernautLook l = JuggernautLook.get();
                idle = l.idleAnim; walk = l.walk; attacks.add(l.punch); attacks.add(l.smash);
                tiles = idle[0][0].getWidth() / (double) gp.tileSize;
                break;
            }
            case "Nyx": {
                NyxLook l = NyxLook.get();
                idle = l.idle; walk = l.walk; attacks.add(l.attack1); attacks.add(l.attack4);
                break;
            }
            case "Hellflame": {
                HellflameLook l = HellflameLook.get();
                idle = l.idle; walk = l.walk; attacks.add(l.attack3); attacks.add(l.attack4);
                break;
            }
            case "Sword Taoist":
                idle = sheet("/Aset/SwordTaoist/idle.png", 64);
                walk = idle; attacks.add(idle);
                break;
            case "Royal Wizard": {
                RoyalWizardLook l = RoyalWizardLook.get();
                idle = new BufferedImage[4][];
                for (int d = 0; d < 4; d++) idle[d] = new BufferedImage[] { l.idle[d] };
                walk = l.walk; attacks.add(l.cast);
                break;
            }
            case "Wizard": {
                WizardLook l = WizardLook.get();
                idle = l.idle; walk = l.walk; attacks.add(l.cast);
                break;
            }
            case "Guardian (biru)": guardian(GuardianLook.get()); break;
            case "Guardian (merah)": guardian(GuardianLook.getHostile()); break;
            case "Slime": {
                new monster(gp);
                monsterSprite s = new monsterSprite(gp);
                String[] dirs = { "down", "up", "left", "right" };
                idle = new BufferedImage[4][]; walk = new BufferedImage[4][];
                BufferedImage[][] atk = new BufferedImage[4][];
                for (int d = 0; d < 4; d++) {
                    String dir = dirs[d];
                    idle[d] = collect(i -> s.getIdle(dir, i));
                    walk[d] = collect(i -> s.getWalk(dir, i));
                    atk[d] = collect(i -> s.getAttack(dir, i));
                }
                attacks.add(atk);
                tiles = 1.5;
                break;
            }
            case "Goblin": {
                GoblinSprite s = GoblinSprite.get();
                idle = new BufferedImage[4][]; walk = new BufferedImage[4][];
                BufferedImage[][] atk = new BufferedImage[4][];
                for (int d = 0; d < 4; d++) {
                    int src = new int[] { GoblinSprite.DOWN, GoblinSprite.UP, GoblinSprite.LEFT, GoblinSprite.RIGHT }[d];
                    idle[d] = new BufferedImage[] { s.idle[src] };
                    walk[d] = s.walk[src]; atk[d] = s.attack[src];
                }
                attacks.add(atk);
                tiles = 2 * GoblinSprite.SCALE;
                break;
            }
            case "Wolf": {
                new Wolf(gp);                       // muat sprite dengan skala asli game
                WolfSprite s = WolfSprite.get(1);
                int[] map = { WolfSprite.DOWN, WolfSprite.UP, WolfSprite.LEFT, WolfSprite.RIGHT };
                idle = reorder(s.idle, map); walk = reorder(s.walk, map); attacks.add(reorder(s.attack, map));
                tiles = idle[0][0].getWidth() / (double) gp.tileSize;
                break;
            }
            case "Werewolf": {
                new Werewolf(gp);
                WerewolfSprite s = WerewolfSprite.get(1);
                int[] map = { WerewolfSprite.DOWN, WerewolfSprite.UP, WerewolfSprite.LEFT, WerewolfSprite.RIGHT };
                idle = reorder(s.idle, map); walk = reorder(s.walk, map);
                attacks.add(reorder(s.attack3, map)); attacks.add(reorder(s.attack4, map));
                tiles = idle[0][0].getWidth() / (double) gp.tileSize;
                break;
            }
            case "Orc": {
                OrcSprite s = new OrcSprite(gp);
                idle = new BufferedImage[4][]; walk = new BufferedImage[4][];
                BufferedImage[][] atk = new BufferedImage[4][];
                for (int d = 0; d < 4; d++) {       // ogre cuma punya satu arah
                    idle[d] = s.idle; walk[d] = s.walkDown; atk[d] = s.attack;
                }
                attacks.add(atk);
                tiles = 3;
                break;
            }
            case "Skeleton":
                Skeleton.preloadImages();
                idle = new BufferedImage[][] { Skeleton.S_idleFront, Skeleton.S_idleBack, Skeleton.S_idleLeft, Skeleton.S_idleRight };
                walk = new BufferedImage[][] { Skeleton.S_walkFront, Skeleton.S_walkBack, Skeleton.S_walkLeft, Skeleton.S_walkRight };
                attacks.add(armed(new BufferedImage[][] { Skeleton.S_swing1Front, Skeleton.S_swing1Back, Skeleton.S_swing1Left, Skeleton.S_swing1Right },
                        new BufferedImage[][] { Skeleton.S_wp1Front, Skeleton.S_wp1Back, Skeleton.S_wp1Left, Skeleton.S_wp1Right }));
                break;
            case "Golem":
                new Golem(gp);                      // isi cache gambar statis
                idle = new BufferedImage[][] { Golem.S_idleFront, Golem.S_idleBack, Golem.S_idleLeft, Golem.S_idleRight };
                walk = new BufferedImage[][] { Golem.S_walkFront, Golem.S_walkBack, Golem.S_walkLeft, Golem.S_walkRight };
                attacks.add(new BufferedImage[][] { Golem.S_attackFront, Golem.S_attackBack, Golem.S_attackLeft, Golem.S_attackRight });
                attacks.add(new BufferedImage[][] { Golem.S_smashFront, Golem.S_smashBack, Golem.S_smashLeft, Golem.S_smashRight });
                tiles = 3;
                break;
            case "Golemite": {
                walk = new BufferedImage[4][]; idle = new BufferedImage[4][];
                BufferedImage[][] atk = new BufferedImage[4][];
                for (int d = 0; d < 4; d++) {
                    int dir = d;
                    walk[d] = new BufferedImage[6];
                    for (int i = 0; i < 6; i++) walk[d][i] = Golemite.walkFrame(dir, i);
                    idle[d] = new BufferedImage[] { walk[d][0] };
                    atk[d] = new BufferedImage[4];
                    for (int i = 0; i < 4; i++) atk[d][i] = Golemite.punchFrame(dir, i);
                }
                attacks.add(atk);
                break;
            }
            case "Zombie": zombie("zombie"); break;
            case "Zombie Berotot": zombie("zombie_berotot"); break;
            case "Mummy": zombie("mummy"); break;
            case "Zombie Juggernaut": juggernaut("ZombieJuggernaut"); break;
            case "Mummy Juggernaut": juggernaut("MummyJuggernaut"); break;
            case "Skull Juggernaut": juggernaut("SkullJuggernaut"); break;
            case "Red Skull Juggernaut": juggernaut("SkullJuggernautRed"); break;
            case "Drowned Soldier": {
                BufferedImage s = read("/Aset/DrownedSoldier/drowned_soldier_sheet.png");
                idle = cells(s, 64, 0, 0, 1);       // baris = animasi * 4 + arah
                walk = cells(s, 64, 4, 0, 6);
                attacks.add(cells(s, 64, 8, 0, 4));
                break;
            }
            case "Monster Batu": {
                BufferedImage s = read("/Aset/Sticklooter_carrot_idle3.png");
                idle = new BufferedImage[][] { { s }, { s }, { s }, { s } };
                walk = idle; attacks.add(idle);
                tiles = 1;
                break;
            }
            default: throw new IllegalArgumentException("Wujud tidak dikenal: " + name);
        }
    }

    private void guardian(GuardianLook l) {
        idle = l.idle; walk = l.walk;
        for (int s = 0; s < 2; s++) {
            BufferedImage[][] a = new BufferedImage[4][4];
            for (int d = 0; d < 4; d++)
                for (int f = 0; f < 4; f++) {       // badan + pedang digabung
                    BufferedImage b = l.attack[d][s][f];
                    BufferedImage out = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = out.createGraphics();
                    g.drawImage(b, 0, 0, null);
                    if (l.swordFx[d][s][f] != null) g.drawImage(l.swordFx[d][s][f], 0, 0, b.getWidth(), b.getHeight(), null);
                    g.dispose();
                    a[d][f] = out;
                }
            attacks.add(a);
        }
    }

    /** Tempel gambar senjata di atas badan (ukurannya mengikuti badan). */
    private static BufferedImage[][] armed(BufferedImage[][] body, BufferedImage[][] weapon) {
        BufferedImage[][] out = new BufferedImage[4][body[0].length];
        for (int d = 0; d < 4; d++)
            for (int f = 0; f < body[d].length; f++) {
                int w = body[d][f].getWidth(), h = body[d][f].getHeight();
                out[d][f] = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = out[d][f].createGraphics();
                g.drawImage(body[d][f], 0, 0, null);
                g.drawImage(weapon[d][f], 0, 0, w, h, null);
                g.dispose();
            }
        return out;
    }

    private void zombie(String file) {
        BufferedImage s = read("/Aset/" + file + "_sheet.png");
        walk = cells(s, 64, 0, 0, 6);
        idle = cells(s, 64, 0, 0, 1);
        attacks.add(cells(s, 64, 0, 6, 4));
        attacks.add(cells(s, 64, 0, 10, 4));
    }

    private void juggernaut(String folder) {
        walk = sheet("/Aset/" + folder + "/walk.png", 192);
        idle = new BufferedImage[4][];
        for (int d = 0; d < 4; d++) idle[d] = new BufferedImage[] { walk[d][0] };
        attacks.add(sheet("/Aset/" + folder + "/attack.png", 192));
        tiles = 192.0 / gp.tileSize;
    }

    private static BufferedImage read(String path) {
        try {
            return ImageIO.read(MobForm.class.getResourceAsStream(path));
        } catch (Exception e) {
            throw new IllegalStateException("Sprite gagal dimuat: " + path, e);
        }
    }

    private static BufferedImage[][] sheet(String path, int cell) {
        BufferedImage s = read(path);
        return cells(s, cell, 0, 0, s.getWidth() / cell);
    }

    private static BufferedImage[][] cells(BufferedImage s, int cell, int row, int col, int n) {
        BufferedImage[][] out = new BufferedImage[4][n];
        for (int d = 0; d < 4; d++)
            for (int f = 0; f < n; f++) out[d][f] = s.getSubimage((col + f) * cell, (row + d) * cell, cell, cell);
        return out;
    }

    private static BufferedImage[][] reorder(BufferedImage[][] src, int[] map) {
        return new BufferedImage[][] { src[map[0]], src[map[1]], src[map[2]], src[map[3]] };
    }

    private static BufferedImage[] collect(IntFunction<BufferedImage> get) {
        List<BufferedImage> out = new ArrayList<>();
        try {
            for (int i = 0; i < 16; i++) {
                BufferedImage img = get.apply(i);
                if (img == null) break;
                out.add(img);
            }
        } catch (IndexOutOfBoundsException end) {
            // habis frame
        }
        return out.toArray(new BufferedImage[0]);
    }

    /** Telapak kaki = baris paling bawah yang berisi pada frame diam hadap depan. */
    private void findFoot(BufferedImage img) {
        footX = img.getWidth() / 2;
        footY = img.getHeight();
        for (int y = img.getHeight() - 1; y >= 0; y--)
            for (int x = 0; x < img.getWidth(); x++)
                if ((img.getRGB(x, y) >>> 24) > 200) { footY = y + 1; return; }
    }

    void draw(Graphics2D g2, player p) {
        clock++;
        int d = "up".equals(p.direction) ? 1 : "left".equals(p.direction) ? 2 : "right".equals(p.direction) ? 3 : 0;
        boolean attacking = p.attackState != player.AttackState.NONE;
        if (attacking && !wasAttacking) variant = (variant + 1) % attacks.size();
        wasAttacking = attacking;

        BufferedImage img;
        if (attacking) {
            BufferedImage[] f = attacks.get(variant)[d];
            img = f[Math.min(f.length - 1, p.attackTotalTimer * f.length / 20)];
        } else {
            BufferedImage[] f = p.isMoving ? walk[d] : idle[d];
            // sheet rapat (Skull Juggernaut): satu putaran jalan tetap selama versi 6 frame
            img = p.isMoving && f.length > 8 ? f[clock * f.length / 42 % f.length]
                    : f[(clock / (p.isMoving ? 7 : 18)) % f.length];
        }
        if (img == null) return;

        double scale = tiles * gp.tileSize / idle[0][0].getWidth();
        int fx = p.screenX + gp.tileSize / 2;
        int fy = p.screenY + gp.tileSize - 4;
        Gfx.Fx.sprite(g2, img, (int) Math.round(fx - footX * scale), (int) Math.round(fy - footY * scale),
                (int) Math.round(idle[0][0].getWidth() * scale), (int) Math.round(idle[0][0].getHeight() * scale));   // ukuran frame beda2 dipaskan ke kotak yang sama, kayak di game
    }
}
