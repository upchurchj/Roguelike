package com.knightlight.game;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements GameView.GameListener {
    private static final String TAG = "MainActivity";
    private static final int BATTLE_REQUEST_CODE = 1;
    private static final int EQUIPMENT_REQUEST_CODE = 2;

    public static MainActivity instance;

    private int totalEnemiesDefeated = 0;
    private boolean bossSpawned = false;

    private Game game;
    private GameView gameView;
    private SaveGameManager saveGameManager;
    private boolean abandoningRun = false;
    private Dungeon dungeon;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean debugModeActive = false;
    private boolean runFinished = false;
    private int preDebugCurrentHealth = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        instance = this;

        gameView = findViewById(R.id.game_view);
        if (gameView == null) {
            Log.e(TAG, "GameView not found in layout");
            Toast.makeText(this, "UI Error: GameView missing", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // FIX: Use direct instantiation (no DI)
        saveGameManager = new SaveGameManager(getFilesDir().getAbsolutePath());

        // Let CrashHandler reuse the normal autosave path
        CrashHandler.setEmergencySaveHook(() -> performAutosave(false));
        
        // FIX: Use no-arg Game constructor (not new Game(saveGameManager))
        game = new Game();

        if (game == null || game.getPlayer() == null) {
            Log.e(TAG, "Failed to create Game instance");
            Toast.makeText(this, "Game initialization failed", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        restoreGameStateIfAvailable();

        dungeon = game.getDungeon();
        gameView.setGame(game);
        gameView.setGameListener(this);

        if (game.getDungeonManager() != null) {
            int mgrFloor = game.getDungeonManager().getCurrentFloor();
            dungeon.setCurrentFloor(mgrFloor);
            Log.d(TAG, "Synced Dungeon.currentFloor=" + mgrFloor + " from DungeonManager");
        }
    }

    public static MainActivity getInstance() { return instance; }
    public Game getGame() { return game; }
    public GameView getGameView() { return gameView; }
    public SaveGameManager getSaveGameManager() { return saveGameManager; }

    private void restoreGameStateIfAvailable() {
        SaveGameManager.SaveGameData saveData = saveGameManager.loadLatestGame();
        if (saveData == null) {
            Log.d(TAG, "No autosave found, starting fresh");
            return;
        }

        if (saveData.dungeonMap != null) {
            game.restoreFloorState(saveData.floorNumber, saveData.dungeonMap,
                    saveData.stairsX, saveData.stairsY);
        }

        if (saveData.player != null) {
            if (saveData.playerX >= 0 && saveData.playerY >= 0) {
                saveData.player.setX(saveData.playerX);
                saveData.player.setY(saveData.playerY);
            }
            game.setPlayer(saveData.player);
            game.getPlayer().recalculateStatsFromEquipment();
        }

        if (saveData.enemies != null) {
            game.restoreEnemies(saveData.enemies);
        }

        totalEnemiesDefeated = saveData.totalEnemiesDefeated;
        bossSpawned = saveData.bossSpawned;

        // Fix B: recover missing stairs, then restore fog of war
        game.ensureStairs();
        if (saveData.explored != null) gameView.setExplored(saveData.explored);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!abandoningRun && !runFinished) performAutosave(false);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == BATTLE_REQUEST_CODE) {
            handleBattleResult(resultCode, data);
        } else if (requestCode == EQUIPMENT_REQUEST_CODE) {
            reapplyDebugStatsIfActive();
            gameView.invalidate();
        }
    }

    private void handleBattleResult(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null) {
            Log.w(TAG, "Battle returned non-OK: " + resultCode);
            gameView.invalidate();
            return;
        }

        try {
            boolean battleWon = data.getBooleanExtra("battleWon", false);
            Serializable playerExtra = data.getSerializableExtra("updatedPlayer");
            String defeatedEnemyId = data.getStringExtra("enemyId");

            if (!(playerExtra instanceof Player)) {
                Log.w(TAG, "updatedPlayer is not a valid Player");
                return;
            }

            Player updatedPlayer = (Player) playerExtra;
            Player gamePlayer = game.getPlayer();
            int oldLevel = (gamePlayer != null) ? gamePlayer.getLevel() : 1;

            // Intent extras are parceled through the system server, so updatedPlayer is a
            // DESERIALIZED COPY of the player. Adopt it wholesale so the battle rewards
            // (XP, gold, HP, level-up base stats, inventory, pending loot) actually persist.
            if (gamePlayer != null && updatedPlayer != gamePlayer) {
                game.setPlayer(updatedPlayer);
                gamePlayer = updatedPlayer;
                Log.d(TAG, "Adopted battle player: gold=" + updatedPlayer.getGoldCollected()
                        + " xp=" + updatedPlayer.getExperience() + " lvl=" + updatedPlayer.getLevel()
                        + " hp=" + updatedPlayer.getCurrentHealth());
            }

            if (gamePlayer != null) {
                gamePlayer.recalculateStatsFromEquipment();
                reapplyDebugStatsIfActive();

                if (updatedPlayer.getLevel() > oldLevel) {
                    Toast.makeText(this, "LEVEL UP! You are now level " +
                            game.getPlayer().getLevel(), Toast.LENGTH_LONG).show();
                }
            }

            if (battleWon) {
                totalEnemiesDefeated++;
                Log.d(TAG, "Victory! Total kills: " + totalEnemiesDefeated);
                if (!bossSpawned) {
                    checkBossSpawn();
                }
            } else if (game.getPlayer() != null && game.getPlayer().getCurrentHealth() <= 0) {
                runFinished = true;
                game.markDefeated();
                Log.d(TAG, "Player died - game state is now LOST");
            }

            if (battleWon && defeatedEnemyId != null && game != null) {
                game.removeEnemyById(defeatedEnemyId);
            }

            gameView.invalidate();
        } catch (Exception e) {
            Log.e(TAG, "Error processing battle result", e);
            Toast.makeText(this, "Error processing battle result", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkBossSpawn() {
        if (bossSpawned) return;
        Player player = game.getPlayer();
        int currentGold = (player != null) ? player.getGoldCollected() : 0;
        boolean killTrigger = totalEnemiesDefeated >= GameBalance.BOSS_TRIGGER_KILLS;
        boolean goldTrigger = currentGold >= GameBalance.BOSS_TRIGGER_GOLD;

        if (killTrigger) {
            Log.d(TAG, "BOSS TRIGGER: " + totalEnemiesDefeated + " kills");
            Toast.makeText(this, "WARNING: A POWERFUL BOSS AWAKENS!", Toast.LENGTH_LONG).show();
            spawnBoss();
        } else if (goldTrigger) {
            Log.d(TAG, "BOSS TRIGGER: " + currentGold + " gold");
            Toast.makeText(this, "WARNING: YOUR WEALTH HAS ATTRACTED ATTENTION!", Toast.LENGTH_LONG).show();
            spawnBoss();
        }
    }

    private void spawnBoss() {
        if (game == null || dungeon == null) {
            Log.e(TAG, "Cannot spawn boss: game or dungeon is null");
            return;
        }
        List<int[]> floorTiles = new ArrayList<>();
        Player player = game.getPlayer();
        for (int y = 0; y < dungeon.getHeight(); y++) {
            for (int x = 0; x < dungeon.getWidth(); x++) {
                if (dungeon.isWalkable(x, y)) {
                    if (player != null) {
                        int dist = Math.abs(x - player.getX()) + Math.abs(y - player.getY());
                        if (dist > GameBalance.BOSS_MINIMUM_DISTANCE) {
                            floorTiles.add(new int[]{x, y});
                        }
                    } else {
                        floorTiles.add(new int[]{x, y});
                    }
                }
            }
        }

        if (floorTiles.isEmpty()) {
            Log.w(TAG, "No valid floor tiles for boss spawn");
            return;
        }

        int[] bossPos = floorTiles.get(SecureRandomUtil.nextInt(floorTiles.size()));
        int bossX = bossPos[0], bossY = bossPos[1];
        int playerLevel = (player != null) ? player.getLevel() : 1;
        int bossMaxHealth = GameBalance.BOSS_BASE_HEALTH + (playerLevel * GameBalance.BOSS_HEALTH_PER_LEVEL);
        int bossAttack = GameBalance.BOSS_BASE_ATTACK + (playerLevel * GameBalance.BOSS_ATTACK_PER_LEVEL);
        int bossArmor = GameBalance.BOSS_BASE_ARMOR + (playerLevel * GameBalance.BOSS_ARMOR_PER_LEVEL);

        Enemy boss = new Enemy(bossX, bossY, bossMaxHealth, bossAttack, dungeon,
            GameBalance.BOSS_NAME, bossArmor, GameBalance.BOSS_DODGE, GameBalance.BOSS_CRIT);
        boss.setBoss(true);
        game.addEnemy(boss);
        dungeon.setTile(bossX, bossY, Dungeon.TILE_BOSS);
        bossSpawned = true;

        Log.d(TAG, "BOSS SPAWNED at (" + bossX + "," + bossY + ") HP:" + bossMaxHealth);
        Toast.makeText(this, "DRAGON BOSS HAS APPEARED!", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onEncounter(Enemy enemy) {
        if (enemy != null && game != null && game.isPlaying()) {
            Intent battleIntent = new Intent(MainActivity.this, BattleActivity.class);
            battleIntent.putExtra("player", game.getPlayer());
            battleIntent.putExtra("enemy", enemy);
            int floorNum = game.getDungeonManager() != null
                    ? game.getDungeonManager().getCurrentFloor() : 1;
            battleIntent.putExtra("floor_number", floorNum);
            startActivityForResult(battleIntent, BATTLE_REQUEST_CODE);
        }
    }

    @Override
    public void onQuitRequested() {
        new AlertDialog.Builder(this)
            .setTitle("Quit Game")
            .setMessage("Are you sure? Your progress will be saved.")
            .setPositiveButton("Quit", (d, w) -> saveAndQuit())
            .setNegativeButton("Cancel", (d, w) -> d.dismiss())
            .show();
    }

    @Override
    public void onNewGameRequested() {
        new AlertDialog.Builder(this)
            .setTitle("New Game")
            .setMessage("Abandon this run? The autosave will be deleted.")
            .setPositiveButton("New Game", (d, w) -> {
                abandoningRun = true;
                saveGameManager.clearAutosave();
                recreate();
            })
            .setNegativeButton("Cancel", (d, w) -> d.dismiss())
            .show();
    }

    @Override
    public void onGameOver(Game.GameState state) {
        Log.d(TAG, "Game over: " + state);
        runFinished = true;
        if (state == Game.GameState.WON) {
            Toast.makeText(this, "YOU DEFEATED THE DRAGON!", Toast.LENGTH_LONG).show();
            saveGameManager.clearAutosave();
        } else if (state == Game.GameState.LOST) {
            Toast.makeText(this, "You have been defeated...", Toast.LENGTH_SHORT).show();
            saveGameManager.clearAutosave();
        }
    }

    @Override
    public void onInventoryRequested() {
        Player player = game.getPlayer();
        if (player != null) {
            player.processPendingLoot();
            Intent equipIntent = new Intent(this, EquipmentActivity.class);
            equipIntent.putExtra("player", player);
            startActivityForResult(equipIntent, EQUIPMENT_REQUEST_CODE);
        }
    }

    @Override
    public void onPlayerMoved() {
        if (!bossSpawned) checkBossSpawn();
    }

    @Override
    public void onHealRequested() {
        Player player = game.getPlayer();
        if (player != null) {
            player.processPendingLoot();
            boolean usedPotion = player.usePotion();
            if (usedPotion) {
                Toast.makeText(this, "Used potion! +25 HP", Toast.LENGTH_SHORT).show();
            } else if (player.getCurrentHealth() >= player.getMaxHealth()) {
                Toast.makeText(this, "Already at full health!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "No potions left!", Toast.LENGTH_SHORT).show();
            }
            gameView.invalidate();
        }
    }

    @Override
    public void onStairsRequested() {
        if (game == null) {
            Toast.makeText(this, "Game not initialized", Toast.LENGTH_SHORT).show();
            return;
        }

        Player player = game.getPlayer();
        if (player == null) {
            Toast.makeText(this, "Player not found", Toast.LENGTH_SHORT).show();
            return;
        }

        int px = player.getX();
        int py = player.getY();
        char currentTile = game.getDungeon().getTile(px, py);
        int stairsX = game.getStairsX();
        int stairsY = game.getStairsY();

        if (currentTile != Dungeon.TILE_STAIRS || (px != stairsX || py != stairsY)) {
            Toast.makeText(this, "You must stand ON the stairs to descend!", Toast.LENGTH_LONG).show();
            return;
        }

        bossSpawned = false;
        totalEnemiesDefeated = 0;

        if (game.descendStairs()) {
            int newFloor = game.getDungeonManager().getCurrentFloor();
            Toast.makeText(this, "Descending to Floor " + newFloor + "! Enemies respawning...", Toast.LENGTH_SHORT).show();
            performAutosave(false);
            gameView.invalidate();
        } else {
            Toast.makeText(this, "Already at deepest floor (99)! 🏆", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSaveRequested() {
        performAutosave(true);
    }

    private void performAutosave(boolean showToast) {
        if (runFinished) return;
        if (game == null || saveGameManager == null) {
            if (showToast) Toast.makeText(this, "Cannot save: Game not initialized", Toast.LENGTH_SHORT).show();
            return;
        }

        Player player = game.getPlayer();
        if (player == null) {
            Log.e(TAG, "Autosave skipped: player is null");
            if (showToast) Toast.makeText(this, "Cannot save: player not ready", Toast.LENGTH_SHORT).show();
            return;
        }
        List<Enemy> enemies = game.getEnemies();
        Dungeon gameDungeon = game.getDungeon();

        SaveGameManager.SaveGameData data = new SaveGameManager.SaveGameData();
        data.floorNumber = game.getDungeonManager() != null
                ? game.getDungeonManager().getCurrentFloor() : 1;
        data.playerX = player.getX();
        data.playerY = player.getY();
        data.stairsX = game.getStairsX();
        data.stairsY = game.getStairsY();
        data.player = player;
        data.enemies = new ArrayList<>(enemies);
        data.dungeonMap = gameDungeon.getGrid();
        data.explored = gameView.getExplored();
        data.totalEnemiesDefeated = totalEnemiesDefeated;
        data.bossSpawned = bossSpawned;

        if (saveGameManager.saveGame(data)) {
            if (showToast) Toast.makeText(this, "Game saved successfully!", Toast.LENGTH_SHORT).show();
            Log.d(TAG, "Autosaved: floor=" + data.floorNumber + " enemies=" + enemies.size());
        } else {
            if (showToast) Toast.makeText(this, "Failed to save game", Toast.LENGTH_SHORT).show();
            Log.e(TAG, "Autosave failed");
        }
    }

    @Override
    public void onToggleDebugMode() {
        debugModeActive = !debugModeActive;
        Player player = game.getPlayer();
        if (player != null) {
            if (debugModeActive) {
                preDebugCurrentHealth = player.getCurrentHealth();
                applyDebugStats(player);
                Toast.makeText(this, "DEBUG MODE: ATK=10000, HP=100000", Toast.LENGTH_LONG).show();
            } else {
                // Recompute from base stats + equipment rather than restoring a stale
                // snapshot, so level-ups and gear changes made while debug was on survive.
                player.recalculateStatsFromEquipment();
                if (preDebugCurrentHealth >= 0) {
                    player.setCurrentHealth(Math.min(preDebugCurrentHealth, player.getMaxHealth()));
                }
                preDebugCurrentHealth = -1;
                Toast.makeText(this, "DEBUG MODE DEACTIVATED", Toast.LENGTH_SHORT).show();
            }
        }
        gameView.invalidate();
    }

    /** Applies the debug stat override to a player object. */
    private void applyDebugStats(Player player) {
        if (player == null) return;
        player.setAttack(10000);
        player.setMaxHealth(100000);
        player.setCurrentHealth(100000);
    }

    /**
     * Battle results adopt a deserialized Player copy and the equipment screen calls
     * recalculateStatsFromEquipment(); both overwrite attack/maxHealth. Re-apply the
     * debug override so it lasts for the whole run, not one battle.
     */
    private void reapplyDebugStatsIfActive() {
        if (debugModeActive) applyDebugStats(game.getPlayer());
    }

    private void saveAndQuit() {
        performAutosave(false);
        finish();
    }

    @Override
    protected void onDestroy() {
        if (instance == this) instance = null;
        CrashHandler.setEmergencySaveHook(null);
        super.onDestroy();
    }
}
