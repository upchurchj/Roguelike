package com.knightlight.game;

/** debug source set: compiled into the debug build only. */
public final class DebugConfig {
    private DebugConfig() { }
    /** Forces a 100% loot drop rate. Hard-coded per source set. */
    public static final boolean FORCE_LOOT = true;
    /** Legacy DEBUG_MODE switch (debug stats are gated on BuildConfig.DEBUG). */
    public static final boolean DEBUG_MODE = true;
}
