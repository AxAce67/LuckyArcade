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
    void stackerStopsWhereThePlayerSawIt() {
        Stacker s = new Stacker(new Random(1), 0);
        // Run the row a while, noting where it was each tick.
        int[] seen = new int[40];
        for (int t = 0; t < seen.length; t++) {
            s.tick();
            for (int c = 0; c < Stacker.COLS; c++) {
                if (s.on(0, c)) {
                    seen[t] = c;
                    break;
                }
            }
        }
        // Stopped 3 ticks late: judged where it was 3 ticks before.
        int was = seen[seen.length - 1 - 3];
        assertEquals(0b111 << was, s.stop(3).kept());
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
    void medalTableKeepsEveryMedalAndPaysBackLessThanPutIn() {
        MedalTable t = new MedalTable(new Random(3));
        int before = t.medals().size(), dropped = 0, won = 0, lost = 0;
        Random r = new Random(4);
        for (int stroke = 0; stroke < 300; stroke++) {
            for (int k = 1; k <= 2 * MedalTable.HALF_STROKE; k++) {
                if (k % 3 == 0) {
                    t.drop(r.nextDouble(-0.5, 0.5), -0.66);
                    dropped++;
                }
                for (MedalTable.Fall f : t.step(MedalTable.plateAt(k), true)) {
                    if (f.won()) won++;
                    else lost++;
                }
                for (MedalTable.Medal m : t.medals()) {
                    assertTrue(m.z() <= MedalTable.EDGE && Math.abs(m.x()) <= MedalTable.HALF);
                    if (!m.onPlate()) assertTrue(m.z() >= t.front());
                }
            }
        }
        assertEquals(before + dropped, t.medals().size() + won + lost);
        double back = won / (double) dropped;
        assertTrue(back > 0.6 && back < 0.95, "won back " + back);
        assertTrue(won > lost);
    }

    @Test
    void hockeyPuckBouncesAndScores() {
        Hockey h = new Hockey();
        // Into the side rail: comes back the other way, still on the table.
        h.puck(0.4, 0.5, 0.2, 0);
        for (int i = 0; i < 3; i++) h.step();
        assertTrue(h.puckX() < Hockey.HALF_W);
        // Straight at the -z goal through its mouth: side 1 lets one in.
        h = new Hockey();
        for (int i = 0; i < 5; i++) {
            h.aim(1, 0.4, -0.5);
            h.step();
        }
        h.puck(0, -0.6, 0, -0.2);
        Hockey.Event e = Hockey.Event.NONE;
        for (int i = 0; i < 20 && e != Hockey.Event.GOAL_1; i++) {
            h.aim(1, 0.4, -0.5);
            e = h.step();
        }
        assertEquals(Hockey.Event.GOAL_1, e);
        // Off the end rail beside the goal: a bounce, not a goal.
        h = new Hockey();
        h.puck(0.4, 0.8, 0, 0.2);
        for (int i = 0; i < 5; i++) assertTrue(h.step() != Hockey.Event.GOAL_0);
        assertTrue(h.puckZ() < Hockey.HALF_L);
    }

    @Test
    void hockeyMalletHitsThePuckAndStaysInItsHalf() {
        Hockey h = new Hockey();
        h.puck(0, 0.4, 0, 0);
        boolean hit = false;
        for (int i = 0; i < 10; i++) {
            h.aim(0, 0, 0.2);
            if (h.step() == Hockey.Event.HIT) hit = true;
        }
        assertTrue(hit);
        assertTrue(h.puckZ() < 0.4);
        h.aim(0, 0, -1);
        h.step();
        assertTrue(h.malletZ(0) > 0);
    }

    @Test
    void hockeyComputerPlaysWithoutLeavingItsHalf() {
        Hockey h = new Hockey();
        h.serve(1);
        for (int i = 0; i < 400; i++) {
            h.computer(1, 0.08);
            h.computer(0, 0.08);
            h.step();
            assertTrue(h.malletZ(1) < 0 && h.malletZ(0) > 0);
            assertTrue(Math.abs(h.puckX()) <= Hockey.HALF_W);
        }
    }

    @Test
    void medalTableIsKeptAsText() {
        MedalTable a = new MedalTable(new Random(3));
        a.drop(0.1, -0.66);
        MedalTable b = MedalTable.load(a.save(), new Random(4));
        assertEquals(a.medals().size(), b.medals().size());
        assertEquals(a.save(), b.save());
        // Something else: a fresh table.
        assertTrue(MedalTable.load("nonsense", new Random(1)).medals().size() > 50);
    }

    @Test
    void slotShowsWhatItPays() {
        Random r = new Random(5);
        int jackpots = 0, triples = 0, n = 20000;
        for (int k = 0; k < n; k++) {
            Slot.Spin s = Slot.spin(r);
            int[] v = s.reels();
            boolean same = v[0] == v[1] && v[1] == v[2];
            switch (s.win()) {
                case JACKPOT -> {
                    jackpots++;
                    assertTrue(same && v[0] == Slot.SEVEN);
                }
                case TRIPLE -> {
                    triples++;
                    assertTrue(same && v[0] != Slot.SEVEN);
                }
                case NONE -> assertFalse(same);
            }
        }
        assertEquals(Slot.JACKPOT / 1000.0, jackpots / (double) n, 0.006);
        assertEquals(Slot.TRIPLE / 1000.0, triples / (double) n, 0.015);
    }
}
