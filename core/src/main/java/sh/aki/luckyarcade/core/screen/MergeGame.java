package sh.aki.luckyarcade.core.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Number merging on a 4 by 4 board, as it is usually played: W A S D push every tile that way, sliding; two equal
 * tiles that meet join into one of twice the number (a tile joins only once a move), and that number is added to the
 * score. After each move a new 2 (one time in ten a 4) appears in an empty cell. Reaching 2048 is a win, shown, and
 * play goes on. Over when nothing can move.
 */
public final class MergeGame implements ScreenGame {
    public static final int N = 4;
    public static final int WIN = 11; // 2048
    private static final int TILE = 27;
    private static final int GAP = 2;
    private static final int X0 = 5;
    private static final int Y0 = 9;
    private static final int SLIDE = 3;

    /** A tile on its way from one cell to another, showing its number before the move. */
    private record Slide(int from, int to, int value) {}

    private final Random random;
    /** Each cell's tile as a power of two (1 is 2, 2 is 4, ...), 0 for empty. */
    private final int[] cells = new int[N * N];
    private int score;
    private boolean over;
    private boolean dirty = true;
    private boolean won;
    private int wonFor;
    /** The last move's slides, and how many ticks of it are left to show. */
    private final List<Slide> slides = new ArrayList<>();
    private int sliding;
    /** Cells that just merged or appeared, and how long they stay lit / pop. */
    private final int[] merged = new int[N * N];

    public MergeGame(Random random) {
        this.random = random;
        spawn();
        spawn();
    }

    /** For tests: a board as given. */
    MergeGame(Random random, int[] board) {
        this.random = random;
        System.arraycopy(board, 0, cells, 0, cells.length);
    }

    @Override
    public void press(Key k) {
        if (over) return;
        int dx = 0, dy = 0;
        switch (k) {
            case UP -> dy = -1;
            case DOWN -> dy = 1;
            case LEFT -> dx = -1;
            case RIGHT -> dx = 1;
            default -> {
                return;
            }
        }
        if (move(dx, dy)) {
            spawn();
            if (!canMove()) over = true;
            sliding = SLIDE;
        }
        dirty = true;
    }

    /** Pushes every tile towards (dx, dy). Returns whether anything moved. */
    boolean move(int dx, int dy) {
        boolean moved = false;
        slides.clear();
        java.util.Arrays.fill(merged, 0);
        for (int line = 0; line < N; line++) {
            // The cells of this row or column, starting from the side the tiles go to.
            int[] idx = new int[N];
            for (int i = 0; i < N; i++) {
                int along = dx + dy > 0 ? N - 1 - i : i;
                idx[i] = dx != 0 ? along + line * N : line + along * N;
            }
            int[] out = new int[N];
            boolean[] joined = new boolean[N];
            int n = 0;
            for (int i = 0; i < N; i++) {
                int v = cells[idx[i]];
                if (v == 0) continue;
                if (n > 0 && out[n - 1] == v && !joined[n - 1]) {
                    out[n - 1] = v + 1;
                    joined[n - 1] = true;
                    score += 1 << (v + 1);
                    merged[idx[n - 1]] = 4;
                    if (v + 1 == WIN && !won) {
                        won = true;
                        wonFor = 60;
                    }
                    slides.add(new Slide(idx[i], idx[n - 1], v));
                } else {
                    slides.add(new Slide(idx[i], idx[n], v));
                    out[n++] = v;
                }
            }
            for (int i = 0; i < N; i++) {
                if (cells[idx[i]] != out[i]) moved = true;
                cells[idx[i]] = out[i];
            }
        }
        return moved;
    }

    boolean canMove() {
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == 0) return true;
            int x = i % N, y = i / N;
            if (x + 1 < N && cells[i + 1] == cells[i]) return true;
            if (y + 1 < N && cells[i + N] == cells[i]) return true;
        }
        return false;
    }

    private void spawn() {
        int free = 0;
        for (int v : cells) if (v == 0) free++;
        if (free == 0) return;
        int pick = random.nextInt(free);
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] != 0) continue;
            if (pick-- == 0) {
                cells[i] = random.nextInt(10) == 0 ? 2 : 1;
                return;
            }
        }
    }

    @Override
    public int tick(Held held) {
        if (sliding > 0) {
            sliding--;
            dirty = true;
            return 0;
        }
        for (int i = 0; i < merged.length; i++) {
            if (merged[i] > 0) {
                merged[i]--;
                dirty = true;
            }
        }
        if (wonFor > 0) {
            wonFor--;
            dirty = true;
        }
        return 0;
    }

    private static final int[] COLOURS = {0x24283C, 0xEEE4DA, 0xEDE0C8, 0xF2B179, 0xF59563, 0xF67C5F, 0xF65E3B, 0xEDCF72,
        0xEDCC61, 0xEDC850, 0xEDC53F, 0xEDC22E, 0x3CDCFF, 0xA050F0};

    private static int x(int cell) {
        return X0 + (cell % N) * (TILE + GAP);
    }

    private static int y(int cell) {
        return Y0 + (cell / N) * (TILE + GAP);
    }

    @Override
    public void draw(Canvas c, int overFor) {
        c.clear(BG);
        ScreenGame.bar(c, score, "");
        c.box(X0 - GAP, Y0 - GAP, N * (TILE + GAP) + GAP, N * (TILE + GAP) + GAP, 0x3A3550);
        for (int i = 0; i < cells.length; i++) c.box(x(i), y(i), TILE, TILE, COLOURS[0]);
        if (sliding > 0) {
            // Mid-slide: each tile part way from where it was to where it goes, with its old number.
            double f = 1 - sliding / (double) (SLIDE + 1);
            for (Slide s : slides) {
                int x = (int) Math.round(x(s.from()) + (x(s.to()) - x(s.from())) * f);
                int y = (int) Math.round(y(s.from()) + (y(s.to()) - y(s.from())) * f);
                tile(c, x, y, s.value(), TILE, false);
            }
        } else {
            for (int i = 0; i < cells.length; i++) {
                if (cells[i] == 0) continue;
                // A merged tile pops a little bigger, a new one grows in.
                int grow = merged[i] > 2 ? 2 : 0;
                tile(c, x(i) - grow, y(i) - grow, cells[i], TILE + 2 * grow, merged[i] > 0);
            }
        }
        if (wonFor > 0) {
            c.box(14, 50, 100, 26, BLACK);
            c.big("2048!", 64, 54, 2, YELLOW);
        }
        if (overFor >= 10) ScreenGame.gameOver(c, score);
    }

    private void tile(Canvas c, int x, int y, int v, int size, boolean lit) {
        int col = COLOURS[Math.min(v, COLOURS.length - 1)];
        c.box(x, y, size, size, lit ? 0xFFF6D0 : col);
        String num = String.valueOf(1 << v);
        int ink = v <= 2 ? 0x5A5046 : WHITE;
        int scale = c.width(num) * 2 <= size - 4 ? 2 : 1;
        c.big(num, x + size / 2, y + size / 2 - 4 * scale, scale, ink);
    }

    @Override
    public boolean dirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public boolean over() {
        // Over once the last slide has been seen.
        return over && sliding == 0;
    }

    @Override
    public int score() {
        return score;
    }

    int[] cells() {
        return cells;
    }
}
