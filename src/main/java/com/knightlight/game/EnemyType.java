package com.knightlight.game;

import java.util.ArrayList;
import java.util.List;

public enum EnemyType {
    SKELETON("💀", 30, 8, 0, 5, 10), CLown("🤡", 35, 10, 2, 8, 15), OGRE("👹", 50, 12, 5, 12, 25),
    GHOST("👻", 40, 15, 3, 10, 20), ZOMBIE_M("🧟", 45, 9, 4, 10, 18), WOLF("🐺", 38, 14, 2, 12, 15),
    FOX("🦊", 32, 13, 5, 15, 12), BEAR("🐻", 55, 11, 6, 8, 25), SPIDER("🕷️", 36, 16, 1, 14, 15),
    BAT("🦇", 28, 12, 0, 18, 10), MONSTER("👾", 60, 18, 7, 10, 30), ALIEN("👽", 58, 20, 5, 12, 28),
    RHINO("🦏", 70, 15, 10, 5, 35), TIGER("🐯", 52, 22, 4, 15, 30), SHARK("🦈", 65, 19, 8, 10, 32),
    LION("🦁", 68, 21, 7, 12, 35), UNICORN("🦄", 100, 25, 15, 20, 50),
    DRAGON("🐉", 200, 25, 10, 20, 500),

    // SEA TIER (recovered from docs/ALL_SOURCE.html @ 0ad30d5)
    PUFFERFISH("🐡", 110, 22, 10, 18, 170),
    KRAKEN("🐙", 130, 26, 8, 14, 200),

    // ELEMENTAL TITANS (recovered from docs/ALL_SOURCE.html @ 0ad30d5)
    ICE_TITAN("☃️", 300, 40, 20, 5, 500),
    METEOR("☄️", 350, 45, 18, 4, 600),
    FIRE_TITAN("🔥", 320, 48, 15, 3, 550),
    WATER_TITAN("🌊", 400, 38, 22, 6, 650),
    LIGHTNING_TITAN("⚡", 280, 52, 12, 8, 700),
    TORNADO("🌪️", 300, 44, 16, 7, 580),
    STORM_CLOUD("⛈️", 330, 46, 17, 6, 620),

    // TREASURE MONSTER
    TREASURE_UNICORN("🦄", 800, 60, 25, 2, 10000);

    private final String emoji; private final int baseHealth; private final int baseAttack;
    private final int baseArmor; private final int baseDodge; private final int xpReward;

    EnemyType(String emoji, int health, int attack, int armor, int dodge, int xp) {
        this.emoji = emoji; this.baseHealth = health; this.baseAttack = attack;
        this.baseArmor = armor; this.baseDodge = dodge; this.xpReward = xp;
    }

    public String getEmoji() { return emoji; }
    public int getBaseHealth() { return baseHealth; }
    public int getBaseAttack() { return baseAttack; }
    public int getBaseArmor() { return baseArmor; }
    public int getBaseDodge() { return baseDodge; }
    public int getXpReward() { return xpReward; }

    public boolean isSpecialDrop() { return this == UNICORN; }
    public boolean isBossType() { return this == DRAGON; }
    public boolean isSeaTier() { return this == PUFFERFISH || this == KRAKEN; }
    public boolean isTitan() {
        return this == ICE_TITAN || this == METEOR || this == FIRE_TITAN || this == WATER_TITAN
                || this == LIGHTNING_TITAN || this == TORNADO || this == STORM_CLOUD;
    }
    public boolean isTreasure() { return this == TREASURE_UNICORN; }
    public boolean isEpic() { return this == RHINO || this == TIGER || this == SHARK || this == LION; }
    public float getRenderScale() {
        return this == UNICORN || isTreasure() ? 5f : isTitan() ? 3f : isEpic() ? 2f : 1f;
    }

    /** Normal wandering-monster pool: excludes special drop, boss, titan, treasure. */
    public boolean isRegularSpawn() {
        return !isSpecialDrop() && !isBossType() && !isTitan() && !isTreasure();
    }

    // Rare-spawn gate for the unicorn (prism shard source)
    public static final int UNICORN_MIN_PLAYER_LEVEL = 10;
    public static final int UNICORN_MIN_FLOOR = 5;
    public static final int UNICORN_SPAWN_CHANCE_PERCENT = 3;
    public static boolean unicornEligible(int floorNumber, int playerLevel) {
        return floorNumber >= UNICORN_MIN_FLOOR && playerLevel >= UNICORN_MIN_PLAYER_LEVEL;
    }

    // Rare-spawn gate for elemental titans (proposal: the 0ad30d5 snapshot had none).
    // Floor 31 is where getRandomRegularMonster(int) first admits baseHealth > 60.
    public static final int TITAN_MIN_PLAYER_LEVEL = 15;
    public static final int TITAN_MIN_FLOOR = 31;
    public static final int TITAN_SPAWN_CHANCE_PERCENT = 5;
    public static boolean titanEligible(int floorNumber, int playerLevel) {
        return floorNumber >= TITAN_MIN_FLOOR && playerLevel >= TITAN_MIN_PLAYER_LEVEL;
    }
    public static EnemyType getRandomTitan() {
        EnemyType[] titans = { ICE_TITAN, METEOR, FIRE_TITAN, WATER_TITAN,
                               LIGHTNING_TITAN, TORNADO, STORM_CLOUD };
        return titans[SecureRandomUtil.nextInt(titans.length)];
    }

    public static EnemyType getRandomRegularMonster() {
        List<EnemyType> regular = new ArrayList<>();
        for (EnemyType type : values()) if (type.isRegularSpawn()) regular.add(type);
        return regular.get(SecureRandomUtil.nextInt(regular.size()));
    }

    public static EnemyType getRandomRegularMonster(int floorNumber) {
        int tierThreshold = Math.min(4, (floorNumber - 1) / 15);
        List<EnemyType> available = new ArrayList<>();
        for (EnemyType type : values()) {
            if (!type.isRegularSpawn()) continue;
            int enemyTier = 0;
            if (type.baseHealth > 60 || type.baseAttack > 18) enemyTier = 3;
            else if (type.baseHealth > 45 || type.baseAttack > 14) enemyTier = 2;
            else enemyTier = 1;
            if (enemyTier <= tierThreshold + 1) available.add(type);
        }
        if (available.isEmpty()) return getRandomRegularMonster();
        return available.get(SecureRandomUtil.nextInt(available.size()));
    }
}
