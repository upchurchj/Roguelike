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
            applyLevelUpStats(levelsGained);
            android.util.Log.d("PLAYER", String.format(
                "⬆️ LEVEL UP! Gained %d level(s). HP → %d/%d (FULL RESTORE), ATK → %d",
                levelsGained, this.currentHealth, this.maxHealth, this.attack));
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

        // Add equipped bonuses ONLY (NOT backpack items!)
        int prevMaxHealth = this.maxHealth;
        int newMaxHealth = baseMaxHealth;
        for (Equipment eq : inventory.getEquippedItems()) {
            if (eq == null) continue;
            this.attack += eq.getAttackBonus();
            this.armor += eq.getDefenseBonus();
            newMaxHealth += eq.getHealthBonus();
            this.dodgeChance += (int) eq.getDodgeChance();
            this.criticalChance += (int) eq.getCritChance();
        }
        this.maxHealth = newMaxHealth;

        // Clamp percentages to reasonable limits
        this.dodgeChance = Math.min(75, this.dodgeChance);
        this.criticalChance = Math.min(75, this.criticalChance);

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

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
