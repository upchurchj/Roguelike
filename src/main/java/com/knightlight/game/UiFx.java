package com.knightlight.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * Procedural backdrop and glow effects. Static caches are safe here
 * because everything runs on the UI thread.
 */
public final class UiFx {
    private UiFx() {}

    private static Paint bgPaint, vigPaint, torchPaint, glowPaint;
    private static Shader bgShader, vigShader;
    private static float bgW = -1, bgH = -1;
    private static float vigW = -1, vigH = -1;
    private static int glowRadius = -1, glowColor = 0;

    /** Full-screen vertical gradient: raised at the top, deepest at the bottom. */
    public static void drawBackdrop(Canvas c, float w, float h) {
        if (bgPaint == null) bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (bgShader == null || bgW != w || bgH != h) {
            bgShader = new LinearGradient(0f, 0f, 0f, h,
                    new int[]{Palette.BG_RAISED, Palette.BG, Palette.BG_DEEP},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP);
            bgW = w;
            bgH = h;
        }
        bgPaint.setShader(bgShader);
        c.drawRect(0f, 0f, w, h, bgPaint);
    }

    /** Darkens the periphery so the centre reads as lit. Draw after content, before HUD. */
    public static void drawVignette(Canvas c, float w, float h) {
        if (vigPaint == null) vigPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (vigShader == null || vigW != w || vigH != h) {
            float r = Math.max(w, h) * 0.72f;
            vigShader = new RadialGradient(w * 0.5f, h * 0.5f, r,
                    new int[]{0x00000000, 0x00000000, 0x8C06060C},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP);
            vigW = w;
            vigH = h;
        }
        vigPaint.setShader(vigShader);
        c.drawRect(0f, 0f, w, h, vigPaint);
    }

    /**
     * Torch-style light around (cx, cy): clear at the player, fading to
     * near-black at the edges. radius in px; wobble it slightly per frame
     * for flicker.
     */
    public static void drawTorchMask(Canvas c, float w, float h,
                                     float cx, float cy, float radius) {
        if (torchPaint == null) torchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        torchPaint.setShader(new RadialGradient(cx, cy, Math.max(1f, radius),
                new int[]{0x00000000, 0x7306060C, 0xD906060C},
                new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP));
        c.drawRect(0f, 0f, w, h, torchPaint);
    }

    /** Soft radial glow in a solid colour, alpha peaking at the centre. */
    public static void drawGlow(Canvas c, float cx, float cy, float radius, int color) {
        int r = Math.max(1, Math.round(radius));
        if (glowPaint == null) glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (glowRadius != r || glowColor != color) {
            int rgb = color & 0x00FFFFFF;
            glowPaint.setShader(new RadialGradient(0f, 0f, r,
                    new int[]{rgb | 0x80000000, rgb | 0x2E000000, 0x00000000},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            glowRadius = r;
            glowColor = color;
        }
        c.save();
        c.translate(cx, cy);
        c.drawCircle(0f, 0f, r, glowPaint);
        c.restore();
    }

    /** Horizontal shake offset for a burst that started at startMs. 0 when idle. */
    public static float shakeX(long nowMs, long startMs, float amplitude) {
        long t = nowMs - startMs;
        if (t < 0 || t > 180) return 0f;
        float decay = 1f - (t / 180f);
        return (float) Math.sin(nowMs * 0.071) * amplitude * decay;
    }

    public static float shakeY(long nowMs, long startMs, float amplitude) {
        long t = nowMs - startMs;
        if (t < 0 || t > 180) return 0f;
        float decay = 1f - (t / 180f);
        return (float) Math.sin(nowMs * 0.093 + 1.7) * amplitude * decay;
    }
}
