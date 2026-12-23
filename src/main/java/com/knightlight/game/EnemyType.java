package com.knightlight.game;

import java.util.ArrayList;
import java.util.List;

public enum EnemyType {
    SKELETON("💀", 30, 8, 0, 5, 10), CLown("🤡", 35, 10, 2, 8, 15), OGRE("👹", 50, 12, 5, 12, 25),
    GHOST("👻", 40, 15, 3, 10, 20), ZOMBIE_M("🧟", 45, 9, 4, 10, 18), WOLF("🐺", 38, 14, 2, 12, 15),
    FOX("🦊", 32, 13, 5, 15, 12), BEAR("🐻", 55, 11, 6, 8, 25), SPIDER("🕷️", 36, 16, 1, 14, 15),
    BAT("🦇", 28, 12, 0, 18, 10), MONSTER("👾", 60, 18, 7, 10, 30), ALIEN("👽", 58, 20, 5, 12, 28),
    RHINO("🦏", 70, 15, 10, 5, 35), TIGER("🐯", 52, 22, 4, 15, 30), SHARK("🦈", 65, 19, 8, 10, 32),
    LION("🦁", 68, 21, 7, 12, 35), UNICORN("🦄", 100, 25, 15, 20, 50);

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

    public static EnemyType getRandomRegularMonster() {
        List<EnemyType> regular = new ArrayList<>();
        for (EnemyType type : values()) if (type != UNICORN) regular.add(type);
        return regular.get(SecureRandomUtil.nextInt(regular.size()));
    }

    public static EnemyType getRandomRegularMonster(int floorNumber) {
        int tierThreshold = Math.min(4, (floorNumber - 1) / 15);
        List<EnemyType> available = new ArrayList<>();
        for (EnemyType type : values()) {
            if (type == UNICORN) continue;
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
