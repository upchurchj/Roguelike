// KL-TITAN-FIX
// KL-STAIRS-FIX
package com.knightlight.game;

import android.text.SpannableStringBuilder;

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
import androidx.core.content.IntentCompat;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

public class MainActivity extends AppCompatActivity implements GameView.GameListener {
    private static final String TAG = "MainActivity";
    private final ActivityResultLauncher<Intent> battleLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> handleBattleResult(result.getResultCode(), result.getData()));

    private final ActivityResultLauncher<Intent> equipmentLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> handleEquipmentReturn());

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
    private int runKills = 0;
    private boolean runSparksAwarded = false;
    private int lastSparksEarned = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        instance = this;
        MetaProgression.init(getApplicationContext());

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

    /** Inline message in the gap above the DPAD; keeps every in-game notice in one place. */
    private void say(CharSequence msg) {
        if (gameView != null) gameView.showMessage(msg);
    }

    private void say(CharSequence msg, int kind) {
        if (gameView != null) gameView.showMessage(msg, kind);
    }

    private void restoreGameStateIfAvailable() {
        SaveGameManager.SaveGameData saveData = saveGameManager.loadLatestGame();
        if (saveData == null) {
            Log.d(TAG, "No autosave found, starting fresh");
            runKills = 0;
            runSparksAwarded = false;
            lastSparksEarned = 0;
            MetaProgression.applyToNewRun(this, game.getPlayer());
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
        if (game != null) game.setTitanDefeats(saveData.titanDefeats);

        // Fix B: recover missing stairs, then restore fog of war
        game.ensureStairs();
        if (saveData.explored != null) gameView.setExplored(saveData.explored);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!abandoningRun && !runFinished) performAutosave(false);
    }

    private void handleBattleResult(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null) {
            Log.w(TAG, "Battle returned non-OK: " + resultCode);
            gameView.invalidate();
            return;
        }

        try {
            boolean battleWon = data.getBooleanExtra("battleWon", false);
            Serializable playerExtra = IntentCompat.getSerializableExtra(data, "updatedPlayer", Serializable.class);
            String defeatedEnemyId = data.getStringExtra("enemyId");
            String lootMsg = data.getStringExtra("lootMessage");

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
                    int levelsGained = updatedPlayer.getLevel() - oldLevel;
                    Player lvlPlayer = (game != null && game.getPlayer() != null)
                            ? game.getPlayer() : updatedPlayer;
                    lvlPlayer.addLevelUpPoints(
                            GameBalance.LEVEL_UP_POINTS_PER_LEVEL * levelsGained);
                    LevelUpDialog.show(this, lvlPlayer, () -> {
                        gameView.invalidate();
                        if (lootMsg != null && !lootMsg.isEmpty()) say(lootMsg, GameView.MSG_LOOT);
                        performAutosave(false);
                    });
                }
            }

            if (battleWon) {
                totalEnemiesDefeated++;
                runKills++;
                Log.d(TAG, "Victory! Total kills: " + totalEnemiesDefeated);
                if (!bossSpawned) {
                    checkBossSpawn();
                }
            } else if (game.getPlayer() != null && game.getPlayer().getCurrentHealth() <= 0) {
                runFinished = true;
                game.markDefeated();
                Log.d(TAG, "Player died - game state is now LOST");
                onGameOver(Game.GameState.LOST);
            }

            if (battleWon && defeatedEnemyId != null && game != null) {
                Enemy defeated = game.findEnemyById(defeatedEnemyId);
                if (defeated != null && defeated.getType() != null && defeated.getType().isTitan()) {
                    game.incrementTitanDefeats();
                    Log.d(TAG, "Titan defeated - escalation count now " + game.getTitanDefeats());
                }
                game.removeEnemyById(defeatedEnemyId);
                game.ensureStairs(); // no-op unless the stairs tile went missing
            }

            gameView.invalidate();


            if (lootMsg != null && !lootMsg.isEmpty()) say(lootMsg, GameView.MSG_LOOT);
        } catch (Exception e) {
            Log.e(TAG, "Error processing battle result", e);
            say("Error processing battle result");
        }
    }

    private void handleEquipmentReturn() {
        reapplyDebugStatsIfActive();
        gameView.invalidate();
    }

    private void checkBossSpawn() {
        if (bossSpawned) return;
        Player player = game.getPlayer();
        int currentGold = (player != null) ? player.getGoldCollected() : 0;
        boolean killTrigger = totalEnemiesDefeated >= GameBalance.BOSS_TRIGGER_KILLS;
        boolean goldTrigger = currentGold >= GameBalance.BOSS_TRIGGER_GOLD;

        if (killTrigger) {
            Log.d(TAG, "BOSS TRIGGER: " + totalEnemiesDefeated + " kills");
            say("WARNING: A POWERFUL BOSS AWAKENS!");
            spawnBoss();
        } else if (goldTrigger) {
            Log.d(TAG, "BOSS TRIGGER: " + currentGold + " gold");
            say("WARNING: YOUR WEALTH HAS ATTRACTED ATTENTION!");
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
                    // Never overwrite stairs / special tiles with the boss.
                    if (dungeon.getTile(x, y) != Dungeon.TILE_FLOOR) continue;
                    boolean occupied = false;
                    List<Enemy> living = game.getEnemies();
                    if (living != null) {
                        for (Enemy e : living) {
                            if (e != null && e.getX() == x && e.getY() == y) {
                                occupied = true;
                                break;
                            }
                        }
                    }
                    if (occupied) continue;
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
        int bossFloor = Math.max(1, dungeon != null ? dungeon.getCurrentFloor() : 1);
        int floorHp = (int) Math.round(GameBalance.ENEMY_HP_BASE
                + GameBalance.ENEMY_HP_COEFF * Math.pow(bossFloor, GameBalance.ENEMY_HP_EXPONENT));
        double bf = bossFloor - 1;
        int floorAtk = (int) Math.round(GameBalance.ENEMY_ATTACK_BASE
                + GameBalance.ENEMY_ATTACK_PER_FLOOR * bf
                + GameBalance.ENEMY_ATTACK_QUAD * GameBalance.ENEMY_ATTACK_QUAD_MULT * bf * bf);
        int bossMaxHealth = Math.max(GameBalance.BOSS_BASE_HEALTH + (playerLevel * GameBalance.BOSS_HEALTH_PER_LEVEL),
                Math.round(floorHp * 2.0f));
        int bossAttack = Math.max(GameBalance.BOSS_BASE_ATTACK + (playerLevel * GameBalance.BOSS_ATTACK_PER_LEVEL),
                floorAtk);
        int bossArmor = GameBalance.BOSS_BASE_ARMOR + (playerLevel * GameBalance.BOSS_ARMOR_PER_LEVEL);

        Enemy boss = new Enemy(bossX, bossY, bossMaxHealth, bossAttack, dungeon,
            GameBalance.BOSS_NAME, bossArmor, GameBalance.BOSS_DODGE, GameBalance.BOSS_CRIT);
        boss.setBoss(true);
        game.addEnemy(boss);
        dungeon.setTile(bossX, bossY, Dungeon.TILE_BOSS);
        bossSpawned = true;

        Log.d(TAG, "BOSS SPAWNED at (" + bossX + "," + bossY + ") HP:" + bossMaxHealth);
        say("DRAGON BOSS HAS APPEARED!");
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
            battleLauncher.launch(battleIntent);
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
            .setNeutralButton("Restart from floor", (d, w) -> promptRestartFromFloor())
            .setNegativeButton("Cancel", (d, w) -> d.dismiss())
            .show();
    }

    @Override
    public void onGameOver(Game.GameState state) {
        Log.d(TAG, "Game over: " + state);
        runFinished = true;
        awardSparksOnce(state);
        if (state == Game.GameState.WON) {
            wipeGearOnVictory();
            say("YOU DEFEATED THE DRAGON!");
            saveGameManager.clearAutosave();
        } else if (state == Game.GameState.LOST) {
            say("You have been defeated...");
            saveGameManager.clearAutosave();
        }
        MetaShopDialog.show(this, lastSparksEarned, state, () -> {
            if (!isFinishing() && MetaProgression.getBestFloor() >= 1) promptRestartFromFloor();
        });
    }

    /** Credits Ember Sparks exactly once per run. */
    /** Prompt: restart a fresh run from any floor up to the best ever reached. */
    /** Victory: gear is wiped, prism shards (artifacts) survive. */
    private void wipeGearOnVictory() {
        if (game == null) return;
        Player p = game.getPlayer();
        if (p == null) return;
        InventorySystem inv = p.getInventory();
        if (inv != null) inv.clearNonArtifactGear();
        p.recalculateStatsFromEquipment();
    }

    private void promptRestartFromFloor() {
        int best = MetaProgression.getBestFloor();
        if (game == null || best < 1) return;
        String[] opts = new String[best];
        for (int i = 1; i <= best; i++) opts[i - 1] = "Floor " + i;
        new AlertDialog.Builder(this)
                .setTitle("Start over from floor (best: " + best + ")")
                .setItems(opts, (d, which) -> restartFromFloor(which + 1))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void restartFromFloor(int floor) {
        if (game == null) return;
        if (!game.jumpToFloor(floor)) { say("Can't start from floor " + floor); return; }
        runFinished = false;
        runSparksAwarded = false;
        runKills = 0;
        bossSpawned = false;
        totalEnemiesDefeated = 0;
        dungeon = game.getDungeon();
        if (game.getPlayer() != null) {
            game.getPlayer().recalculateStatsFromEquipment();
            MetaProgression.applyToNewRun(this, game.getPlayer());
        }
        if (gameView != null) {
            gameView.setGame(game);
            gameView.invalidate();
        }
        say("Starting over on Floor " + floor);
        performAutosave(false);
    }

    private void awardSparksOnce(Game.GameState state) {
        if (runSparksAwarded) return;
        runSparksAwarded = true;
        int floor = (game != null && game.getDungeonManager() != null)
                ? game.getDungeonManager().getCurrentFloor() : 1;
        int base = Math.max(0, floor) * 2 + runKills / 5
                + (state == Game.GameState.WON ? 50 : 0);
        lastSparksEarned = MetaProgression.earnSparks(base);
        MetaProgression.noteRunEnded(floor);
        Log.d(TAG, "Ember Sparks: +" + lastSparksEarned + " (floor=" + floor + " kills=" + runKills + ")");
    }

    @Override
    public void onInventoryRequested() {
        Player player = game.getPlayer();
        if (player != null) {
            player.processPendingLoot();
            Intent equipIntent = new Intent(this, EquipmentActivity.class);
            equipIntent.putExtra("player", player);
            equipmentLauncher.launch(equipIntent);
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
                say("Used potion! +25 HP");
            } else if (player.getCurrentHealth() >= player.getMaxHealth()) {
                say("Already at full health!");
            } else {
                say("No potions left!");
            }
            gameView.invalidate();
        }
    }

    @Override
    public void onStairsRequested() {
        if (game == null) { say("Game not initialized"); return; }
        Player player = game.getPlayer();
        if (player == null) { say("Player not found"); return; }
        Dungeon dungeon = game.getDungeon();
        if (dungeon == null) { say("Dungeon not loaded"); return; }

        int stairsX = game.getStairsX();
        int stairsY = game.getStairsY();
        if (stairsX < 0 || stairsY < 0 || !gameView.isExploredTile(stairsX, stairsY)) {
            say("You haven't found the stairs on this floor yet!");
            return;
        }

        int cur = (game.getDungeonManager() != null)
                ? game.getDungeonManager().getCurrentFloor() : 1;
        if (cur >= GameBalance.MAX_DUNGEON_FLOOR) {
            say("Already at the deepest floor (99)! \uD83C\uDFC6");
            return;
        }

        if (game.descendStairs(false)) {
            // Counters reset only after a successful descent.
            bossSpawned = false;
            totalEnemiesDefeated = 0;
            if (game.getState() != Game.GameState.PLAYING) {
                onGameOver(game.getState());
                gameView.invalidate();
                return;
            }
            int newFloor = game.getDungeonManager().getCurrentFloor();
            say("Descending to Floor " + newFloor + "! Enemies respawning...");
            String announce = game.consumeFloorAnnouncement();
            if (announce != null) say(announce);
            performAutosave(false);
            gameView.invalidate();
        } else {
            say("Couldn't descend the stairs \u2014 try again.");
        }
    }

    private Equipment[] merchantOffers = null;
    private boolean[] merchantSold = null;
    private int merchantOffersFloor = -1;

    @Override
    public void onForgeRequested() {
        showForgeDialog();
    }

    private void showForgeDialog() {
        Player player = (game != null) ? game.getPlayer() : null;
        if (player == null) return;
        InventorySystem inv = player.getInventory();
        List<Equipment> equipped = (inv != null) ? inv.getEquippedItems() : null;
        final List<Equipment> options = new ArrayList<>();
        final List<CharSequence> labels = new ArrayList<>();
        if (equipped != null) {
            for (Equipment it : equipped) {
                if (it == null) continue;
                options.add(it);
                int ups = it.getUpgradeCount();
                SpannableStringBuilder row = new SpannableStringBuilder();
                if (it.getType() != null) row.append(it.getType().getDisplayName()).append(": ");
                row.append(ItemText.name(it, false));
                if (ups >= GameBalance.FORGE_MAX_UPGRADES) {
                    row.append("   MAX");
                } else {
                    row.append("   \u2192 +").append(String.valueOf(ups + 1))
                       .append("  (").append(ItemText.nextForgeGainText(it)).append(")   ")
                       .append(String.valueOf(game.forgeCost(it))).append("g");
                }
                labels.add(row);
            }
        }
        if (options.isEmpty()) {
            say("\u2692 Forge: nothing equipped to upgrade");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Forge - your gold: " + player.getGoldCollected())
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                    String msg = game.upgradeEquipment(options.get(which));
                    say(msg);
                    gameView.invalidate();
                    showForgeDialog();
                })
                .setNegativeButton("Leave", (d, w) -> d.dismiss())
                .show();
    }

    @Override
    public void onTreasureDoorRequested(int x, int y) {
        if (game == null) return;
        String msg = game.tryOpenTreasureDoor(x, y);
        say(msg);
        if (gameView != null) gameView.invalidate();
    }

    @Override
    public void onMerchantRequested() {
        Player player = (game != null) ? game.getPlayer() : null;
        if (player == null) return;
        if (game.getDungeon() != null && !game.hasMerchantOnFloor()) {
            say("The merchant has already moved on from this floor");
            return;
        }
        int floor = (game.getDungeonManager() != null)
                ? game.getDungeonManager().getCurrentFloor() : 1;
        if (merchantOffers == null || merchantOffersFloor != floor) {
            merchantOffers = game.rollMerchantOffers(floor);
            merchantSold = new boolean[merchantOffers.length];
            merchantOffersFloor = floor;
        }
        showMerchantDialog(player, floor);
    }

    private void showMerchantDialog(final Player player, final int floor) {
        CharSequence[] labels = new CharSequence[merchantOffers.length];
        for (int i = 0; i < merchantOffers.length; i++) {
            Equipment it = merchantOffers[i];
            if (it == null) { labels[i] = ""; continue; }
            if (merchantSold[i]) { labels[i] = "SOLD - " + it.getName(); continue; }
            Equipment equipped = (player.getInventory() != null)
                    ? player.getInventory().getEquipped(it.getType()) : null;
            labels[i] = ItemText.merchantRow(it, equipped,
                    game.merchantPrice(it, floor), ItemStats.score(it));
        }
        new AlertDialog.Builder(this)
                .setTitle("Merchant - your gold: " + player.getGoldCollected())
                .setItems(labels, (d, which) -> {
                    if (merchantSold[which]) return;
                    Equipment it = merchantOffers[which];
                    if (it == null) return;
                    Equipment equipped = (player.getInventory() != null)
                            ? player.getInventory().getEquipped(it.getType()) : null;
                    int price = game.merchantPrice(it, floor);
                    SpannableStringBuilder title = new SpannableStringBuilder("Buy ");
                    title.append(ItemText.name(it, false));
                    title.append(" for ").append(String.valueOf(price)).append("g?");
                    new AlertDialog.Builder(this)
                            .setTitle(title)
                            .setMessage(game.compareWithEquipped(it, equipped))
                            .setPositiveButton("Buy", (d2, w2) -> {
                                int before = player.getGoldCollected();
                                String msg = game.buyMerchantOffer(it, price);
                                say(msg);
                                if (player.getGoldCollected() < before) {
                                    merchantSold[which] = true;
                                }
                                gameView.invalidate();
                                showMerchantDialog(player, floor);
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Leave", (d, w) -> {
                    leaveMerchant();
                    d.dismiss();
                })
                .setOnCancelListener(d -> leaveMerchant())
                .show();
    }

    private void leaveMerchant() {
        game.consumeMerchant();
        merchantOffers = null;
        merchantSold = null;
        merchantOffersFloor = -1;
        gameView.invalidate();
    }

    @Override
    public void onSaveRequested() {
        performAutosave(true);
    }

    private void performAutosave(boolean showToast) {
        if (runFinished) return;
        if (game == null || saveGameManager == null) {
            if (showToast) say("Cannot save: Game not initialized");
            return;
        }

        Player player = game.getPlayer();
        if (player == null) {
            Log.e(TAG, "Autosave skipped: player is null");
            if (showToast) say("Cannot save: player not ready");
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
        data.titanDefeats = (game != null) ? game.getTitanDefeats() : 0;

        if (saveGameManager.saveGame(data)) {
            if (showToast) say("Game saved successfully!");
            Log.d(TAG, "Autosaved: floor=" + data.floorNumber + " enemies=" + enemies.size());
        } else {
            if (showToast) say("Failed to save game");
            Log.e(TAG, "Autosave failed");
        }
    }

    @Override
    public void onToggleDebugMode() {
        if (!BuildConfig.DEBUG) return; // release: debug toggle unavailable
        debugModeActive = !debugModeActive;
        Player player = game.getPlayer();
        if (player != null) {
            if (debugModeActive) {
                preDebugCurrentHealth = player.getCurrentHealth();
                applyDebugStats(player);
                say("DEBUG MODE: ATK=10000, HP=100000");
            } else {
                // Recompute from base stats + equipment rather than restoring a stale
                // snapshot, so level-ups and gear changes made while debug was on survive.
                player.recalculateStatsFromEquipment();
                if (preDebugCurrentHealth >= 0) {
                    player.setCurrentHealth(Math.min(preDebugCurrentHealth, player.getMaxHealth()));
                }
                preDebugCurrentHealth = -1;
                say("DEBUG MODE DEACTIVATED");
            }
        }
        gameView.invalidate();
    }

    /** Applies the debug stat override to a player object. */
    private void applyDebugStats(Player player) {
        if (!BuildConfig.DEBUG) return; // release: debug stats unavailable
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
