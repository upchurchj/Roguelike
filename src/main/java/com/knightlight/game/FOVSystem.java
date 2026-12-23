package com.knightlight.game;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Recursive Shadowcasting Field of View system for KnightLight.
 *
 * Implements the classic roguelike FOV algorithm that respects walls
 * and line-of-sight, producing a circular visible area around the player.
 *
 * Tracks two independent states per tile:
 *   - Visible:  Currently in the player's line of sight this turn
 *   - Explored: Has been seen at least once (persistent fog-of-war memory)
 *
 * Usage:
 *   fov.computeFOV(playerX, playerY, dungeon);
 *   if (fov.isVisible(x, y))        → draw at full brightness
 *   else if (fov.isExplored(x, y))  → draw dimmed (memory/fog)
 *   else                            → draw black (unexplored)
 *
 * Reference: Based on the recursive shadowcasting algorithm
 * described on RogueBasin ( Björn Bergström's implementation ).
 */
public class FOVSystem implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String TAG = "FOVSystem";

    /** Tiles the player can currently see */
    private boolean[][] visible;

    /** Tiles the player has seen at least once (persists across turns) */
    private boolean[][] explored;

    private int width;
    private int height;
    private int viewRadius;

    /**
     * Octant transformation multipliers.
     * Each row maps (dx, dy) into one of 8 directional octants.
     * Format: {xx, xy, yx, yy} where worldX = cx + dx*xx + dy*xy
     *                              worldY = cy + dx*yx + dy*yy
     */
    private static final int[][] OCTANTS = {
        { 1,  0,  0,  1},  // 0: North-Northwest
        { 0,  1,  1,  0},  // 1: West-Northwest
        { 0, -1,  1,  0},  // 2: West-Southwest
        {-1,  0,  0,  1},  // 3: South-Southwest
        {-1,  0,  0, -1},  // 4: South-Southeast
        { 0, -1, -1,  0},  // 5: East-Southeast
        { 0,  1, -1,  0},  // 6: East-Northeast
        { 1,  0,  0, -1}   // 7: North-Northeast
    };

    /**
     * Create a new FOV system for a dungeon of the given dimensions.
     *
     * @param width      Dungeon width in tiles
     * @param height     Dungeon height in tiles
     * @param viewRadius How far the player can see (in tiles, circular)
     */
    public FOVSystem(int width, int height, int viewRadius) {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.viewRadius = Math.max(1, viewRadius);
        this.explored = new boolean[this.height][this.width];
        this.visible = new boolean[this.height][this.width];
    }

    // ================================================================
    //  CORE ALGORITHM
    // ================================================================

    /**
     * Compute field of view from the given origin point.
     *
     * Clears all current visibility, then casts light outward in all
     * 8 octants using recursive shadowcasting. Walls block line of sight.
     * Explored tiles accumulate (once seen, always remembered).
     *
     * @param originX Player X position
     * @param originY Player Y position
     * @param dungeon The dungeon to check for walls
     */
    public void computeFOV(int originX, int originY, Dungeon dungeon) {
        if (dungeon == null) return;

        // Resize arrays if dungeon dimensions changed
        if (dungeon.getWidth() != width || dungeon.getHeight() != height) {
            resize(dungeon.getWidth(), dungeon.getHeight());
        }

        // Clear visibility from previous turn (keep explored memory)
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                visible[y][x] = false;
            }
        }

        // The player's own tile is always visible and explored
        setVisibility(originX, originY);

        // Cast light beams in all 8 octants
        for (int octant = 0; octant < 8; octant++) {
            castLight(originX, originY, 1, 1.0f, 0.0f, octant, dungeon);
        }
    }

    /**
     * Recursive shadowcasting for a single octant.
     *
     * Scans outward row by row. For each row, scans cells left-to-right
     * (in octant-local coordinates). Tracks a "light beam" defined by
     * start/end slopes. When a wall is encountered, recurses into the
     * gap between the wall and the previous open space.
     *
     * @param cx          Origin X (player position)
     * @param cy          Origin Y (player position)
     * @param row         Current row being scanned (1 = adjacent ring)
     * @param startSlope  Left boundary of the light beam (higher = further left)
     * @param endSlope    Right boundary of the light beam (lower = further right)
     * @param octant       Which directional octant (0-7) we're scanning
     * @param dungeon      The dungeon for wall checks
     */
    private void castLight(int cx, int cy, int row, float startSlope, float endSlope,
                           int octant, Dungeon dungeon) {

        // Beam has collapsed — no visible cells in this direction
        if (startSlope < endSlope) return;

        float nextStartSlope = startSlope;

        for (int j = row; j <= viewRadius; j++) {
            int dy = -j;
            boolean blocked = false;

            for (int dx = -j; dx <= 0; dx++) {

                // Transform octant-local (dx, dy) to world coordinates
                int[] m = OCTANTS[octant];
                int wx = cx + dx * m[0] + dy * m[1];
                int wy = cy + dx * m[2] + dy * m[3];

                // Slopes defining the left and right edges of this cell
                // Both use (dy + 0.5) in denominator which is always
                // negative for j >= 1, so slopes come out positive
                float leftSlope  = (dx - 0.5f) / (dy + 0.5f);
                float rightSlope = (dx + 0.5f) / (dy + 0.5f);

                // --- Beam clipping ---

                // Cell is entirely to the left of our beam — skip it
                if (startSlope < rightSlope) continue;

                // Cell is entirely to the right of our beam — done with row
                if (endSlope > leftSlope) break;

                // --- Cell is within the beam — process it ---

                // Check bounds and mark visible if within view radius
                if (wx >= 0 && wx < width && wy >= 0 && wy < height) {
                    int squaredDist = dx * dx + dy * dy;
                    if (squaredDist <= viewRadius * viewRadius) {
                        setVisibility(wx, wy);
                    }
                }

                boolean wall = isWall(wx, wy, dungeon);

                if (blocked) {
                    // We're behind a wall in this row
                    if (wall) {
                        // Still blocked — narrow the beam for potential reopening
                        nextStartSlope = rightSlope;
                        continue;
                    } else {
                        // Open space again — reopen the beam
                        blocked = false;
                        startSlope = nextStartSlope;
                    }
                }

                if (!blocked && wall && j < viewRadius) {
                    // Transition from open to wall — recurse into the gap
                    // above this wall before it blocks everything
                    blocked = true;
                    castLight(cx, cy, j + 1, startSlope, leftSlope, octant, dungeon);
                    nextStartSlope = rightSlope;
                }
            }

            // If we ended this row still blocked, no point scanning further
            if (blocked) break;
        }
    }

    // ================================================================
    //  INTERNAL HELPERS
    // ================================================================

    /**
     * Check if a tile blocks line of sight.
     * Currently only walls block. Closed doors could be added here.
     */
    private boolean isWall(int x, int y, Dungeon dungeon) {
        if (x < 0 || x >= width || y < 0 || y >= height) return true;
        char tile = dungeon.getTile(x, y);
        return tile == Dungeon.TILE_WALL;
    }

    /** Mark a tile as both visible and explored */
    private void setVisibility(int x, int y) {
        if (x >= 0 && x < width && y >= 0 && y < height) {
            visible[y][x] = true;
            explored[y][x] = true;
        }
    }

    // ================================================================
    //  PUBLIC QUERY METHODS (used by GameView for rendering)
    // ================================================================

    /** Tile is currently in the player's line of sight this turn */
    public boolean isVisible(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) return false;
        return visible[y][x];
    }

    /** Tile has been seen at least once (persistent fog-of-war memory) */
    public boolean isExplored(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) return false;
        return explored[y][x];
    }

    /** Tile is explored but NOT currently visible (should render dimmed) */
    public boolean isInMemory(int x, int y) {
        return isExplored(x, y) && !isVisible(x, y);
    }

    /** Tile has never been seen (should render as black/void) */
    public boolean isUnexplored(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) return true;
        return !explored[y][x];
    }

    /**
     * Get all currently visible tile coordinates.
     * Useful for enemy AI (only act if player is visible).
     */
    public List<int[]> getVisibleTiles() {
        List<int[]> tiles = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (visible[y][x]) tiles.add(new int[]{x, y});
            }
        }
        return tiles;
    }

    /**
     * Check if a specific point is currently visible from the player's
     * position. Convenience method for enemy AI queries.
     */
    public boolean canSee(int targetX, int targetY) {
        return isVisible(targetX, targetY);
    }

    // ================================================================
    //  MAP MANAGEMENT
    // ================================================================

    /**
     * Resize the FOV arrays when dungeon dimensions change.
     * Preserves explored memory for tiles that remain in bounds.
     */
    public void resize(int newWidth, int newHeight) {
        boolean[][] newExplored = new boolean[newHeight][newWidth];
        boolean[][] newVisible  = new boolean[newHeight][newWidth];

        int copyHeight = Math.min(height, newHeight);
        int copyWidth  = Math.min(width, newWidth);

        for (int y = 0; y < copyHeight; y++) {
            System.arraycopy(explored[y], 0, newExplored[y], 0, copyWidth);
        }

        this.explored = newExplored;
        this.visible  = newVisible;
        this.width    = newWidth;
        this.height   = newHeight;
    }

    /** Clear current visibility only (explored memory persists) */
    public void clearVisibility() {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                visible[y][x] = false;
            }
        }
    }

    /** Clear everything — used when starting a new game or descending floors */
    public void clearAll() {
        clearVisibility();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                explored[y][x] = false;
            }
        }
    }

    // ================================================================
    //  SPECIAL ABILITIES (for scrolls, buffs, etc.)
    // ================================================================

    /** Force-mark a single tile as explored (e.g., Clairvoyance spell) */
    public void markExplored(int x, int y) {
        if (x >= 0 && x < width && y >= 0 && y < height) {
            explored[y][x] = true;
        }
    }

    /** Reveal the entire map (Scroll of Magic Mapping) */
    public void revealAll() {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                explored[y][x] = true;
            }
        }
    }

    /** Temporarily expand view radius (torch, Illuminated buff, etc.) */
    public void setViewRadius(int radius) {
        this.viewRadius = Math.max(1, radius);
    }

    // ================================================================
    //  SAVE / LOAD SUPPORT
    // ================================================================

    /** Export explored map for serialization (used by SaveGameManager) */
    public boolean[][] getExploredMap() {
        boolean[][] copy = new boolean[height][width];
        for (int y = 0; y < height; y++) {
            System.arraycopy(explored[y], 0, copy[y], 0, width);
        }
        return copy;
    }

    /** Import explored map from save data */
    public void setExploredMap(boolean[][] map) {
        if (map == null || map.length == 0) return;
        int mapHeight = map.length;
        int mapWidth = map[0].length;
        if (mapWidth != width || mapHeight != height) {
            resize(mapWidth, mapHeight);
        }
        for (int y = 0; y < height && y < mapHeight; y++) {
            for (int x = 0; x < width && x < mapWidth; x++) {
                explored[y][x] = map[y][x];
            }
        }
    }

    // ================================================================
    //  STATISTICS (for achievements, UI display)
    // ================================================================

    /** Total count of explored tiles */
    public int getExploredTileCount() {
        int count = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (explored[y][x]) count++;
            }
        }
        return count;
    }

    /** Percentage of dungeon explored (0.0 to 1.0) */
    public float getExplorationPercent() {
        int total = width * height;
        if (total == 0) return 0f;
        return (float) getExploredTileCount() / total;
    }

    // ================================================================
    //  GETTERS
    // ================================================================

    public int getViewRadius()  { return viewRadius; }
    public int getWidth()       { return width; }
    public int getHeight()      { return height; }
}
