package sh.aki.luckyarcade.core.screen;

import java.util.Random;

/**
 * Number merging on a 4 by 4 board: W A S D push every tile that way; two equal tiles that meet join into one of
 * twice the number, and that number is added to the score. A new 2 (now and then a 4) appears after each move. Over
 * when nothing can move, or when the time (three minutes, so a go doesn't last forever) runs out.
 */
public final class MergeGame implements ScreenGame {
    public static final int N = 4;
    public static final int TIME = 3 * 60 * 20;
    private static final int TILE = 27;
    private static final int GAP = 2;
    private static final int X0 = 5;
    private static final int Y0 = 9;

    private final Random random;
    /** Each cell's tile as a power of two (1 is 2, 2 is 4, ...), 0 for empty. */
    private final int[] cells = new int[N * N];
    private int score;
    private int t;
    private boolean over;
    private boolean dirty = true;
    /** The cells that just merged, lit a moment. */
    private final int[] flash = new int[N * N];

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
        }
        dirty = true;
    }

    /** Pushes every tile towards (dx, dy). Returns whether anything moved. */
    boolean move(int dx, int dy) {
        boolean moved = false;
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
                    flash[idx[n - 1]] = 4;
                } else {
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
                flash[i] = 3;
                return;
            }
        }
    }

    @Override
    public int tick(Held held) {
        if (over) return 0;
        t++;
        for (int i = 0; i < flash.length; i++) {
            if (flash[i] > 0 && --flash[i] == 0) dirty = true;
        }
        if (t % 20 == 0) dirty = true;
        if (t >= TIME) {
            over = true;
            dirty = true;
        }
        return 0;
    }

    private static final int[] COLOURS = {0x24283C, 0xEEE4DA, 0xEDE0C8, 0xF2B179, 0xF59563, 0xF67C5F, 0xF65E3B, 0xEDCF72,
        0xEDCC61, 0xEDC850, 0xEDC53F, 0xEDC22E, 0x3CDCFF, 0xA050F0};

    @Override
    public void draw(Canvas c, int overFor) {
        c.clear(BG);
        int left = Math.max(0, (TIME - t + 19) / 20);
        ScreenGame.bar(c, score, String.format("%d:%02d", left / 60, left % 60));
        c.box(X0 - GAP, Y0 - GAP, N * (TILE + GAP) + GAP, N * (TILE + GAP) + GAP, 0x3A3550);
        for (int i = 0; i < cells.length; i++) {
            int x = X0 + (i % N) * (TILE + GAP), y = Y0 + (i / N) * (TILE + GAP);
            int v = cells[i];
            int col = COLOURS[Math.min(v, COLOURS.length - 1)];
            if (flash[i] > 0 && v > 0) col = WHITE;
            c.box(x, y, TILE, TILE, col);
            if (v == 0) continue;
            String num = String.valueOf(1 << v);
            int ink = v <= 2 ? 0x5A5046 : WHITE;
            int scale = c.width(num) * 2 <= TILE - 4 ? 2 : 1;
            c.big(num, x + TILE / 2, y + TILE / 2 - 4 * scale, scale, ink);
        }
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

    int[] cells() {
        return cells;
    }
}
