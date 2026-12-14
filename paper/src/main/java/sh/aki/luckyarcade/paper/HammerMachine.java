package sh.aki.luckyarcade.paper;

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
import sh.aki.luckyarcade.core.Strike;
import sh.aki.luckyarcade.core.Tickets;

/**
 * The hammer game (a high striker): a marker runs along the gauge on the base; click when it is in the lit zone and
 * the mallet comes down on the pad. The puck flies up the tower as high as the strike was good; a perfect strike rings
 * the bell. Three swings, each with a narrower zone and a faster marker.
 */
final class HammerMachine extends Machine {
    static final String GAME = "hammer";
    static final float HALF = 0.6f, BACK = -0.5f, FRONT = 0.1f;
    static final float STEP = 0.18f, PAD_Z = 0.42f;
    static final float GAUGE_Y = 1.3f, GAUGE_CELL = 0.07f;
    static final float LAMP_X = 0.2f, LAMP_Y = 1.62f, LAMP_STEP = 0.11f;
    static final int LAMPS = 20, SWINGS = 3;
    static final float PUCK_LOW = 1.6f, PUCK_TOP = 3.88f, RAIL_Z = -0.06f;
    private static final double[] SPEED = {0.45, 0.6, 0.75};
    private static final double[] ZONE = {3, 2, 1};
    private static final Display.Brightness ON = new Display.Brightness(15, 15);
    private static final Display.Brightness DIM = new Display.Brightness(7, 0);
    private static final Display.Brightness OFF = new Display.Brightness(1, 0);

    private enum State { IDLE, AIM, FLYING, OVER }

    private final BlockDisplay[] gauge = new BlockDisplay[Strike.CELLS];
    /** What each gauge cell shows: its brightness, and whether it is green (in the zone). */
    private final String[] gaugeShown = new String[Strike.CELLS];
    private final BlockDisplay[][] lamps = new BlockDisplay[2][LAMPS];
    private final boolean[] lampOn = new boolean[LAMPS];
    private ItemDisplay puck, mallet;
    private BlockDisplay plainPuck;
    private TextDisplay panel;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    private int swing, total, bells, aimSince, tickNo, zoneFrom, zoneTo;
    private double target;
    private BukkitTask task;

    HammerMachine(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return GAME;
    }

    @Override
    boolean spawned() {
        return panel != null && panel.isValid();
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF, BACK, HALF, FRONT, 0, 4));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        model(plugin, at, "hammer_cabinet", new Vector3f(0, 2.1f, 0), 2, new Quaternionf());
        puck = model(plugin, at, "hammer_puck", new Vector3f(0, PUCK_LOW, RAIL_Z), 1, new Quaternionf());
        mallet = model(plugin, at, "hammer_mallet", new Vector3f(), 0, new Quaternionf());
        mallet(0, 0);
        // Without the pack: a red base, a blue tower, a gold bell, a target on the step.
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, 0.75f, (BACK + FRONT) / 2), new Vector3f(2 * HALF, 1.5f, FRONT - BACK));
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, 2.7f, -0.26f), new Vector3f(0.6f, 2.4f, 0.28f));
        plain(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, 4.06f, -0.26f), new Vector3f(0.34f, 0.2f, 0.34f));
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, STEP / 2, (FRONT + 0.72f) / 2), new Vector3f(0.84f, STEP, 0.72f - FRONT));
        plain(plugin, at, Material.TARGET, new Vector3f(0, STEP + 0.025f, PAD_Z), new Vector3f(0.44f, 0.05f, 0.44f));
        plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, 0.77f, FRONT + 0.005f), new Vector3f(1.0f, 0.7f, 0.01f));
        plainPuck = plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, PUCK_LOW, RAIL_Z), new Vector3f(0.18f, 0.12f, 0.12f));
        for (int k = 0; k < Strike.CELLS; k++) {
            BlockDisplay d = block(plugin, at, Material.RED_CONCRETE,
                    new Vector3f((k - (Strike.CELLS - 1) / 2f) * GAUGE_CELL, GAUGE_Y, FRONT + 0.012f), new Vector3f(GAUGE_CELL - 0.014f, 0.09f, 0.012f));
            d.setBrightness(OFF);
            gauge[k] = d;
            gaugeShown[k] = "off";
        }
        for (int side = 0; side < 2; side++) {
            for (int k = 0; k < LAMPS; k++) {
                Material m = k >= LAMPS - 2 ? Material.RED_CONCRETE : k >= LAMPS - 7 ? Material.ORANGE_CONCRETE : Material.YELLOW_CONCRETE;
                BlockDisplay d = block(plugin, at, m, new Vector3f(side == 0 ? -LAMP_X : LAMP_X, LAMP_Y + (k + 0.5f) * LAMP_STEP, -0.11f),
                        new Vector3f(0.06f, LAMP_STEP - 0.03f, 0.02f));
                d.setBrightness(OFF);
                lamps[side][k] = d;
            }
        }
        java.util.Arrays.fill(lampOn, false);
        clickable(plugin, at(w, 0, 0, PAD_Z), 0.9f, 0.6f);
        clickable(plugin, at(w, 0, 0.6f, 0.35f), 1.2f, 0.9f);
        panel = text(plugin, at(w, 0, 0.62f, FRONT + 0.02f), 0.4f);
        panel.setBillboard(Display.Billboard.FIXED);
        panel.setTransformation(item(new Vector3f(), 0.4f));
        panel.setLineWidth(220);
        panel.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        panel.setShadowed(true);
        showIdle(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        var top = plugin.book().top(GAME, true, 1);
        String best = top.isEmpty() ? sign(plugin, "sign.best.none")
                : sign(plugin, "sign.best", "name", MiniText.escape(top.get(0).name()), "score", top.get(0).score());
        panel.text(MiniText.of(sign(plugin, "sign.hammer.idle", "price", plugin.format(plugin.settings().hammer().price())) + "\n" + best));
    }

    /** The mallet's size: its head is about half a block across. */
    private static final float MALLET = 1.25f;

    /**
     * The mallet, its handle pointing at the player and its head across the pad, turned up by {@code lift} radians about
     * the handle's end (0: the head lying on the pad, as when it is left there).
     */
    private void mallet(float lift, int ticks) {
        Vector3f grip = new Vector3f(0, STEP + 0.05f + 0.21f * MALLET, PAD_Z + 0.67f * MALLET);
        glide(mallet, modelAt(grip, MALLET, new Quaternionf().rotationX(lift)), ticks);
    }

    private void puck(float y, int ticks) {
        puckFrom = puckHeight();
        puckTo = y;
        puckStart = Bukkit.getCurrentTick();
        puckTicks = ticks;
        glide(puck, modelAt(new Vector3f(0, y, RAIL_Z), 1, new Quaternionf()), ticks);
        if (plainPuck != null && plainPuck.isValid()) glide(plainPuck, box(new Vector3f(0, y, RAIL_Z), new Vector3f(0.18f, 0.12f, 0.12f), null, 0), ticks);
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        press(plugin, p);
    }

    /** A left-click strikes but never starts a paid game: one just after a round would start another. */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state != State.IDLE) press(plugin, p);
    }

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        press(plugin, p);
    }

    private void press(LuckyArcadePlugin plugin, Player p) {
        if (state == State.IDLE) {
            start(plugin, p);
        } else if (!p.getUniqueId().equals(player)) {
            if (state != State.OVER) plugin.lang().send(p, "busy", Lang.tag("name", playerName));
        } else if (state == State.AIM && tickNo - aimSince > 4) {
            strike(plugin, p);
        }
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (!plugin.charge(p, plugin.settings().hammer().price())) return;
        player = p.getUniqueId();
        playerName = p.getName();
        swing = 0;
        total = 0;
        bells = 0;
        plugin.lang().send(p, "hammer.start", Lang.tag("swings", SWINGS));
        World w = panel.getWorld();
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        aim(plugin);
    }

    /** A new swing: a zone somewhere on the gauge, the marker running. */
    private void aim(LuckyArcadePlugin plugin) {
        state = State.AIM;
        aimSince = tickNo;
        double zone = ZONE[Math.min(swing, ZONE.length - 1)];
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int half = (int) Math.ceil(zone / 2);
        target = r.nextInt(half + 1, Strike.CELLS - half - 1) + (zone % 2 == 0 ? 0.5 : 0);
        zoneFrom = (int) Math.round(target - (zone - 1) / 2);
        zoneTo = zoneFrom + (int) zone - 1;
        mallet((float) Math.toRadians(120), 6);
        puck(PUCK_LOW, 8);
        panel.text(MiniText.of(sign(plugin, "sign.hammer.playing", "n", swing + 1, "of", SWINGS, "total", total)));
    }

    /** Where the marker is now, or {@code back} ticks ago. */
    private double marker(int back) {
        return Strike.marker(Math.max(0, tickNo - aimSince - back), SPEED[Math.min(swing, SPEED.length - 1)]);
    }

    private double marker() {
        return marker(0);
    }

    private void strike(LuckyArcadePlugin plugin, Player p) {
        // Where the player saw the marker when they clicked.
        double at = marker(lag(p));
        double power = Strike.power(at, target, ZONE[Math.min(swing, ZONE.length - 1)]);
        boolean critical = p.getFallDistance() > 0.05f && !p.isFlying() && !p.isInsideVehicle();
        int points = Strike.points(power, critical);
        boolean bell = power >= 1;
        state = State.FLYING;
        swing++;
        total += points;
        if (bell) bells++;
        World w = panel.getWorld();
        Location pad = at(w, 0, STEP + 0.1f, PAD_Z);
        mallet(0, 2);
        int markerCell = (int) Math.round(at);
        // The marker stays where it was struck.
        for (int k = 0; k < Strike.CELLS; k++) setGauge(k, k == markerCell ? ON : inZone(k) ? DIM : OFF);
        later(plugin, () -> {
            if (!spawned()) return;
            w.playSound(pad, Sound.BLOCK_ANVIL_LAND, 0.6f, 1.4f);
            w.playSound(pad, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.7f);
            w.spawnParticle(Particle.BLOCK, pad, 12, 0.15, 0.02, 0.15, Material.RED_CONCRETE.createBlockData());
            if (critical && !bell) p.sendActionBar(plugin.lang().get(p, "punch.critical"));
            float top = PUCK_LOW + (PUCK_TOP - PUCK_LOW) * (points / 100f);
            int up = 4 + Math.round(10 * points / 100f);
            puck(top, up);
            w.playSound(base(w), Sound.BLOCK_PISTON_EXTEND, 0.7f, 1.6f);
            later(plugin, () -> {
                if (!spawned()) return;
                Location bellAt = at(w, 0, 4.0f, -0.26f);
                if (bell) {
                    w.playSound(bellAt, Sound.BLOCK_BELL_USE, 1.5f, 1f);
                    w.playSound(bellAt, Sound.BLOCK_BELL_RESONATE, 1f, 1f);
                    bigWin(bellAt);
                    p.sendActionBar(plugin.lang().get(p, "hammer.bell"));
                } else {
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.5f + points / 100f);
                }
                panel.text(MiniText.of(sign(plugin, "sign.hammer.hit", "points", points, "n", swing, "of", SWINGS, "total", total)));
            }, up);
            later(plugin, () -> puck(PUCK_LOW, 14), up + 16L);
            int done = swing;
            later(plugin, () -> {
                if (state != State.FLYING || player == null || swing != done) return;
                if (swing >= SWINGS) end(plugin);
                else aim(plugin);
            }, up + 40L);
        }, 2);
    }

    private boolean inZone(int k) {
        return k >= zoneFrom && k <= zoneTo;
    }

    private void setGauge(int k, Display.Brightness b) {
        boolean green = b != OFF && inZone(k) && state != State.IDLE;
        String now = (b == ON ? "on" : b == DIM ? "dim" : "off") + (green ? "+" : "");
        if (now.equals(gaugeShown[k])) return;
        gaugeShown[k] = now;
        if (gauge[k] != null && gauge[k].isValid()) {
            gauge[k].setBrightness(b);
            gauge[k].setBlock((green ? Material.LIME_CONCRETE : Material.RED_CONCRETE).createBlockData());
        }
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        tickNo++;
        switch (state) {
            case IDLE -> {
                // The tower's lamps chase upwards; the gauge sweeps.
                int chase = tickNo / 2 % (LAMPS + 6);
                for (int k = 0; k < LAMPS; k++) lamp(k, k <= chase && k > chase - 4);
                int m = (int) Math.round(Strike.marker(tickNo, 0.3));
                for (int k = 0; k < Strike.CELLS; k++) setGauge(k, k == m ? ON : OFF);
            }
            case AIM -> {
                int m = (int) Math.round(marker());
                for (int k = 0; k < Strike.CELLS; k++) setGauge(k, k == m ? ON : inZone(k) ? DIM : OFF);
                for (int k = 0; k < LAMPS; k++) lamp(k, false);
                World w = panel.getWorld();
                Player p = Bukkit.getPlayer(player);
                if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(base(w)) > 6 * 6) {
                    end(plugin);
                } else if (tickNo - aimSince > 20 * 15) {
                    // Too long without a swing: it counts as a miss.
                    swing++;
                    if (swing >= SWINGS) end(plugin);
                    else aim(plugin);
                }
            }
            case FLYING -> {
                // Lamps light up to where the puck is.
                if (puck != null && puck.isValid()) {
                    float y = puckHeight();
                    for (int k = 0; k < LAMPS; k++) lamp(k, LAMP_Y + (k + 0.5f) * LAMP_STEP <= y + 0.02f);
                }
            }
            case OVER -> {}
        }
    }

    /** Where the puck is now, from the glide it is on. */
    private float puckHeight() {
        long since = Bukkit.getCurrentTick() - puckStart;
        float t = puckTicks <= 0 ? 1 : Math.min(1, since / (float) puckTicks);
        return puckFrom + (puckTo - puckFrom) * t;
    }

    /** The puck's last glide, so the lamps can follow it. */
    private float puckFrom = PUCK_LOW, puckTo = PUCK_LOW;
    private int puckStart, puckTicks;

    private void lamp(int k, boolean on) {
        if (lampOn[k] == on) return;
        lampOn[k] = on;
        for (BlockDisplay[] side : lamps) if (side[k] != null && side[k].isValid()) side[k].setBrightness(on ? ON : OFF);
    }

    private void end(LuckyArcadePlugin plugin) {
        if (player == null) return;
        state = State.OVER;
        Settings.Hammer s = plugin.settings().hammer();
        long tickets = Tickets.forScore(total, s.ticketsPerPoint()) + bells * s.bellTickets();
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, total, tickets);
        player = null;
        mallet(0, 6);
        if (spawned()) {
            World w = panel.getWorld();
            panel.text(MiniText.of(sign(plugin, "sign.hammer.over", "total", total, "bells", bells, "tickets", tickets)));
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.1f);
        }
        later(plugin, () -> {
            if (state != State.OVER) return;
            state = State.IDLE;
            puck(PUCK_LOW, 6);
            showIdle(plugin);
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
        return p.getUniqueId().equals(player) && (state == State.AIM || state == State.FLYING);
    }

    @Override
    protected void cleared() {
        if (task != null) task.cancel();
        task = null;
        puck = mallet = null;
        plainPuck = null;
        panel = null;
        java.util.Arrays.fill(gauge, null);
        for (BlockDisplay[] side : lamps) java.util.Arrays.fill(side, null);
        state = State.IDLE;
    }
}
