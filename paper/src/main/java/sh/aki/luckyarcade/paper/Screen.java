package sh.aki.luckyarcade.paper;

import java.awt.Color;
import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.map.MinecraftFont;

/**
 * A 128 by 128 picture for a map: drawn into with boxes and pixel-font text, then copied onto the map whenever it is
 * sent. The map turns each colour into the nearest one it has.
 */
final class Screen extends MapRenderer {
    static final Color BG = new Color(16, 18, 34);
    static final Color BG2 = new Color(22, 26, 46);
    static final Color BAR = new Color(40, 30, 80);
    static final Color BLACK = new Color(6, 6, 8);
    static final Color WHITE = new Color(245, 245, 245);
    static final Color YELLOW = new Color(255, 214, 60);
    static final Color PINK = new Color(255, 80, 170);
    static final Color RED = new Color(230, 40, 40);
    static final Color GREEN = new Color(80, 220, 90);
    static final Color GREEN2 = new Color(60, 190, 70);
    static final Color HEAD = new Color(150, 255, 120);
    static final Color CYAN = new Color(60, 220, 255);
    static final Color BROWN = new Color(110, 70, 30);

    private final Color[] pixels = new Color[128 * 128];
    /** Bumped on every change, so a map that already shows the latest picture isn't drawn again. */
    private int version;
    private int drawn = -1;

    Screen() {
        super(false);
    }

    void clear(Color c) {
        version++;
        java.util.Arrays.fill(pixels, c);
    }

    void box(int x, int y, int w, int h, Color c) {
        version++;
        for (int yy = Math.max(0, y); yy < Math.min(128, y + h); yy++) {
            for (int xx = Math.max(0, x); xx < Math.min(128, x + w); xx++) pixels[xx + yy * 128] = c;
        }
    }

    /** Width of {@code s} in the pixel font at size 1. */
    int width(String s) {
        return MinecraftFont.Font.getWidth(s);
    }

    /** Text with its top left at (x, y). */
    void text(String s, int x, int y, Color c) {
        draw(s, x, y, 1, c);
    }

    /** Text {@code scale} times as big, centred on {@code cx}, with a dark shadow. */
    void big(String s, int cx, int y, int scale, Color c) {
        int x = cx - width(s) * scale / 2;
        draw(s, x + scale, y + scale, scale, BLACK);
        draw(s, x, y, scale, c);
    }

    private void draw(String s, int x, int y, int scale, Color c) {
        for (char ch : s.toCharArray()) {
            var sprite = MinecraftFont.Font.getChar(ch);
            if (sprite == null) continue;
            for (int r = 0; r < sprite.getHeight(); r++) {
                for (int col = 0; col < sprite.getWidth(); col++) {
                    if (sprite.get(r, col)) box(x + col * scale, y + r * scale, scale, scale, c);
                }
            }
            x += (sprite.getWidth() + 1) * scale;
        }
    }

    @Override
    public void render(MapView map, MapCanvas canvas, Player player) {
        // One canvas for everyone (not per player): draw into it only when the picture changed.
        if (drawn == version) return;
        drawn = version;
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                Color c = pixels[x + y * 128];
                if (c != null) canvas.setPixelColor(x, y, c);
            }
        }
    }
}
