package Entitas;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import Main.GamePanel;
import Object.Weapon;

/** Nyx the Shadowblade: hero assassin yang didapat dari spin dan dipanggil lewat menu tombol J. */
public class Nyx extends Entity {

    private static final int HOME_COL = 697, HOME_ROW = 157;
    private static final Rectangle SIGHT_BOX = new Rectangle(-4, -4, 8, 8);

    // Assassin: HP lebih rendah dari Juggernaut, tetapi serangannya cepat dan punya 20% dodge.
    private static final int MAX_LIFE = 1800;
    private static final int HIT_DAMAGE = 105;
    private static final int DODGE_CHANCE_PERCENT = 20;
    private static final int RESPAWN_TICKS = 600;
    private static final int ATTACK_COOLDOWN = 8;
    private static final double MOVE_SPEED = 2.2;
    private static final double ATTACK_TILES = 0.85;
    private static final int SIGHT_TILES = 8;
    private static final int LEASH_TILES = 12;
    private static final int STOP_TILES = 2;
    private static final int FAR_TILES = 16;
    private static final int ACTIVE_TILES = 30;

    // Skill Shadow Strike: hilang, muncul di belakang musuh, tusuk, dash tembus, tebas, balik ke player.
    private static final int SKILL_COOLDOWN = 400;
    private static final int VANISH_TICKS = 10, APPEAR_TICKS = 6, STAB_TICKS = 19, DASH_TICKS = 8;
    private static final int SLASH_TICKS = 19, LEAVE_TICKS = 8, ARRIVE_TICKS = 8;
    private static final int SKILL_HIT_TICK = 10;

    // Habis balik dari skill, kalau musuh belum mati Nyx lempar shuriken.
    private static final int THROW_TICKS = 12, THROW_RELEASE_TICK = 6;
    private static final int SHURIKEN_COUNT = 3;
    private static final int SHURIKEN_SPREAD_DEG = 12;
    private static final int SHURIKEN_DAMAGE = 60;
    private static final double SHURIKEN_SPEED = 9;
    private static final int SHURIKEN_LIFE = 60;
    private static final Rectangle SHURIKEN_BOX = new Rectangle(-6, -6, 12, 12);
    private static final Polygon SHURIKEN_SHAPE = new Polygon();
    static {
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4, r = i % 2 == 0 ? 9 : 3;
            SHURIKEN_SHAPE.addPoint((int) Math.round(Math.cos(a) * r), (int) Math.round(Math.sin(a) * r));
        }
    }

    // Frenzy: HP di bawah 50% -> tebas (state 4) berkali-kali, tiap tebasan teleport ke sisi lain target acak.
    private static final int FRENZY_SLASHES = 100;
    private static final int FRENZY_SLASH_TICKS = 5, FRENZY_HIT_TICK = 3;
    private static final int FRENZY_COOLDOWN = 1200;

    // Latihan tanding lawan Juggernaut (HeroSparring): cuma skill ulti (Shadow Strike), damage dimatikan
    private static final int SPAR_SKILL_COOLDOWN = 30;        // jeda antar Shadow Strike waktu latihan (aslinya SKILL_COOLDOWN)
    private static final double SPAR_ATTACK_CHANCE = 0.003;   // peluang per tick tebas biasa kalau menempel (jarang sekali)
    private static final int SPAR_WALK_GIVEUP = 2400;         // jalan ke ring selama ini belum sampai = pindah langsung

    private static final class Shuriken {
        double x, y, vx, vy;
        int age;
    }

    private enum State { POST, FOLLOW, RETURN }
    private enum Skill { NONE, VANISH, APPEAR, STAB, DASH, SLASH, LEAVE, ARRIVE, THROW, FRENZY }

    private static NyxLook sharedLook;
    private static Weapon sword;

    private final GamePanel gp;
    private final NyxLook look;
    private final NyxAttack attack = new NyxAttack();
    private final RaiderPathing path;
    private final Random random = new Random();

    private State state = State.POST;
    private Entity enemy;
    private Entity attackTarget;
    private int homeX, homeY;
    private int facing = 0; // 0 bawah, 1 atas, 2 kiri, 3 kanan
    private int animTick = 0;
    private int attackCooldown = 0;
    private int dodgeTimer = 0;
    private boolean moving = false;

    private Skill skill = Skill.NONE;
    private int skillTick = 0, skillCooldown = 0;
    private Entity skillTarget;
    private int behindX, behindY;               // titik muncul di belakang musuh (x, y entity)
    private double skillFX, skillFY;            // arah maju (dari belakang musuh menembus ke depan)
    private int dashFromX, dashFromY, dashToX, dashToY;
    private final List<Shuriken> shurikens = new ArrayList<>();
    private int frenzyCooldown = 0, frenzyCount = 0, frenzyTick = 0;
    private Entity frenzyFirstTarget;
    private Juggernaut sparPartner;                         // != null = lagi latihan tanding lawan Juggernaut
    private double sparCol, sparRow;                        // tempat berdiri di ring (tile)
    private int sparX, sparY, sparWalkTicks;                // tempat berdiri di ring (piksel), lama jalan ke ring
    private boolean sparArrived = false, sparSettled = false;
    private boolean sparBusy = false;                       // true = ada musuh asli: lawan dulu, latihan nunggu
    private boolean skillFollowUp = false;      // true = putaran kedua (habis shuriken): cuma teleport + tusuk

    // ---- keterangan buat halaman PAHLAWAN di backpack
    public static int baseLife() { return MAX_LIFE; }

    public static String passiveInfo() { return DODGE_CHANCE_PERCENT + "% chance to dodge attacks"; }

    public static HeroSkillInfo[] skillInfos() {
        return new HeroSkillInfo[] {
            new HeroSkillInfo("nyx_tebas", "Double Slash",
                    HIT_DAMAGE + " x2 per combo", "1 enemy, close range",
                    HeroSkillInfo.sec(ATTACK_COOLDOWN), "Basic attack, no extra effect."),
            new HeroSkillInfo("nyx_shadow", "Shadow Strike",
                    "3 x " + HIT_DAMAGE + " + " + SHURIKEN_COUNT + " shuriken x " + SHURIKEN_DAMAGE
                            + " (max " + HeroSkillInfo.num(3 * HIT_DAMAGE + SHURIKEN_COUNT * SHURIKEN_DAMAGE) + ")",
                    "1 target, range " + SIGHT_TILES + " tiles", HeroSkillInfo.sec(SKILL_COOLDOWN),
                    "Vanishes behind the enemy, stabs, dashes back with a slash, throws shuriken, then stabs again."),
            new HeroSkillInfo("nyx_frenzy", "Frenzy",
                    HIT_DAMAGE + " x " + FRENZY_SLASHES + " slashes (max "
                            + HeroSkillInfo.num(HIT_DAMAGE * FRENZY_SLASHES) + ")",
                    "random visible enemy", HeroSkillInfo.sec(FRENZY_COOLDOWN),
                    "Teleporting slash chain for " + HeroSkillInfo.sec(FRENZY_SLASHES * FRENZY_SLASH_TICKS)
                            + ". Used automatically when HP is below 50%. (The preview is only a short clip.)")
        };
    }

    /** Pedang dasar player, dibuat sekali untuk semua frame Nyx. */
    static synchronized Weapon sword() {
        if (sword == null) sword = new Weapon("Basic Sword", "Sword");
        return sword;
    }

    /** Frame badan + senjata dengan layer senjata belakang/depan yang sama seperti player. */
    static void drawFrame(Graphics2D g2, BufferedImage body, String state, String dir,
                          int frame, int x, int y, int size) {
        Weapon w = sword();
        HeldWeapon.draw(g2, w, true, state, dir, frame, body, x, y, size);
        if ("up".equals(dir)) HeldWeapon.draw(g2, w, false, state, dir, frame, body, x, y, size);
        Gfx.Fx.sprite(g2, body, x, y, size, size);
        if (!"up".equals(dir)) HeldWeapon.draw(g2, w, false, state, dir, frame, body, x, y, size);
    }

    private Nyx(GamePanel gp) {
        super(gp);
        this.gp = gp;
        if (sharedLook == null) sharedLook = NyxLook.get();
        this.look = sharedLook;
        this.path = new RaiderPathing(gp, this);
        this.name = "Nyx";
        this.maxLife = MAX_LIFE;
        this.life = MAX_LIFE;
        this.solidArea = new Rectangle(8, 16, 32, 32);
        this.solidAreaDefaultX = solidArea.x;
        this.solidAreaDefaultY = solidArea.y;
    }

    /** Portrait untuk daftar spin. */
    public static BufferedImage portrait() {
        return NyxLook.get().idle[0][0];
    }

    /** Spawn di pos awal istana setelah Nyx didapat dari gacha. */
    public static Nyx spawn(GamePanel gp) {
        Nyx n = new Nyx(gp);
        int ts = gp.tileSize;
        n.x = HOME_COL * ts;
        n.y = HOME_ROW * ts;
        search:
        for (int r = 0; r <= 10; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    int px = (HOME_COL + dx) * ts, py = (HOME_ROW + dy) * ts;
                    if (!gp.colision.isBlockedByWorld(n.solidArea, px, py)) {
                        n.x = px;
                        n.y = py;
                        break search;
                    }
                }
            }
        }
        n.homeX = n.x;
        n.homeY = n.y;
        return n;
    }

    public boolean isAlive() { return !isDead && life > 0; }
    public boolean isFollowing() { return isAlive() && state == State.FOLLOW; }
    public int getSortY() { return y + gp.tileSize; }

    public Rectangle getBodyBox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    public boolean isOnScreen() {
        if (!isAlive()) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx > -3 * ts && sx < gp.screenWidth + 3 * ts
                && sy > -3 * ts && sy < gp.screenHeight + 3 * ts;
    }

    /** Panggil Nyx atau suruh pulang. Maksimal dua hero mengikuti player. */
    public void toggleCall() {
        if (!gp.inOutsideWorld() || isDead) return;
        if (state != State.FOLLOW && gp.heroRoster.calledCount() >= Main.HeroRoster.MAX_CALLED_HEROES) return;
        if (state == State.FOLLOW) {
            state = State.RETURN;
            enemy = null;
            attackTarget = null;
            attack.cancel();
            cancelSkill();
        } else {
            state = State.FOLLOW;
            if (distanceToPlayer() > FAR_TILES * gp.tileSize) warpNearPlayer();
        }
    }

    private final HeroRegen regen = new HeroRegen();

    public void update() {
        updateHero();
        gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).update(this, isAlive(), facing, "Nyx", isFollowing());
    }

    private void updateHero() {
        updateShurikens();
        if (isDead) {
            if (++respawnTimer >= RESPAWN_TICKS) respawn();
            return;
        }

        animTick++;
        regen.update(this);                       // HP pulih pelan kalau lagi tenang
        if (dodgeTimer > 0) dodgeTimer--;
        if (attackCooldown > 0) attackCooldown--;
        if (skillCooldown > 0) skillCooldown--;
        if (frenzyCooldown > 0) frenzyCooldown--;

        if (skill != Skill.NONE) { updateSkill(); return; }

        // Kunci target sampai kedua tebasan selesai; gerakan target tidak membatalkan combo.
        if (attack.active()) {
            int hits = attack.update();
            while (hits-- > 0) {
                if (attackTarget != null && RoyalWizard.isLive(attackTarget)) {
                    Entity hit = attackTarget;
                    gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).grave().strike(hit, HIT_DAMAGE, true, d -> hurt(hit, d));
                    gp.playSEAt(this, "SwordSfx1.wav");
                }
            }
            if (!attack.active()) {
                attackTarget = null;
                attackCooldown = ATTACK_COOLDOWN;
            }
            moving = false;
            return;
        }

        if (sparPartner != null && state == State.FOLLOW) {   // dipanggil player: latihan ditunda (Juggernaut nunggu di ring)
            sparArrived = false;                             // begitu dipulangkan, jalan langsung ke ring, bukan ke pos dulu
            sparBusy = false;
            sparWalkTicks = 0;
        }
        if (sparPartner != null && state != State.FOLLOW) {
            if (state == State.RETURN) state = State.POST;   // dipulangkan di tengah latihan: langsung ke ring, nggak mampir ke pos
            boolean wasBusy = sparBusy;
            if (animTick % 8 == 0) sparBusy = findEnemy() != null;   // musuh asli masuk: lawan dulu, jangan latihan
            if (sparBusy) {
                sparArrived = false;                         // habis musuhnya beres, jalan balik ke ring dulu
                if (!wasBusy) enemy = null;
            } else {
                if (wasBusy) {                               // musuh sudah habis: lanjut latihan (bukan berhenti)
                    enemy = null;
                    sparWalkTicks = 0;
                }
                updateSpar();
                return;
            }
        }
        if (state == State.FOLLOW && gp.player.isDead) state = State.RETURN;
        if (state == State.POST && distanceToPlayer() > ACTIVE_TILES * gp.tileSize) { moving = false; return; }

        if (state != State.RETURN) {
            if (!validEnemy(enemy)) enemy = null;
            // Scan kandidat secara berkala, bukan setiap frame saat tidak ada target.
            if (animTick % 8 == 0) {
                Entity candidate = findEnemy();
                if (candidate != null || enemy == null) enemy = candidate;
            }
            if (enemy != null) {
                if (frenzyCooldown == 0 && life * 2 < maxLife && startFrenzy()) return;
                if (skillCooldown == 0 && startSkill(enemy)) return;
                if (edgeDistanceTo(enemy) <= ATTACK_TILES * gp.tileSize) {
                    moving = false;
                    face(enemy.x - x, enemy.y - y);
                    if (attackCooldown == 0) {
                        attackTarget = enemy;
                        attack.start(directionName());
                    }
                } else {
                    int oldX = x, oldY = y;
                    path.step(centerX(enemy) - centerX(), centerY(enemy) - centerY(), MOVE_SPEED);
                    moving = x != oldX || y != oldY;
                    if (moving) face(path.faceDX, path.faceDY);
                }
                return;
            }
        }

        if (state == State.FOLLOW) updateFollow();
        else if (state == State.RETURN) updateReturn();
        else moving = false;
    }

    /** Mulai Shadow Strike ke target. false = nggak ada tempat muncul di belakang musuh. */
    private boolean startSkill(Entity target) {
        if (!findBehind(target)) { skillCooldown = 60; return false; }
        skillTarget = target;
        attack.cancel();
        face(centerX(target) - centerX(), centerY(target) - centerY());
        setSkill(Skill.VANISH);
        return true;
    }

    private void setSkill(Skill s) { skill = s; skillTick = 0; }

    /** Dua skill Nyx: Shadow Strike dan Frenzy bisa dipilih manual dari menu pahlawan. */
    public int commandSkillCount() { return 2; }

    public String commandSkillName(int index) {
        String name = rawSkillName(index);
        return gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).unlocked(index) ? name : name + " (Lv " + Item.HeroGear.skillLevel(index) + ")";
    }

    private String rawSkillName(int index) {
        if (index == 0) return "Shadow Strike";
        if (index == 1) return "Frenzy";
        return "Skill";
    }

    public double commandSkillRangeTiles(int index) {
        return index == 0 || index == 1 ? SIGHT_TILES : 0.0;
    }

    public boolean canCommandSkill(int index) {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).unlocked(index)) return false;
        if (!isAlive() || sparPartner != null || skill != Skill.NONE || attack.active()) return false;
        if (index == 0) return skillCooldown <= 0;
        if (index == 1) return frenzyCooldown <= 0;
        return false;
    }

    /** Klik titik dekat musuh = skill ke musuh itu. Klik tempat kosong / acak = skill tetap jalan ke titik itu. */
    public boolean castCommandSkill(int index, int worldX, int worldY) {
        if (!canCommandSkill(index)) return false;
        Entity target = commandTargetAt(worldX, worldY);
        if (target == null) {
            CastMarker marker = new CastMarker(gp, worldX, worldY);   // sasaran siluman, nggak kena damage
            if (index == 0) return startSkill(marker);
            if (index == 1) return startFrenzy(marker);
            return false;
        }
        enemy = target;
        if (index == 0) return startSkill(target);
        if (index == 1) return startFrenzy(target);
        return false;
    }

    private Entity commandTargetAt(int worldX, int worldY) {
        List<Entity> candidates = new ArrayList<>();
        if (gp.inOutsideWorld()) {
            if (gp.monsters != null) {
                for (Entity e : gp.monsters) if (e != null) candidates.add(e);
            }
            if (gp.guardians != null) {
                for (Guardian g : gp.guardians) if (g != null && g.isHostile()) candidates.add(g);
            }
        } else {
            candidates.addAll(gp.heroEscort.domainEnemies());
        }

        Entity best = null;
        double bestAimDistance = Double.POSITIVE_INFINITY;
        for (Entity candidate : candidates) {
            if (!canSee(candidate)) continue;
            double aimDistance = Math.hypot(centerX(candidate) - worldX, centerY(candidate) - worldY);
            double tolerance = Math.max(gp.tileSize * 1.25,
                    Math.max(candidate.solidArea.width, candidate.solidArea.height) * 0.75);
            if (aimDistance <= tolerance && aimDistance < bestAimDistance) {
                best = candidate;
                bestAimDistance = aimDistance;
            }
        }
        return best;
    }

    private void cancelSkill() {
        skill = Skill.NONE;
        skillTarget = null;
        skillFollowUp = false;
        frenzyFirstTarget = null;
    }

    /** Jarak pusat Nyx ke pusat musuh pas berdiri nempel di sisinya. */
    private double standoff(Entity e) {
        return Math.max(e.solidArea.width, e.solidArea.height) / 2.0 + solidArea.width / 2.0 + 6;
    }

    /** Cari titik di sisi seberang musuh (dari posisi Nyx). Geser sudut kalau kena tembok. */
    private boolean findBehind(Entity e) {
        if (e == null || e.solidArea == null) return false;
        double dx = centerX(e) - centerX(), dy = centerY(e) - centerY();
        double len = Math.hypot(dx, dy);
        if (len < 1) { dx = 0; dy = 1; len = 1; }
        double ux = dx / len, uy = dy / len, gap = standoff(e);
        for (int deg : new int[] { 0, 40, -40, 80, -80, 120, -120 }) {
            double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
            double vx = ux * c - uy * s, vy = ux * s + uy * c;
            int px = (int) (centerX(e) + vx * gap) - solidArea.x - solidArea.width / 2;
            int py = (int) (centerY(e) + vy * gap) - solidArea.y - solidArea.height / 2;
            if (!gp.colision.isBlockedByWorld(solidArea, px, py)) {
                behindX = px;
                behindY = py;
                skillFX = -vx;
                skillFY = -vy;
                return true;
            }
        }
        return false;
    }

    private void skillHit() {
        if (!RoyalWizard.isLive(skillTarget)) return;
        hurt(skillTarget, HIT_DAMAGE);
        gp.playSEAt(this, "SwordSfx1.wav");
    }

    private void updateSkill() {
        if (skill != Skill.LEAVE && skill != Skill.ARRIVE && skill != Skill.THROW && skill != Skill.FRENZY
                && (skillTarget == null || !RoyalWizard.isLive(skillTarget))) setSkill(Skill.LEAVE);
        skillTick++;
        moving = false;
        switch (skill) {
        case VANISH:
            if (skillTick >= VANISH_TICKS) {
                x = behindX;
                y = behindY;
                face((int) (skillFX * 100), (int) (skillFY * 100));
                setSkill(Skill.APPEAR);
            }
            break;
        case APPEAR:
            if (skillTick >= APPEAR_TICKS) setSkill(Skill.STAB);
            break;
        case STAB:
            if (skillTick == SKILL_HIT_TICK) skillHit();
            if (skillTick >= STAB_TICKS) {
                if (skillFollowUp) { finishSkill(); break; }
                double gap = standoff(skillTarget);
                dashFromX = x;
                dashFromY = y;
                dashToX = (int) (centerX(skillTarget) + skillFX * gap) - solidArea.x - solidArea.width / 2;
                dashToY = (int) (centerY(skillTarget) + skillFY * gap) - solidArea.y - solidArea.height / 2;
                setSkill(Skill.DASH);
            }
            break;
        case DASH: {
            moving = true;
            double t = (double) skillTick / DASH_TICKS;
            int nx = dashFromX + (int) ((dashToX - dashFromX) * t);
            int ny = dashFromY + (int) ((dashToY - dashFromY) * t);
            if (gp.colision.isBlockedByWorld(solidArea, nx, ny)) skillTick = DASH_TICKS;
            else { x = nx; y = ny; }
            if (skillTick >= DASH_TICKS) {
                moving = false;
                face(centerX(skillTarget) - centerX(), centerY(skillTarget) - centerY());   // tebas balik ke musuh
                setSkill(Skill.SLASH);
            }
            break;
        }
        case SLASH:
            if (skillTick == SKILL_HIT_TICK) skillHit();
            if (skillTick >= SLASH_TICKS) setSkill(Skill.LEAVE);
            break;
        case LEAVE:
            if (skillTick >= LEAVE_TICKS) {
                if (state == State.FOLLOW) warpNearPlayer();
                else if (sparring()) { x = sparX; y = sparY; }            // latihan: balik ke tempat berdiri di ring
                else if (sparPartner == null) { x = homeX; y = homeY; }   // bukan latihan: balik ke pos. Latihan ditunda gara-gara musuh asli: muncul di tempat, jangan teleport ke pos
                setSkill(Skill.ARRIVE);
            }
            break;
        case ARRIVE:
            if (skillTick >= ARRIVE_TICKS) {
                if (validEnemy(skillTarget)) {
                    face(centerX(skillTarget) - centerX(), centerY(skillTarget) - centerY());
                    setSkill(Skill.THROW);
                } else {
                    finishSkill();
                }
            }
            break;
        case FRENZY:
            if (frenzyTick == 0) {   // tebasan pertama memakai target bidikan; berikutnya memilih musuh yang terlihat
                Entity t = frenzyFirstTarget;
                frenzyFirstTarget = null;
                if (t == null || !validEnemy(t) || !findBehind(t)) {
                    t = pickFrenzyTarget();
                    if (t == null || !findBehind(t)) { skillTarget = null; setSkill(Skill.LEAVE); break; }
                }
                skillTarget = t;
                x = behindX;
                y = behindY;
                face((int) (skillFX * 100), (int) (skillFY * 100));
            }
            frenzyTick++;
            if (frenzyTick == FRENZY_HIT_TICK) skillHit();
            if (frenzyTick >= FRENZY_SLASH_TICKS) {
                frenzyTick = 0;
                if (++frenzyCount >= FRENZY_SLASHES) { skillTarget = null; setSkill(Skill.LEAVE); }
            }
            break;
        case THROW:
            if (skillTick == THROW_RELEASE_TICK) throwShurikens();
            if (skillTick >= THROW_TICKS) {
                if (validEnemy(skillTarget) && findBehind(skillTarget)) {
                    skillFollowUp = true;
                    face(centerX(skillTarget) - centerX(), centerY(skillTarget) - centerY());
                    setSkill(Skill.VANISH);
                } else {
                    finishSkill();
                }
            }
            break;
        default:
            break;
        }
    }

    /** Mulai Frenzy; AI memilih sendiri, sedangkan cast manual memakai target bidikan. */
    private boolean startFrenzy() {
        return startFrenzy(pickFrenzyTarget());
    }

    private boolean startFrenzy(Entity firstTarget) {
        if (!gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).unlocked(1)) return false;
        if (!validEnemy(firstTarget) || !(firstTarget instanceof CastMarker || canSee(firstTarget))) return false;
        UltCutin.request(this, "NYX", "FRENZY", look.idle[0][0], null,
        new java.awt.Color(88, 40, 120), () -> {
            releaseFrenzy(firstTarget);
            return true;
        });
        return true;
    }

    private void releaseFrenzy(Entity firstTarget) {
        attack.cancel();
        frenzyCooldown = FRENZY_COOLDOWN;
        frenzyFirstTarget = firstTarget;
        frenzyCount = 0;
        frenzyTick = 0;
        setSkill(Skill.FRENZY);
    }

    /** Satu musuh acak dari semua musuh yang kelihatan Nyx sekarang, atau null. */
    private Entity pickFrenzyTarget() {
        Entity pick = null;
        int n = 0;
        if (!gp.inOutsideWorld()) {                // di dalam domain: cuma monster domain yang agresif
            for (Entity e : gp.heroEscort.domainEnemies()) {
                if (canSee(e) && random.nextInt(++n) == 0) pick = e;
            }
            return pick;
        }
        if (gp.monsters != null) {
            for (Entity e : gp.monsters) {
                if (canSee(e) && random.nextInt(++n) == 0) pick = e;
            }
        }
        if (gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g != null && g.isHostile() && canSee(g) && random.nextInt(++n) == 0) pick = g;
            }
        }
        return pick;
    }

    private void finishSkill() {
        cancelSkill();
        enemy = null;
        skillCooldown = sparring() ? SPAR_SKILL_COOLDOWN : SKILL_COOLDOWN;
        attackCooldown = ATTACK_COOLDOWN;
    }

    /** Lempar kipas shuriken ke arah musuh. */
    private void throwShurikens() {
        if (!validEnemy(skillTarget)) return;
        double sx = centerX(), sy = centerY();
        double base = Math.atan2(centerY(skillTarget) - sy, centerX(skillTarget) - sx);
        for (int i = 0; i < SHURIKEN_COUNT; i++) {
            double a = base + Math.toRadians((i - (SHURIKEN_COUNT - 1) / 2.0) * SHURIKEN_SPREAD_DEG);
            Shuriken s = new Shuriken();
            s.x = sx;
            s.y = sy;
            s.vx = Math.cos(a) * SHURIKEN_SPEED;
            s.vy = Math.sin(a) * SHURIKEN_SPEED;
            shurikens.add(s);
        }
    }

    private void updateShurikens() {
        for (int i = shurikens.size() - 1; i >= 0; i--) {
            Shuriken s = shurikens.get(i);
            s.x += s.vx;
            s.y += s.vy;
            s.age++;
            Entity hit = s.age > 1 ? enemyAt((int) s.x, (int) s.y) : null;
            if (hit != null) {
                hurt(hit, SHURIKEN_DAMAGE);
                gp.playSEAt(this, "SwordSfx1.wav");
            }
            if (hit != null || s.age >= SHURIKEN_LIFE || gp.colision.isBlockedByWorld(SIGHT_BOX, (int) s.x, (int) s.y)) {
                shurikens.remove(i);
            }
        }
    }

    /** Musuh hidup yang kena kotak shuriken di titik (px, py), atau null. */
    private Entity enemyAt(int px, int py) {
        Rectangle box = new Rectangle(px + SHURIKEN_BOX.x, py + SHURIKEN_BOX.y, SHURIKEN_BOX.width, SHURIKEN_BOX.height);
        if (sparring() && sparPartner.isAlive() && box.intersects(bodyOf(sparPartner))) return sparPartner;   // latihan: kena Juggernaut = nggak ada damage
        if (!gp.inOutsideWorld()) {
            for (Entity e : gp.heroEscort.domainEnemies()) {
                if (e.solidArea != null && box.intersects(bodyOf(e))) return e;
            }
            return null;
        }
        if (gp.monsters != null) {
            for (Entity e : gp.monsters) {
                if (e != null && e.solidArea != null && RoyalWizard.isLive(e) && box.intersects(bodyOf(e))) return e;
            }
        }
        if (gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g != null && g.isHostile() && g.solidArea != null && RoyalWizard.isLive(g) && box.intersects(bodyOf(g))) return g;
            }
        }
        return null;
    }

    private static Rectangle bodyOf(Entity e) {
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    private void drawShurikens(Graphics2D g2) {
        AffineTransform old = g2.getTransform();
        for (Shuriken s : shurikens) {
            g2.setTransform(old);
            g2.translate((int) s.x - gp.player.x + gp.player.screenX, (int) s.y - gp.player.y + gp.player.screenY);
            g2.rotate(s.age * 0.7);
            g2.setColor(new Color(38, 38, 50));
            g2.fillPolygon(SHURIKEN_SHAPE);
            g2.setColor(new Color(190, 170, 255));
            g2.drawPolygon(SHURIKEN_SHAPE);
        }
        g2.setTransform(old);
    }

    /** 0..1: transparansi badan pas hilang / muncul. */
    private float skillAlpha() {
        switch (skill) {
        case VANISH: return 1f - (float) skillTick / VANISH_TICKS;
        case APPEAR: return (float) skillTick / APPEAR_TICKS;
        case LEAVE:  return 1f - (float) skillTick / LEAVE_TICKS;
        case ARRIVE: return (float) skillTick / ARRIVE_TICKS;
        default:     return 1f;
        }
    }

    // =====================================================================  latihan tanding (HeroSparring)

    /** Hidup dan nggak lagi ikut player (di pos atau lagi dipulangkan) = boleh diajak latihan. */
    boolean sparOk() { return isAlive() && state != State.FOLLOW; }

    /** Lagi latihan beneran (bukan lagi ngelawan musuh asli / dipanggil player): damage antar hero dimatikan. */
    private boolean sparring() { return sparPartner != null && !sparBusy && state != State.FOLLOW; }

    /** Sudah berdiri di posisi di ring dan siap tanding (dipanggil player = nggak siap, lawannya nunggu). */
    boolean sparIsReady() { return sparPartner != null && sparArrived && state != State.FOLLOW; }

    void beginSpar(Juggernaut partner, double col, double row) {
        if (state == State.RETURN) state = State.POST;       // lagi pulang ke pos: langsung ke ring saja
        sparPartner = partner;
        sparCol = col;
        sparRow = row;
        int[] s = HeroSparring.freeSpot(gp, this, col, row);
        sparX = s[0];
        sparY = s[1];
        sparArrived = false;
        sparSettled = false;
        sparBusy = false;
        sparWalkTicks = 0;
        enemy = null;
        attackTarget = null;
        attack.cancel();
        cancelSkill();
        skillCooldown = 0;
    }

    /** Latihan selesai / batal: kalau masih di pos, pulang. */
    void endSpar() {
        if (sparPartner == null) return;
        sparPartner = null;
        sparBusy = false;
        enemy = null;
        attackTarget = null;
        attack.cancel();
        cancelSkill();
        moving = false;
        if (state == State.POST) {
            if (distanceToPlayer() > FAR_TILES * gp.tileSize) { x = homeX; y = homeY; }
            else state = State.RETURN;
        }
    }

    /** Begitu player cukup dekat, collision ring sudah dimuat: cari ulang tempat berdiri yang benar-benar kosong. */
    private void sparSettle() {
        if (sparSettled) return;
        sparSettled = true;
        int[] s = HeroSparring.freeSpot(gp, this, sparCol, sparRow);
        sparX = s[0];
        sparY = s[1];
        if (sparArrived && gp.colision.isBlockedByWorld(solidArea, x, y)) { x = sparX; y = sparY; }
    }

    private void updateSpar() {
        int ts = gp.tileSize;
        if (distanceToPlayer() > ACTIVE_TILES * ts) {        // player jauh: langsung berdiri di ring, simulasi diam
            if (!sparArrived) { x = sparX; y = sparY; sparArrived = true; }
            moving = false;
            return;
        }
        sparSettle();
        if (!sparArrived) {                                  // jalan ke ring
            int dx = sparX - x, dy = sparY - y;
            if (Math.hypot(dx, dy) <= ts / 2.0 || ++sparWalkTicks > SPAR_WALK_GIVEUP) {
                x = sparX;
                y = sparY;
                sparArrived = true;
                moving = false;
                return;
            }
            int oldX = x, oldY = y;
            path.step(dx, dy, MOVE_SPEED);
            moving = x != oldX || y != oldY;
            if (moving) face(path.faceDX, path.faceDY);
            return;
        }
        Juggernaut p = sparPartner;
        if (!p.isAlive()) { moving = false; return; }
        if (!p.sparIsReady()) {                              // tunggu Juggernaut sampai di posisi / selesai dipanggil player
            moving = false;
            if (!p.isFollowing()) face(p.x - x, p.y - y);    // dia lagi pergi ikut player: jangan ikut menoleh ke mana dia jalan
            return;
        }
        enemy = p;
        if (skillCooldown == 0 && startSkill(p)) return;     // ulti terus-menerus: Shadow Strike
        moving = false;
        face(p.x - x, p.y - y);
        if (edgeDistanceTo(p) <= ATTACK_TILES * ts && attackCooldown == 0 && random.nextDouble() < SPAR_ATTACK_CHANCE) {
            attackTarget = p;                                // serangan biasa: jarang sekali
            attack.start(directionName());
        }
    }

    private void updateFollow() {
        int dx = centerX(gp.player) - centerX();
        int dy = centerY(gp.player) - centerY();
        double distance = Math.hypot(dx, dy);
        if (distance <= STOP_TILES * gp.tileSize) {
            moving = false;
            face(dx, dy);
            return;
        }
        if (distance > FAR_TILES * gp.tileSize) {
            warpNearPlayer();
            return;
        }
        int oldX = x, oldY = y;
        path.step(dx, dy, MOVE_SPEED);
        moving = x != oldX || y != oldY;
        if (moving) face(path.faceDX, path.faceDY);
    }

    private void updateReturn() {
        int dx = homeX - x, dy = homeY - y;
        if (Math.hypot(dx, dy) <= gp.tileSize / 2.0) {
            x = homeX;
            y = homeY;
            state = State.POST;
            moving = false;
            enemy = null;
            return;
        }
        int oldX = x, oldY = y;
        path.step(dx, dy, MOVE_SPEED);
        moving = x != oldX || y != oldY;
        if (moving) face(path.faceDX, path.faceDY);
    }

    private Entity findEnemy() {
        Entity best = null;
        double bestDistance = SIGHT_TILES * gp.tileSize;
        if (!gp.inOutsideWorld()) {                // di dalam domain: cuma monster domain yang agresif (nyerang duluan)
            for (Entity candidate : gp.heroEscort.domainEnemies()) {
                if (!canSee(candidate)) continue;
                double d = distanceTo(candidate);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = candidate;
                }
            }
            return best;
        }
        if (gp.monsters != null) {
            for (Entity candidate : gp.monsters) {
                if (!canSee(candidate)) continue;
                double d = distanceTo(candidate);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = candidate;
                }
            }
        }
        if (gp.guardians != null) {
            for (Guardian candidate : gp.guardians) {
                if (candidate == null || !candidate.isHostile() || !canSee(candidate)) continue;
                double d = distanceTo(candidate);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private boolean validEnemy(Entity e) {
        return e != null && e.solidArea != null && RoyalWizard.isLive(e)
                && distanceTo(e) <= LEASH_TILES * gp.tileSize;
    }

    private boolean canSee(Entity e) {
        if (e == null || e.solidArea == null || !RoyalWizard.isLive(e)) return false;
        double d = distanceTo(e);
        if (d > SIGHT_TILES * gp.tileSize) return false;
        int x0 = centerX(), y0 = centerY(), x1 = centerX(e), y1 = centerY(e);
        int steps = Math.max(1, (int) (d / 12));
        for (int i = 1; i < steps; i++) {
            int sx = x0 + (x1 - x0) * i / steps;
            int sy = y0 + (y1 - y0) * i / steps;
            if (gp.colision.isBlockedByWorld(SIGHT_BOX, sx, sy)) return false;
        }
        return true;
    }

    private double distanceTo(Entity e) {
        return Math.hypot(centerX(e) - centerX(), centerY(e) - centerY());
    }

    private double distanceToPlayer() { return Math.hypot(gp.player.x - x, gp.player.y - y); }

    private int centerX() { return x + solidArea.x + solidArea.width / 2; }
    private int centerY() { return y + solidArea.y + solidArea.height / 2; }
    private static int centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2; }
    private static int centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2; }

    private double edgeDistanceTo(Entity e) {
        int cx = centerX(), cy = centerY();
        int left = e.x + e.solidArea.x, top = e.y + e.solidArea.y;
        int nx = Math.max(left, Math.min(cx, left + e.solidArea.width));
        int ny = Math.max(top, Math.min(cy, top + e.solidArea.height));
        return Math.hypot(nx - cx, ny - cy);
    }

    private void hurt(Entity target, int damage) {
        damage = gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).scaleDamage(damage);
        if (target == null || !RoyalWizard.isLive(target)) return;
        if (target == sparPartner) return;                   // latihan: nggak ada damage
        target.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.NYX);
        target.takeDamageFromGuardian(damage, null);
        gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).struck = target;
        if (target.life > 0 && !target.isDead) target.noRewardKill = false;
    }

    /** Serangan monster bisa dihindari dengan peluang 20%. */
    @Override
    public void takeDamage(int damage, player attacker) {
        if (isDead || damage <= 0) return;
        if (random.nextInt(100) < DODGE_CHANCE_PERCENT) {
            dodgeTimer = 18;
            return;
        }
        damage = gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).reduce(damage);
        if (damage <= 0) return;
        super.takeDamage(damage, attacker);
    }

    public void takeDamageFromMonster(int damage, Entity attacker) {
        if (attacker != null && RoyalWizard.isLive(attacker)) {
            enemy = attacker;
            if (sparPartner == null) state = State.FOLLOW; // Nyx membalas saat diserang, termasuk ketika sedang kembali ke pos. Lagi latihan: tetap di pos.
        }
        takeDamage(damage, (player) null);
    }

    @Override
    public void takeDamageFromGuardian(int damage, Guardian attacker) {
        if (attacker != null && attacker.isHostile()) {
            enemy = attacker;
            if (sparPartner == null) state = State.FOLLOW;   // lagi latihan: tetap di pos, nggak ikut player
        }
        takeDamage(damage, (player) null);
    }

    @Override
    public void onDeath() {
        respawnTimer = 0;
        sparPartner = null;
        enemy = null;
        attackTarget = null;
        attack.cancel();
        cancelSkill();
        moving = false;
        state = State.POST;
    }

    @Override
    public void respawn() {
        super.respawn();
        x = homeX;
        y = homeY;
        respawnTimer = 0;
        enemy = null;
        attackTarget = null;
        attack.cancel();
        cancelSkill();
        attackCooldown = 0;
        skillCooldown = 0;
        moving = false;
        state = State.POST;
    }

    /**
     * Player pindah ke rumah / domain / balik ke luar (HeroEscort): kalau lagi ikut, Nyx langsung muncul di (nx, ny)
     * dekat player. Serangan / skill yang lagi jalan dibatalkan.
     */
    public void escortArrive(int nx, int ny) {
        x = nx;
        y = ny;
        enemy = null;
        attackTarget = null;
        attack.cancel();
        cancelSkill();
        moving = false;
    }

    /** Gugur waktu ikut player di dunia dalam lalu player pindah tempat (HeroEscort): dikirim pulang ke pos dunia luar, bangkit di sana. */
    public void escortLeaveDead() {
        x = homeX;
        y = homeY;
    }

    private void warpNearPlayer() {
        int ts = gp.tileSize;
        int[] rings = { 4, 3, 2 };
        for (int ring : rings) {
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8;
                int nx = gp.player.x + (int) (Math.cos(a) * ring * ts);
                int ny = gp.player.y + (int) (Math.sin(a) * ring * ts);
                if (!gp.colision.isBlockedByWorld(solidArea, nx, ny)) {
                    x = nx;
                    y = ny;
                    return;
                }
            }
        }
    }

    private void face(int dx, int dy) {
        if (Math.abs(dy) > Math.abs(dx) * 2) facing = dy < 0 ? 1 : 0;
        else facing = dx < 0 ? 2 : 3;
    }

    private String directionName() {
        return facing == 1 ? "up" : facing == 2 ? "left" : facing == 3 ? "right" : "down";
    }

    public void draw(Graphics2D g2) {
        gp.heroRoster.gear(Main.HeroRoster.Hero.NYX).draw(g2, this, isAlive(), facing, () -> drawHero(g2));
    }

    private void drawHero(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX;
        int sy = y - gp.player.y + gp.player.screenY;
        int size = ts * 2, drawX = sx - ts / 2, drawY = sy - ts / 3;

        Composite oldComposite = g2.getComposite();
        float alpha = skillAlpha();
        if (alpha < 1f) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, alpha)));

        int shadowW = ts - 20, shadowH = ts / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + (size - shadowW) / 2, sy + ts - shadowH / 2, shadowW, shadowH);

        if (skill == Skill.STAB || skill == Skill.SLASH || skill == Skill.THROW || skill == Skill.FRENZY) {
            boolean slash = skill == Skill.SLASH || skill == Skill.FRENZY;
            int poseTick = skill == Skill.FRENZY ? frenzyTick * SLASH_TICKS / FRENZY_SLASH_TICKS : skillTick;
            NyxAttack.drawState(g2, look, directionName(), slash ? 4 : 1, poseTick, drawX, drawY, size);
        } else if (!attack.draw(g2, look, drawX, drawY, size)) {
            String dir = directionName();
            BufferedImage body;
            String animation;
            int frame;
            if (moving) {
                animation = "walk";
                frame = (animTick / 7) % look.walk[facing].length;
                body = look.walk[facing][frame];
            } else {
                animation = "idle";
                frame = (animTick / 18) % 2;
                body = look.idle[facing][frame];
            }
            drawFrame(g2, body, animation, dir, frame, drawX, drawY, size);
        }
        g2.setComposite(oldComposite);
        drawShurikens(g2);

        if (life < maxLife && !sparring()) {
            int bw = 54, bh = 5, bx = drawX + (size - bw) / 2, by = drawY - 8;
            g2.setColor(new Color(20, 20, 24, 210));
            g2.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
            g2.setColor(new Color(150, 42, 42));
            g2.fillRect(bx, by, bw, bh);
            g2.setColor(new Color(70, 190, 95));
            g2.fillRect(bx, by, Math.max(0, Math.min(bw, (int) (bw * life / (double) maxLife))), bh);
        }

        if (dodgeTimer > 0) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            FontMetrics fm = g2.getFontMetrics();
            String label = "DODGE";
            g2.setColor(new Color(0, 0, 0, 180));
            g2.drawString(label, sx - fm.stringWidth(label) / 2 + 1, drawY - 12);
            g2.setColor(new Color(170, 225, 255));
            g2.drawString(label, sx - fm.stringWidth(label) / 2, drawY - 13);
        }

        if (Math.abs(x - gp.player.x) < 5 * ts && Math.abs(y - gp.player.y) < 5 * ts) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            int tx = sx - fm.stringWidth(name) / 2;
            int ty = drawY - (life < maxLife && !sparring() ? 10 : 2);
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(name, tx + 1, ty + 1);
            g2.setColor(new Color(190, 170, 255));
            g2.drawString(name, tx, ty);
        }
    }
}
