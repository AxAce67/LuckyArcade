package sh.aki.luckyarcade.paper;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import sh.aki.luckyarcade.core.Scores;

/**
 * Each player's tickets and high scores, kept in players.yml: tickets, and for each game the best score ever and
 * this week's best. Saved a little after each change. Its methods are synchronized: PlaceholderAPI may ask for
 * tickets and scores from another thread (a scoreboard's).
 */
final class TicketBook {
    private final File file;
    private final Logger log;
    private final Map<UUID, Account> accounts = new HashMap<>();
    private boolean dirty;

    static final class Account {
        String name;
        long tickets;
        long earned;
        final Map<String, Long> best = new HashMap<>();
        final Map<String, Long> weekBest = new HashMap<>();
        final Map<String, Long> plays = new HashMap<>();
        String week = "";
        /** Prizes won while away (the crane finishing a go after they left), given when they are next on. */
        final List<org.bukkit.inventory.ItemStack> held = new ArrayList<>();
    }

    TicketBook(File file, Logger log) {
        this.file = file;
        this.log = log;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) return;
        for (String key : players.getKeys(false)) {
            try {
                ConfigurationSection s = players.getConfigurationSection(key);
                if (s == null) continue;
                Account a = new Account();
                a.name = s.getString("name", "?");
                a.tickets = s.getLong("tickets");
                a.earned = s.getLong("earned");
                a.week = s.getString("week", "");
                read(s.getConfigurationSection("best"), a.best);
                read(s.getConfigurationSection("week-best"), a.weekBest);
                read(s.getConfigurationSection("plays"), a.plays);
                for (Object o : s.getList("held", List.of())) {
                    if (o instanceof org.bukkit.inventory.ItemStack item) a.held.add(item);
                }
                accounts.put(UUID.fromString(key), a);
            } catch (IllegalArgumentException e) {
                log.warning("Skipping a bad player in players.yml: " + key);
            }
        }
    }

    private static void read(ConfigurationSection s, Map<String, Long> into) {
        if (s != null) for (String k : s.getKeys(false)) into.put(k, s.getLong(k));
    }

    private Account account(OfflinePlayer p) {
        Account a = accounts.computeIfAbsent(p.getUniqueId(), id -> new Account());
        if (p.getName() != null) a.name = p.getName();
        if (a.name == null) a.name = "?";
        String week = Scores.week(LocalDate.now());
        if (!week.equals(a.week)) {
            a.week = week;
            a.weekBest.clear();
        }
        return a;
    }

    synchronized long tickets(OfflinePlayer p) {
        Account a = accounts.get(p.getUniqueId());
        return a == null ? 0 : a.tickets;
    }

    synchronized void give(OfflinePlayer p, long n) {
        if (n <= 0) return;
        Account a = account(p);
        a.tickets = Math.addExact(a.tickets, n);
        a.earned = Math.addExact(a.earned, n);
        dirty = true;
    }

    /** Takes {@code n} tickets if the player has them. */
    synchronized boolean take(OfflinePlayer p, long n) {
        Account a = account(p);
        if (n < 0 || a.tickets < n) return false;
        a.tickets -= n;
        dirty = true;
        return true;
    }

    /** Keeps a prize for a player who is not on. */
    synchronized void hold(OfflinePlayer p, org.bukkit.inventory.ItemStack item) {
        account(p).held.add(item.clone());
        dirty = true;
    }

    /** The prizes kept for a player, taken out of the book. */
    synchronized List<org.bukkit.inventory.ItemStack> takeHeld(OfflinePlayer p) {
        Account a = accounts.get(p.getUniqueId());
        if (a == null || a.held.isEmpty()) return List.of();
        List<org.bukkit.inventory.ItemStack> out = new ArrayList<>(a.held);
        a.held.clear();
        dirty = true;
        return out;
    }

    synchronized void set(OfflinePlayer p, long n) {
        account(p).tickets = Math.max(0, n);
        dirty = true;
    }

    /** A finished game: counts it and keeps the score if it is a best. Returns whether it beat the player's best ever. */
    synchronized boolean score(OfflinePlayer p, String game, long score) {
        Account a = account(p);
        a.plays.merge(game, 1L, Long::sum);
        a.weekBest.merge(game, score, Math::max);
        long before = a.best.getOrDefault(game, 0L);
        dirty = true;
        if (score > before) {
            a.best.put(game, score);
            return before > 0;
        }
        return false;
    }

    synchronized long best(OfflinePlayer p, String game) {
        Account a = accounts.get(p.getUniqueId());
        return a == null ? 0 : a.best.getOrDefault(game, 0L);
    }

    synchronized long plays(OfflinePlayer p, String game) {
        Account a = accounts.get(p.getUniqueId());
        return a == null ? 0 : a.plays.getOrDefault(game, 0L);
    }

    /** The top {@code n} at a game, this week or ever. */
    synchronized List<Scores.Best> top(String game, boolean week, int n) {
        String now = Scores.week(LocalDate.now());
        List<Scores.Best> all = new ArrayList<>();
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            Account a = e.getValue();
            if (week && !now.equals(a.week)) continue;
            long s = (week ? a.weekBest : a.best).getOrDefault(game, 0L);
            all.add(new Scores.Best(e.getKey(), a.name, s));
        }
        return Scores.top(all, n);
    }

    synchronized void save() {
        if (!dirty) return;
        dirty = false;
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Account> e : accounts.entrySet()) {
            Account a = e.getValue();
            String k = "players." + e.getKey();
            yaml.set(k + ".name", a.name);
            yaml.set(k + ".tickets", a.tickets);
            yaml.set(k + ".earned", a.earned);
            yaml.set(k + ".week", a.week);
            a.best.forEach((g, v) -> yaml.set(k + ".best." + g, v));
            a.weekBest.forEach((g, v) -> yaml.set(k + ".week-best." + g, v));
            a.plays.forEach((g, v) -> yaml.set(k + ".plays." + g, v));
            if (!a.held.isEmpty()) yaml.set(k + ".held", new ArrayList<>(a.held));
        }
        try {
            File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
            yaml.save(tmp);
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            dirty = true;
            log.log(Level.WARNING, "Could not save players.yml", e);
        }
    }
}
