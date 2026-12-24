package sh.aki.luckyarcade.core.screen;

/** The movement keys, Space (jump) and sneak a player holds down. */
public record Keys(boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean sneak) {
    public static final Keys NONE = new Keys(false, false, false, false, false, false);
}
