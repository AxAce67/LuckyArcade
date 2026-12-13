package sh.aki.luckyarcade.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckyarcade.core.Aim;
import sh.aki.luckyarcade.core.Pace;
import sh.aki.luckyarcade.core.Tickets;

/**
 * Whack-a-mole: a waist-high cabinet with nine holes. Moles come up and go down again; hit them before they do. A
 * normal mole is 1 point, a golden one 3. As the round goes on they come more often and stay up for less time.
 */
final class MoleMachine extends Machine {
    static final String GAME = "mole";
    /** The cabinet's top, where the holes are. */
    private static final float TOP = 0.9f;
    private static final float GAP = 0.46f;
    /** Middle of the holes, a little towards the back. */
    private static final float MID_Z = -0.25f;
    private static final float MOLE = 0.28f;
    private static final int COUNTDOWN = 3;
    /** How far down a hidden mole sits in its well: deep enough that a golden one's crown doesn't show. */
    private static final float HIDE = 0.46f;

    private enum State { IDLE, COUNTDOWN, PLAYING, OVER }

    /** One hole's mole: its parts move up and down together. */
    private final class Mole {
        final float x, z;
        final List<BlockDisplay> body = new ArrayList<>();
        final List<Vector3f[]> shape = new ArrayList<>();
        /** The mole from the pack. */
        ItemDisplay look;
        boolean up;
        /** Still showing being hit: not to come up again before this tick. */
        int busyUntil;
        boolean golden;
        int downAt;

        Mole(float x, float z) {
            this.x = x;
            this.z = z;
        }

        void part(LuckyArcadePlugin plugin, Location at, Material m, Vector3f c, Vector3f s) {
            BlockDisplay d = plain(plugin, at, m, new Vector3f(c).add(0, -MOLE - 0.05f, 0), s);
            body.add(d);
            shape.add(new Vector3f[] {c, s});
        }

        void show(boolean raise, int ticks) {
            float dy = raise ? 0 : -MOLE - 0.05f;
            glide(look, modelAt(new Vector3f(x, TOP + (raise ? 0 : -HIDE), z), 1, new Quaternionf()), ticks);
            for (int i = 0; i < body.size(); i++) {
                Vector3f[] cs = shape.get(i);
                glide(body.get(i), box(new Vector3f(cs[0]).add(0, dy, 0), cs[1], null, 0), ticks);
            }
        }

        /** The pack's mole for its colour, and with crosses for eyes when hit. */
        void face(LuckyArcadePlugin plugin, boolean hit) {
            if (look != null && look.isValid()) look.setItemStack(plugin.model((golden ? "mole_gold" : "mole") + (hit ? "_hit" : "")));
        }

        /** Back down in its hole: an ordinary mole again, golden or hit as it was. */
        void plainAgain(LuckyArcadePlugin plugin) {
            if (up) return;
            golden = false;
            colour(false);
            face(plugin, false);
        }

        void colour(boolean gold) {
            if (body.isEmpty()) return;
            body.get(0).setBlock((gold ? Material.GOLD_BLOCK : Material.BROWN_TERRACOTTA).createBlockData());
        }
    }

    private final List<Mole> moles = new ArrayList<>();
    private TextDisplay board;
    private TextDisplay best;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    private int startTick;
    private int nextPop;
    private int score;
    private BukkitTask task;
    private ItemDisplay hammer;
    private int swings, lastSwing;

    MoleMachine(UUID id, String world, int x, int y, int z, int facing) {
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
        // Only the cabinet's own height: a barrier over the holes would catch the clicks meant for the moles.
        return List.of(new Solid(-0.9f, -0.95f, 0.9f, 0.35f, 0, 1));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        // With the pack: the cabinet as one model (tools/draw-mole.py), and a hammer that swings at what is hit.
        model(plugin, at, "mole_cabinet", new Vector3f(0, 1, -0.3f), 1, new Quaternionf());
        hammer = model(plugin, at, "mole_hammer", new Vector3f(), 0, new Quaternionf());
        // Without it, plain blocks. Cabinet: dark body, a yellow top with a red rim, a backboard with the name.
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, 0.42f, -0.3f), new Vector3f(1.8f, 0.84f, 1.3f));
        plain(plugin, at, Material.YELLOW_CONCRETE, new Vector3f(0, TOP - 0.03f, -0.3f), new Vector3f(1.7f, 0.06f, 1.2f));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, TOP - 0.02f, 0.33f), new Vector3f(1.84f, 0.1f, 0.06f));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(-0.9f, TOP - 0.02f, -0.3f), new Vector3f(0.06f, 0.1f, 1.3f));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0.9f, TOP - 0.02f, -0.3f), new Vector3f(0.06f, 0.1f, 1.3f));
        plain(plugin, at, Material.LIGHT_BLUE_CONCRETE, new Vector3f(0, 0.45f, 0.36f), new Vector3f(1.6f, 0.6f, 0.02f));
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, 1.45f, -0.92f), new Vector3f(1.8f, 1.1f, 0.06f));
        plain(plugin, at, Material.ORANGE_CONCRETE, new Vector3f(0, 1.45f, -0.885f), new Vector3f(1.66f, 0.96f, 0.01f));
        for (int i = 0; i < 9; i++) {
            float hx = (i % 3 - 1) * GAP, hz = MID_Z + (i / 3 - 1) * GAP * 0.85f;
            plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(hx, TOP + 0.001f, hz), new Vector3f(0.34f, 0.002f, 0.34f));
            Mole m = new Mole(hx, hz);
            float cy = TOP + MOLE / 2;
            m.part(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(hx, cy, hz), new Vector3f(MOLE, MOLE, MOLE));
            m.part(plugin, at, Material.BLACK_CONCRETE, new Vector3f(hx - 0.06f, cy + 0.05f, hz + MOLE / 2 + 0.005f), new Vector3f(0.045f, 0.06f, 0.01f));
            m.part(plugin, at, Material.BLACK_CONCRETE, new Vector3f(hx + 0.06f, cy + 0.05f, hz + MOLE / 2 + 0.005f), new Vector3f(0.045f, 0.06f, 0.01f));
            m.part(plugin, at, Material.PINK_CONCRETE, new Vector3f(hx, cy - 0.02f, hz + MOLE / 2 + 0.015f), new Vector3f(0.08f, 0.06f, 0.03f));
            m.look = model(plugin, at, "mole", new Vector3f(hx, TOP - HIDE, hz), 1, new Quaternionf());
            moles.add(m);
        }
        // One box over all the holes to click (which mole is worked out from the eye: separate boxes for each hole
        // stood in front of the ones behind), and a strip along the front edge to start.
        clickable(plugin, at(w, 0, TOP - 0.1f, -0.3f), 1.7f, 0.55f);
        clickable(plugin, at(w, 0, 0.3f, 0.5f), 0.6f, 0.6f);
        clickable(plugin, at(w, -0.6f, 0.3f, 0.5f), 0.6f, 0.6f);
        clickable(plugin, at(w, 0.6f, 0.3f, 0.5f), 0.6f, 0.6f);
        // In the dark panel on the backboard.
        board = text(plugin, at(w, 0, 1.3f, -0.8f), 0.55f);
        board.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
        board.setTransformation(item(new Vector3f(), 0.55f));
        board.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
        board.setShadowed(true);
        // Over the backboard's frame, facing the front, on a soft dark band.
        best = text(plugin, at(w, 0, 2.1f, -0.88f), 0.4f);
        best.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
        best.setTransformation(item(new Vector3f(), 0.4f));
        best.setBackgroundColor(org.bukkit.Color.fromARGB(110, 0, 0, 0));
        best.setShadowed(true);
        showIdle(plugin);
    }

    /** The backboard turned to face the front: text displays face +z of their own frame. */
    private void showIdle(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        board.text(MiniText.of(sign(plugin, "sign.mole.idle", "price", plugin.format(plugin.settings().mole().price()))));
        showBest(plugin);
    }

    private void showBest(LuckyArcadePlugin plugin) {
        var top = plugin.book().top(GAME, true, 1);
        best.text(MiniText.of(top.isEmpty() ? sign(plugin, "sign.best.none")
                : sign(plugin, "sign.best", "name", MiniText.escape(top.get(0).name()), "score", top.get(0).score())));
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (playing(p)) {
            swing(plugin, p);
            return;
        }
        start(plugin, p);
    }

    /** A left-click: the swing of the arm that comes with it does the whacking (see {@link #swing}). */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {}

    /** Clicks from above on the cabinet's barrier, while playing, are whacks too. */
    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        if (playing(p)) swing(plugin, p);
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        if (state == State.COUNTDOWN || state == State.PLAYING) {
            if (!p.getUniqueId().equals(player)) plugin.lang().send(p, "busy", Lang.tag("name", playerName));
            return;
        }
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (!plugin.charge(p, plugin.settings().mole().price())) return;
        player = p.getUniqueId();
        playerName = p.getName();
        score = 0;
        state = State.COUNTDOWN;
        startTick = Bukkit.getCurrentTick() + COUNTDOWN * 20;
        nextPop = startTick + 10;
        for (Mole m : moles) {
            if (m.up) m.show(false, 2);
            m.up = false;
        }
        plugin.lang().send(p, "mole.start", Lang.tag("seconds", plugin.settings().mole().seconds()));
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            finish(plugin);
            return;
        }
        World w = board.getWorld();
        Player p = Bukkit.getPlayer(player);
        if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(base(w)) > 5 * 5) {
            end(plugin);
            return;
        }
        int now = Bukkit.getCurrentTick();
        int length = plugin.settings().mole().seconds() * 20;
        if (state == State.COUNTDOWN) {
            int left = (startTick - now + 19) / 20;
            board.text(MiniText.of(sign(plugin, "sign.mole.ready", "n", Math.max(1, left))));
            if ((startTick - now) % 20 == 0 && now < startTick) w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.6f);
            if (now >= startTick) {
                state = State.PLAYING;
                w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
            }
            return;
        }
        double progress = (now - startTick) / (double) length;
        for (Mole m : moles) {
            if (m.up && now >= m.downAt) {
                m.up = false;
                m.show(false, 3);
                if (m.golden) later(plugin, () -> m.plainAgain(plugin), 4);
            }
        }
        if (progress >= 1) {
            end(plugin);
            return;
        }
        if (now >= nextPop) {
            List<Mole> free = moles.stream().filter(m -> !m.up && now >= m.busyUntil).toList();
            if (!free.isEmpty()) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                Mole m = free.get(r.nextInt(free.size()));
                m.golden = r.nextInt(10) == 0;
                m.colour(m.golden);
                m.face(plugin, false);
                m.up = true;
                m.downAt = now + Pace.up(progress) - (m.golden ? 6 : 0);
                m.show(true, 3);
                w.playSound(at(w, m.x, TOP, m.z), Sound.BLOCK_ROOTED_DIRT_BREAK, 0.6f, 1.4f);
            }
            nextPop = now + Pace.gap(progress);
        }
        if (now % 4 == 0) {
            int left = Math.max(0, (startTick + length - now + 19) / 20);
            board.text(MiniText.of(sign(plugin, "sign.mole.playing", "score", score, "seconds", left)));
        }
    }

    /**
     * A swing or a click while playing: the mole the player is looking at, nearest first, gets whacked. Worked out
     * from the eye, so a mole at the back is as easy to hit as one at the front. One whack a tick (a click also swings
     * the arm).
     */
    void swing(LuckyArcadePlugin plugin, Player p) {
        if (state != State.PLAYING || !p.getUniqueId().equals(player)) return;
        int now = Bukkit.getCurrentTick();
        if (now == lastSwing) return;
        lastSwing = now;
        double[][] eye = eyeInFrame(p);
        // The nearest up mole in the line of sight (a little bigger than it looks); failing that, the nearest hole.
        Mole aimed = null;
        double nearest = 5;
        for (Mole m : moles) {
            if (!m.up) continue;
            double along = Aim.hit(eye[0], eye[1], new double[] {m.x, TOP + MOLE / 2, m.z},
                    new double[] {MOLE / 2 + 0.07, MOLE / 2 + 0.05, MOLE / 2 + 0.07});
            if (along >= 0 && along < nearest) {
                nearest = along;
                aimed = m;
            }
        }
        if (aimed == null) {
            for (Mole m : moles) {
                double along = Aim.hit(eye[0], eye[1], new double[] {m.x, TOP, m.z}, new double[] {0.17, 0.03, 0.17});
                if (along >= 0 && along < nearest) {
                    nearest = along;
                    aimed = m;
                }
            }
        }
        if (aimed != null) whack(plugin, p, aimed);
    }

    private void whack(LuckyArcadePlugin plugin, Player p, Mole m) {
        World w = p.getWorld();
        Location there = at(w, m.x, TOP + 0.3f, m.z);
        swingHammer(plugin, m);
        if (!m.up) {
            w.playSound(there, Sound.BLOCK_WOOD_HIT, 0.5f, 0.8f);
            return;
        }
        m.up = false;
        m.busyUntil = Bukkit.getCurrentTick() + 10;
        // Crosses for eyes, then down.
        m.face(plugin, true);
        later(plugin, () -> m.show(false, 3), 3);
        later(plugin, () -> m.plainAgain(plugin), 8);
        score += m.golden ? 3 : 1;
        w.playSound(there, m.golden ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.9f, m.golden ? 1.2f : 1.0f);
        w.playSound(there, Sound.ENTITY_SLIME_SQUISH_SMALL, 0.8f, 1.6f);
        w.spawnParticle(m.golden ? Particle.WAX_OFF : Particle.CRIT, there, 8, 0.1, 0.1, 0.1, 0.1);
        board.text(MiniText.of(sign(plugin, "sign.mole.playing", "score", score,
                "seconds", Math.max(0, (startTick + plugin.settings().mole().seconds() * 20 - Bukkit.getCurrentTick() + 19) / 20))));
    }

    /** The pack's hammer comes down on the hole: raised over it, swung down, gone again. */
    private void swingHammer(LuckyArcadePlugin plugin, Mole m) {
        if (hammer == null || !hammer.isValid()) return;
        int my = ++swings;
        // Held at the end of the handle, in front of the hole; the head lands on the mole's top.
        Vector3f grip = new Vector3f(m.x, TOP + MOLE + 0.1f, m.z + 0.36f);
        glide(hammer, modelAt(grip, 1, new Quaternionf().rotationX((float) Math.toRadians(55))), 0);
        later(plugin, () -> {
            if (my == swings) glide(hammer, modelAt(grip, 1, new Quaternionf()), 2);
        }, 1);
        later(plugin, () -> {
            if (my == swings) glide(hammer, modelAt(new Vector3f(), 0, new Quaternionf()), 0);
        }, 8);
    }

    /** The round is over: tickets for the score. */
    private void end(LuckyArcadePlugin plugin) {
        if (task != null) task.cancel();
        task = null;
        if (state != State.PLAYING && state != State.COUNTDOWN) return;
        state = State.OVER;
        for (Mole m : moles) {
            if (m.up) m.show(false, 3);
            m.up = false;
        }
        long tickets = Tickets.forScore(score, plugin.settings().mole().ticketsPerPoint());
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, score, tickets);
        if (spawned()) {
            World w = board.getWorld();
            board.text(MiniText.of(sign(plugin, "sign.mole.over", "score", score, "tickets", tickets)));
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
            showBest(plugin);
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
        return p.getUniqueId().equals(player) && (state == State.PLAYING || state == State.COUNTDOWN);
    }

    @Override
    protected void cleared() {
        moles.clear();
        board = null;
        hammer = null;
        best = null;
    }
}
