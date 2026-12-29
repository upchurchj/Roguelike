package com.knightlight.game;

import java.io.Serializable;
import java.io.ObjectInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * FIXED: Single level-up path — all experience flows through ONE
 * ExperienceSystem instance owned by this Player.
 *
 * FIXED: recalculateStatsFromEquipment() no longer wipes level-up gains;
 * base stats are kept in sync on every level up.
 *
 * FIXED: setInventory() added — replaces reflection-based inventory injection.
 */
public class Player extends Character implements Serializable {
    private static final long serialVersionUID = 1L;

    private int level;
    private int experience;
    private int goldCollected;
    private String name;
    private InventorySystem inventory;

    private final ExperienceSystem expSystem = new ExperienceSystem();

    // Not transient — must be serializable.
    private List<Equipment> pendingLoot = new ArrayList<>();

    // Base stats for equipment recalculation
    private int baseAttack;
    private int baseArmor;
    private int baseMaxHealth;
    private int baseDodgeChance;
    private int baseCritChance;
    private boolean hasBaseStatsStored = false;

    // Meta start bonuses currently folded into the base stats above. Serialized,
    // so a restored player re-applying the same bonuses is a no-op instead of a
    // second stack (MainActivity.restartFromFloor re-runs applyToNewRun).
    private int appliedStartAttack = 0;
    private int appliedStartMaxHealth = 0;
    private int appliedStartArmor = 0;

    // Level-up allocation state (defaults to 0 in saves made before it existed)
    private int levelUpPoints = 0;
    private int skillBerserker = 0;
    private int skillAcrobat = 0;
    private int skillDuelist = 0;

    /** Prism shard meta bonuses (permanent across runs; stored in MetaProgression). */
    public void addMetaShardBonuses(int atk, int armor, int hp, int crit, int dodge) {
        if (!hasBaseStatsStored) {
            android.util.Log.w("PLAYER", "addMetaShardBonuses skipped: base stats not stored yet");
            return;
        }
        baseAttack += atk;
        baseArmor += armor;
        baseMaxHealth += hp;
        baseCritChance += crit;
        baseDodgeChance += dodge;
        recalculateStatsFromEquipment();
    }

    public Player(int x, int y) {
        super(x, y, GameBalance.PLAYER_MAX_HEALTH, GameBalance.PLAYER_BASE_ATTACK);
        this.name = "Hero";
        this.level = 1;
        this.experience = 0;
        this.goldCollected = GameBalance.PLAYER_INITIAL_GOLD;
        this.inventory = new InventorySystem();
        initPendingLoot();
    }

    public Player() {
        this(0, 0);
    }

    public Player(String name) {
        this(0, 0);
        this.name = (name != null && !name.isEmpty()) ? name : "Hero";
    }

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        initPendingLoot();
        if (inventory == null) {
            inventory = new InventorySystem();
        }
    }

    private void initPendingLoot() {
        if (pendingLoot == null) {
            pendingLoot = new ArrayList<>();
        }
    }

    public void addPendingLoot(Equipment item) {
        initPendingLoot();
        if (item != null) {
            pendingLoot.add(item);
            android.util.Log.d("PLAYER", "📦 Queued loot: " + item.getName()
                + " (pending: " + pendingLoot.size() + ")");
        }
    }

    public List<Equipment> getPendingLoot() {
        initPendingLoot();
        return new ArrayList<>(pendingLoot);
    }

    public void processPendingLoot() {
        initPendingLoot();
        if (pendingLoot.isEmpty()) return;

        android.util.Log.d("PLAYER", "Processing " + pendingLoot.size() + " pending loot items...");
        List<Equipment> stillPending = new ArrayList<>();

        for (Equipment item : pendingLoot) {
            if (inventory != null && inventory.addEquipmentWithAutoEquip(item)) {
                android.util.Log.d("PLAYER", "✅ Moved pending → inventory: " + item.getName());
            } else {
                android.util.Log.d("PLAYER", "⚠️ Still full, keeping in queue: " + item.getName());
                stillPending.add(item);
            }
        }

        pendingLoot.clear();
        pendingLoot.addAll(stillPending);
    }

    public void move(int dx, int dy) {
        this.x += dx;
        this.y += dy;
    }

    public void addGold(int amount) { this.goldCollected += amount; }
    public int getGoldCollected() { return goldCollected; }
    public void setGoldCollected(int gold) { this.goldCollected = Math.max(0, gold); }

    public InventorySystem getInventory() { return inventory; }

    /** FIXED: proper setter — replaces reflection-based inventory injection. */
    public void setInventory(InventorySystem inventory) {
        this.inventory = (inventory != null) ? inventory : new InventorySystem();
    }

    public void setMaxHealth(int maxHealth) { this.maxHealth = Math.max(1, maxHealth); }
    public void setAttack(int attack) { this.attack = Math.max(1, attack); }

    // ==================== EXPERIENCE — SINGLE PATH ====================

    /**
     * Add experience and level up as needed. 100% heal on level up.
     * @return number of levels gained
     */
    public int addExperience(int amount) {
        if (amount < 0) return 0;

        int levelsGained = expSystem.addExperience(amount);
        this.level = expSystem.getCurrentLevel();
        this.experience = (int) expSystem.getCurrentExperience();

        if (levelsGained > 0) {
            this.currentHealth = this.maxHealth; // full heal on level up
            this.levelUpPoints += GameBalance.LEVEL_UP_POINTS_PER_LEVEL * levelsGained;
            android.util.Log.d("PLAYER", "LEVEL UP x" + levelsGained
                + "; full heal; points to allocate: " + this.levelUpPoints);
        }
        return levelsGained;
    }

    public int getExperience() { return experience; }

    /**
     * Set experience relative to the CURRENT level (save files store the
     * remainder within the level). Overflow past the next threshold levels up.
     */
    public void setExperience(int exp) {
        if (exp < 0) exp = 0;
        expSystem.setCurrentLevel(this.level);
        expSystem.setCurrentExperience(exp);
        this.experience = exp;
        addExperience(0); // normalize any overflow through the single path
    }

    public int getLevel() { return level; }

    /** Sets level and keeps the ExperienceSystem in sync. */
    public void setLevel(int level) {
        this.level = Math.max(1, Math.min(level, GameBalance.MAXIMUM_PLAYER_LEVEL));
        expSystem.setCurrentLevel(this.level);
    }

    private void applyLevelUpStats(int levels) {
        int maxHealthIncrease = 5 * levels;
        int attackIncrease = 2 * levels;
        this.maxHealth += maxHealthIncrease;
        this.currentHealth = this.maxHealth; // 100% heal on level up
        this.attack += attackIncrease;

        // CRITICAL FIX: keep base stats in sync so recalculateStatsFromEquipment()
        // never wipes level-up gains (e.g. after save/load or battle sync).
        if (hasBaseStatsStored) {
            baseMaxHealth += maxHealthIncrease;
            baseAttack += attackIncrease;
        }
    }

    // ==================== LEVEL-UP ALLOCATION ====================
    // Gains are no longer applied automatically: the level-up screen spends
    // levelUpPoints on base stats, and recalculateStatsFromEquipment() folds
    // them together with gear like any other base stat.

    public static final int GAIN_HP = 5, GAIN_ATK = 1, GAIN_DEF = 1, GAIN_CRIT = 2, GAIN_DODGE = 2;
    public static final int SKILL_COST = 2;

    public int getLevelUpPoints() { return levelUpPoints; }

    /** Called on level up; the level-up screen then spends these points. */
    public void addLevelUpPoints(int points) {
        if (points > 0) this.levelUpPoints += points;
    }

    private void ensureBaseStatsStored() {
        if (!hasBaseStatsStored) {
            baseAttack = this.attack;
            baseArmor = this.armor;
            baseMaxHealth = this.maxHealth;
            baseDodgeChance = this.dodgeChance;
            baseCritChance = this.criticalChance;
            hasBaseStatsStored = true;
        }
    }

    /** Spends stat points (1 each) on base stats. Returns false if unaffordable. */
    public boolean spendLevelUpPoints(int hp, int atk, int def, int crit, int dodge) {
        int cost = hp + atk + def + crit + dodge;
        if (cost <= 0 || cost > levelUpPoints) return false;
        ensureBaseStatsStored();
        levelUpPoints -= cost;
        baseMaxHealth += hp * GAIN_HP;
        baseAttack += atk * GAIN_ATK;
        baseArmor += def * GAIN_DEF;
        baseCritChance += crit * GAIN_CRIT;
        baseDodgeChance += dodge * GAIN_DODGE;
        recalculateStatsFromEquipment();
        this.currentHealth = this.maxHealth;
        return true;
    }

    /** Skills are permanent base-stat passives: 0 Berserker (+ATK), 1 Acrobat (+Dodge), 2 Duelist (+Crit). */
    public boolean spendSkillPoint(int id) {
        if (levelUpPoints < SKILL_COST) return false;
        ensureBaseStatsStored();
        switch (id) {
            case 0: skillBerserker++; baseAttack += GAIN_ATK; break;
            case 1: skillAcrobat++; baseDodgeChance += 3; break;
            case 2: skillDuelist++; baseCritChance += 3; break;
            default: return false;
        }
        levelUpPoints -= SKILL_COST;
        recalculateStatsFromEquipment();
        this.currentHealth = this.maxHealth;
        return true;
    }

    public int getSkillLevel(int id) {
        switch (id) {
            case 0: return skillBerserker;
            case 1: return skillAcrobat;
            case 2: return skillDuelist;
            default: return 0;
        }
    }


    // ==================== EQUIPMENT STATS ====================

    /**
     * Recalculates all player stats from equipped gear ONLY (not backpack).
     * MUST be called after every equip/unequip/load/battle sync.
     */
    public void recalculateStatsFromEquipment() {
        if (inventory == null) {
            android.util.Log.w("PLAYER", "recalculateStatsFromEquipment(): inventory is NULL");
            inventory = new InventorySystem();
        }

        // Store base stats on first call
        if (!hasBaseStatsStored) {
            baseAttack = this.attack;
            baseArmor = this.armor;
            baseMaxHealth = this.maxHealth;
            baseDodgeChance = this.dodgeChance;
            baseCritChance = this.criticalChance;
            hasBaseStatsStored = true;
            android.util.Log.d("PLAYER", "Stored base stats: ATK=" + baseAttack
                + " DEF=" + baseArmor + " HP=" + baseMaxHealth);
        }

        // Reset to base stats
        this.attack = baseAttack;
        this.armor = baseArmor;
        this.dodgeChance = baseDodgeChance;
        this.criticalChance = baseCritChance;
        this.lifeStealChance = 0;
        this.rarityDropBonus = 0;

        // Add equipped bonuses ONLY (NOT backpack items!)
        int prevMaxHealth = this.maxHealth;
        int newMaxHealth = baseMaxHealth;
        for (Equipment eq : inventory.getEquippedItems()) {
            if (eq == null) continue;
            int forge = eq.getUpgradeCount();
            this.attack += eq.getAttackBonus()
                    + (eq.getAttackBonus() > 0 ? forge * GameBalance.UPGRADE_ATTACK_PER_LEVEL : 0);
            this.armor += eq.getDefenseBonus()
                    + (eq.getDefenseBonus() > 0 ? forge * GameBalance.UPGRADE_DEFENSE_PER_LEVEL : 0);
            newMaxHealth += eq.getHealthBonus()
                    + (eq.getHealthBonus() > 0 ? forge * GameBalance.UPGRADE_HEALTH_PER_LEVEL : 0);
            this.dodgeChance += (int) eq.getDodgeChance();
            this.criticalChance += (int) eq.getCritChance();
            this.lifeStealChance += (int) eq.getLifeStealChance();
            this.rarityDropBonus += (int) eq.getRarityDropBonus();
        }
        this.lifeStealChance = Math.min(25, this.lifeStealChance);
        this.rarityDropBonus = Math.min(50, this.rarityDropBonus);
        this.maxHealth = newMaxHealth;

        // Clamp percentages to reasonable limits
        this.dodgeChance = Math.min(GameBalance.MAX_DODGE_PERCENT, this.dodgeChance);
        this.criticalChance = Math.min(GameBalance.MAX_CRIT_PERCENT, this.criticalChance);

        // Preserve health when max health changes; never exceed new max
        if (this.maxHealth > prevMaxHealth) {
            this.currentHealth += (this.maxHealth - prevMaxHealth);
        }
        this.currentHealth = Math.min(this.currentHealth, this.maxHealth);

        android.util.Log.d("PLAYER", "✅ Stats recalculated: ATK=" + this.attack
            + " DEF=" + this.armor + " HP=" + this.currentHealth + "/" + this.maxHealth
            + " DODGE=" + this.dodgeChance + " CRIT=" + this.criticalChance);
    }

    public boolean usePotion() {
        if (inventory != null && inventory.getHealthPotions() > 0) {
            if (currentHealth < maxHealth) {
                boolean used = inventory.usePotion();
                if (used) {
                    heal(GameBalance.POTION_HEAL_AMOUNT);
                    android.util.Log.d("PLAYER", "Used potion. Healed " + GameBalance.POTION_HEAL_AMOUNT
                        + " HP. Now " + currentHealth + "/" + maxHealth);
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Meta-progression start bonuses. Folded into the stored base stats so
     * recalculateStatsFromEquipment() keeps them across battles and saves.
     */
    public void applyStartBonuses(int bonusAttack, int bonusMaxHealth, int bonusArmor) {
        int atk = Math.max(0, bonusAttack);
        int hp  = Math.max(0, bonusMaxHealth);
        int arm = Math.max(0, bonusArmor);
        int dAtk = atk - appliedStartAttack;
        int dHp  = hp  - appliedStartMaxHealth;
        int dArm = arm - appliedStartArmor;
        if (dAtk == 0 && dHp == 0 && dArm == 0) return;
        if (!hasBaseStatsStored) {
            baseAttack = this.attack;
            baseArmor = this.armor;
            baseMaxHealth = this.maxHealth;
            baseDodgeChance = this.dodgeChance;
            baseCritChance = this.criticalChance;
            hasBaseStatsStored = true;
        }
        baseAttack    = Math.max(1, baseAttack + dAtk);
        baseMaxHealth = Math.max(1, baseMaxHealth + dHp);
        baseArmor     = Math.max(0, baseArmor + dArm);
        appliedStartAttack    = atk;
        appliedStartMaxHealth = hp;
        appliedStartArmor     = arm;
        recalculateStatsFromEquipment();
        this.currentHealth = this.maxHealth;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
