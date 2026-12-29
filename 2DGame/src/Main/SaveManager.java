package Main;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class SaveManager {

    private static final String SAVE_DIR = "saves/";
    private static final int MAX_SLOTS = 3;

    public static void init() {
        new File(SAVE_DIR).mkdirs();
    }

    public static void save(GamePanel gp, int slot) {
        SaveData data = new SaveData();
        data.saveName     = "Slot " + slot;
        data.saveTime     = System.currentTimeMillis();

        // Player (Lama)
        data.playerX          = gp.player.x;
        data.playerY          = gp.player.y;
        // Max HP disimpan tanpa bonus Max HP Potion (buff-nya sementara, tidak ikut tersimpan)
        data.playerMaxLife    = gp.player.getBaseMaxLife();
        data.playerLife       = Math.min(gp.player.life, data.playerMaxLife);
        data.playerLevel      = gp.player.level;
        data.playerExp        = gp.player.exp;
        data.playerNextLevelExp = gp.player.nextLevelExp;
        data.playerStamina    = gp.player.stamina;
        data.attributePoints  = gp.player.attributePoints;
        data.strength         = gp.player.strength;
        data.dexterity        = gp.player.dexterity;

        // ===== BARU: Daftarkan Stat Tambahan dari UI Agar Ikut Tersimpan =====
        data.def              = gp.player.def;
        data.punchDamage      = gp.player.punchDamage;
        data.baseSpeed        = gp.player.baseSpeed;
        data.dodge            = gp.player.dodge;
        data.playerMaxStamina = gp.player.maxStamina;
        data.playerRace = gp.player.getRace().name();
        data.playerRole = gp.player.skillManager.role.name();
        data.ownedHeroes = gp.heroRoster.ownedNames();
        data.gachaMisses = gp.heroRoster.getMisses();
        data.heroGear = gp.heroRoster.gearNames();
        data.heroLevels = gp.heroRoster.heroLevels();
        data.werewolfTransformed = gp.player.isWerewolfTransformed();
        data.skeletonSecondLifeUsed = gp.player.isSkeletonSecondLifeUsed();
        data.golemiteEvolved = gp.player.isGolemiteEvolved();
        data.golemsKilled = gp.player.getGolemsKilled();
        for (Entitas.Guardian guardian : gp.guardians) {
            if (guardian == null || guardian.isStationed() || guardian.isPatrol()) continue;   // pengawal istana & penjaga desa selalu dibuat ulang
            data.guardianX.add(guardian.x);
            data.guardianY.add(guardian.y);
            data.guardianHostile.add(guardian.isHostile());
            data.guardianNames.add(guardian.name);
            data.guardianHireStartedAt.add(guardian.getHireStartedAt());
            data.guardianHireEndsAt.add(guardian.getHireEndsAt());
            data.guardianStoredCoins.add(guardian.getStoredCoins());
        }

        // State
        data.gameState = gp.gameState.name();
        data.activeDomainId = gp.domainManager.getActiveDomainId();
        // World objects
        data.removedObjectIndexes.clear();
        for (int i = 0; i < gp.obj.length; i++) {
            if (gp.obj[i] == null) {
                data.removedObjectIndexes.add(i);
            }
        }
        // Armor yang lagi dipakai
        data.equippedArmor = gp.backpack != null ? gp.backpack.getEquippedArmorName() : null;
        data.equippedAccessories = gp.backpack != null ? gp.backpack.getEquippedAccessoryNames() : null;
        // Hotbar
        data.hotbarNames = new ArrayList<>();
        if (gp.hotbar != null) {
            for (int i = 0; i < UI.Hotbar.SLOT_COUNT; i++) {
                Item.Item hb = gp.hotbar.getSlot(i);
                data.hotbarNames.add(hb != null ? hb.name : "");
            }
        }
        // Isi peti penyimpanan
        data.chestNames = new ArrayList<>();
        data.chestAmounts = new ArrayList<>();
        if (gp.chest != null) {
            for (Item.ItemStack stack : gp.chest.getContents()) {
                if (stack != null && stack.item != null) {
                    data.chestNames.add(stack.item.name);
                    data.chestAmounts.add(stack.amount);
                }
            }
        }
        // Area peta yang sudah dijelajahi
        data.mapExplored = gp.miniMap != null ? gp.miniMap.exportExplored() : null;
        // Bounty Board (disimpan 1-based biar save lama yang nilainya 0 = gak ada misi)
        if (gp.quests != null) {
            data.questActive   = gp.quests.getActive() + 1;
            data.questProgress = gp.quests.getProgress();
        }
        // Inventory
        data.inventoryNames.clear();
        data.inventoryAmounts.clear();
        for (Item.ItemStack stack : Item.ItemManager.inventory) {
            if (stack != null && stack.item != null) {
                data.inventoryNames.add(stack.item.name);
                data.inventoryAmounts.add(stack.amount);
            }
        }
        
     // ── DeathTotem multi-slot save ──
        Item.DeathTotem totem = gp.deathTotemManager.getTotem();
        data.totemCapacity = totem.getCapacity();
        data.totemSlotTypes.clear();
        data.totemSlotHP.clear();
        data.totemSlotMaxHP.clear();
        data.totemSlotLevel.clear();
        data.totemSlotExp.clear();
        data.totemSlotBaseHP.clear();
        data.totemSlotBaseAtk.clear();

        for (Item.CapturedMob mob : totem.getSlots()) {
            data.totemSlotTypes.add(mob.type.name());
            data.totemSlotHP.add(mob.storedHP);
            data.totemSlotMaxHP.add(mob.maxHP);
            data.totemSlotLevel.add(mob.level);
            data.totemSlotExp.add(mob.currentExp);
            data.totemSlotBaseHP.add(mob.baseMaxHP);
            data.totemSlotBaseAtk.add(mob.baseAttack);
        }
        
        try (ObjectOutputStream oos = new ObjectOutputStream(
                new FileOutputStream(SAVE_DIR + "slot" + slot + ".dat"))) {
            oos.writeObject(data);
            System.out.println("[Save] Tersimpan di slot " + slot);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static SaveData load(int slot) {
        File f = new File(SAVE_DIR + "slot" + slot + ".dat");
        if (!f.exists()) return null;
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(f))) {
            return (SaveData) ois.readObject();
        } catch (java.io.InvalidClassException e) {
            // Save file dari versi lama — format berubah, hapus otomatis
            System.out.println("[SaveManager] Save slot " + slot
                + " format lama (incompatible), dihapus otomatis.");
            f.delete();
            return null;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public static void applyToGame(GamePanel gp, SaveData data) {
        gp.heroRoster.restore(data.ownedHeroes, data.gachaMisses); // sebelum gameState diganti: spawn pakai collision dunia luar
        gp.player.buffs.clear(); // buff potion tidak ikut tersimpan; bersihin dulu sebelum stat di-load
        gp.player.x             = data.playerX;
        gp.player.y             = data.playerY;
        gp.player.life          = data.playerLife;
        gp.player.maxLife       = data.playerMaxLife;
        gp.player.accessoryHp     = 0; // maxLife di save = tanpa bonus cincin
        gp.player.level         = data.playerLevel;
        gp.player.exp           = data.playerExp;
        gp.player.nextLevelExp  = data.playerNextLevelExp;
        gp.player.stamina       = data.playerStamina;
        gp.player.attributePoints = data.attributePoints;
        gp.player.strength      = data.strength;
        gp.player.dexterity     = data.dexterity;

        // ===== BARU: Muat Stat Tambahan Kembali ke Player Saat Load Game =====
        gp.player.def           = data.def;
        gp.player.punchDamage   = data.punchDamage;
        gp.player.baseSpeed     = data.baseSpeed;
        gp.player.dodge         = data.dodge;
        gp.player.maxStamina    = data.playerMaxStamina;
        gp.player.loadRaceState(data.playerRace, data.werewolfTransformed,
                data.skeletonSecondLifeUsed, data.golemsKilled, data.golemiteEvolved);
        // save lama gak punya role: tetap Fighter
        gp.player.skillManager.role = "MAGIC".equals(data.playerRole)
                ? Skill.SkillManager.Role.MAGIC : Skill.SkillManager.Role.FIGHTER;

        if (gp.waterPortal != null) gp.waterPortal.reset(); // batalkan lompat portal yang lagi jalan (kalau ada)
        switch (data.gameState) {
            case "DOMAIN":
                gp.domainManager.forceEnterDomain(data.activeDomainId != null ? data.activeDomainId : "Tomb");
                break;
            case "INSIDE":
                gp.gameState = GamePanel.GameState.INSIDE;
                break;
            default:
                gp.gameState = GamePanel.GameState.OUTSIDE;
        }
    // Save lama belum punya daftar Guardian; kalau field ada, pulihkan roster dan kontraknya.
    if (data.guardianX != null && data.guardianY != null && data.guardianHostile != null
            && data.guardianNames != null && data.guardianHireStartedAt != null
            && data.guardianHireEndsAt != null && data.guardianStoredCoins != null) {
        gp.guardians.clear();
        int count = Math.min(data.guardianX.size(), Math.min(data.guardianY.size(),
                Math.min(data.guardianHostile.size(), Math.min(data.guardianNames.size(),
                Math.min(data.guardianHireStartedAt.size(), Math.min(data.guardianHireEndsAt.size(), data.guardianStoredCoins.size()))))));
        for (int i = 0; i < count; i++) {
            Entitas.Guardian guardian = new Entitas.Guardian(gp, data.guardianX.get(i), data.guardianY.get(i),
                    Boolean.TRUE.equals(data.guardianHostile.get(i)));
            guardian.restorePersistentState(data.guardianNames.get(i), data.guardianHireStartedAt.get(i),
                    data.guardianHireEndsAt.get(i), data.guardianStoredCoins.get(i));
            gp.guardians.add(guardian);
        }
        gp.guardians.addAll(Entitas.Guardian.spawnCastle(gp));   // pengawal istana tidak disimpan: pasang lagi di posnya
        gp.guardians.addAll(Entitas.Guardian.spawnEnemy(gp));
        gp.guardians.addAll(Entitas.Guardian.spawnTownPatrol(gp));
    }
        // Restore world — null-kan objek yang sudah dihapus saat save
        for (int idx : data.removedObjectIndexes) {
            if (idx >= 0 && idx < gp.obj.length) {
                gp.obj[idx] = null;
            }
        }
        // Restore inventory
        Item.ItemManager.inventory.clear();
        Item.ItemManager im = Item.ItemManager.get();
        for (int i = 0; i < data.inventoryNames.size(); i++) {
            String name   = data.inventoryNames.get(i);
            int amount    = data.inventoryAmounts.get(i);
            Item.Item item = getItemByName(im, name);
            if (item != null) {
                Item.ItemManager.inventory.add(new Item.ItemStack(item, amount));
            }
        }
        // Restore armor yang dipakai (harus setelah inventory di-restore; save lama -> null -> armor dilepas)
        if (gp.backpack != null) {
            gp.backpack.restoreEquippedArmor(data.equippedArmor, gp);
            gp.backpack.restoreEquippedAccessories(data.equippedAccessories);
            gp.player.syncAccessories();
            gp.heroRoster.restoreGear(data.heroGear);
            gp.heroRoster.restoreLevels(data.heroLevels);
        }
        // Restore peti penyimpanan (save lama yang belum punya peti → chestNames null → peti dikosongin)
        if (gp.chest != null) {
            gp.chest.clearContents();
            if (data.chestNames != null && data.chestAmounts != null) {
                for (int i = 0; i < data.chestNames.size() && i < data.chestAmounts.size(); i++) {
                    Item.Item chestItem = getItemByName(im, data.chestNames.get(i));
                    if (chestItem != null) gp.chest.restore(chestItem, data.chestAmounts.get(i));
                }
            }
        }
        // Restore area peta yang sudah dijelajahi (save lama -> null -> peta mulai dari nol)
        if (gp.miniMap != null) gp.miniMap.importExplored(data.mapExplored);
        // Restore misi Bounty Board (save lama -> 0 -> gak ada misi aktif)
        if (gp.quests != null) gp.quests.restore(data.questActive - 1, data.questProgress);
        if (gp.fishing != null) gp.fishing.reset(); // pancingan yang lagi dilempar sebelum load jangan kebawa
        // Restore hotbar (save lama yang belum punya hotbar → hotbarNames null → hotbar dikosongin)
        if (gp.hotbar != null) {
            gp.hotbar.clear();
            if (data.hotbarNames != null) {
                for (int i = 0; i < data.hotbarNames.size() && i < UI.Hotbar.SLOT_COUNT; i++) {
                    String hbName = data.hotbarNames.get(i);
                    if (hbName == null || hbName.isEmpty()) continue;
                    gp.hotbar.setSlot(i, getItemByName(im, hbName));
                }
            }
        }
     // ── DeathTotem multi-slot restore ──
        java.util.List<Item.CapturedMob> savedSlots = new java.util.ArrayList<>();
        for (int i = 0; i < data.totemSlotTypes.size(); i++) {
            Item.DeathTotem.CapturedType type =
                Item.DeathTotem.CapturedType.valueOf(data.totemSlotTypes.get(i));
            Item.CapturedMob mob = new Item.CapturedMob(type);
            mob.storedHP   = data.totemSlotHP.get(i);
            mob.maxHP      = data.totemSlotMaxHP.get(i);
            mob.level      = data.totemSlotLevel.get(i);
            mob.currentExp = data.totemSlotExp.get(i);
            // Migrasi save lama: maxHP Golem yang tersimpan masih hitungan base lama (4000).
            // Hitung ulang dari baseMaxHP baru + level, HP sekarang ikut proporsional.
            if (type == Item.DeathTotem.CapturedType.GOLEM && mob.maxHP > 0) {
                int newMaxHP = (int)(mob.baseMaxHP * (1.0 + 0.01 * (mob.level - 1)));
                if (newMaxHP != mob.maxHP) {
                    mob.storedHP = (int) Math.min((long) newMaxHP, (long) mob.storedHP * newMaxHP / mob.maxHP);
                    mob.maxHP    = newMaxHP;
                }
            }
            // baseMaxHP dan baseAttack di CapturedMob itu final, jadi ga bisa di-set langsung.
            // Nilai mereka udah bener dari constructor karena kita passing type yang sama.
            savedSlots.add(mob);
        }
        Item.DeathTotem totem = gp.deathTotemManager.getTotem();
        totem.restoreState(savedSlots, data.totemCapacity);
    }

    // Cek slot mana yang ada isinya
    public static SaveData[] getAllSlots() {
        SaveData[] slots = new SaveData[MAX_SLOTS];
        for (int i = 0; i < MAX_SLOTS; i++) {
            slots[i] = load(i + 1);
        }
        return slots;
    }

    public static Item.Item getItemByName(Item.ItemManager im, String name) {
        switch (name) {
            case "Log":       return im.LOG;
            case "Ore":       return im.ORE;
            case "Slime Gel": return im.SLIME_GEL;
            case "Sword":     return im.SWORD;
            case "Axe":       return im.AXE;
            case "Bone":         return im.BONE;          // DROP SKELETON
            case "Skull":        return im.SKULL;         // DROP SKELETON
            case "Death Totem":  return im.DEATH_TOTEM;  // DROP SKELETON LANGKA
            case "Skeleton Key": return im.SKELETON_KEY; // DROP SKELETON LANGKA
            case "Bone Sword":   return im.BONE_SWORD;   // DARK MERCHANT
            case "Coin":                                  // CURRENCY
            case "Gold":         return im.COIN;          // nama lama, biar save lama tetap kebaca
            case "Soul of Skeleton": return im.SOUL_OF_SKELETON;
            case "Drowned Royal Emblem": return im.DROWNED_EMBLEM; // DROP DROWNED SOLDIER (Water Domain)
            case "Putrid Heart":  return im.PUTRID_HEART;  // DROP ZOMBIE
            case "Troll Heart":   return im.TROLL_HEART;   // DROP TROLL
            case "Colossus Soul": return im.COLOSSUS_SOUL; // DROP GIANT SKELETON
            case "Rib Ring":         return im.RIB_RING;         // DROP RED GIANT SKELETON
            case "Fang Necklace":    return im.FANG_NECKLACE;    // DROP RED GIANT SKELETON
            case "Bone Belt":        return im.BONE_BELT;
            case "Spine Bracelet":   return im.SPINE_BRACELET;   // DROP RED GIANT SKELETON
            case "Red Skull Amulet": return im.RED_SKULL_AMULET; // DROP RED GIANT SKELETON
            case "Dread Armor":  return im.DREAD_ARMOR;   // DARK MERCHANT (set armor utuh)
            case "Iron Armor":   return im.IRON_ARMOR;    // ARMOR MERCHANT (set armor utuh)
            case "Umbral Armor": return im.UMBRAL_ARMOR;  // DARK MERCHANT (set armor utuh)
            case "Fishing Rod":  return im.FISHING_ROD;   // ARMOR MERCHANT (mancing)
            case "Small Fish":   return im.FISH_SMALL;    // HASIL MANCING
            case "Big Fish":     return im.FISH_BIG;      // HASIL MANCING
            case "Golden Fish":  return im.FISH_GOLDEN;   // HASIL MANCING (langka)
            case "Helm":         return null;             // item uji coba lama (sistem armor sekarang satu set utuh) -> dibuang dari save lama
            case "Health Potion": return im.getPotion(Item.PotionType.SMALL_HP); // nama lama, biar save lama tetap kebaca
            default:
                Item.Item potion = im.getPotionByName(name); // CONSUMABLE (semua potion di PotionType)
                if (potion != null) return potion;
                Item.Item loot = im.fishingLoot != null ? im.fishingLoot.itemByName(name) : null; // HASIL MANCING (lihat Item.FishingLoot)
                if (loot != null) return loot;
                System.out.println("[SaveManager] Item tidak dikenal: " + name);
                return null;
        }
    }

    public static String formatTime(long millis) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(millis));
    }
}