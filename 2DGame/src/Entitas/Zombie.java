package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;
import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Zombie: muncul rame-rame pas malam (18:00-05:59) di sekitar player, hilang pas siang.
 * Cuma bisa jalan. Animasinya dari frame player (tools/generate_zombie.py): jalan, serang ke-3 / ke-4, mati.
 * Statnya sama dengan Skeleton: HP 400, damage 15 (2 tebasan), speed 1.5, exp 30, koin bawaan Entity.
 */
public class Zombie extends Entity {

    private enum State { ABSENT, WALK, ATTACK, DYING }

    private static final int CELL = 64, WALK = 0, ATK3 = 6, ATK4 = 10, DEAD = 14, COLS = 17;
    private static final int WALK_TICKS = 9, ATTACK_TICKS = 6, DEAD_TICKS = 8, ATTACK_PAUSE = 60;
    private static final int LIE_TICKS = 80, FADE_TICKS = 40;
    private static final int SPAWN_MIN = 500, SPAWN_MAX = 900, TOO_FAR = 1600, CHASE_RADIUS = 600, REACH = 50;
    private static final int HIT_FRAME = 2, RESPAWN_DELAY = 30 * 60, REGEN_AFTER = 600;

    private final BufferedImage[][] frames;   // [arah: down, up, left, right][kolom]
    private final double drawTiles;           // ukuran gambar dalam tile
    private final Random rand = new Random();

    private State state = State.ABSENT;
    private int timer = 0, tick = 0, frame = 0, variant = ATK3;
    private int spawnDelay = -1, fade = 0, pause = 0, wanderTimer = 0;
    private int noDamageTimer = 0, respawnWait = 0;
    protected int attackDamage = 15;
    private int waveMinute = 0;          // menit game setelah 18:00 baru boleh muncul, biar gerombolannya datang bertahap
    private double accX = 0, accY = 0, wanderX = 0, wanderY = 0;

    public Zombie(GamePanel gp) {
        this(gp, "zombie", "/Aset/zombie_sheet.png", 2.0);
    }

    protected Zombie(GamePanel gp, String name, String sheet, double drawTiles) {
        super(gp);
        this.name = name;
        this.drawTiles = drawTiles;
        showName = false;
        maxLife = life = 400;
        getExpValue = 30;                            // coinDrop sengaja gak diisi, sama kayak Skeleton
        speed = 1.5;
        direction = "down";
        solidArea = new Rectangle(8, 16, 32, 32);   // sama dengan player
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
        frames = loadFrames(sheet);
        isDead = true;                              // belum muncul: gak bisa dipukul / ditarget
    }

    private static final java.util.Map<String, BufferedImage[][]> CACHE = new java.util.HashMap<>();

    private static synchronized BufferedImage[][] loadFrames(String path) {
        return CACHE.computeIfAbsent(path, p -> {
            BufferedImage[][] f = new BufferedImage[4][COLS];
            try (java.io.InputStream in = Zombie.class.getResourceAsStream(p)) {
                BufferedImage sheet = ImageIO.read(in);
                for (int r = 0; r < 4; r++)
                    for (int c = 0; c < COLS; c++) f[r][c] = sheet.getSubimage(c * CELL, r * CELL, CELL, CELL);
            } catch (Exception e) {
                System.err.println("[Zombie] Gagal load " + p + ": " + e);
            }
            return f;
        });
    }

    /** Kapan boleh ada di dunia. Zombie: cuma malam, dan gilirannya sudah tiba. */
    protected boolean canAppear() {
        return isNight() && Math.floorMod(gp.world.hour * 60 + gp.world.minute - 18 * 60, 1440) >= waveMinute;
    }

    public void setWaveMinute(int minutesAfterDusk) { waveMinute = minutesAfterDusk; }

    /** true = kalau jauh dari player diam di tempat (gak hilang). */
    protected boolean staysWhenFar() { return false; }

    private boolean isNight() {
        int h = gp.world.hour;
        return h >= 18 || h < 6;
    }

    @Override
    public void update() {
        if (state == State.DYING) {
            if (++timer >= DEAD_TICKS * 3 + LIE_TICKS + FADE_TICKS) vanish();
            return;
        }
        if (state == State.ABSENT) {
            if (respawnWait > 0) { respawnWait--; return; }
            if (!canAppear()) { spawnDelay = -1; return; }
            if (spawnDelay < 0) spawnDelay = rand.nextInt(400);      // 0-10 detik, biar gak barengan
            if (spawnDelay > 0) { spawnDelay--; return; }
            trySpawn();
            return;
        }

        int dx = gp.player.x - x, dy = gp.player.y - y;
        double dist = Math.hypot(dx, dy);
        if (dist > TOO_FAR) {
            if (!staysWhenFar()) vanish();
            return;
        }
        // collision area jauh baru kemuat pas player dekat: kalau ternyata nyangkut, pindah tempat
        if (staysWhenFar() && dist > 900 && blocked(x, y)) { vanish(); return; }

        if (fade < FADE_TICKS && canAppear()) fade++;
        if (!canAppear() && --fade <= 0) { vanish(); return; }

        if (pause > 0) pause--;
        // regen kayak Skeleton: 10 detik gak kena pukul, +1 HP tiap 5 tick
        if (life < maxLife && ++noDamageTimer >= REGEN_AFTER && noDamageTimer % 5 == 0) life++;

        // sasaran: siapa aja yang baik dan paling dekat (player, pahlawan, Guardian, Royal Wizard, minion golem)
        Entity target = Tamed.MinionTargeting.findNearestTarget(gp, this);
        if (target != null) {
            dx = Tamed.MinionTargeting.centerX(target) - Tamed.MinionTargeting.centerX(this);
            dy = Tamed.MinionTargeting.centerY(target) - Tamed.MinionTargeting.centerY(this);
            dist = Math.hypot(dx, dy);
        }
        // warga yang telat pulang ikut jadi mangsa kalau lebih dekat
        Townsfolk prey = Townsfolk.nearestPrey(gp, x + solidArea.x + solidArea.width / 2,
                y + solidArea.y + solidArea.height / 2, target != null ? Math.min(dist, CHASE_RADIUS) : CHASE_RADIUS);
        if (prey != null) {
            target = null;
            dx = prey.centerX() - (x + solidArea.x + solidArea.width / 2);
            dy = prey.centerY() - (y + solidArea.y + solidArea.height / 2);
            dist = Math.hypot(dx, dy);
        }

        if (state == State.ATTACK) {
            if (++tick >= ATTACK_TICKS) {
                tick = 0;
                frame++;
                if (frame == HIT_FRAME && dist <= REACH + 8)
                    Gfx.SlashFx.spawn(Gfx.SlashFx.Style.ROT, x + solidArea.x + solidArea.width / 2.0, y + solidArea.y + solidArea.height / 2.0, dx, dy);
                if (frame == HIT_FRAME && target != null && dist <= REACH + 8)
                    Tamed.MinionTargeting.applyDamage(gp, target, attackDamage, this);
                if (frame == HIT_FRAME && prey != null && dist <= REACH + 8) prey.hurt(attackDamage);
                if (frame >= 4) {
                    frame = 0;
                    if (variant == ATK3) variant = ATK4;          // tebasan kedua
                    else { state = State.WALK; pause = ATTACK_PAUSE; }
                }
            }
            return;
        }

        boolean chasing = (target != null || prey != null) && dist < CHASE_RADIUS;
        if (chasing && dist <= REACH) {
            face(dx, dy);
            frame = 0;
            if (pause == 0) {
                state = State.ATTACK;
                tick = 0;
                variant = ATK3;
            }
            return;
        }

        double mx, my;
        if (chasing) {
            mx = dx / dist * speed;
            my = dy / dist * speed;
        } else {
            if (--wanderTimer <= 0) {
                wanderTimer = 60 + rand.nextInt(120);
                double a = rand.nextDouble() * Math.PI * 2;
                wanderX = Math.cos(a) * 0.6;
                wanderY = Math.sin(a) * 0.6;
            }
            mx = wanderX;
            my = wanderY;
        }

        accX += mx;
        accY += my;
        int stepX = (int) accX, stepY = (int) accY;
        accX -= stepX;
        accY -= stepY;
        boolean moved = false;
        if (stepX != 0 && !blocked(x + stepX, y)) { x += stepX; moved = true; }
        if (stepY != 0 && !blocked(x, y + stepY)) { y += stepY; moved = true; }

        if (moved) {
            face(mx, my);
            if (++tick >= WALK_TICKS) { tick = 0; frame = (frame + 1) % 6; }
        } else if (!chasing && (stepX != 0 || stepY != 0)) {
            wanderTimer = 0;
        }
    }

    private void face(double dx, double dy) {
        if (Math.abs(dx) > Math.abs(dy)) direction = dx > 0 ? "right" : "left";
        else direction = dy > 0 ? "down" : "up";
    }

    protected void trySpawn() {
        double a = rand.nextDouble() * Math.PI * 2;
        int d = SPAWN_MIN + rand.nextInt(SPAWN_MAX - SPAWN_MIN);
        int nx = gp.player.x + (int) (Math.cos(a) * d);
        int ny = gp.player.y + (int) (Math.sin(a) * d);
        if (nx < 0 || ny < 0 || blocked(nx, ny)) return;      // coba lagi tick berikutnya
        appearAt(nx, ny);
    }

    protected void appearAt(int nx, int ny) {
        x = nx;
        y = ny;
        life = maxLife;
        noDamageTimer = 0;
        isDead = false;
        state = State.WALK;
        fade = frame = tick = pause = wanderTimer = 0;
        spawnDelay = -1;
    }

    protected boolean blocked(int nx, int ny) {
        Rectangle box = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        for (Rectangle r : gp.objCol.objects.near(box)) if (box.intersects(r)) return true;
        if (box.intersects(new Rectangle(gp.player.x + gp.player.solidArea.x, gp.player.y + gp.player.solidArea.y,
                gp.player.solidArea.width, gp.player.solidArea.height))) return true;
        for (Entity m : gp.monsters) {
            if (m == null || m == this || m.isDead || m.solidArea == null) continue;
            // sesama zombie boleh agak numpuk, biar gerombolannya gak macet
            int pad = m instanceof Zombie ? 10 : 0;
            if (box.intersects(new Rectangle(m.x + m.solidArea.x + pad, m.y + m.solidArea.y + pad,
                    m.solidArea.width - pad * 2, m.solidArea.height - pad * 2))) return true;
        }
        return false;
    }

    @Override
    public void takeDamage(int dmg, player attacker) {
        if (isDead) return;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);
        life -= dmg;
        noDamageTimer = 0;
        if (life > 0) return;
        life = 0;
        isDead = true;
        state = State.DYING;
        timer = 0;
        respawnWait = RESPAWN_DELAY;
        gp.player.killMonster(this);                 // exp, koin, potion
    }

    /** Ditebas warga: tanpa exp / koin buat player. */
    public void hurtByVillager(int dmg) {
        if (isDead) return;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);
        life -= dmg;
        noDamageTimer = 0;
        if (life > 0) return;
        life = 0;
        isDead = true;
        state = State.DYING;
        timer = 0;
        respawnWait = RESPAWN_DELAY;
    }

    private void vanish() {
        state = State.ABSENT;
        isDead = true;
        spawnDelay = -1;
    }

    @Override
    public void draw(Graphics2D g2) {
        if (state == State.ABSENT) return;
        int size = (int) Math.round(gp.tileSize * drawTiles);
        // telapak kaki (baris 44 dari 64) tetap di titik yang sama berapa pun ukurannya
        int footY = y - gp.player.y + gp.player.screenY - gp.tileSize / 3 + 44 * gp.tileSize * 2 / CELL;
        int sx = x - gp.player.x + gp.player.screenX + gp.tileSize / 2 - size / 2;
        int sy = footY - 44 * size / CELL;
        if (sx + size < gp.viewMinX() - 50 || sy + size < gp.viewMinY() - 50
                || sx > gp.viewMaxX() + 50 || sy > gp.viewMaxY() + 50) return;

        int col;
        float alpha;
        if (state == State.DYING) {
            col = DEAD + Math.min(2, timer / DEAD_TICKS);
            alpha = Math.min(1f, (DEAD_TICKS * 3 + LIE_TICKS + FADE_TICKS - timer) / (float) FADE_TICKS);
        } else {
            col = state == State.ATTACK ? variant + frame : WALK + frame;
            alpha = fade / (float) FADE_TICKS;
        }
        int row = "up".equals(direction) ? 1 : "left".equals(direction) ? 2 : "right".equals(direction) ? 3 : 0;
        if (frames[row][col] == null) return;

        // Bayangan kontak tetap ada di LOW; Fx.sprite menambahkan siluet arah cahaya di MEDIUM/ULTRA.
        drawGroundShadow(g2, sx + size / 2, footY, size, alpha);

        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
        Gfx.Fx.sprite(g2, frames[row][col], sx, sy, size, size);
        g2.setComposite(old);

        if (state != State.DYING && life < maxLife) {     // bar HP
            int bx = sx + size / 2 - 20;
            g2.setColor(java.awt.Color.DARK_GRAY);
            g2.fillRect(bx, sy - 8, 40, 5);
            g2.setColor(new java.awt.Color(200, 50, 50));
            g2.fillRect(bx, sy - 8, 40 * life / maxLife, 5);
        }
    }

    /** Oval bayangan dasar yang dipakai juga Zombie Juggernaut; ukurannya mengikuti sprite. */
    static void drawGroundShadow(Graphics2D g2, int centerX, int footY, int spriteWidth, float alpha) {
        float a = Math.max(0f, Math.min(1f, alpha));
        if (a < 0.03f) return;

        int shadowWidth = Math.max(18, Math.round(spriteWidth * 0.62f));
        int shadowHeight = Math.max(6, Math.round(spriteWidth * 0.22f));
        Color oldColor = g2.getColor();
        g2.setColor(new Color(0, 0, 0, Math.round(90f * a)));
        Gfx.Fx.oval(g2, centerX - shadowWidth / 2, footY - shadowHeight / 2 + 2,
                shadowWidth, shadowHeight);
        g2.setColor(oldColor);
    }
}
