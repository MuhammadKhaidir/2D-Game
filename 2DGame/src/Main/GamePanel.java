package Main;

import Item.GraveHunt;
import java.awt.*;
import java.awt.GradientPaint;
import java.awt.geom.AffineTransform;

import Item.DeathTotemManager;
import Item.FishingManager;
import Item.DreadGuardian;
import Item.ArmorSetEffects;
import Item.DropItem;
import java.util.ArrayList;

import java.util.List;

import World.DomainManager;

import Item.Item;
import Item.FishingSfx;
import Item.ItemManager;
import Item.ItemStack;
import Object.Weapon;
import Entitas.monster;
import World.WorldSystem;

import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.Map;

import World.HouseManager;
import World.RainDrop;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import Entitas.player;
import Object.Barang;
import SFX.MusicManager;
import UI.BackpackUI;
import UI.MobIndexUI;
import UI.PlayerStatUI;
import UI.UICommandButton;
import bahan.KeyHandlerObj;
import bahan.TileM;
import Entitas.ArmorMerchant;
import Entitas.DarkMerchant;
import Entitas.DialogNode;
import Entitas.Entity;
import Entitas.MonsterBatu;
import Entitas.NPC;
import Entitas.PotionMerchant;
import Main.AsetSetter;
import javax.imageio.ImageIO;
import javax.sound.sampled.LineUnavailableException;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import javax.swing.event.AncestorListener;

public class GamePanel extends JPanel implements Runnable{
	public boolean showDebug = true; // koordinat player (toggle: F3)
	public boolean dialogOn = false;
	public String dialogText = "";
	public Entity currentNPC = null;
	public Map<String, DialogNode> dialogMap = new HashMap<>();
	public boolean chatMode = false;
	public String chatInput = "";
	public int chatTimer = 0; // durasi tampil
	
	public DeathTotemManager deathTotemManager;
	public java.util.List<Entitas.Guardian> guardians = new java.util.ArrayList<>(); // penjaga yang keliling peta (Entitas/Guardian.java)
	public Entitas.Guardian guardianRewardSource; // sumber kill sementara saat Guardian memberikan damage (reward diproses sinkron)
	public DreadGuardian dreadGuardian; // set effect Dread Armor: bayangan penyerang
	public Entitas.RoyalWizard royalWizard; // penyihir baik yang patroli di jalan utama istana, air mancur sampai gerbang (Entitas/RoyalWizard.java)
	public Entitas.HeroEscort heroEscort = new Entitas.HeroEscort(this); // Juggernaut / Nyx ikut player masuk rumah & domain (Entitas/HeroEscort.java)
	public Entitas.Pendekar pendekar = new Entitas.Pendekar(this); // sekutu penjaga Rumah Penyihir (Entitas/Pendekar.java)
	public Entitas.HeroSparring heroSparring = new Entitas.HeroSparring(this); // latihan tanding Juggernaut vs Nyx jam 10-12 (Entitas/HeroSparring.java)
	public Entitas.Juggernaut juggernaut; // raksasa berzirah yang baik, jalan-jalan dekat spawn (Entitas/Juggernaut.java)
	public Entitas.Nyx nyx; // Nyx the Shadowblade (assassin), tampilan + animasi serang (Entitas/Nyx.java)
	public Entitas.Hellflame hellflame; // Hellflame (tengkorak merah), baru gambar idle di istana (Entitas/Hellflame.java)
	public ArmorSetEffects armorEffects; // set effect Iron Armor (Iron Will) & Umbral Armor (Ember Verdict)
	public Skill.FireGround fireGround;  // tanah terbakar bekas ledakan Fireball (player & Wizard)
	public DamagePopup damagePopups;    // angka damage melayang (musuh kuning, player merah, bayangan ungu)
	public Entitas.PlayerSpeechBubble speechBubble;
	
	// grafik warna
	// Sunset / golden hour atmosphere
	public boolean sunsetMode = true;
	public float sunsetIntensity = 0.2f; // 0.0 = off, 0.3 = kuat banget
	public UI.DeathScreenUI deathScreenUI;
	
	// drop item
	public ArrayList<DropItem> drops = new ArrayList<>();
	
	// npc
	public PotionMerchant potionMerchant;
	public ArmorMerchant armorMerchant;
	public Entitas.SwordTaoist swordTaoist; // Sword Taoist, muncul setelah didapat dari gacha (Entitas/SwordTaoist.java)
	public Entitas.Elf elf; // Lyra si elf penyembuh, muncul setelah didapat dari gacha (Entitas/Elf.java)
	public java.util.List<Entitas.ElfVillager> elfFolk = new java.util.ArrayList<>(); // warga elf netral di Hutan Elf
	public java.util.List<Entitas.MarketFolk> marketFolk = new java.util.ArrayList<>(); // pedagang & pembeli pasar kerajaan
	public java.util.List<Entitas.Townsfolk> townsfolk = new java.util.ArrayList<>(); // rakyat di lingkar desa
	public Entitas.KnifeThrower knifeThrower; // Vex si pelempar pisau (Entitas/KnifeThrower.java)
	public Entitas.HeroGachaKeeper heroKeeper; // NPC gacha pahlawan di istana
	public UI.HeroGachaUI heroGacha;
	public UI.HeroSkillCommandUI heroSkillCommand;
	public final HeroRoster heroRoster = new HeroRoster(this); // pahlawan yang sudah didapat

	// toko potion + ikon buff aktif
	public UI.PotionShopUI potionShop;
	public UI.ArmorShopUI armorShop;
	public UI.ForgeUI forge;
	public World.StorageChest chest;   // peti penyimpanan di (800, 1110)
	public UI.ChestUI chestUI;
	public QuestManager quests;           // Quest & Bounty Board: misi aktif + progress (disimpan lewat SaveManager)
	public World.BountyBoard bountyBoard; // papan bounty di dunia luar (dekat peti)
	public World.RaceAltar raceAltar;     // altar reroll ras di ruin dekat spawn
	public UI.BountyBoardUI bountyUI;
	public World.WarArena war;   // perang 50 vs 50 di arena (tekan K). Lihat World/WarArena.java
	public World.KingdomWar kingdomWar; // perang dunia nyata: pertahanan istana / serbuan benteng musuh
	public UI.BuffBar buffBar;
	
	public HouseManager houseManager;
	
	public DomainManager domainManager;
	public World.WaterPortal waterPortal;   // kolam portal Water Domain (lompat masuk / keluar)

	// music
	public MusicManager music = new MusicManager();
	private MusicState lastMusicState = null; // untuk detect perubahan state BGM

	// ===== BGM CONFIG =====
	// NEW: state musik terpisah dari GameState, biar bisa bedain DOMAIN biasa vs BOSS
	private enum MusicState { MENU, OUTSIDE, INSIDE, DOMAIN, BOSS }

	// NEW: ganti nama file ini sesuai file audio kamu (taro di folder /SFX/)
	private static final String MUSIC_MENU    = "Amber Road Glee.wav";
	private static final String MUSIC_OUTSIDE = "Amber Road Glee.wav";
	private static final String MUSIC_INSIDE  = "Amber Road Glee.wav";
	private static final String MUSIC_DOMAIN  = "Umbrae Surgunt.wav";
	public  static final String MUSIC_WATER_DOMAIN = "Echoes of Ancient Wisdom.wav"; // Water Domain (file ada di /SFX/)
	// Musik per area di dunia luar (dataran pakai MUSIC_OUTSIDE). Dua file ini dibuat tools/generate_area_music.py
	private static final String MUSIC_SEA     = "Open Sea Drift.wav";   // Open Sea
	private static final String MUSIC_ICE     = "Frozen Silence.wav";   // Ice Land
	// Tiga lagu di bawah disintesis lewat kode (SFX/BiomeMusic.java), bukan file wav: id-nya diawali "gen:"
	private static final String MUSIC_DESERT  = SFX.BiomeMusic.DESERT;  // Desert
	private static final String MUSIC_CURSED  = SFX.BiomeMusic.CURSED;  // Cursed Land
	private static final String MUSIC_TEMPLE  = SFX.BiomeMusic.TEMPLE;  // interior Kuil Gurun

	//backpack
	public BackpackUI backpack;

	// hotbar: 5 slot akses cepat di bawah layar (tombol angka 1-5)
	public UI.Hotbar hotbar;

	// mancing: pegang Fishing Rod dari hotbar, lalu KLIK air (butuh Fishing Rod dari Armor Merchant)
	public FishingManager fishing;
	public int mouseX, mouseY;   // posisi mouse terakhir di layar (diupdate tiap gerak / drag), dipakai bidikan mancing

	// minimap di pojok kanan atas (cuma tampil di dunia luar)
	public UI.MiniMap miniMap;

	// banner "NOW ENTERING ..." di bawah layar tiap pindah area (dataran / laut / es / domain); juga penentu musik area
	public UI.AreaBanner areaBanner;

	// mesin grafis 2.5D: pencahayaan, bayangan, air, cuaca (F8 ganti mode)
	public final Gfx.Renderer gfx = new Gfx.Renderer(this);
	public final Gfx.Puddles puddles = new Gfx.Puddles(this);   // genangan air + cipratan saat hujan

	// Atmosper
	public boolean darkMode = true;
	public int darknessAlpha = 80; // 0–255 (semakin gede = makin gelap)
	
	public UI.MainMenu mainMenu;
	public PlayerStatUI statUI;
	
	public WorldSystem world;
	public World.CastleNightRaid castleNightRaid;

	// ===================== ZOOM =====================
	// Scroll mouse / tombol  +  -  buat zoom, tombol 0 buat reset ke 100%.
	// Zoom berlaku di mana-mana: di luar, di dalam rumah, dan di dalam domain/dungeon.
	public static final float ZOOM_MIN  = 0.5f;   // 50%  (zoom out maksimal)
	public static final float ZOOM_MAX  = 2.0f;   // 200% (zoom in maksimal)
	public static final float ZOOM_STEP = 0.1f;   // tiap 1 notch scroll / 1 tekan tombol
	public float zoom = GameSettings.defaultZoom();        // zoom yang dipakai buat render (bergerak halus)
	public float targetZoom = GameSettings.defaultZoom();  // zoom tujuan (diubah scroll / tombol)
	private int zoomHintTimer = 0;   // tampilan "Zoom: 150%" sebentar di layar

	final int originalTileSize = 16;
	public final int scale = 3;
	public final int tileSize = originalTileSize * scale;
	public final int maxScreenColumn = 16;
	public final int maxScreenRow = 12;
	public final int screenWidth = tileSize * maxScreenColumn;
	public final int screenHeight = tileSize * maxScreenRow;
	// interior
	// Kapasitas array dunia. Ukuran dunia yang sebenarnya ada di bahan.WorldGen, ini cuma ikut + cadangan.
	public final int maxWorldCol = bahan.WorldGen.WORLD_COLS + 20;
	public final int maxWorldRow = bahan.WorldGen.WORLD_ROWS + 20;
	public final int worldWidth = tileSize * maxWorldCol;
	public final int worldHeight = tileSize * maxWorldRow;

	public boolean inspectOn = false;
	public Entity inspectedNPC = null;
	
	public boolean debugCollision = false; // toggle: F4
	/** MODE DEVELOPER: teleport, god mode, cheat item, kontrol waktu, overlay debug. Buka lewat F9 (lihat Main/DevMode.java). */
	public final DevMode devMode = new DevMode(this);
	public final UI.DevMenu devMenu = new UI.DevMenu(this, devMode);
	RainDrop[] rain;
	
	public final int FPS = 40;                   // tick logika game per detik (semua kecepatan/timer pakai ini)
	public static final int MAX_FPS = 120;       // batas frame yang digambar per detik
	/** true kalau frame ini yang pertama sejak tick terakhir; animasi yang maju di kode gambar wajib cek ini */
	public boolean tickFrame = true;
	private boolean newTick = true;
	public WorldObject objCol = new WorldObject();
	/** kotak collision yang asalnya dari tile air: tetap menahan monster / NPC, tapi bisa direnangi player */
	public final java.util.Set<java.awt.Rectangle> waterBoxes =
	        java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
	public final KeyBindings controls = new KeyBindings();
	public KeyHandler KeyH = new KeyHandler();

	TerrainMusic.land land = new TerrainMusic.land();
	private static final String MUSIC_GOLEM_HIDE = "golemHideSound.wav";
	Thread gameThread;
	public Collision colision = new Collision(this);

	public AsetSetter AS = new AsetSetter(this);
	public player player = new player(this,KeyH);
	

	public Barang obj[]= new Barang[10];
	public Entity npc [] = new Entity[10];
	public Entity monsters [] = new Entity[224 + 96 + 24 + 12];   // +12 Giant Skeleton di dunia atas   // +96 goblin, +24 troll (WildSpawns)
	private Entitas.WildSpawns wildSpawns;
	
	//UI Field Death totem aka sung jin woo
	public UI.TotemUI totemUI;
	public TileM tileM = new TileM(this);
	public World.Rowboat rowboat;
	public World.Horse horse;
	public bahan.SnowAtmosphere snow = new bahan.SnowAtmosphere(this); // hujan salju + kabut + warna dingin di biome es
	public bahan.ElectroAtmosphere electro = new bahan.ElectroAtmosphere(this); // percikan + petir di Electro Island
	public bahan.CurseAtmosphere curse = new bahan.CurseAtmosphere(this); // kabut ungu + abu melayang di biome terkutuk (tepi dunia)
	
	public MobIndexUI mobIndexUI = new MobIndexUI(this);
	public final UI.SettingsUI settingsUI = new UI.SettingsUI(this);   // panel pengaturan (ikon gerigi)
	public final UI.HeroSummonUI heroSummonUI = new UI.HeroSummonUI(this);
	
	
	UICommandButton btnStay;
	UICommandButton btnFollow;
	UICommandButton btnCancel;
	
	public BufferedImage setup(String imageName) {
	    BufferedImage image = null;
	    try {
	        image = ImageIO.read(
	            getClass().getResourceAsStream("/Aset/" + imageName + ".png")
	        );
	    } catch (Exception e) {
	        e.printStackTrace();
	    }
	    return image;
	}

	int pX = 100;
	int pY = 100;
	int pSpeed = 2;
	
	public GamePanel () throws IOException {
		
		ItemManager.get(); // PAKSA LOAD ITEM
		this.setFocusable(true);
		this.setPreferredSize(new Dimension(screenWidth, screenHeight));
		this.setDoubleBuffered(true);
		this.addKeyListener(KeyH);
		this.setFocusable(true);
		this.setFocusTraversalKeysEnabled(false);
		this.player = new player(this, KeyH); // Player lahir
		this.rowboat = new World.Rowboat(this);
		this.deathScreenUI = new UI.DeathScreenUI(this, player);
	    this.statUI = new PlayerStatUI(this, player);
	    this.deathTotemManager = new DeathTotemManager(this);
	    this.dreadGuardian = new DreadGuardian(this);
	    this.armorEffects = new ArmorSetEffects(this);
	    this.damagePopups = new DamagePopup(this);
	    this.fireGround = new Skill.FireGround(this);
		world = new WorldSystem();
		world.hour = 6; // sore ke malam
		mainMenu = new UI.MainMenu(this); 
		houseManager = new HouseManager(this);
		mainMenu.active = true;
		domainManager = new DomainManager(this);
		waterPortal = new World.WaterPortal(this);
		speechBubble = new Entitas.PlayerSpeechBubble(this);
		totemUI = new UI.TotemUI(this);
		SaveManager.init();
		

		
		backpack = new BackpackUI(ItemManager.inventory);
		hotbar = new UI.Hotbar(this);
		fishing = new FishingManager(this);
		miniMap = new UI.MiniMap(this);
		areaBanner = new UI.AreaBanner(this);
		potionShop = new UI.PotionShopUI(this);
		armorShop = new UI.ArmorShopUI(this);
		forge = new UI.ForgeUI(this);
		heroGacha = new UI.HeroGachaUI(this);
		heroSkillCommand = new UI.HeroSkillCommandUI(this);
		chest = new World.StorageChest(this);
		chestUI = new UI.ChestUI(this, chest);
		quests = new QuestManager();
		bountyBoard = new World.BountyBoard(this);
		raceAltar = new World.RaceAltar(this);
		bountyUI = new UI.BountyBoardUI(this);
		war = new World.WarArena(this);
		kingdomWar = new World.KingdomWar(this);
		buffBar = new UI.BuffBar(this);

		this.addMouseWheelListener(backpack);
		this.addMouseWheelListener(e -> {
		    if (chestUI != null && chestUI.visible) chestUI.handleMouseWheel(e.getWheelRotation());
		});

		this.addMouseWheelListener(e -> {
		    if (forge != null && forge.visible) forge.handleMouseWheel(e.getWheelRotation());
		});

		// ZOOM pakai scroll mouse (scroll naik = zoom in, scroll turun = zoom out).
		// Cuma jalan kalau gak ada UI yang kebuka, jadi gak bentrok sama scroll backpack/shop.
		this.addMouseWheelListener(e -> {
		    if (miniMap != null && miniMap.isExpanded()) {
		        miniMap.handleMouseWheel(e);
		    } else if (GameSettings.mouseZoom() && canZoom()) {
		        zoomBy(-e.getWheelRotation() * ZOOM_STEP);
		    }
		});

		this.addMouseWheelListener(e -> {
		    if ((miniMap == null || !miniMap.isExpanded()) && domainManager != null) {
		        domainManager.handleMerchantMouseWheel(
		            e.getWheelRotation()
		        );
		    }
		});

		// Dev Menu: scroll daftar menu
		this.addMouseWheelListener(e -> {
		    if (devMenu.visible) devMenu.handleWheel(e.getWheelRotation());
		});

		
		rain = new RainDrop[100];
		for (int i = 0; i < rain.length; i++) {
		    rain[i] = new RainDrop(screenWidth, screenHeight);
		}

		// ===== SPAWN MONSTER =====
		spawnSlime(0, 1000, 2300);

		
        spawnOrc(5,  1400, 2500);
        // Semua Golem & Golemite sekarang tinggal di domain GolemHide (lihat DomainManager.GOLEM_SPAWNS / GOLEMITE_SPAWNS)

        // 30 slime acak di area (700,2500)-(5000,5000), di luar collision.
        // Slime pakai index 15..44 (array monsters ukurannya 50).
        spawnSlimesRandom(15, 30, 700, 2500, 5000, 5000);

        // 3 serigala (slot 45-47, slime pakai 15..44). Mereka cuma ada pas malam; posisinya dicari sendiri
        // di dekat player tiap malam tiba, jadi gak perlu koordinat di sini.
        spawnWolves(45, 3);

        // 3 werewolf penghuni daratan es (slot 6-8, kosong). Muncul sendiri pas player masuk biome es. Lihat Entitas/Werewolf.java.
        spawnWerewolves(6, 3);

        // 3 wizard (penyihir api) penghuni biome terkutuk (slot 9-11, kosong). Muncul sendiri pas player masuk biome terkutuk. Lihat Entitas/Wizard.java.
        spawnWizards(9, 3);

        // 4 goblin (slot 48-51): muncul acak di dataran (plains) mana pun di sekitar player. Lihat Entitas/Goblin.java.
        for (int i = 48; i < 52; i++) monsters[i] = new Entitas.Goblin(this);

        // 30 zombie (slot 80-109): cuma muncul pas malam. Lihat Entitas/Zombie.java.
        for (int i = 80; i < 110; i++) {
            Entitas.Zombie z = new Entitas.Zombie(this);
            z.setWaveMinute(15 + (i - 80) * 8);              // 18:15 sampai ~22:00, satu per satu
            monsters[i] = z;
        }

        // 10 zombie berotot (slot 110-119): tier atas, muncul malam juga. Lihat Entitas/ZombieBerotot.java.
        for (int i = 110; i < 120; i++) {
            Entitas.ZombieBerotot z = new Entitas.ZombieBerotot(this);
            z.setWaveMinute(3 * 60 + (i - 110) * 20);        // yang berotot baru mulai 21:00
            monsters[i] = z;
        }

        // 100 mummy (slot 120-219): tersebar di gurun pasir, siang & malam. Lihat Entitas/Mummy.java.
        for (int i = 120; i < 220; i++) monsters[i] = new Entitas.Mummy(this);

        // 1 zombie juggernaut (slot 220): muncul berulang tiap malam (jeda 90-150 detik), nyembuhin diri tiap kapaknya kena. Lihat Entitas/ZombieJuggernaut.java.
        monsters[220] = new Entitas.ZombieJuggernaut(this);
        // 1 mummy juggernaut (slot 221): di gurun, tinju, tanpa kapak. Lihat Entitas/MummyJuggernaut.java.
        monsters[221] = new Entitas.MummyJuggernaut(this);
        // 1 skull juggernaut mata merah (slot 222): di biome terkutuk. Versi biasa cuma di Tomb (DomainManager).
        monsters[222] = new Entitas.RedSkullJuggernaut(this);
        // 1 troll (slot 223): di daratan biasa. Lihat Entitas/Troll.java.
        monsters[223] = new Entitas.Troll(this);

        // goblin & troll stand by di seluruh dunia (lihat Entitas/WildSpawns.java)
        Entity[] goblinPool = new Entity[100], trollPool = new Entity[25];
        for (int i = 0; i < 4; i++) goblinPool[i] = monsters[48 + i];
        for (int i = 4; i < 100; i++) goblinPool[i] = monsters[220 + i] = new Entitas.Goblin(this);   // slot 224-319
        trollPool[0] = monsters[223];
        for (int i = 1; i < 25; i++) trollPool[i] = monsters[319 + i] = new Entitas.Troll(this);      // slot 320-343
        Entity[] giantPool = new Entity[12];                                                          // slot 344-355
        for (int i = 0; i < 12; i++) giantPool[i] = monsters[344 + i] = new Entitas.WildGiant(this);
        wildSpawns = new Entitas.WildSpawns(this, goblinPool, trollPool, giantPool);

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {

                // ── PENGATURAN ── (panel terbuka menangkap semua klik; di menu utama: ikon gerigi)
                if (settingsUI.handleMousePressed(e)) return;
                if (heroSummonUI.handleMousePressed(e)) return;

                // ── DEV MENU ── (menu terbuka menelan semua klik)
                if (devMenu.handleMousePressed(e)) return;

                if (kingdomWar != null && kingdomWar.handleMousePressed(e)) return;
                // ── PERANG ── (dialog persetujuan / arena / hasil menelan semua klik)
                if (war != null && war.handleMousePressed(e)) return;

                // ── DEATH SCREEN ──
                // Harus paling atas supaya klik Respawn benar-benar diterima
                if (deathScreenUI != null && deathScreenUI.visible) {
                    deathScreenUI.handleClick(e);
                    return;
                }

                // ── PETA BESAR ── (prioritas sebelum UI/gameplay lain)
                if (miniMap != null && (miniMap.isExpanded() || !GamePanel.this.isMinimapHidden())
                        && miniMap.handleMousePressed(e)) {
                    return;
                }
 
                // ── DEATH TOTEM UI ── (SEBELUM UI lain)
                if (totemUI != null && totemUI.visible) {
                    totemUI.handleMouseClick(e);
                    return;
                }
 
                // ── PAPAN BOUNTY ──
                if (bountyUI != null && bountyUI.visible) {
                    bountyUI.handleMouseClick(e);
                    return;
                }

                // ── PETI PENYIMPANAN ──
                if (chestUI != null && chestUI.visible) {
                    chestUI.handleMouseClick(e);
                    return;
                }

                // ── POTION MERCHANT SHOP ──
                if (potionShop != null && potionShop.visible) {
                    potionShop.handleMouseClick(e);
                    return;
                }

                // ── GACHA PAHLAWAN ──
                if (heroGacha != null && heroGacha.visible) {
                    heroGacha.handleMouseClick(e);
                    return;
                }

                // ── FORGE ──
                if (forge != null && forge.visible) {
                    forge.handleMouseClick(e);
                    return;
                }

                // ── ARMOR MERCHANT SHOP ──
                if (armorShop != null && armorShop.visible) {
                    armorShop.handleMouseClick(e);
                    return;
                }

                // ── DARK MERCHANT SHOP ──
                if (domainManager != null
                        && domainManager.darkMerchant != null
                        && domainManager.darkMerchant.isShopOpen()) {

                    domainManager.handleMerchantMouseClick(e);
                    return;
                }

                // ── HOTBAR ── (klik slot = pakai item, klik kanan = kosongin; juga biar gak nonjok)
                if (hotbar != null && hotbar.handleMousePressed(e)) {
                    return;
                }
 
                // ── PLAYER STAT UI ──
                if (statUI != null && statUI.visible) {
                    statUI.handleClick(e);
                    return;
                }
 
                // ── MOB INDEX UI ──
                if (mobIndexUI != null && mobIndexUI.visible) {
                    mobIndexUI.handleMouseClick(e, GamePanel.this);
                    return;
                }
 
                // ── BACKPACK ──
                if (backpack != null && backpack.visible) {
                    backpack.handleMouseClick(e, GamePanel.this);
                    return;
                }
 
                // ── DEV MODE ── Ctrl + klik kiri = teleport ke titik yang diklik
                if (devMode.handleWorldClick(e)) {
                    return;
                }

                // ── MANCING ── (pancingan lagi dipegang: klik = lempar / tarik, bukan nonjok)
                if (fishing != null && fishing.handleClick(e)) {
                    return;
                }

                // ── PERINTAH SKILL PAHLAWAN ── (pilih pahlawan -> pilih skill -> arahkan titik)
                if (heroSkillCommand != null && heroSkillCommand.handleMousePressed(e)) {
                    return;
                }

                // ── PUNCH ──
                if (e.getButton() == MouseEvent.BUTTON1) {
                    if (player.isNotPunching()) {
                        player.startPunch();
                    }
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                settingsUI.handleMouseReleased(e);
                // lepas klik: selesaiin drag & drop ke hotbar (kalau lagi ada)
                if (miniMap != null) miniMap.handleMouseReleased(e);
                // drag & drop antar kotak backpack: harus SEBELUM hotbar, soalnya hotbar mereset status drag
                if (backpack != null) backpack.handleMouseReleased(e, GamePanel.this);
                if (hotbar != null) hotbar.handleMouseReleased(e);
            }
        });

		// NEW: Mouse hover — SEBELUMNYA GAK PERNAH DI-REGISTER, makanya hover buat
		// detail item BackpackUI, hover TotemUI, dan hover tombol inspect NPC gak pernah jalan.
		addMouseMotionListener(new MouseAdapter() {
		    @Override
		    public void mouseMoved(MouseEvent e) {
		        GamePanel.this.mouseX = e.getX();
		        GamePanel.this.mouseY = e.getY();
		        GamePanel.this.mouseMoved(e);
		    }

		    @Override
		    public void mouseDragged(MouseEvent e) {
		        GamePanel.this.mouseX = e.getX();
		        GamePanel.this.mouseY = e.getY();
                if (settingsUI.visible) { settingsUI.handleMouseDragged(e); return; }
		        // Saat peta besar terbuka, drag digunakan untuk menggeser peta.
		        if (miniMap != null && miniMap.handleMouseDragged(e)) return;
		        // seret item dari backpack / antar slot hotbar
		        if (hotbar != null) hotbar.handleMouseDragged(e);
		    }
		});

		
		KeyH.gp  = this;
        mainMenu.musicOn = GameSettings.musicEnabled();
        mainMenu.sfxOn = GameSettings.sfxEnabled();
        music.setMusicEnabled(mainMenu.musicOn);
        music.setSfxEnabled(mainMenu.sfxOn);
        syncAudioSettings();
	}

	
	// Serigala: cuma muncul pas malam (jam 18:00-05:59). Lihat Entitas/Wolf.java.
	private void spawnWolves(int startIndex, int count) {
	    for (int i = 0; i < count; i++) {
	        monsters[startIndex + i] = new Entitas.Wolf(this);
	    }
	}

	// Werewolf: penghuni daratan es, muncul sendiri pas player masuk biome es. Lihat Entitas/Werewolf.java.
	private void spawnWerewolves(int startIndex, int count) {
	    for (int i = 0; i < count; i++) {
	        monsters[startIndex + i] = new Entitas.Werewolf(this);
	    }
	}

	// Wizard: penyihir api penghuni biome terkutuk, muncul sendiri pas player masuk biome terkutuk. Lihat Entitas/Wizard.java.
	private void spawnWizards(int startIndex, int count) {
	    for (int i = 0; i < count; i++) {
	        monsters[startIndex + i] = new Entitas.Wizard(this);
	    }
	}

	
	
	public enum GameState {
	    OUTSIDE,
	    INSIDE,
	    DIALOG,
	    DOMAIN
	    }

	public GameState gameState = GameState.OUTSIDE;

	// ── Isolasi dunia luar ──
	// monsters[], npc[], breakables & objCol itu isinya dunia LUAR (koordinat dunia luar, cuma di-update/digambar pas OUTSIDE).
	// Pas player di dalam rumah / domain, isinya tetap ada di memori. Kalau kode collision/serangan/skill masih nge-loop
	// array itu, player nabrak/mukul/ngincar benda tak terlihat yang koordinatnya kebetulan sama dengan interior domain.
	private static final Entity[] NO_ENTITIES = new Entity[0];

	/** True kalau yang aktif sekarang dunia luar (bukan interior rumah / domain). */
	public boolean inOutsideWorld() {
	    return gameState == GameState.OUTSIDE || gameState == GameState.DIALOG;
	}

	/** Monster dunia luar yang valid buat dicek sekarang; kosong kalau lagi di rumah / domain. */
	public Entity[] outsideMonsters() {
	    return inOutsideWorld() ? monsters : NO_ENTITIES;
	}

	/** NPC dunia luar yang valid buat dicek sekarang; kosong kalau lagi di rumah / domain. */
	public Entity[] outsideNpcs() {
	    return inOutsideWorld() ? npc : NO_ENTITIES;
	}

	public void setupGame() {
	    if (miniMap != null) miniMap.resetExplored(); // new game / load game mulai dengan peta belum dijelajahi (load mengisinya lagi dari save)
	    AS.setObject();
	    World.DesertTemple.registerCollisions(this);
	    bahan.EnemyCastle.registerCollisions(this);
	    bahan.Village.registerCollisions(this);     // desa-desa tim baik: collision rumah / pagar dll, pohon lama di dusun peta lama dibuang
	    bahan.RoyalCastle.registerCollisions(this); // Istana Kerajaan: tembok istana, kios, menara, pagar jembatan // kuil di biome gurun (gambarnya dari chunk, collision-nya di sini)
	    Entitas.GiantSlash.clear();
	    Entitas.UltCutin.clear();
	    elfFolk = Entitas.ElfVillager.spawnAll(this);
	    marketFolk = Entitas.MarketFolk.spawnAll(this);
	    townsfolk = Entitas.Townsfolk.spawnAll(this);
	    guardians = Entitas.Guardian.spawnAll(this); // penjaga keliling peta, spawn di tempat acak
	    guardians.addAll(Entitas.Guardian.spawnHostile(this)); // tentara musuh (Guardian merah) di daratan selatan sungai
	    guardians.addAll(Entitas.Guardian.spawnCastle(this)); // pengawal istana: berdiri diam di posnya di Istana Kerajaan
	    guardians.addAll(Entitas.Guardian.spawnEnemy(this)); // pasukan Kerajaan Musuh
	    guardians.addAll(Entitas.Guardian.spawnTownPatrol(this)); // penjaga keliling lingkar desa
	    horse = new World.Horse(this); // diletakkan di samping player pada update pertama di dunia luar
	    heroRoster.reset();   // semua hero, termasuk Hellflame, muncul setelah didapat dari gacha Seraphine
	    castleNightRaid = new World.CastleNightRaid(this);

	    setupDialogs();

	    AS.setNPC();

	    potionMerchant = new PotionMerchant(this);
	    potionMerchant.initDialog();
	    npc[3] = potionMerchant;

	    armorMerchant = new ArmorMerchant(this);
	    armorMerchant.initDialog();
	    npc[4] = armorMerchant;

	    heroKeeper = new Entitas.HeroGachaKeeper(this);
	    heroKeeper.initDialog();
	    // Sword Taoist muncul setelah didapat dari gacha (HeroRoster)
	    npc[5] = heroKeeper;

	    mainMenu.active = true;                        // matiin main menu
	   // domainManager.forceEnterDomain("Tomb");         // langsung masuk domain
	}
	
	// ===================== ZOOM: logic =====================

	/** Zoom boleh dipakai cuma pas lagi main di luar & gak ada UI/dialog yang kebuka. */
	public boolean canZoom() {
	    if (mainMenu != null && mainMenu.active) return false;
	    if (settingsUI.visible) return false;
	    if (heroSummonUI.visible) return false;
	    if (devMenu.visible) return false;
	    if (isSkillVActive()) return false; // zoom lagi dikendalikan skill
	    if (war != null && war.isActive()) return false; // lagi perang / dialog perang
	    if (chatMode || dialogOn || inspectOn) return false;
	    if (backpack != null && backpack.visible) return false;
	    if (statUI != null && statUI.visible) return false;
	    if (mobIndexUI != null && mobIndexUI.visible) return false;
	    if (totemUI != null && totemUI.visible) return false;
	    if (potionShop != null && potionShop.visible) return false;
	    if (armorShop != null && armorShop.visible) return false;
	    if (forge != null && forge.visible) return false;
	    if (heroGacha != null && heroGacha.visible) return false;
	    if (chestUI != null && chestUI.visible) return false;
	    if (bountyUI != null && bountyUI.visible) return false;
	    if (deathScreenUI != null && deathScreenUI.visible) return false;
	    // di dalam domain: jangan zoom kalau lagi buka shop / dialog merchant / konfirmasi boss
	    if (gameState == GameState.DOMAIN && domainManager != null) {
	        DarkMerchant dm = domainManager.darkMerchant;
	        if (dm != null && (dm.isShopOpen() || dm.isInDialog())) return false;
	        if (domainManager.isBossConfirmOpen()) return false;
	    }
	    return true;
	}

	/** Ubah zoom tujuan (delta positif = zoom in, negatif = zoom out). */
	public void zoomBy(float delta) {
	    setTargetZoom(targetZoom + delta);
	}

	public void setTargetZoom(float z) {
	    z = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, z));
	    targetZoom = Math.round(z * 100f) / 100f;   // rapihin biar gak ada 1.0999999
	    zoomHintTimer = 60;                          // ~1.5 detik (FPS 40)
	}

	public void resetZoom() {
	    setTargetZoom(GameSettings.defaultZoom());
	}

    public void setDefaultZoom(float value) {
        float z = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, value));
        GameSettings.saveFloat("zoom.default", z);
        setTargetZoom(z);
    }

	/** Sama kayak setTargetZoom, tapi tanpa munculin hint "Zoom: x%" (dipakai skill sinematik, mis. SkillV). */
	public void setTargetZoomSilent(float z) {
	    setTargetZoom(z);
	    zoomHintTimer = 0;
	}

	/** SkillV lagi jalan (input & interaksi dikunci). */
	public boolean isSkillVActive() {
	    return player != null && player.skillManager != null && player.skillManager.isSkillVActive();
	}

	/** SkillV lagi nge-freeze dunia: monster, NPC, dan minion berhenti update. */
	public boolean isWorldFrozen() {
	    return player != null && player.skillManager != null && player.skillManager.isWorldFrozen();
	}

	/** Dipanggil tiap frame: zoom jalan pelan-pelan ke targetZoom (smooth). */
	private void updateZoom() {
	    float diff = targetZoom - zoom;
	    if (Math.abs(diff) < 0.002f) zoom = targetZoom;
	    else zoom += diff * 0.25f;
	    if (zoomHintTimer > 0) zoomHintTimer--;
	}

	/** Zoom yang beneran dipakai render (sama di luar, rumah, dan domain). */
	public float renderZoom() {
	    return zoom;
	}

	// Batas area yang kelihatan (dalam koordinat layar SEBELUM di-zoom).
	// Kalau zoom out (<1), area yang kelihatan lebih luas dari layar asli,
	// jadi pengecekan "di luar layar → skip gambar" harus pakai batas ini,
	// kalau nggak, objek di pinggir bakal ilang pas zoom out.
	// Pas zoom in (>=1) hasilnya sama persis kayak sebelumnya (0 .. screenWidth).
	// Semua koordinat layar "pra-zoom" di kode gambar dihitung relatif ke player: layarX = duniaX - player.x + player.screenX.
	// Kalau kamera sedang berhenti di ujung dunia (lihat camX()), seluruh dunia digeser sebesar camOffsetX() / camOffsetY()
	// lewat applyWorldZoom(), jadi batas yang kelihatan untuk culling ikut bergeser dengan angka yang sama.
	private int rawViewMinX() {
	    return Math.min(0, (int) Math.floor(screenWidth / 2.0 - screenWidth / (2.0 * renderZoom())));
	}
	private int rawViewMaxX() {
	    return Math.max(screenWidth, (int) Math.ceil(screenWidth / 2.0 + screenWidth / (2.0 * renderZoom())));
	}
	private int rawViewMinY() {
	    return Math.min(0, (int) Math.floor(screenHeight / 2.0 - screenHeight / (2.0 * renderZoom())));
	}
	private int rawViewMaxY() {
	    return Math.max(screenHeight, (int) Math.ceil(screenHeight / 2.0 + screenHeight / (2.0 * renderZoom())));
	}
	public int viewMinX() { return rawViewMinX() - camOffsetX(); }
	public int viewMaxX() { return rawViewMaxX() - camOffsetX(); }
	public int viewMinY() { return rawViewMinY() - camOffsetY(); }
	public int viewMaxY() { return rawViewMaxY() - camOffsetY(); }

	/**
	 * Titik dunia (px) yang ada di posisi player.screenX di layar (dunia luar). Biasanya sama dengan player.x, tapi
	 * kamera berhenti di ujung dunia (biome terkutuk): player terus berjalan ke arah tepi layar sementara kamera diam.
	 * Memperhitungkan zoom, jadi yang terlihat tidak pernah melewati tepi dunia.
	 */
	public int camX() {
	    int w = bahan.WorldGen.WORLD_COLS * tileSize;
	    int lo = player.screenX - rawViewMinX();
	    int hi = w + player.screenX - rawViewMaxX();
	    if (lo >= hi) return (lo + hi) / 2;          // dunia lebih sempit dari layar
	    return Math.max(lo, Math.min(hi, player.x));
	}

	public int camY() {
	    int h = bahan.WorldGen.WORLD_ROWS * tileSize;
	    int lo = player.screenY - rawViewMinY();
	    int hi = h + player.screenY - rawViewMaxY();
	    if (lo >= hi) return (lo + hi) / 2;
	    return Math.max(lo, Math.min(hi, player.y));
	}

	/** Berapa piksel dunia digeser dari "player di tengah layar" (0 di mana-mana kecuali dunia luar dekat ujung dunia). */
	public int camOffsetX() {
	    if (gameState != GameState.OUTSIDE || player == null) return 0;
	    return player.x - camX();
	}

	public int camOffsetY() {
	    if (gameState != GameState.OUTSIDE || player == null) return 0;
	    return player.y - camY();
	}

	/**
	 * Pasang transform zoom (pivot = tengah layar = posisi player), plus geseran kamera di ujung dunia (dunia luar).
	 * Balikin transform lama; setelah selesai gambar dunia, panggil g2.setTransform(hasilnya)
	 * supaya UI digambar di layar normal (gak ikut ke-zoom).
	 */
	public AffineTransform applyWorldZoom(Graphics2D g2) {
	    AffineTransform previous = g2.getTransform();
	    float z = renderZoom();
	    if (z != 1.0f) {
	        g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
	        g2.setRenderingHint(java.awt.RenderingHints.KEY_FRACTIONALMETRICS, java.awt.RenderingHints.VALUE_FRACTIONALMETRICS_ON);
	        double cx = screenWidth / 2.0;
	        double cy = screenHeight / 2.0;
	        g2.translate(cx, cy);
	        g2.scale(z, z);
	        g2.translate(-cx, -cy);
	    }
	    int ox = camOffsetX(), oy = camOffsetY();
	    if (ox != 0 || oy != 0) g2.translate(ox, oy);
	    return previous;
	}

	/** Konversi koordinat mouse layar ke koordinat dunia; membalik zoom dan geseran kamera dunia luar. */
	public int screenToWorldX(int screenX) {
	    double raw = screenWidth / 2.0 + (screenX - screenWidth / 2.0) / renderZoom();
	    return (int) Math.round(player.x + raw - player.screenX - camOffsetX());
	}

	public int screenToWorldY(int screenY) {
	    double raw = screenHeight / 2.0 + (screenY - screenHeight / 2.0) / renderZoom();
	    return (int) Math.round(player.y + raw - player.screenY - camOffsetY());
	}

	/** Konversi koordinat dunia ke layar logis; dipakai untuk menempelkan menu skill ke pahlawan. */
	public int worldToScreenX(int worldX) {
	    double raw = worldX - player.x + player.screenX + camOffsetX();
	    return (int) Math.round(screenWidth / 2.0 + (raw - screenWidth / 2.0) * renderZoom());
	}

	public int worldToScreenY(int worldY) {
	    double raw = worldY - player.y + player.screenY + camOffsetY();
	    return (int) Math.round(screenHeight / 2.0 + (raw - screenHeight / 2.0) * renderZoom());
	}

	/** Indikator "Zoom: 150%" di sisi kiri (di bawah HUD kiri), muncul sebentar tiap zoom diubah. */
	private void drawZoomHint(Graphics2D g2) {
	    if (zoomHintTimer <= 0) return;
	    String txt = "Zoom: " + Math.round(targetZoom * 100f) + "%";
	    g2.setFont(new Font("Arial", Font.BOLD, 13));
	    int w = g2.getFontMetrics().stringWidth(txt);
	    int x = LEFT_HUD_X;
	    int y = leftHudBottom + 8;
	    g2.setColor(new Color(0, 0, 0, 150));
	    g2.fillRoundRect(x - 8, y - 15, w + 16, 22, 10, 10);
	    g2.setColor(Color.WHITE);
	    g2.drawString(txt, x, y);
	}

	private java.awt.image.BufferedImage skyGlowStrip, groundStrip;

	/** Gradasi vertikal selebar 1 px, direntangkan waktu digambar. */
	private static java.awt.image.BufferedImage gradientStrip(float y1, float y2, Color c1, Color c2, int height) {
	    java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
	    Graphics2D g = img.createGraphics();
	    g.setPaint(new GradientPaint(0, y1, c1, 0, y2, c2));
	    g.fillRect(0, 0, 1, height);
	    g.dispose();
	    return img;
	}

	public void drawSunsetOverlay(Graphics2D g2) {
	    if (!sunsetMode) return;
	    // di biome es cahaya senja oranye diredam (suasananya biru-putih, bukan oranye)
	    float si = sunsetIntensity * (1f - 0.8f * snow.intensity()) * (1f - 0.85f * curse.intensity());

	    // Base warm amber overlay
	    Composite old = g2.getComposite();
	    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, si));
	    g2.setColor(new Color(180, 90, 10)); // amber-oranye
	    g2.fillRect(0, 0, screenWidth, screenHeight);

	    // Top sky glow (lebih oranye di atas)
	    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, si * 0.6f));
	    if (skyGlowStrip == null) {
	        skyGlowStrip = gradientStrip(0, screenHeight / 2, new Color(210, 100, 20, 200), new Color(160, 70, 0, 0), screenHeight / 2);
	        groundStrip = gradientStrip(screenHeight * 0.6f, screenHeight, new Color(80, 30, 0, 0), new Color(60, 20, 0, 180), screenHeight);
	    }
	    g2.drawImage(skyGlowStrip, 0, 0, screenWidth, screenHeight / 2, null);

	    // Bottom shadow (bawah lebih gelap coklat)
	    g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, si * 0.4f));
	    g2.drawImage(groundStrip, 0, 0, screenWidth, screenHeight, null);

	    g2.setComposite(old);
	}
	
	
	
	private void spawnSlime(int index, int worldX, int worldY) {
	    Entitas.monster slime = new Entitas.monster(this);

	    slime.x = worldX;
	    slime.y = worldY;

	    slime.spawnX = worldX;
	    slime.spawnY = worldY;

	    // 🔥 PERBAIKI & BESARIN AREA
	    int range = 400; // sebelumnya 200 → sekarang lebih luas

	    slime.wanderArea = new Rectangle(
	        worldX - range,
	        worldY - range,
	        range * 2,
	        range * 2
	    );

	    monsters[index] = slime;
	}
	
	// Spawn 'count' slime di posisi acak dalam area (minX,minY)-(maxX,maxY), mulai dari monsters[startIndex].
	// Posisi ditolak kalau hitbox slime (+ jarak aman) nabrak collision dunia (objCol) atau monster lain.
	private void spawnSlimesRandom(int startIndex, int count, int minX, int minY, int maxX, int maxY) {
	    java.util.Random rnd = new java.util.Random();
	    Entitas.monster probe = new Entitas.monster(this); // cuma buat ambil ukuran hitbox slime
	    int margin = tileSize / 2; // jarak aman dari collision & monster lain

	    int spawned = 0;
	    int attempts = 0;
	    while (spawned < count && attempts < count * 200) {
	        attempts++;

	        int x = minX + rnd.nextInt(maxX - minX + 1);
	        int y = minY + rnd.nextInt(maxY - minY + 1);

	        Rectangle box = new Rectangle(
	            x + probe.solidArea.x - margin,
	            y + probe.solidArea.y - margin,
	            probe.solidArea.width + margin * 2,
	            probe.solidArea.height + margin * 2
	        );

	        boolean blocked = false;

	        for (Rectangle r : objCol.objects.near(box)) {
	            if (box.intersects(r)) { blocked = true; break; }
	        }

	        if (!blocked) {
	            for (Entity e : monsters) {
	                if (e == null || e.solidArea == null) continue;
	                Rectangle other = new Rectangle(
	                    e.x + e.solidArea.x,
	                    e.y + e.solidArea.y,
	                    e.solidArea.width,
	                    e.solidArea.height
	                );
	                if (box.intersects(other)) { blocked = true; break; }
	            }
	        }

	        if (blocked) continue;

	        spawnSlime(startIndex + spawned, x, y);
	        spawned++;
	    }
	}

	 private void spawnOrc(int index, int worldX, int worldY) {
	        Entitas.Orc orc = new Entitas.Orc(this);
	 
	        orc.x = worldX;
	        orc.y = worldY;
	 
	        int range = 350;
	        orc.wanderArea = new java.awt.Rectangle(
	            worldX - range,
	            worldY - range,
	            range * 2,
	            range * 2
	        );
	 
	        monsters[index] = orc;
	    }

	// ===== HUD KIRI =====
	// Semua teks info ditaruh di kiri atas supaya sisi kanan bebas buat minimap.
	// Urutan (atas -> bawah): koordinat player (F3), jam, cuaca, lalu indikator zoom.
	private static final int LEFT_HUD_X = 20;
	private int leftHudBottom = 30; // batas bawah HUD kiri frame ini (dipakai drawZoomHint)

	/**
	 * @param showClock true = ikut gambar jam & cuaca (dunia luar & dalam rumah)
	 */
	public void drawLeftHud(Graphics2D g2, boolean showClock) {
	    int x = LEFT_HUD_X;
	    int y = 30;

	    // Noclip nyala = collision player mati. Selalu ditampilkan biar tidak disangka bug.
	    if (player != null && player.debugNoClip) {
	        g2.setFont(new Font("Consolas", Font.BOLD, 14));
	        g2.setColor(new Color(255, 170, 40));
	        g2.drawString("NOCLIP ON  (F6 = matikan)", x, y);
	        y += 22;
	    }

	    if (showDebug) {
	        g2.setFont(new Font("Consolas", Font.PLAIN, 14));
	        g2.setColor(Color.WHITE);
	        g2.drawString("PLAYER WORLD COORD", x, y);
	        y += 18;
	        g2.drawString("X : " + player.x, x, y);
	        y += 18;
	        g2.drawString("Y : " + player.y, x, y);
	        y += 24; // jarak ke blok jam
	    }

	    if (showClock) {
	        g2.setFont(new Font("Arial", Font.BOLD, 13));
	        g2.setColor(Color.RED);
	        g2.drawString(world.getTimeString(), x, y);
	        y += 18;
	        g2.drawString("Weather: " + (world.isRaining ? "RAIN" : "CLEAR"), x, y);
	        y += 18;
	    }

	    leftHudBottom = y;
	}

	/** Kompatibilitas: koordinat debug saja (tanpa jam/cuaca). */
	public void drawDebugInfo(Graphics2D g2) {
	    drawLeftHud(g2, false);
	}
	
	
	public void initInspectButtons() {

	    int w = 180;
	    int h = 35;
	    int x = screenWidth / 2 - w / 2;
	    int y = screenHeight / 2 - 50;

	    btnStay   = new UICommandButton(x, y, w, h, "Stay here");
	    btnFollow = new UICommandButton(x, y + 45, w, h, "Follow me");
	    btnCancel = new UICommandButton(x, y + 90, w, h, "Cancel follow");
	}

	
	public void startThread () {
		this.requestFocusInWindow();
		gameThread = new Thread(this);
		gameThread.start();
	}

	// Dipakai untuk mencegah log error yang sama tercetak 40x per detik
	private String lastErrorKey = null;

	@Override
	public void run() {
		double drawInterval = 1000000000.0 / FPS;
		double delta = 0;
		long lastTime = System.nanoTime();
		long frameInterval = 1000000000L / MAX_FPS;
		long nextFrame = lastTime;

		while (gameThread != null) {
			long currentTime = System.nanoTime();
			delta += (currentTime - lastTime) / drawInterval;
			lastTime = currentTime;

			if (delta >= 1) {
				try {
					// update() dijalankan di thread UI (EDT) supaya tidak balapan dengan
					// paintComponent() dan event keyboard/mouse yang juga jalan di EDT.
					SwingUtilities.invokeAndWait(this::update);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				} catch (InvocationTargetException e) {
					Throwable t = e.getCause() != null ? e.getCause() : e;
					String key = t.getClass().getName() + ":" + t.getMessage();
					if (!key.equals(lastErrorKey)) {
						lastErrorKey = key;
						t.printStackTrace();
					}
				}
				delta--;
				// kalau sempat ketinggalan jauh (mis. layar freeze), jangan dikejar sekaligus
				if (delta > 5) delta = 0;
			}

			long now = System.nanoTime();
			if (now >= nextFrame) {
				repaint();
				nextFrame += frameInterval;
				if (now - nextFrame > frameInterval) nextFrame = now + frameInterval;
			} else if (delta < 1) {
				// tidur sebentar supaya tidak makan 100% satu core CPU
				try {
					Thread.sleep(1);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				}
			}
		}
	}

	/** Nyala/matikan tampilan koordinat player (tombol F3). */
	public void toggleDebug() {
		showDebug = !showDebug;
	}

	/** Nyala/matikan kotak collision + log di konsol (tombol F4). */
	public void toggleCollisionDebug() {
		boolean on = !debugCollision;
		debugCollision = on;
		Log.enabled = on;
		if (domainManager != null) domainManager.showCollisionDebug = on;
	}

	/** Nyala/matikan noclip: player tembus semua collision (tombol F6). Indikatornya tampil di HUD kiri atas. */
	public void toggleNoClip() {
		if (player != null) player.debugNoClip = !player.debugNoClip;
	}

	public void play() throws LineUnavailableException {
	//	playMusic(0);
		
	}
	
	public boolean isSfxEnabled() {
        return music != null && music.isSfxEnabled() && (mainMenu == null || mainMenu.sfxOn);
    }

    public void playSE(String fileName) {
        if (isSfxEnabled()) music.playSE(fileName);
    }
    public void playSE(String fileName, float volume) {
        if (isSfxEnabled()) music.playSE(fileName, volume);
    }

    /**
     * Suara yang punya posisi di dunia (ayunan pedang / kapak NPC dan pahlawan): hanya terdengar kalau titik
     * (worldX, worldY) ada di dalam layar player (+1 tile). Pertarungan di luar layar tidak bersuara.
     */
    public boolean isOnScreenWorld(int worldX, int worldY) {
        if (player == null || !inOutsideWorld()) return false;
        int m = tileSize;
        int sx = worldToScreenX(worldX), sy = worldToScreenY(worldY);
        return sx >= -m && sx <= screenWidth + m && sy >= -m && sy <= screenHeight + m;
    }

    public void playSEAt(int worldX, int worldY, String fileName) {
        if (isOnScreenWorld(worldX, worldY)) playSE(fileName);
    }
    public void playSEAt(int worldX, int worldY, String fileName, float volume) {
        if (isOnScreenWorld(worldX, worldY)) playSE(fileName, volume);
    }
    /** Sama, posisi diambil dari titik tengah badan entitas. */
    public boolean isOnScreenWorld(Entity e) {
        return e != null && isOnScreenWorld(e.x + e.solidArea.x + e.solidArea.width / 2, e.y + e.solidArea.y + e.solidArea.height / 2);
    }
    public void playSEAt(Entity e, String fileName) {
        if (isOnScreenWorld(e)) playSE(fileName);
    }
    public void playSEAt(Entity e, String fileName, float volume) {
        if (isOnScreenWorld(e)) playSE(fileName, volume);
    }

    public void setMasterVolume(int value) {
        music.setMasterVolume(value);
        syncAudioSettings();
        refreshMusic();
    }
    public void setMusicVolume(int value) {
        music.setMusicVolume(value);
        refreshMusic();
    }
    public void setSfxVolume(int value) {
        music.setSfxVolume(value);
        syncAudioSettings();
    }
    public void setMusicEnabled(boolean enabled) {
        if (mainMenu != null) mainMenu.musicOn = enabled;
        music.setMusicEnabled(enabled);
        refreshMusic();
    }
    public void setSfxEnabled(boolean enabled) {
        if (mainMenu != null) mainMenu.sfxOn = enabled;
        music.setSfxEnabled(enabled);
        syncAudioSettings();
    }
    private static float percentDb(int value) {
        return value <= 0 ? -80f : (float) (20.0 * Math.log10(value / 100.0));
    }

    public float sfxVolumeOffsetDb() {
        return isSfxEnabled() ? percentDb(GameSettings.masterVolume())
                + percentDb(GameSettings.sfxVolume()) - percentDb(85) : -80f;
    }

    private void syncAudioSettings() {
        boolean on = isSfxEnabled();
        float offset = sfxVolumeOffsetDb();
        SFX.HorseSfx.configure(on, offset);
        SFX.SoundManager.configureAudio(on, offset);
        FishingSfx.configureAudio(on, offset);
        Weapon.configureAudio(on, offset);
        if (!on && mainMenu != null) mainMenu.stopTransientSounds();
    }
    public void refreshMusic() {
        lastTrack = null;
        if (music != null) updateMusic();
    }

	// ===== NEW: BGM state machine =====
	// Cek state musik saat ini, kalau beda dari state terakhir, ganti track.
	private String lastTrack = null;

	private void updateMusic() {
	    String track;

	    if (mainMenu != null && mainMenu.isOpening()) {
	        if (music != null && music.isPlaying()) music.stop();
	        lastTrack = null;
	        return;
	    }
	    if ((mainMenu != null && !mainMenu.musicOn) || !music.isMusicEnabled()) {
	        if (music != null && music.isPlaying()) music.stop();
	        lastTrack = null;
	        return;
	    }

	    if (mainMenu.active && !mainMenu.isFadingIn()) {
	        track = MUSIC_MENU;
	    } else if (gameState == GameState.DOMAIN) {
	        if ("GolemHide".equals(domainManager.getActiveDomainId())) {
	            track = MUSIC_GOLEM_HIDE;
	        } else if (domainManager.isWaterDomain()) {
	            track = MUSIC_WATER_DOMAIN;
	        } else {
	            track = MUSIC_DOMAIN; // Tomb
	        }
	    } else if (gameState == GameState.INSIDE) {
	        track = World.DesertTemple.ID.equals(houseManager.activeHouseId()) ? MUSIC_TEMPLE : MUSIC_INSIDE;
	    } else {
	        // dunia luar: musik ngikut area terakhir yang diumumkan banner (dataran / laut / es)
	        switch (areaBanner != null ? areaBanner.outdoorArea() : UI.AreaBanner.Area.PLAINS) {
	            case SEA: track = MUSIC_SEA; break;
	            case ICE: track = MUSIC_ICE; break;
	            case CURSED: track = MUSIC_CURSED; break;
	            case DESERT: track = MUSIC_DESERT; break;
	            default:  track = MUSIC_OUTSIDE;
	        }
	    }

	    if (!track.equals(lastTrack)) {
	        music.play(track);
	        lastTrack = track;
	    }
	}
	
	public void drawDarkOverlay(Graphics2D g2) {

	    if (!darkMode) return;

	    Composite old = g2.getComposite();

	    g2.setComposite(
	        AlphaComposite.getInstance(
	            AlphaComposite.SRC_OVER,
	            darknessAlpha / 255f
	        )
	    );

	    // malam di biome es: gelapnya condong ke biru tua, bukan hitam polos
	    float sk = snow.intensity();
	    float ck = curse.intensity();   // malam di biome terkutuk: gelapnya condong ke ungu tua
	    if (ck > 0.01f) g2.setColor(new Color((int) (22 * ck), (int) (4 * ck), (int) (40 * ck)));
	    else
	    g2.setColor(sk < 0.01f ? Color.BLACK : new Color((int) (6 * sk), (int) (16 * sk), (int) (46 * sk)));
	    g2.fillRect(0, 0, screenWidth, screenHeight);

	    g2.setComposite(old);
	}

	public void drawDialog(Graphics2D g2) {
		 
	    // ← TAMBAHAN: guard null supaya tidak crash
	    if (currentNPC == null || currentNPC.currentDialog == null) {
	        dialogOn = false;
	        return;
	    }
	 
	    int x = 30;
	    int y = screenHeight - 180;
	    int width = screenWidth - 60;
	    int height = 150;
	 
	    g2.setColor(new java.awt.Color(0, 0, 0, 220));
	    g2.fillRoundRect(x, y, width, height, 30, 30);
	 
	    g2.setColor(java.awt.Color.WHITE);
	    g2.setStroke(new java.awt.BasicStroke(8));
	    g2.drawRoundRect(x, y, width, height, 30, 30);
	 
	    g2.setFont(new java.awt.Font("Dialog", java.awt.Font.BOLD, 15));
	    g2.setColor(java.awt.Color.WHITE);
	 
	    int textX = x + 25;
	    int textY = y + 45;
	 
	    drawWrappedText(g2, currentNPC.currentDialog.text, textX, textY, width - 50);
	 
	    g2.setFont(new java.awt.Font("Dialog", java.awt.Font.PLAIN, 13));
	    int optionY = y + 100;
	    for (int i = 0; i < currentNPC.currentDialog.options.size(); i++) {
	        g2.drawString(
	            (i + 1) + ". " + currentNPC.currentDialog.options.get(i).text,
	            textX, optionY
	        );
	        optionY += 24;
	    }
	}
	
	
	private void drawWrappedText(Graphics2D g2, String text, int x, int y, int maxWidth) {

	    FontMetrics fm = g2.getFontMetrics();
	    String[] words = text.split(" ");
	    String line = "";
	    int lineHeight = fm.getHeight();

	    for (String word : words) {
	        if (fm.stringWidth(line + word) > maxWidth) {
	            g2.drawString(line, x, y);
	            line = word + " ";
	            y += lineHeight;
	        } else {
	            line += word + " ";
	        }}

	    if (!line.isEmpty()) {
	        g2.drawString(line, x, y);
	    }}
	private void resetDialogKeys() {
	    KeyH.onePressed = false;
	    KeyH.twoPressed = false;
	    KeyH.threePressed = false;
	    KeyH.interactPressed = false;
	}

	private void setupDialogs() {

	    // NPC 1 : Penjaga Desa
	    DialogNode guardRoot = new DialogNode("yoo dawg, im just a freaky npc here, youre so lucky to be a player :3");
	    DialogNode guardWho = new DialogNode("Aku penjaga desa ini.");
	    DialogNode guardJob = new DialogNode("Aku jaga supaya desa tetap aman.");
	    


	    dialogMap.put("guard", guardRoot);


	    // NPC 2 : Orang Misterius 
	    DialogNode mystRoot = new DialogNode("Keep humble...");
	    DialogNode mystTruth = new DialogNode("He's our creator...");

	    mystRoot.addOption("who's Lord K?", mystTruth);
	    mystTruth.addOption("OHH...", null);

	    dialogMap.put("mystic", mystRoot);


	    // 
	    DialogNode kidRoot = new DialogNode("This world belong to lord K");


	    dialogMap.put("kid", kidRoot);
	    
	    // potion merchant (dialog-nya diatur di PotionMerchant)
	    PotionMerchant.registerDialog(this);

	    // armor merchant (dialog-nya diatur di ArmorMerchant)
	    ArmorMerchant.registerDialog(this);
	    Entitas.HeroGachaKeeper.registerDialog(this);
	}



	public void update() {
		newTick = true;
		// cut-in ultimate: semua beku dulu, ultinya keluar setelah animasinya tampil
		if (Entitas.UltCutin.holding() && !mainMenu.active) {
		    newTick = false;
		    Entitas.UltCutin.tick();
		    return;
		}
		if (heroSkillCommand != null) heroSkillCommand.update();
		if (areaBanner != null && !mainMenu.active) areaBanner.update(); // harus sebelum updateMusic(): musik ngikut area
		updateMusic(); // NEW: cek & ganti BGM sesuai state, jalan tiap frame

		if (deathScreenUI != null && player.isDeathAnimDone()) {
		    deathScreenUI.visible = true;
		}
		if (rowboat != null) rowboat.updateSummonTimer(); // timer tetap berjalan walau UI/modal sedang terbuka
		if (mainMenu.active) {
		    mainMenu.update();
		    // Selama fade-in, muat chunk awal agar dunia sudah siap terlihat di balik transisi.
		    if (mainMenu.isFadingIn() && gameState == GameState.OUTSIDE) {
		        tileM.chunks.update();
		        if (horse != null) horse.update();
		    }
		    return;
		}
		if (settingsUI.visible) return; // panel pengaturan terbuka: dunia dijeda
		if (heroSummonUI.visible) return; // pilihan hero terbuka: dunia dijeda
		if (devMenu.visible) return;    // Dev Menu terbuka: dunia dijeda
		if (war != null && war.isActive()) { war.update(); return; } // perang / dialog perang: dunia berhenti
		if (kingdomWar != null) {
		    kingdomWar.update();
		    if (kingdomWar.isBlockingWorld()) return;
		}

		// B: panggil kapal. Hanya bisa dari dunia luar dan saat tidak ada panel/dialog aktif.
		if (KeyH.boatCallPressed) {
		    if (rowboat != null && gameState == GameState.OUTSIDE && !isWorldFrozen()
		            && !dialogOn && !inspectOn && !chatMode
		            && (backpack == null || !backpack.visible)
		            && (statUI == null || !statUI.visible)
		            && (mobIndexUI == null || !mobIndexUI.visible)
		            && (totemUI == null || !totemUI.visible)
		            && (chestUI == null || !chestUI.visible)
		            && (bountyUI == null || !bountyUI.visible)
		            && (potionShop == null || !potionShop.visible)
		            && (armorShop == null || !armorShop.visible)
		            && (forge == null || !forge.visible)
		            && (heroGacha == null || !heroGacha.visible)
		            && (deathScreenUI == null || !deathScreenUI.visible)) {
		        rowboat.requestSummon();
		    }
		    KeyH.boatCallPressed = false;
		}

		// K: buka pilihan strategi perang. Menu hanya muncul di dunia luar saat UI lain tertutup.
		if (KeyH.warPressed) {
		    if (kingdomWar != null && gameState == GameState.OUTSIDE && !isWorldFrozen()
		            && !dialogOn && !inspectOn && !chatMode
		            && (backpack == null || !backpack.visible)
		            && (statUI == null || !statUI.visible)
		            && (mobIndexUI == null || !mobIndexUI.visible)
		            && (totemUI == null || !totemUI.visible)
		            && (chestUI == null || !chestUI.visible)
		            && (bountyUI == null || !bountyUI.visible)
		            && (potionShop == null || !potionShop.visible)
		            && (armorShop == null || !armorShop.visible)
		            && (forge == null || !forge.visible)
		            && (heroGacha == null || !heroGacha.visible)
		            && (deathScreenUI == null || !deathScreenUI.visible)) {
		        kingdomWar.openMenu();
		    }
		    KeyH.warPressed = false;
		}

		updateZoom(); // smooth zoom in/out
		if (gameState == GameState.OUTSIDE) {
		    tileM.chunks.update();                 // muat / buang chunk peta di sekitar player
		    snow.setHeavy(world.isRaining);        // hujan di biome es = badai salju
		    snow.update();
		    curse.update();
		    electro.update();
		    if (miniMap != null) miniMap.update();  // buka area peta di sekitar player (penjelajahan)
		}
		if (hotbar != null) hotbar.update(); // efek kedip slot hotbar

		// SkillV lagi jalan: dialog / inspect NPC / buka peti / pintu & keluar domain (E, ESC) dikunci biar skill gak ke-pause
		if (isSkillVActive()) {
		    KeyH.interactPressed = false;
		    KeyH.inspectPressed = false;
		    KeyH.escPressed = false;
		}

		// TOKO POTION KEBUKA → dunia berhenti (buff juga ikut berhenti), cuma ESC yang diproses
		if (potionShop != null && potionShop.visible) {
		    potionShop.update();
		    // panel lain gak boleh kebuka bareng toko
		    KeyH.yPressed = false;
		    KeyH.tabPressed = false;
		    KeyH.mPressed = false;
		    return;
		}

		// GACHA PAHLAWAN KEBUKA → sama kayak toko
		if (heroGacha != null && heroGacha.visible) {
		    heroGacha.update();
		    KeyH.yPressed = false;
		    KeyH.tabPressed = false;
		    KeyH.mPressed = false;
		    return;
		}

		// FORGE KEBUKA → sama kayak toko
		if (forge != null && forge.visible) {
		    forge.update();
		    KeyH.yPressed = false;
		    KeyH.tabPressed = false;
		    KeyH.mPressed = false;
		    return;
		}

		// TOKO ARMOR KEBUKA → sama: dunia berhenti, cuma ESC yang diproses
		if (armorShop != null && armorShop.visible) {
		    armorShop.update();
		    KeyH.yPressed = false;
		    KeyH.tabPressed = false;
		    KeyH.mPressed = false;
		    return;
		}

		// PETI KEBUKA → dunia berhenti, cuma ESC / klik yang diproses
		if (chestUI != null && chestUI.visible) {
		    chest.update();
		    chestUI.update();
		    KeyH.yPressed = false;
		    KeyH.tabPressed = false;
		    KeyH.mPressed = false;
		    return;
		}

		// PAPAN BOUNTY KEBUKA → dunia berhenti, cuma ESC / klik yang diproses
		if (bountyUI != null && bountyUI.visible) {
		    bountyUI.update();
		    KeyH.yPressed = false;
		    KeyH.tabPressed = false;
		    KeyH.mPressed = false;
		    return;
		}

		world.update();
		// Di bagian update(), setelah world.update()
		int hour = world.hour;

		float targetSunset;
		if (hour >= 6 && hour <= 19) {
		    targetSunset = 0.2f;
		} else {
		    targetSunset = 0.06f; // malam tetap ada sedikit warm tone, gak ilang total
		}

		// Transisi pelan-pelan, mirip darknessAlpha
		float step = 0.001f; // makin kecil = makin lambat transisinya
		if (sunsetIntensity < targetSunset) {
		    sunsetIntensity = Math.min(sunsetIntensity + step, targetSunset);
		} else if (sunsetIntensity > targetSunset) {
		    sunsetIntensity = Math.max(sunsetIntensity - step, targetSunset);
		}

		sunsetMode = sunsetIntensity > 0.01f;
		
		// UPDATE MONSTER (HANYA SAAT OUTSIDE, dan gak lagi di-freeze SkillV)
		if (gameState == GameState.OUTSIDE && !isWorldFrozen()) {
		    if (castleNightRaid != null) castleNightRaid.update();
		    for (int i = 0; i < monsters.length; i++) {
		    	if (monsters[i] != null && monsters[i].jailTicks > 0 && monsters[i].life > 0) {
		    	    monsters[i].jailTicks--;   // dijepit Ashen Prison: diam di tempat
		    	    continue;
		    	}
		    	if (monsters[i] != null) {
		    	    if (!monsters[i].isDead
		    	            || monsters[i] instanceof Entitas.Golem
		    	            || monsters[i] instanceof Entitas.Golemite
		    	            || monsters[i] instanceof Entitas.Wolf
		    	            || monsters[i] instanceof Entitas.Werewolf
		    	            || monsters[i] instanceof Entitas.Zombie
		    	            || monsters[i] instanceof Entitas.ZombieJuggernaut
		    	            || monsters[i] instanceof Entitas.Wizard
		    	            || monsters[i] instanceof Entitas.Goblin
		    	            || (monsters[i] instanceof Entitas.monster && ((Entitas.monster) monsters[i]).isDeathAnimPlaying())) {
		    	        monsters[i].update();
		    	    }
		    	}
		    }
		}

 
		// GENANGAN HUJAN: muncul pas hujan, mengering pas cerah, nyiprat kalau diinjek player / monster
		if (gameState == GameState.OUTSIDE) puddles.update(world.isRaining && snow.intensity() < 0.5f);

		int targetAlpha = world.getTargetDarkness();

		if (KeyH.yPressed) {
		    backpack.visible = !backpack.visible;
		    KeyH.yPressed = false;
		}
		// ── ESC: TotemUI prioritas pertama ──
        if (KeyH.escPressed && totemUI != null && totemUI.visible) {
            totemUI.handleEsc();
            KeyH.escPressed = false;
            return; // stop update frame ini
        }
		if (KeyH.tabPressed) { 
		    statUI.visible = !statUI.visible; // Switch true ke false atau sebaliknya
		    KeyH.tabPressed = false; // Reset agar tidak kedap-kedip
		}
		if (KeyH.mPressed) { 
		    if (miniMap != null) miniMap.toggleExpanded();
		    KeyH.mPressed = false; // Reset agar tidak kedap-kedip
		}

		// TRANSISI HALUS
		if (darknessAlpha < targetAlpha) darknessAlpha++;
		else if (darknessAlpha > targetAlpha) darknessAlpha--;

		darkMode = darknessAlpha > 0;

		// AKTIFKAN DARK MODE SAAT ADA GELAP
		darkMode = darknessAlpha > 0;


		if (world.isRaining) {
		    for (RainDrop r : rain) {
		        r.update();
		    }
		}

		if (KeyH.chatPressed) {
		    chatMode = true;
		    chatInput = "";
		    KeyH.chatPressed = false;
		}

		// CHAT MODE
		if (chatMode) {

		    // BACKSPACE
		    if (KeyH.backspacePressed && chatInput.length() > 0) {
		        chatInput = chatInput.substring(0, chatInput.length() - 1);
		        KeyH.backspacePressed = false;
		    }

		    // ENTER, KIRIM CHAT
		    if (KeyH.enterPressed) {
		        player.chatText = chatInput;
		        player.chatTimer = 120; // 3 detik (FPS 40)

		        chatInput = "";
		        chatMode = false;

		        KeyH.enterPressed = false;
		        return;
		    }

		    // INPUT KARAKTER
		    char c = KeyH.typedChar;
		    if (c >= 32 && c <= 126 && chatInput.length() < 40) {
		        chatInput += c;
		    }
		    KeyH.typedChar = 0;

		    return; // STOP GAME SAAT CHAT
		}
		
		// Di KeyHandler, tambah key F5
		// Di GamePanel.update(), tambah:
		if (KeyH.f5Pressed) {
		    SaveManager.save(this, 1); // save ke slot 1
		    KeyH.f5Pressed = false;
		}

	    //
	    // 1. SAAT DIALOG AKTIF
		if (dialogOn && currentNPC != null) {

		    //ESC SELALU BISA KELUAR
		    if (KeyH.escPressed) {
		        dialogOn = false;

		        currentNPC.isTalking = false;
		        currentNPC.talkCooldown = 80; // 2 detik (FPS 40)
		        currentNPC = null;

		        KeyH.escPressed = false;
		        resetDialogKeys();
		        return;
		    }

		    int choice = -1;
		    if (KeyH.onePressed)   choice = 0;
		    if (KeyH.twoPressed)   choice = 1;
		    if (KeyH.threePressed) choice = 2;

		    //JIKA PLAYER NEKAN ANGKA
		    if (choice != -1) {

		        //OPSI TIDAK ADA → ABAIKAN
		        if (choice >= currentNPC.currentDialog.options.size()) {
		            resetDialogKeys();
		            return;
		        }

		        //OPSI VALID
		        Entitas.DialogOption picked = currentNPC.currentDialog.options.get(choice);
		        DialogNode next = picked.next;

		        // aksi opsional dari opsi ini (mis. buka toko potion)
		        if (picked.action != null) picked.action.run();

		        if (next == null) {
		            dialogOn = false;

		            currentNPC.isTalking = false;
		            currentNPC.talkCooldown = 80; // delay jalan lagi
		            currentNPC = null;
		        } else {
		            currentNPC.currentDialog = next;
		        }

		        resetDialogKeys();
		    }

		    return; // STOP update saat dialog
		}
		//
		// INSPECT NPC (KEY I)
		if (KeyH.inspectPressed && gameState != GameState.OUTSIDE) KeyH.inspectPressed = false; // NPC cuma ada di dunia luar
		if (KeyH.inspectPressed && !dialogOn) {

		    Rectangle playerArea = player.getInteractArea();

		    for (int i = 0; i < npc.length; i++) {
		        if (npc[i] != null) {

		            if (playerArea.intersects(npc[i].getInteractArea())) {

		                inspectOn = true;
		                inspectedNPC = npc[i];

		                initInspectButtons();

		                KeyH.inspectPressed = false;
		                break;
		            }
		        }
		    }
		
		}
		if (inspectOn && inspectedNPC != null) {

		    // 1. STAY
		    if (KeyH.onePressed) {
		        inspectedNPC.npcState = Entity.NPCState.STAY;
		        inspectedNPC.followTarget = null;
		        inspectOn = false;
		    }

		    // 2. FOLLOW
		    if (KeyH.twoPressed) {
		        inspectedNPC.npcState = Entity.NPCState.FOLLOW;
		        inspectedNPC.followTarget = player;

		        // INIT TRACKING
		        inspectedNPC.lastTargetX = player.x;
		        inspectedNPC.lastTargetY = player.y;
		        inspectedNPC.followIdleTimer = 0;
		        inspectedNPC.alreadyComplained = false;


		        inspectOn = false;
		    }


		    // 3. CANCEL FOLLOW (BALIK KE IDLE)
		    if (KeyH.threePressed) {
		        inspectedNPC.npcState = Entity.NPCState.IDLE;
		        inspectedNPC.followTarget = null;
		        inspectOn = false;
		    }

		    // ESC → TUTUP PANEL
		    if (KeyH.escPressed) {
		        inspectOn = false;
		    }

		    resetDialogKeys();
		    return;
		}
	    // 2. UPDATE NORMAL
	    if (fishing != null) fishing.update(); // timer gigitan ikan (berhenti sendiri pas dialog / toko, karena return di atas)
	    if (rowboat != null) rowboat.update();
	    devMode.update();   // god mode / stamina tak terbatas (kalau Dev Mode nyala)
	    player.update();
	    if (horse != null) horse.update();
	    if (waterPortal != null) waterPortal.update(); // portal Water Domain: pemicu + animasi lompat masuk / keluar

	    if (!isWorldFrozen()) { // SkillV nge-freeze NPC juga
	        for (int i = 0; i < npc.length; i++) {
	            if (npc[i] != null) {
	                npc[i].update();
	            }
	        }
	    }

	    //
	    // 2b. PETI PENYIMPANAN: animasi + interaksi [E]
	    //
	    if (gameState == GameState.OUTSIDE && chest != null) {
		    chest.update();
		    if (chest.consumeOpenedEvent()) chestUI.open(); // animasi buka selesai -> tampilkan panel
		    if (KeyH.interactPressed && !player.isDead
		            && !backpack.visible && !statUI.visible && !mobIndexUI.visible
		            && chest.tryOpen(player)) {
		        KeyH.interactPressed = false;
		    }
	    }

	    //
	    // 2c. PAPAN BOUNTY: interaksi [E]
	    //
	    if (gameState == GameState.OUTSIDE && bountyBoard != null) {
		    if (KeyH.interactPressed && !player.isDead
		            && !backpack.visible && !statUI.visible && !mobIndexUI.visible
		            && bountyBoard.tryOpen(player)) {
		        KeyH.interactPressed = false;
		    }
	    }

	    //
	    // 2d. ALTAR RAS: interaksi [E]
	    //
	    if (gameState == GameState.OUTSIDE && raceAltar != null) {
		    if (KeyH.interactPressed && !player.isDead
		            && !backpack.visible && !statUI.visible && !mobIndexUI.visible
		            && raceAltar.tryActivate(player)) {
		        KeyH.interactPressed = false;
		    }
	    }

	    //
	    // 3. INTERAKSI NPC
	    //
	    if (KeyH.interactPressed && gameState == GameState.OUTSIDE) { // NPC cuma ada di dunia luar

	        Rectangle playerArea = player.getInteractArea();

	        for (int i = 0; i < npc.length; i++) {
	            if (npc[i] != null) {

	                Rectangle npcArea = npc[i].getInteractArea();

	                if (playerArea.intersects(npcArea)) {

	                    dialogOn = true;

	                    // beda dialog per NPC (opsional)
	                    if (i == 0) {
	                        dialogText = "yoo dawg, im just a freaky npc here, youre so lucky to be a player :3";
	                    } else if (i == 1) {
	                        dialogText = "hey Kid, keep humble...";
	                    }
	                    else if (i == 2) {
	                    	dialogText = "this world belong to Lord K";
	                    }

	                    currentNPC = npc[i];

	                    //INI YANG BIKIN NOLEH
	                    currentNPC.facePlayer(player);
	                    currentNPC.currentDialog = currentNPC.dialogRoot;
	                    currentNPC.dialogRoot = dialogMap.get(currentNPC.dialogId);
	                    currentNPC.currentDialog = currentNPC.dialogRoot;
	                    
	                    currentNPC.isTalking = true;
	                    currentNPC.imgNum = 3; // STAND
	                    currentNPC.animIndex = 0;
	                    currentNPC.imgCount = 0;


	                    KeyH.interactPressed = false;
	                    break;
	                }
	            }
	        }

	            // Guardian juga bisa diajak bicara dan disewa lewat tombol E.
	            if (KeyH.interactPressed) {
	                for (Entitas.Guardian guardian : guardians) {
	                    if (guardian == null || guardian.isDead || guardian.isHostile()) continue;
	                    if (!playerArea.intersects(guardian.getInteractArea())) continue;

	                    dialogOn = true;
	                    currentNPC = guardian;
	                    currentNPC.facePlayer(player);
	                    currentNPC.currentDialog = guardian.createDialog();
	                    currentNPC.dialogRoot = currentNPC.currentDialog;
	                    currentNPC.isTalking = true;
	                    currentNPC.imgNum = 3;
	                    currentNPC.animIndex = 0;
	                    currentNPC.imgCount = 0;
	                    KeyH.interactPressed = false;
	                    break;
	                }
	            }
	    }

	    houseManager.update();
	    domainManager.update(); 
	    heroEscort.update();   // pahlawan yang dipanggil ikut pindah ke / dari rumah & domain
	    if (!isWorldFrozen()) Entitas.UltCutin.tick();
	    if (gameState == GameState.OUTSIDE && !isWorldFrozen()) wildSpawns.tick();
	    Entitas.MonsterLevel.tick(this);
	    
	    if (deathTotemManager != null && !isWorldFrozen()) { // minion ikut berhenti pas SkillV nge-freeze dunia
            deathTotemManager.update();
        }
	    if (dreadGuardian != null && !isWorldFrozen()) {
	        dreadGuardian.update();
	    }
	    if (gameState == GameState.OUTSIDE && !isWorldFrozen()) {
	        for (Entitas.Guardian g : guardians) {
	            if (g.jailTicks > 0 && g.life > 0) { g.jailTicks--; continue; }   // dijepit Ashen Prison: diam di tempat
	            g.update();
	        }
	        Entitas.GiantSlash.updateAll(this); // tebasan raksasa Panglima Merah
	        boolean holdWarHeroes = kingdomWar != null && kingdomWar.isWaitingForOrder();
	        if (royalWizard != null && !holdWarHeroes) royalWizard.update();
	        pendekar.update();
	        if (swordTaoist != null) swordTaoist.update();
	        if (elf != null) elf.update();
	        for (Entitas.ElfVillager v : elfFolk) v.update();
	        for (Entitas.MarketFolk m : marketFolk) m.update();
	        for (Entitas.Townsfolk t : townsfolk) t.update();
	        if (knifeThrower != null) knifeThrower.update();
	        if (!holdWarHeroes) heroSparring.update();
	        if (juggernaut != null && !holdWarHeroes) juggernaut.update();
	        if (nyx != null && !holdWarHeroes) nyx.update();
	        if (hellflame != null && !holdWarHeroes) hellflame.update();
	    }
	    KeyH.juggernautCallPressed = false;   // ditekan di menu / dalam rumah = diabaikan
	    if (armorEffects != null && !isWorldFrozen()) {
	        armorEffects.update();
	    }
	    if (damagePopups != null && !isWorldFrozen()) {
	        damagePopups.update();
	    }
	    if (fireGround != null && !isWorldFrozen()) {
	        fireGround.update();   // jam & damage tanah terbakar
	    }
	    if (speechBubble != null) {
            speechBubble.update();
        }
	    if (totemUI != null) totemUI.update();

	    if (gameState == GameState.DOMAIN && KeyH.escPressed) {
	        // Kalau shop merchant lagi buka, ESC ditanganin checkMerchantInteract()
	        // bukan di sini — jadi cek dulu
	    	// ── ESC: TotemUI prioritas pertama ──
	        if (KeyH.escPressed && totemUI != null && totemUI.visible) {
	            totemUI.handleEsc();
	            KeyH.escPressed = false;
	            return; // stop update frame ini
	        }
	        DarkMerchant dm = domainManager.darkMerchant;
	        boolean merchantBusy = dm != null && (dm.isShopOpen() || dm.isInDialog());
	        if (!merchantBusy) {
	            if (domainManager.isInRoom()) domainManager.exitDomain(); // ESC cuma buat keluar boss room; domain utama keluar lewat [E]
	            KeyH.escPressed = false;
	        }
	    }
	    
	    
	    if (gameState == GameState.DOMAIN) {
	        darknessAlpha = 0;
	        darkMode = false;
	    }
	    
	     // ── TAMBAHAN 2: Trigger spawn pion saat player tekan tombol T ──
            if (KeyH.tPressed) {
                if (deathTotemManager != null) {
                    deathTotemManager.trySpawn();
                
                KeyH.tPressed = false; // reset tombol agar tidak ke-spawn berkali-kali
            }
	    }
	    // 4. LOGIKA RUMAH (TETAP)
	    if (gameState == GameState.OUTSIDE) {
	        tileM.checkHouseInteraction();
	    }

	    if (gameState == GameState.INSIDE && KeyH.escPressed) {
	        houseManager.exitHouse();   // ← pakai ini, bukan exitHouse() lama
	        KeyH.escPressed = false;
	     // ── ESC: TotemUI prioritas pertama ──
	        if (KeyH.escPressed && totemUI != null && totemUI.visible) {
	            totemUI.handleEsc();
	            KeyH.escPressed = false;
	            return; // stop update frame ini
	        }
	    }
	 // Saat INSIDE, matikan dark overlay
	    if (gameState == GameState.INSIDE) {
	        darknessAlpha = 0;
	        darkMode = false;
	    }
	    
	}


	public void enterHouse() {
	    gameState = GameState.INSIDE;

	    if (!tileM.interiorLoaded) {
	        tileM.loadInteriorFloor();
	        tileM.loadInteriorObjects();
	        tileM.interiorLoaded = true;
	    }

	    
	    player.x = tileSize * 8;
	    player.y = tileSize * 6;
	}


public void exitHouse() {
    gameState = GameState.OUTSIDE;

    // spawn di depan pintu rumah
    player.x = 1100;
    player.y = 900;
}

/** Lapisan di atas entity dunia luar: efek, angka damage, nama, pancingan, balon bicara. */
private void drawOutsideOverlays(Graphics2D g2) {
    player.transformFx.drawGlow(g2);                   // cahaya efek transformasi ras
    if (armorEffects != null) armorEffects.draw(g2);   // Ember Umbral / cincin Iron Will (dunia luar)
    if (royalWizard != null) royalWizard.drawSkyFx(g2); // meteor Eldrin
    GraveHunt.drawBursts(g2, this);
    if (damagePopups != null) damagePopups.draw(g2);   // angka damage (dunia luar)
    for (Entity n : npc) {
        if (n != null) n.drawOverhead(g2);
    }
    Graphics2D passengerOverlay = (Graphics2D) g2.create();
    if (rowboat != null && rowboat.isMounted()) {
        rowboat.applyPassengerMotion(passengerOverlay);
    } else if (horse != null && horse.isMounted()) {
        horse.applyRiderPose(passengerOverlay);   // nama / efek di atas kepala ikut duduk di kuda
    }
    player.drawOverhead(passengerOverlay);
    passengerOverlay.dispose();
    if (waterPortal != null) waterPortal.drawOverlay(g2);   // percikan + riak saat lompat / nyebur
    if (fishing != null) fishing.draw(g2); // joran + pelampung + tanda "!" pas ikan nyambar
    if (speechBubble != null) speechBubble.draw(g2);
}

private void drawDomainOverlays(Graphics2D g2) {
    player.transformFx.drawGlow(g2);                   // cahaya efek transformasi ras
    if (armorEffects != null) armorEffects.draw(g2);   // Ember Umbral / cincin Iron Will (domain)
    GraveHunt.drawBursts(g2, this);
    if (damagePopups != null) damagePopups.draw(g2);   // angka damage (domain)
    if (speechBubble != null) speechBubble.draw(g2);
    if (waterPortal != null) waterPortal.drawOverlay(g2);   // percikan + riak saat lompat / nyebur
}

/** Getaran layar saat berubah wujud. Mengembalikan transform lama untuk dipasang lagi sebelum menggambar UI. */
private AffineTransform applyShake(Graphics2D g2) {
    AffineTransform before = g2.getTransform();
    boolean shakeOn = GameSettings.screenShake();
    float amp = shakeOn ? player.transformFx.shake() : 0f;
    float punch = shakeOn ? player.transformFx.punch() : 0f;   // zoom sentakan (kebangkitan Golem)
    float slam = shakeOn && juggernaut != null ? juggernaut.shake() : 0;   // hantaman lompat Juggernaut
    int slamX = slam > 0 ? juggernaut.shakeX() : 0, slamY = slam > 0 ? juggernaut.shakeY() : 0;
    boolean meteorHit = shakeOn && royalWizard != null && inOutsideWorld() && royalWizard.shake() > 0;   // hantaman meteor Eldrin
    if (meteorHit) {
        slam += royalWizard.shake();
        slamX += royalWizard.shakeX();
        slamY += royalWizard.shakeY();
    }
    amp += slam;
    if (amp > 0.3f || punch > 0) {
        double grow = (1 + 2.0 * (amp + 1) / Math.min(screenWidth, screenHeight)) * (1 + punch);   // diperbesar sedikit supaya pinggir tidak bolong
        g2.translate(screenWidth / 2.0 + player.transformFx.shakeX() + slamX, screenHeight / 2.0 + player.transformFx.shakeY() + slamY);
        g2.scale(grow, grow);
        g2.translate(-screenWidth / 2.0, -screenHeight / 2.0);
    }
    return before;
}

// ===== Layar bisa di-resize / full screen =====
// Game tetap digambar di resolusi logis (screenWidth x screenHeight), lalu di-skala sesuai ukuran window
// dan dipusatkan (pinggir hitam kalau rasio beda). Event mouse diterjemahkan balik ke koordinat logis.
private double viewScale = 1.0;
private int viewX = 0, viewY = 0;

@Override
public void paintComponent(Graphics g) {
    tickFrame = newTick;
    newTick = false;
    int w = getWidth(), h = getHeight();
    viewScale = Math.max(0.1, Math.min(w / (double) screenWidth, h / (double) screenHeight));
    viewX = (int) Math.round((w - screenWidth * viewScale) / 2.0);
    viewY = (int) Math.round((h - screenHeight * viewScale) / 2.0);
    drawFrame();
    Graphics2D view = (Graphics2D) g.create();
    try {
        view.setColor(Color.BLACK);
        view.fillRect(0, 0, w, h);
        // Pixel-art: nearest-neighbor. Satu kali perbesaran untuk seluruh frame.
        view.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (frameScale > 1)
            view.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        view.drawImage(frameImage, viewX, viewY,
                (int) Math.round(screenWidth * viewScale), (int) Math.round(screenHeight * viewScale), null);
    } finally {
        view.dispose();
    }
    // pinggir hitam di luar area game (kalau ada kode yang mengganti clip, bagian ini tetap tertutup)
    int dw = (int) Math.round(screenWidth * viewScale), dh = (int) Math.round(screenHeight * viewScale);
    Graphics2D bars = (Graphics2D) g.create();
    bars.setColor(Color.BLACK);
    bars.fillRect(0, 0, w, Math.max(0, viewY));
    bars.fillRect(0, viewY + dh, w, Math.max(0, h - (viewY + dh)));
    bars.fillRect(0, 0, Math.max(0, viewX), h);
    bars.fillRect(viewX + dw, 0, Math.max(0, w - (viewX + dw)), h);
    bars.dispose();
}

/**
 * Gambar satu frame di resolusi asli game (768x576). Tanpa ini setiap tile, sprite, dan efek diskalakan
 * satu per satu ke ukuran window, jadi makin besar layar makin berat.
 */
private java.awt.image.VolatileImage frameImage;
/** Pengali resolusi frame yang sedang digambar (1 atau 2). */
public int frameScale = 1;

private void drawFrame() {
    java.awt.GraphicsConfiguration gc = getGraphicsConfiguration();
    int tries = 0;
    // Zoom out: frame dirender 2x lalu dikecilkan halus, jadi pixel karakter & tulisan gak ada yang kebuang.
    int ss = renderZoom() < 0.995f ? 2 : 1;
    if (frameImage != null && frameImage.getWidth() != screenWidth * ss) { frameImage.flush(); frameImage = null; }
    frameScale = ss;
    do {
        if (frameImage == null || frameImage.validate(gc) == java.awt.image.VolatileImage.IMAGE_INCOMPATIBLE)
            frameImage = createVolatileImage(screenWidth * ss, screenHeight * ss);
        Graphics2D f = frameImage.createGraphics();
        try {
            f.setColor(Color.BLACK);
            f.scale(ss, ss);
            f.fillRect(0, 0, screenWidth, screenHeight);
            f.setFont(getFont());
            f.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            f.clipRect(0, 0, screenWidth, screenHeight);
            renderGame(f);
        } finally {
            f.dispose();
        }
    } while (frameImage.contentsLost() && ++tries < 3);
}

private java.awt.event.MouseEvent toLogical(java.awt.event.MouseEvent e) {
    if (viewScale == 1.0 && viewX == 0 && viewY == 0) return e;
    int lx = (int) Math.round((e.getX() - viewX) / viewScale);
    int ly = (int) Math.round((e.getY() - viewY) / viewScale);
    if (e instanceof java.awt.event.MouseWheelEvent) {
        java.awt.event.MouseWheelEvent we = (java.awt.event.MouseWheelEvent) e;
        return new java.awt.event.MouseWheelEvent(we.getComponent(), we.getID(), we.getWhen(), we.getModifiersEx(),
                lx, ly, we.getXOnScreen(), we.getYOnScreen(), we.getClickCount(), we.isPopupTrigger(),
                we.getScrollType(), we.getScrollAmount(), we.getWheelRotation(), we.getPreciseWheelRotation());
    }
    return new java.awt.event.MouseEvent(e.getComponent(), e.getID(), e.getWhen(), e.getModifiersEx(),
            lx, ly, e.getXOnScreen(), e.getYOnScreen(), e.getClickCount(), e.isPopupTrigger(), e.getButton());
}

@Override
protected void processMouseEvent(java.awt.event.MouseEvent e) {
    super.processMouseEvent(toLogical(e));
}

@Override
protected void processMouseMotionEvent(java.awt.event.MouseEvent e) {
    super.processMouseMotionEvent(toLogical(e));
}

@Override
protected void processMouseWheelEvent(java.awt.event.MouseWheelEvent e) {
    super.processMouseWheelEvent((java.awt.event.MouseWheelEvent) toLogical(e));
}

private void renderGame(Graphics g) {
    Graphics2D g2 = (Graphics2D) g;
    if (mainMenu.active && !mainMenu.isFadingIn()) { mainMenu.draw(g2); settingsUI.draw(g2); g2.dispose(); return; }
    if (war != null && war.coversScreen()) { war.draw(g2); gfx.toast(g2); g2.dispose(); return; }   // perang: arena menutupi seluruh layar

    if (gameState == GameState.INSIDE) {
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, screenWidth, screenHeight);
        AffineTransform noShake = applyShake(g2);
        Graphics2D screen = g2;
        g2 = gfx.begin(screen);
        houseManager.draw(g2);   // zoom dunia rumah di-handle di dalam HouseManager.draw
        AffineTransform insideTx = applyWorldZoom(g2);
        if (fireGround != null) fireGround.draw(g2);   // tanah terbakar (rata di lantai, di bawah pemain)
        gfx.shadows(g2);
        List<Entity> insideList = new ArrayList<>(heroEscort.followers());   // pahlawan yang ikut masuk, diurut dengan player
        insideList.add(player);
        insideList.sort((a, b) -> a.getSortY() - b.getSortY());
        for (Entity e : insideList) e.draw(g2);
        if (!gfx.enabled()) player.transformFx.drawGlow(g2);
        if (!gfx.enabled() && speechBubble != null) speechBubble.draw(g2);
        g2.setTransform(insideTx);
        if (gfx.enabled()) {
            gfx.end();
            g2 = screen;
            insideTx = applyWorldZoom(g2);
            gfx.overlay(g2);
            player.transformFx.drawGlow(g2);
            if (speechBubble != null) speechBubble.draw(g2);
            g2.setTransform(insideTx);
        }
        g2.setTransform(noShake);
        drawDevWorld(g2);
        houseManager.drawUI(g2);
        if (totemUI != null && totemUI.visible) totemUI.draw(g2);
        

        // UI saat INSIDE
        if (hotbar != null) hotbar.draw(g2);
        if (buffBar != null) buffBar.draw(g2);
        if (dialogOn) drawDialog(g2);
        if (backpack.visible) backpack.draw(g2, screenWidth, screenHeight, this);
        if (statUI != null && statUI.visible) statUI.draw(g2);
        drawLeftHud(g2, true);   // koordinat + jam + cuaca, semuanya di kiri
        drawZoomHint(g2);

    } else if (gameState == GameState.DOMAIN) {
        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, screenWidth, screenHeight);

        AffineTransform noShake = applyShake(g2);
        Graphics2D screen = g2;
        g2 = gfx.begin(screen);
        domainManager.drawBackground(g2);   // zoom background domain di-handle di dalam DomainManager

        // Y-sort semua entity
        List<Entity> sortList = new ArrayList<>();
        sortList.add(player);
        sortList.addAll(heroEscort.followers());   // pahlawan yang ikut masuk domain
        for (Entitas.Skeleton sk : domainManager.getSkeletons()) {
            if (sk != null) sortList.add(sk);
        }
        for (Entitas.Skeleton sk : domainManager.getRoomSkeletons()) {   // NEW
            if (sk != null) sortList.add(sk);
        }
        for (Entitas.Golemite gl : domainManager.getGolemites()) {
            if (gl != null && gl.isAlive()) sortList.add(gl);
        }
        for (Entitas.Golem gl : domainManager.getGolems()) {
            if (gl != null && gl.isAlive()) sortList.add(gl);
        }
        for (Entitas.DrownedSoldier ds : domainManager.getDrownedSoldiers()) {   // Water Domain (termasuk animasi mati / fade)
            if (ds != null && ds.isVisible()) sortList.add(ds);
        }
        if (domainManager.darkMerchant != null) {
            sortList.add(domainManager.darkMerchant);
        }
        if (domainManager.getBossSkeleton() != null) {
            sortList.add(domainManager.getBossSkeleton());
        }
        domainManager.collectWaterProps(sortList);   // pilar, patung, karang, dll di Water Domain (kosong di domain lain)

        // ── TAMBAHAN: Masukkan minion ke list Y-Sort agar digambar di layar ──
        if (deathTotemManager != null) {
            for (Entity minion : deathTotemManager.getMinions()) {
                if (minion != null) sortList.add(minion);
            }
        }
        

        sortList.sort((a, b) -> a.getSortY() - b.getSortY());
        AffineTransform domainTx = applyWorldZoom(g2);
        if (fireGround != null) fireGround.draw(g2);   // tanah terbakar (rata di lantai, di bawah entity)
        gfx.shadows(g2);
        for (Entity e : sortList) {
            e.draw(g2);
        }
        if (dreadGuardian != null) dreadGuardian.draw(g2); // bayangan Dread Guardian (domain)
        Entitas.MonsterLevel.drawLabels(g2, this);
        if (!gfx.enabled()) drawDomainOverlays(g2);
        g2.setTransform(domainTx);
        domainManager.drawWaterScreenFx(g2);                    // cahaya dari atas + partikel pendar + vinyet (Water Domain)
        if (gfx.enabled()) {
            gfx.end();
            g2 = screen;
            domainTx = applyWorldZoom(g2);
            gfx.overlay(g2);
            drawDomainOverlays(g2);
            g2.setTransform(domainTx);
        }
        g2.setTransform(noShake);
        drawDevWorld(g2);
        domainManager.drawBackgroundUI(g2);
        if (waterPortal != null) waterPortal.drawFade(g2);      // layar gelap transisi portal
        if (totemUI != null && totemUI.visible) totemUI.draw(g2);
        if (player.skillManager != null) player.skillManager.drawOverlay(g2); // atmosfer SkillV (di bawah UI)
        Entitas.UltCutin.draw(g2, screenWidth, screenHeight);   // cut-in ultimate hero

        if (hotbar != null) hotbar.draw(g2);
        if (buffBar != null) buffBar.draw(g2);
        if (waterPortal != null) waterPortal.drawHint(g2);   // "[E] ... keluar" di dekat kolam keluar Water Domain
        if (areaBanner != null) areaBanner.draw(g2);         // "NOW ENTERING ..." (domain)

        // UI merchant — setelah entity, biar overlay di atas segalanya
        DarkMerchant dm = domainManager.darkMerchant;
        if (dm != null) {
            dm.drawDialogBox(g2);
            dm.drawShopUI(g2);
        }

        // UI lain
        if (dialogOn) drawDialog(g2);
        if (backpack.visible) backpack.draw(g2, screenWidth, screenHeight, this);
        if (statUI != null && statUI.visible) statUI.draw(g2);
        drawDebugInfo(g2);
        drawZoomHint(g2);
    
    } else if (gameState == GameState.OUTSIDE) {
        // Semua yang "dunia" (tile, objek, entity) digambar di dalam transform zoom.
        // Hujan, overlay gelap/sunset, dan semua UI digambar di luar transform (layar normal).
        AffineTransform noShake = applyShake(g2);
        Graphics2D screen = g2;
        g2 = gfx.begin(screen);
        AffineTransform baseTx = g2.getTransform();

        applyWorldZoom(g2);
        tileM.draw(g2);
        gfx.water(g2);       // tebing tepi air, kilau, pantulan
        if (rowboat != null) rowboat.draw(g2);
        puddles.drawGround(g2);   // genangan hujan + riak (rata di tanah)
        if (waterPortal != null) waterPortal.drawOutsidePool(g2);
        if (fireGround != null) fireGround.draw(g2);   // tanah terbakar (rata di tanah, di bawah objek & entity)   // kolam portal Water Domain (rata di tanah, di bawah objek & pemain)
        g2.setTransform(baseTx);
        
        if (!gfx.enabled() && world.isRaining && snow.intensity() < 0.5f) { // di tengah biome es hujan diganti badai salju
            for (RainDrop r : rain) r.draw(g2);
        }

        applyWorldZoom(g2);
        for (int i = 0; i < obj.length; i++) {
            if (obj[i] != null) obj[i].draw(g2, this);
        }
        tileM.drawYSorted(g2, player, npc, monsters);
        if (heroSkillCommand != null) heroSkillCommand.drawWorld(g2);
        puddles.drawSplash(g2);   // tetesan cipratan di atas entity
        if (dreadGuardian != null) dreadGuardian.draw(g2); // bayangan Dread Guardian (dunia luar)
        if (!gfx.enabled()) drawOutsideOverlays(g2);
        g2.setTransform(baseTx);

        if (!gfx.enabled() && totemUI != null && totemUI.visible) totemUI.draw(g2);
        snow.draw(g2);
        curse.draw(g2);
        electro.draw(g2);
        if (gfx.enabled()) {
            gfx.end();                      // pencahayaan + bloom + blur kedalaman + warna
            g2 = screen;
            baseTx = g2.getTransform();
            applyWorldZoom(g2);
            gfx.overlay(g2);                // kunang-kunang, daun, bara (tetap menyala)
            drawOutsideOverlays(g2);        // nama, angka damage, dll tetap terbaca di malam hari
            g2.setTransform(baseTx);
            gfx.weather(g2);
            if (totemUI != null && totemUI.visible) totemUI.draw(g2);
        } else {
            drawDarkOverlay(g2);
            drawSunsetOverlay(g2);
        }
        g2.setTransform(noShake);
        drawDevWorld(g2);
        if (waterPortal != null) waterPortal.drawFade(g2);   // layar gelap transisi portal
        if (player.skillManager != null) player.skillManager.drawOverlay(g2); // atmosfer SkillV (di bawah UI)
        Entitas.UltCutin.draw(g2, screenWidth, screenHeight);   // cut-in ultimate hero

        // UI saat OUTSIDE
        if (hotbar != null) hotbar.draw(g2);
        if (buffBar != null) buffBar.draw(g2);
        if (waterPortal != null) waterPortal.drawHint(g2);   // "Lompat ke dalam air ..." di dekat kolam portal
        if (horse != null) horse.drawHint(g2);               // "[E] Naik kuda" / "[E] Turun"
        if (areaBanner != null) areaBanner.draw(g2);         // "NOW ENTERING ..." (dataran / laut / es)
        if (dialogOn) drawDialog(g2);
        if (inspectOn) drawInspectPanel(g2);
        if (backpack.visible) backpack.draw(g2, screenWidth, screenHeight, this);
        if (statUI != null && statUI.visible) statUI.draw(g2);

        AffineTransform dropsTx = g2.getTransform();
        applyWorldZoom(g2);
        for (int i = 0; i < drops.size(); i++) {
            DropItem d = drops.get(i);
            int screenX = d.x - player.x + player.screenX;
            int screenY = d.y - player.y + player.screenY;
            g2.drawImage(d.item.icon, screenX, screenY, 32, 32, null);
        }
        if (!isMinimapHidden()) Entitas.MonsterLevel.drawLabels(g2, this);   // gak nimpa panel besar
        g2.setTransform(dropsTx);

        // Minimap di kanan atas. Digambar SETELAH drop item supaya tidak tertimpa,
        // dan disembunyikan saat panel besar (tas, stat, mob index, totem) terbuka.
        if (miniMap != null && !miniMap.isExpanded() && !isMinimapHidden()) miniMap.draw(g2);

        drawLeftHud(g2, true);   // koordinat + jam + cuaca, semuanya di kiri (kanan khusus minimap)
        drawZoomHint(g2);
        if (juggernaut != null) juggernaut.drawHud(g2);
        if (chestUI != null) chestUI.draw(g2);       // panel peti
        if (bountyUI != null) bountyUI.draw(g2);     // panel papan bounty
        if (potionShop != null) potionShop.draw(g2); // paling atas, nutup UI & drop di belakangnya
        if (armorShop != null) armorShop.draw(g2);
        if (forge != null) forge.draw(g2);
        if (heroGacha != null) heroGacha.draw(g2);
    }
    // Shortcut tetap tampil di rumah dan dungeon meskipun minimap hanya untuk dunia luar.
    if (miniMap != null && gameState != GameState.OUTSIDE && !isMinimapHidden()) {
        miniMap.drawUtilityIcons(g2);
    }
    // Mob Index digambar sesudah semua HUD dan item di tanah, biar nggak ada yang numpang di atas panelnya.
    if (mobIndexUI != null && mobIndexUI.visible) mobIndexUI.draw(g2, screenWidth, screenHeight, this);
    if (hotbar != null) hotbar.drawOverlay(g2); // tooltip + ikon yang lagi diseret, di atas semua UI
    // Overlay peta digambar paling atas supaya tetap terlihat jelas dan tidak tertutup HUD lain.
    if (miniMap != null && miniMap.isExpanded()) miniMap.draw(g2);
    if (deathScreenUI != null) {
        deathScreenUI.draw(g2);
    }
    if (war != null) war.draw(g2);   // dialog persetujuan perang (di atas dunia; arena penuh ditangani di atas)
    if (kingdomWar != null) kingdomWar.draw(g2);
    devMode.drawHud(g2);   // chip "DEV", panel info, toast (di atas semua UI game)
    devMenu.draw(g2);
    settingsUI.draw(g2);
    if (heroSkillCommand != null) heroSkillCommand.drawScreen(g2);
    heroSummonUI.draw(g2);
    gfx.toast(g2);
    if (mainMenu != null && mainMenu.isFadingIn()) mainMenu.drawFade(g2);
    g2.dispose();
}
	/** Overlay debug dunia (hitbox, grid, area pemicu) dari Dev Mode; digambar di dalam transform zoom + kamera. */
	private void drawDevWorld(Graphics2D g2) {
	    if (!devMode.needsWorldPass()) return;
	    AffineTransform devTx = applyWorldZoom(g2);
	    devMode.drawWorld(g2);
	    g2.setTransform(devTx);
	}

	/** Minimap disembunyikan selagi panel besar terbuka (panelnya sudah menutupi sisi kanan layar). */
	private boolean isMinimapHidden() {
	    return (backpack != null && backpack.visible)
	        || (statUI != null && statUI.visible)
	        || (mobIndexUI != null && mobIndexUI.visible)
	        || (totemUI != null && totemUI.visible)
	        || (bountyUI != null && bountyUI.visible);
	}

	public void drawInspectPanel(Graphics2D g2) {

	    int width = 260;
	    int height = 200;
	    int x = screenWidth / 2 - width / 2;
	    int y = screenHeight / 2 - height / 2;

	    // panel bg
	    g2.setColor(new Color(0, 0, 0, 220));
	    g2.fillRoundRect(x, y, width, height, 20, 20);

	    // border
	    g2.setColor(Color.WHITE);
	    g2.drawRoundRect(x, y, width, height, 20, 20);

	    g2.setFont(new Font("Dialog", Font.BOLD, 15));
	    g2.drawString("NPC Command", x + 70, y + 30);

	    g2.setFont(new Font("Dialog", Font.PLAIN, 13));

	    btnStay.draw(g2);
	    btnFollow.draw(g2);
	    btnCancel.draw(g2);
	}
	
	
	public void mouseMoved(MouseEvent e) {

	    // Dev Menu terbuka: hover cuma buat menu
	    if (devMenu.visible) {
	        devMenu.handleMouseMove(e);
	        return;
	    }

	    // Perang: hover cuma buat tombol dialog
	    if (war != null && war.handleMouseMoved(e)) return;

	    // hover hotbar (buat highlight + tooltip nama item)
	    if (hotbar != null) hotbar.handleMouseMoved(e);

	    // ── PAPAN BOUNTY HOVER ──
	    if (bountyUI != null && bountyUI.visible) {
	        bountyUI.handleMouseMove(e);
	        return;
	    }

	    // ── PETI PENYIMPANAN HOVER ──
	    if (chestUI != null && chestUI.visible) {
	        chestUI.handleMouseMove(e);
	        return;
	    }

	    // ── POTION MERCHANT SHOP HOVER ──
	    if (potionShop != null && potionShop.visible) {
	        potionShop.handleMouseMove(e);
	        return;
	    }

	    // ── GACHA PAHLAWAN HOVER ──
	    if (heroGacha != null && heroGacha.visible) {
	        heroGacha.handleMouseMove(e);
	        return;
	    }

	    // ── FORGE HOVER ──
	    if (forge != null && forge.visible) {
	        forge.handleMouseMove(e);
	        return;
	    }

	    // ── ARMOR MERCHANT SHOP HOVER ──
	    if (armorShop != null && armorShop.visible) {
	        armorShop.handleMouseMove(e);
	        return;
	    }

	    // ── DARK MERCHANT SHOP HOVER ──
	    if (domainManager != null
	            && domainManager.darkMerchant != null
	            && domainManager.darkMerchant.isShopOpen()) {

	        domainManager.handleMerchantMouseMove(e);
	        return;
	    }

	    // TotemUI hover — jalan selalu, ga perlu inspectOn
	    if (totemUI != null && totemUI.visible) {
	        totemUI.handleMouseMove(e);
	    }

	    // NEW: Backpack hover — detail item otomatis muncul pas mouse masuk area item,
	    // dan ilang lagi pas mouse keluar dari area itemnya.
	    if (backpack != null && backpack.visible) {
	        backpack.handleMouseMove(e, this);
	    }

	    if (!inspectOn) return;

	    int mx = e.getX();
	    int my = e.getY();
	    btnStay.hovered   = btnStay.contains(mx, my);
	    btnFollow.hovered = btnFollow.contains(mx, my);
	    btnCancel.hovered = btnCancel.contains(mx, my);
	}
	
	
	public void mousePressed(MouseEvent e) {
	    // ── TotemUI: prioritas pertama, ga perlu inspectOn ──
	    if (totemUI != null && totemUI.visible) {
	        totemUI.handleMouseClick(e);
	        return;
	    }

	    // ── BackpackUI ──
	    if (backpack != null && backpack.visible) {
	        backpack.handleMouseClick(e, this);
	        return;
	    }

	    if (!inspectOn || inspectedNPC == null) return;

	    int mx = e.getX();
	    int my = e.getY();
	    if (btnStay.contains(mx, my)) {
	        inspectedNPC.npcState = Entity.NPCState.STAY;}
	    if (btnFollow.contains(mx, my)) {
	        inspectedNPC.npcState = Entity.NPCState.FOLLOW;
	        inspectedNPC.followTarget = player;
	   }
	    if (statUI != null && statUI.visible) {
	        statUI.handleClick(e);
	    }

	    if (btnCancel.contains(mx, my)) {
	        inspectedNPC.npcState = Entity.NPCState.IDLE;
	        inspectedNPC.followTarget = null;
	 }
	    if (statUI.visible && player.attributePoints > 0) {
	        //cek area klik STR (contoh angka kasar, sesuaikan dengan koordinat draw mu)
	        if(mx >= 130 && mx <= 160 && my >= 150 && my <= 170) {
	             player.strength++;
	             player.attributePoints--;
	        }
	        //cek area klik DEX
	        if(mx >= 130 && mx <= 160 && my >= 180 && my <= 200) {
	             player.dexterity++;
	             player.attributePoints--;
	        }
	    }

	    inspectOn = false;
	}
	
}