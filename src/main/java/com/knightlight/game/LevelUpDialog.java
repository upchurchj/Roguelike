package com.knightlight.game;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;

/**
 * Level-up allocation screen. Every tap spends points immediately on the live
 * Player, so a crash mid-allocation cannot lose or duplicate points.
 * Stats map onto existing base stats; "skills" are permanent base-stat passives,
 * so no combat code changes are required.
 */
public final class LevelUpDialog {
    private LevelUpDialog() { }

    private interface Action { boolean run(); }

    public static void show(final Activity act, final Player p, final Runnable onDone) {
        if (act == null || p == null || act.isFinishing()) return;
        float d = act.getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * d);

        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);

        final TextView header = new TextView(act);
        header.setTextSize(16f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(0xFF1B1B1B);
        box.addView(header);

        final TextView summary = new TextView(act);
        summary.setTextSize(13f);
        summary.setTextColor(0xFF333333);
        summary.setPadding(0, Math.round(6 * d), 0, Math.round(10 * d));
        box.addView(summary);

        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setTitle("LEVEL UP \u2014 allocate points")
                .setView(box)
                .setPositiveButton("Done", null)
                .setCancelable(false)
                .create();

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = new Runnable() {
            @Override public void run() {
                int pts = p.getLevelUpPoints();
                header.setText("Points left: " + pts);
                summary.setText("HP " + p.getMaxHealth()
                        + "   ATK " + p.getAttack()
                        + "   DEF " + p.getArmor()
                        + "   CRIT " + p.getCriticalChance() + "%"
                        + "   DODGE " + p.getDodgeChance() + "%\n"
                        + "Skills: Berserker " + p.getSkillLevel(0)
                        + "   Acrobat " + p.getSkillLevel(1)
                        + "   Duelist " + p.getSkillLevel(2));
                for (int i = 0; i < box.getChildCount(); i++) {
                    View v = box.getChildAt(i);
                    if (v instanceof Button) {
                        Object cost = v.getTag();
                        int c = (cost instanceof Integer) ? (Integer) cost : 1;
                        v.setEnabled(pts >= c);
                        v.setAlpha(pts >= c ? 1f : 0.4f);
                    }
                }
            }
        };

        addOption(act, box, "\u2764\ufe0f  +5 Max HP   (1 pt)", 1,
                () -> p.spendLevelUpPoints(1, 0, 0, 0, 0), refresh);
        addOption(act, box, "\u2694\ufe0f  +1 ATK   (1 pt)", 1,
                () -> p.spendLevelUpPoints(0, 1, 0, 0, 0), refresh);
        addOption(act, box, "\uD83D\uDEE1\ufe0f  +1 DEF   (1 pt)", 1,
                () -> p.spendLevelUpPoints(0, 0, 1, 0, 0), refresh);
        addOption(act, box, "\u2b50  +2% Crit   (1 pt)", 1,
                () -> p.spendLevelUpPoints(0, 0, 0, 1, 0), refresh);
        addOption(act, box, "\uD83D\uDCA8  +2% Dodge   (1 pt)", 1,
                () -> p.spendLevelUpPoints(0, 0, 0, 0, 1), refresh);
        addOption(act, box, "Skill \u2022 Berserker: +1 ATK   (2 pts)", 2,
                () -> p.spendSkillPoint(0), refresh);
        addOption(act, box, "Skill \u2022 Acrobat: +3% Dodge   (2 pts)", 2,
                () -> p.spendSkillPoint(1), refresh);
        addOption(act, box, "Skill \u2022 Duelist: +3% Crit   (2 pts)", 2,
                () -> p.spendSkillPoint(2), refresh);

        refresh[0].run();
        dialog.setOnDismissListener(dlg -> {
            if (onDone != null) onDone.run();
        });
        dialog.show();
    }

    private static void addOption(Activity act, LinearLayout box, String label, int cost,
                                  final Action action, final Runnable[] refresh) {
        Button b = new Button(act);
        b.setText(label);
        b.setAllCaps(false);
        b.setTag(Integer.valueOf(cost));
        b.setOnClickListener(v -> {
            if (action.run()) refresh[0].run();
        });
        box.addView(b);
    }
}
