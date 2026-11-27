package com.knightlight.game;

import java.io.Serializable;

/** Immutable Equipment item with rarity, stats, and discovery floor. Builder pattern. */
public class Equipment implements Serializable {
    private static final long serialVersionUID = 1L;

    public enum Type { WEAPON, ARMOR, RING }

    public enum Rarity {
        COMMON("#CCCCCC"),
        UNCOMMON("#4CAF50"),
        RARE("#2196F3"),
        EPIC("#9C27B0"),           // Purple
        LEGENDARY("#FFD700");      // Gold

        private final String hexColor;

        Rarity(String hexColor) { this.hexColor = hexColor; }

        public String getHexColor() { return hexColor; }
    }

    private final String name;
    private final Type type;
    private final Rarity rarity;
    private final int attackBonus;
    private final int defenseBonus;
    private final int hpBonus;
    private final String description;
    private final int floorFound;

    private Equipment(Builder builder) {
        this.name = builder.name;
        this.type = builder.type;
        this.rarity = builder.rarity;
        this.attackBonus = builder.attackBonus;
        this.defenseBonus = builder.defenseBonus;
        this.hpBonus = builder.hpBonus;
        this.description = builder.description;
        this.floorFound = builder.floorFound;
    }

    public String getName() { return name; }
    public Type getType() { return type; }
    public Rarity getRarity() { return rarity; }
    public int getAttackBonus() { return attackBonus; }
    public int getDefenseBonus() { return defenseBonus; }
    public int getHpBonus() { return hpBonus; }
    public int getHealthBonus() { return hpBonus; }       // alias used by LootTable/SaveGameManager
    public String getDescription() { return description; }
    public int getFloorFound() { return floorFound; }

    @Override
    public String toString() {
        return String.format("[%s] %s (%s) | ATK+%d DEF+%d HP+%d",
                rarity, name, type, attackBonus, defenseBonus, hpBonus);
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private String name;
        private Type type;
        private Rarity rarity = Rarity.COMMON;
        private int attackBonus = 0;
        private int defenseBonus = 0;
        private int hpBonus = 0;
        private String description = "";
        private int floorFound = 0;

        public Builder() {}

        public Builder(String name, Type type) {
            this.name = name;
            this.type = type;
        }

        public Builder name(String name) { this.name = name; return this; }
        public Builder type(Type type) { this.type = type; return this; }
        public Builder rarity(Rarity rarity) { if (rarity != null) this.rarity = rarity; return this; }
        public Builder attackBonus(int bonus) { this.attackBonus = bonus; return this; }
        public Builder defenseBonus(int bonus) { this.defenseBonus = bonus; return this; }
        public Builder hpBonus(int bonus) { this.hpBonus = bonus; return this; }
        public Builder healthBonus(int bonus) { return hpBonus(bonus); }   // alias
        public Builder description(String desc) { if (desc != null) this.description = desc; return this; }
        public Builder floorFound(int floor) { this.floorFound = floor; return this; }

        public Equipment build() {
            // Lenient defaults: LootTable builds items without setting a Type
            if (name == null || name.isEmpty()) name = "Unknown Item";
            if (type == null) type = Type.WEAPON;
            return new Equipment(this);
        }
    }
}
