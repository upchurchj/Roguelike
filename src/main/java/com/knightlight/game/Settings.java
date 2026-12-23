package com.knightlight.game;

import android.content.Context;

/**
 * Lightweight persisted user settings.
 * Lives in the same "game_state" prefs file CrashHandler uses
 * (keys do not overlap: CrashHandler owns "recovery_needed").
 */
public final class Settings {

    private static final String PREFS = "game_state";
    private static final String KEY_RENDER_MODE = "render_mode";
    private static final String KEY_AUTO_EQUIP_BEST = "auto_equip_best";

    /* Default: ON = upgrade-only auto-equip (new drops swap in only if
     * strictly better). OFF = nothing in a worn slot is ever replaced;
     * new gear goes to the backpack and you swap it by hand. */
    private static final boolean DEFAULT_AUTO_EQUIP_BEST = true;

    /*
     * Default is ATLAS: the pre-rendered sprite renderer is the intended
     * look. An install that already stored CLASSIC keeps CLASSIC until the
     * user switches; only a missing/invalid value resolves to ATLAS.
     */
    private static final RenderMode DEFAULT_RENDER_MODE = RenderMode.ATLAS;

    private Settings() { }

    public static RenderMode getRenderMode(Context context) {
        if (context == null) return DEFAULT_RENDER_MODE;
        String stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_RENDER_MODE, DEFAULT_RENDER_MODE.name());
        if (stored == null) return DEFAULT_RENDER_MODE;
        try {
            return RenderMode.valueOf(stored);
        } catch (IllegalArgumentException e) {
            return DEFAULT_RENDER_MODE;
        }
    }

    public static void setRenderMode(Context context, RenderMode mode) {
        if (context == null || mode == null) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_RENDER_MODE, mode.name()).apply();
    }

    /**
     * Auto-equip best on/off. Stored in the same plaintext "game_state" prefs
     * as RenderMode: it is a convenience preference, not an anti-cheat
     * boundary, and it is deliberately NOT part of the HMAC-signed KLS2 save
     * so flipping it can never invalidate a save.
     */
    public static boolean isAutoEquipBest(Context context) {
        if (context == null) return DEFAULT_AUTO_EQUIP_BEST;
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_AUTO_EQUIP_BEST, DEFAULT_AUTO_EQUIP_BEST);
    }

    /** Async apply(): main-thread call site, return value not needed. */
    public static void setAutoEquipBest(Context context, boolean enabled) {
        if (context == null) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_AUTO_EQUIP_BEST, enabled).apply();
    }

    /** Context-free read for model classes. Falls back to default if the Application is not up. */
    public static boolean isAutoEquipBestEnabled() {
        return isAutoEquipBest(KnightLightApplication.getInstance());
    }

    public static boolean toggleAutoEquipBest(Context context) {
        boolean next = !isAutoEquipBest(context);
        setAutoEquipBest(context, next);
        return next;
    }

    /** Flip between the two renderers and persist the result. */
    public static RenderMode toggleRenderMode(Context context) {
        RenderMode next = getRenderMode(context) == RenderMode.ATLAS
                ? RenderMode.CLASSIC
                : RenderMode.ATLAS;
        setRenderMode(context, next);
        return next;
    }
}
