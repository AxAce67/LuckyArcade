package sh.aki.luckyarcade.paper;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

/** Gives an item its picture by name, which the pack can answer from Minecraft 1.21.4 on. Only Pictures uses it. */
final class NamedModel {
    private NamedModel() {
    }

    static void set(ItemMeta meta, String name) {
        meta.setItemModel(new NamespacedKey("luckyarcade", name));
    }
}
