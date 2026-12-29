package UI;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import Item.ItemManager;
import Item.PotionType;
import Main.DevMode;
import Main.GamePanel;

/**
 * Menu Developer (tombol F9 atau `). Daftar bertingkat: Teleport, Player, Items, World, Debug overlays.
 * Selama menu terbuka dunia dijeda (lihat GamePanel.update), semua tombol cuma buat menu.
 *
 *  - W / S / panah atas-bawah / scroll  = pindah baris
 *  - Enter / Spasi / D / panah kanan    = pilih (buka submenu, nyalakan toggle, jalankan aksi)
 *  - A / panah kiri                     = kurangi nilai (speed, damage) atau kembali
 *  - Esc / Backspace / klik kanan       = kembali satu tingkat (di tingkat paling atas = tutup menu)
 *  - F9 / `                             = tutup menu
 *  - F7                                 = langsung balik ke tempat sebelum teleport terakhir
 * Logika semua aksi ada di Main/DevMode.java; file ini cuma tampilan + navigasi.
 */
public class DevMenu {

    public boolean visible = false;

    private final GamePanel gp;
    private final DevMode dev;

    // ── tampilan ──
    private static final int PANEL_X = 10, PANEL_Y = 30, PANEL_W = 346;
    private static final int HEADER_H = 46, FOOTER_H = 52, ROW_H = 21;

    private static final Color BODY   = new Color(12, 20, 18, 242);
    private static final Color BORDER = new Color(110, 255, 190);
    private static final Color TEXT   = new Color(222, 245, 236);
    private static final Color MUTED  = new Color(140, 170, 158);
    private static final Color HEADER = new Color(255, 214, 112);
    private static final Color HOVER  = new Color(34, 78, 64);
    private static final Color ON     = new Color(120, 255, 150);

    private final Font fTitle = new Font("Monospaced", Font.BOLD, 15);
    private final Font fRow   = new Font("Monospaced", Font.BOLD, 12);
    private final Font fSmall = new Font("Monospaced", Font.PLAIN, 10);

    // ── model menu ──

    private static final class Node {
        final String label;
        String hint = "";
        boolean header = false;
        Supplier<List<Node>> children;        // submenu
        Supplier<String> action;              // aksi: balikin pesan buat ditampilkan (boleh null)
        boolean closeAfter = true;            // tutup menu setelah aksi
        BooleanSupplier toggle;               // != null: baris toggle (action-nya yang membalik nilai)
        Supplier<String> value;               // != null: baris cycle (nilai di kanan)
        IntConsumer step;                     // cycle: -1 / +1
        Function<String, String> onInput;     // != null: baris input teks
        String prompt = "";

        Node(String label) { this.label = label; }

        Node hint(String h) { this.hint = h; return this; }

        static Node header(String t) {
            Node n = new Node(t);
            n.header = true;
            return n;
        }

        static Node menu(String label, Supplier<List<Node>> children) {
            Node n = new Node(label);
            n.children = children;
            return n;
        }

        static Node act(String label, Supplier<String> action, boolean closeAfter) {
            Node n = new Node(label);
            n.action = action;
            n.closeAfter = closeAfter;
            return n;
        }

        static Node toggle(String label, BooleanSupplier state, Runnable flip) {
            Node n = new Node(label);
            n.toggle = state;
            n.action = () -> { flip.run(); return null; };
            n.closeAfter = false;
            return n;
        }

        static Node cycle(String label, Supplier<String> value, IntConsumer step) {
            Node n = new Node(label);
            n.value = value;
            n.step = step;
            return n;
        }

        static Node input(String label, String prompt, Function<String, String> onInput) {
            Node n = new Node(label);
            n.prompt = prompt;
            n.onInput = onInput;
            return n;
        }
    }

    private static final class Level {
        final String title;
        final List<Node> nodes;
        int sel = 0;
        int scroll = 0;
        Level(String title, List<Node> nodes) {
            this.title = title;
            this.nodes = nodes;
            while (sel < nodes.size() && nodes.get(sel).header) sel++;   // mulai di baris yang bisa dipilih
            if (sel >= nodes.size()) sel = 0;
        }
    }

    private final Deque<Level> stack = new ArrayDeque<>();   // peek() = tingkat yang sedang tampil

    // ── input teks ──
    private Node inputNode = null;
    private final StringBuilder inputText = new StringBuilder();
    private String inputError = "";

    private String lastMessage = "";

    public DevMenu(GamePanel gp, DevMode dev) {
        this.gp = gp;
        this.dev = dev;
    }

    // =====================================================================================
    //  BUKA / TUTUP
    // =====================================================================================

    public void toggle() {
        if (visible) close(); else open();
    }

    public void open() {
        if (!DevMode.AVAILABLE) return;
        if (!dev.enabled) {
            dev.enabled = true;
            dev.toast("Dev Mode ON  (F9 menu, F7 back, Ctrl+Click teleport)");
        }
        closeBlockingPanels();
        stack.clear();
        stack.push(new Level("DEV MENU", rootMenu()));
        inputNode = null;
        inputError = "";
        lastMessage = "";
        visible = true;
        resetHeldKeys();
    }

    public void close() {
        visible = false;
        inputNode = null;
        stack.clear();
        resetHeldKeys();
    }

    /** Panel modal (shop / peti / bounty) ikut ditutup supaya tidak numpuk dengan Dev Menu. */
    private void closeBlockingPanels() {
        if (gp.potionShop != null && gp.potionShop.visible) gp.potionShop.close();
        if (gp.armorShop != null && gp.armorShop.visible) gp.armorShop.close();
        if (gp.forge != null && gp.forge.visible) gp.forge.close();
        if (gp.heroGacha != null && gp.heroGacha.visible) gp.heroGacha.close();
        if (gp.chestUI != null && gp.chestUI.visible) gp.chestUI.close();
        if (gp.bountyUI != null && gp.bountyUI.visible) gp.bountyUI.close();
        if (gp.domainManager != null && gp.domainManager.darkMerchant != null
                && gp.domainManager.darkMerchant.isShopOpen()) {
            gp.domainManager.darkMerchant.closeShop();
        }
    }

    /** Tombol gerak yang kebetulan lagi ditahan waktu menu buka / tutup dilepas dulu, supaya player tidak jalan sendiri. */
    private void resetHeldKeys() {
        if (gp.KeyH == null) return;
        gp.KeyH.upPressed = gp.KeyH.downPressed = gp.KeyH.leftPressed = gp.KeyH.rightPressed = false;
        gp.KeyH.interactPressed = false;
        gp.KeyH.escPressed = false;
        gp.KeyH.enterPressed = false;
        gp.KeyH.spacePressed = false;
        gp.KeyH.shiftPressed = false;
    }

    private Level cur() { return stack.peek(); }

    private Node selected() {
        Level l = cur();
        if (l == null || l.nodes.isEmpty() || l.sel < 0 || l.sel >= l.nodes.size()) return null;
        return l.nodes.get(l.sel);
    }

    // =====================================================================================
    //  ISI MENU
    // =====================================================================================

    private List<Node> rootMenu() {
        List<Node> r = new ArrayList<>();
        r.add(Node.menu("Teleport", this::teleportMenu).hint("Ctrl+Click anywhere (screen or map [M]) = teleport. F7 = back."));
        r.add(Node.menu("Player", this::playerMenu).hint("God mode, speed, damage, heal, level, race."));
        r.add(Node.menu("Morph (play as mob)", this::morphMenu).hint("Look like any hero or monster. Bosses excluded."));
        r.add(Node.menu("Items", this::itemsMenu).hint("Coins, potions, gear, materials."));
        r.add(Node.menu("World", this::worldMenu).hint("Time of day, weather, enemies, boss."));
        r.add(Node.menu("Debug overlays", this::overlayMenu).hint("Hitboxes, tile grid, [E] trigger zones, info panel."));
        r.add(Node.header(""));
        r.add(Node.act("Turn Dev Mode OFF (reset all)", () -> { dev.disableAll(); return "Dev Mode OFF"; }, true)
                .hint("Resets god / noclip / speed / frozen time and hides the HUD."));
        return r;
    }

    // ── Morph ──

    private List<Node> morphMenu() {
        List<Node> l = new ArrayList<>();
        l.add(Node.act("Back to normal", () -> { gp.player.mobForm = null; return "Normal form"; }, true));
        l.add(Node.header("HEROES"));
        for (String n : Entitas.MobForm.HEROES) l.add(morphNode(n));
        l.add(Node.header("MONSTERS"));
        for (String n : Entitas.MobForm.MONSTERS) l.add(morphNode(n));
        return l;
    }

    private Node morphNode(String name) {
        return Node.act(name, () -> {
            gp.player.mobForm = new Entitas.MobForm(gp, name);
            return "Morph: " + name;
        }, true);
    }

    // ── Teleport ──

    private List<Node> teleportMenu() {
        List<Node> l = new ArrayList<>();
        l.add(Node.header("PLACES"));
        l.add(Node.menu("Landmarks", this::landmarkMenu).hint("Houses, chest, merchants, portal, dungeon entrances."));
        l.add(Node.menu("Biomes", this::biomeMenu).hint("Nearest ice / desert / cursed land / open sea."));
        l.add(Node.menu("Domains / dungeons (inside)", this::domainMenu).hint("Jump straight into Tomb, Boss Room, Golem Hide, Water Domain."));
        l.add(Node.menu("Houses (inside)", this::houseMenu).hint("Jump straight into a house interior."));
        l.add(Node.header("COORDINATES"));
        l.add(Node.input("Go to tile (col,row)...", "tile  col,row   e.g. 738,815", s -> {
            int[] v = parseNumbers(s, 2);
            return v == null ? "!Type two numbers: col,row" : dev.teleportToTile(v[0], v[1]);
        }));
        l.add(Node.input("Go to pixel (x,y)...", "pixel  x,y   e.g. 1100,910", s -> {
            int[] v = parseNumbers(s, 2);
            return v == null ? "!Type two numbers: x,y" : dev.teleportOutside(v[0], v[1], "pixel", true);
        }));
        l.add(Node.header("HISTORY"));
        l.add(Node.act("Back to previous place   [F7]", dev::goBack, true).hint("Press again to bounce between the two places."));
        return l;
    }

    private List<Node> landmarkMenu() {
        List<Node> l = new ArrayList<>();
        for (DevMode.Spot s : dev.landmarks()) {
            l.add(Node.act(s.label, () -> dev.teleportOutside(s.x, s.y, s.label, false), true));
        }
        return l;
    }

    private List<Node> biomeMenu() {
        List<Node> l = new ArrayList<>();
        for (DevMode.Biome b : DevMode.Biome.values()) {
            l.add(Node.act(b.label, () -> dev.teleportToBiome(b), true).hint("Nearest one from where you stand."));
        }
        return l;
    }

    private List<Node> domainMenu() {
        List<Node> l = new ArrayList<>();
        for (String id : gp.domainManager.devDomainIds()) {
            l.add(Node.act(id, () -> dev.enterDomain(id), true));
            for (String room : gp.domainManager.devRoomIds(id)) {
                l.add(Node.act(id + " > " + room, () -> dev.enterRoom(id, room), true));
            }
        }
        return l;
    }

    private List<Node> houseMenu() {
        List<Node> l = new ArrayList<>();
        for (int i = 0; i < gp.houseManager.devHouseCount(); i++) {
            final int idx = i;
            l.add(Node.act(gp.houseManager.devHouseId(i), () -> dev.enterHouse(idx), true));
        }
        return l;
    }

    // ── Player ──

    private List<Node> playerMenu() {
        List<Node> l = new ArrayList<>();
        l.add(Node.header("CHEATS"));
        l.add(Node.toggle("God mode", () -> dev.god, () -> dev.god = !dev.god).hint("No damage taken, HP always full."));
        l.add(Node.toggle("Infinite stamina", () -> dev.infStamina, () -> dev.infStamina = !dev.infStamina));
        l.add(Node.toggle("Noclip (walk through walls)  [F6]", () -> gp.player.debugNoClip, gp::toggleNoClip));
        l.add(Node.cycle("Move speed", dev::speedLabel, dev::cycleSpeed).hint("A / D or click to change."));
        l.add(Node.cycle("Attack damage", dev::damageLabel, dev::cycleDamage).hint("x100 = one-hit kill on almost everything."));
        l.add(Node.header("STATUS"));
        l.add(Node.act("Heal HP + stamina", () -> dev.healFull(), false));
        l.add(Node.act("Revive on the spot", () -> dev.reviveHere(), true).hint("Brings you back right where you died."));
        l.add(Node.act("Level +1", () -> dev.levelUp(1), false));
        l.add(Node.act("Level +5", () -> dev.levelUp(5), false));
        l.add(Node.act("+10 attribute points", () -> dev.addAttributePoints(10), false));
        l.add(Node.menu("Set race", this::raceMenu).hint("Free race change (no altar, no coins). R = transform."));
        return l;
    }

    private List<Node> raceMenu() {
        List<Node> l = new ArrayList<>();
        l.add(Node.act("Human", () -> dev.setRace("HUMAN"), true));
        l.add(Node.act("Skeleton", () -> dev.setRace("SKELETON"), true));
        l.add(Node.act("Golemite", () -> dev.setRace("GOLEMITE"), true));
        l.add(Node.act("Golemite (evolved)", () -> dev.setRace("GOLEMITE_EVOLVED"), true));
        l.add(Node.act("Werewolf", () -> dev.setRace("WEREWOLF"), true).hint("Transform only works at night (World > Midnight)."));
        return l;
    }

    // ── Items ──

    private List<Node> itemsMenu() {
        ItemManager im = ItemManager.get();
        List<Node> l = new ArrayList<>();
        l.add(Node.header("COINS"));
        l.add(Node.act("+100 Coin", () -> dev.giveItem(im.COIN, 100), false));
        l.add(Node.act("+1000 Coin", () -> dev.giveItem(im.COIN, 1000), false));
        l.add(Node.act("+10000 Coin", () -> dev.giveItem(im.COIN, 10000), false));
        l.add(Node.header("CATEGORIES"));
        l.add(Node.menu("Potions (x10)", this::potionMenu));
        l.add(Node.menu("Weapons, keys & armor", this::gearMenu));
        l.add(Node.menu("Materials (x99)", this::materialMenu));
        l.add(Node.menu("Fish (x10)", this::fishMenu));
        return l;
    }

    private List<Node> potionMenu() {
        List<Node> l = new ArrayList<>();
        l.add(Node.act("All potions x10", () -> dev.giveAllPotions(10), false));
        for (PotionType t : PotionType.values()) {
            l.add(Node.act(t.itemName + " x10", () -> dev.givePotion(t, 10), false));
        }
        return l;
    }

    private List<Node> gearMenu() {
        ItemManager im = ItemManager.get();
        List<Node> l = new ArrayList<>();
        l.add(Node.act("Bone Sword", () -> dev.giveItem(im.BONE_SWORD, 1), false));
        l.add(Node.act("Skeleton Key x5", () -> dev.giveItem(im.SKELETON_KEY, 5), false));
        l.add(Node.act("Death Totem x3", () -> dev.giveItem(im.DEATH_TOTEM, 3), false));
        l.add(Node.act("Fishing Rod", () -> dev.giveItem(im.FISHING_ROD, 1), false));
        l.add(Node.act("Iron Armor", () -> dev.giveItem(im.IRON_ARMOR, 1), false));
        l.add(Node.act("Dread Armor", () -> dev.giveItem(im.DREAD_ARMOR, 1), false));
        l.add(Node.act("Umbral Armor", () -> dev.giveItem(im.UMBRAL_ARMOR, 1), false));
        l.add(Node.act("Rib Ring", () -> dev.giveItem(im.RIB_RING, 1), false));
        l.add(Node.act("Fang Necklace", () -> dev.giveItem(im.FANG_NECKLACE, 1), false));
        l.add(Node.act("Bone Belt", () -> dev.giveItem(im.BONE_BELT, 1), false));
        l.add(Node.act("Spine Bracelet", () -> dev.giveItem(im.SPINE_BRACELET, 1), false));
        l.add(Node.act("Red Skull Amulet", () -> dev.giveItem(im.RED_SKULL_AMULET, 1), false));
        return l;
    }

    private List<Node> materialMenu() {
        ItemManager im = ItemManager.get();
        List<Node> l = new ArrayList<>();
        l.add(Node.act("Log", () -> dev.giveItem(im.LOG, 99), false));
        l.add(Node.act("Ore", () -> dev.giveItem(im.ORE, 99), false));
        l.add(Node.act("Slime Gel", () -> dev.giveItem(im.SLIME_GEL, 99), false));
        l.add(Node.act("Bone", () -> dev.giveItem(im.BONE, 99), false));
        l.add(Node.act("Skull", () -> dev.giveItem(im.SKULL, 99), false));
        l.add(Node.act("Soul of Skeleton", () -> dev.giveItem(im.SOUL_OF_SKELETON, 99), false));
        l.add(Node.act("Drowned Royal Emblem", () -> dev.giveItem(im.DROWNED_EMBLEM, 99), false));
        l.add(Node.act("Putrid Heart", () -> dev.giveItem(im.PUTRID_HEART, 99), false));
        l.add(Node.act("Troll Heart", () -> dev.giveItem(im.TROLL_HEART, 99), false));
        l.add(Node.act("Colossus Soul", () -> dev.giveItem(im.COLOSSUS_SOUL, 99), false));
        return l;
    }

    private List<Node> fishMenu() {
        ItemManager im = ItemManager.get();
        List<Node> l = new ArrayList<>();
        l.add(Node.act("Small Fish", () -> dev.giveItem(im.FISH_SMALL, 10), false));
        l.add(Node.act("Big Fish", () -> dev.giveItem(im.FISH_BIG, 10), false));
        l.add(Node.act("Golden Fish", () -> dev.giveItem(im.FISH_GOLDEN, 10), false));
        return l;
    }

    // ── World ──

    private List<Node> worldMenu() {
        List<Node> l = new ArrayList<>();
        l.add(Node.header("TIME OF DAY"));
        l.add(Node.act("Morning  06:00", () -> dev.setTime(6), false));
        l.add(Node.act("Noon  12:00", () -> dev.setTime(12), false));
        l.add(Node.act("Dusk  18:00  (wolves come out)", () -> dev.setTime(18), false));
        l.add(Node.act("Midnight  00:00", () -> dev.setTime(0), false));
        l.add(Node.act("+1 hour", () -> dev.addHours(1), false));
        l.add(Node.act("-1 hour", () -> dev.addHours(-1), false));
        l.add(Node.toggle("Freeze time", dev::isTimeFrozen, dev::toggleTimeFrozen).hint("Normally 1 game minute passes every frame."));
        l.add(Node.header("WEATHER"));
        l.add(Node.toggle("Rain", dev::isRaining, dev::toggleRain));
        l.add(Node.toggle("Freeze weather", dev::isWeatherFrozen, dev::toggleWeatherFrozen).hint("Stops the random rain on/off roll."));
        l.add(Node.header("ENEMIES"));
        l.add(Node.act("Kill all enemies here", () -> dev.killAllEnemies(), false).hint("Goes through normal death: drops, EXP and coins still happen."));
        l.add(Node.act("Gather enemies around me", () -> dev.gatherEnemies(), true).hint("Ring of enemies 4 tiles away: crowd / AI testing."));
        l.add(Node.act("Clear item drops", () -> dev.clearDrops(), false));
        l.add(Node.header("TRAINING"));
        l.add(Node.act("Summon dummy", () -> dev.summonDummy(), true).hint("Heroes and Pendekar attack it. Never dies."));
        l.add(Node.act("Remove all dummies", () -> dev.removeDummies(), false));
        l.add(Node.header("BOSS"));
        l.add(Node.act("Awaken Skeleton King now", () -> dev.spawnBoss(), true).hint("Enters the boss room if needed. No key, no countdown."));
        return l;
    }

    // ── Debug overlays ──

    private List<Node> overlayMenu() {
        List<Node> l = new ArrayList<>();
        l.add(Node.toggle("Info panel (bottom-left)", () -> dev.showInfo, () -> dev.showInfo = !dev.showInfo));
        l.add(Node.toggle("Player coords  [F3]", () -> gp.showDebug, gp::toggleDebug));
        l.add(Node.toggle("Collision boxes + console log  [F4]", () -> gp.debugCollision, gp::toggleCollisionDebug));
        l.add(Node.toggle("Hitboxes (player / enemies / NPC)", () -> dev.showHitboxes, () -> dev.showHitboxes = !dev.showHitboxes)
                .hint("Green = you, yellow = attack reach, red = enemies, cyan = [E] reach."));
        l.add(Node.toggle("Tile grid + col,row labels", () -> dev.showGrid, () -> dev.showGrid = !dev.showGrid));
        l.add(Node.toggle("Trigger zones ([E] areas)", () -> dev.showTriggers, () -> dev.showTriggers = !dev.showTriggers)
                .hint("Magenta boxes: house doors, dungeon doors, chest, altar."));
        return l;
    }

    // =====================================================================================
    //  NAVIGASI
    // =====================================================================================

    private void move(int delta) {
        Level l = cur();
        if (l == null || l.nodes.isEmpty()) return;
        int n = l.nodes.size();
        int dir = delta >= 0 ? 1 : -1;
        int i = l.sel;
        int remaining = Math.abs(delta);
        int guard = 0;
        while (remaining > 0 && guard++ < n * 3) {
            int next = Math.floorMod(i + dir, n);
            i = next;
            if (!l.nodes.get(i).header) remaining--;
        }
        l.sel = i;
        keepVisible(l);
    }

    private int visibleRows() {
        return (panelHeight() - HEADER_H - FOOTER_H) / ROW_H;
    }

    private void keepVisible(Level l) {
        int rows = visibleRows();
        if (l.sel < l.scroll) l.scroll = l.sel;
        if (l.sel >= l.scroll + rows) l.scroll = l.sel - rows + 1;
        // kalau tepat di atas baris terpilih ada judul grup, ikut ditampilkan
        if (l.sel == l.scroll && l.scroll > 0 && l.nodes.get(l.scroll - 1).header) l.scroll--;
        l.scroll = Math.max(0, Math.min(l.scroll, Math.max(0, l.nodes.size() - rows)));
    }

    /** Loncat ke baris pertama (first=true) / terakhir yang bukan judul grup. */
    private void jumpTo(boolean first) {
        Level l = cur();
        if (l == null || l.nodes.isEmpty()) return;
        int n = l.nodes.size();
        int i = first ? 0 : n - 1;
        int step = first ? 1 : -1;
        while (i >= 0 && i < n && l.nodes.get(i).header) i += step;
        if (i < 0 || i >= n) return;
        l.sel = i;
        if (first) l.scroll = 0;
        keepVisible(l);
    }

    private void activate() {
        Node n = selected();
        if (n == null || n.header) return;
        if (n.children != null) {
            stack.push(new Level(n.label, n.children.get()));
            return;
        }
        if (n.step != null) { n.step.accept(+1); return; }
        if (n.onInput != null) {
            inputNode = n;
            inputText.setLength(0);
            inputError = "";
            return;
        }
        if (n.action != null) {
            String msg = n.action.get();
            if (msg != null) {
                lastMessage = msg;
                dev.toast(msg);
            }
            if (n.closeAfter) close();
        }
    }

    private void left() {
        Node n = selected();
        if (n != null && n.step != null) n.step.accept(-1);
        else back();
    }

    private void right() {
        Node n = selected();
        if (n != null && n.step != null) n.step.accept(+1);
        else activate();
    }

    private void back() {
        if (inputNode != null) { inputNode = null; return; }
        if (stack.size() > 1) stack.pop();
        else close();
    }

    // =====================================================================================
    //  INPUT
    // =====================================================================================

    /** Dipanggil KeyHandler untuk SEMUA tombol selagi menu terbuka. True = tombol sudah dipakai menu. */
    public boolean handleKey(KeyEvent e) {
        if (!visible) return false;
        int code = e.getKeyCode();

        if (code == KeyEvent.VK_F9 || code == KeyEvent.VK_BACK_QUOTE) { close(); return true; }
        if (code == KeyEvent.VK_F7) { dev.toast(dev.goBack()); close(); return true; }

        if (inputNode != null) {
            handleInputKey(e);
            return true;
        }

        switch (code) {
            case KeyEvent.VK_UP: case KeyEvent.VK_W: move(-1); break;
            case KeyEvent.VK_DOWN: case KeyEvent.VK_S: move(1); break;
            case KeyEvent.VK_PAGE_UP: move(-8); break;
            case KeyEvent.VK_PAGE_DOWN: move(8); break;
            case KeyEvent.VK_HOME: jumpTo(true); break;
            case KeyEvent.VK_END: jumpTo(false); break;
            case KeyEvent.VK_ENTER: case KeyEvent.VK_SPACE: case KeyEvent.VK_E: activate(); break;
            case KeyEvent.VK_RIGHT: case KeyEvent.VK_D: right(); break;
            case KeyEvent.VK_LEFT: case KeyEvent.VK_A: left(); break;
            case KeyEvent.VK_ESCAPE: case KeyEvent.VK_BACK_SPACE: back(); break;
            default: break;
        }
        return true;
    }

    private void handleInputKey(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_ESCAPE) { inputNode = null; return; }
        if (code == KeyEvent.VK_ENTER) { submitInput(); return; }
        if (code == KeyEvent.VK_BACK_SPACE) {
            if (inputText.length() > 0) inputText.setLength(inputText.length() - 1);
            inputError = "";
            return;
        }
        char ch = e.getKeyChar();
        boolean ok = (ch >= '0' && ch <= '9') || ch == ',' || ch == ' ' || ch == '-' || ch == '.' || ch == ';';
        if (ok && inputText.length() < 24) {
            inputText.append(ch);
            inputError = "";
        }
    }

    private void submitInput() {
        Node n = inputNode;
        if (n == null) return;
        String msg = n.onInput.apply(inputText.toString());
        if (msg != null && msg.startsWith("!")) {   // salah format: tetap di kotak input
            inputError = msg.substring(1);
            return;
        }
        inputNode = null;
        if (msg != null) {
            lastMessage = msg;
            dev.toast(msg);
        }
        close();
    }

    /** "738,815" / "738 815" / "738;815" -> {738, 815}; null kalau jumlah angkanya bukan `count`. */
    private static int[] parseNumbers(String s, int count) {
        String[] parts = s.trim().split("[^0-9\\-]+");
        List<Integer> nums = new ArrayList<>();
        for (String p : parts) {
            if (p.isEmpty() || p.equals("-")) continue;
            try { nums.add(Integer.parseInt(p)); } catch (NumberFormatException ex) { return null; }
        }
        if (nums.size() != count) return null;
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = nums.get(i);
        return out;
    }

    // ── mouse ──

    private int panelHeight() { return gp.screenHeight - PANEL_Y - 10; }

    private Rectangle panel() { return new Rectangle(PANEL_X, PANEL_Y, PANEL_W, panelHeight()); }

    private int rowAt(int mouseY) {
        Level l = cur();
        if (l == null) return -1;
        int rel = mouseY - (PANEL_Y + HEADER_H);
        if (rel < 0) return -1;
        int row = rel / ROW_H;
        if (row >= visibleRows()) return -1;
        int idx = l.scroll + row;
        return idx < l.nodes.size() ? idx : -1;
    }

    /** Menu menelan semua klik selagi terbuka. */
    public boolean handleMousePressed(MouseEvent e) {
        if (!visible) return false;
        if (inputNode != null) return true;
        if (e.getButton() == MouseEvent.BUTTON3) { back(); return true; }
        if (e.getButton() != MouseEvent.BUTTON1) return true;
        if (!panel().contains(e.getX(), e.getY())) return true;
        int idx = rowAt(e.getY());
        Level l = cur();
        if (l != null && idx >= 0 && !l.nodes.get(idx).header) {
            l.sel = idx;
            activate();
        }
        return true;
    }

    public void handleMouseMove(MouseEvent e) {
        if (!visible || inputNode != null) return;
        int idx = rowAt(e.getY());
        Level l = cur();
        if (l != null && idx >= 0 && panel().contains(e.getX(), e.getY()) && !l.nodes.get(idx).header) l.sel = idx;
    }

    public void handleWheel(int rotation) {
        if (!visible || inputNode != null) return;
        Level l = cur();
        if (l == null) return;
        l.scroll = Math.max(0, Math.min(l.scroll + rotation * 2, Math.max(0, l.nodes.size() - visibleRows())));
        // selection ikut ke dalam jendela yang terlihat
        int rows = visibleRows();
        if (l.sel < l.scroll) l.sel = l.scroll;
        if (l.sel >= l.scroll + rows) l.sel = l.scroll + rows - 1;
        l.sel = Math.max(0, Math.min(l.sel, l.nodes.size() - 1));
        if (l.nodes.get(l.sel).header) move(rotation >= 0 ? 1 : -1);
    }

    // =====================================================================================
    //  GAMBAR
    // =====================================================================================

    public void draw(Graphics2D g2) {
        if (!visible) return;
        Level l = cur();
        if (l == null) return;

        Object aa = g2.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Shape oldClip = g2.getClip();
        Stroke oldStroke = g2.getStroke();

        // redupkan dunia sedikit supaya menu terbaca, tapi dunia tetap kelihatan (buat lihat hasil toggle)
        g2.setColor(new Color(0, 0, 0, 60));
        g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);

        Rectangle p = panel();
        g2.setColor(BODY);
        g2.fillRoundRect(p.x, p.y, p.width, p.height, 14, 14);
        g2.setColor(BORDER);
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(p.x, p.y, p.width, p.height, 14, 14);

        // header
        g2.setFont(fTitle);
        g2.setColor(BORDER);
        g2.drawString("DEV MENU", p.x + 14, p.y + 22);
        g2.setFont(fSmall);
        g2.setColor(MUTED);
        g2.drawString(breadcrumb(), p.x + 14, p.y + 38);
        g2.setColor(new Color(110, 255, 190, 70));
        g2.drawLine(p.x + 10, p.y + HEADER_H - 2, p.x + p.width - 10, p.y + HEADER_H - 2);

        // baris
        int rows = visibleRows();
        int listTop = p.y + HEADER_H;
        g2.setClip(p.x + 4, listTop, p.width - 8, rows * ROW_H);
        g2.setFont(fRow);
        FontMetrics fm = g2.getFontMetrics();
        for (int r = 0; r < rows; r++) {
            int idx = l.scroll + r;
            if (idx >= l.nodes.size()) break;
            Node n = l.nodes.get(idx);
            int y = listTop + r * ROW_H;
            if (n.header) {
                g2.setColor(HEADER);
                g2.setFont(fSmall);
                g2.drawString(n.label, p.x + 14, y + 15);
                g2.setFont(fRow);
                continue;
            }
            boolean sel = idx == l.sel;
            if (sel) {
                g2.setColor(HOVER);
                g2.fillRoundRect(p.x + 6, y + 1, p.width - 12, ROW_H - 2, 8, 8);
                g2.setColor(BORDER);
                g2.drawRoundRect(p.x + 6, y + 1, p.width - 12, ROW_H - 2, 8, 8);
            }
            g2.setColor(sel ? Color.WHITE : TEXT);
            g2.drawString(n.label, p.x + 16, y + 15);

            String right = null;
            Color rc = MUTED;
            if (n.children != null) { right = ">"; rc = sel ? BORDER : MUTED; }
            else if (n.toggle != null) { boolean on = n.toggle.getAsBoolean(); right = on ? "ON" : "OFF"; rc = on ? ON : MUTED; }
            else if (n.value != null) { right = "< " + n.value.get() + " >"; rc = HEADER; }
            else if (n.onInput != null) { right = "..."; rc = MUTED; }
            if (right != null) {
                g2.setColor(rc);
                g2.drawString(right, p.x + p.width - 16 - fm.stringWidth(right), y + 15);
            }
        }
        g2.setClip(oldClip);

        // scrollbar tipis kalau daftarnya lebih panjang dari jendela
        if (l.nodes.size() > rows) {
            int trackH = rows * ROW_H - 8;
            int thumbH = Math.max(18, trackH * rows / l.nodes.size());
            int maxScroll = l.nodes.size() - rows;
            int thumbY = listTop + 4 + (maxScroll == 0 ? 0 : (trackH - thumbH) * l.scroll / maxScroll);
            g2.setColor(new Color(110, 255, 190, 90));
            g2.fillRoundRect(p.x + p.width - 8, thumbY, 3, thumbH, 3, 3);
        }

        drawFooter(g2, p, l);

        g2.setStroke(oldStroke);
        if (aa != null) g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
    }

    private String breadcrumb() {
        List<String> titles = new ArrayList<>();
        for (Level lv : stack) titles.add(0, lv.title);   // stack.iterator() = dari atas -> bawah
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < titles.size(); i++) {
            if (sb.length() > 0) sb.append("  >  ");
            sb.append(titles.get(i));
        }
        return sb.length() == 0 ? "F9 close  |  F7 back  |  Ctrl+Click teleport" : sb.toString();
    }

    private void drawFooter(Graphics2D g2, Rectangle p, Level l) {
        int fy = p.y + p.height - FOOTER_H;
        g2.setColor(new Color(110, 255, 190, 70));
        g2.drawLine(p.x + 10, fy + 2, p.x + p.width - 10, fy + 2);

        if (inputNode != null) {
            g2.setFont(fSmall);
            g2.setColor(HEADER);
            g2.drawString(inputNode.prompt, p.x + 14, fy + 16);
            boolean caret = (System.currentTimeMillis() / 450) % 2 == 0;
            g2.setFont(new Font("Monospaced", Font.BOLD, 14));
            g2.setColor(Color.WHITE);
            g2.drawString("> " + inputText + (caret ? "_" : " "), p.x + 14, fy + 35);
            g2.setFont(fSmall);
            g2.setColor(inputError.isEmpty() ? MUTED : new Color(255, 120, 110));
            g2.drawString(inputError.isEmpty() ? "Enter = go    Esc = cancel" : inputError, p.x + 14, fy + 48);
            return;
        }

        Node n = selected();
        g2.setFont(fSmall);
        g2.setColor(n != null && !n.hint.isEmpty() ? new Color(214, 255, 238) : MUTED);
        String hint = n != null && !n.hint.isEmpty() ? n.hint : "W/S move   Enter select   A / Esc back   F9 close";
        g2.drawString(clip(hint, g2.getFontMetrics(), p.width - 28), p.x + 14, fy + 18);
        if (!lastMessage.isEmpty()) {
            g2.setColor(ON);
            g2.drawString(clip("> " + lastMessage, g2.getFontMetrics(), p.width - 28), p.x + 14, fy + 36);
        } else {
            g2.setColor(MUTED);
            g2.drawString("Ctrl+Click = teleport    F7 = back", p.x + 14, fy + 36);
        }
    }

    private static String clip(String s, FontMetrics fm, int maxW) {
        if (fm.stringWidth(s) <= maxW) return s;
        String ell = "...";
        int end = s.length();
        while (end > 1 && fm.stringWidth(s.substring(0, end) + ell) > maxW) end--;
        return s.substring(0, end) + ell;
    }
}
