package sh.aki.luckyarcade.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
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
import sh.aki.luckyarcade.core.Tickets;

/**
 * Basketball: a lane with nets on both sides and a hoop at the far end. Pay at the front, then click to throw a ball
 * where you look: looking higher throws a higher arc. A basket is 2 points; in the last stretch the hoop slides left
 * and right and a basket is 3. Balls roll back down the lane.
 */
final class BasketMachine extends Machine {
    static final String GAME = "basket";
    // The cabinet, as in tools/draw-basket.py.
    private static final float HALF = 0.95f;
    private static final float FRONT = 0.45f;
    private static final float BACK = -3.25f;
    private static final float LANE = 0.85f;
    private static final float NET_TOP = 2.35f;
    /** The rim's centre, its radius, and the backboard's face behind it. */
    private static final float HOOP_Y = 2.15f;
    private static final float HOOP_Z = BACK + 0.05f + 0.04f + 0.27f;
    private static final float RIM_R = 0.23f;
    private static final float BOARD_Z = HOOP_Z - 0.27f;
    private static final float BOARD_HALF = 0.5f;
    private static final float BOARD_LOW = HOOP_Y - 0.2f;
    private static final float BOARD_HIGH = HOOP_Y + 0.5f;
    private static final float BALL_R = 0.12f;
    /** Throw speed (blocks a tick) and gravity (blocks a tick, each tick). */
    private static final float SPEED = 0.43f;
    private static final float GRAVITY = 0.035f;
    /** Ticks between throws. */
    private static final int RELOAD = 7;
    /** How far the hoop slides each way at the end, and the ticks for one trip there and back. */
    private static final float SLIDE = 0.4f;
    /** Ticks for one trip there and back: slow at the start, quicker as time runs out, quickest at the end. */
    private static final int SLIDE_SLOW = 120;
    private static final int SLIDE_FAST = 60;
    private static final int SLIDE_LAST = 34;
    private static final int POINTS = 2;
    private static final int LATE_POINTS = 3;

    private enum State { IDLE, PLAYING, OVER }

    /** After the buzzer, how long a ball still in the air may take to go in. */
    private static final int BUZZER_GRACE = 50;

    private static final class Ball {
        final Vector3f p;
        final Vector3f v;
        ItemDisplay look;
        BlockDisplay plain;
        boolean scored;
        int bounces;
        int age;
        boolean rolling;

        Ball(Vector3f p, Vector3f v) {
            this.p = p;
            this.v = v;
        }
    }

    private final List<Ball> balls = new ArrayList<>();
    private ItemDisplay hoop;
    /** Blocks for players without the pack: board, and four bars for the rim. */
    private final List<BlockDisplay> plainHoop = new ArrayList<>();
    private TextDisplay board;
    private TextDisplay best;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    private int startTick;
    private int endTick;
    private int slideFrom;
    /** Where the hoop is in its sliding, in turns, and a second slower sway mixed in so its path doesn't repeat. */
    private double phase;
    private double sway;
    private double swayRate = 1.0 / 97;
    private boolean watched;
    private boolean slideTold;
    private int score;
    private int lastThrow;
    private float hoopX;
    private BukkitTask task;

    BasketMachine(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return GAME;
    }

    @Override
    boolean spawned() {
        return board != null && board.isValid();
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-1.0f, -3.3f, 1.0f, 0.45f, 0, 4));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        model(plugin, at, "basket_cabinet", new Vector3f(0, 1.5f, -1.4f), 2, new Quaternionf());
        hoop = model(plugin, at, "basket_hoop", new Vector3f(0, HOOP_Y, HOOP_Z), 1, new Quaternionf());
        // Without the pack: blocks.
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, LANE / 2, (FRONT + BACK) / 2), new Vector3f(2 * HALF, LANE, FRONT - BACK));
        plain(plugin, at, Material.ORANGE_CONCRETE, new Vector3f(0, LANE + 0.06f, FRONT - 0.03f), new Vector3f(2 * HALF, 0.12f, 0.06f));
        for (float x : new float[] {-HALF, HALF}) {
            plain(plugin, at, Material.BLACK_STAINED_GLASS_PANE, new Vector3f(x, (LANE + NET_TOP) / 2, (BACK + FRONT - 0.3f) / 2),
                    new Vector3f(0.02f, NET_TOP - LANE, FRONT - 0.3f - BACK));
        }
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, (LANE + 3.1f) / 2, BACK), new Vector3f(2 * HALF + 0.1f, 3.1f - LANE, 0.1f));
        plain(plugin, at, Material.ORANGE_CONCRETE, new Vector3f(0, 3.35f, BACK + 0.02f), new Vector3f(2 * HALF + 0.2f, 0.5f, 0.1f));
        plainHoop.clear();
        for (int i = 0; i < 5; i++) {
            BlockDisplay b = plain(plugin, at, i == 0 ? Material.WHITE_CONCRETE : Material.ORANGE_CONCRETE, new Vector3f(), new Vector3f(0.1f));
            b.setTeleportDuration(0);
            plainHoop.add(b);
        }
        hoopX = 0;
        placeHoop(0);
        // Clicks on the front start a round.
        for (int i = -1; i <= 1; i++) clickable(plugin, at(w, i * 0.6f, 0.1f, FRONT + 0.1f), 0.6f, 1.1f);
        // A wide box over the lane, so a click while looking at the hoop is caught too.
        clickable(plugin, at(w, 0, LANE, -1.2f), 1.8f, 2.0f);
        board = text(plugin, at(w, 0, 2.82f, BACK + 0.07f), 0.42f);
        board.setBillboard(Display.Billboard.FIXED);
        board.setTransformation(item(new Vector3f(), 0.42f));
        board.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        board.setShadowed(true);
        TextDisplay title = text(plugin, at(w, 0, 3.26f, BACK + 0.1f), 0.7f);
        title.setBillboard(Display.Billboard.FIXED);
        title.setTransformation(item(new Vector3f(), 0.7f));
        title.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        title.setShadowed(true);
        title.text(MiniText.of("<gold><b>" + sign(plugin, "game.basket")));
        best = text(plugin, at(w, 0, 3.75f, BACK + 0.1f), 0.4f);
        showIdle(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    /** Puts the hoop (and the blocks standing in for it) at {@link #hoopX}, gliding over {@code ticks}. */
    private void placeHoop(int ticks) {
        if (hoop != null && hoop.isValid()) glide(hoop, modelAt(new Vector3f(hoopX, HOOP_Y, HOOP_Z), 1, new Quaternionf()), ticks);
        if (plainHoop.size() < 5) return;
        float cz = HOOP_Z;
        glide(plainHoop.get(0), box(new Vector3f(hoopX, (BOARD_LOW + BOARD_HIGH) / 2, BOARD_Z - 0.02f),
                new Vector3f(2 * BOARD_HALF, BOARD_HIGH - BOARD_LOW, 0.04f), null, 0), ticks);
        glide(plainHoop.get(1), box(new Vector3f(hoopX - RIM_R, HOOP_Y, cz), new Vector3f(0.04f, 0.04f, 2 * RIM_R), null, 0), ticks);
        glide(plainHoop.get(2), box(new Vector3f(hoopX + RIM_R, HOOP_Y, cz), new Vector3f(0.04f, 0.04f, 2 * RIM_R), null, 0), ticks);
        glide(plainHoop.get(3), box(new Vector3f(hoopX, HOOP_Y, cz - RIM_R), new Vector3f(2 * RIM_R, 0.04f, 0.04f), null, 0), ticks);
        glide(plainHoop.get(4), box(new Vector3f(hoopX, HOOP_Y, cz + RIM_R), new Vector3f(2 * RIM_R, 0.04f, 0.04f), null, 0), ticks);
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        board.text(MiniText.of(sign(plugin, "sign.basket.idle", "price", plugin.format(plugin.settings().basket().price()),
                "seconds", plugin.settings().basket().seconds())));
        var top = plugin.book().top(GAME, true, 1);
        best.text(MiniText.of(top.isEmpty() ? sign(plugin, "sign.best.none")
                : sign(plugin, "sign.best", "name", MiniText.escape(top.get(0).name()), "score", top.get(0).score())));
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        World w = board.getWorld();
        int now = Bukkit.getCurrentTick();
        for (Ball b : new ArrayList<>(balls)) fly(plugin, w, b);
        if (state != State.PLAYING) {
            // Before a game the hoop slides slowly too, while someone is near enough to see.
            if (now % 20 == 0) watched = !w.getNearbyPlayers(base(w), 24).isEmpty();
            if (watched) slide(SLIDE_SLOW);
            return;
        }
        Player p = Bukkit.getPlayer(player);
        if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(at(w, 0, 0, FRONT + 1)) > 3.5 * 3.5) {
            end(plugin);
            return;
        }
        if (now >= endTick) {
            // The buzzer: no more throws, but a ball already in the air still counts if it goes in.
            boolean inAir = balls.stream().anyMatch(b -> !b.rolling && !b.scored);
            if (!inAir || now >= endTick + BUZZER_GRACE) {
                end(plugin);
                return;
            }
        }
        if (now >= slideFrom && !slideTold) {
            slideTold = true;
            plugin.lang().send(p, "basket.slide");
            w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
        }
        // The hoop slides all the time, so aiming once isn't enough: slowly at first, quicker towards the end.
        float done = (float) (now - startTick) / Math.max(1, slideFrom - startTick);
        int trip = now >= slideFrom ? SLIDE_LAST : Math.round(SLIDE_SLOW + (SLIDE_FAST - SLIDE_SLOW) * Math.min(1, done));
        slide(trip);
        if ((now - startTick) % 4 == 0) status(plugin);
    }

    /** Moves the hoop on by one tick of a trip there and back taking {@code trip} ticks. */
    private void slide(int trip) {
        phase += 1.0 / trip;
        sway += swayRate;
        hoopX = (float) (SLIDE * (0.75 * Math.sin(2 * Math.PI * phase) + 0.25 * Math.sin(2 * Math.PI * sway)));
        placeHoop(1);
    }

    private void status(LuckyArcadePlugin plugin) {
        int left = Math.max(0, (endTick - Bukkit.getCurrentTick() + 19) / 20);
        board.text(MiniText.of(sign(plugin, "sign.basket.playing", "score", score, "seconds", left)));
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (playing(p)) throwBall(plugin, p);
        else start(plugin, p);
    }

    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (playing(p)) throwBall(plugin, p);
    }

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        use(plugin, p, null);
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        if (state == State.PLAYING) {
            if (!p.getUniqueId().equals(player)) plugin.lang().send(p, "busy", Lang.tag("name", playerName));
            return;
        }
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (!plugin.charge(p, plugin.settings().basket().price())) return;
        int seconds = plugin.settings().basket().seconds();
        int now = Bukkit.getCurrentTick();
        player = p.getUniqueId();
        playerName = p.getName();
        score = 0;
        startTick = now;
        endTick = now + seconds * 20;
        slideFrom = endTick - Math.min(15, seconds / 3) * 20;
        slideTold = false;
        // Carry on from where the hoop is, with a new sway.
        ThreadLocalRandom r = ThreadLocalRandom.current();
        swayRate = 1.0 / (70 + r.nextInt(60));
        lastThrow = 0;
        state = State.PLAYING;
        plugin.lang().send(p, "basket.start", Lang.tag("seconds", seconds));
        plugin.lang().send(p, "basket.start.hint", Lang.tag("late", Math.min(15, seconds / 3)));
        World w = p.getWorld();
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
        status(plugin);
    }

    /** A ball from in front of {@code p}'s eyes, along the look, at the throw speed. */
    void throwBall(LuckyArcadePlugin plugin, Player p) {
        if (!playing(p)) return;
        int now = Bukkit.getCurrentTick();
        if (now - lastThrow < RELOAD || now >= endTick) return;
        lastThrow = now;
        double[][] eye = eyeInFrame(p);
        Vector3f d = new Vector3f((float) eye[1][0], (float) eye[1][1], (float) eye[1][2]).normalize();
        // Only throws towards the hoop; at least a little upwards.
        if (d.z > -0.2f) return;
        if (d.y < 0.05f) d.y = 0.05f;
        d.normalize();
        Vector3f from = new Vector3f((float) eye[0][0], (float) eye[0][1] - 0.2f, (float) eye[0][2]).add(new Vector3f(d).mul(0.5f));
        from.x = Math.max(-HALF + BALL_R, Math.min(HALF - BALL_R, from.x));
        from.z = Math.min(from.z, FRONT + 0.3f);
        Ball b = new Ball(from, new Vector3f(d).mul(SPEED));
        World w = p.getWorld();
        Location at = base(w);
        b.look = model(plugin, at, "basket_ball", from, BALL_R * 2, new Quaternionf());
        b.look.setInterpolationDuration(1);
        b.plain = plain(plugin, at, Material.ORANGE_CONCRETE, from, new Vector3f(BALL_R * 1.6f));
        balls.add(b);
        w.playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.8f, 0.7f);
    }

    /** One tick of a ball: flight with the board, rim, nets and lane, then rolling back to the front. */
    private void fly(LuckyArcadePlugin plugin, World w, Ball b) {
        b.age++;
        if (b.rolling) return;
        if (b.age > 120) {
            gone(b);
            return;
        }
        // Two half steps, so a fast ball doesn't go through the rim.
        for (int s = 0; s < 2; s++) {
            float prevY = b.p.y;
            b.v.y -= GRAVITY / 2;
            b.p.add(new Vector3f(b.v).mul(0.5f));
            // The backboard.
            if (b.v.z < 0 && b.p.z - BALL_R < BOARD_Z && b.p.z > BOARD_Z - 0.2f && Math.abs(b.p.x - hoopX) < BOARD_HALF
                    && b.p.y > BOARD_LOW && b.p.y < BOARD_HIGH) {
                b.p.z = BOARD_Z + BALL_R;
                b.v.z = -b.v.z * 0.5f;
                b.v.x *= 0.8f;
                w.playSound(at(w, b.p.x, b.p.y, b.p.z), Sound.BLOCK_WOOD_HIT, 0.7f, 1.3f);
            }
            // The back wall and the side nets.
            if (b.p.z - BALL_R < BACK + 0.05f && b.v.z < 0) {
                b.p.z = BACK + 0.05f + BALL_R;
                b.v.z = -b.v.z * 0.4f;
            }
            if (Math.abs(b.p.x) > HALF - BALL_R) {
                b.p.x = Math.signum(b.p.x) * (HALF - BALL_R);
                b.v.x = -b.v.x * 0.4f;
            }
            // The rim, as the ball comes down through its height.
            if (prevY >= HOOP_Y && b.p.y < HOOP_Y && b.v.y < 0) {
                float dx = b.p.x - hoopX;
                float dz = b.p.z - HOOP_Z;
                float dist = (float) Math.hypot(dx, dz);
                if (!b.scored && dist < RIM_R - BALL_R * 0.55f) {
                    b.scored = true;
                    // Through the net: slowed and pulled to the middle.
                    b.v.x *= 0.15f;
                    b.v.z *= 0.15f;
                    b.v.y *= 0.6f;
                    b.p.x = hoopX + dx * 0.5f;
                    b.p.z = HOOP_Z + dz * 0.5f;
                    basket(plugin, w);
                } else if (dist < RIM_R + BALL_R && b.bounces < 4) {
                    b.bounces++;
                    float nx = dist > 0.001f ? dx / dist : 0;
                    float nz = dist > 0.001f ? dz / dist : 1;
                    // Inside the ring it bounces in towards the middle (and may still drop in); outside, away.
                    float side = dist < RIM_R ? -1 : 1;
                    float r = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.03f;
                    b.v.x = b.v.x * 0.3f + side * nx * 0.05f + r;
                    b.v.z = b.v.z * 0.3f + side * nz * 0.05f - r;
                    b.v.y = Math.abs(b.v.y) * 0.45f;
                    b.p.y = HOOP_Y + 0.01f;
                    w.playSound(at(w, b.p.x, b.p.y, b.p.z), Sound.BLOCK_CHAIN_HIT, 1f, 1.4f);
                }
            }
            if (b.p.y - BALL_R <= LANE) {
                b.p.y = LANE + BALL_R;
                roll(plugin, w, b);
                return;
            }
        }
        show(b, 1);
    }

    private void show(Ball b, int ticks) {
        if (b.look != null && b.look.isValid()) glide(b.look, modelAt(new Vector3f(b.p), BALL_R * 2, new Quaternionf()), ticks);
        if (b.plain != null && b.plain.isValid()) glide(b.plain, box(new Vector3f(b.p), new Vector3f(BALL_R * 1.6f), null, 0), ticks);
    }

    /** On the lane: a little bounce, then down the slope to the front, and gone. */
    private void roll(LuckyArcadePlugin plugin, World w, Ball b) {
        b.rolling = true;
        w.playSound(at(w, b.p.x, b.p.y, b.p.z), Sound.BLOCK_WOOL_FALL, 0.8f, 0.8f);
        show(b, 1);
        float x = b.p.x;
        int ticks = Math.max(10, Math.round((FRONT - 0.2f - b.p.z) / 0.15f));
        later(plugin, () -> {
            b.p.set(x * 0.7f, LANE + BALL_R, FRONT - 0.2f);
            show(b, ticks);
        }, 2);
        later(plugin, () -> gone(b), ticks + 8);
    }

    private void gone(Ball b) {
        balls.remove(b);
        for (Entity e : new Entity[] {b.look, b.plain}) {
            if (e != null && e.isValid()) e.remove();
            parts.remove(e);
        }
    }

    private void basket(LuckyArcadePlugin plugin, World w) {
        int now = Bukkit.getCurrentTick();
        int points = state == State.PLAYING && now >= slideFrom ? LATE_POINTS : POINTS;
        if (state == State.PLAYING) score += points;
        Location rim = at(w, hoopX, HOOP_Y - 0.15f, HOOP_Z);
        w.playSound(rim, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.3f);
        w.spawnParticle(Particle.WAX_ON, rim, 8, 0.15, 0.1, 0.15, 0);
        if (state != State.PLAYING) return;
        TextDisplay pop = popText(plugin, at(w, hoopX, HOOP_Y + 0.25f, HOOP_Z + 0.3f), "<gold><b>+" + points, 0.7f);
        later(plugin, () -> {
            if (pop.isValid()) pop.remove();
            parts.remove(pop);
        }, 20);
        status(plugin);
    }

    private void end(LuckyArcadePlugin plugin) {
        if (state != State.PLAYING) return;
        state = State.OVER;
        long tickets = Tickets.forScore(score, plugin.settings().basket().ticketsPerPoint());
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, score, tickets);
        if (spawned()) {
            World w = board.getWorld();
            board.text(MiniText.of(sign(plugin, "sign.basket.over", "score", score, "tickets", tickets)));
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
        }
        player = null;
        later(plugin, () -> {
            if (state == State.OVER) {
                state = State.IDLE;
                showIdle(plugin);
            }
        }, 80);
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
        return state == State.PLAYING && p.getUniqueId().equals(player);
    }

    @Override
    protected void cleared() {
        if (task != null) task.cancel();
        task = null;
        balls.clear();
        plainHoop.clear();
        hoop = null;
        board = null;
        best = null;
    }
}
