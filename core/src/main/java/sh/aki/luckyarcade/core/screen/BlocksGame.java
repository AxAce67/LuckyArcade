package sh.aki.luckyarcade.core.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Falling blocks on a 10 by 20 well: A and D shift the piece, W turns it, S drops it faster, Space drops it all the way.
 * A full row clears; more rows at once score more (1, 3, 5, 8, times the level). Every ten rows the level goes up and
 * pieces fall faster. Over when a new piece has no room.
 */
public final class BlocksGame implements ScreenGame {
    public static final int W = 10;
    public static final int H = 20;
    private static final int CELL = 6;
    private static final int X0 = 4;
    private static final int Y0 = 8;
    private static final int[] LINE_POINTS = {0, 1, 3, 5, 8};
    /** The seven pieces, as cells round a centre, each with its colour. */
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
    private boolean over;
    private boolean dirty = true;
    /** Rows just cleared, flashing a moment before they go. */
    private int flash;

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

    /** Ticks per row of falling. */
    private int gravity() {
        return Math.max(2, 18 - level() * 2);
    }

    @Override
    public void press(Key k) {
        if (over) return;
        switch (k) {
            case LEFT -> shift(-1);
            case RIGHT -> shift(1);
            case UP -> turn();
            case DOWN -> fall();
            case ACTION -> {
                while (fits(cells, px, py + 1)) py++;
                lock();
            }
        }
        moveHeld = 0;
        dirty = true;
    }

    private void shift(int dx) {
        if (fits(cells, px + dx, py)) px += dx;
    }

    /** A quarter turn clockwise, nudged sideways if it would stick into a wall or a block (the O doesn't turn). */
    private void turn() {
        if (piece == 1) return;
        int[][] r = new int[cells.length][];
        for (int i = 0; i < cells.length; i++) r[i] = new int[] {-cells[i][1], cells[i][0]};
        for (int dx : new int[] {0, -1, 1, -2, 2}) {
            if (fits(r, px + dx, py)) {
                cells = r;
                px += dx;
                return;
            }
        }
    }

    /** One row down, or lock in place. */
    private void fall() {
        if (fits(cells, px, py + 1)) {
            py++;
        } else {
            lock();
        }
        fallClock = 0;
    }

    private int pending;

    private void lock() {
        for (int[] c : cells) {
            int cx = px + c[0], cy = py + c[1];
            if (cy < 0) {
                over = true;
                return;
            }
            well[cx + cy * W] = piece + 1;
        }
        int cleared = 0;
        for (int y = H - 1; y >= 0; y--) {
            boolean full = true;
            for (int x = 0; x < W; x++) if (well[x + y * W] == 0) full = false;
            if (!full) continue;
            cleared++;
            System.arraycopy(well, 0, well, W, y * W);
            java.util.Arrays.fill(well, 0, W, 0);
            y++;
        }
        if (cleared > 0) {
            int points = LINE_POINTS[cleared] * (level() + 1);
            score += points;
            pending += points;
            lines += cleared;
            flash = 4;
        }
        spawn();
    }

    @Override
    public int tick(Held h) {
        if (over) return 0;
        if (flash > 0) {
            flash--;
            dirty = true;
        }
        // Holding A or D keeps shifting, after a short wait; holding S drops fast.
        if (h.left() || h.right()) {
            moveHeld++;
            if (moveHeld > 6 && moveHeld % 2 == 0) {
                shift(h.left() ? -1 : 1);
                dirty = true;
            }
        } else {
            moveHeld = 0;
        }
        fallClock++;
        if (fallClock >= (h.down() ? 1 : gravity())) {
            fall();
            dirty = true;
        }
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
        for (int i = 0; i < well.length; i++) {
            if (well[i] != 0) cell(c, i % W, i / W, COLOURS[well[i] - 1]);
        }
        if (!over) {
            // Where it would land, faintly, then the piece.
            int gy = py;
            while (fits(cells, px, gy + 1)) gy++;
            for (int[] k : cells) {
                int x = px + k[0], y = gy + k[1];
                if (y >= 0) c.box(X0 + x * CELL + 1, Y0 + y * CELL + 1, CELL - 2, CELL - 2, 0x2C3050);
            }
            for (int[] k : cells) if (py + k[1] >= 0) cell(c, px + k[0], py + k[1], COLOURS[piece]);
        }
        // The side: what comes next, rows cleared.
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
