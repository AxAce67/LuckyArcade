package sh.aki.luckyarcade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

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
    void gripFadesToTheEdge() {
        assertEquals(0.6, Grip.catchChance(0, 0.4, 0.6), 1e-9);
        assertEquals(0.3, Grip.catchChance(0.2, 0.4, 0.6), 1e-9);
        assertEquals(0, Grip.catchChance(0.4, 0.4, 0.6));
        assertEquals(0, Grip.catchChance(1, 0.4, 0.6));
        assertEquals(1, Grip.catchChance(0, 0.4, 5), 1e-9);
        assertEquals(0.45, Grip.perfect(0.6, 0.25), 1e-9);
        assertEquals(0.15, Grip.near(0.6, 0.25), 1e-9);
    }

    @Test
    void nearIsTheMeanOverTheDisc() {
        // Points spread evenly over the disc: the mean catch chance is a third of full strength.
        double sum = 0;
        int n = 0;
        for (double x = -1; x <= 1; x += 0.002) {
            for (double y = -1; y <= 1; y += 0.002) {
                double r = Math.hypot(x, y);
                if (r >= 1) continue;
                sum += Grip.catchChance(r, 1, 1);
                n++;
            }
        }
        assertEquals(1.0 / 3, sum / n, 1e-3);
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
}
