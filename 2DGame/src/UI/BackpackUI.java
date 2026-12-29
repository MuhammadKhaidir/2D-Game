package UI;

import java.awt.*;
import java.util.Map;
import java.util.HashMap;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.util.List;
import java.util.ArrayList;
import Item.ItemStack;
import Item.ItemManager;
import Item.PotionType;
import Main.GamePanel;
import Main.GameSettings;
import Object.Weapon;
import Item.ArmorSet;

public class BackpackUI implements MouseWheelListener {
    public boolean visible = false;
    private int cols = 5;
    private int gridRows = 10; 
    private int slotSize = 52; 
    private int slotPadding = 8; 
    private int scrollY = 0;
    public List<ItemStack> items; 

    // Halaman backpack: ITEM (isi tas) dan PAHLAWAN dipisah
    private static final int TAB_ITEMS = 0, TAB_HEROES = 1, TAB_ROLE = 2;
    private int tab = TAB_ITEMS;
    private final BackpackHeroPage heroPage = new BackpackHeroPage();
    private final BackpackRolePage rolePage = new BackpackRolePage();

    // CHANGED: item yang lagi di-KLIK (bukan hover lagi). Detailnya tampil di panel kanan.
    private ItemStack selectedItem = null;

    // ── Drag & drop antar kotak di grid inventory ──
    private int dragFromIndex = -1; // index kotak asal yang lagi diseret (-1 = gak lagi nyeret)

    // panel dikecilin dari 860 -> 730 biar muat di screenWidth (768), sebelumnya
    // kepotong karena panelX jadi negatif
    private int panelW = 730;
    private int panelH = 460;
    
    // Slot equip: 0 = weapon, 1 = armor. Armor = SATU set utuh (helm + badan + celana + sepatu dalam satu item).
    public static final int SLOT_WEAPON = 0;
    public static final int SLOT_ARMOR  = 1;
    // Slot aksesori (digambar sebaris di bawah weapon & armor)
    public static final int SLOT_RING     = 2;
    public static final int SLOT_BRACELET = 3;
    public static final int SLOT_NECKLACE = 4;
    public static final int SLOT_BELT     = 5;
    private static final String[] ACC_LABELS = {"Ring", "Bracelet", "Necklace", "Belt"};
    private static final int ACC_SIZE = 40, ACC_GAP = 4, ACC_X = 9;
    public ItemStack[] equippedSlots = new ItemStack[6]; 
    private final String[] slotShortcuts = {"[W]", "[A]"}; 
    private final String[] slotLabels = {"WEAPON", "ARMOR"};

    private int gridBoxW = 328;
    private int gapBetween = 12;

    private Color colorBgOuter  = new Color(45, 30, 20);   
    private Color colorBgInner  = new Color(85, 65, 50);   
    private Color colorSubPanel = new Color(35, 25, 20);   
    private Color colorSlot     = new Color(60, 45, 35);   
    private Color colorSlotDark = new Color(25, 20, 15);   
    private Color colorBorder   = new Color(220, 190, 150); 
    private Color colorAccent   = new Color(250, 180, 40);  

    // ── State & hitbox delete (sekarang letaknya di panel kanan, mode detail item) ──
    private Rectangle deleteBtnRect = null;
    private Rectangle minusBtnRect = null;
    private Rectangle plusBtnRect = null;
    private Rectangle confirmBtnRect = null;
    private Rectangle cancelBtnRect = null;
    private Rectangle closeDetailBtnRect = null; // NEW: tombol silang di kanan atas detail item
    private boolean showDeleteConfirm = false;
    private int deleteAmount = 1;

    // ── Tombol "ADD TO HOTBAR" (1..5) di panel detail item ──
    private final Rectangle[] hotbarBtnRects = new Rectangle[Hotbar.SLOT_COUNT];
    private Hotbar hotbarRef = null; // diisi tiap draw() dari gp.hotbar

    // ── State panel MENU (kanan) & Settings ──
    private boolean settingsOpen = false; // false = tampilin list menu, true = tampilin isi Settings
    private int musicVolumePercent = GameSettings.musicVolume();
    private Rectangle settingsBtnRect = null;
    private Rectangle settingsBackBtnRect = null;
    private Rectangle volMinusBtnRect = null;
    private Rectangle volPlusBtnRect = null;

    public BackpackUI(List<ItemStack> items) {
        this.items = items;
    }

    /**
     * Hitung geometry panel grid (kotak isi 5xN slot inventory).
     */
    private Rectangle getGridBoxRect(int panelX, int panelY) {
        int contentX = panelX + 230;
        int contentY = panelY + 75;
        int contentH = panelH - 100;
        return new Rectangle(contentX, contentY, gridBoxW, contentH);
    }

    /** Tombol tab di bawah judul, sejajar dengan tepi kiri isi panel. */
    private Rectangle getTabRect(int panelX, int panelY, int index) {
        return new Rectangle(panelX + 24 + index * 132, panelY + 51, 126, 22);
    }

    private String tabLabel(int index, GamePanel gp) {
        return index == TAB_ROLE ? "ROLE" : index == TAB_ITEMS ? "ITEM" : "HEROES " + BackpackHeroPage.ownedCount(gp) + "/" + Main.HeroRoster.Hero.values().length;
    }

    private void drawTabs(Graphics2D g2, int panelX, int panelY, GamePanel gp) {
        Stroke oldStroke = g2.getStroke();
        g2.setStroke(new BasicStroke(1));
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        for (int i = 0; i <= TAB_ROLE; i++) {
            Rectangle r = getTabRect(panelX, panelY, i);
            boolean on = i == tab;
            g2.setColor(on ? colorSubPanel : colorSlot);
            g2.fillRect(r.x, r.y, r.width, r.height);
            g2.setColor(on ? colorAccent : colorBorder);
            g2.drawRect(r.x, r.y, r.width, r.height);
            g2.setColor(on ? colorAccent : new Color(190, 170, 140));
            drawCenteredText(g2, tabLabel(i, gp), r);
        }
        g2.setStroke(oldStroke);
    }

    private void switchTab(int newTab) {
        tab = newTab;
        selectedItem = null;          // detail item / konfirmasi hapus nggak ikut kebawa ke halaman lain
        showDeleteConfirm = false;
        deleteAmount = 1;
        dragFromIndex = -1;
        scrollY = 0;
    }

    /**
     * Hitung geometry panel kanan. Isinya ganti-ganti:
     * - default            -> list menu (Settings)
     * - ada item di-klik   -> detail item (deskripsi, stat, delete)
     */
    private Rectangle getMenuBoxRect(int panelX, int panelY) {
        int contentX = panelX + 230;
        int contentY = panelY + 75;
        int contentW = panelW - 246;
        int contentH = panelH - 100;
        int menuX = contentX + gridBoxW + gapBetween;
        int menuW = contentW - gridBoxW - gapBetween;
        return new Rectangle(menuX, contentY, menuW, contentH);
    }

    /**
     * Panel kanan. Kalau selectedItem != null -> gambar detail item.
     * Kalau null -> gambar menu biasa (Settings). Struktur menu di bawah ini
     * gampang ditambahin entry lain (Diary, Map, dll):
     * tinggal copy blok tombol "Settings", geser btnY += (btnH + 8), kasih nama beda.
     */
    private void drawMenuPanel(Graphics2D g2, int x, int y, int w, int h) {
        g2.setColor(colorSubPanel);
        g2.fillRect(x, y, w, h);
        g2.setColor(colorBgOuter);
        g2.drawRect(x, y, w, h);

        // ── Mode DETAIL ITEM ──
        if (selectedItem != null && selectedItem.item != null) {
            drawItemDetails(g2, x, y, w, h);
            return;
        }

        // ── Mode MENU / SETTINGS ──
        // reset hitbox mode detail biar klik gak nyangkut ke tombol yang gak keliatan
        deleteBtnRect = null;
        minusBtnRect = null;
        plusBtnRect = null;
        confirmBtnRect = null;
        cancelBtnRect = null;
        closeDetailBtnRect = null;
        java.util.Arrays.fill(hotbarBtnRects, null);

        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(colorBorder);
        g2.drawString("- MENU -", x + 12, y + 22);

        if (!settingsOpen) {
            settingsBackBtnRect = null;
            volMinusBtnRect = null;
            volPlusBtnRect = null;

            int btnY = y + 40;
            int btnH = 28;
            int btnW = w - 24;
            int btnX = x + 12;

            settingsBtnRect = new Rectangle(btnX, btnY, btnW, btnH);

            g2.setColor(colorSlot);
            g2.fillRect(btnX, btnY, btnW, btnH);
            g2.setColor(colorBorder);
            g2.drawRect(btnX, btnY, btnW, btnH);
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            g2.setColor(Color.WHITE);
            g2.drawString("Settings", btnX + 10, btnY + 18);

            // NOTE buat nanti: nambah menu baru tinggal duplikasi 6 baris draw
            // di atas dengan btnY += (btnH + 8), contoh:
            // int btnY2 = btnY + btnH + 8;
            // Rectangle diaryBtnRect = new Rectangle(btnX, btnY2, btnW, btnH);
            // ... gambar tombol "Diary" ...
        } else {
            settingsBtnRect = null;
            musicVolumePercent = GameSettings.musicVolume();

            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(colorAccent);
            g2.drawString("Music Volume", x + 12, y + 48);

            int rowY = y + 60;
            int minusX = x + 12;
            volMinusBtnRect = new Rectangle(minusX, rowY, 22, 22);
            g2.setColor(colorSlot);
            g2.fillRect(minusX, rowY, 22, 22);
            g2.setColor(colorBorder);
            g2.drawRect(minusX, rowY, 22, 22);
            g2.setFont(new Font("Monospaced", Font.BOLD, 14));
            g2.setColor(Color.WHITE);
            g2.drawString("-", minusX + 8, rowY + 16);

            String volText = musicVolumePercent + "%";
            g2.setFont(new Font("Monospaced", Font.BOLD, 12));
            g2.setColor(colorAccent);
            g2.drawString(volText, minusX + 30, rowY + 16);

            int plusX = minusX + 72;
            volPlusBtnRect = new Rectangle(plusX, rowY, 22, 22);
            g2.setColor(colorSlot);
            g2.fillRect(plusX, rowY, 22, 22);
            g2.setColor(colorBorder);
            g2.drawRect(plusX, rowY, 22, 22);
            g2.setFont(new Font("Monospaced", Font.BOLD, 14));
            g2.setColor(Color.WHITE);
            g2.drawString("+", plusX + 7, rowY + 16);

            // bar indikator volume
            int barY = rowY + 34;
            int barW = w - 24;
            int barH = 8;
            g2.setColor(colorSlotDark);
            g2.fillRect(x + 12, barY, barW, barH);
            int fillW = (int) (barW * (musicVolumePercent / 100f));
            g2.setColor(colorAccent);
            g2.fillRect(x + 12, barY, fillW, barH);
            g2.setColor(colorBorder);
            g2.drawRect(x + 12, barY, barW, barH);

            int backY = y + h - 32;
            int backW = w - 24;
            settingsBackBtnRect = new Rectangle(x + 12, backY, backW, 22);
            g2.setColor(colorSlot);
            g2.fillRect(x + 12, backY, backW, 22);
            g2.setColor(colorBorder);
            g2.drawRect(x + 12, backY, backW, 22);
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(Color.WHITE);
            g2.drawString("< Back", x + 22, backY + 16);
        }
    }

    /**
     * NEW: Detail item di panel kanan (gantiin tooltip melayang).
     * Isinya: header (ikon + qty + nama), deskripsi, stat, tombol delete.
     * Tombol X di kanan atas buat balik ke tampilan menu/settings.
     * Panel kanan sempit (~144px), jadi layout dibikin vertikal.
     */
    private void drawItemDetails(Graphics2D g2, int x, int y, int w, int h) {
        // reset hitbox mode menu/settings
        settingsBtnRect = null;
        settingsBackBtnRect = null;
        volMinusBtnRect = null;
        volPlusBtnRect = null;

        int pad = 12;

        // Judul + tombol silang
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(colorBorder);
        g2.drawString("- ITEM -", x + pad, y + 22);

        closeDetailBtnRect = new Rectangle(x + w - 28, y + 8, 18, 18);
        drawButton(g2, closeDetailBtnRect, "X", colorSlot);

        // Header: ikon, qty, nama
        int iconSize = 33;
        int iconX = x + pad;
        int iconY = y + 36;

        g2.drawImage(selectedItem.item.icon, iconX, iconY, iconSize, iconSize, null);

        g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
        g2.setColor(Color.LIGHT_GRAY);
        g2.drawString("Qty: " + selectedItem.amount, iconX + iconSize + 8, iconY + 22);

        // Armor: tier (COMMON / RARE) di atas Qty, warnanya sama kayak rarity mob
        ArmorSet armorSet = ArmorSet.byItemName(selectedItem.item.name);
        if (armorSet != null) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            g2.setColor(rarityColor(armorSet.rarity));
            g2.drawString(armorSet.rarity.label, iconX + iconSize + 8, iconY + 9);
        }

        g2.setFont(new Font("Monospaced", Font.BOLD, 11));
        g2.setColor(colorAccent);
        g2.drawString(truncateText(selectedItem.item.name, 18), x + pad, y + 90);

        // Divider
        g2.setColor(new Color(120, 100, 80));
        g2.drawLine(x + pad, y + 100, x + w - pad, y + 100);

        if (armorSet != null) {
            // Armor (satu set utuh): deskripsi, DEF + pengurang damage, dan set effect-nya
            drawArmorInfo(g2, armorSet, x + pad, y + 117, w - pad * 2);
        } else {
            // Deskripsi
            g2.setColor(colorAccent);
            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            g2.drawString("DESCRIPTION", x + pad, y + 117);

            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
            int nextY = drawWrappedString(
                    g2,
                    getItemDescriptionText(selectedItem.item.name),
                    x + pad, y + 131, w - pad * 2, 12);

            // Stat
            ItemStats stats = getItemStats(selectedItem.item.name);
            int statsX = x + pad;
            int statsW = w - pad * 2;
            int statsY = nextY + 2;

            if (stats != null) {
                if (stats.hp != null) {
                    statsY = drawStatRow(g2, "MAX HP", "+" + stats.hp, statsX, statsY, statsW);
                }
                if (stats.damage != null) {
                    statsY = drawStatRow(g2, "DAMAGE", String.valueOf(stats.damage), statsX, statsY, statsW);
                }
                if (stats.defense != null) {
                    statsY = drawStatRow(g2, "DEFENSE", String.valueOf(stats.defense), statsX, statsY, statsW);
                }
                if (stats.critChance != null) {
                    statsY = drawStatRow(g2, "CRIT CHANCE", stats.critChance + "%", statsX, statsY, statsW);
                }
                if (stats.critDamage != null) {
                    statsY = drawStatRow(g2, "CRIT DAMAGE", stats.critDamage + "%", statsX, statsY, statsW);
                }
                if (stats.damageReduction != null) {
                    statsY = drawStatRow(g2, "DMG REDUCTION", stats.damageReduction + "%", statsX, statsY, statsW);
                }
            } else {
                g2.setFont(new Font("Monospaced", Font.PLAIN, 9));
                g2.setColor(new Color(170, 170, 170));
                g2.drawString("No equipment stats.", statsX, statsY + 10);
            }
        }

        // Tombol delete (nempel di bawah panel)
        int bx = x + pad;
        int bw = w - pad * 2;

        if (!showDeleteConfirm) {
            deleteBtnRect = new Rectangle(bx, y + h - 32, bw, 20);
            minusBtnRect = null;
            plusBtnRect = null;
            confirmBtnRect = null;
            cancelBtnRect = null;

            // ── Masukin ke hotbar: tombol 1..5 (yang udah dipakai item ini di-highlight) ──
            g2.setFont(new Font("Monospaced", Font.BOLD, 9));
            g2.setColor(colorAccent);
            g2.drawString("ADD TO HOTBAR", bx, y + h - 62);
            int hbGap = 3;
            int hbW = (bw - hbGap * (Hotbar.SLOT_COUNT - 1)) / Hotbar.SLOT_COUNT;
            for (int i = 0; i < Hotbar.SLOT_COUNT; i++) {
                hotbarBtnRects[i] = new Rectangle(bx + i * (hbW + hbGap), y + h - 56, hbW, 20);
                boolean assigned = hotbarRef != null && hotbarRef.getSlot(i) != null
                        && hotbarRef.getSlot(i).name.equals(selectedItem.item.name);
                drawButton(g2, hotbarBtnRects[i], String.valueOf(i + 1),
                        assigned ? new Color(150, 105, 20) : colorSlot);
            }
        } else {
            deleteBtnRect = null;
            java.util.Arrays.fill(hotbarBtnRects, null);

            int row1Y = y + h - 58;
            int row2Y = y + h - 32;

            // baris 1: [-]  qty  [+]
            minusBtnRect = new Rectangle(bx, row1Y, 20, 20);
            plusBtnRect = new Rectangle(bx + bw - 20, row1Y, 20, 20);
            drawButton(g2, minusBtnRect, "-", colorSlot);
            drawButton(g2, plusBtnRect, "+", colorSlot);

            g2.setFont(new Font("Monospaced", Font.BOLD, 10));
            g2.setColor(colorAccent);
            drawCenteredText(g2, deleteAmount + "/" + selectedItem.amount,
                    new Rectangle(bx + 20, row1Y, bw - 40, 20));

            // baris 2: OK  Cancel
            int halfW = (bw - 4) / 2;
            confirmBtnRect = new Rectangle(bx, row2Y, halfW, 20);
            cancelBtnRect = new Rectangle(bx + halfW + 4, row2Y, halfW, 20);
            drawButton(g2, confirmBtnRect, "OK", new Color(120, 30, 25));
            drawButton(g2, cancelBtnRect, "Cancel", colorSlot);
        }
    }

    // NEW: helper gambar tombol kotak + teks di tengah
    private void drawButton(Graphics2D g2, Rectangle r, String label, Color fill) {
        g2.setColor(fill);
        g2.fillRect(r.x, r.y, r.width, r.height);

        g2.setColor(colorBorder);
        g2.setStroke(new BasicStroke(1));
        g2.drawRect(r.x, r.y, r.width, r.height);

        g2.setFont(new Font("Monospaced", Font.BOLD, 10));
        g2.setColor(Color.WHITE);
        drawCenteredText(g2, label, r);
    }

    // NEW: helper teks di tengah rectangle (pakai font & warna g2 yang lagi aktif)
    private void drawCenteredText(Graphics2D g2, String text, Rectangle r) {
        FontMetrics fm = g2.getFontMetrics();
        int tx = r.x + (r.width - fm.stringWidth(text)) / 2;
        int ty = r.y + (r.height - fm.getHeight()) / 2 + fm.getAscent();
        g2.drawString(text, tx, ty);
    }

    /**
     * CHANGED: hover tooltip dihapus (detail item sekarang muncul pas klik,
     * di panel kanan). Method ini sengaja dikosongin tapi dipertahankan biar
     * pemanggilnya (GamePanel / MouseHandler) gak error.
     */
    public void handleMouseMove(MouseEvent e, GamePanel gp) {
        // kosong
    }

    private String getItemDescriptionText(String itemName) {

        if (itemName.equals("Rib Ring"))
            return "Grave Shelter: after 6s without damage, gain a bone shield (10% Max HP) that absorbs the next hit.";

        if (itemName.equals("Bone Belt"))
            return "Marrow Surge: below 30% HP, restore 20% Max HP (60s cooldown).";

        if (itemName.equals("Red Skull Amulet"))
            return "Death Manifestation: an untouchable Red Skull floats behind you and strikes for 100% of your damage.";

        if (itemName.equals("Putrid Heart"))
            return "Uncommon. A rotten heart still holding cursed life energy. For poison potions, poison weapons and undead gear.";

        if (itemName.equals("Troll Heart"))
            return "Rare. A troll's heart with uncanny regeneration. For regen potions, HP regen accessories and healing armor.";

        if (itemName.equals("Colossus Soul"))
            return "Rare. A dark violet soul crystal that still pulses. For high tier weapon upgrades, heavy and end-game gear.";

        // Armor set: deskripsi diambil dari ArmorSet
        ArmorSet armorSet = ArmorSet.byItemName(itemName);
        if (armorSet != null) return armorSet.description;

        // Semua potion (HP & boost) deskripsinya diambil dari tabel PotionType
        PotionType potion = PotionType.fromItemName(itemName);
        if (potion != null) return potion.longDescription();

        // Barang hasil mancing (sampah, makanan, buff, harta, senjata): deskripsi diambil dari Item.FishingLoot
        String fishedText = ItemManager.get().fishingLoot.describe(itemName);
        if (fishedText != null) return fishedText;

        switch (itemName.toLowerCase()) {

            case "log":
                return "A solid chunk of raw wood. Useful for crafting basic "
                     + "survival items or burning as campfire fuel. "
                     + "Can be crafted.";

            case "ore":
                return "Unrefined iron ore rich in metal. Requires smelting "
                     + "in a hot furnace. Can be crafted.";

            case "slime gel":
                return "A sticky, glowing gelatinous glob dropped by slimes. "
                     + "Gross, but chemically reactive.";

            case "sword":
                return "A standard iron sword forged by blacksmiths. "
                     + "Reliable weapon for combat. ";

            case "axe":
                return "A sharp iron tool engineered for felling thick trees. "
                     + "Can also be used as a weapon. ";
            case "bone":
                return "A sturdy skeletal bone covered in crypt dust. "
                     + "Seems to hum with weak, dark residual magic. "
                     + "Can be crafted.";

            case "skull":
                return "A hollow skull of a long-dead wanderer. "
                     + "Radiates an unsettling chill to whoever holds it. "
                     + "Can be crafted.";

            case "death totem":
                return "An ancient, forbidden relic that traps the souls "
                     + "of slain foes. Press T to spawn them as minions.";

            case "skeleton key":
                return "An old bony key carved from calcified remains. "
                     + "Looks like it could awaken something terrifying.";

            case "bone sword":
                return "A lethal, dark-attributed sword crafted entirely "
                     + "from hardened bones. ";

            case "soul of skeleton":
                return "A faintly glowing soul torn from a fallen Skeleton King. "
                     + "Contains traces of dark energy. Can be crafted.";

            case "fishing rod":
                return "A sturdy wooden rod with a red-and-white float. "
                     + "Use it (hotbar or backpack) to hold it, then click open "
                     + "water to cast, not too close to the shore. Click again "
                     + "the moment you see the '!'. Not consumed.";

            case "small fish":
                return "A small, silvery fish. Not much of a meal, but it "
                     + "will do. Use it to restore " + ItemManager.FISH_SMALL_HEAL + " HP.";

            case "big fish":
                return "A plump blue fish with firm flesh. "
                     + "Use it to restore " + ItemManager.FISH_BIG_HEAL + " HP.";

            case "golden fish":
                return "A rare fish with shimmering golden scales. "
                     + "Use it to restore " + ItemManager.FISH_GOLDEN_HEAL + " HP.";

            case "coin":
                return "A shiny coin dropped by every monster you defeat. "
                     + "Used as currency.";

            default:
                return "A mysterious artifact discovered on your journey. "
                     + "Its exact properties and uses are unknown.";

        }

    }

    // CHANGED: sekarang return y baris berikutnya (setelah baris terakhir),
    // biar stat bisa nyambung di bawah deskripsi berapa pun jumlah barisnya.
    private int drawWrappedString(Graphics2D g2, String text, int x, int y, int wrapWidth, int lineHeight) {
        FontMetrics fm = g2.getFontMetrics();
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();

        for (String word : words) {
            if (fm.stringWidth(line + word) < wrapWidth) {
                line.append(word).append(" ");
            } else {
                g2.drawString(line.toString(), x, y);
                line = new StringBuilder(word).append(" ");
                y += lineHeight;
            }
        }
        if (line.length() > 0) {
            g2.drawString(line.toString(), x, y);
            y += lineHeight;
        }
        return y;
    }

    public void draw(Graphics2D g2, int screenW, int screenH, GamePanel gp) {
        if (!visible) return;
        this.hotbarRef = gp.hotbar;
        gp.player.syncAccessories(); // stat langsung berubah walau game lagi dijeda

        // kalau item yang lagi dipilih udah gak ada di inventory (kehapus/kepake), lepas pilihannya
        if (selectedItem != null && !items.contains(selectedItem)) {
            selectedItem = null;
            showDeleteConfirm = false;
            deleteAmount = 1;
        }

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        int panelX = screenW / 2 - panelW / 2;
        int panelY = 60;

        g2.setColor(new Color(0, 0, 0, 80));
        g2.fillRect(panelX + 8, panelY + 8, panelW, panelH);

        g2.setColor(colorBgOuter);
        g2.fillRect(panelX, panelY, panelW, panelH);
        
        g2.setColor(colorBgInner);
        g2.fillRect(panelX + 6, panelY + 6, panelW - 12, panelH - 12);
        
        g2.setColor(colorBorder);
        g2.setStroke(new BasicStroke(2));
        g2.drawRect(panelX + 8, panelY + 8, panelW - 16, panelH - 16);

        String title = "INVENTORY & GEARS";
        g2.setFont(new Font("Monospaced", Font.BOLD, 20));
        FontMetrics fm = g2.getFontMetrics();
        int titleW = fm.stringWidth(title);
        int titleX = panelX + (panelW - titleW) / 2;
        
        g2.setColor(colorBgOuter);
        g2.fillRect(titleX - 20, panelY + 18, titleW + 40, 30);
        g2.setColor(colorBorder);
        g2.drawRect(titleX - 20, panelY + 18, titleW + 40, 30);
        
        g2.setColor(Color.BLACK);
        g2.drawString(title, titleX + 2, panelY + 40); 
        g2.setColor(colorAccent);
        g2.drawString(title, titleX, panelY + 38);   

        drawTabs(g2, panelX, panelY, gp);
        if (tab == TAB_HEROES) {                      // halaman pahlawan: gantiin seluruh isi (equipped + grid + menu)
            heroPage.draw(g2, panelX + 24, panelY + 75, panelW - 40, panelH - 100, gp);
            CloseButton.draw(g2, CloseButton.rect(panelX, panelY, panelW));
            return;
        }

        if (tab == TAB_ROLE) {                        // halaman role: pilih Fighter / Magic
            rolePage.draw(g2, panelX + 24, panelY + 75, panelW - 48, panelH - 100, gp);
            CloseButton.draw(g2, CloseButton.rect(panelX, panelY, panelW));
            return;
        }

        // ── Panel EQUIPPED (kiri) ──
        int eqX = panelX + 24;
        int eqY = panelY + 75;
        int eqW = 190;
        int eqH = panelH - 100;
        
        g2.setColor(colorSubPanel);
        g2.fillRect(eqX, eqY, eqW, eqH);
        g2.setColor(colorBgOuter);
        g2.drawRect(eqX, eqY, eqW, eqH);
        
        g2.setFont(new Font("Monospaced", Font.BOLD, 12));
        g2.setColor(colorBorder);
        g2.drawString("- EQUIPPED -", eqX + 15, eqY + 22);

        int startSlotY = eqY + 35;
        for (int i = 0; i < SLOT_RING; i++) {
            int slotYPosition = startSlotY + i * (slotSize + 11);
            int slotXPosition = eqX + 15;

            drawPixelSlot(g2, slotXPosition, slotYPosition, false);

            if (equippedSlots[i] != null && equippedSlots[i].item != null) {
                int baseIconSize = slotSize - 12;
                int iconSize = getIconDrawSize(equippedSlots[i].item, baseIconSize);
                int iconX = slotXPosition + (slotSize - iconSize) / 2;
                int iconY = slotYPosition + (slotSize - iconSize) / 2;
                g2.drawImage(equippedSlots[i].item.icon, iconX, iconY, iconSize, iconSize, null);
                
                g2.setFont(new Font("Monospaced", Font.BOLD, 12));
                g2.setColor(Color.BLACK);
                g2.drawString("E", slotXPosition + 6, slotYPosition + 16);
                g2.setColor(colorAccent);
                g2.drawString("E", slotXPosition + 5, slotYPosition + 15);
            } else {
                g2.setFont(new Font("Monospaced", Font.BOLD, 14));
                g2.setColor(new Color(255, 255, 255, 25));
                g2.drawString(slotShortcuts[i], slotXPosition + 14, slotYPosition + 32);
            }

            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            if (equippedSlots[i] != null) {
                g2.setColor(Color.WHITE);
                g2.drawString(truncateText(equippedSlots[i].item.name, 12), slotXPosition + slotSize + 8, slotYPosition + 30);
            } else {
                g2.setColor(new Color(130, 110, 95));
                g2.drawString(slotLabels[i], slotXPosition + slotSize + 8, slotYPosition + 30);
            }
        }

        // ── Slot aksesori: Ring, Bracelet, Necklace, Belt ──
        int accY = startSlotY + SLOT_RING * (slotSize + 11);
        for (int i = 0; i < ACC_LABELS.length; i++) {
            int ax = eqX + ACC_X + i * (ACC_SIZE + ACC_GAP);
            ItemStack eq = equippedSlots[SLOT_RING + i];
            g2.setColor(colorSlotDark);
            g2.fillRect(ax, accY, ACC_SIZE, ACC_SIZE);
            g2.setColor(eq != null ? colorAccent : colorBgOuter);
            g2.drawRect(ax, accY, ACC_SIZE, ACC_SIZE);
            if (eq != null && eq.item != null) {
                g2.drawImage(eq.item.icon, ax + 4, accY + 4, ACC_SIZE - 8, ACC_SIZE - 8, null);
            }
            g2.setFont(new Font("Monospaced", Font.BOLD, 9));
            g2.setColor(eq != null ? Color.WHITE : new Color(130, 110, 95));
            int lw = g2.getFontMetrics().stringWidth(ACC_LABELS[i]);
            g2.drawString(ACC_LABELS[i], ax + (ACC_SIZE - lw) / 2, accY + ACC_SIZE + 11);
        }

        // ── Preview karakter (armor/baju yang lagi dipakai kelihatan langsung) ──
        int prevX = eqX + 15;
        int prevY = accY + ACC_SIZE + 18;
        int prevW = eqW - 30;
        int prevH = eqY + eqH - 12 - prevY;
        if (prevH > 60) {
            g2.setColor(colorSlotDark);
            g2.fillRect(prevX, prevY, prevW, prevH);
            g2.setColor(new Color(20, 15, 10));
            g2.setStroke(new BasicStroke(1));
            g2.drawRect(prevX, prevY, prevW, prevH);

            Shape prevClip = g2.getClip();
            g2.setClip(prevX + 1, prevY + 1, prevW - 1, prevH - 1);
            int prevSize = 192; // 3x ukuran asli sprite (64x64) -> pixel art tetap tajam; kotak ini ngeklip bagian transparan
            gp.player.drawPreview(g2, prevX + (prevW - prevSize) / 2, prevY + prevH / 2 - prevSize / 2, prevSize);
            g2.setClip(prevClip);
        }

        // ── Panel GRID INVENTORY (tengah) & Panel kanan (menu / detail item) ──
        Rectangle gridBox = getGridBoxRect(panelX, panelY);
        Rectangle menuBox = getMenuBoxRect(panelX, panelY);

        g2.setColor(colorSubPanel);
        g2.fillRect(gridBox.x, gridBox.y, gridBox.width, gridBox.height);
        g2.setColor(colorBgOuter);
        g2.drawRect(gridBox.x, gridBox.y, gridBox.width, gridBox.height);

        Shape oldClip = g2.getClip();
        g2.setClip(gridBox.x + 6, gridBox.y + 6, gridBox.width - 20, gridBox.height - 12);

        int gridStartX = gridBox.x + 12;
        int gridStartY = gridBox.y + 12 - scrollY;
        int totalSlots = cols * gridRows;

        for (int i = 0; i < totalSlots; i++) {
            int col = i % cols;
            int row = i / cols;

            int sx = gridStartX + col * (slotSize + slotPadding);
            int sy = gridStartY + row * (slotSize + slotPadding);

            if (sy + slotSize < gridBox.y || sy > gridBox.y + gridBox.height) continue;

            boolean isEquipped = false;
            if (i < items.size() && items.get(i) != null) {
                isEquipped = isCurrentlyEquipped(items.get(i), gp);
            }

            drawPixelSlot(g2, sx, sy, isEquipped);

            if (i < items.size()) {
                ItemStack stack = items.get(i);
                if (stack != null && stack.item != null) {
                    int baseIconSize = slotSize - 12;
                    int iconSize = getInventoryIconDrawSize(stack.item, baseIconSize);
                    int iconX = sx + (slotSize - iconSize) / 2;
                    int iconY = sy + (slotSize - iconSize) / 2;
                    g2.drawImage(stack.item.icon, iconX, iconY, iconSize, iconSize, null);

                    if (stack.amount > 1) {
                        String amt = String.valueOf(stack.amount);
                        g2.setFont(new Font("Monospaced", Font.BOLD, 13));
                        g2.setColor(Color.BLACK);
                        g2.drawString(amt, sx + slotSize - 12, sy + slotSize - 4);
                        g2.setColor(Color.WHITE);
                        g2.drawString(amt, sx + slotSize - 13, sy + slotSize - 5);
                    }
                }
            }
        }
        g2.setClip(oldClip);

        drawScrollbar(g2, gridBox.x, gridBox.y, gridBox.width, gridBox.height);

        // Panel kanan = detail item (kalau ada yang diklik) / menu Settings (default)
        drawMenuPanel(g2, menuBox.x, menuBox.y, menuBox.width, menuBox.height);

        // Tombol silang buat nutup backpack
        CloseButton.draw(g2, CloseButton.rect(panelX, panelY, panelW));
    }

    private int getIconDrawSize(Item.Item item, int baseSize) {
        if (item != null && item.name != null && item.name.equalsIgnoreCase("Soul of Skeleton")) {
            return (int) (baseSize * 1.4);
        }
        return baseSize;
    }

    // Ikon hasil mancing dibuat lebih kecil khusus di grid backpack.
    // Slot equipment dan tampilan item lain tetap memakai ukuran normal.
    private int getInventoryIconDrawSize(Item.Item item, int baseSize) {
        ItemManager manager = ItemManager.get();
        if (item != null && manager.fishingLoot != null
                && manager.fishingLoot.entryFor(item.name) != null) {
            return Math.max(1, (int) (baseSize * 0.70));
        }
        return getIconDrawSize(item, baseSize);
    }

    private void drawPixelSlot(Graphics2D g2, int x, int y, boolean highlight) {
        g2.setColor(colorSlot);
        g2.fillRect(x, y, slotSize, slotSize);

        g2.setColor(colorSlotDark);
        g2.fillRect(x, y + slotSize - 3, slotSize, 3);
        g2.fillRect(x + slotSize - 3, y, 3, slotSize);

        g2.setColor(new Color(255, 255, 255, 25));
        g2.fillRect(x, y, slotSize, 3);
        g2.fillRect(x, y, 3, slotSize);

        if (highlight) {
            g2.setColor(colorAccent); 
            g2.setStroke(new BasicStroke(2));
        } else {
            g2.setColor(new Color(20, 15, 10));
            g2.setStroke(new BasicStroke(1));
        }
        g2.drawRect(x, y, slotSize, slotSize);
    }

    
    // Warna tier armor (sama kayak rarity mob di TotemUI)
    private static final Color RARITY_COMMON = new Color(180, 180, 180);
    private static final Color RARITY_RARE   = new Color(90, 160, 255);

    private static Color rarityColor(ArmorSet.Rarity rarity) {
        return rarity == ArmorSet.Rarity.RARE ? RARITY_RARE : RARITY_COMMON;
    }

    /**
     * Isi detail untuk ARMOR: deskripsi, DEF + pengurang damage (dua kotak kecil sebelahan), lalu set effect.
     * Layout dipadatkan (font 9) karena panel kanan cuma ~144px dan di bawahnya ada tombol hotbar. Kalau nambah
     * set baru dengan teks yang jauh lebih panjang, cek lagi supaya gak nabrak tombol ADD TO HOTBAR.
     */
    private void drawArmorInfo(Graphics2D g2, ArmorSet set, int x, int y, int width) {
        g2.setColor(colorAccent);
        g2.setFont(new Font("Monospaced", Font.BOLD, 10));
        g2.drawString("DESCRIPTION", x, y);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Monospaced", Font.PLAIN, 9));
        int nextY = drawWrappedString(g2, set.description, x, y + 13, width, 10);

        int gap = 4;
        int tileW = (width - gap) / 2;
        int tileY = nextY;
        drawArmorStatTile(g2, "DEF " + set.defense, x, tileY, tileW);
        drawArmorStatTile(g2, "-" + set.damageReduction + "% DMG", x + tileW + gap, tileY, tileW);

        int effectY = tileY + 18 + 14;
        g2.setFont(new Font("Monospaced", Font.BOLD, 9));
        g2.setColor(rarityColor(set.rarity));
        g2.drawString(set.effectName, x, effectY);

        g2.setColor(new Color(225, 220, 210));
        g2.setFont(new Font("Monospaced", Font.PLAIN, 9));
        drawWrappedString(g2, set.effectDescription, x, effectY + 11, width, 10);
    }

    private void drawArmorStatTile(Graphics2D g2, String text, int x, int y, int w) {
        int h = 18;
        g2.setColor(new Color(45, 35, 28));
        g2.fillRect(x, y, w, h);
        g2.setColor(new Color(100, 80, 60));
        g2.setStroke(new BasicStroke(1));
        g2.drawRect(x, y, w, h);
        g2.setColor(colorAccent);
        g2.setFont(new Font("Monospaced", Font.BOLD, 9));
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, x + (w - fm.stringWidth(text)) / 2, y + 12);
    }

    private static class ItemStats {
        String equipType;
        Integer damage;
        Integer defense;
        Integer critChance;
        Integer critDamage;
        Integer damageReduction;

        Integer hp;
        ItemStats(String equipType) {
            this.equipType = equipType;
        }
    }
    
    // CHANGED: ikon [+] dibuang & value rata kanan, soalnya panel kanan cuma ~144px
    private int drawStatRow(
            Graphics2D g2,
            String label,
            String value,
            int x,
            int y,
            int width) {

        int rowH = 22;

        // Background baris stat
        g2.setColor(new Color(45, 35, 28));
        g2.fillRect(x, y, width, rowH);

        g2.setColor(new Color(100, 80, 60));
        g2.setStroke(new BasicStroke(1));
        g2.drawRect(x, y, width, rowH);

        // Nama stat
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Monospaced", Font.BOLD, 9));
        g2.drawString(label, x + 6, y + 15);

        // Nilai stat (rata kanan)
        g2.setColor(colorAccent);
        g2.setFont(new Font("Monospaced", Font.BOLD, 10));
        int valueW = g2.getFontMetrics().stringWidth(value);
        g2.drawString(value, x + width - 6 - valueW, y + 15);

        return y + rowH + 4;
    }
    
    private ItemStats getItemStats(String itemName) {

        String name = itemName.toLowerCase();
        ItemStats stats = null;

        switch (name) {

            case "red skull amulet":
                stats = new ItemStats("NECKLACE");
                stats.hp = Entitas.player.AMULET_HP;
                stats.defense = Entitas.player.AMULET_DEF;
                break;

            case "bone belt":
                stats = new ItemStats("BELT");
                stats.hp = Entitas.player.BELT_HP;
                stats.defense = Entitas.player.BELT_DEF;
                break;

            case "rib ring":
                stats = new ItemStats("RING");
                stats.hp = Entitas.player.RIB_RING_HP;
                stats.defense = Entitas.player.RIB_RING_DEF;
                break;

            case "sword":
                stats = new ItemStats("WEAPON");
                stats.damage = 20;       // TODO: Sesuaikan damage asli
                stats.critChance = 5;    // TODO: Sesuaikan crit asli
                stats.critDamage = 150;  // TODO: Sesuaikan crit damage asli
                break;

            case "bone sword":
                stats = new ItemStats("WEAPON");
                stats.damage = 35;       // TODO: Sesuaikan damage asli
                stats.critChance = 8;
                stats.critDamage = 175;
                break;

            case "axe":
                stats = new ItemStats("WEAPON");
                stats.damage = 15;       // TODO: Sesuaikan damage asli
                stats.critChance = 3;
                stats.critDamage = 150;
                break;

            default: {
                // Senjata hasil mancing: damage asli dari Item.FishingLoot
                Integer fishedDamage = ItemManager.get().fishingLoot.weaponDamage(itemName);
                if (fishedDamage != null) {
                    stats = new ItemStats("WEAPON");
                    stats.damage = fishedDamage;
                    break;
                }
                // Armor set: defense & damage reduction beneran dipakai di player.takeDamage()
                ArmorSet armorSet = ArmorSet.byItemName(itemName);
                if (armorSet != null) {
                    stats = new ItemStats("ARMOR");
                    stats.defense = armorSet.defense;
                    stats.damageReduction = armorSet.damageReduction;
                }
                break;
            }
        }

        return stats;
    }
    
    private void drawScrollbar(Graphics2D g2, int contentX, int contentY, int contentW, int contentH) {
        int barW = 6;
        int barX = contentX + contentW - 12;
        int totalContentH = gridRows * (slotSize + slotPadding) + 16;
        
        if (totalContentH <= contentH) return;

        g2.setColor(colorSlotDark);
        g2.fillRect(barX, contentY + 6, barW, contentH - 12);

        float ratio = (float) contentH / totalContentH;
        int thumbH = (int)((contentH - 12) * ratio);
        if(thumbH < 15) thumbH = 15; 
        
        int maxScroll = totalContentH - contentH;
        int thumbY = contentY + 6 + (int)((scrollY / (float) maxScroll) * ((contentH - 12) - thumbH));

        g2.setColor(colorBorder);
        g2.fillRect(barX, thumbY, barW, thumbH);
        g2.setColor(colorBgOuter);
        g2.drawRect(barX, thumbY, barW, thumbH);
    }
    
    /**
     * Item ini masuk slot equip yang mana? SLOT_WEAPON (0), SLOT_ARMOR (1), atau -1 = bukan equipment.
     * Armor dikenali dari ArmorSet (satu item = satu set utuh, bukan helm/baju/celana terpisah).
     */
    public int getEquipSlotFor(Item.Item item) {
        if (item == null || item.name == null) return -1;
        String itemName = item.name.toLowerCase();
        // aksesori dikenali dari kata terakhir nama (biar "Herring" gak dianggap ring)
        String lastWord = itemName.substring(itemName.lastIndexOf(' ') + 1);
        if (lastWord.equals("ring")) return SLOT_RING;
        if (lastWord.equals("bracelet")) return SLOT_BRACELET;
        if (lastWord.equals("necklace") || lastWord.equals("amulet")) return SLOT_NECKLACE;
        if (lastWord.equals("belt")) return SLOT_BELT;
        if (itemName.contains("sword") || itemName.contains("weapon") || itemName.contains("axe") || itemName.contains("kapak") || itemName.contains("bone sword")) return SLOT_WEAPON;
        if (ItemManager.get().fishingLoot.isWeapon(item.name)) return SLOT_WEAPON;   // senjata hasil mancing (Rusty Cutlass, Tidebreaker, dst.)
        if (ArmorSet.byItemName(item.name) != null) return SLOT_ARMOR;
        return -1;
    }

    /** Nama item armor yang lagi dipakai (null kalau gak ada). Dipakai SaveManager. */
    public String getEquippedArmorName() {
        ItemStack eq = equippedSlots[SLOT_ARMOR];
        return (eq != null && eq.item != null) ? eq.item.name : null;
    }

    /**
     * Pasang lagi armor dari save: cari item-nya di inventory lalu equip. Nama null / item gak ada
     * di inventory = armor dilepas (supaya gak nyisa armor dari sesi sebelum load).
     */
    public void restoreEquippedArmor(String itemName, GamePanel gp) {
        equippedSlots[SLOT_ARMOR] = null;
        gp.player.setArmor(null);
        ArmorSet set = ArmorSet.byItemName(itemName);
        if (set == null) return;
        for (ItemStack stack : items) {
            if (stack != null && stack.item != null && set.itemName.equalsIgnoreCase(stack.item.name)) {
                equippedSlots[SLOT_ARMOR] = stack;
                gp.player.setArmor(set);
                return;
            }
        }
    }

    /** Kotak klik slot equip (posisinya sama dengan yang digambar). */
    private Rectangle getEquipSlotRect(int i, int eqX, int startSlotY) {
        if (i < SLOT_RING) return new Rectangle(eqX + 15, startSlotY + i * (slotSize + 11), slotSize, slotSize);
        return new Rectangle(eqX + ACC_X + (i - SLOT_RING) * (ACC_SIZE + ACC_GAP),
                startSlotY + SLOT_RING * (slotSize + 11), ACC_SIZE, ACC_SIZE);
    }

    /** Nama aksesori yang dipakai, urut Ring, Bracelet, Necklace, Belt (null = kosong). Dipakai SaveManager. */
    public java.util.List<String> getEquippedAccessoryNames() {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (int i = SLOT_RING; i < equippedSlots.length; i++) {
            names.add(equippedSlots[i] != null ? equippedSlots[i].item.name : null);
        }
        return names;
    }

    /** Pasang lagi aksesori dari save. Save lama (null) = semua slot kosong. */
    public void restoreEquippedAccessories(java.util.List<String> names) {
        for (int i = SLOT_RING; i < equippedSlots.length; i++) {
            equippedSlots[i] = null;
            int n = i - SLOT_RING;
            if (names == null || n >= names.size() || names.get(n) == null) continue;
            for (ItemStack stack : items) {
                if (stack != null && stack.item != null && names.get(n).equals(stack.item.name)) {
                    equippedSlots[i] = stack;
                    break;
                }
            }
        }
    }

    /** Ambil satu item cadangan (yang gak lagi dipakai player) dari tas. */
    public boolean takeSpare(String name) {
        for (ItemStack stack : items) {
            if (stack == null || stack.item == null || !stack.item.name.equals(name)) continue;
            boolean worn = false;
            for (ItemStack eq : equippedSlots) if (eq == stack) worn = true;
            if (stack.amount - (worn ? 1 : 0) <= 0) continue;
            if (--stack.amount <= 0) {
                items.remove(stack);
                if (selectedItem == stack) selectedItem = null;
            }
            return true;
        }
        return false;
    }

    /** Item ini lagi dipakai (equipped)? */
    public boolean isEquipped(Item.Item item) {
        if (item == null) return false;
        for (ItemStack eq : equippedSlots) {
            if (eq != null && eq.item == item) return true;
        }
        return false;
    }

    /** Pasang item kalau belum dipakai, lepas kalau lagi dipakai. Dipakai klik kanan backpack & hotbar. */
    public void toggleEquip(ItemStack stack, GamePanel gp) {
        if (stack == null || stack.item == null) return;
        String itemName = stack.item.name.toLowerCase();
        int targetSlot = getEquipSlotFor(stack.item);
        if (targetSlot == -1) return;

        if (equippedSlots[targetSlot] != null && equippedSlots[targetSlot].item == stack.item) {
            if (targetSlot == SLOT_WEAPON) {
                gp.player.isWeaponEquipped = false;
                gp.player.currentWeapon = null;
            } else if (targetSlot == SLOT_ARMOR) {
                gp.player.setArmor(null);
            }
            equippedSlots[targetSlot] = null;
        } else {
            equippedSlots[targetSlot] = stack;
            if (targetSlot == 0) {
                gp.player.isWeaponEquipped = true;
                Weapon fishedWeapon = ItemManager.get().fishingLoot.weaponFor(stack.item.name);
                if (fishedWeapon != null) {
                    gp.player.currentWeapon = fishedWeapon;
                } else if (itemName.contains("axe") || itemName.contains("kapak")) {
                    gp.player.currentWeapon = ItemManager.get().weaponAxeInstance;
                } else if (itemName.contains("bone sword")) {
                    gp.player.currentWeapon = ItemManager.get().weaponBoneSwordInstance;
                } else {
                    gp.player.currentWeapon = ItemManager.get().weaponSwordInstance;
                }
            } else if (targetSlot == SLOT_ARMOR) {
                gp.player.setArmor(ArmorSet.byItemName(stack.item.name));
            }
        }
    }

    private boolean isCurrentlyEquipped(ItemStack stack, GamePanel gp) {
        for (ItemStack eq : equippedSlots) {
            if (eq != null && eq.item == stack.item) {
                return true;
            }
        }
        return false;
    }

    private String truncateText(String text, int maxChars) {
        if (text.length() > maxChars) {
            return text.substring(0, maxChars - 2) + "..";
        }
        return text;
    }

    private void performDelete(GamePanel gp, int amount) {
        if (selectedItem == null) return;

        selectedItem.amount -= amount;
        if (selectedItem.amount <= 0) {
            for (int i = 0; i < equippedSlots.length; i++) {
                if (equippedSlots[i] == selectedItem) {
                    if (i == SLOT_WEAPON) {
                        gp.player.isWeaponEquipped = false;
                        gp.player.currentWeapon = null;
                    } else if (i == SLOT_ARMOR) {
                        gp.player.setArmor(null);
                    }
                    equippedSlots[i] = null;
                }
            }
            items.remove(selectedItem);
            selectedItem = null; // item abis -> panel kanan balik ke menu
        }
        showDeleteConfirm = false;
        deleteAmount = 1;
    }

    // terapkan volume musik ke GamePanel.music (SFX.MusicManager)
    private void applyMusicVolume(GamePanel gp) {
        if (gp != null && gp.music != null) {
            gp.setMusicVolume(musicVolumePercent);
        }
    }

    public void handleKeyPress(int keyCode) {
        if (keyCode != KeyEvent.VK_ESCAPE) return;

        if (tab != TAB_ITEMS) {
            visible = false;
        } else if (showDeleteConfirm) {
            showDeleteConfirm = false;
            deleteAmount = 1;
        } else if (selectedItem != null) {
            selectedItem = null; // ESC tutup detail item dulu
        } else if (settingsOpen) {
            settingsOpen = false; // ESC balik ke list menu dulu
        } else {
            visible = false;
        }
    }

    public void handleMouseClick(MouseEvent e, GamePanel gp) {
        if (!visible) return;
        dragFromIndex = -1; // reset, nanti diisi lagi kalau klik ini kena item di grid

        int mx = e.getPoint().x;
        int my = e.getPoint().y;

        int screenW = gp.screenWidth;
        int panelX = screenW / 2 - panelW / 2;
        int panelY = 60;

        // ── 0. KLIK DI PANEL KANAN — detail item (X / Delete) atau menu (Settings / volume) ──
        Rectangle menuBox = getMenuBoxRect(panelX, panelY);
        // ── Tombol silang di pojok kanan atas panel: tutup backpack ──
        if (CloseButton.rect(panelX, panelY, panelW).contains(mx, my)) {
            selectedItem = null;
            showDeleteConfirm = false;
            deleteAmount = 1;
            visible = false;
            return;
        }

        // ── Tab ITEM / PAHLAWAN ──
        for (int i = 0; i <= TAB_ROLE; i++) {
            if (getTabRect(panelX, panelY, i).contains(mx, my)) {
                if (i != tab) switchTab(i);
                return;
            }
        }
        if (tab == TAB_HEROES) {                      // halaman pahlawan: klik = pilih, double-click = panggil / pulangkan
            if (e.getButton() == MouseEvent.BUTTON1) heroPage.click(mx, my, e.getClickCount(), gp);
            else if (e.getButton() == MouseEvent.BUTTON3) heroPage.rightClick(mx, my, gp);
            return;
        }

        if (tab == TAB_ROLE) {
            if (e.getButton() == MouseEvent.BUTTON1) rolePage.click(mx, my, gp);
            return;
        }

        if (menuBox.contains(mx, my)) {
            if (selectedItem != null) {
                // mode DETAIL ITEM
                if (closeDetailBtnRect != null && closeDetailBtnRect.contains(mx, my)) {
                    selectedItem = null; // balik ke tampilan menu/settings
                    showDeleteConfirm = false;
                    deleteAmount = 1;
                } else if (showDeleteConfirm) {
                    if (minusBtnRect != null && minusBtnRect.contains(mx, my)) {
                        deleteAmount = Math.max(1, deleteAmount - 1);
                    } else if (plusBtnRect != null && plusBtnRect.contains(mx, my)) {
                        deleteAmount = Math.min(selectedItem.amount, deleteAmount + 1);
                    } else if (confirmBtnRect != null && confirmBtnRect.contains(mx, my)) {
                        performDelete(gp, deleteAmount);
                    } else if (cancelBtnRect != null && cancelBtnRect.contains(mx, my)) {
                        showDeleteConfirm = false;
                        deleteAmount = 1;
                    }
                } else {
                    // tombol "ADD TO HOTBAR" 1..5: klik = masukin, klik lagi di slot yang sama = lepas
                    for (int i = 0; i < Hotbar.SLOT_COUNT; i++) {
                        if (hotbarBtnRects[i] != null && hotbarBtnRects[i].contains(mx, my)) {
                            if (gp.hotbar != null) {
                                Item.Item cur = gp.hotbar.getSlot(i);
                                if (cur != null && cur.name.equals(selectedItem.item.name)) {
                                    gp.hotbar.clearSlot(i);
                                } else {
                                    gp.hotbar.assign(i, selectedItem.item);
                                }
                            }
                            return;
                        }
                    }
                    if (deleteBtnRect != null && deleteBtnRect.contains(mx, my)) {
                        if (selectedItem.amount <= 1) {
                            performDelete(gp, selectedItem.amount);
                        } else {
                            showDeleteConfirm = true;
                            deleteAmount = 1;
                        }
                    }
                }
            } else if (!settingsOpen) {
                // mode MENU
                if (settingsBtnRect != null && settingsBtnRect.contains(mx, my)) {
                    settingsOpen = true;
                }
            } else {
                // mode SETTINGS
                if (volMinusBtnRect != null && volMinusBtnRect.contains(mx, my)) {
                    musicVolumePercent = Math.max(0, musicVolumePercent - 10);
                    applyMusicVolume(gp);
                } else if (volPlusBtnRect != null && volPlusBtnRect.contains(mx, my)) {
                    musicVolumePercent = Math.min(100, musicVolumePercent + 10);
                    applyMusicVolume(gp);
                } else if (settingsBackBtnRect != null && settingsBackBtnRect.contains(mx, my)) {
                    settingsOpen = false;
                }
            }
            return;
        }

        // ── 1. KLIK PANEL EQUIPPED (KIRI) ──
        int eqX = panelX + 24;
        int eqY = panelY + 75;
        int startSlotY = eqY + 35;
        int slotXPosition = eqX + 15;

        {
            for (int i = 0; i < equippedSlots.length; i++) {
                if (getEquipSlotRect(i, eqX, startSlotY).contains(mx, my)) {
                    
                    if (e.getButton() == MouseEvent.BUTTON3) { // KLIK KANAN: Lepas Equip
                        if (equippedSlots[i] != null) {
                            if (i == SLOT_WEAPON) {
                                gp.player.isWeaponEquipped = false;
                                gp.player.currentWeapon = null; 
                            } else if (i == SLOT_ARMOR) {
                                gp.player.setArmor(null);
                            }
                            equippedSlots[i] = null;
                        }
                    } else if (e.getButton() == MouseEvent.BUTTON1) { // KLIK KIRI: lihat detail
                        if (equippedSlots[i] != null && equippedSlots[i].item != null
                                && equippedSlots[i] != selectedItem) {
                            selectedItem = equippedSlots[i];
                            showDeleteConfirm = false;
                            deleteAmount = 1;
                        }
                    }
                    return;
                }
            }
        }

        // ── 2. KLIK GRID INVENTORY (TENGAH) ──
        Rectangle gridBox = getGridBoxRect(panelX, panelY);
        int gridStartX = gridBox.x + 12;
        int gridStartY = gridBox.y + 12 - scrollY;

        if (gridBox.contains(mx, my)) {
            int totalSlots = cols * gridRows;

            for (int i = 0; i < totalSlots; i++) {
                int col = i % cols;
                int row = i / cols;
                int sx = gridStartX + col * (slotSize + slotPadding);
                int sy = gridStartY + row * (slotSize + slotPadding);

                if (mx >= sx && mx <= sx + slotSize && my >= sy && my <= sy + slotSize) {
                    if (i < items.size()) {
                        ItemStack stack = items.get(i);
                        if (stack != null && stack.item != null) {
                            
                            if (e.getButton() == MouseEvent.BUTTON3) { // KLIK KANAN: Pasang/Lepas Equip
                                toggleEquip(stack, gp);
                            } else if (e.getButton() == MouseEvent.BUTTON1) {
                                // KLIK KIRI: pilih item -> detailnya tampil di panel kanan
                                if (stack != selectedItem) {
                                    selectedItem = stack;
                                    showDeleteConfirm = false;
                                    deleteAmount = 1;
                                }

                                // calon DRAG ke hotbar (baru kebaca drag kalau mouse digeser > beberapa px)
                                if (gp.hotbar != null) {
                                    gp.hotbar.beginDrag(stack.item, mx, my);
                                    dragFromIndex = i; // calon drag antar kotak (dieksekusi pas mouse dilepas)
                                }

                                // DOUBLE-KLIK Death Totem: buka Totem UI (dulu cukup 1x klik)
                                if (e.getClickCount() >= 2
                                        && stack.item == ItemManager.get().DEATH_TOTEM
                                        && gp.deathTotemManager != null
                                        && gp.totemUI != null) {
                                    selectedItem = null;
                                    visible = false;
                                    gp.totemUI.show();
                                }
                            }
                        }
                    }
                    break;
                }
            }
        }
    }

    /**
     * Mouse dilepas: kalau tadi nyeret item dari kotak grid dan dilepas di kotak grid lain,
     * posisinya ditukar. Kalau dilepas di kotak kosong, item pindah ke kotak kosong pertama
     * (isi inventory selalu rapat dari kiri-atas, jadi gak ada kotak "bolong").
     * Harus dipanggil SEBELUM hotbar.handleMouseReleased() karena hotbar mereset status drag.
     */
    public void handleMouseReleased(MouseEvent e, GamePanel gp) {
        int from = dragFromIndex;
        dragFromIndex = -1;
        if (!visible || from < 0 || e.getButton() != MouseEvent.BUTTON1) return;
        if (gp.hotbar == null || !gp.hotbar.isDragging()) return; // cuma klik biasa, bukan seret
        if (from >= items.size()) return;

        int mx = e.getX();
        int my = e.getY();
        if (gp.hotbar.getBounds().contains(mx, my)) return; // dilepas di hotbar -> urusan hotbar

        int panelX = gp.screenWidth / 2 - panelW / 2;
        int panelY = 60;
        Rectangle gridBox = getGridBoxRect(panelX, panelY);
        if (!gridBox.contains(mx, my)) return;

        int gridStartX = gridBox.x + 12;
        int gridStartY = gridBox.y + 12 - scrollY;
        int totalSlots = cols * gridRows;

        for (int i = 0; i < totalSlots; i++) {
            int sx = gridStartX + (i % cols) * (slotSize + slotPadding);
            int sy = gridStartY + (i / cols) * (slotSize + slotPadding);

            if (mx >= sx && mx <= sx + slotSize && my >= sy && my <= sy + slotSize) {
                if (i == from) return;
                if (i < items.size()) {
                    java.util.Collections.swap(items, from, i); // kotak berisi: tukar posisi
                } else {
                    ItemStack moved = items.remove(from);       // kotak kosong: pindah ke kotak kosong pertama
                    items.add(moved);
                }
                return;
            }
        }
    }

    @Override
    public void mouseWheelMoved(MouseWheelEvent e) {
        if (!visible || tab != TAB_ITEMS) return;

        // Kalau lagi buka konfirmasi delete, scroll dipakai buat atur quantity
        if (showDeleteConfirm && selectedItem != null) {
            deleteAmount -= e.getWheelRotation();
            deleteAmount = Math.max(1, Math.min(selectedItem.amount, deleteAmount));
            return;
        }

        int contentH = panelH - 100;
        int totalContentH = gridRows * (slotSize + slotPadding) + 16;
        int maxScroll = Math.max(0, totalContentH - contentH);

        scrollY += e.getWheelRotation() * (slotSize + slotPadding);
        scrollY = Math.max(0, Math.min(scrollY, maxScroll));
    }
}