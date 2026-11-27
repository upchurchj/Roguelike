package com.knightlight.game;

import java.io.Serializable;
import android.util.Log;

public class Player implements Serializable {
    private static final long serialVersionUID = 1L;

    private int x;
    private int y;
    private int maxHealth;
    private int currentHealth;
    private int goldCollected;
    private int healthPotions;

    // RPG progression layer
    private String name;
    private int level;
    private int experience;
    private int baseAttack;
    private int baseDefense;
    private InventorySystem inventory;

    public Player(int startX, int startY) {
        this("Knight", startX, startY);
    }

    public Player(String name, int startX, int startY) {
        if (startX < 0 || startY < 0) {
            Log.w("Player", "Negative starting position: (" + startX + ", " + startY + ")");
            throw new IllegalArgumentException("Negative coordinates not allowed");
        }
        this.x = startX;
        this.y = startY;
        this.name = (name == null || name.trim().isEmpty()) ? "Knight" : name.trim();
        this.maxHealth = 30;
        this.currentHealth = maxHealth;
        this.goldCollected = 0;
        this.healthPotions = 3;
        this.level = 1;
        this.experience = 0;
        this.baseAttack = 5;
        this.baseDefense = 1;
        this.inventory = new InventorySystem();
    }

    // ===== Position =====
    public synchronized void move(int dx, int dy) { x += dx; y += dy; }
    public synchronized void setPosition(int newX, int newY) { x = newX; y = newY; }
    public synchronized int getX() { return x; }
    public synchronized int getY() { return y; }

    // ===== Health =====
    public synchronized int getHealth() { return currentHealth; }
    public synchronized int getCurrentHealth() { return currentHealth; }
    public synchronized int getMaxHealth() { return maxHealth; }
    public synchronized void takeDamage(int damage) { currentHealth = Math.max(0, currentHealth - damage); }
    public synchronized void heal(int amount) { currentHealth = Math.min(currentHealth + amount, maxHealth); }
    public synchronized void setHealth(int health) {
        if (health < 0) currentHealth = 0;
        else if (health > maxHealth) currentHealth = maxHealth;
        else currentHealth = health;
    }
    public synchronized boolean isAlive() { return currentHealth > 0; }

    // ===== Gold =====
    public synchronized void addGold(int amount) {
        if (amount < 0) { Log.w("Player", "addGold called with negative amount: " + amount); return; }
        goldCollected += amount;
    }
    public synchronized int getGold() { return goldCollected; }
    public synchronized int getGoldCollected() { return goldCollected; }
    public synchronized void setGoldCollected(int gold) { goldCollected = Math.max(0, gold); }

    // ===== Potions =====
    public synchronized int getHealthPotions() { return healthPotions; }
    public synchronized boolean usePotion() {
        if (healthPotions > 0) {
            healthPotions--;
            currentHealth = Math.min(currentHealth + 15, maxHealth);
            return true;
        }
        return false;
    }

    // ===== RPG progression =====
    public synchronized String getName() { return name; }
    public synchronized void setName(String newName) {
        if (newName != null && !newName.trim().isEmpty()) this.name = newName.trim();
    }
    public synchronized int getLevel() { return level; }
    public synchronized void setLevel(int newLevel) {
        if (newLevel >= 1) this.level = newLevel;
    }
    public synchronized int getExperience() { return experience; }
    public synchronized void setExperience(int xp) { this.experience = Math.max(0, xp); }
    public synchronized int getAttack() { return baseAttack; }
    public synchronized void setAttack(int attack) { this.baseAttack = Math.max(0, attack); }
    public synchronized int getDefense() { return baseDefense; }
    public synchronized void setDefense(int defense) { this.baseDefense = Math.max(0, defense); }

    public synchronized void addExperience(int xp) {
        if (xp <= 0) return;
        experience += xp;
        Log.d("Player", "Gained " + xp + " XP (total " + experience + ")");
        while (experience >= getXpToNextLevel()) {
            experience -= getXpToNextLevel();
            level++;
            maxHealth += 10;
            currentHealth = maxHealth; // full heal on level-up
            Log.d("Player", "Level up! Now level " + level + ", max HP " + maxHealth);
        }
    }
    public synchronized int getXpToNextLevel() { return level * 100; }

    // ===== Inventory / equipment =====
    public synchronized InventorySystem getInventory() { return inventory; }
    public synchronized Equipment getMainHandEquipment() { return inventory.getEquippedWeapon(); }
    public synchronized Equipment getOffHandEquipment() { return inventory.getEquippedRing(); }
    public synchronized Equipment getArmorEquipment() { return inventory.getEquippedArmor(); }

    public synchronized void reset() {
        currentHealth = maxHealth;
        goldCollected = 0;
        healthPotions = 3;
        Log.d("Player", "Player reset to initial state");
    }
}
