package sh.aki.luckyarcade.core;

import java.util.Random;

/**
 * The stacking game: a row of lamps slides left and right; stop it over the row below. Lamps that stop past the row
 * below fall away, so the row gets narrower. Rows get faster and, higher up, narrower by force. Reach the minor-prize
 * row and choose to take it or go on to the top for the major prize; a row with nothing left over loses.
 */
public final class Stacker {
    public static final int COLS = 7, ROWS = 15;
    /** The row from which at most 2 lamps go on sliding, and from which only 1. */
    public static final int TWO_FROM = 5, ONE_FROM = 10;
    /** Ticks a step, by row: slow at the bottom, fast at the top. */
    private static final int[] PACE = {6, 6, 5, 5, 5, 4, 4, 4, 4, 3, 3, 3, 3, 2, 2};

    public enum Phase { MOVING, CHOICE, WON, LOST }

    /** A stop: the lamps that stayed and the ones that fell, as column masks of the row. */
    public record Stop(int row, int kept, int fell, Phase next) {}

    private final boolean[][] lit = new boolean[ROWS][COLS];
    private final int minor;
    private Phase phase = Phase.MOVING;
    private int row, width = 3, pos, dir = 1, wait;
    private int height;
    /** Where the sliding row was on each of the last ticks of this row, the latest last (for {@link #stop(int)}). */
    private final int[] past = new int[16];
    private int pastN;

    /** {@code minorRow}: how many rows up the minor prize is (1-based, as it is shown); 0 for none. */
    public Stacker(Random random, int minorRow) {
        this.minor = minorRow;
        dir = random.nextBoolean() ? 1 : -1;
        pos = dir > 0 ? 0 : COLS - width;
        wait = PACE[0];
    }

    /** One tick: the sliding row steps when its time comes. Returns whether it moved. */
    public boolean tick() {
        if (phase != Phase.MOVING) return false;
        boolean moved = false;
        if (--wait <= 0) {
            wait = PACE[row];
            // Bounce off the sides: the run's last lamp touches the edge, then it turns.
            if (pos + dir < 0 || pos + dir + width > COLS) dir = -dir;
            pos += dir;
            moved = true;
        }
        past[pastN++ % past.length] = pos;
        return moved;
    }

    /** Stops the sliding row where it is. */
    public Stop stop() {
        return stop(0);
    }

    /**
     * Stops the sliding row where it was {@code ticksAgo} ticks ago (no further back than this row's start): where the
     * player saw it when they pressed.
     */
    public Stop stop(int ticksAgo) {
        if (phase != Phase.MOVING) return null;
        int back = Math.min(Math.max(0, ticksAgo), Math.min(pastN, past.length) - 1);
        int at = back <= 0 ? pos : past[(pastN - 1 - back) % past.length];
        int kept = 0, fell = 0;
        for (int c = at; c < at + width; c++) {
            boolean held = row == 0 || lit[row - 1][c];
            if (held) {
                kept |= 1 << c;
                lit[row][c] = true;
            } else {
                fell |= 1 << c;
            }
        }
        int stopped = row;
        int left = Integer.bitCount(kept);
        if (left == 0) {
            phase = Phase.LOST;
            return new Stop(stopped, 0, fell, phase);
        }
        height = row + 1;
        if (row == ROWS - 1) {
            phase = Phase.WON;
            return new Stop(stopped, kept, fell, phase);
        }
        row++;
        width = Math.min(left, row >= ONE_FROM ? 1 : row >= TWO_FROM ? 2 : 3);
        // The next row starts from the side the last one was nearer, going the other way.
        int lo = Integer.numberOfTrailingZeros(kept);
        if (lo + left / 2.0 < COLS / 2.0) {
            pos = COLS - width;
            dir = -1;
        } else {
            pos = 0;
            dir = 1;
        }
        wait = PACE[row] + 4;
        pastN = 0;
        phase = minor > 0 && height == minor ? Phase.CHOICE : Phase.MOVING;
        return new Stop(stopped, kept, fell, phase);
    }

    /** At the minor prize, the player went on. */
    public void goOn() {
        if (phase == Phase.CHOICE) phase = Phase.MOVING;
    }

    /** At the minor prize, the player took it: the game is over. */
    public void take() {
        if (phase == Phase.CHOICE) phase = Phase.WON;
    }

    public Phase phase() {
        return phase;
    }

    /** Rows stacked so far. */
    public int height() {
        return height;
    }

    /** The row now sliding (or the last one, once over). */
    public int row() {
        return row;
    }

    public boolean lit(int row, int col) {
        return lit[row][col];
    }

    /** Whether a lamp is on just now: stacked, or part of the sliding row. */
    public boolean on(int r, int c) {
        if (lit[r][c]) return true;
        return phase == Phase.MOVING && r == row && c >= pos && c < pos + width;
    }

    public int minor() {
        return minor;
    }

    /** For tests: puts the sliding row at {@code pos}. */
    void at(int pos) {
        this.pos = pos;
    }
}
