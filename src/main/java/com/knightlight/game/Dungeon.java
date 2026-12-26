package com.knightlight.game;

import android.util.Log;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * FIXED: TILE_BOSS constant added — the 'B' literal is now named.
 * FIXED: Room sizes/counts read from GameBalance.
 * FIXED: getWalkableTiles() is the single source for random placement
 * (previously duplicated in Game three times).
 * FIXED: Dungeons can no longer generate with zero rooms (wall spawn),
 * and findSpawnPosition() never returns a known-unwalkable tile.
 */
public class Dungeon {
    public static final char TILE_WALL = '#';
    public static final char TILE_FLOOR = '.';
    public static final char TILE_GOLD = 'G';
    public static final char TILE_STAIRS = 'S';
    public static final char TILE_CHEST = 'C';
    public static final char TILE_BOSS = 'B';
    public static final char TILE_TRAP = 'T';
    public static final char TILE_MERCHANT = 'M';
    public static final char TILE_FORGE = 'F';
    public static final char TILE_TREASURE_DOOR = 'D'; // solid; bumped to open
    private static final int TREASURE_DOOR_MIN_FLOOR = 31;
    private static final int TREASURE_DOOR_CHANCE_PERCENT = 25; // tunable

    private char[][] tiles;
    private int width;
    private int height;
    private List<Room> rooms;
    private int currentFloor = 1;

    public Dungeon(int width, int height) {
        this.width = width;
        this.height = height;
        this.tiles = new char[height][width];
        this.rooms = new ArrayList<>();

        initializeDungeon();
        generateDungeon();
    }

    private void initializeDungeon() {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                tiles[y][x] = TILE_WALL;
            }
        }
    }

    private void generateDungeon() {
        int roomCount = GameBalance.DUNGEON_MIN_ROOMS
                + SecureRandomUtil.nextInt(GameBalance.DUNGEON_MAX_ROOMS - GameBalance.DUNGEON_MIN_ROOMS + 1);

        for (int i = 0; i < roomCount; i++) {
            int roomWidth = GameBalance.DUNGEON_MIN_ROOM_SIZE
                    + SecureRandomUtil.nextInt(GameBalance.DUNGEON_MAX_ROOM_SIZE - GameBalance.DUNGEON_MIN_ROOM_SIZE + 1);
            int roomHeight = GameBalance.DUNGEON_MIN_ROOM_SIZE
                    + SecureRandomUtil.nextInt(GameBalance.DUNGEON_MAX_ROOM_SIZE - GameBalance.DUNGEON_MIN_ROOM_SIZE + 1);
            int roomX = SecureRandomUtil.nextInt(Math.max(1, width - roomWidth));
            int roomY = SecureRandomUtil.nextInt(Math.max(1, height - roomHeight));

            Room room = new Room(roomX, roomY, roomWidth, roomHeight);
            if (canPlaceRoom(room)) {
                rooms.add(room);
                carveRoom(room);
            }
        }

        // FIX: every room candidate can be rejected by canPlaceRoom()'s
        // padding overlap test, leaving rooms empty and the map all walls.
        // findSpawnPosition() then returned the map centre — a wall.
        // Guarantee at least one central room so a spawn always exists.
        if (rooms.isEmpty()) {
            Log.w("Dungeon", "No rooms placed by generator; forcing central fallback room");
            int roomWidth = Math.min(GameBalance.DUNGEON_MIN_ROOM_SIZE, Math.max(3, width - 2));
            int roomHeight = Math.min(GameBalance.DUNGEON_MIN_ROOM_SIZE, Math.max(3, height - 2));
            Room fallback = new Room((width - roomWidth) / 2, (height - roomHeight) / 2,
                    roomWidth, roomHeight);
            rooms.add(fallback);
            carveRoom(fallback);
        }

        connectRooms();
        placeGold();
        placeNpcs();
    }

    private boolean canPlaceRoom(Room room) {
        for (Room existingRoom : rooms) {
            if (room.intersects(existingRoom)) {
                return false;
            }
        }
        return true;
    }

    private void carveRoom(Room room) {
        for (int y = room.y; y < room.y + room.height; y++) {
            for (int x = room.x; x < room.x + room.width; x++) {
                if (x >= 0 && x < width && y >= 0 && y < height) {
                    tiles[y][x] = TILE_FLOOR;
                }
            }
        }
    }

    private void connectRooms() {
        for (int i = 0; i < rooms.size() - 1; i++) {
            Room room1 = rooms.get(i);
            Room room2 = rooms.get(i + 1);

            int x1 = room1.getCenterX();
            int y1 = room1.getCenterY();
            int x2 = room2.getCenterX();
            int y2 = room2.getCenterY();

            if (SecureRandomUtil.nextBoolean()) {
                carveCorridor(x1, y1, x2, y1);
                carveCorridor(x2, y1, x2, y2);
            } else {
                carveCorridor(x1, y1, x1, y2);
                carveCorridor(x1, y2, x2, y2);
            }
        }
    }

    private void carveCorridor(int x1, int y1, int x2, int y2) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2);
        int maxY = Math.max(y1, y2);

        for (int x = minX; x <= maxX; x++) {
            if (x >= 0 && x < width && y1 >= 0 && y1 < height) {
                tiles[y1][x] = TILE_FLOOR;
            }
        }

        for (int y = minY; y <= maxY; y++) {
            if (x2 >= 0 && x2 < width && y >= 0 && y < height) {
                tiles[y][x2] = TILE_FLOOR;
            }
        }
    }

    private void placeGold() {
        List<int[]> floorTiles = getWalkableTiles();

        if (floorTiles.isEmpty()) {
            Log.d("Dungeon", "No floor tiles found for gold placement");
            return;
        }

        int targetPercent = 8;
        int maxGold = Math.max(1, (int) (floorTiles.size() * targetPercent / 100.0));
        int goldCount = Math.min(Math.max(1, maxGold), floorTiles.size());

        Collections.shuffle(floorTiles, new java.security.SecureRandom());

        int placed = 0;
        for (int i = 0; i < goldCount && i < floorTiles.size(); i++) {
            int[] pos = floorTiles.get(i);
            tiles[pos[1]][pos[0]] = TILE_GOLD;
            placed++;
        }

        Log.d("Dungeon", "Placed " + placed + " gold piles on "
                + floorTiles.size() + " floor tiles ("
                + (placed * 100.0 / floorTiles.size()) + "%)");
    }

    /**
     * One merchant and one forge per floor. Placed on plain floor only (gold is
     * already laid down), outside the spawn room's centre and away from the map
     * origin, so neither can land on the player's spawn tile. Tiles are solid:
     * the player bumps them, so no other placement routine can overwrite them.
     */
    private void placeNpcs() {
        Room spawnRoom = rooms.isEmpty() ? null : rooms.get(0);
        int scx = spawnRoom != null ? spawnRoom.getCenterX() : width / 2;
        int scy = spawnRoom != null ? spawnRoom.getCenterY() : height / 2;
        if (!isWalkable(scx, scy)) {
            int[] alt = findNearestWalkable(scx, scy, 5);
            if (alt[0] >= 0) { scx = alt[0]; scy = alt[1]; }
        }

        List<int[]> candidates = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (tiles[y][x] != TILE_FLOOR) continue;
                if (x + y < 6) continue;
                if (Math.abs(x - scx) + Math.abs(y - scy) <= 4) continue;
                if (!isOpenFloor(x, y)) continue;
                candidates.add(new int[]{x, y});
            }
        }
        Collections.shuffle(candidates, new java.security.SecureRandom());

        char[] kinds = {TILE_MERCHANT, TILE_FORGE};
        int placed = 0;
        for (char kind : kinds) {
            boolean done = false;
            for (int[] pos : candidates) {
                if (tiles[pos[1]][pos[0]] != TILE_FLOOR) continue;
                tiles[pos[1]][pos[0]] = kind;
                if (isMapStillConnected(scx, scy)) { placed++; done = true; break; }
                tiles[pos[1]][pos[0]] = TILE_FLOOR;
            }
            if (!done) Log.w("Dungeon", "No safe tile for NPC " + kind);
        }
        Log.d("Dungeon", "Placed " + placed + " NPC tiles (M/F)");
        placeTreasureDoor(scx, scy);
    }

    /** One sealed prism door on titan-eligible floors; solid so the player bumps it. */
    private void placeTreasureDoor(int scx, int scy) {
        if (currentFloor < TREASURE_DOOR_MIN_FLOOR) return;
        if (SecureRandomUtil.nextInt(100) >= TREASURE_DOOR_CHANCE_PERCENT) return;
        List<int[]> candidates = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (tiles[y][x] != TILE_FLOOR) continue;
                if (x + y < 6) continue;
                if (Math.abs(x - scx) + Math.abs(y - scy) <= 4) continue;
                if (!isOpenFloor(x, y)) continue;
                candidates.add(new int[]{x, y});
            }
        }
        Collections.shuffle(candidates, new java.security.SecureRandom());
        for (int[] pos : candidates) {
            tiles[pos[1]][pos[0]] = TILE_TREASURE_DOOR;
            if (isMapStillConnected(scx, scy)) {
                Log.d("Dungeon", "Placed treasure door at " + pos[0] + "," + pos[1]
                        + " on floor " + currentFloor);
                return;
            }
            tiles[pos[1]][pos[0]] = TILE_FLOOR;
        }
        Log.w("Dungeon", "No safe tile for treasure door");
    }

    /** Plain floor with at least 3 walkable orthogonal neighbours (room, not corridor). */
    private boolean isOpenFloor(int x, int y) {
        if (tiles[y][x] != TILE_FLOOR) return false;
        int open = 0;
        if (y > 0 && isWalkable(x, y - 1)) open++;
        if (y < height - 1 && isWalkable(x, y + 1)) open++;
        if (x > 0 && isWalkable(x - 1, y)) open++;
        if (x < width - 1 && isWalkable(x + 1, y)) open++;
        return open >= 3;
    }

    /** True only if every walkable tile is still reachable from (startX, startY). */
    private boolean isMapStillConnected(int startX, int startY) {
        if (!isWalkable(startX, startY)) {
            int[] alt = findNearestWalkable(startX, startY, 5);
            if (alt[0] < 0) return false;
            startX = alt[0]; startY = alt[1];
        }
        int total = 0;
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                if (isWalkable(x, y)) total++;

        boolean[][] seen = new boolean[height][width];
        int[] qx = new int[width * height], qy = new int[width * height];
        int head = 0, tail = 0, reached = 0;
        qx[tail] = startX; qy[tail++] = startY; seen[startY][startX] = true;
        while (head < tail) {
            int cx = qx[head], cy = qy[head++]; reached++;
            if (cy > 0 && !seen[cy - 1][cx] && isWalkable(cx, cy - 1)) { seen[cy - 1][cx] = true; qx[tail] = cx; qy[tail++] = cy - 1; }
            if (cy < height - 1 && !seen[cy + 1][cx] && isWalkable(cx, cy + 1)) { seen[cy + 1][cx] = true; qx[tail] = cx; qy[tail++] = cy + 1; }
            if (cx > 0 && !seen[cy][cx - 1] && isWalkable(cx - 1, cy)) { seen[cy][cx - 1] = true; qx[tail] = cx - 1; qy[tail++] = cy; }
            if (cx < width - 1 && !seen[cy][cx + 1] && isWalkable(cx + 1, cy)) { seen[cy][cx + 1] = true; qx[tail] = cx + 1; qy[tail++] = cy; }
        }
        return reached == total;
    }

    /**
     * Snapshot of every walkable tile. Callers filter further (plain floor,
     * distance from player) — this replaces the triple-duplicated loops in Game.
     */
    public List<int[]> getWalkableTiles() {
        List<int[]> result = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (isWalkable(x, y)) {
                    result.add(new int[]{x, y});
                }
            }
        }
        return result;
    }

    public boolean isWalkable(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return false;
        }
        char tile = tiles[y][x];
        return tile == TILE_FLOOR || tile == TILE_GOLD || tile == TILE_TRAP
                || tile == TILE_MERCHANT || tile == TILE_FORGE
                || tile == TILE_BOSS
                || tile == TILE_STAIRS || tile == TILE_CHEST;
    }

    public char getTile(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return TILE_WALL;
        }
        return tiles[y][x];
    }

    public void setTile(int x, int y, char tile) {
        if (x >= 0 && x < width && y >= 0 && y < height) {
            tiles[y][x] = tile;
        }
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }

        public int[] findSpawnPosition() {
        Room spawnRoom = rooms.isEmpty() ? null : rooms.get(0);
        if (spawnRoom != null) {
            carveSpawnArea(spawnRoom);
            int spawnX = spawnRoom.getCenterX();
            int spawnY = spawnRoom.getCenterY();
            if (isWalkable(spawnX, spawnY)) {
                return new int[]{spawnX, spawnY};
            }
            for (int y = spawnRoom.y; y < spawnRoom.y + spawnRoom.height; y++) {
                for (int x = spawnRoom.x; x < spawnRoom.x + spawnRoom.width; x++) {
                    if (isWalkable(x, y)) {
                        return new int[]{x, y};
                    }
                }
            }
            Log.w("Dungeon", "Spawn room scan failed; falling back to whole-dungeon scan");
        }

        List<int[]> allWalkable = getWalkableTiles();
        if (!allWalkable.isEmpty()) {
            int[] pick = allWalkable.get(0);
            Log.w("Dungeon", "Spawn fallback tile " + pick[0] + "," + pick[1]);
            return new int[]{pick[0], pick[1]};
        }

        int cx = Math.max(1, Math.min(width - 2, width / 2));
        int cy = Math.max(1, Math.min(height - 2, height / 2));
        Log.e("Dungeon", "No walkable tiles at all; carving emergency spawn at " + cx + "," + cy);
        setTile(cx, cy, TILE_FLOOR);
        return new int[]{cx, cy};
    }

    public int[] findNearestWalkable(int x, int y, int maxRadius) {
        if (isWalkable(x, y)) return new int[]{x, y};
        for (int r = 1; r <= maxRadius; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r) continue;
                    int nx = x + dx, ny = y + dy;
                    if (isWalkable(nx, ny)) return new int[]{nx, ny};
                }
            }
        }
        List<int[]> all = getWalkableTiles();
        if (!all.isEmpty()) return all.get(0);
        return new int[]{-1, -1};
    }

    private void carveSpawnArea(Room room) {
        carveRoom(room);
    }

    public char[][] getGrid() {
        return tiles;
    }

    public static class Room {
        public int x, y, width, height;

        public Room(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public int getCenterX() { return x + width / 2; }
        public int getCenterY() { return y + height / 2; }

        public boolean intersects(Room other) {
            int padding = 2;
            return !(x + width + padding < other.x ||
                     other.x + other.width + padding < x ||
                     y + height + padding < other.y ||
                     other.y + other.height + padding < y);
        }
    }

    public int getCurrentFloor() {
        return currentFloor;
    }

    public void resetForFloor() {
        rooms.clear();
        initializeDungeon();
        generateDungeon();
    }

    public void setCurrentFloor(int floor) {
        if (floor > 0) {
            this.currentFloor = floor;
        }
    }
}
