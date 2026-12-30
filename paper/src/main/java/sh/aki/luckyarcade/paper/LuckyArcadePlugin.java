package sh.aki.luckyarcade.paper;

import java.io.File;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import sh.aki.luckyarcade.paper.bstats.Metrics;

/**
 * The plugin: loads the settings, the prizes and the players' tickets, takes the money for each go, gives the
 * tickets a game earned, and routes menu clicks to their {@link Menu}.
 */
public final class LuckyArcadePlugin extends JavaPlugin implements Listener {
    private Settings settings;
    private Lang lang;
    private Money money;
    private TicketBook book;
    private Prizes prizes;
    private Machines machines;
    private NamespacedKey machineKey;
    private Looks looks;
    private Pack pack;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.read(getConfig(), getLogger()::warning);
        lang = new Lang();
        lang.server(settings.language());
        machineKey = new NamespacedKey(this, "machine");
        book = new TicketBook(new File(getDataFolder(), "players.yml"), getLogger());
        prizes = new Prizes(new File(getDataFolder(), "prizes.yml"), getLogger());
        prizes.load();
        findMoney();

        pack = new Pack(this, getFile());
        try {
            pack.unpackDefaults();
            pack.build();
            pack.startServer(settings.pack());
        } catch (java.io.IOException e) {
            getLogger().log(java.util.logging.Level.WARNING, "Could not prepare the resource pack", e);
        }
        looks = new Looks(this);

        machines = new Machines(this);
        machines.load();

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) Placeholders.register(this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(machines, this);
        getServer().getPluginManager().registerEvents(new Controls(this), this);
        watchKeys();
        getServer().getPluginManager().registerEvents(looks, this);
        getServer().getPluginManager().registerEvents(pack, this);
        ArcadeCommand command = new ArcadeCommand(this);
        var cmd = getCommand("arcade");
        if (cmd != null) {
            cmd.setExecutor(command);
            cmd.setTabCompleter(command);
        }
        new Metrics(this, 36371);
        Bukkit.getScheduler().runTaskTimer(this, book::save, 20 * 60, 20 * 60);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
                menu.close();
                p.closeInventory();
            }
        }
        if (machines != null) {
            machines.shutdown();
            machines.flush();
        }
        if (book != null) book.save();
        if (pack != null) pack.stopServer();
    }

    private void findMoney() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null && Bukkit.getPluginManager().getPlugin("VaultUnlocked") == null) {
            getLogger().warning("Vault (or VaultUnlocked) is not installed, so the machines are closed.");
            return;
        }
        money = Money.find();
        if (money == null) getLogger().warning("No economy plugin is registered with Vault yet; the machines stay closed until one is.");
        else getLogger().info("Using " + money.name() + " for money");
    }

    @EventHandler
    public void onService(ServiceRegisterEvent e) {
        // An economy plugin that loads after us.
        if (money == null && e.getProvider().getService().getName().equals("net.milkbowl.vault.economy.Economy")) findMoney();
    }

    /** Reads config.yml and prizes.yml again. */
    void reload() {
        reloadConfig();
        settings = Settings.read(getConfig(), getLogger()::warning);
        lang.server(settings.language());
        prizes.load();
        try {
            if (pack.build()) pack.sendAll();
            pack.startServer(settings.pack());
        } catch (java.io.IOException e) {
            getLogger().log(java.util.logging.Level.WARNING, "Could not rebuild the resource pack", e);
        }
        machines.respawn();
    }

    /** At the video game cabinet the movement keys steer (the player sits, so they don't walk). */
    private void watchKeys() {
        try {
            Class.forName("org.bukkit.event.player.PlayerInputEvent");
        } catch (ClassNotFoundException e) {
            getServer().getScheduler().runTaskTimer(this, new OldKeys(this), 1, 1);
            return;
        }
        getServer().getPluginManager().registerEvents(new KeyEvents((p, now, was) -> {
            if (machines.playedBy(p) instanceof RetroMachine retro) retro.input(this, p, now, was);
        }), this);
    }

    Looks looks() {
        return looks;
    }

    /** An item that shows the model luckyarcade:{@code name} from the pack. */
    org.bukkit.inventory.ItemStack model(String name) {
        return Pictures.item(name);
    }

    /** Takes the money for a go at {@code game}; says why not when it can't. */
    boolean charge(Player p, long price) {
        if (money == null) {
            lang.send(p, "no-economy");
            return false;
        }
        if (price <= 0) return true;
        if (!money.take(p, price)) {
            lang.send(p, "no-money", Lang.tag("price", money.format(price)), Lang.tag("balance", money.format(money.balance(p))));
            return false;
        }
        return true;
    }

    /** Gives back the money for a go that never started (the machine went away first). */
    void refund(OfflinePlayer p, long price) {
        if (money != null && price > 0 && !money.give(p, price)) getLogger().severe("Could not give " + p.getName() + " back " + price);
    }

    String format(long amount) {
        return money == null ? String.valueOf(amount) : money.format(amount);
    }

    /**
     * A game is over: gives its tickets, keeps the score, and says so in chat and in the action bar. {@code p} may have
     * left: the tickets still count.
     */
    void finish(OfflinePlayer p, String game, long score, long tickets) {
        book.give(p, tickets);
        boolean best = book.score(p, game, score);
        Player online = p.getPlayer();
        if (online != null) {
            var tags = new net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[] {Lang.tag("score", score),
                    Lang.tag("tickets", tickets), Lang.tag("total", book.tickets(p)), Lang.tag("game", lang.raw(online, "game." + game))};
            lang.send(online, best ? "result.best" : "result", tags);
            online.sendActionBar(lang.get(online, "result.bar", tags));
        }
        Bukkit.getScheduler().runTaskLater(this, book::save, 20);
    }

    /** Puts an item in the player's inventory; what doesn't fit drops at their feet. */
    static void give(Player p, ItemStack item) {
        for (ItemStack left : p.getInventory().addItem(item.clone()).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }

    Settings settings() {
        return settings;
    }

    Lang lang() {
        return lang;
    }

    Money money() {
        return money;
    }

    TicketBook book() {
        return book;
    }

    Prizes prizes() {
        return prizes;
    }

    Machines machines() {
        return machines;
    }

    NamespacedKey machineKey() {
        return machineKey;
    }

    void tag(Entity e, UUID machine) {
        e.getPersistentDataContainer().set(machineKey, PersistentDataType.STRING, machine.toString());
    }

    String machineId(Entity e) {
        return e.getPersistentDataContainer().get(machineKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        e.setCancelled(true);
        // A double click comes as two clicks, a plain one and then this: counted once, or a prize would be bought twice.
        if (e.getClick() == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK) return;
        if (e.getClickedInventory() == e.getView().getTopInventory()) menu.click(e.getSlot(), e.getClick());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder(false) instanceof Menu menu) menu.close();
    }

    boolean deliverPrizes(Player p, boolean joined) {
        return book.deliver(p, new NamespacedKey(this, "counter_receipt"), joined);
    }

    /** Prizes won while they were away. */
    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!deliverPrizes(p, true)) lang.send(p, "prize.waiting");
        var held = book.takeHeld(p);
        if (held.isEmpty()) return;
        for (ItemStack item : held) {
            give(p, item);
            lang.send(p, "crane.won", Lang.tag("prize", CraneMachine.name(item)));
        }
        Bukkit.getScheduler().runTaskLater(this, book::save, 20);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (e.getPlayer().getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) menu.close();
    }
}
