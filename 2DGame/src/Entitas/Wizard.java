package Entitas;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;
import Tamed.GolemMinion;
import Tamed.MinionTargeting;
import bahan.WorldGen;

/**
 * Wizard — penyihir api penghuni BIOME TERKUTUK (pita ungu di tepi dunia: timur, selatan, utara-timur, barat-selatan).
 *
 * Tampilan: sprite player (badan + baju + pose pukulan player) yang cuma ditukar warna / ditambah topi, lihat {@link WizardLook}.
 *
 * Serangan: Fireball yang SAMA dengan sihir F player (lihat Skill/SkillFire.java): pose cast = frame pukulan player, bola api
 * membesar di tangan selama ngecas (jadi kelihatan mau nembak), melesat 9 px/frame, meledak kena apa saja (badan / tembok /
 * jarak maksimal 9 tile) dengan ledakan berradius yang melukai semua yang ada di dalamnya, lengkap dengan percikan dan asapnya.
 * Bedanya cuma: bola api diarahkan ke target saat dilepas (bukan cuma 4 arah), dan kekuatannya tetap (naik kalau ngamuk).
 *
 * Sifat:
 *  - Penjaga wilayah: berkeliaran pelan di sekitar "sarang"-nya dan TIDAK PERNAH keluar dari biome terkutuk.
 *  - Penembak: begitu player masuk radius pandang dia MENJAGA JARAK (maju kalau kejauhan, mundur kalau didekati, geser ke
 *    samping kalau jaraknya pas), lalu berhenti dan ngecas bola api. Dekati dia (dia lebih lambat dari player yang lari),
 *    atau hindari tembakannya waktu bola apinya sudah dilepas. Waktu ngecas dia diam, jadi itu saat paling rawan.
 *  - Ngamuk (enrage): HP di bawah 35% -> ngecas lebih cepat, jeda tembak lebih pendek, bola api lebih kuat.
 *  - Kena pukul = langsung merasa diserang (ngejar walau agak jauh).
 *
 * Siklus hidup (sama gaya kayak Werewolf):
 *  - Cuma "ada" kalau player lagi di biome terkutuk. Pas player masuk, tiap wizard muncul (fade in) di daratan terkutuk
 *    600-1000 px dari player, di luar layar, dengan jeda acak biar gak muncul barengan.
 *  - Player keluar dari biome terkutuk dan wizard jauh -> menghilang pelan-pelan. Masuk lagi -> muncul lagi dengan HP penuh.
 *  - Mati -> gak muncul lagi selama RESPAWN_TICKS (90 detik), baru boleh muncul lagi.
 *
 * Catatan penting: pas gak ada wizard berstatus ABSENT dan isDead = true, supaya semua kode lain (serang player, skill,
 * tabrakan, TileM) menganggapnya gak ada. Makanya GamePanel tetap harus manggil update() wizard walau isDead (sama kayak
 * Wolf / Werewolf). Bola api yang sudah dilepas tetap jalan sampai meledak walau wizardnya mati duluan.
 *
 * Posisi: (x, y) = pojok kiri-atas "sel" setinggi 1 tile (sama kayak player); telapak kaki di sekitar y + tileSize, jadi
 * urutan gambar TileM (y + tileSize) benar. Gambar digambar 2 x tileSize, digeser persis kayak sprite player.
 */
public class Wizard extends Entity {

    public enum WizardState { ABSENT, IDLE, WANDER, CHASE, CAST, DYING, LEAVING }

    private WizardState state = WizardState.ABSENT;

    // ── Stat (angka gampang diubah di sini) ──
    private static final int    MAX_LIFE        = 2000;
    private static final int    EXP_VALUE       = 220;
    private static final int    COIN_DROP       = 10;
    private static final double WANDER_SPEED    = 0.8;
    private static final double APPROACH_SPEED  = 1.8;    // player jalan 2.0, lari lebih cepat
    private static final double RETREAT_SPEED   = 1.9;
    private static final double STRAFE_SPEED    = 1.4;
    private static final int    AGGRO_RADIUS    = 460;    // mulai ngincar
    private static final int    LOSE_RADIUS     = 800;    // nyerah ngincar
    private static final int    KEEP_MIN        = 190;    // lebih dekat dari ini = mundur
    private static final int    KEEP_MAX        = 330;    // lebih jauh dari ini = maju
    private static final int    CAST_RANGE      = 400;    // mulai ngecas kalau target sedekat ini (bola api jangkauannya 9 tile = 432 px)
    private static final double ENRAGE_HP       = 0.35;   // sisa HP (rasio) buat mulai ngamuk
    private static final int    PROVOKED_TICKS  = 300;    // abis dipukul, tetap ngincar walau agak jauh

    // ── Sihir api (konstanta bola api sama dengan SkillFire player) ──
    private static final String SFX_CAST   = "FireWhoosh.wav";
    private static final String SFX_IMPACT = "FireExplosion.wav";
    private static final int   CAST_LOCK       = 16;      // lama pose cast (sama kayak SkillSpell.castLockFrames)
    private static final int   CAST_RELEASE    = 9;       // frame sihir dilepas (sama kayak SkillSpell.castReleaseAt)
    private static final int   CHARGE_TICKS    = 36;      // ngumpulin tenaga sebelum nembak (pose ditahan, bola api membesar di tangan)
    private static final int   ENRAGE_CHARGE   = 22;
    private static final int   CAST_COOLDOWN   = 100;     // jeda antar tembakan (dihitung sejak dilepas)
    private static final int   ENRAGE_COOLDOWN = 55;
    private static final int   FIRST_CAST_DELAY = 30;     // jeda sebelum tembakan pertama setelah mulai ngincar
    private static final float BASE_POWER      = 0.45f;   // kekuatan tembakan 0..1 (kayak charge penuh = 1 di player)
    private static final float ENRAGE_POWER    = 0.8f;
    private static final int   MIN_DAMAGE      = 30;      // damage ke target pas power 0 (sebelum dikurangi DEF / armor)...
    private static final int   MAX_DAMAGE      = 200;      // ...sampai power 1
    private static final float SIZE_BOOST      = 1.1f;    // bola api +110% di power 1
    private static final float BLAST_BOOST     = 1.0f;    // radius ledakan +100% di power 1
    private static final float FIRE_SPEED      = 9f;      // px per frame
    private static final float RANGE_TILES     = 9f;      // jarak maksimal (tile)
    private static final int   BLAST_RADIUS    = 84;      // radius ledakan dasar (px)
    private static final int   BLAST_FRAMES    = 16;      // lama ring ledakan dasar
    private static final int   MAX_SPARKS      = 220;

    private static final Color FIRE_Y = new Color(255, 225, 110);
    private static final Color FIRE_O = new Color(255, 140, 30);
    private static final Color FIRE_R = new Color(190, 40, 10);
    private static final Color SMOKE  = new Color(70, 60, 60);

    // ── Wilayah (biome terkutuk) ──
    /** Titik hanya boleh diinjak kalau WorldGen.curse() di titik itu minimal segini (0 = hutan, 1 = tengah biome terkutuk). */
    private static final float TERRITORY_CURSE = 0.42f;
    /** Tempat muncul harus lebih dalam lagi ke tengah biome terkutuk. */
    private static final float SPAWN_CURSE     = 0.62f;
    /** Player dianggap "ada di biome terkutuk" (wizard boleh muncul) kalau curse() di kakinya di atas ini. */
    private static final float ACTIVATE_CURSE  = 0.35f;
    /** Player dianggap sudah keluar dari biome terkutuk kalau curse() di kakinya di bawah ini (hysteresis dari ACTIVATE_CURSE). */
    private static final float LEAVE_CURSE     = 0.12f;
    private static final int   HOME_RADIUS     = 520;     // jalan-jalan santai di sekitar sarang sejauh ini

    // ── Muncul / hilang ──
    private static final int APPEAR_DELAY_MAX = 1200;     // tiap wizard muncul acak 0-30 detik setelah player masuk biome
    private static final int SPAWN_MIN_DIST   = 600;      // muncul minimal sejauh ini dari player (di luar layar)
    private static final int SPAWN_MAX_DIST   = 1000;
    private static final int SPAWN_APART      = 450;      // jarak minimal ke wizard lain waktu muncul
    private static final int RELOCATE_DIST    = 1500;     // ketinggalan jauh -> pindah ke dekat player lagi
    private static final int DESPAWN_DIST     = 1100;     // player di luar biome & wizard sejauh ini -> menghilang
    private static final int RESPAWN_TICKS    = 40 * 90;  // 90 detik setelah mati
    private static final int FADE_IN_TICKS    = 40;
    private static final int LEAVE_TICKS      = 60;
    private static final int DEAD_LIE_TICKS   = 90;
    private static final int DEAD_FADE_TICKS  = 50;

    // ── Efek kena pukul: badan putih sekejap ──
    private static final int HIT_FLASH_FRAMES = 5;
    private int whiteFlashTimer = 0;

    // ── Animasi (1 tick = 1/40 detik, sama kayak player: jalan 8 tick per frame) ──
    private static final int WALK_FRAME_TICKS = 8;
    private static final int IDLE_BOB_TICKS   = 24;

    private final WizardLook look = WizardLook.get();

    private int dir = WizardLook.DOWN;      // arah hadap: WizardLook.DOWN / UP / LEFT / RIGHT
    private boolean moving = false;
    private int walkFrame = 0, walkTick = 0;
    private int idleTick = 0;

    // ── Status ──
    private int respawnTimer = 0;
    private int appearCountdown = -1;       // -1 = belum diundi
    private int fadeIn = 0;
    private int leaveTimer = 0;
    private int dyingTimer = 0;
    private int castCd = 0;
    private int provokedTimer = 0;
    private int stuckTicks = 0;
    private boolean enraged = false;

    // ── Cast ──
    private int castTimer = 0;              // 0..CAST_LOCK, persis kayak SkillSpell.castTimer
    private int chargeTicks = 0;            // sudah berapa tick ngumpulin tenaga
    private float castPower = 0f;           // kekuatan tembakan yang lagi dikecas
    private Entity castTarget;

    // ── Gerak ──
    private double accX = 0, accY = 0;      // sisa gerak pecahan (speed bukan bilangan bulat)
    private double wanderDX = 0, wanderDY = 1;
    private int wanderTimer = 0, pauseTimer = 0;
    private int strafeSide = 1;             // +1 / -1: arah geser ke samping waktu menjaga jarak
    private int strafeTimer = 0;
    private int homeX, homeY;               // titik tengah "sarang"

    private final Random rand = new Random();

    public Wizard(GamePanel gp) {
        super(gp);

        name        = "wizard";
        showName    = true;
        maxLife     = MAX_LIFE;
        life        = maxLife;
        getExpValue = EXP_VALUE;
        coinDrop    = COIN_DROP;
        speed       = WANDER_SPEED;
        attackRange = CAST_RANGE;
        direction   = "down";

        // hitbox sama kayak player (8, 16, 32, 32)
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;

        becomeAbsent();   // awalnya belum ada
    }

    /** Frame buat ikon daftar mob. */
    public static BufferedImage getIconFrame() {
        return WizardLook.get().icon();
    }

    // ───────────────────────── Status publik ─────────────────────────

    /** True kalau wizard lagi ada dan masih bisa dipukul / ditarget skill. */
    public boolean isAlive() {
        return state == WizardState.IDLE || state == WizardState.WANDER
            || state == WizardState.CHASE || state == WizardState.CAST;
    }

    // ───────────────────────── Biome terkutuk ─────────────────────────

    /** Seberapa terkutuk titik dunia (wx, wy) piksel: 0 = bukan biome terkutuk, 1 = tengah biome terkutuk. */
    private float curseAt(double wx, double wy) {
        WorldGen g = (gp.tileM != null) ? gp.tileM.gen : null;
        if (g == null) return 0f;
        return g.curse((float) (wx / gp.tileSize), (float) (wy / gp.tileSize));
    }

    private float curseAtPlayer() {
        return curseAt(playerCX(), playerCY());
    }

    /** Tile (c, r) dan 8 tetangganya daratan semua (bukan pantai / jurang di ujung dunia). */
    private boolean solidLand(int px, int py) {
        WorldGen g = (gp.tileM != null) ? gp.tileM.gen : null;
        if (g == null) return true;
        int c = px / gp.tileSize, r = py / gp.tileSize;
        for (int dr = -1; dr <= 1; dr++)
            for (int dc = -1; dc <= 1; dc++)
                if (!g.isLand(c + dc, r + dr) || g.isVoid(c + dc, r + dr)) return false;
        return true;
    }

    /** Boleh menginjak posisi entity (nx, ny)? Titik tengah hitbox harus di dalam biome terkutuk (atau minimal gak makin keluar). */
    private boolean territoryOk(int nx, int ny) {
        int cx = nx + solidArea.x + solidArea.width / 2, cy = ny + solidArea.y + solidArea.height / 2;
        if (!solidLand(cx, cy)) return false;
        float there = curseAt(cx, cy);
        if (there >= TERRITORY_CURSE) return true;
        float here = curseAt(centerX(), centerY());
        return here < TERRITORY_CURSE && there >= here;   // lagi nyasar di luar: boleh asal makin masuk ke biome
    }

    // ───────────────────────── Update utama ─────────────────────────

    @Override
    public void update() {
        if (whiteFlashTimer > 0) whiteFlashTimer--;
        tickEffects();   // bola api yang sudah dilepas tetap jalan (juga pas wizardnya lagi mati)

        switch (state) {
            case ABSENT:
                updateAbsent();
                return;

            case DYING:
                dyingTimer++;
                if (dyingTimer >= DEAD_LIE_TICKS + DEAD_FADE_TICKS) becomeAbsent();
                return;

            case LEAVING:
                leaveTimer++;
                if (leaveTimer >= LEAVE_TICKS) becomeAbsent();
                return;

            default:
                break;
        }

        // ── Hidup ──
        moving = false;
        if (fadeIn < FADE_IN_TICKS) fadeIn++;
        if (castCd > 0) castCd--;
        if (provokedTimer > 0) provokedTimer--;

        Entity target = MinionTargeting.findNearestTarget(gp, this, AGGRO_RADIUS);
        boolean hunting = target != null;
        double dist = hunting ? MinionTargeting.distance(this, target) : Double.MAX_VALUE;
        boolean playerInCurse = curseAtPlayer() > LEAVE_CURSE;
        boolean targetInCurse = target != null && target != gp.player
                && curseAt(MinionTargeting.centerX(target), MinionTargeting.centerY(target)) > LEAVE_CURSE;

        // Wizard tetap menjaga biomenya: kalau minion di luar biome, alihkan ke player (bila ada di biome).
        if (target != null && target != gp.player && !targetInCurse) {
            target = playerInCurse ? gp.player : null;
            hunting = target != null;
            dist = hunting ? MinionTargeting.distance(this, target) : Double.MAX_VALUE;
        }
        boolean targetInsideTerritory = target == gp.player ? playerInCurse : targetInCurse;

        // Player dan minion sudah meninggalkan biome dan wizard jauh: menghilang.
        if (!targetInsideTerritory && dist > DESPAWN_DIST && state != WizardState.CAST) {
            startLeaving();
            return;
        }

        switch (state) {
            case IDLE:
            case WANDER:
                wander();
                if (hunting && dist < AGGRO_RADIUS && targetInsideTerritory) {
                    state = WizardState.CHASE;
                    stuckTicks = 0;
                    castCd = Math.max(castCd, FIRST_CAST_DELAY);
                } else if (hunting && dist > RELOCATE_DIST && playerInCurse) {
                    relocate();
                }
                break;

            case CHASE:
                if (!hunting || (dist > LOSE_RADIUS && provokedTimer == 0)) {
                    state = WizardState.WANDER;
                    break;
                }
                faceTowardTarget(target);
                if (castCd == 0 && dist <= CAST_RANGE) {
                    startCast(target);
                } else {
                    keepDistance(target, dist);
                }
                break;

            case CAST:
                updateCast(target);
                break;

            default:
                break;
        }

        tickAnimation();
    }

    private void updateAbsent() {
        if (respawnTimer > 0) {
            respawnTimer--;
            return;
        }
        if (gp.player.isDead || curseAtPlayer() < ACTIVATE_CURSE) {
            appearCountdown = -1;       // player belum di biome terkutuk: undian jeda muncul diulang tiap masuk
            return;
        }
        if (appearCountdown < 0) appearCountdown = rand.nextInt(APPEAR_DELAY_MAX);
        if (appearCountdown > 0) {
            appearCountdown--;
            return;
        }
        if (placeNearPlayer()) {
            appearCountdown = -1;
            enterWorld();
        } else {
            appearCountdown = 40;       // belum ketemu tempat yang cocok: coba lagi sebentar lagi
        }
    }

    // ───────────────────────── Muncul / hilang ─────────────────────────

    /** Cari tempat muncul di biome terkutuk sekitar player (di luar layar, gak nabrak collision). True kalau ketemu. */
    private boolean placeNearPlayer() {
        int pcx = playerCX();
        int pcy = playerCY();
        int margin = gp.tileSize * 6;

        for (int i = 0; i < 60; i++) {
            double ang  = rand.nextDouble() * Math.PI * 2;
            double dist = SPAWN_MIN_DIST + rand.nextDouble() * (SPAWN_MAX_DIST - SPAWN_MIN_DIST);
            int cx = pcx + (int) (Math.cos(ang) * dist);   // titik tengah hitbox
            int cy = pcy + (int) (Math.sin(ang) * dist);
            int nx = cx - solidAreaDefaultX - solidArea.width  / 2;
            int ny = cy - solidAreaDefaultY - solidArea.height / 2;

            if (cx < margin || cy < margin || cx > gp.worldWidth - margin || cy > gp.worldHeight - margin) continue;
            if (curseAt(cx, cy) < SPAWN_CURSE) continue;                                // harus di dalam biome terkutuk
            if (!solidLand(cx, cy)) continue;
            if (blockedAt(nx, ny, solidAreaDefaultX, solidAreaDefaultY, gp.tileSize / 2)) continue;
            if (tooCloseToOtherWizard(cx, cy)) continue;

            x = nx;
            y = ny;
            spawnX = nx;
            spawnY = ny;
            homeX = cx;
            homeY = cy;
            return true;
        }
        return false;
    }

    private boolean tooCloseToOtherWizard(int cx, int cy) {
        if (gp.monsters == null) return false;
        for (Entity m : gp.monsters) {
            if (!(m instanceof Wizard) || m == this) continue;
            Wizard w = (Wizard) m;
            if (!w.isAlive() && w.state != WizardState.LEAVING) continue;
            if (Math.hypot(w.centerX() - cx, w.centerY() - cy) < SPAWN_APART) return true;
        }
        return false;
    }

    /** Dipanggil setelah tempat muncul ketemu: hidupkan wizard dengan HP penuh. */
    private void enterWorld() {
        life = maxLife;
        isDead = false;
        isKnockback = false;
        enraged = false;
        showHitbox();
        state = WizardState.IDLE;
        fadeIn = 0;
        castCd = 0;
        provokedTimer = 0;
        stuckTicks = 0;
        accX = accY = 0;
        pauseTimer = rand.nextInt(80);
        wanderTimer = 0;
        strafeTimer = 0;
        setDir(rand.nextInt(4));
    }

    /** Ketinggalan jauh dari player (tapi player masih di biome): pindah ke dekat player lagi (fade in ulang). */
    private void relocate() {
        if (placeNearPlayer()) {
            fadeIn = 0;
            state = WizardState.IDLE;
            wanderTimer = 0;
            pauseTimer = rand.nextInt(60);
        }
    }

    /** Player pergi: kalau lagi ada & hidup, menghilang pelan-pelan. */
    private void startLeaving() {
        if (state == WizardState.ABSENT || state == WizardState.DYING || state == WizardState.LEAVING) return;
        state = WizardState.LEAVING;
        leaveTimer = 0;
        hideHitbox();      // gak bisa dipukul / dihalangi lagi selama menghilang (isDead tetap false biar masih digambar)
    }

    /** Beneran gak ada di dunia: semua kode lain menganggap wizard ini gak ada. */
    private void becomeAbsent() {
        state = WizardState.ABSENT;
        isDead = true;
        hideHitbox();
        balls.clear();
        sparks.clear();
    }

    private void hideHitbox() { solidArea.x = -9999; solidArea.y = -9999; }
    private void showHitbox() { solidArea.x = solidAreaDefaultX; solidArea.y = solidAreaDefaultY; }

    // ───────────────────────── Gerak ─────────────────────────

    private void wander() {
        if (pauseTimer > 0) {              // lagi diam (IDLE)
            pauseTimer--;
            state = WizardState.IDLE;
            return;
        }
        state = WizardState.WANDER;

        wanderTimer--;
        if (wanderTimer <= 0) {
            wanderTimer = 70 + rand.nextInt(110);
            if (rand.nextInt(3) == 0) {    // kadang berhenti dulu, komat-kamit
                pauseTimer = 50 + rand.nextInt(100);
                return;
            }
            pickWanderDirection();
        }

        if (step(wanderDX, wanderDY, WANDER_SPEED)) {
            moving = true;
            faceVector(wanderDX, wanderDY);
        } else {
            wanderTimer = 0;               // mentok (tembok / tepi biome): cari arah baru
        }
    }

    private void pickWanderDirection() {
        double a;
        double toHome = Math.hypot(homeX - centerX(), homeY - centerY());
        if (toHome > HOME_RADIUS) {
            // kejauhan dari sarang: balik ke arah sarang, melenceng sedikit
            a = Math.atan2(homeY - centerY(), homeX - centerX()) + (rand.nextDouble() - 0.5) * 1.2;
        } else {
            a = rand.nextDouble() * Math.PI * 2;
        }
        wanderDX = Math.cos(a);
        wanderDY = Math.sin(a);
    }

    /** Menjaga jarak nyaman dari target: maju kalau kejauhan, mundur kalau terlalu dekat, geser ke samping kalau pas. */
    private void keepDistance(Entity target, double dist) {
        double[] v = dirToTarget(target);
        double mx, my, spd;
        if (dist > KEEP_MAX) {
            mx = v[0]; my = v[1]; spd = APPROACH_SPEED;
        } else if (dist < KEEP_MIN) {
            mx = -v[0]; my = -v[1]; spd = RETREAT_SPEED;
        } else {
            if (--strafeTimer <= 0) {                 // sesekali ganti sisi geser, biar susah ditebak
                strafeTimer = 40 + rand.nextInt(70);
                strafeSide = rand.nextBoolean() ? 1 : -1;
            }
            mx = -v[1] * strafeSide; my = v[0] * strafeSide; spd = STRAFE_SPEED;
        }

        if (step(mx, my, spd)) {
            moving = true;
            stuckTicks = 0;
        } else {
            // mentok: coba geser ke samping dulu sebelum nyerah
            strafeSide = -strafeSide;
            if (step(-v[1] * strafeSide, v[0] * strafeSide, STRAFE_SPEED)) {
                moving = true;
                stuckTicks = 0;
            } else if (++stuckTicks > 90) {           // buntu total: jalan-jalan lagi
                stuckTicks = 0;
                provokedTimer = 0;
                state = WizardState.WANDER;
                pauseTimer = 30;
            }
        }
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
        if (canStand(x + dx, y + dy)) {
            x += dx; y += dy; moved = true;
        } else {
            if (dx != 0 && canStand(x + dx, y)) { x += dx; moved = true; }
            if (dy != 0 && canStand(x, y + dy)) { y += dy; moved = true; }
        }
        return moved;
    }

    private boolean canStand(int nx, int ny) {
        return !blockedAt(nx, ny, solidArea.x, solidArea.y, 0) && territoryOk(nx, ny);
    }

    /** True kalau hitbox wizard di posisi (nx,ny) nabrak dunia, player, atau monster lain. */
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

    // ───────────────────────── Jarak & arah ─────────────────────────

    private int centerX() { return x + solidArea.x + solidArea.width  / 2; }
    private int centerY() { return y + solidArea.y + solidArea.height / 2; }

    private int playerCX() { return gp.player.x + gp.player.solidArea.x + gp.player.solidArea.width  / 2; }
    private int playerCY() { return gp.player.y + gp.player.solidArea.y + gp.player.solidArea.height / 2; }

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
        switch (d) {
            case WizardLook.UP:    direction = "up";    break;
            case WizardLook.LEFT:  direction = "left";  break;
            case WizardLook.RIGHT: direction = "right"; break;
            default:               direction = "down";  break;
        }
    }

    /**
     * Pilih arah hadap (kanan/kiri/atas/bawah) dari sebuah vektor (gerak atau arah ke target).
     * Sumbu yang sedang dipakai dipertahankan sampai sumbu lainnya jelas lebih dominan (1,5x),
     * supaya wizard gak kedip-kedip atas<->kanan pas arahnya nyaris diagonal.
     */
    private void faceVector(double dx, double dy) {
        double ax = Math.abs(dx), ay = Math.abs(dy);
        if (ax + ay < 1e-6) return;
        boolean horizontal = (dir == WizardLook.RIGHT || dir == WizardLook.LEFT);
        boolean switchAxis = horizontal ? ay > ax * 1.5 : ax > ay * 1.5;
        boolean useHorizontal = switchAxis ? !horizontal : horizontal;
        if (useHorizontal) setDir(dx >= 0 ? WizardLook.RIGHT : WizardLook.LEFT);
        else               setDir(dy >= 0 ? WizardLook.DOWN  : WizardLook.UP);
    }

    /** Vektor arah hadap: {dx, dy}. */
    private int[] faceVec() {
        switch (dir) {
            case WizardLook.UP:    return new int[] { 0, -1 };
            case WizardLook.LEFT:  return new int[] { -1, 0 };
            case WizardLook.RIGHT: return new int[] { 1, 0 };
            default:               return new int[] { 0, 1 };
        }
    }

    /** Titik tangan di koordinat dunia (tempat bola api muncul). Sama kayak SkillFire.handWorld() player. */
    private float[] handWorld() {
        int[] d = faceVec();
        return new float[] { centerX() + d[0] * 22f, centerY() + d[1] * 22f - 4f };
    }

    // ───────────────────────── Sihir (meniru SkillSpell + SkillFire) ─────────────────────────

    private void startCast(Entity target) {
        state = WizardState.CAST;
        castTimer = 0;
        chargeTicks = 0;
        castPower = enraged ? ENRAGE_POWER : BASE_POWER;
        castTarget = target;
        faceTowardTarget(target);
    }

    /**
     * Alurnya sama dengan SkillSpell.onActiveUpdate: pose cast frame 0..2 -> TAHAN di frame "dorong tangan" selama
     * ngumpulin tenaga -> sihir dilepas di frame CAST_RELEASE -> pose frame 3 sampai CAST_LOCK -> selesai.
     */
    private void updateCast(Entity target) {
        moving = false;
        if (castTarget != null && (castTarget.isDead || castTarget.life <= 0)) castTarget = null;
        Entity aim = castTarget != null ? castTarget : target;

        if (castTimer < CAST_LOCK) {
            int need = enraged ? ENRAGE_CHARGE : CHARGE_TICKS;
            if (castTimer == CAST_RELEASE - 1 && chargeTicks < need) {
                chargeTicks++;                 // pose ditahan, tenaga terkumpul
                gather();
                faceTowardTarget(aim);         // membidik terus selama ngecas
            } else {
                castTimer++;
                if (castTimer == CAST_RELEASE) release(aim);
            }
        }
        if (castTimer >= CAST_LOCK) {
            castCd = enraged ? ENRAGE_COOLDOWN : CAST_COOLDOWN;
            castTarget = null;
            state = WizardState.CHASE;
        }
    }

    /** Frame pukulan player (0-3) buat pose cast; sama kayak SkillSpell.getCastPoseFrame(). */
    private int castPoseFrame() {
        if (castTimer < CAST_RELEASE) return Math.min(2, castTimer * 3 / CAST_RELEASE);
        return 3;
    }

    private float chargeT() {
        int need = enraged ? ENRAGE_CHARGE : CHARGE_TICKS;
        return Math.min(1f, chargeTicks / (float) Math.max(1, need));
    }

    // ── Bola api yang melayang / meledak (bisa lebih dari satu) ──

    private static final class Fireball {
        float px, py, dx, dy, travelled;
        boolean flying = true, blasting;
        float bx, by;           // titik ledakan
        int blastTimer, blastFrames;
        float blastR;
        int damage;
        float power;
    }

    private final List<Fireball> balls = new ArrayList<>();

    // ── Efek burn (player kebakar) & tanah terbakar ──
    private static final int   BURN_FRAMES_MIN = 100, BURN_FRAMES_MAX = 220;   // lama player membara: 2,5 - 5,5 detik
    private static final int   BURN_DMG_MIN = 1, BURN_DMG_MAX = 4;             // damage api per 0,5 detik (nembus DEF)
    private static final float GROUND_RADIUS = 0.85f;                          // radius tanah terbakar = 85% radius ledakan
    private static final int   GROUND_LIFE_MIN = 100, GROUND_LIFE_MAX = 260;   // lama tanah menyala: 2,5 - 6,5 detik
    private static final int   GROUND_BURN_FRAMES = 60;                        // berdiri di tanah terbakar = kebakar 1,5 detik lagi
    private static final float GROUND_DMG_FRAC = 0.05f;                        // damage ke sekutu player per 0,5 detik = 5% damage ledakan

    /** Sihir dilepas: bola api muncul di telapak tangan dan melesat ke target. */
    private void release(Entity aim) {
        float[] h = handWorld();
        Fireball f = new Fireball();
        f.power = castPower;
        f.px = h[0];
        f.py = h[1];

        float ax, ay;
        if (aim != null) {
            ax = MinionTargeting.centerX(aim) - f.px;
            ay = MinionTargeting.centerY(aim) - f.py;
        } else {
            int[] d = faceVec();
            ax = d[0];
            ay = d[1];
        }
        float len = (float) Math.hypot(ax, ay);
        if (len < 1e-3f) { int[] d = faceVec(); ax = d[0]; ay = d[1]; len = 1f; }
        f.dx = ax / len;
        f.dy = ay / len;
        f.damage = Math.round(MIN_DAMAGE + (MAX_DAMAGE - MIN_DAMAGE) * f.power);
        balls.add(f);

        playNear(SFX_CAST, 0.8f + 3.2f * f.power);
        int n = 8 + (int) (10 * f.power);
        float fs = 1f + SIZE_BOOST * f.power;
        for (int i = 0; i < n; i++) {
            spawnSpark(f.px, f.py, f.dx * 2f + (rand.nextFloat() - .5f) * 3f, f.dy * 2f + (rand.nextFloat() - .5f) * 3f,
                    2.5f * fs, 10 + rand.nextInt(6), FIRE_Y, FIRE_R, 0.9f);
        }
    }

    /** Bunyi cuma kalau wizardnya cukup dekat dengan player (biar nggak berisik dari seberang peta). */
    private void playNear(String sfx, float volume) {
        if (Math.hypot(centerX() - playerCX(), centerY() - playerCY()) < 900) gp.playSE(sfx, volume);
    }

    /** Percikan api tersedot ke tangan; makin lama ngecas makin banyak & makin jauh asalnya. */
    private void gather() {
        float t = chargeT();
        float[] h = handWorld();
        int n = 1 + (int) (t * 2.5f);
        for (int i = 0; i < n; i++) {
            double a = rand.nextDouble() * Math.PI * 2;
            float dist = 24f + 26f * t + rand.nextFloat() * 8f;
            float cx = (float) Math.cos(a), cy = (float) Math.sin(a);
            spawnSpark(h[0] + cx * dist, h[1] + cy * dist, -cx * dist / 9f, -cy * dist / 9f,
                    2f + 2f * t + rand.nextFloat(), 9, FIRE_Y, FIRE_R, 1f);
        }
    }

    /** Target api: player, hero sekutu, minion Golem, dan Guardian biru. Monster lain & Guardian merah aman. */
    private List<Entity> victims() {
        List<Entity> out = new ArrayList<>();
        if (gp.player != null && !gp.player.isDead && gp.player.solidArea != null) out.add(gp.player);
        if (gp.inOutsideWorld() && gp.juggernaut != null
                && gp.juggernaut.isAlive() && gp.juggernaut.solidArea != null) out.add(gp.juggernaut);
        if (gp.inOutsideWorld() && gp.nyx != null
                && gp.nyx.isAlive() && gp.nyx.solidArea != null) out.add(gp.nyx);
        if (gp.inOutsideWorld() && gp.hellflame != null && gp.hellflame.isAlive()
                && gp.hellflame.solidArea != null) out.add(gp.hellflame);
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.swordTaoist)) out.add(gp.swordTaoist);
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.elf)) out.add(gp.elf);
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.knifeThrower)) out.add(gp.knifeThrower);
        if (Tamed.MinionTargeting.heroTargetable(gp, gp.pendekar)) out.add(gp.pendekar);
        if (gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g != null && !g.isDead && g.life > 0 && !g.isHostile()) out.add(g);
            }
        }
        if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
            for (Entity m : gp.deathTotemManager.getMinions()) {
                if (m instanceof GolemMinion && ((GolemMinion) m).isAlive() && m.life > 0 && m.solidArea != null) out.add(m);
            }
        }
        return out;
    }

    private static Rectangle boxOf(Entity e) {
        if (e instanceof Guardian) return ((Guardian) e).getHitBox();
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    /** True kalau titik dunia (wx, wy) nabrak collision dunia. Air nggak menghalangi sihir (sama kayak SkillSpell.blockedAt). */
    private boolean fireBlockedAt(float wx, float wy) {
        Rectangle box = new Rectangle((int) wx - 5, (int) wy - 5, 10, 10);
        for (Rectangle obj : gp.objCol.objects.near(box)) {
            if (box.intersects(obj) && !gp.waterBoxes.contains(obj)) return true;
        }
        return false;
    }

    /** Tanah bekas ledakan ikut menyala. Yang berdiri di dalamnya kebakar terus (player) / kena api (sekutu player). */
    private void spawnGroundFire(Fireball f) {
        if (gp.fireGround == null) return;
        final int tick = Math.max(2, Math.round(f.damage * GROUND_DMG_FRAC));
        final int burnDmg = BURN_DMG_MIN + Math.round((BURN_DMG_MAX - BURN_DMG_MIN) * f.power);
        int life = GROUND_LIFE_MIN + Math.round((GROUND_LIFE_MAX - GROUND_LIFE_MIN) * f.power);
        gp.fireGround.add(f.bx, f.by, f.blastR * GROUND_RADIUS, f.power, life, p -> {
            for (Entity e : victims()) {
                Rectangle b = boxOf(e);
                if (!p.contains((float) b.getCenterX(), (float) b.getCenterY(), 0f)) continue;
                if (e == gp.player) gp.player.ignite(GROUND_BURN_FRAMES, MonsterLevel.scale(this, burnDmg));
                else MinionTargeting.applyDamage(gp, e, tick, this);
            }
        });
    }

    /** Update semua bola api & percikan (jalan terus walau wizardnya lagi mati). */
    private void tickEffects() {
        if (!balls.isEmpty()) {
            List<Entity> vs = null;
            for (int i = balls.size() - 1; i >= 0; i--) {
                Fireball f = balls.get(i);
                if (f.flying) {
                    if (vs == null) vs = victims();
                    tickFlying(f, vs);
                }
                if (f.blasting) {
                    f.blastTimer++;
                    if (f.blastTimer >= f.blastFrames) f.blasting = false;
                }
                if (!f.flying && !f.blasting) balls.remove(i);
            }
        }
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark s = sparks.get(i);
            s.x += s.vx;
            s.y += s.vy;
            s.vx *= s.drag;
            s.vy *= s.drag;
            if (--s.life <= 0) sparks.remove(i);
        }
    }

    private void tickFlying(Fireball f, List<Entity> vs) {
        float fs = 1f + SIZE_BOOST * f.power;
        f.px += f.dx * FIRE_SPEED;
        f.py += f.dy * FIRE_SPEED;
        f.travelled += FIRE_SPEED;

        // ekor api + jelaga (makin gede kalau power-nya tinggi)
        int tail = 2 + (int) (2 * f.power);
        for (int i = 0; i < tail; i++) {
            spawnSpark(f.px - f.dx * 6f * fs, f.py - f.dy * 6f * fs,
                    -f.dx * 0.8f + (rand.nextFloat() - .5f) * 1.6f * fs, -f.dy * 0.8f + (rand.nextFloat() - .5f) * 1.6f * fs - 0.15f,
                    (3f + rand.nextFloat() * 3f) * fs, 12 + rand.nextInt(8) + (int) (6 * f.power), FIRE_Y, FIRE_R, 0.92f);
        }
        if (rand.nextInt(3) == 0) {
            spawnSpark(f.px - f.dx * 8f * fs, f.py - f.dy * 8f * fs, (rand.nextFloat() - .5f) * 0.8f, -0.5f - rand.nextFloat() * 0.5f,
                    3f * fs, 20, SMOKE, SMOKE, 0.95f);
        }

        int half = Math.round(11f * fs);
        Rectangle box = new Rectangle((int) f.px - half, (int) f.py - half, half * 2, half * 2);
        if (SwordTaoist.intercepts(gp, box)) {      // Sword Domain: bola api hancur, tanpa ledakan
            f.flying = false;
            return;
        }
        boolean hitBody = false;
        for (Entity e : vs) {
            if (box.intersects(boxOf(e))) { hitBody = true; break; }
        }
        boolean hitWall = !hitBody && fireBlockedAt(f.px, f.py);
        if (hitBody || hitWall || f.travelled >= RANGE_TILES * gp.tileSize) {
            // kalau nabrak tembok, ledakan digeser sedikit ke belakang biar nggak "di dalam" tembok
            explode(f, hitWall ? f.px - f.dx * FIRE_SPEED : f.px, hitWall ? f.py - f.dy * FIRE_SPEED : f.py, vs);
        }
    }

    private void explode(Fireball f, float x, float y, List<Entity> vs) {
        f.flying = false;
        f.blasting = true;
        f.blastTimer = 0;
        f.blastFrames = BLAST_FRAMES + (int) (10 * f.power);
        f.blastR = BLAST_RADIUS * (1f + BLAST_BOOST * f.power);
        f.bx = x;
        f.by = y;

        for (Entity e : vs) {
            Rectangle b = boxOf(e);
            if (Math.hypot(b.getCenterX() - f.bx, b.getCenterY() - f.by) <= f.blastR) {
                if (e == gp.player) {   // kena ledakan = kebakar (makin kuat tembakannya, makin lama & makin sakit)
                    gp.player.ignite(BURN_FRAMES_MIN + Math.round((BURN_FRAMES_MAX - BURN_FRAMES_MIN) * f.power),
                            BURN_DMG_MIN + Math.round((BURN_DMG_MAX - BURN_DMG_MIN) * f.power));
                }
                MinionTargeting.applyDamage(gp, e, f.damage, this);   // player kena DEF / armor / dodge seperti serangan monster biasa
            }
        }

        spawnGroundFire(f);   // tanahnya ikut kebakar
        playNear(SFX_IMPACT, 0.6f + 4.4f * f.power);
        float fs = 1f + SIZE_BOOST * f.power;
        int fire = 30 + (int) (60 * f.power);
        for (int i = 0; i < fire; i++) {
            double a = rand.nextDouble() * Math.PI * 2;
            float sp = (1.5f + rand.nextFloat() * 4.5f) * (1f + 0.7f * f.power);
            spawnSpark(f.bx, f.by, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp,
                    (2.5f + rand.nextFloat() * 3.5f) * (0.8f + 0.5f * f.power), 14 + rand.nextInt(14) + (int) (8 * f.power), FIRE_Y, FIRE_R, 0.9f);
        }
        int smoke = 8 + (int) (14 * f.power);
        for (int i = 0; i < smoke; i++) {
            double a = rand.nextDouble() * Math.PI * 2;
            spawnSpark(f.bx, f.by, (float) Math.cos(a) * 1.2f * fs, (float) Math.sin(a) * 1.2f * fs - 0.4f,
                    (5f + rand.nextFloat() * 3f) * fs, 28 + rand.nextInt(10), SMOKE, SMOKE, 0.94f);
        }
    }

    // ── Partikel ──

    private static final class Spark {
        float x, y, vx, vy, size, drag;
        int life, maxLife;
        Color c0, c1;   // warna awal -> akhir (di-lerp sesuai umur)
    }

    private final List<Spark> sparks = new ArrayList<>();

    private void spawnSpark(float x, float y, float vx, float vy, float size, int life, Color c0, Color c1, float drag) {
        if (sparks.size() >= MAX_SPARKS) return;
        Spark s = new Spark();
        s.x = x; s.y = y; s.vx = vx; s.vy = vy;
        s.size = size; s.maxLife = s.life = Math.max(1, life);
        s.c0 = c0; s.c1 = c1; s.drag = drag;
        sparks.add(s);
    }

    // ───────────────────────── Kena damage & mati ─────────────────────────

    @Override
    public void takeDamage(int dmg, player attacker) {
        if (!isAlive()) return;     // lagi muncul/hilang/mati: gak bisa dipukul

        life -= dmg;
        whiteFlashTimer = HIT_FLASH_FRAMES;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, dmg, Main.DamagePopup.Type.ENEMY);

        if (life <= 0) {
            life = 0;
            die();
            return;
        }

        if (!enraged && life <= maxLife * ENRAGE_HP) enraged = true;

        provokedTimer = PROVOKED_TICKS;
        // lagi ngecas: biarin sihirnya selesai, jangan diinterupsi
        if (state != WizardState.CAST) state = WizardState.CHASE;
    }

    private void die() {
        state = WizardState.DYING;
        dyingTimer = 0;
        respawnTimer = RESPAWN_TICKS;
        castTarget = null;
        hideHitbox();
        gp.player.killMonster(this);   // exp, level up, koin, potion, bounty
    }

    // ───────────────────────── Animasi ─────────────────────────

    private void tickAnimation() {
        if (state == WizardState.CAST) return;
        if (moving) {
            walkTick++;
            if (walkTick >= WALK_FRAME_TICKS) {
                walkTick = 0;
                walkFrame = (walkFrame + 1) % WizardLook.WALK_FRAMES;
            }
            idleTick = 0;
        } else {
            idleTick++;
            walkTick = 0;
        }
    }

    private BufferedImage currentFrame() {
        int r = dir;
        switch (state) {
            case DYING: return look.dead[r][deadFrame()];
            case CAST:  return look.cast[r][castPoseFrame()];
            default:    break;
        }
        if (moving) return look.walk[r][walkFrame % WizardLook.WALK_FRAMES];
        return look.idle[r][0];
    }

    /** Frame mati dari timer: sempoyongan -> jatuh -> tergeletak (diam di frame terakhir). Sama kayak Werewolf. */
    private int deadFrame() {
        if (dyingTimer < 8)  return 0;
        if (dyingTimer < 16) return 1;
        return WizardLook.DEAD_FRAMES - 1;
    }

    private float alpha() {
        switch (state) {
            case ABSENT:  return 0f;
            case LEAVING: return 1f - leaveTimer / (float) LEAVE_TICKS;
            case DYING:   return dyingTimer <= DEAD_LIE_TICKS ? 1f
                                : 1f - (dyingTimer - DEAD_LIE_TICKS) / (float) DEAD_FADE_TICKS;
            default:      return Math.min(1f, fadeIn / (float) FADE_IN_TICKS);
        }
    }

    // ───────────────────────── Gambar ─────────────────────────

    private float sx(float wx) { return wx - gp.player.x + gp.player.screenX; }
    private float sy(float wy) { return wy - gp.player.y + gp.player.screenY; }

    @Override
    public void draw(Graphics2D g2) {
        if (state == WizardState.ABSENT) return;

        float a = Math.max(0f, Math.min(1f, alpha()));

        int ts = gp.tileSize;
        int size = ts * 2;
        int ex = x - gp.player.x + gp.player.screenX;   // pojok kiri-atas sel wizard di layar (kayak screenX / screenY player)
        int ey = y - gp.player.y + gp.player.screenY;
        int ix = ex - ts / 2;                           // sprite player digambar 2 x tileSize, digeser persis begini
        int iy = ey - ts / 3;

        // di luar layar (ikut area pandang saat zoom): sprite gak usah digambar (bola api tetap, bisa masuk layar)
        boolean onScreen = !(ix + size < gp.viewMinX() - 50 || iy + size < gp.viewMinY() - 50
                          || ix > gp.viewMaxX() + 50 || iy > gp.viewMaxY() + 50);

        if (onScreen && a > 0f) {
            Composite old = g2.getComposite();

            // bayangan di bawah kaki (sama kayak bayangan player)
            if (state != WizardState.DYING) {
                int shadowW = ts - 20, shadowH = ts / 4;
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.39f * a));
                g2.setColor(Color.BLACK);
                Gfx.Fx.oval(g2, ix + (size - shadowW) / 2, (ey + ts) - shadowH / 2, shadowW, shadowH);
            }

            BufferedImage img = currentFrame();
            if (whiteFlashTimer > 0) img = HitFlash.whiteVersion(img);
            int bob = (state != WizardState.DYING && !moving && state != WizardState.CAST
                    && (idleTick / IDLE_BOB_TICKS) % 2 == 1) ? 1 : 0;   // tarikan napas: turun 1 piksel
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
            Gfx.Fx.sprite(g2, img, ix, iy + bob, size, size);
            g2.setComposite(old);

            // HP bar + nama (cuma pas hidup & sudah muncul penuh)
            if (isAlive() && fadeIn >= FADE_IN_TICKS) {
                int bw = 56, bh = 5;
                int bx = ix + (size - bw) / 2;
                int by = iy - 2;
                if (life < maxLife) {
                    g2.setColor(Color.DARK_GRAY);
                    g2.fillRect(bx, by, bw, bh);
                    g2.setColor(enraged ? new Color(255, 70, 40) : Color.RED);
                    g2.fillRect(bx, by, (int) ((double) life / maxLife * bw), bh);
                }
                if (showName) {
                    g2.setFont(new Font("Dialog", Font.BOLD, 11));
                    g2.setColor(Color.WHITE);
                    g2.drawString(name, bx + 4, by - 3);
                }
            }
        }

        drawFire(g2);
    }

    /** Semua efek api: cahaya & bola api di tangan waktu ngecas, bola api yang melayang, ledakan, percikan. */
    private void drawFire(Graphics2D g2) {
        boolean casting = state == WizardState.CAST;
        if (!casting && balls.isEmpty() && sparks.isEmpty()) return;

        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        for (Spark s : sparks) {
            float age = 1f - s.life / (float) s.maxLife;          // 0 baru lahir -> 1 mau mati
            float al = Math.max(0f, 1f - age * age);
            float r = s.size * (1f - 0.55f * age);
            g2.setColor(lerp(s.c0, s.c1, age, al));
            g2.fill(new Ellipse2D.Float(sx(s.x) - r, sy(s.y) - r, r * 2, r * 2));
        }

        if (casting) {
            drawHandGlow(g2);
            if (castTimer >= CAST_RELEASE - 1 && castTimer < CAST_RELEASE && chargeTicks > 0) drawCharge(g2);
        }

        for (Fireball f : balls) {
            if (f.flying) {
                float fs = 1f + SIZE_BOOST * f.power;
                float cx = sx(f.px), cy = sy(f.py);
                float fl = 0.9f + rand.nextFloat() * 0.25f;
                glow(g2, cx, cy, 34f * fl * fs, FIRE_O, 0.45f);
                glow(g2, cx, cy, 20f * fl * fs, FIRE_Y, 0.85f);
                g2.setColor(new Color(255, 250, 220));
                float r = 5.5f * fl * fs;
                g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
            }
            if (f.blasting) drawBlast(g2, f);
        }

        if (oldAA != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA);
    }

    /** Bola cahaya di depan tangan: membesar pas ngumpulin tenaga, memudar sesudah dilepas (sama kayak SkillSpell.drawHandGlow). */
    private void drawHandGlow(Graphics2D g2) {
        float t = castTimer < CAST_RELEASE
                ? castTimer / (float) CAST_RELEASE
                : 1f - (castTimer - CAST_RELEASE) / (float) Math.max(1, CAST_LOCK - CAST_RELEASE);
        int[] d = faceVec();
        float cx = sx(centerX() + d[0] * 20f);
        float cy = sy(centerY() + d[1] * 20f - 4f);
        float flicker = 0.9f + rand.nextFloat() * 0.2f;
        glow(g2, cx, cy, (10f + 22f * t) * flicker, FIRE_O, 0.55f * Math.max(0f, t));
        glow(g2, cx, cy, (4f + 8f * t) * flicker, Color.WHITE, 0.9f * Math.max(0f, t));
    }

    /** Bola api yang membesar di tangan selama ngecas (sama kayak SkillFire.drawCharge, tanpa bar). */
    private void drawCharge(Graphics2D g2) {
        float t = chargeT();
        boolean full = chargeTicks >= (enraged ? ENRAGE_CHARGE : CHARGE_TICKS);
        float[] h = handWorld();
        float cx = sx(h[0]), cy = sy(h[1]);
        float f = 0.9f + rand.nextFloat() * 0.25f;
        float pulse = full ? 1f + 0.18f * (float) Math.sin(chargeTicks * 0.6) : 1f;
        float r = (12f + 30f * t * castPower) * f * pulse;
        glow(g2, cx, cy, r * 1.6f, FIRE_R, 0.30f + 0.25f * t);
        glow(g2, cx, cy, r, FIRE_O, 0.65f);
        glow(g2, cx, cy, r * 0.55f, FIRE_Y, 0.9f);
        g2.setColor(new Color(255, 250, 220));
        float core = r * 0.2f;
        g2.fill(new Ellipse2D.Float(cx - core, cy - core, core * 2, core * 2));
    }

    /** Ledakan: cahaya + ring (sama kayak SkillFire.drawEffect). */
    private void drawBlast(Graphics2D g2, Fireball f) {
        float t = f.blastTimer / (float) f.blastFrames;       // 0 -> 1
        float cx = sx(f.bx), cy = sy(f.by);
        glow(g2, cx, cy, f.blastR * (0.7f + 0.5f * t), FIRE_O, 0.8f * (1f - t));
        glow(g2, cx, cy, f.blastR * 0.45f * (1f - t * 0.5f), Color.WHITE, 0.9f * (1f - t) * (1f - t));
        if (f.power > 0f) glow(g2, cx, cy, f.blastR * (0.5f + 0.5f * t), FIRE_R, 0.55f * f.power * (1f - t));

        float rr = f.blastR * (0.3f + 0.7f * t);
        g2.setStroke(new BasicStroke(Math.max(1f, (5f + 3f * f.power) * (1f - t))));
        g2.setColor(new Color(255, 190, 70, (int) (230 * (1f - t))));
        g2.draw(new Ellipse2D.Float(cx - rr, cy - rr, rr * 2, rr * 2));

        if (f.power > 0.3f) {   // ledakan kuat: ring kedua menyusul
            float t2 = Math.max(0f, (t - 0.2f) / 0.8f);
            float r2 = f.blastR * (0.2f + 0.8f * t2);
            g2.setStroke(new BasicStroke(Math.max(1f, 4f * (1f - t2))));
            g2.setColor(new Color(255, 120, 40, (int) (200 * (1f - t2))));
            g2.draw(new Ellipse2D.Float(cx - r2, cy - r2, r2 * 2, r2 * 2));
        }
        g2.setStroke(new BasicStroke(1f));
    }

    private static Color lerp(Color a, Color b, float t, float alpha) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (a.getRed()   + (b.getRed()   - a.getRed())   * t);
        int g = (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t);
        int bl = (int) (a.getBlue() + (b.getBlue()  - a.getBlue())  * t);
        return new Color(r, g, bl, Math.max(0, Math.min(255, (int) (alpha * 255))));
    }

    /** Cahaya bulat lembut (gradien radial) di koordinat LAYAR. */
    private void glow(Graphics2D g2, float cx, float cy, float r, Color c, float alpha) {
        if (r < 1f || alpha <= 0f) return;
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        g2.setPaint(new RadialGradientPaint(cx, cy, r, new float[] { 0f, 1f },
                new Color[] { new Color(c.getRed(), c.getGreen(), c.getBlue(), a),
                              new Color(c.getRed(), c.getGreen(), c.getBlue(), 0) }));
        g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }
}
