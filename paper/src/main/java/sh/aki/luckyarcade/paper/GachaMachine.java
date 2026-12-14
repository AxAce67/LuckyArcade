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
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The capsule machine: pay and turn the handle; a capsule rolls out of the chute and pops open. Its colour is the prize:
 * white, blue, purple, gold or rainbow, each worth more tickets and rarer than the one before (config.yml).
 */
final class GachaMachine extends Machine {
    static final String GAME = "gacha";
    static final float HALF = 0.42f, BACK = -0.42f, FRONT = 0.42f;
    static final float LEGS = 0.34f, BASE_TOP = 1.14f, CASE_BOTTOM = 1.2f, CASE_HALF = 0.38f;
    /** The top of the capsules packed in the case (they are part of the machine's model); the loose ones lie on it. */
    static final float HEAP = CASE_BOTTOM + 0.38f;
    static final float HANDLE_X = -0.04f, HANDLE_Y = 0.8f, CHUTE_Y = 0.44f, CHUTE_X = -0.04f, TRAY_Z = 0.6f, STRIP_Y = 1.05f;
    static final List<String> TIERS = List.of("white", "blue", "purple", "gold", "rainbow");
    private static final Material[] PLAIN = {Material.WHITE_WOOL, Material.LIGHT_BLUE_WOOL, Material.PURPLE_WOOL, Material.GOLD_BLOCK,
            Material.MAGENTA_WOOL};
    /** Loose capsules on top of the heap, that jostle when the handle turns. */
    private static final int CAPSULES = 9;

    private final List<ItemDisplay> inside = new ArrayList<>();
    private final List<BlockDisplay> insidePlain = new ArrayList<>();
    private final List<Vector3f> insideAt = new ArrayList<>();
    private ItemDisplay handle;
    private TextDisplay sign;
    private boolean busy;
    private UUID player;
    private int turns;
    /** The prize of the capsule on its way out, not given yet: given at once if the machine goes away first. */
    private int pendingTier = -1;
    private long pendingTickets;

    GachaMachine(UUID id, String world, int x, int y, int z, int facing) {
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
        return List.of(new Solid(-HALF, BACK, HALF, FRONT, 0, 2));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        model(plugin, at, "gacha_machine", new Vector3f(0, 1.1f, 0), 1, new Quaternionf());
        handle = model(plugin, at, "gacha_handle", new Vector3f(HANDLE_X, HANDLE_Y, FRONT), 1, new Quaternionf());
        // Without the pack: grey legs, a red base, a glass case of wool capsules, a red lid, a yellow handle.
        plain(plugin, at, Material.IRON_BLOCK, new Vector3f(0, LEGS / 2, 0), new Vector3f(2 * HALF - 0.1f, LEGS, 2 * HALF - 0.1f));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, (LEGS + BASE_TOP) / 2, 0), new Vector3f(2 * HALF, BASE_TOP - LEGS, 2 * HALF));
        plain(plugin, at, Material.GLASS, new Vector3f(0, (CASE_BOTTOM + 1.86f) / 2, 0), new Vector3f(2 * CASE_HALF, 1.86f - CASE_BOTTOM, 2 * CASE_HALF));
        plain(plugin, at, Material.RED_CONCRETE, new Vector3f(0, 1.98f, 0), new Vector3f(0.8f, 0.16f, 0.8f));
        plain(plugin, at, Material.YELLOW_CONCRETE, new Vector3f(HANDLE_X, HANDLE_Y, FRONT + 0.04f), new Vector3f(0.34f, 0.08f, 0.06f));
        plain(plugin, at, Material.BLACK_CONCRETE, new Vector3f(CHUTE_X, CHUTE_Y + 0.1f, FRONT + 0.003f), new Vector3f(0.32f, 0.2f, 0.006f));
        ThreadLocalRandom r = ThreadLocalRandom.current();
        // The heap itself, for players without the pack: rows of wool capsules on the case's floor.
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                Vector3f c = new Vector3f(-0.27f + i * 0.18f, CASE_BOTTOM + 0.09f + ((i + j) % 2) * 0.1f, -0.27f + j * 0.18f);
                plain(plugin, at, PLAIN[pickLook(r)], c, new Vector3f(0.15f));
            }
        }
        // Loose capsules lying on top of the heap, nearer the middle.
        for (int k = 0; k < CAPSULES; k++) {
            int tier = pickLook(r);
            double a = r.nextDouble(0, Math.PI * 2), d = r.nextDouble(0, 0.22);
            Vector3f c = new Vector3f((float) (Math.cos(a) * d), HEAP + 0.05f - (float) d * 0.25f, (float) (Math.sin(a) * d));
            Quaternionf spin = new Quaternionf().rotationY(r.nextFloat(0, 6.28f)).rotateX(r.nextFloat(-0.6f, 0.6f));
            inside.add(model(plugin, at, "gacha_capsule_" + TIERS.get(tier), c, 1, spin));
            insidePlain.add(plain(plugin, at, PLAIN[tier], new Vector3f(c).add(0, 0.05f, 0), new Vector3f(0.13f)));
            insideAt.add(c);
        }
        clickable(plugin, at(w, 0, 0, 0.2f), 0.95f, 2.2f);
        // The price, on the dark strip across the top of the base: where the player is looking when they come up to it.
        sign = text(plugin, at(w, 0, STRIP_Y - 0.035f, FRONT + 0.006f), 0.22f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.setTransformation(item(new Vector3f(), 0.22f));
        sign.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
        sign.setLineWidth(400);
        showIdle(plugin);
    }

    /** Mostly white and blue in the case, as in the odds. */
    private static int pickLook(ThreadLocalRandom r) {
        double v = r.nextDouble();
        return v < 0.45 ? 0 : v < 0.75 ? 1 : v < 0.9 ? 2 : v < 0.97 ? 3 : 4;
    }

    private void showIdle(LuckyArcadePlugin plugin) {
        if (spawned()) sign.text(MiniText.of(sign(plugin, "sign.gacha.strip", "price", plugin.format(plugin.settings().gacha().price()))));
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        turn(plugin, p);
    }

    /** Only a right-click pays and turns the handle. */
    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {}

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        turn(plugin, p);
    }

    private void turn(LuckyArcadePlugin plugin, Player p) {
        if (busy) return;
        Machine other = plugin.machines().playedBy(p);
        if (other != null && other != this) {
            plugin.lang().send(p, "already-playing");
            return;
        }
        Settings.Gacha s = plugin.settings().gacha();
        if (!plugin.charge(p, s.price())) return;
        busy = true;
        player = p.getUniqueId();
        int tier = pick(s, ThreadLocalRandom.current().nextDouble());
        long tickets = s.tiers().get(tier).tickets();
        pendingTier = tier;
        pendingTickets = tickets;
        World w = sign.getWorld();
        // The handle goes round once in four clicks, the capsules in the case jostling.
        for (int k = 1; k <= 4; k++) {
            int step = k;
            later(plugin, () -> {
                if (!spawned()) return;
                turns++;
                glide(handle, modelAt(new Vector3f(HANDLE_X, HANDLE_Y, FRONT), 1, new Quaternionf().rotationZ((float) (-Math.PI / 2 * turns))), 4);
                w.playSound(at(w, HANDLE_X, HANDLE_Y, FRONT), Sound.BLOCK_TRIPWIRE_CLICK_ON, 1f, 0.6f + step * 0.1f);
                w.playSound(at(w, 0, 1.5f, 0), Sound.BLOCK_DECORATED_POT_INSERT, 0.5f, 1.4f + step * 0.1f);
                jostle(step % 2 == 1);
            }, k * 5L);
        }
        later(plugin, () -> roll(plugin, p, tier, tickets), 24);
    }

    private static int pick(Settings.Gacha s, double v) {
        double all = 0;
        for (Settings.GachaTier t : s.tiers()) all += t.weight();
        double at = v * all;
        for (int k = 0; k < s.tiers().size(); k++) {
            at -= s.tiers().get(k).weight();
            if (at < 0) return k;
        }
        return 0;
    }

    private void jostle(boolean up) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int k = 0; k < inside.size(); k++) {
            Vector3f c = new Vector3f(insideAt.get(k)).add(up ? r.nextFloat(-0.02f, 0.02f) : 0, up ? r.nextFloat(0, 0.05f) : 0, up ? r.nextFloat(-0.02f, 0.02f) : 0);
            ItemDisplay d = inside.get(k);
            if (d.isValid()) glide(d, new org.bukkit.util.Transformation(new Vector3f(c).rotate(turn()), d.getTransformation().getLeftRotation(),
                    new Vector3f(1), new Quaternionf()), 3);
            BlockDisplay b = insidePlain.get(k);
            if (b.isValid()) glide(b, box(new Vector3f(c).add(0, 0.05f, 0), new Vector3f(0.13f), null, 0), 3);
        }
    }

    /** The capsule drops out of the chute, rolls onto the tray, and pops open with the prize. */
    private void roll(LuckyArcadePlugin plugin, Player p, int tier, long tickets) {
        if (!spawned()) {
            give(plugin);
            busy = false;
            return;
        }
        World w = sign.getWorld();
        Location at = base(w);
        Vector3f in = new Vector3f(CHUTE_X, CHUTE_Y + 0.1f, FRONT - 0.1f);
        Vector3f tray = new Vector3f(CHUTE_X, CHUTE_Y + 0.08f, TRAY_Z - 0.08f);
        ItemDisplay cap = model(plugin, at, "gacha_capsule_" + TIERS.get(tier), in, 1, new Quaternionf());
        BlockDisplay capPlain = plain(plugin, at, PLAIN[tier], in, new Vector3f(0.15f));
        w.playSound(at(w, 0, CHUTE_Y, FRONT), Sound.BLOCK_DECORATED_POT_HIT, 1f, 1.2f);
        later(plugin, () -> {
            glide(cap, modelAt(tray, 1, new Quaternionf().rotationX((float) Math.PI)), 6);
            glide(capPlain, box(tray, new Vector3f(0.15f), null, 0), 6);
            w.playSound(at(w, 0, CHUTE_Y, TRAY_Z), Sound.BLOCK_STONE_BUTTON_CLICK_OFF, 0.8f, 1.5f);
        }, 2);
        // Up in front of the player, turning, then open.
        Vector3f show = new Vector3f(0, 1.35f, TRAY_Z + 0.35f);
        later(plugin, () -> {
            glide(cap, modelAt(show, 2.2f, new Quaternionf().rotationY((float) Math.PI)), 10);
            glide(capPlain, box(show, new Vector3f(0.3f), null, 0), 10);
            w.playSound(at(w, 0, 1.35f, TRAY_Z), Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.8f);
        }, 18);
        later(plugin, () -> {
            Location pop = at(w, 0, 1.35f, TRAY_Z + 0.35f);
            glide(cap, modelAt(show, 3.2f, new Quaternionf().rotationY((float) Math.PI * 2)), 3);
            later(plugin, () -> {
                remove(cap);
                remove(capPlain);
            }, 4);
            w.spawnParticle(tier >= 3 ? Particle.TOTEM_OF_UNDYING : Particle.HAPPY_VILLAGER, pop, tier >= 3 ? 40 : 12, 0.25, 0.25, 0.25, 0.3);
            w.playSound(pop, Sound.ENTITY_CHICKEN_EGG, 1f, 1.4f);
            w.playSound(pop, tier >= 3 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : tier >= 1 ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_EXPERIENCE_ORB_PICKUP,
                    tier >= 3 ? 0.6f : 0.8f, 1.2f);
            if (tier >= 3) bigWin(pop);
            TextDisplay word = popText(plugin, pop.clone().add(0, 0.45, 0),
                    sign(plugin, "sign.gacha.got", "tier", plugin.lang().raw(Bukkit.getConsoleSender(), "gacha.tier." + TIERS.get(tier)), "tickets", tickets), 0.6f);
            later(plugin, () -> remove(word), 50);
            give(plugin);
            later(plugin, () -> {
                busy = false;
                player = null;
            }, 10);
        }, 32);
    }

    /** Gives the capsule's prize, once. */
    private void give(LuckyArcadePlugin plugin) {
        if (pendingTier < 0 || player == null) return;
        int tier = pendingTier;
        long tickets = pendingTickets;
        pendingTier = -1;
        var p = Bukkit.getOfflinePlayer(player);
        plugin.book().give(p, tickets);
        plugin.book().score(p, GAME, tickets);
        Player online = p.getPlayer();
        if (online != null) {
            plugin.lang().send(online, "gacha.got", Lang.tag("tier", plugin.lang().get(online, "gacha.tier." + TIERS.get(tier))),
                    Lang.tag("tickets", tickets), Lang.tag("total", plugin.book().tickets(online)));
        }
        Bukkit.getScheduler().runTaskLater(plugin, plugin.book()::save, 20);
    }

    private void remove(Entity e) {
        if (e == null) return;
        parts.remove(e);
        if (!e.isDead()) e.remove();
    }

    @Override
    void finish(LuckyArcadePlugin plugin) {
        give(plugin);
        busy = false;
        player = null;
    }

    @Override
    boolean playing(Player p) {
        return busy && p.getUniqueId().equals(player);
    }

    @Override
    protected void cleared() {
        inside.clear();
        insidePlain.clear();
        insideAt.clear();
        handle = null;
        sign = null;
    }
}
