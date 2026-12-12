package sh.aki.luckyarcade.paper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

/** /arcade: tickets, the prizes, high scores and how to play, a click away. */
final class ArcadeMenu implements Menu {
    private static final int TICKETS = 10, PRIZES = 12, TOP = 14, ODDS = 16;
    private final LuckyArcadePlugin plugin;
    private final Player player;
    private final Inventory inv;

    ArcadeMenu(LuckyArcadePlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inv = Bukkit.createInventory(this, 27, plugin.lang().get(player, "menu.hub.title"));
    }

    void open() {
        Lang lang = plugin.lang();
        inv.setItem(TICKETS, PrizeMenu.button(Material.PAPER, lang.get(player, "menu.tickets", Lang.tag("tickets", plugin.book().tickets(player)))));
        inv.setItem(PRIZES, PrizeMenu.button(plugin.settings().prizesAnywhere() ? Material.CHEST : Material.ENDER_CHEST,
                lang.get(player, plugin.settings().prizesAnywhere() ? "menu.hub.prizes" : "menu.hub.prizes-counter")));
        inv.setItem(TOP, PrizeMenu.button(Material.GOLDEN_HELMET, lang.get(player, "menu.hub.top")));
        inv.setItem(ODDS, PrizeMenu.button(Material.BOOK, lang.get(player, "menu.hub.odds")));
        player.openInventory(inv);
    }

    @Override
    public void click(int slot) {
        String command = switch (slot) {
            case PRIZES -> "arcade prizes";
            case TOP -> "arcade top";
            case ODDS -> "arcade odds";
            default -> null;
        };
        if (command == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
            player.performCommand(command);
        });
    }

    @Override
    public void close() {}

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
