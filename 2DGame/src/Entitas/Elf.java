package Entitas;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import Main.DamagePopup;
import Main.GamePanel;
import Main.HeroRoster.Hero;

/**
 * Lyra: elf penyembuh. Nggak menyerang; dia menyembuhkan player, pahlawan lain, dan dirinya sendiri.
 * Didapat dari gacha; bisa dipanggil ikut player.
 * Sprite: src/Aset/Elf/elf.png (dibuat tools/generate_elf.py).
 * Baris = arah (0 depan, 1 belakang, 2 kiri, 3 kanan), kolom = 0-1 diam, 2-7 jalan, 8-11 merapal.
 */
public class Elf extends Entity {

    private static final String NAME = "Lyra";
    private static final int HOME_COL = 691, HOME_ROW = 148;    // alun-alun, di sebelah Seraphine
    private static final int FRAME = 64, COLS = 12, CAST_TICKS = 32;

    // ---- angka gampang diubah di sini (40 tick = 1 detik)
    private static final int MAX_LIFE = 1100, SPEED = 4, DEF = 8, RESPAWN = 1200;
    private static final int STOP_TILES = 2, FAR_TILES = 12, WANDER_TILES = 2;
    private static final int LIGHT_RANGE = 7, LIGHT_CD = 200, LIGHT_PERCENT = 18, LIGHT_MIN = 15;
    private static final int BLOOM_RANGE = 6, BLOOM_RADIUS = 4, BLOOM_CD = 600, BLOOM_PERCENT = 5, BLOOM_PULSES = 5, PULSE = 20;
    private static final int FX_TICKS = 32;

    private enum State { POST, FOLLOW, RETURN }
    private State state = State.POST;
    private final RaiderPathing path;
    private final HeroRegen regen = new HeroRegen();
    private int homeX, homeY, goalX, goalY, rest, deadTicks;
    private int lightCd, bloomCd, castTick, facing, tick;
    private boolean walking;
    private int bloomX, bloomY, bloomTick;                       // taman penyembuh yang lagi aktif
    private final List<Fx> fx = new ArrayList<>();
    private final BufferedImage[][] sheet = new BufferedImage[4][COLS];

    /** Kilau hijau yang nempel di orang yang baru disembuhkan. */
    private static final class Fx {
        final Entity target; int age;
        Fx(Entity target) { this.target = target; }
    }

    public Elf(GamePanel gp) {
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
        try (InputStream in = Elf.class.getResourceAsStream("/Aset/Elf/elf.png")) {
            if (in == null) {
                System.err.println("[Elf] sprite nggak ketemu (Refresh project di Eclipse)");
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

    public static Elf spawn(GamePanel gp) {
        Elf t = new Elf(gp);
        t.homeX = t.goalX = t.x;
        t.homeY = t.goalY = t.y;
        return t;
    }

    public static BufferedImage portrait() {
        try (InputStream in = Elf.class.getResourceAsStream("/Aset/Elf/elf.png")) {
            return ImageIO.read(in).getSubimage(0, 0, FRAME, FRAME);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static int baseLife() { return MAX_LIFE; }
    public static String passiveInfo() { return "Forest Grace: +" + DEF + " DEF, never attacks, heals allies and herself"; }
    public static HeroSkillInfo[] skillInfos() {
        return new HeroSkillInfo[] {
            new HeroSkillInfo("elf_light", "Mending Light", "Heals " + LIGHT_PERCENT + "% max HP", LIGHT_RANGE + " tiles",
                    LIGHT_CD / 40 + " sec", "Heals the most wounded ally (auto or manual)"),
            new HeroSkillInfo("elf_bloom", "Elven Bloom", "Heals " + BLOOM_PERCENT * BLOOM_PULSES + "% max HP over time",
                    BLOOM_RADIUS + " tiles radius", BLOOM_CD / 40 + " sec", "A healing grove for everyone inside (auto or manual)") };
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
        gp.heroRoster.gear(Hero.ELF).update(this, isAlive(), facing, NAME, isFollowing());
    }

    private void move() {
        tick++;
        for (int i = fx.size() - 1; i >= 0; i--) if (++fx.get(i).age >= FX_TICKS) fx.remove(i);
        if (isDead) {
            bloomTick = 0;
            if (++deadTicks >= RESPAWN) respawn();
            return;
        }
        regen.update(this);
        if (lightCd > 0) lightCd--;
        if (bloomCd > 0) bloomCd--;
        if (castTick > 0) castTick--;
        updateBloom();
        int ts = gp.tileSize, dx = 0, dy = 0;
        if (state == State.FOLLOW) {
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
        if (castTick > 0) dx = dy = 0;                           // berhenti sebentar waktu merapal
        walking = dx != 0 || dy != 0;
        if (walking) {
            path.step(dx, dy, state == State.POST ? SPEED / 2 : SPEED);
            face(path.faceDX, path.faceDY);
        }
        autoHeal();
    }

    // ───────────────────────── siapa yang bisa disembuhkan ─────────────────────────
    private List<Entity> allies() {
        List<Entity> out = new ArrayList<>();
        if (!gp.player.isDead && gp.player.life > 0) out.add(gp.player);
        out.add(this);
        for (Entity e : new Entity[] { gp.juggernaut, gp.nyx, gp.hellflame, gp.swordTaoist, gp.pendekar })
            if (Tamed.MinionTargeting.heroTargetable(gp, e)) out.add(e);
        RoyalWizard w = gp.royalWizard;
        if (w != null && w.isAlive() && gp.inOutsideWorld()) out.add(w);
        return out;
    }

    // class player punya field life / maxLife sendiri (menutupi punya Entity), jadi player dibaca terpisah
    private static int hp(Entity e) { return e instanceof player ? ((player) e).life : e.life; }
    private static int maxHp(Entity e) { return e instanceof player ? ((player) e).maxLife : e.maxLife; }

    private static double ratio(Entity e) { return hp(e) / (double) Math.max(1, maxHp(e)); }

    private static double centerX(Entity e) { return e.x + e.solidArea.x + e.solidArea.width / 2.0; }
    private static double centerY(Entity e) { return e.y + e.solidArea.y + e.solidArea.height / 2.0; }

    private double distance(Entity e, double wx, double wy) { return Math.hypot(centerX(e) - wx, centerY(e) - wy); }

    /** Sekutu terluka (rasio HP paling kecil) dalam jangkauan dari diri sendiri. */
    private Entity mostWounded(double rangeTiles) {
        Entity best = null;
        double low = 1;
        for (Entity e : allies()) {
            if (distance(e, centerX(this), centerY(this)) > rangeTiles * gp.tileSize) continue;
            if (ratio(e) < low) { low = ratio(e); best = e; }
        }
        return best;
    }

    /** Sekutu di dalam lingkaran yang HP-nya di bawah batas. */
    private int wounded(double wx, double wy, double below) {
        int n = 0;
        for (Entity e : allies())
            if (ratio(e) < below && distance(e, wx, wy) <= BLOOM_RADIUS * gp.tileSize) n++;
        return n;
    }

    private void heal(Entity target, int amount) {
        int real = Math.min(amount, maxHp(target) - hp(target));
        if (real <= 0) return;
        if (target instanceof player) ((player) target).life += real;
        else target.life += real;
        gp.damagePopups.spawn(target, real, DamagePopup.Type.HEAL);
        fx.add(new Fx(target));
    }

    private int amount(Entity target, int percent, int min) {
        return gp.heroRoster.gear(Hero.ELF).scaleDamage(Math.max(min, maxHp(target) * percent / 100));
    }

    private void autoHeal() {
        if (castTick > 0) return;
        Entity worst = mostWounded(LIGHT_RANGE);
        if (worst == null) return;
        if (bloomCd == 0 && (ratio(worst) < .35 || wounded(centerX(worst), centerY(worst), .7) >= 2)) {
            startBloom(centerX(worst), centerY(worst));
        } else if (lightCd == 0 && ratio(worst) < .8) {
            mend(worst);
        }
    }

    private void mend(Entity target) {
        beginCast(centerX(target), centerY(target));
        heal(target, amount(target, LIGHT_PERCENT, LIGHT_MIN));
        lightCd = LIGHT_CD;
    }

    private void startBloom(double wx, double wy) {
        UltCutin.request(this, "ELF", "ELVEN BLOOM", sheet[0][0], null,
        new java.awt.Color(40, 110, 60), () -> {
            releaseBloom(wx, wy);
            return true;
        });
    }

    private void releaseBloom(double wx, double wy) {
        beginCast(wx, wy);
        bloomX = (int) wx;
        bloomY = (int) wy;
        bloomTick = BLOOM_PULSES * PULSE;
        bloomCd = BLOOM_CD;
    }

    private void updateBloom() {
        if (bloomTick <= 0) return;
        if (bloomTick % PULSE == 0)
            for (Entity e : allies())
                if (distance(e, bloomX, bloomY) <= BLOOM_RADIUS * gp.tileSize) heal(e, amount(e, BLOOM_PERCENT, 4));
        bloomTick--;
    }

    private void beginCast(double wx, double wy) {
        castTick = CAST_TICKS;
        face((int) (wx - centerX(this)), (int) (wy - centerY(this)));
    }

    // ── skill perintah (bisa otomatis atau lewat menu) ──
    public int commandSkillCount() { return 2; }
    public String commandSkillName(int index) { return index == 0 ? "Mending Light" : "Elven Bloom"; }
    public double commandSkillRangeTiles(int index) { return index == 0 ? LIGHT_RANGE : BLOOM_RANGE; }

    public boolean canCommandSkill(int index) {
        if (!isAlive()) return false;
        return index == 0 ? lightCd == 0 : index == 1 && bloomCd == 0;
    }

    /** Skill 1: klik dekat sekutu = sembuhkan dia; klik kosong = yang paling parah. Skill 2: taman di titik klik. */
    public boolean castCommandSkill(int index, int worldX, int worldY) {
        if (!canCommandSkill(index)) return false;
        if (index == 1) {
            if (wounded(worldX, worldY, 1) == 0) return false;   // nggak ada yang terluka di situ
            startBloom(worldX, worldY);
            return true;
        }
        Entity target = null;
        double best = gp.tileSize * 1.5;
        for (Entity e : allies()) {
            double d = distance(e, worldX, worldY);
            if (d < best && hp(e) < maxHp(e)) { best = d; target = e; }
        }
        if (target == null) target = mostWounded(LIGHT_RANGE);
        if (target == null) return false;
        mend(target);
        return true;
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
        damage = gp.heroRoster.gear(Hero.ELF).reduce(Math.max(1, damage - DEF));
        if (damage > 0) super.takeDamage(damage, attacker);
    }

    public void takeDamageFromMonster(int damage, Entity attacker) { takeDamage(damage, (player) null); }

    @Override
    public void takeDamageFromGuardian(int damage, Guardian attacker) { takeDamage(damage, (player) null); }

    @Override
    public void onDeath() { deadTicks = 0; state = State.POST; }

    @Override
    public void respawn() {
        super.respawn();
        x = goalX = homeX;
        y = goalY = homeY;
        deadTicks = 0;
        state = State.POST;
    }

    public void escortArrive(int nx, int ny) { x = nx; y = ny; }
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
        gp.heroRoster.gear(Hero.ELF).draw(g2, this, isAlive(), facing, () -> drawHero(g2));
        if (!gp.inOutsideWorld()) drawEffects(g2);
    }

    private void drawHero(Graphics2D g2) {
        if (!isAlive()) return;
        int ts = gp.tileSize, size = ts * 2;
        int sx = x - gp.player.x + gp.player.screenX, sy = y - gp.player.y + gp.player.screenY;
        int drawX = sx - ts / 2, drawY = sy - ts / 3;
        int col = castTick > 0 ? 8 + Math.min(3, (CAST_TICKS - castTick) / 8)
                : walking ? 2 + tick / 6 % 6 : tick / 30 % 2;
        BufferedImage img = sheet[facing][col];
        if (img != null) Gfx.Fx.sprite(g2, img, drawX, drawY, size, size);

        g2.setFont(new Font("Dialog", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        int tx = sx + ts / 2 - fm.stringWidth(NAME) / 2, ty = drawY + 10;
        g2.setColor(Color.BLACK);
        g2.drawString(NAME, tx + 1, ty + 1);
        g2.setColor(new Color(160, 240, 170));
        g2.drawString(NAME, tx, ty);
    }

    /** Taman penyembuh + kilau di orang yang disembuhkan; digambar di atas semua karakter. */
    public void drawEffects(Graphics2D g2) {
        if (!isAlive()) return;
        int ox = gp.player.screenX - gp.player.x, oy = gp.player.screenY - gp.player.y;
        Stroke old = g2.getStroke();
        if (bloomTick > 0) {
            int r = BLOOM_RADIUS * gp.tileSize, cx = bloomX + ox, cy = bloomY + oy + gp.tileSize / 3;
            g2.setColor(new Color(90, 230, 140, 30));
            g2.fillOval(cx - r, cy - r * 2 / 3, r * 2, r * 4 / 3);
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(new Color(180, 255, 200, 150));
            g2.drawOval(cx - r, cy - r * 2 / 3, r * 2, r * 4 / 3);
            for (int i = 0; i < 14; i++) {                       // kelopak berputar di pinggir
                double a = i * Math.PI / 7 + tick * 0.02;
                g2.setColor(i % 2 == 0 ? new Color(255, 190, 220, 220) : new Color(190, 255, 190, 220));
                g2.fillOval(cx + (int) (Math.cos(a) * r * 0.8) - 4, cy + (int) (Math.sin(a) * r * 0.53) - 3, 8, 6);
            }
        }
        g2.setStroke(new BasicStroke(2f));
        for (Fx f : fx) {
            int cx = (int) centerX(f.target) + ox, cy = (int) centerY(f.target) + oy;
            int alpha = 255 - f.age * 7;
            for (int i = 0; i < 4; i++) {                        // tanda plus naik
                int px = cx - 18 + i * 12, py = cy + 14 - f.age - (i % 2) * 10;
                g2.setColor(new Color(160, 255, 180, alpha));
                g2.drawLine(px - 3, py, px + 3, py);
                g2.drawLine(px, py - 3, px, py + 3);
            }
        }
        g2.setStroke(old);
    }
}
