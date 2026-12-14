package sh.aki.luckyarcade.paper;

import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckyarcade.core.Pusher;

/**
 * The medal pusher: pay for a handful of medals, look at the lane you want and click to drop one. The plate behind
 * the table shoves the medals forward all the time; what falls over the front edge into the tray is won, what falls
 * at the sides is lost. Drop a medal in the lane under the pink CHANCE lamp for a shower of medals. The table stays as
 * it is between players.
 */
final class PusherMachine extends Machine {
    static final String GAME = "pusher";
    static final float HALF = 0.78f, BACK = -1.2f, FRONT = 0.5f;
    static final float FIELD_Y = 0.95f, LANE = 0.2f, ROW_Z = -0.42f, ROW = 0.15f, EDGE_Z = 0.27f;
    static final float PLATE_OUT = -0.4f, PLATE_IN = -0.52f, PLATE_BACK = -0.85f;
    static final float LAUNCHER_Y = 1.3f, LAUNCHER_Z = -0.78f, LAMP_Y = 1.2f, TRAY_Y = 0.42f, SCREEN_Y = 1.555f;
    /** The most medals shown lying in the tray at once. */
    private static final int TRAY_SHOWN = 16;
    /** A stroke of the plate, out and back, in ticks. */
    private static final int STROKE = 40;
    private static final int DROP_EVERY = 6;
    private static final Display.Brightness ON = new Display.Brightness(15, 15);
    private static final Display.Brightness OFF = new Display.Brightness(2, 0);

    private enum State { IDLE, PLAYING }

    private final ItemDisplay[][] piles = new ItemDisplay[Pusher.ROWS][Pusher.LANES];
    private final BlockDisplay[][] plainPiles = new BlockDisplay[Pusher.ROWS][Pusher.LANES];
    private final int[][] shown = new int[Pusher.ROWS][Pusher.LANES];
    private final BlockDisplay[] lamps = new BlockDisplay[Pusher.LANES];
    private final Quaternionf[][] spins = new Quaternionf[Pusher.ROWS][Pusher.LANES];
    private Pusher table;
    private ItemDisplay plate, launcher;
    private BlockDisplay plainPlate, marker;
    /** The medals won this game, lying in the tray until it is over. */
    private final java.util.ArrayDeque<Entity> tray = new java.util.ArrayDeque<>();
    private TextDisplay sign;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    private int medals, won, lastDrop, aimLane = Pusher.LANES / 2, launcherLane = -1, tickNo, quietSince;
    /** The CHANCE lamp: which lane, and whether it is the pink one that gives a shower. */
    private int chanceLane;
    private boolean chancePink;
    /** Medals in the air, not on the table yet: the game isn't over while any are. */
    private int falling;
    private BukkitTask task;

    PusherMachine(UUID id, String world, int x, int y, int z, int facing) {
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
        return List.of(new Solid(-0.75f, -1.0f, 0.75f, FRONT, 0, 2));
    }

    static float laneX(int lane) {
        return (lane - (Pusher.LANES - 1) / 2f) * LANE;
    }

    static float rowZ(int row) {
        return ROW_Z + row * ROW;
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        if (table == null) table = new Pusher(new Random());
        model(plugin, at, "pusher_cabinet", new Vector3f(0, 1.2f, -0.35f), 2, new Quaternionf());
        plate = model(plugin, at, "pusher_plate", new Vector3f(0, FIELD_Y + 0.01f, PLATE_IN), 1, new Quaternionf());
        launcher = model(plugin, at, "pusher_launcher", new Vector3f(laneX(aimLane), LAUNCHER_Y, LAUNCHER_Z), 1, new Quaternionf());
        // Without the pack: a navy base, a blue table, glass in front, a gold roof, a grey plate.
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, FIELD_Y / 2, (BACK + FRONT) / 2), new Vector3f(2 * HALF, FIELD_Y, FRONT - BACK));
        plain(plugin, at, Material.LIGHT_BLUE_CONCRETE, new Vector3f(0, FIELD_Y + 0.005f, (PLATE_BACK + EDGE_Z) / 2), new Vector3f(1.2f, 0.01f, EDGE_Z - PLATE_BACK));
        plain(plugin, at, Material.GLASS_PANE, new Vector3f(0, 1.42f, 0.485f), new Vector3f(1.5f, 0.9f, 0.01f));
        plain(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, 1.95f, (BACK + FRONT) / 2), new Vector3f(2 * HALF, 0.1f, FRONT - BACK));
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, 1.42f, (BACK + PLATE_BACK) / 2), new Vector3f(1.5f, 0.94f, PLATE_BACK - BACK));
        for (float x : new float[] {-HALF + 0.03f, HALF - 0.03f}) {
            plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(x, 1.42f, (BACK + FRONT) / 2), new Vector3f(0.06f, 0.94f, FRONT - BACK));
        }
        plain(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, TRAY_Y, FRONT + 0.1f), new Vector3f(1.0f, 0.04f, 0.2f));
        plainPlate = plain(plugin, at, Material.IRON_BLOCK, new Vector3f(0, FIELD_Y + 0.07f, PLATE_IN - 0.25f), new Vector3f(1.19f, 0.12f, 0.5f));
        Random r = new Random(id.getLeastSignificantBits());
        for (int row = 0; row < Pusher.ROWS; row++) {
            for (int l = 0; l < Pusher.LANES; l++) {
                spins[row][l] = new Quaternionf().rotationY(r.nextFloat() * 6.28f);
                Vector3f c = cell(row, l);
                piles[row][l] = model(plugin, at, "pusher_pile_1", c, 1, spins[row][l]);
                plainPiles[row][l] = plain(plugin, at, Material.GOLD_BLOCK, c, new Vector3f(0));
                shown[row][l] = -1;
            }
        }
        for (int l = 0; l < Pusher.LANES; l++) {
            BlockDisplay d = block(plugin, at, Material.YELLOW_CONCRETE, new Vector3f(laneX(l), LAMP_Y, PLATE_BACK + 0.01f), new Vector3f(0.16f, 0.09f, 0.02f));
            d.setBrightness(OFF);
            lamps[l] = d;
        }
        showTable(plugin);
        clickable(plugin, at(w, 0, 0, 0.75f), 1.6f, 2.0f);
        // Where the next medal will land: a green tile over the back row of the lane looked at (hidden when no one plays).
        marker = block(plugin, at, Material.LIME_STAINED_GLASS, new Vector3f(laneX(aimLane), FIELD_Y + 0.11f, rowZ(0) + 0.04f), new Vector3f(0));
        marker.setBrightness(new Display.Brightness(15, 15));
        // The screen on the back wall.
        sign = text(plugin, at(w, 0, SCREEN_Y - 0.075f, PLATE_BACK + 0.012f), 0.22f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.setTransformation(item(new Vector3f(), 0.22f));
        sign.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
        sign.setLineWidth(210);
        showSign(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    /** Where a cell's pile sits, a little jumbled so the table doesn't look like a grid. */
    private Vector3f cell(int row, int lane) {
        float jx = ((row * 7 + lane * 3) % 5 - 2) * 0.012f, jz = ((row * 3 + lane * 5) % 5 - 2) * 0.01f;
        return new Vector3f(laneX(lane) + jx, FIELD_Y + 0.012f, rowZ(row) + jz);
    }

    /** The piles as the table stands; only what changed is sent. */
    private void showTable(LuckyArcadePlugin plugin) {
        for (int row = 0; row < Pusher.ROWS; row++) {
            for (int l = 0; l < Pusher.LANES; l++) {
                int n = Math.min(4, table.coins(row, l));
                if (shown[row][l] == n) continue;
                shown[row][l] = n;
                ItemDisplay d = piles[row][l];
                if (d != null && d.isValid()) d.setItemStack(n == 0 ? new ItemStack(Material.AIR) : plugin.model("pusher_pile_" + n));
                BlockDisplay b = plainPiles[row][l];
                if (b != null && b.isValid()) {
                    Vector3f c = cell(row, l);
                    b.setTransformation(box(new Vector3f(c).add(0, n * 0.01f, 0), n == 0 ? new Vector3f(0) : new Vector3f(0.13f, n * 0.02f, 0.13f), null, 0));
                }
            }
        }
    }

    private void showSign(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        Settings.Pusher s = plugin.settings().pusher();
        if (state == State.IDLE) {
            sign.text(MiniText.of(sign(plugin, "sign.pusher.idle", "price", plugin.format(s.price()), "medals", s.medals())));
        } else {
            sign.text(MiniText.of(sign(plugin, "sign.pusher.playing", "medals", medals, "won", won)));
        }
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        press(plugin, p);
    }

    /** A left-click drops a medal but never starts a paid game: one just after a round would start another. */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state == State.PLAYING) press(plugin, p);
    }

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        press(plugin, p);
    }

    private void press(LuckyArcadePlugin plugin, Player p) {
        if (state == State.IDLE) {
            start(plugin, p);
            return;
        }
        if (!p.getUniqueId().equals(player)) {
            plugin.lang().send(p, "busy", Lang.tag("name", playerName));
            return;
        }
        if (medals <= 0 || tickNo - lastDrop < DROP_EVERY) return;
        drop(plugin, p);
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        Settings.Pusher s = plugin.settings().pusher();
        if (!plugin.charge(p, s.price())) return;
        player = p.getUniqueId();
        playerName = p.getName();
        medals = s.medals();
        won = 0;
        falling = 0;
        state = State.PLAYING;
        lastDrop = tickNo;
        quietSince = tickNo;
        World w = sign.getWorld();
        w.playSound(base(w), Sound.BLOCK_CHAIN_PLACE, 1f, 1.4f);
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        plugin.lang().send(p, "pusher.start", Lang.tag("medals", medals));
        showSign(plugin);
    }

    /** The lane the player looks at on the table (or, looking up, the one in front of them). */
    private int aim(Player p) {
        double[][] eye = eyeInFrame(p);
        double[] o = eye[0], d = eye[1];
        double x;
        if (d[1] < -0.05) {
            double t = (FIELD_Y - o[1]) / d[1];
            x = o[0] + t * d[0];
        } else {
            double t = d[2] < -0.05 ? (0.48 - o[2]) / d[2] : 0;
            x = o[0] + t * d[0];
        }
        return Math.max(0, Math.min(Pusher.LANES - 1, (int) Math.floor(x / LANE + Pusher.LANES / 2.0)));
    }

    private void drop(LuckyArcadePlugin plugin, Player p) {
        medals--;
        lastDrop = tickNo;
        quietSince = tickNo;
        int lane = launcherLane < 0 ? aimLane : launcherLane;
        boolean chance = chancePink && lane == chanceLane;
        World w = sign.getWorld();
        w.playSound(at(w, laneX(lane), LAUNCHER_Y, LAUNCHER_Z), Sound.BLOCK_CHAIN_HIT, 0.8f, 1.6f);
        fall(plugin, lane, LAUNCHER_Y - 0.02f, 6);
        if (chance) {
            chancePink = false;
            showLamps();
            shower(plugin, p);
        }
        showSign(plugin);
    }

    /** A medal falls from {@code fromY} over {@code lane} onto the back row, in {@code ticks}. */
    private void fall(LuckyArcadePlugin plugin, int lane, float fromY, int ticks) {
        World w = sign.getWorld();
        Location at = base(w);
        Vector3f from = new Vector3f(laneX(lane), fromY, LAUNCHER_Z + 0.06f);
        Vector3f to = new Vector3f(laneX(lane), FIELD_Y + 0.05f, rowZ(0));
        ItemDisplay coin = model(plugin, at, "pusher_pile_1", from, 1, new Quaternionf().rotationX(1.2f));
        BlockDisplay plainCoin = plain(plugin, at, Material.GOLD_BLOCK, from, new Vector3f(0.13f, 0.02f, 0.13f));
        falling++;
        later(plugin, () -> {
            glide(coin, modelAt(to, 1, new Quaternionf()), ticks);
            glide(plainCoin, box(to, new Vector3f(0.13f, 0.02f, 0.13f), null, 0), ticks);
        }, 1);
        later(plugin, () -> {
            remove(coin);
            remove(plainCoin);
            falling--;
            if (table == null || !spawned()) return;
            table.drop(lane);
            showTable(plugin);
            w.playSound(at(w, laneX(lane), FIELD_Y, rowZ(0)), Sound.BLOCK_CHAIN_STEP, 0.7f, 1.8f);
        }, ticks + 2L);
    }

    /** The CHANCE lamp was hit: a shower of medals from the launcher across the table. */
    private void shower(LuckyArcadePlugin plugin, Player p) {
        World w = sign.getWorld();
        Location top = at(w, 0, 1.7f, -0.3f);
        w.playSound(top, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.3f);
        w.spawnParticle(Particle.WAX_ON, top, 30, 0.5, 0.2, 0.3, 0.2);
        p.sendActionBar(plugin.lang().get(p, "pusher.chance"));
        int n = plugin.settings().pusher().shower();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int k = 0; k < n; k++) {
            int lane = r.nextInt(Pusher.LANES);
            later(plugin, () -> {
                if (spawned()) fall(plugin, lane, 1.75f, 8);
            }, 6L + k * 3L);
        }
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned()) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        tickNo++;
        World w = sign.getWorld();
        // The plate: out over the first half of the stroke, back over the second. The shove counts at the front.
        int phase = tickNo % STROKE;
        if (phase == 0) movePlate(PLATE_OUT, STROKE / 2);
        if (phase == STROKE / 2) {
            movePlate(PLATE_IN, STROKE / 2);
            Pusher.Push push = table.push(state == State.PLAYING);
            showTable(plugin);
            payOut(plugin, push);
        }
        // The CHANCE lamp hops along; now and then it turns pink.
        if (tickNo % 10 == 0) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            chanceLane = r.nextInt(Pusher.LANES);
            chancePink = state == State.PLAYING && r.nextInt(12) == 0;
            showLamps();
            if (chancePink) w.playSound(at(w, laneX(chanceLane), LAMP_Y, PLATE_BACK), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.8f);
        }
        if (state != State.PLAYING) return;
        Player p = Bukkit.getPlayer(player);
        if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(base(w)) > 6 * 6) {
            end(plugin);
            return;
        }
        if (tickNo % 2 == 0) {
            aimLane = aim(p);
            if (aimLane != launcherLane) {
                launcherLane = aimLane;
                glide(launcher, modelAt(new Vector3f(laneX(aimLane), LAUNCHER_Y, LAUNCHER_Z), 1, new Quaternionf()), 3);
                if (marker != null && marker.isValid()) {
                    marker.setTransformation(box(new Vector3f(laneX(aimLane), FIELD_Y + 0.11f, rowZ(0) + 0.04f), new Vector3f(0.18f, 0.006f, 0.13f), null, 0));
                }
            }
        }
        // Out of medals: a few more strokes for what is still moving, then over.
        if (medals <= 0 && falling == 0 && tickNo - quietSince > STROKE * 4) end(plugin);
    }

    private void movePlate(float z, int ticks) {
        glide(plate, modelAt(new Vector3f(0, FIELD_Y + 0.01f, z), 1, new Quaternionf()), ticks);
        if (plainPlate != null && plainPlate.isValid()) glide(plainPlate, box(new Vector3f(0, FIELD_Y + 0.07f, z - 0.25f), new Vector3f(1.19f, 0.12f, 0.5f), null, 0), ticks);
    }

    private void showLamps() {
        for (int l = 0; l < Pusher.LANES; l++) {
            BlockDisplay d = lamps[l];
            if (d == null || !d.isValid()) continue;
            boolean on = l == chanceLane;
            d.setBrightness(on ? ON : OFF);
            d.setBlock((on && chancePink ? Material.MAGENTA_CONCRETE : Material.YELLOW_CONCRETE).createBlockData());
        }
    }

    /** Medals over the front edge drop into the tray (the player's, if one is playing); those at the sides into the gutters. */
    private void payOut(LuckyArcadePlugin plugin, Pusher.Push push) {
        World w = sign.getWorld();
        Location at = base(w);
        int[] byLane = push.wonByLane();
        int k = 0;
        for (int l = 0; l < Pusher.LANES; l++) {
            for (int n = 0; n < byLane[l]; n++) {
                Vector3f from = new Vector3f(laneX(l), FIELD_Y + 0.02f, EDGE_Z - 0.02f);
                ThreadLocalRandom jr = ThreadLocalRandom.current();
                Vector3f to = new Vector3f(laneX(l) * 0.8f + jr.nextFloat(-0.05f, 0.05f), TRAY_Y + 0.01f + jr.nextFloat(0, 0.03f),
                        FRONT + 0.08f + jr.nextFloat(-0.04f, 0.04f));
                long delay = k++ * 2L;
                later(plugin, () -> {
                    if (!spawned()) return;
                    ItemDisplay coin = model(plugin, at, "pusher_pile_1", from, 1, new Quaternionf());
                    BlockDisplay plainCoin = plain(plugin, at, Material.GOLD_BLOCK, from, new Vector3f(0.13f, 0.02f, 0.13f));
                    later(plugin, () -> {
                        glide(coin, modelAt(to, 1, new Quaternionf().rotationX(0.4f)), 6);
                        glide(plainCoin, box(to, new Vector3f(0.13f, 0.02f, 0.13f), null, 0), 6);
                    }, 1);
                    later(plugin, () -> w.playSound(at(w, 0, TRAY_Y, FRONT), Sound.BLOCK_CHAIN_FALL, 0.9f, 1.7f), 7);
                    if (state == State.PLAYING) {
                        // It stays in the tray till the game is over (only the latest few).
                        tray.add(coin);
                        tray.add(plainCoin);
                        while (tray.size() > TRAY_SHOWN * 2) remove(tray.poll());
                    } else {
                        later(plugin, () -> {
                            remove(coin);
                            remove(plainCoin);
                        }, 30);
                    }
                }, delay);
            }
        }
        if (push.won() > 0 && state == State.PLAYING) {
            won += push.won();
            quietSince = tickNo;
            showSign(plugin);
            Player p = Bukkit.getPlayer(player);
            if (p != null) p.sendActionBar(plugin.lang().get(p, "pusher.won", Lang.tag("n", push.won()), Lang.tag("won", won)));
            TextDisplay plus = popText(plugin, at(w, 0, FIELD_Y + 0.3f, EDGE_Z + 0.1f), "<gold><b>+" + push.won(), 0.6f);
            later(plugin, () -> remove(plus), 25);
        }
        if (push.lost() > 0) w.playSound(at(w, -0.7f, FIELD_Y, 0), Sound.BLOCK_CHAIN_BREAK, 0.4f, 0.8f);
    }

    private void end(LuckyArcadePlugin plugin) {
        if (state != State.PLAYING) return;
        state = State.IDLE;
        long tickets = Math.round(won * plugin.settings().pusher().ticketsPerMedal());
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, won, tickets);
        player = null;
        medals = 0;
        if (marker != null && marker.isValid()) marker.setTransformation(box(new Vector3f(), new Vector3f(0), null, 0));
        later(plugin, () -> {
            while (!tray.isEmpty()) remove(tray.poll());
        }, 60);
        if (spawned()) {
            World w = sign.getWorld();
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.1f);
            sign.text(MiniText.of(sign(plugin, "sign.pusher.over", "won", won, "tickets", tickets)));
            later(plugin, () -> {
                if (state == State.IDLE) showSign(plugin);
            }, 80);
        }
    }

    private void remove(Entity e) {
        if (e == null) return;
        parts.remove(e);
        if (!e.isDead()) e.remove();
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
        plate = launcher = null;
        plainPlate = marker = null;
        tray.clear();
        sign = null;
        launcherLane = -1;
        for (ItemDisplay[] row : piles) java.util.Arrays.fill(row, null);
        for (BlockDisplay[] row : plainPiles) java.util.Arrays.fill(row, null);
        java.util.Arrays.fill(lamps, null);
    }
}
