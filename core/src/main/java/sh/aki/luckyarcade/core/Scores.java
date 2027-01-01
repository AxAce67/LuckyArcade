package sh.aki.luckyarcade.core;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** High scores: each player's best at a game, ranked. */
public final class Scores {
    private Scores() {}

    public record Best(UUID id, String name, long score) {}

    /** The top {@code n}, highest first; zero scores left out, ties go to the name. */
    public static List<Best> top(List<Best> all, int n) {
        return all.stream().filter(b -> b.score() > 0)
                .sorted(Comparator.comparingLong(Best::score).reversed().thenComparing(Best::name, String.CASE_INSENSITIVE_ORDER))
                .limit(n).toList();
    }

    /** The week a day falls in, as "2026-W50" (ISO weeks start on Monday). */
    public static String week(LocalDate day) {
        return day.get(IsoFields.WEEK_BASED_YEAR) + "-W" + String.format(java.util.Locale.ROOT, "%02d", day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    /** Older saves used JVM-local digits for the week number. */
    public static String normalizedWeek(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        value.codePoints().forEach(c -> {
            int digit = Character.digit(c, 10);
            out.appendCodePoint(digit < 0 ? c : '0' + digit);
        });
        return out.toString();
    }
}
