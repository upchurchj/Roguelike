package com.knightlight.game;

import android.util.Log;

public class LootTable {
    private static final String TAG = "LootTable";

    private static class LootTableHolder {
        private static final LootTable INSTANCE = new LootTable();
    }

    public static LootTable getInstance() { return LootTableHolder.INSTANCE; }

    public LootTable() { Log.d(TAG, "LootTable constructed"); }

    public Equipment generateLoot(int floorNumber, double difficultyMod) {
        try {
            int floor = Math.max(1, Math.min(floorNumber, 99));
            Rarity rarity = determineRarity(floor, difficultyMod);
            if (rarity == null) { Log.w(TAG, "determineRarity returned null — defaulting to COMMON"); rarity = Rarity.COMMON; }

            ItemType type = selectItemType(rarity, floor);
            if (type == null) { Log.w(TAG, "selectItemType returned null — defaulting to WEAPON"); type = ItemType.WEAPON; }

            Equipment item = null;
            try { item = Equipment.generateRandom(type, rarity, floor); }
            catch (Exception e) { Log.e(TAG, "Equipment.generateRandom threw: " + e.getMessage()); }

            if (item == null) { Log.w(TAG, "generateRandom returned null — creating fallback"); item = createFallbackItem(); }
            Log.d(TAG, "Loot generated: " + item.getName() + " [" + item.getRarity() + "] on floor " + floor);
            return item;
        } catch (Exception e) {
            Log.e(TAG, "generateLoot catastrophic failure: " + e.getMessage(), e);
            return createFallbackItem();
        }
    }

    private Equipment createFallbackItem() {
        try { return Equipment.generateRandom(ItemType.WEAPON, Rarity.COMMON, 1); }
        catch (Exception e2) { return new Equipment("Rusty Sword", ItemType.WEAPON, Rarity.COMMON); }
    }

    private Rarity determineRarity(int floorNumber, double difficultyMod) {
        double roll = SecureRandomUtil.nextDouble();
        // difficultyMod biases every non-common band: 0.0 = vanilla, each 0.5 adds 50% to the band.
        double mod = Math.max(0.0, Math.min(2.0, difficultyMod));
        double scale = 1.0 + mod / 2.0;

        double unobtainiumChance = (0.001 + floorNumber * 0.0005) * scale;
        double mythicChance    = unobtainiumChance + (0.005 + floorNumber * 0.002) * scale;
        double setChance       = mythicChance + (0.010 + floorNumber * 0.003) * scale;
        double legendaryChance = setChance + (0.030 + floorNumber * 0.005) * scale;
        double epicChance      = legendaryChance + (0.050 + floorNumber * 0.010) * scale;
        double rareChance      = epicChance + (0.080 + floorNumber * 0.010) * scale;
        double uncommonChance  = rareChance + (0.100 + floorNumber * 0.010) * scale;

        if (roll < unobtainiumChance) return Rarity.UNOBTAINIUM;
        if (roll < mythicChance) return Rarity.MYTHIC;
        if (roll < setChance) return Rarity.SET;
        if (roll < legendaryChance) return Rarity.LEGENDARY;
        if (roll < epicChance) return Rarity.EPIC;
        if (roll < rareChance) return Rarity.RARE;
        if (roll < uncommonChance) return Rarity.UNCOMMON;
        return Rarity.COMMON;
    }

    private ItemType selectItemType(Rarity rarity, int floorNumber) {
        ItemType[] allTypes = ItemType.values();
        ItemType[] highTierTypes = {ItemType.WEAPON, ItemType.CHESTPLATE, ItemType.LEGGINGS};
        if (rarity != null && rarity.getTier() >= 5) return highTierTypes[SecureRandomUtil.nextInt(highTierTypes.length)];
        return allTypes[SecureRandomUtil.nextInt(allTypes.length)];
    }

    public Equipment generateSetDrop() {
        try {
            ItemType[] setEligible = {ItemType.WEAPON, ItemType.CHESTPLATE, ItemType.LEGGINGS, ItemType.HELMET};
            ItemType type = setEligible[SecureRandomUtil.nextInt(setEligible.length)];
            Equipment item = Equipment.generateRandom(type, Rarity.SET, 10);
            Log.d(TAG, "SET DROP: " + item.getName());
            return item;
        } catch (Exception e) { Log.e(TAG, "generateSetDrop failed: " + e.getMessage()); return createFallbackItem(); }
    }

    public Equipment generateMythicDrop() {
        try {
            ItemType type = ItemType.values()[SecureRandomUtil.nextInt(ItemType.values().length)];
            Equipment item = Equipment.generateRandom(type, Rarity.MYTHIC, 10);
            Log.d(TAG, "MYTHIC DROP: " + item.getName());
            return item;
        } catch (Exception e) { Log.e(TAG, "generateMythicDrop failed: " + e.getMessage()); return createFallbackItem(); }
    }

    public Equipment generateUnobtainiumDrop() {
        try {
            ItemType type = ItemType.values()[SecureRandomUtil.nextInt(ItemType.values().length)];
            Equipment item = Equipment.generateRandom(type, Rarity.UNOBTAINIUM, 20);
            Log.d(TAG, "UNOBTAINIUM DROP: " + item.getName());
            return item;
        } catch (Exception e) { Log.e(TAG, "generateUnobtainiumDrop failed: " + e.getMessage()); return createFallbackItem(); }
    }

    public Equipment generatePrismShard(int shardNumber) {
        try {
            Equipment shard = Equipment.generateArtifact(shardNumber);
            Log.d(TAG, "PRISM SHARD #" + shardNumber + " GENERATED");
            return shard;
        } catch (Exception e) { Log.e(TAG, "generatePrismShard failed: " + e.getMessage()); return createFallbackItem(); }
    }

    public static class Builder { public LootTable build() { return new LootTable(); } }
}
