package com.knightlight.game;

/**
 * User-selectable renderer for the dungeon viewport.
 *
 * CLASSIC — emoji glyphs only (cached glyph bitmaps, original look).
 * ATLAS   — pre-rendered tile sprites with glyph overlays on top.
 *
 * Persisted via {@link Settings}. Unknown stored values fall back to the
 * default so a downgraded or corrupted pref can never crash startup.
 */
public enum RenderMode {

    /** Glyph / emoji renderer. */
    CLASSIC,

    /** Pre-rendered tile-sprite renderer. */
    ATLAS;

    /** True when the sprite-tile path should be used. */
    public boolean usesAtlases() {
        return this == ATLAS;
    }
}
