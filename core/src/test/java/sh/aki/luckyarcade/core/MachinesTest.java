package sh.aki.luckyarcade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class MachinesTest {
    @Test
    void stackerSlidesAndBounces() {
        Stacker s = new Stacker(new Random(1), 11);
        int moves = 0;
        for (int i = 0; i < 400; i++) if (s.tick()) moves++;
        assertTrue(moves > 50);
        // Always 3 lamps on in the first row, inside the sides.
        int on = 0;
        for (int c = 0; c < Stacker.COLS; c++) if (s.on(0, c)) on++;
        assertEquals(3, on);
    }

    @Test
    void stackerCutsOverhangAndLoses() {
        Stacker s = new Stacker(new Random(1), 0);
        s.at(0);
        assertEquals(0b111, s.stop().kept());
        s.at(2);
        Stacker.Stop st = s.stop();
        assertEquals(0b100, st.kept());
        assertEquals(0b11000, st.fell());
        assertEquals(2, s.height());
        s.at(5);
        assertEquals(Stacker.Phase.LOST, s.stop().next());
        assertEquals(2, s.height());
    }

    @Test
    void stackerNarrowsAndOffersTheMinorPrize() {
        Stacker s = new Stacker(new Random(1), 11);
        for (int r = 0; r < 11; r++) {
            s.at(3);
            Stacker.Stop st = s.stop();
            int width = Integer.bitCount(st.kept());
            assertEquals(r >= Stacker.ONE_FROM ? 1 : r >= Stacker.TWO_FROM ? 2 : 3, width);
        }
        assertEquals(Stacker.Phase.CHOICE, s.phase());
        assertFalse(s.tick());
        s.goOn();
        for (int r = 11; r < Stacker.ROWS; r++) {
            s.at(3);
            s.stop();
        }
        assertEquals(Stacker.Phase.WON, s.phase());
        assertEquals(Stacker.ROWS, s.height());
    }

    @Test
    void powerMeterRunsUpAndDown() {
        assertEquals(0, Power.level(0, 20), 1e-9);
        assertEquals(1, Power.level(10, 20), 1e-9);
        assertEquals(0.5, Power.level(15, 20), 1e-9);
        assertEquals(0, Power.level(20, 20), 1e-9);
    }

    @Test
    void powerIsBestAtTheTopAndWithBoosts() {
        assertEquals(800, Power.score(1, false, false, 0));
        assertEquals(60, Power.score(0, false, false, 0));
        assertTrue(Power.score(0.9, false, false, 0) > Power.score(0.6, false, false, 0) + 150);
        assertEquals(Power.MAX, Power.score(1, true, true, 1));
        assertTrue(Power.score(0.8, true, false, 0) > Power.score(0.8, false, true, 0));
    }

    @Test
    void strikeMarkerBouncesAndTheZoneRingsTheBell() {
        assertEquals(0, Strike.marker(0, 1), 1e-9);
        assertEquals(Strike.CELLS - 1, Strike.marker(Strike.CELLS - 1, 1), 1e-9);
        assertEquals(Strike.CELLS - 3, Strike.marker(Strike.CELLS + 1, 1), 1e-9);
        assertEquals(1, Strike.power(7.4, 7, 1), 1e-9);
        assertTrue(Strike.power(9, 7, 1) < 0.92);
        assertEquals(0.1, Strike.power(0, 14, 1), 1e-9);
        assertEquals(100, Strike.points(1, false));
        assertTrue(Strike.points(0.95, true) < 100);
        assertTrue(Strike.points(0.7, true) > Strike.points(0.7, false));
    }

    @Test
    void pusherKeepsEveryMedalAndPaysAboutOneForOne() {
        Pusher t = new Pusher(new Random(3));
        int before = t.total(), dropped = 0, won = 0, lost = 0;
        Random r = new Random(4);
        for (int i = 0; i < 2000; i++) {
            t.drop(r.nextInt(Pusher.LANES));
            dropped++;
            Pusher.Push p = t.push(true);
            won += p.won();
            lost += p.lost();
            for (int row = 1; row < Pusher.ROWS; row++) {
                for (int l = 0; l < Pusher.LANES; l++) assertTrue(t.coins(row, l) <= Pusher.CAP);
            }
        }
        assertEquals(before + dropped, t.total() + won + lost);
        double back = won / (double) dropped;
        assertTrue(back > 0.5 && back < 0.85, "won back " + back);
    }
}
