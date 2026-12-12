package sh.aki.luckyarcade.core;

/**
 * How fast whack-a-mole goes: as the round goes on, moles come more often and stay up for less time.
 * Times are in ticks, {@code progress} from 0 (start) to 1 (end).
 */
public final class Pace {
    private Pace() {}

    /** Ticks between one mole coming up and the next: 16 at the start, 6 at the end. */
    public static int gap(double progress) {
        return (int) Math.round(lerp(16, 6, progress));
    }

    /** Ticks a mole stays up: 30 at the start, 13 at the end. */
    public static int up(double progress) {
        return (int) Math.round(lerp(30, 13, progress));
    }

    private static double lerp(double from, double to, double t) {
        t = Math.max(0, Math.min(1, t));
        return from + (to - from) * t;
    }
}
