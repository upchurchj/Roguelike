// KL-STAIRS-FIX
package com.knightlight.game;

import android.util.Log;
import java.io.Serializable;

public class Battle implements Serializable {
    private static final long serialVersionUID = 2L;
    private static final String TAG = "Battle";

    public enum State {
        PLAYER_TURN, ENEMY_TURN, VICTORY, DEFEAT, FLED
    }

    public enum Action {
        ATTACK, USE_POTION, RUN, DEFEND
    }

    private Player player;
    private Enemy enemy;
    private transient CombatSystem combatSystem;
    private transient Dungeon dungeon;
    private State state;
    private String lastMessage;
    private final transient Object stateLock = new Object();
    private static final float DEFEND_DAMAGE_MULTIPLIER = 0.5f;
    private transient boolean defending;

    public Battle(Player player, Enemy enemy) {
        this(player, enemy, null);
    }

    public Battle(Player player, Enemy enemy, Dungeon dungeon) {
        if (player == null) {
            throw new IllegalArgumentException("Player cannot be null");
        }
        if (enemy == null) {
            throw new IllegalArgumentException("Enemy cannot be null");
        }
        this.player = player;
        this.enemy = enemy;
        this.dungeon = dungeon;
        this.combatSystem = new CombatSystem(player, enemy);
        this.state = State.PLAYER_TURN;
        this.lastMessage = "Battle started! " + enemy.getName() + " appears!";
        Log.d(TAG, "Battle init: Player Lvl " + player.getLevel()
            + " vs " + enemy.getName() + " HP:" + enemy.getCurrentHealth());
    }

    public Object readResolve() {
        if (player != null && enemy != null) {
            this.combatSystem = new CombatSystem(player, enemy);
            if (this.state == null) {
                this.state = State.PLAYER_TURN;
            }
            if (this.lastMessage == null) {
                this.lastMessage = "Battle resumed.";
            }
        } else {
            Log.w(TAG, "readResolve: null player/enemy, marking battle ended");
            this.state = State.VICTORY;
        }
        return this;
    }

    public Player getPlayer() { return player; }
    public Enemy getEnemy() { return enemy; }
    public Dungeon getDungeon() { return dungeon; }
    public void setDungeon(Dungeon dungeon) { this.dungeon = dungeon; }

    public State getState() {
        synchronized (stateLock) {
            return state;
        }
    }

    public String getLastMessage() {
        synchronized (stateLock) {
            return lastMessage;
        }
    }

    public CombatSystem getCombatSystem() { return combatSystem; }

    public void playerAction(Action action) {
        switch (action) {
            case ATTACK:
                playerAttack();
                break;
            case USE_POTION:
                playerUsePotion();
                break;
            case RUN:
                playerRun();
                break;
            case DEFEND:
                playerDefend();
                break;
        }
    }

    public void playerAttack() {
        if (getState() != State.PLAYER_TURN) {
            Log.w(TAG, "playerAttack called outside PLAYER_TURN");
            return;
        }
        combatSystem.playerAttack();

        if (enemy.isDefeated() || enemy.getCurrentHealth() <= 0) {
            if (dungeon != null) {
                int enemyX = enemy.getX();
                int enemyY = enemy.getY();
                Log.d(TAG, "Removing defeated enemy from grid at (" + enemyX + "," + enemyY + ")");
                // Only clear a boss tile; never erase stairs or other special tiles.
                if (dungeon.getTile(enemyX, enemyY) == Dungeon.TILE_BOSS) {
                    dungeon.setTile(enemyX, enemyY, Dungeon.TILE_FLOOR);
                }
            }
            setState(State.VICTORY, "Victory! " + enemy.getName() + " defeated!");
        } else {
            setState(State.ENEMY_TURN, enemy.getName() + " prepares to strike...");
        }
    }

    public void playerDefend() {
        if (getState() != State.PLAYER_TURN) {
            Log.w(TAG, "playerDefend called outside PLAYER_TURN");
            return;
        }
        defending = true;
        setState(State.ENEMY_TURN, "Player braces for impact!");
    }

    public void playerRun() {
        if (getState() != State.PLAYER_TURN) {
            Log.w(TAG, "playerRun called outside PLAYER_TURN");
            return;
        }
        // FIXED: flee rate from GameBalance instead of a hardcoded 0.40
        boolean fled = SecureRandomUtil.chance(GameBalance.FLEE_SUCCESS_RATE);
        if (fled) {
            setState(State.FLED, "Successfully escaped!");
        } else {
            setState(State.ENEMY_TURN, "Failed to escape! " + enemy.getName() + " attacks!");
        }
    }

    public void playerUsePotion() {
        if (getState() != State.PLAYER_TURN) {
            Log.w(TAG, "playerUsePotion called outside PLAYER_TURN");
            return;
        }
        boolean used = player.usePotion();
        if (used) {
            setState(State.ENEMY_TURN, "Player healed! " + enemy.getName() + " approaches...");
        } else {
            synchronized (stateLock) {
                lastMessage = "Already at full health!";
            }
        }
    }

    public void enemyTurn() {
        if (getState() != State.ENEMY_TURN) {
            Log.w(TAG, "enemyTurn called outside ENEMY_TURN");
            return;
        }
        if (enemy.getCurrentHealth() <= 0 || enemy.isDefeated()) {
            if (dungeon != null) {
                int ex = enemy.getX(), ey = enemy.getY();
                // Only clear a boss tile; never erase stairs or other special tiles.
                if (dungeon.getTile(ex, ey) == Dungeon.TILE_BOSS) {
                    dungeon.setTile(ex, ey, Dungeon.TILE_FLOOR);
                }
            }
            setState(State.VICTORY, enemy.getName() + " has fallen!");
            return;
        }

        boolean wasDefending = defending;
        defending = false;
        combatSystem.enemyAttack(wasDefending ? DEFEND_DAMAGE_MULTIPLIER : 1.0f);

        if (player.getCurrentHealth() <= 0) {
            setState(State.DEFEAT, "You have been defeated...");
        } else {
            setState(State.PLAYER_TURN, "Your move.");
        }
    }

    public boolean isOver() {
        State s = getState();
        return s == State.VICTORY || s == State.DEFEAT || s == State.FLED;
    }

    private void setState(State newState, String message) {
        synchronized (stateLock) {
            if (state == State.VICTORY || state == State.DEFEAT || state == State.FLED) {
                Log.w(TAG, "Ignoring transition from terminal state " + state + " to " + newState);
                return;
            }
            this.state = newState;
            this.lastMessage = message;
        }
    }
}
