package sh.aki.luckyarcade.paper;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** config.yml, read once; a reload makes a new one. Values out of range are pulled back in. */
record Settings(PackSettings pack, String language, boolean prizesAnywhere, Crane crane, Mole mole, Shooting shooting, Basket basket, Map<String, Video> video,
        Stacker stacker, Simple punch, Hammer hammer, Gacha gacha, Pusher pusher,
        Hockey hockey) {
    record PackSettings(boolean enabled, boolean required, int port, String bind, String url) {}

    record Crane(long price, int seconds, double strength, double dropChance) {}

    record Mole(long price, int seconds, double ticketsPerPoint) {}

    record Shooting(long price, int seconds, int shots, double ticketsPerPoint) {}

    record Basket(long price, int seconds, double ticketsPerPoint) {}

    /**
     * The stacking game: tickets for each row stacked, a prize at the minor-prize row (if taken there) and one for the
     * top.
     */
    record Stacker(long price, double ticketsPerRow, int minorRow, long minorTickets, long majorTickets) {}

    /** A machine with just a price and tickets for each point. */
    record Simple(long price, double ticketsPerPoint) {}

    /** The hammer game: tickets for each point, and more for each ring of the bell. */
    record Hammer(long price, double ticketsPerPoint, long bellTickets) {}

    /** One colour of capsule: how often it comes out (against the others' weights) and its tickets. */
    record GachaTier(double weight, long tickets) {}

    /** The capsule machine: its tiers in order, white, blue, purple, gold, rainbow. */
    record Gacha(long price, java.util.List<GachaTier> tiers) {}

    /** The medal pusher: medals for the price, tickets for each medal won, medals rained by three of a kind and by three sevens. */
    record Pusher(long price, int medals, double ticketsPerMedal, int shower, int jackpot) {}

    /** Air hockey: first to so many goals; tickets for each goal scored and for the win. */
    record Hockey(long price, int goals, double ticketsPerGoal, long winTickets) {}

    /** A game on the video game cabinet. */
    record Video(long price, double ticketsPerPoint) {}

    /** The cabinet's games, and how many tickets a point is worth at first in each (their scores run very differently). */
    static final Map<String, Double> VIDEO_GAMES = Map.of("snake", 1.0, "merge", 0.01, "bricks", 0.25, "blocks", 0.01, "dodge", 0.5);

    Video video(String game) {
        return video.getOrDefault(game, new Video(100, 1));
    }

    static Settings read(FileConfiguration c) {
        return read(c, w -> {});
    }

    /** Reads the settings; {@code warn} hears about values that could not be used. */
    static Settings read(FileConfiguration c, java.util.function.Consumer<String> warn) {
        int port = c.getInt("pack.port", 8175);
        if (port < 1 || port > 65535) {
            warn.accept("pack.port must be 1 to 65535, not " + c.get("pack.port") + "; using 8175");
            port = 8175;
        }
        PackSettings pack = new PackSettings(
                c.getBoolean("pack.enabled", true),
                c.getBoolean("pack.required", false),
                port,
                c.getString("pack.bind", "0.0.0.0"),
                c.getString("pack.url", "").trim());
        String language = c.getString("language", "auto");
        if (!language.equals("en") && !language.equals("ja")) language = "auto";
        ConfigurationSection g = section(c, "games.crane");
        Crane crane = new Crane(price(g, 500), seconds(g, 20), unit(g, "strength", 0.6), unit(g, "drop-chance", 0.25));
        g = section(c, "games.mole");
        Mole mole = new Mole(price(g, 100), seconds(g, 30), perPoint(g));
        g = section(c, "games.shooting");
        Shooting shooting = new Shooting(price(g, 100), seconds(g, 30), Math.max(1, Math.min(99, g.getInt("shots", 15))), perPoint(g));
        g = section(c, "games.basket");
        Basket basket = new Basket(price(g, 100), seconds(g, 40), perPoint(g));
        Map<String, Video> video = new LinkedHashMap<>();
        for (var e : VIDEO_GAMES.entrySet()) {
            g = section(c, "games." + e.getKey());
            video.put(e.getKey(), new Video(price(g, 100), Math.max(0, g.getDouble("tickets-per-point", e.getValue()))));
        }
        g = section(c, "games.stacker");
        Stacker stacker = new Stacker(price(g, 100), Math.max(0, g.getDouble("tickets-per-row", 1)),
                Math.max(0, Math.min(sh.aki.luckyarcade.core.Stacker.ROWS - 1, g.getInt("minor-row", 11))),
                Math.max(0, g.getLong("minor-tickets", 30)), Math.max(0, g.getLong("major-tickets", 200)));
        g = section(c, "games.punch");
        Simple punch = new Simple(price(g, 100), Math.max(0, g.getDouble("tickets-per-point", 0.02)));
        return new Settings(pack, language, c.getBoolean("prizes-anywhere", true), crane, mole, shooting, basket, Map.copyOf(video),
                stacker, punch, hammer(section(c, "games.hammer")), gacha(section(c, "games.gacha")),
                pusher(section(c, "games.pusher")), hockey(section(c, "games.hockey")));
    }

    private static final double[][] GACHA = {{50, 15}, {30, 30}, {13, 60}, {6, 150}, {1, 500}};

    private static Gacha gacha(ConfigurationSection g) {
        java.util.List<GachaTier> tiers = new java.util.ArrayList<>();
        for (int k = 0; k < GachaMachine.TIERS.size(); k++) {
            ConfigurationSection t = g.getConfigurationSection("capsules." + GachaMachine.TIERS.get(k));
            double weight = t == null ? GACHA[k][0] : Math.max(0, t.getDouble("weight", GACHA[k][0]));
            long tickets = t == null ? (long) GACHA[k][1] : Math.max(0, t.getLong("tickets", (long) GACHA[k][1]));
            tiers.add(new GachaTier(weight, tickets));
        }
        if (tiers.stream().allMatch(t -> t.weight() <= 0)) tiers.set(0, new GachaTier(1, tiers.get(0).tickets()));
        return new Gacha(price(g, 100), java.util.List.copyOf(tiers));
    }

    private static Pusher pusher(ConfigurationSection g) {
        return new Pusher(price(g, 100), Math.max(1, Math.min(100, g.getInt("medals", 10))), Math.max(0, g.getDouble("tickets-per-medal", 4)),
                Math.max(0, Math.min(30, g.getInt("slot-medals", 6))), Math.max(0, Math.min(100, g.getInt("jackpot-medals", 30))));
    }

    private static Hockey hockey(ConfigurationSection g) {
        return new Hockey(price(g, 100), Math.max(1, Math.min(21, g.getInt("goals", 7))), Math.max(0, g.getDouble("tickets-per-goal", 3)),
                Math.max(0, g.getLong("win-tickets", 20)));
    }

    private static Hammer hammer(ConfigurationSection g) {
        return new Hammer(price(g, 100), Math.max(0, g.getDouble("tickets-per-point", 0.1)), Math.max(0, g.getLong("bell-tickets", 10)));
    }

    private static ConfigurationSection section(FileConfiguration c, String path) {
        ConfigurationSection s = c.getConfigurationSection(path);
        return s != null ? s : c.createSection(path);
    }

    private static long price(ConfigurationSection s, long def) {
        return Math.max(0, s.getLong("price", def));
    }

    private static int seconds(ConfigurationSection s, int def) {
        return Math.max(5, Math.min(300, s.getInt("seconds", def)));
    }

    private static double unit(ConfigurationSection s, String key, double def) {
        return Math.max(0, Math.min(1, s.getDouble(key, def)));
    }

    private static double perPoint(ConfigurationSection s) {
        return Math.max(0, s.getDouble("tickets-per-point", 1));
    }
}
