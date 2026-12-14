package sh.aki.luckyarcade.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A machine placed in the world (a game, the prize counter), built from display entities, as Lucky Casino's tables
 * are. The entities are not saved with the
 * chunk: they are made when the chunk loads and dropped when it unloads, so nothing is left behind.
 *
 * <p>Layout is in the machine's own frame: x to its right, y up, z out of its front (towards the
 * players), origin at the middle of the block it stands in. {@link #facing} turns that frame to the world.
 */
abstract class Machine {
    final UUID id;
    final String world;
    final int x, y, z;
    /** Degrees, a multiple of 90: 0 faces south (+z), 90 west, 180 north, 270 east. */
    final int facing;

    protected final List<Entity> parts = new ArrayList<>();
    /**
     * The barriers this machine last put down, as offsets from its base, saved with it: when its shape changes in an
     * update, the old ones are taken away even where the new shape has none. Null for machines saved before this.
     */
    List<int[]> barriers;

    Machine(UUID id, String world, int x, int y, int z, int facing) {
        this.id = id;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = Math.floorMod(facing, 360);
    }

    /** The machine's name in machines.yml and commands. */
    abstract String game();

    abstract boolean spawned();

    /** Makes the entities. Called with the chunk loaded and nothing spawned. */
    protected abstract void build(LuckyArcadePlugin plugin, World w, Location at);

    /** Ends any game in progress now and gives what it earned (chunk unload, removal, plugin stop). */
    abstract void finish(LuckyArcadePlugin plugin);

    /** Right-click on one of the machine's clickable parts. */
    abstract void use(LuckyArcadePlugin plugin, Player p, Entity part);

    /** Left-click on one of the machine's clickable parts. */
    abstract void hit(LuckyArcadePlugin plugin, Player p, Entity part);

    /** The player gone (logged out, kicked): end their game now and give what it earned. */
    void quit(LuckyArcadePlugin plugin, Player p) {}

    /** Whether anyone is playing here just now. */
    boolean inUse() {
        return false;
    }

    /** Whether {@code p} is playing here just now. */
    boolean playing(Player p) {
        return false;
    }

    /** Taken away for good (after its entities are gone): drop anything kept for it on disk. */
    void removed(LuckyArcadePlugin plugin) {}

    /**
     * How many ticks behind the player sees the game: what the server sent takes half their ping to arrive, and their
     * click half to come back. A timed press is judged by what they saw then (at most 6 ticks back).
     */
    static int lag(Player p) {
        return Math.max(0, Math.min(6, Math.round(p.getPing() / 50f)));
    }

    /** Forgets references to the entities once they are removed. */
    protected void cleared() {}

    final void spawn(LuckyArcadePlugin plugin) {
        World w = Bukkit.getWorld(world);
        // Built, not "valid": a machine's entities stop being valid while its chunk is only partly loaded (a player
        // a little way off), and building again then would leave the first set standing beside the second.
        if (w == null || built) return;
        despawn();
        sweep(plugin, w);
        built = true;
        try {
            build(plugin, w, base(w));
        } catch (RuntimeException e) {
            // One broken machine must not stop the plugin or leave half its entities behind.
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Could not build the " + game() + " at " + x + " " + y + " " + z, e);
            despawn();
            return;
        }
        // Not while the chunk is still loading.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (placeBarriers(w)) plugin.machines().save();
        });
    }

    /**
     * A solid part of the machine, in its frame: blocks whose centre falls inside get a barrier, from {@code from}
     * blocks above the base up to {@code to}. Display entities have no collision; barriers stop players walking
     * through and keep clicks from reaching the ground behind.
     */
    protected record Solid(float x0, float z0, float x1, float z1, int from, int to) {}

    protected List<Solid> solids() {
        return List.of();
    }

    /** The blocks this machine fills with barriers. */
    final List<org.bukkit.block.Block> footprint(World w) {
        List<org.bukkit.block.Block> out = new ArrayList<>();
        Quaternionf back = new Quaternionf(turn()).conjugate();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                Vector3f local = new Vector3f(dx, 0, dz).rotate(back);
                for (Solid s : solids()) {
                    if (local.x < s.x0() - 1e-3 || local.x > s.x1() + 1e-3 || local.z < s.z0() - 1e-3 || local.z > s.z1() + 1e-3) continue;
                    for (int h = s.from(); h < s.to(); h++) out.add(w.getBlockAt(x + dx, y + h, z + dz));
                }
            }
        }
        return out;
    }

    /**
     * Barriers go only where there is air, so nothing built there is lost; ones left from an older shape go.
     * Returns whether the record of them changed.
     */
    final boolean placeBarriers(World w) {
        List<org.bukkit.block.Block> now = footprint(w);
        java.util.Set<org.bukkit.block.Block> keep = new java.util.HashSet<>(now);
        if (barriers != null) {
            for (int[] o : barriers) {
                org.bukkit.block.Block b = w.getBlockAt(x + o[0], y + o[1], z + o[2]);
                if (!keep.contains(b) && b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
            }
        }
        List<int[]> placed = new ArrayList<>();
        for (org.bukkit.block.Block b : now) {
            if (b.getType().isAir()) b.setType(Material.BARRIER, false);
            if (b.getType() == Material.BARRIER) placed.add(new int[] {b.getX() - x, b.getY() - y, b.getZ() - z});
        }
        boolean changed = barriers == null || !same(barriers, placed);
        barriers = placed;
        return changed;
    }

    private static boolean same(List<int[]> a, List<int[]> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!java.util.Arrays.equals(a.get(i), b.get(i))) return false;
        return true;
    }

    final void clearBarriers(World w) {
        for (org.bukkit.block.Block b : footprint(w)) {
            if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
        }
        if (barriers != null) {
            for (int[] o : barriers) {
                org.bukkit.block.Block b = w.getBlockAt(x + o[0], y + o[1], z + o[2]);
                if (b.getType() == Material.BARRIER) b.setType(Material.AIR, false);
            }
        }
    }

    /** Whether a block is part of the machine, or the ground under it: not to be broken or built on. */
    final boolean covers(org.bukkit.block.Block block) {
        if (!block.getWorld().getName().equals(world)) return false;
        int dx = block.getX() - x, dy = block.getY() - y, dz = block.getZ() - z;
        int top = 0;
        for (Solid s : solids()) top = Math.max(top, s.to());
        if (Math.abs(dx) > 4 || Math.abs(dz) > 4 || dy < -1 || dy >= top) return false;
        Vector3f local = new Vector3f(dx, 0, dz).rotate(new Quaternionf(turn()).conjugate());
        for (Solid s : solids()) {
            if (local.x >= s.x0() - 1e-3 && local.x <= s.x1() + 1e-3 && local.z >= s.z0() - 1e-3 && local.z <= s.z1() + 1e-3) return true;
        }
        return false;
    }

    /** Whether this machine's entities are out in the world (they may be paused, with the chunk partly loaded). */
    private boolean built;

    final void despawn() {
        // Every part, valid or not: a paused one would otherwise stay behind.
        for (Entity e : parts) if (!e.isDead()) e.remove();
        parts.clear();
        built = false;
        cleared();
    }

    /** Takes away any parts of this machine still in the chunks around it, from before. */
    private void sweep(LuckyArcadePlugin plugin, World w) {
        String mine = id.toString();
        for (int cx = (x >> 4) - 1; cx <= (x >> 4) + 1; cx++) {
            for (int cz = (z >> 4) - 1; cz <= (z >> 4) + 1; cz++) {
                if (!w.isChunkLoaded(cx, cz)) continue;
                for (Entity e : w.getChunkAt(cx, cz).getEntities()) {
                    if (mine.equals(plugin.machineId(e))) e.remove();
                }
            }
        }
    }

    boolean inChunk(World w, int chunkX, int chunkZ) {
        return w.getName().equals(world) && x >> 4 == chunkX && z >> 4 == chunkZ;
    }

    Location base(World w) {
        return new Location(w, x + 0.5, y, z + 0.5);
    }

    /** A point in the machine's frame, in the world. */
    Location at(World w, float lx, float ly, float lz) {
        Vector3f v = new Vector3f(lx, ly, lz).rotate(turn());
        return base(w).add(v.x, v.y, v.z);
    }

    /**
     * A right-click on one of this machine's barrier blocks. Clicks aimed at a part from above land on the barrier
     * the part stands in, so a machine can work out from the eye what was meant.
     */
    void clickBlock(LuckyArcadePlugin plugin, Player p) {}

    /** The player's eye and look, in this machine's frame: {eye x, y, z} and {look x, y, z}. */
    double[][] eyeInFrame(Player p) {
        Location eye = p.getEyeLocation();
        Location b = base(eye.getWorld());
        Quaternionf back = turn().conjugate();
        Vector3f o = new Vector3f((float) (eye.getX() - b.getX()), (float) (eye.getY() - b.getY()), (float) (eye.getZ() - b.getZ())).rotate(back);
        org.bukkit.util.Vector dv = eye.getDirection();
        Vector3f d = new Vector3f((float) dv.getX(), (float) dv.getY(), (float) dv.getZ()).rotate(back);
        return new double[][] {{o.x, o.y, o.z}, {d.x, d.y, d.z}};
    }

    Quaternionf turn() {
        // Facing 0 keeps the front on +z; each 90 degrees turns the front clockwise seen from above (south, west, north, east).
        return new Quaternionf().rotationY((float) Math.toRadians(-facing));
    }

    /** A box of a block, centred at {@code c} with size {@code s}, optionally tipped about {@code pivot} around x. */
    protected Transformation box(Vector3f c, Vector3f s, Vector3f pivot, float tip) {
        Quaternionf turn = turn();
        Quaternionf tipRot = new Quaternionf().rotationX(tip);
        // Block models span 0..1 from their corner, so move the corner to c - s/2 (then tip about the pivot).
        Vector3f corner = new Vector3f(c).sub(new Vector3f(s).mul(0.5f));
        Vector3f local = pivot == null ? corner : new Vector3f(corner).sub(pivot).rotate(tipRot).add(pivot);
        Vector3f t = local.rotate(new Quaternionf(turn));
        Quaternionf left = new Quaternionf(turn).mul(tipRot);
        return new Transformation(t, left, new Vector3f(s), new Quaternionf());
    }

    /** An item standing upright, facing the front. */
    protected Transformation item(Vector3f c, float scale) {
        Quaternionf turn = turn();
        return new Transformation(new Vector3f(c).rotate(new Quaternionf(turn)), turn, new Vector3f(scale), new Quaternionf());
    }

    /** An item lying flat on a surface, its top towards the back of the machine, turned by {@code spin} radians. */
    protected Transformation flat(Vector3f c, float scale, float spin) {
        Quaternionf turn = turn();
        Quaternionf rot = new Quaternionf(turn).rotateY(spin).rotateX((float) -Math.PI / 2);
        return new Transformation(new Vector3f(c).rotate(new Quaternionf(turn)), rot, new Vector3f(scale), new Quaternionf());
    }

    /** Moves a display smoothly to {@code to} over {@code ticks} (shown by the client between the two states). */
    protected static void glide(Display d, Transformation to, int ticks) {
        if (d == null || !d.isValid()) return;
        // Nothing to move: leave it. Restarting the glide with the same place would make the client play its last
        // move over again, from where that one began.
        if (same(d.getTransformation(), to)) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        d.setTransformation(to);
    }

    private static boolean same(Transformation a, Transformation b) {
        return a.getTranslation().equals(b.getTranslation(), 1e-5f) && a.getScale().equals(b.getScale(), 1e-5f)
                && a.getLeftRotation().equals(b.getLeftRotation(), 1e-5f) && a.getRightRotation().equals(b.getRightRotation(), 1e-5f);
    }

    protected void prepare(LuckyArcadePlugin plugin, Display d) {
        plugin.tag(d, id);
        d.setPersistent(false);
        d.setViewRange(0.6f);
        // Lit evenly, so the machine reads the same in a dark hall.
        d.setBrightness(new Display.Brightness(15, 15));
    }

    protected BlockDisplay block(LuckyArcadePlugin plugin, Location at, Material m, Vector3f c, Vector3f s) {
        BlockData data = m.createBlockData();
        Transformation t = box(c, s, null, 0);
        BlockDisplay d = at.getWorld().spawn(at, BlockDisplay.class, b -> {
            prepare(plugin, b);
            b.setBlock(data);
            b.setTransformation(t);
        });
        parts.add(d);
        return d;
    }

    protected ItemDisplay itemDisplay(LuckyArcadePlugin plugin, Location at, ItemStack stack, Transformation t) {
        ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, i -> {
            prepare(plugin, i);
            i.setItemStack(stack);
            i.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            i.setTransformation(t);
        });
        parts.add(d);
        return d;
    }

    /**
     * A model from the pack, seen only by players who loaded it. Its centre sits at {@code c} (in the frame) and it
     * is turned by {@code spin} radians about y, then scaled.
     */
    protected ItemDisplay model(LuckyArcadePlugin plugin, Location at, String name, Vector3f c, float scale, Quaternionf spin) {
        return plugin.looks().packOnly(itemDisplay(plugin, at, plugin.model(name), modelAt(c, scale, spin)));
    }

    protected Transformation modelAt(Vector3f c, float scale, Quaternionf spin) {
        return new Transformation(new Vector3f(c).rotate(turn()), new Quaternionf(turn()).mul(spin), new Vector3f(scale), new Quaternionf());
    }

    /** A block part seen only by players without the pack (a model replaces it). */
    protected BlockDisplay plain(LuckyArcadePlugin plugin, Location at, Material m, Vector3f c, Vector3f s) {
        return plugin.looks().plainOnly(block(plugin, at, m, c, s));
    }

    protected TextDisplay text(LuckyArcadePlugin plugin, Location at, float scale) {
        TextDisplay d = at.getWorld().spawn(at, TextDisplay.class, t -> {
            prepare(plugin, t);
            t.setBillboard(Display.Billboard.CENTER);
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
        });
        parts.add(d);
        return d;
    }

    protected Interaction clickable(LuckyArcadePlugin plugin, Location at, float width, float height) {
        Interaction i = at.getWorld().spawn(at, Interaction.class, e -> {
            plugin.tag(e, id);
            e.setPersistent(false);
            e.setInteractionWidth(width);
            e.setInteractionHeight(height);
            e.setResponsive(true);
        });
        parts.add(i);
        return i;
    }

    /**
     * Words on a sign at the machine, in the server's language (everyone around sees the same sign): the message
     * {@code key} with each {@code <name>} in {@code namesAndValues} put in.
     */
    static String sign(LuckyArcadePlugin plugin, String key, Object... namesAndValues) {
        String s = plugin.lang().raw(Bukkit.getConsoleSender(), key);
        for (int i = 0; i + 1 < namesAndValues.length; i += 2) {
            s = s.replace("<" + namesAndValues[i] + ">", String.valueOf(namesAndValues[i + 1]));
        }
        return s;
    }

    /** A word over the machine (a score, a result), popping in. */
    protected TextDisplay popText(LuckyArcadePlugin plugin, Location over, String mini, float scale) {
        TextDisplay t = text(plugin, over, 0.05f);
        t.text(MiniText.of(mini));
        later(plugin, () -> glide(t, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()), 4), 2);
        return t;
    }

    /** Fireworks and a fanfare for a big win. */
    protected static void bigWin(Location over) {
        World w = over.getWorld();
        w.spawnParticle(Particle.FIREWORK, over, 40, 0.6, 0.3, 0.6, 0.08);
        w.playSound(over, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1f);
        w.playSound(over, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.5f, 1.4f);
    }

    protected static void later(LuckyArcadePlugin plugin, Runnable r, long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, r, ticks);
    }

    static boolean isPart(LuckyArcadePlugin plugin, Entity e) {
        return e.getPersistentDataContainer().has(plugin.machineKey(), PersistentDataType.STRING);
    }
}
