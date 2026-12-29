package sh.aki.luckyarcade.paper;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClawButtonTest {
    @Test
    void tapAndHeldPressHaveDifferentDeadlines() {
        var b = new ClawButton();
        b.start(20);
        assertFalse(b.moving(20));
        assertFalse(b.released(32));
        assertTrue(b.tapDue(33));
        b.press(34);
        assertFalse(b.down(34));
        b.press(38);
        assertTrue(b.moving(42));
        b.markMoved();
        assertFalse(b.moving(43));
        assertTrue(b.down(44));
        assertTrue(b.released(45));
        b.start(50);
        assertFalse(b.hasMoved());
        assertFalse(b.down(50));
    }
}
