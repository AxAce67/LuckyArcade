package sh.aki.luckyarcade.paper;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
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
import sh.aki.luckyarcade.core.Hockey;

/**
 * Air hockey: a table three blocks long with a player at each end. The mallet follows where its player looks on the
 * table. Pay at either end; someone paying at the other end within a few seconds plays against you, otherwise the
 * machine does. First to so many goals wins.
 */
final class HockeyMachine extends Machine {
    static final String GAME = "hockey";
    static final float SURFACE = 0.86f, END = 1.25f;
    /** Seconds to wait for a second player before the machine takes the other end. */
    private static final int WAIT = 8;
    /** The longest a game lasts, in ticks. */
    private static final int LONGEST = 20 * 180;

    private enum State { IDLE, WAITING, PLAYING, OVER }

    private final UUID[] players = new UUID[2];
    private final String[] names = new String[2];
    private final int[] goals = new int[2];
    private final ItemDisplay[] mallets = new ItemDisplay[2];
    private final BlockDisplay[] plainMallets = new BlockDisplay[2];
    private final double[][] aimAt = new double[2][];
    private ItemDisplay puck;
    private BlockDisplay plainPuck;
    private TextDisplay sign;
    private State state = State.IDLE;
    private Hockey game;
    private int tickNo, since, lastSound;
    private BukkitTask task;

    HockeyMachine(UUID id, String world, int x, int y, int z, int facing) {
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
        // The table itself is low: barriers only up to its top would still stop clicks reaching it, so none above.
        return List.of(new Solid(-0.6f, -1.1f, 0.6f, 1.1f, 0, 1));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        if (game == null) game = new Hockey();
        model(plugin, at, "hockey_table", new Vector3f(0, 0.5f, 0), 1, new Quaternionf());
        puck = model(plugin, at, "hockey_puck", puckAt(), 1, new Quaternionf());
        mallets[0] = model(plugin, at, "hockey_mallet_red", malletAt(0), 1, new Quaternionf());
        mallets[1] = model(plugin, at, "hockey_mallet_blue", malletAt(1), 1, new Quaternionf());
        // Without the pack: a navy table with a white top, red and blue ends.
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, 0.6f, 0), new Vector3f(1.24f, 0.52f, 2.14f));
        plain(plugin, at, Material.WHITE_CONCRETE, new Vector3f(0, SURFACE - 0.005f, 0), new Vector3f(1.1f, 0.01f, 2.0f));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, SURFACE + 0.03f, 1.035f), new Vector3f(1.24f, 0.06f, 0.07f));
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, SURFACE + 0.03f, -1.035f), new Vector3f(1.24f, 0.06f, 0.07f));
        plainPuck = plain(plugin, at, Material.ORANGE_CONCRETE, puckAt().add(0, 0.011f, 0), new Vector3f(0.13f, 0.022f, 0.13f));
        plainMallets[0] = plain(plugin, at, Material.RED_CONCRETE, malletAt(0).add(0, 0.04f, 0), new Vector3f(0.2f, 0.08f, 0.2f));
        plainMallets[1] = plain(plugin, at, Material.BLUE_CONCRETE, malletAt(1).add(0, 0.04f, 0), new Vector3f(0.2f, 0.08f, 0.2f));
        // A place to click at each end, and along the sides.
        clickable(plugin, at(w, 0, 0, END - 0.1f), 1.3f, 1.0f);
        clickable(plugin, at(w, 0, 0, -END + 0.1f), 1.3f, 1.0f);
        sign = text(plugin, at(w, 0, 1.7f, 0), 0.45f);
        sign.setBillboard(Display.Billboard.VERTICAL);
        sign.setLineWidth(200);
        showSign(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    private Vector3f puckAt() {
        return new Vector3f((float) game.puckX(), SURFACE, (float) game.puckZ());
    }

    private Vector3f malletAt(int s) {
        return new Vector3f((float) game.malletX(s), SURFACE, (float) game.malletZ(s));
    }

    private String name(LuckyArcadePlugin plugin, int s) {
        if (players[s] == null) return sign(plugin, "hockey.cpu");
        return MiniText.escape(names[s]);
    }

    private void showSign(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        String text = switch (state) {
            case IDLE -> sign(plugin, "sign.hockey.idle", "price", plugin.format(plugin.settings().hockey().price()),
                    "goals", plugin.settings().hockey().goals());
            case WAITING -> sign(plugin, "sign.hockey.waiting", "name", name(plugin, players[0] != null ? 0 : 1),
                    "seconds", Math.max(0, WAIT - (tickNo - since) / 20));
            case PLAYING, OVER -> sign(plugin, "sign.hockey.score", "home", name(plugin, 0), "away", name(plugin, 1),
                    "hs", goals[0], "as", goals[1]);
        };
        sign.text(MiniText.of(text));
    }

    /** The end a player is at: 0 the +z (red) end, 1 the -z (blue) end. */
    private int endOf(Player p) {
        return eyeInFrame(p)[0][2] >= 0 ? 0 : 1;
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        join(plugin, p);
    }

    /** Only a right-click pays and joins. */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {}

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        join(plugin, p);
    }

    private void join(LuckyArcadePlugin plugin, Player p) {
        int side = endOf(p);
        if (state == State.PLAYING || state == State.OVER) {
            if (!p.getUniqueId().equals(players[0]) && !p.getUniqueId().equals(players[1])) {
                plugin.lang().send(p, "busy", Lang.tag("name", names[players[0] != null ? 0 : 1]));
            }
            return;
        }
        if (state == State.WAITING) {
            if (p.getUniqueId().equals(players[0]) || p.getUniqueId().equals(players[1])) {
                // The one waiting clicks again: play the machine now.
                begin(plugin);
                return;
            }
            if (players[side] != null) side = 1 - side;
        }
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (!plugin.charge(p, plugin.settings().hockey().price())) return;
        players[side] = p.getUniqueId();
        names[side] = p.getName();
        World w = sign.getWorld();
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        if (state == State.IDLE) {
            state = State.WAITING;
            since = tickNo;
            plugin.lang().send(p, "hockey.waiting", Lang.tag("seconds", WAIT));
            showSign(plugin);
        } else {
            begin(plugin);
        }
    }

    private void begin(LuckyArcadePlugin plugin) {
        state = State.PLAYING;
        since = tickNo;
        goals[0] = goals[1] = 0;
        game = new Hockey();
        // The one who paid first serves.
        game.serve(players[0] != null ? 0 : 1);
        aimAt[0] = aimAt[1] = null;
        for (int s = 0; s < 2; s++) {
            Player p = players[s] == null ? null : Bukkit.getPlayer(players[s]);
            if (p != null) {
                plugin.lang().send(p, "hockey.start", Lang.tag("goals", plugin.settings().hockey().goals()),
                        Lang.tag("side", plugin.lang().get(p, s == 0 ? "hockey.red" : "hockey.blue")));
            }
        }
        World w = sign.getWorld();
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
        showSign(plugin);
    }

    /** Where the player looks on the table, in the frame; null when they look above it. */
    private double[] look(Player p) {
        double[][] eye = eyeInFrame(p);
        double[] o = eye[0], d = eye[1];
        if (d[1] > -0.02) return null;
        double t = (SURFACE - o[1]) / d[1];
        return new double[] {o[0] + t * d[0], o[2] + t * d[2]};
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        tickNo++;
        World w = sign.getWorld();
        if (state == State.WAITING) {
            if ((tickNo - since) % 20 == 0) showSign(plugin);
            if (tickNo - since >= WAIT * 20) begin(plugin);
            return;
        }
        if (state != State.PLAYING) return;
        double cpu = 0.055 + 0.008 * (goals[0] + goals[1]);
        for (int s = 0; s < 2; s++) {
            if (players[s] == null) {
                game.computer(s, Math.min(0.13, cpu));
                continue;
            }
            Player p = Bukkit.getPlayer(players[s]);
            if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(at(w, 0, 0, s == 0 ? END : -END)) > 4 * 4) {
                end(plugin, 1 - s);
                return;
            }
            double[] l = look(p);
            if (l != null) aimAt[s] = l;
            if (aimAt[s] != null) game.aim(s, aimAt[s][0], aimAt[s][1]);
        }
        Hockey.Event e = game.step();
        glide(puck, modelAt(puckAt(), 1, new Quaternionf()), 1);
        glide(plainPuck, box(puckAt().add(0, 0.011f, 0), new Vector3f(0.13f, 0.022f, 0.13f), null, 0), 1);
        for (int s = 0; s < 2; s++) {
            glide(mallets[s], modelAt(malletAt(s), 1, new Quaternionf()), 1);
            glide(plainMallets[s], box(malletAt(s).add(0, 0.04f, 0), new Vector3f(0.2f, 0.08f, 0.2f), null, 0), 1);
        }
        Location puckLoc = at(w, (float) game.puckX(), SURFACE, (float) game.puckZ());
        switch (e) {
            case HIT -> {
                if (tickNo - lastSound > 2) w.playSound(puckLoc, Sound.BLOCK_BAMBOO_WOOD_HIT, 1f, 1.4f + (float) game.speed());
                lastSound = tickNo;
            }
            case WALL -> {
                if (tickNo - lastSound > 2) w.playSound(puckLoc, Sound.BLOCK_STONE_HIT, 0.7f, 1.6f);
                lastSound = tickNo;
            }
            case GOAL_0, GOAL_1 -> goal(plugin, e == Hockey.Event.GOAL_0 ? 1 : 0);
            default -> {}
        }
        if (state == State.PLAYING && tickNo - since > LONGEST) end(plugin, goals[0] == goals[1] ? -1 : goals[0] > goals[1] ? 0 : 1);
    }

    /** Side {@code s} scored. */
    private void goal(LuckyArcadePlugin plugin, int s) {
        goals[s]++;
        World w = sign.getWorld();
        Location net = at(w, 0, SURFACE + 0.2f, s == 0 ? -1.0f : 1.0f);
        w.playSound(net, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 0.6f);
        w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
        w.spawnParticle(Particle.FIREWORK, net, 16, 0.2, 0.1, 0.1, 0.05);
        for (int k = 0; k < 2; k++) {
            Player p = players[k] == null ? null : Bukkit.getPlayer(players[k]);
            if (p != null) p.sendActionBar(plugin.lang().get(p, k == s ? "hockey.goal" : "hockey.conceded",
                    Lang.tag("mine", goals[k]), Lang.tag("theirs", goals[1 - k])));
        }
        showSign(plugin);
        if (goals[s] >= plugin.settings().hockey().goals()) end(plugin, s);
    }

    /** Over: {@code winner} is the side that won, -1 for none. Each player gets tickets for their goals, and the winner more. */
    private void end(LuckyArcadePlugin plugin, int winner) {
        if (state != State.PLAYING && state != State.WAITING) return;
        boolean started = state == State.PLAYING;
        state = State.OVER;
        Settings.Hockey s = plugin.settings().hockey();
        for (int k = 0; k < 2; k++) {
            if (players[k] == null) continue;
            if (!started) {
                // Left before it began: the money back.
                Player p = Bukkit.getPlayer(players[k]);
                if (p != null) plugin.refund(p, s.price());
                continue;
            }
            long tickets = Math.round(goals[k] * s.ticketsPerGoal()) + (winner == k ? s.winTickets() : 0);
            plugin.finish(Bukkit.getOfflinePlayer(players[k]), GAME, goals[k], tickets);
        }
        if (spawned()) {
            World w = sign.getWorld();
            if (started) {
                sign.text(MiniText.of(winner < 0 ? sign(plugin, "sign.hockey.draw", "hs", goals[0], "as", goals[1])
                        : sign(plugin, "sign.hockey.won", "name", name(plugin, winner), "hs", goals[0], "as", goals[1])));
                if (winner >= 0 && players[winner] != null) bigWin(at(w, 0, 1.4f, 0));
            }
        }
        players[0] = players[1] = null;
        later(plugin, () -> {
            if (state != State.OVER) return;
            state = State.IDLE;
            game = new Hockey();
            showSign(plugin);
        }, 80);
    }

    @Override
    void finish(LuckyArcadePlugin plugin) {
        end(plugin, -1);
    }

    @Override
    void quit(LuckyArcadePlugin plugin, Player p) {
        for (int k = 0; k < 2; k++) {
            if (p.getUniqueId().equals(players[k])) {
                end(plugin, state == State.PLAYING ? 1 - k : -1);
                return;
            }
        }
    }

    @Override
    boolean playing(Player p) {
        return (state == State.PLAYING || state == State.WAITING) && (p.getUniqueId().equals(players[0]) || p.getUniqueId().equals(players[1]));
    }

    @Override
    protected void cleared() {
        if (task != null) task.cancel();
        task = null;
        puck = null;
        plainPuck = null;
        sign = null;
        java.util.Arrays.fill(mallets, null);
        java.util.Arrays.fill(plainMallets, null);
    }
}
