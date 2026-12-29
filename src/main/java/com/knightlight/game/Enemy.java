package com.knightlight.game;

import java.io.Serializable;
import java.util.List;
import android.util.Log;

public class Enemy extends Character implements Serializable {
    private static final long serialVersionUID = 1L;

    private transient Dungeon dungeon;
    private transient List<Enemy> allEnemies;
    private String name;
    private String id;
    private int goldReward;
    private int experienceReward;
    private boolean isBoss;
    private boolean isDefeated;
    private EnemyType enemyType;
    
    // LEVELING SYSTEM
    private int level;
    private int originalMaxHealth;
    private int originalArmor;
    private int originalGoldReward;
    private int originalExperienceReward;
    private int originalAttack;

    public Enemy(int x, int y, Dungeon dungeon, EnemyType type, String name) {
        super(x, y, type.getBaseHealth(), type.getBaseAttack());
        this.dungeon = dungeon;
        this.enemyType = type;
        this.name = name != null ? name : type.getEmoji();
        this.id = this.name + "_" + System.nanoTime();
        this.armor = type.getBaseArmor();
        this.dodgeChance = type.getBaseDodge();
        this.criticalChance = 5;
        this.goldReward = 5 + SecureRandomUtil.nextInt(10) + (type.ordinal() * 3);
        this.experienceReward = type.getXpReward();
        this.isBoss = false;
        this.isDefeated = false;
        
        // LEVELING INITIALIZATION
        this.level = 1;
        this.originalMaxHealth = type.getBaseHealth();
        this.originalArmor = type.getBaseArmor();
        this.originalGoldReward = this.goldReward;
        this.originalExperienceReward = this.experienceReward;
        this.originalAttack = type.getBaseAttack();
        applyLevelScaling();
    }

    public Enemy(int x, int y, int maxHealth, int attack, Dungeon dungeon,
                 String name, int armor, int dodge, int critChance) {
        super(x, y, maxHealth, attack);
        this.dungeon = dungeon;
        this.enemyType = EnemyType.DRAGON;
        this.name = name != null ? name : EnemyType.DRAGON.getEmoji();
        this.id = this.name + "_" + System.nanoTime();
        this.armor = armor;
        this.dodgeChance = dodge;
        this.criticalChance = critChance;
        this.goldReward = 500;
        this.experienceReward = 500;
        this.isBoss = false;
        this.isDefeated = false;
        
        // BOSS LEVELING
        this.level = 1;
        this.originalMaxHealth = maxHealth;
        this.originalArmor = this.armor;
        this.originalGoldReward = this.goldReward;
        this.originalExperienceReward = this.experienceReward;
        this.originalAttack = attack;
        applyLevelScaling();
    }

    public void setLevel(int level) {
        this.level = Math.max(1, level);
        applyLevelScaling();
    }

    public int getLevel() {
        return level;
    }

    private void applyLevelScaling() {
        float multiplier = 1.0f + ((level - 1) * 0.15f);
        
        int prevMaxHealth = this.maxHealth;
                float hpRatio = (prevMaxHealth > 0) ? ((float) this.currentHealth / prevMaxHealth) : 1f;
                this.maxHealth = (int)(originalMaxHealth * multiplier);
                if (this.maxHealth < 1) this.maxHealth = 1;
                this.currentHealth = (hpRatio <= 0f) ? 0 : Math.max(1, Math.round(this.maxHealth * hpRatio));
        this.attack = (int)(originalAttack * multiplier);
        this.armor = Math.max(0, (int)(originalArmor * (1.0 + ((level - 1) * 0.05))));
        
        this.goldReward = (int)(originalGoldReward * (1.0 + ((level - 1) * 0.2)));
        this.experienceReward = (int)(originalExperienceReward * (1.0 + ((level - 1) * 0.25)));
    }

    /**
     * FIX #4: Move validation - prevents moving into walls or occupied tiles
     */
    public void moveToward(Character target) {
        if (target == null || dungeon == null) return;
        int targetX = target.getX(), targetY = target.getY();
        
        // Calculate direction to target
        int[] bestMove = findBestMoveTowards(targetX, targetY);
        
        if (bestMove != null) {
            int newX = x + bestMove[0];
            int newY = y + bestMove[1];
            
            // Validate destination is walkable AND not occupied by another enemy
            if (dungeon.isWalkable(newX, newY) && !isTileOccupiedByEnemy(newX, newY)) {
                this.x = newX;
                this.y = newY;
                Log.d("Enemy", name + " moved to (" + x + "," + y + ")");
            } else {
                Log.d("Enemy", name + " blocked at (" + x + "," + y + ") - destination " + 
                      (dungeon.isWalkable(newX, newY) ? "occupied" : "blocked"));
            }
        }
    }

    /**
     * FIX #5: Smart pathfinding - finds best direction toward target
     */
    private int[] findBestMoveTowards(int targetX, int targetY) {
        // Prioritize directions that reduce distance to target
        int[] priorities = prioritizeDirections(targetX, targetY);
        
        for (int dir : priorities) {
            int dx = getDxFromDirection(dir);
            int dy = getDyFromDirection(dir);
            int newX = x + dx;
            int newY = y + dy;
            
            if (dungeon != null && dungeon.isWalkable(newX, newY)) {
                if (!isTileOccupiedByEnemy(newX, newY)) {
                    return new int[]{dx, dy};
                }
            }
        }
        
        return null; // No valid move found
    }

    private int[] prioritizeDirections(int targetX, int targetY) {
        int dx = Integer.compare(targetX, x);
        int dy = Integer.compare(targetY, y);
        
        // Try diagonal first, then straight
        if (dx != 0 && dy != 0) {
            return new int[]{3, 2, 1, 4}; // diagonal, then cardinal
        }
        return new int[]{1, 2, 3, 4}; // cardinal directions only
    }

    private int getDxFromDirection(int dir) {
        // dir 1=right(+1), 2=left(-1), 3=up(0,-1), 4=down(0,+1)
        switch (dir) {
            case 1: return 1;
            case 2: return -1;
            default: return 0;
        }
    }

    private int getDyFromDirection(int dir) {
        switch (dir) {
            case 3: return -1;
            case 4: return 1;
            default: return 0;
        }
    }

    /**
     * Check if tile is occupied by another enemy
     */
    /**
     * Check if tile is occupied by another living enemy.
     * FIX: was a stub returning false, which let enemies stack.
     */
    private boolean isTileOccupiedByEnemy(int x, int y) {
        if (allEnemies == null) return false;
        for (Enemy e : allEnemies) {
            if (e != null && e != this && !e.isDead()
                    && e.getX() == x && e.getY() == y) {
                return true;
            }
        }
        return false;
    }

    public void setDefeated(boolean defeated) { this.isDefeated = defeated; }

    public void setEnemyList(List<Enemy> list) { this.allEnemies = list; }
    public String getName() { return name; }
    public String getId() { return id; }
    public int getGoldReward() { return goldReward; }
    public int getExperienceReward() { return experienceReward; }
    public boolean isDefeated() { return isDefeated || !isAlive(); }
    public boolean isDead() { return isDefeated || !isAlive(); }
    public boolean isBoss() { return isBoss; }
    public String getEmoji() { return enemyType != null ? enemyType.getEmoji() : "🐉"; }
    public EnemyType getType() { return enemyType; }

    /**
     * True when (tx,ty) lies under this enemy's drawn sprite. Scaled enemies
     * (unicorn 5x, titan 3x, epic 2x, boss 3x) cover a wider footprint, so the
     * whole sprite triggers an encounter, not only its centre tile.
     */
    public boolean occupiesTile(int tx, int ty) {
        if (tx == getX() && ty == getY()) return true;
        float scale = this.isBoss ? 3f : (enemyType != null ? enemyType.getRenderScale() : 1f);
        int half = Math.round(scale * 0.425f);
        if (half <= 0) return false;
        return Math.abs(tx - getX()) <= half && Math.abs(ty - getY()) <= half;
    }
    public void setBoss(boolean boss) { this.isBoss = boss; }
    public void setDungeon(Dungeon dungeon) { this.dungeon = dungeon; }
    
    @Override
    public String toString() {
        return name + " (Lvl " + level + ") HP:" + currentHealth + "/" + maxHealth + " ATK:" + attack;
    }
}
