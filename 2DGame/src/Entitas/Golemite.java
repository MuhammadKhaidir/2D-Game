package Entitas;

import Main.GamePanel;
import Tamed.GolemMinion;
import Tamed.MinionTargeting;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Golemite — versi kecil dari Golem.
 * Perilaku sama seperti Golem (IDLE -> WANDER, kena pukul -> CHASE -> ATTACK,
 * mati -> respawn), tapi cuma punya 2 animasi: Walk (6 frame) dan Punch (4 frame).
 * Tidak ada Smash, Spawn anim, Idle anim, maupun Dead anim.
 */
public class Golemite extends Entity {

    // ── Sprite (static: di-load sekali, dipakai semua instance) ──
    // Index arah: 0 = down/front, 1 = up/back, 2 = left, 3 = right
    private static final String[] DIR_NAMES = {"Front", "Back", "Left", "Right"};
    private static final int WALK_FRAMES   = 6;
    private static final int ATTACK_FRAMES = 4;
    private static final BufferedImage[][] WALK  = new BufferedImage[4][WALK_FRAMES];
    private static final BufferedImage[][] PUNCH = new BufferedImage[4][ATTACK_FRAMES];
    private static boolean imagesLoaded = false;

    // ── State machine ──
    enum GolemiteState { IDLE, WANDER, CHASE, ATTACK, DYING, DEAD }
    private GolemiteState state = GolemiteState.IDLE;

    // ── Anim timers ──
    private int walkFrameIndex = 0, walkAnimTimer = 0;
    private int atkFrameIndex  = 0, atkAnimTimer  = 0;
    private static final int WALK_FRAME_DURATION   = 8;
    private static final int ATTACK_FRAME_DURATION = 6;
    private static final int HIT_FRAME             = 2; // frame ke-3 (index 2) = momen pukulan kena

    // ── Mati (nggak ada anim dead, jadi fade out) ──
    private int dyingTimer = 0;
    private static final int DEATH_FADE_FRAMES = 30; // 0.5 detik @60fps

    // ── Wander ──
    public Rectangle wanderArea = null;
    private int wanderTimer     = 0;
    private int wanderIdleTimer = 0;
    private static final Random RNG = new Random();

    // ── Respawn (spawnX / spawnY pakai punya Entity) ──
    private boolean isSpawnSet   = false;
    private boolean active       = true;   // pengganti "alive" (biar gak nabrak field Entity.alive)
    private int respawnCounter   = 0;
    private static final int RESPAWN_DELAY = 20 * 60;

    // ── Combat ──
    private int attackCd                     = 0;
    private static final int ATTACK_COOLDOWN_MAX = 90;
    private static final int ATTACK_DAMAGE       = 80;
    private static final int ATTACK_RANGE        = 55;   // jarak pusat-ke-pusat buat mulai nyerang
    private static final int DETECTION_RANGE     = 300;  // lewat ini, Golemite nyerah ngejar
    private static final int ATTACK_REACH        = 45;   // panjang hitbox pukulan
    private static final int ATTACK_SPREAD       = 24;   // setengah lebar hitbox pukulan
    private boolean damageDealtThisSwing         = false;

    // ── Tampilan (sesuaikan dengan ukuran sprite kau) ──
    private static final int DRAW_SIZE_MULT = 3;   // ukuran gambar = tileSize * ini
    
    private static final double SPRITE_LOWER = 0.11; // fraksi dari drawSize. 0 = posisi lama, makin gede makin turun

    // ── Efek kena pukul: badan putih sekejap ──
    private static final int HIT_FLASH_FRAMES = 5;   // 5 frame @40 FPS = 0,125 detik
    private int whiteFlashTimer = 0;                 // > 0 = lagi putih

    public Golemite(GamePanel gp) {
        super(gp);
        this.maxLife   = 3000;
        this.life      = maxLife;
        this.speed     = 1.0;
        this.direction = "down";
        this.solidArea = new Rectangle(14, 28, 20, 20);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
        this.getExpValue = 400;
        loadImages();
    }

    public boolean isAlive() {
        return active;
    }

    /** Golemite pasif sampai dipukul; true kalau lagi ngamuk (ngejar / mukul). */
    public boolean isEnraged() {
        return state == GolemiteState.CHASE || state == GolemiteState.ATTACK;
    }
    
    @Override
    public int getSortY() {
        // pakai solidAreaDefaultY, bukan solidArea.y, karena solidArea.y dipindah ke -9999
        // pas golemite mati. Kalau gak, dia loncat ke urutan paling belakang pas fade out.
        return this.y + solidAreaDefaultY + solidArea.height;
    }

    // ────────────────────────────────────────────────────────────
    //  LOAD SPRITE
    // ────────────────────────────────────────────────────────────
    private static synchronized void loadImages() {
        if (imagesLoaded) return;

        for (int d = 0; d < 4; d++) {
            for (int i = 0; i < WALK_FRAMES; i++) {
                WALK[d][i] = loadImage("golemite" + DIR_NAMES[d] + "Walk (" + (i + 1) + ").png");
            }
            for (int i = 0; i < ATTACK_FRAMES; i++) {
                PUNCH[d][i] = loadImage("golemite" + DIR_NAMES[d] + "Punch (" + (i + 1) + ").png");
            }
        }

        imagesLoaded = true;
        Main.Log.d("[Golemite] Selesai load sprite.");
    }

    /** Dipanggil GolemiteMinion supaya sprite pasti sudah ke-load. */
    public static void preloadImages() { loadImages(); }

    /** Frame jalan Golemite (arah: 0 depan, 1 belakang, 2 kiri, 3 kanan). Dipakai bentuk Golemite milik player. */
    public static BufferedImage walkFrame(int dir, int index) {
        loadImages();
        return WALK[dir][Math.floorMod(index, WALK_FRAMES)];
    }

    /** Frame pukul Golemite (arah sama seperti walkFrame). */
    public static BufferedImage punchFrame(int dir, int index) {
        loadImages();
        return PUNCH[dir][Math.min(Math.max(0, index), ATTACK_FRAMES - 1)];
    }

    /** dirIdx: 0 = down/front, 1 = up/back, 2 = left, 3 = right */
    public static BufferedImage getWalkFrame(int dirIdx, int frame) {
        loadImages();
        return WALK[dirIdx][Math.floorMod(frame, WALK_FRAMES)];
    }

    public static BufferedImage getPunchFrame(int dirIdx, int frame) {
        loadImages();
        return PUNCH[dirIdx][Math.max(0, Math.min(frame, ATTACK_FRAMES - 1))];
    }

    private static BufferedImage loadImage(String fileName) {
        try (InputStream is = Golemite.class.getResourceAsStream("/Aset/" + fileName)) {
            if (is == null) {
                System.out.println("[Golemite] File tidak ketemu: /Aset/" + fileName);
                return null;
            }
            return ImageIO.read(is);
        } catch (Exception e) {
            System.out.println("[Golemite] Gagal load " + fileName + ": " + e.getMessage());
            return null;
        }
    }

    private int dirIndex() {
        switch (direction) {
            case "up":    return 1;
            case "left":  return 2;
            case "right": return 3;
            default:      return 0; // "down"
        }
    }

    // ────────────────────────────────────────────────────────────
    //  TARGET
    // ────────────────────────────────────────────────────────────
    private Entity findNearestThreat() {
        return MinionTargeting.findNearestTarget(gp, this, DETECTION_RANGE);
    }

    private double distCenterToCenter(Entity a, Entity b) {
        int acx = a.x + a.solidArea.x + a.solidArea.width  / 2;
        int acy = a.y + a.solidArea.y + a.solidArea.height / 2;
        int bcx = b.x + b.solidArea.x + b.solidArea.width  / 2;
        int bcy = b.y + b.solidArea.y + b.solidArea.height / 2;
        int dx = acx - bcx, dy = acy - bcy;
        return Math.sqrt(dx * dx + dy * dy);
    }

    // ───────────────────────── Suara ─────────────────────────

    private SFX.Sfx.Mood soundMood() {
        if (!active) return SFX.Sfx.Mood.GONE;
        switch (state) {
            case DYING: case DEAD: return SFX.Sfx.Mood.DYING;
            case CHASE: return SFX.Sfx.Mood.HUNT;
            case ATTACK: return SFX.Sfx.Mood.ATTACK;
            default: return SFX.Sfx.Mood.CALM;
        }
    }

    // ────────────────────────────────────────────────────────────
    //  UPDATE
    // ────────────────────────────────────────────────────────────
    @Override
    public void update() {
        SFX.Sfx.watch(gp, this, "golemite", soundMood());
        if (!isSpawnSet) { spawnX = x; spawnY = y; isSpawnSet = true; }

        if (whiteFlashTimer > 0) whiteFlashTimer--;

        // ── 1. Mati & respawn ──
        if (!active) {
            respawnCounter++;
            if (respawnCounter >= RESPAWN_DELAY) respawnGolemite();
            return;
        }

        if (life <= 0 && state != GolemiteState.DYING) {
            state       = GolemiteState.DYING;
            dyingTimer  = 0;
            isKnockback = false;
            kbReturning = false;
            solidArea.x = -9999;
            solidArea.y = -9999;
            return;
        }

        if (state == GolemiteState.DYING) {
            updateDying();
            return;
        }

        // Kena pukul: kedorong dikit lalu balik. Selama itu AI berhenti sebentar (biar gerakannya gak tabrakan),
        // KECUALI lagi mukul (ATTACK): pas itu dia emang diem di tempat, jadi animasinya tetap jalan (gak diinterupsi).
        if (isKnockback) {
            updateKnockback();
            if (state != GolemiteState.ATTACK) return;
        }

        if (attackCd > 0) attackCd--;

        // ── 2. Hitung jarak ke target ──
        Entity target = findNearestThreat();

        int gCX   = x + solidArea.x + solidArea.width  / 2;
        int gCY   = y + solidArea.y + solidArea.height / 2;
        int tCX   = target.x + target.solidArea.x + target.solidArea.width  / 2;
        int tCY   = target.y + target.solidArea.y + target.solidArea.height / 2;
        int distX = tCX - gCX;
        int distY = tCY - gCY;
        double dist = Math.sqrt(distX * distX + distY * distY);

        if (state == GolemiteState.CHASE || state == GolemiteState.ATTACK) {
            if (Math.abs(distX) > Math.abs(distY)) direction = distX > 0 ? "right" : "left";
            else direction = distY > 0 ? "down" : "up";
        }

        int dx = 0, dy = 0;
        boolean wantsToMove = false;

        // ── 3. State machine ──
        switch (state) {

            case IDLE:
                walkFrameIndex = 0;
                walkAnimTimer  = 0;
                wanderIdleTimer++;
                if (wanderIdleTimer >= 120) {
                    wanderIdleTimer = 0;
                    pickNewWanderDirection();
                    state = GolemiteState.WANDER;
                }
                break;

            case WANDER:
                updateWalkAnim();
                wantsToMove = true;
                wanderTimer--;
                if (wanderTimer <= 0) {
                    state           = GolemiteState.IDLE;
                    wanderIdleTimer = 0;
                }
                break;

            case CHASE:
                if (dist <= ATTACK_RANGE && attackCd == 0) {
                    state                = GolemiteState.ATTACK;
                    atkFrameIndex        = 0;
                    atkAnimTimer         = 0;
                    damageDealtThisSwing = false;
                } else if (dist > DETECTION_RANGE) {
                    state           = GolemiteState.IDLE;
                    wanderIdleTimer = 0;
                } else {
                    updateWalkAnim();
                    wantsToMove = true;
                }
                break;

            case ATTACK:
                atkAnimTimer++;
                if (atkAnimTimer >= ATTACK_FRAME_DURATION) {
                    atkAnimTimer = 0;
                    atkFrameIndex++;

                    if (atkFrameIndex == HIT_FRAME && !damageDealtThisSwing) {
                        gp.playSE("GolemPunch.wav"); // ganti / hapus kalau mau suara sendiri
                        hitTarget(target, dist);
                        damageDealtThisSwing = true;
                    }
                    if (atkFrameIndex >= ATTACK_FRAMES) {
                        atkFrameIndex = 0;
                        attackCd      = ATTACK_COOLDOWN_MAX;
                        state         = GolemiteState.CHASE;
                    }
                }
                break;

            case DYING:
            case DEAD:
                break;
        }

        // ── 4. Gerak + collision (per sumbu, sama seperti Golem) ──
        if (wantsToMove) {
            if (state == GolemiteState.CHASE) {
                int xStep = 0, yStep = 0;
                if (distX > 0) xStep = 1; else if (distX < 0) xStep = -1;
                if (distY > 0) yStep = 1; else if (distY < 0) yStep = -1;

                double moveSpeed = (xStep != 0 && yStep != 0) ? speed * 0.707 : speed;
                dx = (int) Math.round(xStep * moveSpeed);
                dy = (int) Math.round(yStep * moveSpeed);

            } else if (state == GolemiteState.WANDER) {
                switch (direction) {
                    case "up":    dy = -(int) speed; break;
                    case "down":  dy =  (int) speed; break;
                    case "left":  dx = -(int) speed; break;
                    case "right": dx =  (int) speed; break;
                }
            }

            boolean outOfWanderArea = false;
            if (state == GolemiteState.WANDER && wanderArea != null) {
                int nextCX = x + dx + solidArea.x + solidArea.width  / 2;
                int nextCY = y + dy + solidArea.y + solidArea.height / 2;
                if (!wanderArea.contains(nextCX, nextCY)) outOfWanderArea = true;
            }

            if (outOfWanderArea) {
                state           = GolemiteState.IDLE;
                wanderIdleTimer = 0;
            } else {

                boolean isBlockedX = false;
                boolean isBlockedY = false;

                if (dx != 0) {
                    String tempDir = direction;
                    direction = dx > 0 ? "right" : "left";

                    this.collisionOn = false;
                    checkWorldCollision(dx, 0);
                    gp.colision.checkEntity(this, gp.player, dx, 0);
                    checkEntityListCollision(dx, 0);

                    if (!this.collisionOn) x += dx;
                    else isBlockedX = true;

                    direction = tempDir;
                }

                if (dy != 0) {
                    String tempDir = direction;
                    direction = dy > 0 ? "down" : "up";

                    this.collisionOn = false;
                    checkWorldCollision(0, dy);
                    gp.colision.checkEntity(this, gp.player, 0, dy);
                    checkEntityListCollision(0, dy);

                    if (!this.collisionOn) y += dy;
                    else isBlockedY = true;

                    direction = tempDir;
                }

                if ((dx != 0 && isBlockedX) || (dy != 0 && isBlockedY)) {
                    state           = GolemiteState.IDLE;
                    wanderIdleTimer = 0;
                    walkFrameIndex  = 0;
                    walkAnimTimer   = 0;
                }
            }
        }
    }

    private void pickNewWanderDirection() {
        String[] dirs = {"up", "down", "left", "right"};
        direction   = dirs[RNG.nextInt(4)];
        wanderTimer = 40 + RNG.nextInt(60);
    }

    // ────────────────────────────────────────────────────────────
    //  COMBAT
    // ────────────────────────────────────────────────────────────
    private void hitTarget(Entity target, double dist) {
        if (dist > ATTACK_RANGE * 1.5) return;

        Rectangle attackBox = getAttackBox();
        Rectangle targetBox = new Rectangle(
            target.x + target.solidArea.x, target.y + target.solidArea.y,
            target.solidArea.width, target.solidArea.height);

        if (attackBox != null && attackBox.intersects(targetBox)) {
            dealDamage(target, ATTACK_DAMAGE);
            if (target instanceof player) ((player) target).applyKnockback(direction);
        }
    }

    private void dealDamage(Entity target, int dmg) {
        if (target instanceof Guardian) {
            ((Guardian) target).takeDamageFromMonster(dmg, this);
        } else if (target instanceof RoyalWizard) {
            ((RoyalWizard) target).takeDamageFromMonster(dmg, this);
        } else if (target instanceof player) {
            ((player) target).takeDamageFrom(dmg, this);
        } else if (target instanceof GolemMinion) {
            ((GolemMinion) target).takeDamage(dmg);
        } else if (target instanceof Juggernaut) {
            ((Juggernaut) target).takeDamageFromMonster(dmg, this);
        } else if (target instanceof Nyx) {
            ((Nyx) target).takeDamageFromMonster(dmg, this);
        } else if (target instanceof Pendekar) {
                ((Pendekar) target).takeDamageFromMonster(dmg, this);
            } else if (target instanceof Hellflame) {
            ((Hellflame) target).takeDamageFromMonster(dmg, this);
            } else if (target instanceof Entitas.Elf) {
            ((Entitas.Elf) target).takeDamageFromMonster(dmg, this);
            } else if (target instanceof Entitas.KnifeThrower) {
            ((Entitas.KnifeThrower) target).takeDamageFromMonster(dmg, this);
            } else if (target instanceof Entitas.SwordTaoist) {
            ((Entitas.SwordTaoist) target).takeDamageFromMonster(dmg, this);
        }
    }

    private Rectangle getAttackBox() {
        int cx = x + solidArea.x + solidArea.width  / 2;
        int cy = y + solidArea.y + solidArea.height / 2;

        switch (direction) {
            case "up":    return new Rectangle(cx - ATTACK_SPREAD, cy - solidArea.height / 2 - ATTACK_REACH, ATTACK_SPREAD * 2, ATTACK_REACH);
            case "down":  return new Rectangle(cx - ATTACK_SPREAD, cy + solidArea.height / 2,                ATTACK_SPREAD * 2, ATTACK_REACH);
            case "left":  return new Rectangle(cx - solidArea.width / 2 - ATTACK_REACH, cy - ATTACK_SPREAD, ATTACK_REACH, ATTACK_SPREAD * 2);
            case "right": return new Rectangle(cx + solidArea.width / 2,                cy - ATTACK_SPREAD, ATTACK_REACH, ATTACK_SPREAD * 2);
        }
        return null;
    }

    private void checkEntityListCollision(int dx, int dy) {
        if (this.collisionOn) return;

        // Di dalam domain (GolemHide): jangan numpuk sama golem besar
        if (gp.gameState == GamePanel.GameState.DOMAIN && gp.domainManager != null) {
            for (Golem g : gp.domainManager.getGolems()) {
                if (!g.isAlive()) continue;
                gp.colision.checkEntity(this, g, dx, dy);
                if (this.collisionOn) return;
            }
        }

        if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
            for (Entity m : gp.deathTotemManager.getMinions()) {
                if (m == null || !(m instanceof GolemMinion)) continue;
                if (!((GolemMinion) m).isAlive()) continue;
                gp.colision.checkEntity(this, m, dx, dy);
                if (this.collisionOn) return;
            }
        }

        if (gp.monsters != null) {
            for (Entity m : gp.monsters) {
                if (m == null || m == this || m.isDead) continue;
                if (!(m instanceof monster)) continue;
                gp.colision.checkEntity(this, m, dx, dy);
                if (this.collisionOn) return;
            }
        }
    }

    // ────────────────────────────────────────────────────────────
    //  ANIMASI / DEATH / RESPAWN
    // ────────────────────────────────────────────────────────────
    private void updateWalkAnim() {
        walkAnimTimer++;
        if (walkAnimTimer >= WALK_FRAME_DURATION) {
            walkAnimTimer  = 0;
            walkFrameIndex = (walkFrameIndex + 1) % WALK_FRAMES;
        }
    }

    private void updateDying() {
        dyingTimer++;
        if (dyingTimer >= DEATH_FADE_FRAMES) {
            finalizeDeath();
        }
    }

    private void finalizeDeath() {
        active         = false;
        state          = GolemiteState.DEAD;
        respawnCounter = 0;
        // isDead sengaja nggak di-set true, sama seperti Golem.
        gp.player.killMonster(this);
    }

    public void respawnGolemite() {
        active               = true;
        isDead               = false;
        life                 = maxLife;
        x                    = spawnX;
        y                    = spawnY;
        state                = GolemiteState.IDLE;
        direction            = "down";
        walkFrameIndex       = 0;
        walkAnimTimer        = 0;
        atkFrameIndex        = 0;
        atkAnimTimer         = 0;
        attackCd             = 0;
        respawnCounter       = 0;
        dyingTimer           = 0;
        whiteFlashTimer      = 0;
        isKnockback          = false;
        kbReturning          = false;
        wanderTimer          = 0;
        wanderIdleTimer      = 0;
        damageDealtThisSwing = false;
        solidArea.x          = solidAreaDefaultX;
        solidArea.y          = solidAreaDefaultY;
    }

    // ────────────────────────────────────────────────────────────
    //  DAMAGE
    // ────────────────────────────────────────────────────────────
    @Override
    public void takeDamage(int dmg) {
        if (!active || state == GolemiteState.DYING || state == GolemiteState.DEAD) return;
        life -= dmg;
        SFX.Sfx.hit(gp, this, "golemite", life <= 0);
        whiteFlashTimer = HIT_FLASH_FRAMES;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);
        // Kalau lagi mukul, jangan diinterupsi — biarin animasinya selesai.
        if (state != GolemiteState.ATTACK) {
            state = GolemiteState.CHASE;
        }
    }

    // Jaga-jaga kalau player manggil versi 2 parameter (punya Entity)
    @Override
    public void takeDamage(int dmg, player attacker) {
        takeDamage(dmg);
    }

    @Override
    public void takeDamageFromGuardian(int dmg, Guardian attacker) {
        takeDamage(dmg);
    }

    // ────────────────────────────────────────────────────────────
    //  KNOCKBACK — kedorong dikit, terus balik ke titik tempat dia kena pukul (sama kayak Skeleton).
    //  Dipanggil SETELAH takeDamage() oleh yang mukul:   gl.takeDamage(dmg);  gl.knockbackFrom(this);
    //  Golem gede sengaja gak punya ini (dia berat).
    // ────────────────────────────────────────────────────────────
    private static final int KNOCKBACK_DISTANCE  = 8;   // px, jarak dorongan maksimal dari titik kena pukul
    private static final int KNOCKBACK_OUT_STEP  = 4;   // px/frame pas kedorong   (8 / 4 = 2 frame)
    private static final int KNOCKBACK_BACK_STEP = 2;   // px/frame pas balik      (8 / 2 = 4 frame)

    private int kbOriginX, kbOriginY;     // titik tempat dia kena pukul = tempat balik
    private int kbTargetX, kbTargetY;     // ujung dorongan
    private boolean kbReturning = false;  // false = lagi kedorong, true = lagi balik ke titik asal

    /** Dorong sedikit menjauh dari attacker, lalu balik ke titik awal. Arah dorong dari posisi relatif, bukan arah hadap attacker. */
    public void knockbackFrom(Entity attacker) {
        if (attacker == null || !active || life <= 0
                || state == GolemiteState.DYING || state == GolemiteState.DEAD) return;

        int aCX = attacker.x + attacker.solidArea.x + attacker.solidArea.width  / 2;
        int aCY = attacker.y + attacker.solidArea.y + attacker.solidArea.height / 2;
        int sCX = x + solidArea.x + solidArea.width  / 2;
        int sCY = y + solidArea.y + solidArea.height / 2;
        int dx = sCX - aCX;
        int dy = sCY - aCY;

        String pushDir;
        if (dx == 0 && dy == 0) {
            pushDir = (attacker.direction != null) ? attacker.direction : "down";
        } else if (Math.abs(dx) > Math.abs(dy)) {
            pushDir = dx > 0 ? "right" : "left";
        } else {
            pushDir = dy > 0 ? "down" : "up";
        }

        // Kena pukul lagi pas masih kedorong / lagi balik: titik asalnya tetap yang pertama (gak melorot).
        if (!isKnockback) { kbOriginX = x; kbOriginY = y; }

        applyKnockback(pushDir); // dari Entity: set isKnockback + arah dorong (arah hadap Golemite gak diubah)
        kbTargetX = kbOriginX + knockbackDirectionX * KNOCKBACK_DISTANCE;
        kbTargetY = kbOriginY + knockbackDirectionY * KNOCKBACK_DISTANCE;
        kbReturning = false;
    }

    private void updateKnockback() {
        int goalX = kbReturning ? kbOriginX : kbTargetX;
        int goalY = kbReturning ? kbOriginY : kbTargetY;
        int step  = kbReturning ? KNOCKBACK_BACK_STEP : KNOCKBACK_OUT_STEP;

        // maju ke titik tujuan, gak boleh kelewatan
        int dx = Integer.compare(goalX, x) * Math.min(step, Math.abs(goalX - x));
        int dy = Integer.compare(goalY, y) * Math.min(step, Math.abs(goalY - y));

        if (dx != 0 || dy != 0) {
            // cek tabrakan sama persis kayak jalan biasa: dunia, player, entity lain
            this.collisionOn = false;
            checkWorldCollision(dx, dy);
            gp.colision.checkEntity(this, gp.player, dx, dy);
            checkEntityListCollision(dx, dy);

            if (this.collisionOn) {
                this.collisionOn = false;
                // mentok: kalau lagi kedorong, langsung balik; kalau lagi balik, berhenti di situ
                if (kbReturning) endKnockback(); else kbReturning = true;
                return;
            }
            x += dx;
            y += dy;
        }

        if (x == goalX && y == goalY) {
            if (kbReturning) endKnockback();   // udah balik ke titik awal
            else kbReturning = true;           // udah sampai ujung dorongan, sekarang balik
        }
    }

    private void endKnockback() {
        isKnockback = false;
        knockbackCounter = 0;
        kbReturning = false;
    }

    // ────────────────────────────────────────────────────────────
    //  DRAW
    // ────────────────────────────────────────────────────────────
    @Override
    public void draw(Graphics2D g2) {
        if (!active || state == GolemiteState.DEAD) return;

        int drawSize = gp.tileSize * DRAW_SIZE_MULT;
        int sx = x - gp.player.x + gp.player.screenX;
        int sy = y - gp.player.y + gp.player.screenY;

        if (sx + drawSize < gp.viewMinX() - drawSize || sx > gp.viewMaxX() + drawSize ||
            sy + drawSize < gp.viewMinY() - drawSize || sy > gp.viewMaxY() + drawSize) return;

        // gambar dipusatkan di atas tile Golemite
        int offset = (drawSize - gp.tileSize) / 2;
        int drawX  = sx - offset;
        int drawY  = sy - offset;                                // patokan bayangan (posisi "tanah")
        int spriteY = drawY + (int) (drawSize * SPRITE_LOWER);   // sprite diturunin dari sini
        
        

        float fade = 1f;
        if (state == GolemiteState.DYING) {
            fade = Math.max(0f, 1f - (float) dyingTimer / DEATH_FADE_FRAMES);
        }

        Composite oldComp = g2.getComposite();

        // ── Bayangan ──
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.40f * fade));
        g2.setColor(Color.BLACK);
        int shadowW = (int) (drawSize * 0.55);
        int shadowH = shadowW / 4;
        Gfx.Fx.oval(g2, drawX + drawSize / 2 - shadowW / 2,
                    drawY + drawSize - shadowH - drawSize / 7,
                    shadowW, shadowH);

        // ── Sprite ──
        int d = dirIndex();
        BufferedImage img;
        if (state == GolemiteState.ATTACK) {
            img = PUNCH[d][Math.min(atkFrameIndex, ATTACK_FRAMES - 1)];
        } else {
            // IDLE = diam di walk frame pertama
            int f = (state == GolemiteState.CHASE || state == GolemiteState.WANDER) ? walkFrameIndex : 0;
            img = WALK[d][f];
        }

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, fade));
        if (img != null) {
            Gfx.Fx.sprite(g2, whiteFlashTimer > 0 ? HitFlash.whiteVersion(img) : img, drawX, spriteY, drawSize, drawSize);   // <- spriteY
        } else {
            g2.setColor(new Color(100, 100, 100, 200));
            g2.fillRect(drawX, spriteY, drawSize, drawSize);               // <- spriteY
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            g2.drawString("GOLEMITE", drawX + 4, spriteY + drawSize / 2);  // <- spriteY
        }
        g2.setComposite(oldComp);

        // ── HP bar ──
        if (Main.GameSettings.showEnemyHealthBars() && state != GolemiteState.DYING && life < maxLife) {
            int barW   = 40, barH = 5;
            int hpFill = (int) ((double) life / maxLife * barW);
            int barX   = drawX + drawSize / 2 - barW / 2;
            int barY   = drawY + 12; // naik/turunin sesuai tinggi sprite
            g2.setColor(Color.DARK_GRAY);
            g2.fillRect(barX, barY, barW, barH);
            g2.setColor(new Color(200, 50, 50));
            g2.fillRect(barX, barY, hpFill, barH);
        }
    }
    
    private void checkWorldCollision(int dx, int dy) {
        if (gp.gameState == GamePanel.GameState.DOMAIN) {
            Rectangle next = new Rectangle(x + solidArea.x + dx, y + solidArea.y + dy,
                                           solidArea.width, solidArea.height);
            if (gp.domainManager != null && gp.domainManager.checkCollision(next)) {
                collisionOn = true;
            }
        } else {
            gp.colision.checkTile(this);
            gp.colision.checkObject(this, dx, dy);
        }
    }
}