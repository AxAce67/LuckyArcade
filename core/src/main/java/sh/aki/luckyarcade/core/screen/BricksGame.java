package sh.aki.luckyarcade.core.screen;

import java.util.Random;

/**
 * Bricks, the way the old ones play: hold A or D to slide the paddle, Space (or W) to serve. The ball moves a whole
 * number of pixels every frame (one pixel at a time along its path, so it never skips through a brick), in one of three
 * angles set by where it meets the paddle: near the middle steep, further out normal, at the ends shallow, and to the
 * side of the paddle it hit. It speeds up a step after 4 and after 12 bricks, and on first reaching the two top rows;
 * once it has hit the ceiling the paddle shrinks to two thirds. Top rows are worth 5, middle 3, bottom 1. Three balls;
 * clear the wall and a fresh one comes, the speed and paddle back to the start.
 */
public final class BricksGame implements ScreenGame {
    public static final int COLS = 8;
    public static final int ROWS = 6;
    public static final int LIVES = 3;
    private static final int TOP = 8;
    private static final int BRICK_W = 16;
    private static final int BRICK_H = 6;
    private static final int WALL_Y = 24;
    private static final int PADDLE_Y = 120;
    private static final int PADDLE_W = 24;
    private static final int PADDLE_SMALL = 16;
    private static final int PADDLE_SPEED = 3;
    private static final int BALL = 3;
    private static final int[] ROW_COLOURS = {RED, ORANGE, YELLOW, GREEN, CYAN, PURPLE};
    private static final int[] ROW_POINTS = {5, 5, 3, 3, 1, 1};
    /** Pixels a frame across and down, by speed step and angle (steep, normal, shallow). */
    private static final int[][][] PACE = {
        {{1, 2}, {2, 2}, {2, 1}},
        {{2, 3}, {3, 3}, {3, 2}},
        {{3, 4}, {4, 4}, {4, 3}},
    };

    private final Random random;
    private final boolean[] bricks = new boolean[COLS * ROWS];
    private int left;
    private int paddle = 64 - PADDLE_W / 2;
    private int paddleW = PADDLE_W;
    private int bx;
    private int by;
    /** Going right (+1) or left (-1), down (+1) or up (-1); the angle (0 steep, 1 normal, 2 shallow); the speed step. */
    private int sx;
    private int sy;
    private int angle = 1;
    private int pace;
    private int hits;
    private boolean ceiling;
    private boolean held = true;
    private int lives = LIVES;
    private int score;
    private boolean over;
    private boolean dirty = true;
    private int t;
    private int heldFor;

    public BricksGame(Random random) {
        this.random = random;
        wall();
        rest();
    }

    private void wall() {
        java.util.Arrays.fill(bricks, true);
        left = bricks.length;
        hits = 0;
        pace = 0;
        ceiling = false;
        paddleW = PADDLE_W;
    }

    /** The ball back on the paddle, waiting to be served. */
    private void rest() {
        held = true;
        heldFor = 0;
        bx = paddle + paddleW / 2 - BALL / 2;
        by = PADDLE_Y - BALL;
    }

    @Override
    public void press(Key k) {
        if (!over && held && (k == Key.ACTION || k == Key.UP)) serve();
    }

    private void serve() {
        held = false;
        sx = random.nextBoolean() ? 1 : -1;
        sy = -1;
        angle = 1;
    }

    @Override
    public int tick(Held h) {
        if (over) return 0;
        t++;
        int was = paddle;
        if (h.left()) paddle -= PADDLE_SPEED;
        if (h.right()) paddle += PADDLE_SPEED;
        paddle = Math.max(1, Math.min(127 - paddleW, paddle));
        if (paddle != was) dirty = true;
        if (held) {
            bx = paddle + paddleW / 2 - BALL / 2;
            // Served by itself after a while, so a game can't be held up.
            if (++heldFor >= 100) serve();
            if (t % 10 == 0) dirty = true;
            return 0;
        }
        int[] v = PACE[pace][angle];
        int dx = v[0], dy = v[1];
        int n = Math.max(dx, dy);
        int points = 0;
        // Along the path a pixel at a time, x and y apart, so a bounce turns back exactly the side that was hit.
        for (int i = 1; i <= n && !held && !over; i++) {
            if (i * dx / n != (i - 1) * dx / n) points += stepX();
            if (held || over) break;
            if (i * dy / n != (i - 1) * dy / n) points += stepY();
        }
        dirty = true;
        score += points;
        return points;
    }

    private int stepX() {
        bx += sx;
        if (bx < 1 || bx + BALL > 127) {
            bx -= sx;
            sx = -sx;
            return 0;
        }
        int hit = brickAt();
        if (hit < 0) return 0;
        bx -= sx;
        sx = -sx;
        return breakBrick(hit);
    }

    private int stepY() {
        by += sy;
        if (by < TOP + 1) {
            by -= sy;
            sy = 1;
            // Through to the ceiling: from now on the paddle is smaller.
            if (!ceiling) {
                ceiling = true;
                int mid = paddle + paddleW / 2;
                paddleW = PADDLE_SMALL;
                paddle = Math.max(1, Math.min(127 - paddleW, mid - paddleW / 2));
            }
            return 0;
        }
        if (sy > 0 && by + BALL == PADDLE_Y && bx + BALL > paddle && bx < paddle + paddleW) {
            // Where on the paddle sets the angle: 6 parts, steep in the middle two, shallow at the ends.
            int part = Math.max(0, Math.min(5, (bx + BALL / 2 - paddle) * 6 / paddleW));
            sx = part < 3 ? -1 : 1;
            angle = part == 0 || part == 5 ? 2 : part == 1 || part == 4 ? 1 : 0;
            sy = -1;
            return 0;
        }
        if (by > 127) {
            lives--;
            if (lives <= 0) {
                over = true;
            } else {
                rest();
            }
            return 0;
        }
        int hit = brickAt();
        if (hit < 0) return 0;
        by -= sy;
        sy = -sy;
        return breakBrick(hit);
    }

    /** The brick the ball overlaps, or -1. */
    private int brickAt() {
        if (by + BALL <= WALL_Y || by >= WALL_Y + ROWS * BRICK_H) return -1;
        for (int i = 0; i < bricks.length; i++) {
            if (!bricks[i]) continue;
            int x = (i % COLS) * BRICK_W, y = WALL_Y + (i / COLS) * BRICK_H;
            if (bx + BALL > x && bx < x + BRICK_W && by + BALL > y && by < y + BRICK_H) return i;
        }
        return -1;
    }

    private int breakBrick(int i) {
        bricks[i] = false;
        left--;
        hits++;
        int row = i / COLS;
        if (hits == 4 || hits == 12) pace = Math.min(2, pace + 1);
        if (row == 1) pace = Math.max(pace, 1);
        if (row == 0) pace = 2;
        int points = ROW_POINTS[row];
        if (left == 0) {
            wall();
            rest();
        }
        return points;
    }

    @Override
    public void draw(Canvas c, int overFor) {
        c.clear(BG);
        ScreenGame.bar(c, score, "BALL " + lives);
        c.box(0, TOP, 128, 1, CYAN);
        c.box(0, TOP, 1, 120, CYAN);
        c.box(127, TOP, 1, 120, CYAN);
        for (int i = 0; i < bricks.length; i++) {
            if (!bricks[i]) continue;
            int x = (i % COLS) * BRICK_W, y = WALL_Y + (i / COLS) * BRICK_H;
            c.box(x + 1, y + 1, BRICK_W - 2, BRICK_H - 2, ROW_COLOURS[i / COLS]);
            c.box(x + 1, y + 1, BRICK_W - 2, 1, WHITE);
        }
        c.box(paddle, PADDLE_Y, paddleW, 3, WHITE);
        c.box(paddle + 2, PADDLE_Y + 3, paddleW - 4, 1, GREY);
        if (!over) c.box(bx, by, BALL, BALL, YELLOW);
        if (held && !over && (t / 10) % 2 == 0) c.big("SPACE", 64, 92, 1, WHITE);
        if (overFor >= 10) ScreenGame.gameOver(c, score);
    }

    @Override
    public boolean dirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public boolean over() {
        return over;
    }

    @Override
    public int score() {
        return score;
    }

    int lives() {
        return lives;
    }

    int bricksLeft() {
        return left;
    }
}
