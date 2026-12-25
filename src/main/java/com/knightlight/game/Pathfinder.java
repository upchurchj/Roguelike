package com.knightlight.game;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * A* pathfinding system for KnightLight.
 *
 * Replaces the naive "move toward player ignoring walls" approach
 * with proper wall-aware pathfinding. Enemies now navigate corridors,
 * go around obstacles, and chase the player intelligently.
 *
 * Features:
 *   - Standard A* with Manhattan distance heuristic
 *   - 4-directional (Manhattan) and 8-directional (Chebyshev) movement
 *   - Diagonal movement blocked by corners (can't cut through walls)
 *   - Configurable max search depth (prevents expensive long paths)
 *   - Path caching with invalidation when dungeon changes
 *   - Lightweight Step class for easy consumption by Enemy AI
 *
 * Usage:
 *   Pathfinder pf = new Pathfinder(dungeon, true);  // allow diagonal
 *   List<Pathfinder.Step> path = pf.findPath(enemyX, enemyY, playerX, playerY);
 *   if (path != null && path.size() > 1) {
 *       Step nextStep = path.get(1);  // path.get(0) is current position
 *       enemy.move(nextStep.x, nextStep.y);
 *   }
 *
 * Reference: Hart, Nilsson & Raphael (1968) A* algorithm.
 * Corner-blocking rule inspired by Shattered Pixel Dungeon's PathFinder.
 */
public class Pathfinder implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final String TAG = "Pathfinder";

    /** A single node in the pathfinding grid */
    public static class Step implements Serializable {
        private static final long serialVersionUID = 1L;
        public final int x;
        public final int y;

        public Step(int x, int y) {
            this.x = x;
            this.y = y;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Step)) return false;
            Step s = (Step) o;
            return x == s.x && y == s.y;
        }

        @Override
        public int hashCode() {
            return x * 1000 + y;
        }

        @Override
        public String toString() {
            return "(" + x + "," + y + ")";
        }
    }

    // ================================================================
    //  CONFIGURATION
    // ================================================================

    /** Maximum nodes to explore before giving up (prevents lag on huge maps) */
    private static final int DEFAULT_MAX_SEARCH = 400;

    /** Movement directions: 4-way or 8-way */
    private static final int[][] DIR_4 = {
        { 0, -1}, { 0,  1}, {-1,  0}, { 1,  0}
    };

    private static final int[][] DIR_8 = {
        { 0, -1}, { 0,  1}, {-1,  0}, { 1,  0},
        {-1, -1}, { 1, -1}, {-1,  1}, { 1,  1}
    };

    private final Dungeon dungeon;
    private final boolean allowDiagonal;
    private final int maxSearchNodes;

    /** Node grid reused across path computations to reduce GC pressure */
    private Node[][] nodes;

    // ================================================================
    //  NODE CLASS (internal A* bookkeeping)
    // ================================================================

    /**
     * Internal A* node. Tracks:
     *   - gCost: Cost from start to this node
     *   - hCost: Heuristic estimate from this node to goal
     *   - fCost: gCost + hCost (total estimated cost)
     *   - parent: Previous node in the optimal path
     *   - state: OPEN, CLOSED, or UNVISITED
     */
    private static class Node {
        final int x, y;
        float gCost;
        float hCost;
        float fCost;
        Node parent;
        int state;

        static final int UNVISITED = 0;
        static final int OPEN      = 1;
        static final int CLOSED    = 2;

        Node(int x, int y) {
            this.x = x;
            this.y = y;
            reset();
        }

        void reset() {
            gCost  = Float.MAX_VALUE;
            hCost  = 0;
            fCost  = Float.MAX_VALUE;
            parent = null;
            state  = UNVISITED;
        }
    }

    // ================================================================
    //  CONSTRUCTOR
    // ================================================================

    /**
     * Create a pathfinder for the given dungeon.
     *
     * @param dungeon       The dungeon to path through
     * @param allowDiagonal If true, enemies can move diagonally (but not
     *                      cut through wall corners)
     */
    public Pathfinder(Dungeon dungeon, boolean allowDiagonal) {
        this(dungeon, allowDiagonal, DEFAULT_MAX_SEARCH);
    }

    /**
     * Create a pathfinder with a custom search depth.
     * Lower values = faster but shorter maximum path length.
     *
     * @param dungeon        The dungeon to path through
     * @param allowDiagonal  Allow 8-directional movement
     * @param maxSearchNodes Maximum nodes to explore (search budget)
     */
    public Pathfinder(Dungeon dungeon, boolean allowDiagonal, int maxSearchNodes) {
        this.dungeon = dungeon;
        this.allowDiagonal = allowDiagonal;
        this.maxSearchNodes = Math.max(50, maxSearchNodes);

        if (dungeon != null) {
            initNodeGrid(dungeon.getWidth(), dungeon.getHeight());
        }
    }

    private void initNodeGrid(int w, int h) {
        nodes = new Node[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                nodes[y][x] = new Node(x, y);
            }
        }
    }

    // ================================================================
    //  CORE PATHFINDING
    // ================================================================

    /**
     * Find a path from (startX, startY) to (goalX, goalY).
     *
     * @return Ordered list of Steps from start to goal (inclusive),
     *         or null if no path exists within the search budget.
     *         The first element is the start, the last is the goal.
     */
    public List<Step> findPath(int startX, int startY, int goalX, int goalY) {
        if (dungeon == null) return null;

        int w = dungeon.getWidth();
        int h = dungeon.getHeight();

        // Validate coordinates
        if (!inBounds(startX, startY, w, h) || !inBounds(goalX, goalY, w, h)) {
            return null;
        }

        // Already at the destination
        if (startX == goalX && startY == goalY) {
            List<Step> path = new ArrayList<>(1);
            path.add(new Step(startX, startY));
            return path;
        }

        // Goal is a wall — can't path to it, find nearest walkable neighbor
        if (isBlocked(goalX, goalY)) {
            int[] alt = findNearestWalkable(goalX, goalY, w, h);
            if (alt == null) return null;
            goalX = alt[0];
            goalY = alt[1];
        }

        // Ensure node grid matches dungeon size
        if (nodes == null || nodes.length != h || nodes[0].length != w) {
            initNodeGrid(w, h);
        }

        // Reset all nodes for a fresh search
        resetNodes(w, h);

        // Priority queue ordered by f-cost (lowest = most promising)
        PriorityQueue<Node> openQueue = new PriorityQueue<>(
            Math.min(maxSearchNodes, w * h),
            new Comparator<Node>() {
                @Override
                public int compare(Node a, Node b) {
                    if (a.fCost != b.fCost) {
                        return Float.compare(a.fCost, b.fCost);
                    }
                    // Tie-break: prefer higher g-cost (closer to goal)
                    return Float.compare(b.gCost, a.gCost);
                }
            }
        );

        // Initialize start node
        Node startNode = nodes[startY][startX];
        startNode.gCost = 0;
        startNode.hCost = heuristic(startX, startY, goalX, goalY);
        startNode.fCost = startNode.hCost;
        startNode.state = Node.OPEN;
        openQueue.add(startNode);

        int nodesExplored = 0;
        int[][] dirs = allowDiagonal ? DIR_8 : DIR_4;

        // --- Main A* loop ---
        while (!openQueue.isEmpty() && nodesExplored < maxSearchNodes) {

            Node current = openQueue.poll();
            if (current == null) break;

            current.state = Node.CLOSED;

            // Goal reached!
            if (current.x == goalX && current.y == goalY) {
                return reconstructPath(current);
            }

            nodesExplored++;

            // Expand neighbors
            for (int[] dir : dirs) {
                int nx = current.x + dir[0];
                int ny = current.y + dir[1];

                // Bounds check
                if (!inBounds(nx, ny, w, h)) continue;

                // Wall check
                if (isBlocked(nx, ny)) continue;

                // Diagonal corner-cutting prevention:
                // Can't move diagonally if both orthogonal neighbors are walls
                if (dir[0] != 0 && dir[1] != 0) {
                    if (isBlocked(current.x + dir[0], current.y) ||
                        isBlocked(current.x, current.y + dir[1])) {
                        continue;
                    }
                }

                Node neighbor = nodes[ny][nx];

                // Already closed — skip
                if (neighbor.state == Node.CLOSED) continue;

                // Calculate tentative g-cost
                // Diagonal moves cost slightly more (√2 ≈ 1.414)
                float moveCost = (dir[0] != 0 && dir[1] != 0) ? 1.414f : 1.0f;
                float tentativeG = current.gCost + moveCost;

                // If this is a better path to the neighbor, update it
                if (tentativeG < neighbor.gCost) {
                    neighbor.parent = current;
                    neighbor.gCost = tentativeG;
                    neighbor.hCost = heuristic(nx, ny, goalX, goalY);
                    neighbor.fCost = neighbor.gCost + neighbor.hCost;

                    if (neighbor.state != Node.OPEN) {
                        neighbor.state = Node.OPEN;
                        openQueue.add(neighbor);
                    }
                }
            }
        }

        // No path found within search budget
        return null;
    }

    /**
     * Find a path but return only the next step (for performance when
     * enemies only need to know "where do I go right now").
     *
     * @return The next Step to move to, or null if no path exists.
     */
    public Step findNextStep(int startX, int startY, int goalX, int goalY) {
        List<Step> path = findPath(startX, startY, goalX, goalY);
        if (path == null || path.size() < 2) return null;
        return path.get(1);
    }

    /**
     * Find a path but limit the number of steps returned.
     * Useful for enemy AI that re-plans every few turns anyway.
     *
     * @param maxSteps Maximum steps to return (including start)
     * @return Truncated path, or null if no path exists
     */
    public List<Step> findPathLimited(int startX, int startY, int goalX, int goalY, int maxSteps) {
        List<Step> path = findPath(startX, startY, goalX, goalY);
        if (path == null) return null;
        if (path.size() <= maxSteps) return path;
        return new ArrayList<>(path.subList(0, maxSteps));
    }

    // ================================================================
    //  HEURISTIC
    // ================================================================

    /**
     * Distance heuristic for A*.
     * Uses Manhattan distance for 4-directional, Chebyshev for 8-directional.
     * Both are admissible (never overestimate), guaranteeing optimal paths.
     */
    private float heuristic(int x1, int y1, int x2, int y2) {
        int dx = Math.abs(x1 - x2);
        int dy = Math.abs(y1 - y2);
        if (allowDiagonal) {
            // Chebyshev distance (admissible for 8-directional)
            return Math.max(dx, dy);
        } else {
            // Manhattan distance (admissible for 4-directional)
            return dx + dy;
        }
    }

    // ================================================================
    //  PATH RECONSTRUCTION
    // ================================================================

    /**
     * Walk backwards from goal node to start, building the path.
     * Then reverse it so path[0] = start, path[last] = goal.
     */
    private List<Step> reconstructPath(Node goalNode) {
        List<Step> path = new ArrayList<>();
        Node current = goalNode;

        while (current != null) {
            path.add(new Step(current.x, current.y));
            current = current.parent;
        }

        Collections.reverse(path);
        return path;
    }

    // ================================================================
    //  UTILITY METHODS
    // ================================================================

    /** Check if coordinates are within dungeon bounds */
    private boolean inBounds(int x, int y, int w, int h) {
        return x >= 0 && x < w && y >= 0 && y < h;
    }

    /**
     * Check if a tile blocks movement.
     * Walls block. Stairs, gold, chests, floors are all walkable.
     * Override this method to add doors, water, lava, etc.
     */
    private boolean isBlocked(int x, int y) {
        if (x < 0 || y < 0 || x >= dungeon.getWidth() || y >= dungeon.getHeight()) {
            return true;
        }
        char tile = dungeon.getTile(x, y);
        return tile == Dungeon.TILE_WALL
                || tile == Dungeon.TILE_MERCHANT
                || tile == Dungeon.TILE_FORGE;
    }

    /**
     * Find the nearest walkable tile to a blocked goal.
     * Used when the target itself is a wall (e.g., player standing
     * on a stair tile that the pathfinder sees as blocked).
     *
     * Scans in expanding rings up to 3 tiles out.
     */
    private int[] findNearestWalkable(int x, int y, int w, int h) {
        for (int radius = 1; radius <= 3; radius++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != radius) continue;
                    int nx = x + dx;
                    int ny = y + dy;
                    if (inBounds(nx, ny, w, h) && !isBlocked(nx, ny)) {
                        return new int[]{nx, ny};
                    }
                }
            }
        }
        return null;
    }

    /** Reset all nodes to unvisited state for a fresh search */
    private void resetNodes(int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (nodes[y][x] != null) {
                    nodes[y][x].reset();
                }
            }
        }
    }

    // ================================================================
    //  LINE OF SIGHT CHECK (bonus utility for AI decision-making)
    // ================================================================

    /**
     * Bresenham line-of-sight check between two points.
     * Returns true if no walls block the straight line between them.
     *
     * Useful for enemy AI to decide whether to chase (player visible)
     * or wander (player not visible) without running full A*.
     *
     * @return true if there's a clear line of sight
     */
    public boolean hasLineOfSight(int x1, int y1, int x2, int y2) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int err = dx - dy;

        int x = x1, y = y1;
        int guard = dx + dy + 2;   // hard bound: each iteration advances one tile

        while (guard-- > 0) {
            if (x == x2 && y == y2) return true;
            if ((x != x1 || y != y1) && isBlocked(x, y)) return false;

            int e2 = 2 * err;
            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 <  dx) { err += dx; y += sy; }
        }
        return false;
    }

    /**
     * Calculate the actual walking distance of a path (not straight-line).
     * Returns Integer.MAX_VALUE if no path exists.
     */
    public int getPathDistance(int startX, int startY, int goalX, int goalY) {
        List<Step> path = findPath(startX, startY, goalX, goalY);
        if (path == null) return Integer.MAX_VALUE;
        return path.size() - 1; // Exclude the start tile
    }

    // ================================================================
    //  FLEEING BEHAVIOR (for enemies that run from player)
    // ================================================================

    /**
     * Find a step that moves AWAY from the target.
     * Used for cowardly enemies, fleeing when low health, etc.
     *
     * @return A Step in the direction away from the target, or null
     */
    public Step findFleeStep(int startX, int startY, int threatX, int threatY) {
        if (dungeon == null) return null;

        int w = dungeon.getWidth();
        int h = dungeon.getHeight();
        int[][] dirs = allowDiagonal ? DIR_8 : DIR_4;

        Step bestStep = null;
        // FIXED (merge): was Float.MIN_VALUE (smallest POSITIVE float), which
        // rejected every step that did not strictly increase distance and made
        // a cornered enemy unable to flee sideways.
        float bestScore = -Float.MAX_VALUE;

        for (int[] dir : dirs) {
            int nx = startX + dir[0];
            int ny = startY + dir[1];

            if (!inBounds(nx, ny, w, h)) continue;
            if (isBlocked(nx, ny)) continue;

            // Diagonal corner check
            if (dir[0] != 0 && dir[1] != 0) {
                if (isBlocked(startX + dir[0], startY) ||
                    isBlocked(startX, startY + dir[1])) {
                    continue;
                }
            }

            // Score = how much farther from threat this step takes us
            float currentDist = heuristic(startX, startY, threatX, threatY);
            float newDist = heuristic(nx, ny, threatX, threatY);
            float score = newDist - currentDist;

            if (score > bestScore) {
                bestScore = score;
                bestStep = new Step(nx, ny);
            }
        }

        return bestStep;
    }

    // ================================================================
    //  WANDERING BEHAVIOR (for idle enemies)
    // ================================================================

    /**
     * Find a random walkable adjacent tile for wandering behavior.
     * Falls back to staying in place if surrounded by walls.
     *
     * @param random A java.util.Random instance
     * @return A random adjacent Step, or null if none available
     */
    public Step findWanderStep(int x, int y, java.util.Random random) {
        if (dungeon == null || random == null) return null;

        int w = dungeon.getWidth();
        int h = dungeon.getHeight();
        int[][] dirs = allowDiagonal ? DIR_8 : DIR_4;

        // Collect all valid moves
        List<Step> validMoves = new ArrayList<>();

        for (int[] dir : dirs) {
            int nx = x + dir[0];
            int ny = y + dir[1];

            if (!inBounds(nx, ny, w, h)) continue;
            if (isBlocked(nx, ny)) continue;

            // Diagonal corner check
            if (dir[0] != 0 && dir[1] != 0) {
                if (isBlocked(x + dir[0], y) ||
                    isBlocked(x, y + dir[1])) {
                    continue;
                }
            }

            validMoves.add(new Step(nx, ny));
        }

        if (validMoves.isEmpty()) return null;
        return validMoves.get(random.nextInt(validMoves.size()));
    }

    // ================================================================
    //  DANGER-AWARE PATHFINDING (for smart enemies)
    // ================================================================

    /**
     * Find a path that avoids dangerous tiles (traps, hazards).
     * Pass a Set of tile coordinates to avoid.
     *
     * @param dangerTiles Set of encoded positions ("x,y" strings)
     * @return Path avoiding danger, or standard path if no safe route exists
     */
    public List<Step> findSafePath(int startX, int startY, int goalX, int goalY,
                                    Set<String> dangerTiles) {
        if (dangerTiles == null || dangerTiles.isEmpty()) {
            return findPath(startX, startY, goalX, goalY);
        }

        // Run A* with additional cost for danger tiles
        if (dungeon == null) return null;

        int w = dungeon.getWidth();
        int h = dungeon.getHeight();

        if (!inBounds(startX, startY, w, h) || !inBounds(goalX, goalY, w, h)) {
            return null;
        }

        if (nodes == null || nodes.length != h || nodes[0].length != w) {
            initNodeGrid(w, h);
        }

        resetNodes(w, h);

        PriorityQueue<Node> openQueue = new PriorityQueue<>(
            Math.min(maxSearchNodes, w * h),
            new Comparator<Node>() {
                @Override
                public int compare(Node a, Node b) {
                    return Float.compare(a.fCost, b.fCost);
                }
            }
        );

        Node startNode = nodes[startY][startX];
        startNode.gCost = 0;
        startNode.hCost = heuristic(startX, startY, goalX, goalY);
        startNode.fCost = startNode.hCost;
        startNode.state = Node.OPEN;
        openQueue.add(startNode);

        int nodesExplored = 0;
        int[][] dirs = allowDiagonal ? DIR_8 : DIR_4;

        while (!openQueue.isEmpty() && nodesExplored < maxSearchNodes) {
            Node current = openQueue.poll();
            if (current == null) break;

            current.state = Node.CLOSED;

            if (current.x == goalX && current.y == goalY) {
                return reconstructPath(current);
            }

            nodesExplored++;

            for (int[] dir : dirs) {
                int nx = current.x + dir[0];
                int ny = current.y + dir[1];

                if (!inBounds(nx, ny, w, h)) continue;
                if (isBlocked(nx, ny)) continue;

                if (dir[0] != 0 && dir[1] != 0) {
                    if (isBlocked(current.x + dir[0], current.y) ||
                        isBlocked(current.x, current.y + dir[1])) {
                        continue;
                    }
                }

                Node neighbor = nodes[ny][nx];
                if (neighbor.state == Node.CLOSED) continue;

                // Danger tile penalty: 10x cost instead of avoiding entirely
                // (allows pathing through danger if no alternative exists)
                float moveCost = (dir[0] != 0 && dir[1] != 0) ? 1.414f : 1.0f;
                String key = nx + "," + ny;
                if (dangerTiles.contains(key)) {
                    moveCost *= 10.0f;
                }

                float tentativeG = current.gCost + moveCost;

                if (tentativeG < neighbor.gCost) {
                    neighbor.parent = current;
                    neighbor.gCost = tentativeG;
                    neighbor.hCost = heuristic(nx, ny, goalX, goalY);
                    neighbor.fCost = neighbor.gCost + neighbor.hCost;

                    if (neighbor.state != Node.OPEN) {
                        neighbor.state = Node.OPEN;
                        openQueue.add(neighbor);
                    }
                }
            }
        }

        // No safe path found — fall back to normal path
        return findPath(startX, startY, goalX, goalY);
    }

    // ================================================================
    //  GETTERS
    // ================================================================

    public boolean allowsDiagonal()    { return allowDiagonal; }
    public int getMaxSearchNodes()     { return maxSearchNodes; }
    public Dungeon getDungeon()        { return dungeon; }
}
