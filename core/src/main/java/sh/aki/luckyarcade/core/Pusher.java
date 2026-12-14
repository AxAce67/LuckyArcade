package sh.aki.luckyarcade.core;

import java.util.Random;

/**
 * The medal pusher's table, in cells: lanes across, rows from the pusher (row 0) to the front edge. A cell holds up to
 * {@link #CAP} medals. Each stroke the pusher shoves what lies in row 0 forward; a cell over its room pushes the extra
 * on, sometimes a lane aside; what goes over the front edge falls: into the win tray in the middle lanes, into the
 * gutters at the two side lanes. A full table so drops about one medal for each one put in.
 */
public final class Pusher {
    public static final int LANES = 6, ROWS = 5, CAP = 4;

    /** One stroke: medals won (fallen in the middle lanes, by lane) and lost to the gutters. */
    public record Push(int[] wonByLane, int lost) {
        public int won() {
            int n = 0;
            for (int w : wonByLane) n += w;
            return n;
        }
    }

    private final int[][] coins = new int[ROWS][LANES];
    private final Random random;

    /** A table filled nearly to the brim, as one that has been played. */
    public Pusher(Random random) {
        this.random = random;
        for (int r = 1; r < ROWS; r++) for (int l = 0; l < LANES; l++) coins[r][l] = CAP - random.nextInt(2);
        for (int l = 0; l < LANES; l++) coins[0][l] = random.nextInt(2);
    }

    /** A medal lands in row 0 of {@code lane}. */
    public void drop(int lane) {
        coins[0][Math.max(0, Math.min(LANES - 1, lane))]++;
    }

    /**
     * The pusher comes forward: row 0 moves on to row 1, and the overflow runs forward. With {@code shake} (someone is
     * playing), now and then a medal at the very edge tips over too.
     */
    public Push push(boolean shake) {
        int[] won = new int[LANES];
        int lost = 0;
        for (int l = 0; l < LANES; l++) {
            coins[1][l] += coins[0][l];
            coins[0][l] = 0;
        }
        for (int r = 1; r < ROWS; r++) {
            for (int l = 0; l < LANES; l++) {
                while (coins[r][l] > CAP) {
                    coins[r][l]--;
                    double v = random.nextDouble();
                    int to = v < 0.15 ? l - 1 : v < 0.3 ? l + 1 : l;
                    if (r == ROWS - 1) {
                        // Over the front edge (or off a side).
                        if (to < 0 || to >= LANES || to == 0 || to == LANES - 1) lost++;
                        else won[to]++;
                    } else if (to < 0 || to >= LANES) {
                        lost++;
                    } else {
                        coins[r + 1][to]++;
                    }
                }
            }
        }
        // Now and then a medal at the very edge tips over with the shake.
        if (shake && random.nextDouble() < 0.06) {
            int l = 1 + random.nextInt(LANES - 2);
            if (coins[ROWS - 1][l] > 0) {
                coins[ROWS - 1][l]--;
                won[l]++;
            }
        }
        return new Push(won, lost);
    }

    /** The table as text, row by row ("4,3,4,4,3,4;..."), to keep it between restarts. */
    public String save() {
        StringBuilder b = new StringBuilder();
        for (int r = 0; r < ROWS; r++) {
            if (r > 0) b.append(';');
            for (int l = 0; l < LANES; l++) {
                if (l > 0) b.append(',');
                b.append(coins[r][l]);
            }
        }
        return b.toString();
    }

    /** A table saved with {@link #save()}; a fresh one if the text is not one. */
    public static Pusher load(String saved, Random random) {
        Pusher p = new Pusher(random);
        if (saved == null) return p;
        String[] rows = saved.trim().split(";");
        if (rows.length != ROWS) return p;
        int[][] c = new int[ROWS][LANES];
        try {
            for (int r = 0; r < ROWS; r++) {
                String[] cells = rows[r].split(",");
                if (cells.length != LANES) return p;
                for (int l = 0; l < LANES; l++) c[r][l] = Math.max(0, Math.min(CAP + 2, Integer.parseInt(cells[l].trim())));
            }
        } catch (NumberFormatException e) {
            return p;
        }
        for (int r = 0; r < ROWS; r++) System.arraycopy(c[r], 0, p.coins[r], 0, LANES);
        return p;
    }

    public int coins(int row, int lane) {
        return coins[row][lane];
    }

    public int total() {
        int n = 0;
        for (int[] row : coins) for (int c : row) n += c;
        return n;
    }
}
