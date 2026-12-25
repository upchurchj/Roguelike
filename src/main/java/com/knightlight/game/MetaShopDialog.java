package com.knightlight.game;

import android.app.Activity;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

/**
 * Ember Sparks shop, opened from the game-over screen.
 *
 * NOTE: do not add setMessage() here. Android's AlertController only installs
 * the list view when the dialog has no message; supplying both makes the
 * items silently disappear.
 */
public final class MetaShopDialog {
    private MetaShopDialog() { }

    public static void show(final Activity activity, final int earnedThisRun, final Game.GameState state) {
        if (activity == null || activity.isFinishing()) return;
        open(activity, earnedThisRun, state);
    }

    private static void open(final Activity activity, final int earned, final Game.GameState state) {
        final MetaUpgrade[] all = MetaUpgrade.values();
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            MetaUpgrade u = all[i];
            int lv = MetaProgression.getLevel(u);
            int cost = u.getCostForNext(lv);
            StringBuilder sb = new StringBuilder();
            sb.append(u.getTitle()).append("  Lv ").append(lv).append("/").append(u.getMaxLevel());
            if (cost < 0) {
                sb.append("  -  MAX");
            } else {
                sb.append("  -  ").append(u.describe(lv + 1));
                sb.append("  [").append(cost).append(" sparks]");
            }
            labels[i] = sb.toString();
        }
        String title = "Ember Sparks: " + MetaProgression.getSparks()
                + (earned > 0 ? "  (+" + earned + " this run)" : "")
                + "\nPrism Shards: " + MetaProgression.getPrismShardCount() + "/3"
                + "  Keys: " + MetaProgression.getPrismKeyCount();
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setItems(labels, (d, which) -> {
                    MetaUpgrade u = all[which];
                    int lv = MetaProgression.getLevel(u);
                    int cost = u.getCostForNext(lv);
                    String msg;
                    if (cost < 0) {
                        msg = u.getTitle() + " is already maxed";
                    } else if (MetaProgression.buy(u)) {
                        msg = u.getTitle() + " -> Lv " + (lv + 1) + " (" + u.describe(lv + 1) + ")";
                    } else {
                        msg = "Need " + cost + " sparks (have " + MetaProgression.getSparks() + ")";
                    }
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                    d.dismiss();
                    if (!activity.isFinishing()) open(activity, earned, state);
                })
                .setPositiveButton("Done", null)
                .show();
    }
}
