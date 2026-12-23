package com.knightlight.game;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;

/**
 * Battle screen renderer.
 *
 * Layout bands (vertical):
 *   12.5%  health bars
 *    4%    HERO / ENEMY label strip
 *  ~64%   sprite area (50% left = player, 50% right = enemy)
 *  rest   message area
 *
 * Sprites / emoji are clamped to the inner panel rect, the stat line
 * shrinks to fit (wrapping to two lines if necessary), and the HP pill
 * is capped at 32dp with text that shrinks and is clipped to the pill.
 */
public class BattleView extends View {
    private static final String TAG = "BattleView";

    // Animate a full bar sweep in ~250 ms: fraction per millisecond.
    private static final float BAR_EASE_PER_MS = 1f / 250f;
    private static final float PANEL_PAD = 12f;

    private Battle battle;

    // --- cached paints ---
    private Paint bgPaint;
    private Paint panelPaint;
    private Paint panelBorderPaint;
    private Paint glowPaint;
    private Paint shadowPaint;
    private Paint barBackPaint;
    private Paint barBorderPaint;
    private Paint playerBarPaint;
    private Paint enemyBarPaint;
    private Paint hpTextPaint;
    private Paint labelPaint;
    private Paint statsPaint;
    private Paint statsEnemyPaint;
    private Paint messageBoxPaint;
    private Paint messagePaint;
    private Paint emptyPaint;
    private Paint skullPaint;
    private Paint skullTextPaint;

    // --- reusable rects (no per-frame allocation) ---
    private final RectF rectA = new RectF();
    private final RectF rectB = new RectF();
    private final RectF spriteDst = new RectF();

    private Bitmap playerBitmap;
    private Bitmap enemyBitmap;
    private boolean imagesLoaded = false;

    // --- HP bar tween state ---
    private float shownPlayerRatio = -1f;
    private float shownEnemyRatio = -1f;
    private long lastFrameMs = 0L;

    public BattleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initPaints();
    }

    public BattleView(Context context) {
        super(context);
        initPaints();
    }

    public void setBattle(Battle battle) {
        this.battle = battle;
        shownPlayerRatio = -1f;
        shownEnemyRatio = -1f;
        lastFrameMs = 0L;
        invalidate();
    }

    public void loadImages(int playerResId, int enemyResId) {
        playerBitmap = rasterize(playerResId);
        enemyBitmap = rasterize(enemyResId);
        imagesLoaded = playerBitmap != null || enemyBitmap != null;
        Log.d(TAG, "Character images loaded: player=" + (playerBitmap != null)
                + ", enemy=" + (enemyBitmap != null));
    }

    /** Vector drawables cannot be decoded by BitmapFactory; draw them into a Bitmap instead. */
    private Bitmap rasterize(int resId) {
        try {
            Drawable d = getContext().getDrawable(resId);
            if (d == null) return null;
            int w = Math.max(1, d.getIntrinsicWidth());
            int h = Math.max(1, d.getIntrinsicHeight());
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            d.setBounds(0, 0, w, h);
            d.draw(c);
            return bmp;
        } catch (Exception e) {
            Log.e(TAG, "Failed to rasterize drawable " + resId, e);
            return null;
        }
    }

    private void initPaints() {
        bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(Color.parseColor("#0E0E18"));

        panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        panelPaint.setStyle(Paint.Style.FILL);
        panelPaint.setColor(Color.parseColor("#1B1B2E"));

        panelBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        panelBorderPaint.setStyle(Paint.Style.STROKE);
        panelBorderPaint.setStrokeWidth(2f);
        panelBorderPaint.setColor(Color.parseColor("#3C3C66"));

        glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        glowPaint.setStyle(Paint.Style.FILL);

        shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(Color.parseColor("#66000000"));

        barBackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barBackPaint.setStyle(Paint.Style.FILL);
        barBackPaint.setColor(Color.parseColor("#2A2A3A"));

        barBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barBorderPaint.setStyle(Paint.Style.STROKE);
        barBorderPaint.setStrokeWidth(2f);
        barBorderPaint.setColor(Color.parseColor("#5A5A88"));

        playerBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        playerBarPaint.setStyle(Paint.Style.FILL);

        enemyBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        enemyBarPaint.setStyle(Paint.Style.FILL);

        hpTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hpTextPaint.setColor(Color.WHITE);
        hpTextPaint.setTextAlign(Paint.Align.CENTER);
        hpTextPaint.setFakeBoldText(true);
        hpTextPaint.setShadowLayer(3f, 0f, 2f, Color.BLACK);

        labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setFakeBoldText(true);
        labelPaint.setTypeface(Typeface.DEFAULT_BOLD);

        statsPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        statsPaint.setTextAlign(Paint.Align.CENTER);
        statsPaint.setColor(Color.parseColor("#E8E8FF"));

        statsEnemyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        statsEnemyPaint.setTextAlign(Paint.Align.CENTER);
        statsEnemyPaint.setColor(Color.parseColor("#FF9A9A"));

        messageBoxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        messageBoxPaint.setStyle(Paint.Style.FILL);
        messageBoxPaint.setColor(Color.parseColor("#AA0A0A14"));

        messagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        messagePaint.setColor(Color.parseColor("#FFE066"));
        messagePaint.setTextAlign(Paint.Align.CENTER);
        messagePaint.setFakeBoldText(true);
        messagePaint.setShadowLayer(3f, 0f, 1f, Color.BLACK);

        emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        emptyPaint.setColor(Color.parseColor("#8888A0"));
        emptyPaint.setTextAlign(Paint.Align.CENTER);
        emptyPaint.setTextSize(48f);

        skullPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        skullPaint.setStyle(Paint.Style.FILL);
        skullPaint.setColor(Color.parseColor("#FFD700"));

        skullTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        skullTextPaint.setColor(Color.parseColor("#FFD700"));
        skullTextPaint.setFakeBoldText(true);
    }

    private int healthColor(float ratio) {
        if (ratio > 0.55f) return Color.parseColor("#3DDC84");
        if (ratio > 0.25f) return Color.parseColor("#FFC933");
        return Color.parseColor("#FF4D4D");
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        canvas.drawRect(0f, 0f, w, h, bgPaint);

        if (battle == null) {
            drawEmptyState(canvas, "Preparing battle...");
            return;
        }
        Player player = battle.getPlayer();
        Enemy enemy = battle.getEnemy();
        if (player == null || enemy == null) {
            drawEmptyState(canvas, "Battle data unavailable");
            return;
        }

        int healthBarAreaHeight = Math.max(50, (int) (h * 0.125));
        int labelStripHeight = Math.max(30, (int) (h * 0.04));
        int spriteAreaHeight = (int) (h * 0.6875) - labelStripHeight;
        int messageAreaHeight = h - healthBarAreaHeight - labelStripHeight - spriteAreaHeight;

        int labelTop = healthBarAreaHeight;
        int imageTop = healthBarAreaHeight + labelStripHeight;
        int imageBottom = imageTop + spriteAreaHeight;
        int messageTop = imageBottom;

        drawHealthBars(canvas, w, healthBarAreaHeight, player, enemy);
        drawHeroEnemyLabels(canvas, w, labelTop, labelStripHeight);
        drawCharacterImages(canvas, w, imageTop, imageBottom, player, enemy);
        drawMessage(canvas, w, messageTop, messageAreaHeight);
    }

    private void drawEmptyState(Canvas canvas, String text) {
        canvas.drawText(text, getWidth() / 2f, getHeight() / 2f, emptyPaint);
    }

    private float ease(float shown, float target, long now) {
        float delta = now - lastFrameMs;
        if (lastFrameMs == 0L || delta < 0L) {
            delta = 16L;
        }
        float step = delta * BAR_EASE_PER_MS;
        if (shown < target) {
            shown = Math.min(target, shown + step);
        } else if (shown > target) {
            shown = Math.max(target, shown - step);
        }
        return shown;
    }

    private void drawHealthBars(Canvas canvas, int width, int areaHeight, Player player, Enemy enemy) {
        int barWidth = width / 2 - 16;
        float density = getResources().getDisplayMetrics().density;
        int barHeight = Math.max(Math.round(20 * density),
                Math.min(areaHeight - 14, Math.round(32 * density)));
        float centerY = areaHeight / 2f;
        float top = centerY - barHeight / 2f;
        float radius = barHeight / 2f;
        float textMaxW = barWidth - Math.round(12 * density);

        long now = SystemClock.uptimeMillis();

        // ---- player ----
        int pMax = Math.max(1, player.getMaxHealth());
        int pCur = Math.max(0, Math.min(player.getCurrentHealth(), pMax));
        float pTarget = (float) pCur / pMax;
        shownPlayerRatio = (shownPlayerRatio < 0f) ? pTarget : ease(shownPlayerRatio, pTarget, now);

        float pLeft = 8f;
        rectA.set(pLeft, top, pLeft + barWidth, top + barHeight);
        canvas.drawRoundRect(rectA, radius, radius, barBackPaint);
        if (shownPlayerRatio > 0f) {
            rectB.set(pLeft, top, pLeft + barWidth * shownPlayerRatio, top + barHeight);
            playerBarPaint.setColor(healthColor(pTarget));
            canvas.drawRoundRect(rectB, radius, radius, playerBarPaint);
        }
        canvas.drawRoundRect(rectA, radius, radius, barBorderPaint);

        String pText = "HP " + pCur + " / " + pMax;
        fitHpText(pText, barHeight, textMaxW);
        canvas.save();
        canvas.clipRect(rectA);
        canvas.drawText(pText, rectA.centerX(),
                rectA.centerY() + hpTextPaint.getTextSize() * 0.35f, hpTextPaint);
        canvas.restore();

        // ---- enemy ----
        float eLeft = pLeft + barWidth + 8f;
        rectA.set(eLeft, top, eLeft + barWidth, top + barHeight);
        float eTarget = 0f;

        if (enemy.getCurrentHealth() > 0 && !enemy.isDefeated()) {
            int eMax = Math.max(1, enemy.getMaxHealth());
            int eCur = Math.max(0, Math.min(enemy.getCurrentHealth(), eMax));
            eTarget = (float) eCur / eMax;
            shownEnemyRatio = (shownEnemyRatio < 0f) ? eTarget : ease(shownEnemyRatio, eTarget, now);

            canvas.drawRoundRect(rectA, radius, radius, barBackPaint);
            if (shownEnemyRatio > 0f) {
                rectB.set(eLeft, top, eLeft + barWidth * shownEnemyRatio, top + barHeight);
                enemyBarPaint.setColor(healthColor(eTarget));
                canvas.drawRoundRect(rectB, radius, radius, enemyBarPaint);
            }
            canvas.drawRoundRect(rectA, radius, radius, barBorderPaint);

            String eText = "HP " + eCur + " / " + eMax;
            fitHpText(eText, barHeight, textMaxW);
            canvas.save();
            canvas.clipRect(rectA);
            canvas.drawText(eText, rectA.centerX(),
                    rectA.centerY() + hpTextPaint.getTextSize() * 0.35f, hpTextPaint);
            canvas.restore();
        } else {
            canvas.drawRoundRect(rectA, radius, radius, barBackPaint);
            canvas.drawRoundRect(rectA, radius, radius, barBorderPaint);
            float skullSize = barHeight * 0.7f;
            drawSkull(canvas, eLeft + barHeight * 0.4f, centerY - skullSize / 2f, skullSize);

            skullTextPaint.setTextSize(Math.max(13f, barHeight * 0.52f));
            String label = enemy.getName() + " DEFEATED";
            float maxLabelWidth = barWidth - skullSize - 24f;
            while (skullTextPaint.measureText(label) > maxLabelWidth && skullTextPaint.getTextSize() > 10f) {
                skullTextPaint.setTextSize(skullTextPaint.getTextSize() - 1f);
            }
            canvas.save();
            canvas.clipRect(rectA);
            canvas.drawText(label, eLeft + skullSize + 10f,
                    centerY + skullTextPaint.getTextSize() * 0.35f, skullTextPaint);
            canvas.restore();
            shownEnemyRatio = 0f;
        }

        lastFrameMs = now;

        boolean stillAnimating = Math.abs(shownPlayerRatio - pTarget) > 0.001f
                || Math.abs(shownEnemyRatio - eTarget) > 0.001f;
        if (stillAnimating) {
            postInvalidateOnAnimation();
        }
    }

    /** Sizes hpTextPaint so the label fits inside its pill, down to a 10px floor. */
    private void fitHpText(String text, int barHeight, float maxW) {
        hpTextPaint.setTextSize(Math.max(12f, barHeight * 0.52f));
        while (hpTextPaint.measureText(text) > maxW && hpTextPaint.getTextSize() > 10f) {
            hpTextPaint.setTextSize(hpTextPaint.getTextSize() - 1f);
        }
    }

    private void drawHeroEnemyLabels(Canvas canvas, int width, int labelTop, int labelStripHeight) {
        float centerXLeft = width / 4f;
        float centerXRight = width * 3f / 4f;
        float centerY = labelTop + labelStripHeight / 2f;

        labelPaint.setTextSize(Math.max(26f, labelStripHeight * 0.62f));
        Paint.FontMetrics fm = labelPaint.getFontMetrics();
        float baseline = centerY - (fm.ascent + fm.descent) / 2f;

        labelPaint.setColor(Color.parseColor("#3DDC84"));
        canvas.drawText("HERO", centerXLeft, baseline, labelPaint);
        labelPaint.setColor(Color.parseColor("#FF5C5C"));
        canvas.drawText("ENEMY", centerXRight, baseline, labelPaint);
    }

    private void drawCharacterImages(Canvas canvas, int width, int imageTop, int imageBottom,
                                     Player player, Enemy enemy) {
        int spriteAreaHeight = imageBottom - imageTop;
        int halfWidth = width / 2;
        float centerXLeft = halfWidth * 0.5f;
        float centerXRight = halfWidth + halfWidth * 0.5f;

        float baseStatsSize = Math.max(14f, spriteAreaHeight * 0.048f);
        float statsStrip = baseStatsSize * 2.6f;
        float panelInnerW = halfWidth - PANEL_PAD * 2f - 8f;
        float spriteTop = imageTop + PANEL_PAD + 6f;
        float spriteBottom = imageBottom - PANEL_PAD - statsStrip;
        float spriteH = Math.max(1f, spriteBottom - spriteTop);
        float statsBaseline = imageBottom - PANEL_PAD - 6f;

        // ---- player panel ----
        drawPanel(canvas, centerXLeft, halfWidth, imageTop, imageBottom, true);
        drawSprite(canvas, playerBitmap, centerXLeft, spriteTop, spriteH, panelInnerW,
                "\uD83E\uDDD9\u200D\u2642\uFE0F");
        drawPlayerStats(canvas, centerXLeft, statsBaseline, panelInnerW, baseStatsSize, player);

        // ---- enemy panel ----
        if (enemy == null) return;
        boolean alive = enemy.getCurrentHealth() > 0 && !enemy.isDefeated();
        drawPanel(canvas, centerXRight, halfWidth, imageTop, imageBottom, false);
        if (alive) {
            String emoji = enemy.getEmoji();
            drawSprite(canvas, enemyBitmap, centerXRight, spriteTop, spriteH, panelInnerW,
                    (emoji == null || emoji.isEmpty()) ? "\uD83D\uDC79" : emoji);
            drawEnemyStats(canvas, centerXRight, statsBaseline, panelInnerW, baseStatsSize, enemy);
        } else {
            statsEnemyPaint.setColor(Color.parseColor("#66FF5C5C"));
            statsEnemyPaint.setTextSize(Math.max(20f, spriteAreaHeight * 0.09f));
            canvas.drawText("DEFEATED", centerXRight, imageTop + spriteAreaHeight * 0.55f, statsEnemyPaint);
            statsEnemyPaint.setColor(Color.parseColor("#FF9A9A"));
        }
    }

    private void drawPanel(Canvas canvas, float centerX, int halfWidth, int top, int bottom, boolean isPlayer) {
        rectA.set(centerX - halfWidth / 2f + PANEL_PAD, top + PANEL_PAD,
                centerX + halfWidth / 2f - PANEL_PAD, bottom - PANEL_PAD);

        // soft radial glow behind the sprite
        int glowColor = isPlayer ? Color.parseColor("#553DDC84") : Color.parseColor("#55FF5C5C");
        glowPaint.setShader(new RadialGradient(
                centerX, (top + bottom) / 2f,
                Math.max(rectA.width(), rectA.height()) * 0.62f,
                glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rectA, 28f, 28f, glowPaint);
        glowPaint.setShader(null);

        canvas.drawRoundRect(rectA, 28f, 28f, panelPaint);
        canvas.drawRoundRect(rectA, 28f, 28f, panelBorderPaint);

        // floor shadow under the combatant
        float shadowH = Math.max(12f, (bottom - top) * 0.08f);
        rectB.set(centerX - halfWidth * 0.32f, bottom - PANEL_PAD - shadowH,
                centerX + halfWidth * 0.32f, bottom - PANEL_PAD);
        canvas.drawOval(rectB, shadowPaint);
    }

    /** Draws the sprite (or emoji fallback) clipped to the given slot. */
    private void drawSprite(Canvas canvas, Bitmap bmp, float centerX,
                            float areaTop, float areaH, float maxW, String emojiFallback) {
        canvas.save();
        canvas.clipRect(centerX - maxW / 2f - 1f, areaTop - 1f,
                centerX + maxW / 2f + 1f, areaTop + areaH + 1f);

        if (imagesLoaded && bmp != null && bmp.getWidth() > 0 && bmp.getHeight() > 0) {
            float aspect = (float) bmp.getWidth() / bmp.getHeight();
            float h = areaH;
            float w = h * aspect;
            if (w > maxW) {
                w = maxW;
                h = w / aspect;
            }
            float topOffset = areaTop + (areaH - h) / 2f;
            spriteDst.set(centerX - w / 2f, topOffset, centerX + w / 2f, topOffset + h);
            canvas.drawBitmap(bmp, null, spriteDst, null);
        } else {
            drawEmoji(canvas, emojiFallback, centerX, areaTop, areaH, maxW);
        }

        canvas.restore();
    }

    private void drawEmoji(Canvas canvas, String emoji, float centerX,
                           float areaTop, float areaH, float maxW) {
        Paint p = statsPaint;
        int oldColor = p.getColor();
        p.setColor(Color.WHITE);

        float size = areaH * 0.9f;
        p.setTextSize(size);
        while (p.measureText(emoji) > maxW && size > 12f) {
            size -= 2f;
            p.setTextSize(size);
        }
        Paint.FontMetrics fm = p.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float baseline = areaTop + (areaH - textH) / 2f - fm.ascent;
        canvas.drawText(emoji, centerX, baseline, p);

        p.setColor(oldColor);
    }

    private void drawPlayerStats(Canvas canvas, float centerX, float baseline,
                                 float maxW, float baseSize, Player p) {
        String atkDef = "ATK " + p.getAttack() + "   DEF " + p.getArmor();
        String spd = "SPD " + p.getDodgeChance();
        drawStats(canvas, statsPaint, atkDef + "   " + spd, atkDef, spd,
                centerX, baseline, maxW, baseSize);
    }

    private void drawEnemyStats(Canvas canvas, float centerX, float baseline,
                                float maxW, float baseSize, Enemy e) {
        String atkDef = "ATK " + e.getAttack() + "   DEF " + e.getArmor();
        String spd = "SPD " + e.getDodgeChance();
        drawStats(canvas, statsEnemyPaint, atkDef + "   " + spd, atkDef, spd,
                centerX, baseline, maxW, baseSize);
    }

    /** One line if it fits, otherwise two shrink-to-fit lines. Never exceeds maxW. */
    private void drawStats(Canvas canvas, Paint paint, String full, String line1, String line2,
                           float centerX, float baseline, float maxW, float baseSize) {
        paint.setTextSize(baseSize);
        if (paint.measureText(full) <= maxW) {
            canvas.drawText(full, centerX, baseline, paint);
            return;
        }
        float twoLineSize = baseSize * 0.9f;
        fitText(paint, line1, maxW, twoLineSize);
        canvas.drawText(line1, centerX, baseline - paint.getTextSize() * 1.25f, paint);
        fitText(paint, line2, maxW, twoLineSize);
        canvas.drawText(line2, centerX, baseline, paint);
    }

    private void fitText(Paint paint, String text, float maxW, float startSize) {
        paint.setTextSize(startSize);
        while (paint.measureText(text) > maxW && paint.getTextSize() > 10f) {
            paint.setTextSize(paint.getTextSize() - 1f);
        }
    }

    private void drawMessage(Canvas canvas, int width, int messageTop, int messageAreaHeight) {
        String message = battle.getLastMessage();
        if (message == null || message.isEmpty()) {
            Enemy enemy = battle.getEnemy();
            message = "Battle started! " + (enemy != null ? enemy.getName() : "Enemy") + " appears.";
        }

        float pad = 12f;
        rectA.set(pad, messageTop + pad, width - pad, messageTop + messageAreaHeight - pad);
        canvas.drawRoundRect(rectA, 18f, 18f, messageBoxPaint);

        float size = Math.max(22f, messageAreaHeight * 0.34f);
        messagePaint.setTextSize(size);
        float maxW = rectA.width() - 32f;
        while (messagePaint.measureText(message) > maxW && messagePaint.getTextSize() > 14f) {
            messagePaint.setTextSize(messagePaint.getTextSize() - 1f);
        }
        Paint.FontMetrics fm = messagePaint.getFontMetrics();
        float baseline = rectA.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(message, width / 2f, baseline, messagePaint);
    }

    private void drawSkull(Canvas canvas, float x, float y, float size) {
        canvas.drawCircle(x + size / 2f, y + size / 3f, size / 3f, skullPaint);
        canvas.drawCircle(x + size / 4f, y + size / 3f, size / 6f, skullPaint);
        canvas.drawCircle(x + 3f * size / 4f, y + size / 3f, size / 6f, skullPaint);
        canvas.drawArc(x, y + size / 2f, x + size, y + size, 0f, 180f, true, skullPaint);
    }
}
