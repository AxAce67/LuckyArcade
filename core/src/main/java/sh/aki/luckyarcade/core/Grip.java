package sh.aki.luckyarcade.core;

/**
 * The crane's claw: how well it holds a prize, and the chance of a prize per play for {@code /arcade odds}.
 *
 * <p>How well the claw sits on a prize is its {@link #quality}: 1 with the claw's middle over the prize's middle,
 * 0 at the edge of the prize. Closing, it holds the prize with {@link #hold}; lifting and carrying it, the prize slips
 * out with {@link #slip}. Both are worse off-centre and for heavy prizes ({@code heavy} 1 is a normal prize, 2 twice as
 * heavy).
 */
public final class Grip {
    private Grip() {}

    /** 1 with the claw right over the middle of the prize, down to 0 at {@code reach} from it. */
    public static double quality(double offset, double reach) {
        if (reach <= 0) return 0;
        return Math.max(0, 1 - Math.max(0, offset) / reach);
    }

    /** The chance the closing claw holds the prize: full strength right in the middle, half of it at the edge. */
    public static double hold(double quality, double strength, double heavy) {
        return clamp(clamp(strength) * (0.5 + 0.5 * clamp(quality)) / Math.max(0.1, heavy));
    }

    /** The chance a held prize slips out on the way: dropChance in the middle, two and a half times it at the edge. */
    public static double slip(double quality, double dropChance, double heavy) {
        return Math.min(0.95, clamp(dropChance) * Math.max(0.1, heavy) * (1 + 1.5 * (1 - clamp(quality))));
    }

    /** The chance of a prize reaching the chute when the claw comes down right on a normal prize. */
    public static double perfect(double strength, double dropChance) {
        return hold(1, strength, 1) * (1 - slip(1, dropChance, 1));
    }

    /**
     * The chance when the claw comes down anywhere on a normal prize, every spot alike (prizes that slip, or are
     * pushed, into the chute aside).
     */
    public static double near(double strength, double dropChance) {
        // Quality falls off linearly with the distance from the middle; over a disc, distance r has weight 2r.
        int n = 400;
        double sum = 0;
        for (int i = 0; i < n; i++) {
            double r = (i + 0.5) / n;
            double q = 1 - r;
            sum += 2 * r * hold(q, strength, 1) * (1 - slip(q, dropChance, 1)) / n;
        }
        return sum;
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
