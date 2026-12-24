package sh.aki.luckyarcade.paper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import sh.aki.luckyarcade.core.screen.Keys;

/**
 * The keys of players at the video game cabinet before Minecraft 1.21.3, which has no event for them: a seated player's
 * game sends the keys every tick, and the server keeps them as the way the player wants to move.
 */
final class OldKeys implements Runnable {
    /** Ticks sneak has to be up before it counts as let go: the server clears it each time it tries to get the player off. */
    private static final int SNEAK_UP = 3;

    private static final class Held {
        Keys keys;
        int sneakSeen = -SNEAK_UP;
    }

    private final LuckyArcadePlugin plugin;
    private final Map<UUID, Held> seated = new HashMap<>();

    OldKeys(LuckyArcadePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        seated.keySet().removeIf(id -> {
            Player p = Bukkit.getPlayer(id);
            return p == null || !(plugin.machines().playedBy(p) instanceof RetroMachine);
        });
        int now = Bukkit.getCurrentTick();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isInsideVehicle() || !(plugin.machines().playedBy(p) instanceof RetroMachine retro)) continue;
            Held h = seated.computeIfAbsent(p.getUniqueId(), id -> new Held());
            if (p.isSneaking()) h.sneakSeen = now;
            float ahead = p.getForwardsMovement(), left = p.getSidewaysMovement();
            Keys keys = new Keys(ahead > 0.01f, ahead < -0.01f, left > 0.01f, left < -0.01f, p.isJumping(), now - h.sneakSeen < SNEAK_UP);
            Keys was = h.keys;
            h.keys = keys;
            // Keys already down when they sat don't count as pressed.
            if (was != null && !was.equals(keys)) retro.input(plugin, p, keys, was);
        }
    }
}
