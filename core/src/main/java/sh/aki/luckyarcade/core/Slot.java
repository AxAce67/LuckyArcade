package sh.aki.luckyarcade.core;

import java.util.Random;

/**
 * The medal pusher's slot: three reels, spun when a medal drops into the pocket. The outcome is drawn first, then the
 * reels are set to show it. Three of a kind pays a shower of medals; three sevens is the jackpot.
 */
public final class Slot {
    /** The symbols on a reel; {@link #SEVEN} is the jackpot's. */
    public static final int SYMBOLS = 5, SEVEN = 0;
    /** The chances out of 1000: the jackpot, and three of the same other symbol. */
    public static final int JACKPOT = 25, TRIPLE = 150;
    /** A near miss (the first two the same, the last not) this often out of 1000 when nothing is won: the tension. */
    static final int REACH = 300;

    public enum Win { NONE, TRIPLE, JACKPOT }

    /** One spin: the three symbols shown, and what it pays. */
    public record Spin(int[] reels, Win win) {}

    private Slot() {}

    public static Spin spin(Random random) {
        int roll = random.nextInt(1000);
        if (roll < JACKPOT) return new Spin(new int[] {SEVEN, SEVEN, SEVEN}, Win.JACKPOT);
        if (roll < JACKPOT + TRIPLE) {
            int s = 1 + random.nextInt(SYMBOLS - 1);
            return new Spin(new int[] {s, s, s}, Win.TRIPLE);
        }
        int a = random.nextInt(SYMBOLS);
        int b = random.nextInt(1000) < REACH ? a : random.nextInt(SYMBOLS);
        int c = random.nextInt(SYMBOLS);
        // Never three the same by chance here: that would be a win.
        if (a == b) {
            while (c == a) c = random.nextInt(SYMBOLS);
        }
        return new Spin(new int[] {a, b, c}, Win.NONE);
    }
}
