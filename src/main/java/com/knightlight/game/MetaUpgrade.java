package com.knightlight.game;

/** Ember Sparks permanent upgrade catalog. Costs rise per level (convex). */
public enum MetaUpgrade {
    DEEP_POCKETS("Deep Pockets", 5, new int[]{15, 25, 40, 60, 85}),
    GOLD_MAGNET("Gold Magnet", 3, new int[]{30, 60, 110}),
    FIELD_KIT("Field Kit", 3, new int[]{20, 40, 70}),
    HARDY("Hardy", 5, new int[]{25, 45, 75, 110, 150}),
    SHARPENED("Sharpened", 5, new int[]{30, 50, 80, 120, 170}),
    WARDED("Warded", 3, new int[]{25, 55, 95}),
    SPARK_CACHE("Spark Cache", 2, new int[]{40, 90});

    private final String title;
    private final int maxLevel;
    private final int[] costs;

    MetaUpgrade(String title, int maxLevel, int[] costs) {
        this.title = title;
        this.maxLevel = maxLevel;
        this.costs = costs;
    }

    public String getTitle() { return title; }
    public int getMaxLevel() { return maxLevel; }

    /** Cost of the next level, or -1 when already maxed. */
    public int getCostForNext(int currentLevel) {
        if (currentLevel < 0 || currentLevel >= maxLevel || currentLevel >= costs.length) return -1;
        return costs[currentLevel];
    }

    public String describe(int level) {
        switch (this) {
            case DEEP_POCKETS: return "+" + (level * 10) + " starting gold";
            case GOLD_MAGNET:  return "magnet radius " + level + " tile" + (level == 1 ? "" : "s");
            case FIELD_KIT:    return "+" + level + " starting potion" + (level == 1 ? "" : "s");
            case HARDY:        return "+" + (level * 10) + " max HP";
            case SHARPENED:    return "+" + (level * 2) + " ATK";
            case WARDED:       return "+" + level + " armor";
            case SPARK_CACHE:  return "+" + (level * 10) + "% Ember Sparks";
            default:           return "";
        }
    }
}
