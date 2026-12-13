package sh.aki.luckyarcade.paper;

import java.util.List;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The prize counter: a desk with the prizes on shelves behind it. Right-click it to trade tickets for prizes. */
final class PrizeCounter extends Machine {
    static final String KIND = "counter";
    private static final float DESK_Z = 0.1f;
    private static final float SHELF_Z = -1.05f;
    private static final float[] SHELF_Y = {0.75f, 1.35f, 1.95f};
    private static final float CASE_BOTTOM = 0.57f;
    private TextDisplay sign;

    PrizeCounter(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return KIND;
    }

    @Override
    boolean spawned() {
        return sign != null && sign.isValid();
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-1.3f, -0.2f, 1.3f, 0.4f, 0, 1), new Solid(-1.3f, -1.3f, 1.3f, -0.8f, 0, 3));
    }

    @Override
    protected void build(LuckyArcadePlugin plugin, World w, Location at) {
        // From the pack: a glass case and a ticket eater on the desk, a pegboard wall with lit shelves, a marquee.
        model(plugin, at, "counter_booth", new Vector3f(0, 1.5f, -0.5f), 2, new Quaternionf());
        // Without it: blocks.
        plain(plugin, at, Material.WHITE_CONCRETE, new Vector3f(0, 0.5f, DESK_Z), new Vector3f(2.6f, 1.0f, 0.55f));
        plain(plugin, at, Material.YELLOW_CONCRETE, new Vector3f(0, 1.0f, DESK_Z), new Vector3f(2.7f, 0.05f, 0.65f));
        plain(plugin, at, Material.ORANGE_CONCRETE, new Vector3f(0, 0.5f, DESK_Z + 0.285f), new Vector3f(2.4f, 0.12f, 0.01f));
        plain(plugin, at, Material.BIRCH_PLANKS, new Vector3f(0, 1.35f, SHELF_Z - 0.2f), new Vector3f(2.6f, 2.7f, 0.08f));
        for (float y : SHELF_Y) {
            plain(plugin, at, Material.STRIPPED_BIRCH_WOOD, new Vector3f(0, y - 0.03f, SHELF_Z), new Vector3f(2.5f, 0.05f, 0.4f));
        }
        var shown = plugin.prizes().counter();
        int i = 0;
        for (int row = 0; row < SHELF_Y.length; row++) {
            for (int col = 0; col < 5; col++, i++) {
                if (i >= shown.size()) break;
                ItemDisplay d = itemDisplay(plugin, at, shown.get(i).item().clone(),
                        item(new Vector3f(-1.0f + col * 0.5f, SHELF_Y[row] + 0.2f, SHELF_Z), 0.38f));
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
                tag(plugin, w, shown.get(i).tickets(), -1.0f + col * 0.5f, SHELF_Y[row] - 0.065f, SHELF_Z + 0.235f, false);
            }
        }
        // The dearest prizes in the glass case, each on the velvet with its price in front.
        var best = new java.util.ArrayList<>(shown);
        best.sort((a, b) -> Long.compare(b.tickets(), a.tickets()));
        for (int k = 0; k < Math.min(5, best.size()); k++) {
            float x = -1.05f + k * 0.4f;
            ItemDisplay d = plugin.looks().packOnly(itemDisplay(plugin, at, best.get(k).item().clone(),
                    item(new Vector3f(x, CASE_BOTTOM + 0.17f, DESK_Z), 0.4f)));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
            tag(plugin, w, best.get(k).tickets(), x, CASE_BOTTOM + 0.03f, DESK_Z + 0.2f, true);
        }
        for (int c = -2; c <= 2; c++) clickable(plugin, at(w, c * 0.5f, 0.1f, DESK_Z + 0.45f), 0.5f, 1.0f);
        // On the marquee.
        sign = text(plugin, at(w, 0, 2.86f, -1.2f), 0.6f);
        sign.setBillboard(Display.Billboard.FIXED);
        sign.setTransformation(item(new Vector3f(), 0.6f));
        sign.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        sign.setShadowed(true);
        sign.text(MiniText.of(sign(plugin, "sign.counter")));
    }

    /** A small price tag: "N 枚" on a dark label. */
    private void tag(LuckyArcadePlugin plugin, World w, long tickets, float x, float y, float z, boolean packOnly) {
        TextDisplay t = text(plugin, at(w, x, y, z), 0.25f);
        t.setBillboard(Display.Billboard.FIXED);
        t.setTransformation(item(new Vector3f(), 0.25f));
        t.setBackgroundColor(Color.fromARGB(200, 20, 14, 40));
        t.text(MiniText.of(sign(plugin, "prize.list.counter", "tickets", tickets)));
        if (packOnly) plugin.looks().packOnly(t);
    }

    @Override
    void clickBlock(LuckyArcadePlugin plugin, Player p) {
        // A click on the desk from above lands on the barrier in it.
        double[][] eye = eyeInFrame(p);
        double along = sh.aki.luckyarcade.core.Aim.hit(eye[0], eye[1], new double[] {0, 0.7, DESK_Z}, new double[] {1.35, 0.75, 0.33});
        if (along >= 0 && along < 5) new PrizeMenu(plugin, p).open();
    }

    @Override
    void use(LuckyArcadePlugin plugin, Player p, Entity part) {
        new PrizeMenu(plugin, p).open();
    }

    @Override
    void hit(LuckyArcadePlugin plugin, Player p, Entity part) {
        new PrizeMenu(plugin, p).open();
    }

    @Override
    void finish(LuckyArcadePlugin plugin) {}

    @Override
    protected void cleared() {
        sign = null;
    }
}
