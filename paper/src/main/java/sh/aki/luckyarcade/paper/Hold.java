package sh.aki.luckyarcade.paper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;

/**
 * Keeps a player standing still at a machine while their keys steer it: no walking, jumping or flying. The changes
 * are transient (not saved with the player), so a crash or restart can't leave anyone stuck.
 */
final class Hold {
    private static final NamespacedKey KEY = new NamespacedKey("luckyarcade", "hold");
    private static final Map<UUID, Float> flySpeed = new HashMap<>();

    private Hold() {}

    static void start(Player p) {
        add(p, Attribute.MOVEMENT_SPEED);
        add(p, Attribute.JUMP_STRENGTH);
        if (!flySpeed.containsKey(p.getUniqueId())) flySpeed.put(p.getUniqueId(), p.getFlySpeed());
        p.setFlying(false);
        p.setFlySpeed(0);
    }

    static void stop(Player p) {
        remove(p, Attribute.MOVEMENT_SPEED);
        remove(p, Attribute.JUMP_STRENGTH);
        Float fly = flySpeed.remove(p.getUniqueId());
        if (fly != null) p.setFlySpeed(fly);
    }

    private static void add(Player p, Attribute a) {
        AttributeInstance i = p.getAttribute(a);
        if (i == null || i.getModifier(KEY) != null) return;
        i.addTransientModifier(new AttributeModifier(KEY, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
    }

    private static void remove(Player p, Attribute a) {
        AttributeInstance i = p.getAttribute(a);
        if (i != null) i.removeModifier(KEY);
    }
}
