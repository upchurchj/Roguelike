package com.knightlight.game;

import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class InputValidator {
    private static final ReadWriteLock lock = new ReentrantReadWriteLock();

    private InputValidator() { throw new AssertionError("InputValidator is a utility class"); }

    public static boolean isValidFloorNumber(int floorNumber, int maxFloor) { return floorNumber >= 1 && floorNumber <= maxFloor; }
    public static boolean isValidFloorNumber(int floorNumber) { return isValidFloorNumber(floorNumber, 99); }
    public static boolean isValidBaseEnemyCount(int baseEnemyCount) { return baseEnemyCount >= 1 && baseEnemyCount <= 20; }
    public static boolean isValidDifficultyScaling(double difficultyScaling) { return difficultyScaling >= 0.5 && difficultyScaling <= 3.0; }
    public static boolean isValidRarityThreshold(double rarityThreshold) { return rarityThreshold >= 0.0 && rarityThreshold <= 1.0; }

    public static boolean isValidName(String name) {
        if (name == null || name.isEmpty() || name.length() > 32) return false;
        return name.matches("[a-zA-Z0-9_\\s]+");
    }

    public static boolean isValidHealth(int health) { return health >= 0; }
    public static boolean isValidAttack(int attack) { return attack >= 1; }
    public static boolean isValidDefense(int defense) { return defense >= 0; }
    public static boolean isValidPlayerLevel(int level) { return level >= 1 && level <= 100; }
    public static boolean isValidExperience(int experience) { return experience >= 0; }
    public static boolean isValidInventoryCapacity(int capacity) { return capacity >= 1 && capacity <= 100; }
    public static boolean isValidInventorySize(int size, int capacity) { return size >= 0 && size <= capacity; }
    public static boolean isValidEquipmentBonus(int bonus) { return bonus >= -50 && bonus <= 100; }
    public static boolean isValidHitChance(double hitChance) { return hitChance >= 0.0 && hitChance <= 1.0; }
    public static boolean isValidDamage(int damage) { return damage >= 1; }
    public static boolean isValidEnemyLevel(int enemyLevel) { return enemyLevel >= 1 && enemyLevel <= 100; }
    public static boolean isValidExperienceReward(int reward) { return reward >= 10; }
    public static boolean isValidPercentage(double percentage) { return percentage >= 0.0 && percentage <= 100.0; }
    public static boolean isValidScalar(double scalar) { return scalar >= 0.1 && scalar <= 10.0; }
    public static boolean isNotNull(Object obj) { return obj != null; }
    public static boolean isNotEmpty(String str) { return str != null && !str.isEmpty(); }

    public static int clamp(int value, int min, int max) { return Math.max(min, Math.min(value, max)); }
    public static double clamp(double value, double min, double max) { return Math.max(min, Math.min(value, max)); }

    @Override
    public String toString() { return "InputValidator{utility class}"; }
}
