package com.knightlight.game;

import java.io.Serializable;
import android.util.Log;

public class Enemy implements Serializable {
    private static final long serialVersionUID = 1L;

    private int x;
    private int y;
    private int health;
    private int maxHealth;
    private int attackPower;
    private transient Dungeon dungeon;
    private boolean boss;
    private static int nextId = 0;
    private final int enemyId;
    private boolean isDead;

    // Identity and RPG stats
    private String name;
    private int level;
    private int defense;
    private int experienceReward;

    public Enemy(int x, int y, int health, int attackPower, Dungeon dungeon) {
        this("Monster", 1, x, y, health, attackPower, 1, 20, dungeon);
    }

    public Enemy(String name, int level, int x, int y, int health, int attackPower,
                 int defense, int experienceReward, Dungeon dungeon) {
        this.name = (name == null || name.trim().isEmpty()) ? "Monster" : name.trim();
        this.level = Math.max(1, level);
        this.x = x;
        this.y = y;
        this.health = health;
        this.maxHealth = health;
        this.attackPower = attackPower;
        this.defense = Math.max(0, defense);
        this.experienceReward = Math.max(0, experienceReward);
        this.dungeon = dungeon;
        this.boss = false;
        this.enemyId = nextId++;
        this.isDead = false;
    }

    public synchronized int getX() { return x; }
    public synchronized int getY() { return y; }
    public synchronized int getHealth() { return health; }
    public synchronized int getMaxHealth() { return maxHealth; }
    public synchronized int getAttack() { return attackPower; }
    public int getGoldReward() { return boss ? 100 : 25; }
    public synchronized boolean isAlive() { return health > 0; }
    public boolean isBoss() { return boss; }
    public synchronized int getEnemyId() { return enemyId; }
    public synchronized boolean isDead() { return isDead; }
    public synchronized void setDead(boolean dead) { this.isDead = dead; }

    public synchronized String getName() { return name; }
    public synchronized void setName(String newName) {
        if (newName != null && !newName.trim().isEmpty()) this.name = newName.trim();
    }
    public synchronized int getLevel() { return level; }
    public synchronized void setLevel(int newLevel) { if (newLevel >= 1) this.level = newLevel; }
    public synchronized int getDefense() { return defense; }
    public synchronized void setDefense(int def) { this.defense = Math.max(0, def); }
    public synchronized int getExperienceReward() { return experienceReward; }
    public synchronized void setExperienceReward(int xp) { this.experienceReward = Math.max(0, xp); }

    public static Enemy createBoss(int x, int y, Dungeon dungeon) {
        Enemy boss = new Enemy("Boss", 5, x, y, 50, 5, 3, 100, dungeon);
        boss.boss = true;
        return boss;
    }

    public synchronized void takeDamage(int damage) {
        health = Math.max(0, health - damage);
    }

    public synchronized void moveToward(Player player) {
        if (player == null || dungeon == null) {
            Log.w("Enemy", "moveToward called with null player or dungeon");
            return;
        }
        int playerX = player.getX();
        int playerY = player.getY();
        if (x < playerX && dungeon.isWalkable(x + 1, y)) x++;
        else if (x > playerX && dungeon.isWalkable(x - 1, y)) x--;
        else if (y < playerY && dungeon.isWalkable(x, y + 1)) y++;
        else if (y > playerY && dungeon.isWalkable(x, y - 1)) y--;
    }
}
