package sh.aki.luckyarcade.paper;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * How a player in a game steers it: a swing of the arm fires at the shooting gallery. Clicks on blocks while shooting are only shots, so nothing is broken by accident.
 */
final class Controls implements Listener {
    private final LuckyArcadePlugin plugin;

    Controls(LuckyArcadePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        if (plugin.machines().playedBy(e.getPlayer()) instanceof ShootingGallery gallery) gallery.shoot(plugin, e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL) return;
        if (plugin.machines().playedBy(e.getPlayer()) instanceof ShootingGallery) e.setCancelled(true);
    }
}
