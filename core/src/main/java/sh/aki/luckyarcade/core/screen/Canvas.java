package sh.aki.luckyarcade.core.screen;

/**
 * A 128 by 128 picture a screen game draws itself into: filled boxes and pixel-font text. Colours are 0xRRGGBB. The
 * machine's map screen is one; tests can use a plain array.
 */
public interface Canvas {
    int SIZE = 128;

    void box(int x, int y, int w, int h, int rgb);

    /** Text with its top left at (x, y), in the small pixel font (letters about 6 pixels wide, 7 high). */
    void text(String s, int x, int y, int rgb);

    /** Text {@code scale} times as big, centred on {@code cx}, with a dark shadow. */
    void big(String s, int cx, int y, int scale, int rgb);

    /** Width of {@code s} at size 1. */
    int width(String s);

    default void clear(int rgb) {
        box(0, 0, SIZE, SIZE, rgb);
    }
}
