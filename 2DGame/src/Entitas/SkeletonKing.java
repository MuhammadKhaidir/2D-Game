package Entitas;

import Item.ItemManager;
import SFX.SoundManager;
import Tamed.GolemMinion;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Paint;
import Main.GamePanel;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.ArrayList;
import java.util.List;

public class SkeletonKing extends Entity {

    // ══════════════════════════════════════════════════════
    //  STATIC IMAGE CACHE — dimuat sekali, dipakai semua instance
    // ══════════════════════════════════════════════════════
    private static BufferedImage[] S_walkFront = new BufferedImage[6];
    private static BufferedImage[] S_walkBack  = new BufferedImage[6];
    private static BufferedImage[] S_walkLeft  = new BufferedImage[6];
    private static BufferedImage[] S_walkRight = new BufferedImage[6];

    private static BufferedImage[] S_idleFront = new BufferedImage[2];
    private static BufferedImage[] S_idleBack  = new BufferedImage[2];
    private static BufferedImage[] S_idleLeft  = new BufferedImage[2];
    private static BufferedImage[] S_idleRight = new BufferedImage[2];

    private static BufferedImage[] S_attackFront = new BufferedImage[7];
    private static BufferedImage[] S_attackBack  = new BufferedImage[7];
    private static BufferedImage[] S_attackLeft  = new BufferedImage[7];
    private static BufferedImage[] S_attackRight = new BufferedImage[7];
    
    private final SoundManager sfx = new SoundManager();

    // ── Serangan: kepalanya sendiri mundur ancang-ancang, lalu menerjang (mirip pedang Sword Taoist, tapi lebih lambat) ──
    private static final int WINDUP = 30;            // tick membidik
    private static final double DASH_SPEED = 8, OVERSHOOT = 80, DASH_MAX = 340;
    private int dashTick;
    private double dashAngle, dashLeft, moveX, moveY;
    private static final BufferedImage[] head = new BufferedImage[4];   // down, up, left, right
    private static final String[] DIRS = { "down", "up", "left", "right" };
    private int floatTick = 0;

    // ══════════════════════════════════════════════════════
    //  SKILL: SKELETON HAND — trigger tiap 10 detik
    // ══════════════════════════════════════════════════════
    private int handSkillTimer = 0;
    private final int HAND_SKILL_INTERVAL = 600; // 10 detik @ 60 FPS
    private final int HAND_SKILL_COUNT = 5;
    private final int HAND_SKILL_DAMAGE = 200;
    private final int HAND_SPAWN_INTERVAL = 25;  // jeda antar munculnya tiap tangan (~0.4 detik) — biar berurutan "ngejer"
    private final int HAND_SPAWN_JITTER = 50;    // NEW: diperbesar dari 20 -> 50, biar sebaran posisi tangan gak numpuk persis di player
    private final int HAND_RETURN_RADIUS = 150;  // radius King muncul lagi di sekitar player
    private final int HAND_RETURN_SAFE_BUFFER = 10; // NEW: jarak aman ekstra biar King gak overlap hitbox player pas muncul lagi

    private int handsSpawnedCount = 0;
    private int handSpawnSeqTimer = 0;

    private List<SkeletonHand> activeHands = new ArrayList<>();

    private int vanishFrameIndex = 0, vanishAnimTimer = 0; // menghilang: maju dari frame 0
    private int returnFrameIndex = 6, returnAnimTimer = 0; // muncul lagi: mundur dari frame 6
    // ── Semua delay animasi muncul/ngilang disamain & dipercepat (dulu semua 10, RETURN sempet 7) ──
    private final int RETURN_FRAME_DELAY = 5; // dipercepat dari 7 -> 5, animasi muncul lagi abis skill
    private final int SPAWN_FRAME_DELAY = 5;  // dipercepat dari 10 -> 5, animasi spawn awal boss
    private final int VANISH_FRAME_DELAY = 5; // dipercepat dari 10 -> 5, animasi ngilang buat skill
    private final int DEATH_FRAME_DELAY = 5;  // NEW: dipercepat dari 10 -> 5, animasi ngilang karna mati

    // Dead CUMA Front/Left/Right, gak ada Back
    private static BufferedImage[] S_deadFront = new BufferedImage[7];
    private static BufferedImage[] S_deadLeft  = new BufferedImage[7];
    private static BufferedImage[] S_deadRight = new BufferedImage[7];

    private static boolean imagesLoaded = false;

    public static synchronized void preloadImages() {
        if (imagesLoaded) return;
        try {
            Class<?> cls = SkeletonKing.class;
            for (int i = 0; i < 6; i++) {
                int f = i + 1;
                S_walkFront[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingFrontWalk (" + f + ").png"));
                S_walkBack[i]  = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingBackWalk ("  + f + ").png"));
                S_walkLeft[i]  = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingLeftWalk ("  + f + ").png"));
                S_walkRight[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingRightWalk (" + f + ").png"));
            }
            for (int i = 0; i < 2; i++) {
                int f = i + 1;
                S_idleFront[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingFrontIdle (" + f + ").png"));
                S_idleBack[i]  = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingBackIdle ("  + f + ").png"));
                S_idleLeft[i]  = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingLeftIdle ("  + f + ").png"));
                S_idleRight[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingRightIdle (" + f + ").png"));
            }
            for (int i = 0; i < 7; i++) {
                int f = i + 1;
                S_attackFront[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingFrontAttack (" + f + ").png"));
                S_attackBack[i]  = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingBackAttack ("  + f + ").png"));
                S_attackLeft[i]  = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingLeftAttack ("  + f + ").png"));
                S_attackRight[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingRightAttack (" + f + ").png"));
            }
            for (int i = 0; i < 7; i++) {
                int f = i + 1;
                S_deadFront[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingFrontDead (" + f + ").png"));
                S_deadLeft[i]  = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingLeftDead ("  + f + ").png"));
                S_deadRight[i] = ImageIO.read(cls.getResourceAsStream("/Aset/SkeletonKingRightDead (" + f + ").png"));
            }
            imagesLoaded = true;
            Main.Log.d("[SkeletonKing] Semua gambar berhasil di-preload.");

            // NEW: preload asset skill Skeleton Hand bareng-bareng juga
            SkeletonHand.preloadImages();
        } catch (Exception e) {
            System.out.println("[SkeletonKing] Gagal preload gambar: " + e.getMessage());
        }
    }

    // ── State machine ──
    private enum KingState { IDLE, WALK, ATTACK, DEATH, SPAWNING, HAND_VANISH, HAND_HIDDEN, HAND_RETURN }
    private KingState state = KingState.IDLE;

    private int walkFrameIndex = 0, walkAnimTimer = 0;
    private int idleFrameIndex = 0, idleAnimTimer = 0;
    private final int IDLE_FRAME_DELAY = 30; // 2 frame idle, ganti tiap 30 tick (~0.5 detik)
    private int attackFrameIndex = 0, attackTimer = 0, attackCooldown = 0;
    private final int ATTACK_FRAME_DELAY = 6; // dulu 6 (2x lebih lambat = lebih smooth)
    private boolean hasHitThisSwing = false;

    private int deathFrameIndex = 0, deathAnimTimer = 0;
    private boolean deathAnimDone = false;
    private boolean dropped = false;
    
    private int spawnFrameIndex = 6;
    private int spawnAnimTimer = 0;
    private boolean spawnAnimDone = false;

    // NOTE: ini nge-shadow Entity.alive, sengaja ngikutin pola Skeleton.java.
    // Kalau kelas lain mau cek boss masih hidup, WAJIB cast ke SkeletonKing dulu.
    public boolean alive = true;

    public int attackDamage = 100;
    public int detectionRange = 260;
    public int attackRange = 240;   // jarak tembak pedang (~5 tile)

    // ── Mode penyerbu kastil (CastleNightRaid) ──
    private boolean castleRaider = false;
    private RaiderPathing raidPath;

    // ── Target lock: bisa Player, bisa juga GolemMinion (siapa yang paling deket) ──
    private Entity currentTarget = null;

    private final int drawScale = 5; // Boss digambar gede — tier boss

    public SkeletonKing(GamePanel gp) {
        super(gp);
        this.maxLife = 10000;
        this.life = maxLife;
        this.speed = 1.2;
        this.direction = "down";

        // ══════════════════════════════════════════════════════
        //  solidArea: lebar PERSIS 1 tileSize (biar center di anchor visual, offsetX = 0),
        //  tinggi ditaruh di area bawah sprite (kaki), bukan ngambang di tengah/atas.
        // ══════════════════════════════════════════════════════
        int hbWidth   = gp.tileSize;
        int hbHeight  = (int) (gp.tileSize * 1.2);
        int hbOffsetX = 0;                       // center: (tileSize/2) - (hbWidth/2) == 0 karena hbWidth == tileSize
        int hbOffsetY = (int) (gp.tileSize * 1.0); // taruh di area bawah sprite (kaki)
        this.solidArea = new Rectangle(hbOffsetX, hbOffsetY, hbWidth, hbHeight);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
        this.getExpValue = 5000;
    }

    /** Boss raid kastil: targetnya cuma Guardian pos istana, tanpa skill tangan / summon. */
    public void configureCastleRaid(int worldX, int worldY) {
        castleRaider = true;
        x = spawnX = worldX;
        y = spawnY = worldY;
        raidPath = new RaiderPathing(gp, this);
    }

    public boolean isCastleRaidRaider() { return castleRaider; }

    public boolean isCastleRaidAnimationDone() { return castleRaider && deathAnimDone; }

    private Entity findNearestCastleGuard() {
        // penyerbu juga nyerang player & semua yang baik, bukan cuma penjaga pos
        if (gp.inOutsideWorld()) return Tamed.MinionTargeting.findNearestTarget(gp, this);
        Entity nearest = null;
        double best = Double.MAX_VALUE;
        if (gp.guardians != null) {
            for (Guardian guard : gp.guardians) {
                if (guard == null || !guard.isStationed() || guard.isHostile()
                        || guard.isDead || guard.life <= 0 || guard.solidArea == null) continue;
                double d = Tamed.MinionTargeting.distance(this, guard);
                if (d < best) { best = d; nearest = guard; }
            }
        }
        if (gp.inOutsideWorld() && gp.nyx != null && gp.nyx.isAlive() && gp.nyx.solidArea != null) {
            double d = Tamed.MinionTargeting.distance(this, gp.nyx);
            if (d < best) { best = d; nearest = gp.nyx; }
        }
        // Raid juga bisa memilih Juggernaut sebagai defender, bukan cuma Guardian pos.
        if (gp.inOutsideWorld() && gp.juggernaut != null && gp.juggernaut.isAlive()
                && gp.juggernaut.solidArea != null) {
            double d = Tamed.MinionTargeting.distance(this, gp.juggernaut);
            if (d < best) { best = d; nearest = gp.juggernaut; }
        }
        if (gp.inOutsideWorld() && Tamed.MinionTargeting.heroTargetable(gp, gp.hellflame)) {
            double d = Tamed.MinionTargeting.distance(this, gp.hellflame);
            if (d < best) { best = d; nearest = gp.hellflame; }
        }
        if (gp.inOutsideWorld() && Tamed.MinionTargeting.heroTargetable(gp, gp.swordTaoist)) {
            double d = Tamed.MinionTargeting.distance(this, gp.swordTaoist);
            if (d < best) { best = d; nearest = gp.swordTaoist; }
        }
        if (gp.inOutsideWorld() && Tamed.MinionTargeting.heroTargetable(gp, gp.elf)) {
            double d = Tamed.MinionTargeting.distance(this, gp.elf);
            if (d < best) { best = d; nearest = gp.elf; }
        }
        if (gp.inOutsideWorld() && Tamed.MinionTargeting.heroTargetable(gp, gp.knifeThrower)) {
            double d = Tamed.MinionTargeting.distance(this, gp.knifeThrower);
            if (d < best) { best = d; nearest = gp.knifeThrower; }
        }
        return nearest;
    }

    @Override
    public void update() {
        floatTick++;
    	 if (state == KingState.SPAWNING) { updateSpawnAnimation(); return; }
        if (state == KingState.DEATH) { updateDeathAnimation(); return; }

        // ── Skill Skeleton Hand: vanish -> hidden (tangan aktif) -> return ──
        if (state == KingState.HAND_VANISH) { updateActiveHands(); updateHandVanish(); return; }
        if (state == KingState.HAND_HIDDEN) { updateActiveHands(); updateHandSpawnSequence(); checkHandSkillDone(); return; }
        if (state == KingState.HAND_RETURN) { updateHandReturn(); return; }

        if (!alive) return;

        if (life <= 0) {
            alive = false;
            state = KingState.DEATH;
            deathFrameIndex = 0; deathAnimTimer = 0; deathAnimDone = false;
            this.solidArea.x = -9999; this.solidArea.y = -9999;
            activeHands.clear(); // NEW: bersih-bersih kalau boss mati pas lagi skill
            dropItems();
            gp.player.killMonster(this);
            return;
        }

        if (isHit) { hitFlashTimer--; if (hitFlashTimer <= 0) isHit = false; }
        if (attackCooldown > 0) attackCooldown--;

        // ── Timer skill Skeleton Hand: trigger tiap 10 detik ──
        if (!castleRaider) handSkillTimer++;
        if (handSkillTimer >= HAND_SKILL_INTERVAL) {
            handSkillTimer = 0;
            triggerHandSkill();
            return;
        }

        if (state == KingState.ATTACK) { updateDash(); return; }

        int cx = x + solidArea.x + solidArea.width / 2;
        int cy = y + solidArea.y + solidArea.height / 2;

        // Raid: Guardian pos istana. Domain: Player ATAU GolemMinion yang lagi alive.
        Entity target = Tamed.MinionTargeting.taunted(gp, this) ? gp.juggernaut
                : castleRaider ? findNearestCastleGuard() : findNearestTarget(cx, cy);
        currentTarget = target;
        if (target == null) { state = KingState.IDLE; return; }

        int tcx = target.x + target.solidArea.x + target.solidArea.width / 2;
        int tcy = target.y + target.solidArea.y + target.solidArea.height / 2;

        int distX = tcx - cx;
        int distY = tcy - cy;
        double dist = Math.sqrt((double) distX * distX + (double) distY * distY);

        if (dist <= attackRange && attackCooldown == 0) {
            faceTowards(distX, distY);
            if (state != KingState.ATTACK) {
                state = KingState.ATTACK;
                dashTick = 0;
                dashLeft = 0;
                hasHitThisSwing = false;
            }
        } else if (castleRaider && dist <= attackRange) {
            // nunggu cooldown: diam di tempat, jangan muter-muterin Guardian
            faceTowards(distX, distY);
            state = KingState.IDLE;
        } else if (castleRaider) {
            boolean moved = raidPath.step(distX, distY, speed);
            state = moved ? KingState.WALK : KingState.IDLE;
            faceTowards(moved ? raidPath.faceDX : distX, moved ? raidPath.faceDY : distY);
        } else if (dist <= detectionRange) {
            faceTowards(distX, distY);

            int dx = 0, dy = 0;
            if (distX > 0) dx = 1; else if (distX < 0) dx = -1;
            if (distY > 0) dy = 1; else if (distY < 0) dy = -1;
            double moveSpeed = (dx != 0 && dy != 0) ? speed * 0.707 : speed;
            dx = (int) Math.round(dx * moveSpeed);
            dy = (int) Math.round(dy * moveSpeed);

            collisionOn = false;
            Rectangle nextBox = new Rectangle(x + solidArea.x + dx, y + solidArea.y + dy, solidArea.width, solidArea.height);
            boolean tileCollision = gp.domainManager.checkCollision(nextBox);
            if (gp.colision != null) gp.colision.checkPlayer(this);

            // Collision dua arah biar boss & GolemMinion gak saling tembus
            if (!collisionOn && gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
                for (Entity e : gp.deathTotemManager.getMinions()) {
                    if (e instanceof GolemMinion && e.alive) {
                        gp.colision.checkEntity(this, e, dx, dy);
                    }
                }
            }

            // FIX: cuma masuk state WALK kalau gerakannya beneran berhasil.
            // Kalau kehalang (tile/player/minion), diem di IDLE, jangan lanjut muter animasi jalan.
            boolean blocked = tileCollision || collisionOn;
            if (!blocked) {
                x += dx; y += dy;
                state = KingState.WALK;
            } else {
                state = KingState.IDLE;
            }
        } else {
            state = KingState.IDLE;
            currentTarget = null;
        }

        if (state == KingState.WALK) {
            walkAnimTimer++;
            if (walkAnimTimer >= 8) { walkFrameIndex = (walkFrameIndex + 1) % 6; walkAnimTimer = 0; }
        } else {
            walkFrameIndex = 0; walkAnimTimer = 0;
        }

        if (state == KingState.IDLE) {
            idleAnimTimer++;
            if (idleAnimTimer >= IDLE_FRAME_DELAY) { idleFrameIndex = (idleFrameIndex + 1) % 2; idleAnimTimer = 0; }
        } else {
            idleFrameIndex = 0; idleAnimTimer = 0;
        }

    }

    /** Dipanggil DomainManager tepat setelah boss di-instantiate & countdown kelar. */
    public void beginSpawnAnimation() {
        state = KingState.SPAWNING;
        spawnFrameIndex = 6;   // reverse death: mulai dari frame TERAKHIR
        spawnAnimTimer = 0;
        spawnAnimDone = false;
        alive = true;
        
        sfx.kingSpawnSound();
        sfx.spawnSkillSound();
    }
    
    private void updateSpawnAnimation() {
        if (spawnAnimDone) { state = KingState.IDLE; return; }
        spawnAnimTimer++;
        if (spawnAnimTimer >= SPAWN_FRAME_DELAY) { // FIX: dulu hardcode 10, konstantanya gak kepake
            spawnAnimTimer = 0;
            spawnFrameIndex--; // MUNDUR — kebalikan dari death yang maju
            if (spawnFrameIndex < 0) {
                spawnFrameIndex = 0;
                spawnAnimDone = true;
                state = KingState.IDLE; // spawn kelar, boss resmi aktif
            }
        }
    }

    // ══════════════════════════════════════════════════════
    //  SKILL: SKELETON HAND — muncul tiap 10 detik
    // ══════════════════════════════════════════════════════

    /** Trigger skill: boss mulai ngilang. Tangan baru mulai muncul begitu dia bener-bener ilang (HAND_HIDDEN). */
    private void triggerHandSkill() {
        state = KingState.HAND_VANISH;
        vanishFrameIndex = 0;
        vanishAnimTimer = 0;

        sfx.kingSpawnSound(); // "KingSkeletonSpawning.wav" — boss menghilang

        handsSpawnedCount = 0;
        handSpawnSeqTimer = 0;
        activeHands.clear();
    }

    /** Munculin 1 tangan di posisi player SAAT INI — dipanggil berurutan, jadi berasa "ngejer". */
    private void spawnNextHand() {
        if (handsSpawnedCount >= HAND_SKILL_COUNT) return;

        int jitterX = (int) (Math.random() * HAND_SPAWN_JITTER * 2 - HAND_SPAWN_JITTER);
        int jitterY = (int) (Math.random() * HAND_SPAWN_JITTER * 2 - HAND_SPAWN_JITTER);
        int hx = gp.player.x + jitterX;
        int hy = gp.player.y + jitterY;

        activeHands.add(new SkeletonHand(gp, hx, hy, HAND_SKILL_DAMAGE));
        handsSpawnedCount++;

        sfx.spawnSkillSound(); // "SkeletonSpawningSkill.wav" — tangan muncul dari tanah
    }

    /** Jalanin urutan spawn: tiap HAND_SPAWN_INTERVAL tick, munculin 1 tangan baru sampai kuota abis. */
    private void updateHandSpawnSequence() {
        if (handsSpawnedCount >= HAND_SKILL_COUNT) return;

        handSpawnSeqTimer++;
        if (handSpawnSeqTimer >= HAND_SPAWN_INTERVAL) {
            handSpawnSeqTimer = 0;
            spawnNextHand();
        }
    }

    private void updateActiveHands() {
        for (SkeletonHand hand : activeHands) {
            hand.update();
        }
        activeHands.removeIf(h -> h.finished);
    }

    private void updateHandVanish() {
        vanishAnimTimer++;
        if (vanishAnimTimer >= VANISH_FRAME_DELAY) { // FIX: dulu hardcode 10, konstantanya gak kepake
            vanishAnimTimer = 0;
            vanishFrameIndex++;
            if (vanishFrameIndex >= 7) {
                vanishFrameIndex = 6;
                // King resmi ngilang total: gak digambar, gak bisa nabrak/kena damage
                this.solidArea.x = -9999; this.solidArea.y = -9999;
                state = KingState.HAND_HIDDEN;

                // Tangan pertama langsung muncul begitu King ilang total
                spawnNextHand();
            }
        }
    }

    /** Baru boleh muncul lagi kalau kuota 5 tangan udah abis DAN semua animasinya udah kelar. */
    private void checkHandSkillDone() {
        if (handsSpawnedCount >= HAND_SKILL_COUNT && activeHands.isEmpty()) {
            beginHandReturn();
        }
    }

    private void beginHandReturn() {
        // Posisi muncul kembali: random di area dekat sekitar player
        double angle = Math.random() * Math.PI * 2;
        int dist = (int) (Math.random() * HAND_RETURN_RADIUS);
        this.x = gp.player.x + (int) (Math.cos(angle) * dist);
        this.y = gp.player.y + (int) (Math.sin(angle) * dist);

        this.solidArea.x = solidAreaDefaultX;
        this.solidArea.y = solidAreaDefaultY;

        state = KingState.HAND_RETURN;
        returnFrameIndex = 6; // reverse death: mulai dari frame terakhir
        returnAnimTimer = 0;

        sfx.kingSkill2Sound(); // "KingSkeletonSkill2" — boss muncul kembali
    }

    private void updateHandReturn() {
        returnAnimTimer++;
        if (returnAnimTimer >= RETURN_FRAME_DELAY) {
            returnAnimTimer = 0;
            returnFrameIndex--;
            if (returnFrameIndex < 0) {
                returnFrameIndex = 0;
                state = KingState.IDLE; // skill kelar total, boss balik aktif normal
            }
        }
    }
    
    private void drawBossUI(Graphics2D g2, int sx, int sy, int drawSize) {
        int barW = 140, barH = 14;
        int barX = sx + drawSize / 2 - barW / 2;
        int barY = sy - 30;

        // Nama boss
        g2.setFont(new Font("Serif", Font.BOLD, 13));
        FontMetrics fm = g2.getFontMetrics();
        String name = "SKELETON KING";
        int nameW = fm.stringWidth(name);
        g2.setColor(Color.BLACK);
        g2.drawString(name, barX + barW / 2 - nameW / 2 + 1, barY - 5);
        g2.setColor(new Color(230, 210, 160));
        g2.drawString(name, barX + barW / 2 - nameW / 2, barY - 6);

        if (Main.GameSettings.showEnemyHealthBars()) {
            // Border luar gelap + border dalam perunggu (vibe boss)
            g2.setColor(new Color(20, 20, 20));
            g2.fillRect(barX - 3, barY - 3, barW + 6, barH + 6);
            g2.setColor(new Color(120, 90, 40));
            g2.drawRect(barX - 2, barY - 2, barW + 4, barH + 4);

            // Background bar kosong
            g2.setColor(new Color(40, 10, 10));
            g2.fillRect(barX, barY, barW, barH);

            // Fill HP pakai gradient merah
            double hpRatio = Math.max(0, (double) life / maxLife);
            int hpFill = (int) (barW * hpRatio);
            if (hpFill > 0) {
                GradientPaint hpGradient = new GradientPaint(
                    barX, barY, new Color(255, 90, 60),
                    barX, barY + barH, new Color(150, 20, 20)
                );
                Paint oldPaint = g2.getPaint();
                g2.setPaint(hpGradient);
                g2.fillRect(barX, barY, hpFill, barH);
                g2.setPaint(oldPaint);
            }

            // Tick pemisah tiap 25%
            g2.setColor(new Color(0, 0, 0, 120));
            for (int t = 1; t < 4; t++) {
                int tickX = barX + (barW * t / 4);
                g2.drawLine(tickX, barY, tickX, barY + barH);
            }

            // Highlight glossy tipis di atas
            g2.setColor(new Color(255, 255, 255, 40));
            g2.fillRect(barX, barY, barW, barH / 3);
        }

        // ── Progress bar skill summon (3 slot, di bawah HP bar) ──
    }

    /**
     * Cari target paling deket buat boss ini: bisa Player, bisa juga GolemMinion.
     * Default balikin Player kalau gak ada golem yang lebih deket / gak ada golem sama sekali.
     */
    private Entity findNearestTarget(int cx, int cy) {
        Entity nearest = gp.player;
        int pcx = gp.player.x + gp.player.solidArea.x + gp.player.solidArea.width / 2;
        int pcy = gp.player.y + gp.player.solidArea.y + gp.player.solidArea.height / 2;
        double minDist = Math.hypot(pcx - cx, pcy - cy);

        if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
            for (Entity e : gp.deathTotemManager.getMinions()) {
                if (!(e instanceof GolemMinion) || !e.alive) continue;
                int ecx = e.x + e.solidArea.x + e.solidArea.width / 2;
                int ecy = e.y + e.solidArea.y + e.solidArea.height / 2;
                double d = Math.hypot(ecx - cx, ecy - cy);
                if (d < minDist) { minDist = d; nearest = e; }
            }
        }
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.nyx)) {
            double d = Tamed.MinionTargeting.distance(gp.nyx, this);
            if (d < minDist) { minDist = d; nearest = gp.nyx; }
        }
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.juggernaut)) {
            double d = Tamed.MinionTargeting.distance(gp.juggernaut, this);
            if (d < minDist) { minDist = d; nearest = gp.juggernaut; }
        }
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.hellflame)) {
            double d = Tamed.MinionTargeting.distance(gp.hellflame, this);
            if (d < minDist) { minDist = d; nearest = gp.hellflame; }
        }
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.swordTaoist)) {
            double d = Tamed.MinionTargeting.distance(gp.swordTaoist, this);
            if (d < minDist) { minDist = d; nearest = gp.swordTaoist; }
        }
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.elf)) {
            double d = Tamed.MinionTargeting.distance(gp.elf, this);
            if (d < minDist) { minDist = d; nearest = gp.elf; }
        }
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.knifeThrower)) {
            double d = Tamed.MinionTargeting.distance(gp.knifeThrower, this);
            if (d < minDist) { minDist = d; nearest = gp.knifeThrower; }
        }
        return Tamed.MinionTargeting.prioritizeNearbyHero(gp, this, nearest, gp.tileSize * 8.0);
    }

    private void faceTowards(int distX, int distY) {
        if (Math.abs(distX) > Math.abs(distY)) direction = distX > 0 ? "right" : "left";
        else direction = distY > 0 ? "down" : "up";
    }

    private void updateDeathAnimation() {
        if (deathAnimDone) return; // boss gak respawn, tetep diem di frame terakhir
        deathAnimTimer++;
        if (deathAnimTimer >= DEATH_FRAME_DELAY) { // FIX: dulu hardcode 10
            deathAnimTimer = 0;
            deathFrameIndex++;
            if (deathFrameIndex >= 7) { deathFrameIndex = 6; deathAnimDone = true; }
        }
    }

    private void updateDash() {
        Entity t = currentTarget;
        if (t == null || t.solidArea == null) { endDash(); return; }
        double cx = x + solidArea.x + solidArea.width / 2.0, cy = y + solidArea.y + solidArea.height / 2.0;
        double tx = t.x + t.solidArea.x + t.solidArea.width / 2.0, ty = t.y + t.solidArea.y + t.solidArea.height / 2.0;
        if (++dashTick <= WINDUP) {                  // bidik terus; begitu melesat arahnya terkunci, jadi bisa dihindari
            dashAngle = Math.atan2(ty - cy, tx - cx);
            faceTowards((int) (tx - cx), (int) (ty - cy));
            dashLeft = Math.min(DASH_MAX, Math.hypot(tx - cx, ty - cy) + OVERSHOOT);
            moveX = moveY = 0;
            if (dashTick == WINDUP && (!castleRaider || gp.isOnScreenWorld(this))) sfx.kingAttackSound();
            return;
        }
        moveX += Math.cos(dashAngle) * DASH_SPEED;
        moveY += Math.sin(dashAngle) * DASH_SPEED;
        int dx = (int) moveX, dy = (int) moveY;
        moveX -= dx;
        moveY -= dy;
        boolean wall = castleRaider
                ? gp.colision != null && gp.colision.isBlockedByWorld(this, x + dx, y + dy)
                : gp.domainManager.checkCollision(new Rectangle(x + solidArea.x + dx, y + solidArea.y + dy, solidArea.width, solidArea.height));
        if (wall) { endDash(); return; }
        x += dx;
        y += dy;
        dashLeft -= DASH_SPEED;
        if (!hasHitThisSwing && Math.hypot(tx - cx - dx, ty - cy - dy) <= gp.tileSize * 0.8) {
            hit(t, attackDamage);
            hasHitThisSwing = true;
        }
        if (dashLeft <= 0) endDash();
    }

    private void endDash() {
        state = KingState.IDLE;
        attackCooldown = 75;
    }

    private void hit(Entity t, int damage) {
        if (t.life <= 0 || t.isDead) return;
            if (t instanceof player) {
                ((player) t).takeDamageFrom(damage, this);
            } else if (t instanceof GolemMinion) {
                ((GolemMinion) t).takeDamage(damage);
            } else if (t instanceof RoyalWizard) {
                ((RoyalWizard) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Guardian) {
                ((Guardian) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Juggernaut) {
                ((Juggernaut) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Nyx) {
                ((Nyx) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Pendekar) {
                ((Pendekar) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Hellflame) {
                ((Hellflame) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Entitas.Elf) {
                ((Entitas.Elf) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Entitas.KnifeThrower) {
                ((Entitas.KnifeThrower) t).takeDamageFromMonster(damage, this);
            } else if (t instanceof Entitas.SwordTaoist) {
                ((Entitas.SwordTaoist) t).takeDamageFromMonster(damage, this);
            }
    }

    /**
     * Drop item pas boss mati.
     * Guaranteed: Bone, Skull, dan Soul of Skeleton (trophy/memento boss).
     * Chance: Death Totem (rare drop).
     */
    private void dropItems() {
        if (!gp.player.earnsReward(this)) return;
        if (dropped) return;
        dropped = true;
        ItemManager im = ItemManager.get();

        int boneAmount = 5 + (int) (Math.random() * 6);
        im.add(im.BONE, boneAmount);
        if (gp.speechBubble != null) gp.speechBubble.show("Obtained " + boneAmount + "x Bone");

        int skullAmount = 2 + (int) (Math.random() * 3);
        im.add(im.SKULL, skullAmount);
        if (gp.speechBubble != null) gp.speechBubble.show("Obtained " + skullAmount + "x Skull");

        // NEW: Soul of Skeleton — guaranteed 1x, trophy khusus dari Skeleton King
        im.add(im.SOUL_OF_SKELETON, 1);
        if (gp.speechBubble != null) gp.speechBubble.show("Obtained a Soul of Skeleton");

        if (Math.random() * 100 < 40) {
            im.add(im.DEATH_TOTEM, 1);
            if (gp.speechBubble != null) gp.speechBubble.show("Rare drop: Death Totem!");
        }
    }

    @Override
    public void takeDamage(int dmg) {
        if (!alive) return;
        if (state == KingState.DEATH || state == KingState.SPAWNING) return;
        // NEW: gak bisa kena damage selagi menghilang/lagi ngejalanin skill Skeleton Hand
        if (state == KingState.HAND_VANISH || state == KingState.HAND_HIDDEN || state == KingState.HAND_RETURN) return;
        life -= dmg;
        SFX.Sfx.hit(gp, this, "skeletonking", life <= 0);
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);
        isHit = true;
        hitFlashTimer = 8;
    }
    
    // Tanpa dua override ini, pukulan Guardian lewat jalur Entity: isDead = true dan animasi mati gak jalan.
    @Override
    public void takeDamage(int dmg, player attacker) {
        takeDamage(dmg);
    }

    @Override
    public void takeDamageFromGuardian(int dmg, Guardian attacker) {
        takeDamage(dmg);
    }

    public boolean isDeathAnimDone() {
        return deathAnimDone;
    }

    @Override
    public void draw(Graphics2D g2) {
        // NEW: gambar tangan-tangan skill duluan, terlepas dari state King
        // (biar tetep muncul & kelihatan walau King lagi ngilang total)
        for (SkeletonHand hand : activeHands) {
            hand.draw(g2);
        }

    	  if (state == KingState.DEATH && deathAnimDone) return;
        if (!alive && state != KingState.DEATH) return;
        if (state == KingState.HAND_HIDDEN) return; // King lagi ngilang total, gak digambar

        // Anchor mentah di layar (sebelum digeser buat centering sprite gede) —
        // dipake buat hitung posisi hitbox debug yang bener, JANGAN dicampur sama sx/sy di bawah.
        int screenX0 = x - gp.player.x + gp.player.screenX;
        int screenY0 = y - gp.player.y + gp.player.screenY;

        int drawSize = gp.tileSize * drawScale;
        int sx = screenX0 - drawSize / 2 + gp.tileSize / 2;
        int sy = screenY0 - drawSize / 2 + gp.tileSize / 3 + gp.tileSize; // TODO: makin gede nilainya, makin turun gambarnya
        if (sx + drawSize < gp.viewMinX() || sx > gp.viewMaxX() || sy + drawSize < gp.viewMinY() || sy > gp.viewMaxY()) return;

        if (head[0] == null) {
            try {
                for (int i = 0; i < 4; i++)
                    head[i] = ImageIO.read(SkeletonKing.class.getResourceAsStream("/Aset/SkullKingHead/" + DIRS[i] + ".png"));
            } catch (Exception e) { return; }
        }
        float alpha = 1f;
        if (state == KingState.DEATH) alpha = 1f - deathFrameIndex / 7f;
        else if (state == KingState.SPAWNING) alpha = 1f - spawnFrameIndex / 7f;
        else if (state == KingState.HAND_VANISH) alpha = 1f - vanishFrameIndex / 7f;
        else if (state == KingState.HAND_RETURN) alpha = 1f - returnFrameIndex / 7f;

        int cx = screenX0 + gp.tileSize / 2;
        int bob = (int) Math.round(Math.sin(floatTick * 0.08) * 7);
        BufferedImage skin = head[Math.max(0, java.util.Arrays.asList(DIRS).indexOf(direction))];
        int hw = skin.getWidth() * 3, hh = skin.getHeight() * 3;   // ukuran kepala: ganti angka 3 kalau mau lebih besar / kecil
        int cy = screenY0 + (int) (gp.tileSize * 1.5) + bob - (int) ((1f - alpha) * 40);   // menghilang = naik sambil pudar

        Composite old = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f * alpha));
        g2.setColor(Color.BLACK);
        Gfx.Fx.oval(g2, cx - 20 + bob, screenY0 + (int) (gp.tileSize * 2.3), 40 - bob * 2, 10);
        for (int i = 3; i >= 1; i--) {                       // aura ungu
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.10f * alpha));
            g2.setColor(new Color(130, 60, 220));
            Gfx.Fx.oval(g2, cx - hw / 2 - i * 5, cy - hh / 2 - i * 5, hw + i * 10, hh + i * 10);
        }
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, alpha)));
        BufferedImage face = head[Math.max(0, java.util.Arrays.asList(DIRS).indexOf(direction))];
        if (state == KingState.ATTACK) {
            double pull = dashTick <= WINDUP ? 14.0 * dashTick / WINDUP : 0;        // mundur dulu sebelum menerjang
            cx -= (int) (Math.cos(dashAngle) * pull);
            cy -= (int) (Math.sin(dashAngle) * pull);
            if (dashTick > WINDUP) for (int i = 3; i >= 1; i--) {                   // bayangan jejak saat menerjang
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.16f * (4 - i)));
                Gfx.Fx.sprite(g2, face, cx - hw / 2 - (int) (Math.cos(dashAngle) * i * 20),
                        cy - hh / 2 - (int) (Math.sin(dashAngle) * i * 20), hw, hh);
            }
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1f));
        }
        Gfx.Fx.sprite(g2, face, cx - hw / 2, cy - hh / 2, hw, hh);
        if (isHit && state != KingState.DEATH) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
            g2.setColor(Color.RED);
            Gfx.Fx.oval(g2, cx - hw / 3, cy - hh / 3, hw * 2 / 3, hh * 2 / 3);
        }
        g2.setComposite(old);

        boolean showUi = state != KingState.DEATH && state != KingState.SPAWNING
                && state != KingState.HAND_VANISH && state != KingState.HAND_RETURN;
        if (showUi && Main.GameSettings.showEnemyHealthBars()) drawBossUI(g2, sx, screenY0 + (int) (gp.tileSize * 1.5) - hh / 2 + 4, drawSize);   // bar HP pas di atas kepala
    }
}