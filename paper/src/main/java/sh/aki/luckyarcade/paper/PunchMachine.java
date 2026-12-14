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
import sh.aki.luckyarcade.core.Power;
import sh.aki.luckyarcade.core.Tickets;

/**
 * The punching machine: pay, and the pad swings down. Two meters on the column run up and down all the time; punch the
 * pad (left-click) when they are near the top. A jump's critical hit and sprinting add to it. Three punches; the
 * total is the score.
 */
final class PunchMachine extends Machine {
    static final String GAME = "punch";
    static final float HALF = 0.42f, BACK = -0.5f, FRONT = 0.15f;
    static final float FOOT = 0.85f, FOOT_HALF = 0.55f, FOOT_FRONT = 0.32f;
    static final float DIAL_Y = 2.4f, DIAL_Z = 0.22f;
    static final float HINGE_Y = 1.97f, HINGE_Z = 0.22f;
    static final float METER_X = 0.3f, METER_Y = 0.98f, SEG = 0.08f;
    static final int SEGS = 12, PUNCHES = 3;
    /** The meter's run up and down in ticks, by punch: faster each time. */
    private static final int[] PERIOD = {28, 24, 20};
    private static final Display.Brightness ON = new Display.Brightness(15, 15);
    private static final Display.Brightness OFF = new Display.Brightness(1, 0);
    /** Pad angles about its hinge: folded up out of the way, hanging ready, knocked back. */
    private static final float STOWED = (float) Math.toRadians(-80), READY = 0;

    private enum State { IDLE, READY, HIT, OVER }

    private final BlockDisplay[][] meter = new BlockDisplay[2][SEGS];
    private final boolean[] lit = new boolean[SEGS];
    private ItemDisplay pad;
    private BlockDisplay plainPad;
    private TextDisplay dial, sign;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    private int punch, total, readySince, frozenLevel;
    private BukkitTask task;
    private int tickNo;

    PunchMachine(UUID id, String world, int x, int y, int z, int facing) {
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
    protected List<Solid> solids() {
        return List.of(new Solid(-FOOT_HALF, BACK, FOOT_HALF, FOOT_FRONT, 0, 3));
    }

    private static Material segColour(int k) {
        if (k == SEGS - 1) return Material.RED_CONCRETE;
        if (k >= 9) return Material.ORANGE_CONCRETE;
        if (k >= 6) return Material.YELLOW_CONCRETE;
        return Material.LIME_CONCRETE;
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        model(plugin, at, "punch_cabinet", new Vector3f(0, 1.4f, 0), 2, new Quaternionf());
        pad = model(plugin, at, "punch_pad", new Vector3f(0, HINGE_Y, HINGE_Z), 1, new Quaternionf().rotationX(STOWED));
        // Without the pack: a red foot, a dark column, a black dial with a gold rim, a red pad.
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, FOOT / 2, (BACK + FOOT_FRONT) / 2), new Vector3f(2 * FOOT_HALF, FOOT, FOOT_FRONT - BACK));
        plain(plugin, at, Material.GRAY_CONCRETE, new Vector3f(0, (FOOT + 2.02f) / 2, (BACK + FRONT) / 2), new Vector3f(2 * HALF, 2.02f - FOOT, FRONT - BACK));
        plain(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, DIAL_Y, (BACK + DIAL_Z) / 2), new Vector3f(1.06f, 0.82f, DIAL_Z - BACK));
        plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, DIAL_Y, DIAL_Z + 0.005f), new Vector3f(0.9f, 0.66f, 0.01f));
        plainPad = plain(plugin, at, Material.RED_WOOL, new Vector3f(0, HINGE_Y + 0.3f, HINGE_Z + 0.5f), new Vector3f(0.42f, 0.16f, 0.48f));
        for (int side = 0; side < 2; side++) {
            float mx = side == 0 ? -METER_X : METER_X;
            for (int k = 0; k < SEGS; k++) {
                BlockDisplay d = block(plugin, at, segColour(k), new Vector3f(mx, METER_Y + (k + 0.5f) * SEG, FRONT + 0.012f),
                        new Vector3f(0.09f, SEG - 0.016f, 0.012f));
                d.setBrightness(OFF);
                meter[side][k] = d;
            }
        }
        java.util.Arrays.fill(lit, false);
        clickable(plugin, at(w, 0, 1.15f, 0.55f), 0.6f, 0.65f);
        clickable(plugin, at(w, 0, 0.2f, 0.6f), 1.0f, 0.9f);
        dial = text(plugin, at(w, 0, DIAL_Y - 0.1f, DIAL_Z + 0.02f), 1);
        dial.setBillboard(Display.Billboard.FIXED);
        dial.setTransformation(item(new Vector3f(), 1.1f));
        dial.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        dial.setShadowed(true);
        sign = text(plugin, at(w, 0, 3.0f, 0.1f), 0.4f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.setTransformation(item(new Vector3f(), 0.4f));
        sign.setLineWidth(170);
        sign.setBackgroundColor(Color.fromARGB(120, 30, 6, 10));
        showIdle(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        var top = plugin.book().top(GAME, true, 1);
        String best = top.isEmpty() ? sign(plugin, "sign.best.none")
                : sign(plugin, "sign.best", "name", MiniText.escape(top.get(0).name()), "score", top.get(0).score());
        sign.text(MiniText.of(sign(plugin, "sign.punch.idle", "price", plugin.format(plugin.settings().punch().price())) + "\n" + best));
        dial.text(MiniText.of("<yellow><b>000"));
    }

    /** The pad, swung to {@code angle} about its hinge. */
    private void swing(float angle, int ticks) {
        glide(pad, modelAt(new Vector3f(0, HINGE_Y, HINGE_Z), 1, new Quaternionf().rotationX(angle)), ticks);
        if (plainPad != null && plainPad.isValid()) {
            // The plain pad just stands down in front of the column or lies up out of the way.
            boolean down = angle > STOWED / 2;
            glide(plainPad, down ? box(new Vector3f(0, HINGE_Y - 0.5f, HINGE_Z + 0.3f - angle * 0.6f), new Vector3f(0.42f, 0.48f, 0.16f), null, 0)
                    : box(new Vector3f(0, HINGE_Y + 0.1f, HINGE_Z + 0.4f), new Vector3f(0.42f, 0.16f, 0.48f), null, 0), ticks);
        }
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state == State.IDLE) start(plugin, p);
        else if (p.getUniqueId().equals(player)) p.sendActionBar(plugin.lang().get(p, "punch.how"));
        else plugin.lang().send(p, "busy", Lang.tag("name", playerName));
    }

    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        // A left-click never starts a paid game: one just after a round would start another.
        if (state == State.IDLE) return;
        if (!p.getUniqueId().equals(player)) {
            plugin.lang().send(p, "busy", Lang.tag("name", playerName));
            return;
        }
        if (state == State.READY) punch(plugin, p);
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (!plugin.charge(p, plugin.settings().punch().price())) return;
        player = p.getUniqueId();
        playerName = p.getName();
        punch = 0;
        total = 0;
        World w = sign.getWorld();
        swing(READY, 8);
        w.playSound(base(w), Sound.BLOCK_PISTON_EXTEND, 0.8f, 0.8f);
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        plugin.lang().send(p, "punch.start", Lang.tag("punches", PUNCHES));
        state = State.HIT; // until the pad is down
        later(plugin, () -> ready(plugin), 12);
        dial.text(MiniText.of("<yellow><b>000"));
    }

    private void ready(LuckyArcadePlugin plugin) {
        if (state != State.HIT || player == null || !spawned()) return;
        state = State.READY;
        readySince = tickNo;
        sign.text(MiniText.of(sign(plugin, "sign.punch.playing", "n", punch + 1, "of", PUNCHES, "total", total)));
    }

    /** The meter now, or {@code back} ticks ago. */
    private double level(int back) {
        return Power.level(Math.max(0, tickNo - readySince - back), PERIOD[Math.min(punch, PERIOD.length - 1)]);
    }

    private double level() {
        return level(0);
    }

    private void punch(LuckyArcadePlugin plugin, Player p) {
        // Where the player saw the meter when they punched.
        double level = level(lag(p));
        // A jump's critical hit: coming down, as Minecraft counts one.
        boolean critical = p.getFallDistance() > 0.05f && !p.isFlying() && !p.isInsideVehicle();
        boolean sprinting = p.isSprinting();
        int score = Power.score(level, critical, sprinting, ThreadLocalRandom.current().nextDouble(-1, 1));
        state = State.HIT;
        frozenLevel = (int) Math.round(level * SEGS);
        total += score;
        punch++;
        World w = sign.getWorld();
        Location padAt = at(w, 0, HINGE_Y - 0.5f, HINGE_Z + 0.4f);
        // Knocked back harder the harder the punch, then swinging back.
        float back = (float) Math.toRadians(8 + 14 * score / (double) Power.MAX);
        swing(back, 2);
        later(plugin, () -> swing(-back * 0.3f, 5), 3);
        later(plugin, () -> swing(READY, 6), 9);
        w.playSound(padAt, score > 700 ? Sound.ENTITY_PLAYER_ATTACK_CRIT : Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.8f);
        w.playSound(padAt, Sound.BLOCK_WOOL_HIT, 1f, 0.6f);
        w.spawnParticle(critical ? Particle.CRIT : Particle.SWEEP_ATTACK, padAt, critical ? 14 : 1, 0.15, 0.15, 0.1, 0.2);
        if (critical) p.sendActionBar(plugin.lang().get(p, "punch.critical"));
        else if (sprinting) p.sendActionBar(plugin.lang().get(p, "punch.sprint"));
        countUp(plugin, score);
        int done = punch;
        later(plugin, () -> {
            if (state != State.HIT || player == null || punch != done) return;
            if (punch >= PUNCHES) end(plugin);
            else ready(plugin);
        }, 50);
    }

    /** The dial counts up to the score, with a ticking sound, and rings for a big one. */
    private void countUp(LuckyArcadePlugin plugin, int score) {
        World w = sign.getWorld();
        int steps = 16;
        for (int k = 1; k <= steps; k++) {
            int shown = score * k / steps;
            boolean last = k == steps;
            later(plugin, () -> {
                if (!spawned()) return;
                String colour = shown >= 800 ? "<red>" : shown >= 500 ? "<gold>" : "<yellow>";
                dial.text(MiniText.of(colour + "<b>" + String.format("%03d", shown)));
                w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_HAT, 0.4f, 1.2f + shown / 1000f);
                if (last && score >= 800) {
                    bigWin(at(w, 0, 2.9f, 0.4f));
                } else if (last) {
                    w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.6f + score / 800f);
                }
            }, 2L + k);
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
            case IDLE -> showMeter((int) Math.round(Power.level(tickNo, 60) * SEGS * 0.7));
            case READY -> {
                showMeter((int) Math.round(level() * SEGS));
                World w = sign.getWorld();
                Player p = Bukkit.getPlayer(player);
                if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(base(w)) > 6 * 6) {
                    end(plugin);
                } else if (tickNo - readySince > 20 * 15) {
                    // Too long without a punch: it counts as a miss.
                    state = State.HIT;
                    punch++;
                    if (punch >= PUNCHES) end(plugin);
                    else ready(plugin);
                }
            }
            case HIT -> {
                // Held where the punch caught it, blinking.
                showMeter(tickNo / 4 % 2 == 0 ? frozenLevel : 0);
            }
            case OVER -> {}
        }
    }

    private void showMeter(int n) {
        for (int k = 0; k < SEGS; k++) {
            boolean on = k < n;
            if (lit[k] == on) continue;
            lit[k] = on;
            for (BlockDisplay[] col : meter) if (col[k] != null && col[k].isValid()) col[k].setBrightness(on ? ON : OFF);
        }
    }

    private void end(LuckyArcadePlugin plugin) {
        if (player == null) return;
        state = State.OVER;
        long tickets = Tickets.forScore(total, plugin.settings().punch().ticketsPerPoint());
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, total, tickets);
        player = null;
        if (spawned()) {
            World w = sign.getWorld();
            sign.text(MiniText.of(sign(plugin, "sign.punch.over", "total", total, "tickets", tickets)));
            dial.text(MiniText.of("<gold><b>" + total));
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.1f);
        }
        later(plugin, () -> {
            if (state != State.OVER) return;
            swing(STOWED, 10);
            state = State.IDLE;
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
        return p.getUniqueId().equals(player) && state != State.IDLE && state != State.OVER;
    }

    @Override
    protected void cleared() {
        if (task != null) task.cancel();
        task = null;
        pad = null;
        plainPad = null;
        dial = sign = null;
        for (BlockDisplay[] col : meter) java.util.Arrays.fill(col, null);
        state = State.IDLE;
    }
}
