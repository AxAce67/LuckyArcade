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

    /** IDLE: nobody on the stool, the demo runs. SEATED: someone sits, the title waits for them to start. */
    private enum State { IDLE, SEATED, COUNTDOWN, PLAYING, OVER }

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
    /** The tick the next step is due, with its fraction: the pace is rarely a whole number of ticks. */
    private double nextStep;
    private int lastStep;
    /** When the player last sneaked to stand up; a second sneak soon after really stands them up. */
    private int standAsked = -1000;
    /** Sneaked a second time soon after the first: really standing up. */
    private boolean standConfirmed;
    /** A "+1" over where food was just eaten: the cell, the words, and how many more steps it shows. */
    private int popCell = -1;
    private String popText = "";
    private int popSteps;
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
        // The stool can be clicked to sit down, too.
        clickable(plugin, at(w, 0, 0, STOOL_Z), 0.5f, 0.85f);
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
        if (state != State.IDLE && !seated()) {
            // Off the stool some other way (teleported, the seat gone): end any game and go back to the demo.
            if (state == State.COUNTDOWN || state == State.PLAYING) endGame(plugin);
            leave(plugin);
            return;
        }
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
            case SEATED -> {
                if ((now - stateTick) % 10 == 0) {
                    drawReady(plugin, now - stateTick);
                    send(w);
                }
            }
            case COUNTDOWN -> {
                int left = COUNTDOWN - (now - stateTick);
                if (left <= 0) {
                    state = State.PLAYING;
                    stateTick = now;
                    nextStep = now;
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 2f);
                } else if (left % 20 == 0 || now == stateTick) {
                    drawBoard(plugin, true);
                    screen.big(String.valueOf((left + 19) / 20), 64, 52, 3, Screen.YELLOW);
                    send(w);
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
                }
            }
            case PLAYING -> {
                if (now < (int) Math.floor(nextStep)) return;
                int points = snake.step();
                lastStep = now;
                if (points > 0) {
                    popCell = snake.head();
                    popText = "+" + points;
                    popSteps = 4;
                } else if (popSteps > 0) {
                    popSteps--;
                }
                // Due again a step's time after the last was due (not after now), so the pace stays even; a step
                // brought forward by a turn starts the count afresh.
                nextStep = Math.max(nextStep, now) + snake.ticksPerStep();
                if (nextStep < now) nextStep = now;
                if (points > 0) {
                    Location c = at(w, 0, 1.5f, 1.0f);
                    w.playSound(c, points > 1 ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.BLOCK_NOTE_BLOCK_BIT, 0.8f, points > 1 ? 1.2f : 1.6f);
                }
                drawBoard(plugin, true);
                if (!snake.alive()) {
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                    endGame(plugin);
                }
                send(w);
            }
            case OVER -> {
                // The snake blinks three times, then GAME OVER and the score stay a moment, then the title again (still
                // sitting, ready for another go). Left early (no snake), straight to the title.
                int t = now - stateTick;
                if (snake == null) {
                    seatedAgain(plugin);
                } else if (t < 24 && t % 4 == 0) {
                    drawBoard(plugin, (t / 4) % 2 == 1);
                    send(w);
                } else if (t == 24) {
                    drawBoard(plugin, true);
                    screen.box(14, 44, 100, 40, Screen.BLACK);
                    screen.box(14, 44, 100, 1, Screen.PINK);
                    screen.box(14, 83, 100, 1, Screen.PINK);
                    screen.big("GAME OVER", 64, 50, 1, Screen.PINK);
                    screen.big("SCORE " + snake.score(), 64, 66, 1, Screen.YELLOW);
                    send(w);
                } else if (t >= 84) {
                    seatedAgain(plugin);
                }
            }
        }
    }

    private boolean seated() {
        Player p = player == null ? null : Bukkit.getPlayer(player);
        return p != null && seat != null && seat.isValid() && seat.getPassengers().contains(p);
    }

    /** Draws the playing field: the score bar, the grid in a neon border, the food, the snake (unless blinked off). */
    private void drawBoard(LuckyArcadePlugin plugin, boolean showSnake) {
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
        // The walls: a neon line round the field (the cells leave their outer pixel free).
        screen.box(0, TOP, 128, 1, Screen.CYAN);
        screen.box(0, 127, 128, 1, Screen.CYAN);
        screen.box(0, TOP, 1, 128 - TOP, Screen.CYAN);
        screen.box(127, TOP, 1, 128 - TOP, Screen.CYAN);
        if (snake.food() >= 0) apple(snake.food(), Screen.RED, Screen.PINK, false);
        if (snake.gold() >= 0 && (snake.goldLeft() > 10 || snake.goldLeft() % 2 == 0)) {
            apple(snake.gold(), Screen.YELLOW, Screen.WHITE, (snake.goldLeft() / 2) % 2 == 0);
        }
        if (showSnake) drawSnake();
        if (popSteps > 0 && popCell >= 0) {
            int x = (popCell % COLS) * CELL + 4, y = TOP + (popCell / COLS) * CELL - 9;
            screen.big(popText, Math.max(8, Math.min(120, x)), Math.max(TOP + 1, y), 1, Screen.YELLOW);
        }
    }

    /** The snake as one body: each cell joined to the next, a lighter head with eyes looking the way it goes. */
    private void drawSnake() {
        int prev = -1;
        int i = 0;
        for (int c : snake.body()) {
            java.awt.Color col = i == 0 ? Screen.HEAD : i % 2 == 0 ? Screen.GREEN : Screen.GREEN2;
            int x = (c % COLS) * CELL, y = TOP + (c / COLS) * CELL;
            screen.box(x + 1, y + 1, 6, 6, col);
            if (prev >= 0) {
                // Fill the gap between this cell and the one before it.
                int px = (prev % COLS) * CELL, py = TOP + (prev / COLS) * CELL;
                if (px == x) screen.box(x + 1, Math.min(y, py) + 7, 6, 2, col);
                else screen.box(Math.min(x, px) + 7, y + 1, 2, 6, col);
            }
            prev = c;
            i++;
        }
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

    /** An apple in a cell: a round fruit with a shine, a brown stem and a green leaf; a golden one twinkles. */
    private void apple(int c, java.awt.Color fruit, java.awt.Color shine, boolean twinkle) {
        int x = (c % COLS) * CELL, y = TOP + (c / COLS) * CELL;
        screen.box(x + 2, y + 2, 4, 6, fruit);
        screen.box(x + 1, y + 3, 6, 4, fruit);
        screen.box(x + 2, y + 3, 1, 2, shine);
        screen.box(x + 4, y, 1, 2, Screen.BROWN);
        screen.box(x + 5, y + 1, 2, 1, Screen.GREEN);
        if (twinkle) {
            screen.box(x + 7, y, 1, 1, Screen.WHITE);
            screen.box(x, y + 7, 1, 1, Screen.WHITE);
        }
    }

    private void drawDemo(LuckyArcadePlugin plugin, int now) {
        drawBoard(plugin, true);
        screen.box(10, 34, 108, 50, Screen.BLACK);
        screen.big("SNAKE", 64, 40, 3, Screen.GREEN);
        if ((now / 10) % 2 == 0) screen.big("PRESS START", 64, 70, 1, Screen.WHITE);
    }

    /** The title while someone sits: the best three, and how to start (blinking). */
    private void drawReady(LuckyArcadePlugin plugin, int t) {
        screen.clear(Screen.BG);
        screen.box(0, 0, 128, 3, Screen.GREEN);
        screen.box(0, 125, 128, 3, Screen.GREEN);
        screen.big("SNAKE", 64, 10, 3, Screen.GREEN);
        screen.big("BEST", 64, 42, 1, Screen.YELLOW);
        var top = plugin.book().top(GAME, true, 3);
        for (int i = 0; i < 3; i++) {
            String line = i < top.size() ? (i + 1) + ". " + top.get(i).name() + "  " + top.get(i).score() : (i + 1) + ". ---";
            screen.big(line, 64, 54 + i * 11, 1, i == 0 ? Screen.WHITE : Screen.GREEN2);
        }
        if ((t / 10) % 2 == 0) screen.big("PRESS SPACE", 64, 98, 1, Screen.PINK);
        screen.big(plainPrice(plugin), 64, 110, 1, Screen.WHITE);
    }

    /** The price for the screen (its font has no yen sign or Japanese): digits only. */
    private static String plainPrice(LuckyArcadePlugin plugin) {
        long price = plugin.settings().snake().price();
        return price <= 0 ? "FREE PLAY" : "1 PLAY " + price;
    }

    private void send(World w) {
        if (view == null) return;
        for (Player p : w.getNearbyPlayers(at(w, 0, 1.5f, 1.0f), 24)) p.sendMap(view);
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        click(plugin, p);
    }

    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {}

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        click(plugin, p);
    }

    /** A right-click on the cabinet or the stool: sit down; once sitting, start a game. */
    private void click(LuckyArcadePlugin plugin, Player p) {
        if (player == null) {
            sit(plugin, p);
        } else if (p.getUniqueId().equals(player)) {
            if (state == State.SEATED) startGame(plugin, p);
        } else {
            plugin.lang().send(p, "busy", Lang.tag("name", playerName));
        }
    }

    private void sit(LuckyArcadePlugin plugin, Player p) {
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (p.isInsideVehicle() || seat == null || !seat.isValid()) return;
        World w = p.getWorld();
        player = p.getUniqueId();
        playerName = p.getName();
        // Sit down facing the screen.
        Location s = seat.getLocation().clone();
        s.setYaw(yawTowardsScreen(w));
        s.setPitch(10);
        p.teleport(s);
        seat.addPassenger(p);
        seatedAgain(plugin);
    }

    /** Sitting and not playing: the title screen, and how to start. */
    private void seatedAgain(LuckyArcadePlugin plugin) {
        Player p = player == null ? null : Bukkit.getPlayer(player);
        if (p == null) return;
        state = State.SEATED;
        stateTick = Bukkit.getCurrentTick();
        snake = null;
        plugin.lang().send(p, "snake.seated", Lang.tag("price", plugin.format(plugin.settings().snake().price())));
        sign.text(MiniText.of(sign(plugin, "sign.retro.seated", "game", sign(plugin, "game.snake"), "name", MiniText.escape(playerName))));
    }

    private void startGame(LuckyArcadePlugin plugin, Player p) {
        if (state != State.SEATED) return;
        if (!plugin.charge(p, plugin.settings().snake().price())) return;
        snake = new Snake(COLS, ROWS, ThreadLocalRandom.current());
        popSteps = 0;
        state = State.COUNTDOWN;
        stateTick = Bukkit.getCurrentTick();
        standAsked = -1000;
        standConfirmed = false;
        plugin.lang().send(p, "snake.start");
        sign.text(MiniText.of(sign(plugin, "sign.retro.playing", "game", sign(plugin, "game.snake"), "name", MiniText.escape(playerName))));
    }

    /** A movement key went down: turn the snake. Space, while sitting at the title, starts a game. */
    void input(LuckyArcadePlugin plugin, Player p, org.bukkit.Input in, org.bukkit.Input was) {
        if (!p.getUniqueId().equals(player)) return;
        if (state == State.SEATED) {
            if (in.isJump() && !was.isJump()) startGame(plugin, p);
            return;
        }
        if (state != State.PLAYING && state != State.COUNTDOWN || snake == null) return;
        // Sneak during a game: the first press only asks; a second within 3 seconds stands up. (Counted here, by key
        // presses: the game tries to get a sneaking player off every tick while the key is held.)
        if (in.isSneak() && !was.isSneak()) {
            int now = Bukkit.getCurrentTick();
            if (now - standAsked > 60) {
                standAsked = now;
                p.sendActionBar(plugin.lang().get(p, "snake.stand"));
            } else {
                standConfirmed = true;
            }
        }
        boolean turned = in.isForward() && !was.isForward() || in.isBackward() && !was.isBackward()
                || in.isLeft() && !was.isLeft() || in.isRight() && !was.isRight();
        if (in.isForward() && !was.isForward()) snake.turn(Snake.Dir.UP);
        if (in.isBackward() && !was.isBackward()) snake.turn(Snake.Dir.DOWN);
        if (in.isLeft() && !was.isLeft()) snake.turn(Snake.Dir.LEFT);
        if (in.isRight() && !was.isRight()) snake.turn(Snake.Dir.RIGHT);
        // A turn shows at once: if the snake is at least half way to its next step, it steps now. (Only half way, so
        // tapping keys can't make it run much faster than its pace.)
        int now = Bukkit.getCurrentTick();
        if (turned && state == State.PLAYING && now - lastStep >= snake.ticksPerStep() / 2) nextStep = now;
    }

    /**
     * The player sneaked to get off the stool. During a game the first time doesn't count (sneaking by mistake would end
     * it); a second sneak within 3 seconds does. Returns whether to let them off.
     */
    boolean standUp(LuckyArcadePlugin plugin, Player p) {
        if (!p.getUniqueId().equals(player) || state != State.PLAYING && state != State.COUNTDOWN) return true;
        return standConfirmed;
    }

    /** The player got off the stool: any game ends with what they have, and the screen goes back to the demo. */
    void stoodUp(LuckyArcadePlugin plugin, Player p) {
        if (!p.getUniqueId().equals(player)) return;
        if (state == State.PLAYING || state == State.COUNTDOWN) endGame(plugin);
        leave(plugin);
    }

    /** The game over: tickets given; the player stays seated, and sees the result a moment. */
    private void endGame(LuckyArcadePlugin plugin) {
        if (player == null || state != State.PLAYING && state != State.COUNTDOWN) return;
        int score = snake == null ? 0 : snake.score();
        long tickets = Tickets.forScore(score, plugin.settings().snake().ticketsPerPoint());
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, score, tickets);
        state = State.OVER;
        stateTick = Bukkit.getCurrentTick();
        if (spawned()) {
            sign.text(MiniText.of(sign(plugin, "sign.retro.over", "score", score, "tickets", tickets)));
            World w = sign.getWorld();
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
        }
    }

    /** Nobody on the stool any more: the demo again. */
    private void leave(LuckyArcadePlugin plugin) {
        UUID who = player;
        player = null;
        state = State.IDLE;
        snake = null;
        nextStep = 0;
        Player p = who == null ? null : Bukkit.getPlayer(who);
        if (p != null && seat != null && seat.getPassengers().contains(p)) seat.removePassenger(p);
        showIdle(plugin);
    }

    @Override
    void finish(LuckyArcadePlugin plugin) {
        if (player == null) return;
        endGame(plugin);
        leave(plugin);
    }

    @Override
    void quit(LuckyArcadePlugin plugin, Player p) {
        if (p.getUniqueId().equals(player)) finish(plugin);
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
