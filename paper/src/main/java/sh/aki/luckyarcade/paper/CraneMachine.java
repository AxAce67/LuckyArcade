package sh.aki.luckyarcade.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckyarcade.core.Grip;

/**
 * A crane game with two buttons, as in an arcade: a glass case of prizes with a claw over the chute in the front left
 * corner. Button 1 pays and moves the claw right while it is held; let go and it stops. Button 2 then moves it back
 * while held; let go and it comes down. Between the two the player is free to walk round and look from the side. The claw closes, lifts,
 * and carries what it caught to the chute. The nearer a prize is to the middle of the claw, the likelier it holds; it
 * may still slip on the way up.
 */
final class CraneMachine extends Machine {
    static final String GAME = "crane";
    private static final float FLOOR = 0.8f;
    private static final float CEILING = 2.05f;
    private static final float MIN_X = -0.72f, MAX_X = 0.72f, MIN_Z = -1.55f, MAX_Z = -0.08f;
    /** The chute, in the front left corner, where the claw starts: prizes dropped here come out. */
    private static final float CHUTE_X = -0.55f, CHUTE_Z = -0.27f, CHUTE = 0.4f;
    /** The two buttons on the front, left and right of the middle. */
    private static final float BUTTON_1 = -0.2f, BUTTON_2 = 0.2f;
    /** Blocks a tick: about half a block a second. */
    private static final float SPEED = 0.025f;
    /** The claw's new place is sent every STEP ticks and glides there in STEP ticks, so it moves at an even pace. */
    private static final int STEP = 2;
    /**
     * A held right-click repeats every 4 ticks, so each press lets the claw move for 4 ticks: let go, and it stops
     * where it was when the button came up, instead of running on until the presses are missed.
     */
    private static final int PER_PRESS = 4;
    private static final int PRIZES = 7;
    private static final float PRIZE = 0.15f;
    /** How far under the claw's hub a held prize's bottom hangs. */
    private static final float HANG = 0.25f;
    private static final float CLAW_LOW = FLOOR + 0.3f;

    /** RIGHT and BACK: the claw moving; WAIT: stopped after button 1, waiting for button 2. */
    private enum State { IDLE, RIGHT, WAIT, BACK, DROPPING }

    /** A prize in the case, where it lies on the floor (it moves when pushed or dropped). */
    private static final class Prize {
        final Prizes.CranePrize prize;
        final ItemDisplay display;
        float x, z;

        Prize(Prizes.CranePrize prize, ItemDisplay display, float x, float z) {
            this.prize = prize;
            this.display = display;
            this.x = x;
            this.z = z;
        }
    }

    /** Half a prize's width: the claw sits on it closer than this (and a little more, for the arms' grip). */
    private static final float GRAB = PRIZE / 2 + 0.03f;
    /** How far out the open arms reach from the middle of the claw: a prize nearer than this and GRAB gets pushed. */
    private static final float ARM_REACH = 0.25f;
    /** The claw's height (its hub) when it comes down on top of a prize, and when an arm lands on one. */
    private static final float ON_PRIZE = FLOOR + PRIZE + 0.07f, ARM_ON_PRIZE = FLOOR + PRIZE + 0.29f;
    /** What this go has won so far: prizes carried, or pushed or dropped, into the chute. */
    private final List<Prizes.CranePrize> won = new ArrayList<>();
    private boolean slippedThisGo;
    /** The prize hanging from the claw right now, if any (it lets go of it when it slips). */
    private Prize attached;

    private final List<Prize> prizes = new ArrayList<>();
    private BlockDisplay trolley, cable, head;
    private final BlockDisplay[] prongs = new BlockDisplay[4];
    /** The same claw from the pack's models: the bar across, the trolley, the hub and its arms. */
    private ItemDisplay bridge, packTrolley, packHead;
    private static final int ARMS = 3;
    private final ItemDisplay[] arms = new ItemDisplay[ARMS];
    /** Middle of the cabinet model in z (as CAB_Z in tools/draw-crane.py). */
    private static final float CAB_Z = -0.675f;
    private TextDisplay board;
    private State state = State.IDLE;
    private UUID player;
    private String playerName;
    private float clawX = CHUTE_X, clawZ = CHUTE_Z, clawY = CEILING - 0.2f;
    private boolean open = true;
    private Entity button1, button2;
    /** The last press of the button being held, in ticks; and whether the claw goes back on its own (time ran out). */
    private int held;
    private boolean auto;
    /** When the hold going on began; whether the claw has moved in this step; (taps are told about once each). */
    private int holdStart;
    private boolean moved;
    /** The tick of the press that paid for this go. */
    private int startTick;
    /** The buttons' tops: models from the pack, and plain blocks; they light up and go in when pressed. */
    private ItemDisplay cap1, cap2;
    private BlockDisplay plainButton1, plainButton2;
    private static final float BUTTON_Z = 0.31f;
    /** Ticks without a press before a button counts as let go: a held right-click repeats every 4. */
    private static final int HOLD_GAP = 6;
    /**
     * Before the claw has moved, how long to wait for a second press before calling the first a tap: longer than
     * HOLD_GAP, so a slow network never makes a hold look like a tap.
     */
    private static final int TAP_WAIT = 12;
    /** A mark on the floor right under the claw, so the player sees where it will come down. */
    private BlockDisplay shadow;
    private ItemDisplay mark;
    /** When the current step goes on by itself if no button is pressed. */
    private int endTick;
    private BukkitTask task;
    /** Bumped when a go ends early, so its scheduled steps do nothing. */
    private int go;

    CraneMachine(UUID id, String world, int x, int y, int z, int facing) {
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
        return List.of(new Solid(-0.95f, -1.8f, 0.95f, 0.2f, 0, 3));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        // With the pack: the cabinet as one model (drawn by tools/draw-crane.py), shown at twice its size.
        model(plugin, at, "crane_cabinet", new Vector3f(0, 1, CAB_Z), 2, new Quaternionf());
        bridge = model(plugin, at, "crane_bridge", new Vector3f(), 1, new Quaternionf());
        packTrolley = model(plugin, at, "crane_trolley", new Vector3f(), 1, new Quaternionf());
        packHead = model(plugin, at, "crane_head", new Vector3f(), 1, new Quaternionf());
        for (int i = 0; i < ARMS; i++) arms[i] = model(plugin, at, "crane_arm", new Vector3f(), 1, new Quaternionf());
        // Without it, the same from plain blocks. Cabinet, the floor of the case, the glass, the roof with lights, the chute.
        plain(plugin, at, Material.PINK_CONCRETE, new Vector3f(0, FLOOR / 2, -0.8f), new Vector3f(1.9f, FLOOR, 1.95f));
        plain(plugin, at, Material.WHITE_CONCRETE, new Vector3f(0, FLOOR / 2, 0.18f), new Vector3f(1.7f, 0.5f, 0.02f));
        plain(plugin, at, Material.LIGHT_BLUE_WOOL, new Vector3f(0, FLOOR + 0.005f, -0.8f), new Vector3f(1.8f, 0.01f, 1.85f));
        plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(CHUTE_X, FLOOR + 0.012f, CHUTE_Z), new Vector3f(CHUTE, 0.01f, CHUTE));
        plain(plugin, at, Material.GLASS, new Vector3f(CHUTE_X - CHUTE / 2, FLOOR + 0.1f, CHUTE_Z), new Vector3f(0.02f, 0.2f, CHUTE));
        plain(plugin, at, Material.GLASS, new Vector3f(CHUTE_X, FLOOR + 0.1f, CHUTE_Z - CHUTE / 2), new Vector3f(CHUTE, 0.2f, 0.02f));
        float glassH = 2.25f - FLOOR;
        float gy = FLOOR + glassH / 2;
        plain(plugin, at, Material.GLASS, new Vector3f(0, gy, 0.15f), new Vector3f(1.9f, glassH, 0.02f));
        plain(plugin, at, Material.GLASS, new Vector3f(0, gy, -1.75f), new Vector3f(1.9f, glassH, 0.02f));
        plain(plugin, at, Material.GLASS, new Vector3f(-0.95f, gy, -0.8f), new Vector3f(0.02f, glassH, 1.9f));
        plain(plugin, at, Material.GLASS, new Vector3f(0.95f, gy, -0.8f), new Vector3f(0.02f, glassH, 1.9f));
        for (float[] c : new float[][] {{-0.95f, 0.15f}, {0.95f, 0.15f}, {-0.95f, -1.75f}, {0.95f, -1.75f}}) {
            plain(plugin, at, Material.WHITE_CONCRETE, new Vector3f(c[0], gy, c[1]), new Vector3f(0.06f, glassH, 0.06f));
        }
        plain(plugin, at, Material.PINK_CONCRETE, new Vector3f(0, 2.4f, -0.8f), new Vector3f(1.96f, 0.3f, 2.0f));
        for (int i = 0; i < 7; i++) {
            BlockDisplay bulb = plain(plugin, at, i % 2 == 0 ? Material.YELLOW_CONCRETE : Material.WHITE_CONCRETE,
                    new Vector3f(-0.84f + i * 0.28f, 2.4f, 0.205f), new Vector3f(0.08f, 0.08f, 0.02f));
            bulb.setGlowing(i % 2 == 0);
            bulb.setGlowColorOverride(Color.fromRGB(0xffe066));
        }
        plain(plugin, at, Material.GRAY_CONCRETE, new Vector3f(0, CEILING + 0.08f, -0.8f), new Vector3f(1.8f, 0.03f, 0.05f));
        // The claw.
        trolley = plain(plugin, at, Material.IRON_BLOCK, new Vector3f(), new Vector3f(0.18f, 0.08f, 0.18f));
        cable = block(plugin, at, Material.BLACK_CONCRETE, new Vector3f(), new Vector3f(0.02f, 0.1f, 0.02f));
        head = plain(plugin, at, Material.IRON_BLOCK, new Vector3f(), new Vector3f(0.14f, 0.1f, 0.14f));
        // The mark under the claw: a target ring from the pack, a plain dark square without it.
        shadow = plain(plugin, at, Material.GRAY_CONCRETE, new Vector3f(), new Vector3f(0.12f, 0.004f, 0.12f));
        mark = model(plugin, at, "crane_mark", new Vector3f(), 1, new Quaternionf());
        for (int i = 0; i < 4; i++) prongs[i] = plain(plugin, at, Material.LIGHT_GRAY_CONCRETE, new Vector3f(), new Vector3f(0.03f, 0.2f, 0.03f));
        clawX = CHUTE_X;
        clawZ = CHUTE_Z;
        clawY = CEILING - 0.2f;
        open = true;
        moveClaw(0);
        // The two buttons on a panel, with what they do printed over them.
        plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, FLOOR - 0.12f, 0.2f), new Vector3f(0.7f, 0.26f, 0.04f));
        plainButton1 = plain(plugin, at, Material.LIGHT_BLUE_CONCRETE, new Vector3f(BUTTON_1, FLOOR - 0.15f, 0.23f), new Vector3f(0.18f, 0.18f, 0.05f));
        plainButton2 = plain(plugin, at, Material.ORANGE_CONCRETE, new Vector3f(BUTTON_2, FLOOR - 0.15f, 0.23f), new Vector3f(0.18f, 0.18f, 0.05f));
        cap1 = model(plugin, at, "crane_button_1", new Vector3f(BUTTON_1, FLOOR, BUTTON_Z), 1, new Quaternionf());
        cap2 = model(plugin, at, "crane_button_2", new Vector3f(BUTTON_2, FLOOR, BUTTON_Z), 1, new Quaternionf());
        label(plugin, w, BUTTON_1, "<aqua><b>1 →");
        label(plugin, w, BUTTON_2, "<gold><b>2 ↑");
        // In front of the glass, out of the barrier the case stands in, so clicks reach them.
        // Big enough to hit without aiming: each takes its half of the panel.
        button1 = clickable(plugin, at(w, BUTTON_1, FLOOR - 0.5f, 0.45f), 0.4f, 0.65f);
        button2 = clickable(plugin, at(w, BUTTON_2, FLOOR - 0.5f, 0.45f), 0.4f, 0.65f);
        // In front of the sign on the roof (the model's sign box comes out to z 0.25).
        // In the dark panel of the sign over the glass (2.35 to 2.8 in the model).
        board = text(plugin, at(w, 0, 2.47f, 0.27f), 0.4f);
        board.setBillboard(Display.Billboard.FIXED);
        board.setTransformation(item(new Vector3f(), 0.4f));
        board.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        board.setShadowed(true);
        prizes.clear();
        for (int i = 0; i < PRIZES; i++) addPrize(plugin, at, false);
        showIdle(plugin);
    }

    private void label(LuckyArcadePlugin plugin, World w, float x, String mini) {
        TextDisplay t = text(plugin, at(w, x, FLOOR + 0.0f, 0.23f), 0.35f);
        t.setBillboard(Display.Billboard.FIXED);
        t.setTransformation(item(new Vector3f(), 0.35f));
        t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        t.text(MiniText.of(mini));
        plugin.looks().plainOnly(t);
    }

    /**
     * Lights the button to press now (blinking while it waits), dims the other, and shows a held button pressed in.
     */
    private void showButtons() {
        int now = Bukkit.getCurrentTick();
        int active = switch (state) {
            case IDLE, RIGHT -> 1;
            case WAIT -> 2;
            case BACK -> auto ? 0 : 2;
            default -> 0;
        };
        boolean down = (state == State.RIGHT || state == State.BACK) && !auto && now - held <= HOLD_GAP && held > holdStart;
        for (int n = 1; n <= 2; n++) {
            boolean on = active == n;
            int light = !on ? 10 : down || state == State.IDLE || (now / 8) % 2 == 0 ? 15 : 12;
            boolean in = on && down;
            ItemDisplay cap = n == 1 ? cap1 : cap2;
            BlockDisplay flat = n == 1 ? plainButton1 : plainButton2;
            float x = n == 1 ? BUTTON_1 : BUTTON_2;
            for (Display d : new Display[] {cap, flat}) {
                if (d == null || !d.isValid()) continue;
                Display.Brightness b = d.getBrightness();
                if (b == null || b.getBlockLight() != light) d.setBrightness(new Display.Brightness(light, light));
            }
            glide(cap, modelAt(new Vector3f(x, FLOOR - (in ? 0.025f : 0), BUTTON_Z), 1, new Quaternionf()), 1);
            glide(flat, box(new Vector3f(x, FLOOR - 0.15f, in ? 0.215f : 0.23f), new Vector3f(0.18f, 0.18f, 0.05f), null, 0), 1);
        }
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        showButtons();
        if (spawned()) board.text(MiniText.of(sign(plugin, "sign.crane.idle", "price", plugin.format(plugin.settings().crane().price()))));
    }

    /** Puts the claw at {@link #clawX}, {@link #clawY}, {@link #clawZ}, over {@code ticks}. */
    private void moveClaw(int ticks) {
        glide(trolley, box(new Vector3f(clawX, CEILING, clawZ), new Vector3f(0.18f, 0.08f, 0.18f), null, 0), ticks);
        float len = CEILING - clawY;
        glide(cable, box(new Vector3f(clawX, clawY + len / 2, clawZ), new Vector3f(0.02f, Math.max(0.01f, len), 0.02f), null, 0), ticks);
        glide(head, box(new Vector3f(clawX, clawY, clawZ), new Vector3f(0.14f, 0.1f, 0.14f), null, 0), ticks);
        glide(shadow, box(new Vector3f(clawX, FLOOR + 0.025f, clawZ), new Vector3f(0.12f, 0.004f, 0.12f), null, 0), ticks);
        glide(mark, modelAt(new Vector3f(clawX, FLOOR + 0.02f, clawZ), 1, new Quaternionf()), ticks);
        glide(bridge, modelAt(new Vector3f(0, CEILING + 0.09f, clawZ), 1, new Quaternionf()), ticks);
        glide(packTrolley, modelAt(new Vector3f(clawX, CEILING + 0.07f, clawZ), 1, new Quaternionf()), ticks);
        glide(packHead, modelAt(new Vector3f(clawX, clawY, clawZ), 1, new Quaternionf()), ticks);
        // Each arm hangs from the hub's rim and swings out from it; open, the tips spread wide.
        float tilt = (float) Math.toRadians(open ? 38 : 6);
        for (int i = 0; i < ARMS; i++) {
            float a = (float) (i * 2 * Math.PI / ARMS);
            Vector3f hinge = new Vector3f(clawX + 0.07f * (float) Math.sin(a), clawY - 0.06f, clawZ + 0.07f * (float) Math.cos(a));
            glide(arms[i], modelAt(hinge, 1, new Quaternionf().rotationY(a).rotateX(-tilt)), ticks);
        }
        float spread = open ? 0.11f : 0.055f;
        float[][] off = {{spread, 0}, {-spread, 0}, {0, spread}, {0, -spread}};
        for (int i = 0; i < 4; i++) {
            glide(prongs[i], box(new Vector3f(clawX + off[i][0], clawY - 0.13f, clawZ + off[i][1]), new Vector3f(0.03f, 0.2f, 0.03f), null, 0), ticks);
        }
    }

    private Transformation prizeAt(float x, float y, float z) {
        return item(new Vector3f(x, y + PRIZE / 2, z), PRIZE);
    }

    private static ItemStack look(Prizes.CranePrize p) {
        if (p.item() != null) return p.item().clone();
        return new ItemStack(Material.PAPER);
    }

    /** A new prize at a free spot on the floor (falling in from the top when {@code drop}). */
    private void addPrize(LuckyArcadePlugin plugin, Location at, boolean drop) {
        Prizes.CranePrize p = plugin.prizes().pickCrane();
        if (p == null) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        float x = 0, z = 0;
        for (int tries = 0; tries < 40; tries++) {
            x = (float) r.nextDouble(MIN_X + 0.1, MAX_X - 0.1);
            z = (float) r.nextDouble(MIN_Z + 0.1, MAX_Z - 0.1);
            if (inChute(x, z, 0.25f)) continue;
            boolean clear = true;
            for (Prize o : prizes) if (Math.hypot(o.x - x, o.z - z) < PRIZE * 0.9f) clear = false;
            if (clear) break;
        }
        ItemDisplay d = itemDisplay(plugin, at, look(p), prizeAt(x, drop ? CEILING - 0.4f : FLOOR, z));
        // The model as it is, filling its box with its bottom on the floor: GROUND draws it small in the middle of
        // the box, so it floated. Flat items stand up, facing the front.
        d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        if (drop) {
            float fx = x, fz = z;
            later(plugin, () -> glide(d, prizeAt(fx, FLOOR, fz), 8), 2);
        }
        prizes.add(new Prize(p, d, x, z));
    }

    private static boolean inChute(float x, float z, float margin) {
        return Math.abs(x - CHUTE_X) < CHUTE / 2 + margin && Math.abs(z - CHUTE_Z) < CHUTE / 2 + margin;
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        press(plugin, p, part);
    }

    /** A left-click presses a button as well, but never starts a paid go. */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state != State.IDLE) press(plugin, p, part);
    }

    /** From above, a click on a button lands on the barrier round the case: find the button from the eye. */
    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        double[][] eye = eyeInFrame(p);
        Entity best = null;
        double nearest = 4.5;
        for (Object[] b : new Object[][] {{BUTTON_1, button1}, {BUTTON_2, button2}}) {
            // The button and the half of the deck round it.
            double along = sh.aki.luckyarcade.core.Aim.hit(eye[0], eye[1], new double[] {(float) b[0], FLOOR - 0.05, 0.3},
                    new double[] {0.19, 0.12, 0.14});
            if (along >= 0 && along < nearest) {
                nearest = along;
                best = (Entity) b[1];
            }
        }
        if (best != null) press(plugin, p, best);
    }

    /**
     * A press of a button. Holding right-click on it sends one every four ticks, so the claw moves while presses keep
     * coming and stops when they don't: as on a real machine, it moves while the button is held.
     */
    private void press(LuckyArcadePlugin plugin, Player p, Entity part) {
        if (state == State.IDLE) {
            if (part == button2) plugin.lang().send(p, "crane.press-1");
            else start(plugin, p);
            return;
        }
        if (!p.getUniqueId().equals(player)) {
            plugin.lang().send(p, "busy", Lang.tag("name", playerName));
            return;
        }
        int now = Bukkit.getCurrentTick();
        if (part == button1 && state == State.RIGHT || part == button2 && state == State.BACK && !auto) {
            hold(now);
        } else if (part == button2 && state == State.WAIT) {
            state = State.BACK;
            auto = false;
            moved = false;
            holdStart = held = now;
            World w = p.getWorld();
            w.playSound(base(w), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 0.8f, 1.4f);
        }
        showButtons();
    }

    /** Another press of the button in use: the start of a new hold, or the same one going on. */
    private void hold(int now) {
        if (now - held > (moved ? HOLD_GAP : TAP_WAIT)) {
            holdStart = now;
        }
        held = now;
    }

    /**
     * Whether the claw moves this tick: from the second press of a hold on (a single tap does nothing), and only
     * until the next press is due.
     */
    private boolean moving(int now) {
        return held > holdStart && now - held <= PER_PRESS;
    }

    /** Whether the player has been told once to hold the buttons (kept with the player, so only ever once). */
    private static boolean told(LuckyArcadePlugin plugin, Player p) {
        return p == null || p.getPersistentDataContainer().has(new org.bukkit.NamespacedKey(plugin, "crane-hold-told"));
    }

    /** A tap on button 1 with no hold: it's not over, say to keep the button held down. */
    private void tapped(LuckyArcadePlugin plugin, Player p) {
        if (p == null) return;
        p.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(plugin, "crane-hold-told"),
                org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        p.showTitle(net.kyori.adventure.title.Title.title(plugin.lang().get(p, "crane.hold.title"), plugin.lang().get(p, "crane.hold.sub"),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(100), java.time.Duration.ofMillis(1400), java.time.Duration.ofMillis(300))));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.6f);
    }

    private void start(LuckyArcadePlugin plugin, Player p) {
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        if (prizes.isEmpty()) {
            plugin.lang().send(p, "crane.empty");
            return;
        }
        if (!plugin.charge(p, plugin.settings().crane().price())) return;
        won.clear();
        slippedThisGo = false;
        player = p.getUniqueId();
        playerName = p.getName();
        state = State.RIGHT;
        startTick = holdStart = held = Bukkit.getCurrentTick();
        auto = false;
        moved = false;
        go++;
        endTick = Bukkit.getCurrentTick() + plugin.settings().crane().seconds() * 20;
        World w = p.getWorld();
        plugin.lang().send(p, "crane.start");
        w.playSound(base(w), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 0.8f, 1.2f);
        w.playSound(base(w), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    /** Button 1 let go (or the claw at the right end): wait for button 2. */
    private void stop(LuckyArcadePlugin plugin, int seconds) {
        state = State.WAIT;
        moved = false;
        moveClaw(STEP);
        endTick = Bukkit.getCurrentTick() + seconds * 20;
        World w = board.getWorld();
        w.playSound(base(w), Sound.BLOCK_STONE_BUTTON_CLICK_OFF, 0.8f, 1.2f);
        Player p = Bukkit.getPlayer(player);
        if (p != null) plugin.lang().send(p, "crane.now-2");
    }

    private void tick(LuckyArcadePlugin plugin) {
        if (!spawned() || state == State.IDLE || state == State.DROPPING) {
            if (task != null) task.cancel();
            task = null;
            return;
        }
        int now = Bukkit.getCurrentTick();
        Player p = Bukkit.getPlayer(player);
        int seconds = plugin.settings().crane().seconds();
        switch (state) {
            case RIGHT -> {
                if (now - held > HOLD_GAP) {
                    // Let go after moving: it stops where it is. A tap, or nothing for too long: see below.
                    if (moved || now >= endTick) {
                        stop(plugin, seconds);
                        break;
                    }
                    if (now - held == TAP_WAIT + 1) {
                        // A tap. The first time ever, explain holding. After that it stops the claw where it is,
                        // as on 2; but not the press that paid, so one can pay with a click and then hold.
                        if (!told(plugin, p)) tapped(plugin, p);
                        else if (held != startTick) {
                            stop(plugin, seconds);
                            break;
                        }
                    }
                }
                if (moving(now)) {
                    clawX = Math.min(MAX_X, clawX + SPEED);
                    moved = true;
                }
                if (now % STEP == 0) moveClaw(STEP);
                if (now % 4 == 0) board.getWorld().playSound(head.getLocation(), Sound.BLOCK_PISTON_CONTRACT, 0.15f, 2f);
                if (clawX >= MAX_X) stop(plugin, seconds);
            }
            case BACK -> {
                // Let go after moving it back, or a single tap (no second press in time): it comes down where it is.
                if (!auto && (moved ? now - held > HOLD_GAP : now - held > TAP_WAIT)) {
                    drop(plugin);
                    break;
                }
                if (auto || moving(now)) {
                    clawZ = Math.max(MIN_Z, clawZ - SPEED);
                    moved = true;
                }
                if (now % STEP == 0) moveClaw(STEP);
                if (now % 4 == 0) board.getWorld().playSound(head.getLocation(), Sound.BLOCK_PISTON_CONTRACT, 0.15f, 2f);
                if (clawZ <= MIN_Z) drop(plugin);
            }
            case WAIT -> {
                // Gone, or no press in time: the claw goes back on its own, all the way.
                if (p == null || now >= endTick) {
                    state = State.BACK;
                    auto = true;
                }
            }
            default -> {}
        }
        showButtons();
        if (now % 5 == 0 && spawned()) {
            String key = state == State.WAIT ? "sign.crane.wait" : "sign.crane.playing";
            board.text(MiniText.of(sign(plugin, key, "seconds", Math.max(0, (endTick - now + 19) / 20))));
            if (p != null) p.sendActionBar(plugin.lang().get(p, state == State.RIGHT ? "crane.bar.1" : "crane.bar.2"));
        }
    }

    /**
     * The claw comes down (onto a prize, if it is over one), closes, lifts, and carries what it holds to the chute.
     *
     * <p>What happens depends on where it came down. Over a prize's middle it may hold it (see {@link Grip}); held,
     * the prize may still slip out on the way, and stays where it falls. With only an arm on a prize, the closing
     * arms push it towards the middle of the claw. A prize that ends up over the chute falls in and is won.
     */
    private void drop(LuckyArcadePlugin plugin) {
        if (state == State.IDLE || state == State.DROPPING) return;
        state = State.DROPPING;
        showButtons();
        if (task != null) task.cancel();
        task = null;
        won.clear();
        slippedThisGo = false;
        attached = null;
        int my = go;
        World w = board.getWorld();
        Settings.Crane s = plugin.settings().crane();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        // The prize nearest the middle of the claw, and how the claw meets it.
        Prize near = null;
        double dist = Double.MAX_VALUE;
        for (Prize p : prizes) {
            double d = Math.hypot(p.x - clawX, p.z - clawZ);
            if (d < dist) {
                dist = d;
                near = p;
            }
        }
        boolean onTop = near != null && dist < GRAB;
        boolean armOn = near != null && !onTop && dist < GRAB + ARM_REACH - 0.1f;
        float stop = onTop ? ON_PRIZE : armOn ? ARM_ON_PRIZE : CLAW_LOW;
        int down = Math.max(8, Math.round((clawY - stop) / 0.06f));
        w.playSound(base(w), Sound.BLOCK_PISTON_EXTEND, 0.5f, 0.8f);
        clawY = stop;
        moveClaw(down);
        Prize target = near;
        later(plugin, () -> {
            if (my != go) return;
            open = false;
            moveClaw(5);
            w.playSound(at(w, clawX, FLOOR, clawZ), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.6f, 1.4f);
            Prize held = null;
            if (onTop) {
                double q = Grip.quality(Math.hypot(target.x - clawX, target.z - clawZ), GRAB);
                if (r.nextDouble() < Grip.hold(q, s.strength(), target.prize.heavy())) {
                    held = target;
                } else {
                    // The arms close round it but can't hold: they squeeze it a little towards the middle.
                    push(plugin, target, 0.5f, 0.04f);
                }
            } else if (armOn) {
                // An arm comes down on its side and drags it in as the claw closes.
                push(plugin, target, 0.45f, 0.05f);
            }
            Prize carried = held;
            later(plugin, () -> lift(plugin, my, carried, s), 7);
        }, down + 1);
    }

    /** Moves a prize {@code share} of the way towards the middle of the claw, give or take {@code jitter}. */
    private void push(LuckyArcadePlugin plugin, Prize p, float share, float jitter) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        float x = p.x + (clawX - p.x) * share + (float) r.nextDouble(-jitter, jitter);
        float z = p.z + (clawZ - p.z) * share + (float) r.nextDouble(-jitter, jitter);
        land(plugin, p, x, z, FLOOR, 5);
    }

    /** Lifts the claw, the prize with it if held; it may slip out on the way up or across. */
    private void lift(LuckyArcadePlugin plugin, int my, Prize held, Settings.Crane s) {
        if (my != go || !spawned()) return;
        clawY = CEILING - 0.2f;
        int up = 18;
        moveClaw(up);
        float fromX = clawX, fromZ = clawZ;
        float dist = (float) Math.hypot(CHUTE_X - clawX, CHUTE_Z - clawZ);
        int across = Math.max(4, Math.round(dist / 0.035f));
        // Whether, and when, it slips: anywhere from just off the floor to over the chute.
        double when = -1;
        attached = held;
        if (held != null) {
            glide(held.display, prizeAt(clawX, clawY - HANG, clawZ), up);
            double q = Grip.quality(Math.hypot(held.x - clawX, held.z - clawZ), GRAB);
            if (ThreadLocalRandom.current().nextDouble() < Grip.slip(q, s.dropChance(), held.prize.heavy())) {
                when = ThreadLocalRandom.current().nextDouble();
            }
        }
        if (when >= 0) {
            int at = (int) Math.round(when * (up + across));
            Prize fell = held;
            later(plugin, () -> {
                if (my != go || !spawned() || attached != fell) return;
                attached = null;
                slippedThisGo = true;
                // Where the claw is at that moment: still over the spot, or part way to the chute.
                float t = at <= up ? 0 : (at - up) / (float) across;
                float y = at <= up ? FLOOR + (CEILING - 0.2f - HANG - FLOOR) * at / up : CEILING - 0.2f - HANG;
                float x = fromX + (CHUTE_X - fromX) * t + (float) ThreadLocalRandom.current().nextDouble(-0.05, 0.05);
                float z = fromZ + (CHUTE_Z - fromZ) * t + (float) ThreadLocalRandom.current().nextDouble(-0.05, 0.05);
                land(plugin, fell, x, z, y, 3);
            }, Math.max(1, at));
        }
        later(plugin, () -> carry(plugin, my, across), up + 1);
    }

    /**
     * Drops a prize from height {@code y} to the floor at (x, z), or into the chute if it is over it; then pushes it
     * clear of any prize it would land on.
     */
    private void land(LuckyArcadePlugin plugin, Prize p, float x, float z, float y, int ticksAfter) {
        x = Math.max(MIN_X - 0.1f + PRIZE / 2, Math.min(MAX_X + 0.1f - PRIZE / 2, x));
        z = Math.max(MIN_Z - 0.1f + PRIZE / 2, Math.min(MAX_Z + 0.08f - PRIZE / 2, z));
        World w = board.getWorld();
        int fall = Math.max(3, Math.round((y - FLOOR) / 0.12f));
        if (inChute(x, z, 0.02f)) {
            prizes.remove(p);
            won.add(p.prize);
            glide(p.display, prizeAt(CHUTE_X, FLOOR - 0.5f, CHUTE_Z), fall + 4);
            w.playSound(at(w, CHUTE_X, FLOOR, CHUTE_Z), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f);
            later(plugin, () -> {
                p.display.remove();
                parts.remove(p.display);
            }, fall + 5);
            later(plugin, () -> {
                if (spawned()) addPrize(plugin, base(board.getWorld()), true);
            }, 40);
            return;
        }
        // Not on top of another: slide off it.
        for (int i = 0; i < 6; i++) {
            for (Prize o : prizes) {
                if (o == p) continue;
                double d = Math.hypot(o.x - x, o.z - z);
                if (d < PRIZE * 0.8 && d > 1e-4) {
                    x = o.x + (float) ((x - o.x) / d * PRIZE * 0.8);
                    z = o.z + (float) ((z - o.z) / d * PRIZE * 0.8);
                } else if (d <= 1e-4) {
                    x += 0.1f;
                }
            }
        }
        p.x = Math.max(MIN_X - 0.1f + PRIZE / 2, Math.min(MAX_X + 0.1f - PRIZE / 2, x));
        p.z = Math.max(MIN_Z - 0.1f + PRIZE / 2, Math.min(MAX_Z + 0.08f - PRIZE / 2, z));
        glide(p.display, prizeAt(p.x, FLOOR, p.z), Math.max(ticksAfter, fall));
        if (y > FLOOR + 0.05f) w.playSound(at(w, p.x, FLOOR, p.z), Sound.ENTITY_ITEM_FRAME_REMOVE_ITEM, 0.8f, 0.8f);
    }

    /** Carries the claw to the chute, opens it there (what it still holds falls in), and ends the go. */
    private void carry(LuckyArcadePlugin plugin, int my, int ticks) {
        if (my != go || !spawned()) return;
        clawX = CHUTE_X;
        clawZ = CHUTE_Z;
        moveClaw(ticks);
        // What it holds goes with it, even one that will slip on the way: until then it hangs from the claw.
        if (attached != null) glide(attached.display, prizeAt(clawX, clawY - HANG, clawZ), ticks);
        later(plugin, () -> {
            if (my != go || !spawned()) return;
            open = true;
            moveClaw(4);
            // Still held (it did not slip on the way): it drops into the chute.
            Prize carried = attached;
            attached = null;
            if (carried != null && prizes.contains(carried)) land(plugin, carried, CHUTE_X, CHUTE_Z, clawY - HANG, 4);
            later(plugin, () -> {
                if (my != go || !spawned()) return;
                World w = board.getWorld();
                boolean any = !won.isEmpty();
                w.playSound(base(w), any ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 1f);
                if (any) w.spawnParticle(Particle.HAPPY_VILLAGER, at(w, CHUTE_X, FLOOR + 0.3f, CHUTE_Z + 0.3f), 12, 0.2, 0.2, 0.2, 0);
                settle(plugin, List.copyOf(won), slippedThisGo);
            }, 8);
        }, ticks + 2);
    }

    /** The go is over: the prize if any, and the player free to walk again. */
    private void settle(LuckyArcadePlugin plugin, List<Prizes.CranePrize> wins, boolean slipped) {
        UUID who = player;
        state = State.IDLE;
        player = null;
        if (who != null) {
            var off = Bukkit.getOfflinePlayer(who);
            plugin.book().score(off, GAME, wins.size());
            Player p = off.getPlayer();
            for (Prizes.CranePrize won : wins) {
                if (won.item() != null) {
                    if (p != null) {
                        LuckyArcadePlugin.give(p, won.item());
                        plugin.lang().send(p, "crane.won", Lang.tag("prize", name(won.item())));
                    } else {
                        // Gone before the claw came back: kept for when they are next on.
                        plugin.book().hold(off, won.item());
                    }
                } else {
                    plugin.book().give(off, won.tickets());
                    if (p != null) plugin.lang().send(p, "crane.won-tickets", Lang.tag("tickets", won.tickets()),
                            Lang.tag("total", plugin.book().tickets(off)));
                }
            }
            if (wins.isEmpty() && p != null) plugin.lang().send(p, slipped ? "crane.slipped" : "crane.missed");
        }
        if (spawned()) later(plugin, () -> {
            if (state == State.IDLE) showIdle(plugin);
        }, 40);
        if (spawned()) board.text(MiniText.of(sign(plugin, !wins.isEmpty() ? "sign.crane.won" : "sign.crane.missed")));
    }

    /** What the game calls it: the name given on an anvil, the item's own, or the kind's in the player's language. */
    private static Component called(ItemStack item) {
        var meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.displayName();
        if (meta != null && meta.hasItemName()) return meta.itemName();
        return Component.translatable(item.translationKey());
    }

    static Component name(ItemStack item) {
        Component n = called(item);
        return item.getAmount() > 1 ? n.append(Component.text(" ×" + item.getAmount())) : n;
    }

    /** A go cut short (the machine going away, the server stopping): what is in the chute is won, the player free again. */
    @Override
    void finish(LuckyArcadePlugin plugin) {
        if (task != null) task.cancel();
        task = null;
        if (state == State.IDLE) return;
        go++;
        // What already fell into the chute is theirs.
        settle(plugin, List.copyOf(won), slippedThisGo);
    }

    /** The player gone: no more presses come, so the claw stops, then goes back and comes down by itself. */
    @Override
    void quit(LuckyArcadePlugin plugin, Player p) {}

    @Override
    boolean playing(Player p) {
        return state != State.IDLE && p.getUniqueId().equals(player);
    }

    @Override
    boolean inUse() {
        return state != State.IDLE;
    }

    @Override
    protected void cleared() {
        prizes.clear();
        board = null;
        cap1 = cap2 = null;
        plainButton1 = plainButton2 = null;
        trolley = cable = head = shadow = null;
        bridge = packTrolley = packHead = mark = null;
        java.util.Arrays.fill(arms, null);
        button1 = button2 = null;
    }
}
