package com.knightlight.game;

/**
 * Single source of truth for colours. Dark-fantasy ramp: one cool
 * background ramp, one warm accent ramp, one hue per rarity.
 * Swap the constants here and every screen that references them
 * follows.
 */
public final class Palette {
    private Palette() {}

    // Background ramp, deepest -> raised surface
    public static final int BG_DEEP   = 0xFF0B0B14;
    public static final int BG        = 0xFF12121F;
    public static final int BG_PANEL  = 0xFF1A1A2E;
    public static final int BG_RAISED = 0xFF23233C;
    public static final int BORDER    = 0xFF2E2E4A;

    // Text
    public static final int TEXT      = 0xFFE8E8FF;
    public static final int TEXT_DIM  = 0xFFB8B8D8;
    public static final int TEXT_MUTE = 0xFF8A8AB0;

    // Accents
    public static final int GOLD      = 0xFFFFD166;
    public static final int AMBER     = 0xFFFFB347;
    public static final int EMBER     = 0xFFFF7A45;
    public static final int CRIMSON   = 0xFFE04A5A;
    public static final int ARCANE    = 0xFFB57BFF;
    public static final int FROST     = 0xFF4FA3FF;
    public static final int MOSS      = 0xFF7BD88F;
    public static final int TEAL      = 0xFF3FD0C9;

    // Rarity (kept in step with EquipmentActivity.getRarityColor)
    public static final int R_COMMON    = 0xFF9A9AB8;
    public static final int R_UNCOMMON  = 0xFF7BD88F;
    public static final int R_RARE      = 0xFF4FA3FF;
    public static final int R_EPIC      = 0xFFB57BFF;
    public static final int R_LEGENDARY = 0xFFFFB347;
    public static final int R_MYTHIC    = 0xFFFFE066;
    public static final int R_SET       = 0xFFFF5FA2;
    public static final int R_UNOBT      = 0xFFE8E8FF;
}
