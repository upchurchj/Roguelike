package com.knightlight.game;

/**
 * Item rarity tiers. Rarity odds live ONLY in LootTable.determineRarity().
 * The divergent fromDropChance() table was removed — it was never called
 * and would have silently changed drop rates if adopted.
 */
public enum Rarity {
    COMMON(1, 0x808080, 1.0f),          // Gray
    UNCOMMON(2, 0x00FF00, 1.2f),       // Green
    RARE(3, 0x0000FF, 1.4f),           // Blue
    EPIC(4, 0xA020F0, 1.6f),           // Purple
    LEGENDARY(5, 0xFFA500, 1.8f),       // Orange
    SET(6, 0xFF1493, 2.0f),            // Deep Pink
    MYTHIC(7, 0xFFD700, 2.5f),         // Gold
    UNOBTAINIUM(8, 0xFFFFFF, 3.0f);    // White

    private final int tier;
    private final int color;
    private final float statMultiplier;

    Rarity(int tier, int color, float multiplier) {
        this.tier = tier;
        this.color = color;
        this.statMultiplier = multiplier;
    }

    public int getTier() { return tier; }
    public int getColor() { return color; }
    public float getStatMultiplier() { return statMultiplier; }
}
