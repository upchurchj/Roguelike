// KL-QOL-FIX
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
        return generateLoot(floorNumber, difficultyMod, 0);
    }

    public Equipment generateLoot(int floorNumber, double difficultyMod, int rarityBonusPercent) {
        return generateLoot(floorNumber, difficultyMod, rarityBonusPercent, 0);
    }

    public Equipment generateLoot(int floorNumber, double difficultyMod, int rarityBonusPercent, int qualityShiftPercent) {
        try {
            int floor = Math.max(1, Math.min(floorNumber, 99));
            Rarity rarity = determineRarity(floor, difficultyMod, rarityBonusPercent);
            if (rarity == null) { Log.w(TAG, "determineRarity returned null — defaulting to COMMON"); rarity = Rarity.COMMON; }

            ItemType type = selectItemType(rarity, floor);
            if (type == null) { Log.w(TAG, "selectItemType returned null — defaulting to WEAPON"); type = ItemType.WEAPON; }

            int quality = rollQuality(rarity, qualityShiftPercent);
            Equipment item = null;
            try { item = Equipment.generateRandom(type, rarity, floor, quality); }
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

    private Rarity determineRarity(int floorNumber, double difficultyMod, int rarityBonusPercent) {
        Rarity rolled = rollRarity(floorNumber, difficultyMod);
        if (rolled == null || rolled == Rarity.UNOBTAINIUM) return rolled;
        if (rarityBonusPercent > 0 && SecureRandomUtil.nextInt(100) < rarityBonusPercent) {
            Rarity[] vals = Rarity.values();
            return vals[Math.min(vals.length - 1, rolled.ordinal() + 1)];
        }
        return rolled;
    }

    private Rarity rollRarity(int floorNumber, double difficultyMod) {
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

    // Legendary+ pool: every wearable slot, weighted; ARTIFACT stays out.
    private static final ItemType[] HIGH_TIER_TYPES = {
        ItemType.WEAPON, ItemType.CHESTPLATE, ItemType.LEGGINGS, ItemType.HELMET,
        ItemType.BOOTS, ItemType.GLOVES, ItemType.SHIELD, ItemType.AMULET,
        ItemType.RING, ItemType.CLOAK
    };
    private static final int[] HIGH_TIER_WEIGHTS = { 20, 15, 15, 10, 10, 10, 8, 8, 8, 6 };

    private ItemType selectItemType(Rarity rarity, int floorNumber) {
        if (rarity != null && rarity.getTier() >= 5) {
            int total = 0;
            for (int w : HIGH_TIER_WEIGHTS) total += w;
            int roll = SecureRandomUtil.nextInt(total);
            for (int i = 0; i < HIGH_TIER_TYPES.length; i++) {
                roll -= HIGH_TIER_WEIGHTS[i];
                if (roll < 0) return HIGH_TIER_TYPES[i];
            }
            return HIGH_TIER_TYPES[HIGH_TIER_TYPES.length - 1];
        }
        ItemType[] pool = artifactFreeTypes();
        return pool[SecureRandomUtil.nextInt(pool.length)];
    }

    /** All item types except ARTIFACT (Prism Shard only). */
    private static ItemType[] artifactFreeTypes() {
        ItemType[] vals = ItemType.values();
        ItemType[] out = new ItemType[vals.length];
        int n = 0;
        for (ItemType t : vals) if (t != ItemType.ARTIFACT) out[n++] = t;
        return java.util.Arrays.copyOf(out, n);
    }

    /** Bonus quality percentage for drops from tougher monsters. */
    public static int qualityShiftFor(EnemyType t) {
        if (t == null) return 0;
        if (t.isBossType() || t.isTreasure()) return 15;
        if (t.isTitan()) return 12;
        if (t.isSeaTier()) return 8;
        if (t.isEpic()) return 5;
        return 0;
    }

    // {min, max} percent per rarity tier 1..8 (index 0 unused).
    private static final int[][] QUALITY_BANDS = {
        {0, 0},
        {45, 60}, {50, 65}, {58, 72}, {65, 80},
        {72, 88}, {78, 92}, {85, 97}, {92, 100}
    };

    private static int rollQuality(Rarity rarity, int shiftPercent) {
        int tier = (rarity == null) ? 1 : Math.max(1, Math.min(8, rarity.getTier()));
        int[] band = QUALITY_BANDS[tier];
        int lo = Math.min(100, band[0] + shiftPercent);
        int hi = Math.min(100, band[1] + shiftPercent);
        if (hi < lo) hi = lo;
        return lo + SecureRandomUtil.nextInt(hi - lo + 1);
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
            ItemType[] pool = artifactFreeTypes();
            ItemType type = pool[SecureRandomUtil.nextInt(pool.length)];
            Equipment item = Equipment.generateRandom(type, Rarity.MYTHIC, 10);
            Log.d(TAG, "MYTHIC DROP: " + item.getName());
            return item;
        } catch (Exception e) { Log.e(TAG, "generateMythicDrop failed: " + e.getMessage()); return createFallbackItem(); }
    }

    public Equipment generateUnobtainiumDrop() {
        try {
            ItemType[] pool = artifactFreeTypes();
            ItemType type = pool[SecureRandomUtil.nextInt(pool.length)];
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
