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
import sh.aki.luckyarcade.core.Slot;

/**
 * The medal pusher: pay for a handful of medals, look at the lane you want and click to drop one. The plate behind
 * the table shoves the medals forward all the time; what falls over the front edge comes back to the player, what falls
 * at the sides is lost. A pocket slides to and fro under the launcher: a medal dropped into it spins the slot on the
 * screen, and three of a kind rains medals. Medals won can be played again; sneak and right-click to stop and change
 * them for tickets (the ones bought are only for playing). The table stays as it is between players and restarts.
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
    /** Ticks into the plate's stroke when its front meets the medals lying just in front of it. */
    private static final int CONTACT = 5;
    /** The pocket: its height and depth under the launcher, how far it slides each way, and how long a trip takes. */
    static final float POCKET_Y = 1.1f, POCKET_Z = -0.72f, POCKET_SWING = 0.5f;
    private static final int POCKET_PERIOD = 70;
    /** How close to the pocket's middle a medal must fall to go in. */
    private static final float POCKET_CATCH = 0.075f;
    /** Spins waiting, at most (one lamp each). */
    private static final int STOCK_MAX = Pusher.LANES;
    /** Ticks till each reel stops, and a pause after the last. */
    private static final int REEL_STOP = 16, REEL_GAP = 9;
    /** No drop for this long with medals in hand: the game is cashed out. */
    private static final int IDLE_END = 20 * 90;
    private static final String[] SYMBOL = {"<red><b>7</b>", "<yellow>★", "<aqua>◆", "<light_purple>♥", "<green>♣"};
    private static final Display.Brightness ON = new Display.Brightness(15, 15);
    private static final Display.Brightness OFF = new Display.Brightness(2, 0);

    private enum State { IDLE, PLAYING }

    private final ItemDisplay[][] piles = new ItemDisplay[Pusher.ROWS][Pusher.LANES];
    private final BlockDisplay[][] plainPiles = new BlockDisplay[Pusher.ROWS][Pusher.LANES];
    private final int[][] shown = new int[Pusher.ROWS][Pusher.LANES];
    private final BlockDisplay[] lamps = new BlockDisplay[Pusher.LANES];
    private final Quaternionf[][] spins = new Quaternionf[Pusher.ROWS][Pusher.LANES];
    private Pusher table;
    private ItemDisplay plate, launcher, pocket;
    private BlockDisplay plainPlate, marker, plainPocket;
    /** The medals won this game, lying in the tray until it is over. */
    private final java.util.ArrayDeque<Entity> tray = new java.util.ArrayDeque<>();
    private TextDisplay sign;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    /** Medals in hand: those bought (only for playing) and those won (played again, or changed for tickets). */
    private int bought, banked;
    private int won, lastDrop, aimLane = Pusher.LANES / 2, launcherLane = -1, tickNo, quietSince;
    /** The slot: spins waiting, the one going (null when none) and how far along it is. */
    private int stock, spinAt;
    private Slot.Spin spin;
    private final int[] reels = {0, 1, 2};
    private java.io.File saveFile;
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

    /** Where the pocket is at a tick: sliding to and fro across the table. */
    static float pocketX(int tick) {
        return POCKET_SWING * (float) Math.sin(tick * 2 * Math.PI / POCKET_PERIOD);
    }

    private String readTable() {
        try {
            return saveFile.isFile() ? java.nio.file.Files.readString(saveFile.toPath()) : null;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    private void saveTable() {
        if (table == null || saveFile == null) return;
        try {
            java.nio.file.Files.createDirectories(saveFile.toPath().getParent());
            java.nio.file.Files.writeString(saveFile.toPath(), table.save());
        } catch (java.io.IOException ignored) {
            // The table starts fresh next time; nothing else is lost.
        }
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        saveFile = new java.io.File(plugin.getDataFolder(), "pusher/" + id + ".txt");
        if (table == null) table = Pusher.load(readTable(), new Random());
        model(plugin, at, "pusher_cabinet", new Vector3f(0, 1.2f, -0.35f), 2, new Quaternionf());
        plate = model(plugin, at, "pusher_plate", new Vector3f(0, FIELD_Y + 0.01f, PLATE_IN), 1, new Quaternionf());
        launcher = model(plugin, at, "pusher_launcher", new Vector3f(laneX(aimLane), LAUNCHER_Y, LAUNCHER_Z), 1, new Quaternionf());
        pocket = model(plugin, at, "pusher_pocket", new Vector3f(pocketX(tickNo), POCKET_Y, POCKET_Z), 1, new Quaternionf());
        plainPocket = plain(plugin, at, Material.CYAN_CONCRETE, new Vector3f(pocketX(tickNo), POCKET_Y, POCKET_Z), new Vector3f(0.18f, 0.06f, 0.14f));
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
        showLamps();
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
        showTable(plugin, false);
    }

    /**
     * The piles as the table stands; only what changed is sent. With {@code shoved} (just after the plate's push), a pile
     * that grew is shown sliding into place from behind, and the row on the plate's front is put back where it rests.
     */
    private void showTable(LuckyArcadePlugin plugin, boolean shoved) {
        for (int row = 0; row < Pusher.ROWS; row++) {
            for (int l = 0; l < Pusher.LANES; l++) {
                int n = Math.min(4, table.coins(row, l));
                ItemDisplay d = piles[row][l];
                if (shoved && row == 0 && d != null && d.isValid()) {
                    // It rode forward on the plate's front; its medals are in row 1 now, so it goes back, empty.
                    d.setInterpolationDuration(0);
                    d.setTransformation(modelAt(cell(0, l), 1, spins[0][l]));
                }
                if (shown[row][l] == n) continue;
                boolean grew = n > shown[row][l];
                shown[row][l] = n;
                if (d != null && d.isValid()) {
                    d.setItemStack(n == 0 ? new ItemStack(Material.AIR) : plugin.model("pusher_pile_" + n));
                    if (shoved && grew && row > 0) {
                        int r0 = row, l0 = l;
                        d.setInterpolationDuration(0);
                        d.setTransformation(modelAt(new Vector3f(cell(row, l)).add(0, 0, -0.06f), 1, spins[row][l]));
                        later(plugin, () -> glide(d, modelAt(cell(r0, l0), 1, spins[r0][l0]), 5), 2);
                    }
                }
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
            String r = "<white>[ " + SYMBOL[reels[0]] + " <white>| " + SYMBOL[reels[1]] + " <white>| " + SYMBOL[reels[2]] + " <white>]";
            sign.text(MiniText.of(r + "\n" + sign(plugin, "sign.pusher.playing", "medals", bought + banked, "won", banked)));
        }
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (cashOut(plugin, p)) return;
        press(plugin, p);
    }

    /** Sneaking and right-clicking while playing: stop, and change the medals won for tickets. */
    private boolean cashOut(LuckyArcadePlugin plugin, Player p) {
        if (state != State.PLAYING || !p.isSneaking() || !p.getUniqueId().equals(player)) return false;
        end(plugin);
        return true;
    }

    /** A left-click drops a medal but never starts a paid game: one just after a round would start another. */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state == State.PLAYING) press(plugin, p);
    }

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        if (cashOut(plugin, p)) return;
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
        if (bought + banked <= 0 || tickNo - lastDrop < DROP_EVERY) return;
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
        bought = s.medals();
        banked = 0;
        won = 0;
        stock = 0;
        spin = null;
        falling = 0;
        state = State.PLAYING;
        lastDrop = tickNo;
        quietSince = tickNo;
        World w = sign.getWorld();
        w.playSound(base(w), Sound.BLOCK_CHAIN_PLACE, 1f, 1.4f);
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        plugin.lang().send(p, "pusher.start", Lang.tag("medals", bought));
        showSign(plugin);
        showLamps();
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
        if (bought > 0) bought--;
        else banked--;
        lastDrop = tickNo;
        quietSince = tickNo;
        int lane = launcherLane < 0 ? aimLane : launcherLane;
        World w = sign.getWorld();
        w.playSound(at(w, laneX(lane), LAUNCHER_Y, LAUNCHER_Z), Sound.BLOCK_CHAIN_HIT, 0.8f, 1.6f);
        // The medal passes the pocket's height a few ticks after it leaves the launcher.
        float pocketThen = pocketX(tickNo + 5);
        if (Math.abs(pocketThen - laneX(lane)) < POCKET_CATCH) {
            intoPocket(plugin, p, lane, pocketThen);
        } else {
            fall(plugin, lane, LAUNCHER_Y - 0.02f, 8);
        }
        showSign(plugin);
    }

    /** The medal drops into the pocket: a spin of the slot is stocked. */
    private void intoPocket(LuckyArcadePlugin plugin, Player p, int lane, float x) {
        World w = sign.getWorld();
        Location at = base(w);
        Vector3f from = new Vector3f(laneX(lane), LAUNCHER_Y - 0.02f, LAUNCHER_Z + 0.06f);
        ItemDisplay coin = model(plugin, at, "pusher_pile_1", from, 1, new Quaternionf().rotationX(1.2f));
        BlockDisplay plainCoin = plain(plugin, at, Material.GOLD_BLOCK, from, new Vector3f(0.13f, 0.02f, 0.13f));
        Vector3f to = new Vector3f(x, POCKET_Y + 0.02f, POCKET_Z);
        falling++;
        later(plugin, () -> {
            glide(coin, modelAt(to, 0.8f, new Quaternionf().rotationX(1.4f)), 4);
            glide(plainCoin, box(to, new Vector3f(0.1f, 0.02f, 0.1f), null, 0), 4);
        }, 3);
        later(plugin, () -> {
            remove(coin);
            remove(plainCoin);
            falling--;
            if (!spawned()) return;
            Location in = at(w, x, POCKET_Y, POCKET_Z);
            w.playSound(in, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.6f);
            w.playSound(in, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            w.spawnParticle(Particle.WAX_ON, in, 8, 0.06, 0.04, 0.06, 0.05);
            if (stock < STOCK_MAX) stock++;
            else banked++; // the stock is full: the medal comes back instead
            showLamps();
            if (p.isOnline()) p.sendActionBar(plugin.lang().get(p, "pusher.pocket"));
            showSign(plugin);
        }, 8);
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
        // A new display has to reach the player before it can glide; moved at once it would just jump there.
        later(plugin, () -> {
            glide(coin, modelAt(to, 1, new Quaternionf()), ticks);
            glide(plainCoin, box(to, new Vector3f(0.13f, 0.02f, 0.13f), null, 0), ticks);
        }, 3);
        later(plugin, () -> {
            remove(coin);
            remove(plainCoin);
            falling--;
            if (table == null || !spawned()) return;
            table.drop(lane);
            showTable(plugin);
            w.playSound(at(w, laneX(lane), FIELD_Y, rowZ(0)), Sound.BLOCK_CHAIN_STEP, 0.7f, 1.8f);
        }, ticks + 4L);
    }

    /** A shower of {@code n} medals from the roof across the table. */
    private void shower(LuckyArcadePlugin plugin, int n) {
        World w = sign.getWorld();
        Location top = at(w, 0, 1.6f, -0.3f);
        w.spawnParticle(Particle.WAX_ON, top, 30, 0.5, 0.2, 0.3, 0.2);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int k = 0; k < n; k++) {
            int lane = r.nextInt(Pusher.LANES);
            later(plugin, () -> {
                if (spawned()) fall(plugin, lane, 1.65f, 12);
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
        // Once the plate's front reaches the medals lying in front of it, they are pushed along with it.
        if (phase == CONTACT) {
            for (int l = 0; l < Pusher.LANES; l++) {
                if (table.coins(0, l) == 0) continue;
                glide(piles[0][l], modelAt(new Vector3f(cell(0, l)).add(0, 0, PLATE_OUT - PLATE_IN - (rowZ(0) - PLATE_IN - 0.07f)), 1, spins[0][l]),
                        STROKE / 2 - CONTACT);
            }
        }
        if (phase == STROKE / 2) {
            movePlate(PLATE_IN, STROKE / 2);
            Pusher.Push push = table.push(state == State.PLAYING);
            showTable(plugin, true);
            payOut(plugin, push);
        }
        // The pocket slides to and fro (sent every other tick, gliding between).
        if (tickNo % 2 == 0 && pocket != null && pocket.isValid()) {
            glide(pocket, modelAt(new Vector3f(pocketX(tickNo + 2), POCKET_Y, POCKET_Z), 1, new Quaternionf()), 2);
            if (plainPocket != null && plainPocket.isValid()) {
                glide(plainPocket, box(new Vector3f(pocketX(tickNo + 2), POCKET_Y, POCKET_Z), new Vector3f(0.18f, 0.06f, 0.14f), null, 0), 2);
            }
        }
        if (state != State.PLAYING) return;
        spinSlot(plugin);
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
        // Out of medals: a few more strokes for what is still moving, then over. Left alone too long: cashed out.
        boolean busy = falling > 0 || stock > 0 || spin != null;
        if (bought + banked <= 0 && !busy && tickNo - quietSince > STROKE * 4) end(plugin);
        else if (!busy && tickNo - lastDrop > IDLE_END && tickNo - quietSince > IDLE_END) end(plugin);
    }

    private void movePlate(float z, int ticks) {
        glide(plate, modelAt(new Vector3f(0, FIELD_Y + 0.01f, z), 1, new Quaternionf()), ticks);
        if (plainPlate != null && plainPlate.isValid()) glide(plainPlate, box(new Vector3f(0, FIELD_Y + 0.07f, z - 0.25f), new Vector3f(1.19f, 0.12f, 0.5f), null, 0), ticks);
    }

    /** The slot: start a stocked spin, turn the reels, stop them one by one, then pay. */
    private void spinSlot(LuckyArcadePlugin plugin) {
        World w = sign.getWorld();
        Location screen = at(w, 0, SCREEN_Y, PLATE_BACK);
        if (spin == null) {
            if (stock <= 0) return;
            stock--;
            spin = Slot.spin(ThreadLocalRandom.current());
            spinAt = 0;
            showLamps();
            w.playSound(screen, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.0f);
        }
        spinAt++;
        boolean changed = false;
        for (int i = 0; i < 3; i++) {
            int stopAt = REEL_STOP + i * REEL_GAP;
            if (spinAt < stopAt) {
                if (spinAt % 2 == 0) {
                    reels[i] = (reels[i] + 1) % Slot.SYMBOLS;
                    changed = true;
                }
            } else if (spinAt == stopAt) {
                reels[i] = spin.reels()[i];
                changed = true;
                w.playSound(screen, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1f, 1.2f);
                // Two the same and one to go: a rising note.
                if (i == 1 && reels[0] == reels[1]) w.playSound(screen, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.5f);
            }
        }
        if (changed && spinAt % 4 == 0) w.playSound(screen, Sound.BLOCK_NOTE_BLOCK_HAT, 0.4f, 1.8f);
        if (changed) showSign(plugin);
        if (spinAt < REEL_STOP + 2 * REEL_GAP + 6) return;
        Slot.Win win = spin.win();
        spin = null;
        quietSince = tickNo;
        if (win == Slot.Win.NONE) return;
        Settings.Pusher s = plugin.settings().pusher();
        int n = win == Slot.Win.JACKPOT ? s.jackpot() : s.shower();
        Player p = Bukkit.getPlayer(player);
        if (win == Slot.Win.JACKPOT) {
            bigWin(screen);
            w.playSound(screen, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            if (p != null) p.sendActionBar(plugin.lang().get(p, "pusher.jackpot", Lang.tag("n", n)));
        } else {
            w.playSound(screen, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
            if (p != null) p.sendActionBar(plugin.lang().get(p, "pusher.slot", Lang.tag("n", n)));
        }
        shower(plugin, n);
    }

    /** One lamp for each spin waiting. */
    private void showLamps() {
        for (int l = 0; l < Pusher.LANES; l++) {
            BlockDisplay d = lamps[l];
            if (d == null || !d.isValid()) continue;
            boolean on = l < stock;
            d.setBrightness(on ? ON : OFF);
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
                Vector3f to = new Vector3f(laneX(l) * 0.8f + jr.nextFloat(-0.06f, 0.06f), TRAY_Y + 0.005f + (tray.size() / 2 % 3) * 0.012f,
                        FRONT + 0.1f + jr.nextFloat(-0.04f, 0.04f));
                long delay = k++ * 2L;
                later(plugin, () -> {
                    if (!spawned()) return;
                    ItemDisplay coin = model(plugin, at, "pusher_pile_1", from, 1, new Quaternionf());
                    BlockDisplay plainCoin = plain(plugin, at, Material.GOLD_BLOCK, from, new Vector3f(0.13f, 0.02f, 0.13f));
                    Quaternionf flat = new Quaternionf().rotationY(jr.nextFloat(0, 6.28f));
                    // Over the edge, down the chute, then out into the tray.
                    Vector3f mid = new Vector3f(from.x, FIELD_Y - 0.2f, 0.44f);
                    later(plugin, () -> {
                        glide(coin, modelAt(mid, 1, new Quaternionf().rotationX(-0.4f)), 3);
                        glide(plainCoin, box(mid, new Vector3f(0.13f, 0.02f, 0.13f), null, 0), 3);
                    }, 3);
                    later(plugin, () -> {
                        glide(coin, modelAt(to, 0.75f, flat), 4);
                        glide(plainCoin, box(to, new Vector3f(0.13f, 0.02f, 0.13f), null, 0), 4);
                    }, 6);
                    later(plugin, () -> w.playSound(at(w, 0, TRAY_Y, FRONT), Sound.BLOCK_CHAIN_FALL, 0.9f, 1.7f), 10);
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
            banked += push.won();
            quietSince = tickNo;
            showSign(plugin);
            Player p = Bukkit.getPlayer(player);
            if (p != null) p.sendActionBar(plugin.lang().get(p, "pusher.won", Lang.tag("n", push.won()), Lang.tag("won", bought + banked)));
            TextDisplay plus = popText(plugin, at(w, 0, FIELD_Y + 0.3f, EDGE_Z + 0.1f), "<gold><b>+" + push.won(), 0.6f);
            later(plugin, () -> remove(plus), 25);
        }
        if (push.lost() > 0) w.playSound(at(w, -0.7f, FIELD_Y, 0), Sound.BLOCK_CHAIN_BREAK, 0.4f, 0.8f);
    }

    private void end(LuckyArcadePlugin plugin) {
        if (state != State.PLAYING) return;
        state = State.IDLE;
        long tickets = Math.round(banked * plugin.settings().pusher().ticketsPerMedal());
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, won, tickets);
        int kept = banked;
        player = null;
        bought = banked = 0;
        stock = 0;
        spin = null;
        showLamps();
        saveTable();
        if (marker != null && marker.isValid()) marker.setTransformation(box(new Vector3f(), new Vector3f(0), null, 0));
        later(plugin, () -> {
            while (!tray.isEmpty()) remove(tray.poll());
        }, 60);
        if (spawned()) {
            World w = sign.getWorld();
            w.playSound(base(w), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.1f);
            sign.text(MiniText.of(sign(plugin, "sign.pusher.over", "won", kept, "tickets", tickets)));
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
        saveTable();
        plate = launcher = pocket = null;
        plainPlate = marker = plainPocket = null;
        tray.clear();
        sign = null;
        launcherLane = -1;
        for (ItemDisplay[] row : piles) java.util.Arrays.fill(row, null);
        for (BlockDisplay[] row : plainPiles) java.util.Arrays.fill(row, null);
        java.util.Arrays.fill(lamps, null);
    }
}
