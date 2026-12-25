package com.knightlight.game;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

/**
 * Breadth-first (shortest-path-first) auto-explorer.
 *
 * From the player's tile it walks the 4-connected grid through tiles the fog
 * of war has already marked explored and returns the first step toward the
 * nearest walkable tile still unexplored (the frontier). BFS discovery order
 * guarantees a shortest path in tile count.
 *
 * Pure query: never mutates the dungeon or the player. Callers re-run it
 * after every step, so grid changes are picked up automatically.
 */
public final class AutoExplorer {

    private AutoExplorer() { }

    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    public static int[] nextStep(Dungeon dungeon, boolean[][] explored,
                                 int startX, int startY) {
        if (dungeon == null || explored == null) return null;
        int w = dungeon.getWidth();
        int h = dungeon.getHeight();
        if (startX < 0 || startY < 0 || startX >= w || startY >= h) return null;
        if (explored.length != h || explored[0] == null) return null;
        if (explored[0].length != w) return null;

        int[] parent = new int[w * h];
        Arrays.fill(parent, -1);
        boolean[] seen = new boolean[w * h];
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        int start = startY * w + startX;
        parent[start] = start;
        seen[start] = true;
        queue.add(start);

        while (!queue.isEmpty()) {
            int cur = queue.poll();
            int cx = cur % w;
            int cy = cur / w;

            for (int d = 0; d < 4; d++) {
                int nx = cx + DX[d];
                int ny = cy + DY[d];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                if (!dungeon.isWalkable(nx, ny)) continue;
                if (dungeon.getTile(nx, ny) == Dungeon.TILE_TRAP) continue;

                if (!explored[ny][nx]) {
                    if (cur == start) return new int[]{DX[d], DY[d]};
                    int node = cur;
                    while (parent[node] != start && parent[node] != node
                            && parent[node] != -1) {
                        node = parent[node];
                    }
                    return new int[]{(node % w) - startX, (node / w) - startY};
                }

                int idx = ny * w + nx;
                if (seen[idx]) continue;
                seen[idx] = true;
                parent[idx] = cur;
                queue.add(idx);
            }
        }
        return null;
    }

    /**
     * Shortest-path first step toward the nearest walkable target tile.
     * BFS discovery order guarantees the fewest tile steps of any reachable target.
     * @return {dx,dy}, or null if no target is reachable.
     */
    public static int[] nextStepToward(Dungeon dungeon, int startX, int startY,
                                       List<int[]> targets) {
        if (dungeon == null || targets == null || targets.isEmpty()) return null;
        int w = dungeon.getWidth(), h = dungeon.getHeight();
        if (startX < 0 || startY < 0 || startX >= w || startY >= h) return null;

        boolean[] target = new boolean[w * h];
        int remaining = 0;
        for (int[] t : targets) {
            if (t == null || t.length < 2) continue;
            int tx = t[0], ty = t[1];
            if (tx < 0 || ty < 0 || tx >= w || ty >= h) continue;
            if (!dungeon.isWalkable(tx, ty) || dungeon.getTile(tx, ty) == Dungeon.TILE_TRAP) continue;
            int ti = ty * w + tx;
            if (ti == startY * w + startX) continue;
            if (!target[ti]) { target[ti] = true; remaining++; }
        }
        if (remaining == 0) return null;

        int[] parent = new int[w * h];
        Arrays.fill(parent, -1);
        boolean[] seen = new boolean[w * h];
        ArrayDeque<Integer> queue = new ArrayDeque<>();

        int start = startY * w + startX;
        parent[start] = start; seen[start] = true; queue.add(start);

        while (!queue.isEmpty()) {
            int cur = queue.poll();
            int cx = cur % w, cy = cur / w;
            for (int d = 0; d < 4; d++) {
                int nx = cx + DX[d], ny = cy + DY[d];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                if (!dungeon.isWalkable(nx, ny)) continue;
                if (dungeon.getTile(nx, ny) == Dungeon.TILE_TRAP) continue;
                int idx = ny * w + nx;
                if (target[idx]) {
                    if (cur == start) return new int[]{DX[d], DY[d]};
                    int node = cur;
                    while (parent[node] != start && parent[node] != node && parent[node] != -1)
                        node = parent[node];
                    return new int[]{(node % w) - startX, (node / w) - startY};
                }
                if (seen[idx]) continue;
                seen[idx] = true; parent[idx] = cur; queue.add(idx);
            }
        }
        return null;
    }
}
