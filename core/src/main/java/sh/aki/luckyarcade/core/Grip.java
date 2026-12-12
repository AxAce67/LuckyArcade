package sh.aki.luckyarcade.core;

/**
 * The crane's claw: whether it closes on a prize, and the chance of a prize per play for {@code /arcade odds}.
 *
 * <p>A prize under the claw is caught with {@code strength × (1 − offset / radius)}: right under it, at full strength;
 * at the edge of the radius, never. Carried to the chute, it is dropped on the way with {@code dropChance}.
 */
public final class Grip {
    private Grip() {}

    /** The chance to close on a prize {@code offset} blocks from the middle of the claw. */
    public static double catchChance(double offset, double radius, double strength) {
        if (radius <= 0 || offset >= radius) return 0;
        return clamp(strength) * (1 - Math.max(0, offset) / radius);
    }

    /** The chance of a prize reaching the chute when the claw comes down right on it. */
    public static double perfect(double strength, double dropChance) {
        return clamp(strength) * (1 - clamp(dropChance));
    }

    /**
     * The chance when the claw comes down anywhere within {@code radius} of the prize, every spot alike: the mean of
     * {@code 1 − r / radius} over a disc is a third.
     */
    public static double near(double strength, double dropChance) {
        return perfect(strength, dropChance) / 3;
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
