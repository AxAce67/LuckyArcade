package sh.aki.luckyarcade.paper;

import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import sh.aki.luckyarcade.core.Grip;
import sh.aki.luckyarcade.core.Scores;

/** /arcade and its sub-commands: the menu, tickets, prizes, high scores, odds, and the admins' tools. */
final class ArcadeCommand implements TabExecutor {
    static final List<String> GAMES = List.of(CraneMachine.GAME, GachaMachine.GAME, MoleMachine.GAME, ShootingGallery.GAME, BasketMachine.GAME, StackerMachine.GAME, PunchMachine.GAME, HammerMachine.GAME, PusherMachine.GAME, HockeyMachine.GAME, "snake", "merge", "bricks", "blocks", "dodge");
    private final LuckyArcadePlugin plugin;

    ArcadeCommand(LuckyArcadePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            return execute(sender, args);
        } catch (java.io.UncheckedIOException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Cannot update stored data", e);
            plugin.lang().send(sender, "storage.failed");
            return true;
        }
    }

    private boolean execute(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        String sub = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        if (!sender.hasPermission("luckyarcade.play") && !sender.hasPermission("luckyarcade.admin")) {
            lang.send(sender, "no-permission");
            return true;
        }
        switch (sub) {
            case "menu" -> {
                if (sender instanceof Player p) new ArcadeMenu(plugin, p).open();
                else lang.send(sender, "usage");
            }
            case "help" -> usage(sender);
            case "tickets" -> tickets(sender, args);
            case "prizes" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                } else if (plugin.settings().prizesAnywhere() || p.hasPermission("luckyarcade.admin")) {
                    new PrizeMenu(plugin, p).open();
                } else {
                    lang.send(p, "prizes.at-counter");
                }
            }
            case "top" -> top(sender, args);
            case "odds" -> odds(sender);
            case "place" -> place(sender, args);
            case "remove" -> remove(sender);
            case "prize" -> prize(sender, args);
            case "reload" -> {
                if (!admin(sender)) return true;
                plugin.reload();
                lang.send(sender, "reloaded");
            }
            default -> usage(sender);
        }
        return true;
    }

    /** The commands: everyone's, and an admin's too for an admin. */
    private void usage(CommandSender sender) {
        plugin.lang().send(sender, "usage");
        if (sender.hasPermission("luckyarcade.admin")) plugin.lang().send(sender, "usage.admin");
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("luckyarcade.admin")) return true;
        plugin.lang().send(sender, "no-permission");
        return false;
    }

    private void tickets(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        if (args.length < 2) {
            if (sender instanceof Player p) lang.send(p, "tickets", Lang.tag("tickets", plugin.book().tickets(p)));
            else lang.send(sender, "usage");
            return;
        }
        if (!admin(sender)) return;
        if (args.length < 4) {
            lang.send(sender, "usage");
            return;
        }
        String op = args[1].toLowerCase(Locale.ROOT);
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (target == null) {
            lang.send(sender, "unknown-player", Lang.tag("name", args[2]));
            return;
        }
        long n;
        try {
            n = Long.parseLong(args[3]);
        } catch (NumberFormatException e) {
            lang.send(sender, "usage");
            return;
        }
        if (n < 0) {
            lang.send(sender, "usage");
            return;
        }
        switch (op) {
            case "give" -> plugin.book().give(target, n);
            case "take" -> {
                if (!plugin.book().take(target, n)) plugin.book().set(target, 0);
            }
            case "set" -> plugin.book().set(target, n);
            default -> {
                lang.send(sender, "usage");
                return;
            }
        }
        plugin.book().save();
        lang.send(sender, "tickets.changed", Lang.tag("name", String.valueOf(target.getName())), Lang.tag("tickets", plugin.book().tickets(target)));
    }

    private void top(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        List<String> games = GAMES;
        int n = 3;
        if (args.length >= 2) {
            String g = args[1].toLowerCase(Locale.ROOT);
            if (!GAMES.contains(g)) {
                lang.send(sender, "usage");
                return;
            }
            games = List.of(g);
            n = 10;
        }
        for (String g : games) {
            lang.send(sender, "top.header", Lang.tag("game", lang.raw(sender, "game." + g)));
            List<Scores.Best> top = plugin.book().top(g, true, n);
            if (top.isEmpty()) lang.send(sender, "top.empty");
            for (int i = 0; i < top.size(); i++) {
                lang.send(sender, "top.line", Lang.tag("rank", i + 1), Lang.tag("name", top.get(i).name()), Lang.tag("score", top.get(i).score()));
            }
            if (sender instanceof Player p && plugin.book().best(p, g) > 0) {
                lang.send(sender, "top.mine.line", Lang.tag("score", plugin.book().best(p, g)));
            }
        }
    }

    private void odds(CommandSender sender) {
        Lang lang = plugin.lang();
        Settings s = plugin.settings();
        lang.send(sender, "odds.header");
        lang.send(sender, "odds.mole.line", Lang.tag("price", plugin.format(s.mole().price())), Lang.tag("seconds", s.mole().seconds()),
                Lang.tag("per", trim(s.mole().ticketsPerPoint())));
        lang.send(sender, "odds.shooting.line", Lang.tag("price", plugin.format(s.shooting().price())), Lang.tag("shots", s.shooting().shots()),
                Lang.tag("seconds", s.shooting().seconds()), Lang.tag("per", trim(s.shooting().ticketsPerPoint())));
        lang.send(sender, "odds.basket.line", Lang.tag("price", plugin.format(s.basket().price())), Lang.tag("seconds", s.basket().seconds()),
                Lang.tag("per", trim(s.basket().ticketsPerPoint())));
        lang.send(sender, "odds.stacker.line", Lang.tag("price", plugin.format(s.stacker().price())),
                Lang.tag("per", trim(s.stacker().ticketsPerRow())), Lang.tag("minor-row", s.stacker().minorRow()),
                Lang.tag("minor", s.stacker().minorTickets()), Lang.tag("major", s.stacker().majorTickets()));
        lang.send(sender, "odds.punch.line", Lang.tag("price", plugin.format(s.punch().price())), Lang.tag("per", trim(s.punch().ticketsPerPoint())));
        lang.send(sender, "odds.hammer.line", Lang.tag("price", plugin.format(s.hammer().price())), Lang.tag("per", trim(s.hammer().ticketsPerPoint())),
                Lang.tag("bell", s.hammer().bellTickets()));
        lang.send(sender, "odds.pusher.line", Lang.tag("price", plugin.format(s.pusher().price())), Lang.tag("medals", s.pusher().medals()),
                Lang.tag("per", trim(s.pusher().ticketsPerMedal())), Lang.tag("shower", s.pusher().shower()), Lang.tag("jackpot", s.pusher().jackpot()));
        lang.send(sender, "odds.hockey.line", Lang.tag("price", plugin.format(s.hockey().price())), Lang.tag("goals", s.hockey().goals()),
                Lang.tag("per", trim(s.hockey().ticketsPerGoal())), Lang.tag("win", s.hockey().winTickets()));
        double all = s.gacha().tiers().stream().mapToDouble(Settings.GachaTier::weight).sum();
        StringBuilder tiers = new StringBuilder();
        double average = 0;
        for (int k = 0; k < GachaMachine.TIERS.size(); k++) {
            Settings.GachaTier t = s.gacha().tiers().get(k);
            if (t.weight() <= 0) continue;
            average += t.weight() / all * t.tickets();
            if (!tiers.isEmpty()) tiers.append(lang.raw(sender, "odds.gacha.sep"));
            tiers.append(lang.raw(sender, "odds.gacha.tier").replace("<tier>", lang.raw(sender, "gacha.tier." + GachaMachine.TIERS.get(k)))
                    .replace("<chance>", percent(t.weight() / all)).replace("<tickets>", String.valueOf(t.tickets())));
        }
        lang.send(sender, "odds.gacha.line", Lang.tag("price", plugin.format(s.gacha().price())),
                Lang.tag("tiers", MiniText.of(tiers.toString())), Lang.tag("average", Math.round(average)));
        for (String g : RetroMachine.GAMES) {
            lang.send(sender, "odds." + g + ".line", Lang.tag("price", plugin.format(s.video(g).price())), Lang.tag("per", trim(s.video(g).ticketsPerPoint())));
        }
        lang.send(sender, "odds.crane.line", Lang.tag("price", plugin.format(s.crane().price())),
                Lang.tag("perfect", percent(Grip.perfect(s.crane().strength(), s.crane().dropChance()))),
                Lang.tag("near", percent(Grip.near(s.crane().strength(), s.crane().dropChance()))));
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static String percent(double v) {
        return String.format(Locale.ROOT, "%.0f%%", v * 100);
    }

    private void place(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        if (!admin(sender)) return;
        if (!(sender instanceof Player p)) {
            lang.send(sender, "players-only");
            return;
        }
        String kind = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (!Machines.KINDS.contains(kind)) {
            lang.send(p, "place.usage");
            return;
        }
        Block target = p.getTargetBlockExact(6);
        if (target == null || !target.getRelative(0, 1, 0).isPassable()) {
            lang.send(p, "no-place");
            return;
        }
        // Face the player, snapped to the nearest side.
        int facing = Math.floorMod(Math.round((p.getLocation().getYaw() + 180) / 90f) * 90, 360);
        if (plugin.machines().place(kind, p.getWorld(), target.getX(), target.getY() + 1, target.getZ(), facing) == null) {
            lang.send(p, "place.overlap");
        } else {
            lang.send(p, "placed", Lang.tag("machine", lang.raw(p, "game." + kind)));
        }
    }

    private void remove(CommandSender sender) {
        Lang lang = plugin.lang();
        if (!admin(sender)) return;
        if (!(sender instanceof Player p)) {
            lang.send(sender, "players-only");
            return;
        }
        var hit = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(), 6, 0.25,
                e -> plugin.machines().byPart(e) != null);
        Machine m = hit == null || hit.getHitEntity() == null ? null : plugin.machines().byPart(hit.getHitEntity());
        if (m == null || !plugin.machines().remove(m)) lang.send(p, "no-machine");
        else lang.send(p, "removed");
    }

    private void prize(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        if (!admin(sender)) return;
        String op = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "list";
        switch (op) {
            case "add", "crane" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                    return;
                }
                ItemStack held = p.getInventory().getItemInMainHand();
                if (held.getType().isAir()) {
                    lang.send(p, "prize.hold");
                    return;
                }
                long n;
                try {
                    n = args.length >= 3 ? Long.parseLong(args[2]) : -1;
                } catch (NumberFormatException e) {
                    n = -1;
                }
                if (op.equals("add")) {
                    if (n <= 0) {
                        lang.send(p, "prize.usage");
                        return;
                    }
                    plugin.prizes().addCounter(held, n);
                    lang.send(p, "prize.added", Lang.tag("prize", CraneMachine.name(held)), Lang.tag("tickets", n));
                } else {
                    if (n <= 0 || n > 1000) {
                        lang.send(p, "prize.usage");
                        return;
                    }
                    plugin.prizes().addCrane(held, (int) n);
                    lang.send(p, "prize.added-crane", Lang.tag("prize", CraneMachine.name(held)), Lang.tag("weight", n));
                }
                plugin.machines().respawnPrizes();
            }
            case "list" -> {
                lang.send(sender, "prize.list.header");
                int i = 1;
                for (Prizes.CounterPrize p : plugin.prizes().counter()) {
                    lang.send(sender, "prize.list.line", Lang.tag("n", i++), Lang.tag("prize", CraneMachine.name(p.item())),
                            Lang.tag("what", lang.get(sender, "prize.list.counter", Lang.tag("tickets", p.tickets()))));
                }
                for (Prizes.CranePrize p : plugin.prizes().crane()) {
                    var name = p.item() != null ? CraneMachine.name(p.item()) : lang.get(sender, "prize.list.bundle", Lang.tag("tickets", p.tickets()));
                    lang.send(sender, "prize.list.line", Lang.tag("n", i++), Lang.tag("prize", name),
                            Lang.tag("what", lang.get(sender, "prize.list.crane", Lang.tag("weight", p.weight()))));
                }
            }
            case "remove" -> {
                int n;
                try {
                    n = Integer.parseInt(args.length >= 3 ? args[2] : "");
                } catch (NumberFormatException e) {
                    lang.send(sender, "prize.usage");
                    return;
                }
                if (plugin.prizes().remove(n - 1)) {
                    lang.send(sender, "prize.removed", Lang.tag("n", n));
                    plugin.machines().respawnPrizes();
                } else {
                    lang.send(sender, "prize.usage");
                }
            }
            default -> lang.send(sender, "prize.usage");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean admin = sender.hasPermission("luckyarcade.admin");
        if (args.length == 1) {
            List<String> subs = admin
                    ? List.of("menu", "help", "tickets", "prizes", "top", "odds", "place", "remove", "prize", "reload")
                    : List.of("menu", "help", "tickets", "prizes", "top", "odds");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && sub.equals("top")) return GAMES.stream().filter(g -> g.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        if (!admin) return List.of();
        if (args.length == 2 && sub.equals("place")) return Machines.KINDS;
        if (args.length == 2 && sub.equals("prize")) return List.of("add", "crane", "list", "remove");
        if (args.length == 2 && sub.equals("tickets")) return List.of("give", "take", "set");
        if (args.length == 3 && sub.equals("tickets")) return null;
        return List.of();
    }
}
