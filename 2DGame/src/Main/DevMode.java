package Main;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import Entitas.Entity;
import Item.Item;
import Item.ItemManager;
import Item.PotionType;
import World.DomainManager;
import World.HouseManager;
import bahan.WorldGen;

/**
 * MODE DEVELOPER: alat bantu debugging di dalam game (teleport, god mode, cheat item, kontrol waktu, overlay debug).
 *
 * Cara pakai:
 *  - F9 (atau tombol ` / ~)  = buka / tutup Dev Menu (pertama kali dibuka = Dev Mode nyala, HUD "DEV" muncul).
 *  - F7                      = balik ke tempat sebelum teleport terakhir (tekan lagi = bolak-balik).
 *  - Ctrl + Klik kiri        = teleport ke titik yang diklik (di layar game, atau di peta besar [M]).
 *  - F3 / F4 / F6            = tetap seperti biasa (koordinat / kotak collision / noclip), juga ada di menu.
 *
 * Semua state dev cuma hidup di memori (tidak masuk save). Mau dimatikan total buat build rilis?
 * Jalankan dengan  -Ddev.mode=false  atau ubah {@link #AVAILABLE} di bawah.
 *
 * Menu & tampilannya ada di UI/DevMenu.java; file ini isinya logika + HUD + overlay dunia.
 */
public class DevMode {

    /** false = F9 / F7 / Ctrl+Klik tidak melakukan apa-apa. */
    public static final boolean AVAILABLE = !"false".equalsIgnoreCase(System.getProperty("dev.mode"));

    // Daftar tingkat speed & damage yang bisa dipilih di menu.
    private static final double[] SPEEDS  = { 1.0, 1.5, 2.0, 3.0, 5.0 };
    private static final int[]    DAMAGES = { 1, 5, 20, 100 };

    private final GamePanel gp;

    /** Dev Mode nyala (HUD tampil, fitur di bawah aktif). Nyala otomatis begitu menu dibuka pertama kali. */
    public boolean enabled = false;

    public boolean god = false;           // kebal damage + HP selalu penuh
    public boolean infStamina = false;    // stamina tidak pernah habis
    public boolean showInfo = true;       // panel info (posisi, tile, area, HP, jumlah monster, FPS)
    public boolean showHitboxes = false;  // kotak hitbox player / monster / NPC + jangkauan serangan
    public boolean showGrid = false;      // garis grid tile + nomor kolom,baris
    public boolean showTriggers = false;  // area tekan [E] (pintu rumah, pintu domain, altar, dll)

    private int speedIdx = 0;
    private int damageIdx = 0;

    // ── teleport "kembali" ──
    private Place back = null;

    // ── toast ──
    private String toastText = "";
    private long toastUntil = 0;

    // ── FPS (dihitung dari jumlah frame yang digambar per detik) ──
    private long fpsWindowStart = System.nanoTime();
    private int fpsFrames = 0;
    private int fps = 0;

    private static final Color ACCENT = new Color(110, 255, 190);
    private static final Color WARN = new Color(255, 190, 80);

    public DevMode(GamePanel gp) {
        this.gp = gp;
    }

    // =====================================================================================
    //  STATUS / PENGATURAN
    // =====================================================================================

    /** Pengali kecepatan jalan player (1.0 kalau dev mode mati). */
    public double speedMultiplier() {
        return enabled ? SPEEDS[speedIdx] : 1.0;
    }

    /** Pengali damage serangan player (1 kalau dev mode mati). */
    public int damageMultiplier() {
        return enabled ? DAMAGES[damageIdx] : 1;
    }

    public String speedLabel() { return "x" + trimNumber(SPEEDS[speedIdx]); }

    public String damageLabel() { return "x" + DAMAGES[damageIdx]; }

    public void cycleSpeed(int step) {
        enabled = true;
        speedIdx = Math.floorMod(speedIdx + step, SPEEDS.length);
        toast("Speed " + speedLabel());
    }

    public void cycleDamage(int step) {
        enabled = true;
        damageIdx = Math.floorMod(damageIdx + step, DAMAGES.length);
        toast("Damage " + damageLabel());
    }

    /** Matikan semua fitur dev (god, noclip, speed, bekukan waktu, overlay, ...) dan sembunyikan HUD. */
    public void disableAll() {
        god = false;
        infStamina = false;
        speedIdx = 0;
        damageIdx = 0;
        showHitboxes = false;
        showGrid = false;
        showTriggers = false;
        showInfo = true;
        if (gp.player != null) gp.player.debugNoClip = false;
        if (gp.player != null) gp.player.mobForm = null;
        if (gp.world != null) {
            gp.world.timeFrozen = false;
            gp.world.weatherFrozen = false;
        }
        enabled = false;
        toast("Dev Mode OFF");
    }

    private static String trimNumber(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    public void toast(String text) {
        toastText = text;
        toastUntil = System.currentTimeMillis() + 2600;
        Log.d("[DEV] " + text);
    }

    // =====================================================================================
    //  UPDATE (dipanggil GamePanel tiap frame saat dunia berjalan)
    // =====================================================================================

    public void update() {
        if (!enabled || gp.player == null) return;
        Entitas.player p = gp.player;
        if (god && !p.isDead) p.life = p.maxLife;
        if (infStamina) p.stamina = p.maxStamina;
    }

    // =====================================================================================
    //  INPUT
    // =====================================================================================

    /** Dipanggil KeyHandler untuk tombol yang BUKAN ditangani menu. True = tombol dipakai. */
    public boolean handleHotkey(KeyEvent e) {
        if (!AVAILABLE || gp == null || gp.chatMode) return false;
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_F9 || code == KeyEvent.VK_BACK_QUOTE) {
            gp.devMenu.toggle();
            return true;
        }
        if (code == KeyEvent.VK_F7 && enabled) {
            toast(goBack());
            return true;
        }
        return false;
    }

    /** Ctrl+Klik kiri di layar game = teleport ke titik itu. True = klik dipakai (jangan nonjok). */
    public boolean handleWorldClick(MouseEvent e) {
        if (!AVAILABLE || !enabled || e.getButton() != MouseEvent.BUTTON1 || !e.isControlDown()) return false;
        if (gp.player == null || gp.mainMenu.active) return false;

        // layar -> dunia (kebalikan dari applyWorldZoom): zoom berpusat di tengah layar, geseran kamera dipasang sebelum zoom
        double cx = gp.screenWidth / 2.0, cy = gp.screenHeight / 2.0;
        double z = gp.renderZoom();
        double preX = (e.getX() - cx) / z + cx - gp.camOffsetX();
        double preY = (e.getY() - cy) / z + cy - gp.camOffsetY();
        int wx = (int) Math.round(preX - gp.player.screenX + gp.player.x);   // titik dunia yang diklik
        int wy = (int) Math.round(preY - gp.player.screenY + gp.player.y);
        toast(teleportToPoint(wx, wy, "clicked point"));
        return true;
    }

    /** Dipanggil MiniMap saat Ctrl+Klik di peta besar. (wx, wy) = koordinat dunia titik yang diklik. */
    public String teleportFromMap(int wx, int wy) {
        enabled = true;
        String msg = teleportToPoint(wx, wy, "map point");
        toast(msg);
        return msg;
    }

    // =====================================================================================
    //  TELEPORT
    // =====================================================================================

    /** Satu titik di dunia luar yang bisa dituju lewat menu. */
    public static final class Spot {
        public final String label;
        public final int x, y;      // posisi player (pojok kiri-atas sprite)
        public Spot(String label, int x, int y) { this.label = label; this.x = x; this.y = y; }
    }

    /** Biome yang bisa dicari lewat menu. */
    public enum Biome {
        ICE("Ice Land"), DESERT("Sand Desert"), CURSED("Cursed Land"), SEA("Open Sea"), CASTLE("Royal Castle"), ELECTRO("Electro Island");
        public final String label;
        Biome(String label) { this.label = label; }
    }

    /** Tempat penting di dunia luar (titik pijak player, nanti digeser otomatis ke tempat kosong terdekat). */
    public List<Spot> landmarks() {
        int ts = gp.tileSize;
        List<Spot> l = new ArrayList<>();
        l.add(new Spot("Spawn point (start / respawn)", ts * 13, ts * 20));

        HouseManager hm = gp.houseManager;
        for (int i = 0; i < hm.devHouseCount(); i++) {
            int[] ex = hm.devHouseExit(i);
            l.add(new Spot(hm.devHouseId(i) + " (door)", ex[0], ex[1]));
        }

        l.add(new Spot("Storage Chest", World.StorageChest.WORLD_X, World.StorageChest.WORLD_Y + 80));
        l.add(new Spot("Bounty Board", World.BountyBoard.WORLD_X, World.BountyBoard.WORLD_Y + World.BountyBoard.DRAW_H + 10));
        l.add(new Spot("Race Altar", World.RaceAltar.WORLD_X, World.RaceAltar.WORLD_Y + World.RaceAltar.DRAW_H + 10));
        if (gp.potionMerchant != null) l.add(new Spot("Potion Merchant", gp.potionMerchant.x, gp.potionMerchant.y + 70));
        if (gp.armorMerchant != null) l.add(new Spot("Armor Merchant", gp.armorMerchant.x, gp.armorMerchant.y + 70));
        if (gp.heroKeeper != null) l.add(new Spot("Seraphine (Gacha Pahlawan)", gp.heroKeeper.x, gp.heroKeeper.y + 70));
        if (gp.swordTaoist != null) l.add(new Spot("Sword Taoist", gp.swordTaoist.x, gp.swordTaoist.y + 70));
        if (gp.elf != null) l.add(new Spot("Lyra the Elf", gp.elf.x, gp.elf.y + 70));
        if (gp.knifeThrower != null) l.add(new Spot("Vex the Knife Thrower", gp.knifeThrower.x, gp.knifeThrower.y + 70));
        l.add(new Spot("Water Portal pool", World.WaterPortal.OUT_X - 24, World.WaterPortal.OUT_Y + 150 - 45));

        DomainManager dm = gp.domainManager;
        for (String id : dm.devDomainIds()) {
            Rectangle t = dm.devTriggerRect(id);
            if (t == null) continue;
            l.add(new Spot(id + " entrance", t.x + t.width / 2 - 24, t.y + t.height - 8));
        }
        return l;
    }

    /** Teleport ke koordinat piksel dunia. Kalau lagi di rumah / domain, otomatis keluar dulu. */
    public String teleportOutside(int x, int y, String label, boolean allowWater) {
        enabled = true;
        Place before = here();
        leaveCurrent();

        gp.player.x = x;
        gp.player.y = y;
        gp.tileM.chunks.update();                 // muat peta di sekitar tujuan SEKARANG supaya cek tabrakan di bawah akurat

        // noclip nyala = langsung ke titik persis (boleh di dalam tembok); kalau tidak, cari tempat kosong terdekat
        int[] spot = gp.player.debugNoClip ? new int[] { x, y } : findFreeSpot(x, y, allowWater);
        if (spot == null) {
            restore(before);                       // gagal: balik ke tempat semula, jangan sampai nyangkut di tembok
            gp.tileM.chunks.update();
            return "No free spot near " + label + "  (noclip F6 = force)";
        }
        gp.player.x = spot[0];
        gp.player.y = spot[1];
        gp.tileM.chunks.update();
        arrived(before);
        return "Teleport: " + label + " (" + spot[0] + ", " + spot[1] + ")";
    }

    /** Teleport ke tile (kolom, baris). */
    public String teleportToTile(int col, int row) {
        int ts = gp.tileSize;
        return teleportOutside(col * ts, row * ts, "tile " + col + "," + row, true);
    }

    /** Teleport ke titik (pusat badan player) di state yang sedang aktif (dunia luar / rumah / domain). */
    private String teleportToPoint(int wx, int wy, String label) {
        int px = wx - 24, py = wy - 32;
        if (gp.gameState == GamePanel.GameState.OUTSIDE || gp.gameState == GamePanel.GameState.DIALOG) {
            return teleportOutside(px, py, label, true);
        }
        // di dalam rumah / domain: pindah langsung, tapi jangan masuk tembok (pakai noclip kalau memang mau)
        if (gp.colision.isBlockedByWorld(gp.player.solidArea, px, py) && !gp.player.debugNoClip) {
            return "Blocked: that spot is inside a wall (noclip: F6)";
        }
        Place before = here();
        gp.player.x = px;
        gp.player.y = py;
        arrived(before);
        return "Teleport: " + label + " (" + px + ", " + py + ")";
    }

    /** Teleport ke biome terdekat dari posisi sekarang. */
    public String teleportToBiome(Biome b) {
        int[] tile = findBiomeTile(b);
        if (tile == null) return "Biome not found: " + b.label;
        int ts = gp.tileSize;
        return teleportOutside(tile[0] * ts, tile[1] * ts, b.label, b == Biome.SEA);
    }

    /** Masuk interior rumah ke-i (tanpa fade). */
    public String enterHouse(int index) {
        HouseManager hm = gp.houseManager;
        if (index < 0 || index >= hm.devHouseCount()) return "House not found";
        enabled = true;
        Place before = here();
        leaveCurrent();
        hm.devEnter(index);
        arrived(before);
        return "Entered: " + hm.devHouseId(index);
    }

    /** Masuk domain (Tomb / GolemHide / WaterDomain) tanpa fade. */
    public String enterDomain(String id) {
        enabled = true;
        Place before = here();
        if (gp.gameState == GamePanel.GameState.INSIDE) gp.houseManager.devLeaveNow();
        if (gp.waterPortal != null) gp.waterPortal.reset();
        if (gp.rowboat != null) gp.rowboat.devForceDismount();
        if (!gp.domainManager.devEnterDomain(id)) return "Domain not found: " + id;
        arrived(before);
        return "Entered domain: " + id;
    }

    /** Masuk ruangan di dalam domain (mis. Tomb -> BossSkeletonRoom). */
    public String enterRoom(String domainId, String roomId) {
        enabled = true;
        Place before = here();
        if (gp.gameState == GamePanel.GameState.INSIDE) gp.houseManager.devLeaveNow();
        if (gp.waterPortal != null) gp.waterPortal.reset();
        if (gp.rowboat != null) gp.rowboat.devForceDismount();
        if (!gp.domainManager.devEnterRoom(domainId, roomId)) return "Room not found: " + roomId;
        arrived(before);
        return "Entered room: " + roomId;
    }

    /** Bangunkan Skeleton King sekarang juga (masuk boss room dulu kalau belum di sana), tanpa Skeleton Key / countdown. */
    public String spawnBoss() {
        enabled = true;
        DomainManager dm = gp.domainManager;
        if (dm.devActiveRoomId() == null) {
            String r = enterRoom("Tomb", "BossSkeletonRoom");
            if (!r.startsWith("Entered")) return r;
        }
        dm.devSpawnBoss();
        return "Skeleton King awakened";
    }

    /** Balik ke tempat sebelum teleport terakhir; dipanggil lagi = bolak-balik. */
    public String goBack() {
        if (back == null) return "No previous place yet";
        Place target = back;
        Place now = here();
        restore(target);
        back = now;
        return "Back to previous place";
    }

    // ── tempat (buat "back") ──

    private static final class Place {
        final GamePanel.GameState state;
        final String domain;
        final String room;
        final int house;
        final int x, y;
        Place(GamePanel.GameState state, String domain, String room, int house, int x, int y) {
            this.state = state; this.domain = domain; this.room = room; this.house = house; this.x = x; this.y = y;
        }
    }

    private Place here() {
        GamePanel.GameState st = gp.gameState == GamePanel.GameState.DIALOG ? GamePanel.GameState.OUTSIDE : gp.gameState;
        String domain = null, room = null;
        int house = -1;
        if (st == GamePanel.GameState.DOMAIN) {
            domain = gp.domainManager.getActiveDomainId();
            room = gp.domainManager.devActiveRoomId();
        } else if (st == GamePanel.GameState.INSIDE) {
            house = gp.houseManager.devCurrentHouse();
        }
        return new Place(st, domain, room, house, gp.player.x, gp.player.y);
    }

    private void restore(Place p) {
        leaveCurrent();
        switch (p.state) {
            case DOMAIN:
                if (p.domain != null) {
                    if (p.room != null) gp.domainManager.devEnterRoom(p.domain, p.room);
                    else gp.domainManager.devEnterDomain(p.domain);
                    gp.player.x = p.x;
                    gp.player.y = p.y;
                }
                break;
            case INSIDE:
                if (p.house >= 0) {
                    gp.houseManager.devEnter(p.house);
                    gp.player.x = p.x;
                    gp.player.y = p.y;
                }
                break;
            default:
                gp.player.x = p.x;
                gp.player.y = p.y;
                gp.tileM.chunks.update();
                break;
        }
        gp.player.collisionOn = false;
    }

    /** Keluar dari rumah / domain / perahu / animasi portal TANPA fade, supaya teleport selalu mulus. */
    private void leaveCurrent() {
        if (gp.waterPortal != null) gp.waterPortal.reset();
        if (gp.rowboat != null) gp.rowboat.devForceDismount();
        if (gp.gameState == GamePanel.GameState.DOMAIN) gp.domainManager.devLeaveNow();
        else if (gp.gameState == GamePanel.GameState.INSIDE) gp.houseManager.devLeaveNow();
        gp.gameState = GamePanel.GameState.OUTSIDE;
    }

    private void arrived(Place before) {
        if (before != null && (before.state != gp.gameState || before.x != gp.player.x || before.y != gp.player.y)) back = before;
        gp.player.collisionOn = false;
        // dialog / panel inspect NPC yang lagi terbuka ditutup, soalnya NPC-nya sekarang jauh
        gp.dialogOn = false;
        gp.inspectOn = false;
        if (gp.currentNPC != null) gp.currentNPC = null;
    }

    // ── cari tempat kosong ──

    private boolean inWorld(int x, int y) {
        int ts = gp.tileSize;
        return x >= 0 && y >= 0 && x < WorldGen.WORLD_COLS * ts - ts && y < WorldGen.WORLD_ROWS * ts - ts;
    }

    /** Titik pijak player (di tile air = true). Aturannya sama dengan Swimming.overWater(). */
    private boolean isWaterAtFeet(int px, int py) {
        int ts = gp.tileSize;
        int wx = px + ts / 2, wy = py + 44;
        int col = Math.floorDiv(wx, ts), row = Math.floorDiv(wy, ts);
        if (col < 0 || row < 0 || col >= gp.maxWorldCol || row >= gp.maxWorldRow) return false;
        int tile = gp.tileM.gen.baseTile(col, row);
        return bahan.WaterCollision.isWaterAt(tile, (wx - col * ts) / (float) ts, (wy - row * ts) / (float) ts);
    }

    private boolean isClear(int x, int y, boolean allowWater) {
        if (!inWorld(x, y)) return false;
        if (allowWater) return !gp.colision.isBlockedByWorld(gp.player, x, y);          // air boleh (player bisa berenang)
        return !gp.colision.isBlockedByWorld(gp.player.solidArea, x, y) && !isWaterAtFeet(x, y);   // darat saja
    }

    /** Cari titik kosong terdekat dari (wx, wy): cincin persegi makin lebar, langkah setengah tile. Null kalau tidak ada. */
    private int[] findFreeSpot(int wx, int wy, boolean allowWater) {
        if (isClear(wx, wy, allowWater)) return new int[] { wx, wy };
        int step = gp.tileSize / 2;
        for (int ring = 1; ring <= 30; ring++) {
            int r = ring * step;
            for (int dx = -r; dx <= r; dx += step) {
                if (isClear(wx + dx, wy - r, allowWater)) return new int[] { wx + dx, wy - r };
                if (isClear(wx + dx, wy + r, allowWater)) return new int[] { wx + dx, wy + r };
            }
            for (int dy = -r + step; dy <= r - step; dy += step) {
                if (isClear(wx - r, wy + dy, allowWater)) return new int[] { wx - r, wy + dy };
                if (isClear(wx + r, wy + dy, allowWater)) return new int[] { wx + r, wy + dy };
            }
        }
        return null;
    }

    /** Tile (kolom, baris) di dalam biome yang paling dekat dari player (atau dari spawn kalau lagi di rumah / domain). */
    private int[] findBiomeTile(Biome b) {
        WorldGen gen = gp.tileM.gen;
        if (gen == null) return null;
        int ts = gp.tileSize;
        int refC, refR;
        if (gp.inOutsideWorld()) {
            refC = Math.floorDiv(gp.player.x + 24, ts);
            refR = Math.floorDiv(gp.player.y + 32, ts);
        } else {
            refC = 13;
            refR = 20;
        }
        long bestD = Long.MAX_VALUE;
        int bc = -1, br = -1;
        final int step = 5;
        for (int r = 6; r < WorldGen.WORLD_ROWS - 6; r += step) {
            for (int c = 6; c < WorldGen.WORLD_COLS - 6; c += step) {
                if (!inBiome(gen, b, c, r)) continue;
                long dc = c - refC, dr = r - refR;
                long d = dc * dc + dr * dr;
                if (d < bestD) { bestD = d; bc = c; br = r; }
            }
        }
        return bc < 0 ? null : new int[] { bc, br };
    }

    private static boolean inBiome(WorldGen gen, Biome b, int c, int r) {
        float x = c + 0.5f, y = r + 0.5f;
        switch (b) {
            case ICE:    return gen.isLand(c, r) && gen.ice(x, y) >= 0.8f;
            case DESERT: return gen.isLand(c, r) && gen.desert(x, y) >= 0.8f;
            case CASTLE: return Math.abs(c - 700) <= 2 && Math.abs(r - 222) <= 2;   // jalan di depan jembatan istana
            case ELECTRO: return WorldGen.isElectro(c, r) && gen.isLand(c, r);
            case CURSED: return gen.isLand(c, r) && !gen.isVoid(c, r) && gen.curse(x, y) >= 0.8f;
            case SEA:
                for (int dy = -4; dy <= 4; dy += 2)
                    for (int dx = -4; dx <= 4; dx += 2)
                        if (gen.isLand(c + dx, r + dy)) return false;
                return true;
            default:     return false;
        }
    }

    // =====================================================================================
    //  AKSI PLAYER
    // =====================================================================================

    public String healFull() {
        Entitas.player p = gp.player;
        p.life = p.maxLife;
        p.stamina = p.maxStamina;
        return "HP & stamina restored";
    }

    /** Hidupkan lagi di tempat mati (tanpa pindah ke spawn). */
    public String reviveHere() {
        Entitas.player p = gp.player;
        if (!p.isDead) return healFull();
        int x = p.x, y = p.y;
        p.onDeath();                       // reset status mati + HP penuh (sekaligus melempar ke spawn)
        p.x = x;
        p.y = y;
        if (gp.deathScreenUI != null) gp.deathScreenUI.visible = false;
        return "Revived on the spot";
    }

    public String levelUp(int levels) {
        Entitas.player p = gp.player;
        for (int i = 0; i < levels; i++) {
            p.exp = p.nextLevelExp;
            p.checkLevelUp();
        }
        return "Level " + p.level + "  (attribute points: " + p.attributePoints + ")";
    }

    public String addAttributePoints(int n) {
        gp.player.attributePoints += n;
        return "Attribute points: " + gp.player.attributePoints;
    }

    /** Ganti ras tanpa bayar Coin di altar. mode: HUMAN / SKELETON / GOLEMITE / GOLEMITE_EVOLVED / WEREWOLF. */
    public String setRace(String mode) {
        Entitas.player p = gp.player;
        switch (mode) {
            case "SKELETON":          p.loadRaceState("SKELETON", false, false, 0, false); break;
            case "GOLEMITE":          p.loadRaceState("GOLEMITE", false, false, 0, false); break;
            case "GOLEMITE_EVOLVED":  p.loadRaceState("GOLEMITE", false, false, 5, true); break;
            case "WEREWOLF":          p.loadRaceState("WEREWOLF", false, false, 0, false); break;
            default:                  p.loadRaceState("HUMAN", false, false, 0, false); break;
        }
        return "Race: " + p.getRaceDisplayName() + "  (R = transform)";
    }

    public String giveItem(Item item, int amount) {
        if (item == null) return "Item not available";
        ItemManager.get().add(item, amount);
        return "+" + amount + " " + item.name;
    }

    public String givePotion(PotionType type, int amount) {
        return giveItem(ItemManager.get().getPotion(type), amount);
    }

    public String giveAllPotions(int amount) {
        for (PotionType t : PotionType.values()) ItemManager.get().add(ItemManager.get().getPotion(t), amount);
        return "+" + amount + " of every potion";
    }

    // =====================================================================================
    //  AKSI DUNIA
    // =====================================================================================

    public String setTime(int hour) {
        World.WorldSystem w = gp.world;
        w.hour = Math.floorMod(hour, 24);
        w.minute = 0;
        gp.darknessAlpha = w.getTargetDarkness();   // gelap / terang langsung, tanpa menunggu transisi pelan
        return "Time set to " + String.format("%02d:00", w.hour);
    }

    public String addHours(int hours) {
        return setTime(gp.world.hour + hours);
    }

    public boolean isTimeFrozen() { return gp.world.timeFrozen; }

    public void toggleTimeFrozen() { gp.world.timeFrozen = !gp.world.timeFrozen; enabled = true; }

    public boolean isRaining() { return gp.world.isRaining; }

    public void toggleRain() { gp.world.isRaining = !gp.world.isRaining; }

    public boolean isWeatherFrozen() { return gp.world.weatherFrozen; }

    public void toggleWeatherFrozen() { gp.world.weatherFrozen = !gp.world.weatherFrozen; enabled = true; }

    /** Musuh yang lagi ada di tempat player sekarang (dunia luar: monsters[]; domain: isi domain). */
    private List<Entity> liveEnemies() {
        List<Entity> out = new ArrayList<>();
        if (gp.gameState == GamePanel.GameState.OUTSIDE || gp.gameState == GamePanel.GameState.DIALOG) {
            for (Entity m : gp.monsters) if (isLiveEnemy(m)) out.add(m);
        } else if (gp.gameState == GamePanel.GameState.DOMAIN) {
            DomainManager dm = gp.domainManager;
            for (Entity m : dm.getSkeletons()) if (isLiveEnemy(m)) out.add(m);
            for (Entity m : dm.getRoomSkeletons()) if (isLiveEnemy(m)) out.add(m);
            for (Entity m : dm.getGolemites()) if (isLiveEnemy(m)) out.add(m);
            for (Entity m : dm.getGolems()) if (isLiveEnemy(m)) out.add(m);
            for (Entity m : dm.getDrownedSoldiers()) if (isLiveEnemy(m)) out.add(m);
            Entity boss = dm.getBossSkeleton();
            if (isLiveEnemy(boss)) out.add(boss);
        }
        return out;
    }

    /** Tiap kelas musuh menandai "sudah mati" dengan caranya sendiri (isDead tidak selalu dipakai), jadi dicek per tipe. */
    private static boolean isLiveEnemy(Entity m) {
        if (m == null || m.isDead || m instanceof Entitas.Dummy) return false;
        if (m instanceof Entitas.Golem)          return ((Entitas.Golem) m).isAlive();
        if (m instanceof Entitas.Golemite)       return ((Entitas.Golemite) m).isAlive();
        if (m instanceof Entitas.Wolf)           return ((Entitas.Wolf) m).isAlive();
        if (m instanceof Entitas.Werewolf)       return ((Entitas.Werewolf) m).isAlive();
        if (m instanceof Entitas.Wizard)         return ((Entitas.Wizard) m).isAlive();
        if (m instanceof Entitas.DrownedSoldier) return ((Entitas.DrownedSoldier) m).isAlive();
        if (m instanceof Entitas.Skeleton)       return ((Entitas.Skeleton) m).alive;
        if (m instanceof Entitas.SkeletonKing)   return ((Entitas.SkeletonKing) m).alive;
        return true;
    }

    /** Bunuh semua musuh di tempat ini lewat jalur damage biasa (animasi mati, drop, EXP, koin tetap jalan). */
    public String killAllEnemies() {
        List<Entity> list = liveEnemies();
        for (Entity m : list) m.takeDamage(1_000_000);
        return "Killed " + list.size() + " enemies";
    }

    /** Kumpulkan semua musuh hidup di sekitar player (cincin radius ~4 tile), buat ngetes kerumunan. */
    /** Taruh boneka latihan 2 tile di depan player (atau sisi lain kalau kehalang). */
    public String summonDummy() {
        if (gp.gameState != GamePanel.GameState.OUTSIDE) return "Dummy only works outside";
        int slot = 0;
        while (slot < gp.monsters.length && gp.monsters[slot] != null) slot++;
        if (slot == gp.monsters.length) return "No free slot";
        Entitas.player p = gp.player;
        String f = p.direction == null ? "down" : p.direction.replace("2", "");
        int first = f.startsWith("up") ? 0 : f.startsWith("down") ? 1 : f.startsWith("left") ? 2 : 3;
        int[][] around = { { 0, -1 }, { 0, 1 }, { -1, 0 }, { 1, 0 } };
        java.awt.Rectangle box = new java.awt.Rectangle(8, 16, 32, 32);
        for (int i = 0; i < 4; i++) {
            int[] a = around[(first + i) % 4];
            int x = p.x + a[0] * gp.tileSize * 2, y = p.y + a[1] * gp.tileSize * 2;
            if (gp.colision.isBlockedByWorld(box, x, y)) continue;
            gp.monsters[slot] = new Entitas.Dummy(gp, x, y);
            return "Dummy summoned";
        }
        return "No room around you";
    }

    public String removeDummies() {
        int n = 0;
        for (int i = 0; i < gp.monsters.length; i++) {
            if (!(gp.monsters[i] instanceof Entitas.Dummy)) continue;
            gp.monsters[i].isDead = true;      // hero yang lagi mengincar langsung lepas
            gp.monsters[i] = null;
            n++;
        }
        return "Removed " + n + " dummy";
    }

    public String gatherEnemies() {
        List<Entity> list = liveEnemies();
        if (list.isEmpty()) return "No enemies here";
        Entitas.player p = gp.player;
        int radius = gp.tileSize * 4;
        int moved = 0;
        for (int i = 0; i < list.size(); i++) {
            Entity m = list.get(i);
            double a = (Math.PI * 2 * i) / list.size();
            int nx = p.x + (int) Math.round(Math.cos(a) * radius);
            int ny = p.y + (int) Math.round(Math.sin(a) * radius);
            if (gp.colision.isBlockedByWorld(m.solidArea, nx, ny)) continue;
            m.x = nx;
            m.y = ny;
            moved++;
        }
        return "Gathered " + moved + "/" + list.size() + " enemies around you";
    }

    public String clearDrops() {
        int n = gp.drops.size();
        gp.drops.clear();
        return "Cleared " + n + " drops";
    }

    // =====================================================================================
    //  HUD (digambar di atas semua UI)
    // =====================================================================================

    public void drawHud(Graphics2D g2) {
        if (!AVAILABLE) return;
        // FPS dihitung dari frame yang benar-benar digambar
        fpsFrames++;
        long now = System.nanoTime();
        if (now - fpsWindowStart >= 1_000_000_000L) {
            fps = fpsFrames;
            fpsFrames = 0;
            fpsWindowStart = now;
        }
        if (!enabled || gp.player == null) {
            drawToast(g2);
            return;
        }

        Object aa = g2.getRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        drawStatusChips(g2);
        if (showInfo) drawInfoPanel(g2);
        drawToast(g2);
        if (aa != null) g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, aa);
    }

    private void drawStatusChips(Graphics2D g2) {
        List<String> chips = new ArrayList<>();
        chips.add("DEV");
        if (god) chips.add("GOD");
        if (gp.player.debugNoClip) chips.add("NOCLIP");
        if (infStamina) chips.add("INF STA");
        if (speedIdx != 0) chips.add("SPD " + speedLabel());
        if (damageIdx != 0) chips.add("DMG " + damageLabel());
        if (gp.world != null && gp.world.timeFrozen) chips.add("TIME FROZEN");
        if (gp.world != null && gp.world.weatherFrozen) chips.add("WEATHER FROZEN");

        g2.setFont(new Font("Monospaced", Font.BOLD, 11));
        FontMetrics fm = g2.getFontMetrics();
        int total = -4;
        for (String c : chips) total += fm.stringWidth(c) + 14;
        int x = (gp.screenWidth - total) / 2;
        int y = 6;
        for (int i = 0; i < chips.size(); i++) {
            String c = chips.get(i);
            int w = fm.stringWidth(c) + 10;
            g2.setColor(i == 0 ? new Color(20, 110, 80, 225) : new Color(40, 30, 20, 215));
            g2.fillRoundRect(x, y, w, 17, 8, 8);
            g2.setColor(i == 0 ? ACCENT : WARN);
            g2.drawRoundRect(x, y, w, 17, 8, 8);
            g2.setColor(i == 0 ? Color.WHITE : new Color(255, 232, 190));
            g2.drawString(c, x + 5, y + 12);
            x += w + 4;
        }
    }

    private void drawInfoPanel(Graphics2D g2) {
        Entitas.player p = gp.player;
        int ts = gp.tileSize;
        List<String> lines = new ArrayList<>();

        String state = gp.gameState == GamePanel.GameState.DIALOG ? "OUTSIDE" : gp.gameState.name();
        if (gp.gameState == GamePanel.GameState.DOMAIN) {
            String id = gp.domainManager.getActiveDomainId();
            String room = gp.domainManager.devActiveRoomId();
            state += " " + id + (room != null ? " > " + room : "");
        } else if (gp.gameState == GamePanel.GameState.INSIDE) {
            int h = gp.houseManager.devCurrentHouse();
            if (h >= 0) state += " " + gp.houseManager.devHouseId(h);
        }
        lines.add(state + "   " + fps + " FPS");

        int feetX = p.x + 24, feetY = p.y + 44;
        lines.add("pos " + p.x + ", " + p.y + "   tile " + Math.floorDiv(feetX, ts) + ", " + Math.floorDiv(feetY, ts));

        if (gp.gameState == GamePanel.GameState.OUTSIDE || gp.gameState == GamePanel.GameState.DIALOG) {
            int col = Math.floorDiv(feetX, ts), row = Math.floorDiv(feetY, ts);
            lines.add("chunk " + Math.floorDiv(col, bahan.ChunkManager.CH) + ", " + Math.floorDiv(row, bahan.ChunkManager.CH)
                    + "   area " + gp.areaBanner.outdoorArea());
            WorldGen gen = gp.tileM.gen;
            if (gen != null) {
                float tx = feetX / (float) ts, ty = feetY / (float) ts;
                lines.add(String.format("ice %.2f  desert %.2f  curse %.2f", gen.ice(tx, ty), gen.desert(tx, ty), gen.curse(tx, ty)));
            }
        }

        lines.add("HP " + p.life + "/" + p.maxLife + "  STA " + p.stamina + "/" + p.maxStamina + "  LV " + p.level);
        lines.add("race " + p.getRaceDisplayName() + "  speed " + String.format("%.1f", p.speed));
        lines.add("enemies " + liveEnemies().size() + "  drops " + gp.drops.size() + "  zoom " + Math.round(gp.renderZoom() * 100) + "%");

        g2.setFont(new Font("Monospaced", Font.PLAIN, 11));
        FontMetrics fm = g2.getFontMetrics();
        int w = 0;
        for (String s : lines) w = Math.max(w, fm.stringWidth(s));
        w += 14;
        int lh = 14;
        int h = lines.size() * lh + 10;
        int x = 8;
        int y = gp.screenHeight - h - 8;

        g2.setColor(new Color(10, 16, 14, 190));
        g2.fillRoundRect(x, y, w, h, 8, 8);
        g2.setColor(new Color(110, 255, 190, 140));
        g2.drawRoundRect(x, y, w, h, 8, 8);
        g2.setColor(new Color(214, 255, 238));
        for (int i = 0; i < lines.size(); i++) g2.drawString(lines.get(i), x + 7, y + 6 + (i + 1) * lh - 3);
    }

    private void drawToast(Graphics2D g2) {
        if (System.currentTimeMillis() >= toastUntil || toastText.isEmpty()) return;
        g2.setFont(new Font("Monospaced", Font.BOLD, 13));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(toastText) + 24;
        int x = (gp.screenWidth - w) / 2;
        int y = gp.screenHeight - UI.Hotbar.RESERVED_HEIGHT - 52;
        g2.setColor(new Color(10, 16, 14, 225));
        g2.fillRoundRect(x, y, w, 24, 10, 10);
        g2.setColor(ACCENT);
        g2.drawRoundRect(x, y, w, 24, 10, 10);
        g2.setColor(Color.WHITE);
        g2.drawString(toastText, x + 12, y + 17);
    }

    // =====================================================================================
    //  OVERLAY DUNIA (digambar di dalam transform zoom, lihat GamePanel.drawDevWorld)
    // =====================================================================================

    public boolean needsWorldPass() {
        return AVAILABLE && enabled && gp.player != null && (showHitboxes || showGrid || showTriggers);
    }

    public void drawWorld(Graphics2D g2) {
        Object aa = g2.getRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING);
        Stroke oldStroke = g2.getStroke();
        g2.setStroke(new BasicStroke(1f));
        if (showGrid) drawGrid(g2);
        if (showTriggers) drawTriggers(g2);
        if (showHitboxes) drawHitboxes(g2);
        g2.setStroke(oldStroke);
        if (aa != null) g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, aa);
    }

    private int sx(int worldX) { return worldX - gp.player.x + gp.player.screenX; }
    private int sy(int worldY) { return worldY - gp.player.y + gp.player.screenY; }

    private void drawGrid(Graphics2D g2) {
        int ts = gp.tileSize;
        int offX = gp.player.x - gp.player.screenX, offY = gp.player.y - gp.player.screenY;
        int c0 = Math.floorDiv(offX + gp.viewMinX(), ts), c1 = Math.floorDiv(offX + gp.viewMaxX(), ts) + 1;
        int r0 = Math.floorDiv(offY + gp.viewMinY(), ts), r1 = Math.floorDiv(offY + gp.viewMaxY(), ts) + 1;
        int sx0 = sx(c0 * ts), sx1 = sx(c1 * ts), sy0 = sy(r0 * ts), sy1 = sy(r1 * ts);

        for (int c = c0; c <= c1; c++) {
            g2.setColor(c % 4 == 0 ? new Color(255, 255, 255, 70) : new Color(255, 255, 255, 26));
            int x = sx(c * ts);
            g2.drawLine(x, sy0, x, sy1);
        }
        for (int r = r0; r <= r1; r++) {
            g2.setColor(r % 4 == 0 ? new Color(255, 255, 255, 70) : new Color(255, 255, 255, 26));
            int y = sy(r * ts);
            g2.drawLine(sx0, y, sx1, y);
        }
        g2.setFont(new Font("Monospaced", Font.PLAIN, 9));
        g2.setColor(new Color(255, 245, 160, 190));
        for (int r = r0; r <= r1; r++) {
            if (r % 4 != 0) continue;
            for (int c = c0; c <= c1; c++) {
                if (c % 4 != 0) continue;
                g2.drawString(c + "," + r, sx(c * ts) + 2, sy(r * ts) + 10);
            }
        }
    }

    private void drawBox(Graphics2D g2, Rectangle worldRect, Color color, String label) {
        int x = sx(worldRect.x), y = sy(worldRect.y);
        if (x + worldRect.width < gp.viewMinX() || x > gp.viewMaxX() || y + worldRect.height < gp.viewMinY() || y > gp.viewMaxY()) return;
        g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 45));
        g2.fillRect(x, y, worldRect.width, worldRect.height);
        g2.setColor(color);
        g2.drawRect(x, y, worldRect.width, worldRect.height);
        if (label != null) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            g2.drawString(label, x + 2, y - 3);
        }
    }

    private static Rectangle hitbox(Entity e) {
        return new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
    }

    private void drawHitboxes(Graphics2D g2) {
        Entitas.player p = gp.player;
        drawBox(g2, hitbox(p), new Color(80, 255, 120), "player");
        drawBox(g2, p.getInteractArea(), new Color(80, 220, 255), null);
        drawBox(g2, p.getAttackArea(), new Color(255, 230, 70), null);

        for (Entity m : liveEnemies()) {
            drawBox(g2, hitbox(m), new Color(255, 80, 80),
                    m.getClass().getSimpleName() + " " + m.life + "/" + m.maxLife);
        }
        if (gp.inOutsideWorld()) {
            for (Entity n : gp.npc) {
                if (n != null) drawBox(g2, hitbox(n), new Color(110, 150, 255), n.name == null || n.name.isEmpty() ? n.getClass().getSimpleName() : n.name);
            }
            if (gp.guardians != null) {
                for (Entitas.Guardian g : gp.guardians) {
                    if (g != null && !g.isDead) drawBox(g2, g.getBodyBox(), new Color(255, 150, 60), "guardian");
                }
            }
        }
        if (gp.gameState == GamePanel.GameState.DOMAIN && gp.domainManager.darkMerchant != null) {
            Entity dm = gp.domainManager.darkMerchant;
            drawBox(g2, hitbox(dm), new Color(110, 150, 255), "merchant");
        }
        if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
            for (Entity m : gp.deathTotemManager.getMinions()) {
                if (m != null && m.alive) drawBox(g2, hitbox(m), new Color(190, 120, 255), "minion");
            }
        }
    }

    private void drawTriggers(Graphics2D g2) {
        Color c = new Color(255, 90, 230);
        for (Object[] t : gp.houseManager.devTriggers()) drawBox(g2, (Rectangle) t[1], c, (String) t[0]);
        for (Object[] t : gp.domainManager.devTriggers()) drawBox(g2, (Rectangle) t[1], c, (String) t[0]);
        if (gp.gameState == GamePanel.GameState.OUTSIDE) {
            int ts = gp.tileSize;
            drawBox(g2, new Rectangle(World.StorageChest.WORLD_X, World.StorageChest.WORLD_Y, ts, ts), c, "chest");
            drawBox(g2, new Rectangle(World.BountyBoard.WORLD_X, World.BountyBoard.WORLD_Y, World.BountyBoard.DRAW_W, World.BountyBoard.DRAW_H), c, "bounty");
            drawBox(g2, new Rectangle(World.RaceAltar.WORLD_X, World.RaceAltar.WORLD_Y, World.RaceAltar.DRAW_W, World.RaceAltar.DRAW_H), c, "altar");
        }
    }
}
