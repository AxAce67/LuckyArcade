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
import java.util.Random;
import java.util.function.Function;
import sh.aki.luckyarcade.core.Tickets;
import sh.aki.luckyarcade.core.screen.BlocksGame;
import sh.aki.luckyarcade.core.screen.BricksGame;
import sh.aki.luckyarcade.core.screen.DodgeGame;
import sh.aki.luckyarcade.core.screen.MergeGame;
import sh.aki.luckyarcade.core.screen.ScreenGame;
import sh.aki.luckyarcade.core.screen.SnakeGame;

/**
 * A video game cabinet: a screen (a map in an item frame, so it shows without the pack too), a control panel and a
 * stool. Sit down (free), pick a game on the screen with W and S, and Space pays and starts it; the movement keys and
 * Space play it; sneak to stand up. While nobody sits, the screen runs a Snake demo.
 */
final class RetroMachine extends Machine {
    static final String KIND = "retro";
    /** The games on the menu, in order, with their screen titles and colours. */
    private record Entry(String id, String title, int colour, Function<Random, ScreenGame> make) {}

    private static final List<Entry> ENTRIES = List.of(
            new Entry("snake", "SNAKE", ScreenGame.GREEN, r -> new SnakeGame(r, 0, false)),
            new Entry("merge", "MERGE", ScreenGame.ORANGE, MergeGame::new),
            new Entry("bricks", "BRICKS", ScreenGame.CYAN, BricksGame::new),
            new Entry("blocks", "BLOCKS", ScreenGame.PURPLE, BlocksGame::new),
            new Entry("dodge", "DODGE", ScreenGame.YELLOW, DodgeGame::new));
    static final List<String> GAMES = ENTRIES.stream().map(Entry::id).toList();
    private static final float STOOL_Z = 1.35f;
    /**
     * The seat's height. A player riding it stands 0.6 under it, so their hips (0.75 up) come 0.15 over it, on the
     * stool's top, and their eyes (1.62 up) about level with the middle of the screen.
     */
    private static final float SEAT_Y = 0.5f;
    private static final int COUNTDOWN = 60;
    // As in tools/draw-retro.py: the top of the control panel, the stick (its pivot), the buttons and the coin slot.
    private static final float PANEL_TOP = 0.96f;
    private static final Vector3f STICK = new Vector3f(-0.248f, PANEL_TOP, 0.84f);
    private static final Vector3f[] BUTTONS = {new Vector3f(0.1488f, PANEL_TOP + 0.012f, 0.73f), new Vector3f(0.3472f, PANEL_TOP + 0.012f, 0.73f)};
    private static final Vector3f COIN = new Vector3f(0.5208f, PANEL_TOP, 0.84f);
    /** The moving parts are drawn 8 times their size. */
    private static final float PART = 1 / 8f;
    private static final float TILT = 0.35f;
    private static final float PRESS = 0.016f;

    /** IDLE: nobody on the stool, the demo runs. SEATED: someone sits, the menu waits for them to pick and start. */
    private enum State { IDLE, SEATED, COUNTDOWN, PLAYING, OVER }

    private final Screen screen = new Screen();
    private MapView view;
    private GlowItemFrame frame;
    private ItemDisplay seat;
    private ItemDisplay stick;
    private final ItemDisplay[] buttons = new ItemDisplay[2];
    private TextDisplay sign;
    private TextDisplay best;
    private State state = State.IDLE;
    /** The game being played (or the demo, while idle). */
    private ScreenGame game;
    /** The menu's choice. */
    private int choice;
    private UUID player;
    private String playerName;
    private int stateTick;
    /** The keys the player holds now, from the last input they sent. */
    private org.bukkit.Input keys;
    /** When the player last sneaked to stand up; a second sneak soon after really stands them up. */
    private int standAsked = -1000;
    /** Sneaked a second time soon after the first: really standing up. */
    private boolean standConfirmed;
    /** Whether the seated player could fly before sitting down (taken away while seated, given back after). */
    private boolean couldFly;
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
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, 0.6f, STOOL_Z), new Vector3f(0.34f, 0.1f, 0.34f));
        plain(plugin, at, Material.IRON_BARS, new Vector3f(0, 0.28f, STOOL_Z), new Vector3f(0.06f, 0.56f, 0.06f));
        screen(plugin, w);
        stick = model(plugin, at, "retro_stick", STICK, PART, new Quaternionf());
        buttons[0] = model(plugin, at, "retro_button_cyan", BUTTONS[0], PART, new Quaternionf());
        buttons[1] = model(plugin, at, "retro_button_pink", BUTTONS[1], PART, new Quaternionf());
        seat = w.spawn(at(w, 0, SEAT_Y, STOOL_Z), ItemDisplay.class, d -> {
            prepare(plugin, d);
            d.setRotation(yawTowardsScreen(w), 0);
        });
        parts.add(seat);
        for (float cx : new float[] {-0.3f, 0.3f}) clickable(plugin, at(w, cx, 0, 0.75f), 0.6f, 1.0f);
        // The stool can be clicked to sit down, too.
        clickable(plugin, at(w, 0, 0, STOOL_Z), 0.5f, 0.7f);
        // Over the cabinet: the marquee in front is a printed, lit logo now.
        sign = text(plugin, at(w, 0, 2.68f, 0.5f), 0.38f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.setTransformation(item(new Vector3f(), 0.38f));
        // Wrapped to about the cabinet's width.
        sign.setLineWidth(150);
        sign.setBackgroundColor(Color.fromARGB(120, 12, 6, 24));
        sign.setShadowed(true);
        best = text(plugin, at(w, 0, 2.85f, 0.2f), 0.4f);
        game = null;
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

    private Entry chosen() {
        return ENTRIES.get(choice);
    }

    private Settings.Video price(LuckyArcadePlugin plugin) {
        return plugin.settings().video(chosen().id());
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        sign.text(MiniText.of(sign(plugin, "sign.retro.idle", "game", sign(plugin, "game.retro"))));
        best.text(MiniText.of(""));
    }

    private int hiScore(LuckyArcadePlugin plugin, String id) {
        var top = plugin.book().top(id, true, 1);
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
        // The screen gone anyway (killed by a command, say): hang it again.
        if (now % 20 == 0 && (frame == null || !frame.isValid())) {
            parts.remove(frame);
            screen(plugin, w);
        }
        if (state != State.IDLE && !seated()) {
            // Off the stool some other way (teleported, the seat gone): end any game and go back to the demo.
            if (state == State.COUNTDOWN || state == State.PLAYING) endGame(plugin);
            leave(plugin);
            return;
        }
        // A picture held back by the limit goes out now.
        if (sendWaiting && now - lastSent >= SEND_EVERY) send(w);
        int t = now - stateTick;
        switch (state) {
            case IDLE -> {
                if (!watched) return;
                // The demo: a snake playing by itself, a new one when it dies; the cabinet's name over it.
                if (game == null || game.over()) game = new SnakeGame(ThreadLocalRandom.current(), 0, true);
                game.tick(ScreenGame.Held.NONE);
                if (game.dirty()) {
                    game.draw(screen, -1);
                    screen.box(10, 34, 108, 50, ScreenGame.BLACK);
                    screen.big("ARCADE", 64, 40, 3, ScreenGame.PINK);
                    if ((now / 10) % 2 == 0) screen.big("5 GAMES", 64, 70, 1, ScreenGame.WHITE);
                    send(w);
                }
            }
            case SEATED -> {
                if (t % 10 == 0) {
                    drawMenu(plugin, t);
                    send(w);
                }
                Player p = Bukkit.getPlayer(player);
                if (t % 40 == 39 && p != null) explain(plugin, p);
            }
            case COUNTDOWN -> {
                int left = COUNTDOWN - t;
                if (left <= 0) {
                    state = State.PLAYING;
                    stateTick = now;
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 2f);
                } else if (left % 20 == 0 || t == 0) {
                    game.draw(screen, -1);
                    screen.big(String.valueOf((left + 19) / 20), 64, 52, 3, ScreenGame.YELLOW);
                    send(w);
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
                }
            }
            case PLAYING -> {
                int points = game.tick(held());
                if (points > 0) {
                    Location c = at(w, 0, 1.5f, 1.0f);
                    boolean big = points >= 3;
                    w.playSound(c, big ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.BLOCK_NOTE_BLOCK_BIT, 0.8f, big ? 1.2f : 1.6f);
                }
                if (game.over()) {
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                    endGame(plugin);
                    game.draw(screen, 0);
                    send(w);
                } else if (game.dirty()) {
                    game.draw(screen, -1);
                    send(w);
                }
            }
            case OVER -> {
                // The game's closing flourish (a blink), then GAME OVER and the score a moment, then the menu again
                // (still sitting, ready for another go). Left early (no game), straight to the menu.
                if (game == null) {
                    seatedAgain(plugin);
                } else if (t <= 30 && t % 2 == 0) {
                    game.draw(screen, t);
                    send(w);
                } else if (t >= 90) {
                    seatedAgain(plugin);
                }
            }
        }
    }

    /** The keys held now (only the player's own, and only while playing). */
    private ScreenGame.Held held() {
        org.bukkit.Input k = keys;
        if (k == null) return ScreenGame.Held.NONE;
        return new ScreenGame.Held(k.isForward(), k.isBackward(), k.isLeft(), k.isRight(), k.isJump());
    }

    private boolean seated() {
        Player p = player == null ? null : Bukkit.getPlayer(player);
        return p != null && seat != null && seat.isValid() && seat.getPassengers().contains(p);
    }

    /** The menu while someone sits: the games, the chosen one lit, its best three and price, and how to start. */
    private void drawMenu(LuckyArcadePlugin plugin, int t) {
        Entry e = chosen();
        screen.clear(ScreenGame.BG);
        screen.box(0, 0, 128, 12, ScreenGame.BAR);
        screen.big("SELECT GAME", 64, 2, 1, ScreenGame.WHITE);
        for (int i = 0; i < ENTRIES.size(); i++) {
            Entry it = ENTRIES.get(i);
            int y = 16 + i * 12;
            boolean on = i == choice;
            if (on) {
                screen.box(14, y - 1, 100, 11, it.colour());
                screen.box(15, y, 98, 9, ScreenGame.BLACK);
                if ((t / 10) % 2 == 0) screen.text(">", 18, y + 1, it.colour());
            }
            screen.box(26, y + 2, 5, 5, it.colour());
            screen.text(it.title(), 36, y + 1, on ? ScreenGame.WHITE : ScreenGame.GREY);
        }
        // The chosen game's best three.
        var top = plugin.book().top(e.id(), true, 3);
        screen.box(0, 77, 128, 1, e.colour());
        for (int i = 0; i < 3; i++) {
            String line = i < top.size() ? (i + 1) + ". " + top.get(i).name() + "  " + top.get(i).score() : (i + 1) + ". ---";
            screen.text(line, 6, 80 + i * 9, i == 0 ? ScreenGame.YELLOW : ScreenGame.GREY);
        }
        if ((t / 10) % 2 == 0) screen.big("PRESS SPACE", 64, 108, 1, ScreenGame.PINK);
        String price = price(plugin).price() <= 0 ? "FREE PLAY" : "1 PLAY " + price(plugin).price();
        screen.text(price, 126 - screen.width(price), 119, ScreenGame.WHITE);
    }

    /** The last tick the picture went out, and whether a newer one waits. */
    private int lastSent = Integer.MIN_VALUE / 2;
    private boolean sendWaiting;
    /** At most every SEND_EVERY ticks, to players within SEND_RANGE: each send is the whole picture. */
    private static final int SEND_EVERY = 2, SEND_RANGE = 16;

    private void send(World w) {
        if (view == null) return;
        int now = Bukkit.getCurrentTick();
        if (now - lastSent < SEND_EVERY) {
            sendWaiting = true;
            return;
        }
        lastSent = now;
        sendWaiting = false;
        for (Player p : w.getNearbyPlayers(at(w, 0, 1.5f, 1.0f), SEND_RANGE)) p.sendMap(view);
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
        s.setPitch(5);
        p.teleport(s);
        seat.addPassenger(p);
        keys = null;
        // No flying while seated: in creative a double tap of Space (the game's key) would start flying, and the
        // view zooms in and out with it.
        couldFly = p.getAllowFlight();
        p.setAllowFlight(false);
        seatedAgain(plugin);
    }

    /**
     * The chosen game explained (the screen's font has no Japanese): what it is in the action bar, sent again every two
     * seconds so it stays while they choose; its name, controls and how to start on the sign over the screen. Both kept
     * short, to fit. (Nothing in chat: it would pile up between games.)
     */
    private void explain(LuckyArcadePlugin plugin, Player p) {
        String id = chosen().id();
        if (spawned()) {
            sign.text(MiniText.of(sign(plugin, "sign.retro.seated", "game", sign(plugin, "game." + id), "how", sign(plugin, "how." + id))));
        }
        p.sendActionBar(plugin.lang().get(p, "retro.about", Lang.tag("about", plugin.lang().raw(p, "about." + id))));
    }

    /** Sitting and not playing: the menu, and how to start. */
    private void seatedAgain(LuckyArcadePlugin plugin) {
        Player p = player == null ? null : Bukkit.getPlayer(player);
        if (p == null) return;
        state = State.SEATED;
        stateTick = Bukkit.getCurrentTick();
        game = null;
        explain(plugin, p);
        if (spawned()) {
            drawMenu(plugin, 0);
            send(sign.getWorld());
        }
    }

    private void startGame(LuckyArcadePlugin plugin, Player p) {
        if (state != State.SEATED) return;
        if (!plugin.charge(p, price(plugin).price())) return;
        dropCoin(plugin);
        Entry e = chosen();
        game = e.id().equals("snake") ? new SnakeGame(ThreadLocalRandom.current(), hiScore(plugin, "snake"), false)
                : e.make().apply(ThreadLocalRandom.current());
        state = State.COUNTDOWN;
        stateTick = Bukkit.getCurrentTick();
        standAsked = -1000;
        standConfirmed = false;
        // How to play, in the action bar (it shows through the countdown).
        p.sendActionBar(plugin.lang().get(p, "retro.start", Lang.tag("how", plugin.lang().raw(p, "how." + e.id()))));
        sign.text(MiniText.of(sign(plugin, "sign.retro.playing", "game", sign(plugin, "game." + e.id()), "name", MiniText.escape(playerName))));
    }

    /**
     * The stick leans the way the movement keys push it (W away from the player, towards the screen), and a button sinks
     * and lights while its key is down: the cyan one Space, the pink one sneak. {@code null}: everything let go.
     */
    private void moveControls(org.bukkit.Input in) {
        float fz = in == null ? 0 : (in.isForward() ? -1 : 0) + (in.isBackward() ? 1 : 0);
        float fx = in == null ? 0 : (in.isRight() ? 1 : 0) + (in.isLeft() ? -1 : 0);
        // Leaning the top towards -z is a turn about x by minus the angle; towards +x, about z by minus the angle.
        Quaternionf lean = new Quaternionf().rotateX(TILT * fz).rotateZ(-TILT * fx);
        glide(stick, modelAt(STICK, PART, lean), 2);
        boolean[] down = {in != null && in.isJump(), in != null && in.isSneak()};
        for (int i = 0; i < 2; i++) {
            ItemDisplay b = buttons[i];
            if (b == null || !b.isValid()) continue;
            glide(b, modelAt(new Vector3f(BUTTONS[i]).sub(0, down[i] ? PRESS : 0, 0), PART, new Quaternionf()), 1);
            b.setBrightness(down[i] ? new Display.Brightness(15, 15) : null);
        }
    }

    /** A coin drops into the slot on the panel, with a clink, when a game is paid for. */
    private void dropCoin(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        World w = sign.getWorld();
        Location at = base(w);
        ItemDisplay coin = model(plugin, at, "retro_coin", new Vector3f(COIN).add(0, 0.09f, 0), PART, new Quaternionf());
        coin.setBrightness(new Display.Brightness(15, 15));
        w.playSound(at(w, COIN.x, COIN.y, COIN.z), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.8f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> glide(coin, modelAt(new Vector3f(COIN).add(0, -0.03f, 0), PART, new Quaternionf()), 4), 2);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            parts.remove(coin);
            coin.remove();
            if (spawned()) w.playSound(at(w, COIN.x, COIN.y, COIN.z), Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.6f);
        }, 7);
    }

    /** The keys changed: in the menu W and S choose and Space starts; in a game, each key going down goes to it. */
    void input(LuckyArcadePlugin plugin, Player p, org.bukkit.Input in, org.bukkit.Input was) {
        if (!p.getUniqueId().equals(player)) return;
        keys = in;
        moveControls(in);
        if (state == State.SEATED) {
            int move = (in.isBackward() && !was.isBackward() || in.isRight() && !was.isRight() ? 1 : 0)
                    - (in.isForward() && !was.isForward() || in.isLeft() && !was.isLeft() ? 1 : 0);
            if (move != 0) {
                choice = Math.floorMod(choice + move, ENTRIES.size());
                explain(plugin, p);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.6f);
                drawMenu(plugin, Bukkit.getCurrentTick() - stateTick);
                send(p.getWorld());
            }
            if (in.isJump() && !was.isJump()) startGame(plugin, p);
            return;
        }
        if (state != State.PLAYING && state != State.COUNTDOWN || game == null) return;
        // Sneak during a game: the first press only asks; a second within 3 seconds stands up. (Counted here, by key
        // presses: the game tries to get a sneaking player off every tick while the key is held.)
        if (in.isSneak() && !was.isSneak()) {
            int now = Bukkit.getCurrentTick();
            if (now - standAsked > 60) {
                standAsked = now;
                p.sendActionBar(plugin.lang().get(p, "retro.stand"));
            } else {
                standConfirmed = true;
            }
        }
        if (state != State.PLAYING) return;
        if (in.isForward() && !was.isForward()) game.press(ScreenGame.Key.UP);
        if (in.isBackward() && !was.isBackward()) game.press(ScreenGame.Key.DOWN);
        if (in.isLeft() && !was.isLeft()) game.press(ScreenGame.Key.LEFT);
        if (in.isRight() && !was.isRight()) game.press(ScreenGame.Key.RIGHT);
        if (in.isJump() && !was.isJump()) game.press(ScreenGame.Key.ACTION);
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
        int score = game == null ? 0 : game.score();
        String id = chosen().id();
        long tickets = Tickets.forScore(score, plugin.settings().video(id).ticketsPerPoint());
        plugin.finish(Bukkit.getOfflinePlayer(player), id, score, tickets);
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
        game = null;
        keys = null;
        moveControls(null);
        Player p = who == null ? null : Bukkit.getPlayer(who);
        if (p != null && seat != null && seat.getPassengers().contains(p)) seat.removePassenger(p);
        if (p != null && couldFly) p.setAllowFlight(true);
        couldFly = false;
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
        stick = null;
        buttons[0] = null;
        buttons[1] = null;
        sign = null;
        best = null;
        state = State.IDLE;
        player = null;
    }
}
