package com.knightlight.game;

/**
 * Single source of truth for item stat maths: base stats plus forge upgrades.
 * Used by the forge display, the merchant comparison, and combat recalculation,
 * so a displayed number can never drift from the number the player really gets.
 */
public final class ItemStats {
    private ItemStats() { }

    public static final int ATK = 0, DEF = 1, HP = 2, DODGE = 3, CRIT = 4;
    public static final String[] LABELS = {"ATK", "DEF", "HP", "Dodge", "Crit"};
    public static final String[] UNITS  = {"", "", "", "%", "%"};

    /** {atk, def, hp, dodge, crit} with forge upgrades folded in. */
    public static int[] effective(Equipment item) {
        if (item == null) return new int[]{0, 0, 0, 0, 0};
        int ups = item.getUpgradeCount();
        int atk = item.getAttackBonus()
                + (item.getAttackBonus() > 0 ? ups * GameBalance.UPGRADE_ATTACK_PER_LEVEL : 0);
        int def = item.getDefenseBonus()
                + (item.getDefenseBonus() > 0 ? ups * GameBalance.UPGRADE_DEFENSE_PER_LEVEL : 0);
        int hp = item.getHealthBonus()
                + (item.getHealthBonus() > 0 ? ups * GameBalance.UPGRADE_HEALTH_PER_LEVEL : 0);
        return new int[]{atk, def, hp, (int) item.getDodgeChance(), (int) item.getCritChance()};
    }

    public static double score(int[] s) {
        return s[0] * InventorySystem.W_ATTACK
                + s[1] * InventorySystem.W_DEFENSE
                + s[2] * InventorySystem.W_HP
                + s[3] * InventorySystem.W_DODGE
                + s[4] * InventorySystem.W_CRIT;
    }

    public static double score(Equipment e) {
        if (e == null) return Double.NEGATIVE_INFINITY;
        return score(effective(e));
    }

    /** NEW / BETTER / WORSE / SAME against the item currently in that slot. */
    public static String verdict(Equipment offer, Equipment equipped) {
        if (offer == null) return "";
        if (equipped == null) return "NEW";
        double a = score(equipped), b = score(offer);
        if (Math.abs(b - a) < 0.001) return "SAME";
        return b > a ? "BETTER" : "WORSE";
    }

    private static String statDeltaLine(String label, int now, int next, String unit) {
        if (now == 0 && next == 0) return null;
        int d = next - now;
        if (d == 0) return "   " + label + ": " + now + unit + " (same)";
        return "   " + label + ": " + now + unit + " -> " + next + unit
                + " (" + (d > 0 ? "+" : "") + d + unit + ")";
    }

    /** Full per-stat drill-down used in the buy confirmation dialog. */
    public static String compare(Equipment offer, Equipment equipped) {
        if (offer == null) return "";
        int[] a = effective(equipped);
        int[] b = effective(offer);
        StringBuilder sb = new StringBuilder();
        sb.append(offer.getName());
        if (offer.getRarity() != null) sb.append(" [").append(offer.getRarity().name()).append("]");
        sb.append("\n\n");
        if (equipped == null) {
            sb.append("Slot empty - nothing equipped to compare against.\n");
        } else {
            sb.append("vs equipped: ").append(equipped.getName());
            if (equipped.getRarity() != null) sb.append(" [").append(equipped.getRarity().name()).append("]");
            if (equipped.getUpgradeCount() > 0) sb.append(" (forge +").append(equipped.getUpgradeCount()).append(")");
            sb.append("\n");
        }
        for (int i = 0; i < 5; i++) {
            String line = statDeltaLine(LABELS[i], a[i], b[i], UNITS[i]);
            if (line != null) sb.append(line).append("\n");
        }
        if (equipped != null) {
            double sa = score(a), sbv = score(b);
            sb.append("\nOverall weight: ").append(String.format("%.0f", sa))
                    .append(" -> ").append(String.format("%.0f", sbv))
                    .append(" (").append(String.format("%+.0f", sbv - sa)).append(")  ")
                    .append(sbv > sa + 0.001 ? "BETTER" : (sbv < sa - 0.001 ? "WORSE" : "SAME"));
        }
        return sb.toString();
    }
}
