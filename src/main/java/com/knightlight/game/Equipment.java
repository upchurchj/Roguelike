// KL-QOL-FIX
package com.knightlight.game;

import java.io.Serializable;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.IOException;
import java.util.UUID;
import android.util.Log;

public class Equipment implements Serializable {
    
    private static final long serialVersionUID = 4L;
    private static final String TAG = "Equipment";
    
    private static final int CURRENT_SAVE_VERSION = 5;
    private int saveVersion = CURRENT_SAVE_VERSION;
    
    private String uniqueId;
    private String name;
    private ItemType type;
    private Rarity rarity;
    public int attackBonus;
    public int defenseBonus;
    public int healthBonus;
    public float dodgeChance;
    public float critChance;
    public float lifeStealChance;
    public float rarityDropBonus;
    private SetBonus setBonus;
    private boolean isArtifact;
    private SetID setID;
    public int upgradeCount;
    private int qualityPercent = 100;

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        try {
            if (in.readInt() == -555666777) {
                this.saveVersion = in.readInt();
                Log.d(TAG, "[MIGRATION] Loading Equipment v" + this.saveVersion);
            } else {
                in.reset();
                this.saveVersion = 1;
                Log.w(TAG, "[MIGRATION] Legacy Equipment save (pre-uniqueId)");
            }
            
            in.defaultReadObject();
            // v5: qualityPercent absent in older streams arrives as 0 -> treat as 100 (unrolled).
            if (saveVersion < 5 || qualityPercent <= 0) qualityPercent = 100;
            // Migration: artifacts rolled before ARTIFACT had stats were all-zero.
            if (type == ItemType.ARTIFACT && !isArtifact
                    && attackBonus == 0 && defenseBonus == 0 && healthBonus == 0
                    && dodgeChance == 0 && critChance == 0) {
                int tier = (rarity != null) ? rarity.getTier() : 1;
                float mult = (rarity != null) ? rarity.getStatMultiplier() : 1f;
                attackBonus = Math.round(4 * tier * mult);
                defenseBonus = Math.round(3 * tier * mult);
                healthBonus = Math.round(6 * tier * mult);
                critChance = 2 + tier;
                dodgeChance = 1 + tier * 2;
                Log.w(TAG, "[MIGRATION] Repaired blank artifact '" + name + "' -> tier " + tier);
            }
            
            if (uniqueId == null || uniqueId.isEmpty()) {
                uniqueId = UUID.randomUUID().toString();
                this.saveVersion = Math.max(this.saveVersion, 2);
                Log.w(TAG, "[MIGRATION] Generated missing uniqueId: " + uniqueId + " (save version bumped to " + this.saveVersion + ")");
            }
            
            Log.d(TAG, "[MIGRATION] Equipment loaded: " + name + " [ID: " + uniqueId + "]");
        } catch (Exception e) {
            Log.e(TAG, "Equipment deserialization failed: " + e.getMessage(), e);
            this.uniqueId = UUID.randomUUID().toString();
            this.name = "Unknown Item";
            this.type = ItemType.WEAPON;
            this.rarity = Rarity.COMMON;
            this.saveVersion = CURRENT_SAVE_VERSION;
        }
    }

    private void writeObject(ObjectOutputStream out) throws IOException {
        out.writeInt(-555666777);
        out.writeInt(this.saveVersion);
        out.defaultWriteObject();
        Log.d(TAG, "[SAVE] Equipment saved v" + this.saveVersion);
    }

    public Equipment(String name, ItemType type, Rarity rarity) {
        this.uniqueId = UUID.randomUUID().toString();
        this.name = name;
        this.type = type;
        this.rarity = rarity;
        this.attackBonus = 0;
        this.defenseBonus = 0;
        this.healthBonus = 0;
        this.dodgeChance = 0;
        this.critChance = 0;
        this.lifeStealChance = 0;
        this.rarityDropBonus = 0;
        this.setBonus = null;
        this.isArtifact = false;
        this.setID = null;
        this.upgradeCount = 0;
        this.qualityPercent = 100;
        this.saveVersion = CURRENT_SAVE_VERSION;
    }

    public String getUniqueId() {
        return uniqueId != null ? uniqueId : "";
    }

    public int getQualityPercent() { return qualityPercent; }

    public static Equipment generateRandom(ItemType type, Rarity rarity, int level) {
        return generateRandom(type, rarity, level, 100);
    }

    public static Equipment generateRandom(ItemType type, Rarity rarity, int level, int qualityPercent) {
        Equipment eq = new Equipment(generateName(type, rarity), type, rarity);
        float mult = rarity.getStatMultiplier();
        int baseAtk = 2 + (level * 2);
        int baseDef = 1 + (level / 2);
        int baseHp = 5 + (level * 3);

        switch (type) {
            case WEAPON: eq.attackBonus = Math.round(baseAtk * 2.5f * mult); eq.critChance = 5 + (rarity.getTier() * 2); break;
            case HELMET: eq.defenseBonus = Math.round(baseDef * 1.5f * mult); eq.healthBonus = Math.round(baseHp * 0.3f * mult); break;
            case CHESTPLATE: eq.defenseBonus = Math.round(baseDef * 3.0f * mult); eq.healthBonus = Math.round(baseHp * 0.5f * mult); break;
            case LEGGINGS: eq.defenseBonus = Math.round(baseDef * 2.0f * mult); eq.dodgeChance = 2 + (rarity.getTier() * 1.5f); break;
            case BOOTS: eq.dodgeChance = 3 + (rarity.getTier() * 2); break;
            case GLOVES: eq.attackBonus = Math.round(baseAtk * 0.5f * mult); eq.critChance = 2 + rarity.getTier(); break;
            case SHIELD: eq.defenseBonus = Math.round(baseDef * 2.0f * mult); break;
            case AMULET: eq.healthBonus = Math.round(baseHp * 0.8f * mult); eq.critChance = 3 + rarity.getTier(); break;
            case RING: eq.attackBonus = Math.round(baseAtk * 0.8f * mult); eq.healthBonus = Math.round(baseHp * 0.4f * mult); break;
            case CLOAK: eq.dodgeChance = 5 + (rarity.getTier() * 2); eq.defenseBonus = Math.round(baseDef * 0.5f * mult); break;
            case ARTIFACT:
                eq.attackBonus = Math.round(baseAtk * 1.2f * mult);
                eq.defenseBonus = Math.round(baseDef * 1.2f * mult);
                eq.healthBonus = Math.round(baseHp * 0.6f * mult);
                eq.critChance = 5 + (rarity.getTier() * 1.5f);
                eq.dodgeChance = 2 + (rarity.getTier() * 2);
                break;
        }

        // Rarity tier adds distinct stat modifiers: tier 1 keeps the type's
        // native stats only; each tier above adds one more until all five exist.
        // Tier adds distinct modifiers; stats 5 and 6 (Life Steal, Rarity Drop) are
        // bonus stats and only roll on Mythic (tier 7) and Unobtainium (tier 8).
        int extras = Math.min(6, Math.max(0, rarity.getTier() - 1));
        boolean bonusTier = (rarity.getTier() >= 7);
        for (int i = 0; i < extras; i++) {
            boolean[] hasStat = {eq.attackBonus > 0, eq.defenseBonus > 0, eq.healthBonus > 0,
                    eq.dodgeChance > 0, eq.critChance > 0,
                    eq.lifeStealChance > 0, eq.rarityDropBonus > 0};
            int[] free = new int[7];
            int n = 0;
            for (int s = 0; s < 7; s++) {
                if (hasStat[s]) continue;
                if (s >= 5 && !bonusTier) continue;
                free[n++] = s;
            }
            if (n == 0) break;
            addExtraModifier(eq, free[SecureRandomUtil.nextInt(n)], level, mult, rarity);
        }

        if (rarity == Rarity.SET) {
            eq.setBonus = generateSetBonus(type);
            eq.setID = assignSetID(type);
        }
        applyQuality(eq, qualityPercent);
        return eq;
    }

    /** Scale the three int bonuses by the drop-quality roll; floats stay at tier values. */
    private static void applyQuality(Equipment eq, int qualityPercent) {
        int q = Math.max(1, Math.min(100, qualityPercent));
        eq.qualityPercent = q;
        if (q == 100) return;
        if (eq.attackBonus > 0) eq.attackBonus = Math.max(1, Math.round(eq.attackBonus * q / 100f));
        if (eq.defenseBonus > 0) eq.defenseBonus = Math.max(1, Math.round(eq.defenseBonus * q / 100f));
        if (eq.healthBonus > 0) eq.healthBonus = Math.max(1, Math.round(eq.healthBonus * q / 100f));
    }

    /** One extra distinct stat modifier granted by rarity tier (tier 2 and up). */
    private static void addExtraModifier(Equipment eq, int stat, int level, float mult, Rarity rarity) {
        float scale = 0.35f * mult * (1f + rarity.getTier() * 0.08f);
        switch (stat) {
            case 0: eq.attackBonus = Math.max(1, Math.round((1 + level) * scale)); break;
            case 1: eq.defenseBonus = Math.max(1, Math.round((1 + level / 2) * scale)); break;
            case 2: eq.healthBonus = Math.max(1, Math.round((3 + level * 2) * scale)); break;
            case 3: eq.dodgeChance += 1f + rarity.getTier() * 0.5f; break;
            case 4: eq.critChance += 1f + rarity.getTier() * 0.5f; break;
            case 5: eq.lifeStealChance += 1f + rarity.getTier() * 0.5f; break;
            case 6: eq.rarityDropBonus += 1f + rarity.getTier() * 0.25f; break;
            default: break;
        }
    }

    private static String generateName(ItemType type, Rarity rarity) {
        String[] prefixes = {"", "Iron", "Steel", "Diamond", "Obsidian", "Ancient", "Celestial", "Eternal"};
        String[] suffixes = {"", "of Vigor", "of the Bear", "of the Fox", "of Power", "of Might", "of Dominance", "Divine"};
        int prefixIdx = Math.min(rarity.getTier() - 1, prefixes.length - 1);
        int suffixIdx = Math.min(rarity.getTier() - 1, suffixes.length - 1);

        if (rarity == Rarity.UNOBTAINIUM) return "Unobtainium " + type.getDisplayName() + " of the Void";
        if (rarity == Rarity.MYTHIC) return "Mythic " + type.getDisplayName() + " of Legend";
        if (rarity == Rarity.SET && type != ItemType.RING) return type.getDisplayName() + " " + getRandomSetName();

        return prefixes[prefixIdx] + type.getDisplayName() + suffixes[suffixIdx];
    }

    private static String getRandomSetName() {
        String[] sets = {"Dragon", "Demon", "Angel", "Titan", "Shadow", "Light", "Void", "Eternal"};
        return sets[SecureRandomUtil.nextInt(sets.length)];
    }

    private static SetID assignSetID(ItemType type) {
        switch (type) {
            case WEAPON: return SetID.OGRE_SET; case CHESTPLATE: return SetID.GHOST_SET;
            case LEGGINGS: return SetID.ALIEN_SET; case HELMET: return SetID.MONSTER_SET;
            case BOOTS: return SetID.ROBOT_SET; case GLOVES: return SetID.CLOWN_SET;
            case SHIELD: return SetID.SKELETON_SET; case RING: return SetID.ZOMBIE_SET;
            default: return null;
        }
    }

    public static SetBonus generateSetBonus(ItemType type) {
        SetBonus.Type bonusType; float magnitude;
        switch (type) {
            case WEAPON: bonusType = SetBonus.Type.ATTACK_UP; magnitude = 0.3f; break;
            case CHESTPLATE: bonusType = SetBonus.Type.DEFENSE_UP; magnitude = 0.3f; break;
            case LEGGINGS: bonusType = SetBonus.Type.DODGE_UP; magnitude = 0.15f; break;
            case HELMET: bonusType = SetBonus.Type.HEALTH_UP; magnitude = 0.2f; break;
            default: bonusType = SetBonus.Type.ATTACK_UP; magnitude = 0.1f; break;
        }
        return new SetBonus(bonusType, magnitude, 2);
    }

    public static Equipment generateArtifact(int shardNum) {
        Equipment eq = new Equipment("Prism Shard " + shardNum, ItemType.fromSlotId(ItemType.SLOT_ARTIFACT), Rarity.MYTHIC);
        eq.uniqueId = "ARTIFACT_SHARD_" + shardNum;
        eq.isArtifact = true;
        int s = Math.max(1, Math.min(3, shardNum));
        eq.attackBonus = (s == 1) ? 34 : 33;
        eq.defenseBonus = (s == 1) ? 34 : 33;
        eq.healthBonus = (s == 3) ? 166 : 167;
        eq.critChance = (s == 3) ? 16 : 17;
        eq.dodgeChance = 10;
        eq.saveVersion = CURRENT_SAVE_VERSION;
        return eq;
    }

    public String getName() { return name; }
    public ItemType getType() { return type; }
    public Rarity getRarity() { return rarity; }
    public int getAttackBonus() { return attackBonus; }
    public int getDefenseBonus() { return defenseBonus; }
    public int getHealthBonus() { return healthBonus; }
    public int getHpBonus() { return healthBonus; }
    public float getDodgeChance() { return dodgeChance; }
    public float getCritChance() { return critChance; }
    public float getLifeStealChance() { return lifeStealChance; }
    public float getRarityDropBonus() { return rarityDropBonus; }
    public SetBonus getSetBonus() { return setBonus; }
    public SetID getSetID() { return setID; }
    public boolean isArtifact() { return isArtifact; }
    public int getUpgradeCount() { return upgradeCount; }
    public void setUpgradeCount(int count) { this.upgradeCount = count; }

    public String getDescription() {
        StringBuilder sb = new StringBuilder();
        sb.append(rarity != null ? rarity.toString() : "Common").append(" ").append(name).append("\n");
        if (attackBonus > 0) sb.append("⚔️ ATK +").append(attackBonus).append("\n");
        if (defenseBonus > 0) sb.append("🛡️ DEF +").append(defenseBonus).append("\n");
        if (healthBonus > 0) sb.append("❤️ HP +").append(healthBonus).append("\n");
        if (dodgeChance > 0) sb.append("💨 Dodge +").append((int)dodgeChance).append("%\n");
        if (critChance > 0) sb.append("⭐ Crit +").append((int)critChance).append("%\n");
        if (lifeStealChance > 0) sb.append("\uD83E\uDE78 Life Steal +").append((int)lifeStealChance).append("%\n");
        if (rarityDropBonus > 0) sb.append("\uD83C\uDF1F Rarity Drop +").append((int)rarityDropBonus).append("%\n");
        if (upgradeCount > 0) sb.append("\u2692 Forge +").append(upgradeCount).append("/").append(GameBalance.FORGE_MAX_UPGRADES).append("\n");
        if (setBonus != null) sb.append(setBonus.getDescription());
        return sb.toString();
    }

    public static class SetBonus implements Serializable {
        public enum Type { ATTACK_UP, DEFENSE_UP, HEALTH_UP, DODGE_UP, CRIT_UP }
        private Type type; 
        private float magnitude; 
        private int piecesRequired;

        public SetBonus(Type type, float magnitude, int piecesRequired) {
            this.type = type; this.magnitude = magnitude; this.piecesRequired = piecesRequired;
        }

        public String getDescription() {
            String effect = switch (type) {
                case ATTACK_UP -> "ATK"; 
                case DEFENSE_UP -> "DEF"; 
                case HEALTH_UP -> "HP";
                case DODGE_UP -> "DODGE"; 
                case CRIT_UP -> "CRIT";
            };
            return "🔥 2-Piece: " + effect + " +" + (int)(magnitude * 100) + "%\n";
        }
    }

    public enum SetID {
        OGRE_SET("Ogre", "👹"), GHOST_SET("Ghost", "👻"), ALIEN_SET("Alien", "👽"),
        MONSTER_SET("Monster", "👾"), ROBOT_SET("Robot", "🤖"), CLOWN_SET("Clown", "🤡"),
        SKELETON_SET("Skeleton", "💀"), ZOMBIE_SET("Zombie", "🧟");

        private final String setName; 
        private final String emoji;

        SetID(String setName, String emoji) { this.setName = setName; this.emoji = emoji; }
        public String getSetName() { return setName; }
        public String getEmoji() { return emoji; }
    }

    public static class Builder {
        private String name; private ItemType type; private Rarity rarity;
        private int attackBonus = 0; private int defenseBonus = 0; private int hpBonus = 0;
        private SetID setID = null;

        public Builder(String name, ItemType type) { this.name = name; this.type = type; }
        public Builder rarity(Rarity rarity) { this.rarity = rarity; return this; }
        public Builder attackBonus(int val) { this.attackBonus = val; return this; }
        public Builder defenseBonus(int val) { this.defenseBonus = val; return this; }
        public Builder hpBonus(int val) { this.hpBonus = val; return this; }
        public Builder setID(SetID setID) { this.setID = setID; return this; }

        public Equipment build() {
            Equipment eq = new Equipment(name, type, rarity != null ? rarity : Rarity.COMMON);
            eq.attackBonus = this.attackBonus; eq.defenseBonus = this.defenseBonus;
            eq.healthBonus = this.hpBonus; eq.setID = this.setID;
            return eq;
        }
    }
}
