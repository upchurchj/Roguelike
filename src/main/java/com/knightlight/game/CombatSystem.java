// KL-QOL-FIX
package com.knightlight.game;

import android.util.Log;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Crit/dodge chances read from the acting entity; caps live in GameBalance.
 * FIXED: awardRewards clamps floor, never returns early leaving the
 * player unrewarded, and logs one clear loot outcome per drop.
 */
public class CombatSystem {
    private static final String TAG = "CombatSystem";

    private volatile LootTable lootTable;

    private Player player;
    private Enemy enemy;
    private final List<String> combatLog;
    private volatile String lastLogEntry;

    public CombatSystem(Player player, Enemy enemy) {
        this(player, enemy, null);
    }

    public CombatSystem(Player player, Enemy enemy, LootTable lootTable) {
        if (player == null) {
            throw new IllegalArgumentException("Player cannot be null");
        }
        if (enemy == null) {
            throw new IllegalArgumentException("Enemy cannot be null");
        }
        this.player = player;
        this.enemy = enemy;
        this.lootTable = lootTable;
        this.combatLog = new CopyOnWriteArrayList<>();
        this.lastLogEntry = "";

        if (this.lootTable == null) {
            this.lootTable = LootTable.getInstance();
            Log.d(TAG, "✅ Auto-connected LootTable singleton in constructor");
        }

        Log.d(TAG, "CombatSystem initialized: " + player.getName() + " vs " + enemy.getName()
              + " | LootTable: " + (this.lootTable != null ? "YES" : "NO"));
    }

    public void setLootTable(LootTable lootTable) {
        this.lootTable = (lootTable != null) ? lootTable : LootTable.getInstance();
    }

    public String getLastLogEntry() { return lastLogEntry; }
    public List<String> getCombatLog() { return Collections.unmodifiableList(new ArrayList<>(combatLog)); }
    public Enemy getEnemy() { return enemy; }

    private void appendLog(String message) {
        if (message == null || message.isEmpty()) return;
        combatLog.add(message);
        lastLogEntry = message;
    }

    public void playerAttack() {
        if (player == null || enemy == null) {
            Log.w(TAG, "playerAttack called with null player or enemy");
            return;
        }

        // getAttack()/getArmor() already include equipped gear bonuses
        int playerAttackVal = player.getAttack();
        int enemyDefense = enemy.getArmor();

        if (SecureRandomUtil.chance(enemy.getDodgeChance() / 100.0)) {
            appendLog("Enemy dodges!");
            return;
        }
        int damage = calculateDamage(playerAttackVal, enemyDefense);
        boolean isCritical = SecureRandomUtil.chance(player.getCriticalChance() / 100.0);

        if (isCritical) {
            damage *= 2;
            appendLog("CRITICAL HIT! " + damage + " damage to " + enemy.getName());
        } else {
            appendLog("Player attacks " + enemy.getName() + " for " + damage + " damage");
        }

        enemy.takeDamage(damage);
        if (player.getLifeStealChance() > 0 && damage > 0) {
            int before = player.getCurrentHealth();
            int lsCap = Math.max(1, player.getMaxHealth() * GameBalance.LIFESTEAL_HEAL_CAP_PERCENT / 100);
            int lsHeal = Math.min(lsCap, damage * player.getLifeStealChance() / 100);
            player.heal(Math.max(1, lsHeal));
            int gained = player.getCurrentHealth() - before;
            if (gained > 0) appendLog("\uD83E\uDE78 Life Steal healed " + gained + " HP");
        }
        if (enemy.getCurrentHealth() <= 0) {
            enemy.setDefeated(true);
            appendLog(enemy.getName() + " has been defeated!");
        }
    }

    public void enemyAttack() { enemyAttack(1.0f); }

    public void enemyAttack(float damageMultiplier) {
        if (player == null || enemy == null) {
            Log.w(TAG, "enemyAttack called with null player or enemy");
            return;
        }
        if (enemy.getCurrentHealth() <= 0 || !enemy.isAlive()) {
            Log.w(TAG, "enemyAttack called on dead enemy");
            return;
        }

        if (SecureRandomUtil.chance(player.getDodgeChance() / 100.0)) {
            appendLog("You dodge!");
            return;
        }
        int damage = calculateDamage(enemy.getAttack(), player.getArmor());
        boolean isCritical = SecureRandomUtil.chance(enemy.getCriticalChance() / 100.0);
        if (isCritical) damage *= 2;
        if (damageMultiplier != 1.0f) {
            damage = Math.max(1, Math.round(damage * damageMultiplier));
        }

        if (isCritical) {
            appendLog("CRITICAL! " + enemy.getName() + " strikes for " + damage + "!");
        } else {
            appendLog(enemy.getName() + " attacks for " + damage + " damage");
        }

        player.takeDamage(damage);
        if (player.getCurrentHealth() <= 0) {
            appendLog("Player has been defeated!");
        }
    }

    private int calculateDamage(int attack, int defense) {
        int base;
        if (GameBalance.MITIGATION_K > 0.0) {
            double eff = defense * GameBalance.DEFENSE_REDUCTION_MULTIPLIER;
            base = (int) Math.round(attack * GameBalance.MITIGATION_K / (GameBalance.MITIGATION_K + eff));
        } else {
            base = attack - (int) (defense * GameBalance.DEFENSE_REDUCTION_MULTIPLIER);
        }
        int spread = Math.max(1, Math.abs(base) / 4);
        int variance = SecureRandomUtil.nextInt(spread * 2 + 1) - spread; // -25% .. +25%
        return Math.max(1, base + variance);
    }

    public void awardRewards(Player player) {
        awardRewards(player, 1);
    }

    /**
     * Awards XP, gold, and loot for defeating this battle's enemy.
     * LOOT_DROP_CHANCE is honored unless DEBUG_FORCE_LOOT is true or the
     * enemy is a boss (guaranteed drop).
     */
    public void awardRewards(Player player, int floorNumber) {
        if (player == null || enemy == null) {
            Log.w(TAG, "awardRewards called with null player or enemy");
            return;
        }

        int floor = Math.max(1, Math.min(floorNumber, 99));

        // --- XP ---
        int scaledXp = enemy.getExperienceReward() + (floor * 10);
        int gold = enemy.getGoldReward();

        Log.d(TAG, "=== AWARDING REWARDS === Enemy: " + enemy.getName()
              + " | XP=" + scaledXp + " | Gold=" + gold + " | Floor=" + floor);

        int levelsGained = player.addExperience(scaledXp);
        player.addGold(gold);

        appendLog("+" + scaledXp + " XP, +" + gold + " gold");
        if (levelsGained > 0) {
            appendLog("⬆️ LEVEL UP! Now level " + player.getLevel());
        }

        // Prism shard from unicorn (special drop)
        if (enemy.getType() != null && enemy.getType().isSpecialDrop()) {
            int piece = MetaProgression.grantPrismShard();
            if (piece > 0) {
                Equipment shardItem = Equipment.generateArtifact(piece);
                InventorySystem invForShard = player.getInventory();
                boolean shardAdded = invForShard != null
                        && invForShard.addEquipmentWithAutoEquip(shardItem);
                if (!shardAdded) player.addPendingLoot(shardItem);
                player.recalculateStatsFromEquipment();
                appendLog("🌟 Prism Shard " + piece + "/3 obtained!"
                        + (shardAdded ? "" : " (bag full - queued)"));

                if (MainActivity.getInstance() != null && MainActivity.getInstance().getGame() != null) {
                    MainActivity.getInstance().getGame().setPickupMessage(
                        "\uD83C\uDF1F Prism Shard " + piece + "/3 obtained!"
                        + (shardAdded ? "" : " (bag full - queued)"));
                }
            } else {
                MetaProgression.grantPrismKey();
                appendLog("🔑 Prism Shards complete — Prism Key obtained (keys: "
                        + MetaProgression.getPrismKeyCount() + ")");

                if (MainActivity.getInstance() != null && MainActivity.getInstance().getGame() != null) {
                    MainActivity.getInstance().getGame().setPickupMessage(
                        "\uD83D\uDD11 Prism Key obtained (keys: "
                        + MetaProgression.getPrismKeyCount() + ")");
                }
            }
        }

        // --- Loot ---
        if (lootTable == null) {
            lootTable = LootTable.getInstance();
        }
        if (lootTable == null) {
            Log.e(TAG, "❌ LootTable unavailable — skipping loot");
            return;
        }

        boolean shouldDrop = enemy.isBoss()
                || GameBalance.DEBUG_FORCE_LOOT
                || SecureRandomUtil.chance(GameBalance.LOOT_DROP_CHANCE);

        if (!shouldDrop) {
            Log.d(TAG, "No loot (drop chance " + GameBalance.LOOT_DROP_CHANCE + ")");
            return;
        }

        Equipment item = null;
        try {
            item = lootTable.generateLoot(floor, 0.5, player.getRarityDropBonus(),
                    LootTable.qualityShiftFor(enemy != null ? enemy.getType() : null));
        } catch (Exception e) {
            Log.e(TAG, "generateLoot() threw exception: " + e.getMessage(), e);
        }
        if (item == null) {
            item = new Equipment("Rusty Sword", ItemType.WEAPON, Rarity.COMMON);
        }

        Log.d(TAG, "Generated loot: " + item.getName() + " [" + item.getRarity() + "]");

        InventorySystem playerInv = player.getInventory();
        if (playerInv == null) {
            playerInv = new InventorySystem();
            player.setInventory(playerInv);
        }

        boolean added = playerInv.addEquipmentWithAutoEquip(item);
        if (added) {
            boolean wasEquipped = playerInv.getEquipped(item.getType()) == item;
            appendLog("💎 Found " + item.getName() + " (" + item.getRarity() + ")!");
            if (wasEquipped) {
                appendLog("✨ AUTO-EQUIPPED to " + item.getType().getDisplayName() + " slot!");
            } else {
                appendLog("📦 Added to backpack");
            }
            player.recalculateStatsFromEquipment();
        } else {
            appendLog("📦 Inventory full! " + item.getName() + " queued.");
            player.addPendingLoot(item);
        }

        Log.d(TAG, "=== REWARDS DONE === Lvl=" + player.getLevel()
              + " XP=" + player.getExperience() + " Gold=" + player.getGoldCollected()
              + " | Backpack=" + playerInv.getItemCount()
              + " Equipped=" + playerInv.getEquippedItems().size()
              + " Pending=" + player.getPendingLoot().size());
    }

    public boolean isVictory() {
        if (enemy == null) return false;
        return (enemy.getCurrentHealth() <= 0) || !enemy.isAlive();
    }
}
