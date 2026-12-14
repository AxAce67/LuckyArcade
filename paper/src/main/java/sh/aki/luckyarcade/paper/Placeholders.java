package sh.aki.luckyarcade.paper;

import java.util.List;
import java.util.Locale;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import sh.aki.luckyarcade.core.Scores;

/**
 * PlaceholderAPI placeholders, loaded only when PlaceholderAPI is:
 *
 * <ul>
 *   <li>{@code %luckyarcade_tickets%}: the player's tickets</li>
 *   <li>{@code _best_<game>}: the player's best score at mole, shooting, basket, stacker, punch, hammer, pusher, hockey, snake, merge, bricks, blocks or dodge</li>
 *   <li>{@code _top_<game>_<1-10>_name}, {@code _score}: this week's high scores</li>
 * </ul>
 */
final class Placeholders extends PlaceholderExpansion {
    private final LuckyArcadePlugin plugin;

    private Placeholders(LuckyArcadePlugin plugin) {
        this.plugin = plugin;
    }

    static void register(LuckyArcadePlugin plugin) {
        if (new Placeholders(plugin).register()) plugin.getLogger().info("PlaceholderAPI placeholders registered (%luckyarcade_...%)");
    }

    @Override
    public String getIdentifier() {
        return "luckyarcade";
    }

    @Override
    public String getAuthor() {
        return "AxAce67";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        String p = params.toLowerCase(Locale.ROOT);
        if (p.equals("tickets")) return player == null ? "0" : String.valueOf(plugin.book().tickets(player));
        if (p.startsWith("best_")) {
            String game = p.substring(5);
            return player == null || !ArcadeCommand.GAMES.contains(game) ? "0" : String.valueOf(plugin.book().best(player, game));
        }
        if (p.startsWith("top_")) {
            String[] parts = p.split("_");
            if (parts.length != 4 || !ArcadeCommand.GAMES.contains(parts[1])) return null;
            int rank;
            try {
                rank = Integer.parseInt(parts[2]);
            } catch (NumberFormatException e) {
                return null;
            }
            if (rank < 1 || rank > 10) return null;
            List<Scores.Best> top = plugin.book().top(parts[1], true, rank);
            if (top.size() < rank) return parts[3].equals("name") ? "-" : "0";
            Scores.Best b = top.get(rank - 1);
            return parts[3].equals("name") ? b.name() : parts[3].equals("score") ? String.valueOf(b.score()) : null;
        }
        return null;
    }
}
