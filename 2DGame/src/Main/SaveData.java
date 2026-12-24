package Main;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class SaveData implements Serializable {
	private static final long serialVersionUID = 4L;

    public String saveName;
    public long saveTime;

    public int playerX, playerY;
    public int playerLife, playerMaxLife;
    public int playerLevel, playerExp, playerNextLevelExp;
    public int playerStamina;
    public int attributePoints, strength, dexterity;
    public int playerMaxStamina;
    public int punchDamage;
    public double baseSpeed; // samakan tipe datanya dengan yang ada di kelas player
    public int dodge;
    public int def;
    // Player race state; fields absent from older saves default safely to Human.
    public String playerRace;
    public String playerRole;
    public boolean werewolfTransformed;
    public boolean skeletonSecondLifeUsed;
    public boolean golemiteEvolved;
    public int golemsKilled;
 // ── DeathTotem state ──
 // ── DeathTotem state (multi-slot) ──
    public int totemCapacity = 1;
    // Tiap mob disimpan flat: paralel list biar tetap Serializable tanpa dependency ke CapturedMob
    public List<String> totemSlotTypes    = new ArrayList<>(); // "SKELETON" / "GOLEM"
    public List<Integer> totemSlotHP      = new ArrayList<>();
    public List<Integer> totemSlotMaxHP   = new ArrayList<>();
    public List<Integer> totemSlotLevel   = new ArrayList<>();
    public List<Integer> totemSlotExp     = new ArrayList<>();
    public List<Integer> totemSlotBaseHP  = new ArrayList<>();
    public List<Integer> totemSlotBaseAtk = new ArrayList<>();
    public String gameState;
    public String activeDomainId; // domain yang sedang aktif saat save (null kalau di luar domain)

    // Nama item armor (satu set utuh) yang lagi dipakai, null kalau gak pakai armor.
    // Field baru dengan serialVersionUID yang sama: save lama tetap kebaca (nilainya null).
    public String equippedArmor;

    // Aksesori dipakai: Ring, Bracelet, Necklace, Belt. Save lama: null = kosong.
    public java.util.List<String> equippedAccessories;

    // Aksesori tiap pahlawan (nama Hero -> 4 slot). Save lama: null = kosong.
    public java.util.Map<String, String[]> heroGear;

    // Level & XP pahlawan (nama Hero -> {level, xp}). Save lama: null = Lv 1.
    public java.util.Map<String, int[]> heroLevels;

    // Pahlawan hasil gacha (nama HeroRoster.Hero) + hitungan pity. Save lama: null / 0 = belum punya.
    public List<String> ownedHeroes;
    public int gachaMisses;

    public List<Integer> removedObjectIndexes = new ArrayList<>();

    // Inventory: simpan nama dan jumlah saja
    public List<String> inventoryNames   = new ArrayList<>();
    public List<Integer> inventoryAmounts = new ArrayList<>();

    // Hotbar: nama item per slot (string kosong "" = slot kosong).
    // Bisa null kalau save-nya dari versi sebelum ada hotbar.
    public List<String> hotbarNames = new ArrayList<>();

    // Isi peti penyimpanan: nama + jumlah per kotak, urut sesuai nomor kotak.
    // Bisa null kalau save-nya dari versi sebelum ada peti.
    public List<String> chestNames   = new ArrayList<>();
    public List<Integer> chestAmounts = new ArrayList<>();

    // Bounty Board: misi yang lagi diambil (0 = gak ada, 1..3 = nomor misi) + progress-nya.
    // Field baru dengan serialVersionUID yang sama: save lama tetap kebaca (nilainya 0 = gak ada misi aktif).
    public int questActive;
    public int questProgress;

    // Area peta yang sudah dijelajahi player (lihat UI.MiniMap.exportExplored: header lebar+tinggi peta, lalu bitset).
    // Field baru dengan serialVersionUID yang sama: save lama tetap kebaca (nilainya null = belum ada yang dijelajahi).
    public byte[] mapExplored;

    // Guardian: posisi/nama, jenis, kontrak berbasis jam nyata, dan Coin yang ditabung.
    public List<Integer> guardianX = new ArrayList<>();
    public List<Integer> guardianY = new ArrayList<>();
    public List<Boolean> guardianHostile = new ArrayList<>();
    public List<String> guardianNames = new ArrayList<>();
    public List<Long> guardianHireStartedAt = new ArrayList<>();
    public List<Long> guardianHireEndsAt = new ArrayList<>();
    public List<Integer> guardianStoredCoins = new ArrayList<>();
}