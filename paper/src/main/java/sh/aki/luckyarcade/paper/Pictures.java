package sh.aki.luckyarcade.paper;

import java.util.Collection;
import java.util.TreeMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * How an item says which model of the pack it shows. From 1.21.4 on it carries the model's name, and no item of the
 * game is changed. Before that Minecraft only knew numbers, looked up in the item's own model, so the pack replaces that
 * of one item that is seldom seen (not paper: Lucky Casino's cards are paper, and only one pack can change an item).
 */
final class Pictures {
    /** Whether this server's Minecraft can pick a model by name. */
    static final boolean BY_NAME = byName(Bukkit.getMinecraftVersion());
    private static final Material NUMBERED = Material.DISC_FRAGMENT_5;
    static final String NUMBERED_FILE = "assets/minecraft/models/item/disc_fragment_5.json";

    private Pictures() {
    }

    static boolean byName(String minecraft) {
        String[] v = minecraft.split("[.\\-]");
        return !v[0].equals("1") || Integer.parseInt(v[1]) > 21 || v.length > 2 && v[1].equals("21") && Integer.parseInt(v[2]) >= 4;
    }

    static ItemStack item(String name) {
        ItemStack item = new ItemStack(BY_NAME ? Material.PAPER : NUMBERED);
        item.editMeta(m -> {
            if (BY_NAME) NamedModel.set(m, name);
            else m.setCustomModelData(number(name));
        });
        return item;
    }

    /** Always the same for one name. Below 2^24, which a float holds exactly. */
    static int number(String name) {
        return (name.hashCode() & 0x7fffff) + 1;
    }

    /** The numbered item's own model, looking as it does in the game, with ours added. */
    static String numberedModel(Collection<String> names) {
        TreeMap<Integer, String> byNumber = new TreeMap<>(); // the game takes the last one that is not above the item's number
        for (String name : names) {
            String other = byNumber.put(number(name), name);
            if (other != null) throw new IllegalStateException("Rename one of these models: " + other + ", " + name);
        }
        StringBuilder cases = new StringBuilder();
        byNumber.forEach((number, name) -> {
            if (!cases.isEmpty()) cases.append(',');
            cases.append("{\"predicate\":{\"custom_model_data\":").append(number).append("},\"model\":\"luckyarcade:item/").append(name).append("\"}");
        });
        return "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"minecraft:item/disc_fragment_5\"},\"overrides\":[" + cases + "]}";
    }
}
