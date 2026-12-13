package sh.aki.luckyarcade.paper;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapView;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckyarcade.core.Snake;
import sh.aki.luckyarcade.core.Tickets;

/**
 * A video game cabinet: a screen (a map in an item frame, so it shows without the pack too), a control panel and a
 * stool. Pay, sit down, and steer with the movement keys (W up, S down, A left, D right); sneak to stand up. It plays
 * Snake: eat to grow, don't hit a wall or yourself. While nobody plays, the screen runs a demo.
 */
final class RetroMachine extends Machine {
    static final String KIND = "retro";
    static final String GAME = "snake";
    private static final float STOOL_Z = 1.35f;
    /** The seat's height: a sitting player's hips come a little above where they ride. */
    private static final float SEAT_Y = 0.3f;
    private static final int COLS = 16;
    private static final int ROWS = 15;
    private static final int CELL = 8;
    private static final int TOP = 8;
    private static final int COUNTDOWN = 60;

    private enum State { IDLE, COUNTDOWN, PLAYING, OVER }

    private final Screen screen = new Screen();
    private MapView view;
    private GlowItemFrame frame;
    private ItemDisplay seat;
    private TextDisplay sign;
    private TextDisplay best;
    private State state = State.IDLE;
    private Snake snake;
    private UUID player;
    private String playerName;
    private int stateTick;
    private int nextStep;
    private int lastStep;
    /** When the player last sneaked to stand up; a second sneak soon after really stands them up. */
    private int standAsked = -1000;
    private boolean watched;
    private BukkitTask task;

    RetroMachine(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return KIND;
    }

    @Override
    boolean spawned() {
        return sign != null && sign.isValid();
    }

    @Override
    protected List<Solid> solids() {
        // The cabinet's column (the screen hangs on it), and the control panel in front of it.
        return List.of(new Solid(-0.4f, -0.4f, 0.4f, 0.4f, 0, 3), new Solid(-0.4f, 0.6f, 0.4f, 1.0f, 0, 1));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        model(plugin, at, "retro_cabinet", new Vector3f(0, 1.25f, 0.5f), 2, new Quaternionf());
        // Without the pack: blocks.
        plain(plugin, at, Material.PURPLE_CONCRETE, new Vector3f(0, 1.275f, -0.025f), new Vector3f(1.24f, 2.55f, 0.85f));
        plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, 0.93f, 0.72f), new Vector3f(1.24f, 0.14f, 0.45f));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, 0.75f, STOOL_Z), new Vector3f(0.34f, 0.1f, 0.34f));
        plain(plugin, at, Material.IRON_BARS, new Vector3f(0, 0.35f, STOOL_Z), new Vector3f(0.06f, 0.7f, 0.06f));
        screen(plugin, w);
        seat = w.spawn(at(w, 0, SEAT_Y, STOOL_Z), ItemDisplay.class, d -> {
            prepare(plugin, d);
            d.setRotation(yawTowardsScreen(w), 0);
        });
        parts.add(seat);
        for (float cx : new float[] {-0.3f, 0.3f}) clickable(plugin, at(w, cx, 0, 0.75f), 0.6f, 1.0f);
        sign = text(plugin, at(w, 0, 2.29f, 0.59f), 0.45f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.setTransformation(item(new Vector3f(), 0.45f));
        sign.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        sign.setShadowed(true);
        best = text(plugin, at(w, 0, 2.85f, 0.2f), 0.4f);
        snake = null;
        state = State.IDLE;
        showIdle(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    /** The screen: a lit, fixed, invisible item frame in the block in front of the cabinet, holding this machine's map. */
    private void screen(LuckyArcadePlugin plugin, World w) {
        view = mapView(plugin, w);
        view.getRenderers().forEach(view::removeRenderer);
        view.addRenderer(screen);
        view.setTrackingPosition(false);
        view.setUnlimitedTracking(false);
        // The frame hangs on the cabinet's block, so that has to be solid first (its barrier would only come next tick).
        Location c = at(w, 0, 1.5f, 1.0f);
        Block behind = at(w, 0, 1.5f, 0).getBlock();
        if (behind.getType().isAir()) behind.setType(Material.BARRIER, false);
        Vector3f f = new Vector3f(0, 0, 1).rotate(turn());
        BlockFace face = Math.abs(f.x) > Math.abs(f.z) ? (f.x > 0 ? BlockFace.EAST : BlockFace.WEST) : (f.z > 0 ? BlockFace.SOUTH : BlockFace.NORTH);
        ItemStack map = new ItemStack(Material.FILLED_MAP);
        map.editMeta(MapMeta.class, m -> m.setMapView(view));
        frame = w.spawn(c.getBlock().getLocation(), GlowItemFrame.class, fr -> {
            plugin.tag(fr, id);
            fr.setPersistent(false);
            fr.setFacingDirection(face, true);
            fr.setItem(map, false);
            fr.setFixed(true);
            fr.setVisible(false);
            fr.setSilent(true);
        });
        parts.add(frame);
    }

    /** This machine's map, kept across restarts in screens.yml so each start doesn't make a new one. */
    private MapView mapView(LuckyArcadePlugin plugin, World w) {
        File file = new File(plugin.getDataFolder(), "screens.yml");
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        int known = yml.getInt(id.toString(), -1);
        if (known >= 0) {
            MapView v = Bukkit.getMap(known);
            if (v != null) return v;
        }
        MapView v = Bukkit.createMap(w);
        yml.set(id.toString(), v.getId());
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save screens.yml: " + e.getMessage());
        }
        return v;
    }

    private float yawTowardsScreen(World w) {
        Location from = at(w, 0, 0, STOOL_Z);
        Location to = at(w, 0, 0, 0);
        return (float) Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()));
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        sign.text(MiniText.of(sign(plugin, "sign.retro.idle", "game", sign(plugin, "game.snake"),
                "price", plugin.format(plugin.settings().snake().price()))));
        var top = plugin.book().top(GAME, true, 1);
        best.text(MiniText.of(top.isEmpty() ? sign(plugin, "sign.best.none")
                : sign(plugin, "sign.best", "name", MiniText.escape(top.get(0).name()), "score", top.get(0).score())));
    }

    private int hiScore(LuckyArcadePlugin plugin) {
        var top = plugin.book().top(GAME, true, 1);
        return top.isEmpty() ? 0 : (int) top.get(0).score();
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        World w = sign.getWorld();
        int now = Bukkit.getCurrentTick();
        if (now % 20 == 0) watched = !w.getNearbyPlayers(base(w), 24).isEmpty();
        switch (state) {
            case IDLE -> {
                if (!watched) return;
                // The demo: a snake playing by itself, a new one when it dies.
                if (snake == null || !snake.alive()) snake = new Snake(COLS, ROWS, ThreadLocalRandom.current());
                if (now >= nextStep) {
                    snake.autoTurn();
                    snake.step();
                    nextStep = now + 3;
                    drawDemo(plugin, now);
                    send(w);
                }
            }
            case COUNTDOWN -> {
                if (!seated()) {
                    end(plugin);
                    return;
                }
                int left = COUNTDOWN - (now - stateTick);
                if (left <= 0) {
                    state = State.PLAYING;
                    stateTick = now;
                    nextStep = now;
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 2f);
                } else if (left % 20 == 0 || now == stateTick) {
                    drawBoard(plugin);
                    screen.big(String.valueOf((left + 19) / 20), 64, 52, 3, Screen.YELLOW);
                    send(w);
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
                }
            }
            case PLAYING -> {
                if (!seated()) {
                    end(plugin);
                    return;
                }
                if (now < nextStep) return;
                int points = snake.step();
                lastStep = now;
                nextStep = now + snake.pace();
                if (points > 0) {
                    Location c = at(w, 0, 1.5f, 1.0f);
                    w.playSound(c, points > 1 ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.BLOCK_NOTE_BLOCK_BIT, 0.8f, points > 1 ? 1.2f : 1.6f);
                }
                drawBoard(plugin);
                if (!snake.alive()) {
                    state = State.OVER;
                    stateTick = now;
                    screen.box(14, 46, 100, 36, Screen.BLACK);
                    screen.big("GAME OVER", 64, 52, 1, Screen.PINK);
                    screen.big(String.valueOf(snake.score()), 64, 66, 1, Screen.YELLOW);
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                    later(plugin, () -> end(plugin), 50);
                }
                send(w);
            }
            case OVER -> {
            }
        }
    }

    private boolean seated() {
        Player p = player == null ? null : Bukkit.getPlayer(player);
        return p != null && seat != null && seat.isValid() && seat.getPassengers().contains(p);
    }

    /** Draws the playing field: the score bar, the grid, the food and the snake. */
    private void drawBoard(LuckyArcadePlugin plugin) {
        screen.clear(Screen.BG);
        screen.box(0, 0, 128, TOP, Screen.BAR);
        screen.text("SCORE " + snake.score(), 2, 1, Screen.WHITE);
        String hi = "HI " + Math.max(hiScore(plugin), snake.score());
        screen.text(hi, 126 - screen.width(hi), 1, Screen.YELLOW);
        for (int cy = 0; cy < ROWS; cy++) {
            for (int cx = 0; cx < COLS; cx++) {
                if ((cx + cy) % 2 == 0) screen.box(cx * CELL, TOP + cy * CELL, CELL, CELL, Screen.BG2);
            }
        }
        if (snake.food() >= 0) cell(snake.food(), Screen.RED, true);
        if (snake.gold() >= 0 && (snake.goldLeft() > 10 || snake.goldLeft() % 2 == 0)) cell(snake.gold(), Screen.YELLOW, true);
        int i = 0;
        for (int c : snake.body()) {
            cell(c, i == 0 ? Screen.HEAD : i % 2 == 0 ? Screen.GREEN : Screen.GREEN2, false);
            i++;
        }
        // Eyes on the head, looking the way it goes.
        int h = snake.head();
        int hx = (h % COLS) * CELL, hy = TOP + (h / COLS) * CELL;
        Snake.Dir d = snake.dir();
        int ex = hx + 3 + d.dx * 2, ey = hy + 3 + d.dy * 2;
        if (d.dx != 0) {
            screen.box(ex, ey - 2, 2, 2, Screen.BLACK);
            screen.box(ex, ey + 2, 2, 2, Screen.BLACK);
        } else {
            screen.box(ex - 2, ey, 2, 2, Screen.BLACK);
            screen.box(ex + 2, ey, 2, 2, Screen.BLACK);
        }
    }

    private void drawDemo(LuckyArcadePlugin plugin, int now) {
        drawBoard(plugin);
        screen.box(10, 34, 108, 50, Screen.BLACK);
        screen.big("SNAKE", 64, 40, 3, Screen.GREEN);
        if ((now / 10) % 2 == 0) screen.big("PRESS START", 64, 70, 1, Screen.WHITE);
    }

    /** A cell of the grid, round-cornered: food is a dot with a highlight. */
    private void cell(int c, java.awt.Color colour, boolean round) {
        int x = (c % COLS) * CELL, y = TOP + (c / COLS) * CELL;
        if (round) {
            screen.box(x + 2, y + 1, 4, 6, colour);
            screen.box(x + 1, y + 2, 6, 4, colour);
            screen.box(x + 2, y + 2, 1, 1, Screen.WHITE);
        } else {
            screen.box(x + 1, y + 1, 6, 6, colour);
        }
    }

    private void send(World w) {
        if (view == null) return;
        for (Player p : w.getNearbyPlayers(at(w, 0, 1.5f, 1.0f), 24)) p.sendMap(view);
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        start(plugin, p);
    }

    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {}

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        start(plugin, p);
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        if (state != State.IDLE) {
            if (!p.getUniqueId().equals(player) && player != null) plugin.lang().send(p, "busy", Lang.tag("name", playerName));
            return;
        }
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (p.isInsideVehicle() || seat == null || !seat.isValid()) return;
        if (!plugin.charge(p, plugin.settings().snake().price())) return;
        World w = p.getWorld();
        player = p.getUniqueId();
        playerName = p.getName();
        snake = new Snake(COLS, ROWS, ThreadLocalRandom.current());
        state = State.COUNTDOWN;
        stateTick = Bukkit.getCurrentTick();
        // Sit down facing the screen.
        Location s = seat.getLocation().clone();
        s.setYaw(yawTowardsScreen(w));
        s.setPitch(10);
        p.teleport(s);
        seat.addPassenger(p);
        plugin.lang().send(p, "snake.start");
        sign.text(MiniText.of(sign(plugin, "sign.retro.playing", "game", sign(plugin, "game.snake"), "name", MiniText.escape(playerName))));
    }

    /** A movement key went down: turn the snake. */
    void input(Player p, org.bukkit.Input in, org.bukkit.Input was) {
        if (state != State.PLAYING && state != State.COUNTDOWN || !p.getUniqueId().equals(player) || snake == null) return;
        boolean turned = in.isForward() && !was.isForward() || in.isBackward() && !was.isBackward()
                || in.isLeft() && !was.isLeft() || in.isRight() && !was.isRight();
        if (in.isForward() && !was.isForward()) snake.turn(Snake.Dir.UP);
        if (in.isBackward() && !was.isBackward()) snake.turn(Snake.Dir.DOWN);
        if (in.isLeft() && !was.isLeft()) snake.turn(Snake.Dir.LEFT);
        if (in.isRight() && !was.isRight()) snake.turn(Snake.Dir.RIGHT);
        // A turn shows at once: if the snake is at least half way to its next step, it steps now. (Only half way, so
        // tapping keys can't make it run much faster than its pace.)
        int now = Bukkit.getCurrentTick();
        if (turned && state == State.PLAYING && now - lastStep >= (snake.pace() + 1) / 2) nextStep = now;
    }

    /**
     * The player sneaked to get off the stool. The first time it doesn't count (sneaking by mistake would end the game);
     * a second sneak within 3 seconds does. Returns whether to let them off.
     */
    boolean standUp(LuckyArcadePlugin plugin, Player p) {
        if (!p.getUniqueId().equals(player) || state != State.PLAYING && state != State.COUNTDOWN) return true;
        int now = Bukkit.getCurrentTick();
        if (now - standAsked > 60) {
            standAsked = now;
            p.sendActionBar(plugin.lang().get(p, "snake.stand"));
            return false;
        }
        return true;
    }

    /** The player got off the stool (sneaked): the game ends with what they have. */
    void stoodUp(LuckyArcadePlugin plugin, Player p) {
        if (p.getUniqueId().equals(player) && (state == State.PLAYING || state == State.COUNTDOWN)) end(plugin);
    }

    private void end(LuckyArcadePlugin plugin) {
        if (player == null) return;
        int score = snake == null ? 0 : snake.score();
        long tickets = Tickets.forScore(score, plugin.settings().snake().ticketsPerPoint());
        UUID who = player;
        player = null;
        plugin.finish(Bukkit.getOfflinePlayer(who), GAME, score, tickets);
        Player p = Bukkit.getPlayer(who);
        if (p != null && seat != null && seat.getPassengers().contains(p)) seat.removePassenger(p);
        state = State.OVER;
        if (spawned()) {
            sign.text(MiniText.of(sign(plugin, "sign.retro.over", "score", score, "tickets", tickets)));
            World w = sign.getWorld();
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
        }
        later(plugin, () -> {
            if (state == State.OVER && player == null) {
                state = State.IDLE;
                snake = null;
                showIdle(plugin);
            }
        }, 60);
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
        return player != null && p.getUniqueId().equals(player);
    }

    @Override
    protected void cleared() {
        if (task != null) task.cancel();
        task = null;
        frame = null;
        seat = null;
        sign = null;
        best = null;
        state = State.IDLE;
        player = null;
    }
}
