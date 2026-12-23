package com.knightlight.game;

import android.util.Log;
import java.util.ArrayList;
import java.util.List;

public class Game {
    public enum GameState { PLAYING, WON, LOST }

    private Player player;
    private Dungeon dungeon;
    private DungeonManager dungeonManager;
    private List<Enemy> enemies;
    private GameState state;
    private int turnCount;
    private Enemy encounteredEnemy;
    private int stairsX = -1, stairsY = -1;
    private String lastPickupMessage = null;

    public Game() {
        this.dungeon = new Dungeon(50, 50);
        this.dungeonManager = DungeonManager.builder().maxFloor(99).build();

        int[] spawnPos = dungeon.findSpawnPosition();
        this.player = new Player(spawnPos[0], spawnPos[1]);
        this.enemies = new ArrayList<>();
        this.state = GameState.PLAYING;
        this.turnCount = 0;
        this.encounteredEnemy = null;
        this.stairsX = -1;
        this.stairsY = -1;

        generateInitialEnemies();
        generateStairs();

        if (player != null) {
            player.recalculateStatsFromEquipment();
            Log.d("Game", "Initial stat recalculation complete: ATK=" + player.getAttack()
                    + " DEF=" + player.getArmor() + " HP=" + player.getMaxHealth());
        }
    }

    private void generateInitialEnemies() {
        int enemiesSpawned = 0;
        int maxAttempts = 100;
        int attempts = 0;

        DungeonLevel startingLevel = dungeonManager.getCurrentLevel();
        int enemyCount = startingLevel.getScaledEnemyCount();

        while (enemiesSpawned < enemyCount && attempts < maxAttempts) {
            int x = SecureRandomUtil.nextInt(dungeon.getWidth());
            int y = SecureRandomUtil.nextInt(dungeon.getHeight());

            if (dungeon.isWalkable(x, y) && !(x == player.getX() && y == player.getY())) {
                EnemyType type = EnemyType.getRandomRegularMonster();
                Enemy enemy = new Enemy(x, y, dungeon, type, null);

                int scaledInitHP = (int)(type.getBaseHealth() * startingLevel.getEnemyDifficultyScaling());
                enemy.maxHealth = scaledInitHP;
                enemy.setCurrentHealth(scaledInitHP);
                enemy.setAttack((int)(type.getBaseAttack() * startingLevel.getEnemyDifficultyScaling()));

                enemies.add(enemy);
                enemiesSpawned++;
                Log.d("Game", "Spawned " + type.getEmoji() + " " + type.name() + " at (" + x + "," + y + ")");
            }
            attempts++;
        }
        Log.d("Game", "Generated " + enemiesSpawned + " initial enemies on floor " + dungeonManager.getCurrentFloor());

        spawnChests();
    }

    private void spawnChests() {
        if (dungeon == null || player == null) return;

        int chestCount = 1 + SecureRandomUtil.nextInt(3);
        int placed = 0;

        for (int i = 0; i < chestCount; i++) {
            int attempts = 0;
            while (attempts < 50) {
                int cx = SecureRandomUtil.nextInt(dungeon.getWidth());
                int cy = SecureRandomUtil.nextInt(dungeon.getHeight());

                if (dungeon.isWalkable(cx, cy) && !(cx == player.getX() && cy == player.getY())) {
                    boolean occupied = false;
                    for (Enemy e : enemies) {
                        if (e != null && e.getX() == cx && e.getY() == cy) { occupied = true; break; }
                    }
                    char existing = dungeon.getTile(cx, cy);
                    if (existing == Dungeon.TILE_CHEST || existing == Dungeon.TILE_STAIRS
                            || existing == Dungeon.TILE_BOSS) {
                        occupied = true;
                    }

                    if (!occupied) {
                        dungeon.setTile(cx, cy, Dungeon.TILE_CHEST);
                        placed++;
                        Log.d("Game", "📦 Chest placed at (" + cx + "," + cy + ")");
                        break;
                    }
                }
                attempts++;
            }
        }
        Log.d("Game", "Placed " + placed + " chests on this floor");
    }

    private void generateStairs() {
        if (dungeon == null || player == null) return;

        int minDistance = 10;
        List<int[]> validTiles = collectTilesAtDistance(minDistance, true);

        if (validTiles.isEmpty()) {
            Log.w("Game", "⚠ No tiles at distance " + minDistance + ", relaxing to 5...");
            validTiles = collectTilesAtDistance(5, true);
        }
        if (validTiles.isEmpty()) {
            Log.w("Game", "⚠ Relaxing to ANY floor tile...");
            validTiles = collectTilesAtDistance(0, true);
        }

        if (!validTiles.isEmpty()) {
            int[] pos = validTiles.get(SecureRandomUtil.nextInt(validTiles.size()));
            stairsX = pos[0];
            stairsY = pos[1];
            dungeon.setTile(stairsX, stairsY, Dungeon.TILE_STAIRS);
            Log.d("Game", "🚪 Stairs generated at (" + stairsX + "," + stairsY + ")");
        } else {
            Log.e("Game", "❌ FAILED: No valid stairs location found anywhere!");
        }
    }

    private List<int[]> collectTilesAtDistance(int minDistance, boolean excludePlayerTile) {
        List<int[]> result = new ArrayList<>();
        for (int y = 0; y < dungeon.getHeight(); y++) {
            for (int x = 0; x < dungeon.getWidth(); x++) {
                if (!dungeon.isWalkable(x, y)) continue;
                if (excludePlayerTile && x == player.getX() && y == player.getY()) continue;
                int dist = Math.abs(x - player.getX()) + Math.abs(y - player.getY());
                if (dist >= minDistance) result.add(new int[]{x, y});
            }
        }
        return result;
    }

    private void generateEnemiesForNewFloor() {
        if (dungeonManager == null || dungeon == null) return;

        DungeonLevel level = dungeonManager.getCurrentLevel();
        int enemyCount = level.getScaledEnemyCount();

        enemies.clear();

        int attempts = 0;
        int maxAttempts = enemyCount * 10;
        while (enemies.size() < enemyCount && attempts < maxAttempts) {
            int x = SecureRandomUtil.nextInt(dungeon.getWidth());
            int y = SecureRandomUtil.nextInt(dungeon.getHeight());

            if (dungeon.isWalkable(x, y) && !(x == player.getX() && y == player.getY())) {
                EnemyType type = EnemyType.getRandomRegularMonster(level.getFloorNumber());
                Enemy enemy = new Enemy(x, y, dungeon, type, null);

                enemy.maxHealth = level.getScaledEnemyHP();
                enemy.setCurrentHealth(level.getScaledEnemyHP());
                enemy.setAttack(level.getScaledEnemyAttack());
                enemy.setArmor(level.getScaledEnemyDefense());

                enemies.add(enemy);
            }
            attempts++;
        }

        Log.d("Game", "Generated " + enemies.size() + " enemies for floor " + level.getFloorNumber());

        spawnChests();
    }

    public String consumePickupMessage() {
        String msg = lastPickupMessage;
        lastPickupMessage = null;
        return msg;
    }

    public Player getPlayer() { return player; }
        public void setPlayer(Player player) {
        if (player != null) {
            this.player = player;
            ensurePlayerOnWalkableTile();
            Log.d("Game", "Player replaced: Lvl " + player.getLevel()
                    + " HP " + player.getCurrentHealth() + "/" + player.getMaxHealth());
        }
    }

    public void ensurePlayerOnWalkableTile() {
        if (player == null || dungeon == null) return;
        if (dungeon.isWalkable(player.getX(), player.getY())) return;
        int[] safe = dungeon.findNearestWalkable(player.getX(), player.getY(), 10);
        if (safe[0] < 0) {
            safe = dungeon.findSpawnPosition();
        }
        Log.w("Game", "Player was at unwalkable (" + player.getX() + "," + player.getY()
                + ") - relocating to (" + safe[0] + "," + safe[1] + ")");
        player.setX(safe[0]);
        player.setY(safe[1]);
    }
    public Dungeon getDungeon() { return dungeon; }
    public DungeonManager getDungeonManager() { return dungeonManager; }
    public int getStairsX() { return stairsX; }
    public int getStairsY() { return stairsY; }

    public List<Enemy> getEnemies() {
        List<Enemy> living = new ArrayList<>();
        if (enemies != null) {
            for (Enemy e : enemies) {
                if (e != null && !e.isDead()) {
                    living.add(e);
                }
            }
        }
        return living;
    }

    public void addEnemy(Enemy enemy) {
        if (enemy != null && enemies != null) {
            enemies.add(enemy);
            Log.d("Game", "Added enemy: " + enemy.getName());
        }
    }

    public GameState getState() { return state; }
    public int getTurnCount() { return turnCount; }

    public Enemy getAndClearEncounteredEnemy() {
        Enemy temp = encounteredEnemy;
        encounteredEnemy = null;
        return temp;
    }

    public boolean isPlaying() { return state == GameState.PLAYING; }

    /** Called when the player dies in battle; drawGameOverOverlay keys off state != PLAYING. */
    public void markDefeated() {
        if (state == GameState.PLAYING) {
            state = GameState.LOST;
        }
    }

    // ===== RESTORE HOOKS =====

    /**
     * Restores an exact floor snapshot: floor number, full tile map (incl. stairs),
     * and stairs coordinates. Called from MainActivity after loading the autosave.
     */
        public void restoreFloorState(int floor, char[][] map, int sx, int sy) {
        if (dungeonManager != null) {
            dungeonManager.setCurrentFloor(Math.max(1, floor));
        }
        dungeon.setCurrentFloor(Math.max(1, floor));

        if (map != null) {
            char[][] grid = dungeon.getGrid();
            int h = Math.min(map.length, grid.length);
            for (int y = 0; y < h; y++) {
                if (map[y] == null) continue;
                int w = Math.min(map[y].length, grid[y].length);
                for (int x = 0; x < w; x++) {
                    grid[y][x] = map[y][x];
                }
            }
            Log.d("Game", "Restored dungeon map for floor " + floor);
        }

        this.stairsX = sx;
        this.stairsY = sy;
        ensurePlayerOnWalkableTile();
        Log.d("Game", "Restored floor " + floor + " with stairs at (" + sx + "," + sy + ")");
    }

    /**
     * Restores the living-enemy list from a save. Absent enemies == defeated.
     */
            /**
             * Safety net after a restore: if the stairs tile is missing, regenerate it.
             */
            public void ensureStairs() {
                if (dungeon == null) return;
                boolean valid = stairsX >= 0 && stairsY >= 0
                        && dungeon.getTile(stairsX, stairsY) == Dungeon.TILE_STAIRS;
                if (!valid) {
                    Log.w("Game", "Stairs missing after restore - regenerating");
                    stairsX = -1;
                    stairsY = -1;
                    generateStairs();
                }
            }

        public void restoreEnemies(List<Enemy> savedEnemies) {
        if (enemies == null) return;
        enemies.clear();
        if (savedEnemies == null) return;
        for (Enemy e : savedEnemies) {
            if (e != null && !e.isDead()) {
                e.setDungeon(this.dungeon);
                if (dungeon != null && !dungeon.isWalkable(e.getX(), e.getY())) {
                    int badX = e.getX();
                    int badY = e.getY();
                    int[] safe = dungeon.findNearestWalkable(badX, badY, 10);
                    if (safe[0] >= 0) {
                        e.setX(safe[0]);
                        e.setY(safe[1]);
                        Log.w("Game", "Restored enemy " + e.getName() + " was at unwalkable ("
                                + badX + "," + badY + ") - relocated to ("
                                + safe[0] + "," + safe[1] + ")");
                    } else {
                        Log.w("Game", "Restored enemy " + e.getName() + " at unwalkable ("
                                + badX + "," + badY + ") - no walkable tile available");
                    }
                }
                enemies.add(e);
            }
        }
        Log.d("Game", "Restored " + enemies.size() + " living enemies from save");
    }

    public boolean removeEnemyById(String enemyId) {
        if (enemyId == null || enemies == null) return false;
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            if (e != null && enemyId.equals(e.getId())) {
                enemies.remove(i);
                Log.d("Game", "Removed defeated enemy " + enemyId + " from active list");
                return true;
            }
        }
        return false;
    }

    public boolean playerMove(int dx, int dy) {
        if (player == null || dungeon == null || !isPlaying()) return false;

        int newX = player.getX() + dx;
        int newY = player.getY() + dy;

        if (newX < 0 || newX >= dungeon.getWidth() || newY < 0 || newY >= dungeon.getHeight()) {
            return false;
        }

        if (!dungeon.isWalkable(newX, newY)) {
            return false;
        }

        for (Enemy e : enemies) {
            if (e != null && !e.isDead() && e.getX() == newX && e.getY() == newY) {
                encounteredEnemy = e;
                return true;  // signal encounter so GameView fires battle
            }
        }

        char currentTile = dungeon.getTile(newX, newY);
        if (currentTile == Dungeon.TILE_GOLD) {
            int goldAmount = 5 + SecureRandomUtil.nextInt(16);
            player.addGold(goldAmount);
            lastPickupMessage = "🪙 Picked up " + goldAmount + " gold!";
            dungeon.setTile(newX, newY, Dungeon.TILE_FLOOR);
        } else if (currentTile == Dungeon.TILE_CHEST) {
            // FIXED (merge): chest clear no longer loses its loot. Roll a drop,
            // auto-equip/backpack it, and queue to pending loot if the bag is full.
            dungeon.setTile(newX, newY, Dungeon.TILE_FLOOR);
            lastPickupMessage = "📦 Opened chest!";
            try {
                int chestFloor = (dungeonManager != null)
                        ? dungeonManager.getCurrentFloor()
                        : Math.max(1, dungeon.getCurrentFloor());
                Equipment loot = LootTable.getInstance().generateLoot(chestFloor, 0.5);
                if (loot != null) {
                    InventorySystem inv = player.getInventory();
                    if (inv != null && inv.addEquipmentWithAutoEquip(loot)) {
                        lastPickupMessage = "📦 Opened chest! Found " + loot.getName()
                                + " (" + loot.getRarity() + ")";
                        player.recalculateStatsFromEquipment();
                    } else {
                        player.addPendingLoot(loot);
                        lastPickupMessage = "📦 Opened chest! " + loot.getName()
                                + " queued (backpack full)";
                    }
                }
            } catch (Exception ex) {
                Log.e("Game", "Chest loot generation failed: " + ex.getMessage(), ex);
            }
        }

        player.setX(newX);
        player.setY(newY);
        turnCount++;

        return true;
    }

        public boolean descendStairs() {
        if (player == null || dungeon == null) return false;

        if (player.getX() != stairsX || player.getY() != stairsY) {
            return false;
        }

        DungeonManager mgr = getDungeonManager();
        if (mgr == null) return false;

        int currentFloor = mgr.getCurrentFloor();
        if (currentFloor >= 99) {
            state = GameState.WON;
            return true;
        }

        if (!mgr.progressFloor()) {
            Log.e("Game", "Failed to advance floor");
            return false;
        }

        dungeon.resetForFloor();
        dungeon.setCurrentFloor(mgr.getCurrentFloor());

        int[] newSpawn = dungeon.findSpawnPosition();
        player.setX(newSpawn[0]);
        player.setY(newSpawn[1]);
        Log.d("Game", "Placed player at new-floor spawn (" + newSpawn[0] + "," + newSpawn[1] + ")");

        stairsX = -1;
        stairsY = -1;

        generateEnemiesForNewFloor();
        generateStairs();

        encounteredEnemy = null;

        Log.d("Game", "Descended to floor " + mgr.getCurrentFloor());
        return true;
    }
}
