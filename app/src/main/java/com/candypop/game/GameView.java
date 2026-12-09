package com.candypop.game;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Vibrator;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class GameView extends View {

    private static final int ROWS = 7;
    private static final int COLS = 7;
    private static final int MAX_CANDY_TYPES = 8;
    private static final int MAX_LEVEL = 100;

    // 8 distinct glossy 3D candy/fruit types
    private static final int TYPE_STRAWBERRY = 0;
    private static final int TYPE_GRAPES = 1;
    private static final int TYPE_BLUEBERRIES = 2;
    private static final int TYPE_APPLE = 3;
    private static final int TYPE_LEMON = 4;
    private static final int TYPE_ORANGE = 5;
    private static final int TYPE_CHOCOLATE = 6;
    private static final int TYPE_LOLLIPOP = 7;

    private static final int OVERLAY_NONE = 0;
    private static final int OVERLAY_PAUSED = 1;
    private static final int OVERLAY_LEVEL_COMPLETE = 2;
    private static final int OVERLAY_TIME_UP = 3;

    private static final String PREFS_NAME = "CandyPopPrefs";
    private static final String SETTINGS_PREFS_NAME = "CandyPopSettings";
    private static final String KEY_HIGH_SCORE = "high_score";
    private static final String KEY_HIGHEST_LEVEL = "highest_level";
    private static final String KEY_COINS = "coins";
    private static final String KEY_VIBRATION_ENABLED = "vibration_enabled";
    private static final String KEY_DIFFICULTY = "difficulty";

    private static class Particle {
        float x, y, vx, vy, radius, life, maxLife;
        int color;

        Particle(float x, float y, float vx, float vy, float radius, float maxLife, int color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.radius = radius;
            this.life = maxLife;
            this.maxLife = maxLife;
            this.color = color;
        }
    }

    private static class FloatingPopup {
        float x, y, vy, life, maxLife;
        String text;
        int color;

        FloatingPopup(float x, float y, String text, int color, float maxLife) {
            this.x = x;
            this.y = y;
            this.vy = -1.6f;
            this.text = text;
            this.color = color;
            this.life = maxLife;
            this.maxLife = maxLife;
        }
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint effectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Random random = new Random();
    private final int[][] board = new int[ROWS][COLS];
    private final float[][] fallOffsets = new float[ROWS][COLS];

    private final List<int[]> selected = new ArrayList<>();
    private final List<int[]> poppingCells = new ArrayList<>();
    private final List<int[]> hintCells = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<FloatingPopup> popups = new ArrayList<>();

    private final Path connectionPath = new Path();
    private final Handler timerHandler = new Handler();
    private final Handler animationHandler = new Handler();
    private final GameSound gameSound;

    private float cellSize;
    private float boardLeft;
    private float boardTop;

    private boolean drawing;
    private boolean animating;
    private boolean falling;
    private boolean paused;
    private boolean objectiveCompleted;
    private boolean extraMovesUsedThisRound;

    private int overlayState = OVERLAY_NONE;
    private int earnedStars = 0;
    private int earnedCoins = 0;

    private RectF hintBtnRect = new RectF();
    private RectF pauseBtnRect = new RectF();
    private RectF primaryBtnRect = new RectF();
    private RectF secondaryBtnRect = new RectF();
    private RectF tertiaryBtnRect = new RectF();

    private int connectionCandyType = -1;
    private int activeCandyTypeCount = 3;

    private int level = 1;
    private int score = 0;
    private int coins = 0;

    private int timeLimit = 60;
    private int secondsLeft = 60;
    private int targetConnections = 7;
    private int connectionsMade = 0;

    private int combo = 0;
    private int bestCombo = 0;

    private long popStartTime;
    private long lastFrameTime;
    private long hintHighlightUntil;

    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            if (paused || overlayState != OVERLAY_NONE) {
                return;
            }

            if (secondsLeft > 0) {
                secondsLeft--;
                invalidate();
                timerHandler.postDelayed(this, 1000);
            } else {
                // Timer stops when time runs out.
                // If 7 connections are already reached before NEXT LEVEL is pressed, player still wins.
                if (objectiveCompleted || connectionsMade >= targetConnections) {
                    objectiveCompleted = true;
                    openWinScreen();
                } else {
                    openLoseScreen();
                }
            }
        }
    };

    private final Runnable animationRunnable = new Runnable() {
        @Override
        public void run() {
            if (paused) {
                return;
            }

            long now = System.currentTimeMillis();
            float dt = lastFrameTime > 0 ? Math.min(0.05f, (now - lastFrameTime) / 1000f) : 0.016f;
            lastFrameTime = now;

            updateParticlesAndPopups(dt);
            boolean stillFalling = updateFallingCandies(dt);

            if (animating) {
                long elapsed = now - popStartTime;
                if (elapsed < 260) {
                    invalidate();
                    animationHandler.postDelayed(this, 16);
                    return;
                }

                for (int[] cell : poppingCells) {
                    board[cell[0]][cell[1]] = -1;
                }

                refillBoard();

                poppingCells.clear();
                animating = false;
                stillFalling = true;
            }

            if (!stillFalling && falling) {
                falling = false;
                // Note: Timer keeps counting down even after reaching the connection goal
                // until the player taps NEXT LEVEL or time runs out.
                if (connectionsMade >= targetConnections && !objectiveCompleted) {
                    objectiveCompleted = true;
                    gameSound.playComplete();
                    openWinScreen();
                    return;
                }
            }

            invalidate();

            if (!particles.isEmpty() || !popups.isEmpty() || animating || stillFalling || System.currentTimeMillis() < hintHighlightUntil) {
                animationHandler.postDelayed(this, 16);
            } else {
                lastFrameTime = 0;
            }
        }
    };

    public GameView(Context context) {
        super(context);

        setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        paint.setStyle(Paint.Style.FILL);
        bgPaint.setStyle(Paint.Style.FILL);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeJoin(Paint.Join.ROUND);
        outlinePaint.setStrokeCap(Paint.Cap.ROUND);

        textPaint.setTextAlign(Paint.Align.CENTER);
        popupTextPaint.setTextAlign(Paint.Align.CENTER);
        popupTextPaint.setFakeBoldText(true);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        gameSound = new GameSound(context);
        loadSavedCoins();
        setupLevel();
    }

    public void setLevel(int selectedLevel) {
        level = Math.max(1, Math.min(MAX_LEVEL, selectedLevel));
        setupLevel();
    }

    public void releaseAudio() {
        gameSound.release();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void loadSavedCoins() {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        coins = prefs.getInt(KEY_COINS, 100);
    }

    private void saveCoins() {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putInt(KEY_COINS, coins).apply();
    }

    private int getDifficultyTimeBonus() {
        SharedPreferences settings = getContext().getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE);
        String diff = settings.getString(KEY_DIFFICULTY, "Easy");
        if ("Hard".equalsIgnoreCase(diff)) {
            return -5;
        } else if ("Medium".equalsIgnoreCase(diff)) {
            return 0;
        }
        return 10; // Kid-friendly default
    }

    private boolean isVibrationEnabled() {
        SharedPreferences settings = getContext().getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE);
        return settings.getBoolean(KEY_VIBRATION_ENABLED, true);
    }

    private void vibrateShort(long ms) {
        if (!isVibrationEnabled()) {
            return;
        }
        try {
            Vibrator vibrator = (Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(ms);
            }
        } catch (Exception ignored) {
        }
    }

    private void setupLevel() {
        score = 0;
        combo = 0;
        bestCombo = 0;
        earnedStars = 0;
        earnedCoins = 0;
        connectionsMade = 0;
        objectiveCompleted = false;
        extraMovesUsedThisRound = false;
        paused = false;
        overlayState = OVERLAY_NONE;
        hintHighlightUntil = 0;

        // Exact progression rules:
        // Level 1: 3 connections, 60s, 3 candy types
        // Level 2: 4 connections, 60s, 3 candy types
        // Level 3: 5 connections, 60s, 4 candy types
        // Level 4: 6 connections, 60s, 4 candy types
        // Level 5-9: 7 connections, 90s
        // Level 10-19: 7 connections, 75s
        // Level 20-100: 7 connections, 60s
        // Every 10 levels add 1 new candy type (capped at 8)
        if (level == 1) {
            targetConnections = 3;
            timeLimit = 60;
            activeCandyTypeCount = 3;
        } else if (level == 2) {
            targetConnections = 4;
            timeLimit = 60;
            activeCandyTypeCount = 3;
        } else if (level == 3) {
            targetConnections = 5;
            timeLimit = 60;
            activeCandyTypeCount = 4;
        } else if (level == 4) {
            targetConnections = 6;
            timeLimit = 60;
            activeCandyTypeCount = 4;
        } else {
            targetConnections = 7;
            if (level <= 9) {
                timeLimit = 90;
            } else if (level <= 19) {
                timeLimit = 75;
            } else {
                timeLimit = 60;
            }
            // Base 4 types at level 5+, +1 every 10 levels up to 8
            activeCandyTypeCount = Math.min(MAX_CANDY_TYPES, 4 + (level / 10));
        }

        int bonus = (level <= 4) ? 0 : getDifficultyTimeBonus();
        timeLimit = Math.max(30, timeLimit + bonus);
        secondsLeft = timeLimit;

        drawing = false;
        animating = false;
        falling = false;

        selected.clear();
        poppingCells.clear();
        hintCells.clear();
        particles.clear();
        popups.clear();
        connectionCandyType = -1;

        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                fallOffsets[r][c] = 0f;
            }
        }

        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);

        createBoard();
        saveHighestLevelIfGreater(level);

        timerHandler.postDelayed(timerRunnable, 1000);
        invalidate();
    }

    private void createBoard() {
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                board[row][col] = random.nextInt(activeCandyTypeCount);
                fallOffsets[row][col] = 0f;
            }
        }
        ensurePlayableBoard(false);
    }

    private void ensurePlayableBoard(boolean showShufflePopup) {
        hintCells.clear();
        if (findAnyValidChain(hintCells)) {
            return;
        }

        int type = random.nextInt(activeCandyTypeCount);
        int length = 3;
        int row = random.nextInt(ROWS);
        int startCol = random.nextInt(COLS - length + 1);

        hintCells.clear();
        for (int i = 0; i < length; i++) {
            board[row][startCol + i] = type;
            hintCells.add(new int[]{row, startCol + i});
        }

        if (showShufflePopup && getWidth() > 0 && getHeight() > 0) {
            popups.add(new FloatingPopup(
                    getWidth() / 2f,
                    boardTop + (cellSize * ROWS) / 2f,
                    "SHUFFLED!",
                    Color.parseColor("#FFD93D"),
                    0.95f
            ));
            animationHandler.removeCallbacks(animationRunnable);
            animationHandler.post(animationRunnable);
        }
    }

    private boolean findAnyValidChain(List<int[]> outChain) {
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int type = board[row][col];
                if (type < 0) {
                    continue;
                }

                // Check horizontal run of 3+
                if (col + 2 < COLS && board[row][col + 1] == type && board[row][col + 2] == type) {
                    outChain.clear();
                    outChain.add(new int[]{row, col});
                    outChain.add(new int[]{row, col + 1});
                    outChain.add(new int[]{row, col + 2});
                    return true;
                }

                // Check vertical run of 3+
                if (row + 2 < ROWS && board[row + 1][col] == type && board[row + 2][col] == type) {
                    outChain.clear();
                    outChain.add(new int[]{row, col});
                    outChain.add(new int[]{row + 1, col});
                    outChain.add(new int[]{row + 2, col});
                    return true;
                }
            }
        }
        return false;
    }

    private void triggerHint() {
        hintCells.clear();
        if (findAnyValidChain(hintCells)) {
            hintHighlightUntil = System.currentTimeMillis() + 1800L;
            gameSound.playSelect();
            popups.add(new FloatingPopup(
                    getWidth() / 2f,
                    boardTop - dp(12),
                    "TRY THIS MATCH!",
                    Color.parseColor("#A8E6CF"),
                    0.9f
            ));
        } else {
            ensurePlayableBoard(true);
        }
        animationHandler.removeCallbacks(animationRunnable);
        animationHandler.post(animationRunnable);
        invalidate();
    }

    private void togglePause() {
        if (overlayState == OVERLAY_LEVEL_COMPLETE || overlayState == OVERLAY_TIME_UP) {
            return;
        }
        if (overlayState == OVERLAY_PAUSED) {
            paused = false;
            overlayState = OVERLAY_NONE;
            lastFrameTime = System.currentTimeMillis();
            timerHandler.postDelayed(timerRunnable, 1000);
            animationHandler.post(animationRunnable);
        } else {
            paused = true;
            overlayState = OVERLAY_PAUSED;
            timerHandler.removeCallbacks(timerRunnable);
            animationHandler.removeCallbacks(animationRunnable);
        }
        invalidate();
    }

    private boolean isAdjacent(int row1, int col1, int row2, int col2) {
        int dr = Math.abs(row1 - row2);
        int dc = Math.abs(col1 - col2);
        return dr <= 1 && dc <= 1 && (dr + dc > 0);
    }

    private boolean isCellSelected(int row, int col) {
        for (int[] cell : selected) {
            if (cell[0] == row && cell[1] == col) {
                return true;
            }
        }
        return false;
    }

    private boolean isCellHinted(int row, int col) {
        if (System.currentTimeMillis() > hintHighlightUntil) {
            return false;
        }
        for (int[] cell : hintCells) {
            if (cell[0] == row && cell[1] == col) {
                return true;
            }
        }
        return false;
    }

    private void clearSelection(boolean resetCombo) {
        if (resetCombo) {
            combo = 0;
        }
        selected.clear();
        connectionCandyType = -1;
        drawing = false;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }

        drawGameBackground(canvas);
        calculateBoardDimensions();

        drawTopHud(canvas);
        drawObjectiveBar(canvas);
        drawBoard(canvas);
        drawConnection(canvas);
        drawBottomControls(canvas);
        drawEffects(canvas);

        if (overlayState != OVERLAY_NONE) {
            drawOverlay(canvas);
        }
    }

    private void drawGameBackground(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();

        // Dark navy gameplay background with subtle purple & pink glow
        Shader navyBg = new LinearGradient(
                0f, 0f, width * 0.4f, height,
                new int[]{
                        Color.parseColor("#131936"),
                        Color.parseColor("#0D1226"),
                        Color.parseColor("#191230")
                },
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        );
        bgPaint.setShader(navyBg);
        canvas.drawRect(0f, 0f, width, height, bgPaint);
        bgPaint.setShader(null);

        bgPaint.setColor(Color.argb(32, 255, 110, 199));
        canvas.drawCircle(width * 0.15f, height * 0.12f, dp(125), bgPaint);

        bgPaint.setColor(Color.argb(28, 155, 93, 229));
        canvas.drawCircle(width * 0.88f, height * 0.78f, dp(140), bgPaint);
    }

    private void calculateBoardDimensions() {
        float width = getWidth();
        float height = getHeight();

        float horizontalPadding = dp(14);
        float availableWidth = width - horizontalPadding * 2;
        float topReserved = dp(148);
        float bottomReserved = dp(116);
        float availableHeight = height - topReserved - bottomReserved;

        cellSize = Math.min(availableWidth / COLS, availableHeight / ROWS);
        cellSize = Math.max(dp(26), cellSize);

        boardLeft = (width - cellSize * COLS) / 2f;
        boardTop = topReserved + Math.max(0f, (availableHeight - cellSize * ROWS) / 2f);
    }

    private void drawTopHud(Canvas canvas) {
        float left = dp(14);
        float right = getWidth() - dp(14);
        float top = dp(18);
        float bottom = top + dp(56);

        drawPanel(canvas, left, top, right, bottom, Color.argb(235, 25, 34, 66), dp(16));

        float colWidth = (right - left) / 3f;

        // Level
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(11));
        textPaint.setFakeBoldText(true);
        textPaint.setColor(Color.parseColor("#A8E6CF"));
        canvas.drawText("LEVEL", left + colWidth * 0.5f, top + dp(20), textPaint);

        textPaint.setTextSize(dp(19));
        textPaint.setColor(Color.WHITE);
        canvas.drawText(String.valueOf(level), left + colWidth * 0.5f, top + dp(44), textPaint);

        // Score
        textPaint.setTextSize(dp(11));
        textPaint.setColor(Color.parseColor("#FFD93D"));
        canvas.drawText("SCORE", left + colWidth * 1.5f, top + dp(20), textPaint);

        textPaint.setTextSize(dp(19));
        textPaint.setColor(Color.WHITE);
        canvas.drawText(String.valueOf(score), left + colWidth * 1.5f, top + dp(44), textPaint);

        // Timer
        textPaint.setTextSize(dp(11));
        textPaint.setColor(Color.parseColor("#FF6EC7"));
        canvas.drawText("TIMER", left + colWidth * 2.5f, top + dp(20), textPaint);

        textPaint.setTextSize(dp(19));
        textPaint.setColor(secondsLeft <= 10 ? Color.parseColor("#FF6EC7") : Color.parseColor("#A8E6CF"));
        String timerStr = String.format(Locale.getDefault(), "%02d:%02d", secondsLeft / 60, secondsLeft % 60);
        canvas.drawText(timerStr, left + colWidth * 2.5f, top + dp(44), textPaint);
        textPaint.setFakeBoldText(false);
    }

    private void drawObjectiveBar(Canvas canvas) {
        float left = dp(14);
        float right = getWidth() - dp(14);
        float top = dp(84);
        float bottom = top + dp(52);

        drawPanel(canvas, left, top, right, bottom, Color.argb(235, 25, 34, 66), dp(14));

        int currentConn = Math.min(connectionsMade, targetConnections);
        String label = "Objective • Make " + targetConnections + " connections (" + currentConn + "/" + targetConnections + ")";

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setFakeBoldText(true);
        textPaint.setTextSize(dp(12));
        textPaint.setColor(Color.WHITE);
        canvas.drawText(label, left + dp(14), top + dp(20), textPaint);
        textPaint.setFakeBoldText(false);

        float barLeft = left + dp(14);
        float barRight = right - dp(14);
        float barTop = top + dp(29);
        float barBottom = barTop + dp(12);

        drawPanel(canvas, barLeft, barTop, barRight, barBottom, Color.parseColor("#11172E"), dp(6));

        float ratio = targetConnections > 0 ? Math.min(1f, (float) currentConn / (float) targetConnections) : 0f;
        if (ratio > 0f) {
            float fillRight = barLeft + (barRight - barLeft) * ratio;
            drawPanel(canvas, barLeft, barTop, Math.max(barLeft + dp(12), fillRight), barBottom, Color.parseColor("#A8E6CF"), dp(6));
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    private void drawPanel(Canvas canvas, float left, float top, float right, float bottom, int color, float radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
    }

    private void drawBoard(Canvas canvas) {
        float right = boardLeft + cellSize * COLS;
        float bottom = boardTop + cellSize * ROWS;

        drawPanel(
                canvas,
                boardLeft - dp(6),
                boardTop - dp(6),
                right + dp(6),
                bottom + dp(6),
                Color.argb(240, 28, 36, 70),
                dp(18)
        );

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                float left = boardLeft + col * cellSize;
                float top = boardTop + row * cellSize;
                float inset = cellSize * 0.065f;

                RectF rect = new RectF(
                        left + inset,
                        top + inset,
                        left + cellSize - inset,
                        top + cellSize - inset
                );

                int cellBg = ((row + col) % 2 == 0)
                        ? Color.parseColor("#24305C")
                        : Color.parseColor("#1E284E");

                drawPanel(canvas, rect.left, rect.top, rect.right, rect.bottom, cellBg, dp(10));

                if (isCellHinted(row, col)) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(3));
                    paint.setColor(Color.parseColor("#FFD93D"));
                    canvas.drawRoundRect(rect, dp(10), dp(10), paint);
                    paint.setStyle(Paint.Style.FILL);
                }

                if (isCellSelected(row, col)) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(3));
                    paint.setColor(Color.WHITE);
                    canvas.drawRoundRect(rect, dp(10), dp(10), paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
        }

        canvas.save();
        canvas.clipRect(boardLeft, boardTop, right, bottom);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int type = board[row][col];
                if (type >= 0) {
                    drawGlossyCandy(canvas, row, col, type, fallOffsets[row][col]);
                }
            }
        }
        canvas.restore();
    }

    private void drawGlossyCandy(Canvas canvas, int row, int col, int type, float yOffset) {
        float x = boardLeft + col * cellSize + cellSize / 2f;
        float y = boardTop + row * cellSize + cellSize / 2f - yOffset;
        float r = cellSize * 0.35f;

        int[] colors = getCandyColors(type);

        // Ground shadow for 3D depth
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(95, 4, 6, 16));
        canvas.drawOval(x - r * 0.72f, y + r * 0.76f, x + r * 0.72f, y + r * 1.08f, paint);

        RadialGradient sphereGrad = new RadialGradient(
                x - r * 0.32f,
                y - r * 0.35f,
                r * 1.35f,
                colors[1],
                colors[0],
                Shader.TileMode.CLAMP
        );
        paint.setShader(sphereGrad);

        outlinePaint.setStrokeWidth(dp(2f));
        outlinePaint.setColor(Color.argb(150, 20, 12, 32));

        switch (type) {
            case TYPE_STRAWBERRY: {
                Path berry = new Path();
                berry.moveTo(x, y + r * 1.02f);
                berry.cubicTo(x - r * 1.15f, y + r * 0.25f, x - r * 0.9f, y - r * 0.85f, x, y - r * 0.55f);
                berry.cubicTo(x + r * 0.9f, y - r * 0.85f, x + r * 1.15f, y + r * 0.25f, x, y + r * 1.02f);
                canvas.drawPath(berry, paint);
                paint.setShader(null);
                canvas.drawPath(berry, outlinePaint);
                drawLeaf(canvas, x, y - r * 0.72f);
                paint.setColor(Color.parseColor("#FFD93D"));
                for (int i = -1; i <= 1; i++) {
                    canvas.drawCircle(x + i * r * 0.32f, y + r * 0.1f, dp(1.4f), paint);
                    canvas.drawCircle(x + i * r * 0.2f, y + r * 0.52f, dp(1.4f), paint);
                }
                break;
            }
            case TYPE_GRAPES: {
                float gr = r * 0.42f;
                float[][] pts = {
                        {-gr, -gr * 0.45f}, {gr, -gr * 0.45f},
                        {0f, gr * 0.38f},
                        {-gr * 0.52f, gr * 1.12f}, {gr * 0.52f, gr * 1.12f}
                };
                for (float[] p : pts) {
                    canvas.drawCircle(x + p[0], y + p[1], gr, paint);
                }
                paint.setShader(null);
                for (float[] p : pts) {
                    canvas.drawCircle(x + p[0], y + p[1], gr, outlinePaint);
                }
                drawLeaf(canvas, x, y - r * 0.85f);
                break;
            }
            case TYPE_BLUEBERRIES: {
                canvas.drawCircle(x, y, r * 0.95f, paint);
                paint.setShader(null);
                canvas.drawCircle(x, y, r * 0.95f, outlinePaint);
                // Crown star on top of blueberry
                paint.setColor(Color.parseColor("#1D356B"));
                Path crown = new Path();
                crown.moveTo(x - r * 0.35f, y - r * 0.65f);
                crown.lineTo(x - r * 0.15f, y - r * 0.35f);
                crown.lineTo(x, y - r * 0.58f);
                crown.lineTo(x + r * 0.15f, y - r * 0.35f);
                crown.lineTo(x + r * 0.35f, y - r * 0.65f);
                crown.close();
                canvas.drawPath(crown, paint);
                break;
            }
            case TYPE_APPLE: {
                canvas.drawCircle(x, y + r * 0.06f, r * 0.95f, paint);
                paint.setShader(null);
                canvas.drawCircle(x, y + r * 0.06f, r * 0.95f, outlinePaint);
                paint.setColor(Color.parseColor("#7A4928"));
                paint.setStrokeWidth(dp(3));
                canvas.drawLine(x, y - r * 0.68f, x + dp(2), y - r * 1.02f, paint);
                drawLeaf(canvas, x + r * 0.34f, y - r * 0.78f);
                break;
            }
            case TYPE_LEMON: {
                canvas.drawOval(x - r * 1.05f, y - r * 0.82f, x + r * 1.05f, y + r * 0.82f, paint);
                paint.setShader(null);
                canvas.drawOval(x - r * 1.05f, y - r * 0.82f, x + r * 1.05f, y + r * 0.82f, outlinePaint);
                break;
            }
            case TYPE_ORANGE: {
                canvas.drawCircle(x, y, r * 0.96f, paint);
                paint.setShader(null);
                canvas.drawCircle(x, y, r * 0.96f, outlinePaint);
                paint.setColor(Color.argb(120, 255, 240, 190));
                paint.setStrokeWidth(dp(1.5f));
                for (int a = 0; a < 6; a++) {
                    double rad = a * Math.PI / 3.0;
                    canvas.drawLine(x, y, x + (float) Math.cos(rad) * r * 0.75f, y + (float) Math.sin(rad) * r * 0.75f, paint);
                }
                break;
            }
            case TYPE_CHOCOLATE: {
                RectF box = new RectF(x - r * 0.92f, y - r * 0.92f, x + r * 0.92f, y + r * 0.92f);
                canvas.drawRoundRect(box, dp(8), dp(8), paint);
                paint.setShader(null);
                canvas.drawRoundRect(box, dp(8), dp(8), outlinePaint);
                paint.setColor(Color.argb(110, 255, 210, 175));
                paint.setStrokeWidth(dp(2));
                canvas.drawLine(x, y - r * 0.68f, x, y + r * 0.68f, paint);
                canvas.drawLine(x - r * 0.68f, y, x + r * 0.68f, y, paint);
                break;
            }
            case TYPE_LOLLIPOP:
            default: {
                // Stick
                paint.setShader(null);
                paint.setColor(Color.parseColor("#F5F7FA"));
                canvas.drawRoundRect(x - dp(2.5f), y + r * 0.35f, x + dp(2.5f), y + r * 1.12f, dp(2), dp(2), paint);

                // Swirl candy head
                paint.setShader(sphereGrad);
                canvas.drawCircle(x, y - r * 0.12f, r * 0.85f, paint);
                paint.setShader(null);
                canvas.drawCircle(x, y - r * 0.12f, r * 0.85f, outlinePaint);

                outlinePaint.setStrokeWidth(dp(2.5f));
                outlinePaint.setColor(Color.parseColor("#FFD93D"));
                canvas.drawCircle(x, y - r * 0.12f, r * 0.45f, outlinePaint);
                break;
            }
        }

        paint.setShader(null);

        // Glossy specular highlight
        paint.setColor(Color.argb(165, 255, 255, 255));
        canvas.drawOval(
                x - r * 0.56f,
                y - r * 0.62f,
                x - r * 0.12f,
                y - r * 0.25f,
                paint
        );
    }

    private int[] getCandyColors(int type) {
        switch (type) {
            case TYPE_STRAWBERRY:
                return new int[]{Color.parseColor("#E5244E"), Color.parseColor("#FF8FA3")};
            case TYPE_GRAPES:
                return new int[]{Color.parseColor("#6A2C91"), Color.parseColor("#C77DFF")};
            case TYPE_BLUEBERRIES:
                return new int[]{Color.parseColor("#2554C7"), Color.parseColor("#90E0EF")};
            case TYPE_APPLE:
                return new int[]{Color.parseColor("#55A630"), Color.parseColor("#C7F9CC")};
            case TYPE_LEMON:
                return new int[]{Color.parseColor("#F4B400"), Color.parseColor("#FFF3B0")};
            case TYPE_ORANGE:
                return new int[]{Color.parseColor("#F77F00"), Color.parseColor("#FFCA3A")};
            case TYPE_CHOCOLATE:
                return new int[]{Color.parseColor("#5C2C16"), Color.parseColor("#B06D44")};
            case TYPE_LOLLIPOP:
            default:
                return new int[]{Color.parseColor("#FF6EC7"), Color.parseColor("#FFC2E7")};
        }
    }

    private void drawLeaf(Canvas canvas, float x, float y) {
        paint.setColor(Color.parseColor("#A8E6CF"));
        RectF leaf = new RectF(x - dp(6), y - dp(3), x + dp(6), y + dp(3));
        canvas.drawOval(leaf, paint);
    }

    private void drawConnection(Canvas canvas) {
        if (selected.size() < 2) {
            return;
        }

        connectionPath.reset();
        for (int i = 0; i < selected.size(); i++) {
            int[] cell = selected.get(i);
            float cx = boardLeft + cell[1] * cellSize + cellSize / 2f;
            float cy = boardTop + cell[0] * cellSize + cellSize / 2f;
            if (i == 0) {
                connectionPath.moveTo(cx, cy);
            } else {
                connectionPath.lineTo(cx, cy);
            }
        }

        int[] activeColors = connectionCandyType >= 0
                ? getCandyColors(connectionCandyType)
                : new int[]{Color.parseColor("#FFD93D"), Color.parseColor("#FF6EC7")};

        linePaint.setColor(Color.argb(145, Color.red(activeColors[1]), Color.green(activeColors[1]), Color.blue(activeColors[1])));
        linePaint.setStrokeWidth(dp(12));
        canvas.drawPath(connectionPath, linePaint);

        linePaint.setColor(Color.parseColor("#FFD93D"));
        linePaint.setStrokeWidth(dp(4));
        canvas.drawPath(connectionPath, linePaint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        for (int[] cell : selected) {
            float cx = boardLeft + cell[1] * cellSize + cellSize / 2f;
            float cy = boardTop + cell[0] * cellSize + cellSize / 2f;
            canvas.drawCircle(cx, cy, dp(5), paint);
        }
    }

    private void drawBottomControls(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();

        float btnTop = height - dp(86);
        float btnBottom = btnTop + dp(46);
        float gap = dp(12);
        float sidePad = dp(16);
        float halfW = (width - sidePad * 2 - gap) / 2f;

        hintBtnRect = new RectF(sidePad, btnTop, sidePad + halfW, btnBottom);
        pauseBtnRect = new RectF(sidePad + halfW + gap, btnTop, width - sidePad, btnBottom);

        drawButtonBox(canvas, hintBtnRect, "HINT", Color.parseColor("#FFD93D"), Color.parseColor("#1D1B2E"));
        drawButtonBox(canvas, pauseBtnRect, paused ? "RESUME" : "PAUSE", Color.parseColor("#9B5DE5"), Color.WHITE);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(11));
        textPaint.setColor(Color.parseColor("#A8E6CF"));
        canvas.drawText("Drag across matching candies to connect them", width / 2f, height - dp(18), textPaint);
    }

    private void drawButtonBox(Canvas canvas, RectF rect, String label, int bg, int textColor) {
        drawPanel(canvas, rect.left, rect.top + dp(3), rect.right, rect.bottom + dp(3), Color.argb(110, 0, 0, 0), dp(14));
        drawPanel(canvas, rect.left, rect.top, rect.right, rect.bottom, bg, dp(14));

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        textPaint.setTextSize(dp(15));
        textPaint.setColor(textColor);
        float textY = rect.centerY() - ((textPaint.descent() + textPaint.ascent()) / 2f);
        canvas.drawText(label, rect.centerX(), textY, textPaint);
        textPaint.setFakeBoldText(false);
    }

    private void drawEffects(Canvas canvas) {
        if (animating && !poppingCells.isEmpty()) {
            float progress = Math.min(1f, (System.currentTimeMillis() - popStartTime) / 260f);
            float radius = cellSize * (0.35f + progress * 0.34f);

            effectPaint.setStyle(Paint.Style.STROKE);
            effectPaint.setStrokeWidth(dp(3));
            effectPaint.setColor(Color.argb((int) (255 * (1f - progress)), 255, 217, 61));

            for (int[] cell : poppingCells) {
                float cx = boardLeft + cell[1] * cellSize + cellSize / 2f;
                float cy = boardTop + cell[0] * cellSize + cellSize / 2f;
                canvas.drawCircle(cx, cy, radius, effectPaint);
            }
        }

        effectPaint.setStyle(Paint.Style.FILL);
        for (Particle p : particles) {
            float alpha = Math.max(0f, p.life / p.maxLife);
            effectPaint.setColor(Color.argb((int) (245 * alpha), Color.red(p.color), Color.green(p.color), Color.blue(p.color)));
            canvas.drawCircle(p.x, p.y, p.radius * alpha, effectPaint);
        }

        for (FloatingPopup f : popups) {
            float alpha = Math.max(0f, f.life / f.maxLife);
            popupTextPaint.setTextSize(dp(16));
            popupTextPaint.setColor(Color.argb((int) (210 * alpha), 0, 0, 0));
            canvas.drawText(f.text, f.x + dp(1.5f), f.y + dp(1.5f), popupTextPaint);

            popupTextPaint.setColor(Color.argb((int) (255 * alpha), Color.red(f.color), Color.green(f.color), Color.blue(f.color)));
            canvas.drawText(f.text, f.x, f.y, popupTextPaint);
        }
    }

    private void drawOverlay(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(190, 10, 13, 28));
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);

        float cardW = Math.min(getWidth() - dp(32), dp(340));
        float cardH = (overlayState == OVERLAY_LEVEL_COMPLETE) ? dp(370) : dp(310);
        float left = (getWidth() - cardW) / 2f;
        float top = (getHeight() - cardH) / 2f;
        float right = left + cardW;
        float bottom = top + cardH;

        drawPanel(canvas, left, top, right, bottom, Color.parseColor("#1D264B"), dp(22));
        outlinePaint.setStrokeWidth(dp(2.5f));
        outlinePaint.setColor(Color.parseColor("#FF6EC7"));
        canvas.drawRoundRect(new RectF(left, top, right, bottom), dp(22), dp(22), outlinePaint);

        float cx = getWidth() / 2f;
        float btnLeft = left + dp(20);
        float btnRight = right - dp(20);
        float btnH = dp(46);
        float gap = dp(10);

        if (overlayState == OVERLAY_PAUSED) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setFakeBoldText(true);
            textPaint.setTextSize(dp(22));
            textPaint.setColor(Color.parseColor("#FFD93D"));
            canvas.drawText("GAME PAUSED", cx, top + dp(44), textPaint);

            textPaint.setFakeBoldText(false);
            textPaint.setTextSize(dp(13));
            textPaint.setColor(Color.parseColor("#A8E6CF"));
            canvas.drawText("Level " + level + " • Connections: " + connectionsMade + "/" + targetConnections, cx, top + dp(82), textPaint);

            primaryBtnRect = new RectF(btnLeft, top + dp(115), btnRight, top + dp(115) + btnH);
            secondaryBtnRect = new RectF(btnLeft, top + dp(115) + btnH + gap, btnRight, top + dp(115) + btnH * 2 + gap);
            tertiaryBtnRect = new RectF(btnLeft, top + dp(115) + (btnH + gap) * 2, btnRight, top + dp(115) + btnH * 3 + gap * 2);

            drawButtonBox(canvas, primaryBtnRect, "RESUME", Color.parseColor("#4CAF50"), Color.WHITE);
            drawButtonBox(canvas, secondaryBtnRect, "REPLAY", Color.parseColor("#9B5DE5"), Color.WHITE);
            drawButtonBox(canvas, tertiaryBtnRect, "HOME", Color.parseColor("#2B3766"), Color.WHITE);
        } else if (overlayState == OVERLAY_LEVEL_COMPLETE) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setFakeBoldText(true);
            textPaint.setTextSize(dp(23));
            textPaint.setColor(Color.parseColor("#FFD93D"));
            canvas.drawText("Level Complete!", cx, top + dp(42), textPaint);

            for (int i = 0; i < 3; i++) {
                float sx = cx + (i - 1) * dp(46);
                drawStar(canvas, sx, top + dp(82), dp(16), i < earnedStars);
            }

            drawPanel(canvas, left + dp(18), top + dp(112), right - dp(18), top + dp(178), Color.parseColor("#131936"), dp(14));
            textPaint.setFakeBoldText(false);
            textPaint.setTextSize(dp(14));
            textPaint.setColor(Color.WHITE);
            canvas.drawText("Score: " + score + "   •   Coins +" + earnedCoins, cx, top + dp(140), textPaint);
            textPaint.setTextSize(dp(12));
            textPaint.setColor(Color.parseColor("#A8E6CF"));
            canvas.drawText("Time Left: " + secondsLeft + "s   •   Best Combo: x" + bestCombo, cx, top + dp(164), textPaint);

            primaryBtnRect = new RectF(btnLeft, top + dp(194), btnRight, top + dp(194) + btnH);
            secondaryBtnRect = new RectF(btnLeft, top + dp(194) + btnH + gap, btnRight, top + dp(194) + btnH * 2 + gap);
            tertiaryBtnRect = new RectF(0, 0, 0, 0);

            drawButtonBox(canvas, primaryBtnRect, "NEXT LEVEL", Color.parseColor("#FF6EC7"), Color.WHITE);
            drawButtonBox(canvas, secondaryBtnRect, "REPLAY", Color.parseColor("#A8E6CF"), Color.parseColor("#161B33"));
        } else if (overlayState == OVERLAY_TIME_UP) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setFakeBoldText(true);
            textPaint.setTextSize(dp(20));
            textPaint.setColor(Color.parseColor("#FF6EC7"));
            canvas.drawText("Out of Time! Try Again", cx, top + dp(44), textPaint);

            textPaint.setFakeBoldText(false);
            textPaint.setTextSize(dp(13));
            textPaint.setColor(Color.WHITE);
            canvas.drawText("Connections: " + connectionsMade + "/" + targetConnections + "   •   Score: " + score, cx, top + dp(84), textPaint);

            primaryBtnRect = new RectF(btnLeft, top + dp(116), btnRight, top + dp(116) + btnH);
            secondaryBtnRect = new RectF(btnLeft, top + dp(116) + btnH + gap, btnRight, top + dp(116) + btnH * 2 + gap);
            tertiaryBtnRect = new RectF(btnLeft, top + dp(116) + (btnH + gap) * 2, btnRight, top + dp(116) + btnH * 3 + gap * 2);

            drawButtonBox(canvas, primaryBtnRect, "TRY AGAIN", Color.parseColor("#FF6EC7"), Color.WHITE);
            drawButtonBox(canvas, secondaryBtnRect, "Get Extra Moves (+20s / 25 Coins)", Color.parseColor("#FFD93D"), Color.parseColor("#1D1B2E"));
            drawButtonBox(canvas, tertiaryBtnRect, "HOME", Color.parseColor("#2B3766"), Color.WHITE);
        }
    }

    private void drawStar(Canvas canvas, float cx, float cy, float outerR, boolean filled) {
        float innerR = outerR * 0.46f;
        Path path = new Path();
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2.0 + (i * Math.PI / 5.0);
            float r = (i % 2 == 0) ? outerR : innerR;
            float px = cx + (float) (Math.cos(angle) * r);
            float py = cy + (float) (Math.sin(angle) * r);
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(filled ? Color.parseColor("#FFD93D") : Color.parseColor("#354173"));
        canvas.drawPath(path, paint);

        outlinePaint.setStrokeWidth(dp(1.8f));
        outlinePaint.setColor(filled ? Color.WHITE : Color.parseColor("#6E7EB8"));
        canvas.drawPath(path, outlinePaint);
    }

    private boolean handleOverlayTouch(float x, float y) {
        if (overlayState == OVERLAY_PAUSED) {
            if (primaryBtnRect.contains(x, y)) {
                togglePause();
            } else if (secondaryBtnRect.contains(x, y)) {
                restartLevel();
            } else if (tertiaryBtnRect.contains(x, y)) {
                goHome();
            }
        } else if (overlayState == OVERLAY_LEVEL_COMPLETE) {
            if (primaryBtnRect.contains(x, y)) {
                if (level < MAX_LEVEL) {
                    level++;
                    setupLevel();
                } else {
                    goHome();
                }
            } else if (secondaryBtnRect.contains(x, y)) {
                restartLevel();
            }
        } else if (overlayState == OVERLAY_TIME_UP) {
            if (primaryBtnRect.contains(x, y)) {
                restartLevel();
            } else if (secondaryBtnRect.contains(x, y)) {
                grantExtraTimeOrMoves();
            } else if (tertiaryBtnRect.contains(x, y)) {
                goHome();
            }
        }
        return true;
    }

    private void grantExtraTimeOrMoves() {
        if (extraMovesUsedThisRound) {
            popups.add(new FloatingPopup(getWidth() / 2f, getHeight() / 2f, "ALREADY USED!", Color.parseColor("#FFD93D"), 0.85f));
            invalidate();
            return;
        }
        int cost = 25;
        if (coins >= cost) {
            coins -= cost;
            saveCoins();
        } else {
            // Kid-friendly grace boost if low on coins so no child gets stuck
            popups.add(new FloatingPopup(getWidth() / 2f, getHeight() / 2f - dp(24), "BONUS TIME!", Color.parseColor("#A8E6CF"), 0.9f));
        }
        extraMovesUsedThisRound = true;
        secondsLeft = 20;
        overlayState = OVERLAY_NONE;
        paused = false;
        lastFrameTime = System.currentTimeMillis();
        timerHandler.removeCallbacks(timerRunnable);
        timerHandler.postDelayed(timerRunnable, 1000);
        animationHandler.post(animationRunnable);
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        if (event.getAction() != MotionEvent.ACTION_DOWN && overlayState != OVERLAY_NONE) {
            return true;
        }

        if (overlayState != OVERLAY_NONE) {
            return handleOverlayTouch(x, y);
        }

        if (paused || animating || falling) {
            return true;
        }

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (hintBtnRect.contains(x, y)) {
                    triggerHint();
                    return true;
                }
                if (pauseBtnRect.contains(x, y)) {
                    togglePause();
                    return true;
                }

                int[] start = getCellFromPosition(x, y);
                if (start == null) {
                    return true;
                }
                int type = board[start[0]][start[1]];
                if (type < 0) {
                    return true;
                }

                selected.clear();
                selected.add(start);
                connectionCandyType = type;
                drawing = true;
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (!drawing) {
                    return true;
                }
                int[] next = getCellFromPosition(x, y);
                if (next != null) {
                    addSelectedCell(next[0], next[1]);
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
                if (drawing) {
                    drawing = false;
                    int[] last = getCellFromPosition(x, y);
                    if (last != null) {
                        addSelectedCell(last[0], last[1]);
                    }
                    // Minimum connection is 3 candies to pop
                    if (selected.size() >= 3) {
                        removeSelected();
                    } else {
                        clearSelection(true);
                    }
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_CANCEL:
                clearSelection(true);
                return true;
        }

        return true;
    }

    private int[] getCellFromPosition(float x, float y) {
        if (cellSize <= 0) {
            return null;
        }
        int col = (int) ((x - boardLeft) / cellSize);
        int row = (int) ((y - boardTop) / cellSize);
        if (row < 0 || row >= ROWS || col < 0 || col >= COLS) {
            return null;
        }
        return new int[]{row, col};
    }

    private void addSelectedCell(int row, int col) {
        if (row < 0 || row >= ROWS || col < 0 || col >= COLS) {
            return;
        }
        if (board[row][col] != connectionCandyType || isCellSelected(row, col) || selected.isEmpty()) {
            return;
        }
        int[] prev = selected.get(selected.size() - 1);
        if (!isAdjacent(prev[0], prev[1], row, col)) {
            return;
        }
        selected.add(new int[]{row, col});
        gameSound.playSelect();
        vibrateShort(10);
    }

    private void removeSelected() {
        if (selected.size() < 3) {
            clearSelection(true);
            return;
        }

        int chainLen = selected.size();
        int poppedType = connectionCandyType;

        poppingCells.clear();
        for (int[] cell : selected) {
            poppingCells.add(new int[]{cell[0], cell[1]});
        }

        int points = chainLen * chainLen * 15;
        if (chainLen >= 5) {
            points += 75;
        }
        if (chainLen >= 7) {
            points += 150;
        }

        score += points;
        connectionsMade++;
        saveHighScore();

        combo++;
        if (combo > bestCombo) {
            bestCombo = combo;
        }

        hintCells.clear();
        spawnPopEffects(poppingCells, poppedType, points, combo);
        vibrateShort(22);

        selected.clear();
        connectionCandyType = -1;

        animating = true;
        popStartTime = System.currentTimeMillis();
        lastFrameTime = popStartTime;

        if (combo >= 2) {
            gameSound.playCombo();
        } else {
            gameSound.playPop();
        }

        animationHandler.removeCallbacks(animationRunnable);
        animationHandler.post(animationRunnable);
        invalidate();
    }

    private boolean updateFallingCandies(float dt) {
        boolean anyFalling = false;
        float dropSpeed = Math.max(dp(440), cellSize * 12.5f) * dt;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                if (fallOffsets[r][c] > 0f) {
                    fallOffsets[r][c] = Math.max(0f, fallOffsets[r][c] - dropSpeed);
                    if (fallOffsets[r][c] > 0.5f) {
                        anyFalling = true;
                    } else {
                        fallOffsets[r][c] = 0f;
                    }
                }
            }
        }
        return anyFalling;
    }

    private void updateParticlesAndPopups(float dt) {
        Iterator<Particle> pIt = particles.iterator();
        while (pIt.hasNext()) {
            Particle p = pIt.next();
            p.life -= dt;
            if (p.life <= 0) {
                pIt.remove();
                continue;
            }
            p.x += p.vx * dt * 60f;
            p.y += p.vy * dt * 60f;
            p.vy += 0.14f;
        }

        Iterator<FloatingPopup> fIt = popups.iterator();
        while (fIt.hasNext()) {
            FloatingPopup f = fIt.next();
            f.life -= dt;
            if (f.life <= 0) {
                fIt.remove();
                continue;
            }
            f.y += f.vy * dt * 60f;
        }
    }

    private void spawnPopEffects(List<int[]> cells, int candyType, int totalPoints, int currentCombo) {
        int[] colors = getCandyColors(candyType);
        float sumX = 0f;
        float sumY = 0f;

        for (int[] cell : cells) {
            float cx = boardLeft + cell[1] * cellSize + cellSize / 2f;
            float cy = boardTop + cell[0] * cellSize + cellSize / 2f;
            sumX += cx;
            sumY += cy;

            for (int i = 0; i < 6; i++) {
                double angle = (Math.PI * 2 * i / 6.0) + (random.nextFloat() * 0.4f);
                float speed = 1.6f + random.nextFloat() * 2.4f;
                float vx = (float) Math.cos(angle) * speed;
                float vy = (float) Math.sin(angle) * speed - 0.8f;
                int c = (i % 2 == 0) ? colors[0] : colors[1];
                particles.add(new Particle(cx, cy, vx, vy, dp(3.5f), 0.42f, c));
            }
        }

        String label = currentCombo >= 2 ? "+" + totalPoints + " (x" + currentCombo + ")" : "+" + totalPoints;
        popups.add(new FloatingPopup(sumX / cells.size(), sumY / cells.size() - dp(6), label, Color.parseColor("#FFD93D"), 0.85f));
    }

    private void refillBoard() {
        boolean anyMoved = false;
        for (int col = 0; col < COLS; col++) {
            int writeRow = ROWS - 1;
            for (int row = ROWS - 1; row >= 0; row--) {
                if (board[row][col] >= 0) {
                    int shifted = writeRow - row;
                    board[writeRow][col] = board[row][col];
                    fallOffsets[writeRow][col] = shifted * cellSize;
                    if (shifted > 0) anyMoved = true;
                    if (writeRow != row) {
                        board[row][col] = -1;
                        fallOffsets[row][col] = 0f;
                    }
                    writeRow--;
                }
            }
            int spawnIdx = 1;
            while (writeRow >= 0) {
                board[writeRow][col] = random.nextInt(activeCandyTypeCount);
                fallOffsets[writeRow][col] = (writeRow + 1 + spawnIdx * 0.5f) * cellSize;
                spawnIdx++;
                anyMoved = true;
                writeRow--;
            }
        }
        falling = anyMoved;
        ensurePlayableBoard(true);
    }

    private void saveHighScore() {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int saved = prefs.getInt(KEY_HIGH_SCORE, 0);
        if (score > saved) {
            prefs.edit().putInt(KEY_HIGH_SCORE, score).apply();
        }
    }

    private void saveHighestLevelIfGreater(int targetLevel) {
        if (targetLevel <= 0) return;
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int highest = prefs.getInt(KEY_HIGHEST_LEVEL, 1);
        if (targetLevel > highest) {
            prefs.edit().putInt(KEY_HIGHEST_LEVEL, targetLevel).apply();
        }
    }

    private int calculateStars() {
        float ratio = timeLimit > 0 ? (float) secondsLeft / (float) timeLimit : 0f;
        if (ratio >= 0.30f || score >= 1200) return 3;
        if (ratio >= 0.12f || score >= 600) return 2;
        return 1;
    }

    private void openWinScreen() {
        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);
        paused = true;

        earnedStars = calculateStars();
        earnedCoins = earnedStars * 25 + (level * 5);
        coins += earnedCoins;

        saveHighScore();
        saveCoins();
        if (level < MAX_LEVEL) {
            saveHighestLevelIfGreater(level + 1);
        }

        overlayState = OVERLAY_LEVEL_COMPLETE;
        invalidate();
    }

    private void openLoseScreen() {
        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);
        paused = true;
        combo = 0;
        overlayState = OVERLAY_TIME_UP;
        invalidate();
    }

    private void restartLevel() {
        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);
        setupLevel();
    }

    private void goHome() {
        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);
        paused = true;
        overlayState = OVERLAY_NONE;
        if (getContext() instanceof Activity) {
            ((Activity) getContext()).finish();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);
        gameSound.release();
        super.onDetachedFromWindow();
    }
}
