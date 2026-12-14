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
}
