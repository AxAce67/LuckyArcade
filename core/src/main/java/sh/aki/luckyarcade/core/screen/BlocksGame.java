package sh.aki.luckyarcade.core.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Falling blocks on a 10 by 20 well, played the usual modern way: A and D shift the piece (held, it repeats after a
 * moment), W turns it clockwise (nudged off a wall, a block or the floor when it would stick), S drops it faster (1
 * point a row), Space drops it all the way and locks it (2 points a row). A piece that lands can still be moved and
 * turned for half a second before it locks (each move starts that again, up to 15 times). The seven shapes come in
 * shuffled sets of seven. Full rows flash and clear: 100, 300, 500 or 800 points for 1 to 4 at once, times the level;
 * every ten rows the level goes up and pieces fall faster. Over when a new piece has no room.
 */
public final class BlocksGame implements ScreenGame {
    public static final int W = 10;
    public static final int H = 20;
    private static final int CELL = 6;
    private static final int X0 = 4;
    private static final int Y0 = 8;
    private static final int[] LINE_POINTS = {0, 100, 300, 500, 800};
    /** Ticks a row falls, by level. */
    private static final int[] GRAVITY = {20, 16, 13, 10, 8, 6, 5, 4, 3, 2, 1};
    private static final int LOCK = 10;
    private static final int LOCK_RESETS = 15;
    private static final int CLEAR = 8;
    /** The seven pieces, as cells round the cell they turn about (the I and O turn about a corner instead). */
    private static final int[][][] SHAPES = {
        {{-1, 0}, {0, 0}, {1, 0}, {2, 0}}, // I
        {{0, 0}, {1, 0}, {0, 1}, {1, 1}}, // O
        {{-1, 0}, {0, 0}, {1, 0}, {0, -1}}, // T
        {{-1, 0}, {0, 0}, {0, -1}, {1, -1}}, // S
        {{-1, -1}, {0, -1}, {0, 0}, {1, 0}}, // Z
        {{-1, -1}, {-1, 0}, {0, 0}, {1, 0}}, // J
        {{1, -1}, {-1, 0}, {0, 0}, {1, 0}}, // L
    };
    private static final int[] COLOURS = {CYAN, YELLOW, PURPLE, GREEN, RED, BLUE, ORANGE};
    /** Where to try a turned piece when it doesn't fit where it is: sideways, then up a row. */
    private static final int[][] KICKS = {{0, 0}, {-1, 0}, {1, 0}, {0, -1}, {-2, 0}, {2, 0}, {-1, -1}, {1, -1}};

    private final Random random;
    /** Each cell's colour index + 1, 0 for empty; row 0 at the top. */
    private final int[] well = new int[W * H];
    private final List<Integer> bag = new ArrayList<>();
    private int piece;
    private int next;
    private int[][] cells;
    private int px;
    private int py;
    private int score;
    private int lines;
    private int fallClock;
    private int moveHeld;
    /** Ticks the piece has rested on something (-1: it hasn't), and how many moves have restarted that. */
    private int resting = -1;
    private int resets;
    /** Full rows flashing before they go, and for how much longer. */
    private final List<Integer> clearing = new ArrayList<>();
    private int clearFor;
    private int pending;
    private boolean over;
    private boolean dirty = true;

    public BlocksGame(Random random) {
        this.random = random;
        next = draw();
        spawn();
    }

    private int draw() {
        if (bag.isEmpty()) {
            for (int i = 0; i < SHAPES.length; i++) bag.add(i);
            Collections.shuffle(bag, random);
        }
        return bag.remove(bag.size() - 1);
    }

    private void spawn() {
        piece = next;
        next = draw();
        cells = copy(SHAPES[piece]);
        px = W / 2 - 1;
        py = 1;
        resting = -1;
        resets = 0;
        fallClock = 0;
        if (!fits(cells, px, py)) over = true;
    }

    private static int[][] copy(int[][] s) {
        int[][] out = new int[s.length][];
        for (int i = 0; i < s.length; i++) out[i] = s[i].clone();
        return out;
    }

    private boolean fits(int[][] shape, int x, int y) {
        for (int[] c : shape) {
            int cx = x + c[0], cy = y + c[1];
            if (cx < 0 || cx >= W || cy >= H) return false;
            if (cy >= 0 && well[cx + cy * W] != 0) return false;
        }
        return true;
    }

    public int level() {
        return lines / 10;
    }

    private int gravity() {
        return GRAVITY[Math.min(level(), GRAVITY.length - 1)];
    }

    private boolean busy() {
        return over || clearFor > 0;
    }

    @Override
    public void press(Key k) {
        if (busy()) return;
        switch (k) {
            case LEFT -> moved(shift(-1));
            case RIGHT -> moved(shift(1));
            case UP -> moved(turn());
            case DOWN -> {
                if (fits(cells, px, py + 1)) {
                    py++;
                    score++;
                    fallClock = 0;
                }
            }
            case ACTION -> {
                int rows = 0;
                while (fits(cells, px, py + 1)) {
                    py++;
                    rows++;
                }
                score += 2 * rows;
                lock();
            }
        }
        moveHeld = 0;
        dirty = true;
    }

    /** A move or turn while resting on something gives it a little longer before it locks (up to a point). */
    private void moved(boolean did) {
        if (did && resting >= 0 && resets < LOCK_RESETS) {
            resting = 0;
            resets++;
        }
    }

    private boolean shift(int dx) {
        if (!fits(cells, px + dx, py)) return false;
        px += dx;
        return true;
    }

    /** A quarter turn clockwise (on the screen, y going down), kicked if it would stick. The O doesn't turn. */
    private boolean turn() {
        if (piece == 1) return false;
        int[][] r = new int[cells.length][];
        for (int i = 0; i < cells.length; i++) {
            int x = cells[i][0], y = cells[i][1];
            r[i] = piece == 0 ? new int[] {1 - y, x} : new int[] {-y, x};
        }
        for (int[] k : KICKS) {
            if (fits(r, px + k[0], py + k[1])) {
                cells = r;
                px += k[0];
                py += k[1];
                return true;
            }
        }
        return false;
    }

    private void lock() {
        for (int[] c : cells) {
            int cx = px + c[0], cy = py + c[1];
            if (cy < 0) {
                over = true;
                return;
            }
            well[cx + cy * W] = piece + 1;
        }
        for (int y = 0; y < H; y++) {
            boolean full = true;
            for (int x = 0; x < W; x++) if (well[x + y * W] == 0) full = false;
            if (full) clearing.add(y);
        }
        if (clearing.isEmpty()) {
            spawn();
            return;
        }
        int points = LINE_POINTS[clearing.size()] * (level() + 1);
        score += points;
        pending += points;
        lines += clearing.size();
        clearFor = CLEAR;
    }

    /** The flash over: the full rows go, everything above drops, the next piece comes. */
    private void collapse() {
        for (int y : clearing) {
            System.arraycopy(well, 0, well, W, y * W);
            java.util.Arrays.fill(well, 0, W, 0);
        }
        clearing.clear();
        spawn();
    }

    @Override
    public int tick(Held h) {
        if (over) return 0;
        if (clearFor > 0) {
            if (--clearFor == 0) collapse();
            dirty = true;
            return takePending();
        }
        // Holding A or D keeps shifting, after a short wait; holding S drops a row every tick.
        if (h.left() != h.right()) {
            moveHeld++;
            if (moveHeld > 6 && moveHeld % 2 == 0) {
                moved(shift(h.left() ? -1 : 1));
                dirty = true;
            }
        } else {
            moveHeld = 0;
        }
        if (fits(cells, px, py + 1)) {
            resting = -1;
            fallClock++;
            boolean soft = h.down();
            if (fallClock >= (soft ? 1 : gravity())) {
                py++;
                if (soft) score++;
                fallClock = 0;
                dirty = true;
            }
        } else {
            // On something: it locks after a short while, unless moved off it.
            resting = resting < 0 ? 0 : resting + 1;
            if (resting >= LOCK) {
                lock();
                dirty = true;
            }
        }
        return takePending();
    }

    private int takePending() {
        int p = pending;
        pending = 0;
        return p;
    }

    @Override
    public void draw(Canvas c, int overFor) {
        c.clear(BG);
        ScreenGame.bar(c, score, "LV " + (level() + 1));
        // The well and its frame.
        c.box(X0 - 1, Y0, W * CELL + 2, H * CELL, CYAN);
        c.box(X0, Y0, W * CELL, H * CELL, 0x0C0E1A);
        boolean flashOn = (clearFor / 2) % 2 == 0;
        for (int i = 0; i < well.length; i++) {
            if (well[i] == 0) continue;
            boolean flashing = clearing.contains(i / W);
            if (flashing && !flashOn) continue;
            cell(c, i % W, i / W, flashing ? WHITE : COLOURS[well[i] - 1]);
        }
        if (!over && clearFor == 0) {
            // Where it would land, faintly, then the piece.
            int gy = py;
            while (fits(cells, px, gy + 1)) gy++;
            for (int[] k : cells) {
                int x = px + k[0], y = gy + k[1];
                if (y >= 0) c.box(X0 + x * CELL + 1, Y0 + y * CELL + 1, CELL - 2, CELL - 2, 0x2C3050);
            }
            for (int[] k : cells) if (py + k[1] >= 0) cell(c, px + k[0], py + k[1], COLOURS[piece]);
        }
        // The side: what comes next, rows cleared, the keys.
        int sx = X0 + W * CELL + 8;
        c.text("NEXT", sx, 14, WHITE);
        c.box(sx, 23, 36, 24, 0x0C0E1A);
        for (int[] k : SHAPES[next]) {
            c.box(sx + 14 + k[0] * 6, 33 + k[1] * 6, 5, 5, COLOURS[next]);
        }
        c.text("LINES", sx, 56, WHITE);
        c.big(String.valueOf(lines), sx + 18, 66, 2, YELLOW);
        c.text("W TURN", sx, 92, GREY);
        c.text("S DOWN", sx, 101, GREY);
        c.text("SPACE", sx, 110, GREY);
        c.text("DROP", sx + 8, 118, GREY);
        if (overFor >= 10) ScreenGame.gameOver(c, score);
    }

    private static void cell(Canvas c, int x, int y, int colour) {
        int px = X0 + x * CELL, py = Y0 + y * CELL;
        c.box(px, py, CELL - 1, CELL - 1, colour);
        c.box(px, py, CELL - 1, 1, WHITE);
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

    int lines() {
        return lines;
    }
}
