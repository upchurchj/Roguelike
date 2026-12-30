// KL-TITAN-FIX
// KL-STAIRS-FIX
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
    private String pendingAnnouncement = null;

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

    private boolean isEnemyAt(int x, int y) {
        if (enemies == null) return false;
        for (Enemy e : enemies) {
            if (e != null && !e.isDead() && e.getX() == x && e.getY() == y) return true;
        }
        return false;
    }

    private int[] findFreeTileNear(int x, int y, int maxRadius) {
        if (dungeon == null) return null;
        for (int r = 0; r <= maxRadius; r++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != r) continue;
                    int nx = x + dx, ny = y + dy;
                    if (!dungeon.isWalkable(nx, ny)) continue;
                    if (player != null && nx == player.getX() && ny == player.getY()) continue;
                    if (isEnemyAt(nx, ny)) continue;
                    return new int[]{nx, ny};
                }
            }
        }
        return null;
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

            if (dungeon.isWalkable(x, y) && dungeon.getTile(x, y) == Dungeon.TILE_FLOOR
                    && !(x == player.getX() && y == player.getY()) && !isEnemyAt(x, y)) {
                EnemyType type = EnemyType.getRandomRegularMonster();
                Enemy enemy = new Enemy(x, y, dungeon, type, null);

                int scaledInitHP = (int)(type.getBaseHealth() * startingLevel.getEnemyDifficultyScaling());
                enemy.maxHealth = scaledInitHP;
                enemy.setCurrentHealth(scaledInitHP);
                enemy.setAttack((int)(type.getBaseAttack() * startingLevel.getEnemyDifficultyScaling()));

                enemy.setEnemyList(enemies);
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
                            || existing == Dungeon.TILE_BOSS
                            || existing == Dungeon.TILE_MERCHANT || existing == Dungeon.TILE_FORGE
                            || existing == Dungeon.TILE_TREASURE_DOOR) {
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
                // Stairs only on bare floor: never on a special tile, never under a mob.
                if (dungeon.getTile(x, y) != Dungeon.TILE_FLOOR) continue;
                if (isEnemyAt(x, y)) continue;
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

            if (dungeon.isWalkable(x, y) && dungeon.getTile(x, y) == Dungeon.TILE_FLOOR
                    && !(x == player.getX() && y == player.getY()) && !isEnemyAt(x, y)) {
                EnemyType type = EnemyType.getRandomRegularMonster(level.getFloorNumber());
                Enemy enemy = new Enemy(x, y, dungeon, type, null);

                enemy.maxHealth = level.getScaledEnemyHP();
                enemy.setCurrentHealth(level.getScaledEnemyHP());
                enemy.setAttack(level.getScaledEnemyAttack());
                enemy.setArmor(level.getScaledEnemyDefense());

                enemy.setEnemyList(enemies);
                enemies.add(enemy);
            }
            attempts++;
        }

        int floorNo = level.getFloorNumber();
        boolean milestone = isMilestoneFloor(floorNo);
        boolean titanOk = player != null && EnemyType.titanEligible(floorNo, player.getLevel());

        if (milestone && titanOk) {
            float esc = titanEscalation();
            EnemyType titanType = EnemyType.getRandomTitan();
            Enemy gTitan = spawnScaledSpecial(level, titanType, esc, "MILESTONE TITAN");
            if (gTitan != null) {
                Log.d("Game", "MILESTONE TITAN " + titanType.name() + " x" + esc
                        + " (defeats=" + titanDefeats + ")");
            }
        } else if (titanOk
                && SecureRandomUtil.nextInt(100) < EnemyType.TITAN_SPAWN_CHANCE_PERCENT) {
            spawnScaledSpecial(level, EnemyType.getRandomTitan(), 1f, "TITAN");
        }

        boolean unicornOk = player != null
                && EnemyType.unicornEligible(floorNo, player.getLevel());
        if (milestone && unicornOk) {
            spawnScaledSpecial(level, EnemyType.UNICORN, 1f, "MILESTONE UNICORN");
        } else if (unicornOk
                && SecureRandomUtil.nextInt(100) < EnemyType.UNICORN_SPAWN_CHANCE_PERCENT) {
            spawnScaledSpecial(level, EnemyType.UNICORN, 1f, "UNICORN");
        }
        Log.d("Game", "Generated " + enemies.size() + " enemies for floor " + level.getFloorNumber());

        spawnChests();
    }

    /** Floor 40 and every tenth floor after it: guaranteed titan + unicorn. */
    static boolean isMilestoneFloor(int floor) {
        return floor >= 40 && floor % 10 == 0;
    }

    /** +15% per titan defeated this run, capped at 2.0x. */
    private float titanEscalation() {
        return Math.min(2.0f, 1f + 0.15f * Math.min(7, Math.max(0, titanDefeats)));
    }

    /**
     * Places a special enemy on a bare floor tile (never stairs/special tiles, never the
     * player), scaled from its own base stats x floor scaling x powerMult.
     */
    private Enemy spawnScaledSpecial(DungeonLevel level, EnemyType type, float powerMult, String label) {
        if (dungeon == null || level == null || type == null) return null;
        int fx = -1, fy = -1;
        for (int a = 0; a < 400 && fx < 0; a++) {
            int cx = SecureRandomUtil.nextInt(dungeon.getWidth());
            int cy = SecureRandomUtil.nextInt(dungeon.getHeight());
            if (dungeon.getTile(cx, cy) != Dungeon.TILE_FLOOR) continue;
            if (player != null && cx == player.getX() && cy == player.getY()) continue;
            if (isEnemyAt(cx, cy)) continue;
            fx = cx; fy = cy;
        }
        if (fx < 0) {
            Log.w("Game", label + " NOT PLACED: no free floor tile");
            return null;
        }
        float scale = Math.max(0.1f, level.getEnemyDifficultyScaling()) * powerMult;
        float hpMult = type.isTitan() ? 1.5f : type.isTreasure() ? 2.0f : 1.0f;
        float atkMult = type.isTreasure() ? 1.5f : 1.0f;
        Enemy e = new Enemy(fx, fy, dungeon, type, null);
        e.maxHealth = Math.max(1, Math.max(Math.round(type.getBaseHealth() * scale),
                Math.round(level.getScaledEnemyHP() * hpMult)));
        e.setCurrentHealth(e.maxHealth);
        e.setAttack(Math.max(1, Math.max(Math.round(type.getBaseAttack() * scale),
                Math.round(level.getScaledEnemyAttack() * atkMult))));
        e.setArmor(Math.max(0, Math.round(type.getBaseArmor() * scale)));
        e.setEnemyList(enemies);
        enemies.add(e);
        Log.d("Game", label + " " + type.name() + " spawned at (" + fx + "," + fy + ") HP " + e.maxHealth);
        if (type.isTitan() || type == EnemyType.UNICORN) {
            String note = "\u26A0\uFE0F " + label + " on this floor!";
            pendingAnnouncement = (pendingAnnouncement == null || pendingAnnouncement.isEmpty())
                    ? note : pendingAnnouncement + "  \u2022  " + note;
        }
        return e;
    }

        /** Sets the one-shot HUD message shown by GameView (shard/key pickups). */
    public void setPickupMessage(String msg) { this.lastPickupMessage = msg; }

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
            enemy.setEnemyList(enemies);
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

    /** One-shot floor announcement set when a titan/unicorn spawns; null when none. */
    public String consumeFloorAnnouncement() {
        String m = pendingAnnouncement;
        pendingAnnouncement = null;
        return m;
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

    /**
     * Restores the living-enemy list from a save. Absent enemies == defeated.
     */
    public void restoreEnemies(List<Enemy> savedEnemies) {
        if (enemies == null) return;
        enemies.clear();
        if (savedEnemies == null) return;
        for (Enemy e : savedEnemies) {
            if (e == null || e.isDead()) continue;
            e.setDungeon(this.dungeon);
            if (dungeon != null && (!dungeon.isWalkable(e.getX(), e.getY())
                    || isEnemyAt(e.getX(), e.getY()))) {
                int badX = e.getX();
                int badY = e.getY();
                int[] safe = findFreeTileNear(badX, badY, 10);
                if (safe != null) {
                    e.setX(safe[0]);
                    e.setY(safe[1]);
                    Log.w("Game", "Restored enemy " + e.getName() + " relocated from ("
                            + badX + "," + badY + ") to (" + safe[0] + "," + safe[1] + ")");
                } else {
                    Log.w("Game", "Restored enemy " + e.getName() + " at ("
                            + badX + "," + badY + ") - no free tile available");
                }
            }
            e.setEnemyList(enemies);
            enemies.add(e);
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

    /** Per-run count of titans killed; drives escalation of the milestone titan. */
    private int titanDefeats = 0;

    public int getTitanDefeats() { return titanDefeats; }
    public void setTitanDefeats(int n) { titanDefeats = Math.max(0, n); }
    public void incrementTitanDefeats() { titanDefeats++; }

    public Enemy findEnemyById(String enemyId) {
        if (enemyId == null || enemies == null) return null;
        for (Enemy e : enemies) {
            if (e != null && enemyId.equals(e.getId())) return e;
        }
        return null;
    }

    // ===== NPC INTERACTION: FORGE / MERCHANT =====

    /** Forge: cost of the next upgrade for an item (scales with its current level). */
    public int forgeCost(Equipment item) {
        if (item == null) return 0;
        return GameBalance.FORGE_BASE_COST
                + item.getUpgradeCount() * GameBalance.FORGE_COST_STEP;
    }

    /** Forge: upgrade one chosen equipped item, capped at FORGE_MAX_UPGRADES. */
    public String upgradeEquipment(Equipment item) {
        if (player == null) return "\u2692 Forge unavailable";
        if (item == null) return "\u2692 Forge: nothing selected";
        int ups = item.getUpgradeCount();
        if (ups >= GameBalance.FORGE_MAX_UPGRADES) {
            return "\u2692 " + item.getName() + " is already at max forge level (+"
                    + ups + "/" + GameBalance.FORGE_MAX_UPGRADES + ")";
        }
        int cost = forgeCost(item);
        if (player.getGoldCollected() < cost) {
            return "\u2692 Forge: " + item.getName() + " to forge +" + (ups + 1)
                    + " costs " + cost + "g (you have " + player.getGoldCollected() + ")";
        }
        player.setGoldCollected(player.getGoldCollected() - cost);
        item.setUpgradeCount(ups + 1);
        player.recalculateStatsFromEquipment();
        return "\u2692 " + item.getName() + " upgraded - forge level "
                + (ups + 1) + "/" + GameBalance.FORGE_MAX_UPGRADES + " (-" + cost + "g)";
    }

    /** Effective stats with forge upgrades folded in (mirrors Player.recalculateStatsFromEquipment). */
    private static int[] effectiveStats(Equipment item) {
        if (item == null) return new int[]{0, 0, 0, 0, 0};
        int ups = item.getUpgradeCount();
        int atk = item.getAttackBonus()
                + (item.getAttackBonus() > 0 ? ups * GameBalance.UPGRADE_ATTACK_PER_LEVEL : 0);
        int def = item.getDefenseBonus()
                + (item.getDefenseBonus() > 0 ? ups * GameBalance.UPGRADE_DEFENSE_PER_LEVEL : 0);
        int hp = item.getHealthBonus()
                + (item.getHealthBonus() > 0 ? ups * GameBalance.UPGRADE_HEALTH_PER_LEVEL : 0);
        return new int[]{atk, def, hp, (int) item.getDodgeChance(), (int) item.getCritChance()};
    }

    private static double effectiveScore(int[] s) {
        return s[0] * InventorySystem.W_ATTACK
                + s[1] * InventorySystem.W_DEFENSE
                + s[2] * InventorySystem.W_HP
                + s[3] * InventorySystem.W_DODGE
                + s[4] * InventorySystem.W_CRIT;
    }

    private static String statDeltaLine(String label, int now, int next, String unit) {
        if (now == 0 && next == 0) return null;
        int d = next - now;
        if (d == 0) return "   " + label + ": " + now + unit + " (same)";
        return "   " + label + ": " + now + unit + " -> " + next + unit
                + " (" + (d > 0 ? "+" : "") + d + unit + ")";
    }

    /** One-word verdict for the merchant list marker. */
    public String merchantVerdict(Equipment offer, Equipment equipped) {
        if (offer == null) return "";
        if (equipped == null) return "NEW";
        double a = effectiveScore(effectiveStats(equipped));
        double b = effectiveScore(effectiveStats(offer));
        if (Math.abs(b - a) < 0.001) return "SAME";
        return b > a ? "BETTER" : "WORSE";
    }

    /** Merchant pre-purchase comparison of an offer vs the item in that slot. */
    public String compareWithEquipped(Equipment offer, Equipment equipped) {
        if (offer == null) return "";
        int[] a = effectiveStats(equipped);
        int[] b = effectiveStats(offer);
        StringBuilder sb = new StringBuilder();
        sb.append(offer.getName());
        if (offer.getRarity() != null) sb.append(" [").append(offer.getRarity().name()).append("]");
        sb.append("\n\n");
        if (equipped == null) {
            sb.append("Slot empty - nothing equipped to compare against.\n");
        } else {
            sb.append("vs equipped: ").append(equipped.getName());
            if (equipped.getRarity() != null) sb.append(" [").append(equipped.getRarity().name()).append("]");
            if (equipped.getUpgradeCount() > 0) sb.append(" (forge ").append(equipped.getUpgradeCount()).append(")");
            sb.append("\n");
        }
        String[] labels = {"ATK", "DEF", "HP", "Dodge", "Crit"};
        String[] units = {"", "", "", "%", "%"};
        for (int i = 0; i < labels.length; i++) {
            String line = statDeltaLine(labels[i], a[i], b[i], units[i]);
            if (line != null) sb.append(line).append("\n");
        }
        if (equipped != null) {
            double sa = effectiveScore(a), sbv = effectiveScore(b);
            sb.append("\nOverall score: ").append(String.format("%.0f", sa))
                    .append(" -> ").append(String.format("%.0f", sbv))
                    .append(" (").append(String.format("%+.0f", sbv - sa)).append(")  ")
                    .append(sbv > sa + 0.001 ? "BETTER" : (sbv < sa - 0.001 ? "WORSE" : "SAME"));
        }
        return sb.toString();
    }

    /** Merchant: roll a fresh stock for this floor. */
    /** True while this floor still has its merchant tile. */
    public boolean hasMerchantOnFloor() {
        if (dungeon == null) return false;
        for (int y = 0; y < dungeon.getHeight(); y++) {
            for (int x = 0; x < dungeon.getWidth(); x++) {
                if (dungeon.getTile(x, y) == Dungeon.TILE_MERCHANT) return true;
            }
        }
        return false;
    }

    /** The merchant packs up after one visit; the tile change rides along in the
     *  saved dungeon map, so no save-format change is needed. */
    public void consumeMerchant() {
        if (dungeon == null || player == null) return;
        int px = player.getX(), py = player.getY();
        int[][] offsets = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (int[] o : offsets) {
            int x = px + o[0], y = py + o[1];
            if (x < 0 || y < 0 || x >= dungeon.getWidth() || y >= dungeon.getHeight()) continue;
            if (dungeon.getTile(x, y) == Dungeon.TILE_MERCHANT) {
                dungeon.setTile(x, y, Dungeon.TILE_FLOOR);
                Log.d("Game", "Merchant left floor at (" + x + "," + y + ")");
                return;
            }
        }
    }

    public Equipment[] rollMerchantOffers(int floor) {
        int f = Math.max(1, Math.min(floor, GameBalance.MAX_DUNGEON_FLOOR));
        Equipment[] offers = new Equipment[GameBalance.MERCHANT_OFFER_COUNT];
        LootTable table = LootTable.getInstance();
        for (int i = 0; i < offers.length; i++) {
            offers[i] = table.generateLoot(f, 0.5);
        }
        return offers;
    }

    /** Offer price: base + per-floor + per rarity tier. */
    public int merchantPrice(Equipment item, int floor) {
        if (item == null) return 0;
        int tier = (item.getRarity() != null) ? item.getRarity().getTier() : 0;
        return GameBalance.MERCHANT_BASE_PRICE
                + GameBalance.MERCHANT_PRICE_PER_FLOOR * Math.max(1, floor)
                + GameBalance.MERCHANT_PRICE_PER_TIER * tier;
    }

    /** Merchant: buy an offer. Same routing as CombatSystem.awardRewards. */
    public String buyMerchantOffer(Equipment item, int price) {
        if (player == null) return "Merchant unavailable";
        if (item == null || price <= 0) return "Nothing to buy";
        if (player.getGoldCollected() < price) {
            return "\uD83D\uDCB0 Need " + price + "g (you have " + player.getGoldCollected() + ")";
        }
        InventorySystem inv = player.getInventory();
        if (inv == null) {
            inv = new InventorySystem();
            player.setInventory(inv);
        }
        player.setGoldCollected(player.getGoldCollected() - price);
        if (inv.addEquipmentWithAutoEquip(item)) {
            boolean equipped = inv.getEquipped(item.getType()) == item;
            player.recalculateStatsFromEquipment();
            return equipped
                    ? "\u2728 Bought & auto-equipped " + item.getName() + " (-" + price + "g)"
                    : "\uD83D\uDCE6 Bought " + item.getName() + " (-" + price + "g)";
        }
        player.addPendingLoot(item);
        return "\uD83D\uDCE6 Bought " + item.getName() + " - queued (backpack full)";
    }

    /** Sealed prism door: spends a Prism Key, opens the seal, wakes a Titan guardian and drops chests. */
    public String tryOpenTreasureDoor(int x, int y) {
        DungeonLevel level = (dungeonManager != null) ? dungeonManager.getCurrentLevel() : null;
        int scaledHP = (level != null) ? level.getScaledEnemyHP() : 50;
        int scaledAtk = (level != null) ? level.getScaledEnemyAttack() : 10;
        int scaledDef = (level != null) ? level.getScaledEnemyDefense() : 1;
        if (dungeon == null || player == null) return "";
        if (dungeon.getTile(x, y) != Dungeon.TILE_TREASURE_DOOR) return "";
        if (!MetaProgression.consumePrismKey()) {
            int shards = MetaProgression.getPrismShardCount();
            if (shards >= 3) return "\uD83D\uDD12 Sealed. Prism Shards complete \u2014 the next unicorn drops a Prism Key.";
            if (shards > 0) return "\uD83D\uDD12 Sealed by a Prism Key. Finish the Prism Shards first (" + shards + "/3).";
            return "\uD83D\uDD12 Sealed by a Prism Key. Something about the unicorn's shards...";
        }
        dungeon.setTile(x, y, Dungeon.TILE_FLOOR);
        if (enemies == null) enemies = new java.util.ArrayList<>();
        int[][] offs = {{0,-1},{0,1},{-1,0},{1,0},{1,1},{-1,-1},{1,-1},{-1,1}};
        EnemyType titanType = EnemyType.getRandomTitan();
        int tx = -1, ty = -1;
        for (int[] o : offs) {
            int nx = x + o[0], ny = y + o[1];
            if (dungeon.isWalkable(nx, ny) && !(nx == player.getX() && ny == player.getY()) && !isEnemyAt(nx, ny)) {
                tx = nx; ty = ny; break;
            }
        }
        if (tx < 0) {
            for (int a = 0; a < 200; a++) {
                int cx = SecureRandomUtil.nextInt(dungeon.getWidth());
                int cy = SecureRandomUtil.nextInt(dungeon.getHeight());
                if (dungeon.isWalkable(cx, cy) && !(cx == player.getX() && cy == player.getY()) && !isEnemyAt(cx, cy)) {
                    tx = cx; ty = cy; break;
                }
            }
        }
        if (tx >= 0) {
            Enemy titan = new Enemy(tx, ty, dungeon, titanType, null);
            titan.maxHealth = scaledHP;
            titan.setCurrentHealth(scaledHP);
            titan.setAttack(scaledAtk);
            titan.setArmor(scaledDef);
            titan.setEnemyList(enemies);
            enemies.add(titan);
            Log.d("Game", "TREASURE TITAN " + titanType.name() + " spawned at (" + tx + "," + ty + ")");
        }
        int chests = 0;
        for (int[] o : offs) {
            if (chests >= 3) break;
            int nx = x + o[0], ny = y + o[1];
            if (dungeon.getTile(nx, ny) == Dungeon.TILE_FLOOR
                    && !(nx == player.getX() && ny == player.getY()) && !isEnemyAt(nx, ny)) {
                dungeon.setTile(nx, ny, Dungeon.TILE_CHEST);
                chests++;
            }
        }
        Log.d("Game", "Treasure door opened at (" + x + "," + y + "), chests=" + chests);
        return "\uD83D\uDD13 The seal breaks \u2014 a " + titanType.name() + " wakes! ("
                + chests + " chest" + (chests == 1 ? "" : "s") + ")";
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
            if (e != null && !e.isDead() && e.occupiesTile(newX, newY)) {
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
                Equipment loot = LootTable.getInstance().generateLoot(chestFloor, 0.5, player.getRarityDropBonus());
                if (loot != null) {
                    InventorySystem inv = player.getInventory();
                    boolean added = inv != null && inv.addEquipmentWithAutoEquip(loot);
                    Equipment salvaged = (inv != null) ? inv.lastSalvaged : null;
                    if (inv != null) inv.lastSalvaged = null;
                    if (added) {
                        lastPickupMessage = "📦 Opened chest! Found " + loot.getName()
                                + " (" + loot.getRarity() + ")";
                        if (salvaged != null) {
                            int v = salvageValue(salvaged, chestFloor);
                            player.addGold(v);
                            lastPickupMessage += " — salvaged " + salvaged.getName() + " for " + v + "g";
                        }
                        player.recalculateStatsFromEquipment();
                    } else if (salvaged != null) {
                        int v = salvageValue(salvaged, chestFloor);
                        player.addGold(v);
                        lastPickupMessage = "📦 Opened chest! Backpack full — salvaged "
                                + salvaged.getName() + " for " + v + "g";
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
        collectMagnetGold(player, newX, newY);
        turnCount++;

        return true;
    }

    /** Gold Magnet meta upgrade: pulls gold tiles within Manhattan radius of the player. */
    private void collectMagnetGold(Player player, int px, int py) {
        if (dungeon == null || player == null) return;
        int radius = MetaProgression.getLevel(MetaUpgrade.GOLD_MAGNET);
        if (radius <= 0) return;
        int collected = 0;
        int w = dungeon.getWidth();
        int h = dungeon.getHeight();
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx == 0 && dy == 0) continue;
                if (Math.abs(dx) + Math.abs(dy) > radius) continue;
                int gx = px + dx;
                int gy = py + dy;
                if (gx < 0 || gy < 0 || gx >= w || gy >= h) continue;
                if (dungeon.getTile(gx, gy) != Dungeon.TILE_GOLD) continue;
                int amount = 5 + SecureRandomUtil.nextInt(16);
                player.addGold(amount);
                collected += amount;
                dungeon.setTile(gx, gy, Dungeon.TILE_FLOOR);
            }
        }
        if (collected > 0) {
            lastPickupMessage = "\uD83E\uDDF2 Magnet drew " + collected + " gold!";
        }
    }

    public boolean descendStairs() { return descendStairs(true); }

    /**
     * @param requireStanding true  = must stand on the stairs tile (legacy)
     *                        false = caller has verified the stairs are discovered
     */
    public boolean descendStairs(boolean requireStanding) {
        if (player == null || dungeon == null || !isPlaying()) return false;
        if (requireStanding && (player.getX() != stairsX || player.getY() != stairsY)) return false;
        if (stairsX < 0 || stairsY < 0 || dungeon.getTile(stairsX, stairsY) != Dungeon.TILE_STAIRS) {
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

        dungeon.setCurrentFloor(mgr.getCurrentFloor()); // floor set before reset
        dungeon.resetForFloor();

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

    /**
     * Fresh start on a previously reached floor (1..bestFloor).
     * Mirrors descendStairs() but jumps to an arbitrary floor from the start menu.
     */
    public boolean jumpToFloor(int floor) {
        if (player == null || dungeon == null || dungeonManager == null) return false;
        int cap = Math.min(MetaProgression.getBestFloor(), GameBalance.MAX_DUNGEON_FLOOR);
        if (floor < 1 || floor > cap) return false;
        if (!dungeonManager.setCurrentFloor(floor)) return false;

        dungeon.setCurrentFloor(floor);
        dungeon.resetForFloor();

        int[] spawn = dungeon.findSpawnPosition();
        player.setX(spawn[0]);
        player.setY(spawn[1]);

        stairsX = -1;
        stairsY = -1;
        encounteredEnemy = null;
        pendingAnnouncement = null;
        titanDefeats = 0;

        generateEnemiesForNewFloor();
        generateStairs();

        state = GameState.PLAYING;
        Log.d("Game", "Jumped to floor " + floor + " (bestFloor=" + cap + ")");
        return true;
    }

    /** Gold refunded when an item is salvaged: SALVAGE_RATE of its merchant price. */
    public int salvageValue(Equipment item, int floor) {
        if (item == null) return 0;
        return Math.max(1, Math.round(merchantPrice(item, floor) * GameBalance.SALVAGE_RATE));
    }

    /** Clear a GAME OVER screen so the same Game instance can keep playing. */
    public void revive() {
        if (state != GameState.PLAYING) state = GameState.PLAYING;
    }
}
