package sh.aki.luckyarcade.core.screen;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/**
 * Snake on a small grid: the snake moves one cell a step, turns when told (never straight back), grows when it eats,
 * and dies on a wall or on itself. A plain food is 1 point; a golden one, there for a short while now and then, is 3.
 * No server here: the machine steps it and draws it.
 */
public final class Snake {
    public enum Dir {
        UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

        public final int dx;
        public final int dy;

        Dir(int dx, int dy) {
            this.dx = dx;
            this.dy = dy;
        }

        boolean opposite(Dir o) {
            return dx == -o.dx && dy == -o.dy;
        }
    }

    public static final int GOLD_POINTS = 3;
    /** Steps a golden food stays before it goes. */
    public static final int GOLD_STEPS = 40;

    public final int width;
    public final int height;
    private final Random random;
    /** Cells of the body, head first, as x + y * width. */
    private final Deque<Integer> body = new ArrayDeque<>();
    private final boolean[] filled;
    /** Turns asked for and not yet made (two at most, so a quick double turn works). */
    private final Deque<Dir> turns = new ArrayDeque<>();
    private Dir dir = Dir.RIGHT;
    private int grow;
    private int food = -1;
    private int gold = -1;
    private int goldLeft;
    private boolean alive = true;
    private int score;
    private int eaten;

    public Snake(int width, int height, Random random) {
        this.width = width;
        this.height = height;
        this.random = random;
        this.filled = new boolean[width * height];
        int y = height / 2;
        for (int x = 3; x >= 1; x--) {
            int c = x + y * width;
            body.addLast(c);
            filled[c] = true;
        }
        placeFood();
    }

    /** Asks for a turn, made at the next free step; straight back, or the way it already goes, is ignored. */
    public void turn(Dir d) {
        Dir last = turns.isEmpty() ? dir : turns.peekLast();
        if (turns.size() >= 2 || d == last || d.opposite(last)) return;
        turns.addLast(d);
    }

    /** Moves one cell. Returns the points scored this step (0 most steps). */
    public int step() {
        if (!alive) return 0;
        if (!turns.isEmpty()) dir = turns.pollFirst();
        int head = body.peekFirst();
        int x = head % width + dir.dx;
        int y = head / width + dir.dy;
        if (x < 0 || y < 0 || x >= width || y >= height) {
            alive = false;
            return 0;
        }
        int next = x + y * width;
        // The tail moves out of the way this step unless the snake is growing.
        int tail = body.peekLast();
        if (filled[next] && !(next == tail && grow == 0)) {
            alive = false;
            return 0;
        }
        if (grow > 0) {
            grow--;
        } else {
            filled[body.pollLast()] = false;
        }
        body.addFirst(next);
        filled[next] = true;
        int points = 0;
        if (next == food) {
            points = 1;
            grow += 1;
            eaten++;
            placeFood();
            // Now and then a golden one appears for a while.
            if (gold < 0 && eaten % 5 == 0) placeGold();
        } else if (next == gold) {
            points = GOLD_POINTS;
            grow += 2;
            gold = -1;
        }
        if (gold >= 0 && --goldLeft <= 0) gold = -1;
        score += points;
        return points;
    }

    /** For the demo on the screen while nobody plays: heads for the food, keeping clear of walls and itself. */
    public void autoTurn() {
        int head = body.peekFirst();
        int hx = head % width, hy = head / width;
        int target = gold >= 0 ? gold : food;
        Dir best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Dir d : Dir.values()) {
            if (d.opposite(dir)) continue;
            int x = hx + d.dx, y = hy + d.dy;
            if (x < 0 || y < 0 || x >= width || y >= height) continue;
            int c = x + y * width;
            if (filled[c] && c != body.peekLast()) continue;
            int s = target < 0 ? 0 : Math.abs(target % width - x) + Math.abs(target / width - y);
            // A little room around the next cell counts too, so it doesn't walk into a pocket so easily.
            s -= freeAround(x, y);
            if (s < bestScore) {
                bestScore = s;
                best = d;
            }
        }
        if (best != null && best != dir) {
            turns.clear();
            turns.add(best);
        }
    }

    private int freeAround(int x, int y) {
        int n = 0;
        for (Dir d : Dir.values()) {
            int nx = x + d.dx, ny = y + d.dy;
            if (nx >= 0 && ny >= 0 && nx < width && ny < height && !filled[nx + ny * width]) n++;
        }
        return n;
    }

    private void placeFood() {
        food = freeCell();
    }

    private void placeGold() {
        gold = freeCell();
        if (gold == food) gold = -1;
        goldLeft = GOLD_STEPS;
    }

    private int freeCell() {
        int free = 0;
        for (int i = 0; i < filled.length; i++) if (!filled[i] && i != food && i != gold) free++;
        if (free == 0) return -1;
        int pick = random.nextInt(free);
        for (int i = 0; i < filled.length; i++) {
            if (filled[i] || i == food || i == gold) continue;
            if (pick-- == 0) return i;
        }
        return -1;
    }

    /** Cells a second at the start, the most, and how much quicker each cell of growth makes it. */
    public static final double START_SPEED = 4;
    public static final double TOP_SPEED = 8;
    public static final double SPEED_PER_CELL = 0.13;

    /** Cells a second: a little quicker for every cell the snake has grown, up to the top speed (at about 31 cells). */
    public double speed() {
        return Math.min(TOP_SPEED, START_SPEED + SPEED_PER_CELL * (body.size() - 3));
    }

    /** Ticks (a twentieth of a second) between steps; not a whole number, so the machine carries the rest over. */
    public double ticksPerStep() {
        return 20 / speed();
    }

    public boolean alive() {
        return alive;
    }

    public int score() {
        return score;
    }

    public int length() {
        return body.size();
    }

    public Dir dir() {
        return dir;
    }

    /** The body, head first, as x + y * width. */
    public Iterable<Integer> body() {
        return body;
    }

    public int head() {
        return body.peekFirst();
    }

    public int food() {
        return food;
    }

    /** The golden food, or -1. */
    public int gold() {
        return gold;
    }

    /** Steps left for the golden food. */
    public int goldLeft() {
        return goldLeft;
    }
}
