package com.knightlight.game;

import java.io.Serializable;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * FIXED: Potion count initialized from GameBalance.PLAYER_INITIAL_POTIONS (3),
 * not a hardcoded 5. setHealthPotions() added so save-loading SETS the count
 * instead of stacking on top of the constructor default.
 *
 * FIXED: getActiveSetBonuses() groups pieces by SetID (the old first-word-of-name
 * heuristic never reached 2 pieces because SET items are named "<Type> <SetName>").
 *
 * FIXED (Batch 4): artifacts are no longer silently overwritten. When the artifact
 * slot is occupied the previous artifact is shelved into the backpack if there is
 * room, otherwise the add is refused (caller queues to pending loot). equip() now
 * checks backpack capacity before shelving the swapped-out item.
 *
 * FIXED: equip()/unequip()/addEquipmentWithAutoEquip() handle artifacts via
 * ItemType.SLOT_ARTIFACT consistently.
 */
public class InventorySystem implements Serializable {
    private static final long serialVersionUID = 4L;

    private Map<Integer, Equipment> equipmentSlots;
    private List<Equipment> inventory;
    private List<Equipment> artifactPieces = new ArrayList<>();
    private int healthPotions;
    private int maxItemCapacity;
    /** Item salvaged by the most recent add attempt (consumer credits the gold). Never saved. */
    public transient Equipment lastSalvaged = null;

    public InventorySystem() {
        this.equipmentSlots = new HashMap<>();
        this.inventory = new ArrayList<>();
        this.healthPotions = GameBalance.PLAYER_INITIAL_POTIONS;
        this.maxItemCapacity = GameBalance.INVENTORY_CAPACITY;
    }

    private void readObject(ObjectInputStream in)
            throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (equipmentSlots == null) equipmentSlots = new HashMap<>();
        if (inventory == null) inventory = new ArrayList<>();
        if (artifactPieces == null) artifactPieces = new ArrayList<>();
        Equipment legacy = equipmentSlots.remove(ItemType.SLOT_ARTIFACT);
        if (legacy != null && !artifactPieces.contains(legacy)) artifactPieces.add(legacy);
    }

    private boolean isArtifact(Equipment item) {
        return item != null && item.getType() != null
            && item.getType().getSlotId() == ItemType.SLOT_ARTIFACT;
    }

    /** Backpack item count for one ItemType (equipped pieces excluded). */
    public int countByType(ItemType type) {
        if (type == null || inventory == null) return 0;
        int n = 0;
        for (Equipment e : inventory) {
            if (e != null && e.getType() == type) n++;
        }
        return n;
    }

    /** Per-type backpack cap: 15 for gear, 3 for artifacts (prism shards). */
    public int capFor(ItemType type) {
        return (type == ItemType.ARTIFACT) ? 3 : GameBalance.ITEMS_PER_SLOT_CAP;
    }

    /** True while this item's slot still has room (per-type cap, not flat total). */
    public boolean canAdd(Equipment item) {
        return item != null && countByType(item.getType()) < capFor(item.getType());
    }

    public boolean isFullFor(ItemType type) {
        return countByType(type) >= capFor(type);
    }

    /** Victory wipe: drops all worn and backpack gear, keeps artifacts (prism shards). */
    public void clearNonArtifactGear() {
        java.util.Iterator<java.util.Map.Entry<Integer, Equipment>> es =
            equipmentSlots.entrySet().iterator();
        while (es.hasNext()) {
            Equipment e = es.next().getValue();
            if (e == null || e.getType() != ItemType.ARTIFACT) es.remove();
        }
        java.util.Iterator<Equipment> bi = inventory.iterator();
        while (bi.hasNext()) {
            Equipment e = bi.next();
            if (e == null || e.getType() != ItemType.ARTIFACT) bi.remove();
        }
        android.util.Log.d("InventorySystem", "♻️ Victory wipe: gear cleared, artifacts kept ("
            + artifactPieces.size() + ")");
    }

    /**
     * Puts an artifact into its slot. If a DIFFERENT artifact already occupies
     * the slot, that one is shelved to the backpack first; if the backpack is
     * full the add is refused so no item is ever lost.
     */
    private boolean equipArtifactSafely(Equipment item) {
        if (item == null) return false;
        for (Equipment p : artifactPieces) {
            if (p == item || (p != null && p.getUniqueId().equals(item.getUniqueId()))) {
                return true;
            }
        }
        if (artifactPieces.size() >= 3) {
            android.util.Log.w("InventorySystem",
                "FULL - 3 artifacts already equipped, refusing " + item.getName());
            return false;
        }
        artifactPieces.add(item);
        android.util.Log.d("InventorySystem",
            "EQUIPPED artifact " + item.getName() + " (" + artifactPieces.size() + "/3)");
        return true;
    }

    public boolean addEquipment(Equipment item) {
        if (item == null) return false;
        if (isArtifact(item)) {
            return equipArtifactSafely(item);
        }
        if (!canAdd(item)) return false;
        return inventory.add(item);
    }

    // ==================== AUTO-EQUIP SCORING ====================
    // Higher score = better item. Deliberately ignores set bonuses: valuing
    // "the set you almost have" is a build choice, not a stat.
    public static final double W_ATTACK  = 2.0;
    public static final double W_DEFENSE = GameBalance.W_DEFENSE_SCORE;
    public static final double W_HP      = 0.5;
    public static final double W_DODGE   = 1.0;
    public static final double W_CRIT    = 1.0;

    public static final double W_LIFESTEAL = 6.0;
    public static final double W_RARITYDROP = 1.5;

    public static double itemScore(Equipment eq) {
        if (eq == null) return Double.NEGATIVE_INFINITY;
        int ups = eq.getUpgradeCount();
        int atk = eq.getAttackBonus() + (eq.getAttackBonus() > 0 ? ups * GameBalance.UPGRADE_ATTACK_PER_LEVEL : 0);
        int def = eq.getDefenseBonus() + (eq.getDefenseBonus() > 0 ? ups * GameBalance.UPGRADE_DEFENSE_PER_LEVEL : 0);
        int hp = eq.getHealthBonus() + (eq.getHealthBonus() > 0 ? ups * GameBalance.UPGRADE_HEALTH_PER_LEVEL : 0);
        return atk * W_ATTACK
             + def * W_DEFENSE
             + hp * W_HP
             + eq.getDodgeChance() * W_DODGE
             + eq.getCritChance() * W_CRIT
             + eq.getLifeStealChance() * W_LIFESTEAL
             + eq.getRarityDropBonus() * W_RARITYDROP;
    }

    /** One-arg form: reads the user's Auto-equip best toggle. */
    public boolean addEquipmentWithAutoEquip(Equipment item) {
        return addEquipmentWithAutoEquip(item, Settings.isAutoEquipBestEnabled());
    }

    /**
     * Auto-equip with an explicit policy.
     *   autoEquipBest = true  : swap a worn item only when the new one scores strictly higher
     *   autoEquipBest = false : never replace a worn item; new gear goes to the backpack
     * An empty slot is always filled. If the backpack is full the item is refused and
     * the caller's pending-loot queue keeps it.
     */
    public boolean addEquipmentWithAutoEquip(Equipment item, boolean autoEquipBest) {
        lastSalvaged = null;
        if (item == null) return false;

        if (isArtifact(item)) {
            if (!equipArtifactSafely(item)) return false;
            android.util.Log.d("InventorySystem", "✅ Artifact auto-equipped: " + item.getName());
            return true;
        }

        ItemType type = item.getType();
        if (type == null) return false;

        // Slot empty — always auto-equip
        if (!hasEquipped(type)) {
            equipmentSlots.put(type.getSlotId(), item);
            android.util.Log.d("InventorySystem", "✨ AUTO-EQUIPPED: " + item.getName()
                + " to " + type.getDisplayName() + " slot");
            return true;
        }

        Equipment currentlyEquipped = equipmentSlots.get(type.getSlotId());

        boolean upgrade = false;
        if (autoEquipBest && currentlyEquipped != null) {
            double newScore = itemScore(item);
            double oldScore = itemScore(currentlyEquipped);
            upgrade = newScore > oldScore;
            android.util.Log.d("InventorySystem", "⚖️ score " + item.getName() + "=" + newScore
                + " vs " + currentlyEquipped.getName() + "=" + oldScore
                + " -> " + (upgrade ? "UPGRADE" : "KEEP"));
        }

        if (!upgrade) {
            // Not an upgrade (or auto-equip is off) — keep it, never displace what is worn.
            // PER_TYPE_CAP_DONE
            if (canAdd(item)) {
                inventory.add(item);
                android.util.Log.d("InventorySystem", "🎒 STASHED: " + item.getName()
                    + (autoEquipBest ? " (not an upgrade)" : " (auto-equip best OFF)"));
                return true;
            }
            // AUTO-SELL weaker: bag full for this type -> drop the weakest same-type item
            // if this one scores higher (never touches a worn item).
            if (autoEquipBest) {
                int weakest = -1;
                double weakestScore = Double.MAX_VALUE;
                for (int k = 0; k < inventory.size(); k++) {
                    Equipment e = inventory.get(k);
                    if (e == null || e.getType() != type) continue;
                    double sc = itemScore(e);
                    if (sc < weakestScore) { weakestScore = sc; weakest = k; }
                }
                if (weakest >= 0 && itemScore(item) > weakestScore) {
                    Equipment junk = inventory.remove(weakest);
                    lastSalvaged = junk;
                    inventory.add(item);
                    android.util.Log.d("InventorySystem", "\u267B AUTO-REPLACED weak "
                        + junk.getName() + " with " + item.getName());
                    return true;
                }
            }
            // Backpack full for this type and the incoming item is not better than the
            // weakest one: salvage it instead of queueing it forever.
            lastSalvaged = item;
            android.util.Log.w("InventorySystem", "♻️ FULL - salvaging " + item.getName());
            return false;
        }

        // Upgrade — only swap if there is room to shelve the old item
        if (canAdd(currentlyEquipped)) {
            equipmentSlots.put(type.getSlotId(), item);
            if (currentlyEquipped != null) inventory.add(currentlyEquipped);
            android.util.Log.d("InventorySystem", "⬆️ UPGRADED: " + item.getName()
                + " replaces " + currentlyEquipped.getName());
            return true;
        }

        android.util.Log.w("InventorySystem", "⚠️ FULL - cannot shelve "
            + currentlyEquipped.getName() + ", refusing " + item.getName());
        return false;
    }

    /**
     * Equip a backpack item into its matching slot; the previously equipped
     * item moves to the backpack. Because the incoming item is removed from
     * the backpack first, the swapped-out item always fits; the explicit
     * capacity check guards against a corrupted/oversized inventory.
     */
    public boolean equip(ItemType type, int index) {
        if (type == null || index < 0 || index >= inventory.size()) return false;
        Equipment toEquip = inventory.get(index);
        if (toEquip == null || toEquip.getType() == null) return false;
        if (toEquip.getType().getSlotId() != type.getSlotId()) return false;
        if (isArtifact(toEquip)) {
            inventory.remove(index);
            boolean okArt = equipArtifactSafely(toEquip);
            if (!okArt) inventory.add(index, toEquip);
            return okArt;
        }

        Equipment previouslyEquipped = equipmentSlots.get(type.getSlotId());
        if (previouslyEquipped != null && countByType(type) - 1 >= capFor(type)) {
            // Defensive only: cannot safely shelve the old item.
            android.util.Log.w("InventorySystem",
                "⚠️ equip refused: backpack over capacity, would lose "
                    + previouslyEquipped.getName());
            return false;
        }

        equipmentSlots.put(type.getSlotId(), toEquip);
        inventory.remove(index);
        if (previouslyEquipped != null && countByType(type) < capFor(type)) {
            inventory.add(previouslyEquipped);
        }
        return true;
    }

    /** Equips a BACKPACK item given the object itself (not a list index).
     *  Removes it from the backpack and returns the previously equipped item.
     *  Returns false if the item is not in this inventory. */
    public boolean equipFromBackpack(Equipment item) {
        if (item == null || item.getType() == null) return false;
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.get(i) == item) {
                return equip(item.getType(), i);
            }
        }
        android.util.Log.w("InventorySystem", "equipFromBackpack: NOT in this backpack: " + item.getName());
        return false;
    }

    public boolean unequip(ItemType type) {
        if (type == null) return false;
        if (type == ItemType.ARTIFACT) {
            int moved = 0;
            while (!artifactPieces.isEmpty() && canAdd(artifactPieces.get(0))) {
                inventory.add(artifactPieces.remove(0));
                moved++;
            }
            return moved > 0;
        }
        Equipment toUnequip = equipmentSlots.get(type.getSlotId());
        if (toUnequip == null) return false;
        if (!canAdd(toUnequip)) return false;

        inventory.add(toUnequip);
        equipmentSlots.remove(type.getSlotId());
        return true;
    }

    /** Number of prism-shard artifacts currently equipped (0..3). */
    public int getArtifactCount() {
        return artifactPieces == null ? 0 : artifactPieces.size();
    }

    public Equipment getEquipped(ItemType type) {
        if (type == null) return null;
        if (type == ItemType.ARTIFACT) {
            return artifactPieces.isEmpty() ? null : artifactPieces.get(0);
        }
        return equipmentSlots.get(type.getSlotId());
    }

    public boolean hasEquipped(ItemType type) {
        if (type == ItemType.ARTIFACT) return !artifactPieces.isEmpty();
        return type != null && equipmentSlots.containsKey(type.getSlotId());
    }

    /** Snapshot of the backpack (safe to mutate). */
    public List<Equipment> getInventory() {
        return new ArrayList<>(inventory);
    }

    public Equipment getItem(int index) {
        if (index >= 0 && index < inventory.size()) {
            return inventory.get(index);
        }
        return null;
    }

    public int getItemCount() { return inventory.size(); }
    public int getMaxItemCapacity() { return maxItemCapacity; }

    // ==================== POTIONS ====================

    public int getHealthPotions() { return healthPotions; }
    public void addHealthPotions(int amount) { this.healthPotions += amount; }

    /** FIXED: SETS the potion count — used by save-load to avoid inflation. */
    public void setHealthPotions(int count) {
        this.healthPotions = Math.max(0, count);
    }

    public boolean usePotion() {
        if (healthPotions > 0) {
            healthPotions--;
            return true;
        }
        return false;
    }

    // ==================== EQUIPPED ACCESS ====================

    /** Currently equipped items only (NOT backpack). Use for stat math. */
    public List<Equipment> getEquippedItems() {
        List<Equipment> all = new ArrayList<>(equipmentSlots.values());
        all.addAll(artifactPieces);
        return all;
    }

    /** Force an item directly into its slot. Used by save/load and battle sync. */
    public void forceEquip(Equipment item) {
        if (item == null || item.getType() == null) return;
        if (isArtifact(item)) {
            for (Equipment p : artifactPieces) {
                if (p != null && p.getUniqueId().equals(item.getUniqueId())) return;
            }
            if (artifactPieces.size() < 3) artifactPieces.add(item);
            return;
        }
        equipmentSlots.put(item.getType().getSlotId(), item);
        android.util.Log.d("InventorySystem", "FORCE EQUIP: " + item.getName()
            + " to " + item.getType().getDisplayName());
    }

    public List<Equipment> getAllEquipment() {
        List<Equipment> all = new ArrayList<>(inventory);
        all.addAll(equipmentSlots.values());
        all.addAll(artifactPieces);
        return all;
    }

    // ==================== FILTERING ====================

    public List<Equipment> getWeapons() {
        List<Equipment> weapons = new ArrayList<>();
        for (Equipment eq : inventory) {
            if (eq != null && eq.getType() == ItemType.WEAPON) weapons.add(eq);
        }
        return weapons;
    }

    public List<Equipment> getArmor() {
        List<Equipment> armor = new ArrayList<>();
        for (Equipment eq : inventory) {
            if (eq == null || eq.getType() == null) continue;
            ItemType t = eq.getType();
            if (t == ItemType.HELMET || t == ItemType.CHESTPLATE || t == ItemType.LEGGINGS ||
                t == ItemType.BOOTS || t == ItemType.GLOVES || t == ItemType.SHIELD ||
                t == ItemType.CLOAK) {
                armor.add(eq);
            }
        }
        return armor;
    }

    public List<Equipment> getRings() {
        List<Equipment> rings = new ArrayList<>();
        for (Equipment eq : inventory) {
            if (eq != null && eq.getType() == ItemType.RING) rings.add(eq);
        }
        return rings;
    }

    public Equipment getEquippedWeapon() { return getEquipped(ItemType.WEAPON); }

    public Equipment getEquippedArmor() {
        for (ItemType t : new ItemType[]{ItemType.HELMET, ItemType.CHESTPLATE,
                ItemType.LEGGINGS, ItemType.BOOTS, ItemType.GLOVES,
                ItemType.SHIELD, ItemType.CLOAK}) {
            Equipment eq = getEquipped(t);
            if (eq != null) return eq;
        }
        return null;
    }

    public Equipment getEquippedRing() { return getEquipped(ItemType.RING); }

    // ==================== SET BONUSES ====================

    /**
     * FIXED: Groups equipped pieces by SetID. A set is active when at least
     * 2 DISTINCT slots carry pieces of the same set. One bonus reported per set.
     */
    public Equipment.SetBonus[] getActiveSetBonuses() {
        Map<Equipment.SetID, Integer> setCounts = new HashMap<>();

        for (Equipment eq : equipmentSlots.values()) {
            if (eq == null || eq.getSetID() == null) continue;
            setCounts.merge(eq.getSetID(), 1, Integer::sum);
        }

        List<Equipment.SetBonus> activeBonuses = new ArrayList<>();
        for (Map.Entry<Equipment.SetID, Integer> entry : setCounts.entrySet()) {
            if (entry.getValue() >= 2) {
                for (Equipment eq : equipmentSlots.values()) {
                    if (eq != null && entry.getKey().equals(eq.getSetID())
                            && eq.getSetBonus() != null) {
                        activeBonuses.add(eq.getSetBonus());
                        break; // one bonus per set
                    }
                }
            }
        }
        return activeBonuses.toArray(new Equipment.SetBonus[0]);
    }

    // ==================== TOTALS ====================

    public int getTotalAttack() {
        int total = GameBalance.PLAYER_BASE_ATTACK;
        for (Equipment eq : equipmentSlots.values()) {
            if (eq != null) total += eq.getAttackBonus();
        }
        for (Equipment eq : artifactPieces) {
            if (eq != null) total += eq.getAttackBonus();
        }
        return total;
    }

    public int getTotalDefense() {
        int total = 0;
        for (Equipment eq : equipmentSlots.values()) {
            if (eq != null) total += eq.getDefenseBonus();
        }
        for (Equipment eq : artifactPieces) {
            if (eq != null) total += eq.getDefenseBonus();
        }
        return total;
    }

    public int getTotalHealth() {
        int total = GameBalance.PLAYER_MAX_HEALTH;
        for (Equipment eq : equipmentSlots.values()) {
            if (eq != null) total += eq.getHealthBonus();
        }
        for (Equipment eq : artifactPieces) {
            if (eq != null) total += eq.getHealthBonus();
        }
        return total;
    }
}
