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
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckyarcade.core.Aim;
import sh.aki.luckyarcade.core.Tickets;

/**
 * A shooting gallery: a booth with three rows of targets sliding left and right behind a counter. Pay at the counter,
 * then left-click to shoot where you look. The bottom row is 1 point, the middle 2, the top (small and fast) 3; a
 * golden target now and then is 5. The round ends when the shots or the time run out.
 */
final class ShootingGallery extends Machine {
    static final String GAME = "shooting";
    private static final float COUNTER_Z = 0.35f;
    private static final float COUNTER_TOP = 1.0f;
    private static final float LANE_Z = -2.3f;
    private static final float HALF_RANGE = 1.15f;
    /** Height, size, speed (blocks a tick) and points of each row, bottom first. */
    private static final float[] ROW_Y = {1.1f, 1.65f, 2.2f};
    private static final float[] ROW_SIZE = {0.42f, 0.34f, 0.26f};
    /** Length of the stick between a rail and its target. */
    private static final float STICK = 0.12f;
    private static final float[] ROW_SPEED = {0.025f, 0.035f, 0.05f};
    private static final int[] ROW_POINTS = {1, 2, 3};
    private static final String[] ROW_MODEL = {"shooting_duck", "shooting_ring", "shooting_star"};
    private static final int PER_ROW = 3;
    private static final int GOLD_POINTS = 5;
    /** Ticks between shots. */
    private static final int RELOAD = 6;

    private enum State { IDLE, PLAYING, OVER }

    private final class Target {
        final int row;
        final float offset;
        /** The plain block, for players without the pack, and the drawn plate, for players with it. */
        BlockDisplay face;
        ItemDisplay plate;
        BlockDisplay stick;
        int downUntil;
        boolean golden;
        float x;

        Target(int row, float offset) {
            this.row = row;
            this.offset = offset;
        }

        float size() {
            return ROW_SIZE[row];
        }

        String model() {
            return golden ? "shooting_gold" : ROW_MODEL[row];
        }
    }

    private final List<Target> targets = new ArrayList<>();
    private TextDisplay board;
    private TextDisplay best;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    private int endTick;
    private int shots;
    private int score;
    private int lastShot;
    private int tick;
    private boolean watched;
    private BukkitTask task;

    ShootingGallery(UUID id, String world, int x, int y, int z, int facing) {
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
        // The counter, and the booth behind it.
        return List.of(new Solid(-1.6f, 0.15f, 1.6f, 0.55f, 0, 1), new Solid(-1.6f, -2.75f, 1.6f, 0.1f, 0, 3));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        // The booth from the pack: curtain, striped awning and its sign, shelves with rails, the counter.
        model(plugin, at, "shooting_booth", new Vector3f(0, 1.5f, -1.2f), 2, new Quaternionf());
        // Two cork guns lying on their sides across the counter, muzzles towards the middle, so they show from the front.
        for (float gx : new float[] {-0.75f, 0.75f}) {
            model(plugin, at, "shooting_gun", new Vector3f(gx, COUNTER_TOP + 0.037f, COUNTER_Z), 1,
                    new Quaternionf().rotationY(gx < 0 ? -1.1f : 1.1f).rotateZ((float) Math.PI / 2));
        }
        // Without the pack: blocks.
        // Counter.
        plain(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, COUNTER_TOP / 2, COUNTER_Z), new Vector3f(3.2f, COUNTER_TOP, 0.4f));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, COUNTER_TOP - 0.03f, COUNTER_Z), new Vector3f(3.26f, 0.06f, 0.46f));
        for (int i = -3; i <= 3; i++) {
            plain(plugin, at, i % 2 == 0 ? Material.WHITE_CONCRETE : Material.RED_CONCRETE, new Vector3f(i * 0.44f, 0.5f, COUNTER_Z + 0.205f),
                    new Vector3f(0.44f, 0.8f, 0.01f));
        }
        // Booth: back wall, side walls, floor, an awning with stripes.
        plain(plugin, at, Material.GREEN_TERRACOTTA, new Vector3f(0, 1.4f, -2.7f), new Vector3f(3.2f, 2.8f, 0.1f));
        plain(plugin, at, Material.SPRUCE_PLANKS, new Vector3f(-1.6f, 1.4f, -1.3f), new Vector3f(0.1f, 2.8f, 2.9f));
        plain(plugin, at, Material.SPRUCE_PLANKS, new Vector3f(1.6f, 1.4f, -1.3f), new Vector3f(0.1f, 2.8f, 2.9f));
        plain(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.275f, -1.3f), new Vector3f(3.1f, 0.55f, 2.8f));
        for (int i = 0; i < 8; i++) {
            plain(plugin, at, i % 2 == 0 ? Material.RED_WOOL : Material.WHITE_WOOL, new Vector3f(-1.4f + i * 0.4f, 2.85f, -1.2f),
                    new Vector3f(0.4f, 0.1f, 3.1f));
        }
        // A rail under each row.
        for (int r = 0; r < 3; r++) {
            plain(plugin, at, Material.POLISHED_BLACKSTONE, new Vector3f(0, ROW_Y[r] - ROW_SIZE[r] / 2 - STICK - 0.02f, LANE_Z + 0.1f),
                    new Vector3f(3.0f, 0.05f, 0.12f));
            for (int i = 0; i < PER_ROW; i++) {
                Target t = new Target(r, i * (2 * HALF_RANGE / PER_ROW));
                float s = t.size();
                t.stick = block(plugin, at, Material.STRIPPED_OAK_WOOD, new Vector3f(0, ROW_Y[r] - s / 2 - STICK / 2, LANE_Z), new Vector3f(0.04f, STICK, 0.04f));
                t.face = plain(plugin, at, Material.TARGET, new Vector3f(0, ROW_Y[r], LANE_Z), new Vector3f(s, s, 0.06f));
                t.face.setTeleportDuration(0);
                t.plate = model(plugin, at, t.model(), new Vector3f(0, ROW_Y[r] - s / 2, LANE_Z), s, new Quaternionf());
                targets.add(t);
            }
        }
        // Clicks on the counter start a round.
        for (int i = -1; i <= 1; i++) clickable(plugin, at(w, i * 1.05f, 0.1f, COUNTER_Z + 0.1f), 0.5f, COUNTER_TOP);
        // Price and score on the board hanging under the awning.
        board = text(plugin, at(w, 0, 2.17f, COUNTER_Z + 0.16f), 0.4f);
        board.setBillboard(Display.Billboard.FIXED);
        board.setTransformation(item(new Vector3f(), 0.4f));
        board.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        board.setShadowed(true);
        // The sign over the awning: the game's name, big, and the best score of the week under it.
        TextDisplay title = text(plugin, at(w, 0, 3.15f, 0.51f), 0.7f);
        title.setBillboard(Display.Billboard.FIXED);
        title.setTransformation(item(new Vector3f(), 0.7f));
        title.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        title.setShadowed(true);
        title.text(MiniText.of("<gold><b>" + sign(plugin, "game.shooting")));
        best = text(plugin, at(w, 0, 2.96f, 0.51f), 0.3f);
        best.setBillboard(Display.Billboard.FIXED);
        best.setTransformation(item(new Vector3f(), 0.3f));
        best.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        best.setShadowed(true);
        place(0);
        showIdle(plugin);
        // The targets move all the time, so the booth looks alive.
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        board.text(MiniText.of(sign(plugin, "sign.shooting.idle", "price", plugin.format(plugin.settings().shooting().price()),
                "shots", plugin.settings().shooting().shots())));
        var top = plugin.book().top(GAME, true, 1);
        best.text(MiniText.of(top.isEmpty() ? sign(plugin, "sign.best.none")
                : sign(plugin, "sign.best", "name", MiniText.escape(top.get(0).name()), "score", top.get(0).score())));
    }

    /** Where a target is along its rail at tick {@code t}: each row goes back and forth, the middle one the other way. */
    private float position(Target target, int t) {
        float span = 2 * HALF_RANGE;
        float travel = (target.offset + ROW_SPEED[target.row] * t) % (2 * span);
        float along = travel < span ? travel : 2 * span - travel;
        float x = -HALF_RANGE + along;
        return target.row == 1 ? -x : x;
    }

    private void place(int t) {
        for (Target target : targets) {
            target.x = position(target, t);
            float s = target.size();
            boolean down = target.downUntil > Bukkit.getCurrentTick();
            Vector3f c = new Vector3f(target.x, ROW_Y[target.row], LANE_Z);
            // A hit target lies down backwards on its stick.
            var face = down ? box(c, new Vector3f(s, s, 0.06f), new Vector3f(target.x, ROW_Y[target.row] - s / 2, LANE_Z), (float) -Math.PI / 2)
                    : box(c, new Vector3f(s, s, 0.06f), null, 0);
            glide(target.face, face, 2);
            // The drawn plate turns on its hinge at the bottom.
            Vector3f hinge = new Vector3f(target.x, ROW_Y[target.row] - s / 2, LANE_Z);
            glide(target.plate, modelAt(hinge, s, new Quaternionf().rotationX(down ? (float) -Math.PI / 2 : 0)), 2);
            glide(target.stick, box(new Vector3f(target.x, ROW_Y[target.row] - s / 2 - STICK / 2, LANE_Z), new Vector3f(0.04f, STICK, 0.04f), null, 0), 2);
        }
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        tick++;
        World w = board.getWorld();
        int now = Bukkit.getCurrentTick();
        // Only move while someone is near enough to see.
        if (tick % 20 == 1) watched = !w.getNearbyPlayers(base(w), 24).isEmpty();
        if (watched || state == State.PLAYING) place(tick);
        for (Target t : targets) {
            if (t.golden && t.downUntil <= now && ThreadLocalRandom.current().nextInt(120) == 0) setGolden(plugin, t, false);
        }
        if (state != State.PLAYING) return;
        Player p = Bukkit.getPlayer(player);
        if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(at(w, 0, 0, COUNTER_Z + 1)) > 3.5 * 3.5) {
            end(plugin);
            return;
        }
        if (now >= endTick || shots <= 0 && now - lastShot > 10) {
            end(plugin);
            return;
        }
        if (ThreadLocalRandom.current().nextInt(100) == 0) {
            Target t = targets.get(ThreadLocalRandom.current().nextInt(targets.size()));
            if (!t.golden && t.downUntil <= now) setGolden(plugin, t, true);
        }
        if (tick % 4 == 0) status(plugin);
    }

    private void setGolden(LuckyArcadePlugin plugin, Target t, boolean golden) {
        t.golden = golden;
        t.face.setBlock((golden ? Material.GOLD_BLOCK : Material.TARGET).createBlockData());
        if (t.plate != null && t.plate.isValid()) t.plate.setItemStack(plugin.model(t.model()));
    }

    private void status(LuckyArcadePlugin plugin) {
        int left = Math.max(0, (endTick - Bukkit.getCurrentTick() + 19) / 20);
        board.text(MiniText.of(sign(plugin, "sign.shooting.playing", "score", score, "shots", shots, "seconds", left)));
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state == State.PLAYING && p.getUniqueId().equals(player)) {
            shoot(plugin, p);
            return;
        }
        start(plugin, p);
    }

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        // While playing, any right-click is a shot; otherwise one on the counter (the barrier on top of it) pays.
        if (state == State.PLAYING && p.getUniqueId().equals(player)) {
            shoot(plugin, p);
            return;
        }
        double[][] eye = eyeInFrame(p);
        double along = Aim.hit(eye[0], eye[1], new double[] {0, COUNTER_TOP / 2, COUNTER_Z}, new double[] {1.65, COUNTER_TOP / 2 + 0.05, 0.3});
        if (along >= 0 && along < 5) start(plugin, p);
    }

    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        // Only a right-click starts a paid round; a left-click is a shot.
        if (state == State.PLAYING && p.getUniqueId().equals(player)) shoot(plugin, p);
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
        if (!plugin.charge(p, plugin.settings().shooting().price())) return;
        player = p.getUniqueId();
        playerName = p.getName();
        score = 0;
        shots = plugin.settings().shooting().shots();
        endTick = Bukkit.getCurrentTick() + plugin.settings().shooting().seconds() * 20;
        lastShot = Bukkit.getCurrentTick();
        state = State.PLAYING;
        plugin.lang().send(p, "shooting.start", Lang.tag("shots", shots), Lang.tag("seconds", plugin.settings().shooting().seconds()));
        World w = p.getWorld();
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
        status(plugin);
    }

    /** A shot where {@code p} looks: the nearest standing target the line passes through. */
    void shoot(LuckyArcadePlugin plugin, Player p) {
        if (state != State.PLAYING || !p.getUniqueId().equals(player)) return;
        int now = Bukkit.getCurrentTick();
        if (now - lastShot < RELOAD || shots <= 0) return;
        lastShot = now;
        shots--;
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection();
        double[] o = {eye.getX(), eye.getY(), eye.getZ()};
        double[] dir = {d.getX(), d.getY(), d.getZ()};
        Target hit = null;
        double nearest = Double.MAX_VALUE;
        boolean sideways = facing % 180 != 0;
        for (Target t : targets) {
            if (t.downUntil > now) continue;
            // Where the player saw it when they shot: their lag, and the tick or two the glide trails behind.
            Location c = at(w, position(t, tick - lag(p) - 1), ROW_Y[t.row], LANE_Z);
            double half = t.size() / 2;
            double[] h = sideways ? new double[] {0.05, half, half} : new double[] {half, half, 0.05};
            double along = Aim.hit(o, dir, new double[] {c.getX(), c.getY(), c.getZ()}, h);
            if (along >= 0 && along < nearest) {
                nearest = along;
                hit = t;
            }
        }
        w.playSound(eye, Sound.ENTITY_SNOWBALL_THROW, 0.8f, 1.6f);
        w.playSound(eye, Sound.BLOCK_NOTE_BLOCK_SNARE, 0.6f, 1.8f);
        double reach = hit != null ? nearest : 6;
        for (double s = 0.6; s < reach; s += 0.5) {
            w.spawnParticle(Particle.CRIT, eye.clone().add(d.clone().multiply(s)), 1, 0, 0, 0, 0);
        }
        cork(plugin, eye.clone().add(d.clone().multiply(0.7)), d, reach - 0.7);
        if (hit != null) {
            int points = hit.golden ? GOLD_POINTS : ROW_POINTS[hit.row];
            score += points;
            hit.downUntil = now + 40;
            if (hit.golden) setGolden(plugin, hit, false);
            Location at = at(w, hit.x, ROW_Y[hit.row], LANE_Z + 0.1f);
            w.playSound(at, Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1.2f);
            w.spawnParticle(Particle.WAX_ON, at, 6, 0.1, 0.1, 0.05, 0);
            popText(plugin, at(w, hit.x, ROW_Y[hit.row] + 0.35f, LANE_Z + 0.2f), "<gold><b>+" + points, 0.6f);
            TextDisplay last = (TextDisplay) parts.get(parts.size() - 1);
            later(plugin, () -> {
                if (last.isValid()) last.remove();
                parts.remove(last);
            }, 20);
        }
        status(plugin);
    }

    /** A cork from the pack flying from {@code from} along {@code dir} for {@code length} blocks, then gone. */
    private void cork(LuckyArcadePlugin plugin, Location from, Vector dir, double length) {
        if (length <= 0) return;
        Location at = from.clone();
        at.setYaw(0);
        at.setPitch(0);
        ItemDisplay c = plugin.looks().packOnly(at.getWorld().spawn(at, ItemDisplay.class, i -> {
            prepare(plugin, i);
            i.setItemStack(plugin.model("shooting_cork"));
            i.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        }));
        Vector3f to = new Vector3f((float) (dir.getX() * length), (float) (dir.getY() * length), (float) (dir.getZ() * length));
        later(plugin, () -> {
            if (c.isValid()) glide(c, new org.bukkit.util.Transformation(to, new Quaternionf(), new Vector3f(1), new Quaternionf()),
                    Math.max(2, (int) Math.round(length / 1.2)));
        }, 1);
        later(plugin, () -> {
            if (c.isValid()) c.remove();
        }, 2 + Math.max(2, (int) Math.round(length / 1.2)));
    }

    private void end(LuckyArcadePlugin plugin) {
        if (state != State.PLAYING) return;
        state = State.OVER;
        long tickets = Tickets.forScore(score, plugin.settings().shooting().ticketsPerPoint());
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, score, tickets);
        if (spawned()) {
            World w = board.getWorld();
            board.text(MiniText.of(sign(plugin, "sign.shooting.over", "score", score, "tickets", tickets)));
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
        targets.clear();
        board = null;
        best = null;
    }
}
