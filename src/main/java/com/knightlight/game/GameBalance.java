package com.knightlight.game;

/**
 * Central tuning constants. One source of truth.
 * DEBUG_FORCE_LOOT must stay false for release — it forces a 100% drop rate.
 */
public final class GameBalance {

    private GameBalance() {
        throw new AssertionError("Cannot instantiate GameBalance");
    }

    // ===== PLAYER =====
    public static final int PLAYER_MAX_HEALTH = 100;
    public static final int PLAYER_BASE_ATTACK = 15;
    public static final int PLAYER_INITIAL_GOLD = 0;
    public static final int PLAYER_INITIAL_POTIONS = 3;
    public static final int POTION_HEAL_AMOUNT = 25;

    // ===== BOSS =====
    public static final String BOSS_NAME = "DRAGON BOSS";
    public static final int BOSS_BASE_HEALTH = 200;
    public static final int BOSS_HEALTH_PER_LEVEL = 25;
    public static final int BOSS_BASE_ATTACK = 25;
    public static final int BOSS_ATTACK_PER_LEVEL = 4;
    public static final int BOSS_BASE_ARMOR = 10;
    public static final int BOSS_ARMOR_PER_LEVEL = 1;
    public static final int BOSS_DODGE = 20;
    public static final int BOSS_CRIT = 35;
    public static final int BOSS_GOLD_REWARD = 500;
    public static final int BOSS_MINIMUM_DISTANCE = 15;
    public static final int BOSS_TRIGGER_KILLS = 20;
    public static final int BOSS_TRIGGER_GOLD = 500;

    // ===== BATTLE =====
    public static final int BATTLE_DAMAGE_VARIANCE_PERCENT = 25;
    public static final float DEFENSE_REDUCTION_MULTIPLIER = 0.5f;
    public static final double FLEE_SUCCESS_RATE = 0.40;
    public static final double CRIT_CHANCE_PLAYER = 0.15;
    public static final double CRIT_CHANCE_ENEMY = 0.10;

    // ===== COMBAT STAT CAPS =====
    /** Percent caps for entity dodge/crit rolls in combat. */
    public static final int MAX_DODGE_PERCENT = 60;
    public static final int MAX_CRIT_PERCENT = 60;
    /** Lifesteal heal per hit, as percent of the healer's max HP. */
    public static final int LIFESTEAL_HEAL_CAP_PERCENT = 15;

    // ===== ENEMY SCALING =====
    // Sub-exponential curves: enemy HP grows like floor^1.8 while player gear grows
    // linearly, so deep floors stay beatable. Tune here.
    public static final double ENEMY_HP_BASE = 20.0;
    public static final double ENEMY_HP_COEFF = 3.0;
    public static final double ENEMY_HP_EXPONENT = 1.8;
    public static final int ENEMY_ATTACK_BASE = 5;
    public static final double ENEMY_ATTACK_PER_FLOOR = 5.5;
    public static final double ENEMY_ATTACK_QUAD = 0.06;

    // ===== STRUCTURAL-BALANCE KNOBS (defaults inert = legacy formulas) =====
    /** Multiplier on the quadratic attack term: 1.0 = current curve, 0.0 = flattened. */
    public static final double ENEMY_ATTACK_QUAD_MULT = -0.35;
    /** >0 switches damage to ratio mitigation attack*K/(K + defense*0.5); 0 = legacy flat subtraction. */
    public static final double MITIGATION_K = 0.0;
    /** itemScore defense weight (was fixed 1.5). */
    public static final double W_DEFENSE_SCORE = 1.5;
    public static final double ENEMY_DEFENSE_BASE = 1.0;
    public static final double ENEMY_DEFENSE_PER_FLOOR = 0.75;

    // ===== DUNGEON =====
    public static final int DEFAULT_DUNGEON_WIDTH = 50;
    public static final int DEFAULT_DUNGEON_HEIGHT = 50;
    public static final int DUNGEON_MIN_ROOM_SIZE = 8;
    public static final int DUNGEON_MAX_ROOM_SIZE = 16;
    public static final int DUNGEON_MIN_ROOMS = 5;
    public static final int DUNGEON_MAX_ROOMS = 10;
    public static final int MAX_DUNGEON_FLOOR = 99;
    public static final int MAXIMUM_PLAYER_LEVEL = 100;

    // ===== LOOT & ECONOMY =====
    public static final double LOOT_DROP_CHANCE = 0.30;
    public static final int INVENTORY_CAPACITY = 50; // legacy flat cap, kept for save compat
    public static final int ITEMS_PER_SLOT_CAP = 15;  // per ItemType backpack limit
    public static final float SALVAGE_RATE = 0.27f;   // fraction of merchantPrice paid on salvage

    // ===== NPCs: FORGE & MERCHANT =====
    public static final int FORGE_BASE_COST = 50;
    public static final int FORGE_COST_STEP = 50;
    public static final int MERCHANT_OFFER_COUNT = 5;
    public static final int MERCHANT_BASE_PRICE = 40;
    public static final int MERCHANT_PRICE_PER_FLOOR = 10;
    public static final int MERCHANT_PRICE_PER_TIER = 20;

    /** Points the player may allocate per level on the level-up screen. */
    public static final int LEVEL_UP_POINTS_PER_LEVEL = 3;
    public static final int FORGE_MAX_UPGRADES = 10;
    public static final int UPGRADE_ATTACK_PER_LEVEL = 2;
    public static final int UPGRADE_DEFENSE_PER_LEVEL = 1;
    public static final int UPGRADE_HEALTH_PER_LEVEL = 5;
    public static final int EQUIPMENT_SLOTS = 10;

    // ===== DEBUG =====
    /** Was hardcoded true — caused a 100% drop rate. Keep false for release. */
    // Release safety is structural: see src/debug and src/release DebugConfig.
    public static final boolean DEBUG_FORCE_LOOT = DebugConfig.FORCE_LOOT;
    public static final boolean DEBUG_MODE = DebugConfig.DEBUG_MODE;
}
