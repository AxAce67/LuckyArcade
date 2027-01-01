package sh.aki.luckyarcade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import sh.aki.luckyarcade.core.screen.Snake;

class CoreTest {
    @Test
    void ticketsRoundDown() {
        assertEquals(42, Tickets.forScore(42, 1));
        assertEquals(21, Tickets.forScore(42, 0.5));
        assertEquals(3, Tickets.forScore(7, 0.5));
        assertEquals(3, Tickets.forScore(10, 0.3));
        assertEquals(0, Tickets.forScore(-5, 1));
        assertEquals(0, Tickets.forScore(5, 0));
    }

    @Test
    void gripIsBetterInTheMiddleAndForLightPrizes() {
        assertEquals(1, Grip.quality(0, 0.2), 1e-9);
        assertEquals(0.5, Grip.quality(0.1, 0.2), 1e-9);
        assertEquals(0, Grip.quality(0.3, 0.2));
        assertEquals(0.6, Grip.hold(1, 0.6, 1), 1e-9);
        assertEquals(0.3, Grip.hold(0, 0.6, 1), 1e-9);
        assertEquals(0.3, Grip.hold(1, 0.6, 2), 1e-9);
        assertEquals(1, Grip.hold(1, 5, 0.5), 1e-9);
        assertEquals(0.25, Grip.slip(1, 0.25, 1), 1e-9);
        assertEquals(0.625, Grip.slip(0, 0.25, 1), 1e-9);
        assertEquals(0.95, Grip.slip(0, 0.9, 3), 1e-9);
        assertEquals(0.45, Grip.perfect(0.6, 0.25), 1e-9);
        double near = Grip.near(0.6, 0.25);
        assertTrue(near > 0 && near < Grip.perfect(0.6, 0.25), "near " + near);
    }

    @Test
    void paceSpeedsUp() {
        assertEquals(16, Pace.gap(0));
        assertEquals(6, Pace.gap(1));
        assertEquals(30, Pace.up(0));
        assertEquals(13, Pace.up(1));
        assertTrue(Pace.gap(0.5) < Pace.gap(0.2));
        assertEquals(Pace.gap(1), Pace.gap(3));
    }

    @Test
    void aimHitsTheNearFace() {
        double[] eye = {0, 0, 0};
        assertEquals(4.5, Aim.hit(eye, new double[] {0, 0, 1}, new double[] {0, 0, 5}, new double[] {0.5, 0.5, 0.5}), 1e-9);
        assertEquals(-1, Aim.hit(eye, new double[] {0, 0, -1}, new double[] {0, 0, 5}, new double[] {0.5, 0.5, 0.5}));
        assertEquals(-1, Aim.hit(eye, new double[] {0, 0, 1}, new double[] {2, 0, 5}, new double[] {0.5, 0.5, 0.5}));
        // Slanted: x moves 0.3 for every block forward.
        assertTrue(Aim.hit(eye, new double[] {0.3, 0, 1}, new double[] {1.5, 0, 5}, new double[] {0.3, 0.3, 0.1}) > 0);
        assertEquals(0, Aim.hit(eye, new double[] {1, 0, 0}, new double[] {0, 0, 0}, new double[] {1, 1, 1}), 1e-9);
    }

    @Test
    void scoresRankHighestFirst() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        List<Scores.Best> top = Scores.top(List.of(new Scores.Best(a, "amy", 10), new Scores.Best(b, "Bob", 30),
                new Scores.Best(c, "cat", 10), new Scores.Best(UUID.randomUUID(), "zero", 0)), 10);
        assertEquals(List.of("Bob", "amy", "cat"), top.stream().map(Scores.Best::name).toList());
        assertEquals(1, Scores.top(top, 1).size());
        assertEquals("2026-W50", Scores.week(LocalDate.of(2026, 12, 12)));
    }

    @Test
    void snakeMovesTurnsEatsAndDies() {
        Snake s = new Snake(8, 6, new java.util.Random(1));
        int head = s.head();
        s.step();
        assertEquals(head + 1, s.head());
        // Straight back is ignored; a turn is made on the next step.
        s.turn(Snake.Dir.LEFT);
        s.step();
        assertEquals(head + 2, s.head());
        s.turn(Snake.Dir.UP);
        s.step();
        assertEquals(head + 2 - 8, s.head());
        assertEquals(3, s.length());
        // Into the top wall.
        for (int i = 0; i < 10 && s.alive(); i++) s.step();
        assertTrue(!s.alive());
    }

    @Test
    void snakeDemoKeepsGoingAWhile() {
        Snake s = new Snake(16, 15, new java.util.Random(7));
        int steps = 0;
        while (s.alive() && steps < 300) {
            s.autoTurn();
            s.step();
            steps++;
        }
        assertTrue(steps > 50, "demo died after " + steps);
        assertTrue(s.score() > 0);
    }

    @org.junit.jupiter.api.Test
    void readsLegacyWeekDigits() {
        org.junit.jupiter.api.Assertions.assertEquals("2026-W53", Scores.normalizedWeek("2026-W٥٣"));
    }
}
