package com.knightlight.game;

import java.util.ArrayList;
import java.util.List;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.HashMap;
import java.util.Map;

/**
 * Dungeon renderer + input.
 *
 * Layout: everything inside onDraw/onTouchEvent works in "usable" coordinates
 * (0..w, 0..h) that exclude the system-bar insets. The canvas is translated by
 * (insetLeft, insetTop) and touch coordinates have the insets subtracted.
 */
public class GameView extends View {
    private static final String TAG = "GameView";

    private static final int BUTTON_AREA_HEIGHT_PERCENT = 25;
    private static final int VIEWPORT_TILES = 7;
    private static final int VIEWPORT_RADIUS = 3;
    private static final int VISIBILITY_RADIUS = 4;
    private static final float ENEMY_RADIUS = 0.4f;
    private static final long INITIAL_DELAY_MS = 150;
    private static final long REPEAT_DELAY_MS = 100;

    // Tile sprite indices
    private static final int SPR_WALL = 0;
    private static final int SPR_FLOOR_A = 1;
    private static final int SPR_GOLD = 2;
    private static final int SPR_STAIRS = 3;
    private static final int SPR_CHEST = 4;
    private static final int SPR_BOSS = 5;
    private static final int SPR_FLOOR_B = 6;
    private static final int SPR_MERCHANT = 7;
    private static final int SPR_FORGE = 8;

    private static final int COL_BG = Color.parseColor("#0B0B12");
    private static final int COL_WALL = Color.parseColor("#242432");
    private static final int COL_WALL_TOP = Color.parseColor("#34344A");
    private static final int COL_WALL_EDGE = Color.parseColor("#15151E");
    private static final int COL_FLOOR = Color.parseColor("#2C2C38");
    private static final int COL_FLOOR_INNER = Color.parseColor("#32323F");
    private static final int COL_FLOOR_EDGE = Color.parseColor("#22222C");
    private static final int COL_GOLD = Color.parseColor("#FFD54A");
    private static final int COL_GOLD_HI = Color.parseColor("#FFF3B0");
    private static final int COL_STAIRS = Color.parseColor("#3D8BFF");
    private static final int COL_STAIRS_HI = Color.parseColor("#9CC4FF");
    private static final int COL_CHEST = Color.parseColor("#FF8844");
    private static final int COL_CHEST_HI = Color.parseColor("#FFC08A");
    private static final int COL_BOSS = Color.parseColor("#E03A3A");
    private static final int COL_MERCHANT = Color.parseColor("#FFC93C");
    private static final int COL_MERCHANT_HI = Color.parseColor("#FFE9A0");
    private static final int COL_FORGE = Color.parseColor("#FF7A45");
    private static final int COL_FORGE_HI = Color.parseColor("#FFB07A");
    private static final int COL_DIM = 0x96000000;      // explored, not visible
    private static final int COL_PLAYER_GLOW = 0x553DDC84;

    private static final int COL_BORDER_BLUE = Color.parseColor("#003399");
    private static final int COL_BORDER_HEAL = Color.parseColor("#008844");
    private static final int COL_BORDER_INV = Color.parseColor("#6A0DAD");
    private static final int COL_BORDER_ZOOM = Color.parseColor("#2266DD");
    private static final int COL_BORDER_STAIRS = Color.parseColor("#FF6600");
    private static final int COL_BORDER_SAVE = Color.parseColor("#666666");
    private static final int COL_BORDER_NEW = Color.parseColor("#CC3333");
    private static final int COL_BORDER_SLOT = Color.parseColor("#888888");
    private static final int COL_BORDER_DEBUG = Color.parseColor("#FFDD00");
    private static final int COL_HIGHLIGHT = Color.parseColor("#CCFFFF00");

    private Game game;
    private GameListener listener;

    // ---- render mode ----
    private RenderMode renderMode = RenderMode.ATLAS;

    // ---- cached paints ----
    private Paint bgPaint, dimPaint, textPaint, buttonLabelPaint;
    private Paint overlayPaint, gameOverTextPaint;
    private Paint dpadPaint, dpadPressedPaint;
    private Paint buttonPaint, buttonPressPaint;
    private Paint healPaint, healPressedPaint;
    private Paint invPaint, invPressedPaint;
    private Paint zoomPaint, zoomPressedPaint;
    private Paint stairsPaint, stairsPressedPaint;
    private Paint savePaint, savePressedPaint;
    private Paint debugPaint, debugPressedPaint;
    private Paint slotPaint, slotPressedPaint;
    private Paint emptySlotPaint, hudPanelPaint;
    private Paint borderPaint, playerHighlightPaint;
    private Paint lightPaint;
    private Paint playerGlowPaint, enemyFallbackPaint, mapHintPaint, emptyStatePaint;
    private Shader lightShader;
    private int lightPx = -1;

    // ---- 2.5D depth + static atmosphere ----
    private static final float WALL_LIFT = 0.38f;
    private static final int WALL_VARIANTS = 6;
    private static final int FLOOR_VARIANTS = 6;
    private Bitmap[] wallVariants, floorVariants;
    private Paint shadowPaint, vignettePaint;
    private Shader vignetteShader;
    private int vignetteW = -1, vignetteTop = -1, vignetteBottom = -1;

    // ---- layout / geometry ----
    private final RectF rectF = new RectF();

    private final Rect[] dpadRects = new Rect[9];
    private final boolean[] dpadPressed = new boolean[9];
    private final Rect[] actionRects = new Rect[6]; // heal, inv, zoom, stairs, save, new
    private final boolean[] actionPressed = new boolean[6];
    private final Rect[] equipmentSlots = new Rect[11];
    private final boolean[] slotPressed = new boolean[11];
    private Rect btnDebugMode = new Rect();
    private boolean debugModeActive = false;
    private Paint newPaint, newPressedPaint;
    private Paint artifactPipOnPaint, artifactPipOffPaint, artifactDimPaint;

    // ---- system-bar insets + usable-area metrics ----
    private int insetLeft, insetTop, insetRight, insetBottom;
    private int padPx = 6, gapPx = 4;
    private int statusHeight = 30;
    private int gameAreaHeight = 0;

    // geometry cached from last draw for tap handling
    private int geomCamX, geomCamY, geomVW, geomVH;
    private float geomOffX, geomOffY, geomTile;

    private final Object buttonLock = new Object();

    // ---- fog of war ----
    private boolean[][] visible;
    private boolean[][] explored;
    private boolean fogDirty = true;
    private Dungeon fogDungeon;
    private int fogFloor = -1;
    private int fogPlayerX = -1, fogPlayerY = -1;

    // ---- sprite cache ----
    private Bitmap[] tileSprites;
    private int spritePx = -1;
    private final Map<String, Bitmap> glyphs = new HashMap<>();

    private Handler handler;
    private final Runnable[] moveRepeatables = new Runnable[9];
    private boolean showFullMap = false;

    // ---- inline message line (replaces native Toasts inside the game view) ----
    private static final long MESSAGE_DURATION_MS = 2500L;
    private CharSequence messageText;
    private long messageUntil;
    private Paint msgPaint;
    private Paint msgBgPaint;
    private final Runnable messageClear = new Runnable() {
        @Override public void run() {
            if (messageText != null) { messageText = null; invalidate(); }
        }
    };

    // ---- auto-explore (BFS, stops on events) ----
    private static final long AUTO_EXPLORE_STEP_MS = 110;
    private static final int AUTO_EXPLORE_MAX_STEPS = 4000;
    private static final int[] AE_DX = {0, 1, 0, -1};
    private static final int[] AE_DY = {-1, 0, 1, 0};
    private boolean autoExploreOn = false;
    private boolean autoExploreFresh = false;
    private int autoExploreSteps = 0;
    private Runnable autoExploreTick;


    // ---- HUD equipment slot -> inventory target ----
    private static final ItemType[] SLOT_TYPES = {
            ItemType.HELMET, ItemType.CHESTPLATE, ItemType.LEGGINGS, ItemType.BOOTS,
            ItemType.GLOVES, ItemType.WEAPON, ItemType.SHIELD, ItemType.AMULET,
            ItemType.RING, ItemType.CLOAK, ItemType.ARTIFACT
    };
    private static ItemType pendingInventoryTarget = null;

    /** Consumed by EquipmentActivity.onCreate to open the tapped slot's inventory. */
    public static ItemType consumePendingInventoryTarget() {
        ItemType t = pendingInventoryTarget;
        pendingInventoryTarget = null;
        return t;
    }

    public enum Direction {
        UP_LEFT(-1, -1), UP(0, -1), UP_RIGHT(1, -1), LEFT(-1, 0),
        RIGHT(1, 0), DOWN_LEFT(-1, 1), DOWN(0, 1), DOWN_RIGHT(1, 1);
        int dx, dy;
        Direction(int dx, int dy) { this.dx = dx; this.dy = dy; }
    }

    private static final Direction[] DPAD_DIRS = {
            Direction.UP_LEFT, Direction.UP, Direction.UP_RIGHT,
            Direction.LEFT, null, Direction.RIGHT,
            Direction.DOWN_LEFT, Direction.DOWN, Direction.DOWN_RIGHT
    };
    private static final String[] DPAD_LABELS = {"↖", "↑", "↗", "←", "⏸", "→", "↙", "↓", "↘"};
    private static final String[] SLOT_EMOJI = {"🪖","👕","👖","👢","🧤","⚔️","🛡️","📿","💍","🧥","✨"};
    private static final String PLAYER_GLYPH = "\uD83E\uDDD9\u200D\u2642\uFE0F";

    public interface GameListener {
        void onGameOver(Game.GameState state);
        void onQuitRequested();
        void onEncounter(Enemy enemy);
        void onInventoryRequested();
        void onHealRequested();
        void onStairsRequested();
        void onSaveRequested();
        void onNewGameRequested();
        void onToggleDebugMode();
        void onPlayerMoved();
        void onMerchantRequested();
        void onForgeRequested();
        void onTreasureDoorRequested(int x, int y);
    }

    public GameView(Context context) {
        super(context);
        init();
    }

    public GameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        handler = new Handler(Looper.getMainLooper());
        renderMode = Settings.getRenderMode(getContext());
        initPaints();
        initRects();

        // Consume the system-bar insets ourselves: the HUD and controls are
        // drawn inside (insetLeft..w-insetRight, insetTop..h-insetBottom).
        ViewCompat.setOnApplyWindowInsetsListener(this, (v, ins) -> {
            Insets b = ins.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            if (b.left != insetLeft || b.top != insetTop
                    || b.right != insetRight || b.bottom != insetBottom) {
                insetLeft = b.left;
                insetTop = b.top;
                insetRight = b.right;
                insetBottom = b.bottom;
                invalidate();
            }
            return ins;
        });
        ViewCompat.requestApplyInsets(this);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // Hide the purple ActionBar so the HUD starts right under the status bar.
        // (Can be moved to MainActivity.onCreate later; harmless here.)
        Context ctx = getContext();
        if (ctx instanceof AppCompatActivity) {
            ActionBar bar = ((AppCompatActivity) ctx).getSupportActionBar();
            if (bar != null) bar.hide();
        }
        ViewCompat.requestApplyInsets(this);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private void initPaints() {
        bgPaint = fill(COL_BG);

        dimPaint = new Paint();
        dimPaint.setStyle(Paint.Style.FILL);
        dimPaint.setColor(COL_DIM);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.parseColor("#E8E8FF"));
        textPaint.setTextSize(dp(15));
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setFakeBoldText(true);
        textPaint.setShadowLayer(3f, 0f, 2f, Color.BLACK);

        buttonLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        buttonLabelPaint.setColor(Color.WHITE);
        buttonLabelPaint.setTextSize(dp(20));
        buttonLabelPaint.setTextAlign(Paint.Align.CENTER);
        buttonLabelPaint.setFakeBoldText(true);

        overlayPaint = new Paint();
        overlayPaint.setColor(Color.argb(200, 0, 0, 0));

        gameOverTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gameOverTextPaint.setColor(Color.WHITE);
        gameOverTextPaint.setTextSize(dp(44));
        gameOverTextPaint.setTextAlign(Paint.Align.CENTER);
        gameOverTextPaint.setFakeBoldText(true);

        dpadPaint = fill(Color.parseColor("#0066FF"));
        dpadPressedPaint = fill(Color.parseColor("#0044AA"));

        buttonPaint = fill(Color.parseColor("#6A5ACD"));
        buttonPressPaint = fill(Color.parseColor("#4B3FA0"));

        healPaint = fill(Color.parseColor("#00CC66"));
        healPressedPaint = fill(Color.parseColor("#00AA55"));

        invPaint = fill(Color.parseColor("#9C27B0"));
        invPressedPaint = fill(Color.parseColor("#771FA0"));

        zoomPaint = fill(Color.parseColor("#2266DD"));
        zoomPressedPaint = fill(Color.parseColor("#1144BB"));

        stairsPaint = fill(Color.parseColor("#FF6600"));
        stairsPressedPaint = fill(Color.parseColor("#CC5200"));

        savePaint = fill(Color.parseColor("#666666"));
        savePressedPaint = fill(Color.parseColor("#444444"));
        newPaint = fill(Color.parseColor("#CC3333"));
        newPressedPaint = fill(Color.parseColor("#991F1F"));

        debugPaint = fill(Color.parseColor("#FFDD00"));
        debugPressedPaint = fill(Color.parseColor("#CCAA00"));

        slotPaint = fill(Color.parseColor("#333333"));
        slotPressedPaint = fill(Color.parseColor("#4466AA"));
        emptySlotPaint = fill(Color.parseColor("#1A1A1A"));
        hudPanelPaint = fill(0xAA0A0A14);

        artifactPipOnPaint  = fill(0xFFFFE066);
        artifactPipOffPaint = fill(0xFF2A2A3A);
        artifactDimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        artifactDimPaint.setAlpha(0x66);

        borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.5f));

        playerHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        playerHighlightPaint.setStyle(Paint.Style.STROKE);
        playerHighlightPaint.setStrokeWidth(dp(2f));
        playerHighlightPaint.setColor(COL_HIGHLIGHT);

        lightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        playerGlowPaint = fill(COL_PLAYER_GLOW);
        enemyFallbackPaint = fill(0xFFFF4444);

        mapHintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mapHintPaint.setColor(Color.WHITE);
        mapHintPaint.setTextAlign(Paint.Align.CENTER);
        mapHintPaint.setTextSize(dp(11));
        mapHintPaint.setShadowLayer(3f, 0f, 1f, Color.BLACK);

        emptyStatePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        emptyStatePaint.setColor(Color.WHITE);
        emptyStatePaint.setTextSize(dp(24));
        emptyStatePaint.setTextAlign(Paint.Align.CENTER);

        shadowPaint = fill(0x66000000);
        vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    private void initRects() {
        for (int i = 0; i < 9; i++) dpadRects[i] = new Rect();
        for (int i = 0; i < 6; i++) actionRects[i] = new Rect();
        for (int i = 0; i < 11; i++) equipmentSlots[i] = new Rect();
    }

    public void setGame(Game game) {
        this.game = game;
        fogDirty = true;
        invalidate();
    }

    public boolean[][] getExplored() {
        if (explored == null) return null;
        boolean[][] copy = new boolean[explored.length][];
        for (int y = 0; y < explored.length; y++) {
            if (explored[y] != null) copy[y] = explored[y].clone();
        }
        return copy;
    }

    private boolean[][] pendingExplored; // one-shot fog restore, consumed by updateFogIfNeeded
    /** Restores a saved fog map; pre-sizes visible so allocateFog does not wipe it. */
    public void setExplored(boolean[][] saved) {
        if (saved == null || saved.length == 0 || saved[0] == null) return;
        this.pendingExplored = saved;
        this.explored = saved;
        this.visible = new boolean[saved.length][saved[0].length];
        this.fogDirty = true;
    }

    public void setGameListener(GameListener listener) { this.listener = listener; }

    // =====================================================================
    //  Render mode
    // =====================================================================

    public void refreshRenderMode() {
        renderMode = Settings.getRenderMode(getContext());
        invalidate();
    }

    public RenderMode getRenderMode() { return renderMode; }

    public RenderMode toggleRenderMode() {
        renderMode = Settings.toggleRenderMode(getContext());
        invalidate();
        return renderMode;
    }

    // =====================================================================
    //  Fog of war
    // =====================================================================

    private void updateFogIfNeeded(Dungeon dungeon, Player player) {
        if (dungeon == null || player == null) return;

        int floor = 1;
        if (game != null && game.getDungeonManager() != null) {
            floor = game.getDungeonManager().getCurrentFloor();
        }

        if (dungeon != fogDungeon || floor != fogFloor) {
            fogDungeon = dungeon;
            fogFloor = floor;
            allocateFog(dungeon);
            if (pendingExplored != null) {
                boolean[][] p = pendingExplored;
                pendingExplored = null;
                if (p.length == dungeon.getHeight() && p[0].length == dungeon.getWidth()) {
                    explored = p;
                    visible = new boolean[p.length][p[0].length];
                }
            }
            fogDirty = true;
        }
        if (player.getX() != fogPlayerX || player.getY() != fogPlayerY) {
            fogPlayerX = player.getX();
            fogPlayerY = player.getY();
            fogDirty = true;
        }
        if (!fogDirty) return;

        computeFog(dungeon, player);
        fogDirty = false;
    }

    private void allocateFog(Dungeon dungeon) {
        int w = dungeon.getWidth();
        int h = dungeon.getHeight();
        if (visible == null || visible.length != h || visible[0].length != w) {
            visible = new boolean[h][w];
            explored = new boolean[h][w];
        } else {
            for (int y = 0; y < h; y++) {
                java.util.Arrays.fill(visible[y], false);
                java.util.Arrays.fill(explored[y], false);
            }
        }
    }

    private void computeFog(Dungeon dungeon, Player player) {
        int h = dungeon.getHeight();
        int w = dungeon.getWidth();
        if (visible == null || visible.length != h || visible[0].length != w) {
            allocateFog(dungeon);
        }
        for (int y = 0; y < h; y++) {
            java.util.Arrays.fill(visible[y], false);
        }

        int px = player.getX();
        int py = player.getY();
        int r = VISIBILITY_RADIUS;

        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                if (dx * dx + dy * dy > r * r + 1) continue;
                int tx = px + dx;
                int ty = py + dy;
                if (tx < 0 || ty < 0 || tx >= w || ty >= h) continue;
                if (lineOfSight(px, py, tx, ty, dungeon)) {
                    visible[ty][tx] = true;
                    explored[ty][tx] = true;
                }
            }
        }
        if (px >= 0 && py >= 0 && px < w && py < h) {
            visible[py][px] = true;
            explored[py][px] = true;
        }
    }

    /** Bresenham line; walls block, but the wall tile itself is visible. */
    private boolean lineOfSight(int x0, int y0, int x1, int y1, Dungeon dungeon) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;

        while (true) {
            if (x == x1 && y == y1) return true;
            int e2 = err * 2;
            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 < dx) { err += dx; y += sy; }
            if (x == x1 && y == y1) return true;
            if (dungeon.getTile(x, y) == Dungeon.TILE_WALL) return false;
        }
    }

    private boolean isVisible(int x, int y) {
        return visible != null && y >= 0 && y < visible.length && x >= 0 && x < visible[0].length
                && visible[y][x];
    }

    private boolean isExplored(int x, int y) {
        return explored != null && y >= 0 && y < explored.length && x >= 0 && x < explored[0].length
                && explored[y][x];
    }

    /** True once the player has seen this tile (current sight or remembered fog). */
    public boolean isExploredTile(int x, int y) {
        return isExplored(x, y);
    }

    private void markFogDirty() { fogDirty = true; }

    // =====================================================================
    //  Sprites / glyph cache
    // =====================================================================

    private void ensureSprites(float tilePx) {
        int px = Math.max(8, (int) Math.ceil(tilePx));
        if (tileSprites != null && px == spritePx) return;
        spritePx = px;

        tileSprites = new Bitmap[9];
        tileSprites[SPR_WALL] = buildWall(px, 0);
        tileSprites[SPR_FLOOR_A] = buildFloor(px, 0x10);
        tileSprites[SPR_FLOOR_B] = buildFloor(px, 0x06);
        tileSprites[SPR_GOLD] = buildGold(px);
        tileSprites[SPR_STAIRS] = buildStairs(px);
        tileSprites[SPR_CHEST] = buildChest(px);
        tileSprites[SPR_BOSS] = buildBoss(px);
        tileSprites[SPR_MERCHANT] = buildMerchant(px);
        tileSprites[SPR_FORGE] = buildForge(px);

        wallVariants = new Bitmap[WALL_VARIANTS];
        for (int i = 0; i < WALL_VARIANTS; i++) wallVariants[i] = buildWall(px, i);
        floorVariants = new Bitmap[FLOOR_VARIANTS];
        for (int i = 0; i < FLOOR_VARIANTS; i++) {
            floorVariants[i] = buildFloor(px, 0x10 + i * 7, 0.88f + (i % 3) * 0.07f, i);
        }
    }

    private Bitmap newSprite(int px) {
        return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
    }

    private Bitmap buildWall(int s, int variant) {
        Bitmap b = newSprite(s);
        Canvas c = new Canvas(b);
        float shade = 0.86f + (variant % 4) * 0.07f;   // 0.86 .. 1.07
        Paint p = fill(scaleColor(COL_WALL, shade));
        c.drawRect(0, 0, s, s, p);
        p.setColor(scaleColor(COL_WALL_TOP, shade));
        c.drawRect(0, 0, s, s * 0.22f, p);
        p.setColor(scaleColor(COL_WALL_EDGE, 1f));
        c.drawRect(0, s - Math.max(2f, s * 0.05f), s, s, p);
        float seam = Math.max(1f, s * 0.04f);
        c.drawRect(0, s * 0.52f, s, s * 0.52f + seam, p);

        // Brick coursing: offsets differ between variants so neighbours never align.
        boolean odd = (variant & 1) != 0;
        float row1 = odd ? 0.32f : 0.50f;
        c.drawRect(s * row1, 0, s * row1 + seam, s * 0.52f, p);
        float row2a = odd ? 0.10f : 0.25f;
        float row2b = row2a + 0.5f;
        c.drawRect(s * row2a, s * 0.52f, s * row2a + seam, s, p);
        c.drawRect(s * row2b, s * 0.52f, s * row2b + seam, s, p);

        // A thin lip where the top face meets the front face sells the depth.
        p.setColor(scaleColor(COL_WALL_TOP, shade * 1.18f));
        c.drawRect(0, s * 0.22f, s, s * 0.22f + Math.max(1f, seam * 0.5f), p);
        return b;
    }

    private Bitmap buildFloor(int s, int seed) {
        return buildFloor(s, seed, 1f, 0);
    }

    private Bitmap buildFloor(int s, int seed, float shade, int pattern) {
        Bitmap b = newSprite(s);
        Canvas c = new Canvas(b);
        Paint p = fill(scaleColor(COL_FLOOR, shade));
        c.drawRect(0, 0, s, s, p);
        float inset = s * (pattern == 0 ? 0.12f : 0.16f);
        p.setColor(scaleColor(COL_FLOOR_INNER, shade));
        c.drawRect(inset, inset, s - inset, s - inset, p);
        p.setColor(scaleColor(COL_FLOOR_EDGE, shade));
        float edge = Math.max(1f, s * 0.03f);
        c.drawRect(0, 0, s, edge, p);
        c.drawRect(0, 0, edge, s, p);
        int n = (seed >> 1) + 2;
        for (int i = 0; i < n; i++) {
            float fx = ((i * 37 + seed * 13) % 100) / 100f;
            float fy = ((i * 53 + seed * 29) % 100) / 100f;
            p.setColor(scaleColor(((i & 1) == 0) ? COL_FLOOR_INNER : COL_FLOOR, shade));
            c.drawRect(fx * (s - edge * 2), fy * (s - edge * 2),
                    fx * (s - edge * 2) + edge, fy * (s - edge * 2) + edge, p);
        }
        // A small crack so no two neighbouring tiles look identical.
        if (pattern % 2 == 1) {
            p.setColor(scaleColor(COL_FLOOR_EDGE, shade));
            float cx = s * (0.30f + 0.08f * pattern), cy = s * 0.66f;
            c.drawRect(cx, cy, cx + s * 0.18f, cy + edge, p);
        }
        return b;
    }

    private Bitmap buildGold(int s) {
        Bitmap b = buildFloor(s, 0x22);
        Canvas c = new Canvas(b);
        Paint p = fill(COL_GOLD);
        float cx = s / 2f, cy = s / 2f, r = s * 0.24f;
        c.drawCircle(cx, cy, r, p);
        p.setColor(COL_GOLD_HI);
        c.drawCircle(cx, cy, r * 0.55f, p);
        return b;
    }

    private Bitmap buildStairs(int s) {
        Bitmap b = buildFloor(s, 0x33);
        Canvas c = new Canvas(b);
        Paint p = fill(COL_STAIRS);
        float m = s * 0.18f;
        c.drawRoundRect(m, m, s - m, s - m, s * 0.12f, s * 0.12f, p);
        p.setColor(COL_STAIRS_HI);
        for (int i = 0; i < 3; i++) {
            float t = s * (0.34f + i * 0.12f);
            c.drawRect(s * 0.34f, t, s * 0.66f, t + Math.max(1.5f, s * 0.06f), p);
        }
        return b;
    }

    private Bitmap buildChest(int s) {
        Bitmap b = buildFloor(s, 0x44);
        Canvas c = new Canvas(b);
        Paint p = fill(COL_CHEST);
        float m = s * 0.18f;
        c.drawRoundRect(m, s * 0.38f, s - m, s - m, s * 0.06f, s * 0.06f, p);
        p.setColor(COL_CHEST_HI);
        c.drawRoundRect(m, s * 0.30f, s - m, s * 0.46f, s * 0.08f, s * 0.08f, p);
        p.setColor(Color.parseColor("#FFE24A"));
        c.drawRect(s * 0.44f, s * 0.44f, s * 0.56f, s * 0.58f, p);
        return b;
    }

    private Bitmap buildBoss(int s) {
        Bitmap b = buildFloor(s, 0x55);
        Canvas c = new Canvas(b);
        Paint p = fill(0x88E03A3A);
        c.drawCircle(s / 2f, s / 2f, s * 0.44f, p);
        p.setColor(COL_BOSS);
        c.drawCircle(s / 2f, s / 2f, s * 0.30f, p);
        p.setColor(Color.parseColor("#FFD7D7"));
        c.drawCircle(s * 0.41f, s * 0.44f, s * 0.07f, p);
        c.drawCircle(s * 0.59f, s * 0.44f, s * 0.07f, p);
        return b;
    }

    private Bitmap buildMerchant(int s) {
        Bitmap b = buildFloor(s, 0x66);
        Canvas c = new Canvas(b);
        Paint p = fill(COL_MERCHANT);
        float m = s * 0.20f;
        c.drawRoundRect(m, s * 0.30f, s - m, s - m, s * 0.18f, s * 0.18f, p);
        p.setColor(COL_MERCHANT_HI);
        c.drawCircle(s / 2f, s * 0.28f, s * 0.13f, p);
        p.setColor(Color.parseColor("#33100800"));
        c.drawRect(s * 0.42f, s * 0.52f, s * 0.46f, s * 0.60f, p);
        c.drawRect(s * 0.54f, s * 0.52f, s * 0.58f, s * 0.60f, p);
        return b;
    }

    private Bitmap buildForge(int s) {
        Bitmap b = buildFloor(s, 0x77);
        Canvas c = new Canvas(b);
        Paint p = fill(COL_FORGE);
        c.drawRoundRect(s * 0.16f, s * 0.42f, s * 0.84f, s * 0.84f, s * 0.08f, s * 0.08f, p);
        p.setColor(COL_FORGE_HI);
        c.drawRect(s * 0.22f, s * 0.30f, s * 0.78f, s * 0.44f, p);
        p.setColor(Color.parseColor("#FFFFD27A"));
        c.drawCircle(s / 2f, s * 0.26f, s * 0.09f, p);
        return b;
    }

    /** Deterministic per-tile hash, so a tile always gets the same variant. */
    private static int variantIndex(int wx, int wy, int count) {
        int h = wx * 73856093 ^ wy * 19349663;
        h ^= (h >>> 13);
        h *= 0x5bd1e995;
        h ^= (h >>> 15);
        return (h & 0x7fffffff) % count;
    }

    private Bitmap wallSprite(int wx, int wy) {
        if (wallVariants == null) return tileSprites[SPR_WALL];
        return wallVariants[variantIndex(wx, wy, WALL_VARIANTS)];
    }

    private Bitmap floorSprite(int wx, int wy) {
        if (floorVariants == null) return tileSprites[SPR_FLOOR_A];
        return floorVariants[variantIndex(wx, wy, FLOOR_VARIANTS)];
    }

    private static int scaleColor(int color, float f) {
        int a = Color.alpha(color);
        int r = Math.min(255, Math.max(0, Math.round(Color.red(color) * f)));
        int g = Math.min(255, Math.max(0, Math.round(Color.green(color) * f)));
        int bl = Math.min(255, Math.max(0, Math.round(Color.blue(color) * f)));
        return Color.argb(a, r, g, bl);
    }

    private int spriteFor(char tile, int wx, int wy) {
        if (tile == Dungeon.TILE_WALL) return SPR_WALL;
        if (tile == Dungeon.TILE_GOLD) return SPR_GOLD;
        if (tile == Dungeon.TILE_STAIRS) return SPR_STAIRS;
        if (tile == Dungeon.TILE_CHEST) return SPR_CHEST;
        if (tile == Dungeon.TILE_BOSS) return SPR_BOSS;
        if (tile == Dungeon.TILE_MERCHANT) return SPR_MERCHANT;
        if (tile == Dungeon.TILE_FORGE) return SPR_FORGE;
        if (tile == Dungeon.TILE_TREASURE_DOOR) return SPR_FORGE; // TODO: dedicated door sprite
        return ((wx * 73856093 ^ wy * 19349663) & 1) == 0 ? SPR_FLOOR_A : SPR_FLOOR_B;
    }

    /** Tile glyph used by the CLASSIC renderer (and trap overlays in ATLAS). */
    private static String classicTileGlyph(char t) {
        switch (t) {
            case Dungeon.TILE_WALL:   return "🧱";
            case Dungeon.TILE_GOLD:   return "💰";
            case Dungeon.TILE_STAIRS: return "🪜";
            case Dungeon.TILE_CHEST:  return "📦";
            case Dungeon.TILE_BOSS:   return "👺";
            case Dungeon.TILE_TRAP:   return "⚠️";
            case Dungeon.TILE_MERCHANT: return "\uD83E\uDDD9";
            case Dungeon.TILE_FORGE:  return "\u2692\uFE0F";
            case Dungeon.TILE_TREASURE_DOOR: return "\uD83D\uDD12"; // 🔒
            default:                  return "·";
        }
    }

    private Bitmap glyph(String emoji, float textSize) {
        int px = Math.max(8, Math.round(textSize));
        String key = emoji + "@" + px;
        Bitmap b = glyphs.get(key);
        if (b != null) return b;
        if (glyphs.size() > 256) glyphs.clear();

        int s = Math.max(8, (int) Math.ceil(textSize * 1.5f));
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(textSize);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText(emoji, s / 2f, s / 2f + textSize * 0.35f, p);
        glyphs.put(key, bmp);
        return bmp;
    }

    // =====================================================================
    //  Control layout (dp-based, no overlap)
    // =====================================================================

    private void ensureLayout(int w, int h) {
        if (w <= 0 || h <= 0) return;

        int pad = Math.round(dp(6));
        int gap = Math.round(dp(4));
        padPx = pad;
        gapPx = gap;

        statusHeight = Math.round(dp(30));

        int ctrlH = Math.max(Math.round(dp(150)),
                Math.round(h * BUTTON_AREA_HEIGHT_PERCENT / 100f));
        int maxCtrl = Math.round(h * 0.45f);
        if (ctrlH > maxCtrl) ctrlH = maxCtrl;
        gameAreaHeight = h - ctrlH;

        int top = gameAreaHeight + pad;
        int bottom = h - pad;
        int availH = Math.max(0, bottom - top);

        // ---- D-pad: 3x3, bottom-left
        int cell = (availH - 2 * gap) / 3;
        int maxCell = Math.round(dp(72));
        if (cell > maxCell) cell = maxCell;
        if (cell < 1) cell = 1;
        int dpadSide = cell * 3 + gap * 2;
        int dpadX0 = pad;
        int dpadY0 = bottom - dpadSide;

        synchronized (buttonLock) {
            for (int i = 0; i < 9; i++) {
                int col = i % 3, row = i / 3;
                int l = dpadX0 + col * (cell + gap);
                int t = dpadY0 + row * (cell + gap);
                dpadRects[i].set(l, t, l + cell, t + cell);
            }

            // ---- right panel: action buttons on top, equipment grid below
            int rx0 = dpadX0 + dpadSide + pad * 2;
            int rx1 = w - pad;
            int rw = Math.max(0, rx1 - rx0);

            int btnH = Math.round(dp(38));
            if (btnH * 2 + gap > availH) btnH = Math.max(1, (availH - gap) / 2);
            int btnW = Math.max(1, (rw - gap * 2) / 3);

            int row1 = top;
            int row2 = row1 + btnH + gap;
            actionRects[0].set(rx0, row1, rx0 + btnW, row1 + btnH);
            actionRects[1].set(rx0 + btnW + gap, row1, rx0 + 2 * btnW + gap, row1 + btnH);
            actionRects[2].set(rx0 + 2 * (btnW + gap), row1, rx0 + 3 * btnW + 2 * gap, row1 + btnH);
            actionRects[3].set(rx0, row2, rx0 + btnW, row2 + btnH);
            actionRects[4].set(rx0 + btnW + gap, row2, rx0 + 2 * btnW + gap, row2 + btnH);
            actionRects[5].set(rx0 + 2 * (btnW + gap), row2, rx0 + 3 * btnW + 2 * gap, row2 + btnH);

            // ---- equipment: 5 columns x 2 rows of normal slots + 2x2 artifact block, right-aligned
            int slotTop = row2 + btnH + gap;
            int slotAvail = bottom - slotTop;
            final int cols = 5;                 // normal slots per row
            final int totalCols = cols + 2;     // + 2-wide artifact block
            int slot = (rw - (totalCols - 1) * gap) / totalCols;
            int maxSlot = Math.round(dp(34));
            if (slot > maxSlot) slot = maxSlot;
            if (slotAvail > 0) {
                int fit = (slotAvail - gap) / 2;
                if (slot > fit) slot = fit;
            }
            if (slot < 1) slot = 1;
            int gridW = totalCols * slot + (totalCols - 1) * gap;
            int gx0 = rx1 - gridW;
            for (int i = 0; i < 10; i++) {
                int col = i % cols, row = i / cols;
                int sx = gx0 + col * (slot + gap);
                int sy = slotTop + row * (slot + gap);
                equipmentSlots[i].set(sx, sy, sx + slot, sy + slot);
            }
            // artifact block: 2x2, spans both rows at the right edge
            int ax = gx0 + cols * (slot + gap);
            int asz = slot * 2 + gap;
            equipmentSlots[10].set(ax, slotTop, ax + asz, slotTop + asz);
        }

        // ---- debug button: top-right of the game area, below the HUD strip
        int db = Math.round(dp(32));
        btnDebugMode.set(w - pad - db, statusHeight + pad, w - pad, statusHeight + pad + db);
    }

    // =====================================================================
    //  Draw
    // =====================================================================

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (game == null) { drawEmptyState(canvas, "Game not initialized"); return; }
        Dungeon dungeon = game.getDungeon();
        if (dungeon == null) { drawEmptyState(canvas, "Dungeon not loaded"); return; }
        Player player = game.getPlayer();
        if (player == null) { drawEmptyState(canvas, "Player not spawned"); return; }

        int fullW = getWidth();
        int fullH = getHeight();
        if (fullW <= 0 || fullH <= 0) return;

        canvas.drawRect(0, 0, fullW, fullH, bgPaint);

        int w = fullW - insetLeft - insetRight;
        int h = fullH - insetTop - insetBottom;
        if (w <= 0 || h <= 0) return;

        updateFogIfNeeded(dungeon, player);
        ensureLayout(w, h);

        int save = canvas.save();
        canvas.translate(insetLeft, insetTop);

        drawGameViewport(canvas, w, player);
        drawVignette(canvas, w);
        drawStatusBar(canvas, w, player);
        drawDPadButtons(canvas);
        drawActionButtons(canvas);
        drawEquipmentSlots(canvas);
        if (BuildConfig.DEBUG) drawDebugModeButton(canvas);

        String pickupMsg = game.consumePickupMessage();
        if (pickupMsg != null) showMessage(pickupMsg);
        drawMessage(canvas, w);

        Game.GameState state = game.getState();
        if (state != Game.GameState.PLAYING) {
            drawGameOverOverlay(canvas, w, gameAreaHeight + statusHeight);
        }

        canvas.restoreToCount(save);
    }

    // ---- message history: live tray + full log ----
    public static final int MSG_INFO = 0, MSG_LOOT = 1, MSG_WARN = 2, MSG_SYSTEM = 3;
    private static final int MSG_LOG_MAX = 40;
    private static final int MSG_TRAY_MAX = 3;

    private static final class MsgEntry {
        final String text;
        final int kind;
        final int floor;
        long until;
        int repeat = 1;
        MsgEntry(String text, int kind, int floor, long until) {
            this.text = text; this.kind = kind; this.floor = floor; this.until = until;
        }
    }

    private final java.util.ArrayDeque<MsgEntry> messageLog =
            new java.util.ArrayDeque<MsgEntry>();

    /** Shows a transient message centred in the black gap just above the controls. */
    public void showMessage(CharSequence text) { showMessage(text, MSG_INFO); }

    /** kind: MSG_INFO / MSG_LOOT / MSG_WARN / MSG_SYSTEM. */
    public void showMessage(CharSequence text, int kind) {
        if (text == null || text.length() == 0) return;
        String s = text.toString().trim();
        if (s.isEmpty()) return;
        long now = android.os.SystemClock.uptimeMillis();
        long dur = messageDurationFor(s);
        int floor = 0;
        if (game != null && game.getDungeonManager() != null) {
            try { floor = game.getDungeonManager().getCurrentFloor(); }
            catch (Exception ignored) { }
        }
        MsgEntry newest = messageLog.peekFirst();
        if (newest != null && newest.until >= now
                && newest.text.equals(s) && newest.kind == kind) {
            newest.repeat++;
            newest.until = now + dur;
        } else {
            messageLog.addFirst(new MsgEntry(s, kind, floor, now + dur));
            while (messageLog.size() > MSG_LOG_MAX) messageLog.removeLast();
        }
        messageText = text;
        messageUntil = now + dur;
        if (handler != null) {
            handler.removeCallbacks(messageClear);
            handler.postDelayed(messageClear, dur);
        }
        invalidate();
    }

    private static long messageDurationFor(String s) {
        long d = 1600L + 45L * s.length();
        return Math.max(2500L, Math.min(6000L, d));
    }

    private static int messageColor(int kind) {
        switch (kind) {
            case MSG_LOOT: return 0xFFFFE066;
            case MSG_WARN: return 0xFFFF7070;
            case MSG_SYSTEM: return 0xFFBFBFD8;
            default: return 0xFFFFFFFF;
        }
    }

    /** Newest-first live entries, up to MSG_TRAY_MAX. Returns how many were collected. */
    private int collectTray(MsgEntry[] out, long now) {
        int n = 0;
        for (MsgEntry e : messageLog) {
            if (e.until < now) continue;
            out[n++] = e;
            if (n == MSG_TRAY_MAX) break;
        }
        return n;
    }

    private boolean isMessageTrayTap(float x, float y) {
        if (messageLog.isEmpty()) return false;
        if (gameAreaHeight <= statusHeight + Math.round(dp(56))) return false;
        MsgEntry[] tmp = new MsgEntry[MSG_TRAY_MAX];
        int n = collectTray(tmp, android.os.SystemClock.uptimeMillis());
        if (n == 0) return false;
        float cy = gameAreaHeight - dp(28);
        float top = cy - (n - 1) * dp(22) - dp(18);
        float bottom = cy + dp(8);
        return y >= top && y <= bottom;
    }

    /** Full scrollback for this run: tap the message tray to open it. */
    private void showMessageLogDialog() {
        if (messageLog.isEmpty()) return;
        long now = android.os.SystemClock.uptimeMillis();
        StringBuilder sb = new StringBuilder();
        int prevFloor = -1;
        java.util.Iterator<MsgEntry> it = messageLog.descendingIterator();
        while (it.hasNext()) {
            MsgEntry e = it.next();
            if (e.floor > 0 && e.floor != prevFloor) {
                if (sb.length() > 0) sb.append('\n');
                sb.append("\u2014 Floor ").append(e.floor).append(" \u2014\n");
                prevFloor = e.floor;
            }
            sb.append(e.text);
            if (e.repeat > 1) sb.append("  \u00D7").append(e.repeat);
            if (e.until < now) sb.append("   (earlier)");
            sb.append('\n');
        }
        final android.widget.TextView tv = new android.widget.TextView(getContext());
        tv.setText(sb.toString().trim());
        tv.setPadding(48, 32, 48, 32);
        tv.setTextSize(13f);
        final android.widget.ScrollView sv = new android.widget.ScrollView(getContext());
        sv.addView(tv);
        new androidx.appcompat.app.AlertDialog.Builder(getContext())
                .setTitle("Message log")
                .setView(sv)
                .setPositiveButton("Close", null)
                .show();
        sv.post(new Runnable() {
            @Override public void run() { sv.fullScroll(android.view.View.FOCUS_DOWN); }
        });
    }

    private void drawMessage(Canvas canvas, int w) {
        if (w <= 0 || messageLog.isEmpty()) return;
        long now = android.os.SystemClock.uptimeMillis();
        MsgEntry[] tray = new MsgEntry[MSG_TRAY_MAX];
        int n = collectTray(tray, now);
        if (n == 0) return;
        if (gameAreaHeight <= statusHeight + Math.round(dp(56))) return;
        if (msgPaint == null) {
            msgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            msgPaint.setTextAlign(Paint.Align.CENTER);
            msgPaint.setFakeBoldText(true);
            msgBgPaint = fill(0xCC000000);
        }
        float cx = w / 2f;
        float lineH = dp(22);
        float cy = gameAreaHeight - dp(28);
        float maxTextW = Math.max(dp(40), w - dp(24) - dp(20));
        for (int i = 0; i < n; i++) {
            MsgEntry e = tray[i];                        // 0 = newest, drawn lowest
            float y = cy - i * lineH;
            if (y - dp(18) < statusHeight + dp(2)) break;   // never ride up into the HUD
            String s = e.text;
            if (e.repeat > 1) s = s + "  \u00D7" + e.repeat;
            float ts = Math.max(dp(11), dp(15) * (1f - 0.1f * i));
            msgPaint.setTextSize(ts);
            while (ts > dp(10) && msgPaint.measureText(s) > maxTextW) {
                ts *= 0.94f;
                msgPaint.setTextSize(ts);
            }
            float tw = Math.min(msgPaint.measureText(s), maxTextW);
            int alpha = Math.max(96, 235 - i * 70);
            msgPaint.setColor((messageColor(e.kind) & 0x00FFFFFF) | (alpha << 24));
            msgBgPaint.setAlpha(Math.max(90, 204 - i * 50));
            rectF.set(cx - tw / 2f - dp(10), y - dp(17), cx + tw / 2f + dp(10), y + dp(6));
            canvas.drawRoundRect(rectF, dp(10), dp(10), msgBgPaint);
            int save = canvas.save();
            canvas.clipRect(rectF);
            canvas.drawText(s, cx, y, msgPaint);
            canvas.restoreToCount(save);
        }
    }

    private void drawVignette(Canvas canvas, int w) {
        if (showFullMap || w <= 0) return;
        int top = statusHeight;
        int bottom = gameAreaHeight;
        if (bottom - top <= 1) return;
        ensureVignette(w, top, bottom);
        int save = canvas.save();
        canvas.clipRect(0, top, w, bottom);
        rectF.set(0, top, w, bottom);
        canvas.drawRect(rectF, vignettePaint);
        canvas.restoreToCount(save);
    }

    private void ensureVignette(int w, int top, int bottom) {
        if (vignetteShader != null && vignetteW == w
                && vignetteTop == top && vignetteBottom == bottom) return;
        vignetteW = w;
        vignetteTop = top;
        vignetteBottom = bottom;
        float cx = w / 2f;
        float cy = (top + bottom) / 2f;
        float r = (float) Math.hypot(w / 2f, (bottom - top) / 2f);
        vignetteShader = new RadialGradient(cx, cy, r,
                new int[]{0x00000000, 0x00000000, 0x44000000, 0x88000000},
                new float[]{0f, 0.58f, 0.86f, 1f}, Shader.TileMode.CLAMP);
        vignettePaint.setShader(vignetteShader);
    }

    private void drawEmptyState(Canvas canvas, String message) {
        canvas.drawRect(0, 0, getWidth(), getHeight(), bgPaint);
        canvas.drawText(message, getWidth() / 2f, getHeight() / 2f, emptyStatePaint);
    }

    private void drawGameViewport(Canvas canvas, int w, Player player) {
        if (showFullMap) {
            drawFullMap(canvas, w, insetTop + (getHeight() - insetTop - insetBottom));
            return;
        }
        Dungeon dungeon = game.getDungeon();
        if (dungeon == null) return;

        int vpTop = statusHeight;
        int vpHeight = Math.max(1, gameAreaHeight - vpTop);

        int vw = Math.min(VIEWPORT_TILES, dungeon.getWidth());
        int vh = Math.min(VIEWPORT_TILES, dungeon.getHeight());

        int camX = clamp(player.getX() - VIEWPORT_RADIUS, 0, Math.max(0, dungeon.getWidth() - vw));
        int camY = clamp(player.getY() - VIEWPORT_RADIUS, 0, Math.max(0, dungeon.getHeight() - vh));

        float tile = Math.min((float) w / vw, (float) vpHeight / vh);

        float offX = (w - vw * tile) / 2f;
        float offY = vpTop + (vpHeight - vh * tile) / 2f;

        geomCamX = camX; geomCamY = camY; geomVW = vw; geomVH = vh;
        geomOffX = offX; geomOffY = offY; geomTile = tile;

        if (renderMode == RenderMode.ATLAS) {
            ensureSprites(tile);
        }
        ensureLightShader((int) Math.ceil(tile));

        // Floors and objects first, then entities, then the raised walls last,
        // so a wall hides the feet of a character standing on the row above it.
        drawDungeon(canvas, dungeon, offX, offY, camX, camY, vw, vh, tile, false);
        drawLight(canvas, player, offX, offY, camX, camY, tile);
        drawEnemies(canvas, offX, offY, camX, camY, vw, vh, tile);
        drawPlayer(canvas, offX, offY, player.getX(), player.getY(), camX, camY, tile);
        drawDungeon(canvas, dungeon, offX, offY, camX, camY, vw, vh, tile, true);
    }

    private void ensureLightShader(int px) {
        if (lightShader != null && lightPx == px) return;
        lightPx = px;
        float radius = VISIBILITY_RADIUS * px * 1.15f;
        lightShader = new RadialGradient(0f, 0f, radius,
                new int[]{0x00000000, 0x00000000, 0x80000000, 0xB0000000},
                new float[]{0f, 0.55f, 0.85f, 1f}, Shader.TileMode.CLAMP);
        lightPaint.setShader(lightShader);
    }

    private void drawDungeon(Canvas canvas, Dungeon dungeon, float offX, float offY,
                             int camX, int camY, int vw, int vh, float tile,
                             boolean wallsPass) {
        int dw = dungeon.getWidth();
        int dh = dungeon.getHeight();

        for (int y = 0; y < vh; y++) {
            int wy = camY + y;
            if (wy >= dh) continue;
            for (int x = 0; x < vw; x++) {
                int wx = camX + x;
                if (wx >= dw) continue;
                if (!isExplored(wx, wy)) continue;

                char t = dungeon.getTile(wx, wy);
                boolean isWall = (t == Dungeon.TILE_WALL);
                if (wallsPass) {
                    if (!isWall) continue;
                } else if (isWall && renderMode == RenderMode.ATLAS) {
                    continue; // raised walls are drawn in the second pass
                }

                float xp = offX + x * tile;
                float yp = offY + y * tile;
                drawTile(canvas, t, wx, wy, xp, yp, tile);

                if (!isVisible(wx, wy)) {
                    float lift = (isWall && renderMode == RenderMode.ATLAS)
                            ? tile * WALL_LIFT : 0f;
                    rectF.set(xp, yp - lift, xp + tile, yp + tile);
                    canvas.drawRect(rectF, dimPaint);
                }
            }
        }
    }

    private void drawTile(Canvas canvas, char t, int wx, int wy,
                          float xp, float yp, float tile) {
        if (renderMode == RenderMode.ATLAS) {
            if (t == Dungeon.TILE_WALL) {
                float lift = tile * WALL_LIFT;
                rectF.set(xp, yp - lift, xp + tile, yp + tile);
                canvas.drawBitmap(wallSprite(wx, wy), null, rectF, null);
                return;
            }
            rectF.set(xp, yp, xp + tile, yp + tile);
            int si = spriteFor(t, wx, wy);
            Bitmap sp = (si == SPR_FLOOR_A || si == SPR_FLOOR_B)
                    ? floorSprite(wx, wy) : tileSprites[si];
            canvas.drawBitmap(sp, null, rectF, null);
            if (t == Dungeon.TILE_TRAP) {
                Bitmap g = glyph(classicTileGlyph(t), tile * 0.7f);
                canvas.drawBitmap(g, xp + tile / 2f - g.getWidth() / 2f,
                        yp + tile / 2f - g.getHeight() / 2f, null);
            }
        } else {
            Bitmap g = glyph(classicTileGlyph(t), tile * 0.95f);
            canvas.drawBitmap(g, xp + tile / 2f - g.getWidth() / 2f,
                    yp + tile / 2f - g.getHeight() / 2f, null);
        }
    }

    private void drawLight(Canvas canvas, Player player, float offX, float offY,
                           int camX, int camY, float tile) {
        if (lightShader == null) return;
        float cx = offX + (player.getX() - camX + 0.5f) * tile;
        float cy = offY + (player.getY() - camY + 0.5f) * tile;
        float radius = VISIBILITY_RADIUS * tile * 1.15f;

        int save = canvas.save();
        canvas.translate(cx, cy);
        rectF.set(-radius, -radius, radius, radius);
        canvas.drawRect(rectF, lightPaint);
        canvas.restoreToCount(save);
    }

    private void drawPlayer(Canvas canvas, float offX, float offY, int px, int py,
                            int camX, int camY, float tile) {
        int rx = px - camX;
        int ry = py - camY;
        if (rx < 0 || ry < 0 || rx > geomVW || ry > geomVH) return;
        float cx = offX + (rx + 0.5f) * tile;
        float cy = offY + (ry + 0.5f) * tile;

        rectF.set(cx - tile * 0.34f, cy + tile * 0.24f,
                cx + tile * 0.34f, cy + tile * 0.44f);
        canvas.drawOval(rectF, shadowPaint);

        canvas.drawCircle(cx, cy, tile * 0.46f, playerGlowPaint);

        Bitmap g = glyph(PLAYER_GLYPH, tile * 0.8f);
        canvas.drawBitmap(g, cx - g.getWidth() / 2f, cy - g.getHeight() / 2f, null);
    }

    private void drawEnemies(Canvas canvas, float offX, float offY, int camX, int camY,
                             int vw, int vh, float tile) {
        List<Enemy> enemies = game.getEnemies();
        if (enemies == null) return;
        for (Enemy e : enemies) {
            if (e == null) continue;
            int rx = e.getX() - camX;
            int ry = e.getY() - camY;
            if (rx < 0 || ry < 0 || rx >= vw || ry >= vh) continue;
            if (!isVisible(e.getX(), e.getY())) continue;

            float cx = offX + (rx + 0.5f) * tile;
            float cy = offY + (ry + 0.5f) * tile;

            rectF.set(cx - tile * 0.30f, cy + tile * 0.22f,
                    cx + tile * 0.30f, cy + tile * 0.42f);
            canvas.drawOval(rectF, shadowPaint);

            if (e.isDead()) {
                Bitmap sk = glyph("⚰️", tile * 0.7f);
                canvas.drawBitmap(sk, cx - sk.getWidth() / 2f, cy - sk.getHeight() / 2f, null);
            } else {
                String emoji = e.getEmoji();
                if (emoji != null && !emoji.isEmpty()) {
                    Bitmap g = glyph(emoji, tile * 0.85f * enemyScale(e));
                    canvas.drawBitmap(g, cx - g.getWidth() / 2f, cy - g.getHeight() / 2f, null);
                } else {
                    canvas.drawCircle(cx, cy, tile * ENEMY_RADIUS, enemyFallbackPaint);
                }
            }
        }
    }

    private float enemyScale(Enemy e) {
        if (e == null) return 1f;
        if (e.isBoss()) return 3f;
        return e.getType() != null ? e.getType().getRenderScale() : 1f;
    }

    private void drawStatusBar(Canvas canvas, int w, Player player) {
        if (player == null) return;
        float m = dp(4);
        rectF.set(m, m, w - m, statusHeight - m);
        canvas.drawRoundRect(rectF, dp(10), dp(10), hudPanelPaint);
        borderPaint.setColor(Color.parseColor("#5A5A88"));
        canvas.drawRoundRect(rectF, dp(10), dp(10), borderPaint);

        int floor = (game != null && game.getDungeonManager() != null)
                ? game.getDungeonManager().getCurrentFloor() : 1;
        int potions = 0;
        if (player.getInventory() != null) {
            potions = player.getInventory().getHealthPotions();
        }
        String status = "LVL " + player.getLevel() + "   XP " + player.getExperience()
                + "   HP " + player.getCurrentHealth() + "/" + player.getMaxHealth()
                + "   Gold " + player.getGoldCollected()
                + "   Potions " + potions + "   Floor " + floor;

        // Shrink-to-fit so the HUD line can never be cut off.
        float ts = dp(15);
        textPaint.setTextSize(ts);
        float avail = w - 2 * padPx - 2 * dp(8);
        while (textPaint.measureText(status) > avail && ts > dp(8)) {
            ts *= 0.94f;
            textPaint.setTextSize(ts);
        }

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = statusHeight / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(status, padPx + dp(4), baseline, textPaint);
    }

    // ---- buttons ----

    private void drawDPadButtons(Canvas canvas) {
        float r = dp(10);
        synchronized (buttonLock) {
            for (int i = 0; i < 9; i++) {
                Rect rc = dpadRects[i];
                canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, r, r,
                        (dpadPressed[i] || (i == 4 && autoExploreOn))
                                ? dpadPressedPaint : dpadPaint);
                borderPaint.setColor(COL_BORDER_BLUE);
                canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, r, r, borderPaint);
                String dpadLabel = (i == 4)
                        ? (autoExploreOn ? "\u25A0" : "\u27F3")
                        : DPAD_LABELS[i];
                drawBtnText(canvas, rc.centerX(), rc.centerY(), dpadLabel,
                        rc.height() * 0.42f);
            }
        }
    }

    private void drawActionButtons(Canvas canvas) {
        drawActionBtn(canvas, actionRects[0], actionPressed[0], healPaint, healPressedPaint,
                COL_BORDER_HEAL, "🧪");
        drawActionBtn(canvas, actionRects[1], actionPressed[1], invPaint, invPressedPaint,
                COL_BORDER_INV, "🎒");
        drawActionBtn(canvas, actionRects[2], actionPressed[2], zoomPaint, zoomPressedPaint,
                COL_BORDER_ZOOM, showFullMap ? "📍" : "🔍");
        drawActionBtn(canvas, actionRects[3], actionPressed[3], stairsPaint, stairsPressedPaint,
                COL_BORDER_STAIRS, "🚪");
        drawActionBtn(canvas, actionRects[4], actionPressed[4], savePaint, savePressedPaint,
                COL_BORDER_SAVE, "💾");
        drawActionBtn(canvas, actionRects[5], actionPressed[5], newPaint, newPressedPaint,
                COL_BORDER_NEW, "NEW");
    }

    private void drawActionBtn(Canvas canvas, Rect r, boolean pressed, Paint normal, Paint press,
                               int borderColor, String label) {
        float rad = dp(10);
        canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, rad, rad, pressed ? press : normal);
        borderPaint.setColor(borderColor);
        canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, rad, rad, borderPaint);
        drawBtnText(canvas, r.centerX(), r.centerY(), label, r.height() * 0.5f);
    }

    private void drawEquipmentSlots(Canvas canvas) {
        float rad = dp(5);
        InventorySystem inv = null;
        if (game != null && game.getPlayer() != null) {
            inv = game.getPlayer().getInventory();
        }
        synchronized (buttonLock) {
            for (int i = 0; i < 11; i++) {
                Rect rc = equipmentSlots[i];
                if (i == 10) { drawArtifactSlot(canvas, rc, inv, rad); continue; }
                Equipment eq = (inv != null) ? inv.getEquipped(SLOT_TYPES[i]) : null;
                boolean filled = eq != null;

                canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, rad, rad,
                        slotPressed[i] ? slotPressedPaint
                                : (filled ? slotPaint : emptySlotPaint));
                borderPaint.setColor(filled ? COL_BORDER_SLOT : 0x444444);
                canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, rad, rad, borderPaint);

                if (filled) {
                    Bitmap g = glyph(SLOT_EMOJI[i], rc.height() * 0.75f);
                    canvas.drawBitmap(g, rc.centerX() - g.getWidth() / 2f,
                            rc.centerY() - g.getHeight() / 2f, null);
                }
            }
        }
    }

    /** 2x2 Prism Shard block: glyph centred, one pip per equipped shard (up to 3). */
    private void drawArtifactSlot(Canvas canvas, Rect rc, InventorySystem inv, float rad) {
        int pieces = (inv != null) ? inv.getArtifactCount() : 0;
        boolean filled = pieces > 0;

        canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, rad, rad,
                slotPressed[10] ? slotPressedPaint : (filled ? slotPaint : emptySlotPaint));
        borderPaint.setColor(filled ? COL_BORDER_SLOT : 0x444444);
        canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, rad, rad, borderPaint);

        float pipR = Math.max(dp(2f), rc.height() * 0.055f);
        float pipsReserve = pipR * 2f + dp(6f);
        Bitmap g = glyph(SLOT_EMOJI[10], rc.height() * 0.52f);
        canvas.drawBitmap(g, rc.centerX() - g.getWidth() / 2f,
                rc.centerY() - pipsReserve / 2f - g.getHeight() / 2f,
                filled ? null : artifactDimPaint);

        float step = pipR * 3f;
        float x0 = rc.centerX() - step;
        float cy = rc.bottom - pipR - dp(4f);
        for (int i = 0; i < 3; i++) {
            canvas.drawCircle(x0 + i * step, cy, pipR,
                    i < pieces ? artifactPipOnPaint : artifactPipOffPaint);
        }
    }

    private void drawDebugModeButton(Canvas canvas) {
        Rect rc = btnDebugMode;
        float rad = dp(8);
        canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, rad, rad,
                debugModeActive ? debugPressedPaint : debugPaint);
        borderPaint.setColor(COL_BORDER_DEBUG);
        canvas.drawRoundRect(rc.left, rc.top, rc.right, rc.bottom, rad, rad, borderPaint);
        drawBtnText(canvas, rc.centerX(), rc.centerY(), "⚡", rc.height() * 0.55f);
    }

    private void drawBtnText(Canvas canvas, float cx, float cy, String label, float size) {
        buttonLabelPaint.setTextSize(size);
        Paint.FontMetrics fm = buttonLabelPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, cx, baseline, buttonLabelPaint);
    }

    private void drawGameOverOverlay(Canvas canvas, int width, int height) {
        canvas.drawRect(0, 0, width, height, overlayPaint);
        String msg = game.getState() == Game.GameState.WON ? "YOU WIN!" : "GAME OVER";
        gameOverTextPaint.setTextSize(Math.min(dp(44), width * 0.11f));
        canvas.drawText(msg, width / 2f, height / 2f, gameOverTextPaint);
    }

    private void drawFullMap(Canvas canvas, int w, int h) {
        Dungeon dungeon = game.getDungeon();
        if (dungeon == null) return;

        int mapHeight = Math.max(1, gameAreaHeight - statusHeight);
        float tile = Math.min((float) w / dungeon.getWidth(),
                (float) mapHeight / dungeon.getHeight());
        float offsetX = (w - tile * dungeon.getWidth()) / 2f;
        float offsetY = statusHeight + (mapHeight - tile * dungeon.getHeight()) / 2f;

        if (renderMode == RenderMode.ATLAS) {
            ensureSprites(tile);
        }

        for (int y = 0; y < dungeon.getHeight(); y++) {
            for (int x = 0; x < dungeon.getWidth(); x++) {
                if (!isExplored(x, y)) continue;
                float xp = offsetX + x * tile;
                float yp = offsetY + y * tile;
                char t = dungeon.getTile(x, y);
                drawTile(canvas, t, x, y, xp, yp, tile);
                if (!isVisible(x, y)) {
                    float lift = (t == Dungeon.TILE_WALL && renderMode == RenderMode.ATLAS)
                            ? tile * WALL_LIFT : 0f;
                    rectF.set(xp, yp - lift, xp + tile, yp + tile);
                    canvas.drawRect(rectF, dimPaint);
                }
            }
        }

        Player player = game.getPlayer();
        if (player != null) {
            float px = offsetX + (player.getX() + 0.5f) * tile;
            float py = offsetY + (player.getY() + 0.5f) * tile;
            Bitmap g = glyph(PLAYER_GLYPH, tile);
            canvas.drawBitmap(g, px - g.getWidth() / 2f, py - g.getHeight() / 2f, null);
            canvas.drawCircle(px, py, tile * 0.5f, playerHighlightPaint);
        }

        List<Enemy> enemies = game.getEnemies();
        if (enemies != null) {
            for (Enemy e : enemies) {
                if (e == null || e.isDead()) continue;
                if (!isVisible(e.getX(), e.getY())) continue;
                float ex = offsetX + (e.getX() + 0.5f) * tile;
                float ey = offsetY + (e.getY() + 0.5f) * tile;
                String emoji = e.getEmoji();
                Bitmap g = glyph(emoji != null ? emoji : "👹", tile * 0.9f * enemyScale(e));
                canvas.drawBitmap(g, ex - g.getWidth() / 2f, ey - g.getHeight() / 2f, null);
            }
        }

        canvas.drawText("FULL MAP - tap 🔍 to return", w / 2f, statusHeight + dp(16), mapHintPaint);
    }

    // =====================================================================
    //  Touch
    // =====================================================================

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null) return true;
        int action = event.getActionMasked();
        float x = event.getX() - insetLeft;
        float y = event.getY() - insetTop;

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                handleTouchDown(x, y);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                handleTouchUp();
                break;
            default:
                break;
        }
        invalidate();
        return true;
    }

    private void handleTouchDown(float x, float y) {
        if (game == null) return;

        int w = getWidth() - insetLeft - insetRight;
        int h = getHeight() - insetTop - insetBottom;
        if (w <= 0 || h <= 0) return;
        ensureLayout(w, h);

        int xi = (int) x;
        int yi = (int) y;

        // Action buttons
        for (int i = 0; i < 6; i++) {
            if (actionRects[i].contains(xi, yi)) {
                synchronized (buttonLock) { actionPressed[i] = true; }
                switch (i) {
                    case 0: if (listener != null) listener.onHealRequested(); break;
                    case 1: if (listener != null) listener.onInventoryRequested(); break;
                    case 2:
                        showFullMap = !showFullMap;
                        showMessage(showFullMap ? "Full Map ON" : "Normal View");
                        break;
                    case 3: if (listener != null) listener.onStairsRequested(); break;
                    case 4: if (listener != null) listener.onSaveRequested(); break;
                    case 5: if (listener != null) listener.onNewGameRequested(); break;
                    default: break;
                }
                return;
            }
        }

        // Equipment slots
        for (int i = 0; i < 11; i++) {
            if (equipmentSlots[i].contains(xi, yi)) {
                synchronized (buttonLock) { slotPressed[i] = true; }
                pendingInventoryTarget = SLOT_TYPES[i];
                if (listener != null) listener.onInventoryRequested();
                return;
            }
        }

        // Debug button
        if (BuildConfig.DEBUG && btnDebugMode.contains(xi, yi)) {
            synchronized (buttonLock) { debugModeActive = !debugModeActive; }
            if (listener != null) listener.onToggleDebugMode();
            showMessage(debugModeActive ? "Debug Mode ON" : "Debug Mode OFF");
            return;
        }

        // D-pad
        for (int i = 0; i < 9; i++) {
            if (dpadRects[i].contains(xi, yi)) {
                if (i == 4) { toggleAutoExplore(); return; }
                Direction dir = DPAD_DIRS[i];
                if (dir == null) return;
                stopAutoExplore(null, false);
                synchronized (buttonLock) { dpadPressed[i] = true; }
                handleSingleMove(dir);
                startAutoMove(i, dir);
                return;
            }
        }

        // Message tray: a tap opens the log instead of walking the player.
        if (isMessageTrayTap(xi, yi)) { showMessageLogDialog(); return; }

        // Tap to move
        if (y >= statusHeight && y < gameAreaHeight) {
            handleTapMove(x, y);
        }
    }

    private void handleTouchUp() {
        for (int i = 0; i < 9; i++) stopAutoMove(i);
        synchronized (buttonLock) {
            for (int i = 0; i < 9; i++) dpadPressed[i] = false;
            for (int i = 0; i < 6; i++) actionPressed[i] = false;
            for (int i = 0; i < 11; i++) slotPressed[i] = false;
        }
    }

    private void startAutoMove(int idx, Direction dir) {
        if (dir == null || moveRepeatables[idx] != null) return;
        moveRepeatables[idx] = new Runnable() {
            @Override
            public void run() {
                handleSingleMove(dir);
                if (moveRepeatables[idx] == this) {
                    handler.postDelayed(this, REPEAT_DELAY_MS);
                }
            }
        };
        handler.postDelayed(moveRepeatables[idx], INITIAL_DELAY_MS);
    }

    private void stopAutoMove(int idx) {
        if (moveRepeatables[idx] != null) {
            handler.removeCallbacks(moveRepeatables[idx]);
            moveRepeatables[idx] = null;
        }
    }


    // =================================================================
    //  Auto-explore: BFS toggle with event interrupts
    // =================================================================

    private void toggleAutoExplore() {
        if (autoExploreOn) {
            stopAutoExplore("Auto-explore OFF", true);
            return;
        }
        if (game == null || game.getState() != Game.GameState.PLAYING) return;
        autoExploreOn = true;
        autoExploreSteps = 0;
        autoExploreFresh = true;
        showMessage("Auto-explore ON");
        scheduleAutoExploreTick();
        invalidate();
    }

    private final java.util.Set<Long> npcHandled = new java.util.HashSet<>();
    private int npcHandledFloor = -1;

    private void syncNpcHandledFloor() {
        int f = (game != null && game.getDungeonManager() != null)
                ? game.getDungeonManager().getCurrentFloor() : 1;
        if (f != npcHandledFloor) {
            npcHandledFloor = f;
            npcHandled.clear();
        }
    }

    private static long npcKey(int x, int y) {
        return ((long) x << 32) ^ (y & 0xffffffffL);
    }

    private void markNpcHandled(int x, int y) {
        syncNpcHandledFloor();
        npcHandled.add(npcKey(x, y));
    }

    private boolean isNpcHandled(int x, int y) {
        syncNpcHandledFloor();
        return npcHandled.contains(npcKey(x, y));
    }

    private void stopAutoExplore(String msg, boolean toast) {
        autoExploreOn = false;
        if (autoExploreTick != null) {
            handler.removeCallbacks(autoExploreTick);
            autoExploreTick = null;
        }
        if (toast && msg != null && getContext() != null) {
            showMessage(msg);
        }
        invalidate();
    }

    private void scheduleAutoExploreTick() {
        final Runnable r = new Runnable() {
            @Override
            public void run() {
                if (autoExploreTick != this) return;
                autoExploreTick = null;
                if (!autoExploreOn) return;
                if (autoExploreOneStep()) scheduleAutoExploreTick();
            }
        };
        autoExploreTick = r;
        handler.postDelayed(r, AUTO_EXPLORE_STEP_MS);
    }

    /** @return true to keep exploring, false when the loop must stop. */
    private boolean autoExploreOneStep() {
        boolean fresh = autoExploreFresh;
        autoExploreFresh = false;
        if (game == null || game.getState() != Game.GameState.PLAYING) {
            stopAutoExplore(null, false);
            return false;
        }
        Player p = game.getPlayer();
        Dungeon d = game.getDungeon();
        if (p == null || d == null) {
            stopAutoExplore(null, false);
            return false;
        }
        if (++autoExploreSteps > AUTO_EXPLORE_MAX_STEPS) {
            stopAutoExplore("Auto-explore: step limit reached", true);
            return false;
        }

        // Make sure explored reflects the last move before planning.
        updateFogIfNeeded(d, p);

        // Boss in sight: stop before walking into it.
        List<Enemy> enemies = game.getEnemies();
        if (enemies != null) {
            for (Enemy e : enemies) {
                if (e != null && !e.isDead() && e.isBoss()
                        && isVisible(e.getX(), e.getY())) {
                    stopAutoExplore("Auto-explore stopped: boss in sight", true);
                    return false;
                }
            }
        }

        // NPCs are bump-to-interact: stop when standing next to one.
        int px = p.getX();
        int py = p.getY();
        if (!fresh) for (int k = 0; k < 4; k++) {
            int nx = px + AE_DX[k], ny = py + AE_DY[k];
            char t = d.getTile(nx, ny);
            if (t == Dungeon.TILE_MERCHANT || t == Dungeon.TILE_FORGE
                    || t == Dungeon.TILE_TREASURE_DOOR) {
                if (isNpcHandled(nx, ny)) continue;
                boolean merchant = (t == Dungeon.TILE_MERCHANT);
                boolean door = (t == Dungeon.TILE_TREASURE_DOOR);
                markNpcHandled(nx, ny);
                stopAutoExplore("Auto-explore stopped: "
                        + (door ? "sealed door" : (merchant ? "merchant" : "forge")), true);
                if (listener != null) {
                    if (door) listener.onTreasureDoorRequested(nx, ny);
                    else if (merchant) listener.onMerchantRequested();
                    else listener.onForgeRequested();
                }
                return false;
            }
        }

        if (explored == null) {
            stopAutoExplore("Auto-explore: map not ready", true);
            return false;
        }

        // 1) Nearest known monster / event, in the fewest steps (BFS).
        int[] step = AutoExplorer.nextStepToward(d, px, py,
                buildExploreTargets(d, explored, px, py));
        // 2) Nothing known yet: explore the frontier to discover one.
        if (step == null) step = AutoExplorer.nextStep(d, explored, px, py);
        if (step == null) {
            stopAutoExplore("Auto-explore: nothing left to explore", true);
            return false;
        }

        char nextTile = d.getTile(px + step[0], py + step[1]);
        if (nextTile == Dungeon.TILE_TRAP) {
            stopAutoExplore("Auto-explore stopped: trap ahead", true);
            return false;
        }

        Direction dir = directionFor(step[0], step[1]);
        if (dir == null) {
            stopAutoExplore(null, false);
            return false;
        }

        // normal move path: fog, pickups, encounters
        handleSingleMove(dir);

        // An encounter (checkEncounter) or death already cleared the flag.
        if (!autoExploreOn) return false;
        if (game.getState() != Game.GameState.PLAYING) {
            stopAutoExplore(null, false);
            return false;
        }
        if (nextTile == Dungeon.TILE_STAIRS) {
            stopAutoExplore("Auto-explore: reached the stairs", true);
            return false;
        }
        if (nextTile == Dungeon.TILE_CHEST) {
            stopAutoExplore("Auto-explore: reached a chest", true);
            return false;
        }
        invalidate();
        return true;
    }

    private List<int[]> buildExploreTargets(Dungeon d, boolean[][] explored, int px, int py) {
        List<int[]> targets = new ArrayList<>();
        if (d == null || explored == null) return targets;
        if (explored.length != d.getHeight() || explored[0] == null
                || explored[0].length != d.getWidth()) return targets;

        // Living monsters we know about: in sight, or on a remembered (explored) tile.
        List<Enemy> enemies = game.getEnemies();
        if (enemies != null) {
            for (Enemy e : enemies) {
                if (e == null || e.isDead()) continue;
                int ex = e.getX(), ey = e.getY();
                if (ex < 0 || ey < 0 || ex >= d.getWidth() || ey >= d.getHeight()) continue;
                if (isVisible(ex, ey) || explored[ey][ex]) targets.add(new int[]{ex, ey});
            }
        }

        // Discovered static events. NPCs are solid, so target the walkable tiles beside them.
        for (int y = 0; y < d.getHeight(); y++) {
            for (int x = 0; x < d.getWidth(); x++) {
                if (!explored[y][x]) continue;
                char t = d.getTile(x, y);
                if (t == Dungeon.TILE_CHEST || t == Dungeon.TILE_STAIRS) {
                    targets.add(new int[]{x, y});
                } else if (t == Dungeon.TILE_MERCHANT || t == Dungeon.TILE_FORGE) {
                    if (isNpcHandled(x, y)) continue;
                    if (Math.abs(x - px) + Math.abs(y - py) == 1) continue;
                    for (int k = 0; k < 4; k++) {
                        int nx = x + AE_DX[k], ny = y + AE_DY[k];
                        if (d.isWalkable(nx, ny)) targets.add(new int[]{nx, ny});
                    }
                }
            }
        }
        return targets;
    }

    private static Direction directionFor(int dx, int dy) {
        for (Direction d : Direction.values()) {
            if (d.dx == dx && d.dy == dy) return d;
        }
        return null;
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE && autoExploreOn) {
            stopAutoExplore(null, false);
        }
    }

    private void handleSingleMove(Direction dir) {
        if (game == null || game.getState() != Game.GameState.PLAYING) return;
        Dungeon d = game.getDungeon();
        Player p = game.getPlayer();
        if (d == null || p == null) return;

        int newX = p.getX() + dir.dx;
        int newY = p.getY() + dir.dy;

        if (d.isWalkable(newX, newY)) {
            game.playerMove(dir.dx, dir.dy);
            markFogDirty();

            char tile = d.getTile(newX, newY);
            if (tile == Dungeon.TILE_MERCHANT || tile == Dungeon.TILE_FORGE) {
                for (int q = 0; q < 9; q++) stopAutoMove(q);
                if (listener != null) {
                    if (tile == Dungeon.TILE_MERCHANT) listener.onMerchantRequested();
                    else listener.onForgeRequested();
                }
                checkEncounter();
                return;
            }
            if (tile == Dungeon.TILE_STAIRS) {
                showMessage("Stairs found — tap 🚪 to descend");
            }
        } else {
            char bump = d.getTile(newX, newY);
            if (bump == Dungeon.TILE_MERCHANT || bump == Dungeon.TILE_FORGE
                    || bump == Dungeon.TILE_TREASURE_DOOR) {
                markNpcHandled(newX, newY);
                for (int i = 0; i < 9; i++) stopAutoMove(i);
                if (listener != null) {
                    if (bump == Dungeon.TILE_TREASURE_DOOR) listener.onTreasureDoorRequested(newX, newY);
                    else if (bump == Dungeon.TILE_MERCHANT) listener.onMerchantRequested();
                    else listener.onForgeRequested();
                }
                return;
            }
        }

        checkEncounter();
        if (listener != null) listener.onPlayerMoved();

        Game.GameState st = game.getState();
        if (st != Game.GameState.PLAYING && listener != null) listener.onGameOver(st);
    }

    private void checkEncounter() {
        if (game == null) return;
        Enemy e = game.getAndClearEncounteredEnemy();
        if (e == null) return;
        for (int i = 0; i < 9; i++) stopAutoMove(i);
        stopAutoExplore(null, false);
        if (listener != null) listener.onEncounter(e);
    }

    private void handleTapMove(float x, float y) {
        if (game == null) return;
        Player player = game.getPlayer();
        Dungeon dungeon = game.getDungeon();
        if (player == null || dungeon == null) return;
        if (geomTile <= 0f || geomVW <= 0 || geomVH <= 0) return;

        int tapTileX = (int) ((x - geomOffX) / geomTile);
        int tapTileY = (int) ((y - geomOffY) / geomTile);
        if (tapTileX < 0 || tapTileX >= geomVW || tapTileY < 0 || tapTileY >= geomVH) return;

        int targetX = geomCamX + tapTileX;
        int targetY = geomCamY + tapTileY;
        if (!dungeon.isWalkable(targetX, targetY)) {
            char bump = dungeon.getTile(targetX, targetY);
            int adj = Math.abs(targetX - player.getX()) + Math.abs(targetY - player.getY());
            if (adj == 1 && listener != null) {
                markNpcHandled(targetX, targetY);
                if (bump == Dungeon.TILE_MERCHANT) listener.onMerchantRequested();
                else if (bump == Dungeon.TILE_FORGE) listener.onForgeRequested();
                else if (bump == Dungeon.TILE_TREASURE_DOOR) listener.onTreasureDoorRequested(targetX, targetY);
            }
            return;
        }

        int dx = Integer.compare(targetX, player.getX());
        int dy = Integer.compare(targetY, player.getY());
        if (dx == 0 && dy == 0) return;

        if (dx != 0 && dy != 0) {
            if (dungeon.isWalkable(player.getX() + dx, player.getY())) {
                game.playerMove(dx, 0);
            } else if (dungeon.isWalkable(player.getX(), player.getY() + dy)) {
                game.playerMove(0, dy);
            } else {
                return;
            }
        } else if (dx != 0) {
            game.playerMove(dx, 0);
        } else {
            game.playerMove(0, dy);
        }
        markFogDirty();
        if (player.getX() == targetX && player.getY() == targetY && listener != null) {
            char landed = dungeon.getTile(player.getX(), player.getY());
            if (landed == Dungeon.TILE_MERCHANT) listener.onMerchantRequested();
            else if (landed == Dungeon.TILE_FORGE) listener.onForgeRequested();
        }
        checkEncounter();
        if (listener != null) listener.onPlayerMoved();

        Game.GameState st = game.getState();
        if (st != Game.GameState.PLAYING && listener != null) listener.onGameOver(st);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
