package sh.aki.luckyarcade.paper;

import org.bukkit.Input;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInputEvent;
import sh.aki.luckyarcade.core.screen.Keys;

/** The keys players hold, as the server tells them from Minecraft 1.21.3 on. Before that OldKeys reads them. */
final class KeyEvents implements Listener {
    /** Told each time a player's keys change. */
    interface To {
        void keys(Player p, Keys now, Keys was);
    }

    private final To to;

    KeyEvents(To to) {
        this.to = to;
    }

    @EventHandler
    public void onInput(PlayerInputEvent e) {
        to.keys(e.getPlayer(), keys(e.getInput()), keys(e.getPlayer().getCurrentInput()));
    }

    private static Keys keys(Input in) {
        return new Keys(in.isForward(), in.isBackward(), in.isLeft(), in.isRight(), in.isJump(), in.isSneak());
    }
}
