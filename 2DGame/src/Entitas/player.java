package Entitas;
import Main.KeyHandler;
import SFX.SoundManager;
import Object.breakable;
import Object.PlayerCloth;
import Object.Weapon;
import Object.PlayerArmor;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import Main.GamePanel;
import Object.PlayerCloth;

public class player extends Entity {
    public enum Race { HUMAN, SKELETON, GOLEMITE, WEREWOLF }

    KeyHandler KeyH;
    private SoundManager sound;
    public boolean isWeaponEquipped = false;

    public static final int RACE_REROLL_COST = 100;
    private static final int GOLEMITE_REQUIRED_ORE = 50;
    private static final int GOLEMITE_REQUIRED_KILLS = 5;
    private Race race = Race.HUMAN;
    private static final int GOLEM_TRANSFORM_TICKS = 40; // 5 frame x 8 tick, sama seperti animasi spawn Golem
    private int raceTransformTimer = 0;
    private int raceTransformDuration = 0;
    private Race raceTransformRace = Race.HUMAN;
    private boolean raceTransformIntoForm = false;
    /** True kalau pemain lagi dalam bentuk rasnya (Skeleton / Golemite / Werewolf). False = bentuk manusia. */
    private boolean raceFormActive = false;
    private boolean skeletonSecondLifeUsed = false;
    private boolean golemiteEvolved = false;
    private int golemsKilled = 0;

    public int maxLife = 100;
    public int life = maxLife;
    public boolean isDead = false;

    // Buff sementara dari boost potion (damage, speed, attack speed, max HP)
    public final PlayerBuffs buffs = new PlayerBuffs(this);


    private int noDamageTimer = 0;

    // ── Burn (kebakar): kena Fireball Wizard / berdiri di tanah terbakar ──
    private static final int BURN_TICK_FRAMES = 20;   // damage tiap 0,5 detik (FPS game = 40)
    private int burnTimer = 0;       // sisa frame membara (0 = nggak kebakar)
    private int burnTickTimer = 0;
    private int burnDamage = 0;      // damage per tick
    private int burnAge = 0;         // umur api di badan, buat animasi
    private int regenTickTimer = 0;
    private static final int REGEN_DELAY_FRAMES = 300; 
    private static final double REGEN_PERCENT_PER_SECOND = 0.02; 
    
    /** Debug: true = player tembus semua collision. Default MATI. Nyala/matikan saat game jalan: tombol F6. */
    public boolean debugNoClip = false;
    
    public int def   = 2;
    public int dodge = 0;
    public BufferedImage stand;
    
    // SKILL PLAYER
    public Skill.SkillManager skillManager;
    
    // ===== WEAPON SYSTEM =====
    public Weapon currentWeapon;
    public PlayerCloth currentCloth;
    
    // ===== ARMOR SYSTEM =====
    // Armor = SATU set utuh (helm + badan + sarung tangan + celana + sepatu). null = cuma pakai baju dasar.
    // Selama armor dipakai, layer badannya MENGGANTIKAN baju dasar (currentCloth), layer helmnya digambar paling atas.
    public PlayerArmor currentArmor;
    
    // ===== ATTACK ANIMATION VARIABLES =====
    int attackFrameIndex = 0;
    int attackTotalTimer = 0;
    int attackTimer = 0;
    int attackType = 0;
    int comboWindowTimer = 0;
    boolean hasComboInput = false;
    boolean attackHit = false;
    public MobForm mobForm;   // Dev Mode: wujud pinjaman (null = wujud asli)
    
    // --- ANIMASI KARAKTER ---
    BufferedImage[] attackUpFrames = new BufferedImage[4];
    BufferedImage[] attackDownFrames = new BufferedImage[4];
    BufferedImage[] attackLeftFrames = new BufferedImage[4];
    BufferedImage[] attackRightFrames = new BufferedImage[4];
    
    BufferedImage[] swingUpFrames = new BufferedImage[4];
    BufferedImage[] swingDownFrames = new BufferedImage[4];
    BufferedImage[] swingLeftFrames = new BufferedImage[4];
    BufferedImage[] swingRightFrames = new BufferedImage[4];
    
    BufferedImage[] state3UpFrames = new BufferedImage[4];
    BufferedImage[] state4DownFrames = new BufferedImage[4];
    BufferedImage[] state3DownFrames = new BufferedImage[4];
    BufferedImage[] state3LeftFrames = new BufferedImage[4];
    BufferedImage[] state3RightFrames = new BufferedImage[4];
    
    BufferedImage[] state4UpFrames = new BufferedImage[4];
    BufferedImage[] state4LeftFrames = new BufferedImage[4];
    BufferedImage[] state4RightFrames = new BufferedImage[4];
    
    BufferedImage[] idleFrontFrames = new BufferedImage[2];
    BufferedImage[] idleBackFrames  = new BufferedImage[2];
    BufferedImage[] idleLeftFrames  = new BufferedImage[2];
    BufferedImage[] idleRightFrames = new BufferedImage[2];

    int idleAnimTimer = 0;
    int idleFrameIndex = 0;
    private int deadFrameIndex = 0, deadAnimTimer = 0;
    private static final int DEAD_FRAME_COUNT    = 3;
    private static final int DEAD_FRAME_DURATION = 8;
    
    // --- ANIMASI WEAPON ---
    BufferedImage[] wpState1Up = new BufferedImage[4];
    BufferedImage[] wpState1Down = new BufferedImage[4];
    BufferedImage[] wpState1Left = new BufferedImage[4];
    BufferedImage[] wpState1Right = new BufferedImage[4];
    
    BufferedImage[] wpState2Up = new BufferedImage[4];
    BufferedImage[] wpState2Down = new BufferedImage[4];
    BufferedImage[] wpState2Left = new BufferedImage[4];
    BufferedImage[] wpState2Right = new BufferedImage[4];
    
    BufferedImage[] wpState3Up = new BufferedImage[4];
    BufferedImage[] wpState3Down = new BufferedImage[4];
    BufferedImage[] wpState3Left = new BufferedImage[4];
    BufferedImage[] wpState3Right = new BufferedImage[4];
    
    BufferedImage[] wpState4Up = new BufferedImage[4];
    BufferedImage[] wpState4Down = new BufferedImage[4];
    BufferedImage[] wpState4Left = new BufferedImage[4];
    BufferedImage[] wpState4Right = new BufferedImage[4];
    
    // Walk frames (6 frame per arah)
    BufferedImage[] walkFrontFrames = new BufferedImage[6];
    BufferedImage[] walkBackFrames = new BufferedImage[6];
    BufferedImage[] walkLeftFrames = new BufferedImage[6];
    BufferedImage[] walkRightFrames = new BufferedImage[6];
    
    // Run frames (3 frame per arah)
    BufferedImage[] runFrontFrames = new BufferedImage[3];
    BufferedImage[] runBackFrames = new BufferedImage[3];
    BufferedImage[] runLeftFrames = new BufferedImage[3];
    BufferedImage[] runRightFrames = new BufferedImage[3];
    
    // ===== JUMP FRAMES =====
    BufferedImage[] jumpUpFrames = new BufferedImage[2];
    BufferedImage[] jumpDownFrames = new BufferedImage[2];
    BufferedImage[] jumpLeftFrames = new BufferedImage[2];
    BufferedImage[] jumpRightFrames = new BufferedImage[2];
    
 // ===== DEAD FRAMES (3 frame per arah) =====
    BufferedImage[] deadFrontFrames = new BufferedImage[3];
    BufferedImage[] deadBackFrames  = new BufferedImage[3];
    BufferedImage[] deadLeftFrames  = new BufferedImage[3];
    BufferedImage[] deadRightFrames = new BufferedImage[3];
    
    BufferedImage hi;

    public int punchDamage = 10;
    public int attack;
    
    public int getTotalDamage() {
        int total = punchDamage;
        if (isWeaponEquipped && currentWeapon != null) {
            total += currentWeapon.damage;
        }
        int damage = buffs.scaleDamage(total);
        if (gp != null && gp.armorEffects != null) { // set effect Umbral Armor (Ember Verdict): +damage per Ember
            damage = (int) Math.round(damage * gp.armorEffects.getDamageMultiplier());
        }
        if (gp != null && gp.devMode != null) damage *= gp.devMode.damageMultiplier(); // Dev Mode: pengali damage (x1 kalau mati)
        return damage;
    }

    /** Max HP tanpa bonus dari boost potion. Ini yang disimpan ke save & dipakai stat UI. */
    public int getBaseMaxLife() {
        return maxLife - buffs.getMaxHpBonus() - accessoryHp;
    }

    // ───────────────────────── Rib Ring — Grave Shelter ─────────────────────────
    public static final int RIB_RING_HP = 50, RIB_RING_DEF = 5;
    private static final int RIB_DELAY_FRAMES = 6 * 60;   // 6 detik tanpa kena damage
    private static final double RIB_SHIELD_PERCENT = 0.10;
    public static final int AMULET_HP = 300, AMULET_DEF = 20;
    private boolean amuletOn;
    public static final int BELT_HP = 80, BELT_DEF = 8;          // Bone Belt — Marrow Surge
    public static final int BELT_COOLDOWN = 60 * 60;            // 60 detik
    private boolean beltOn;
    private int beltCooldown;
    private DeathSpirit deathSpirit;
    public Entity struck;   // musuh terakhir yang dipukul (dikunci roh Red Skull)
    private boolean ribRingOn;
    public int accessoryHp;    // bonus Max HP yang lagi nempel di maxLife
    private int ribShield;   // sisa perlindungan tulang (0 = gak ada)
    private int ribTimer;

    /** Samain bonus dengan isi slot Ring. Aman dipanggil tiap frame. */
    public void syncAccessories() {
        if (gp.backpack == null) return;
        Item.ItemStack ring = gp.backpack.equippedSlots[UI.BackpackUI.SLOT_RING];
        boolean on = ring != null && ring.item != null && "Rib Ring".equals(ring.item.name);
        Item.ItemStack neck = gp.backpack.equippedSlots[UI.BackpackUI.SLOT_NECKLACE];
        amuletOn = neck != null && neck.item != null && "Red Skull Amulet".equals(neck.item.name);
        beltOn = wearing(UI.BackpackUI.SLOT_BELT, "Bone Belt");
        if (!amuletOn && deathSpirit != null) deathSpirit.reset();
        int hp = (on ? RIB_RING_HP : 0) + (amuletOn ? AMULET_HP : 0) + (beltOn ? BELT_HP : 0);
        maxLife += hp - accessoryHp;
        accessoryHp = hp;
        if (life > maxLife) life = maxLife;
        if (on != ribRingOn) { ribRingOn = on; ribShield = 0; ribTimer = 0; }
    }

    private Item.GraveHunt grave;
    public Item.GraveHunt grave() {
        if (grave == null) grave = new Item.GraveHunt(gp, this::getTotalDamage, (e, d) -> e.takeDamage(d));
        return grave;
    }

    private boolean wearing(int slot, String name) {
        Item.ItemStack s = gp.backpack.equippedSlots[slot];
        return s != null && s.item != null && name.equals(s.item.name);
    }

    private void updateRibRing() {
        syncAccessories();
        if (gp.backpack != null)
            grave().update(x + gp.tileSize / 2.0, y + gp.tileSize / 2.0, !isDead,
                    wearing(UI.BackpackUI.SLOT_NECKLACE, "Fang Necklace"), wearing(UI.BackpackUI.SLOT_BRACELET, "Spine Bracelet"));
        // Marrow Surge: HP di bawah 30% -> pulih 20% Max HP
        if (beltCooldown > 0) beltCooldown--;
        else if (beltOn && !isDead && life > 0 && life < maxLife * 0.30) {
            life = Math.min(maxLife, life + (int) Math.round(maxLife * 0.20));
            beltCooldown = BELT_COOLDOWN;
        }
        if (!ribRingOn || isDead || ribShield > 0) return;
        if (++ribTimer >= RIB_DELAY_FRAMES) {
            ribShield = (int) Math.round(maxLife * RIB_SHIELD_PERCENT);
            ribTimer = 0;
        }
    }

    /** Perlindungan menyerap satu serangan lalu hancur. Balikin damage yang tembus. */
    private int ribAbsorb(int dmg) {
        ribTimer = 0;
        if (ribShield <= 0) return dmg;
        int left = Math.max(0, dmg - ribShield);
        ribShield = 0;
        return left;
    }

    public Race getRace() { return race; }
    public boolean isWerewolfTransformed() { return race == Race.WEREWOLF && raceFormActive; }
    /** True kalau pemain lagi berubah ke bentuk rasnya (ras apa pun selain Human). */
    public boolean isRaceFormActive() { return race != Race.HUMAN && raceFormActive; }
    private boolean isGolemRaceFormActive() {
        return race == Race.GOLEMITE && golemiteEvolved && raceFormActive;
    }
    public boolean isSkeletonSecondLifeUsed() { return skeletonSecondLifeUsed; }
    public boolean isGolemiteEvolved() { return golemiteEvolved; }
    public int getGolemsKilled() { return golemsKilled; }

    public String getRaceDisplayName() {
        switch (race) {
            case SKELETON: return "SKELETON";
            case GOLEMITE: return golemiteEvolved ? "GOLEMITE+" : "GOLEMITE";
            case WEREWOLF: return "WEREWOLF";
            default: return "HUMAN";
        }
    }

    public String getRaceRarity() {
        switch (race) {
            case SKELETON: return "RARE";
            case GOLEMITE:
            case WEREWOLF: return "EPIC";
            default: return "COMMON";
        }
    }

    public String getRaceTraitLine() {
        switch (race) {
            case SKELETON:
                return "10% DODGE | 2ND LIFE: " + (skeletonSecondLifeUsed ? "USED" : "READY") + " (20% HP) | R: FORM";
            case GOLEMITE:
                return "DMG -" + (golemiteEvolved ? "35%" : "20%") + " (FORM) | SPD -5% | ORE "
                        + getInventoryAmount("Ore") + "/" + GOLEMITE_REQUIRED_ORE
                        + " | GOLEM " + golemsKilled + "/" + GOLEMITE_REQUIRED_KILLS + " | R: FORM";
            case WEREWOLF:
                return "BLOODLUST | " + (raceFormActive ? "WEREWOLF FORM" : "R: TRANSFORM AT NIGHT");
            default:
                return "NO RACIAL TRAIT";
        }
    }

    /** Reroll hanya memilih tiga ras khusus; Skeleton 50%, masing-masing Epic 25%. */
    /** Cukup Coin buat reroll? (dipakai altar ras sebelum minta konfirmasi) */
    public boolean canAffordRaceReroll() { return getInventoryAmount("Coin") >= RACE_REROLL_COST; }

    public boolean rerollRace() {
        if (getInventoryAmount("Coin") < RACE_REROLL_COST) {
            sayRace("NEED " + RACE_REROLL_COST + " COINS TO REROLL");
            return false;
        }
        if (!consumeInventoryAmount("Coin", RACE_REROLL_COST)) return false;

        double roll = Math.random();
        if (roll < 0.50) race = Race.SKELETON;
        else if (roll < 0.75) race = Race.GOLEMITE;
        else race = Race.WEREWOLF;

        raceFormActive = false;
        skeletonSecondLifeUsed = false;
        golemiteEvolved = false;
        golemsKilled = 0;
        sayRace("NEW RACE: " + getRaceDisplayName() + " [" + getRaceRarity() + "]");
        return true;
    }

    private int getInventoryAmount(String itemName) {
        int amount = 0;
        for (Item.ItemStack stack : Item.ItemManager.inventory) {
            if (stack != null && stack.item != null && itemName.equalsIgnoreCase(stack.item.name)) {
                amount += Math.max(0, stack.amount);
            }
        }
        return amount;
    }

    private boolean consumeInventoryAmount(String itemName, int amount) {
        if (amount <= 0 || getInventoryAmount(itemName) < amount) return false;
        int remaining = amount;
        java.util.Iterator<Item.ItemStack> iterator = Item.ItemManager.inventory.iterator();
        while (iterator.hasNext() && remaining > 0) {
            Item.ItemStack stack = iterator.next();
            if (stack == null || stack.item == null || !itemName.equalsIgnoreCase(stack.item.name)) continue;
            int used = Math.min(remaining, stack.amount);
            stack.amount -= used;
            remaining -= used;
            if (stack.amount <= 0) iterator.remove();
        }
        return remaining == 0;
    }

    private void sayRace(String message) {
        if (gp != null && gp.speechBubble != null) gp.speechBubble.show(message);
    }

    private boolean isNight() {
        return gp != null && gp.world != null && (gp.world.hour >= 18 || gp.world.hour < 6);
    }

    /** R: bolak-balik antara bentuk manusia dan bentuk ras. Werewolf cuma bisa berubah malam hari. */
    private void toggleRaceForm() {
        if (race == Race.HUMAN) return;
        if (race == Race.WEREWOLF && !isNight() && !raceFormActive) {
            sayRace("WEREWOLF FORM IS ONLY AVAILABLE AT NIGHT");
            return;
        }
        if (isDead || jumpState != JumpState.NONE || scripted) return;
        raceFormActive = !raceFormActive;
        startRaceTransformAnimation(race, raceFormActive);
        cancelAttack();
        transformFx.sayWhenDone(raceFormActive ? getRaceDisplayName() + " FORM ACTIVATED" : "HUMAN FORM RESTORED");
    }

    private void startRaceTransformAnimation(Race targetRace, boolean intoForm) {
        raceTransformRace = targetRace;
        raceTransformIntoForm = intoForm;
        boolean golemForm = targetRace == Race.GOLEMITE && golemiteEvolved;
        raceTransformDuration = golemForm ? GOLEM_TRANSFORM_TICKS : transformFx.durationFor(intoForm);
        raceTransformTimer = raceTransformDuration;
        transformFx.start(targetRace, intoForm, golemForm, raceTransformDuration);

        if (targetRace == Race.GOLEMITE && golemiteEvolved && intoForm) {
            golemFormAttackActive = false;
            golemFormAttackFrameIndex = 0;
        }
    }

    private void updateRaceState() {
        if (race == Race.HUMAN) raceFormActive = false;
        if (race == Race.WEREWOLF && raceFormActive && !isNight()) {
            raceFormActive = false;
            startRaceTransformAnimation(Race.WEREWOLF, false);
            transformFx.sayWhenDone("SUNRISE: HUMAN FORM RESTORED");
        }
        if (race == Race.GOLEMITE) updateGolemiteEvolution();
    }

    private void updateGolemiteEvolution() {
        if (race != Race.GOLEMITE || golemiteEvolved) return;
        if (golemsKilled >= GOLEMITE_REQUIRED_KILLS
                && getInventoryAmount("Ore") >= GOLEMITE_REQUIRED_ORE
                && consumeInventoryAmount("Ore", GOLEMITE_REQUIRED_ORE)) {
            golemiteEvolved = true;
            sayRace("GOLEMITE EVOLVED! DAMAGE REDUCTION 35%");
        }
    }

    /** Restore state ras dari save; save lama yang belum punya race otomatis jadi Human. */
    public void loadRaceState(String savedRace, boolean transformed, boolean secondLifeUsed,
                              int savedGolemKills, boolean evolved) {
        try {
            race = savedRace == null ? Race.HUMAN : Race.valueOf(savedRace);
        } catch (IllegalArgumentException ex) {
            race = Race.HUMAN;
        }
        raceFormActive = transformed && race != Race.HUMAN && (race != Race.WEREWOLF || isNight());
        skeletonSecondLifeUsed = secondLifeUsed && race == Race.SKELETON;
        golemsKilled = Math.max(0, savedGolemKills);
        golemiteEvolved = evolved && race == Race.GOLEMITE;
    }

    
    public final int screenX;
    public final int screenY;
    public boolean isMoving = false;
    boolean staminaLocked = false;
    int jumpCooldown = 0;
    final int JUMP_COOLDOWN_TIME = 40;
    public double baseSpeed = 2.0;
    private double raceMoveRemainderX = 0.0;
    private double raceMoveRemainderY = 0.0;
    double sprintMultiplier = 2.0;
    
    // Stamina
    public int maxStamina = 500;
    public int stamina = maxStamina;
    double staminaDrain = 0.1;
    int staminaRegen = 3;
    boolean canSprint = true;
    boolean showStaminaBar = false;
    
    int animIndex = 0;
    boolean wasMoving = false;
    
    public Item.DeathTotem deathTotem = null;
    
    enum AttackState { NONE, WINDUP, HIT, RECOVER }
    AttackState attackState = AttackState.NONE;
    boolean wooshPlayed = false;
    
    enum JumpState { NONE, PREP, AIR, LAND }
    JumpState jumpState = JumpState.NONE;
    int jumpTimer = 0;
    String jumpDirection;

    // ── Lompat berskrip (portal Water Domain) ──
    // Selama scripted = true, update() tidak membaca input / tidak menggerakkan player; World.WaterPortal yang mengatur
    // posisi (x, y) dan pose lompatnya tiap frame. Gambar memakai sprite lompat yang sama dengan lompat biasa.
    public boolean scripted = false;
    public String scriptDir = "down";   // arah sprite lompat: up / down / left / right
    public boolean scriptAir = false;   // false = pose jongkok (tolak / mendarat), true = pose melayang
    public int scriptLift = 0;          // tinggi angkat di atas tanah, piksel layar
    public int scriptSink = 0;          // seberapa dalam tenggelam di bawah garis air, piksel layar (0 = tidak tenggelam)
    public int scriptWaterLine = 0;     // garis air dalam piksel layar relatif ke screenY (dipakai kalau scriptSink > 0)
    public boolean scriptShadow = true; // bayangan di tanah

    /** True kalau player sedang melompat (PREP / AIR / LAND). */
    public boolean isJumping() { return jumpState != JumpState.NONE; }
    /** True kalau player sedang melayang di udara (fase AIR lompat biasa). */
    public boolean isJumpAirborne() { return jumpState == JumpState.AIR; }
    /** Arah lompat yang sedang berjalan (null kalau tidak melompat). */
    public String getJumpDirection() { return jumpState != JumpState.NONE ? jumpDirection : null; }

    /** Ambil alih player untuk animasi lompat berskrip. Lompat biasa yang lagi jalan dibatalkan. */
    public void beginScripted(String dir) {
        jumpState = JumpState.NONE;
        jumpTimer = 0;
        staminaLocked = false;
        cancelAttack();
        isMoving = false;
        isSprinting = false;
        if (skillManager != null) skillManager.cancelSpells(); // sihir yang lagi dikecas batal
        scripted = true;
        scriptDir = dir;
        direction = dir;
        scriptAir = false;
        scriptLift = 0;
        scriptSink = 0;
        scriptShadow = true;
    }

    /** Kembalikan kendali ke pemain. */
    public void endScripted() {
        scripted = false;
        scriptLift = 0;
        scriptSink = 0;
        scriptAir = false;
        scriptShadow = true;
        isMoving = false;
        jumpCooldown = 0;
    }

    /** Berenang: aktif otomatis saat player masuk air (lihat Swimming.java). */
    public Swimming swim;
    /** Efek visual saat berubah wujud ras (lihat TransformFx.java). */
    public TransformFx transformFx;
    public boolean isSwimming() { return swim != null && swim.isActive(); }

    /** Boleh ngecas sihir sekarang? (nggak lagi mati / berenang / lompat / nyerang / cutscene / wujud ras / SkillV) */
    public boolean canCastSpell() {
        return !isDead && !scripted && !isSwimming() && jumpState == JumpState.NONE
                && attackState == AttackState.NONE && !isRaceFormActive()
                && skillManager != null && !skillManager.skillV.isActive;
    }

    /** Boleh naik kuda sekarang? (nggak lagi mati / berenang / lompat / nyerang / cutscene / wujud ras / di perahu / pakai skill) */
    public boolean canRideHorse() {
        if (isDead || scripted || isSwimming() || jumpState != JumpState.NONE || attackState != AttackState.NONE) return false;
        if (isRaceFormActive() || (gp.rowboat != null && gp.rowboat.isMounted())) return false;
        if (gp.fishing != null && (gp.fishing.isRodReady() || gp.fishing.isFishing())) return false;
        if (skillManager == null) return true;
        return !skillManager.isSpellCasting() && !skillManager.skillV.isActive && !skillManager.skillZ.isActive
                && !skillManager.skillX.isActive && !skillManager.skillMaw.isActive;
    }

    /** Masih boleh duduk di atas kuda? Kalau false (mati, nyebur, cutscene, berubah wujud) Horse menurunkan player. */
    public boolean canStayMounted() {
        return !isDead && !scripted && !isSwimming() && !isRaceFormActive();
    }

    public player(GamePanel gp, KeyHandler KeyH) {
        super(gp);
        this.KeyH = KeyH;
        
        screenX = gp.screenWidth/2 - (gp.tileSize / 2);
        screenY = gp.screenHeight/2 - (gp.tileSize / 2);
        solidArea = new Rectangle(8, 16, 32, 32);
        swim = new Swimming(this, gp);
        transformFx = new TransformFx(this, gp);
        solidAreaDefaultX = solidArea.x;
        solidAreaDefaultY = solidArea.y;
        
        setDefaultValues();
        skillManager = new Skill.SkillManager(gp, this);
        
        currentWeapon = new Weapon("Battle Axe", "Axe"); 
        this.isWeaponEquipped = true; 
        
        currentCloth = new PlayerCloth("BaseCampCloth", isWeaponEquipped);
        
        sound = new SoundManager();
        getPlayerImage();
    }

    // ===== ARMOR API =====

    /** Pasang satu set armor (null = lepas, balik ke baju dasar). */
    public void setArmor(Item.ArmorSet set) {
        currentArmor = PlayerArmor.of(set);
        punchTintCache.clear(); // siluet afterimage SkillV tergantung armor yang dipakai
    }

    public Item.ArmorSet getArmorSet() {
        return currentArmor != null ? currentArmor.set : null;
    }

    /** Lapisan paling atas di kepala: tengkorak Red Skull Amulet (nutupin helm), kalau gak ya helm armor. */
    BufferedImage headLayer(String state, int frameIndex, String dir) {
        if (amuletOn) return RedSkullHead.get(state, frameIndex, dir);
        return currentArmor != null ? currentArmor.getHead(state, frameIndex, dir) : null;
    }

    boolean hasSkullHead() { return amuletOn; }

    /** Bonus defense flat dari armor yang dipakai (0 kalau gak pakai armor). */
    public int getArmorDefense() {
        return (currentArmor != null ? currentArmor.set.defense : 0) + (ribRingOn ? RIB_RING_DEF : 0) + (amuletOn ? AMULET_DEF : 0) + (beltOn ? BELT_DEF : 0);
    }

    /** Pengurang damage persen dari armor yang dipakai (0 kalau gak pakai armor). */
    public int getArmorDamageReduction() {
        return currentArmor != null ? currentArmor.set.damageReduction : 0;
    }

    /** Gambar karakter menghadap depan (idle) lengkap dengan armor/baju, buat preview di backpack. */
    public void drawPreview(Graphics2D g2, int x, int y, int size) {
        BufferedImage body = idleFrontFrames[0];
        if (body == null) return;
        g2.drawImage(body, x, y, size, size, null);
        if (currentArmor != null) {
            BufferedImage layer = currentArmor.getBody("idle", 0, "down");
            if (layer != null) g2.drawImage(layer, x, y, size, size, null);
        } else if (currentCloth != null) {
            BufferedImage cloth = currentCloth.getIdleFrame("down");
            if (cloth != null) g2.drawImage(cloth, x, y, size, size, null);
        }
        BufferedImage head = headLayer("idle", 0, "down");
        if (head != null) g2.drawImage(head, x, y, size, size, null);
        if (isWeaponEquipped) HeldWeapon.draw(g2, currentWeapon, false, "idle", "down", 0, body, x, y, size);
    }

    public Rectangle getInteractArea() {
        return new Rectangle(x - 20, y - 20, gp.tileSize + 40, gp.tileSize + 40);
    }

    public void setDefaultValues() {
        x = gp.tileSize * 17;
        y = gp.tileSize * 21;
        speed = baseSpeed;
        direction = "down";
    }

    public void syncWeaponImages() {
        if (currentWeapon != null) {
            wpState1Up    = currentWeapon.wpState1Up;
            wpState1Down  = currentWeapon.wpState1Down;
            wpState1Left  = currentWeapon.wpState1Left;
            wpState1Right = currentWeapon.wpState1Right;

            wpState2Up    = currentWeapon.wpState2Up;
            wpState2Down  = currentWeapon.wpState2Down;
            wpState2Left  = currentWeapon.wpState2Left;
            wpState2Right = currentWeapon.wpState2Right;

            wpState3Up    = currentWeapon.wpState3Up;
            wpState3Down  = currentWeapon.wpState3Down;
            wpState3Left  = currentWeapon.wpState3Left;
            wpState3Right = currentWeapon.wpState3Right;

            wpState4Up    = currentWeapon.wpState4Up;
            wpState4Down  = currentWeapon.wpState4Down;
            wpState4Left  = currentWeapon.wpState4Left;
            wpState4Right = currentWeapon.wpState4Right;
        }
        if (currentCloth != null) {
            currentCloth.loadWeaponStates();
        }
    }

    public void getPlayerImage() {
        try {
            for (int i = 0; i < 4; i++) {
                attackUpFrames[i]    = ImageIO.read(getClass().getResourceAsStream("/Aset/BackAttack (" + (i + 1) + ").png"));
                attackDownFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/FrontAttack (" + (i + 1) + ").png"));
                attackLeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/LeftAttack (" + (i + 1) + ").png"));
                attackRightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/RightAttack (" + (i + 1) + ").png"));

                swingUpFrames[i]    = ImageIO.read(getClass().getResourceAsStream("/Aset/BackSwing (" + (i + 1) + ").png"));
                swingDownFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/FrontSwing (" + (i + 1) + ").png"));
                swingLeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/LeftSwing (" + (i + 1) + ").png"));
                swingRightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/RightSwing (" + (i + 1) + ").png"));

                state3UpFrames[i]    = ImageIO.read(getClass().getResourceAsStream("/Aset/Back (" + (i + 1) + ").png"));
                state3DownFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/Front (" + (i + 1) + ").png"));
                state3LeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/Left (" + (i + 1) + ").png"));
                state3RightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/Right (" + (i + 1) + ").png"));

                state4UpFrames[i]    = ImageIO.read(getClass().getResourceAsStream("/Aset/Back (" + (i + 5) + ").png"));
                state4DownFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/Front (" + (i + 5) + ").png"));
                state4LeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/Left (" + (i + 5) + ").png"));
                state4RightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/Right (" + (i + 5) + ").png"));
            }
            
            for (int i = 0; i < 3; i++) {
            	deadFrontFrames[i] = readImg("/Aset/CharFrontDead (" + (i + 1) + ").png");
            	deadBackFrames[i]  = readImg("/Aset/CharBackDead (" + (i + 1) + ").png");
            	deadLeftFrames[i]  = readImg("/Aset/CharLeftDead (" + (i + 1) + ").png");
            	deadRightFrames[i] = readImg("/Aset/CharRightDead (" + (i + 1) + ").png");
            }

            syncWeaponImages();

            for (int i = 0; i < 2; i++) {
                jumpUpFrames[i]    = ImageIO.read(getClass().getResourceAsStream("/Aset/JumpBack" + (i + 1) + ".png"));
                jumpDownFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/JumpFront" + (i + 1) + ".png"));
                jumpLeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/JumpLeft" + (i + 1) + ".png"));
                jumpRightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/JumpRight" + (i + 1) + ".png"));
            }

            for (int i = 0; i < 6; i++) {
                walkFrontFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/FrontWalk" + (i + 1) + ".png"));
                walkBackFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/BackWalk" + (i + 1) + ".png"));
                walkLeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/LeftWalk" + (i + 1) + ".png"));
                walkRightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/RightWalk" + (i + 1) + ".png"));
            }

            for (int i = 0; i < 3; i++) {
                runFrontFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/FrontRun" + (i + 1) + ".png"));
                runBackFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/BackRun" + (i + 1) + ".png"));
                runLeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/LeftRun" + (i + 1) + ".png"));
                runRightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/RightRun" + (i + 1) + ".png"));
            }
            
            for (int i = 0; i < 2; i++) {
            idleFrontFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/FrontIdle1.png"));
            idleBackFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/BackIdle1.png"));
            idleLeftFrames[i]  = ImageIO.read(getClass().getResourceAsStream("/Aset/LeftIdle1.png"));
            idleRightFrames[i] = ImageIO.read(getClass().getResourceAsStream("/Aset/RightIdle1.png"));
            }

            hi = ImageIO.read(getClass().getResourceAsStream("/Aset/Hi!!.png"));
        } catch (IOException e) {
            e.printStackTrace();
        }
        stand = idleFrontFrames[0];
    }
    
    private BufferedImage readImg(String path) {
        java.io.InputStream is = getClass().getResourceAsStream(path);
        if (is == null) {
            System.err.println("[player] Asset GA KETEMU: " + path);
            return null;
        }
        try {
            return ImageIO.read(is);
        } catch (IOException e) {
            System.err.println("[player] Gagal baca: " + path);
            return null;
        }
    }
    public void startPunch() {
        if (jumpState != JumpState.NONE || isSwimming()) return;
        if (gp.horse != null && gp.horse.isMounted()) return;   // di atas kuda tidak bisa menyerang
        if (skillManager != null && skillManager.skillV.isActive) return; // SkillV: input dikunci

        if (isGolemRaceFormActive()) {
            if (golemFormAttackActive || golemFormAttackCooldown > 0) return;
            golemFormAttackActive = true;
            golemFormSmashing = golemFormSmashCooldown == 0;
            golemFormAttackTimer = 0;
            golemFormAttackFrameIndex = 0;
            golemFormHitDone = false;
            attackFrameIndex = 0;
            attackType = 1;
            attackHit = false;
            attackState = AttackState.NONE;
            return;
        }

        if (attackState == AttackState.NONE) {
            if (comboWindowTimer > 0) {
                attackState = AttackState.WINDUP;
                attackTimer = 0;
                attackTotalTimer = 0;
                attackHit = false;
                wooshPlayed = false;
                comboWindowTimer = 0;
                if (isWeaponEquipped) {
                    attackType = (attackType % 4) + 1;
                } else {
                    attackType = (attackType % 2) + 1;
                }
            } else {
                attackState = AttackState.WINDUP;
                attackType = 1;
                attackTimer = 0;
                attackTotalTimer = 0;
                attackHit = false;
                wooshPlayed = false;
                hasComboInput = false;
                comboWindowTimer = 0;
            }
        } else {
            if (isWeaponEquipped && attackType < 4) {
                hasComboInput = true;
            } else if (!isWeaponEquipped && attackType < 2) {
                hasComboInput = true;
            }
        }
    }

    public void takeDamage(int dmg) {
        takeDamageFrom(dmg, null);
    }

    /** Sama kayak takeDamage(int), tapi tau siapa yang mukul (dipakai set effect Dread Guardian). attacker boleh null. */
    public void takeDamageFrom(int dmg, Entity attacker) {
        if (isDead) return;
        dmg = MonsterLevel.scale(attacker, dmg);
        if (gp.devMode != null && gp.devMode.enabled && gp.devMode.god) return; // Dev Mode: god mode
        if (scripted) return; // lagi lompat masuk / keluar portal air: kebal sebentar
        if (skillManager != null && skillManager.skillV.isActive) return; // SkillV: player kebal selama skill
        if (race == Race.SKELETON && Math.random() < 0.10) return; // 10% dodge penuh, sebelum defense/armor
        if (dodge > 0) {
            int chance = Math.min(dodge, 50);
            if ((int)(Math.random() * 100) < chance) return;
        }
        // defense flat (stat DEF + armor) dulu, baru pengurang persen dari armor
        int flat = dmg - def - getArmorDefense();
        double reduction = 1.0 - getArmorDamageReduction() / 100.0;
        if (gp.armorEffects != null) reduction *= gp.armorEffects.getIncomingDamageMultiplier(); // Iron Will: HP rendah = damage -15%
        if (race == Race.GOLEMITE && raceFormActive) reduction *= golemiteEvolved ? 0.65 : 0.80;
        int actualDmg = Math.max(1, (int) Math.round(flat * reduction));
        if (skillManager != null) actualDmg = skillManager.skillMaw.reduceDamage(actualDmg); // Maw of the Forgotten: damage -50% selama skill aktif
        boolean shielded = ribShield > 0;
        actualDmg = ribAbsorb(actualDmg);
        if (shielded) grave().addFracture(attacker);      // perisai tulang pecah: penyerangnya retak
        life -= actualDmg;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, actualDmg, Main.DamagePopup.Type.PLAYER);
        isHit = true;
        hitFlashTimer = 10;
        noDamageTimer = 0; // reset regen delay tiap kali kena damage
        if (life <= 0) {
            if (race == Race.SKELETON && !skeletonSecondLifeUsed) {
                skeletonSecondLifeUsed = true;
                life = Math.max(1, (int) Math.ceil(maxLife * 0.20));
                sayRace("SECOND LIFE! " + life + " HP REMAINING");
                return;
            }
            life = 0;
            startDying();
        } else if (getArmorSet() == Item.ArmorSet.DREAD && gp.dreadGuardian != null) {
            gp.dreadGuardian.onPlayerHit(attacker); // Dread Guardian: tiap kena damage muncul 1 bayangan
        }
    }
    
    // ───────────────────────── Burn (kebakar) ─────────────────────────

    public boolean isBurning() { return burnTimer > 0; }

    /**
     * Bakar player: `dmgPerTick` damage tiap 0,5 detik selama `frames`. Kalau udah kebakar, durasi diperpanjang dan
     * damage ambil yang terbesar (nggak numpuk). Nggak mempan pas mati / berenang / kebal / god mode.
     */
    public void ignite(int frames, int dmgPerTick) {
        if (isDead || scripted || isSwimming()) return;
        if (gp.devMode != null && gp.devMode.enabled && gp.devMode.god) return;
        if (skillManager != null && skillManager.skillV.isActive) return;
        boolean fresh = burnTimer <= 0;
        burnTimer = Math.max(burnTimer, frames);
        burnDamage = Math.max(burnDamage, dmgPerTick);
        if (fresh) {
            burnTickTimer = 0;
            burnAge = 0;
            gp.playSE("FireWhoosh.wav", 0.8f);
        }
    }

    public void extinguish() {
        burnTimer = 0;
        burnTickTimer = 0;
        burnDamage = 0;
    }

    private void updateBurn() {
        if (burnTimer <= 0) return;
        if (isDead || scripted || isSwimming()) { extinguish(); return; }   // air memadamkan api
        burnAge++;
        burnTimer--;
        if (++burnTickTimer >= BURN_TICK_FRAMES) {
            burnTickTimer = 0;
            takeBurnDamage(burnDamage);
        }
        if (burnTimer <= 0) extinguish();
    }

    /** Damage api: nembus DEF flat (api nggak peduli baju), tapi pengurang persen armor tetap berlaku. */
    private void takeBurnDamage(int dmg) {
        if (isDead) return;
        if (gp.devMode != null && gp.devMode.enabled && gp.devMode.god) return;
        if (skillManager != null && skillManager.skillV.isActive) return;   // SkillV: kebal (sama kayak takeDamageFrom)
        double reduction = 1.0 - getArmorDamageReduction() / 100.0;
        if (gp.armorEffects != null) reduction *= gp.armorEffects.getIncomingDamageMultiplier();
        int actual = Math.max(1, (int) Math.round(dmg * reduction));
        actual = ribAbsorb(actual);
        life -= actual;
        if (gp.damagePopups != null) gp.damagePopups.spawn(this, actual, Main.DamagePopup.Type.PLAYER);
        isHit = true;
        hitFlashTimer = 4;     // kedip putih singkat tiap kena bakar
        noDamageTimer = 0;     // regen HP nggak jalan selama kebakar
        if (life <= 0) {
            extinguish();
            if (race == Race.SKELETON && !skeletonSecondLifeUsed) {
                skeletonSecondLifeUsed = true;
                life = Math.max(1, (int) Math.ceil(maxLife * 0.20));
                sayRace("SECOND LIFE! " + life + " HP REMAINING");
                return;
            }
            life = 0;
            startDying();
        }
    }

    /** Cahaya merah di badan: membesar di awal, mengecil pas mau padam. */
    private void drawBurn(Graphics2D g2) {
        if (burnTimer <= 0 || isDead) return;
        float k = Math.min(1f, burnAge / 8f) * Math.min(1f, burnTimer / 30f);
        Skill.BurnFx.drawBody(g2, screenX + gp.tileSize / 2f, screenY + gp.tileSize - 3f, 30f, 54f, burnAge, k);
    }

    private void startDying() {
        if (isGolemRaceFormActive()) gp.playSE("GolemDead.wav");
        golemFormAttackActive = false;
        if (skillManager != null) skillManager.cancelSpells(); // sihir yang lagi dikecas batal
        isDead         = true;  // dipake buat nge-root player & block update normal selama animasi mati
        deadFrameIndex = 0;
        deadAnimTimer  = 0;
        buffs.clear();          // semua boost potion hilang kalau mati
        if (gp.armorEffects != null) gp.armorEffects.clear(); // Ember Umbral padam kalau mati

        // batalin state lain biar ga numpuk/ganggu animasi mati
        attackState = AttackState.NONE;
        jumpState   = JumpState.NONE;
        isMoving    = false;
    }

    private int getDeathFrameCount() {
        return isGolemRaceFormActive() ? Golem.S_dead.length : DEAD_FRAME_COUNT;
    }

    private int getDeathFrameDuration() {
        return isGolemRaceFormActive() ? 8 : DEAD_FRAME_DURATION;
    }

    private void updateDeadAnim() {
        int frameCount = getDeathFrameCount();
        if (deadFrameIndex >= frameCount - 1) return; // tahan frame terakhir sampai respawn
        deadAnimTimer++;
        if (deadAnimTimer >= getDeathFrameDuration()) {
            deadAnimTimer = 0;
            deadFrameIndex++;
        }
    }
    
    public Rectangle getHitbox() {
        return new Rectangle(x + solidArea.x, y + solidArea.y, solidArea.width, solidArea.height);
    }

    public void onDeath() {
        Main.Log.d("PLAYER DEAD");
        x = gp.tileSize * 17;
        y = gp.tileSize * 21;
        life = maxLife;
        ribShield = 0;
        ribTimer = 0;
        isDead         = false;
        deadFrameIndex = 0;
        deadAnimTimer  = 0;
        if (race == Race.SKELETON) skeletonSecondLifeUsed = false;
        golemFormAttackActive = false;
        golemFormHitDone = false;
        golemFormAttackTimer = 0;
        golemFormAttackFrameIndex = 0;
        golemFormAttackCooldown = 0;
        golemFormSmashCooldown = 0;
    }
    
    /** Dipanggil dari tombol Respawn (DeathScreenUI) */
    public void respawnNow() {
        onDeath();
    }

    /** Dicek GamePanel tiap frame buat nentuin kapan munculin tombol respawn */
    public boolean isDeathAnimDone() {
        return isDead && deadFrameIndex >= getDeathFrameCount() - 1;
    }

    public void drawHPBar(Graphics2D g2) {
        if (scripted && scriptSink > 0) return; // lagi tenggelam di air portal: HP bar ikut hilang
        if (ribShield > 0) {                    // bar warna tulang = perlindungan aktif
            g2.setColor(new Color(235, 225, 195));
            g2.fillRect(screenX, screenY - 15, 40, 4);
        }
        if (life >= maxLife) return;            // HP penuh: bar hilang
        int barWidth = 40;
        int barHeight = 5;
        int x = screenX;
        int y = screenY - 10;

        g2.setColor(Color.DARK_GRAY);
        g2.fillRect(x, y, barWidth, barHeight);
        int hpWidth = (int)((double) life / maxLife * barWidth);
        g2.setColor(Color.RED);
        g2.fillRect(x, y, hpWidth, barHeight);
    }

    public void checkLevelUp() {
        while (exp >= nextLevelExp) {
            level++;
            exp = exp - nextLevelExp;
            nextLevelExp = nextLevelExp + 100;
            attributePoints += 3;
            Main.Log.d("LEVEL UP! Sekarang Level " + level);
        }
    }

    /**
     * Koin PASTI didapat setiap kill monster, langsung masuk backpack.
     * Jumlahnya diatur lewat Entity.coinDrop (default 1).
     */
    public void giveCoinReward(Entity target) {
        // dibunuh sekutu yang nggak lagi ngikutin player (hero di pos, Ex-Guard, dll): nggak ada apa-apa
        if (target.noRewardKill) return;

        // pion summonan boss (noDrop) nggak ngasih koin, biar gak bisa di-farm
        if (target instanceof Skeleton && ((Skeleton) target).noDrop) {
            target.guardianKillCredit = null;
            target.guardianKillWasHired = false;
            return;
        }

        // Kill oleh Guardian masuk ke BP Guardian, bukan backpack player. Credit disimpan pada Entity
        // karena beberapa monster baru mengeluarkan reward setelah animasi kematiannya selesai.
        Guardian killer = target.guardianKillCredit;
        if (killer != null || gp.guardianRewardSource != null) {
            if (killer != null) {
                boolean wasHired = target.guardianKillWasHired;
                target.guardianKillCredit = null;
                target.guardianKillWasHired = false;
                if (wasHired) {                      // upah sewa: koin masuk backpack Guardian
                    killer.recordKillReward(target);
                }
            } else if (gp.guardianRewardSource.isHired()) {
                gp.guardianRewardSource.recordKillReward(target);
            }
            return;
        }

        // set effect Umbral Armor (Ember Verdict): tiap kill beneran = +1 Ember.
        // Dipasang di sini karena Orc & monster biasa gak lewat killMonster(), tapi semuanya lewat giveCoinReward().
        if (gp.armorEffects != null) gp.armorEffects.onKill(target);

        // Bounty Board: titik yang sama kayak koin, jadi kill oleh minion ikut kehitung & pion boss (noDrop) sudah tersaring di atas.
        if (gp.quests != null) gp.quests.onKill(target);

        int amount = Math.max(1, target.coinDrop);
        Item.ItemManager im = Item.ItemManager.get();
        im.add(im.COIN, amount);
        if (gp.speechBubble != null) gp.speechBubble.show("+" + amount + " Coin");
    }

    /**
     * Roll drop Small/Medium HP Potion tiap monster mati (peluangnya di ItemManager).
     * Pion summonan boss (noDrop) dilewati, sama kayak koin, biar gak bisa di-farm.
     */
    public void givePotionReward(Entity target) {
        if (target instanceof Skeleton && ((Skeleton) target).noDrop) return;
        Item.ItemManager.get().rollPotionDrops(gp);
    }

    /** Hadiah (XP, koin, item, bounty) cuma buat kill player, minion, atau hero yang lagi ngikutin player. */
    public boolean earnsReward(Entity target) {
        return !target.noRewardKill && target.guardianKillCredit == null && gp.guardianRewardSource == null;
    }

    /** Dipanggil setelah urusan hadiah selesai, supaya monster yang respawn mulai bersih. */
    public void clearKillCredit(Entity target) {
        target.noRewardKill = false;
        target.guardianKillCredit = null;
        target.guardianKillWasHired = false;
    }

    public void killMonster(Entity target) {
        if (!earnsReward(target)) {
            giveCoinReward(target);          // cuma mengurus upah Guardian sewaan
            clearKillCredit(target);
            return;
        }
        if (race == Race.GOLEMITE && target instanceof Golem && !golemiteEvolved) {
            golemsKilled++;
            updateGolemiteEvolution();
        }
        this.exp += target.getExpValue;
        checkLevelUp();
        giveCoinReward(target);
        givePotionReward(target);
        Item.ItemManager.get().rollMaterialDrops(gp, target);
        // Aksesori: khusus Red Giant Skeleton (sesudah potion, biar pesan dropnya gak ketimpa)
        if (target instanceof RedSkullJuggernaut) Item.ItemManager.get().rollRedSkullDrops(gp);
        // ── TAMBAHAN: trigger capture Death Totem ──
        if (gp.deathTotemManager != null) {
            gp.deathTotemManager.tryCapture(target);
        }
    }

    int walkFrameIndex = 0;
    int runFrameIndex  = 0;
    final int[] RUN_ANIM_ORDER = {0, 1, 2, 1};
    int runAnimCycle = 0;
    int walkAnimTimer  = 0;
    int runAnimTimer  = 0;
    boolean isSprinting = false;

    // Golem form follows the same animation cadence and attack pauses as the Golem entity.
    private static final int GOLEM_FORM_FRAME_TICKS = 7;
    private static final int GOLEM_FORM_ATTACK_COOLDOWN = 120;
    private static final int GOLEM_FORM_SMASH_COOLDOWN = 600;
    private static final int GOLEM_FORM_SMASH_RADIUS = 90;
    private int golemFormAttackTimer = 0;
    private int golemFormAttackFrameIndex = 0;
    private int golemFormAttackCooldown = 0;
    private int golemFormSmashCooldown = 0;
    private boolean golemFormAttackActive = false;
    private boolean golemFormSmashing = false;
    private boolean golemFormHitDone = false;

    public void update() {
        buffs.update();
        updateRibRing();
        if (amuletOn) {   // Death Manifestation
            if (deathSpirit == null) deathSpirit = new DeathSpirit(gp);
            deathSpirit.grave = grave();
            deathSpirit.update();
        }
        updateBurn();
        updateRaceState();
        if (raceTransformTimer > 0) raceTransformTimer--;
        transformFx.tick();
        if (isGolemRaceTransformPlaying()) {
            isMoving = false;
            isSprinting = false;
            return; // animasi perubahan Golem memakai pose transformasi, jadi player ditahan sementara
        }
        this.attack = getTotalDamage();
        gp.initInspectButtons();
        if (scripted) { isMoving = false; return; } // WaterPortal yang menggerakkan player selama lompat portal
        if (jumpCooldown > 0) jumpCooldown--;
        if (isHit) {
            hitFlashTimer--;
            if (hitFlashTimer <= 0) isHit = false;
        }
     // ===== HP REGEN (mulai 5 detik tanpa kena damage, nambah sekali tiap 1 detik) =====
        if (!isDead && life < maxLife) {
            noDamageTimer++;
            if (noDamageTimer >= REGEN_DELAY_FRAMES) {
                regenTickTimer++;
                if (regenTickTimer >= 60) { // 1 detik
                    regenTickTimer = 0;
                    int regenAmount = (int) Math.round(maxLife * REGEN_PERCENT_PER_SECOND);
                    life += regenAmount;
                    if (life > maxLife) life = maxLife;
                }
            }
        } else {
            regenTickTimer = 0;
        }

        skillManager.update();
        // Lagi ngecas sihir (bisa lama kalau F ditahan): skill lain jangan ikut nyala
        if (skillManager.isSpellCasting()) {
            KeyH.vPressed = false;
            KeyH.zPressed = false;
            KeyH.xPressed = false;
            KeyH.rPressed = false;
            if (!skillManager.skillC.auraOn) KeyH.cPressed = false;   // aura yang nyala masih bisa dimatikan
        }
        swim.tick();
        swim.refresh();
        if (swim.isActive()) {   // sambil berenang tidak bisa pakai skill
            KeyH.vPressed = false;
            KeyH.zPressed = false;
            KeyH.xPressed = false;
            if (!skillManager.skillC.auraOn) KeyH.cPressed = false;   // aura yang nyala masih bisa dimatikan
            KeyH.rPressed = false;
            KeyH.fPressed = false;
            KeyH.gPressed = false;
        }
        if (gp.horse != null && gp.horse.isMounted()) {   // di atas kuda: skill dikunci (turun dulu pakai E)
            KeyH.vPressed = false;
            KeyH.zPressed = false;
            KeyH.xPressed = false;
            KeyH.rPressed = false;
            KeyH.fPressed = false;
            KeyH.gPressed = false;
            KeyH.tPressed = false;
            if (!skillManager.skillC.auraOn) KeyH.cPressed = false;   // aura yang nyala masih bisa dimatikan
        }
        if (KeyH.vPressed) {
            skillManager.activateV();
            KeyH.vPressed = false;
        }

        // SkillV lagi jalan: input dikunci (gerak, serang, lompat, skill lain dilewati)
        if (skillManager.skillV.isActive) {
            KeyH.zPressed = false;
            KeyH.xPressed = false;
            KeyH.cPressed = false;
            KeyH.rPressed = false;
            KeyH.fPressed = false;
            KeyH.gPressed = false;
            isMoving = false;
            return;
        }

        if (KeyH.zPressed) {
            skillManager.activateZ();
            KeyH.zPressed = false;
        }
        if (KeyH.xPressed) {
            skillManager.activateX();
            KeyH.xPressed = false;
        }
        if (KeyH.cPressed) {
            skillManager.toggleC();
            KeyH.cPressed = false;
        }
        if (KeyH.rPressed) {
            if (race != Race.HUMAN) toggleRaceForm();
            else skillManager.activateMaw();
            KeyH.rPressed = false;
        }
        // ── Sihir: F = Fireball, G = Thunder Strike ──
        if (KeyH.fPressed) {
            skillManager.activateF();
            KeyH.fPressed = false;
        }
        if (KeyH.gPressed) {
            skillManager.activateG();
            KeyH.gPressed = false;
        }
        // Selama pose cast (sebentar, ~0.4 detik) gerak & serang dikunci
        if (skillManager.isSpellCasting()) {
            KeyH.fPressed = false;
            KeyH.gPressed = false;
            isMoving = false;
            return;
        }

        // ── Tombol T untuk spawn/recall pion DeathTotem ──
        if (KeyH.tPressed) {
            if (gp.deathTotemManager != null) {
                gp.deathTotemManager.trySpawn();
            }
            KeyH.tPressed = false;
        }

        // ===== JUMP INPUT =====
        int jumpStaminaCost = 120;
        if (KeyH.spacePressed && !swim.isActive() && !(gp.horse != null && gp.horse.isMounted()) && jumpState == JumpState.NONE && stamina >= jumpStaminaCost && jumpCooldown == 0) {
            staminaLocked = true;
            showStaminaBar = true;
            stamina -= jumpStaminaCost;
            jumpState = JumpState.PREP;
            jumpTimer = 0;
            jumpDirection = direction;
            jumpCooldown = JUMP_COOLDOWN_TIME;
        }

        // ===== SPRINT + STAMINA =====
        double currentBaseSpeed = buffs.scaleSpeed(isWerewolfTransformed() ? 3.5 : baseSpeed); // kecepatan kejar Werewolf liar
        if (gp.armorEffects != null) currentBaseSpeed *= gp.armorEffects.getSpeedMultiplier(); // Umbral: Ember penuh = +speed
        if (gp.devMode != null) currentBaseSpeed *= gp.devMode.speedMultiplier(); // Dev Mode: pengali kecepatan jalan
        if (race == Race.GOLEMITE) currentBaseSpeed *= 0.95;
        // Bentuk Golemite/Golem berat: boleh berjalan, tetapi tidak boleh sprint.
        boolean sprintAllowedForRace = !(isRaceFormActive() && race == Race.GOLEMITE);
        boolean onHorse = gp.horse != null && gp.horse.isMounted();   // gallop kuda gratis: stamina tidak terkuras, malah pulih
        if (sprintAllowedForRace && !onHorse && KeyH.shiftPressed && stamina > 0 && canSprint && (KeyH.upPressed || KeyH.downPressed || KeyH.leftPressed || KeyH.rightPressed)) {
            speed = currentBaseSpeed * sprintMultiplier;
            stamina -= staminaDrain;
            showStaminaBar = true;
            if (stamina <= 0) {
                stamina = 0;
                canSprint = false;
            }
        } else {
            speed = currentBaseSpeed;
            if (stamina < maxStamina && jumpState == JumpState.NONE) stamina += staminaRegen;
            if (stamina >= maxStamina) {
                stamina = maxStamina;
                canSprint = true;
                if (!staminaLocked) showStaminaBar = false;
            }
        }

        if (swim.isActive()) speed *= 0.62;   // air menahan gerak

        // ===== ATTACK STATE MACHINE =====
        boolean golemFormHitFrame = false;
        if (isGolemRaceFormActive()) {
            if (golemFormAttackCooldown > 0) golemFormAttackCooldown--;
            if (golemFormSmashCooldown > 0) golemFormSmashCooldown--;

            if (golemFormAttackActive) {
                golemFormAttackTimer++;
                if (golemFormAttackTimer >= GOLEM_FORM_FRAME_TICKS) {
                    golemFormAttackTimer = 0;
                    golemFormAttackFrameIndex++;

                    int maxFrames = golemFormSmashing ? 5 : (direction.equals("down") ? 5 : 6);
                    if (golemFormAttackFrameIndex >= maxFrames) {
                        golemFormAttackActive = false;
                        golemFormAttackCooldown = GOLEM_FORM_ATTACK_COOLDOWN;
                        if (golemFormSmashing) golemFormSmashCooldown = GOLEM_FORM_SMASH_COOLDOWN;
                        golemFormAttackFrameIndex = 0;
                        attackFrameIndex = 0;
                        attackState = AttackState.NONE;
                        return;
                    }

                    attackFrameIndex = golemFormAttackFrameIndex;
                    if (golemFormSmashing) {
                        if (golemFormAttackFrameIndex == 4) gp.playSE("GolemSmash.wav", 1.0f);
                    } else if (golemFormAttackFrameIndex == maxFrames - 1) {
                        gp.playSE("GolemPunch.wav");
                    }

                    if (golemFormAttackFrameIndex == 3 && !golemFormHitDone) {
                        golemFormHitDone = true;
                        golemFormHitFrame = true;
                        attackState = AttackState.HIT;
                        attackTimer = 4;
                        attackHit = false;
                    }
                }

                if (!golemFormHitFrame) return;
            }
        }

        if (attackState != AttackState.NONE) {
            if (!golemFormHitFrame) {
                int attackRate = isWerewolfTransformed() ? 2 : 1;
                attackTimer += attackRate;
                attackTotalTimer += attackRate;
                if (buffs.consumeExtraAttackTick()) { // Attack Speed Potion: animasi serangan lebih cepat
                    attackTimer += attackRate;
                    attackTotalTimer += attackRate;
                }
                attackFrameIndex = attackTotalTimer / 5;
                if (attackFrameIndex > 3) attackFrameIndex = 3;
            } else {
                attackTimer = 4; // trigger the shared hitbox/damage checks on Golem frame 3
                attackFrameIndex = golemFormAttackFrameIndex;
            }

            switch (attackState) {
                case WINDUP:
                    if (!wooshPlayed) {
                        sound.playWoosh();
                        wooshPlayed = true;
                    }
                    if (attackTimer >= 4) {
                        attackTimer = 0;
                        attackState = AttackState.HIT;
                    }
                    break;
                case HIT:
                    if (!attackHit && attackTimer >= 4) {
                        Rectangle attackBox = getAttackArea();
                        boolean hitSomething = false;
                        boolean bloodlustEligibleHit = false;

                        // HIT MONSTER
                        // (monsters[] itu isi dunia luar; outsideMonsters() kosong kalau lagi di rumah / domain)
                        for (Entity m : gp.outsideMonsters()) {
                            if (m == null || m.isDead) continue;
                            Rectangle mBox = new Rectangle(m.x + m.solidArea.x, m.y + m.solidArea.y, m.solidArea.width, m.solidArea.height);
                            if (attackBox.intersects(mBox)) {
                                int currentAtk = getTotalDamage();
                                int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                grave().strike(m, damageDealt, attackType >= 2, m::takeDamage);
                                struck = m;
                                if (m instanceof Entitas.Golemite) ((Entitas.Golemite) m).knockbackFrom(this);
                                hitSomething = true;
                                attackHit = true;
                                bloodlustEligibleHit = true;
                                if (!isGolemRaceFormActive()) {
                                    if (currentWeapon != null) {
                                        currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                    } else {
                                        sound.playPunch();
                                    }
                                }
                                break;
                            }
                        }

                        // HIT SKELETON DI DOMAIN
                        if (!attackHit && gp.domainManager != null) {
                            for (Entitas.Skeleton sk : gp.domainManager.getSkeletons()) {
                                if (sk == null || sk.isDead) continue;
                                Rectangle skBox = new Rectangle(sk.x + sk.solidArea.x, sk.y + sk.solidArea.y, sk.solidArea.width, sk.solidArea.height);
                                if (attackBox.intersects(skBox)) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    grave().strike(sk, damageDealt, attackType >= 2, sk::takeDamage);
                                    struck = sk;
                                    sk.knockbackFrom(this);
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    if (!isGolemRaceFormActive()) {
                                        if (currentWeapon != null) currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                        else sound.playPunch();
                                    }
                                    break;
                                }
                            }
                        }
                        
                        
                     // HIT GOLEMITE DI DOMAIN
                        if (!attackHit && gp.domainManager != null) {
                            for (Entitas.Golemite gl : gp.domainManager.getGolemites()) {
                                if (gl == null || !gl.isAlive()) continue;
                                Rectangle glBox = new Rectangle(gl.x + gl.solidArea.x, gl.y + gl.solidArea.y, gl.solidArea.width, gl.solidArea.height);
                                if (attackBox.intersects(glBox)) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    grave().strike(gl, damageDealt, attackType >= 2, gl::takeDamage);
                                    struck = gl;
                                    gl.knockbackFrom(this);
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    if (!isGolemRaceFormActive()) {
                                        if (currentWeapon != null) currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                        else sound.playPunch();
                                    }
                                    break;
                                }
                            }
                        }
                        if (!attackHit && gp.domainManager != null) {
                            for (Entitas.Golem gl : gp.domainManager.getGolems()) {
                                if (gl == null || !gl.isAlive()) continue;
                                Rectangle glBox = new Rectangle(gl.x + gl.solidArea.x, gl.y + gl.solidArea.y, gl.solidArea.width, gl.solidArea.height);
                                if (attackBox.intersects(glBox)) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    grave().strike(gl, damageDealt, attackType >= 2, gl::takeDamage);
                                    struck = gl;
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    if (!isGolemRaceFormActive()) {
                                        if (currentWeapon != null) currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                        else sound.playPunch();
                                    }
                                    break;
                                }
                            }
                        }
                        // HIT DROWNED SOLDIER DI WATER DOMAIN
                        if (!attackHit && gp.domainManager != null) {
                            for (Entitas.DrownedSoldier ds : gp.domainManager.getDrownedSoldiers()) {
                                if (ds == null || !ds.isAlive()) continue;
                                Rectangle dsBox = new Rectangle(ds.x + ds.solidArea.x, ds.y + ds.solidArea.y, ds.solidArea.width, ds.solidArea.height);
                                if (attackBox.intersects(dsBox)) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    grave().strike(ds, damageDealt, attackType >= 2, ds::takeDamage);
                                    struck = ds;
                                    ds.knockbackFrom(this);
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    if (!isGolemRaceFormActive()) {
                                        if (currentWeapon != null) currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                        else sound.playPunch();
                                    }
                                    break;
                                }
                            }
                        }
                     // HIT SKELETON SUMMONAN BOSS (di dalam boss room) — NEW
                        if (!attackHit && gp.domainManager != null) {
                            for (Entitas.Skeleton sk : gp.domainManager.getRoomSkeletons()) {
                                if (sk == null || sk.isDead) continue;
                                Rectangle skBox = new Rectangle(sk.x + sk.solidArea.x, sk.y + sk.solidArea.y, sk.solidArea.width, sk.solidArea.height);
                                if (attackBox.intersects(skBox)) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    grave().strike(sk, damageDealt, attackType >= 2, sk::takeDamage);
                                    struck = sk;
                                    sk.knockbackFrom(this);
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    if (!isGolemRaceFormActive()) {
                                        if (currentWeapon != null) currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                        else sound.playPunch();
                                    }
                                    break;
                                }
                            }
                        }

                        // HIT BOSS SKELETON KING
                        if (!attackHit && gp.domainManager != null && gp.domainManager.getBossSkeleton() != null) {
                            Entitas.SkeletonKing king = gp.domainManager.getBossSkeleton();
                            if (king.alive) {
                                Rectangle kingBox = new Rectangle(king.x + king.solidArea.x, king.y + king.solidArea.y, king.solidArea.width, king.solidArea.height);
                                if (attackBox.intersects(kingBox)) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    grave().strike(king, damageDealt, attackType >= 2, king::takeDamage);
                                    struck = king;
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    if (!isGolemRaceFormActive()) {
                                        if (currentWeapon != null) currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                        else sound.playPunch();
                                    }
                                }
                            }
                        }

                        // HIT NPC
                        if (!attackHit) {
                            for (Entity npc : gp.outsideNpcs()) {
                                if (npc == null || npc.isDead) continue;
                                Rectangle npcBox = new Rectangle(npc.x + npc.solidArea.x, npc.y + npc.solidArea.y, npc.solidArea.width, npc.solidArea.height);
                                if (attackBox.intersects(npcBox)) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    grave().strike(npc, damageDealt, attackType >= 2, npc::takeDamage);
                                    struck = npc;
                                    npc.applyKnockback(direction);
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    break;
                                }
                            }
                        }

                        // HIT GUARDIAN (penjaga keliling peta; bukan Entity jadi nggak ada di monsters[] / npc[])
                        if (!attackHit && gp.inOutsideWorld() && gp.guardians != null) {
                            for (Entitas.Guardian gd : gp.guardians) {
                                if (gd == null || gd.isDead) continue;
                                if (attackBox.intersects(gd.getHitBox())) {
                                    int currentAtk = getTotalDamage();
                                    int damageDealt = (attackType >= 2) ? (int)(currentAtk * 1.5) : currentAtk;
                                    gd.takeDamage(damageDealt, this);
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = true;
                                    break;
                                }
                            }
                        }

                        // HIT BREAKABLE
                        if (!attackHit && gp.inOutsideWorld() && gp.tileM.breakables != null) {   // breakable = objek dunia luar
                            for (breakable b : gp.tileM.breakables) {
                                if (b == null || b.destroyed) continue;
                                if (attackBox.intersects(b.solidArea)) {
                                    b.takeDamage(getTotalDamage(), gp);
                                    hitSomething = true;
                                    attackHit = true;
                                    bloodlustEligibleHit = false; // memukul breakable bukan hit untuk Bloodlust
                                    break;
                                }
                            }
                        }

                        if (hitSomething) {
                            if (!isGolemRaceFormActive()) {
                                if (currentWeapon != null) {
                                    currentWeapon.playAttackSound(attackType, isWeaponEquipped);
                                } else {
                                    sound.playPunch();
                                }
                            }
                        }
                        if (bloodlustEligibleHit && isWerewolfTransformed()) {
                            int heal = Math.max(1, (int) Math.round(getTotalDamage() * 0.10));
                            life = Math.min(maxLife, life + heal);
                        }
                    }

                    if (attackTimer >= 5) {
                        attackTimer = 0;
                        attackState = AttackState.RECOVER;
                    }
                    break;
                case RECOVER:
                    int recoverLimit = isWeaponEquipped ? 10 : 5;
                    if (attackTimer >= recoverLimit) {
                        if (hasComboInput) {
                            attackState = AttackState.WINDUP;
                            attackTimer = 0;
                            attackTotalTimer = 0;
                            attackHit = false;
                            wooshPlayed = false;
                            hasComboInput = false;
                            attackType++;
                        } else {
                            attackState = AttackState.NONE;
                            comboWindowTimer = 25;
                            attackTimer = 0;
                            attackTotalTimer = 0;
                            attackFrameIndex = 0;
                        }
                    }
                    break;
            }
            if (golemFormHitFrame) {
                attackState = AttackState.NONE;
                attackTimer = 0;
            }
            return;
        } else {
            if (comboWindowTimer > 0) {
                comboWindowTimer--;
                if (comboWindowTimer == 0) {
                    attackType = 0;
                }
            }
        }
        
        if (isDead) {
            updateDeadAnim();
            return;
        }
        this.attack = getTotalDamage();
        gp.initInspectButtons();

        // Saat naik perahu, Rowboat yang memindahkan posisi player.
        if (gp.rowboat != null && gp.rowboat.isMounted()) {
            isMoving = false;
            wasMoving = false;
            return;
        }

        // Saat naik kuda, player digeser lewat ridingStep() dan Horse mengikuti kakinya.
        if (gp.horse != null && gp.horse.isMounted()) {
            ridingStep();
            return;
        }

        // ===== JUMP STATE =====
     // ===== JUMP STATE =====
        if (jumpState != JumpState.NONE) {
            showStaminaBar = true;
            staminaLocked = true;
            direction = jumpDirection;
            collisionOn = true;

            switch (jumpState) {
                case PREP:
                    jumpTimer++;
                    if (jumpTimer > 10) {
                        jumpTimer = 0;
                        jumpState = JumpState.AIR;
                    }
                    break;
                case AIR:
                    jumpTimer++;
                    int jdx = 0, jdy = 0, jumpSpeed = 9;
                    switch (direction) {
                        case "up":    jdy = -jumpSpeed; break;
                        case "down":  jdy =  jumpSpeed; break;
                        case "left":  jdx = -jumpSpeed; break;
                        case "right": jdx =  jumpSpeed; break;
                    }
                    collisionOn = false;
                    // Pilih collision sesuai dunia yang aktif (luar / rumah / domain, termasuk Water Domain).
                    // Dulu selain Water Domain jatuhnya ke checkObject() = collision dunia luar, jadi lompat di
                    // domain atau rumah bisa mentok di benda tak terlihat milik dunia luar.
                    if (gp.colision.isBlockedByWorld(this, x + jdx, y + jdy)) collisionOn = true;
                    Entity[] jumpNpcs = gp.outsideNpcs();
                    for (int i = 0; i < jumpNpcs.length; i++) {
                        if (jumpNpcs[i] != null) gp.colision.checkEntity(this, jumpNpcs[i], jdx, jdy);
                    }
                    for (Entity m : gp.outsideMonsters()) {
                        if (m != null && !m.isDead) gp.colision.checkEntity(this, m, jdx, jdy);
                    }

                 // 🔴 FIX: Cek tabrakan dengan GolemMinion saat melompat
                    if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
                        for (Entity gm : gp.deathTotemManager.getMinions()) {
                            if (gm instanceof Tamed.GolemMinion && gm.alive) {
                                gp.colision.checkEntity(this, gm, jdx, jdy);
                            }
                        }
                    }

                    if (!collisionOn) { x += jdx; y += jdy; }
                    if (jumpTimer > 15) {
                        jumpTimer = 0;
                        if (swim.plunge()) {   // jatuhnya di air: langsung kecebur, tanpa pose mendarat
                            jumpState = JumpState.NONE;
                            staminaLocked = false;
                        } else {
                            jumpState = JumpState.LAND;
                        }
                    }
                    break;
                case LAND:
                    jumpTimer++;
                    if (jumpTimer > 8) {
                        jumpTimer = 0;
                        jumpState = JumpState.NONE;
                        staminaLocked = false;
                    }
                    break;
            }
            return;
        }

     // ===== MOVEMENT =====
        int dx = 0, dy = 0;
        boolean moving = false;
        double desiredDX = 0.0, desiredDY = 0.0;
        if (KeyH.upPressed)    { desiredDY -= speed; direction = "up";   moving = true; }
        if (KeyH.downPressed)  { desiredDY += speed; direction = "down";  moving = true; }
        if (KeyH.leftPressed)  { desiredDX -= speed; direction = "left";  moving = true; }
        if (KeyH.rightPressed) { desiredDX += speed; direction = "right"; moving = true; }
        if (desiredDX == 0.0 || Math.signum(desiredDX) != Math.signum(raceMoveRemainderX)) raceMoveRemainderX = 0.0;
        if (desiredDY == 0.0 || Math.signum(desiredDY) != Math.signum(raceMoveRemainderY)) raceMoveRemainderY = 0.0;
        double accumulatedDX = desiredDX + raceMoveRemainderX;
        double accumulatedDY = desiredDY + raceMoveRemainderY;
        dx = (int) accumulatedDX;
        dy = (int) accumulatedDY;
        raceMoveRemainderX = accumulatedDX - dx;
        raceMoveRemainderY = accumulatedDY - dy;

        if (debugNoClip) {
            collisionOn = false; 
            x += dx;
            y += dy;

        } else {
            // Geser player dengan collision PER SUMBU (wall sliding): kalau gerak diagonal, mis. S + D,
            // terhalang di satu sisi, sumbu yang masih bebas tetap jalan. Detailnya ada di moveWithCollision().
            moveWithCollision(dx, dy);
        }

        wasMoving = moving;
        isMoving = moving;
        swim.animate(moving, isSprinting || (KeyH.shiftPressed && moving && canSprint && stamina > 0));

        // ===== ANIMASI WALK / RUN =====
        isSprinting = sprintAllowedForRace && KeyH.shiftPressed && moving && stamina > 0 && canSprint;
        boolean skeletonUsesWalkForSprint = isRaceFormActive() && race == Race.SKELETON;
        if (moving) {
            if (isSprinting && !skeletonUsesWalkForSprint) {
                runAnimTimer++;
                if (runAnimTimer >= 6) {
                    runAnimCycle = (runAnimCycle + 1) % RUN_ANIM_ORDER.length;
                    runFrameIndex = RUN_ANIM_ORDER[runAnimCycle];
                    runAnimTimer = 0;
                }
                walkFrameIndex = 0;
            } else {
                // Skeleton tidak punya sprite run: percepat siklus walk saat sprint agar kaki tetap bergerak.
                walkAnimTimer++;
                int walkFrameDuration = isGolemRaceFormActive() ? 8
                        : (isWerewolfTransformed() ? 6 : (isSprinting ? 4 : 8));
                if (walkAnimTimer >= walkFrameDuration) {
                    walkFrameIndex = (walkFrameIndex + 1) % 6;
                    walkAnimTimer = 0;
                    if (isGolemRaceFormActive() && (walkFrameIndex == 2 || walkFrameIndex == 5)) {
                        gp.playSE("GolemFootStep.wav");
                    }
                }
                runFrameIndex = 0;
            }
        } else {
            walkFrameIndex = 0;
            runAnimCycle = 0;
            runFrameIndex = 0;
            walkAnimTimer = 0;
            runAnimTimer = 0;
            
            idleAnimTimer++;
            if (idleAnimTimer >= (isGolemRaceFormActive() ? 30 : 10)) {
                idleFrameIndex = (idleFrameIndex + 1) % idleFrontFrames.length;
                idleAnimTimer = 0;
            }
        }
        wasMoving = moving;
    }

    private double rideRemainderX = 0.0, rideRemainderY = 0.0;

    /**
     * Satu tick waktu naik kuda. Arah & collision sama seperti jalan biasa (moveWithCollision), tapi lebih cepat
     * (trot, Shift = gallop tanpa stamina) dan badan kuda yang lebih lebar ikut dicek lewat Horse.canStandAt().
     */
    private void ridingStep() {
        isMoving = false;
        wasMoving = false;
        isSprinting = false;
        walkFrameIndex = 0;
        runFrameIndex = 0;
        walkAnimTimer = 0;
        runAnimTimer = 0;

        boolean gallop = KeyH.shiftPressed;
        double v = gallop ? World.Horse.GALLOP_SPEED : World.Horse.TROT_SPEED;
        v = buffs.scaleSpeed(v);
        if (gp.devMode != null) v *= gp.devMode.speedMultiplier();

        boolean moving = false;
        double ddx = 0.0, ddy = 0.0;
        if (KeyH.upPressed)    { ddy -= v; direction = "up";    moving = true; }
        if (KeyH.downPressed)  { ddy += v; direction = "down";  moving = true; }
        if (KeyH.leftPressed)  { ddx -= v; direction = "left";  moving = true; }
        if (KeyH.rightPressed) { ddx += v; direction = "right"; moving = true; }
        if (ddx == 0.0 || Math.signum(ddx) != Math.signum(rideRemainderX)) rideRemainderX = 0.0;
        if (ddy == 0.0 || Math.signum(ddy) != Math.signum(rideRemainderY)) rideRemainderY = 0.0;
        double accX = ddx + rideRemainderX, accY = ddy + rideRemainderY;
        int dx = (int) accX, dy = (int) accY;
        rideRemainderX = accX - dx;
        rideRemainderY = accY - dy;

        rideAxis(dx, 0);
        rideAxis(0, dy);

        if (!moving) {
            idleAnimTimer++;
            if (idleAnimTimer >= 10) {
                idleFrameIndex = (idleFrameIndex + 1) % idleFrontFrames.length;
                idleAnimTimer = 0;
            }
        }
        gp.horse.syncRider(x, y, direction, moving, gallop && moving);
    }

    /** Geser satu sumbu per langkah <= 3 piksel (supaya tidak menembus benda tipis); berhenti kalau mentok. */
    private void rideAxis(int dx, int dy) {
        int total = Math.abs(dx != 0 ? dx : dy);
        int sign = (dx != 0 ? dx : dy) < 0 ? -1 : 1;
        while (total > 0) {
            int step = Math.min(3, total);
            total -= step;
            int sx = dx != 0 ? sign * step : 0, sy = dy != 0 ? sign * step : 0;
            int ox = x, oy = y;
            moveWithCollision(sx, sy);
            if (x == ox && y == oy) return;
            // Badan kuda lebih lebar dari badan player: kalau di tujuan nabrak (dan sebelumnya tidak), batalkan.
            int t = gp.tileSize;
            if (!gp.horse.canStandAt(x + t / 2, y + t) && gp.horse.canStandAt(ox + t / 2, oy + t)) {
                x = ox;
                y = oy;
                return;
            }
        }
    }

    public Rectangle getAttackArea() {
        if (isGolemRaceFormActive() && golemFormAttackActive) {
            int centerX = x + solidArea.x + solidArea.width / 2;
            int centerY = y + solidArea.y + solidArea.height / 2;
            if (golemFormSmashing) {
                return new Rectangle(centerX - GOLEM_FORM_SMASH_RADIUS,
                        centerY - GOLEM_FORM_SMASH_RADIUS,
                        GOLEM_FORM_SMASH_RADIUS * 2, GOLEM_FORM_SMASH_RADIUS * 2);
            }

            int reach = 55;
            int spread = 28;
            switch (direction) {
                case "up":    return new Rectangle(centerX - spread, centerY - solidArea.height / 2 - reach, spread * 2, reach);
                case "down":  return new Rectangle(centerX - spread, centerY + solidArea.height / 2, spread * 2, reach);
                case "left":  return new Rectangle(centerX - solidArea.width / 2 - reach, centerY - spread, reach, spread * 2);
                case "right": return new Rectangle(centerX + solidArea.width / 2, centerY - spread, reach, spread * 2);
            }
        }

        int reach = 15;
        if (attackType >= 2) {
            switch (direction) {
                case "up":    return new Rectangle(x - 12, y - reach, gp.tileSize + 24, reach);
                case "down":  return new Rectangle(x - 12, y + gp.tileSize, gp.tileSize + 24, reach);
                case "left":  return new Rectangle(x - reach, y - 12, reach, gp.tileSize + 24);
                case "right": return new Rectangle(x + gp.tileSize, y - 12, reach, gp.tileSize + 24);
            }
        } else {
            switch (direction) {
                case "up":    return new Rectangle(x, y - reach, gp.tileSize, reach);
                case "down":  return new Rectangle(x, y + gp.tileSize, gp.tileSize, reach);
                case "left":  return new Rectangle(x - reach, y, reach, gp.tileSize);
                case "right": return new Rectangle(x + gp.tileSize, y, reach, gp.tileSize);
            }
        }
        return null;
    }

    @Override
    public void drawShadow(Graphics2D g2) {
        if (gp.horse != null && gp.horse.isMounted()) return;   // di atas kuda: bayangannya bayangan kuda
        super.drawShadow(g2);
    }

    public void draw(Graphics2D g2) {
        boolean roh = amuletOn && deathSpirit != null && !isDead && !scripted;
        boolean rohDepan = roh && deathSpirit.front();
        if (roh && !rohDepan) deathSpirit.draw(g2);
        drawCore(g2);
        if (roh && rohDepan) {
            deathSpirit.draw(g2);
            drawHPBar(g2); // bar HP jangan ketutup roh
        }
        drawBurn(g2);   // api di badan (di atas semua pose & efek transformasi)
    }

    private void drawCore(Graphics2D g2) {
        drawHPBar(g2);
        if (mobForm != null && !isDead) { mobForm.draw(g2, this); return; }   // Dev Mode: Morph
        if (transformFx.isGolemEffect()) {   // Golem+: efek di tanah -> badan -> batu & debu di depan badan
            transformFx.drawBack(g2);
            if (isGolemRaceTransformPlaying()) drawGolemRaceTransform(g2);
            else drawBody(g2);
            transformFx.drawFront(g2);
            return;
        }
        if (isGolemRaceTransformPlaying()) { drawGolemRaceTransform(g2); return; }
        if (!transformFx.isRaceEffect()) { drawBody(g2); return; }

        // transformasi: efek di tanah -> badan (masih wujud lama sampai puncak efek) -> serpihan di depan badan
        transformFx.drawBack(g2);
        boolean actualForm = raceFormActive;
        raceFormActive = transformFx.displaysForm();   // cuma buat gambar; langsung dikembalikan
        Graphics2D body = transformFx.bodyGraphics(g2);
        try {
            drawBody(body);
        } finally {
            body.dispose();
            raceFormActive = actualForm;
        }
        transformFx.drawFront(g2);
    }

    /** Senjata yang lagi dipakai, buat digambar di tangan; null kalau tangan kosong, lagi megang pancingan, atau naik kuda. */
    private Weapon heldWeapon() {
        if (!isWeaponEquipped || (gp.fishing != null && (gp.fishing.isRodReady() || gp.fishing.isFishing()))) return null;
        if (gp.horse != null && gp.horse.isMounted()) return null;   // di atas kuda tangan kosong, senjata tidak digambar
        return currentWeapon;
    }

    /** Sprite lompat (badan + baju / armor). frameIndex: 0 = jongkok (tolak / mendarat), 1 = melayang. */
    private void drawJumpSprite(Graphics2D g2, String dir, int frameIndex, int drawY) {
        BufferedImage image = null;
        switch (dir) {
            case "up":    image = jumpUpFrames[frameIndex];    break;
            case "down":  image = jumpDownFrames[frameIndex];  break;
            case "left":  image = jumpLeftFrames[frameIndex];  break;
            case "right": image = jumpRightFrames[frameIndex]; break;
        }
        int size = gp.tileSize * 2;
        int drawX = screenX - gp.tileSize / 2;
        Weapon held = heldWeapon();
        HeldWeapon.draw(g2, held, true, "jump", dir, frameIndex, image, drawX, drawY, size);
        Gfx.Fx.sprite(g2, image, drawX, drawY, size, size);

        if (currentArmor != null) {
            // sprite armor disimpan per index frame jump BODY (beda sama baju dasar yang indexnya kebalik)
            BufferedImage armorBody = currentArmor.getBody("jump", frameIndex, dir);
            if (armorBody != null) g2.drawImage(armorBody, drawX, drawY, size, size, null);
        } else if (currentCloth != null) {
            BufferedImage clothJump = currentCloth.getJumpFrame((frameIndex == 0) ? 1 : 0, dir);
            if (clothJump != null) g2.drawImage(clothJump, drawX, drawY, size, size, null);
        }
        BufferedImage jumpHead = headLayer("jump", frameIndex, dir);
        if (jumpHead != null) g2.drawImage(jumpHead, drawX, drawY, size, size, null);
        HeldWeapon.draw(g2, held, false, "jump", dir, frameIndex, image, drawX, drawY, size);
    }

    /** Badan player sesuai keadaan sekarang (berenang / wujud ras / manusia). */
    private void drawBody(Graphics2D g2) {
        BufferedImage image = null;

        if (swim.isActive()) {
            skillManager.draw(g2);
            swim.drawBack(g2);
            if (isRaceFormActive()) {   // wujud ras: sprite aslinya diturunkan lalu dipotong di garis air
                java.awt.Shape beforeClip = g2.getClip();
                g2.clipRect(-20000, -20000, 40000, 20000 + screenY + Swimming.SURFACE);
                Graphics2D sunk = (Graphics2D) g2.create();
                sunk.translate(0, 3 + swim.plungeDepth());
                Gfx.Fx.unrecorded(true);
                drawRaceForm(sunk);
                Gfx.Fx.unrecorded(false);
                sunk.dispose();
                g2.setClip(beforeClip);
            } else if (swim.isPlungeFalling()) {
                // pose melayang diteruskan jatuh menembus permukaan air
                java.awt.Shape beforeClip = g2.getClip();
                g2.clipRect(-20000, -20000, 40000, 20000 + screenY + Swimming.SURFACE + 1);
                Gfx.Fx.unrecorded(true);   // jangan lempar bayangan dari badan yang sudah di air
                drawJumpSprite(g2, jumpDirection, 1, screenY - (gp.tileSize / 3) + swim.plungeDepth());
                Gfx.Fx.unrecorded(false);
                g2.setClip(beforeClip);
            } else {
                swim.drawSwimmer(g2);
            }
            swim.drawFront(g2);
            drawStaminaBar(g2);
            return;
        }
        swim.drawLeftovers(g2);

        if (isRaceFormActive() && drawRaceForm(g2)) return;

        if (isDead) {
            int safeIdx = Math.min(deadFrameIndex, DEAD_FRAME_COUNT - 1);
            switch (direction) {
                case "down":  image = deadFrontFrames[safeIdx]; break;
                case "up":    image = deadBackFrames[safeIdx];  break;
                case "left":  image = deadLeftFrames[safeIdx];  break;
                case "right": image = deadRightFrames[safeIdx]; break;
            }

            int drawSize = gp.tileSize * 2;
            int drawX = screenX - gp.tileSize / 2;
            int drawY = screenY - (gp.tileSize / 3);

            drawShadow(g2);

            if (image != null) {
                Gfx.Fx.sprite(g2, image, drawX, drawY, drawSize, drawSize);
            }

            if (currentArmor != null) {
                BufferedImage armorBody = currentArmor.getBody("dead", safeIdx, direction);
                if (armorBody != null) g2.drawImage(armorBody, drawX, drawY, drawSize, drawSize, null);
            } else if (currentCloth != null) {
                BufferedImage clothImage = currentCloth.getDeadFrame(safeIdx, direction);
                if (clothImage != null) {
                    g2.drawImage(clothImage, drawX, drawY, drawSize, drawSize, null);
                }
            }
            BufferedImage deadHead = headLayer("dead", safeIdx, direction);
            if (deadHead != null) g2.drawImage(deadHead, drawX, drawY, drawSize, drawSize, null);
            return;
        }

        // SkillV: frame attack di-loop oleh skill (frame-nya diatur SkillV, kita tinggal gambar)
        if (skillManager.skillV.isPunching()) {
            skillManager.draw(g2); // afterimage di belakang player
            drawShadow(g2);
            drawPunchFrame(g2, skillManager.skillV.getPunchFrame(), direction, screenX, screenY, 1f, null);
            return;
        }

        // Sihir (F/G): pose cast pakai frame pukulan yang sudah ada (frame-nya diatur skill), efek sihir ikut digambar
        int castFrame = skillManager.getCastPoseFrame();
        if (castFrame >= 0) {
            drawShadow(g2);
            drawPunchFrame(g2, castFrame, direction, screenX, screenY, 1f, null);
            skillManager.draw(g2); // cahaya di tangan + efek sihir di atas player
            return;
        }


        // Efek skill (rahang Leviathan, aura, dll) harus tetap digambar waktu animasi serang,
        // kalau nggak, dia hilang pas attack karena blok serang di bawah langsung return.
        if (attackState != AttackState.NONE) skillManager.draw(g2);

        if (attackState != AttackState.NONE) {
            if (attackType == 1) {
                switch (direction) {
                    case "up":    image = attackUpFrames[attackFrameIndex];    break;
                    case "down":  image = attackDownFrames[attackFrameIndex];  break;
                    case "left":  image = attackLeftFrames[attackFrameIndex];  break;
                    case "right": image = attackRightFrames[attackFrameIndex]; break;
                }
            } else if (attackType == 2) {
                switch (direction) {
                    case "up":    image = swingUpFrames[attackFrameIndex];    break;
                    case "down":  image = swingDownFrames[attackFrameIndex];  break;
                    case "left":  image = swingLeftFrames[attackFrameIndex];  break;
                    case "right": image = swingRightFrames[attackFrameIndex]; break;
                }
            } else if (attackType == 3) {
                switch (direction) {
                    case "up":    image = state3UpFrames[attackFrameIndex];    break;
                    case "down":  image = state3DownFrames[attackFrameIndex];  break;
                    case "left":  image = state3LeftFrames[attackFrameIndex];  break;
                    case "right": image = state3RightFrames[attackFrameIndex]; break;
                }
            } else if (attackType == 4) {
                switch (direction) {
                    case "up":    image = state4UpFrames[attackFrameIndex];    break;
                    case "down":  image = state4DownFrames[attackFrameIndex];  break;
                    case "left":  image = state4LeftFrames[attackFrameIndex];  break;
                    case "right": image = state4RightFrames[attackFrameIndex]; break;
                }
            }
 
            int attackDrawSize = gp.tileSize * 2;
            int attackDrawX    = screenX - gp.tileSize / 2;
            int attackDrawY    = screenY - (gp.tileSize / 3);
 
            drawShadow(g2);
 
            if (image != null) {
                Gfx.Fx.sprite(g2, image, attackDrawX, attackDrawY, attackDrawSize, attackDrawSize);
            }
 
            if (currentArmor != null) {
                BufferedImage armorBody = currentArmor.getBody(PlayerArmor.attackState(attackType), attackFrameIndex, direction);
                if (armorBody != null) {
                    g2.drawImage(armorBody, attackDrawX, attackDrawY, attackDrawSize, attackDrawSize, null);
                }
            } else if (currentCloth != null) {
                boolean canDrawCloth = (attackType <= 2) || (isWeaponEquipped && currentCloth.hasWeaponStates());
                if (canDrawCloth) {
                    BufferedImage clothImage = currentCloth.getFrame(attackType, attackFrameIndex, direction);
                    if (clothImage != null) {
                        g2.drawImage(clothImage, attackDrawX, attackDrawY, attackDrawSize, attackDrawSize, null);
                    }
                }
            }
 
            if (isWeaponEquipped && currentWeapon != null) {
                BufferedImage weaponImage = null;
                if (attackType == 1) {
                    switch (direction) {
                        case "up":    weaponImage = currentWeapon.wpState1Up[attackFrameIndex];    break;
                        case "down":  weaponImage = currentWeapon.wpState1Down[attackFrameIndex];  break;
                        case "left":  weaponImage = currentWeapon.wpState1Left[attackFrameIndex];  break;
                        case "right": weaponImage = currentWeapon.wpState1Right[attackFrameIndex]; break;
                    }
                } else if (attackType == 2) {
                    switch (direction) {
                        case "up":    weaponImage = currentWeapon.wpState2Up[attackFrameIndex];    break;
                        case "down":  weaponImage = currentWeapon.wpState2Down[attackFrameIndex];  break;
                        case "left":  weaponImage = currentWeapon.wpState2Left[attackFrameIndex];  break;
                        case "right": weaponImage = currentWeapon.wpState2Right[attackFrameIndex]; break;
                    }
                } else if (attackType == 3) {
                    switch (direction) {
                        case "up":    weaponImage = currentWeapon.wpState3Up[attackFrameIndex];    break;
                        case "down":  weaponImage = currentWeapon.wpState3Down[attackFrameIndex];  break;
                        case "left":  weaponImage = currentWeapon.wpState3Left[attackFrameIndex];  break;
                        case "right": weaponImage = currentWeapon.wpState3Right[attackFrameIndex]; break;
                    }
                } else if (attackType == 4) {
                    switch (direction) {
                        case "up":    weaponImage = currentWeapon.wpState4Up[attackFrameIndex];    break;
                        case "down":  weaponImage = currentWeapon.wpState4Down[attackFrameIndex];  break;
                        case "left":  weaponImage = currentWeapon.wpState4Left[attackFrameIndex];  break;
                        case "right": weaponImage = currentWeapon.wpState4Right[attackFrameIndex]; break;
                    }
                }
 
                if (weaponImage != null) {
                    g2.drawImage(weaponImage, attackDrawX, attackDrawY, attackDrawSize, attackDrawSize, null);
                }
            }

            BufferedImage attackHead = headLayer(PlayerArmor.attackState(attackType), attackFrameIndex, direction);
            if (attackHead != null) {
                g2.drawImage(attackHead, attackDrawX, attackDrawY, attackDrawSize, attackDrawSize, null);
            }
            return;
        }

        if (!(scripted && scriptSink > 0)) skillManager.draw(g2); // bar cooldown skill ikut hilang saat tenggelam di air portal

        if (jumpState != JumpState.NONE || scripted) {
            // lompat biasa: pose ditentukan jumpState. Lompat berskrip (portal air): pose ditentukan WaterPortal.
            boolean airPose = scripted ? scriptAir : (jumpState == JumpState.AIR);
            String jumpDir = scripted ? scriptDir : jumpDirection;
            int jumpFrameIndex = airPose ? 1 : 0;
            if (!scripted) drawStaminaBar(g2);
            if (!scripted || scriptShadow) drawShadow(g2);

            int jumpDrawY = screenY - (gp.tileSize / 3);
            if (!scripted && airPose) jumpDrawY -= 16;
            if (scripted) jumpDrawY += scriptSink - scriptLift;

            // tenggelam: semua yang ada di bawah garis air dipotong, jadi badan "masuk" ke air
            java.awt.Shape oldClip = g2.getClip();
            if (scripted && scriptSink > 0) {
                g2.clipRect(-20000, -20000, 40000, 20000 + screenY + scriptWaterLine);
            }

            drawJumpSprite(g2, jumpDir, jumpFrameIndex, jumpDrawY);
            g2.setClip(oldClip);
            return;
        }

        int drawSize = gp.tileSize * 2;
        int drawX = screenX - gp.tileSize / 2;
        int drawY = screenY - (gp.tileSize / 3);

        if (isSprinting) {
            switch (direction) {
                case "down":  image = runFrontFrames[runFrameIndex];  break;
                case "up":    image = runBackFrames[runFrameIndex];   break;
                case "left":  image = runLeftFrames[runFrameIndex];   break;
                case "right": image = runRightFrames[runFrameIndex];  break;
            }
        } else if (isMoving) {
            switch (direction) {
                case "down":  image = walkFrontFrames[walkFrameIndex]; break;
                case "up":    image = walkBackFrames[walkFrameIndex];  break;
                case "left":  image = walkLeftFrames[walkFrameIndex];  break;
                case "right": image = walkRightFrames[walkFrameIndex]; break;
                case "emote": image = hi; break;
            }
        } else {
            switch (direction) {
                case "down":  image = idleFrontFrames[idleFrameIndex]; break;
                case "up":    image = idleBackFrames[idleFrameIndex];  break;
                case "left":  image = idleLeftFrames[idleFrameIndex];  break;
                case "right": image = idleRightFrames[idleFrameIndex]; break;
                default:      image = idleFrontFrames[idleFrameIndex]; break;
            }
        }

        drawStaminaBar(g2);

        int shadowWidth  = gp.tileSize - 20;
        int shadowHeight = gp.tileSize / 4;
        int shadowX = drawX + (drawSize - shadowWidth) / 2;
        int shadowY = (screenY + gp.tileSize) - (shadowHeight / 2);

        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, shadowX, shadowY, shadowWidth, shadowHeight);

        // senjata di tangan: state & frame-nya sama persis dengan badan, jadi ikut ayunan tangan
        Weapon held = heldWeapon();
        String heldState = isSprinting ? "run" : (isMoving ? "walk" : "idle");
        int heldFrame = isSprinting ? runFrameIndex : (isMoving ? walkFrameIndex : 0);
        HeldWeapon.draw(g2, held, true, heldState, direction, heldFrame, image, drawX, drawY, drawSize);

        Gfx.Fx.sprite(g2, image, drawX, drawY, drawSize, drawSize);

        if (currentArmor != null) {
            String armorState = isSprinting ? "run" : (isMoving ? "walk" : "idle");
            int armorFrame = isSprinting ? runFrameIndex : (isMoving ? walkFrameIndex : 0);
            BufferedImage armorBody = currentArmor.getBody(armorState, armorFrame, direction);
            if (armorBody != null) g2.drawImage(armorBody, drawX, drawY, drawSize, drawSize, null);
        } else if (currentCloth != null) {
            BufferedImage clothImage = null;
            if (isSprinting) {
                clothImage = currentCloth.getRunFrame(runFrameIndex, direction);
            } else if (isMoving) {
                clothImage = currentCloth.getWalkFrame(walkFrameIndex, direction);
            } else {
                clothImage = currentCloth.getIdleFrame(direction);
            }
            if (clothImage != null)
                g2.drawImage(clothImage, drawX, drawY, drawSize, drawSize, null);
        }

        BufferedImage head = headLayer(heldState, heldFrame, direction);
        if (head != null) g2.drawImage(head, drawX, drawY, drawSize, drawSize, null);

        HeldWeapon.draw(g2, held, false, heldState, direction, heldFrame, image, drawX, drawY, drawSize);
    }

    /** Gambar wujud ras yang aktif; false = pakai sprite manusia. */
    private boolean drawRaceForm(Graphics2D g2) {
        switch (race) {
            case WEREWOLF: drawWerewolfForm(g2); return true;
            case SKELETON: drawSkeletonForm(g2); return true;
            case GOLEMITE:
                if (golemiteEvolved) { drawGolemRaceForm(g2); return true; }
                if (!isDead) { drawGolemiteForm(g2); return true; } // Golemite gak punya animasi mati -> pakai sprite manusia
                return false;
            default: return false;
        }
    }

    /** Golemite yang berevolusi memakai animasi Golem; HP/damage tetap milik player. */
    private void drawGolemRaceForm(Graphics2D g2) {
        Golem.preloadImages();
        BufferedImage frame = null;
        if (isDead) {
            frame = Golem.S_dead[Math.min(deadFrameIndex, Golem.S_dead.length - 1)];
        } else if (golemFormAttackActive && golemFormSmashing) {
            int frameIndex = Math.min(golemFormAttackFrameIndex, 4);
            switch (direction) {
                case "down": frame = Golem.S_smashFront[frameIndex]; break;
                case "up": frame = Golem.S_smashBack[frameIndex]; break;
                case "left": frame = Golem.S_smashLeft[frameIndex]; break;
                case "right": frame = Golem.S_smashRight[frameIndex]; break;
            }
        } else if (golemFormAttackActive) {
            int maxFrames = direction.equals("down") ? 5 : 6;
            int frameIndex = Math.min(golemFormAttackFrameIndex, maxFrames - 1);
            switch (direction) {
                case "down": frame = Golem.S_attackFront[frameIndex]; break;
                case "up": frame = Golem.S_attackBack[frameIndex]; break;
                case "left": frame = Golem.S_attackLeft[frameIndex]; break;
                case "right": frame = Golem.S_attackRight[frameIndex]; break;
            }
        } else if (isMoving || isSprinting) {
            int index = Math.floorMod(walkFrameIndex, 6);
            switch (direction) {
                case "down": frame = Golem.S_walkFront[index]; break;
                case "up": frame = Golem.S_walkBack[index]; break;
                case "left": frame = Golem.S_walkLeft[index]; break;
                case "right": frame = Golem.S_walkRight[index]; break;
            }
        } else {
            int index = Math.floorMod(idleFrameIndex, 2);
            switch (direction) {
                case "down": frame = Golem.S_idleFront[index]; break;
                case "up": frame = Golem.S_idleBack[index]; break;
                case "left": frame = Golem.S_idleLeft[index]; break;
                case "right": frame = Golem.S_idleRight[index]; break;
            }
        }

        int drawSize = gp.tileSize * 3;
        int drawX = screenX - gp.tileSize;
        int drawY = screenY - gp.tileSize;
        int shadowW = (int) (drawSize * 0.55);
        int shadowH = shadowW / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + drawSize / 2 - shadowW / 2, drawY + drawSize - shadowH - 20, shadowW, shadowH);
        if (frame != null) {
            if (isDead) {
                // Golem corpse uses the same small grounded offset as the entity.
                g2.drawImage(frame, drawX - 3, drawY + 3, drawSize, drawSize, null);
            } else {
                Gfx.Fx.sprite(g2, frame, drawX, drawY, drawSize, drawSize);
            }
        }
        if (!isDead) {
            drawStaminaBar(g2);
            if (skillManager != null) skillManager.draw(g2);
        }
    }

    private static BufferedImage[] byDirection(String dir, BufferedImage[] front, BufferedImage[] back,
                                               BufferedImage[] left, BufferedImage[] right) {
        switch (dir) {
            case "up":    return back;
            case "left":  return left;
            case "right": return right;
            default:      return front;
        }
    }

    /** Bentuk Skeleton: pakai sprite Skeleton liar; HP/damage tetap milik player. */
    private void drawSkeletonForm(Graphics2D g2) {
        Skeleton.preloadImages();
        BufferedImage body = null, weapon = null;
        if (isDead) {
            BufferedImage[] arr = byDirection(direction, Skeleton.S_deathFront, Skeleton.S_deathBack,
                                              Skeleton.S_deathLeft, Skeleton.S_deathRight);
            body = arr[Math.min(Math.max(0, deadFrameIndex), arr.length - 1)];
        } else if (attackState != AttackState.NONE) {
            int f = Math.min(3, Math.max(0, attackFrameIndex));
            boolean second = (attackType % 2 == 0);
            BufferedImage[] swing = second
                ? byDirection(direction, Skeleton.S_swing2Front, Skeleton.S_swing2Back, Skeleton.S_swing2Left, Skeleton.S_swing2Right)
                : byDirection(direction, Skeleton.S_swing1Front, Skeleton.S_swing1Back, Skeleton.S_swing1Left, Skeleton.S_swing1Right);
            BufferedImage[] wp = second
                ? byDirection(direction, Skeleton.S_wp2Front, Skeleton.S_wp2Back, Skeleton.S_wp2Left, Skeleton.S_wp2Right)
                : byDirection(direction, Skeleton.S_wp1Front, Skeleton.S_wp1Back, Skeleton.S_wp1Left, Skeleton.S_wp1Right);
            body = swing[f];
            weapon = wp[f];
        } else if (isMoving || isSprinting) {
            BufferedImage[] arr = byDirection(direction, Skeleton.S_walkFront, Skeleton.S_walkBack,
                                              Skeleton.S_walkLeft, Skeleton.S_walkRight);
            body = arr[Math.floorMod(walkFrameIndex, arr.length)];
        } else {
            BufferedImage[] arr = byDirection(direction, Skeleton.S_idleFront, Skeleton.S_idleBack,
                                              Skeleton.S_idleLeft, Skeleton.S_idleRight);
            body = arr[Math.floorMod(idleFrameIndex, arr.length)];
        }

        // ukuran & posisi sama persis dengan Skeleton.draw() dan sprite mati player
        int drawSize = gp.tileSize * 2;
        int drawX = screenX - gp.tileSize / 2;
        int drawY = screenY - (gp.tileSize / 3);
        drawShadow(g2);
        if (body != null)   Gfx.Fx.sprite(g2, body, drawX, drawY, drawSize, drawSize);
        if (weapon != null) g2.drawImage(weapon, drawX, drawY, drawSize, drawSize, null);
        if (!isDead) {
            drawStaminaBar(g2);
            if (skillManager != null) skillManager.draw(g2);
        }
    }

    /** Bentuk Golemite (sebelum evolve): pakai sprite Golemite liar; HP/damage tetap milik player. */
    private void drawGolemiteForm(Graphics2D g2) {
        Golemite.preloadImages();
        int d;
        switch (direction) {
            case "up":    d = 1; break;
            case "left":  d = 2; break;
            case "right": d = 3; break;
            default:      d = 0; break;
        }
        BufferedImage frame;
        if (attackState != AttackState.NONE) {
            frame = Golemite.punchFrame(d, Math.min(3, Math.max(0, attackFrameIndex)));
        } else {
            frame = Golemite.walkFrame(d, (isMoving || isSprinting) ? Math.floorMod(walkFrameIndex, 6) : 0);
        }

        // ukuran & posisi sama dengan Golemite.draw()
        int drawSize = gp.tileSize * 3;
        int drawX = screenX - gp.tileSize;
        int drawY = screenY - gp.tileSize;
        int spriteY = drawY + (int) (drawSize * 0.11);
        int shadowW = (int) (drawSize * 0.55);
        int shadowH = shadowW / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + drawSize / 2 - shadowW / 2, drawY + drawSize - shadowH - drawSize / 7, shadowW, shadowH);
        if (frame != null) Gfx.Fx.sprite(g2, frame, drawX, spriteY, drawSize, drawSize);
        drawStaminaBar(g2);
        if (skillManager != null) skillManager.draw(g2);
    }

    /** Menggambar sprite pemain menggunakan sheet Werewolf liar; HP/damage tetap milik player. */
    private void drawWerewolfForm(Graphics2D g2) {
        WerewolfSprite sprite = WerewolfSprite.get(gp.tileSize / 40.0);
        int dirIndex;
        switch (direction) {
            case "right": dirIndex = WerewolfSprite.RIGHT; break;
            case "left":  dirIndex = WerewolfSprite.LEFT;  break;
            case "up":    dirIndex = WerewolfSprite.UP;    break;
            default:       dirIndex = WerewolfSprite.DOWN;  break;
        }

        BufferedImage frame;
        if (isDead) {
            frame = sprite.dead[dirIndex][Math.min(deadFrameIndex, WerewolfSprite.DEAD_FRAMES - 1)];
        } else if (attackState != AttackState.NONE) {
            BufferedImage[][] attackFrames = (attackType % 2 == 0) ? sprite.attack4 : sprite.attack3;
            frame = attackFrames[dirIndex][Math.min(3, Math.max(0, attackFrameIndex))];
        } else if (isSprinting) {
            frame = sprite.run[dirIndex][Math.min(runFrameIndex, WerewolfSprite.RUN_FRAMES - 1)];
        } else if (isMoving) {
            frame = sprite.walk[dirIndex][Math.min(walkFrameIndex, WerewolfSprite.WALK_FRAMES - 1)];
        } else {
            frame = sprite.idle[dirIndex][Math.min(idleFrameIndex, WerewolfSprite.IDLE_FRAMES - 1)];
        }

        drawShadow(g2);
        int drawX = screenX + gp.tileSize / 2 - sprite.centerX;
        int drawY = screenY + gp.tileSize - 2 - sprite.footY;
        if (frame != null) Gfx.Fx.sprite(g2, frame, drawX, drawY);
        if (!isDead) {
            drawStaminaBar(g2);
            if (skillManager != null) skillManager.draw(g2);
        }
    }

    /** True selama sprite Golem sedang dipakai sebagai animasi masuk/keluar bentuk GOLEMITE+. */
    private boolean isGolemRaceTransformPlaying() {
        return raceTransformTimer > 0 && raceTransformRace == Race.GOLEMITE && golemiteEvolved;
    }

    /** Pakai animasi spawn Golem yang sudah ada; saat kembali ke manusia, putar urutannya terbalik. */
    private void drawGolemRaceTransform(Graphics2D g2) {
        Golem.preloadImages();
        int elapsed = raceTransformDuration - raceTransformTimer;
        int frameIndex = Math.min(Golem.S_spawn.length - 1, Math.max(0, elapsed / 8));
        if (!raceTransformIntoForm) frameIndex = Golem.S_spawn.length - 1 - frameIndex;

        int drawSize = gp.tileSize * 3;
        int drawX = screenX - gp.tileSize;
        int drawY = screenY - gp.tileSize;
        int shadowW = (int) (drawSize * 0.55);
        int shadowH = shadowW / 4;
        g2.setColor(new Color(0, 0, 0, 100));
        Gfx.Fx.oval(g2, drawX + drawSize / 2 - shadowW / 2, drawY + drawSize - shadowH - 20, shadowW, shadowH);

        BufferedImage frame = Golem.S_spawn[frameIndex];
        if (frame != null) Gfx.Fx.sprite(g2, frame, drawX, drawY, drawSize, drawSize);
        if (!isDead) {
            drawStaminaBar(g2);
            if (skillManager != null) skillManager.draw(g2);
        }
    }

    /**
     * Geser player sebesar (dx, dy) sambil mengecek collision per sumbu (wall sliding).
     *
     * Dulu seluruh langkah (dx, dy) dicek sekaligus: begitu salah satu sisi kena collision, langkahnya dibatalkan
     * total, jadi menahan S lalu menambah D di dekat tembok bawah membuat player diam padahal sisi kanan kosong.
     * Sekarang kalau langkah diagonal terhalang, X dan Y dicoba sendiri-sendiri (X dulu, lalu Y dari posisi baru),
     * sehingga sumbu yang bebas tetap jalan. Berlaku ke semua arah dan di OUTSIDE, INSIDE, maupun DOMAIN.
     */
    private void moveWithCollision(int dx, int dy) {
        GamePanel.GameState state = gp.gameState;
        if (state != GamePanel.GameState.OUTSIDE
                && state != GamePanel.GameState.INSIDE
                && state != GamePanel.GameState.DOMAIN) return;

        if (!isStepBlocked(dx, dy)) {
            x += dx;
            y += dy;
            return;
        }

        // Gerak penuh terhalang. Kalau cuma satu tombol arah (dx atau dy = 0) tidak ada sumbu lain untuk dicoba.
        if (dx == 0 || dy == 0) return;

        boolean movedX = false;
        boolean movedY = false;
        if (!isStepBlocked(dx, 0)) { x += dx; movedX = true; }
        if (!isStepBlocked(0, dy)) { y += dy; movedY = true; }
        collisionOn = true; // langkah penuh tetap dianggap terhalang

        // Hadapkan sprite ke arah yang benar-benar dijalani (bukan arah tombol yang tertahan tembok).
        if (movedX && !movedY) direction = dx > 0 ? "right" : "left";
        else if (movedY && !movedX) direction = dy > 0 ? "down" : "up";
    }

    /**
     * True kalau player yang digeser (dx, dy) dari posisinya sekarang bakal nabrak sesuatu.
     * Murni pengecekan: tidak menggeser player. Hasilnya juga ditaruh di collisionOn.
     */
    private boolean isStepBlocked(int dx, int dy) {
        collisionOn = false;

        if (gp.gameState == GamePanel.GameState.OUTSIDE) {
            gp.colision.checkObject(this, dx, dy);
            for (int i = 0; i < gp.npc.length; i++) {
                if (gp.npc[i] != null) gp.colision.checkEntity(this, gp.npc[i], dx, dy);
            }

            if (gp.monsters != null) {
                for (Entity m : gp.monsters) {
                    if (m != null && !m.isDead) {
                        gp.colision.checkEntity(this, m, dx, dy);
                    }
                }
            }

            // 🔴 FIX: Menggunakan dx dan dy (bukan jdx/jdy) agar deteksi jalan normal berfungsi
            if (gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
                for (Entity gm : gp.deathTotemManager.getMinions()) {
                    if (gm instanceof Tamed.GolemMinion && gm.alive) {
                        gp.colision.checkEntity(this, gm, dx, dy);
                    }
                }
            }

        } else if (gp.gameState == GamePanel.GameState.INSIDE) {
            Rectangle nextPlayerBox = new Rectangle(x + solidArea.x + dx, y + solidArea.y + dy, solidArea.width, solidArea.height);
            if (gp.houseManager.checkCollision(nextPlayerBox)) collisionOn = true;

            // 🔴 FIX: Tambahkan deteksi minion saat berada di dalam rumah (INSIDE)
            if (!collisionOn && gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
                for (Entity gm : gp.deathTotemManager.getMinions()) {
                    if (gm instanceof Tamed.GolemMinion && gm.alive) {
                        gp.colision.checkEntity(this, gm, dx, dy);
                    }
                }
            }

        } else if (gp.gameState == GamePanel.GameState.DOMAIN) {
            Rectangle nextPlayerBox = new Rectangle(x + solidArea.x + dx, y + solidArea.y + dy, solidArea.width, solidArea.height);

            if (gp.domainManager.checkCollision(nextPlayerBox)) {
                collisionOn = true;
            }

            if (!collisionOn && gp.domainManager != null && gp.domainManager.getSkeletons() != null) {
                for (Entitas.Skeleton sk : gp.domainManager.getSkeletons()) {
                    if (sk != null && !sk.isDead) {
                        Rectangle skBox = new Rectangle(sk.x + sk.solidArea.x, sk.y + sk.solidArea.y, sk.solidArea.width, sk.solidArea.height);
                        if (nextPlayerBox.intersects(skBox)) {
                            collisionOn = true;
                            break;
                        }
                    }
                }
            }

            if (!collisionOn && gp.domainManager != null) {
                for (Entitas.Golemite gl : gp.domainManager.getGolemites()) {
                    if (gl == null || !gl.isAlive()) continue;
                    Rectangle glBox = new Rectangle(gl.x + gl.solidArea.x, gl.y + gl.solidArea.y, gl.solidArea.width, gl.solidArea.height);
                    if (nextPlayerBox.intersects(glBox)) {
                        collisionOn = true;
                        break;
                    }
                }
            }
            if (!collisionOn && gp.domainManager != null) {
                for (Entitas.Golem gl : gp.domainManager.getGolems()) {
                    if (gl == null || !gl.isAlive()) continue;
                    Rectangle glBox = new Rectangle(gl.x + gl.solidArea.x, gl.y + gl.solidArea.y, gl.solidArea.width, gl.solidArea.height);
                    if (nextPlayerBox.intersects(glBox)) {
                        collisionOn = true;
                        break;
                    }
                }
            }
            if (!collisionOn && gp.domainManager != null) {   // Drowned Soldier (Water Domain)
                for (Entitas.DrownedSoldier ds : gp.domainManager.getDrownedSoldiers()) {
                    if (ds == null || !ds.isAlive()) continue;
                    Rectangle dsBox = new Rectangle(ds.x + ds.solidArea.x, ds.y + ds.solidArea.y, ds.solidArea.width, ds.solidArea.height);
                    if (nextPlayerBox.intersects(dsBox)) {
                        collisionOn = true;
                        break;
                    }
                }
            }

            // (Sengaja gak ngecek gp.monsters di sini: itu monster DUNIA LUAR, bukan isi domain. Musuh domain
            //  - skeleton, golem, golemite, boss - sudah dicek di atas lewat DomainManager.)

            // 🔴 FIX: Tambahin collision antara player dan SkeletonKing (boss), biar gak saling tembus
            if (!collisionOn && gp.domainManager != null && gp.domainManager.getBossSkeleton() != null) {
                Entitas.SkeletonKing king = gp.domainManager.getBossSkeleton();
                if (king.alive) {
                    Rectangle kingBox = new Rectangle(king.x + king.solidArea.x, king.y + king.solidArea.y, king.solidArea.width, king.solidArea.height);
                    if (nextPlayerBox.intersects(kingBox)) {
                        collisionOn = true;
                    }
                }
            }

            // 🔴 FIX: Satukan sistem menggunakan checkEntity bawaan engine agar presisi
            if (!collisionOn && gp.deathTotemManager != null && gp.deathTotemManager.getMinions() != null) {
                for (Entity gm : gp.deathTotemManager.getMinions()) {
                    if (gm instanceof Tamed.GolemMinion && gm.alive) {
                        gp.colision.checkEntity(this, gm, dx, dy);
                    }
                }
            }
        }

        return collisionOn;
    }

    private void checkWorldCollision(int dx, int dy) {
        if (gp.gameState == GamePanel.GameState.DOMAIN) {
            Rectangle next = new Rectangle(x + solidArea.x + dx, y + solidArea.y + dy,
                                           solidArea.width, solidArea.height);
            if (gp.domainManager != null && gp.domainManager.checkCollision(next)) {
                collisionOn = true;
            }
        } else {
        	checkWorldCollision(dx, 0);
        }
    }
    
    public boolean isNotPunching() {
        return attackState == AttackState.NONE;
    }

    // ===== SKILL V (pukulan bertubi-tubi) =====
    private final java.util.HashMap<String, BufferedImage> punchTintCache = new java.util.HashMap<>();

    /** SkillV cuma boleh mulai kalau player hidup & lagi gak lompat. */
    public boolean canUseSkill() {
        return !isDead && jumpState == JumpState.NONE && !isSwimming();
    }

    /** Batalin serangan/combo yang lagi jalan biar skill mulai dari pose bersih. */
    public void cancelAttack() {
        golemFormAttackActive = false;
        golemFormHitDone = false;
        golemFormAttackTimer = 0;
        golemFormAttackFrameIndex = 0;
        attackState = AttackState.NONE;
        attackTimer = 0;
        attackTotalTimer = 0;
        attackFrameIndex = 0;
        attackType = 0;
        comboWindowTimer = 0;
        hasComboInput = false;
        attackHit = false;
        wooshPlayed = false;
    }

    /**
     * Gambar satu frame pukulan tangan kosong (attackUp/Down/Left/RightFrames, index 0-3) beserta baju / armor.
     * (drawX, drawY) = pojok kiri-atas sel player di layar, sama kayak (screenX, screenY).
     * alpha < 1 buat bayangan; ghostTint != null mewarnai siluetnya (afterimage).
     */
    public void drawPunchFrame(Graphics2D g2, int frameIndex, String dir, int drawX, int drawY, float alpha, Color ghostTint) {
        if (alpha <= 0f) return;
        BufferedImage[] frames = punchFramesFor(dir);
        int idx = Math.max(0, Math.min(frames.length - 1, frameIndex));
        int size = gp.tileSize * 2;
        int px = drawX - gp.tileSize / 2;
        int py = drawY - (gp.tileSize / 3);

        java.awt.Composite old = g2.getComposite();
        if (alpha < 1f) g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, Math.min(1f, alpha)));

        if (ghostTint == null) {
            drawPunchLayers(g2, frames, idx, dir, px, py, size);
        } else {
            g2.drawImage(getTintedPunchFrame(frames, idx, dir, ghostTint, size), px, py, null);
        }
        g2.setComposite(old);
    }

    private BufferedImage[] punchFramesFor(String dir) {
        if ("up".equals(dir))    return attackUpFrames;
        if ("left".equals(dir))  return attackLeftFrames;
        if ("right".equals(dir)) return attackRightFrames;
        return attackDownFrames;
    }

    // Urutan layer sama kayak serangan biasa: badan -> baju/armor -> helm armor (senjata sengaja gak ikut, ini pukulan tangan kosong)
    private void drawPunchLayers(Graphics2D g, BufferedImage[] frames, int idx, String dir, int px, int py, int size) {
        if (frames[idx] != null) g.drawImage(frames[idx], px, py, size, size, null);
        if (currentArmor != null) {
            BufferedImage armorBody = currentArmor.getBody("atk1", idx, dir);
            if (armorBody != null) g.drawImage(armorBody, px, py, size, size, null);
        } else if (currentCloth != null) {
            BufferedImage cloth = currentCloth.getFrame(1, idx, dir);
            if (cloth != null) g.drawImage(cloth, px, py, size, size, null);
        }
        BufferedImage punchHead = headLayer("atk1", idx, dir);
        if (punchHead != null) g.drawImage(punchHead, px, py, size, size, null);
    }

    // Siluet berwarna untuk afterimage. Di-cache per (arah, frame, baju, armor, warna) biar gak bikin gambar baru tiap frame.
    private BufferedImage getTintedPunchFrame(BufferedImage[] frames, int idx, String dir, Color tint, int size) {
        String key = dir + ":" + idx + ":" + System.identityHashCode(currentCloth) + ":"
                + System.identityHashCode(currentArmor) + ":" + amuletOn + ":" + tint.getRGB();
        BufferedImage cached = punchTintCache.get(key);
        if (cached != null) return cached;

        BufferedImage buf = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gb = buf.createGraphics();
        drawPunchLayers(gb, frames, idx, dir, 0, 0, size);
        gb.setComposite(java.awt.AlphaComposite.SrcAtop); // warnai cuma bagian yang ada gambarnya
        gb.setColor(tint);
        gb.fillRect(0, 0, size, size);
        gb.dispose();

        if (punchTintCache.size() > 64) punchTintCache.clear();
        punchTintCache.put(key, buf);
        return buf;
    }

    public void drawStaminaBar(Graphics2D g2) {
        if (!showStaminaBar) return;
        int barWidth = 3;
        int barHeight = 40;
        int x = screenX - 10;
        int y = screenY + gp.tileSize / 2 - barHeight / 2;
        
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRoundRect(x, y, barWidth, barHeight, 5, 5);
        int filledHeight = (int)((double) stamina / maxStamina * barHeight);
        int fy = y + barHeight - filledHeight;
        g2.setColor(stamina > 200 ? new Color(0, 220, 0) : new Color(220, 50, 50));
        g2.fillRoundRect(x, fy, barWidth, filledHeight, 5, 5);
    }
}