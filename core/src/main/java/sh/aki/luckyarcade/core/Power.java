package sh.aki.luckyarcade.core;

/**
 * The power meter of the punching and hammer games: a level that runs up and down all the time; a hit when it is near
 * the top is strong. Minecraft's own boosts count too: a hit while falling (a jump's critical hit) and while sprinting.
 */
public final class Power {
    private Power() {}

    /** The most a hit scores. */
    public static final int MAX = 999;

    /** The meter's level, 0 to 1, {@code tick} ticks in, running up and back down every {@code period} ticks. */
    public static double level(long tick, int period) {
        double t = Math.floorMod(tick, period) / (double) period;
        return t < 0.5 ? t * 2 : 2 - t * 2;
    }

    /**
     * The score of a hit at {@code level}: steeply better near the top (the meter is fast, so the top is hard), up to
     * 800; a third more for a critical hit, a tenth for sprinting; {@code luck} (-1 to 1) adds or takes up to 3%.
     */
    public static int score(double level, boolean critical, boolean sprinting, double luck) {
        double base = 60 + 740 * Math.pow(Math.max(0, Math.min(1, level)), 2.2);
        if (critical) base *= 1.3;
        if (sprinting) base *= 1.1;
        base *= 1 + 0.03 * Math.max(-1, Math.min(1, luck));
        return (int) Math.max(1, Math.min(MAX, Math.round(base)));
    }
}
