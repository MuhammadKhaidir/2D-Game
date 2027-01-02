package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Zombie Juggernaut: Juggernaut yang bangkit lagi dari kubur. Muncul SEKALI tiap malam (18:00-05:59), nyari player,
 * dan menyembuhkan dirinya tiap kapaknya kena player. Pagi tiba: dia hancur / hilang.
 * Sprite: tools/generate_zombie_juggernaut.py (badan & kapak sama dengan Juggernaut, dibikin busuk) -> src/Aset/ZombieJuggernaut.
 * Satu sheet = baris arah (depan, belakang, kiri, kanan) x kolom frame, 192x192, kaki di (96,156).
 */
public class ZombieJuggernaut extends Entity {

    private enum State { ABSENT, WALK, ATTACK, DYING }

    private static final int SIZE = 192, FOOT_X = 96, FOOT_Y = 156;
    private static final int WALK_FRAMES = 6, ATTACK_FRAMES = 8, DEATH_FRAMES = 10;
    private static final int WALK_TICKS = 9, ATTACK_FRAME_TICKS = 5, DEATH_TICKS = 5, ATTACK_PAUSE = 30;
    private static final int LIE_TICKS = 120, FADE_TICKS = 60;
    private static final int HIT_FRAME_A = 2, HIT_FRAME_B = 6;      // frame benturan kapak (sama dengan Juggernaut)

    private static final int MAX_LIFE = 5000, DAMAGE = 40, HEAL_PER_HIT = 150, EXP = 400, COINS = 300;
    private static final double SPEED = 1.6;
    private static final int SPAWN_MIN = 500, SPAWN_MAX = 900, CHASE_RADIUS = 1400;
    private static final int SPAWN_WAIT_MAX = 40 * 60;               // muncul acak 0-60 detik setelah malam mulai
    private static final int RESPAWN_MIN = 40 * 90, RESPAWN_VAR = 40 * 60;   // habis mati, muncul lagi 90-150 detik
    private static final int TOO_FAR = 2500;                        // ketinggalan sejauh ini: hilang, muncul lagi nanti

    private final BufferedImage[][] walk;
    private final BufferedImage[][] attack;
    private final BufferedImage[][] death;
    private final BufferedImage[][] idle;            // null = gak punya animasi diam
    private int clock = 0;
    private boolean moving = false;
    private final Random rand = new Random();

    private State state = State.ABSENT;
    private int timer = 0, tick = 0, frame = 0, spawnWait = -1, fade = 0, pause = 0, bornNight = -1;
    private double accX = 0, accY = 0;
    private int healFxTimer = 0, healFxAmount = 0;
    private boolean swingHit = false;

    private RaiderPathing raidPath;                  // != null = penyerbu kastil (CastleNightRaid)

    /** Mode penyerbu: langsung muncul di titik ini, gak nunggu player, gak muncul lagi sendiri setelah mati. */
    public void configureCastleRaid(int worldX, int worldY) {
        raidPath = new RaiderPathing(gp, this);
        enterWorld(worldX, worldY);
    }

    public boolean isCastleRaidRaider() { return raidPath != null; }

    public boolean isCastleRaidAnimationDone() { return raidPath != null && state == State.ABSENT; }

    public ZombieJuggernaut(GamePanel gp) {
        this(gp, "zombie juggernaut", "ZombieJuggernaut");
    }

    protected ZombieJuggernaut(GamePanel gp, String name, String folder) {
        super(gp);
        walk = load(folder, "walk", walkFrames());
        attack = load(folder, "attack", attackFrames());
        death = load(folder, "death", deathFrames());
        idle = idleFrames() > 0 ? load(folder, "idle", idleFrames()) : null;
        this.name = name;
        showName = false;
        maxLife = life = MAX_LIFE;
        getExpValue = EXP;
        coinDrop = COINS;
        speed = SPEED;
        direction = "down";
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
        isDead = true;                               // belum muncul: gak bisa dipukul / ditarget
    }

    // sheet cukup dibaca sekali, dipakai bareng semua yang sejenis (biar troll banyak gak boros memori)
    private static final java.util.Map<String, BufferedImage[][]> SHEETS = new java.util.HashMap<>();

    static BufferedImage[][] load(String folder, String name, int frames) {
        BufferedImage[][] cached = SHEETS.get(folder + "/" + name);
        if (cached != null) return cached;
        BufferedImage[][] out = new BufferedImage[4][frames];
        String path = "/Aset/" + folder + "/" + name + ".png";
        try (InputStream is = ZombieJuggernaut.class.getResourceAsStream(path)) {
            if (is == null) throw new IOException("tidak ketemu");
            BufferedImage sheet = ImageIO.read(is);
            for (int d = 0; d < 4; d++)
                for (int f = 0; f < frames; f++) out[d][f] = sheet.getSubimage(f * SIZE, d * SIZE, SIZE, SIZE);
            SHEETS.put(folder + "/" + name, out);
        } catch (Exception e) {
            System.err.println("[ZombieJuggernaut] sprite gagal dimuat: " + path + " (" + e.getMessage() + ") - Refresh project di Eclipse");
        }
        return out;
    }

    protected boolean isNight() {
        int h = gp.world.hour;
        return h >= 18 || h < 6;
    }

    /** Nomor malam sekarang: malam yang mulai jam 18 hari ke-N dipakai sampai subuh hari berikutnya. */
    protected int nightId() {
        return gp.world.hour >= 18 ? gp.world.day : gp.world.day - 1;
    }

    @Override
    public void update() {
        clock++;
        boolean wasMoving = moving;
        moving = false;
        if (state == State.DYING) {
            if (++timer >= deathFrames() * deathTicks() + lieTicks() + fadeOutTicks()) vanish();
            return;
        }
        if (healFxTimer > 0) healFxTimer--;
        if (state == State.ABSENT) {
            if (raidPath != null || camped) return;    // penyerbu mati nunggu raid; yang camped diurus WildSpawns
            if (!isNight()) { spawnWait = -1; return; }
            if (getClass() == ZombieJuggernaut.class && gp.world.hour >= 18 && gp.world.hour < 21) return;   // datang belakangan
            if (spawnWait < 0) spawnWait = rand.nextInt(SPAWN_WAIT_MAX);
            if (spawnWait > 0) { spawnWait--; return; }
            trySpawn();
            return;
        }

        // pagi: hancur pelan-pelan, hilang
        if (!camped && (!isNight() || nightId() != bornNight)) {
            if (--fade <= 0) vanish();
            return;
        }
        if (fade < FADE_TICKS) fade++;
        if (pause > 0) pause--;
        if (raidPath == null && !camped && Math.hypot(gp.player.x - x, gp.player.y - y) > TOO_FAR) { vanish(); return; }

        int dx = gp.player.x - x, dy = gp.player.y - y;
        double dist = Math.hypot(dx, dy);

        // sasaran: siapa aja yang baik dan paling dekat (player, pahlawan, Guardian, Royal Wizard, minion golem)
        Entity target = Tamed.MinionTargeting.findNearestTarget(gp, this);
        if (target != null) {
            dx = Tamed.MinionTargeting.centerX(target) - Tamed.MinionTargeting.centerX(this);
            dy = Tamed.MinionTargeting.centerY(target) - Tamed.MinionTargeting.centerY(this);
            dist = Math.hypot(dx, dy);
        }

        if (state == State.ATTACK) {
            updateAttack(target, dist);
            return;
        }

        boolean chasing = target != null && (raidPath != null || dist < CHASE_RADIUS);
        if (chasing && dist <= reach()) {
            face(dx, dy);
            if (pause == 0) {
                state = State.ATTACK;
                tick = frame = 0;
                swingHit = false;
            }
            return;
        }
        if (!chasing) {                                   // player jauh / mati: keliling (camped) atau diam
            if (camped) roam();
            else frame = 0;
            return;
        }

        double pace = walkPace(frame, tick);
        if (raidPath != null) {                           // penyerbu: memutari halangan kayak raider lain
            if (pace > 0) {
                if (!raidPath.step(dx, dy, pace)) return;
                face(raidPath.faceDX, raidPath.faceDY);
            }
            moving = true;
            if (++tick >= walkFrameTicks(frame)) { tick = 0; frame = (frame + 1) % walkFrames(); }
            return;
        }
        double mx = dx / dist * pace, my = dy / dist * pace;
        accX += mx;
        accY += my;
        int stepX = (int) accX, stepY = (int) accY;
        accX -= stepX;
        accY -= stepY;
        boolean moved = false;
        if (stepX != 0 && !blocked(x + stepX, y)) { x += stepX; moved = true; }
        if (stepY != 0 && !blocked(x, y + stepY)) { y += stepY; moved = true; }
        if (!moved && (stepX != 0 || stepY != 0)) {       // kejepit tembok: coba geser diagonal
            int sx = Integer.signum((int) Math.round(mx * 100)), sy = Integer.signum((int) Math.round(my * 100));
            if (Math.abs(dx) >= Math.abs(dy) && !blocked(x, y + sy * nudge())) { y += sy * nudge(); moved = true; }
            else if (!blocked(x + sx * nudge(), y)) { x += sx * nudge(); moved = true; }
        }
        boolean still = stepX == 0 && stepY == 0;           // tick tanpa geser 1 px (termasuk jeda kaki) tetap dihitung jalan
        moving = moved || still;
        if (moved || still) {
            if (moved) face(mx, my);
            if (++tick >= walkFrameTicks(frame)) { tick = 0; frame = (frame + 1) % walkFrames(); }
        }
    }

    /** Geseran samping (px) waktu kejepit. */
    protected int nudge() { return 2; }

    protected int walkFrames() { return WALK_FRAMES; }

    protected int idleTicks() { return 12; }

    /** Lama frame jalan ke-f. */
    protected int walkFrameTicks(int f) { return WALK_TICKS; }

    /** Jarak maju (px) pada tick ini. */
    protected double walkPace(int f, int tick) { return speed; }

    private int reach() { return gp.tileSize + gp.tileSize / 4; }

    private void updateAttack(Entity target, double dist) {
        if (++tick < attackFrameTicks(frame)) return;
        tick = 0;
        frame++;
        attackFrameStarted(frame);
        if (isHitFrame(frame)) swing(target, dist);
        if (frame >= attackFrames()) {
            state = State.WALK;
            frame = 0;
            pause = ATTACK_PAUSE;
        }
    }

    /** Kapak kena siapa aja (player, pahlawan, Guardian, Royal Wizard, minion): sasaran luka, dia sembuh. */
    private void swing(Entity target, double dist) {
        if (target == null || dist > reach() + 10) return;
        int before = target.life;
        Tamed.MinionTargeting.applyDamage(gp, target, damage(), this);
        if (target.life < before || target.isDead) heal(HEAL_PER_HIT);   // meleset / kebal: gak sembuh
        hitSound();
    }

    protected int damage() { return DAMAGE; }

    protected void heal(int amount) {
        int got = Math.min(amount, maxLife - life);
        if (got <= 0) return;
        life += got;
        healFxAmount = got;
        healFxTimer = 50;
    }

    protected void face(double dx, double dy) {
        if (Math.abs(dx) > Math.abs(dy)) direction = dx > 0 ? "right" : "left";
        else direction = dy > 0 ? "down" : "up";
    }

    private void trySpawn() {
        double a = rand.nextDouble() * Math.PI * 2;
        int d = SPAWN_MIN + rand.nextInt(SPAWN_MAX - SPAWN_MIN);
        int nx = gp.player.x + (int) (Math.cos(a) * d);
        int ny = gp.player.y + (int) (Math.sin(a) * d);
        if (nx < 0 || ny < 0 || blocked(nx, ny) || !spawnAllowed(nx, ny)) return;      // coba lagi tick berikutnya
        enterWorld(nx, ny);
    }

    private void enterWorld(int nx, int ny) {
        x = nx;
        y = ny;
        life = maxLife;
        isDead = false;
        state = State.WALK;
        fade = frame = tick = pause = 0;
        accX = accY = 0;
        bornNight = nightId();
        spawnWait = -1;
        gp.playSEAt(this, "GolemSpawn.wav");
    }

    // ───────────────────────── Stand by & keliling (lihat WildSpawns) ─────────────────────────
    protected boolean camped;                  // dikelola WildSpawns: gak muncul / hilang sendiri
    private int homeX, homeY, goalX, goalY, rest;

    public boolean standby(int nx, int ny) {
        if (blocked(nx, ny) || !spawnAllowed(nx, ny)) return false;
        levelDead = true;
        homeX = goalX = nx;
        homeY = goalY = ny;
        enterWorld(nx, ny);
        return true;
    }

    public boolean isGone() { return state == State.ABSENT; }

    public void leave() { vanish(); }

    /** Jalan santai di sekitar titiknya, sesekali berhenti. */
    private void roam() {
        if (rest > 0 || Math.hypot(gp.player.x - x, gp.player.y - y) > 2500) { rest--; frame = 0; return; }
        double dx = goalX - x, dy = goalY - y, dist = Math.hypot(dx, dy);
        if (dist < 8) {
            newGoal();
            return;
        }
        double pace = walkPace(frame, tick);
        accX += dx / dist * pace;
        accY += dy / dist * pace;
        int stepX = (int) accX, stepY = (int) accY;
        accX -= stepX;
        accY -= stepY;
        if ((stepX != 0 || stepY != 0) && blocked(x + stepX, y + stepY)) {
            newGoal();
            return;
        }
        x += stepX;
        y += stepY;
        face(dx, dy);
        moving = true;
        if (++tick >= walkFrameTicks(frame)) { tick = 0; frame = (frame + 1) % walkFrames(); }
    }

    private void newGoal() {
        goalX = homeX + rand.nextInt(601) - 300;
        goalY = homeY + rand.nextInt(601) - 300;
        rest = 60 + rand.nextInt(140);
        frame = 0;
    }

    /** Syarat tambahan tempat muncul (dipakai turunan). */
    protected boolean spawnAllowed(int nx, int ny) { return true; }

    private boolean blocked(int nx, int ny) {
        Rectangle box = new Rectangle(nx + solidArea.x, ny + solidArea.y, solidArea.width, solidArea.height);
        for (Rectangle r : gp.objCol.objects.near(box)) if (box.intersects(r)) return true;
        if (box.intersects(new Rectangle(gp.player.x + gp.player.solidArea.x, gp.player.y + gp.player.solidArea.y,
                gp.player.solidArea.width, gp.player.solidArea.height))) return true;
        for (Entity m : gp.monsters) {
            if (m == null || m == this || m.isDead || m.solidArea == null) continue;
            int pad = m instanceof Zombie ? 10 : 0;          // zombie biasa boleh agak numpuk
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
        if (life > 0) return;
        life = 0;
        isDead = true;
        state = State.DYING;
        timer = frame = 0;
        gp.player.killMonster(this);                          // exp, koin, potion
    }

    /** Jumlah frame di sheet attack, lama tiap frame, dan frame yang kena. */
    protected int attackFrames() { return ATTACK_FRAMES; }

    protected int attackFrameTicks(int f) { return ATTACK_FRAME_TICKS; }

    protected boolean isHitFrame(int f) { return f == HIT_FRAME_A || f == HIT_FRAME_B; }

    /** Dipanggil tiap attack pindah ke frame f (buat suara / efek turunan). */
    protected void attackFrameStarted(int f) { }

    /** Suara waktu serangan benar-benar kena. */
    protected void hitSound() { gp.playSEAt(this, "AxeSlash.wav"); }

    /** Jumlah frame di sheet idle (0 = diam pakai frame jalan). */
    protected int idleFrames() { return 0; }

    /** Jumlah frame di sheet death. */
    protected int deathFrames() { return DEATH_FRAMES; }

    /** Tinggi badan sprite (buat posisi bar HP). */
    protected int bodyHeight() { return 78; }

    /** true = bar HP disembunyikan selama HP masih penuh. */
    protected boolean hideFullHpBar() { return false; }

    /** Lama tiap frame mati. */
    protected int deathTicks() { return DEATH_TICKS; }

    /** Lama mayat tergeletak, lalu lama memudarnya. */
    protected int lieTicks() { return LIE_TICKS; }

    protected int fadeOutTicks() { return FADE_TICKS; }

    private void vanish() {
        state = State.ABSENT;
        isDead = true;
        spawnWait = RESPAWN_MIN + rand.nextInt(RESPAWN_VAR);   // kalau sudah pagi, direset di update()
    }

    @Override
    public void draw(Graphics2D g2) {
        if (state == State.ABSENT) return;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int foot = sy - ts / 3 + 45 * (ts * 2) / 64;
        int drawX = sx + ts / 2 - FOOT_X, drawY = foot - FOOT_Y;
        if (drawX + SIZE < gp.viewMinX() - 50 || drawY + SIZE < gp.viewMinY() - 50
                || drawX > gp.viewMaxX() + 50 || drawY > gp.viewMaxY() + 50) return;

        int row = "up".equals(direction) ? 1 : "left".equals(direction) ? 2 : "right".equals(direction) ? 3 : 0;
        BufferedImage img;
        float alpha;
        if (state == State.DYING) {
            img = death[row][Math.min(deathFrames() - 1, timer / deathTicks())];
            alpha = Math.min(1f, (deathFrames() * deathTicks() + lieTicks() + fadeOutTicks() - timer) / (float) fadeOutTicks());
        } else {
            img = state == State.ATTACK ? attack[row][Math.min(attackFrames() - 1, frame)]
                    : idle != null && !moving ? idle[row][clock / idleTicks() % idle[row].length]
                    : walk[row][frame % walkFrames()];
            alpha = fade / (float) FADE_TICKS;
        }
        if (img == null) return;

        Zombie.drawGroundShadow(g2, sx + ts / 2, foot, SIZE, alpha);

        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
        Gfx.Fx.sprite(g2, img, drawX, drawY);
        g2.setComposite(old);
        if (state == State.DYING) return;

        int top = foot - bodyHeight() - 10;
        int bw = 70, bx = sx + ts / 2 - bw / 2;
        if (life < maxLife || !hideFullHpBar()) {
            g2.setColor(new Color(15, 20, 15, 220));
            g2.fillRect(bx - 1, top - 1, bw + 2, 8);
            g2.setColor(new Color(60, 10, 10));
            g2.fillRect(bx, top, bw, 6);
            g2.setColor(new Color(110, 190, 60));
            g2.fillRect(bx, top, bw * life / maxLife, 6);
        }

        if (healFxTimer > 0) {                                 // "+150" hijau naik pelan waktu sembuh
            g2.setFont(new Font("Monospaced", Font.BOLD, 14));
            String s = "+" + healFxAmount;
            int a = Math.min(255, healFxTimer * 8);
            int tx = sx + ts / 2 - g2.getFontMetrics().stringWidth(s) / 2, ty = top - 4 - (50 - healFxTimer) / 3;
            g2.setColor(new Color(0, 0, 0, a));
            g2.drawString(s, tx + 1, ty + 1);
            g2.setColor(new Color(130, 255, 90, a));
            g2.drawString(s, tx, ty);
        }
    }
}
