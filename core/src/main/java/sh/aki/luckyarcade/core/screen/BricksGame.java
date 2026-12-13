package sh.aki.luckyarcade.core.screen;

import java.util.Random;

/**
 * Bricks: hold A or D to slide the paddle, Space (or W) to send the ball off. The ball breaks a brick it hits; a brick
 * in a higher row is worth more. Three balls; clear the wall and a new one comes, the ball a little faster.
 */
public final class BricksGame implements ScreenGame {
    public static final int COLS = 8;
    public static final int ROWS = 6;
    public static final int LIVES = 3;
    private static final int TOP = 8;
    private static final int BRICK_W = 16;
    private static final int BRICK_H = 6;
    private static final int WALL_Y = 22;
    private static final int PADDLE_Y = 120;
    private static final int PADDLE_W = 22;
    private static final double PADDLE_SPEED = 3;
    private static final int BALL = 3;
    private static final int[] ROW_COLOURS = {RED, ORANGE, YELLOW, GREEN, CYAN, PURPLE};

    private final Random random;
    private final boolean[] bricks = new boolean[COLS * ROWS];
    private int left;
    private double paddle = 64 - PADDLE_W / 2.0;
    private double bx;
    private double by;
    private double vx;
    private double vy;
    private boolean held = true;
    private int lives = LIVES;
    private int level;
    private int score;
    private boolean over;
    private boolean dirty = true;
    private int t;

    public BricksGame(Random random) {
        this.random = random;
        wall();
        rest();
    }

    private void wall() {
        java.util.Arrays.fill(bricks, true);
        left = bricks.length;
    }

    /** The ball back on the paddle, waiting to be sent off. */
    private void rest() {
        held = true;
        bx = paddle + PADDLE_W / 2.0 - BALL / 2.0;
        by = PADDLE_Y - BALL;
    }

    private double speed() {
        return Math.min(3.2, 1.6 + 0.25 * level + 0.004 * t / 20.0);
    }

    @Override
    public void press(Key k) {
        if (!over && held && (k == Key.ACTION || k == Key.UP)) launch();
    }

    private void launch() {
        held = false;
        double a = Math.toRadians(-90 + (random.nextDouble() - 0.5) * 50);
        vx = Math.cos(a) * speed();
        vy = Math.sin(a) * speed();
    }

    @Override
    public int tick(Held h) {
        if (over) return 0;
        t++;
        double was = paddle;
        if (h.left()) paddle -= PADDLE_SPEED;
        if (h.right()) paddle += PADDLE_SPEED;
        paddle = Math.max(1, Math.min(127 - PADDLE_W, paddle));
        if (paddle != was) dirty = true;
        if (held) {
            bx = paddle + PADDLE_W / 2.0 - BALL / 2.0;
            // Sent off by itself after a while, so a game can't be held up.
            if (t % 100 == 0) launch();
            return 0;
        }
        int points = 0;
        // Small steps, so a fast ball doesn't go through a brick.
        int steps = (int) Math.ceil(Math.max(Math.abs(vx), Math.abs(vy)) / 1.5);
        for (int s = 0; s < steps && !held && !over; s++) points += step(1.0 / steps);
        dirty = true;
        return points;
    }

    private int step(double f) {
        bx += vx * f;
        by += vy * f;
        // Walls and ceiling.
        if (bx < 1) {
            bx = 1;
            vx = Math.abs(vx);
        }
        if (bx + BALL > 127) {
            bx = 127 - BALL;
            vx = -Math.abs(vx);
        }
        if (by < TOP + 1) {
            by = TOP + 1;
            vy = Math.abs(vy);
        }
        // The paddle: where it hits sets the angle back up.
        if (vy > 0 && by + BALL >= PADDLE_Y && by + BALL <= PADDLE_Y + 4 && bx + BALL >= paddle && bx <= paddle + PADDLE_W) {
            double off = ((bx + BALL / 2.0) - (paddle + PADDLE_W / 2.0)) / (PADDLE_W / 2.0);
            double a = Math.toRadians(-90 + Math.max(-1, Math.min(1, off)) * 60);
            double sp = speed();
            vx = Math.cos(a) * sp;
            vy = Math.sin(a) * sp;
            by = PADDLE_Y - BALL;
        }
        // Lost.
        if (by > 128) {
            lives--;
            if (lives <= 0) {
                over = true;
            } else {
                rest();
            }
            return 0;
        }
        // Bricks: the first one the ball overlaps breaks, and the ball turns back the way it came in most.
        for (int i = 0; i < bricks.length; i++) {
            if (!bricks[i]) continue;
            int x = (i % COLS) * BRICK_W, y = WALL_Y + (i / COLS) * BRICK_H;
            if (bx + BALL <= x || bx >= x + BRICK_W || by + BALL <= y || by >= y + BRICK_H) continue;
            bricks[i] = false;
            left--;
            double overX = Math.min(bx + BALL - x, x + BRICK_W - bx);
            double overY = Math.min(by + BALL - y, y + BRICK_H - by);
            if (overX < overY) vx = -vx;
            else vy = -vy;
            int points = ROWS - i / COLS;
            score += points;
            if (left == 0) {
                level++;
                wall();
                rest();
            }
            return points;
        }
        return 0;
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
            int col = ROW_COLOURS[i / COLS];
            c.box(x + 1, y + 1, BRICK_W - 2, BRICK_H - 2, col);
            c.box(x + 1, y + 1, BRICK_W - 2, 1, WHITE);
        }
        c.box((int) Math.round(paddle), PADDLE_Y, PADDLE_W, 3, WHITE);
        c.box((int) Math.round(paddle) + 2, PADDLE_Y + 3, PADDLE_W - 4, 1, GREY);
        if (!over) c.box((int) Math.round(bx), (int) Math.round(by), BALL, BALL, YELLOW);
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
