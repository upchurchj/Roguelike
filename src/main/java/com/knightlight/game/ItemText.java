package com.knightlight.game;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;

/**
 * Central item-name styling. Two rarity palettes:
 *   dark = true  -> light colours for black panels (equipment/inventory screens)
 *   dark = false -> dark colours for the white AlertDialog background
 * Fanciness rises with tier; the ▲/▼/=/+ marker carries the same meaning as the
 * colour so nothing depends on colour alone.
 */
public final class ItemText {
    private ItemText() { }

    public static final int C_BETTER = 0xFF2E7D32;
    public static final int C_WORSE  = 0xFFC62828;
    public static final int C_WEIGHT = 0xFFF9A825;
    public static final int C_GAIN   = 0xFF2E7D32;

    private static final int FLAGS = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;

    public static int rarityColor(Rarity r, boolean dark) {
        int tier = (r == null) ? 1 : r.getTier();
        if (dark) {
            switch (tier) {
                case 8: return 0xFFE8E8FF;
                case 7: return 0xFFFFE066;
                case 6: return 0xFFFF5FA2;
                case 5: return 0xFFFFB347;
                case 4: return 0xFFB57BFF;
                case 3: return 0xFF4FA3FF;
                case 2: return 0xFF7BD88F;
                default: return 0xFF9A9AB8;
            }
        }
        switch (tier) {
            case 8: return 0xFF37474F;
            case 7: return 0xFF8A6D00;
            case 6: return 0xFFC2185B;
            case 5: return 0xFFB06000;
            case 4: return 0xFF7B1FA2;
            case 3: return 0xFF1565C0;
            case 2: return 0xFF1B8A3D;
            default: return 0xFF5F6368;
        }
    }

    /** Rarity-coloured, tier-styled item name (with a ⚒N forge suffix when forged). */
    public static CharSequence name(Equipment e, boolean dark) {
        if (e == null) return "";
        String base = (e.getName() == null) ? "?" : e.getName();
        int ups = e.getUpgradeCount();
        String text = (ups > 0) ? base + " \u2692" + ups : base;
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        sb.setSpan(new ForegroundColorSpan(rarityColor(e.getRarity(), dark)), 0, sb.length(), FLAGS);
        int tier = (e.getRarity() == null) ? 1 : e.getRarity().getTier();
        int style = Typeface.NORMAL;
        if (tier >= 2) style |= Typeface.BOLD;
        if (tier >= 4) style |= Typeface.ITALIC;
        if (style != Typeface.NORMAL) sb.setSpan(new StyleSpan(style), 0, sb.length(), FLAGS);
        if (tier >= 5) sb.setSpan(new UnderlineSpan(), 0, sb.length(), FLAGS);
        return sb;
    }

    /** Per-forge-level gains for this item: {ATK, DEF, HP} per upgrade, 0 when the stat is absent. */
    public static int[] perForge(Equipment e) {
        if (e == null) return new int[]{0, 0, 0};
        return new int[]{
                e.getAttackBonus() > 0 ? GameBalance.UPGRADE_ATTACK_PER_LEVEL : 0,
                e.getDefenseBonus() > 0 ? GameBalance.UPGRADE_DEFENSE_PER_LEVEL : 0,
                e.getHealthBonus() > 0 ? GameBalance.UPGRADE_HEALTH_PER_LEVEL : 0
        };
    }

    private static String gainString(int[] per, int levels) {
        StringBuilder sb = new StringBuilder();
        String[] names = {"ATK", "DEF", "HP"};
        for (int i = 0; i < 3; i++) {
            if (per[i] <= 0 || levels <= 0) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append("+").append(per[i] * levels).append(" ").append(names[i]);
        }
        return sb.toString();
    }

    /** " (forge: +6 ATK, +3 DEF)" in green, or nothing when the item is unforged. */
    public static void appendForgeGain(SpannableStringBuilder sb, Equipment e) {
        if (e == null || e.getUpgradeCount() <= 0) return;
        String gain = gainString(perForge(e), e.getUpgradeCount());
        if (gain.isEmpty()) return;
        int start = sb.length();
        sb.append(" (forge: ").append(gain).append(")");
        sb.setSpan(new ForegroundColorSpan(C_GAIN), start, sb.length(), FLAGS);
    }

    /** What the next forge level adds, e.g. "+2 ATK, +1 DEF". */
    public static String nextForgeGainText(Equipment e) {
        if (e == null) return "";
        String s = gainString(perForge(e), 1);
        return s.isEmpty() ? "no stat gain" : s;
    }

    public static void appendColored(SpannableStringBuilder sb, String text, int color) {
        int start = sb.length();
        sb.append(text);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), FLAGS);
    }

    /** One merchant list row: verdict marker (coloured) + rarity name + yellow weight + price. */
    public static CharSequence merchantRow(Equipment offer, Equipment equipped, int price, double score) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        String verdict = ItemStats.verdict(offer, equipped);
        String mark = "BETTER".equals(verdict) ? "\u25B2 "
                : "WORSE".equals(verdict) ? "\u25BC "
                : "NEW".equals(verdict) ? "+ " : "= ";
        int markColor = ("BETTER".equals(verdict) || "NEW".equals(verdict)) ? C_BETTER : C_WORSE;
        appendColored(sb, mark, markColor);
        sb.append(name(offer, false));
        appendForgeGain(sb, offer);
        appendColored(sb, "   wt " + Math.round(score), C_WEIGHT);
        sb.append("  \u2013  ").append(String.valueOf(price)).append("g");
        return sb;
    }
}
