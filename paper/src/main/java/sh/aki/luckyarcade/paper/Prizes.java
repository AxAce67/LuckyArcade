package sh.aki.luckyarcade.paper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/**
 * The prizes, kept in prizes.yml: the prize counter's (an item for so many tickets) and the crane's (an item, or a
 * bundle of tickets, picked by weight to fill the case). The server's admins choose them; a first file comes with
 * examples.
 */
final class Prizes {
    /** At the counter: {@code item} for {@code tickets}. */
    record CounterPrize(ItemStack item, long tickets) {}

    /**
     * In the crane: an item, or {@code tickets} tickets when item is null; picked with {@code weight}. {@code heavy}
     * is how hard it is to hold: 1 a normal prize, 2 twice as heavy (held half as often, slips twice as often).
     */
    record CranePrize(ItemStack item, long tickets, int weight, double heavy) {
        CranePrize(ItemStack item, long tickets, int weight) {
            this(item, tickets, weight, 1);
        }
    }

    private final File file;
    private final Logger log;
    private final List<CounterPrize> counter = new ArrayList<>();
    private final List<CranePrize> crane = new ArrayList<>();

    Prizes(File file, Logger log) {
        this.file = file;
        this.log = log;
    }

    void load() {
        Prizes next = new Prizes(file, log);
        try {
            next.read();
        } catch (RuntimeException error) {
            writable = false;
            throw new java.io.UncheckedIOException(new IOException("Cannot reload prizes.yml. Existing data kept.", error));
        }
        counter.clear();
        counter.addAll(next.counter);
        crane.clear();
        crane.addAll(next.crane);
        writable = true;
    }

    private boolean writable;

    private void read() {
        if (java.nio.file.Files.notExists(file.toPath())) {
            examples();
            save(counter, crane);
            return;
        }
        YamlConfiguration yaml = DataFile.read(file, "counter");
        for (String key : List.of("counter", "crane")) {
            if (!yaml.isList(key) || yaml.getList(key).size() != yaml.getMapList(key).size())
                throw new IllegalArgumentException("Invalid prize list: " + key);
        }
        for (Map<?, ?> m : yaml.getMapList("counter")) {
            try {
                ItemStack item = (ItemStack) m.get("item");
                long tickets = positiveCost(m.get("tickets"));
                if (item == null || item.getType().isAir()) throw new IllegalArgumentException();
                counter.add(new CounterPrize(item, tickets));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Bad counter prize #" + (counter.size() + 1), e);
            }
        }
        for (Map<?, ?> m : yaml.getMapList("crane")) {
            try {
                ItemStack item = (ItemStack) m.get("item");
                long tickets = m.containsKey("tickets") ? Long.parseLong(m.get("tickets").toString()) : 0;
                int weight = m.containsKey("weight") ? Integer.parseInt(m.get("weight").toString()) : 1;
                double heavy = m.containsKey("heavy") ? Double.parseDouble(m.get("heavy").toString()) : 1;
                if (!Double.isFinite(heavy) || heavy < 0.2 || heavy > 5 || tickets < 0) throw new IllegalArgumentException();
                if ((item == null || item.getType().isAir()) && tickets <= 0 || weight <= 0) throw new IllegalArgumentException();
                crane.add(new CranePrize(item == null || item.getType().isAir() ? null : item, tickets, weight, heavy));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Bad crane prize #" + (crane.size() + 1), e);
            }
        }
    }

    private void examples() {
        counter.add(new CounterPrize(new ItemStack(Material.COOKIE, 16), 20));
        counter.add(new CounterPrize(new ItemStack(Material.CAKE), 40));
        counter.add(new CounterPrize(new ItemStack(Material.FIREWORK_ROCKET, 16), 60));
        counter.add(new CounterPrize(new ItemStack(Material.NAME_TAG), 100));
        counter.add(new CounterPrize(new ItemStack(Material.GOLDEN_APPLE), 150));
        counter.add(new CounterPrize(new ItemStack(Material.JUKEBOX), 250));
        counter.add(new CounterPrize(new ItemStack(Material.DIAMOND), 400));
        counter.add(new CounterPrize(new ItemStack(Material.MUSIC_DISC_CAT), 600));
        crane.add(new CranePrize(new ItemStack(Material.WHITE_WOOL), 0, 4));
        crane.add(new CranePrize(new ItemStack(Material.PINK_WOOL), 0, 4));
        crane.add(new CranePrize(new ItemStack(Material.CAKE), 0, 3, 1.5));
        crane.add(new CranePrize(new ItemStack(Material.PUMPKIN_PIE, 4), 0, 3));
        crane.add(new CranePrize(null, 30, 3));
        crane.add(new CranePrize(null, 100, 1, 1.5));
        crane.add(new CranePrize(new ItemStack(Material.GOLDEN_APPLE), 0, 1, 2));
    }

    static long positiveCost(Object raw) {
        long cost = Long.parseLong(String.valueOf(raw));
        if (cost <= 0) throw new IllegalArgumentException("A counter prize must cost at least one ticket");
        return cost;
    }

    private void save(List<CounterPrize> counter, List<CranePrize> crane) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of(
                "Lucky Arcade prizes. Add them in game with /arcade prize add <tickets> and /arcade prize crane <weight>,",
                "holding the item; /arcade prize list and remove. Edit by hand with the server stopped, or /arcade reload after.",
                "counter: items players trade their tickets for, in the order shown.",
                "crane: what fills the crane, picked by weight; an entry with tickets and no item is a bundle of tickets.",
                "heavy (crane, optional): how hard it is to hold, 1 normal, 2 twice as heavy; up to 5."));
        List<Map<String, Object>> c = new ArrayList<>();
        for (CounterPrize p : counter) c.add(Map.of("item", p.item(), "tickets", p.tickets()));
        yaml.set("counter", c);
        List<Map<String, Object>> k = new ArrayList<>();
        for (CranePrize p : crane) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            if (p.item() != null) m.put("item", p.item());
            if (p.tickets() > 0) m.put("tickets", p.tickets());
            m.put("weight", p.weight());
            if (p.heavy() != 1) m.put("heavy", p.heavy());
            k.add(m);
        }
        yaml.set("crane", k);
        try {
            if (java.nio.file.Files.exists(file.toPath())) {
                java.nio.file.Files.copy(file.toPath(), file.toPath().resolveSibling("prizes.yml.bak"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            DataFile.write(yaml, file);
        } catch (IOException | RuntimeException e) {
            throw new java.io.UncheckedIOException(new IOException("Cannot save prizes.yml", e));
        }
    }

    List<CounterPrize> counter() {
        return List.copyOf(counter);
    }

    List<CranePrize> crane() {
        return List.copyOf(crane);
    }

    private void commit(List<CounterPrize> next, List<CranePrize> nextCrane) {
        if (!writable) throw new java.io.UncheckedIOException(new IOException("Repair prizes.yml and reload first"));
        save(next, nextCrane);
        if (next != counter) {
            counter.clear();
            counter.addAll(next);
        }
        if (nextCrane != crane) {
            crane.clear();
            crane.addAll(nextCrane);
        }
    }

    void addCounter(ItemStack item, long tickets) {
        var next = new ArrayList<>(counter);
        next.add(new CounterPrize(item.clone(), positiveCost(tickets)));
        commit(next, crane);
    }

    void addCrane(ItemStack item, int weight) {
        var next = new ArrayList<>(crane);
        next.add(new CranePrize(item.clone(), 0, weight));
        commit(counter, next);
    }

    /** Removes a prize by its place in {@link #list} order: counter prizes first, then the crane's. */
    boolean remove(int index) {
        if (index < 0) return false;
        if (index < counter.size()) {
            var next = new ArrayList<>(counter);
            next.remove(index);
            commit(next, crane);
        } else if (index - counter.size() < crane.size()) {
            var next = new ArrayList<>(crane);
            next.remove(index - counter.size());
            commit(counter, next);
        } else {
            return false;
        }
        return true;
    }

    /** A crane prize picked by weight, or null when there are none. */
    CranePrize pickCrane() {
        long total = 0;
        for (CranePrize p : crane) total += p.weight();
        if (total <= 0) return null;
        long r = ThreadLocalRandom.current().nextLong(total);
        for (CranePrize p : crane) {
            r -= p.weight();
            if (r < 0) return p;
        }
        return crane.get(crane.size() - 1);
    }
}
