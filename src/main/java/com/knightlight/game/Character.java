package com.knightlight.game;

import java.io.Serializable;

public class Character implements Serializable {
    private static final long serialVersionUID = 1L;

    protected int x;
    protected int y;
    protected int maxHealth;
    protected int currentHealth;
    protected int attack;
    protected int armor;
    protected int dodgeChance;
    protected int criticalChance;
    protected int lifeStealChance;
    protected int rarityDropBonus;

    public Character(int x, int y, int maxHealth, int attack) {
        this.x = x;
        this.y = y;
        this.maxHealth = maxHealth;
        this.currentHealth = maxHealth;
        this.attack = attack;
        this.armor = 0;
        this.dodgeChance = 0;
        this.criticalChance = 0;
        this.lifeStealChance = 0;
        this.rarityDropBonus = 0;
    }

    public int getX() { return x; }
    public int getY() { return y; }
    public void setX(int x) { this.x = x; }
    public void setY(int y) { this.y = y; }

    public int getCurrentHealth() { return currentHealth; }
    public void setCurrentHealth(int health) { this.currentHealth = Math.max(0, Math.min(health, maxHealth)); }
    public int getHealth() { return currentHealth; }
    public int getMaxHealth() { return maxHealth; }
    public void setMaxHealth(int maxHealth) {
        this.maxHealth = Math.max(1, maxHealth);
        this.currentHealth = Math.min(this.currentHealth, this.maxHealth);
    }

    public int getAttack() { return attack; }
    public void setAttack(int attack) { this.attack = attack; }

    public int getArmor() { return armor; }
    public void setArmor(int armor) { this.armor = armor; }

    public int getDodgeChance() { return dodgeChance; }
    public void setDodgeChance(int dodge) { this.dodgeChance = dodge; }

    public int getCriticalChance() { return criticalChance; }
    public void setCriticalChance(int crit) { this.criticalChance = crit; }

    public int getLifeStealChance() { return lifeStealChance; }
    public void setLifeStealChance(int v) { this.lifeStealChance = v; }

    public int getRarityDropBonus() { return rarityDropBonus; }
    public void setRarityDropBonus(int v) { this.rarityDropBonus = v; }

    public void takeDamage(int damage) { this.currentHealth = Math.max(0, currentHealth - damage); }
    public void heal(int amount) { this.currentHealth = Math.min(maxHealth, currentHealth + amount); }
    public boolean isAlive() { return currentHealth > 0; }
}
