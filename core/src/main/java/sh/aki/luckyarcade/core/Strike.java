package sh.aki.luckyarcade.core;

/**
 * The hammer game's swing: a marker runs back and forth along a row of lamps; strike when it is in the lit zone. In
 * the zone is a full strike that rings the bell; off it, the further off the weaker.
 */
public final class Strike {
    private Strike() {}

    public static final int CELLS = 15;

    /** Where the marker is (0 to CELLS - 1, a cell's centre at each whole number) after {@code ticks} at {@code speed} cells a tick. */
    public static double marker(long ticks, double speed) {
        double span = CELLS - 1;
        double run = (ticks * speed) % (2 * span);
        return run <= span ? run : 2 * span - run;
    }

    /** How strong a strike is, 0.1 to 1: 1 inside the zone of {@code width} cells round {@code target}. */
    public static double power(double marker, double target, double width) {
        double off = Math.abs(marker - target) - width / 2;
        if (off <= 0) return 1;
        return Math.max(0.1, 0.92 - off / 7.5);
    }

    /** Points for a strike: up to 100, a tenth more (still short of the bell) for a critical hit. */
    public static int points(double power, boolean critical) {
        if (power >= 1) return 100;
        double p = critical ? Math.min(0.97, power * 1.12) : power;
        return (int) Math.round(p * 100);
    }
}
