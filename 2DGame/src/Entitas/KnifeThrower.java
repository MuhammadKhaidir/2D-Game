package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import Main.GamePanel;
import Main.HeroRoster.Hero;

/**
 * Vex: pelempar pisau. Serangan biasanya melempar pisau ke musuh terdekat (badannya pakai ayunan state 2 player).
 * Skill 1 Explosive Dagger (ExplosiveDagger.java): otomatis kalau cooldown siap, atau lewat menu perintah pahlawan.
 * Skill 2 Haste (kebuka Lv 3): attack speed pisau biasa +50% + aura; otomatis waktu ada musuh, atau lewat menu.
 * Didapat dari gacha; bisa dipanggil ikut player.
 * Sprite: src/Aset/KnifeThrower/knife.png (dibuat tools/generate_knife.py).
 * Baris = arah (0 depan, 1 belakang, 2 kiri, 3 kanan), kolom = 0-1 diam, 2-7 jalan, 8-11 lempar.
 */
public class KnifeThrower extends Entity {

    private static final String NAME = "Vex";
    private static final int HOME_COL = 694, HOME_ROW = 150;    // alun-alun istana
    private static final int FRAME = 64, COLS = 12;

    // ---- angka gampang diubah di sini (40 tick = 1 detik)
    private static final int MAX_LIFE = 1200, SPEED = 4, DEF = 8, RESPAWN = 1200;
    private static final int STOP_TILES = 2, FAR_TILES = 12, WANDER_TILES = 2;
    private static final int RANGE_TILES = 6, DAMAGE = 90, COOLDOWN = 36;
    private static final int[] THROW_TICKS = { 4, 4, 3, 7 };    // tarik, tahan, sentak, lepas
    private static final int THROW_TOTAL = 18, RELEASE = 11;    // pisau keluar pas tangan lurus
    private static final double KNIFE_SPEED = 14;
    private static final int BOOM_DAMAGE = 450, BOOM_COOLDOWN = 320;   // skill 1: Explosive Dagger
    private static final int HASTE_PERCENT = 50, HASTE_TICKS = 240, HASTE_COOLDOWN = 560;   // skill 2: Haste

    private enum State { POST, FOLLOW, RETURN }
    private State state = State.POST;
    private final RaiderPathing path;
    private final HeroRegen regen = new HeroRegen();
    private int homeX, homeY, goalX, goalY, rest, deadTicks;
    private int cooldown, throwTick = -1, facing, tick;
    private boolean walking;
    private Entity target;
    private int boomCooldown, hasteCooldown, hasteTick;          // hasteTick > 0: buff lagi aktif
    private boolean boomThrow;                                   // lemparan yang lagi jalan = pisau peledak
    private Entity boomOrder;                                    // target dari menu perintah, dilempar begitu tangan bebas
    private final List<ExplosiveDagger> daggers = new ArrayList<>();
    private final java.util.Map<BufferedImage, BufferedImage> silhouettes = new java.util.HashMap<>();
    private final List<Knife> knives = new ArrayList<>();
    private final BufferedImage[][] sheet = new BufferedImage[4][COLS];
    private final BufferedImage blade = makeBlade();

    private static final class Knife {
        final Entity target; double x, y, angle; int age;
        Knife(double x, double y, Entity target) { this.x = x; this.y = y; this.target = target; }
    }

    public KnifeThrower(GamePanel gp) {
        super(gp);
        this.gp = gp;
        name = NAME;
        maxLife = life = MAX_LIFE;
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
        path = new RaiderPathing(gp, this);
        x = HOME_COL * gp.tileSize;
        y = HOME_ROW * gp.tileSize;
        load();
    }

    private void load() {
        try (InputStream in = KnifeThrower.class.getResourceAsStream("/Aset/KnifeThrower/knife.png")) {
            if (in == null) {
                System.err.println("[KnifeThrower] sprite nggak ketemu (Refresh project di Eclipse)");
                return;
            }
            BufferedImage img = ImageIO.read(in);
            for (int d = 0; d < 4; d++)
                for (int f = 0; f < COLS; f++)
                    sheet[d][f] = img.getSubimage(f * FRAME, d * FRAME, FRAME, FRAME);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static KnifeThrower spawn(GamePanel gp) {
        KnifeThrower t = new KnifeThrower(gp);
        t.homeX = t.goalX = t.x;
        t.homeY = t.goalY = t.y;
        return t;
    }

    public static BufferedImage portrait() {
        try (InputStream in = KnifeThrower.class.getResourceAsStream("/Aset/KnifeThrower/knife.png")) {
            return ImageIO.read(in).getSubimage(0, 0, FRAME, FRAME);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static int baseLife() { return MAX_LIFE; }
    public static String passiveInfo() { return "Quick Hands: +" + DEF + " DEF, fights from " + RANGE_TILES + " tiles away"; }
    public static HeroSkillInfo[] skillInfos() {
        return new HeroSkillInfo[] {
            new HeroSkillInfo("knife_throw", "Knife Throw", HeroSkillInfo.num(DAMAGE), RANGE_TILES + " tiles, 1 enemy",
                    HeroSkillInfo.sec(COOLDOWN), "Basic attack: throws a knife at the nearest enemy"),
            new HeroSkillInfo("knife_explosive", "Explosive Dagger", HeroSkillInfo.num(BOOM_DAMAGE),
                    RANGE_TILES + " tiles, 1 enemy", HeroSkillInfo.sec(BOOM_COOLDOWN),
                    "A homing dagger that explodes on its target only (auto or manual)"),
            new HeroSkillInfo("knife_haste", "Haste", "Attack speed +" + HASTE_PERCENT + "%",
                    "self, " + HeroSkillInfo.sec(HASTE_TICKS), HeroSkillInfo.sec(HASTE_COOLDOWN),
                    "An aura that speeds up the basic knife throw (auto or manual)") };
    }

    public boolean isAlive() { return !isDead && life > 0; }
    public boolean isFollowing() { return isAlive() && state == State.FOLLOW; }
    public Rectangle getBodyBox() { return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height); }

    public void toggleCall() {
        if (!gp.inOutsideWorld() || !isAlive()) return;
        if (state == State.FOLLOW) { state = State.RETURN; return; }
        if (gp.heroRoster.calledCount() >= Main.HeroRoster.MAX_CALLED_HEROES) return;
        state = State.FOLLOW;
    }

    @Override
    public void update() {
        move();
        gp.heroRoster.gear(Hero.KNIFE).update(this, isAlive(), facing, NAME, isFollowing());
    }

    private void move() {
        tick++;
        updateKnives();
        daggers.removeIf(d -> !d.update());
        if (isDead) {
            if (++deadTicks >= RESPAWN) respawn();
            return;
        }
        regen.update(this);
        if (cooldown > 0) cooldown--;
        if (boomCooldown > 0) boomCooldown--;
        if (hasteCooldown > 0) hasteCooldown--;
        if (hasteTick > 0) hasteTick--;
        int ts = gp.tileSize, dx = 0, dy = 0;
        if (state == State.FOLLOW) {
            dx = gp.player.x - x; dy = gp.player.y - y;
            double d = Math.hypot(dx, dy);
            if (d > FAR_TILES * ts) { warpNearPlayer(); cancelThrow(); dx = dy = 0; }
            else if (d <= STOP_TILES * ts) dx = dy = 0;
        } else if (state == State.RETURN) {
            dx = homeX - x; dy = homeY - y;
            if (Math.hypot(dx, dy) <= ts / 2) { x = homeX; y = homeY; state = State.POST; dx = dy = 0; }
        } else {                                                 // patroli santai di sekitar pos
            if (rest > 0) rest--;
            else {
                dx = goalX - x; dy = goalY - y;
                if (Math.hypot(dx, dy) <= SPEED * 2 || rest < -200) pickGoal(); else rest--;
            }
        }
        if (throwTick >= 0) dx = dy = 0;                         // kaki diam selama melempar
        walking = dx != 0 || dy != 0;
        if (walking) {
            path.step(dx, dy, state == State.POST ? SPEED / 2 : SPEED);
            face(path.faceDX, path.faceDY);
        }
        attack();
    }

    // ───────────────────────── serangan biasa: lempar pisau ─────────────────────────
    private static double centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2.0; }
    private static double centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2.0; }

    private void attack() {
        if (canCommandSkill(1) && findEnemy() != null) startHaste();      // otomatis begitu ada musuh
        if (throwTick < 0) {
            if (UltCutin.pending(this)) return;
            Entity next = boomOrder != null && RoyalWizard.isLive(boomOrder) ? boomOrder : null;
            boomOrder = null;
            if (next == null && boomCooldown == 0 && unlocked(0)) next = findEnemy();   // skill didahulukan
            boomThrow = false;
            if (next != null) {
                Entity foe = next;
                UltCutin.request(this, "KNIFE THROWER", "EXPLOSIVE DAGGER", sheet[0][0], null,
                new java.awt.Color(130, 70, 30), () -> {
                    target = foe;
                    boomThrow = true;
                    throwTick = 0;
                    return true;
                });
                return;
            } else {
                if (cooldown > 0) return;
                next = findEnemy();
                if (next == null) return;
                cooldown = hasteTick > 0 ? COOLDOWN * 100 / (100 + HASTE_PERCENT) : COOLDOWN;
            }
            target = next;
            throwTick = 0;
        }
        boolean live = target != null && RoyalWizard.isLive(target);
        if (live) face((int) (centerX(target) - centerX(this)), (int) (centerY(target) - centerY(this)));
        if (throwTick == RELEASE && live) {
            int[][] hand = { { 0, 4 }, { 0, -10 }, { -20, -4 }, { 20, -4 } };
            double hx = centerX(this) + hand[facing][0], hy = centerY(this) + hand[facing][1];
            if (boomThrow) {
                int damage = gp.heroRoster.gear(Hero.KNIFE).scaleDamage(BOOM_DAMAGE);
                gp.heroRoster.gear(Hero.KNIFE).struck = target;
                daggers.add(new ExplosiveDagger(gp, hx, hy, target, damage));
                boomCooldown = BOOM_COOLDOWN;                    // baru kepakai kalau pisaunya beneran lepas
            } else knives.add(new Knife(hx, hy, target));
        }
        if (++throwTick >= THROW_TOTAL) throwTick = -1;
    }

    private void cancelThrow() {
        throwTick = -1;
        boomOrder = null;
    }

    private void startHaste() {
        hasteTick = HASTE_TICKS;
        hasteCooldown = HASTE_COOLDOWN;
        cooldown = cooldown * 100 / (100 + HASTE_PERCENT);       // sisa jeda lemparan ikut dipercepat
        gp.playSEAt(this, "FireWhoosh.wav");
    }

    // ── skill lewat menu perintah: 0 = Explosive Dagger, 1 = Haste ──
    public int commandSkillCount() { return 2; }
    public String commandSkillName(int index) {
        String name = index == 0 ? "Explosive Dagger" : "Haste";
        return unlocked(index) ? name : name + " (Lv " + Item.HeroGear.skillLevel(index) + ")";
    }
    public double commandSkillRangeTiles(int index) { return index == 0 ? RANGE_TILES : 1; }   // Haste: klik mana aja

    private boolean unlocked(int index) { return gp.heroRoster.gear(Hero.KNIFE).unlocked(index); }

    public boolean canCommandSkill(int index) {
        if (!isAlive() || !unlocked(index)) return false;
        if (index == 1) return hasteCooldown == 0;
        return index == 0 && boomCooldown == 0 && boomOrder == null
                && !(boomThrow && throwTick >= 0 && throwTick <= RELEASE);
    }

    /** Skill target tunggal: titik klik harus dekat musuh yang ada dalam jangkauan. */
    public boolean castCommandSkill(int index, int worldX, int worldY) {
        if (!canCommandSkill(index)) return false;
        if (index == 1) { startHaste(); return true; }
        Entity best = null;
        double bestDistance = gp.tileSize * 1.5;
        for (Entity e : foes()) {
            if (!RoyalWizard.isLive(e)
                    || Math.hypot(centerX(e) - centerX(this), centerY(e) - centerY(this)) > (RANGE_TILES + 1) * gp.tileSize) continue;
            double d = Math.hypot(centerX(e) - worldX, centerY(e) - worldY);
            if (d < bestDistance) { bestDistance = d; best = e; }
        }
        boomOrder = best;
        return best != null;
    }

    private void updateKnives() {
        for (int i = knives.size() - 1; i >= 0; i--) {
            Knife k = knives.get(i);
            if (++k.age > 80 || !RoyalWizard.isLive(k.target)) { knives.remove(i); continue; }
            double dx = centerX(k.target) - k.x, dy = centerY(k.target) - k.y, d = Math.hypot(dx, dy);
            k.angle = Math.atan2(dy, dx);
            if (d <= KNIFE_SPEED) { hit(k.target); knives.remove(i); continue; }
            k.x += dx / d * KNIFE_SPEED;
            k.y += dy / d * KNIFE_SPEED;
        }
    }

    private void hit(Entity t) {
        int damage = gp.heroRoster.gear(Hero.KNIFE).scaleDamage(DAMAGE);
        gp.heroRoster.gear(Hero.KNIFE).struck = t;
        t.noRewardKill = !gp.heroRoster.isCalled(Main.HeroRoster.Hero.KNIFE);
        gp.heroRoster.gear(Main.HeroRoster.Hero.KNIFE).grave().strike(t, damage, true, d -> t.takeDamageFromGuardian(d, null));
        if (t.life > 0 && !t.isDead) t.noRewardKill = false;
    }

    private Entity findEnemy() {
        Entity best = null;
        double bestDistance = RANGE_TILES * gp.tileSize;
        for (Entity e : foes()) {
            if (!RoyalWizard.isLive(e)) continue;
            double d = Math.hypot(centerX(e) - centerX(this), centerY(e) - centerY(this));
            if (d < bestDistance) { bestDistance = d; best = e; }
        }
        return best;
    }

    private List<Entity> foes() {
        List<Entity> foes = new ArrayList<>();
        if (!gp.inOutsideWorld()) {
            for (Entity e : gp.heroEscort.domainEnemies()) foes.add(e);
        } else {
            for (Entity e : gp.monsters) if (e != null) foes.add(e);
            for (Guardian g : gp.guardians) if (g != null && g.isHostile()) foes.add(g);
        }
        return foes;
    }

    /** Pisau kecil menghadap kanan: gagang cokelat, pelindung, bilah baja. */
    private static BufferedImage makeBlade() {
        String[] rows = { "....g.......", "....g.oooo..", "hhhhgssssso.", "hhhhgddddddo", "....g.......", "....g......." };
        BufferedImage img = new BufferedImage(12, 6, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows.length; y++)
            for (int x = 0; x < 12; x++) {
                char c = rows[y].charAt(x);
                int argb = c == 'h' ? 0xFF7A4A28 : c == 'g' ? 0xFFC9A24A : c == 's' ? 0xFFF2F6FA
                        : c == 'd' ? 0xFF9AA8B8 : c == 'o' ? 0xFF2A2630 : 0;
                img.setRGB(x, y, argb);
            }
        return img;
    }

    /** Pisau yang lagi terbang; digambar di atas semua karakter. */
    public void drawKnives(Graphics2D g2) {
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        for (Knife k : knives) {
            AffineTransform old = g2.getTransform();
            g2.translate(k.x + ox, k.y + oy);
            g2.rotate(k.angle);
            g2.setColor(new Color(255, 255, 255, 90));
            g2.fillRect(-26, -1, 16, 2);                         // garis kecepatan
            g2.drawImage(blade, -12, -6, 24, 12, null);
            g2.setTransform(old);
        }
        for (ExplosiveDagger d : daggers) d.draw(g2);
    }

    /** Aura Haste: bayangan ungu di kiri-kanan badan (kesan gerak cepat), digambar di belakang Vex. */
    private void drawAura(Graphics2D g2, BufferedImage body, int drawX, int drawY, int size) {
        if (body == null) return;
        float fade = Math.min(1f, hasteTick / 32f);              // memudar di akhir durasi
        BufferedImage ghost = silhouette(body);
        int sway = 7 + (tick / 4 % 2) * 3;
        java.awt.Composite old = g2.getComposite();
        g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.45f * fade));
        g2.drawImage(ghost, drawX - sway, drawY, size, size, null);
        g2.drawImage(ghost, drawX + sway, drawY, size, size, null);
        g2.setComposite(old);
    }

    /** Siluet ungu dari frame yang lagi dipakai (disimpan biar nggak dibikin ulang tiap gambar). */
    private BufferedImage silhouette(BufferedImage src) {
        return silhouettes.computeIfAbsent(src, k -> {
            BufferedImage out = new BufferedImage(k.getWidth(), k.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < k.getHeight(); y++)
                for (int x = 0; x < k.getWidth(); x++)
                    if ((k.getRGB(x, y) >>> 24) > 100) out.setRGB(x, y, 0xFFA04BFF);
            return out;
        });
    }

    private void pickGoal() {
        int r = WANDER_TILES * gp.tileSize;
        goalX = homeX + (int) (Math.random() * (2 * r + 1)) - r;
        goalY = homeY + (int) (Math.random() * (2 * r + 1)) - r;
        rest = 60 + (int) (Math.random() * 120);
    }

    private void face(int dx, int dy) {
        if (dx != 0 || dy != 0) facing = Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? 2 : 3) : (dy < 0 ? 1 : 0);
    }

    private void warpNearPlayer() {
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8;
            int nx = gp.player.x + (int) (Math.cos(a) * 2 * gp.tileSize);
            int ny = gp.player.y + (int) (Math.sin(a) * 2 * gp.tileSize);
            if (!gp.colision.isBlockedByWorld(solidArea, nx, ny)) { x = nx; y = ny; return; }
        }
    }

    @Override
    public void takeDamage(int damage, player attacker) {
        if (isDead || damage <= 0) return;
        damage = gp.heroRoster.gear(Hero.KNIFE).reduce(Math.max(1, damage - DEF));
        if (damage > 0) super.takeDamage(damage, attacker);
    }

    public void takeDamageFromMonster(int damage, Entity attacker) { takeDamage(damage, (player) null); }

    @Override
    public void takeDamageFromGuardian(int damage, Guardian attacker) { takeDamage(damage, (player) null); }

    @Override
    public void onDeath() { deadTicks = 0; state = State.POST; hasteTick = 0; }

    @Override
    public void respawn() {
        super.respawn();
        knives.clear();
        daggers.clear();
        cancelThrow();
        boomCooldown = hasteCooldown = hasteTick = 0;
        x = goalX = homeX;
        y = goalY = homeY;
        deadTicks = 0;
        state = State.POST;
    }

    public void escortArrive(int nx, int ny) { x = nx; y = ny; cancelThrow(); knives.clear(); daggers.clear(); }
    public void escortLeaveDead() { x = homeX; y = homeY; }

    public int getSortY() {
        return y + gp.tileSize;
    }

    public boolean isOnScreen() {
        if (!isAlive()) return false;
        int ts = gp.tileSize;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        return sx + ts * 3 > gp.viewMinX() && sx - ts * 2 < gp.viewMaxX()
                && sy + ts * 3 > gp.viewMinY() && sy - ts * 2 < gp.viewMaxY();
    }

    @Override
    public void draw(Graphics2D g2) {
        gp.heroRoster.gear(Hero.KNIFE).draw(g2, this, isAlive(), facing, () -> drawHero(g2));
        if (!gp.inOutsideWorld()) drawKnives(g2);
    }

    private void drawHero(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize, size = ts * 2;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int drawX = sx - ts / 2, drawY = sy - ts / 3;
        int col = walking ? 2 + tick / 5 % 6 : tick / 30 % 2;
        if (throwTick >= 0) {
            int f = 0, t = throwTick;
            while (f < 3 && t >= THROW_TICKS[f]) t -= THROW_TICKS[f++];
            col = 8 + f;
        }
        BufferedImage img = sheet[facing][col];
        if (hasteTick > 0) drawAura(g2, img, drawX, drawY, size);
        if (img != null) Gfx.Fx.sprite(g2, img, drawX, drawY, size, size);

        g2.setFont(new Font("Dialog", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        int tx = sx + ts / 2 - fm.stringWidth(NAME) / 2, ty = drawY + 10;
        g2.setColor(Color.BLACK);
        g2.drawString(NAME, tx + 1, ty + 1);
        g2.setColor(new Color(255, 150, 120));
        g2.drawString(NAME, tx, ty);
    }
}
