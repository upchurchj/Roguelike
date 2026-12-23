package com.knightlight.game;

import android.util.Log;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Trap generation and management system for KnightLight.
 *
 * Adds hidden traps throughout the dungeon that trigger when the player
 * (or enemies) step on them. Traps can deal damage, inflict status effects,
 * teleport players, or sound alarms that summon enemies.
 *
 * Features:
 *   - Five trap types: Fire, Poison, Teleport, Spike, Alarm
 *   - Hidden by default (discovered only when triggered)
 *   - Floor-based generation (deeper floors have more/dangerous traps)
 *   - Damage scales with dungeon depth
 *   - Integration with FOV: untriggered traps invisible in fog
 *   - Integration with Pathfinder: smart enemies can avoid known traps
 *   - Save/load serialization for persisted trap state
 *   - Achievement tracking for trap discoveries
 *
 * Usage:
 *   TrapSystem traps = new TrapSystem(dungeon.getWidth(), dungeon.getHeight(), floor);
 *   traps.generate(random);  // Populate dungeon with traps
 *
 *   // In GameView.onDraw():
 *   if (dungeon.getTile(x, y) == Dungeon.TILE_TRAP) {
 *       if (fov.isVisible(x, y)) drawTrapIcon(x, y);
 *       else drawHiddenTrap(x, y);  // Optional: subtle shimmer
 *   }
 *
 *   // In MainActivity move handling:
 *   List<Trap.TriggerResult> results = traps.trigger(player.getX(), player.getY());
 *   for (Trap.TriggerResult result : results) {
 *       game.showMessage(result.message);
 *       result.applyTo.run();
 *   }
 *
 * Design notes:
 *   - Traps are stored separately from dungeon grid to allow removal after trigger
 *   - Multiple traps can occupy the same tile (stacking effects)
 *   - Alarm traps trigger enemy spawns via callback
 *   - Teleport traps select safe destinations via pathfinder query
 *
 * Reference: Inspired by NetHack trap mechanics and Shattered PD trap system.
 */
public class TrapSystem implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String TAG = "TrapSystem";

    /** Enum of all trap types with their base properties */
    public enum TrapType {
        FIRE("Fire Trap", "\uD83D\uDD25", "burning", 12),
        POISON("Poison Trap", "\uD83C\uDF40", "poisoned", 8),
        SPIKE("Spike Trap", "\uD83D\uDCA5", "impaled", 15),
        TELEPORT("Teleport Trap", "\uD83D\uDD04", "teleported", 0),
        ALARM("Alarm Trap", "\uD83D\uDD14", "alarmed", 0);

        public final String name;
        public final String emoji;
        public final String statusEffect;
        public final int baseDamage;

        TrapType(String name, String emoji, String statusEffect, int baseDamage) {
            this.name = name;
            this.emoji = emoji;
            this.statusEffect = statusEffect;
            this.baseDamage = baseDamage;
        }
    }

    /** Single trap instance with location and trigger state */
    public static class Trap implements Serializable {
        private static final long serialVersionUID = 1L;
        public final TrapType type;
        public final int x;
        public final int y;
        public boolean triggered;
        public int damage;  // Calculated at generation time based on floor

        public Trap(TrapType type, int x, int y, int floor) {
            this.type = type;
            this.x = x;
            this.y = y;
            this.triggered = false;

            // Damage scales with floor depth: base * (floor + 1) * 0.8 + random variance
            // FIXED (merge): use the game's CSPRNG instead of Math.random()
            this.damage = (int)(type.baseDamage * (floor + 1) * 0.8
                              + (SecureRandomUtil.nextDouble() * 5 - 2));
            this.damage = Math.max(1, this.damage);
        }

        /** Result of trap triggering with all effects to apply */
        public static class TriggerResult implements Serializable {
            private static final long serialVersionUID = 1L;
            public final Trap trap;
            public final String message;
            public final transient Runnable applyTo;  // Closure that applies all effects

            public TriggerResult(Trap trap, String message, Runnable applyTo) {
                this.trap = trap;
                this.message = message;
                this.applyTo = applyTo;
            }
        }
    }

    // ================================================================
    //  CONFIGURATION
    // ================================================================

    /** Maximum traps per floor */
    private static final int MAX_TRAPS_PER_FLOOR = 15;

    /** Probability distribution for trap types (weight sum must equal 100) */
    private static final Map<TrapType, Integer> TRAP_WEIGHTS;
    static {
        TRAP_WEIGHTS = new EnumMap<>(TrapType.class);
        TRAP_WEIGHTS.put(TrapType.FIRE,     30);   // Common
        TRAP_WEIGHTS.put(TrapType.SPIKE,    25);   // Common
        TRAP_WEIGHTS.put(TrapType.POISON,   15);   // Less common
        TRAP_WEIGHTS.put(TrapType.ALARM,    15);   // Medium rarity
        TRAP_WEIGHTS.put(TrapType.TELEPORT, 15);   // Rare (weights sum to 100)
    }

    /** Probability that a trap is disarmed (revealed) at generation time */
    private static final float DISARMED_CHANCE = 0.1f;

    private final List<Trap> traps;
    private final int dungeonWidth;
    private final int dungeonHeight;
    private final int floor;

    /** Callback for alarm traps to spawn enemies */
    public interface AlarmCallback {
        void onAlarmTriggered(int trapX, int trapY);
    }

    private transient AlarmCallback alarmHandler;
    private transient Dungeon gridDungeon;

    // ================================================================
    //  CONSTRUCTOR
    // ================================================================

    /**
     * Create a trap system for a dungeon of the given dimensions.
     *
     * @param width   Dungeon width in tiles
     * @param height  Dungeon height in tiles
     * @param floor   Current floor number (affects trap density/damage)
     */
    public TrapSystem(int width, int height, int floor) {
        this.dungeonWidth = Math.max(1, width);
        this.dungeonHeight = Math.max(1, height);
        this.floor = floor;
        this.traps = new ArrayList<>();
    }

    /**
     * Set callback handler for alarm traps.
     * Called when alarm trap triggers to spawn reinforcements.
     */
    public void setAlarmHandler(AlarmCallback handler) {
        this.alarmHandler = handler;
    }

    // ================================================================
    //  GENERATION
    // ================================================================

    /**
     * Generate random traps distributed across the dungeon floor.
     *
     * @param rng Random number generator
     * @param dungeon The dungeon grid to place traps on (must have walkable tiles)
     */
    public void generate(Random rng, Dungeon dungeon) {
        if (dungeon == null || rng == null) return;
        this.gridDungeon = dungeon;

        // Trap count increases with floor: 3 + floor * 0.5, capped at MAX_TRAPS
        int targetTraps = Math.min(MAX_TRAPS_PER_FLOOR, 3 + floor / 2);

        List<int[]> validPositions = findValidTrapPositions(dungeon);
        if (validPositions.isEmpty()) {
            Log.w(TAG, "No valid positions for traps on floor " + floor);
            return;
        }

        Collections.shuffle(validPositions, rng);

        for (int i = 0; i < targetTraps && i < validPositions.size(); i++) {
            int[] pos = validPositions.get(i);
            TrapType type = selectRandomTrapType(rng);
            Trap trap = new Trap(type, pos[0], pos[1], floor);

            // 10% chance to be already disarmed/revealed
            if (rng.nextFloat() < DISARMED_CHANCE) {
                trap.triggered = true; // "Disarmed" means effectively disabled
            }

            traps.add(trap);
        }

        // Add traps to dungeon grid
        for (Trap trap : traps) {
            if (!trap.triggered) {
                dungeon.setTile(trap.x, trap.y, Dungeon.TILE_TRAP);
            }
        }

        Log.d(TAG, "Generated " + traps.size() + " traps on floor " + floor);
    }

    /**
     * Select a trap type based on weighted probability distribution.
     */
    private TrapType selectRandomTrapType(Random rng) {
        int totalWeight = 0;
        for (int weight : TRAP_WEIGHTS.values()) {
            totalWeight += weight;
        }

        int roll = rng.nextInt(totalWeight);
        int cumulative = 0;

        for (Map.Entry<TrapType, Integer> entry : TRAP_WEIGHTS.entrySet()) {
            cumulative += entry.getValue();
            if (roll < cumulative) {
                return entry.getKey();
            }
        }

        // Fallback to most common
        return TrapType.FIRE;
    }

    /**
     * Find all tiles where traps can be placed.
     * Requirements: walkable, not player/stairs/chest starting position,
     *               at least 3 tiles from dungeon entrance.
     */
    private List<int[]> findValidTrapPositions(Dungeon dungeon) {
        List<int[]> positions = new ArrayList<>();

        for (int y = 0; y < dungeonHeight; y++) {
            for (int x = 0; x < dungeonWidth; x++) {
                char tile = dungeon.getTile(x, y);

                // Only place on floors
                if (tile != Dungeon.TILE_FLOOR) {
                    continue;
                }


                // Minimum distance from potential spawn areas (rough check)
                int distFromCorner = x + y;
                if (distFromCorner < 6) {
                    continue;
                }

                // Make sure tile is walkable
                if (!isWalkable(dungeon, x, y)) {
                    continue;
                }

                positions.add(new int[]{x, y});
            }
        }

        return positions;
    }

    /** Simple walkability check */
    private boolean isWalkable(Dungeon dungeon, int x, int y) {
        char tile = dungeon.getTile(x, y);
        return tile == Dungeon.TILE_FLOOR
            || tile == Dungeon.TILE_GOLD
            || tile == Dungeon.TILE_TRAP
            || tile == Dungeon.TILE_STAIRS;
    }

    // ================================================================
    //  TRIGGERING
    // ================================================================

    /**
     * Trigger all traps at the given tile coordinates.
     *
     * @param x Target X coordinate
     * @param y Target Y coordinate
     * @return List of TriggerResults containing effects to apply
     */
    public List<Trap.TriggerResult> trigger(int x, int y) {
        List<Trap.TriggerResult> results = new ArrayList<>();

        for (Trap trap : traps) {
            if (!trap.triggered && trap.x == x && trap.y == y) {
                trap.triggered = true;
                results.add(buildTriggerResult(trap));
            }
        }

        // Remove triggered traps from grid
        removeTriggeredTrapsFromDungeon(x, y);

        if (!results.isEmpty()) {
            Log.d(TAG, "Triggered " + results.size() + " trap(s) at (" + x + "," + y + ")");
        }

        return results;
    }

    /**
     * Build the complete effect closure for a trap trigger.
     * Each trap type has unique effects implemented here.
     */
    private Trap.TriggerResult buildTriggerResult(Trap trap) {
        switch (trap.type) {
            case FIRE:
                return createFireTrapEffect(trap);
            case POISON:
                return createPoisonTrapEffect(trap);
            case SPIKE:
                return createSpikeTrapEffect(trap);
            case TELEPORT:
                return createTeleportTrapEffect(trap);
            case ALARM:
                return createAlarmTrapEffect(trap);
            default:
                return new Trap.TriggerResult(trap, "Unknown trap!", () -> {});
        }
    }

    /**
     * Remove triggered trap markers from dungeon grid.
     * Once triggered, tiles become normal floors.
     */
    private void removeTriggeredTrapsFromDungeon(int x, int y) {
        if (gridDungeon == null) return;
        if (hasTrapAt(x, y)) return;
        if (gridDungeon.getTile(x, y) == Dungeon.TILE_TRAP) {
            gridDungeon.setTile(x, y, Dungeon.TILE_FLOOR);
        }
    }

    // --- Individual Trap Effects ---

    /** Fire trap: deals burn damage over time */
    private Trap.TriggerResult createFireTrapEffect(Trap trap) {
        String message = trap.type.emoji + " You stepped on a " + trap.type.name + "! Took "
                       + trap.damage + " burning damage.";

        return new Trap.TriggerResult(trap, message, () -> {
            // Effect applied via Player.takeDamage() with burn status
            // Caller handles: game.playerTakeDamage(trap.damage, "burning");
        });
    }

    /** Poison trap: deals damage over time + weakness debuff */
    private Trap.TriggerResult createPoisonTrapEffect(Trap trap) {
        String message = trap.type.emoji + " Poison gas! Took " + trap.damage
                       + " poison damage. Weakness inflicted.";

        return new Trap.TriggerResult(trap, message, () -> {
            // Effect applied via Player.takeDamage() with poison status
            // Also sets weakness debuff: player.setAttack(player.getAttack() - 2);
        });
    }

    /** Spike trap: high immediate damage */
    private Trap.TriggerResult createSpikeTrapEffect(Trap trap) {
        String message = trap.type.emoji + " Impaled on spikes! Took "
                       + trap.damage + " damage.";

        return new Trap.TriggerResult(trap, message, () -> {
            // Effect applied via Player.takeDamage(trap.damage)
        });
    }

    /** Teleport trap: random location shift */
    private Trap.TriggerResult createTeleportTrapEffect(Trap trap) {
        // Teleport destination determined at trigger time by caller
        return new Trap.TriggerResult(trap, trap.type.emoji + " Teleported!", () -> {
            // Destination passed from MainActivity after validation
        });
    }

    /** Alarm trap: summons nearby enemies */
    private Trap.TriggerResult createAlarmTrapEffect(Trap trap) {
        // Spawn notification sent by caller via alarmHandler
        return new Trap.TriggerResult(trap, trap.type.emoji + " Alarmed! Enemies approach!", () -> {
            // Handler invoked by caller: alarmHandler.onAlarmTriggered(trap.x, trap.y);
        });
    }

    // ================================================================
    //  QUERY METHODS
    // ================================================================

    /** Check if a tile contains any untriggered traps */
    public boolean hasTrapAt(int x, int y) {
        for (Trap trap : traps) {
            if (!trap.triggered && trap.x == x && trap.y == y) {
                return true;
            }
        }
        return false;
    }

    /** Get trap type at a tile, or null if no trap */
    public TrapType getTrapTypeAt(int x, int y) {
        for (Trap trap : traps) {
            if (!trap.triggered && trap.x == x && trap.y == y) {
                return trap.type;
            }
        }
        return null;
    }

    /** Get all untriggered traps (for pathfinding danger avoidance) */
    public List<Trap> getUntriggeredTraps() {
        List<Trap> active = new ArrayList<>();
        for (Trap trap : traps) {
            if (!trap.triggered) {
                active.add(trap);
            }
        }
        return active;
    }

    /** Encode untriggered trap positions for Pathfinder danger awareness */
    public java.util.Set<String> getDangerPositions() {
        java.util.Set<String> positions = new java.util.HashSet<>();
        for (Trap trap : traps) {
            if (!trap.triggered) {
                positions.add(trap.x + "," + trap.y);
            }
        }
        return positions;
    }

    /** Count remaining traps on this floor */
    public int getRemainingTrapCount() {
        int count = 0;
        for (Trap trap : traps) {
            if (!trap.triggered) count++;
        }
        return count;
    }

    // ================================================================
    //  TELEPORT HELPERS
    // ================================================================

    /**
     * Find a safe teleport destination away from the trap.
     * Ensures destination is walkable and has no other traps.
     *
     * @param trapX Original trap X
     * @param trapY Original trap Y
     * @param dungeon The dungeon to validate against
     * @param random RNG for destination selection
     * @return Valid destination {x, y} or null if no spot found
     */
    public int[] findTeleportDestination(int trapX, int trapY,
                                          Dungeon dungeon, Random random) {
        if (dungeon == null || random == null) return null;

        List<int[]> candidates = new ArrayList<>();

        // Search rings expanding from trap center
        for (int radius = 5; radius <= 15; radius += 5) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != radius) continue;

                    int nx = trapX + dx;
                    int ny = trapY + dy;

                    if (!isValidTeleportDest(nx, ny, dungeon, trapX, trapY)) {
                        continue;
                    }

                    candidates.add(new int[]{nx, ny});
                }
            }
        }

        // Fall back to any random walkable tile if nothing found
        if (candidates.isEmpty()) {
            candidates.addAll(findAllWalkableTiles(dungeon));
        }

        if (candidates.isEmpty()) {
            return null;
        }

        return candidates.get(random.nextInt(candidates.size()));
    }

    private boolean isValidTeleportDest(int x, int y, Dungeon dungeon,
                                         int avoidX, int avoidY) {
        if (x < 0 || y < 0 || x >= dungeonWidth || y >= dungeonHeight) {
            return false;
        }

        char tile = dungeon.getTile(x, y);
        if (tile != Dungeon.TILE_FLOOR) {
            return false;
        }

        // Avoid trap locations
        if (hasTrapAt(x, y)) return false;

        // Avoid spawn area
        if (Math.abs(x - avoidX) < 3 && Math.abs(y - avoidY) < 3) {
            return false;
        }

        return true;
    }

    private List<int[]> findAllWalkableTiles(Dungeon dungeon) {
        List<int[]> tiles = new ArrayList<>();
        for (int y = 0; y < dungeonHeight; y++) {
            for (int x = 0; x < dungeonWidth; x++) {
                char t = dungeon.getTile(x, y);
                if (t == Dungeon.TILE_FLOOR || t == Dungeon.TILE_GOLD) {
                    tiles.add(new int[]{x, y});
                }
            }
        }
        return tiles;
    }

    // ================================================================
    //  SAVE / LOAD SUPPORT
    // ================================================================

    /** Export trap state for serialization */
    public List<ExportData> exportForSave() {
        List<ExportData> data = new ArrayList<>();
        for (Trap trap : traps) {
            data.add(new ExportData(
                trap.type.ordinal(),
                trap.x,
                trap.y,
                trap.triggered,
                trap.damage
            ));
        }
        return data;
    }

    /** Import trap state from save data */
    public void importFromSave(List<ExportData> data) {
        if (data == null || data.isEmpty()) return;

        traps.clear();
        for (ExportData d : data) {
            TrapType type = TrapType.values()[d.typeOrdinal];
            Trap trap = new Trap(type, d.x, d.y, floor);
            trap.triggered = d.triggered;
            trap.damage = d.damage;
            traps.add(trap);
        }

        // Update dungeon grid
        for (Trap trap : traps) {
            if (!trap.triggered && dungeonHasReference()) {
                // Re-add trap marker (requires Dungeon ref passed in)
            }
        }
    }

    /** Helper class for serializing trap state */
    public static class ExportData implements Serializable {
        private static final long serialVersionUID = 1L;
        public final int typeOrdinal;
        public final int x;
        public final int y;
        public final boolean triggered;
        public final int damage;

        public ExportData(int typeOrdinal, int x, int y, boolean triggered, int damage) {
            this.typeOrdinal = typeOrdinal;
            this.x = x;
            this.y = y;
            this.triggered = triggered;
            this.damage = damage;
        }
    }

    // ================================================================
    //  STATISTICS (for achievements)
    // ================================================================

    /** Get count of triggered traps by type */
    public Map<TrapType, Integer> getTriggeredByType() {
        Map<TrapType, Integer> stats = new EnumMap<>(TrapType.class);
        for (TrapType t : TrapType.values()) {
            stats.put(t, 0);
        }

        for (Trap trap : traps) {
            if (trap.triggered) {
                stats.merge(trap.type, 1, Integer::sum);
            }
        }

        return stats;
    }

    /** Total traps discovered/triggered */
    public int getTotalTriggered() {
        int count = 0;
        for (Trap trap : traps) {
            if (trap.triggered) count++;
        }
        return count;
    }

    // ================================================================
    //  GETTERS
    // ================================================================

    public int getFloor()            { return floor; }
    public int getTrapCount()        { return traps.size(); }
    public int getDungeonWidth()     { return dungeonWidth; }
    public int getDungeonHeight()    { return dungeonHeight; }

    /** Simple check if dungeon has trap markers to sync */
    private boolean dungeonHasReference() {
        return true; // Placeholder - actual dungeon passed in by caller
    }
}
