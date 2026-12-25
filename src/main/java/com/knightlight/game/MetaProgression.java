package com.knightlight.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * Ember Sparks meta-progression. Balance and levels live in app-private
 * SharedPreferences ("ember_meta"); no ObjectInputStream is involved.
 * Every mutation is committed immediately so a crash cannot duplicate or
 * lose a purchase.
 */
public final class MetaProgression {
    private static final String TAG = "MetaProgression";
    private static final String PREFS = "ember_meta";
    private static final String KEY_SPARKS = "sparks";
    private static final String KEY_RUNS = "total_runs";
    private static final String KEY_BEST_FLOOR = "best_floor";
    private static final String KEY_PRISM_SHARDS = "prism_shards";
    private static final String KEY_PRISM_KEYS = "prism_keys";
    private static final String KEY_LEVEL_PREFIX = "level_";

    private static SharedPreferences prefs;
    private static int sparks = 0;
    private static int totalRuns = 0;
    private static int bestFloor = 0;
    private static int prismShards = 0;
    private static int prismKeys = 0;
    private static final int[] levels = new int[MetaUpgrade.values().length];

    private MetaProgression() { }

    public static synchronized void init(Context ctx) {
        if (ctx == null) return;
        prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sparks = Math.max(0, prefs.getInt(KEY_SPARKS, 0));
        totalRuns = Math.max(0, prefs.getInt(KEY_RUNS, 0));
        bestFloor = Math.max(0, prefs.getInt(KEY_BEST_FLOOR, 0));
        prismShards = Math.max(0, Math.min(3, prefs.getInt(KEY_PRISM_SHARDS, 0)));
        prismKeys = Math.max(0, prefs.getInt(KEY_PRISM_KEYS, 0));
        for (MetaUpgrade u : MetaUpgrade.values()) {
            int stored = Math.max(0, prefs.getInt(KEY_LEVEL_PREFIX + u.name(), 0));
            levels[u.ordinal()] = Math.min(u.getMaxLevel(), stored);
        }
        Log.d(TAG, "Loaded: sparks=" + sparks + " levels=" + java.util.Arrays.toString(levels));
    }

    public static synchronized int getSparks() { return sparks; }

    public static synchronized int getLevel(MetaUpgrade u) {
        return u == null ? 0 : levels[u.ordinal()];
    }

    /** Credits base sparks (after the Spark Cache bonus) and persists. Returns what was credited. */
    public static synchronized int earnSparks(int base) {
        if (base <= 0) return 0;
        int pct = 100 + 10 * getLevel(MetaUpgrade.SPARK_CACHE);
        int gained = (int) ((long) base * pct / 100L);
        if (gained <= 0) gained = 1;
        sparks += gained;
        save();
        return gained;
    }

    /** Attempts one purchase. Only mutates on success. */
    public static synchronized boolean buy(MetaUpgrade u) {
        if (u == null) return false;
        int lv = levels[u.ordinal()];
        int cost = u.getCostForNext(lv);
        if (cost < 0 || sparks < cost) return false;
        sparks -= cost;
        levels[u.ordinal()] = lv + 1;
        save();
        Log.d(TAG, "Bought " + u.name() + " -> level " + (lv + 1) + " (sparks left " + sparks + ")");
        return true;
    }

    public static synchronized void noteRunEnded(int floor) {
        totalRuns++;
        if (floor > bestFloor) bestFloor = floor;
        save();
    }

    /** Fresh-run only (no autosave). Never call on a restored run. */
    public static synchronized void applyToNewRun(Context ctx, Player p) {
        if (prefs == null) init(ctx);
        if (p == null) return;
        int atk = 2 * getLevel(MetaUpgrade.SHARPENED);
        int hp = 10 * getLevel(MetaUpgrade.HARDY);
        int armor = getLevel(MetaUpgrade.WARDED);
        p.applyStartBonuses(atk, hp, armor);
        int shards = prismShards;
        if (shards > 0) {
            int mult = (shards >= 3) ? 2 : 1; // all three -> doubled (exponential)
            p.addMetaShardBonuses(40 * shards * mult, 40 * shards * mult,
                    200 * shards * mult, 10 * shards * mult, 5 * shards * mult);
            if (p.getInventory() != null) {
                for (int i = 1; i <= shards; i++) {
                    Equipment piece = Equipment.generateArtifact(i);
                    if (!p.getInventory().addEquipmentWithAutoEquip(piece)) p.addPendingLoot(piece);
                }
                p.recalculateStatsFromEquipment();
            }
        }
        int gold = 10 * getLevel(MetaUpgrade.DEEP_POCKETS);
        if (gold > 0) p.addGold(gold);
        int potions = getLevel(MetaUpgrade.FIELD_KIT);
        if (potions > 0 && p.getInventory() != null) p.getInventory().addHealthPotions(potions);
        Log.d(TAG, "Applied start bonuses: atk+" + atk + " hp+" + hp + " armor+" + armor
                + " gold+" + gold + " potions+" + potions);
    }

    public static synchronized int getPrismShardCount() { return prismShards; }

    /** Grants the next prism shard (1..3). Returns the new piece number, or 0 if all 3 are held. */
    public static synchronized int grantPrismShard() {
        if (prismShards >= 3) return 0;
        prismShards++;
        save();
        Log.d(TAG, "Prism shard " + prismShards + "/3 obtained");
        return prismShards;
    }

    /** Prism Keys persist across runs until a sealed treasure door consumes one. */
    public static synchronized int getPrismKeyCount() { return prismKeys; }

    /** Grants one Prism Key (unicorn kill while all 3 shards are held). */
    public static synchronized int grantPrismKey() {
        prismKeys++;
        save();
        Log.d(TAG, "Prism Key obtained (keys=" + prismKeys + ")");
        return prismKeys;
    }

    /** Spends one Prism Key. Returns false if none are held. */
    public static synchronized boolean consumePrismKey() {
        if (prismKeys <= 0) return false;
        prismKeys--;
        save();
        Log.d(TAG, "Prism Key spent (keys=" + prismKeys + ")");
        return true;
    }

    private static void save() {
        if (prefs == null) return;
        SharedPreferences.Editor e = prefs.edit();
        e.putInt(KEY_SPARKS, sparks);
        e.putInt(KEY_RUNS, totalRuns);
        e.putInt(KEY_PRISM_SHARDS, prismShards);
        e.putInt(KEY_PRISM_KEYS, prismKeys);
        e.putInt(KEY_BEST_FLOOR, bestFloor);
        for (MetaUpgrade u : MetaUpgrade.values()) {
            e.putInt(KEY_LEVEL_PREFIX + u.name(), levels[u.ordinal()]);
        }
        e.commit();
    }
}
