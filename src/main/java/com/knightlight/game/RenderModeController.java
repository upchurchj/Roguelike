package com.knightlight.game;

import android.app.Activity;
import android.view.KeyEvent;
import android.widget.Toast;

/**
 * Cycles the render mode (ATLAS <-> CLASSIC) from a key press so the mode can
 * be flipped on-device without a rebuild:
 *
 *     adb shell input keyevent KEYCODE_R      (hardware key 'R', keycode 46)
 *
 * Security notes:
 *  - Nothing is trusted from the event beyond keyCode / repeatCount; modifier
 *    chords are ignored so Ctrl/Alt/Meta+R still fall through to shortcuts.
 *  - The choice is a plain display preference in Settings (no secrets, no key
 *    material), so plaintext SharedPreferences is appropriate.
 *  - Toggling touches only Settings and the View. It never mutates the
 *    dungeon, the player, or save state, so the KLS2 HMAC-signed save format
 *    is unaffected.
 */
public final class RenderModeController {

    private RenderModeController() { }

    /** KEYCODE_R - a deliberate, human-reachable key; not a navigation key. */
    public static final int TOGGLE_KEYCODE = KeyEvent.KEYCODE_R;

    /**
     * @return true if the key was consumed as a render-mode toggle
     */
    public static boolean handleKeyDown(Activity activity, GameView gameView,
                                        int keyCode, KeyEvent event) {
        if (activity == null || gameView == null || event == null) return false;
        if (keyCode != TOGGLE_KEYCODE) return false;
        if (event.getRepeatCount() > 0) return false;   // ignore key repeat

        final int chords = KeyEvent.META_CTRL_ON | KeyEvent.META_ALT_ON
                         | KeyEvent.META_META_ON;
        if ((event.getMetaState() & chords) != 0) return false;

        // Uncomment to keep the toggle out of release builds:
        // if (!BuildConfig.DEBUG) return false;

        RenderMode current = Settings.getRenderMode(activity);
        RenderMode next = (current == RenderMode.ATLAS) ? RenderMode.CLASSIC : RenderMode.ATLAS;

        Settings.setRenderMode(activity, next);
        gameView.refreshRenderMode();
        gameView.invalidate();

        android.util.Log.d("RenderModeController", "Render mode -> " + next);
        Toast.makeText(activity, "Render mode: " + next, Toast.LENGTH_SHORT).show();
        return true;
    }
}
