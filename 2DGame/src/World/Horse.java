package World;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import Main.GamePanel;

/**
 * Kuda yang keluyuran di sekitar tempat dia muncul: diam sebentar, jalan ke salah satu dari 4 arah, diam lagi.
 * Bisa ditunggangi: dekati kuda lalu tekan E (naik / turun). Di atas kuda: WASD jalan (trot), Shift lari (gallop).
 * Serangan, lompat, dan skill dikunci selama di atas kuda; air menghalangi kuda (kuda tidak bisa berenang).
 * Sheet /Aset/Kuda/Kuda_{Idle,Walk,Trot,Run}.png: tiap frame 256x192, baris: bawah (depan), atas (belakang), kiri, kanan.
 * Titik duduk penunggang diambil dari kain pelana merah di tiap frame (lihat findSeat), jadi ikut naik-turun waktu lari.
 */
public class Horse {

    private static final int FRAME_W = 256, FRAME_H = 192;
    private static final int DRAW_W = 128, DRAW_H = 96;       // setengah ukuran asli
    private static final int DOWN = 0, UP = 1, LEFT = 2, RIGHT = 3;             // arah = nomor baris di sheet: 0 bawah, 1 atas, 2 kiri, 3 kanan
    private static final int[] DX = { 0, 0, -1, 1 }, DY = { 1, -1, 0, 0 };
    private static final int[] HOOF_Y = { 89, 91, 83, 83 };   // posisi telapak kaki di dalam frame, per arah

    private static final int SPEED = 1;                       // piksel per tick (game jalan 40 tick per detik)
    private static final int WANDER_TILES = 5;                // sejauh apa boleh pergi dari titik awal
    private static final int IDLE_FRAME_TICKS = 12, WALK_FRAME_TICKS = 5;

    public static final double TROT_SPEED = 3.6, GALLOP_SPEED = 5.6;   // piksel per tick waktu ditunggangi (jalan kaki 2, sprint 4)
    private static final int TROT_FRAME_TICKS = 4, GALLOP_FRAME_TICKS = 3;

    // ---- suara tapak: satu bunyi tiap kali kaki menyentuh tanah di animasi. Frame jatuhnya kaki mengikuti gait di sheet:
    // walk 4 ketukan (HL, FL, HR, FR), trot 2 ketukan (diagonal), gallop 4 ketukan (2 pasang rapat) lalu melayang.
    private static final boolean[][] FOOTFALL = {
        {},                                                                      // diam: nggak ada suara
        { true, false, true, false, true, false, true, false },                  // walk
        { true, false, false, false, true, false, false, false },                // trot
        { true, true, false, true, true, false, false, false } };                // gallop
    private static final float[] HOOF_DB = { 0f, -7f, -3f, -1f };                // volume (dB) per gait: diam, walk, trot, gallop
    private static final int HOOF_HEAR_TILES = 14;                               // kuda liar lebih jauh dari ini nggak kedengaran

    // ---- gaya duduk penunggang (gambar player 96 piksel = sprite 64 x 1.5, atasnya di screenY - tileSize/3) ----
    private static final int HIP_ROW = 54;                    // baris selangkangan di gambar player; di bawahnya cuma kaki
    private static final int LEG_ROW = 49;                    // kaki luar mulai digambar lagi dari baris ini
    private static final float LEG_SCALE = 0.75f;             // kaki dirapatkan vertikal biar menggantung di sisi kuda
    private static final int[] LEG_FROM = { 0, 0, 30, 28 }, LEG_TO = { 0, 0, 36, 34 };   // kolom kaki luar di sprite 64 px (kiri / kanan)
    /** Selangkangan penunggang dipasang segini piksel di bawah titik duduk (per arah: bawah, atas, kiri, kanan). */
    private static final int[] CROTCH_DY = { 0, 2, 2, 2 };
    /** Garis punggung kuda = titik duduk dikurangi ini; di bawah garis ini badan kuda menutupi pinggul penunggang. */
    private static final int[] BACK_UP = { 2, 3, 3, 3 };
    /** Geser halus titik duduk per arah (bawah, atas, kiri, kanan) kalau penunggang terlihat kurang pas. */
    private static final int[] SEAT_NUDGE_X = { 0, 0, 0, 0 }, SEAT_NUDGE_Y = { 0, 0, 0, 0 };
    private static final int RIDE_COOLDOWN = 20;              // tick; cegah naik-turun beruntun kalau E ketekan dobel

    private static final class Sheet {
        BufferedImage[][] img;                                // [arah][frame]
        int[][] seatX, seatY;                                 // titik duduk per [arah][frame], koordinat gambar 128x96
    }

    private static Sheet idle, walk, trot, run;               // dimuat sekali saja

    private final GamePanel gp;
    private final Random random = new Random();
    private int footX, footY;                                 // koordinat dunia: tengah telapak kaki
    private int homeX, homeY;
    private int dir = LEFT;
    private int timer = 60, tick;
    private boolean walking, placed;
    private boolean mounted, rideMoving, gallop;              // lagi ditunggangi / kuda sedang melaju / mode lari
    private int rideCooldown;
    private int beatFrame = -1, beatGait, lastVariant;           // buat suara tapak

    public Horse(GamePanel gp) {
        this.gp = gp;
        if (idle == null) idle = load("/Aset/Kuda/Kuda_Idle.png");
        if (walk == null) walk = load("/Aset/Kuda/Kuda_Walk.png");
        if (trot == null) trot = load("/Aset/Kuda/Kuda_Trot.png");
        if (run == null) run = load("/Aset/Kuda/Kuda_Run.png");
    }

    private static Sheet load(String path) {
        try (InputStream in = Horse.class.getResourceAsStream(path)) {
            if (in == null) {
                System.err.println("[Horse] Gambar tidak ketemu: " + path + " (refresh project lalu build ulang)");
                return null;
            }
            BufferedImage sheet = ImageIO.read(in);
            int frames = sheet.getWidth() / FRAME_W;
            Sheet out = new Sheet();
            out.img = new BufferedImage[4][frames];
            out.seatX = new int[4][frames];
            out.seatY = new int[4][frames];
            for (int d = 0; d < 4; d++) {
                int[][] seat = new int[frames][];
                for (int i = 0; i < frames; i++) {
                    out.img[d][i] = new BufferedImage(DRAW_W, DRAW_H, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = out.img[d][i].createGraphics();
                    g.drawImage(sheet, 0, 0, DRAW_W, DRAW_H,
                            i * FRAME_W, d * FRAME_H, (i + 1) * FRAME_W, (d + 1) * FRAME_H, null);
                    g.dispose();
                    seat[i] = findCloth(sheet, i * FRAME_W, d * FRAME_H);
                }
                fillSeats(seat, out.seatX[d], out.seatY[d], d);
            }
            return out;
        } catch (IOException e) {
            System.err.println("[Horse] Gagal membaca " + path + ": " + e.getMessage());
            return null;
        }
    }

    /** Kain pelana = bercak merah terbesar di frame. Hasil: {tengah x, atas, bawah} (piksel sheet) atau null. */
    private static int[] findCloth(BufferedImage sheet, int fx, int fy) {
        boolean[] red = new boolean[FRAME_W * FRAME_H];
        for (int y = 0; y < FRAME_H; y++) {
            for (int x = 0; x < FRAME_W; x++) {
                int argb = sheet.getRGB(fx + x, fy + y);
                int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
                red[y * FRAME_W + x] = a > 200 && r > 150 && g < 70 && b < 70 && r - g > 90;
            }
        }
        boolean[] seen = new boolean[red.length];
        int[] queue = new int[red.length];
        int[] best = null;
        int bestSize = 0;
        for (int start = 0; start < red.length; start++) {
            if (!red[start] || seen[start]) continue;
            int head = 0, tail = 0, minX = FRAME_W, maxX = 0, minY = FRAME_H, maxY = 0;
            queue[tail++] = start;
            seen[start] = true;
            while (head < tail) {
                int p = queue[head++], px = p % FRAME_W, py = p / FRAME_W;
                minX = Math.min(minX, px); maxX = Math.max(maxX, px);
                minY = Math.min(minY, py); maxY = Math.max(maxY, py);
                for (int ny = py - 1; ny <= py + 1; ny++) {
                    for (int nx = px - 1; nx <= px + 1; nx++) {
                        if (nx < 0 || ny < 0 || nx >= FRAME_W || ny >= FRAME_H) continue;
                        int q = ny * FRAME_W + nx;
                        if (red[q] && !seen[q]) { seen[q] = true; queue[tail++] = q; }
                    }
                }
            }
            if (tail > bestSize) { bestSize = tail; best = new int[] { (minX + maxX) / 2, minY, maxY, tail }; }
        }
        return bestSize >= 10 ? best : null;
    }

    /** Frame yang kainnya ketutup / salah deteksi dipinjami nilai tengah (median) dari frame lain di arah yang sama. */
    private static void fillSeats(int[][] cloth, int[] outX, int[] outY, int dir) {
        int n = cloth.length;
        int[] cx = new int[n], top = new int[n], bot = new int[n];
        int m = 0;
        for (int[] c : cloth) {
            if (c == null) continue;
            cx[m] = c[0]; top[m] = c[1]; bot[m] = c[2]; m++;
        }
        int mx = 120, mt = 66, mb = 80;                        // cadangan kalau satu frame pun tidak ada kainnya
        if (m > 0) {
            mx = median(cx, m); mt = median(top, m); mb = median(bot, m);
        }
        for (int i = 0; i < n; i++) {
            int[] c = cloth[i];
            boolean ok = c != null && Math.abs(c[0] - mx) <= 10 && Math.abs(c[1] - mt) <= 12;
            int x = ok ? c[0] : mx, t = ok ? c[1] : mt, b = ok ? c[2] : mb;
            // Dari depan / belakang badan kuda simetris di tengah gambar; kain pelananya agak miring, jadi jangan dipakai buat x.
            outX[i] = ((dir == DOWN || dir == UP) ? DRAW_W / 2 : Math.round(x / 2f)) + SEAT_NUDGE_X[dir];
            outY[i] = Math.round((t + (b - t) * 0.3f) / 2f) + SEAT_NUDGE_Y[dir];
        }
    }

    private static int median(int[] v, int n) {
        int[] c = java.util.Arrays.copyOf(v, n);
        java.util.Arrays.sort(c);
        return c[n / 2];
    }

    public void update() {
        GamePanel.GameState st = gp.gameState;
        if (mounted && (st == GamePanel.GameState.INSIDE || st == GamePanel.GameState.DOMAIN)) {
            stopRiding();                                      // masuk rumah / domain: kuda ditinggal di luar
            return;
        }
        if (st != GamePanel.GameState.OUTSIDE) return;
        if (!placed) {
            place();
            return;
        }
        if (rideCooldown > 0) rideCooldown--;
        if (mounted) {
            if (!gp.player.canStayMounted()) stopRiding();     // mati, berenang, cutscene, berubah wujud ras
            else if (gp.KeyH.interactPressed && rideCooldown == 0 && panelsClosed()) {
                dismount();
                gp.KeyH.interactPressed = false;
                rideCooldown = RIDE_COOLDOWN;
            }
            return;                                            // posisi kuda diatur player lewat syncRider()
        }
        if (gp.KeyH.interactPressed && rideCooldown == 0 && panelsClosed() && canMountNow()) {
            mount();
            gp.KeyH.interactPressed = false;
            rideCooldown = RIDE_COOLDOWN;
            return;
        }
        if (gp.isWorldFrozen()) return;
        // Jauh dari player: collision di situ (pohon, batu) bisa belum dimuat, jadi diam dulu
        int far = 30 * gp.tileSize;
        if (Math.abs(footX - gp.player.x) > far || Math.abs(footY - gp.player.y) > far) return;

        tick++;
        if (--timer <= 0) {
            walking = !walking;
            if (walking) dir = random.nextInt(4);
            timer = 40 + random.nextInt(walking ? 81 : 121);   // jalan 1-3 detik, diam 1-4 detik
            tick = 0;
        }
        hoofSound();
        if (!walking) return;

        int nx = footX + DX[dir] * SPEED, ny = footY + DY[dir] * SPEED;
        if (canStep(nx, ny)) {
            footX = nx;
            footY = ny;
        } else {                                               // mentok: berhenti sebentar, lalu cari arah lain
            walking = false;
            timer = 10 + random.nextInt(30);
            tick = 0;
        }
    }

    // ============================================================ naik / turun

    public boolean isMounted() { return mounted; }

    /** Player cukup dekat ke badan kuda buat naik. */
    private boolean isNearPlayer() {
        int px = gp.player.x + gp.tileSize / 2, py = gp.player.y + gp.tileSize;
        return px >= footX - 80 && px <= footX + 80 && py >= footY - 70 && py <= footY + 64;
    }

    private boolean canMountNow() {
        return isPlaced() && !gp.dialogOn && gp.player.canRideHorse() && isNearPlayer();
    }

    /** Tidak ada panel (tas, status, indeks monster) yang lagi terbuka, jadi E memang buat kuda. */
    private boolean panelsClosed() {
        if (gp.dialogOn || (gp.mainMenu != null && gp.mainMenu.active)) return false;
        return (gp.backpack == null || !gp.backpack.visible) && (gp.statUI == null || !gp.statUI.visible)
                && (gp.mobIndexUI == null || !gp.mobIndexUI.visible);
    }

    private void mount() {
        int t = gp.tileSize;
        // Player dipindah ke atas kuda; kalau titik itu mentok sesuatu (pohon, tembok), kudanya yang digeser ke player.
        int nx = footX - t / 2, ny = footY - t;
        if (!gp.colision.isBlockedByWorld(gp.player, nx, ny)) {
            gp.player.x = nx;
            gp.player.y = ny;
        } else {
            footX = gp.player.x + t / 2;
            footY = gp.player.y + t;
        }
        dir = dirOf(gp.player.direction);
        mounted = true;
        walking = false;
        rideMoving = false;
        gallop = false;
        tick = 0;
    }

    private void dismount() {
        int t = gp.tileSize;
        int[][] sides = (dir == LEFT || dir == RIGHT)
                ? new int[][] { {0, 50}, {0, -46}, {72, 0}, {-72, 0}, {0, 84}, {0, -84}, {0, 0} }
                : new int[][] { {-56, 0}, {56, 0}, {0, 56}, {0, -56}, {-84, 0}, {84, 0}, {0, 0} };
        for (int[] o : sides) {
            int nx = footX + o[0] - t / 2, ny = footY + o[1] - t;
            if (gp.colision.isBlockedByWorld(gp.player, nx, ny) && !(o[0] == 0 && o[1] == 0)) continue;
            if (hitsNpc(nx, ny)) continue;
            gp.player.x = nx;
            gp.player.y = ny;
            break;
        }
        stopRiding();
    }

    private boolean hitsNpc(int px, int py) {
        Rectangle body = new Rectangle(px, py, gp.tileSize, gp.tileSize);
        for (Entitas.Entity n : gp.npc) {
            if (n != null && body.intersects(new Rectangle(n.x, n.y, gp.tileSize, gp.tileSize))) return true;
        }
        return false;
    }

    /** Berhenti ditunggangi di tempat ini; kuda lanjut keluyuran dari sini. */
    private void stopRiding() {
        mounted = false;
        rideMoving = false;
        gallop = false;
        walking = false;
        homeX = footX;
        homeY = footY;
        timer = 60;
        tick = 0;
    }

    /** Dipanggil player tiap tick waktu naik kuda: kuda mengikuti kaki player. */
    public void syncRider(int playerX, int playerY, String direction, boolean moving, boolean run) {
        footX = playerX + gp.tileSize / 2;
        footY = playerY + gp.tileSize;
        dir = dirOf(direction);
        if (moving != rideMoving || run != gallop) tick = 0;   // ganti gaya jalan: mulai siklus dari awal
        rideMoving = moving;
        gallop = run;
        tick++;
        hoofSound();
    }

    /** Boleh berdiri di sini? Dipakai player buat mengecek badan kuda (lebih lebar dari badan player). */
    public boolean canStandAt(int x, int y) {
        return isGroundFree(x, y);
    }

    private static int dirOf(String direction) {
        if (direction == null) return DOWN;
        switch (direction) {
            case "up": return UP;
            case "left": return LEFT;
            case "right": return RIGHT;
            default: return DOWN;
        }
    }

    private boolean canStep(int nx, int ny) {
        int max = WANDER_TILES * gp.tileSize;
        if (Math.abs(nx - homeX) > max || Math.abs(ny - homeY) > max) return false;
        // Kalau sudah terlanjur numpuk (mis. player jalan menembus kuda), tetap boleh keluar
        if (!isGroundFree(nx, ny) && isGroundFree(footX, footY)) return false;
        return !isCrowded(nx, ny) || isCrowded(footX, footY);
    }

    /** Sekali saja: taruh kuda di tempat kosong di samping player (setelah posisi save dipasang). */
    private void place() {
        int t = gp.tileSize;
        int px = gp.player.x + t / 2, py = gp.player.y + t;    // kaki player
        int[][] offsets = { {2, 0}, {-2, 0}, {3, 0}, {-3, 0}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}, {0, 3}, {4, 0} };
        footX = px + offsets[0][0] * t;
        footY = py;
        for (int[] o : offsets) {
            int x = px + o[0] * t, y = py + o[1] * t;
            if (isGroundFree(x, y) && !isCrowded(x, y)) {
                footX = x;
                footY = y;
                break;
            }
        }
        homeX = footX;
        homeY = footY;
        dir = footX < px ? RIGHT : LEFT;                       // awalnya menghadap player
        placed = true;
    }

    /** Tidak ada tembok, pohon, batu, atau air di bawah kakinya. */
    private boolean isGroundFree(int x, int y) {
        Rectangle area = new Rectangle(x - 36, y - 24, 72, 24);
        for (Rectangle r : gp.objCol.objects) {
            if (r.intersects(area)) return false;
        }
        for (int col = area.x / gp.tileSize; col <= (area.x + area.width) / gp.tileSize; col++) {
            for (int row = area.y / gp.tileSize; row <= (area.y + area.height) / gp.tileSize; row++) {
                if (col < 0 || row < 0 || col >= gp.maxWorldCol || row >= gp.maxWorldRow) return false;
                int tile = gp.tileM.mapTileNum[col][row];
                if (gp.tileM.tile[tile] != null && gp.tileM.tile[tile].collision) return false;
            }
        }
        return true;
    }

    /** Badannya bakal menimpa NPC atau player. */
    private boolean isCrowded(int x, int y) {
        Rectangle body = new Rectangle(x - 40, y - 48, 80, 60);
        if (body.intersects(new Rectangle(gp.player.x, gp.player.y, gp.tileSize, gp.tileSize))) return true;
        for (Entitas.Entity n : gp.npc) {
            if (n != null && body.intersects(new Rectangle(n.x, n.y, gp.tileSize, gp.tileSize))) return true;
        }
        return false;
    }

    public boolean isPlaced() { return placed && idle != null && walk != null && trot != null && run != null; }

    /** Garis kaki, buat urutan gambar (Y-sort) bareng player dan objek lain. */
    public int getSortY() { return footY; }

    /** Bunyi tapak tepat di frame kaki menyentuh tanah. Kuda liar mengecil sesuai jarak dari player, kuda tunggangan penuh. */
    private void hoofSound() {
        int gait = mounted ? (rideMoving ? (gallop ? 3 : 2) : 0) : (walking ? 1 : 0);
        if (gait == 0 || !isPlaced()) {
            beatFrame = -1;
            beatGait = 0;
            return;
        }
        int frame = currentFrame(currentSheet());
        if (gait == beatGait && frame == beatFrame) return;      // frame sama = belum ada kaki baru yang mendarat
        beatGait = gait;
        beatFrame = frame;
        if (frame >= FOOTFALL[gait].length || !FOOTFALL[gait][frame]) return;
        float db = HOOF_DB[gait];
        if (!mounted) {
            double dx = footX - (gp.player.x + gp.tileSize / 2), dy = footY - (gp.player.y + gp.tileSize);
            double tiles = Math.hypot(dx, dy) / gp.tileSize;
            if (tiles > HOOF_HEAR_TILES) return;
            db -= 2.4f * (float) Math.max(0, tiles - 2);
        }
        int v;
        do { v = 1 + random.nextInt(3); } while (v == lastVariant);   // 3 variasi, nggak ngulang yang sama berturut-turut
        lastVariant = v;
        gp.playSE((gait == 3 ? "HorseRun" : "HorseStep") + v + ".wav", db);
    }

    private int frameTicks() {
        if (mounted) return rideMoving ? (gallop ? GALLOP_FRAME_TICKS : TROT_FRAME_TICKS) : IDLE_FRAME_TICKS;
        return walking ? WALK_FRAME_TICKS : IDLE_FRAME_TICKS;
    }

    private Sheet currentSheet() {
        if (mounted) return rideMoving ? (gallop ? run : trot) : idle;
        return walking ? walk : idle;
    }

    private int currentFrame(Sheet s) {
        return (tick / frameTicks()) % s.img[dir].length;
    }

    private int originX(int camX) { return footX - camX + gp.player.screenX - DRAW_W / 2; }
    private int originY(int camY) { return footY - camY + gp.player.screenY - HOOF_Y[dir]; }

    public void draw(Graphics2D g2, int camX, int camY) {
        if (!isPlaced()) return;
        int d = dir;
        int sx = originX(camX);
        int sy = originY(camY);
        if (sx + DRAW_W < gp.viewMinX() || sx > gp.viewMaxX()
                || sy + DRAW_H < gp.viewMinY() || sy > gp.viewMaxY()) return;

        int shadowW = (d == LEFT || d == RIGHT) ? 70 : 32;
        g2.setColor(new Color(0, 0, 0, 90));
        Gfx.Fx.oval(g2, sx + (DRAW_W - shadowW) / 2, sy + HOOF_Y[d] - 8, shadowW, 14);

        Sheet s = currentSheet();
        Gfx.Fx.sprite(g2, s.img[d][currentFrame(s)], sx, sy, DRAW_W, DRAW_H);
    }

    // ============================================================ penunggang

    /** Penunggang selalu digambar sesudah kuda (+1 supaya menang dari kuda di urutan Y-sort yang sama). */
    public int getRiderSortY() {
        return footY + 1;
    }

    /** Titik pasang penunggang di layar: {geser x, angkat y, titik duduk y, garis punggung y}. */
    private int[] riderSpot() {
        Sheet s = currentSheet();
        int f = currentFrame(s);
        int seatX = originX(gp.player.x) + s.seatX[dir][f];
        int seatY = originY(gp.player.y) + s.seatY[dir][f];
        int crotchX = gp.player.screenX + gp.tileSize / 2;
        int crotchY = gp.player.screenY - gp.tileSize / 3 + HIP_ROW;   // selangkangan player berdiri, sebelum diangkat
        int crotchAt = seatY + CROTCH_DY[dir];
        return new int[] { seatX - crotchX, crotchY - crotchAt, crotchAt, seatY - BACK_UP[dir] };
    }

    /** Angkat gambar teks / efek di atas kepala player (dipanggil pada Graphics2D salinan) supaya ikut duduk di pelana. */
    public void applyRiderPose(Graphics2D g) {
        if (!mounted || !isPlaced()) return;
        int[] spot = riderSpot();
        g.translate(spot[0], -spot[1]);
    }

    /**
     * Gambar player dalam pose duduk, dipanggil sesudah kuda digambar. Badan atas (kepala sampai selangkangan) duduk di
     * pelana, DI DEPAN pantat kuda (di gambar kuda dari depan, pantatnya ada di atas pelana karena lebih jauh dari kamera).
     * Lalu badan kuda digambar lagi dari garis punggung ke bawah (kepala dan leher dari depan, pantat dari belakang, badan
     * dari samping) di atas penunggang, jadi pinggulnya "masuk" ke pelana. Dari samping kaki luar digambar lagi di atas
     * badan kuda, dirapatkan dan menggantung; kaki dalam tidak digambar.
     * {@code paint} menggambar player apa adanya (semua lapisan: baju, armor, senjata).
     */
    public void drawRider(Graphics2D g2, Consumer<Graphics2D> paint) {
        if (!mounted || !isPlaced()) {
            paint.accept(g2);
            return;
        }
        int d = dir;
        int[] spot = riderSpot();
        int dx = spot[0], lift = spot[1], crotchAt = spot[2], backY = spot[3];

        Graphics2D upper = (Graphics2D) g2.create();
        upper.clip(new Rectangle(-20000, -20000, 40000, 20000 + crotchAt));
        upper.translate(dx, -lift);
        paint.accept(upper);
        upper.dispose();

        redrawBelowBack(g2, backY);

        if (d == LEFT || d == RIGHT) {
            int top = gp.player.screenY - gp.tileSize / 3;
            int start = top + LEG_ROW;                              // baris awal kaki di gambar player (sebelum diangkat)
            float k = gp.tileSize * 2f / 64f;                       // piksel layar per piksel sprite
            int left = Math.round(gp.player.screenX - gp.tileSize / 2 + LEG_FROM[d] * k) + dx;
            int right = Math.round(gp.player.screenX - gp.tileSize / 2 + LEG_TO[d] * k) + dx;
            Graphics2D legs = (Graphics2D) g2.create();
            legs.clip(new Rectangle(left, start - lift - 1, right - left, 20000));   // -1: numpuk 1 baris supaya tidak ada garis putus
            legs.translate(dx, start - lift);
            legs.scale(1.0, LEG_SCALE);
            legs.translate(0, -start);
            paint.accept(legs);
            legs.dispose();
        }
    }

    /** Gambar kuda lagi dari garis punggung ke bawah, di atas penunggang (tanpa bayangan). */
    private void redrawBelowBack(Graphics2D g2, int backY) {
        Sheet s = currentSheet();
        int sx = originX(gp.player.x), sy = originY(gp.player.y);
        Graphics2D g = (Graphics2D) g2.create();
        g.clip(new Rectangle(sx - 20, backY, DRAW_W + 40, DRAW_H));
        Gfx.Fx.sprite(g, s.img[dir][currentFrame(s)], sx, sy, DRAW_W, DRAW_H);
        g.dispose();
    }

    /** Petunjuk tombol di bawah layar. */
    public void drawHint(Graphics2D g2) {
        if (!isPlaced() || gp.dialogOn || gp.gameState != GamePanel.GameState.OUTSIDE) return;
        String hint = null;
        if (mounted) hint = "[E] Turun   [Shift] Lari";
        else if (canMountNow()) hint = "[E] Naik kuda";
        if (hint == null) return;
        g2.setFont(new Font("Monospaced", Font.BOLD, 13));
        g2.setColor(new Color(255, 255, 150, 225));
        g2.drawString(hint, gp.screenWidth / 2 - g2.getFontMetrics().stringWidth(hint) / 2,
                gp.screenHeight - UI.Hotbar.RESERVED_HEIGHT - 40);
    }
}
