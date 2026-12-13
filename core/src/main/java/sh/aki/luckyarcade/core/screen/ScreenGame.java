package sh.aki.luckyarcade.core.screen;

/**
 * A game on the video game cabinet's screen. The machine calls {@link #tick} twenty times a second with the keys held,
 * {@link #press} when a key goes down, and {@link #draw} when {@link #dirty} says the picture changed.
 */
public interface ScreenGame {
    enum Key { UP, DOWN, LEFT, RIGHT, ACTION }

    /** The keys held down this tick. */
    record Held(boolean up, boolean down, boolean left, boolean right, boolean action) {
        public static final Held NONE = new Held(false, false, false, false, false);
    }

    /** A key went down. */
    void press(Key k);

    /** One tick. Returns the points scored in it (for a sound), 0 most ticks. */
    int tick(Held held);

    /** Draws the game. {@code overFor}: ticks since it ended, or -1 while it goes on (for a closing flourish). */
    void draw(Canvas c, int overFor);

    /** Whether the picture changed since the last call (and so needs drawing and sending); resets it. */
    boolean dirty();

    boolean over();

    int score();

    // Colours the games share.
    int BG = 0x101222;
    int BG2 = 0x161A2E;
    int BAR = 0x281E50;
    int BLACK = 0x060608;
    int WHITE = 0xF5F5F5;
    int GREY = 0x8A8A96;
    int YELLOW = 0xFFD63C;
    int ORANGE = 0xFF8C28;
    int PINK = 0xFF50AA;
    int RED = 0xE62828;
    int GREEN = 0x50DC5A;
    int GREEN2 = 0x3CBE46;
    int LIME = 0x96FF78;
    int CYAN = 0x3CDCFF;
    int BLUE = 0x3C64F0;
    int PURPLE = 0xA050F0;
    int BROWN = 0x6E461E;

    /** The bar along the top: the score on the left, {@code right} (time, lives, best) on the right. */
    static void bar(Canvas c, int score, String right) {
        c.box(0, 0, Canvas.SIZE, 8, BAR);
        c.text("SCORE " + score, 2, 1, WHITE);
        if (right != null && !right.isEmpty()) c.text(right, 126 - c.width(right), 1, YELLOW);
    }

    /** The GAME OVER box over the middle, with the score. */
    static void gameOver(Canvas c, int score) {
        c.box(14, 44, 100, 40, BLACK);
        c.box(14, 44, 100, 1, PINK);
        c.box(14, 83, 100, 1, PINK);
        c.big("GAME OVER", 64, 50, 1, PINK);
        c.big("SCORE " + score, 64, 66, 1, YELLOW);
    }
}
