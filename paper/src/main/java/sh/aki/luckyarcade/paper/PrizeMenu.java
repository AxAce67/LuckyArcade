package sh.aki.luckyarcade.paper;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** The prizes and what they cost in tickets; click one to trade. Prizes the player can't afford yet are dimmed. */
final class PrizeMenu implements Menu {
    private static final int PAGE = 45, TICKETS = 49, BACK = 45, NEXT = 53;
    private final LuckyArcadePlugin plugin;
    private final Player player;
    private final Inventory inv;
    private int page;
    /** The prizes as last drawn: a click buys what the player saw, not what is in that place now. */
    private List<Prizes.CounterPrize> shown = List.of();

    PrizeMenu(LuckyArcadePlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inv = Bukkit.createInventory(this, 54, plugin.lang().get(player, "menu.prizes.title"));
    }

    void open() {
        draw();
        player.openInventory(inv);
    }

    private void draw() {
        inv.clear();
        var prizes = plugin.prizes().counter();
        shown = prizes;
        long have = plugin.book().tickets(player);
        int pages = Math.max(1, (prizes.size() + PAGE - 1) / PAGE);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < PAGE; i++) {
            int at = page * PAGE + i;
            if (at >= prizes.size()) break;
            Prizes.CounterPrize p = prizes.get(at);
            ItemStack show = p.item().clone();
            ItemMeta meta = show.getItemMeta();
            List<Component> lore = new ArrayList<>();
            if (meta.hasLore() && meta.lore() != null) lore.addAll(meta.lore());
            lore.add(plugin.lang().get(player, have >= p.tickets() ? "menu.prizes.cost" : "menu.prizes.short",
                    Lang.tag("tickets", p.tickets()), Lang.tag("need", Math.max(0, p.tickets() - have))));
            meta.lore(lore);
            show.setItemMeta(meta);
            inv.setItem(i, show);
        }
        inv.setItem(TICKETS, button(Material.PAPER, plugin.lang().get(player, "menu.tickets", Lang.tag("tickets", have))));
        if (page > 0) inv.setItem(BACK, button(Material.ARROW, plugin.lang().get(player, "menu.back")));
        if (page < pages - 1) inv.setItem(NEXT, button(Material.ARROW, plugin.lang().get(player, "menu.next")));
        if (prizes.isEmpty()) inv.setItem(22, button(Material.BARRIER, plugin.lang().get(player, "menu.prizes.none")));
    }

    static ItemStack button(Material m, Component name) {
        ItemStack s = new ItemStack(m);
        ItemMeta meta = s.getItemMeta();
        meta.displayName(name);
        s.setItemMeta(meta);
        return s;
    }

    @Override
    public void click(int slot) {
        if (slot == BACK && page > 0) {
            page--;
            draw();
            return;
        }
        if (slot == NEXT) {
            page++;
            draw();
            return;
        }
        if (slot >= PAGE) return;
        int at = page * PAGE + slot;
        if (at >= shown.size()) return;
        Prizes.CounterPrize p = shown.get(at);
        // Changed since it was drawn (an admin edited the prizes): show the prizes as they are now instead.
        if (!plugin.prizes().counter().contains(p)) {
            plugin.lang().send(player, "prize.changed");
            draw();
            return;
        }
        if (plugin.book().tickets(player) < p.tickets()) {
            plugin.lang().send(player, "prize.short", Lang.tag("need", p.tickets() - plugin.book().tickets(player)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
            return;
        }
        if (!plugin.deliverPrizes(player, false) || player.getInventory().firstEmpty() < 0) {
            plugin.lang().send(player, "prize.space");
            return;
        }
        if (!plugin.book().reserve(player.getUniqueId(), p.tickets(), p.item().clone())) {
            plugin.lang().send(player, "prize.failed");
            return;
        }
        if (!plugin.deliverPrizes(player, false)) {
            plugin.lang().send(player, "prize.waiting");
            return;
        }
        plugin.lang().send(player, "prize.got", Lang.tag("prize", CraneMachine.name(p.item())), Lang.tag("tickets", p.tickets()),
                Lang.tag("total", plugin.book().tickets(player)));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
        draw();
    }

    @Override
    public void close() {}

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
