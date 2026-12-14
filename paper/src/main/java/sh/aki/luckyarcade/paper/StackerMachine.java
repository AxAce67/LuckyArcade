package sh.aki.luckyarcade.paper;

import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckyarcade.core.Stacker;

/**
 * The stacking game: a tall cabinet with a board of lamps. A row of lamps slides left and right; press STOP to set it
 * on the row below. What overhangs falls away. At the minor-prize row, TAKE ends with that prize, STOP goes on for the
 * top. The lamps are block displays everyone sees, lit by turning their light up.
 */
final class StackerMachine extends Machine {
    static final String GAME = "stacker";
    static final float HALF = 0.62f, BACK = -0.45f, FRONT = 0.35f;
    static final float SHELF = 1.02f, SHELF_Z = 0.72f;
    static final float CELL = 0.11f, LAMP = 0.094f, GRID_Y = 1.13f;
    static final float STOP_X = 0, TAKE_X = 0.38f, BUTTON_Z = 0.52f;
    private static final Display.Brightness ON = new Display.Brightness(15, 15);
    private static final Display.Brightness OFF = new Display.Brightness(1, 0);

    private enum State { IDLE, PLAYING, OVER }

    private final BlockDisplay[][] lamps = new BlockDisplay[Stacker.ROWS][Stacker.COLS];
    private final boolean[][] shown = new boolean[Stacker.ROWS][Stacker.COLS];
    private TextDisplay sign;
    private ItemDisplay stopButton, takeButton;
    private State state = State.IDLE;
    private Stacker game;
    private UUID player;
    private String playerName;
    /** Lamps blinking as they fall away: until this tick, then dark. */
    private int fallMask, fallRow = -1, fallUntil;
    private int lastPress, idleTick;
    /** When the minor-prize choice came up: clicks just after (still stopping rows) don't count as a choice. */
    private int choiceSince;
    private static final int CHOICE_GUARD = 12;
    private BukkitTask task;

    StackerMachine(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return GAME;
    }

    @Override
    boolean spawned() {
        return sign != null && sign.isValid();
    }

    @Override
    protected java.util.List<Solid> solids() {
        return java.util.List.of(new Solid(-HALF, BACK, HALF, FRONT, 0, 3));
    }

    private static Material colour(int row, int minor) {
        if (row == Stacker.ROWS - 1) return Material.MAGENTA_CONCRETE;
        if (row == minor - 1) return Material.YELLOW_CONCRETE;
        if (row >= Stacker.ONE_FROM) return Material.ORANGE_CONCRETE;
        if (row >= Stacker.TWO_FROM) return Material.LIME_CONCRETE;
        return Material.LIGHT_BLUE_CONCRETE;
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        model(plugin, at, "stack_cabinet", new Vector3f(0, 1.7f, 0), 2, new Quaternionf());
        stopButton = model(plugin, at, "stack_button_stop", new Vector3f(STOP_X, SHELF, BUTTON_Z), 1, new Quaternionf());
        takeButton = model(plugin, at, "stack_button_take", new Vector3f(TAKE_X, SHELF, BUTTON_Z), 1, new Quaternionf());
        // Without the pack: a navy box, a black board, a shelf with a red and a green button, a gold top.
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, 1.475f, (BACK + FRONT) / 2), new Vector3f(2 * HALF, 2.95f, FRONT - BACK));
        plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, 1.97f, FRONT + 0.005f), new Vector3f(2 * HALF - 0.16f, 1.82f, 0.01f));
        plain(plugin, at, Material.LIGHT_BLUE_CONCRETE, new Vector3f(0, 0.97f, (FRONT + SHELF_Z) / 2), new Vector3f(2 * HALF, 0.1f, SHELF_Z - FRONT));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(STOP_X, SHELF + 0.03f, BUTTON_Z), new Vector3f(0.2f, 0.06f, 0.2f));
        plain(plugin, at, Material.LIME_CONCRETE, new Vector3f(TAKE_X, SHELF + 0.03f, BUTTON_Z), new Vector3f(0.12f, 0.06f, 0.12f));
        plain(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, 3.17f, (BACK + FRONT) / 2 + 0.03f), new Vector3f(2 * HALF + 0.04f, 0.45f, FRONT - BACK + 0.08f));
        int minor = plugin.settings().stacker().minorRow();
        float x0 = -Stacker.COLS * CELL / 2;
        for (int r = 0; r < Stacker.ROWS; r++) {
            for (int c = 0; c < Stacker.COLS; c++) {
                BlockDisplay d = block(plugin, at, colour(r, minor),
                        new Vector3f(x0 + (c + 0.5f) * CELL, GRID_Y + (r + 0.5f) * CELL, FRONT + 0.012f), new Vector3f(LAMP, LAMP, 0.012f));
                d.setBrightness(OFF);
                lamps[r][c] = d;
                shown[r][c] = false;
            }
        }
        // The buttons and the board are all clickable: any click stops the row (it's about when, not where).
        clickable(plugin, at(w, STOP_X, SHELF - 0.05f, BUTTON_Z), 0.3f, 0.2f);
        clickable(plugin, at(w, TAKE_X, SHELF - 0.05f, BUTTON_Z), 0.2f, 0.2f);
        clickable(plugin, at(w, -0.33f, SHELF - 0.05f, BUTTON_Z), 0.3f, 0.2f);
        for (float y = 1.05f; y < 2.9f; y += 0.6f) clickable(plugin, at(w, 0, y, FRONT + 0.2f), 1.1f, 0.6f);
        sign = text(plugin, at(w, 0, 3.55f, 0.2f), 0.42f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.setTransformation(item(new Vector3f(), 0.42f));
        sign.setLineWidth(170);
        sign.setBackgroundColor(Color.fromARGB(120, 8, 10, 30));
        showIdle(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        var top = plugin.book().top(GAME, true, 1);
        String best = top.isEmpty() ? sign(plugin, "sign.best.none")
                : sign(plugin, "sign.best", "name", MiniText.escape(top.get(0).name()), "score", top.get(0).score());
        sign.text(MiniText.of(sign(plugin, "sign.stacker.idle", "price", plugin.format(plugin.settings().stacker().price())) + "\n" + best));
    }

    private void lamp(int r, int c, boolean on) {
        if (shown[r][c] == on) return;
        shown[r][c] = on;
        BlockDisplay d = lamps[r][c];
        if (d != null && d.isValid()) d.setBrightness(on ? ON : OFF);
    }

    /** Which button a click was on: the take button, the stop button, or neither (the board). */
    private enum Aimed { TAKE, STOP, NONE }

    private Aimed aimed(Entity part) {
        if (part == null) return Aimed.NONE;
        if (near(part, TAKE_X)) return Aimed.TAKE;
        if (near(part, STOP_X)) return Aimed.STOP;
        return Aimed.NONE;
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        press(plugin, p, aimed(part));
    }

    /** A left-click plays (stops the row) but never starts a paid game: one just after a round would start another. */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state == State.PLAYING) press(plugin, p, aimed(part));
    }

    /** From above, a click lands on the barrier round the cabinet: find the button from the eye. */
    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        double[][] eye = eyeInFrame(p);
        Aimed best = Aimed.NONE;
        double nearest = 5;
        for (Aimed a : new Aimed[] {Aimed.STOP, Aimed.TAKE}) {
            float x = a == Aimed.TAKE ? TAKE_X : STOP_X;
            double along = sh.aki.luckyarcade.core.Aim.hit(eye[0], eye[1], new double[] {x, SHELF, BUTTON_Z}, new double[] {0.13, 0.08, 0.13});
            if (along >= 0 && along < nearest) {
                nearest = along;
                best = a;
            }
        }
        press(plugin, p, best);
    }

    private void press(LuckyArcadePlugin plugin, Player p, Aimed aimed) {
        if (state != State.PLAYING) {
            start(plugin, p);
            return;
        }
        if (!p.getUniqueId().equals(player)) {
            plugin.lang().send(p, "busy", Lang.tag("name", playerName));
            return;
        }
        int now = Bukkit.getCurrentTick();
        // A right-click on an interaction comes with an arm swing that may count again.
        if (now - lastPress < 3) return;
        lastPress = now;
        World w = sign.getWorld();
        if (game.phase() == Stacker.Phase.CHOICE) {
            // Only a deliberate press of a button chooses: not clicks still coming from stopping the row, nor the board.
            if (now - choiceSince < CHOICE_GUARD || aimed == Aimed.NONE) return;
            boolean take = aimed == Aimed.TAKE;
            pushButton(plugin, take ? takeButton : stopButton, take ? TAKE_X : STOP_X);
            if (take) {
                game.take();
                w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
                end(plugin);
            } else {
                game.goOn();
                w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
                sign.text(MiniText.of(sign(plugin, "sign.stacker.playing", "rows", game.height())));
            }
            return;
        }
        pushButton(plugin, stopButton, STOP_X);
        Stacker.Stop stop = game.stop(lag(p));
        if (stop == null) return;
        Location lampAt = at(w, 0, GRID_Y + (stop.row() + 0.5f) * CELL, FRONT + 0.1f);
        if (stop.fell() != 0) {
            fallRow = stop.row();
            fallMask = stop.fell();
            fallUntil = now + 14;
            w.playSound(lampAt, Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.7f);
        }
        switch (stop.next()) {
            case LOST -> {
                w.playSound(base(w), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
                end(plugin);
            }
            case WON -> end(plugin);
            case CHOICE -> {
                choiceSince = now;
                w.playSound(lampAt, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
                w.spawnParticle(Particle.WAX_OFF, lampAt, 10, 0.3, 0.05, 0.05, 0.1);
                sign.text(MiniText.of(sign(plugin, "sign.stacker.choice", "tickets", tickets(plugin, true))));
                plugin.lang().send(p, "stacker.choice", Lang.tag("tickets", tickets(plugin, true)));
            }
            default -> {
                w.playSound(lampAt, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.6f + stop.row() * 0.09f);
                sign.text(MiniText.of(sign(plugin, "sign.stacker.playing", "rows", game.height())));
            }
        }
    }

    private boolean near(Entity part, float lx) {
        Location want = at(part.getWorld(), lx, SHELF - 0.05f, BUTTON_Z);
        return part.getLocation().distanceSquared(want) < 0.01;
    }

    /** The pack's button dips and comes back. */
    private void pushButton(LuckyArcadePlugin plugin, ItemDisplay b, float lx) {
        if (b == null || !b.isValid()) return;
        glide(b, modelAt(new Vector3f(lx, SHELF - 0.03f, BUTTON_Z), 1, new Quaternionf()), 1);
        later(plugin, () -> glide(b, modelAt(new Vector3f(lx, SHELF, BUTTON_Z), 1, new Quaternionf()), 3), 3);
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        if (state == State.OVER) return;
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (!plugin.charge(p, plugin.settings().stacker().price())) return;
        player = p.getUniqueId();
        playerName = p.getName();
        game = new Stacker(new Random(), plugin.settings().stacker().minorRow());
        state = State.PLAYING;
        fallRow = -1;
        lastPress = Bukkit.getCurrentTick();
        World w = sign.getWorld();
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
        sign.text(MiniText.of(sign(plugin, "sign.stacker.playing", "rows", 0)));
        plugin.lang().send(p, "stacker.start");
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        int now = Bukkit.getCurrentTick();
        if (state == State.IDLE) {
            idle(now);
            return;
        }
        if (state == State.OVER) return;
        World w = sign.getWorld();
        Player p = Bukkit.getPlayer(player);
        if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(base(w)) > 6 * 6) {
            end(plugin);
            return;
        }
        if (game.tick()) w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 1.8f);
        show(now);
    }

    /** The board as the game stands, with the lamps falling away blinking. */
    private void show(int now) {
        for (int r = 0; r < Stacker.ROWS; r++) {
            for (int c = 0; c < Stacker.COLS; c++) {
                boolean on = game.on(r, c);
                if (r == fallRow && (fallMask & 1 << c) != 0) on = now < fallUntil && (fallUntil - now) / 3 % 2 == 0;
                lamp(r, c, on);
            }
        }
        // At the choice the next row's lamps pulse, waiting.
        if (game.phase() == Stacker.Phase.CHOICE && game.row() < Stacker.ROWS) {
            boolean on = now / 6 % 2 == 0;
            for (int c = 0; c < Stacker.COLS; c++) lamp(game.row(), c, on && game.lit(game.row() - 1, c));
        }
    }

    /** With no one playing: a lit row climbs the board, and the two prize rows glint. */
    private void idle(int now) {
        if (++idleTick % 2 != 0) return;
        int step = idleTick / 2;
        int climbing = step % (Stacker.ROWS + 6);
        for (int r = 0; r < Stacker.ROWS; r++) {
            int width = r >= Stacker.ONE_FROM ? 1 : r >= Stacker.TWO_FROM ? 2 : 3;
            int from = (Stacker.COLS - width) / 2;
            for (int c = 0; c < Stacker.COLS; c++) {
                boolean tower = r < climbing && c >= from && c < from + width;
                boolean sparkle = (r == Stacker.ROWS - 1) && (c + step) % 4 == 0;
                lamp(r, c, tower || sparkle);
            }
        }
    }

    /** Tickets as it stands: so many a row, and a prize for the minor row (taken) or the top. */
    private long tickets(LuckyArcadePlugin plugin, boolean takingMinor) {
        Settings.Stacker s = plugin.settings().stacker();
        long t = Math.round(game.height() * s.ticketsPerRow());
        if (game.height() >= Stacker.ROWS) t += s.majorTickets();
        else if (takingMinor) t += s.minorTickets();
        return t;
    }

    private void end(LuckyArcadePlugin plugin) {
        if (state != State.PLAYING) return;
        state = State.OVER;
        Stacker.Phase phase = game.phase();
        // Left at the choice: the minor prize is theirs.
        if (phase == Stacker.Phase.CHOICE) game.take();
        boolean won = game.phase() == Stacker.Phase.WON;
        boolean top = game.height() >= Stacker.ROWS;
        long tickets = tickets(plugin, won && !top);
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, game.height(), tickets);
        player = null;
        if (spawned()) {
            World w = sign.getWorld();
            show(Bukkit.getCurrentTick());
            String key = top ? "sign.stacker.top" : won ? "sign.stacker.minor" : "sign.stacker.over";
            sign.text(MiniText.of(sign(plugin, key, "rows", game.height(), "tickets", tickets)));
            if (won) {
                bigWin(at(w, 0, 3.2f, FRONT + 0.3f));
                flash(plugin, top ? 8 : 4);
            }
        }
        later(plugin, () -> {
            if (state != State.OVER) return;
            state = State.IDLE;
            idleTick = 0;
            showIdle(plugin);
        }, 70);
    }

    /** Every lamp blinks a few times, for a prize. */
    private void flash(LuckyArcadePlugin plugin, int times) {
        for (int k = 0; k < times * 2; k++) {
            boolean on = k % 2 == 0;
            later(plugin, () -> {
                if (state != State.OVER || !spawned()) return;
                for (int r = 0; r < Stacker.ROWS; r++) for (int c = 0; c < Stacker.COLS; c++) lamp(r, c, on || game.lit(r, c));
            }, 6L + k * 4L);
        }
    }

    @Override
    void finish(LuckyArcadePlugin plugin) {
        end(plugin);
    }

    @Override
    void quit(LuckyArcadePlugin plugin, Player p) {
        if (p.getUniqueId().equals(player)) end(plugin);
    }

    @Override
    boolean playing(Player p) {
        return p.getUniqueId().equals(player) && state == State.PLAYING;
    }

    @Override
    protected void cleared() {
        if (task != null) task.cancel();
        task = null;
        sign = null;
        stopButton = takeButton = null;
        for (BlockDisplay[] row : lamps) java.util.Arrays.fill(row, null);
        if (state == State.OVER) state = State.IDLE;
    }
}
