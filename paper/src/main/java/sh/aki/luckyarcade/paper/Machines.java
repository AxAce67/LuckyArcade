package sh.aki.luckyarcade.paper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;

/** The machines placed in the world, kept in machines.yml; clicks on them go to the machine. */
final class Machines implements Listener {
    private final LuckyArcadePlugin plugin;
    private final File file;
    private final Map<UUID, Machine> machines = new LinkedHashMap<>();

    Machines(LuckyArcadePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "machines.yml");
    }

    void load() {
        machines.putAll(readMachines(file));
        // Leftovers from a crash: parts are not saved with chunks, but be sure.
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) if (Machine.isPart(plugin, e)) e.remove();
        }
        spawnLoaded();
    }

    static Map<UUID, Machine> readMachines(File file) {
        Map<UUID, Machine> machines = new LinkedHashMap<>();
        YamlConfiguration yaml = DataFile.read(file, "machines");
        if (file.exists() && (!yaml.isList("machines")
                || yaml.getList("machines", List.of()).size() != yaml.getMapList("machines").size()))
            throw new IllegalStateException("Invalid machines.yml");
        for (Map<?, ?> m : yaml.getMapList("machines")) {
            try {
                Machine t = create(String.valueOf(m.get("kind")), UUID.fromString(String.valueOf(m.get("id"))),
                        String.valueOf(m.get("world")), ((Number) m.get("x")).intValue(), ((Number) m.get("y")).intValue(),
                        ((Number) m.get("z")).intValue(), ((Number) m.get("facing")).intValue());
                if (t == null || !(m.get("world") instanceof String world) || world.isBlank()
                        || machines.containsKey(t.id) || m.containsKey("barriers") && !(m.get("barriers") instanceof List<?>))
                    throw new IllegalArgumentException("Unknown, duplicate or damaged machine");
                if (m.get("barriers") instanceof List<?> bs) {
                    t.barriers = new ArrayList<>();
                    for (Object o : bs) {
                        if (!(o instanceof List<?> xyz) || xyz.size() != 3)
                            throw new IllegalArgumentException("Invalid barrier");
                        t.barriers.add(new int[] {((Number) xyz.get(0)).intValue(), ((Number) xyz.get(1)).intValue(), ((Number) xyz.get(2)).intValue()});
                    }
                }
                machines.put(t.id, t);
            } catch (RuntimeException e) {
                throw new IllegalStateException("Invalid machine in machines.yml: " + m, e);
            }
        }
        return machines;
    }

    static final java.util.List<String> KINDS = java.util.List.of("crane", "mole", "shooting", "basket", "retro", "stacker", "punch", "hammer", "gacha", "pusher", "hockey", "counter");

    private static Machine create(String kind, UUID id, String world, int x, int y, int z, int facing) {
        return switch (kind) {
            case "crane" -> new CraneMachine(id, world, x, y, z, facing);
            case "mole" -> new MoleMachine(id, world, x, y, z, facing);
            case "shooting" -> new ShootingGallery(id, world, x, y, z, facing);
            case "basket" -> new BasketMachine(id, world, x, y, z, facing);
            case "retro" -> new RetroMachine(id, world, x, y, z, facing);
            case "stacker" -> new StackerMachine(id, world, x, y, z, facing);
            case "punch" -> new PunchMachine(id, world, x, y, z, facing);
            case "hammer" -> new HammerMachine(id, world, x, y, z, facing);
            case "gacha" -> new GachaMachine(id, world, x, y, z, facing);
            case "pusher" -> new PusherMachine(id, world, x, y, z, facing);
            case "hockey" -> new HockeyMachine(id, world, x, y, z, facing);
            case "counter" -> new PrizeCounter(id, world, x, y, z, facing);
            default -> null;
        };
    }

    void spawnLoaded() {
        for (Machine t : machines.values()) {
            World w = Bukkit.getWorld(t.world);
            if (w != null && w.isChunkLoaded(t.x >> 4, t.z >> 4)) t.spawn(plugin);
        }
    }

    private boolean saveQueued;

    /** Saves at the end of the tick: many machines can change at once (their barriers, after a restart). */
    void save() {
        if (saveQueued) return;
        saveQueued = true;
        Bukkit.getScheduler().runTask(plugin, this::flush);
    }

    /** Saves now if a save is waiting. */
    void flush() {
        if (!saveQueued) return;
        saveQueued = false;
        saveNow();
    }

    private void saveNow() {
        try {
            persist();
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save machines.yml", e);
        }
    }

    private void persist() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Machine t : machines.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.id.toString());
            m.put("kind", t.game());
            m.put("world", t.world);
            m.put("x", t.x);
            m.put("y", t.y);
            m.put("z", t.z);
            m.put("facing", t.facing);
            if (t.barriers != null) {
                List<List<Integer>> bs = new ArrayList<>();
                for (int[] o : t.barriers) bs.add(List.of(o[0], o[1], o[2]));
                m.put("barriers", bs);
            }
            list.add(m);
        }
        yaml.set("machines", list);
        DataFile.write(yaml, file);
    }

    /** Puts a machine down, or returns null when it would overlap one already there. */
    Machine place(String game, World w, int x, int y, int z, int facing) {
        Machine t = create(game, UUID.randomUUID(), w.getName(), x, y, z, facing);
        if (t == null) throw new IllegalArgumentException("unknown machine " + game);
        if (overlaps(t, w)) return null;
        machines.put(t.id, t);
        try {
            persist();
        } catch (IOException | RuntimeException e) {
            machines.remove(t.id);
            throw new java.io.UncheckedIOException(new IOException("Placement was not saved", e));
        }
        t.spawn(plugin);
        return t;
    }

    /** Whether a new machine would stand in another's space: their barriers would get mixed up. */
    private boolean overlaps(Machine t, World w) {
        List<org.bukkit.block.Block> mine = t.footprint(w);
        for (Machine o : machines.values()) {
            if (!o.world.equals(t.world) || Math.abs(o.x - t.x) > 9 || Math.abs(o.z - t.z) > 9 || Math.abs(o.y - t.y) > 3) continue;
            if (o.x == t.x && o.y == t.y && o.z == t.z) return true;
            for (org.bukkit.block.Block b : mine) if (o.covers(b)) return true;
            for (org.bukkit.block.Block b : o.footprint(w)) if (t.covers(b)) return true;
        }
        return false;
    }

    boolean remove(Machine t) {
        if (machines.remove(t.id) == null) return false;
        try {
            persist();
        } catch (IOException | RuntimeException e) {
            machines.put(t.id, t);
            throw new java.io.UncheckedIOException(new IOException("Removal was not saved", e));
        }
        t.finish(plugin);
        t.despawn();
        t.removed(plugin);
        World w = Bukkit.getWorld(t.world);
        if (w != null) t.clearBarriers(w);
        return true;
    }

    Machine byPart(Entity e) {
        String id = plugin.machineId(e);
        if (id == null) return null;
        try {
            return machines.get(UUID.fromString(id));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Rebuilds the machines that show the prizes (cranes and counters), after the prizes changed. A crane someone is
     * playing keeps its prizes till the next change: rebuilding it would end their go.
     */
    void respawnPrizes() {
        for (Machine t : machines.values()) {
            if (!(t instanceof CraneMachine || t instanceof PrizeCounter) || t.inUse()) continue;
            t.despawn();
            World w = Bukkit.getWorld(t.world);
            if (w != null && w.isChunkLoaded(t.x >> 4, t.z >> 4)) t.spawn(plugin);
        }
    }

    /** Rebuilds every machine, for a reload. */
    void respawn() {
        for (Machine t : machines.values()) {
            t.finish(plugin);
            t.despawn();
        }
        spawnLoaded();
    }

    void forEachPart(java.util.function.Consumer<Entity> action) {
        for (Machine t : machines.values()) {
            for (Entity e : t.parts) if (e.isValid()) action.accept(e);
        }
    }

    java.util.Collection<Machine> all() {
        return java.util.Collections.unmodifiableCollection(machines.values());
    }

    /** The machine {@code p} is playing, if any. */
    Machine playedBy(Player p) {
        for (Machine m : machines.values()) if (m.playing(p)) return m;
        return null;
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
        for (Machine m : machines.values()) m.quit(plugin, e.getPlayer());
    }

    void shutdown() {
        for (Machine t : machines.values()) {
            t.finish(plugin);
            t.despawn();
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEntityEvent e) {
        Machine t = byPart(e.getRightClicked());
        if (t == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("luckyarcade.play")) {
            plugin.lang().send(p, "no-permission");
            return;
        }
        t.use(plugin, p, e.getRightClicked());
    }

    @EventHandler
    public void onHit(PrePlayerAttackEntityEvent e) {
        Machine t = byPart(e.getAttacked());
        if (t == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (p.hasPermission("luckyarcade.play")) t.hit(plugin, p, e.getAttacked());
    }

    /**
     * A machine's parts can't be broken or hurt. (The cabinet's screen is an item frame: hitting one breaks it, or
     * knocks its map out, before the attack event above is even asked; a creative player breaks even a fixed one.)
     */
    @EventHandler
    public void onHangingBreak(org.bukkit.event.hanging.HangingBreakEvent e) {
        if (byPart(e.getEntity()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onPartDamage(org.bukkit.event.entity.EntityDamageEvent e) {
        if (byPart(e.getEntity()) != null) e.setCancelled(true);
    }

    /** Clicking at a machine must not break the ground under it or its barriers, nor build into it. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(org.bukkit.event.block.BlockBreakEvent e) {
        if (covered(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler
    public void onClickBlock(org.bukkit.event.player.PlayerInteractEvent e) {
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        org.bukkit.block.Block b = e.getClickedBlock();
        if (b == null || b.getType() != org.bukkit.Material.BARRIER) return;
        for (Machine t : machines.values()) {
            if (!t.covers(b)) continue;
            e.setCancelled(true);
            if (e.getPlayer().hasPermission("luckyarcade.play")) t.clickBlock(plugin, e.getPlayer());
            return;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent e) {
        if (covered(e.getBlock())) e.setCancelled(true);
    }

    private boolean covered(org.bukkit.block.Block b) {
        for (Machine t : machines.values()) if (t.covers(b)) return true;
        return false;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        Chunk c = e.getChunk();
        for (Machine t : machines.values()) {
            if (t.inChunk(c.getWorld(), c.getX(), c.getZ())) t.spawn(plugin);
        }
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent e) {
        Chunk c = e.getChunk();
        for (Machine t : machines.values()) {
            if (t.inChunk(c.getWorld(), c.getX(), c.getZ())) {
                t.finish(plugin);
                t.despawn();
            }
        }
    }
}
