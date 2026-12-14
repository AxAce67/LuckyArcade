package sh.aki.luckyarcade.paper;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import org.bukkit.scheduler.BukkitTask;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckyarcade.core.MedalTable;
import sh.aki.luckyarcade.core.Slot;

/**
 * The medal pusher: pay for a handful of medals, look where you want one and click to drop it onto the plate. The plate
 * slides in and out; the back wall scrapes the medals on it off its front onto the table, and its front pushes the
 * medals on the table, which push each other on, medal by medal ({@link MedalTable}). What goes over the front edge
 * slides down the chute into the tray and comes back to the player; what goes over a side near the front is lost. A
 * pocket slides to and fro under the launcher: a medal dropped into it spins the slot on the screen, and three of a kind
 * rains medals onto the table. Medals won can be played again; sneak and right-click to stop and change them for
 * tickets (the ones bought are only for playing). The table stays as it is between players and restarts.
 */
final class PusherMachine extends Machine {
    static final String GAME = "pusher";
    static final float HALF = 0.78f, BACK = -1.2f, FRONT = 0.5f;
    static final float FIELD_Y = 0.95f, EDGE_Z = (float) MedalTable.EDGE;
    static final float PLATE_IN = (float) MedalTable.PLATE_IN, PLATE_OUT = (float) MedalTable.PLATE_OUT, PLATE_BACK = -0.85f;
    /** The top of the plate (it is 0.12 thick, a little over the table). */
    static final float PLATE_TOP = FIELD_Y + 0.13f;
    static final float LAUNCHER_Y = 1.3f, LAUNCHER_Z = -0.78f, TRAY_Y = 0.42f, SCREEN_Y = 1.555f;
    /** Where a dropped medal lands: on the plate, a little in front of the back wall. */
    static final float LAND_Z = -0.66f;
    /** How far to each side the launcher goes. */
    static final float REACH = 0.5f;
    /** The pocket: its height and depth under the launcher, how far it slides each way, and how long a trip takes. */
    static final float POCKET_Y = 1.1f, POCKET_Z = -0.72f, POCKET_SWING = 0.5f;
    private static final int POCKET_PERIOD = 70;
    /** How close to the pocket's middle a medal must fall to go in. */
    private static final float POCKET_CATCH = 0.075f;
    /** The medal model is a little bigger than a medal on the table: shown smaller. */
    private static final float MEDAL = (float) (MedalTable.R / 0.068);
    /** The most medals shown lying in the tray at once. */
    private static final int TRAY_SHOWN = 16;
    /** A stroke of the plate, out and back, in ticks; the table moves every other tick. */
    private static final int STROKE = 40, EVERY = STROKE / (2 * MedalTable.HALF_STROKE);
    private static final int DROP_EVERY = 6;
    /** Spins waiting, at most (one lamp each). */
    private static final int LAMPS = 6;
    /** Ticks till each reel stops, and a pause after the last. */
    private static final int REEL_STOP = 16, REEL_GAP = 9;
    /** No drop for this long with medals in hand: the game is cashed out. */
    private static final int IDLE_END = 20 * 90;
    /** The slot's symbols, dark enough to read on the cream reels. */
    private static final String[] SYMBOL = {"<#d01828><b>7</b>", "<#e08a00>★", "<#1d5fd0>◆", "<#d0287a>♥", "<#178a35>♣"};
    /** The screen (as in draw-pusher.py): the info line along its top, the reels' middles, the lamps' columns. */
    private static final float INFO_Y = 1.662f, REEL_MID = 1.535f, LAMP_X = 0.45f, REEL_SCALE = 0.7f;
    private static final float[] REEL_X = {-0.21f, 0, 0.21f};
    private static final float[] LAMP_Y = {1.46f, 1.515f, 1.57f};
    private static final Display.Brightness ON = new Display.Brightness(15, 15);
    private static final Vector3f PLAIN_MEDAL = new Vector3f(0.1f, 0.02f, 0.1f);

    private enum State { IDLE, PLAYING }

    private MedalTable table;
    /** Each medal's look (and the plain one), how it is turned, and where it was last sent. */
    private final Map<Integer, ItemDisplay> looks = new HashMap<>();
    private final Map<Integer, BlockDisplay> plains = new HashMap<>();
    private final Map<Integer, Quaternionf> spins = new HashMap<>();
    private final Map<Integer, Vector3f> sent = new HashMap<>();
    private final BlockDisplay[] lamps = new BlockDisplay[LAMPS];
    private ItemDisplay plate, launcher, pocket;
    private BlockDisplay plainPlate, marker, plainPocket;
    /** The medals won this game, lying in the tray until it is over. */
    private final ArrayDeque<Entity> tray = new ArrayDeque<>();
    private TextDisplay sign;
    private final TextDisplay[] reelText = new TextDisplay[3];
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    /** Medals in hand: those bought (only for playing) and those won (played again, or changed for tickets). */
    private int bought, banked;
    private int lastDrop, tickNo, quietSince;
    private float aimX, launcherX = Float.NaN;
    /** The slot: spins waiting, the one going (null when none) and how far along it is. */
    private int stock, spinAt;
    private Slot.Spin spin;
    private final int[] reels = {0, 0, 0};
    /** Medals in the air, not on the table yet: the game isn't over while any are. */
    private int falling;
    private java.io.File saveFile;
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
        if (table == null) table = MedalTable.load(readTable(), new Random());
        model(plugin, at, "pusher_cabinet", new Vector3f(0, 1.2f, -0.35f), 2, new Quaternionf());
        plate = model(plugin, at, "pusher_plate", new Vector3f(0, FIELD_Y + 0.01f, plateZ()), 1, new Quaternionf());
        launcher = model(plugin, at, "pusher_launcher", new Vector3f(0, LAUNCHER_Y, LAUNCHER_Z), 1, new Quaternionf());
        launcherX = 0;
        pocket = model(plugin, at, "pusher_pocket", new Vector3f(pocketX(tickNo), POCKET_Y, POCKET_Z), 1, new Quaternionf());
        plainPocket = plain(plugin, at, Material.CYAN_CONCRETE, new Vector3f(pocketX(tickNo), POCKET_Y, POCKET_Z), new Vector3f(0.18f, 0.06f, 0.14f));
        // Without the pack: a navy base, a blue table, glass in front, a gold roof, a grey plate.
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, FIELD_Y / 2, (BACK + FRONT) / 2), new Vector3f(2 * HALF, FIELD_Y, FRONT - BACK));
        plain(plugin, at, Material.LIGHT_BLUE_CONCRETE, new Vector3f(0, FIELD_Y + 0.005f, (PLATE_BACK + EDGE_Z) / 2), new Vector3f(1.2f, 0.01f, EDGE_Z - PLATE_BACK));
        plain(plugin, at, Material.GLASS_PANE, new Vector3f(0, 1.35f, 0.485f), new Vector3f(1.5f, 0.8f, 0.01f));
        plain(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, 1.78f, (BACK + FRONT) / 2), new Vector3f(2 * HALF, 0.08f, FRONT - BACK));
        plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(0, 1.35f, (BACK + PLATE_BACK) / 2), new Vector3f(1.5f, 0.8f, PLATE_BACK - BACK));
        for (float x : new float[] {-HALF + 0.03f, HALF - 0.03f}) {
            plain(plugin, at, Material.BLUE_CONCRETE, new Vector3f(x, 1.35f, (BACK + FRONT) / 2), new Vector3f(0.06f, 0.8f, FRONT - BACK));
        }
        plain(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, TRAY_Y, FRONT + 0.1f), new Vector3f(1.0f, 0.04f, 0.2f));
        plainPlate = plain(plugin, at, Material.IRON_BLOCK, plainPlateAt(plateZ()), new Vector3f(1.19f, 0.12f, 0.5f));
        for (MedalTable.Medal m : table.medals()) show(plugin, at, m);
        for (int l = 0; l < LAMPS; l++) {
            BlockDisplay d = block(plugin, at, Material.YELLOW_CONCRETE, lampAt(l), new Vector3f(0));
            d.setBrightness(ON);
            lamps[l] = d;
        }
        showLamps();
        clickable(plugin, at(w, 0, 0, 0.75f), 1.6f, 2.0f);
        // Where the next medal will land: a green tile on the plate under the launcher (hidden when no one plays).
        marker = block(plugin, at, Material.LIME_STAINED_GLASS, new Vector3f(0, PLATE_TOP + 0.004f, LAND_Z), new Vector3f(0));
        marker.setBrightness(ON);
        // The screen on the back wall.
        sign = screenText(plugin, at(w, 0, INFO_Y, PLATE_BACK + 0.012f), 0.15f);
        sign.setLineWidth(400);
        // The reels: one big symbol in each window (a text line is a quarter of a block high at scale 1).
        for (int i = 0; i < 3; i++) {
            reelText[i] = screenText(plugin, at(w, REEL_X[i], REEL_MID - 0.25f * REEL_SCALE / 2, PLATE_BACK + 0.012f), REEL_SCALE);
        }
        showSign(plugin);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    /** A flat text on the screen, facing out, with no backdrop. */
    private TextDisplay screenText(LuckyArcadePlugin plugin, Location where, float scale) {
        TextDisplay t = text(plugin, where, scale);
        t.setBillboard(Display.Billboard.FIXED);
        t.setTransformation(item(new Vector3f(), scale));
        t.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
        return t;
    }

    /** Where lamp {@code l} is: the first three up the left of the reels, the rest up the right. */
    private static Vector3f lampAt(int l) {
        return new Vector3f(l < 3 ? -LAMP_X : LAMP_X, LAMP_Y[l % 3], PLATE_BACK + 0.008f);
    }

    /** The plate's front now. */
    private float plateZ() {
        return table == null ? PLATE_IN : (float) table.front();
    }

    private static Vector3f plainPlateAt(float front) {
        return new Vector3f(0, FIELD_Y + 0.07f, front - 0.25f);
    }

    /** Where a medal is shown: on the plate, on the table, or on top of other medals. */
    private static Vector3f where(MedalTable.Medal m) {
        float y = m.onPlate() ? PLATE_TOP : FIELD_Y + 0.006f + m.layer() * 0.018f;
        // Each medal a hair higher or lower than its neighbours, so overlapping ones never lie in one plane and flicker.
        y += (m.id % 5) * 0.0015f;
        return new Vector3f((float) m.x(), y, (float) m.z());
    }

    /** A medal's look, made at its place. */
    private void show(LuckyArcadePlugin plugin, Location at, MedalTable.Medal m) {
        Vector3f c = where(m);
        Quaternionf spin = spins.computeIfAbsent(m.id, k -> new Quaternionf().rotationY(ThreadLocalRandom.current().nextFloat(0, 6.28f)));
        looks.put(m.id, model(plugin, at, "pusher_pile_1", c, MEDAL, spin));
        plains.put(m.id, plain(plugin, at, Material.GOLD_BLOCK, c, PLAIN_MEDAL));
        sent.put(m.id, c);
    }

    /** Every medal that moved glides to where it is now, over the next step. */
    private void showMoves() {
        for (MedalTable.Medal m : table.medals()) {
            Vector3f c = where(m);
            Vector3f was = sent.get(m.id);
            if (was == null || was.distanceSquared(c) < 0.0015f * 0.0015f) continue;
            sent.put(m.id, c);
            ItemDisplay d = looks.get(m.id);
            if (d != null) glide(d, modelAt(c, MEDAL, spins.get(m.id)), EVERY);
            BlockDisplay b = plains.get(m.id);
            if (b != null) glide(b, box(c, PLAIN_MEDAL, null, 0), EVERY);
        }
    }

    private void showSign(LuckyArcadePlugin plugin) {
        if (!spawned()) return;
        Settings.Pusher s = plugin.settings().pusher();
        if (state == State.IDLE) {
            sign.text(MiniText.of(sign(plugin, "sign.pusher.idle", "price", plugin.format(s.price()), "medals", s.medals())));
        } else {
            sign.text(MiniText.of(sign(plugin, "sign.pusher.playing", "medals", bought + banked, "won", banked,
                    "tickets", Math.round(banked * s.ticketsPerMedal()))));
        }
        showReels();
    }

    private void showReels() {
        for (int i = 0; i < 3; i++) {
            if (reelText[i] != null && reelText[i].isValid()) reelText[i].text(MiniText.of(SYMBOL[reels[i]]));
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

    /** Where across the table the player looks (or, looking up, straight in front of them), as far as the launcher goes. */
    private float aim(Player p) {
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
        return (float) Math.max(-REACH, Math.min(REACH, x));
    }

    private void drop(LuckyArcadePlugin plugin, Player p) {
        if (bought > 0) {
            bought--;
            // The last bought medal: from here on the ones won are played, and fewer are left to change for tickets.
            if (bought == 0 && banked > 0) p.sendMessage(plugin.lang().get(p, "pusher.usingwon"));
        } else banked--;
        lastDrop = tickNo;
        quietSince = tickNo;
        float x = Float.isNaN(launcherX) ? aimX : launcherX;
        World w = sign.getWorld();
        w.playSound(at(w, x, LAUNCHER_Y, LAUNCHER_Z), Sound.BLOCK_CHAIN_HIT, 0.8f, 1.6f);
        // The medal passes the pocket's height a few ticks after it leaves the launcher.
        float pocketThen = pocketX(tickNo + 5);
        if (Math.abs(pocketThen - x) < POCKET_CATCH) {
            intoPocket(plugin, p, x, pocketThen);
        } else {
            fall(plugin, x, LAUNCHER_Y - 0.02f, LAUNCHER_Z + 0.06f, LAND_Z, 8);
        }
        showSign(plugin);
    }

    /**
     * A medal falls from ({@code x}, {@code fromY}, {@code fromZ}) and lands at depth {@code z}, in {@code ticks}: on the
     * plate or the table, whichever is under it then. The falling medal stays as its look on the table.
     */
    private void fall(LuckyArcadePlugin plugin, float x, float fromY, float fromZ, float z, int ticks) {
        World w = sign.getWorld();
        Location at = base(w);
        Vector3f from = new Vector3f(x, fromY, fromZ);
        Quaternionf flat = new Quaternionf().rotationY(ThreadLocalRandom.current().nextFloat(0, 6.28f));
        ItemDisplay coin = model(plugin, at, "pusher_pile_1", from, MEDAL, new Quaternionf(flat).rotateX(1.2f));
        BlockDisplay plainCoin = plain(plugin, at, Material.GOLD_BLOCK, from, PLAIN_MEDAL);
        falling++;
        // Where it will be when it lands (the plate may have moved on by then; close enough for the fall).
        float landY = z < plateZ() ? PLATE_TOP : FIELD_Y + 0.006f;
        Vector3f to = new Vector3f(x, landY, z);
        // A new display has to reach the player before it can glide; moved at once it would just jump there.
        later(plugin, () -> {
            glide(coin, modelAt(to, MEDAL, flat), ticks);
            glide(plainCoin, box(to, PLAIN_MEDAL, null, 0), ticks);
        }, 3);
        later(plugin, () -> {
            falling--;
            if (table == null || !spawned()) {
                remove(coin);
                remove(plainCoin);
                return;
            }
            MedalTable.Medal m = table.drop(x, z);
            looks.put(m.id, coin);
            plains.put(m.id, plainCoin);
            spins.put(m.id, flat);
            sent.put(m.id, to);
            w.playSound(at(w, x, FIELD_Y, z), Sound.BLOCK_CHAIN_STEP, 0.7f, 1.8f);
        }, ticks + 3L);
    }

    /** The medal drops into the pocket: a spin of the slot is stocked. */
    private void intoPocket(LuckyArcadePlugin plugin, Player p, float x, float pocketAt) {
        World w = sign.getWorld();
        Location at = base(w);
        Vector3f from = new Vector3f(x, LAUNCHER_Y - 0.02f, LAUNCHER_Z + 0.06f);
        ItemDisplay coin = model(plugin, at, "pusher_pile_1", from, MEDAL, new Quaternionf().rotationX(1.2f));
        BlockDisplay plainCoin = plain(plugin, at, Material.GOLD_BLOCK, from, PLAIN_MEDAL);
        Vector3f to = new Vector3f(pocketAt, POCKET_Y + 0.02f, POCKET_Z);
        falling++;
        later(plugin, () -> {
            glide(coin, modelAt(to, MEDAL * 0.8f, new Quaternionf().rotationX(1.4f)), 4);
            glide(plainCoin, box(to, new Vector3f(0.08f, 0.02f, 0.08f), null, 0), 4);
        }, 3);
        later(plugin, () -> {
            remove(coin);
            remove(plainCoin);
            falling--;
            if (!spawned()) return;
            Location in = at(w, pocketAt, POCKET_Y, POCKET_Z);
            w.playSound(in, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.6f);
            w.playSound(in, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            w.spawnParticle(Particle.WAX_ON, in, 8, 0.06, 0.04, 0.06, 0.05);
            if (stock < LAMPS) stock++;
            else banked++; // the stock is full: the medal comes back instead
            showLamps();
            if (p.isOnline()) p.sendActionBar(plugin.lang().get(p, "pusher.pocket"));
            showSign(plugin);
        }, 8);
    }

    /** A shower of {@code n} medals from the roof onto the table. */
    private void shower(LuckyArcadePlugin plugin, int n) {
        World w = sign.getWorld();
        w.spawnParticle(Particle.WAX_ON, at(w, 0, 1.6f, -0.2f), 30, 0.5, 0.1, 0.3, 0.2);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int k = 0; k < n; k++) {
            float x = r.nextFloat(-0.5f, 0.5f), z = r.nextFloat(-0.3f, 0.1f);
            later(plugin, () -> {
                if (spawned()) fall(plugin, x, 1.65f, z - 0.1f, z, 12);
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
        int phase = tickNo % STROKE;
        // The plate: out over the first half of the stroke, back over the second.
        if (phase == 0) movePlate(PLATE_OUT, STROKE / 2);
        if (phase == STROKE / 2) movePlate(PLATE_IN, STROKE / 2);
        // The table moves every other tick, to where the plate will be by the next.
        if (phase % EVERY == 0) {
            List<MedalTable.Fall> falls = table.step(MedalTable.plateAt(phase / EVERY + 1), state == State.PLAYING);
            showMoves();
            payOut(plugin, falls);
        }
        // The pocket slides to and fro (sent every other tick, gliding between).
        if (tickNo % 2 == 0 && pocket != null && pocket.isValid()) {
            Vector3f c = new Vector3f(pocketX(tickNo + 2), POCKET_Y, POCKET_Z);
            glide(pocket, modelAt(c, 1, new Quaternionf()), 2);
            if (plainPocket != null && plainPocket.isValid()) glide(plainPocket, box(c, new Vector3f(0.18f, 0.06f, 0.14f), null, 0), 2);
        }
        if (state != State.PLAYING) return;
        spinSlot(plugin);
        Player p = Bukkit.getPlayer(player);
        if (p == null || !p.getWorld().equals(w) || p.getLocation().distanceSquared(base(w)) > 6 * 6) {
            end(plugin);
            return;
        }
        if (tickNo % 2 == 0) {
            aimX = aim(p);
            if (Float.isNaN(launcherX) || Math.abs(aimX - launcherX) > 0.01f) {
                launcherX = aimX;
                glide(launcher, modelAt(new Vector3f(launcherX, LAUNCHER_Y, LAUNCHER_Z), 1, new Quaternionf()), 2);
                if (marker != null && marker.isValid()) {
                    marker.setTransformation(box(new Vector3f(launcherX, PLATE_TOP + 0.004f, LAND_Z), new Vector3f(0.11f, 0.006f, 0.11f), null, 0));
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
        if (plainPlate != null && plainPlate.isValid()) glide(plainPlate, box(plainPlateAt(z), new Vector3f(1.19f, 0.12f, 0.5f), null, 0), ticks);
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
        if (changed) showReels();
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
        for (int l = 0; l < LAMPS; l++) {
            BlockDisplay d = lamps[l];
            if (d != null && d.isValid()) d.setTransformation(box(lampAt(l), l < stock ? new Vector3f(0.032f, 0.032f, 0.004f) : new Vector3f(0), null, 0));
        }
    }

    /**
     * Medals over the front edge slide down the chute into the tray (the player's, if one is playing); those over a side
     * drop into the gutter.
     */
    private void payOut(LuckyArcadePlugin plugin, List<MedalTable.Fall> falls) {
        if (falls.isEmpty()) return;
        World w = sign.getWorld();
        int got = 0;
        boolean lost = false;
        ThreadLocalRandom jr = ThreadLocalRandom.current();
        for (MedalTable.Fall f : falls) {
            int mid = f.medal().id;
            ItemDisplay coin = looks.remove(mid);
            BlockDisplay plainCoin = plains.remove(mid);
            Quaternionf turned = spins.remove(mid);
            Quaternionf spin = turned == null ? new Quaternionf() : turned;
            sent.remove(mid);
            float x = (float) f.medal().x();
            if (!f.won()) {
                lost = true;
                Vector3f down = new Vector3f(Math.signum(x) * 0.69f, FIELD_Y - 0.25f, (float) f.medal().z());
                glide(coin, modelAt(down, MEDAL, new Quaternionf(spin).rotateZ(1.3f)), 5);
                glide(plainCoin, box(down, PLAIN_MEDAL, null, 0), 5);
                later(plugin, () -> {
                    remove(coin);
                    remove(plainCoin);
                }, 7);
                continue;
            }
            got++;
            // Over the edge, down the chute, then out into the tray.
            Vector3f chute = new Vector3f(x, FIELD_Y - 0.2f, 0.44f);
            Vector3f to = new Vector3f(x * 0.75f + jr.nextFloat(-0.04f, 0.04f), TRAY_Y + 0.005f + (tray.size() / 2 % 3) * 0.012f,
                    FRONT + 0.1f + jr.nextFloat(-0.04f, 0.04f));
            glide(coin, modelAt(chute, MEDAL, new Quaternionf(spin).rotateX(-0.4f)), 4);
            glide(plainCoin, box(chute, PLAIN_MEDAL, null, 0), 4);
            later(plugin, () -> {
                glide(coin, modelAt(to, MEDAL, spin), 4);
                glide(plainCoin, box(to, PLAIN_MEDAL, null, 0), 4);
            }, 5);
            later(plugin, () -> w.playSound(at(w, 0, TRAY_Y, FRONT), Sound.BLOCK_CHAIN_FALL, 0.9f, 1.7f), 9);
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
        }
        if (lost) w.playSound(at(w, -0.7f, FIELD_Y, 0), Sound.BLOCK_CHAIN_BREAK, 0.4f, 0.8f);
        if (got > 0 && state == State.PLAYING) {
            banked += got;
            quietSince = tickNo;
            showSign(plugin);
            Player p = Bukkit.getPlayer(player);
            if (p != null) p.sendActionBar(plugin.lang().get(p, "pusher.won", Lang.tag("n", got), Lang.tag("won", bought + banked)));
            TextDisplay plus = popText(plugin, at(w, 0, FIELD_Y + 0.3f, EDGE_Z + 0.1f), "<gold><b>+" + got, 0.6f);
            later(plugin, () -> remove(plus), 25);
        }
    }

    private void end(LuckyArcadePlugin plugin) {
        if (state != State.PLAYING) return;
        state = State.IDLE;
        long tickets = Math.round(banked * plugin.settings().pusher().ticketsPerMedal());
        // The score is the medals kept to the end (the ones changed for tickets), not all ever won.
        plugin.finish(Bukkit.getOfflinePlayer(player), GAME, banked, tickets);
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
    void removed(LuckyArcadePlugin plugin) {
        java.io.File f = new java.io.File(plugin.getDataFolder(), "pusher/" + id + ".txt");
        if (f.isFile() && !f.delete()) plugin.getLogger().warning("Could not delete " + f);
        table = null;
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
        looks.clear();
        plains.clear();
        sent.clear();
        sign = null;
        java.util.Arrays.fill(reelText, null);
        launcherX = Float.NaN;
        java.util.Arrays.fill(lamps, null);
    }
}
