package com.knightlight.game;

/** Represents a single dungeon floor/level. Immutable, Builder pattern. */
public class DungeonLevel {
    private final int floorNumber;
    private final int baseEnemyCount;
    private final float enemyDifficultyScaling;
    private final float lootRarityThreshold;
    private final String floorTheme;
    private final int minimumLevel;
    private final int baseLootXP;

    private DungeonLevel(Builder builder) {
        this.floorNumber = builder.floorNumber;
        this.baseEnemyCount = builder.baseEnemyCount;
        this.enemyDifficultyScaling = builder.enemyDifficultyScaling;
        this.lootRarityThreshold = builder.lootRarityThreshold;
        this.floorTheme = builder.floorTheme;
        this.minimumLevel = builder.minimumLevel;
        this.baseLootXP = builder.baseLootXP;
    }

    public int getFloorNumber() { return floorNumber; }
    public int getBaseEnemyCount() { return baseEnemyCount; }
    public float getEnemyDifficultyScaling() { return enemyDifficultyScaling; }
    public float getLootRarityThreshold() { return lootRarityThreshold; }
    public String getFloorTheme() { return floorTheme; }
    public int getMinimumLevel() { return minimumLevel; }
    public int getBaseLootXP() { return baseLootXP; }

    public int getScaledEnemyCount() {
        return Math.max(1, (int) (baseEnemyCount + (floorNumber * 0.5)));
    }
    public int getScaledEnemyHP() {
        return (int) (20 * Math.pow(1.3, floorNumber - 1));
    }
    public int getScaledEnemyAttack() {
        return (int) (5 * Math.pow(1.2, floorNumber - 1));
    }
    public int getScaledEnemyDefense() {
        return Math.max(0, (int) (Math.pow(1.15, floorNumber - 1)));
    }
    public boolean isPlayerUnderleveled(int playerLevel) {
        return playerLevel < minimumLevel;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private int floorNumber = 0; // must be set before build()
        private int baseEnemyCount = 3;
        private float enemyDifficultyScaling = 1.0f;
        private float lootRarityThreshold = 0.6f;
        private String floorTheme = "Generic Dungeon";
        private int minimumLevel = 1;
        private int baseLootXP = 100;

        public Builder() {}

        public Builder(int floorNumber) { floorNumber(floorNumber); }

        public Builder floorNumber(int floorNumber) {
            if (floorNumber < 1 || floorNumber > 99) {
                throw new IllegalArgumentException("Floor number must be 1-99.");
            }
            this.floorNumber = floorNumber;
            this.minimumLevel = Math.max(1, floorNumber - 1);
            this.baseLootXP = (int) (100 * Math.pow(1.2, floorNumber - 1));
            return this;
        }
        public Builder baseEnemyCount(int count) {
            if (count < 1 || count > 20) {
                throw new IllegalArgumentException("Base enemy count must be 1-20.");
            }
            this.baseEnemyCount = count;
            return this;
        }
        public Builder enemyDifficultyScaling(float scaling) {
            if (scaling < 0.5f || scaling > 3.0f) {
                throw new IllegalArgumentException("Difficulty scaling must be 0.5-3.0.");
            }
            this.enemyDifficultyScaling = scaling;
            return this;
        }
        public Builder difficultyScaling(double scaling) { return enemyDifficultyScaling((float) scaling); }
        public Builder lootRarityThreshold(float threshold) {
            if (threshold < 0.0f || threshold > 1.0f) {
                throw new IllegalArgumentException("Rarity threshold must be 0.0-1.0.");
            }
            this.lootRarityThreshold = threshold;
            return this;
        }
        public Builder rarityThreshold(double threshold) { return lootRarityThreshold((float) threshold); }
        public Builder floorTheme(String theme) {
            if (theme == null || theme.trim().isEmpty()) {
                throw new IllegalArgumentException("Theme cannot be null or empty.");
            }
            this.floorTheme = theme;
            return this;
        }
        public Builder minimumLevel(int level) {
            if (level < 1 || level > 99) {
                throw new IllegalArgumentException("Minimum level must be 1-99.");
            }
            this.minimumLevel = level;
            return this;
        }

        public DungeonLevel build() {
            if (floorNumber < 1) {
                throw new IllegalArgumentException("Floor number must be set (1-99) before build().");
            }
            return new DungeonLevel(this);
        }
    }

    @Override
    public String toString() {
        return String.format(
            "DungeonLevel{floor=%d, theme='%s', minLv=%d, enemies=%d, rarityThresh=%.2f}",
            floorNumber, floorTheme, minimumLevel, baseEnemyCount, lootRarityThreshold);
    }
}
