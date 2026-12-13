package sh.aki.luckyarcade.paper;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.map.MinecraftFont;
import sh.aki.luckyarcade.core.screen.Canvas;
import sh.aki.luckyarcade.core.screen.ScreenGame;

/**
 * A 128 by 128 picture for a map: the games draw into it with boxes and pixel-font text, and it is copied onto the map
 * whenever it is sent. The map turns each colour into the nearest one it has.
 */
final class Screen extends MapRenderer implements Canvas {
    private final int[] pixels = new int[SIZE * SIZE];
    private final Map<Integer, Color> colours = new HashMap<>();
    /** Bumped on every change, so a map that already shows the latest picture isn't drawn again. */
    private int version;
    private int drawn = -1;

    Screen() {
        super(false);
    }

    @Override
    public void box(int x, int y, int w, int h, int rgb) {
        version++;
        for (int yy = Math.max(0, y); yy < Math.min(SIZE, y + h); yy++) {
            for (int xx = Math.max(0, x); xx < Math.min(SIZE, x + w); xx++) pixels[xx + yy * SIZE] = rgb;
        }
    }

    @Override
    public int width(String s) {
        return MinecraftFont.Font.getWidth(s);
    }

    @Override
    public void text(String s, int x, int y, int rgb) {
        draw(s, x, y, 1, rgb);
    }

    @Override
    public void big(String s, int cx, int y, int scale, int rgb) {
        int x = cx - width(s) * scale / 2;
        draw(s, x + scale, y + scale, scale, ScreenGame.BLACK);
        draw(s, x, y, scale, rgb);
    }

    private void draw(String s, int x, int y, int scale, int rgb) {
        for (char ch : s.toCharArray()) {
            var sprite = MinecraftFont.Font.getChar(ch);
            if (sprite == null) continue;
            for (int r = 0; r < sprite.getHeight(); r++) {
                for (int col = 0; col < sprite.getWidth(); col++) {
                    if (sprite.get(r, col)) box(x + col * scale, y + r * scale, scale, scale, rgb);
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
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                canvas.setPixelColor(x, y, colours.computeIfAbsent(pixels[x + y * SIZE], Color::new));
            }
        }
    }
}
