package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Random;

import Main.GamePanel;
import Tamed.GolemMinion;
import Tamed.MinionTargeting;

/**
 * Goblin — monster humanoid yang tampilannya goblin (kulit hijau, telinga lancip, baju lusuh, badan agak pendek; lihat
 * GoblinSprite), tapi gerakannya SAMA PERSIS dengan player: jalan/idle/mati pakai frame player, dan nyerangnya pakai
 * gerakan serangan player ke-3 dengan kapak (4 frame; damage masuk begitu ayunan mulai, frame ke-2).
 *
 * Sifat:
 *  - Muncul di titik acak dataran (plains) mana pun di sekitar player, di luar layar; titik itu jadi rumahnya.
 *  - Berkeliaran santai di sekitar titik spawn-nya (kalau kejauhan dia balik ke sana).
 *  - Kalau ada target (player / pion / dll) masuk radius pandang dia ngejar dan menebas pakai kapak.
 *    Sebelum nebas dia berhenti sebentar dengan kapak terangkat, jadi ada waktu buat menghindar.
 *  - Mati -> animasi jatuh (frame mati player) -> menghilang -> muncul lagi di titik acak baru setelah RESPAWN_TICKS.
 *  - Ketinggalan jauh dari player -> menghilang, lalu muncul lagi di dataran dekat player.
 *
 * Catatan: pas ABSENT isDead = true supaya semua kode lain (serang player, skill, tabrakan, TileM) menganggapnya
 * nggak ada. Makanya GamePanel tetap harus manggil update() goblin walau isDead (sama kayak Wolf / Werewolf).
 * Pas DYING isDead masih false (biar tetap digambar) tapi hitbox-nya disembunyikan, jadi gak bisa dipukul lagi.
 *
 * Posisi: (x, y) = titik yang sama kayak player (hitbox 8,16,32,32); gambar digeser sama persis kayak player.draw().
 */
public class Goblin extends Entity {

    public enum GoblinState { IDLE, WANDER, CHASE, ATTACK, DYING, ABSENT }

    private GoblinState state = GoblinState.ABSENT;

    // ── Stat ──
    private static final int    MAX_LIFE        = 90;
    private static final int    EXP_VALUE       = 30;
    private static final int    COIN_DROP       = 3;
    private static final double WANDER_SPEED    = 0.9;
    private static final double CHASE_SPEED     = 2.2;    // player jalan 2.5, lari 5.0
    private static final int    AGGRO_RADIUS    = 330;    // mulai ngejar
    private static final int    LOSE_RADIUS     = 560;    // nyerah ngejar
    private static final int    ATTACK_RANGE    = 56;     // mulai menebas (jarak antar titik tengah hitbox)
    private static final int    ATTACK_DAMAGE   = 12;
    private static final int    ATTACK_COOLDOWN = 60;     // jeda antar tebasan (1,5 detik @40 FPS)
    private static final int    PROVOKED_TICKS  = 240;    // abis dipukul, tetap ngejar walau agak jauh
    private static final int    HOME_RADIUS     = 350;    // jalan-jalan santai sejauh ini dari titik spawn

    // ── Mati & muncul lagi ──
    private static final int RESPAWN_TICKS    = 40 * 45;  // 45 detik setelah mati
    private static final int SPAWN_MIN_DIST   = 600;      // muncul minimal sejauh ini dari player (dan di luar layar)
    private static final int SPAWN_SPREAD     = 600;      // rentang jarak muncul di atas jarak minimal
    private static final int FIRST_SPAWN_MAX  = 40 * 10;  // muncul pertama acak dalam 10 detik
    private static final int FADE_IN_TICKS    = 30;
    private static final int DEAD_FRAME_TICKS = 8;        // tiap frame jatuh
    private static final int DEAD_LIE_TICKS   = 60;       // tergeletak sebelum mulai memudar
    private static final int DEAD_FADE_TICKS  = 40;

    // ── Efek kena pukul: badan putih sekejap ──
    private static final int HIT_FLASH_FRAMES = 5;
    private int whiteFlashTimer = 0;

    // ── Animasi ──
    private static final int WALK_FRAME_TICKS    = 7;
    private static final int ATTACK_FRAME_TICKS  = 5;     // sama kayak player: 5 tick per frame serang
    private static final int ATTACK_WINDUP_TICKS = 14;    // frame pertama (kapak terangkat) ditahan biar kelihatan mau nebas
    private static final int STRIKE_FRAME        = 1;     // damage masuk begitu frame ke-2 muncul (ayunan mulai)

    private final GoblinSprite sprite = GoblinSprite.get();
    private final int drawSize;

    private int dir = GoblinSprite.DOWN;   // arah hadap: GoblinSprite.RIGHT / LEFT / UP / DOWN
    private boolean moving = false;
    private int walkFrame = 0, walkTick = 0;
    private int attackFrame = 0, attackTick = 0;
    private boolean strikeDone = false;

    // ── Status ──
    private int fadeIn = FADE_IN_TICKS;
    private int dyingTimer = 0;
    private int respawnTick = 0;
    private int attackCd = 0;
    private int provokedTimer = 0;

    // ── Gerak ──
    private double accX = 0, accY = 0;      // sisa gerak pecahan (speed bukan bilangan bulat)
    private double wanderDX = 0, wanderDY = 1;
    private int wanderTimer = 0, pauseTimer = 0;

    private final Random rand = new Random();

    public Goblin(GamePanel gp) {
        super(gp);

        name        = "goblin";
        showName    = true;
        maxLife     = MAX_LIFE;
        life        = maxLife;
        getExpValue = EXP_VALUE;
        coinDrop    = COIN_DROP;
        speed       = WANDER_SPEED;
        attackRange = ATTACK_RANGE;
        direction   = "down";

        drawSize = gp.tileSize * 2;   // sama kayak ukuran gambar player

        // hitbox sama persis dengan player
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;

        isDead = true;                                    // belum muncul
        hideHitbox();
        respawnTick = RESPAWN_TICKS - rand.nextInt(FIRST_SPAWN_MAX);
    }

    // ───────────────────────── Titik stand by (lihat WildSpawns) ─────────────────────────
    public boolean standby(int nx, int ny) {
        if (blockedAt(nx, ny, solidAreaDefaultX, solidAreaDefaultY, gp.tileSize / 2)) return false;
        spawnX = nx;
        spawnY = ny;
        levelDead = true;            // level dihitung ulang sesuai tempat barunya
        reviveAtSpawn();
        return true;
    }

    public boolean isGone() { return state == GoblinState.ABSENT; }

    public void leave() { becomeAbsent(); }

    // ───────────────────────── Status publik ─────────────────────────

    /** True kalau goblin lagi hidup dan masih bisa dipukul / ditarget skill. */
    public boolean isAlive() {
        return state == GoblinState.IDLE || state == GoblinState.WANDER
            || state == GoblinState.CHASE || state == GoblinState.ATTACK;
    }

    // ───────────────────────── Suara ─────────────────────────
    // File suara belum ada: SFX/monster/goblin_aggro.wav, goblin_attack.wav, goblin_hurt.wav, goblin_death.wav,
    // goblin_idle.wav. Kalau nanti ditaruh di sana, otomatis bunyi (file yang gak ada dilewati diam-diam).

    private SFX.Sfx.Mood soundMood() {
        switch (state) {
            case ABSENT: return SFX.Sfx.Mood.GONE;
            case DYING:  return SFX.Sfx.Mood.DYING;
            case CHASE:  return SFX.Sfx.Mood.HUNT;
            case ATTACK: return SFX.Sfx.Mood.ATTACK;
            default:     return SFX.Sfx.Mood.CALM;
        }
    }

    // ───────────────────────── Update utama ─────────────────────────

    @Override
    public void update() {
        SFX.Sfx.watch(gp, this, "goblin", soundMood());

        if (whiteFlashTimer > 0) whiteFlashTimer--;

        switch (state) {
            case ABSENT:
                return;              // yang ngidupin lagi: WildSpawns

            case DYING:
                dyingTimer++;
                if (dyingTimer >= DEAD_FRAME_TICKS * GoblinSprite.DEAD_FRAMES + DEAD_LIE_TICKS + DEAD_FADE_TICKS) {
                    becomeAbsent();
                }
                return;

            default:
                break;
        }

        // ── Hidup ──
        // jauh dari player: diam di tempat (collision area jauh belum dimuat)
        if (provokedTimer == 0 && Math.hypot(gp.player.x - x, gp.player.y - y) > 2500) return;
        moving = false;
        if (fadeIn < FADE_IN_TICKS) fadeIn++;
        if (attackCd > 0) attackCd--;
        if (provokedTimer > 0) provokedTimer--;

        Entity target = MinionTargeting.findNearestTarget(gp, this, AGGRO_RADIUS);
        boolean hunting = target != null;
        double dist = hunting ? MinionTargeting.distance(this, target) : Double.MAX_VALUE;

        switch (state) {
            case IDLE:
            case WANDER:
                wander();
                if (hunting && dist < AGGRO_RADIUS) state = GoblinState.CHASE;
                break;

            case CHASE:
                if (!hunting || (dist > LOSE_RADIUS && provokedTimer == 0)) {
                    state = GoblinState.WANDER;
                    break;
                }
                faceTowardTarget(target);
                if (dist <= ATTACK_RANGE) {
                    if (attackCd == 0) startAttack(target);
                    // masih jeda: diam di tempat, nunggu giliran menebas lagi
                } else {
                    double[] v = dirToTarget(target);
                    if (step(v[0], v[1], CHASE_SPEED)) moving = true;
                }
                break;

            case ATTACK:
                updateAttack(target);
                break;

            default:
                break;
        }

        tickAnimation();
    }

    // ───────────────────────── Muncul lagi / hilang ─────────────────────────

    /** Jarak muncul minimal; ikut membesar kalau kamera di-zoom out. */
    private double spawnRadius() {
        return Math.max(SPAWN_MIN_DIST, Math.hypot(gp.viewMaxX() - gp.viewMinX(), gp.viewMaxY() - gp.viewMinY()) / 2);
    }

    /** Coba satu titik acak di sekitar player; true kalau itu dataran kosong di luar layar (jadi titik spawn baru). */
    private boolean placeInPlains() {
        double a = rand.nextDouble() * Math.PI * 2;
        double d = spawnRadius() + rand.nextInt(SPAWN_SPREAD);
        int nx = gp.player.x + (int) (Math.cos(a) * d);
        int ny = gp.player.y + (int) (Math.sin(a) * d);
        int cx = nx + solidAreaDefaultX + solidArea.width / 2;
        int cy = ny + solidAreaDefaultY + solidArea.height / 2;
        if (cx < 0 || cy < 0 || cx >= gp.worldWidth || cy >= gp.worldHeight) return false;
        if (!gp.tileM.gen.isPlains(cx / gp.tileSize, cy / gp.tileSize)) return false;

        int sx = gp.worldToScreenX(cx), sy = gp.worldToScreenY(cy), m = gp.tileSize * 2;
        if (sx > gp.viewMinX() - m && sx < gp.viewMaxX() + m && sy > gp.viewMinY() - m && sy < gp.viewMaxY() + m) return false;
        if (blockedAt(nx, ny, solidAreaDefaultX, solidAreaDefaultY, gp.tileSize / 2)) return false;

        spawnX = nx;
        spawnY = ny;
        return true;
    }

    /** Hidupkan lagi di titik spawn dengan HP penuh. */
    private void reviveAtSpawn() {
        x = spawnX;
        y = spawnY;
        life = maxLife;
        isDead = false;
        isKnockback = false;
        showHitbox();
        state = GoblinState.IDLE;
        fadeIn = 0;
        attackCd = 0;
        provokedTimer = 0;
        accX = accY = 0;
        pauseTimer = rand.nextInt(60);
        wanderTimer = 0;
        setDir(rand.nextInt(4));
    }

    /** Beneran gak ada di dunia: semua kode lain menganggap goblin ini gak ada. */
    private void becomeAbsent() {
        state = GoblinState.ABSENT;
        isDead = true;
        respawnTick = 0;
        hideHitbox();
    }

    private void hideHitbox() { solidArea.x = -9999; solidArea.y = -9999; }
    private void showHitbox() { solidArea.x = solidAreaDefaultX; solidArea.y = solidAreaDefaultY; }

    // ───────────────────────── Gerak ─────────────────────────

    private void wander() {
        if (pauseTimer > 0) {              // lagi diam (IDLE)
            pauseTimer--;
            state = GoblinState.IDLE;
            return;
        }
        state = GoblinState.WANDER;

        wanderTimer--;
        if (wanderTimer <= 0) {
            wanderTimer = 60 + rand.nextInt(90);
            if (rand.nextInt(3) == 0) {    // kadang berhenti dulu
                pauseTimer = 40 + rand.nextInt(80);
                return;
            }
            pickWanderDirection();
        }

        if (step(wanderDX, wanderDY, WANDER_SPEED)) {
            moving = true;
            faceVector(wanderDX, wanderDY);
        } else {
            wanderTimer = 0;               // mentok: cari arah baru
        }
    }

    private void pickWanderDirection() {
        double a;
        if (Math.hypot(spawnX - x, spawnY - y) > HOME_RADIUS) {
            // kejauhan dari rumah: arahnya balik ke titik spawn, melenceng sedikit biar gak lurus banget
            a = Math.atan2(spawnY - y, spawnX - x) + (rand.nextDouble() - 0.5) * 0.8;
        } else {
            a = rand.nextDouble() * Math.PI * 2;
        }
        wanderDX = Math.cos(a);
        wanderDY = Math.sin(a);
    }

    /** Jalan satu langkah ke arah (ux,uy) dengan kecepatan spd; geser nyusur tembok kalau mentok. */
    private boolean step(double ux, double uy, double spd) {
        accX += ux * spd;
        accY += uy * spd;
        int dx = (int) accX, dy = (int) accY;   // dibulatkan ke 0, sisanya disimpan buat frame berikutnya
        accX -= dx;
        accY -= dy;
        if (dx == 0 && dy == 0) return true;    // langkah terlalu kecil buat 1 piksel, tapi tetap dianggap jalan

        boolean moved = false;
        if (!blockedAt(x + dx, y + dy, solidArea.x, solidArea.y, 0)) {
            x += dx; y += dy; moved = true;
        } else {
            if (dx != 0 && !blockedAt(x + dx, y, solidArea.x, solidArea.y, 0)) { x += dx; moved = true; }
            if (dy != 0 && !blockedAt(x, y + dy, solidArea.x, solidArea.y, 0)) { y += dy; moved = true; }
        }
        return moved;
    }

    /** True kalau hitbox goblin di posisi (nx,ny) nabrak dunia, player, atau monster lain. */
    private boolean blockedAt(int nx, int ny, int hbX, int hbY, int pad) {
        Rectangle box = new Rectangle(nx + hbX - pad, ny + hbY - pad, solidArea.width + pad * 2, solidArea.height + pad * 2);

        for (Rectangle r : gp.objCol.objects.near(box)) {
            if (box.intersects(r)) return true;
        }
        if (pad == 0 && gp.colision.blockedByGuardian(this, nx, ny)) return true;   // Guardian solid, nggak bisa ditembus

        if (!gp.player.isDead) {
            Rectangle pb = new Rectangle(gp.player.x + gp.player.solidArea.x, gp.player.y + gp.player.solidArea.y,
                                         gp.player.solidArea.width, gp.player.solidArea.height);
            if (box.intersects(pb)) return true;
        }

        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (m == null || m == this || m.isDead || m.solidArea == null) continue;
                Rectangle mb = new Rectangle(m.x + m.solidArea.x, m.y + m.solidArea.y, m.solidArea.width, m.solidArea.height);
                if (box.intersects(mb)) return true;
            }
        }
        if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
            for (Entity m : gp.deathTotemManager.getMinions()) {
                if (!(m instanceof GolemMinion) || !((GolemMinion) m).isAlive() || m.solidArea == null) continue;
                Rectangle mb = new Rectangle(m.x + m.solidArea.x, m.y + m.solidArea.y, m.solidArea.width, m.solidArea.height);
                if (box.intersects(mb)) return true;
            }
        }
        return false;
    }

    // ───────────────────────── Jarak & arah ke target ─────────────────────────

    private int centerX() { return x + solidArea.x + solidArea.width  / 2; }
    private int centerY() { return y + solidArea.y + solidArea.height / 2; }

    private double[] dirToTarget(Entity target) {
        double dx = MinionTargeting.centerX(target) - centerX();
        double dy = MinionTargeting.centerY(target) - centerY();
        double len = Math.hypot(dx, dy);
        if (len == 0) return new double[] { 0, 0 };
        return new double[] { dx / len, dy / len };
    }

    private void faceTowardTarget(Entity target) {
        if (target == null) return;
        int dx = MinionTargeting.centerX(target) - centerX();
        int dy = MinionTargeting.centerY(target) - centerY();
        if (Math.abs(dx) + Math.abs(dy) > 8) faceVector(dx, dy);   // zona mati 8px biar gak kedip-kedip
    }

    private void setDir(int d) {
        dir = d;
        direction = GoblinSprite.dirName(d);   // Entity.direction ikut disamakan
    }

    /**
     * Pilih arah hadap (kanan/kiri/atas/bawah) dari sebuah vektor (gerak atau arah ke target).
     * Sumbu yang sedang dipakai dipertahankan sampai sumbu lainnya jelas lebih dominan (1,5x),
     * supaya goblin gak kedip-kedip atas<->kanan pas arahnya nyaris diagonal.
     */
    private void faceVector(double dx, double dy) {
        double ax = Math.abs(dx), ay = Math.abs(dy);
        if (ax + ay < 1e-6) return;
        boolean horizontal = (dir == GoblinSprite.RIGHT || dir == GoblinSprite.LEFT);
        boolean switchAxis = horizontal ? ay > ax * 1.5 : ax > ay * 1.5;
        boolean useHorizontal = switchAxis ? !horizontal : horizontal;
        if (useHorizontal) setDir(dx >= 0 ? GoblinSprite.RIGHT : GoblinSprite.LEFT);
        else               setDir(dy >= 0 ? GoblinSprite.DOWN  : GoblinSprite.UP);
    }

    // ───────────────────────── Serang (gerakan serangan player ke-3) ─────────────────────────

    private void startAttack(Entity target) {
        state = GoblinState.ATTACK;
        attackFrame = 0;
        attackTick = 0;
        strikeDone = false;
        faceTowardTarget(target);
    }

    private void updateAttack(Entity target) {
        attackTick++;
        int needed = (attackFrame == 0) ? ATTACK_WINDUP_TICKS : ATTACK_FRAME_TICKS;
        if (attackTick < needed) return;
        attackTick = 0;
        attackFrame++;

        // frame ayunan: damage masuk SEKALI, cuma kalau target masih dalam jangkauan
        if (attackFrame == STRIKE_FRAME && !strikeDone) {
            strikeDone = true;
            MonsterSlash.spawn(this, target);
            if (target != null && MinionTargeting.distance(this, target) <= ATTACK_RANGE + 24) {
                MinionTargeting.applyDamage(gp, target, ATTACK_DAMAGE, this);
            }
        }

        if (attackFrame >= GoblinSprite.ATTACK_FRAMES) {
            attackFrame = 0;
            attackCd = ATTACK_COOLDOWN;
            state = GoblinState.CHASE;
        }
    }

    // ───────────────────────── Kena damage & mati ─────────────────────────

    @Override
    public void takeDamage(int dmg, player attacker) {
        if (!isAlive()) return;     // lagi mati / belum muncul lagi: gak bisa dipukul

        life -= dmg;
        SFX.Sfx.hit(gp, this, "goblin", life <= 0);
        whiteFlashTimer = HIT_FLASH_FRAMES;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);

        if (life <= 0) {
            life = 0;
            die();
            return;
        }

        provokedTimer = PROVOKED_TICKS;
        // lagi menebas: biarin animasinya selesai, jangan diinterupsi
        if (state != GoblinState.ATTACK) state = GoblinState.CHASE;
    }

    private void die() {
        state = GoblinState.DYING;
        dyingTimer = 0;
        moving = false;
        hideHitbox();
        gp.player.killMonster(this);   // exp, level up, koin, potion
    }

    // ───────────────────────── Animasi ─────────────────────────

    private void tickAnimation() {
        if (state == GoblinState.ATTACK) return;
        if (moving) {
            // ngejar = kaki gerak lebih cepat
            walkTick += (state == GoblinState.CHASE) ? 2 : 1;
            if (walkTick >= WALK_FRAME_TICKS) {
                walkTick = 0;
                walkFrame = (walkFrame + 1) % GoblinSprite.WALK_FRAMES;
            }
        } else {
            walkTick = 0;
        }
    }

    private BufferedImage currentFrame() {
        switch (state) {
            case DYING:
                return sprite.dead[dir][Math.min(dyingTimer / DEAD_FRAME_TICKS, GoblinSprite.DEAD_FRAMES - 1)];
            case ATTACK:
                return sprite.attack[dir][Math.min(attackFrame, GoblinSprite.ATTACK_FRAMES - 1)];
            default:
                break;
        }
        // (sengaja bukan ternary: compiler Eclipse pernah salah ngetik ternary bertipe referensi jadi Object -> VerifyError)
        if (moving) return sprite.walk[dir][walkFrame % GoblinSprite.WALK_FRAMES];
        return sprite.idle[dir];
    }

    private float alpha() {
        switch (state) {
            case ABSENT: return 0f;
            case DYING: {
                int lieStart = DEAD_FRAME_TICKS * GoblinSprite.DEAD_FRAMES + DEAD_LIE_TICKS;
                return dyingTimer <= lieStart ? 1f : 1f - (dyingTimer - lieStart) / (float) DEAD_FADE_TICKS;
            }
            default: return Math.min(1f, fadeIn / (float) FADE_IN_TICKS);
        }
    }

    // ───────────────────────── Gambar ─────────────────────────

    @Override
    public void draw(Graphics2D g2) {
        if (state == GoblinState.ABSENT) return;

        float a = Math.max(0f, Math.min(1f, alpha()));
        if (a <= 0f) return;

        int sx = x - gp.player.x + gp.player.screenX;
        int sy = y - gp.player.y + gp.player.screenY;
        int drawX = sx - gp.tileSize / 2;          // sama persis kayak player.draw()
        int drawY = sy - gp.tileSize / 3;

        Composite old = g2.getComposite();

        // bayangan di bawah kaki (posisinya sama kayak bayangan player)
        if (state != GoblinState.DYING) {
            int shadowW = (int) ((gp.tileSize - 20) * GoblinSprite.SCALE);   // goblin lebih pendek dari player, bayangannya ikut
            int shadowH = (int) ((gp.tileSize / 4) * GoblinSprite.SCALE);
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.40f * a));
            g2.setColor(Color.BLACK);
            Gfx.Fx.oval(g2, drawX + (drawSize - shadowW) / 2, (sy + gp.tileSize) - shadowH / 2, shadowW, shadowH);
        }

        BufferedImage img = currentFrame();
        if (whiteFlashTimer > 0) img = HitFlash.whiteVersion(img);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
        Gfx.Fx.sprite(g2, img, drawX, drawY, drawSize, drawSize);
        g2.setComposite(old);

        // HP bar + nama (cuma pas hidup & sudah muncul penuh)
        if (isAlive() && fadeIn >= FADE_IN_TICKS) {
            int bw = 48, bh = 5;
            int bx = drawX + (drawSize - bw) / 2;
            int by = drawY + 10;
            if (life < maxLife) {
                g2.setColor(Color.DARK_GRAY);
                g2.fillRect(bx, by, bw, bh);
                g2.setColor(Color.RED);
                g2.fillRect(bx, by, (int) ((double) life / maxLife * bw), bh);
            }
            if (showName) {
                g2.setFont(new Font("Dialog", Font.BOLD, 11));
                g2.setColor(Color.WHITE);
                g2.drawString(name, bx + 4, by - 3);
            }
        }
    }
}
