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
 * How a player in a game steers it: a swing of the arm fires at the shooting gallery, whacks a mole, or throws a ball. Clicks on blocks while shooting are only shots, so nothing is broken by accident.
 */
final class Controls implements Listener {
    private final LuckyArcadePlugin plugin;

    Controls(LuckyArcadePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Machine m = plugin.machines().playedBy(e.getPlayer());
        if (m instanceof ShootingGallery gallery) gallery.shoot(plugin, e.getPlayer());
        else if (m instanceof MoleMachine mole) mole.swing(plugin, e.getPlayer());
        else if (m instanceof BasketMachine basket) basket.throwBall(plugin, e.getPlayer());
    }

    /** At the video game cabinet the movement keys steer (the player sits, so they don't walk). */
    @EventHandler
    public void onInput(org.bukkit.event.player.PlayerInputEvent e) {
        if (plugin.machines().playedBy(e.getPlayer()) instanceof RetroMachine retro) {
            retro.input(plugin, e.getPlayer(), e.getInput(), e.getPlayer().getCurrentInput());
        }
    }

    /** Getting off the cabinet's stool ends the game there. */
    @EventHandler
    public void onDismount(org.bukkit.event.entity.EntityDismountEvent e) {
        if (!(e.getEntity() instanceof Player p) || !(plugin.machines().playedBy(p) instanceof RetroMachine retro)) return;
        if (!retro.standUp(plugin, p)) {
            e.setCancelled(true);
            return;
        }
        retro.stoodUp(plugin, p);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL) return;
        Machine m = plugin.machines().playedBy(e.getPlayer());
        if (m instanceof ShootingGallery || m instanceof MoleMachine || m instanceof BasketMachine || m instanceof RetroMachine) e.setCancelled(true);
    }
}
