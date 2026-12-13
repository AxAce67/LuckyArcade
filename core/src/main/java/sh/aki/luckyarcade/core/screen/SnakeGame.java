package sh.aki.luckyarcade.core.screen;

import java.util.Random;

/**
 * Snake on the screen: W A S D turn, it speeds up as it grows. A turn shows at once when the snake is at least half way
 * to its next step (only half, so tapping keys can't make it run much faster than its pace).
 */
public final class SnakeGame implements ScreenGame {
    public static final int COLS = 16;
    public static final int ROWS = 15;
    private static final int CELL = 8;
    private static final int TOP = 8;

    private final Snake snake;
    /** Ticks since the start; the tick the next step is due, with its fraction; the last step. */
    private int t;
    private double due;
    private int lastStep;
    private boolean dirty = true;
    private int popCell = -1;
    private String popText = "";
    private int popSteps;
    private final int best;
    /** While nobody plays: steers itself. */
    private final boolean demo;

    public SnakeGame(Random random, int best, boolean demo) {
        this.snake = new Snake(COLS, ROWS, random);
        this.best = best;
        this.demo = demo;
    }

    @Override
    public void press(Key k) {
        Snake.Dir d = switch (k) {
            case UP -> Snake.Dir.UP;
            case DOWN -> Snake.Dir.DOWN;
            case LEFT -> Snake.Dir.LEFT;
            case RIGHT -> Snake.Dir.RIGHT;
            case ACTION -> null;
        };
        if (d == null) return;
        snake.turn(d);
        if (t - lastStep >= snake.ticksPerStep() / 2) due = t;
    }

    @Override
    public int tick(Held held) {
        t++;
        if (!snake.alive() || t < (int) Math.floor(due)) return 0;
        if (demo) snake.autoTurn();
        int points = snake.step();
        lastStep = t;
        due = Math.max(due, t) + (demo ? 3 : snake.ticksPerStep());
        if (points > 0) {
            popCell = snake.head();
            popText = "+" + points;
            popSteps = 4;
        } else if (popSteps > 0) {
            popSteps--;
        }
        dirty = true;
        return points;
    }

    @Override
    public void draw(Canvas c, int overFor) {
        boolean showSnake = overFor < 0 || overFor >= 24 || (overFor / 4) % 2 == 1;
        c.clear(BG);
        ScreenGame.bar(c, snake.score(), "HI " + Math.max(best, snake.score()));
        for (int cy = 0; cy < ROWS; cy++) {
            for (int cx = 0; cx < COLS; cx++) {
                if ((cx + cy) % 2 == 0) c.box(cx * CELL, TOP + cy * CELL, CELL, CELL, BG2);
            }
        }
        // The walls: a neon line round the field (the cells leave their outer pixel free).
        c.box(0, TOP, 128, 1, CYAN);
        c.box(0, 127, 128, 1, CYAN);
        c.box(0, TOP, 1, 128 - TOP, CYAN);
        c.box(127, TOP, 1, 128 - TOP, CYAN);
        if (snake.food() >= 0) apple(c, snake.food(), RED, PINK, false);
        if (snake.gold() >= 0 && (snake.goldLeft() > 10 || snake.goldLeft() % 2 == 0)) {
            apple(c, snake.gold(), YELLOW, WHITE, (snake.goldLeft() / 2) % 2 == 0);
        }
        if (showSnake) drawSnake(c);
        if (popSteps > 0 && popCell >= 0) {
            int x = (popCell % COLS) * CELL + 4, y = TOP + (popCell / COLS) * CELL - 9;
            c.big(popText, Math.max(8, Math.min(120, x)), Math.max(TOP + 1, y), 1, YELLOW);
        }
        if (overFor >= 24) ScreenGame.gameOver(c, snake.score());
    }

    /** The snake as one body: each cell joined to the next, a lighter head with eyes looking the way it goes. */
    private void drawSnake(Canvas c) {
        int prev = -1;
        int i = 0;
        for (int cell : snake.body()) {
            int col = i == 0 ? LIME : i % 2 == 0 ? GREEN : GREEN2;
            int x = (cell % COLS) * CELL, y = TOP + (cell / COLS) * CELL;
            c.box(x + 1, y + 1, 6, 6, col);
            if (prev >= 0) {
                int px = (prev % COLS) * CELL, py = TOP + (prev / COLS) * CELL;
                if (px == x) c.box(x + 1, Math.min(y, py) + 7, 6, 2, col);
                else c.box(Math.min(x, px) + 7, y + 1, 2, 6, col);
            }
            prev = cell;
            i++;
        }
        int h = snake.head();
        int hx = (h % COLS) * CELL, hy = TOP + (h / COLS) * CELL;
        Snake.Dir d = snake.dir();
        int ex = hx + 3 + d.dx * 2, ey = hy + 3 + d.dy * 2;
        if (d.dx != 0) {
            c.box(ex, ey - 2, 2, 2, BLACK);
            c.box(ex, ey + 2, 2, 2, BLACK);
        } else {
            c.box(ex - 2, ey, 2, 2, BLACK);
            c.box(ex + 2, ey, 2, 2, BLACK);
        }
    }

    /** An apple in a cell: a round fruit with a shine, a brown stem and a green leaf; a golden one twinkles. */
    private static void apple(Canvas c, int cell, int fruit, int shine, boolean twinkle) {
        int x = (cell % COLS) * CELL, y = TOP + (cell / COLS) * CELL;
        c.box(x + 2, y + 2, 4, 6, fruit);
        c.box(x + 1, y + 3, 6, 4, fruit);
        c.box(x + 2, y + 3, 1, 2, shine);
        c.box(x + 4, y, 1, 2, BROWN);
        c.box(x + 5, y + 1, 2, 1, GREEN);
        if (twinkle) {
            c.box(x + 7, y, 1, 1, WHITE);
            c.box(x, y + 7, 1, 1, WHITE);
        }
    }

    @Override
    public boolean dirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public boolean over() {
        return !snake.alive();
    }

    @Override
    public int score() {
        return snake.score();
    }
}
