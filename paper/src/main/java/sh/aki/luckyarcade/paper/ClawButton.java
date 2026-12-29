package sh.aki.luckyarcade.paper;

/** Tracks repeat packets separately from the claw animation and the round timer. */
final class ClawButton {
    /**
     * A held right-click repeats every 4 ticks, so each press lets the claw move for 4 ticks: let go, and it stops
     * where it was when the button came up, instead of running on until the presses are missed.
     */
    private static final int PER_PRESS = 4;
    /** Ticks without a press before a button counts as let go: a held right-click repeats every 4. */
    private static final int HOLD_GAP = 6;
    /**
     * Before the claw has moved, how long to wait for a second press before calling the first a tap: longer than
     * HOLD_GAP, so a slow network never makes a hold look like a tap.
     */
    private static final int TAP_WAIT = 12;

    private int held;
    private int holdStart;
    private boolean moved;

    void start(int now) {
        holdStart = held = now;
        moved = false;
    }

    void press(int now) {
        if (released(now)) holdStart = now;
        held = now;
    }

    boolean released(int now) {
        return now - held > (moved ? HOLD_GAP : TAP_WAIT);
    }

    boolean pastHoldGap(int now) {
        return now - held > HOLD_GAP;
    }

    boolean tapDue(int now) {
        return now - held == TAP_WAIT + 1;
    }

    boolean pressedSince(int tick) {
        return held != tick;
    }

    boolean down(int now) {
        return !pastHoldGap(now) && held > holdStart;
    }

    boolean moving(int now) {
        return held > holdStart && now - held <= PER_PRESS;
    }

    void markMoved() {
        moved = true;
    }

    boolean hasMoved() {
        return moved;
    }
}
