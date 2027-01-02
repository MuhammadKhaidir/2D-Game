package Entitas;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Sword Taoist: melayang di atas pedang biru di alun-alun istana, menyerang musuh yang mendekat dengan pedang
 * terbang (FlyingSwords). Didapat dari gacha; bisa dipanggil ikut player.
 * Sprite: src/Aset/SwordTaoist/idle.png (dibuat tools/generate_sword_taoist.py).
 * Baris = arah (0 depan, 1 belakang, 2 kiri, 3 kanan), kolom = frame.
 */
public class SwordTaoist extends Entity {

    private static final String NAME = "Sword Taoist";
    private static final int HOME_COL = 697, HOME_ROW = 148;    // alun-alun, di sebelah Seraphine
    private static final int FRAME = 64, FRAMES = 8, TICKS = 8, FACE_TICKS = 240;
    private static final int LIFT = 34;                          // tinggi melayang dari tanah (piksel layar)

    private static final int SIGHT_TILES = 7, COOLDOWN = 320, FLURRY_COOLDOWN = 480;

    private static final int MAX_LIFE = 1300, SPEED = 4, DEF = 10, RESPAWN = 1200;
    private static final int STOP_TILES = 2, FAR_TILES = 12, WANDER_TILES = 3;

    private enum State { POST, FOLLOW, RETURN }
    private State state = State.POST;
    private final RaiderPathing path;
    private final SwordDomain domain;
    private final SwordIntent intent;
    private final HeroRegen regen = new HeroRegen();
    private int homeX, homeY, goalX, goalY, rest, deadTicks;
    private final FlyingSwords swords;
    private int cooldown, flurryCooldown;
    private final SwordFlurry flurry;                            // skill 3: Divine Sword Flurry
    private int facing = -1;                                     // -1 = lagi santai (berputar pelan)
    private final BufferedImage[][] idle = new BufferedImage[4][FRAMES];
    private final BufferedImage[][] floating = new BufferedImage[4][FRAMES];   // tanpa pedang di bawah kaki
    private int tick;
    public boolean hideName;                                     // dipakai perekam GIF preview

    public SwordTaoist(GamePanel gp) {
        super(gp);
        this.gp = gp;
        name = NAME;
        maxLife = life = MAX_LIFE;
        solidArea = new Rectangle(8, 16, 32, 32);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
        path = new RaiderPathing(gp, this);
        intent = new SwordIntent(gp, this);
        swords = new FlyingSwords(gp, intent);
        domain = new SwordDomain(gp, this, intent);
        flurry = new SwordFlurry(gp, this, intent);
        x = HOME_COL * gp.tileSize;
        y = HOME_ROW * gp.tileSize;
        load();
    }

    private void load() {
        loadSheet("/Aset/SwordTaoist/idle.png", idle);
        loadSheet("/Aset/SwordTaoist/float.png", floating);
    }

    private static void loadSheet(String path, BufferedImage[][] out) {
        try (InputStream in = SwordTaoist.class.getResourceAsStream(path)) {
            if (in == null) {
                System.err.println("[SwordTaoist] sprite nggak ketemu: " + path + " (Refresh project di Eclipse)");
                return;
            }
            BufferedImage sheet = ImageIO.read(in);
            for (int d = 0; d < 4; d++)
                for (int f = 0; f < FRAMES; f++)
                    out[d][f] = sheet.getSubimage(f * FRAME, d * FRAME, FRAME, FRAME);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static SwordTaoist spawn(GamePanel gp) {
        SwordTaoist t = new SwordTaoist(gp);
        t.x = HOME_COL * gp.tileSize;
        t.y = HOME_ROW * gp.tileSize;
        t.homeX = t.goalX = t.x;
        t.homeY = t.goalY = t.y;
        return t;
    }

    public static BufferedImage portrait() {
        try (InputStream in = SwordTaoist.class.getResourceAsStream("/Aset/SwordTaoist/idle.png")) {
            return ImageIO.read(in).getSubimage(0, 0, FRAME, FRAME);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static int baseLife() { return MAX_LIFE; }
    public static String passiveInfo() { return "Sword Ward: +" + DEF + " DEF, 4 living swords stab nearby foes and block projectiles"; }
    public static HeroSkillInfo[] skillInfos() {
        return new HeroSkillInfo[] { new HeroSkillInfo("taoist_swords", "Flying Swords", "60 per sword",
                SIGHT_TILES + " tiles", "8 sec", "Summons flying swords (auto or manual)"),
                new HeroSkillInfo("taoist_intent", "Sword Intent",
                        "Sword damage +" + SwordIntent.BONUS_START + "% to +" + SwordIntent.BONUS_MAX + "%",
                        "1 enemy", "None", "Marks one enemy; bonus grows +" + SwordIntent.BONUS_STEP
                        + "% per second. Resets if the target changes or dies (auto or manual)"),
                new HeroSkillInfo("taoist_flurry", "Divine Sword Flurry",
                        "4 x " + SwordFlurry.DAMAGE + " + " + SwordFlurry.FINISH_DAMAGE, "Single target",
                        FLURRY_COOLDOWN / 40 + " sec", "The sword underfoot slashes one enemy 5 times (auto or manual)") };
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
        gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).update(this, isAlive(), gearDir(), NAME, isFollowing());
    }

    private int gearDir() { return facing < 0 ? 0 : facing; }

    private void move() {
        tick++;
        if (isDead) {
            intent.clear();
            if (++deadTicks >= RESPAWN) respawn();
            return;
        }
        regen.update(this);
        if (cooldown > 0) cooldown--;
        if (flurryCooldown > 0) flurryCooldown--;
        int ts = gp.tileSize, dx = 0, dy = 0;
        if (flurry.active()) {
            // melayang diam selama pedang pijakannya menyerang
        } else if (state == State.FOLLOW) {
            dx = gp.player.x - x; dy = gp.player.y - y;
            double d = Math.hypot(dx, dy);
            if (d > FAR_TILES * ts) { warpNearPlayer(); dx = dy = 0; }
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
        if (dx != 0 || dy != 0) {
            path.step(dx, dy, state == State.POST ? SPEED / 2 : SPEED);
            face(path.faceDX, path.faceDY);
        }

        // Sword Intent: selama tandanya ada, semua pedang fokus ke target itu
        intent.update();
        Entity enemy = intent.target() != null ? intent.target() : findEnemy();
        if (intent.target() == null && enemy != null && unlocked(1)) intent.mark(enemy);
        swords.update(enemy);
        domain.update(enemy);
        flurry.update();
        if (flurry.active()) return;                             // arah hadap terkunci sampai pedang pulang
        if (enemy == null) {
            if (!swords.busy() && dx == 0 && dy == 0 && state == State.POST) facing = -1;
            return;
        }
        face(enemy.x - x, enemy.y - y);
        // otomatis: skill 3 didahulukan (kalau Flying Swords lagi terbang, tunggu dulu), sisanya skill 1
        if (canCommandSkill(2) && !swords.busy() && Math.hypot(enemy.x - x, enemy.y - y) <= SIGHT_TILES * ts) {
            castFlurry(enemy);
        } else if (canCommandSkill(0)) {
            swords.cast(x + ts / 2.0, y - LIFT, enemy);
            cooldown = COOLDOWN;
        }
    }

    // ── skill lewat menu perintah: 0 = Flying Swords, 1 = Sword Intent, 2 = Divine Sword Flurry ──
    public int commandSkillCount() { return 3; }
    public String commandSkillName(int index) {
        String name = index == 0 ? "Flying Swords" : index == 1 ? "Sword Intent" : "Divine Sword Flurry";
        return unlocked(index) ? name : name + " (Lv " + Item.HeroGear.skillLevel(index) + ")";
    }
    public double commandSkillRangeTiles(int index) { return SIGHT_TILES; }

    private boolean unlocked(int index) {
        return gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).unlocked(index);
    }

    public boolean canCommandSkill(int index) {
        if (!isAlive() || !unlocked(index) || flurry.active()) return false;
        if (index == 2) return flurryCooldown == 0;
        return index == 1 || index == 0 && cooldown == 0 && !swords.busy();
    }

    /** Klik dekat musuh = ke musuh itu; klik tempat kosong = pedang tetap melesat ke titik itu. */
    public boolean castCommandSkill(int index, int worldX, int worldY) {
        if (!canCommandSkill(index)) return false;
        Entity target = null;
        double best = gp.tileSize * 1.5;
        java.util.List<Entity> foes = new java.util.ArrayList<>();
        if (!gp.inOutsideWorld()) foes.addAll(gp.heroEscort.domainEnemies());
        else {
            for (Entity e : gp.monsters) foes.add(e);
            for (Guardian g : gp.guardians) if (g != null && g.isHostile()) foes.add(g);
        }
        for (Entity e : foes) {
            if (e == null || !RoyalWizard.isLive(e)) continue;
            double d = Math.hypot(e.x + e.solidArea.x + e.solidArea.width / 2.0 - worldX,
                    e.y + e.solidArea.y + e.solidArea.height / 2.0 - worldY);
            if (d < best) { best = d; target = e; }
        }
        if (index == 2) {                        // skill 3: target tunggal, wajib kena musuh
            if (target == null) return false;
            castFlurry(target);
            return true;
        }
        if (index == 1) {                        // skill 2: harus kena musuh, klik kosong diabaikan
            if (target == null) return false;
            intent.mark(target);
            face(target.x - x, target.y - y);
            return true;
        }
        if (target == null) target = new CastMarker(gp, worldX, worldY);
        face(target.x - x, target.y - y);
        swords.cast(x + gp.tileSize / 2.0, y - LIFT, target);
        cooldown = COOLDOWN;
        return true;
    }

    private void castFlurry(Entity target) {
        UltCutin.request(this, "SWORD TAOIST", "DIVINE SWORD FLURRY", idle[0][0], null,
        new java.awt.Color(30, 100, 120), () -> {
            releaseFlurry(target);
            return true;
        });
    }

    private void releaseFlurry(Entity target) {
        face(target.x - x, target.y - y);
        flurry.cast(target, gearDir());
        flurryCooldown = FLURRY_COOLDOWN;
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
        damage = gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).reduce(Math.max(1, damage - DEF));
        if (damage > 0) super.takeDamage(damage, attacker);
    }

    /** Dipanggil kode proyektil musuh tiap tick: true = sudah ditangkis Sword Domain. */
    static boolean intercepts(GamePanel gp, Rectangle projectile) {
        SwordTaoist t = gp.swordTaoist;
        return t != null && Tamed.MinionTargeting.heroTargetable(gp, t) && t.domain.intercept(projectile);
    }

    public void takeDamageFromMonster(int damage, Entity attacker) { takeDamage(damage, (player) null); }

    @Override
    public void takeDamageFromGuardian(int damage, Guardian attacker) { takeDamage(damage, (player) null); }

    @Override
    public void onDeath() { deadTicks = 0; state = State.POST; intent.clear(); flurry.cancel(); }

    @Override
    public void respawn() {
        super.respawn();
        flurry.cancel();
        x = goalX = homeX;
        y = goalY = homeY;
        deadTicks = 0;
        state = State.POST;
    }

    public void escortArrive(int nx, int ny) { flurry.cancel(); x = nx; y = ny; }
    public void escortLeaveDead() { flurry.cancel(); x = homeX; y = homeY; }

    /** Musuh hidup terdekat dalam jangkauan: monster + Guardian merah. */
    private Entity findEnemy() {
        Entity best = null;
        double bestDistance = SIGHT_TILES * gp.tileSize;
        if (!gp.inOutsideWorld()) {
            for (Entity e : gp.heroEscort.domainEnemies()) {
                double d = Math.hypot(e.x - x, e.y - y);
                if (d < bestDistance) { bestDistance = d; best = e; }
            }
            return best;
        }
        for (Entity e : gp.monsters) {
            if (e == null || !RoyalWizard.isLive(e)) continue;
            double d = Math.hypot(e.x - x, e.y - y);
            if (d < bestDistance) { bestDistance = d; best = e; }
        }
        for (Guardian g : gp.guardians) {
            if (g == null || !g.isHostile() || !RoyalWizard.isLive(g)) continue;
            double d = Math.hypot(g.x - x, g.y - y);
            if (d < bestDistance) { bestDistance = d; best = g; }
        }
        return best;
    }

    /** Pedang terbang + tanda Sword Intent digambar di atas semua karakter. */
    public void drawSwords(Graphics2D g2) {
        swords.draw(g2);
        if (isAlive()) flurry.drawOver(g2);
        intent.draw(g2);
    }

    /** Tinggi melayang saat ini (piksel layar). */
    int hover() {
        return LIFT + (int) Math.round(Math.sin(tick * 0.06) * 4) + flurry.lift();
    }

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
        gp.heroRoster.gear(Main.HeroRoster.Hero.SWORD_TAOIST).draw(g2, this, isAlive(), gearDir(), () -> drawHero(g2));
        if (!gp.inOutsideWorld()) drawSwords(g2);
    }

    private void drawHero(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize, size = ts * 2;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int bob = (int) Math.round(Math.sin(tick * 0.06) * 4);
        int lift = hover();
        int cx = sx + ts / 2;

        // bayangan di tanah: mengecil waktu dia naik
        g2.setColor(new Color(0, 0, 0, 70 - bob * 3));
        g2.fillOval(cx - 22 + bob, sy + ts - 8, 44 - bob * 2, 12);

        int drawX = sx - ts / 2, drawY = sy - ts / 3 - lift;
        // idle berputar pelan: depan -> kiri -> belakang -> kanan
        int[] faces = { 0, 2, 1, 3 };
        int dir = facing >= 0 ? facing : faces[(tick / FACE_TICKS) % faces.length];
        BufferedImage img = (flurry.swordAway() ? floating : idle)[dir][(tick / TICKS) % FRAMES];
        domain.draw(g2, false);
        flurry.drawWind(g2, cx, sy - ts / 3 + 66 - lift, false);
        flurry.drawUnder(g2);
        if (img != null) Gfx.Fx.sprite(g2, img, drawX, drawY, size, size);
        flurry.drawWind(g2, cx, sy - ts / 3 + 66 - lift, true);
        domain.draw(g2, true);

        if (hideName) return;
        g2.setFont(new Font("Dialog", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        int tx = cx - fm.stringWidth(NAME) / 2, ty = drawY + 6;
        g2.setColor(Color.BLACK);
        g2.drawString(NAME, tx + 1, ty + 1);
        g2.setColor(new Color(150, 220, 255));
        g2.drawString(NAME, tx, ty);
    }
}
