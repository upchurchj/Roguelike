package com.knightlight.game;

import java.util.List;

import android.util.Log;
import android.widget.Toast;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.os.BundleCompat;

public class BattleActivity extends AppCompatActivity {
    private static final String EXTRA_PLAYER = "player";
    private static final String EXTRA_ENEMY = "enemy";
    private static final long TURN_DELAY_MS = 1000;
    private static final long RESULT_DELAY_MS = 2000;
    private static final String TAG = "BattleActivity";

    private Battle battle;
    private BattleView battleView;
    private Player player;
    private Enemy enemy;
    private Dungeon dungeon;
    private Handler handler;
    private boolean isDestroyed = false;
    private Button btnAttack, btnHeal, btnDefend, btnFlee;
    private CombatSystem combatSystem;
    private int floorNumber;
    private boolean resultShown = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_battle);

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        applyWindowInsets();

        battleView = findViewById(R.id.battle_view);

        if (battleView == null) {
            Log.e(TAG, "BattleView not found in layout");
            finish();
            return;
        }
        handler = new Handler(Looper.getMainLooper());

        Intent intent = getIntent();
        Bundle extras = intent.getExtras();
        if (extras != null) {
            player = BundleCompat.getSerializable(extras, EXTRA_PLAYER, Player.class);
            enemy = BundleCompat.getSerializable(extras, EXTRA_ENEMY, Enemy.class);
            floorNumber = extras.getInt("floor_number", 1);
        }

        if (player != null && enemy != null) {
            if (MainActivity.getInstance() != null && MainActivity.getInstance().getGame() != null) {
                dungeon = MainActivity.getInstance().getGame().getDungeon();
            }

            battle = new Battle(player, enemy, dungeon);
            battleView.setBattle(battle);
            // Placeholder drawables (player_battle.xml / enemy_battle.xml) are flat
            // coloured rectangles, so we skip loading them and let BattleView use
            // its emoji fallback. When real PNG art is added, restore:
            // battleView.loadImages(R.drawable.player_battle, R.drawable.enemy_battle);

            combatSystem = battle.getCombatSystem();

            Log.d(TAG, "✅ Battle started: " + enemy.getName() + " | Floor: " + floorNumber);
        } else {
            Log.e(TAG, "Missing player or enemy - finishing battle activity");
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        btnAttack = findViewById(R.id.btnAttack);
        btnHeal = findViewById(R.id.btnHeal);
        btnDefend = findViewById(R.id.btnDefend);
        btnFlee = findViewById(R.id.btnFlee);

        if (btnAttack != null) { btnAttack.setOnClickListener(v -> playerAction(Battle.Action.ATTACK)); }
        if (btnHeal != null) { btnHeal.setOnClickListener(v -> playerAction(Battle.Action.USE_POTION)); }
        if (btnDefend != null) { btnDefend.setOnClickListener(v -> playerAction(Battle.Action.DEFEND)); }
        if (btnFlee != null) { btnFlee.setOnClickListener(v -> playerAction(Battle.Action.RUN)); }
    }

    /** Pad the root layout by the system-bar insets so content clears the status/nav bars. */
    private void applyWindowInsets() {
        final View root = findViewById(R.id.battleRoot);
        if (root == null) return;
        final int basePad = Math.round(8 * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(basePad + bars.left, basePad + bars.top,
                    basePad + bars.right, basePad + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        isDestroyed = true;
        handler.removeCallbacksAndMessages(null);
    }

    public void playerAction(Battle.Action action) {
        if (battle == null || isDestroyed) {
            Log.w(TAG, "playerAction: battle is null or activity destroyed");
            return;
        }
        Log.d(TAG, "Player action: " + action);
        if (isBattleOver()) { Log.d(TAG, "Ignoring action, battle already over"); return; }
        battle.playerAction(action);
        battleView.invalidate();
        if (isBattleOver()) {
            handler.postDelayed(this::showBattleResult, RESULT_DELAY_MS);
            return;
        }
        handler.postDelayed(this::processTurn, TURN_DELAY_MS);
    }

    private void processTurn() {
        if (battle == null || isDestroyed) { return; }
        Log.d(TAG, "Processing enemy turn");
        battle.enemyTurn();
        battleView.invalidate();
        if (isBattleOver()) {
            Log.d(TAG, "Battle over after enemy action");
            handler.postDelayed(this::showBattleResult, RESULT_DELAY_MS);
        }
    }

    private boolean isBattleOver() {
        if (battle == null) return false;
        Battle.State state = battle.getState();
        return state == Battle.State.VICTORY || state == Battle.State.DEFEAT || state == Battle.State.FLED;
    }

    private void showBattleResult() {
        Log.d(TAG, "Showing battle result");
        if (isDestroyed) return;
        if (resultShown) { Log.d(TAG, "Duplicate showBattleResult ignored"); return; }
        resultShown = true;

        if (battle == null || player == null || enemy == null) {
            Log.e(TAG, "showBattleResult: null state detected");
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        Battle.State state = battle.getState();
        boolean battleWon = state == Battle.State.VICTORY;
        StringBuilder lootMsg = new StringBuilder();

        Log.d(TAG, "Battle result: " + state + " | Won=" + battleWon);

        if (battleWon && combatSystem != null) {
            // FIXED: always trust the DungeonManager floor when reachable;
            // the old goldReward/10+1 guess wildly misleveled loot.
            int actualFloor = floorNumber;
            if (MainActivity.getInstance() != null
                    && MainActivity.getInstance().getGame() != null
                    && MainActivity.getInstance().getGame().getDungeonManager() != null) {
                try {
                    actualFloor = MainActivity.getInstance().getGame().getDungeonManager().getCurrentFloor();
                } catch (Exception e) {
                    Log.w(TAG, "DungeonManager.getCurrentFloor() failed, using intent floor: " + e.getMessage());
                    actualFloor = Math.max(1, floorNumber);
                }
            }

            Log.d(TAG, "Calling awardRewards with floor: " + actualFloor);
            combatSystem.awardRewards(player, actualFloor);

            // Loot lines are collected into one message, shown inline on the main screen.
            List<String> log = combatSystem.getCombatLog();
            for (String entry : log) {
                if (entry.contains("Found") || entry.contains("Prism")) {
                    String clean = entry.replace("\uD83D\uDC8E", "").trim();
                    if (lootMsg.length() > 0) lootMsg.append("  \u2022  ");
                    lootMsg.append(clean);
                }
            }

            if (enemy.isBoss() && MainActivity.getInstance() != null) {
                int nextFloor = actualFloor + 1;
                Log.d(TAG, "🐉 BOSS DEFEATED! Stairs now lead to floor " + nextFloor);
                if (lootMsg.length() > 0) lootMsg.append("  \u2022  ");
                lootMsg.append("\uD83D\uDC09 BOSS DEFEATED! Find the \uD83D\uDEAA stairs to descend to Floor ")
                        .append(nextFloor);
            }
        } else if (!battleWon) {
            Log.d(TAG, "Defeat or flee: No rewards given");
        }

        Intent resultIntent = new Intent();
        if (lootMsg.length() > 0) resultIntent.putExtra("lootMessage", lootMsg.toString());
        resultIntent.putExtra("enemyId", enemy.getId());
        resultIntent.putExtra("updatedPlayer", player);
        resultIntent.putExtra("battleWon", battleWon);

        setResult(RESULT_OK, resultIntent);
        finish();
    }
}
