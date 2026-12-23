package com.knightlight.game;

public class SetBonusManager {
    private static final int TWO_PIECE = 2;
    private static final int FOUR_PIECE = 4;

    public static SetBonusResult calculateSetBonuses(Equipment.SetID setID, int equippedCount) {
        if (setID == null || equippedCount < TWO_PIECE) return new SetBonusResult(0, 0, 0, 0, "");

        int bonusATK = 0, bonusDEF = 0, bonusHP = 0, bonusCrit = 0;
        String bonusDesc = "";

        switch (setID) {
            case OGRE_SET:
                if (equippedCount >= TWO_PIECE) { bonusATK += 5; bonusDesc += "2pc: +5 ATK "; }
                if (equippedCount >= FOUR_PIECE) { bonusATK += 10; bonusHP += 15; bonusDesc += "4pc: +10 ATK, +15 HP"; }
                break;
            case GHOST_SET:
                if (equippedCount >= TWO_PIECE) { bonusCrit += 5; bonusDesc += "2pc: +5% Crit "; }
                if (equippedCount >= FOUR_PIECE) { bonusCrit += 10; bonusDesc += "4pc: +10% Crit"; }
                break;
            case ALIEN_SET:
                if (equippedCount >= TWO_PIECE) { bonusATK += 3; bonusDEF += 3; bonusDesc += "2pc: +3 ATK/DEF "; }
                if (equippedCount >= FOUR_PIECE) { bonusATK += 5; bonusDEF += 5; bonusHP += 10; bonusDesc += "4pc: +5 ATK/DEF, +10 HP"; }
                break;
            case MONSTER_SET:
                if (equippedCount >= TWO_PIECE) { bonusCrit += 8; bonusDesc += "2pc: +8% Crit "; }
                if (equippedCount >= FOUR_PIECE) { bonusATK += 8; bonusCrit += 5; bonusDesc += "4pc: +8 ATK, +5% Crit"; }
                break;
            case ROBOT_SET:
                if (equippedCount >= TWO_PIECE) { bonusDEF += 8; bonusDesc += "2pc: +8 DEF "; }
                if (equippedCount >= FOUR_PIECE) { bonusDEF += 12; bonusHP += 25; bonusDesc += "4pc: +12 DEF, +25 HP"; }
                break;
            case CLOWN_SET:
                if (equippedCount >= TWO_PIECE) { bonusCrit += 10; bonusDesc += "2pc: +10% Crit "; }
                if (equippedCount >= FOUR_PIECE) { bonusATK += 6; bonusCrit += 8; bonusDesc += "4pc: +6 ATK, +8% Crit"; }
                break;
            case SKELETON_SET:
                if (equippedCount >= TWO_PIECE) { bonusHP += 10; bonusATK += 4; bonusDesc += "2pc: +10 HP, +4 ATK "; }
                if (equippedCount >= FOUR_PIECE) { bonusHP += 20; bonusATK += 8; bonusDesc += "4pc: +20 HP, +8 ATK"; }
                break;
            case ZOMBIE_SET:
                if (equippedCount >= TWO_PIECE) { bonusHP += 15; bonusDesc += "2pc: +15 HP "; }
                if (equippedCount >= FOUR_PIECE) { bonusHP += 30; bonusDEF += 5; bonusDesc += "4pc: +30 HP, +5 DEF"; }
                break;
        }
        return new SetBonusResult(bonusATK, bonusDEF, bonusHP, bonusCrit, bonusDesc.trim());
    }

    // FIX: Now iterates ALL equipped items instead of only checking weapon/armor/ring
    public static int countEquippedSetPieces(InventorySystem inventory, Equipment.SetID setID) {
        if (inventory == null || setID == null) return 0;
        int count = 0;
        for (Equipment eq : inventory.getEquippedItems()) {
            if (eq != null && setID.equals(eq.getSetID())) count++;
        }
        return count;
    }

    public static String getAllActiveBonuses(InventorySystem inventory) {
        StringBuilder sb = new StringBuilder();
        for (Equipment.SetID setId : Equipment.SetID.values()) {
            int equipped = countEquippedSetPieces(inventory, setId);
            if (equipped >= TWO_PIECE) {
                SetBonusResult bonus = calculateSetBonuses(setId, equipped);
                if (!bonus.getDescription().isEmpty()) {
                    sb.append(setId.getEmoji()).append(" ").append(setId.getSetName())
                      .append(": ").append(bonus.getDescription()).append("\n");
                }
            }
        }
        return sb.toString().trim();
    }

    public static class SetBonusResult {
        private final int bonusATK, bonusDEF, bonusHP, bonusCritChance;
        private final String description;

        public SetBonusResult(int atk, int def, int hp, int crit, String desc) {
            this.bonusATK = atk; this.bonusDEF = def; this.bonusHP = hp;
            this.bonusCritChance = crit; this.description = desc;
        }

        public int getBonusATK() { return bonusATK; }
        public int getBonusDEF() { return bonusDEF; }
        public int getBonusHP() { return bonusHP; }
        public int getBonusCritChance() { return bonusCritChance; }
        public String getDescription() { return description; }
        public boolean isActive() {
            return bonusATK > 0 || bonusDEF > 0 || bonusHP > 0 || bonusCritChance > 0;
        }
    }
}
