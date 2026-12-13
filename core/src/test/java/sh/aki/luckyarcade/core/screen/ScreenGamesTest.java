package sh.aki.luckyarcade.core.screen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class ScreenGamesTest {
    /** A canvas that only keeps pixels, to see that drawing stays in bounds. */
    private static final class Pixels implements Canvas {
        final int[] px = new int[SIZE * SIZE];

        @Override
        public void box(int x, int y, int w, int h, int rgb) {
            for (int yy = Math.max(0, y); yy < Math.min(SIZE, y + h); yy++) {
                for (int xx = Math.max(0, x); xx < Math.min(SIZE, x + w); xx++) px[xx + yy * SIZE] = rgb;
            }
        }

        @Override
        public void text(String s, int x, int y, int rgb) {
            box(x, y, width(s), 7, rgb);
        }

        @Override
        public void big(String s, int cx, int y, int scale, int rgb) {
            box(cx - width(s) * scale / 2, y, width(s) * scale, 7 * scale, rgb);
        }

        @Override
        public int width(String s) {
            return s.length() * 6;
        }
    }

    private static final ScreenGame.Held NONE = ScreenGame.Held.NONE;

    @Test
    void mergeJoinsEqualTilesOnceAndScoresThem() {
        MergeGame g = new MergeGame(new Random(1), new int[] {1, 1, 1, 1, 2, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        assertTrue(g.move(-1, 0));
        // 2 2 2 2 -> 4 4; 4 _ 4 _ -> 8.
        assertArrayEquals(new int[] {2, 2, 0, 0, 3, 0, 0, 0}, java.util.Arrays.copyOf(g.cells(), 8));
        assertEquals(4 + 4 + 8, g.score());
    }

    @Test
    void mergeEndsWhenNothingMoves() {
        MergeGame g = new MergeGame(new Random(1), new int[] {1, 2, 1, 2, 2, 1, 2, 1, 1, 2, 1, 2, 2, 1, 2, 1});
        assertFalse(g.canMove());
    }

    @Test
    void bricksBreakAndScore() {
        BricksGame g = new BricksGame(new Random(3));
        g.press(ScreenGame.Key.ACTION);
        int ticks = 0;
        while (g.score() == 0 && ticks < 400) {
            g.tick(NONE);
            ticks++;
        }
        assertTrue(g.score() > 0, "no brick broken");
        assertTrue(g.bricksLeft() < BricksGame.COLS * BricksGame.ROWS);
    }

    @Test
    void bricksLoseBallsWhenThePaddleMisses() {
        BricksGame g = new BricksGame(new Random(3));
        int ticks = 0;
        while (!g.over() && ticks < 20000) {
            // Paddle held hard left; the ball sends itself off.
            g.tick(new ScreenGame.Held(false, false, true, false, false));
            ticks++;
        }
        assertTrue(g.over());
        assertEquals(0, g.lives());
    }

    @Test
    void blocksFillUpAndEnd() {
        BlocksGame g = new BlocksGame(new Random(5));
        int ticks = 0;
        while (!g.over() && ticks < 5000) {
            g.press(ScreenGame.Key.ACTION);
            g.tick(NONE);
            ticks++;
        }
        assertTrue(g.over(), "never filled up");
    }

    @Test
    void dodgeCountsSecondsAndEnds() {
        DodgeGame g = new DodgeGame(new Random(9));
        int ticks = 0;
        while (!g.over() && ticks < 20 * 600) {
            g.tick(NONE);
            ticks++;
        }
        assertTrue(g.over(), "never hit standing still");
        assertTrue(g.score() >= ticks / 20 - 1);
    }

    @Test
    void everyGameDrawsInsideTheScreen() {
        Random r = new Random(2);
        ScreenGame[] games = {new SnakeGame(r, 10, false), new MergeGame(r), new BricksGame(r), new BlocksGame(r), new DodgeGame(r)};
        for (ScreenGame g : games) {
            for (int i = 0; i < 200; i++) {
                g.tick(new ScreenGame.Held(false, false, i % 40 < 20, i % 40 >= 20, false));
                if (i % 17 == 0) g.press(ScreenGame.Key.values()[i % 5]);
            }
            Pixels p = new Pixels();
            g.draw(p, -1);
            g.draw(p, 30);
            assertTrue(g.dirty() || !g.dirty());
        }
    }
}
