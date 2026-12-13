package sh.aki.luckyarcade.core.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Dodge: hold A or D to move the little ship along the bottom; rocks fall, more and faster as time goes. A point for
 * every second alive, 5 for each star caught. Over at the first rock that hits.
 */
public final class DodgeGame implements ScreenGame {
    private static final int TOP = 8;
    private static final int SHIP_Y = 114;
    private static final int SHIP_W = 9;
    private static final int SHIP_H = 7;
    private static final double SHIP_SPEED = 2.6;
    public static final int STAR_POINTS = 5;

    private static final class Thing {
        double x;
        double y;
        final int size;
        final double speed;
        final boolean star;

        Thing(double x, int size, double speed, boolean star) {
            this.x = x;
            this.y = TOP - size;
            this.size = size;
            this.speed = speed;
            this.star = star;
        }
    }

    private final Random random;
    private final List<Thing> things = new ArrayList<>();
    private double ship = 64 - SHIP_W / 2.0;
    private int t;
    private int score;
    private boolean over;
    private boolean dirty = true;
    private int popTicks;

    public DodgeGame(Random random) {
        this.random = random;
    }

    @Override
    public void press(Key k) {}

    /** Seconds played, for the pace. */
    private double seconds() {
        return t / 20.0;
    }

    @Override
    public int tick(Held h) {
        if (over) return 0;
        t++;
        if (h.left()) ship -= SHIP_SPEED;
        if (h.right()) ship += SHIP_SPEED;
        ship = Math.max(1, Math.min(127 - SHIP_W, ship));
        int points = 0;
        if (t % 20 == 0) points++;
        // New rocks: more often and faster with time; now and then a star.
        double every = Math.max(3, 14 - seconds() / 5);
        if (random.nextDouble() < 1 / every) {
            int size = 4 + random.nextInt(6);
            double speed = 1.0 + seconds() / 25 + random.nextDouble() * (0.8 + seconds() / 40);
            things.add(new Thing(1 + random.nextInt(127 - size), size, Math.min(5, speed), false));
        }
        if (random.nextInt(90) == 0) things.add(new Thing(1 + random.nextInt(120), 5, 1.2, true));
        for (var it = things.iterator(); it.hasNext(); ) {
            Thing th = it.next();
            th.y += th.speed;
            if (th.y > 128) {
                it.remove();
                continue;
            }
            // A slightly smaller box than drawn, so a graze isn't a hit.
            boolean hit = th.x + th.size - 1 > ship + 1 && th.x + 1 < ship + SHIP_W - 1 && th.y + th.size - 1 > SHIP_Y + 1
                    && th.y + 1 < SHIP_Y + SHIP_H;
            if (!hit) continue;
            if (th.star) {
                points += STAR_POINTS;
                popTicks = 10;
                it.remove();
            } else {
                over = true;
            }
        }
        if (popTicks > 0) popTicks--;
        score += points;
        dirty = true;
        return points;
    }

    @Override
    public void draw(Canvas c, int overFor) {
        c.clear(0x070814);
        ScreenGame.bar(c, score, (int) seconds() + "s");
        // A few fixed far stars sliding down slowly behind.
        for (int i = 0; i < 24; i++) {
            int x = (i * 53) % 128;
            int y = TOP + (i * 37 + t / 3) % 120;
            c.box(x, y, 1, 1, i % 3 == 0 ? GREY : 0x40404C);
        }
        for (Thing th : things) {
            int x = (int) Math.round(th.x), y = (int) Math.round(th.y);
            if (th.star) {
                c.box(x + 2, y, 1, 5, YELLOW);
                c.box(x, y + 2, 5, 1, YELLOW);
                c.box(x + 1, y + 1, 3, 3, YELLOW);
            } else {
                c.box(x + 1, y, th.size - 2, th.size, 0x8C6E5A);
                c.box(x, y + 1, th.size, th.size - 2, 0x8C6E5A);
                c.box(x + 1, y + 1, Math.max(1, th.size / 3), Math.max(1, th.size / 3), 0xB4967E);
            }
        }
        int sx = (int) Math.round(ship);
        boolean show = overFor < 0 || (overFor / 3) % 2 == 0 || overFor >= 18;
        if (show) {
            c.box(sx + 4, SHIP_Y, 1, 2, WHITE);
            c.box(sx + 3, SHIP_Y + 2, 3, 2, CYAN);
            c.box(sx, SHIP_Y + 4, SHIP_W, 3, CYAN);
            c.box(sx + 4, SHIP_Y + 2, 1, 2, WHITE);
            if (overFor < 0 && (t / 2) % 2 == 0) c.box(sx + 3, SHIP_Y + 7, 3, 1, ORANGE);
        }
        if (popTicks > 0) c.big("+" + STAR_POINTS, sx + 4, SHIP_Y - 12, 1, YELLOW);
        if (overFor >= 18) ScreenGame.gameOver(c, score);
    }

    @Override
    public boolean dirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public boolean over() {
        return over;
    }

    @Override
    public int score() {
        return score;
    }
}
