package World;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

import Entitas.WarSprites;
import Main.GamePanel;

/**
 * PERANG: Kerajaan Baik lawan Kerajaan Musuh, di arena.
 *
 * Tiap pasukan 50 orang: 40 ksatria (Guardian biru / merah) + 10 wizard (Royal Wizard / Wizard api). Perang cuma dimulai
 * kalau player menyetujui lewat dialog (tekan [K] di dunia luar, lalu [Enter] atau klik "Mulai Perang"). Player
 * jadi penonton: dunia berhenti selama perang, lalu balik persis seperti sebelumnya.
 *
 * Perang ini simulasi mandiri di arena (bukan Guardian / Wizard dunia asli), jadi nggak ngubah isi dunia, quest, atau save.
 * Sprite-nya sama dengan yang dipakai Guardian dan Wizard asli (lihat {@link WarSprites}).
 *
 * Alur: CONFIRM (minta persetujuan) -> COUNTDOWN (3 detik, pasukan berbaris) -> BATTLE -> RESULT.
 * Selama COUNTDOWN / BATTLE, [ESC] membuka konfirmasi "hentikan perang?", [SPASI] ditahan = 3x lebih cepat.
 *
 * Perilaku unit (angka gampang diubah di bagian konstanta, 1 tick = 1/40 detik):
 *  - Ksatria: ngejar musuh terdekat, kalau sudah dekat mengayun pedang (tusuk / tebas gantian, animasi serang Guardian).
 *  - Wizard: menjaga jarak, nembak bola api dari jauh (ledakan berradius), mundur kalau musuh mendekat.
 *  - Kena pukul = terpental sedikit. HP habis = jatuh dan menghilang pelan-pelan. Pasukan yang habis duluan kalah.
 */
public final class WarArena {

    // ---- jumlah pasukan
    public static final int TEAM_SIZE = 50;
    public static final int WIZARDS_PER_TEAM = 10;
    public static final int KNIGHTS_PER_TEAM = TEAM_SIZE - WIZARDS_PER_TEAM;

    // ---- angka ksatria
    private static final int KNIGHT_HP = 220;
    private static final int KNIGHT_DMG_MIN = 9;
    private static final int KNIGHT_DMG_MAX = 15;
    private static final double KNIGHT_SPEED = 1.5;
    private static final double KNIGHT_REACH = 31;        // jarak pusat-ke-pusat buat bisa memukul
    private static final int KNIGHT_SWING_TICKS = 20;     // 4 frame x 5 tick, sama kayak Guardian
    private static final int KNIGHT_HIT_TICK = 9;         // pedang kena di tick ini
    private static final int KNIGHT_COOLDOWN = 22;

    // ---- angka wizard
    private static final int WIZARD_HP = 90;
    private static final double WIZARD_SPEED = 1.1;
    private static final double WIZARD_RANGE = 230;       // mulai nembak kalau musuh sedekat ini
    private static final double WIZARD_FLEE = 85;         // musuh lebih dekat dari ini = wizard mundur
    private static final int WIZARD_CAST_TICKS = 16;      // 4 frame x 4 tick
    private static final int WIZARD_RELEASE_TICK = 9;     // bola api lepas di tick ini
    private static final int WIZARD_COOLDOWN = 90;
    private static final double FIRE_SPEED = 5.5;         // px per tick
    private static final int FIRE_DAMAGE = 26;            // di pusat ledakan; jatuh sampai 50% di tepi
    private static final double BLAST_RADIUS = 46;
    private static final double FIRE_HIT_RADIUS = 14;     // bola api meledak kalau sedekat ini dengan musuh
    private static final int BLAST_TICKS = 18;

    // ---- umum
    private static final double SEP = 21;                 // jarak minimal antar unit (biar nggak numpuk)
    private static final int RETARGET_TICKS = 15;
    private static final int COUNTDOWN_TICKS = 120;       // 3 detik
    private static final int FIGHT_BANNER_TICKS = 40;     // tulisan "PERANG!" setelah hitung mundur
    private static final int DEAD_LIE_TICKS = 60;         // jasad tergeletak segini tick, lalu memudar
    private static final int DEAD_FADE_TICKS = 40;
    private static final int MAX_BATTLE_TICKS = 40 * 60 * 4;   // 4 menit: lewat ini yang HP-nya lebih banyak menang
    private static final int SPEED_UP = 3;                // [SPASI] ditahan = 3 langkah simulasi per frame
    private static final int INPUT_LOCK = 10;             // anti auto-repeat tombol

    // ---- tampilan
    private static final int UNIT_SIZE = 56;              // sprite 64 px digambar segini
    private static final double FEET_FRAC = 0.635;        // posisi kaki dari atas sprite (sama kayak Guardian di dunia)
    private static final int HUD_H = 64;
    private static final Color GOOD = new Color(95, 155, 255);
    private static final Color EVIL = new Color(240, 85, 75);
    private static final Color COL_PANEL = new Color(30, 22, 16, 245);
    private static final Color COL_BORDER = new Color(220, 190, 150);
    private static final Color COL_ACCENT = new Color(250, 180, 40);
    private static final Color COL_TEXT = new Color(255, 235, 200);
    private static final Color COL_TEXT_DIM = new Color(190, 170, 140);
    private static final Font FONT_TITLE = new Font("Monospaced", Font.BOLD, 20);
    private static final Font FONT_BODY = new Font("Monospaced", Font.PLAIN, 13);
    private static final Font FONT_BTN = new Font("Monospaced", Font.BOLD, 14);
    private static final Font FONT_HUD = new Font("Monospaced", Font.BOLD, 13);
    private static final Font FONT_SMALL = new Font("Monospaced", Font.PLAIN, 10);
    private static final Font FONT_BIG = new Font("Monospaced", Font.BOLD, 64);

    private enum Phase { OFF, CONFIRM, COUNTDOWN, BATTLE, STOP_CONFIRM, RESULT }

    private static final class Unit {
        final int id, side, kind;
        final boolean wizard;
        final double speedMul;
        final int bias;                    // sisi belok kalau jalannya penuh (-1 / +1)
        double x, y, vx, vy;               // x, y = titik kaki
        int hp, maxHp, dir;
        Unit target;
        int cooldown, atkTimer = -1, style;
        boolean hitDone, moving, dead;
        int animTick, hitFlash, deadTimer;

        Unit(int id, int side, boolean wizard, Random rnd) {
            this.id = id;
            this.side = side;
            this.wizard = wizard;
            this.kind = wizard ? (side == 0 ? WarSprites.WIZARD_GOOD : WarSprites.WIZARD_EVIL)
                               : (side == 0 ? WarSprites.KNIGHT_GOOD : WarSprites.KNIGHT_EVIL);
            this.maxHp = wizard ? WIZARD_HP : KNIGHT_HP;
            this.hp = maxHp;
            this.speedMul = 0.9 + rnd.nextDouble() * 0.2;
            this.bias = rnd.nextBoolean() ? 1 : -1;
            this.dir = side == 0 ? 3 : 2;
            this.animTick = rnd.nextInt(60);
        }
    }

    private static final class Fireball {
        final int side;
        double x, y;
        final double dx, dy, maxDist;
        double traveled;
        final double[] hx = new double[7], hy = new double[7];
        int trail;

        Fireball(int side, double x, double y, double dx, double dy, double maxDist) {
            this.side = side;
            this.x = x;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
            this.maxDist = maxDist;
            for (int i = 0; i < hx.length; i++) { hx[i] = x; hy[i] = y; }
        }
    }

    private static final class Blast {
        final double x, y;
        final int side;
        int age;

        Blast(double x, double y, int side) { this.x = x; this.y = y; this.side = side; }
    }

    private final GamePanel gp;
    private final int W, H;
    private final int playL, playT, playR, playB;
    private final Random rnd = new Random();

    private volatile Phase phase = Phase.OFF;
    private Phase resumePhase = Phase.BATTLE;
    private volatile Unit[] units = new Unit[0];
    private final List<Fireball> fireballs = new CopyOnWriteArrayList<>();
    private final List<Blast> blasts = new CopyOnWriteArrayList<>();

    private int countdown = 0;
    private int battleTick = 0;
    private int visualTick = 0;
    private int inputLock = 0;
    private int sfxCd = 0;
    private int winner = -1;            // 0 = Baik, 1 = Musuh, -1 = seri
    private int goodAlive, evilAlive;
    private int goodKnights, goodWizards, evilKnights, evilWizards;
    private int goodHp, evilHp;
    private int goodMaxHp, evilMaxHp;
    private boolean fast = false;
    private int mouseX = -1, mouseY = -1;
    private BufferedImage floor;

    public WarArena(GamePanel gp) {
        this.gp = gp;
        this.W = gp.screenWidth;
        this.H = gp.screenHeight;
        this.playL = 24;
        this.playR = W - 24;
        this.playT = HUD_H + 20;
        this.playB = H - 24;
    }

    // ===================================================================
    // STATUS
    // ===================================================================

    /** True selama ada sesuatu dari perang di layar (dialog persetujuan, perang, atau hasil). */
    public boolean isActive() { return phase != Phase.OFF; }

    /** True kalau arena menutupi seluruh layar (selain dialog persetujuan, yang tampil di atas dunia). */
    public boolean coversScreen() { return phase != Phase.OFF && phase != Phase.CONFIRM; }

    /** Buka dialog persetujuan. Perang belum mulai sampai player setuju. */
    public void openConfirm() {
        if (phase != Phase.OFF) return;
        phase = Phase.CONFIRM;
        inputLock = INPUT_LOCK;
        gp.KeyH.enterPressed = false;
        gp.KeyH.escPressed = false;
    }

    private void close() {
        phase = Phase.OFF;
        units = new Unit[0];
        fireballs.clear();
        blasts.clear();
        fast = false;
        inputLock = INPUT_LOCK;
        gp.KeyH.enterPressed = false;
        gp.KeyH.escPressed = false;
    }

    // ===================================================================
    // MULAI PERANG
    // ===================================================================

    private void beginCountdown() {
        fireballs.clear();
        blasts.clear();
        Unit[] list = new Unit[TEAM_SIZE * 2];
        int n = 0;
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < TEAM_SIZE; i++) {
                boolean wiz = i < WIZARDS_PER_TEAM;
                Unit u = new Unit(n, side, wiz, rnd);
                place(u, i, wiz, side);
                list[n++] = u;
            }
        }
        goodMaxHp = KNIGHTS_PER_TEAM * KNIGHT_HP + WIZARDS_PER_TEAM * WIZARD_HP;
        evilMaxHp = goodMaxHp;
        units = list;
        battleTick = 0;
        countdown = COUNTDOWN_TICKS;
        winner = -1;
        fast = false;
        sfxCd = 0;
        refreshCounts();
        phase = Phase.COUNTDOWN;
        inputLock = INPUT_LOCK;
    }

    /** Formasi awal: wizard di barisan belakang (2 kolom x 5), ksatria di depan (5 kolom x 8). */
    private void place(Unit u, int i, boolean wizard, int side) {
        double sign = side == 0 ? 1 : -1;
        double edge = side == 0 ? playL : playR;
        double fieldH = playB - playT;
        double px, py;
        if (wizard) {
            int col = i / 5, row = i % 5;
            px = edge + sign * (34 + col * 34);
            py = playT + 44 + row * ((fieldH - 88) / 4.0);
        } else {
            int k = i - WIZARDS_PER_TEAM;
            int col = k / 8, row = k % 8;
            px = edge + sign * (125 + col * 30);
            py = playT + 26 + row * ((fieldH - 52) / 7.0);
        }
        u.x = px + (rnd.nextDouble() - 0.5) * 5;
        u.y = py + (rnd.nextDouble() - 0.5) * 5;
    }

    // ===================================================================
    // UPDATE
    // ===================================================================

    /** Dipanggil GamePanel.update() tiap frame selama perang aktif. Dunia luar berhenti selama ini. */
    public void update() {
        if (phase == Phase.OFF) return;
        visualTick++;
        if (inputLock > 0) inputLock--;

        // ambil input dulu, lalu bersihkan semua tombol supaya nggak "bocor" ke game pas perang selesai
        Main.KeyHandler k = gp.KeyH;
        boolean enter = k.enterPressed, esc = k.escPressed;
        fast = k.spacePressed && phase == Phase.BATTLE;
        k.enterPressed = false;
        k.escPressed = false;
        k.yPressed = false;
        k.tabPressed = false;
        k.mPressed = false;
        k.interactPressed = false;
        k.inspectPressed = false;
        k.tPressed = false;
        k.boatCallPressed = false;
        k.juggernautCallPressed = false;
        k.warPressed = false;
        k.onePressed = false;
        k.twoPressed = false;
        k.threePressed = false;
        k.emoteHi = false;

        if (inputLock == 0) {
            if (enter) { inputLock = INPUT_LOCK; onYes(); }
            else if (esc) { inputLock = INPUT_LOCK; onNo(); }
        }

        switch (phase) {
            case COUNTDOWN:
                if (--countdown <= 0) phase = Phase.BATTLE;
                break;
            case BATTLE:
                int steps = fast ? SPEED_UP : 1;
                for (int s = 0; s < steps && phase == Phase.BATTLE; s++) stepSim();
                break;
            default:
                break;
        }
    }

    /** [Enter] / tombol kiri: setuju, ya, atau lanjut. */
    private void onYes() {
        switch (phase) {
            case CONFIRM:      beginCountdown(); break;
            case STOP_CONFIRM: close(); break;
            case RESULT:       close(); break;
            default:           break;
        }
    }

    /** [ESC] / tombol kanan: batal, tolak, atau minta berhenti. */
    private void onNo() {
        switch (phase) {
            case CONFIRM:   close(); break;
            case COUNTDOWN:
            case BATTLE:
                resumePhase = phase;
                phase = Phase.STOP_CONFIRM;
                break;
            case STOP_CONFIRM: phase = resumePhase; break;
            case RESULT:       close(); break;
            default:           break;
        }
    }

    private void stepSim() {
        battleTick++;
        if (sfxCd > 0) sfxCd--;
        Unit[] arr = units;

        for (Unit u : arr) {
            if (u.dead) { u.deadTimer++; continue; }
            u.animTick++;
            if (u.hitFlash > 0) u.hitFlash--;
            if (u.target == null || u.target.dead || (battleTick + u.id) % RETARGET_TICKS == 0) retarget(u, arr);
            if (u.wizard) actWizard(u, arr); else actKnight(u, arr);
            // terpental
            u.x += u.vx;
            u.y += u.vy;
            u.vx *= 0.8;
            u.vy *= 0.8;
            if (Math.abs(u.vx) < 0.05) u.vx = 0;
            if (Math.abs(u.vy) < 0.05) u.vy = 0;
        }

        separate(arr);
        for (Unit u : arr) if (!u.dead) clamp(u);

        updateFireballs(arr);
        for (Blast b : blasts) if (++b.age > BLAST_TICKS) blasts.remove(b);

        refreshCounts();
        if (goodAlive == 0 || evilAlive == 0) {
            finish(goodAlive == 0 && evilAlive == 0 ? -1 : (goodAlive > 0 ? 0 : 1));
        } else if (battleTick >= MAX_BATTLE_TICKS) {
            finish(goodHp == evilHp ? -1 : (goodHp > evilHp ? 0 : 1));
        }
    }

    private void finish(int win) {
        winner = win;
        phase = Phase.RESULT;
        fast = false;
        inputLock = INPUT_LOCK * 2;   // kasih jeda biar [Enter] yang masih ketahan nggak langsung menutup hasil
        fireballs.clear();
    }

    private void refreshCounts() {
        int gk = 0, gw = 0, ek = 0, ew = 0, gh = 0, eh = 0;
        for (Unit u : units) {
            if (u.dead) continue;
            if (u.side == 0) { if (u.wizard) gw++; else gk++; gh += u.hp; }
            else             { if (u.wizard) ew++; else ek++; eh += u.hp; }
        }
        goodKnights = gk; goodWizards = gw; evilKnights = ek; evilWizards = ew;
        goodAlive = gk + gw;
        evilAlive = ek + ew;
        goodHp = gh;
        evilHp = eh;
    }

    private void retarget(Unit u, Unit[] arr) {
        Unit best = null;
        double bd = Double.MAX_VALUE;
        for (Unit o : arr) {
            if (o.side == u.side || o.dead) continue;
            double dx = o.x - u.x, dy = o.y - u.y, d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = o; }
        }
        u.target = best;
    }

    private void face(Unit u, double dx, double dy) {
        if (Math.abs(dx) > Math.abs(dy)) u.dir = dx < 0 ? 2 : 3;
        else u.dir = dy < 0 ? 1 : 0;
    }

    private void walk(Unit u, double ux, double uy, double speed) {
        double s = speed * u.speedMul;
        u.x += ux * s;
        u.y += uy * s;
        u.moving = true;
    }

    private void actKnight(Unit u, Unit[] arr) {
        if (u.atkTimer >= 0) {   // lagi mengayun pedang
            u.atkTimer++;
            u.moving = false;
            if (!u.hitDone && u.atkTimer >= KNIGHT_HIT_TICK) {
                u.hitDone = true;
                Unit t = u.target;
                if (t != null && !t.dead && Math.hypot(t.x - u.x, t.y - u.y) <= KNIGHT_REACH + 8) {
                    int dmg = KNIGHT_DMG_MIN + rnd.nextInt(KNIGHT_DMG_MAX - KNIGHT_DMG_MIN + 1);
                    if (u.style == 1) dmg = dmg * 3 / 2;   // tebas lebih kuat, sama kayak Guardian
                    hit(t, u.x, u.y, dmg, 1.8);
                    sfx(u.style == 1 ? "SwordSfx2.wav" : "SwordSfx1.wav", -10f, 3);
                }
            }
            if (u.atkTimer >= KNIGHT_SWING_TICKS) {
                u.atkTimer = -1;
                u.cooldown = KNIGHT_COOLDOWN;
            }
            return;
        }
        if (u.cooldown > 0) u.cooldown--;
        Unit t = u.target;
        if (t == null) { u.moving = false; return; }
        double dx = t.x - u.x, dy = t.y - u.y, d = Math.hypot(dx, dy);
        if (d < 0.001) d = 0.001;
        face(u, dx, dy);
        if (d <= KNIGHT_REACH) {
            u.moving = false;
            if (u.cooldown <= 0) {
                u.atkTimer = 0;
                u.hitDone = false;
                u.style ^= 1;   // tusuk dan tebas gantian
            }
        } else {
            double ux = dx / d, uy = dy / d;
            if (d < 90) {   // dekat musuh tapi jalan penuh: geser sedikit ke samping supaya mengalir
                ux += -uy * 0.35 * u.bias;
                uy += ux * 0.35 * u.bias;
                double m = Math.hypot(ux, uy);
                ux /= m;
                uy /= m;
            }
            walk(u, ux, uy, KNIGHT_SPEED);
        }
    }

    private void actWizard(Unit u, Unit[] arr) {
        if (u.atkTimer >= 0) {   // lagi ngecas
            u.atkTimer++;
            u.moving = false;
            if (!u.hitDone && u.atkTimer >= WIZARD_RELEASE_TICK) {
                u.hitDone = true;
                launch(u);
            }
            if (u.atkTimer >= WIZARD_CAST_TICKS) {
                u.atkTimer = -1;
                u.cooldown = WIZARD_COOLDOWN + rnd.nextInt(20);
            }
            return;
        }
        if (u.cooldown > 0) u.cooldown--;
        Unit t = u.target;
        if (t == null) { u.moving = false; return; }
        double dx = t.x - u.x, dy = t.y - u.y, d = Math.hypot(dx, dy);
        if (d < 0.001) d = 0.001;
        face(u, dx, dy);
        if (d <= WIZARD_RANGE && u.cooldown <= 0) {
            u.atkTimer = 0;
            u.hitDone = false;
            u.moving = false;
            return;
        }
        if (d < WIZARD_FLEE) {
            walk(u, -dx / d, -dy / d, WIZARD_SPEED);          // mundur
        } else if (d > WIZARD_RANGE - 20) {
            walk(u, dx / d, dy / d, WIZARD_SPEED);            // maju sampai kena jangkauan
        } else {
            u.moving = false;
        }
    }

    private void launch(Unit u) {
        Unit t = u.target;
        if (t == null || t.dead) return;
        double sx = u.x, sy = u.y - 22;
        double tx = t.x, ty = t.y - 14;
        double dx = tx - sx, dy = ty - sy, d = Math.hypot(dx, dy);
        if (d < 1) d = 1;
        fireballs.add(new Fireball(u.side, sx, sy, dx / d * FIRE_SPEED, dy / d * FIRE_SPEED, d + 40));
        sfx("FireWhoosh.wav", -9f, 6);
    }

    private void updateFireballs(Unit[] arr) {
        for (Fireball f : fireballs) {
            for (int i = f.hx.length - 1; i > 0; i--) { f.hx[i] = f.hx[i - 1]; f.hy[i] = f.hy[i - 1]; }
            f.hx[0] = f.x;
            f.hy[0] = f.y;
            f.x += f.dx;
            f.y += f.dy;
            f.traveled += FIRE_SPEED;
            boolean boom = f.traveled >= f.maxDist || f.x < playL || f.x > playR || f.y < playT - 30 || f.y > playB;
            if (!boom) {
                for (Unit u : arr) {
                    if (u.dead || u.side == f.side) continue;
                    double dx = f.x - u.x, dy = f.y - (u.y - 14);
                    if (dx * dx + dy * dy < FIRE_HIT_RADIUS * FIRE_HIT_RADIUS) { boom = true; break; }
                }
            }
            if (boom) {
                explode(f, arr);
                fireballs.remove(f);
            }
        }
    }

    private void explode(Fireball f, Unit[] arr) {
        blasts.add(new Blast(f.x, f.y, f.side));
        for (Unit u : arr) {
            if (u.dead || u.side == f.side) continue;
            double dx = f.x - u.x, dy = f.y - (u.y - 14), d = Math.hypot(dx, dy);
            if (d > BLAST_RADIUS) continue;
            int dmg = (int) Math.round(FIRE_DAMAGE * (1.0 - 0.5 * d / BLAST_RADIUS));
            hit(u, f.x, f.y + 14, dmg, 2.6);
        }
        sfx("FireExplosion.wav", -6f, 8);
    }

    /** Kena serangan: kurangi HP, kilat putih, terpental menjauhi sumber. HP habis = mati. */
    private void hit(Unit victim, double fromX, double fromY, int dmg, double push) {
        if (victim.dead) return;
        victim.hp -= dmg;
        victim.hitFlash = 4;
        double dx = victim.x - fromX, dy = victim.y - fromY, d = Math.hypot(dx, dy);
        if (d > 0.01 && victim.atkTimer < 0) {   // yang lagi mengayun / ngecas nggak terpental
            victim.vx += dx / d * push;
            victim.vy += dy / d * push;
        }
        if (victim.hp <= 0) {
            victim.hp = 0;
            victim.dead = true;
            victim.deadTimer = 0;
            victim.atkTimer = -1;
            victim.moving = false;
            victim.vx = victim.vy = 0;
        }
    }

    private void separate(Unit[] arr) {
        int n = arr.length;
        for (int i = 0; i < n; i++) {
            Unit a = arr[i];
            if (a.dead) continue;
            for (int j = i + 1; j < n; j++) {
                Unit b = arr[j];
                if (b.dead) continue;
                double dx = b.x - a.x, dy = b.y - a.y, d2 = dx * dx + dy * dy;
                if (d2 >= SEP * SEP) continue;
                double d = Math.sqrt(d2);
                if (d < 0.01) { dx = rnd.nextDouble() - 0.5; dy = rnd.nextDouble() - 0.5; d = Math.hypot(dx, dy); if (d < 0.01) { dx = 1; dy = 0; d = 1; } }
                double push = (SEP - d) * 0.3;
                double nx = dx / d, ny = dy / d;
                a.x -= nx * push;
                a.y -= ny * push;
                b.x += nx * push;
                b.y += ny * push;
            }
        }
    }

    private void clamp(Unit u) {
        double r = SEP / 2;
        if (u.x < playL + r) u.x = playL + r;
        if (u.x > playR - r) u.x = playR - r;
        if (u.y < playT + r + 8) u.y = playT + r + 8;
        if (u.y > playB - r) u.y = playB - r;
    }

    /** Bunyi dengan batas laju supaya 100 unit nggak bikin berisik / berat. */
    private void sfx(String file, float volume, int gapTicks) {
        if (sfxCd > 0) return;
        sfxCd = gapTicks;
        gp.playSE(file, volume);
    }

    // ===================================================================
    // INPUT MOUSE
    // ===================================================================

    /** Klik: dialog / hasil menelan semua klik selama perang aktif. Return true kalau klik sudah ditangani. */
    public boolean handleMousePressed(MouseEvent e) {
        if (phase == Phase.OFF) return false;
        if (e.getButton() != MouseEvent.BUTTON1 || inputLock > 0) return true;
        Rectangle[] btn = buttons();
        if (btn == null) return true;
        if (btn[0].contains(e.getX(), e.getY())) { inputLock = INPUT_LOCK; onYes(); }
        else if (btn.length > 1 && btn[1].contains(e.getX(), e.getY())) { inputLock = INPUT_LOCK; onNo(); }
        return true;
    }

    public boolean handleMouseMoved(MouseEvent e) {
        mouseX = e.getX();
        mouseY = e.getY();
        return phase != Phase.OFF;
    }

    // ===================================================================
    // GAMBAR
    // ===================================================================

    private int modalLines() {
        switch (phase) {
            case CONFIRM:      return 5;
            case STOP_CONFIRM: return 2;
            case RESULT:       return 3;
            default:           return 0;
        }
    }

    private Rectangle modalRect() {
        int pw = 480, ph = 96 + modalLines() * 22 + 64;
        return new Rectangle((W - pw) / 2, (H - ph) / 2, pw, ph);
    }

    /** Tombol dialog yang lagi tampil: [0] = ya / setuju / lanjut, [1] = tidak (kalau ada). null = nggak ada dialog. */
    private Rectangle[] buttons() {
        if (modalLines() == 0) return null;
        Rectangle p = modalRect();
        int bw = 190, bh = 38, y = p.y + p.height - bh - 18;
        if (phase == Phase.RESULT) return new Rectangle[] { new Rectangle(p.x + (p.width - bw) / 2, y, bw, bh) };
        int gap = 24;
        int x0 = p.x + (p.width - (bw * 2 + gap)) / 2;
        return new Rectangle[] { new Rectangle(x0, y, bw, bh), new Rectangle(x0 + bw + gap, y, bw, bh) };
    }

    public void draw(Graphics2D g2) {
        if (phase == Phase.OFF) return;
        Object oldAA = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        Object oldTA = g2.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (phase == Phase.CONFIRM) {
            g2.setColor(new Color(0, 0, 0, 150));
            g2.fillRect(0, 0, W, H);
            drawModal(g2, "PERANG DUA KERAJAAN", COL_ACCENT, new String[] {
                    "Kerajaan Baik melawan Kerajaan Musuh di arena.",
                    "Tiap pasukan: " + TEAM_SIZE + " prajurit (" + KNIGHTS_PER_TEAM + " ksatria + " + WIZARDS_PER_TEAM + " wizard).",
                    "Kamu menonton; dunia berhenti sampai perang selesai.",
                    "",
                    "Mulai perang sekarang?" },
                    "Mulai Perang [Enter]", "Batal [Esc]");
        } else {
            drawArena(g2);
            drawHud(g2);
            drawOverlays(g2);
        }

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAA != null ? oldAA : RenderingHints.VALUE_ANTIALIAS_DEFAULT);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, oldTA != null ? oldTA : RenderingHints.VALUE_TEXT_ANTIALIAS_DEFAULT);
    }

    // ---- lantai arena (digambar sekali, di-cache)

    private void buildFloor() {
        floor = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = floor.createGraphics();
        Random r = new Random(7);

        // latar luar
        g.setColor(new Color(26, 22, 20));
        g.fillRect(0, 0, W, H);

        // tembok batu: bingkai di sekeliling lapangan
        int wl = playL - 14, wt = playT - 14, wr = playR + 14, wb = playB + 14;
        g.setColor(new Color(96, 88, 82));
        g.fillRect(wl, wt, wr - wl, wb - wt);
        g.setColor(new Color(62, 56, 52));
        for (int y = wt; y < wb; y += 7) g.drawLine(wl, y, wr, y);
        for (int row = 0, y = wt; y < wb; y += 7, row++)
            for (int x = wl + (row % 2) * 9; x < wr; x += 18) g.drawLine(x, y, x, y + 6);
        g.setColor(new Color(130, 120, 112));
        g.drawRect(wl, wt, wr - wl - 1, wb - wt - 1);

        // lantai pasir: papan catur halus + bintik
        for (int y = playT, row = 0; y < playB; y += 32, row++) {
            for (int x = playL, col = 0; x < playR; x += 32, col++) {
                boolean alt = ((row + col) & 1) == 0;
                g.setColor(alt ? new Color(196, 170, 120) : new Color(186, 160, 112));
                g.fillRect(x, y, Math.min(32, playR - x), Math.min(32, playB - y));
            }
        }
        for (int i = 0; i < 700; i++) {
            int x = playL + r.nextInt(playR - playL), y = playT + r.nextInt(playB - playT);
            g.setColor(r.nextBoolean() ? new Color(160, 134, 92, 110) : new Color(214, 190, 142, 110));
            g.fillRect(x, y, 2, 2);
        }

        // zona pasukan: biru di kiri, merah di kanan
        g.setColor(new Color(70, 120, 235, 46));
        g.fillRect(playL, playT, 150, playB - playT);
        g.setColor(new Color(230, 70, 60, 46));
        g.fillRect(playR - 150, playT, 150, playB - playT);

        // garis tengah putus-putus
        g.setColor(new Color(120, 96, 60, 150));
        for (int y = playT + 6; y < playB - 6; y += 18) g.fillRect(W / 2 - 1, y, 3, 10);

        // spanduk di tembok atas
        int[] bx = { 70, 150, W - 70, W - 150 };
        for (int i = 0; i < bx.length; i++) {
            Color c = i < 2 ? GOOD : EVIL;
            int x = bx[i] - 9, y = wt - 2;
            g.setColor(c.darker());
            g.fillPolygon(new int[] { x, x + 18, x + 18, x + 9, x }, new int[] { y, y, y + 26, y + 20, y + 26 }, 5);
            g.setColor(c);
            g.fillPolygon(new int[] { x + 2, x + 16, x + 16, x + 9, x + 2 }, new int[] { y, y, y + 22, y + 17, y + 22 }, 5);
            g.setColor(new Color(233, 190, 69));
            g.fillRect(x, y - 3, 18, 3);
        }

        // tiang sudut (apinya digambar dinamis di drawArena)
        int[][] corners = { { wl, wt }, { wr, wt }, { wl, wb }, { wr, wb } };
        for (int[] c : corners) {
            g.setColor(new Color(70, 64, 60));
            g.fillRect(c[0] - 9, c[1] - 9, 18, 18);
            g.setColor(new Color(140, 130, 120));
            g.drawRect(c[0] - 9, c[1] - 9, 17, 17);
        }
        g.dispose();
    }

    private void drawArena(Graphics2D g2) {
        if (floor == null) buildFloor();
        g2.drawImage(floor, 0, 0, null);

        // api obor di empat sudut
        int wl = playL - 14, wt = playT - 14, wr = playR + 14, wb = playB + 14;
        int[][] corners = { { wl, wt }, { wr, wt }, { wl, wb }, { wr, wb } };
        for (int i = 0; i < corners.length; i++) {
            double flick = 0.5 + 0.5 * Math.sin(visualTick * 0.35 + i * 1.7);
            int fx = corners[i][0], fy = corners[i][1] - 8;
            g2.setColor(new Color(255, 120, 30, 200));
            g2.fillOval(fx - 5, fy - 9 - (int) (flick * 4), 10, 14 + (int) (flick * 4));
            g2.setColor(new Color(255, 215, 110, 230));
            g2.fillOval(fx - 3, fy - 5 - (int) (flick * 3), 6, 8 + (int) (flick * 3));
        }

        Unit[] arr = units;
        // jasad dulu (di bawah), lalu yang hidup diurutkan dari atas ke bawah
        for (Unit u : arr) if (u.dead && u.deadTimer < DEAD_LIE_TICKS + DEAD_FADE_TICKS) drawUnit(g2, u);
        List<Unit> alive = new ArrayList<>(arr.length);
        for (Unit u : arr) if (!u.dead) alive.add(u);
        alive.sort(Comparator.comparingDouble(u -> u.y));
        for (Unit u : alive) drawUnit(g2, u);

        for (Blast b : blasts) drawBlast(g2, b);
        for (Fireball f : fireballs) drawFireball(g2, f);
    }

    private void drawUnit(Graphics2D g2, Unit u) {
        int S = UNIT_SIZE;
        int cx = (int) Math.round(u.x);
        int fy = (int) Math.round(u.y);
        int dx = cx - S / 2, dy = fy - (int) Math.round(S * FEET_FRAC);

        Composite oldComp = g2.getComposite();
        AffineTransform oldTx = g2.getTransform();
        float alpha = 1f;
        if (u.dead) alpha = Math.max(0f, Math.min(1f, 1f - (u.deadTimer - DEAD_LIE_TICKS) / (float) DEAD_FADE_TICKS));
        if (alpha <= 0f) return;

        // bayangan + cincin warna pasukan di kaki
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f * alpha));
        g2.setColor(Color.BLACK);
        g2.fillOval(cx - 11, fy - 4, 22, 8);
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f * alpha));
        g2.setColor(u.side == 0 ? GOOD : EVIL);
        g2.setStroke(new BasicStroke(1.6f));
        g2.drawOval(cx - 10, fy - 4, 20, 8);

        BufferedImage img, blade = null;
        if (u.dead) {
            if (u.wizard) {
                img = WarSprites.dead(u.kind, u.dir, u.deadTimer / 8);
            } else {   // ksatria nggak punya frame mati: rebah ke samping
                img = WarSprites.idle(u.kind, u.dir);
                double ang = Math.toRadians((u.side == 0 ? 82 : -82) * Math.min(1.0, u.deadTimer / 8.0));
                g2.rotate(ang, cx, fy);
            }
        } else if (u.atkTimer >= 0) {
            int f = u.wizard ? Math.min(3, u.atkTimer / 4) : Math.min(3, u.atkTimer / 5);
            img = WarSprites.attack(u.kind, u.dir, u.style, f);
            blade = WarSprites.blade(u.kind, u.dir, u.style, f);
        } else if (u.moving) {
            img = WarSprites.walk(u.kind, u.dir, u.animTick / 7);
        } else {
            img = WarSprites.idle(u.kind, u.dir);
        }
        if (u.hitFlash > 0 && !u.dead) img = WarSprites.white(img);

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g2.drawImage(img, dx, dy, S, S, null);
        if (blade != null) g2.drawImage(blade, dx, dy, S, S, null);
        g2.setTransform(oldTx);
        g2.setComposite(oldComp);

        if (!u.dead && u.hp < u.maxHp) {   // bar HP muncul kalau sudah pernah kena
            int bw = 24, bh = 3, bx = cx - bw / 2, by = dy + 2;
            g2.setColor(new Color(20, 20, 20, 200));
            g2.fillRect(bx - 1, by - 1, bw + 2, bh + 2);
            g2.setColor(u.side == 0 ? GOOD : EVIL);
            g2.fillRect(bx, by, Math.max(1, (int) Math.round((double) u.hp / u.maxHp * bw)), bh);
        }
    }

    private void drawFireball(Graphics2D g2, Fireball f) {
        boolean good = f.side == 0;
        Color outer = good ? new Color(70, 150, 255) : new Color(255, 120, 25);
        Color core = good ? new Color(225, 245, 255) : new Color(255, 230, 120);
        Composite old = g2.getComposite();
        for (int i = f.hx.length - 1; i >= 0; i--) {   // ekor
            float a = 0.35f * (1f - i / (float) f.hx.length);
            int r = 6 - i / 2;
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, a)));
            g2.setColor(outer);
            g2.fillOval((int) (f.hx[i] - r), (int) (f.hy[i] - r), r * 2, r * 2);
        }
        g2.setComposite(old);
        int gr = 15;
        g2.setPaint(new RadialGradientPaint((float) f.x, (float) f.y, gr, new float[] { 0f, 1f },
                new Color[] { new Color(outer.getRed(), outer.getGreen(), outer.getBlue(), 170),
                              new Color(outer.getRed(), outer.getGreen(), outer.getBlue(), 0) }));
        g2.fillOval((int) f.x - gr, (int) f.y - gr, gr * 2, gr * 2);
        g2.setColor(outer);
        g2.fillOval((int) f.x - 6, (int) f.y - 6, 12, 12);
        g2.setColor(core);
        g2.fillOval((int) f.x - 3, (int) f.y - 3, 6, 6);
    }

    private void drawBlast(Graphics2D g2, Blast b) {
        boolean good = b.side == 0;
        float t = b.age / (float) BLAST_TICKS;
        int cr = good ? 70 : 255, cg = good ? 150 : 130, cb = good ? 255 : 30;
        int r = (int) (8 + (BLAST_RADIUS - 8) * Math.min(1f, t * 1.4f));
        if (t < 0.4f) {   // kilat di pusat
            int fr = (int) (BLAST_RADIUS * 0.8f);
            g2.setPaint(new RadialGradientPaint((float) b.x, (float) b.y, fr, new float[] { 0f, 1f },
                    new Color[] { new Color(255, 245, 210, (int) (200 * (1f - t / 0.4f))), new Color(cr, cg, cb, 0) }));
            g2.fillOval((int) b.x - fr, (int) b.y - fr, fr * 2, fr * 2);
        }
        int a = (int) (200 * (1f - t));
        g2.setStroke(new BasicStroke(3.5f * (1f - t) + 1f));
        g2.setColor(new Color(cr, cg, cb, Math.max(0, a)));
        g2.drawOval((int) b.x - r, (int) b.y - r, r * 2, r * 2);
        g2.setColor(new Color(cr, cg, cb, Math.max(0, a / 4)));
        g2.fillOval((int) b.x - r, (int) b.y - r, r * 2, r * 2);
    }

    private void drawHud(Graphics2D g2) {
        g2.setColor(new Color(24, 18, 14));
        g2.fillRect(0, 0, W, HUD_H);
        g2.setColor(COL_ACCENT);
        g2.fillRect(0, HUD_H - 3, W, 3);

        drawTeamHud(g2, 16, false, "KERAJAAN BAIK", GOOD, goodHp, goodMaxHp, goodKnights, goodWizards, goodAlive);
        drawTeamHud(g2, W - 16, true, "KERAJAAN MUSUH", EVIL, evilHp, evilMaxHp, evilKnights, evilWizards, evilAlive);

        g2.setFont(FONT_HUD);
        g2.setColor(COL_ACCENT);
        drawCentered(g2, "PERANG", W / 2, 20);
        int sec = battleTick / 40;
        g2.setColor(COL_TEXT);
        drawCentered(g2, String.format("%02d:%02d%s", sec / 60, sec % 60, fast ? " >>>" : ""), W / 2, 36);
        g2.setFont(FONT_SMALL);
        g2.setColor(COL_TEXT_DIM);
        drawCentered(g2, "[SPASI] ngebut  [ESC] stop", W / 2, 52);
    }

    private void drawTeamHud(Graphics2D g2, int edge, boolean rightAligned, String name, Color col,
                             int hp, int maxHp, int knights, int wizards, int alive) {
        int bw = 270, bh = 12, x = rightAligned ? edge - bw : edge;
        g2.setFont(FONT_HUD);
        g2.setColor(col);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(name, rightAligned ? edge - fm.stringWidth(name) : edge, 18);
        g2.setColor(new Color(20, 15, 10));
        g2.fillRect(x, 24, bw, bh);
        int fill = (int) Math.round((double) hp / Math.max(1, maxHp) * bw);
        g2.setColor(col);
        int fx = rightAligned ? x + bw - fill : x;
        g2.fillRect(fx, 24, fill, bh);
        g2.setColor(new Color(255, 255, 255, 60));
        g2.fillRect(fx, 24, fill, 4);
        g2.setColor(COL_BORDER);
        g2.drawRect(x, 24, bw, bh);
        g2.setFont(FONT_SMALL);
        g2.setColor(COL_TEXT);
        String info = "Hidup " + alive + "/" + TEAM_SIZE + "  Ksatria " + knights + "  Wizard " + wizards;
        fm = g2.getFontMetrics();
        g2.drawString(info, rightAligned ? edge - fm.stringWidth(info) : edge, 52);
    }

    private void drawOverlays(Graphics2D g2) {
        if (phase == Phase.COUNTDOWN) {
            int n = (countdown + 39) / 40;
            g2.setFont(FONT_TITLE);
            g2.setColor(COL_TEXT);
            drawCentered(g2, "BERSIAP", W / 2, H / 2 - 60);
            drawBigText(g2, String.valueOf(Math.max(1, n)), H / 2 + 20, COL_ACCENT);
        } else if (phase == Phase.BATTLE && battleTick < FIGHT_BANNER_TICKS) {
            drawBigText(g2, "PERANG!", H / 2 + 20, new Color(255, 90, 60));
        } else if (phase == Phase.STOP_CONFIRM) {
            g2.setColor(new Color(0, 0, 0, 140));
            g2.fillRect(0, 0, W, H);
            drawModal(g2, "HENTIKAN PERANG?", COL_ACCENT, new String[] {
                    "Perang dibatalkan dan kamu kembali ke permainan.",
                    "Hasil pertempuran tidak disimpan." },
                    "Hentikan [Enter]", "Lanjutkan [Esc]");
        } else if (phase == Phase.RESULT) {
            g2.setColor(new Color(0, 0, 0, 130));
            g2.fillRect(0, 0, W, H);
            String title;
            Color tc;
            if (winner == 0) { title = "KERAJAAN BAIK MENANG!"; tc = GOOD; }
            else if (winner == 1) { title = "KERAJAAN MUSUH MENANG!"; tc = EVIL; }
            else { title = "PERANG BERAKHIR SERI"; tc = COL_ACCENT; }
            int sec = battleTick / 40;
            drawModal(g2, title, tc, new String[] {
                    "Sisa pasukan  Baik: " + goodAlive + "/" + TEAM_SIZE + "   Musuh: " + evilAlive + "/" + TEAM_SIZE,
                    "Lama perang: " + String.format("%02d:%02d", sec / 60, sec % 60),
                    winner == -1 ? "Kedua pasukan sama kuat." : "Perang selesai." },
                    "Kembali [Enter]", null);
        }
    }

    private void drawBigText(Graphics2D g2, String text, int baseline, Color c) {
        g2.setFont(FONT_BIG);
        FontMetrics fm = g2.getFontMetrics();
        int x = (W - fm.stringWidth(text)) / 2;
        g2.setColor(new Color(0, 0, 0, 180));
        g2.drawString(text, x + 4, baseline + 4);
        g2.setColor(c);
        g2.drawString(text, x, baseline);
    }

    private void drawCentered(Graphics2D g2, String text, int cx, int baseline) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }

    /** Panel dialog: judul, baris teks, dan satu / dua tombol (no = null: cuma satu tombol). */
    private void drawModal(Graphics2D g2, String title, Color titleColor, String[] lines, String yes, String no) {
        Rectangle p = modalRect();
        g2.setColor(COL_PANEL);
        g2.fillRoundRect(p.x, p.y, p.width, p.height, 14, 14);
        g2.setColor(COL_BORDER);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(p.x, p.y, p.width, p.height, 14, 14);

        g2.setFont(FONT_TITLE);
        g2.setColor(titleColor);
        drawCentered(g2, title, p.x + p.width / 2, p.y + 38);
        g2.setColor(new Color(95, 75, 55));
        g2.drawLine(p.x + 24, p.y + 52, p.x + p.width - 24, p.y + 52);

        g2.setFont(FONT_BODY);
        g2.setColor(COL_TEXT);
        for (int i = 0; i < lines.length; i++) drawCentered(g2, lines[i], p.x + p.width / 2, p.y + 82 + i * 22);

        Rectangle[] btn = buttons();
        if (btn == null) return;
        drawButton(g2, btn[0], yes, new Color(60, 140, 70), new Color(85, 175, 95));
        if (no != null && btn.length > 1) drawButton(g2, btn[1], no, new Color(150, 60, 50), new Color(190, 85, 70));
    }

    private void drawButton(Graphics2D g2, Rectangle r, String label, Color base, Color hover) {
        boolean over = r.contains(mouseX, mouseY);
        g2.setColor(over ? hover : base);
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g2.setColor(COL_BORDER);
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g2.setFont(FONT_BTN);
        g2.setColor(Color.WHITE);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(label, r.x + (r.width - fm.stringWidth(label)) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }
}
