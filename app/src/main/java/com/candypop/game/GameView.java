package com.candypop.game;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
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
    private static final int CANDY_TYPES = 6;
    private static final int MAX_LEVEL = 100;

    private static final int OBJECTIVE_CANDIES = 0;
    private static final int OBJECTIVE_CONNECTIONS = 1;
    private static final int OBJECTIVE_LONG = 2;
    private static final int OBJECTIVE_MIXED = 3;

    private static final int OVERLAY_NONE = 0;
    private static final int OVERLAY_LEVEL_COMPLETE = 1;
    private static final int OVERLAY_TIME_UP = 2;
    private static final int OVERLAY_ALL_COMPLETE = 3;

    private static final String PREFS_NAME = "CandyPopPrefs";
    private static final String KEY_HIGH_SCORE = "high_score";
    private static final String KEY_HIGHEST_LEVEL = "highest_level";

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
    private boolean gameFinished;

    private int overlayState = OVERLAY_NONE;
    private int earnedStars = 0;

    private RectF primaryBtnRect = new RectF();
    private RectF secondaryBtnRect = new RectF();
    private RectF homeBtnRect = new RectF();

    private int connectionCandyType = -1;

    private int level = 1;
    private int score = 0;

    private int timeLimit = 100;
    private int secondsLeft = 100;
    private int minimumConnection = 3;

    private int objectiveType = OBJECTIVE_CANDIES;
    private int objectiveTarget = 12;
    private int longConnectionGoal = 0;

    private int candiesPoppedThisLevel = 0;
    private int connectionsThisLevel = 0;
    private int longConnections = 0;

    private int combo = 0;
    private int bestCombo = 0;

    private long popStartTime;
    private long lastFrameTime;

    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            if (gameFinished) {
                return;
            }

            if (secondsLeft > 0) {
                secondsLeft--;
                invalidate();
                timerHandler.postDelayed(this, 1000);
            } else if (animating || falling) {
                timerHandler.postDelayed(this, 100);
            } else {
                showTimeUpDialog();
            }
        }
    };

    private final Runnable animationRunnable = new Runnable() {
        @Override
        public void run() {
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
                if (!gameFinished && levelObjectiveComplete()) {
                    invalidate();
                    levelComplete();
                    return;
                }

                if (!gameFinished && secondsLeft <= 0) {
                    invalidate();
                    showTimeUpDialog();
                    return;
                }
            }

            invalidate();

            if (!particles.isEmpty() || !popups.isEmpty() || animating || stillFalling) {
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

    private void drawBackground(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();

        Shader skyShader = new LinearGradient(
                0f,
                0f,
                width * 0.35f,
                height,
                new int[]{
                        Color.rgb(26, 16, 54),
                        Color.rgb(17, 22, 46),
                        Color.rgb(12, 15, 32)
                },
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        );
        bgPaint.setShader(skyShader);
        canvas.drawRect(0f, 0f, width, height, bgPaint);
        bgPaint.setShader(null);

        bgPaint.setColor(Color.argb(34, 255, 105, 175));
        canvas.drawCircle(width * 0.14f, height * 0.10f, dp(120), bgPaint);

        bgPaint.setColor(Color.argb(28, 95, 165, 255));
        canvas.drawCircle(width * 0.88f, height * 0.24f, dp(110), bgPaint);

        bgPaint.setColor(Color.argb(24, 155, 85, 240));
        canvas.drawCircle(width * 0.50f, height * 0.92f, dp(150), bgPaint);

        bgPaint.setColor(Color.argb(26, 255, 215, 120));
        float[][] stars = {
                {0.10f, 0.28f, 2.2f},
                {0.90f, 0.12f, 2.6f},
                {0.84f, 0.42f, 2.0f},
                {0.16f, 0.84f, 2.4f},
                {0.88f, 0.86f, 2.2f},
                {0.50f, 0.04f, 1.8f}
        };
        for (float[] s : stars) {
            canvas.drawCircle(width * s[0], height * s[1], dp(s[2]), bgPaint);
        }
    }

    private boolean updateFallingCandies(float dt) {
        boolean anyFalling = false;
        float dropSpeed = Math.max(dp(420), cellSize * 12f) * dt;

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                if (fallOffsets[row][col] > 0f) {
                    fallOffsets[row][col] = Math.max(0f, fallOffsets[row][col] - dropSpeed);
                    if (fallOffsets[row][col] > 0.5f) {
                        anyFalling = true;
                    } else {
                        fallOffsets[row][col] = 0f;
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
                int color = (i % 2 == 0) ? colors[0] : colors[1];
                particles.add(new Particle(cx, cy, vx, vy, dp(3.5f), 0.42f, color));
            }
        }

        float centerX = sumX / cells.size();
        float centerY = sumY / cells.size();
        String label = currentCombo >= 2
                ? "+" + totalPoints + " • SWEET x" + currentCombo + "!"
                : "+" + totalPoints;

        popups.add(new FloatingPopup(
                centerX,
                centerY - dp(6),
                label,
                Color.rgb(255, 235, 115),
                0.85f
        ));
    }

    private void setupLevel() {
        score = 0;
        combo = 0;
        bestCombo = 0;
        earnedStars = 0;
        overlayState = OVERLAY_NONE;

        candiesPoppedThisLevel = 0;
        connectionsThisLevel = 0;
        longConnections = 0;
        longConnectionGoal = 0;

        int cycle = (level - 1) % 6;
        int stage = (level - 1) / 6;

        if (cycle == 0) {
            timeLimit = 110;
            minimumConnection = 3;
            objectiveType = OBJECTIVE_CANDIES;
            objectiveTarget = 12 + stage * 2;
        } else if (cycle == 1) {
            timeLimit = 70;
            minimumConnection = 4;
            objectiveType = OBJECTIVE_CONNECTIONS;
            objectiveTarget = 7 + stage;
        } else if (cycle == 2) {
            timeLimit = 105;
            minimumConnection = 3;
            objectiveType = OBJECTIVE_CONNECTIONS;
            objectiveTarget = 5 + stage;
        } else if (cycle == 3) {
            timeLimit = 75;
            minimumConnection = 4;
            objectiveType = OBJECTIVE_LONG;
            objectiveTarget = 2 + stage / 2;
            longConnectionGoal = objectiveTarget;
        } else if (cycle == 4) {
            timeLimit = 130;
            minimumConnection = 3;
            objectiveType = OBJECTIVE_CANDIES;
            objectiveTarget = 10 + stage * 2;
        } else {
            timeLimit = 60;
            minimumConnection = 4;
            objectiveType = OBJECTIVE_MIXED;
            objectiveTarget = 70 + stage * 10;
            longConnectionGoal = 3 + stage / 2;
        }

        if (level == 10 || level == 25 || level == 50 || level == 75 || level == 100) {
            timeLimit = 90;
            minimumConnection = 4;
            objectiveType = OBJECTIVE_MIXED;
            objectiveTarget = 150 + level * 5;
            longConnectionGoal = 3 + level / 25;
        }

        secondsLeft = timeLimit;
        gameFinished = false;
        drawing = false;
        animating = false;
        falling = false;

        selected.clear();
        poppingCells.clear();
        particles.clear();
        popups.clear();
        connectionCandyType = -1;

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                fallOffsets[row][col] = 0f;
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
                board[row][col] = random.nextInt(CANDY_TYPES);
                fallOffsets[row][col] = 0f;
            }
        }
        ensurePlayableBoard(false);
    }

    private void ensurePlayableBoard(boolean showShufflePopup) {
        if (hasValidConnection()) {
            return;
        }

        int type = random.nextInt(CANDY_TYPES);
        int length = Math.max(3, minimumConnection);

        if (objectiveType == OBJECTIVE_LONG || objectiveType == OBJECTIVE_MIXED) {
            length = Math.max(length, 5);
        }

        int row = random.nextInt(ROWS);
        int startCol = random.nextInt(COLS - length + 1);

        for (int i = 0; i < length; i++) {
            board[row][startCol + i] = type;
        }

        if (showShufflePopup && getWidth() > 0 && getHeight() > 0) {
            popups.add(new FloatingPopup(
                    getWidth() / 2f,
                    boardTop + (cellSize * ROWS) / 2f,
                    "SHUFFLED!",
                    Color.rgb(110, 235, 255),
                    0.95f
            ));
            animationHandler.removeCallbacks(animationRunnable);
            animationHandler.post(animationRunnable);
        }
    }

    private boolean hasValidConnection() {
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int type = board[row][col];
                if (type < 0) {
                    continue;
                }

                int horizontal = 1;
                for (int c = col + 1; c < COLS; c++) {
                    if (board[row][c] == type) {
                        horizontal++;
                    } else {
                        break;
                    }
                }

                int vertical = 1;
                for (int r = row + 1; r < ROWS; r++) {
                    if (board[r][col] == type) {
                        vertical++;
                    } else {
                        break;
                    }
                }

                if (horizontal >= minimumConnection || vertical >= minimumConnection) {
                    return true;
                }
            }
        }
        return false;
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

        drawBackground(canvas);

        calculateBoardDimensions();

        drawHeader(canvas);
        drawLevelInfo(canvas);
        drawObjective(canvas);
        drawTimer(canvas);
        drawBoard(canvas);
        drawConnection(canvas);
        drawBottomInfo(canvas);
        drawEffects(canvas);

        if (overlayState != OVERLAY_NONE) {
            drawArcadeOverlay(canvas);
        }
    }

    private void calculateBoardDimensions() {
        float width = getWidth();
        float height = getHeight();

        float horizontalPadding = dp(14);
        float availableWidth = width - horizontalPadding * 2;
        float availableHeight = height - dp(285);

        cellSize = Math.min(availableWidth / COLS, availableHeight / ROWS);
        cellSize = Math.max(dp(24), cellSize);

        boardLeft = (width - cellSize * COLS) / 2f;
        boardTop = dp(245);

        float maxBottom = height - dp(55);
        if (boardTop + cellSize * ROWS > maxBottom) {
            boardTop = Math.max(dp(205), maxBottom - cellSize * ROWS);
        }
    }

    private void drawHeader(Canvas canvas) {
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(Color.rgb(255, 110, 175));
        textPaint.setTextSize(dp(26));
        textPaint.setFakeBoldText(true);

        canvas.drawText("CANDY POP", getWidth() / 2f, dp(38), textPaint);

        textPaint.setFakeBoldText(false);
        textPaint.setTextSize(dp(10));
        textPaint.setColor(Color.rgb(165, 175, 210));

        canvas.drawText("CONNECT • POP • WIN", getWidth() / 2f, dp(57), textPaint);
    }

    private void drawLevelInfo(Canvas canvas) {
        float left = dp(14);
        float right = getWidth() - dp(14);
        float top = dp(72);

        drawPanel(canvas, left, top, right, top + dp(55), Color.argb(225, 28, 34, 58), dp(14));

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(10));
        textPaint.setFakeBoldText(true);
        textPaint.setColor(Color.rgb(160, 172, 205));
        canvas.drawText("LEVEL", left + dp(14), top + dp(19), textPaint);

        textPaint.setTextSize(dp(22));
        textPaint.setColor(Color.WHITE);
        canvas.drawText(String.valueOf(level), left + dp(14), top + dp(43), textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setTextSize(dp(10));
        textPaint.setColor(Color.rgb(160, 172, 205));
        canvas.drawText("SCORE", right - dp(14), top + dp(19), textPaint);

        textPaint.setTextSize(dp(22));
        textPaint.setColor(Color.rgb(255, 215, 95));
        canvas.drawText(String.valueOf(score), right - dp(14), top + dp(43), textPaint);

        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    private void drawObjective(Canvas canvas) {
        float left = dp(14);
        float right = getWidth() - dp(14);
        float top = dp(138);

        drawPanel(canvas, left, top, right, top + dp(45), Color.argb(225, 28, 34, 58), dp(12));

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(10));
        textPaint.setFakeBoldText(true);
        textPaint.setColor(Color.rgb(160, 172, 205));
        canvas.drawText("LEVEL OBJECTIVE", left + dp(12), top + dp(16), textPaint);

        textPaint.setTextSize(dp(13));
        textPaint.setColor(Color.WHITE);
        textPaint.setFakeBoldText(false);
        canvas.drawText(getObjectiveText(), left + dp(12), top + dp(35), textPaint);

        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    private String getObjectiveText() {
        switch (objectiveType) {
            case OBJECTIVE_CANDIES:
                return "Pop " + objectiveTarget + " candies ("
                        + candiesPoppedThisLevel + "/" + objectiveTarget + ")";

            case OBJECTIVE_CONNECTIONS:
                return "Make " + objectiveTarget + " connections ("
                        + connectionsThisLevel + "/" + objectiveTarget + ")";

            case OBJECTIVE_LONG:
                return "Make " + longConnectionGoal + " long connections ("
                        + longConnections + "/" + longConnectionGoal + ")";

            case OBJECTIVE_MIXED:
                return "Score " + objectiveTarget + " and make "
                        + longConnectionGoal + " long connections";

            default:
                return "Connect matching candies";
        }
    }

    private void drawTimer(Canvas canvas) {
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(23));
        textPaint.setFakeBoldText(true);
        textPaint.setColor(secondsLeft <= 10
                ? Color.rgb(255, 80, 95)
                : Color.rgb(85, 230, 155));

        String value = String.format(
                Locale.getDefault(),
                "%02d:%02d",
                secondsLeft / 60,
                secondsLeft % 60
        );

        canvas.drawText(value, getWidth() / 2f, dp(215), textPaint);
        textPaint.setFakeBoldText(false);
    }

    private void drawPanel(
            Canvas canvas,
            float left,
            float top,
            float right,
            float bottom,
            int color,
            float radius) {

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
    }

    private void drawBoard(Canvas canvas) {
        float right = boardLeft + cellSize * COLS;
        float bottom = boardTop + cellSize * ROWS;

        drawPanel(
                canvas,
                boardLeft - dp(5),
                boardTop - dp(5),
                right + dp(5),
                bottom + dp(5),
                Color.argb(235, 30, 38, 66),
                dp(17)
        );

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                float left = boardLeft + col * cellSize;
                float top = boardTop + row * cellSize;
                float inset = cellSize * 0.07f;

                RectF rect = new RectF(
                        left + inset,
                        top + inset,
                        left + cellSize - inset,
                        top + cellSize - inset
                );

                int cellBg = ((row + col) % 2 == 0)
                        ? Color.rgb(42, 52, 86)
                        : Color.rgb(36, 45, 76);

                drawPanel(canvas, rect.left, rect.top, rect.right, rect.bottom, cellBg, dp(9));

                if (isCellSelected(row, col)) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(3));
                    paint.setColor(Color.WHITE);
                    canvas.drawRoundRect(rect, dp(9), dp(9), paint);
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
                    drawCandy(canvas, row, col, type, fallOffsets[row][col]);
                }
            }
        }
        canvas.restore();
    }

    private void drawCandy(Canvas canvas, int row, int col, int type, float yOffset) {
        float x = boardLeft + col * cellSize + cellSize / 2f;
        float y = boardTop + row * cellSize + cellSize / 2f - yOffset;
        float radius = cellSize * 0.34f;

        int[] colors = getCandyColors(type);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(85, 0, 0, 0));
        canvas.drawOval(
                x - radius * 0.72f,
                y + radius * 0.72f,
                x + radius * 0.72f,
                y + radius * 1.05f,
                paint
        );

        Shader bodyShader = new LinearGradient(
                x - radius,
                y - radius,
                x + radius,
                y + radius,
                colors[1],
                colors[0],
                Shader.TileMode.CLAMP
        );
        paint.setShader(bodyShader);

        outlinePaint.setStrokeWidth(dp(2f));
        outlinePaint.setColor(Color.argb(145, 25, 15, 35));

        switch (type) {
            case 0:
                canvas.drawCircle(x, y + radius * 0.05f, radius, paint);
                paint.setShader(null);
                canvas.drawCircle(x, y + radius * 0.05f, radius, outlinePaint);
                paint.setColor(Color.rgb(130, 75, 40));
                paint.setStrokeWidth(dp(3));
                canvas.drawLine(x, y - radius * 0.7f, x + dp(2), y - radius, paint);
                drawLeaf(canvas, x + radius * 0.3f, y - radius * 0.75f);
                break;

            case 1:
                canvas.drawCircle(x, y, radius, paint);
                paint.setShader(null);
                canvas.drawCircle(x, y, radius, outlinePaint);
                paint.setColor(Color.rgb(255, 225, 130));
                canvas.drawCircle(x - radius * 0.35f, y - radius * 0.35f, radius * 0.12f, paint);
                drawLeaf(canvas, x, y - radius * 0.88f);
                break;

            case 2:
                float grape = radius * 0.42f;
                float[][] gOffsets = {
                        {-grape, -grape * 0.4f},
                        {grape, -grape * 0.4f},
                        {0f, grape * 0.45f},
                        {-grape * 0.5f, grape * 1.15f},
                        {grape * 0.5f, grape * 1.15f}
                };
                for (float[] off : gOffsets) {
                    canvas.drawCircle(x + off[0], y + off[1], grape, paint);
                }
                paint.setShader(null);
                for (float[] off : gOffsets) {
                    canvas.drawCircle(x + off[0], y + off[1], grape, outlinePaint);
                }
                break;

            case 3:
                canvas.drawCircle(x, y, radius, paint);
                paint.setShader(null);
                canvas.drawCircle(x, y, radius, outlinePaint);
                paint.setColor(Color.rgb(200, 230, 255));
                canvas.drawCircle(x - radius * 0.35f, y - radius * 0.35f, radius * 0.18f, paint);
                paint.setColor(Color.rgb(35, 70, 140));
                canvas.drawCircle(x, y, radius * 0.18f, paint);
                break;

            case 4:
                RectF chocolate = new RectF(x - radius, y - radius, x + radius, y + radius);
                canvas.drawRoundRect(chocolate, dp(7), dp(7), paint);
                paint.setShader(null);
                canvas.drawRoundRect(chocolate, dp(7), dp(7), outlinePaint);
                paint.setColor(Color.rgb(220, 150, 100));
                paint.setStrokeWidth(dp(2));
                canvas.drawLine(x, y - radius * 0.75f, x, y + radius * 0.75f, paint);
                canvas.drawLine(x - radius * 0.75f, y, x + radius * 0.75f, y, paint);
                break;

            case 5:
            default:
                Path berry = new Path();
                berry.moveTo(x, y + radius);
                berry.cubicTo(
                        x - radius * 1.25f, y + radius * 0.1f,
                        x - radius * 0.8f, y - radius,
                        x, y - radius * 0.55f
                );
                berry.cubicTo(
                        x + radius * 0.8f, y - radius,
                        x + radius * 1.25f, y + radius * 0.1f,
                        x, y + radius
                );
                canvas.drawPath(berry, paint);
                paint.setShader(null);
                canvas.drawPath(berry, outlinePaint);
                paint.setColor(Color.WHITE);
                for (int i = 0; i < 5; i++) {
                    float sx = x + (i - 2) * radius * 0.28f;
                    float sy = y + ((i % 2) - 0.3f) * radius * 0.55f;
                    canvas.drawCircle(sx, sy, dp(1.5f), paint);
                }
                drawLeaf(canvas, x, y - radius * 0.75f);
                break;
        }

        paint.setShader(null);

        paint.setColor(Color.argb(145, 255, 255, 255));
        canvas.drawOval(
                x - radius * 0.52f,
                y - radius * 0.55f,
                x - radius * 0.12f,
                y - radius * 0.22f,
                paint
        );
    }

    private int[] getCandyColors(int type) {
        switch (type) {
            case 0:
                return new int[]{Color.rgb(235, 50, 68), Color.rgb(255, 145, 155)};
            case 1:
                return new int[]{Color.rgb(250, 140, 35), Color.rgb(255, 210, 110)};
            case 2:
                return new int[]{Color.rgb(125, 58, 198), Color.rgb(200, 135, 250)};
            case 3:
                return new int[]{Color.rgb(52, 125, 235), Color.rgb(155, 220, 255)};
            case 4:
                return new int[]{Color.rgb(125, 68, 38), Color.rgb(205, 132, 88)};
            default:
                return new int[]{Color.rgb(245, 68, 158), Color.rgb(255, 175, 222)};
        }
    }

    private void drawLeaf(Canvas canvas, float x, float y) {
        paint.setColor(Color.rgb(80, 210, 105));
        RectF leaf = new RectF(x - dp(5), y - dp(3), x + dp(5), y + dp(3));
        canvas.drawOval(leaf, paint);
    }

    private void drawConnection(Canvas canvas) {
        if (selected.size() < 2) {
            return;
        }

        connectionPath.reset();

        for (int i = 0; i < selected.size(); i++) {
            int[] cell = selected.get(i);
            float x = boardLeft + cell[1] * cellSize + cellSize / 2f;
            float y = boardTop + cell[0] * cellSize + cellSize / 2f;

            if (i == 0) {
                connectionPath.moveTo(x, y);
            } else {
                connectionPath.lineTo(x, y);
            }
        }

        int[] activeColors = connectionCandyType >= 0
                ? getCandyColors(connectionCandyType)
                : new int[]{Color.WHITE, Color.WHITE};

        linePaint.setColor(Color.argb(125, Color.red(activeColors[1]), Color.green(activeColors[1]), Color.blue(activeColors[1])));
        linePaint.setStrokeWidth(dp(11));
        canvas.drawPath(connectionPath, linePaint);

        linePaint.setColor(Color.WHITE);
        linePaint.setStrokeWidth(dp(3.5f));
        canvas.drawPath(connectionPath, linePaint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);

        for (int[] cell : selected) {
            float x = boardLeft + cell[1] * cellSize + cellSize / 2f;
            float y = boardTop + cell[0] * cellSize + cellSize / 2f;
            canvas.drawCircle(x, y, dp(4.5f), paint);
        }
    }

    private void drawBottomInfo(Canvas canvas) {
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(11));
        textPaint.setColor(Color.rgb(165, 178, 210));

        canvas.drawText(
                "Drag across matching candies to connect them",
                getWidth() / 2f,
                getHeight() - dp(20),
                textPaint
        );
    }

    private void drawEffects(Canvas canvas) {
        if (animating && !poppingCells.isEmpty()) {
            float progress = Math.min(1f, (System.currentTimeMillis() - popStartTime) / 260f);
            float radius = cellSize * (0.35f + progress * 0.32f);

            effectPaint.setStyle(Paint.Style.STROKE);
            effectPaint.setStrokeWidth(dp(3));
            effectPaint.setColor(Color.argb((int) (255 * (1f - progress)), 255, 235, 130));

            for (int[] cell : poppingCells) {
                float x = boardLeft + cell[1] * cellSize + cellSize / 2f;
                float y = boardTop + cell[0] * cellSize + cellSize / 2f;
                canvas.drawCircle(x, y, radius, effectPaint);
            }
        }

        effectPaint.setStyle(Paint.Style.FILL);
        for (Particle p : particles) {
            float alphaRatio = Math.max(0f, p.life / p.maxLife);
            effectPaint.setColor(Color.argb(
                    (int) (240 * alphaRatio),
                    Color.red(p.color),
                    Color.green(p.color),
                    Color.blue(p.color)
            ));
            canvas.drawCircle(p.x, p.y, p.radius * alphaRatio, effectPaint);
        }

        for (FloatingPopup f : popups) {
            float alphaRatio = Math.max(0f, f.life / f.maxLife);
            popupTextPaint.setTextSize(dp(16));
            popupTextPaint.setColor(Color.argb((int) (210 * alphaRatio), 0, 0, 0));
            canvas.drawText(f.text, f.x + dp(1.5f), f.y + dp(1.5f), popupTextPaint);

            popupTextPaint.setColor(Color.argb(
                    (int) (255 * alphaRatio),
                    Color.red(f.color),
                    Color.green(f.color),
                    Color.blue(f.color)
            ));
            canvas.drawText(f.text, f.x, f.y, popupTextPaint);
        }
    }

    private void drawArcadeOverlay(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(185, 8, 10, 22));
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);

        float cardWidth = Math.min(getWidth() - dp(32), dp(340));
        boolean isWin = overlayState == OVERLAY_LEVEL_COMPLETE || overlayState == OVERLAY_ALL_COMPLETE;
        float cardHeight = isWin ? dp(365) : dp(310);

        float left = (getWidth() - cardWidth) / 2f;
        float top = (getHeight() - cardHeight) / 2f;
        float right = left + cardWidth;
        float bottom = top + cardHeight;

        drawPanel(canvas, left + dp(3), top + dp(5), right + dp(3), bottom + dp(5), Color.argb(110, 0, 0, 0), dp(22));
        drawPanel(canvas, left, top, right, bottom, Color.rgb(26, 32, 56), dp(22));

        outlinePaint.setStrokeWidth(dp(2.5f));
        outlinePaint.setColor(isWin ? Color.rgb(255, 110, 175) : Color.rgb(255, 95, 110));
        canvas.drawRoundRect(new RectF(left, top, right, bottom), dp(22), dp(22), outlinePaint);

        String title;
        int titleColor;
        if (overlayState == OVERLAY_ALL_COMPLETE) {
            title = "ALL 100 LEVELS DONE!";
            titleColor = Color.rgb(255, 220, 95);
        } else if (overlayState == OVERLAY_LEVEL_COMPLETE) {
            title = "LEVEL " + level + " COMPLETE!";
            titleColor = Color.rgb(255, 120, 180);
        } else {
            title = "TIME'S UP!";
            titleColor = Color.rgb(255, 95, 110);
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        textPaint.setTextSize(dp(21));
        textPaint.setColor(titleColor);
        canvas.drawText(title, getWidth() / 2f, top + dp(38), textPaint);

        float cursorY = top + dp(68);

        if (isWin) {
            float starSpacing = dp(44);
            float starCenterX = getWidth() / 2f;
            for (int i = 0; i < 3; i++) {
                float sx = starCenterX + (i - 1) * starSpacing;
                boolean filled = i < earnedStars;
                drawStar(canvas, sx, cursorY, dp(15), filled);
            }
            cursorY += dp(38);
        }

        float statBoxTop = cursorY;
        float statBoxBottom = statBoxTop + dp(74);
        drawPanel(canvas, left + dp(16), statBoxTop, right - dp(16), statBoxBottom, Color.rgb(18, 22, 40), dp(14));

        textPaint.setTextSize(dp(12));
        textPaint.setColor(Color.rgb(175, 188, 220));
        textPaint.setFakeBoldText(false);

        if (isWin) {
            canvas.drawText(
                    "SCORE: " + score + "   •   BEST COMBO: x" + bestCombo,
                    getWidth() / 2f,
                    statBoxTop + dp(28),
                    textPaint
            );
            canvas.drawText(
                    "TIME LEFT: " + secondsLeft + "s",
                    getWidth() / 2f,
                    statBoxTop + dp(52),
                    textPaint
            );
        } else {
            canvas.drawText(getObjectiveText(), getWidth() / 2f, statBoxTop + dp(28), textPaint);
            canvas.drawText("FINAL SCORE: " + score, getWidth() / 2f, statBoxTop + dp(52), textPaint);
        }

        float btnLeft = left + dp(20);
        float btnRight = right - dp(20);
        float btnHeight = dp(44);
        float btnGap = dp(10);
        float btnStartY = statBoxBottom + dp(16);

        if (overlayState == OVERLAY_LEVEL_COMPLETE) {
            primaryBtnRect = new RectF(btnLeft, btnStartY, btnRight, btnStartY + btnHeight);
            secondaryBtnRect = new RectF(btnLeft, btnStartY + btnHeight + btnGap, btnRight, btnStartY + btnHeight * 2 + btnGap);
            homeBtnRect = new RectF(btnLeft, btnStartY + (btnHeight + btnGap) * 2, btnRight, btnStartY + btnHeight * 3 + btnGap * 2);

            drawArcadeButton(canvas, primaryBtnRect, "NEXT LEVEL", Color.rgb(245, 72, 155), Color.WHITE);
            drawArcadeButton(canvas, secondaryBtnRect, "REPLAY", Color.rgb(52, 66, 108), Color.WHITE);
            drawArcadeButton(canvas, homeBtnRect, "HOME", Color.rgb(36, 44, 74), Color.rgb(195, 206, 235));
        } else if (overlayState == OVERLAY_TIME_UP) {
            primaryBtnRect = new RectF(btnLeft, btnStartY, btnRight, btnStartY + btnHeight);
            secondaryBtnRect = new RectF(btnLeft, btnStartY + btnHeight + btnGap, btnRight, btnStartY + btnHeight * 2 + btnGap);
            homeBtnRect = new RectF(0, 0, 0, 0);

            drawArcadeButton(canvas, primaryBtnRect, "RETRY LEVEL", Color.rgb(245, 72, 155), Color.WHITE);
            drawArcadeButton(canvas, secondaryBtnRect, "HOME", Color.rgb(36, 44, 74), Color.rgb(195, 206, 235));
        } else {
            primaryBtnRect = new RectF(btnLeft, btnStartY + dp(18), btnRight, btnStartY + dp(18) + btnHeight);
            secondaryBtnRect = new RectF(0, 0, 0, 0);
            homeBtnRect = new RectF(0, 0, 0, 0);

            drawArcadeButton(canvas, primaryBtnRect, "BACK TO HOME", Color.rgb(72, 185, 118), Color.WHITE);
        }
    }

    private void drawArcadeButton(Canvas canvas, RectF rect, String label, int bgColor, int textColor) {
        drawPanel(canvas, rect.left, rect.top, rect.right, rect.bottom, bgColor, dp(12));

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        textPaint.setTextSize(dp(14));
        textPaint.setColor(textColor);

        float textY = rect.centerY() - ((textPaint.descent() + textPaint.ascent()) / 2f);
        canvas.drawText(label, rect.centerX(), textY, textPaint);
        textPaint.setFakeBoldText(false);
    }

    private void drawStar(Canvas canvas, float cx, float cy, float outerRadius, boolean filled) {
        float innerRadius = outerRadius * 0.46f;
        Path star = new Path();
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2.0 + (i * Math.PI / 5.0);
            float r = (i % 2 == 0) ? outerRadius : innerRadius;
            float px = cx + (float) (Math.cos(angle) * r);
            float py = cy + (float) (Math.sin(angle) * r);
            if (i == 0) {
                star.moveTo(px, py);
            } else {
                star.lineTo(px, py);
            }
        }
        star.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(filled ? Color.rgb(255, 215, 70) : Color.rgb(48, 56, 88));
        canvas.drawPath(star, paint);

        outlinePaint.setStrokeWidth(dp(1.8f));
        outlinePaint.setColor(filled ? Color.rgb(255, 245, 180) : Color.rgb(95, 108, 148));
        canvas.drawPath(star, outlinePaint);
    }

    private int calculateEarnedStars() {
        float timeRatio = timeLimit > 0 ? (float) secondsLeft / (float) timeLimit : 0f;
        if (timeRatio >= 0.35f || bestCombo >= 4) {
            return 3;
        }
        if (timeRatio >= 0.15f || bestCombo >= 2) {
            return 2;
        }
        return 1;
    }

    private boolean handleOverlayTouch(MotionEvent event, float x, float y) {
        if (event.getAction() != MotionEvent.ACTION_DOWN) {
            return true;
        }

        if (overlayState == OVERLAY_LEVEL_COMPLETE) {
            if (primaryBtnRect.contains(x, y)) {
                level++;
                setupLevel();
            } else if (secondaryBtnRect.contains(x, y)) {
                restartLevel();
            } else if (homeBtnRect.contains(x, y)) {
                goHome();
            }
        } else if (overlayState == OVERLAY_TIME_UP) {
            if (primaryBtnRect.contains(x, y)) {
                restartLevel();
            } else if (secondaryBtnRect.contains(x, y)) {
                goHome();
            }
        } else if (overlayState == OVERLAY_ALL_COMPLETE) {
            if (primaryBtnRect.contains(x, y)) {
                goHome();
            }
        }

        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        if (overlayState != OVERLAY_NONE) {
            return handleOverlayTouch(event, x, y);
        }

        if (gameFinished || animating || falling) {
            return true;
        }

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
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

                    if (selected.size() >= minimumConnection) {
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

        int[] previous = selected.get(selected.size() - 1);
        if (!isAdjacent(previous[0], previous[1], row, col)) {
            return;
        }

        selected.add(new int[]{row, col});
        gameSound.playSelect();
    }

    private void removeSelected() {
        if (selected.size() < minimumConnection) {
            clearSelection(true);
            return;
        }

        int chainLength = selected.size();
        int poppedType = connectionCandyType;

        poppingCells.clear();
        for (int[] cell : selected) {
            poppingCells.add(new int[]{cell[0], cell[1]});
        }

        int points = chainLength * chainLength * 10;
        if (chainLength >= 5) {
            points += 50;
        }
        if (chainLength >= 7) {
            points += 100;
        }

        score += points;
        saveHighScore();

        candiesPoppedThisLevel += chainLength;
        connectionsThisLevel++;

        if (chainLength >= 5) {
            longConnections++;
        }

        combo++;
        if (combo > bestCombo) {
            bestCombo = combo;
        }

        spawnPopEffects(poppingCells, poppedType, points, combo);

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

    private void saveHighScore() {
        SharedPreferences preferences = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int savedHighScore = preferences.getInt(KEY_HIGH_SCORE, 0);
        if (score > savedHighScore) {
            preferences.edit().putInt(KEY_HIGH_SCORE, score).apply();
        }
    }

    private void saveHighestLevelIfGreater(int targetLevel) {
        if (targetLevel <= 0) {
            return;
        }
        SharedPreferences preferences = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int highestUnlocked = preferences.getInt(KEY_HIGHEST_LEVEL, 1);
        if (targetLevel > highestUnlocked) {
            preferences.edit().putInt(KEY_HIGHEST_LEVEL, targetLevel).apply();
        }
    }

    private boolean levelObjectiveComplete() {
        switch (objectiveType) {
            case OBJECTIVE_CANDIES:
                return candiesPoppedThisLevel >= objectiveTarget;

            case OBJECTIVE_CONNECTIONS:
                return connectionsThisLevel >= objectiveTarget;

            case OBJECTIVE_LONG:
                return longConnections >= longConnectionGoal;

            case OBJECTIVE_MIXED:
                return score >= objectiveTarget && longConnections >= longConnectionGoal;

            default:
                return false;
        }
    }

    private void refillBoard() {
        boolean anyMoved = false;

        for (int col = 0; col < COLS; col++) {
            int writeRow = ROWS - 1;

            for (int row = ROWS - 1; row >= 0; row--) {
                if (board[row][col] >= 0) {
                    int shiftedRows = writeRow - row;
                    board[writeRow][col] = board[row][col];
                    fallOffsets[writeRow][col] = shiftedRows * cellSize;
                    if (shiftedRows > 0) {
                        anyMoved = true;
                    }
                    if (writeRow != row) {
                        board[row][col] = -1;
                        fallOffsets[row][col] = 0f;
                    }
                    writeRow--;
                }
            }

            int spawnIndex = 1;
            while (writeRow >= 0) {
                board[writeRow][col] = random.nextInt(CANDY_TYPES);
                fallOffsets[writeRow][col] = (writeRow + 1 + spawnIndex * 0.5f) * cellSize;
                spawnIndex++;
                anyMoved = true;
                writeRow--;
            }
        }

        falling = anyMoved;
        ensurePlayableBoard(true);
    }

    private void showTimeUpDialog() {
        if (gameFinished || animating || falling) {
            return;
        }

        if (levelObjectiveComplete()) {
            levelComplete();
            return;
        }

        combo = 0;
        gameFinished = true;
        overlayState = OVERLAY_TIME_UP;
        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);
        invalidate();
    }

    private void levelComplete() {
        gameFinished = true;
        timerHandler.removeCallbacks(timerRunnable);
        animationHandler.removeCallbacks(animationRunnable);

        earnedStars = calculateEarnedStars();
        saveHighScore();

        int nextLevel = level < MAX_LEVEL ? level + 1 : MAX_LEVEL;
        saveHighestLevelIfGreater(nextLevel);

        gameSound.playComplete();

        overlayState = (level >= MAX_LEVEL) ? OVERLAY_ALL_COMPLETE : OVERLAY_LEVEL_COMPLETE;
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
        gameFinished = true;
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
