package sh.aki.luckyarcade.core;

/** Tickets for a score. */
public final class Tickets {
    private Tickets() {}

    /** {@code perPoint} tickets for each point, rounded down; never negative. */
    public static long forScore(long score, double perPoint) {
        if (score <= 0 || perPoint <= 0) return 0;
        return (long) Math.floor(score * perPoint + 1e-9);
    }
}
