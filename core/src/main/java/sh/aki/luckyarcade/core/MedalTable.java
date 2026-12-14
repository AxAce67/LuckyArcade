package sh.aki.luckyarcade.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * The medal pusher's table, medal by medal, seen from above in blocks: x across (0 in the middle), z from the back wall
 * forward. The plate slides in and out over the back of the table; medals lying on it ride with it, are held back by
 * the back wall when it goes in, and drop off its front onto the table. Its front pushes the medals on the table, which
 * push each other on; squeezed hard, a medal climbs onto the others (a second layer, carried by those under it). A
 * medal whose middle goes over the front edge falls and is won; one over a side near the front falls into the gutter.
 * <p>
 * Medals are moved, not flung: nothing moves unless something pushes it, as on a real table where they slide and stop.
 */
public final class MedalTable {
    /** A medal's radius. */
    public static final double R = 0.05;
    /** Half the table's width; the back wall; the front edge; the plate's front, in and out. */
    public static final double HALF = 0.6, BACK = -0.85, EDGE = 0.27, PLATE_IN = -0.52, PLATE_OUT = -0.4;
    /** How far back from the front edge the sides are open (no wall, the gutters beyond). */
    public static final double OPEN = 0.3;
    /** The most medals in the second layer. */
    static final int TOP_MAX = 40;
    private static final int PASSES = 4;
    /** Squeezed by this much in all, a medal on the table climbs up. */
    private static final double CLIMB = 0.9 * R;

    public static final class Medal {
        public final int id;
        double x, z;
        boolean onPlate;
        int layer;

        Medal(int id, double x, double z, boolean onPlate, int layer) {
            this.id = id;
            this.x = x;
            this.z = z;
            this.onPlate = onPlate;
            this.layer = layer;
        }

        public double x() {
            return x;
        }

        public double z() {
            return z;
        }

        public boolean onPlate() {
            return onPlate;
        }

        /** 0 on the table (or the plate), 1 on top of other medals. */
        public int layer() {
            return layer;
        }
    }

    /** A medal falling off: over the front edge ({@code won}) or into a side gutter. */
    public record Fall(Medal medal, boolean won) {}

    private final List<Medal> medals = new ArrayList<>();
    private final Random random;
    private double front = PLATE_IN;
    private int nextId;

    /** A table that has been played: medals spread over it and a heap on the plate. */
    public MedalTable(Random random) {
        this.random = random;
        for (int k = 0; k < 24; k++) {
            medals.add(new Medal(nextId++, random.nextDouble(-HALF + R, HALF - R), random.nextDouble(BACK + R, PLATE_IN - R), true, 0));
        }
        for (int k = 0; k < 78; k++) {
            medals.add(new Medal(nextId++, random.nextDouble(-HALF + R, HALF - R), random.nextDouble(PLATE_IN + R, EDGE - 0.12), false, 0));
        }
        settle();
        // Played for a while, so the table is as full as it gets and the front edge is crowded.
        for (int stroke = 0; stroke < 120; stroke++) {
            for (int k = 1; k <= 2 * HALF_STROKE; k++) {
                if (k % 3 == 0) drop(random.nextDouble(-0.5, 0.5), -0.66);
                step(plateAt(k), false);
            }
        }
        // Then left alone till nothing more falls.
        for (int stroke = 0; stroke < 30; stroke++) {
            for (int k = 1; k <= 2 * HALF_STROKE; k++) step(plateAt(k), false);
        }
    }

    /** Steps in each half of the plate's stroke (out, then in). */
    public static final int HALF_STROKE = 10;

    /** Where the plate's front is {@code k} steps into a stroke (0 to {@code 2 * HALF_STROKE}): out, then back in. */
    public static double plateAt(int k) {
        k = Math.floorMod(k, 2 * HALF_STROKE);
        double out = k <= HALF_STROKE ? k / (double) HALF_STROKE : (2 * HALF_STROKE - k) / (double) HALF_STROKE;
        return PLATE_IN + (PLATE_OUT - PLATE_IN) * out;
    }

    private MedalTable(Random random, boolean empty) {
        this.random = random;
    }

    /** Lets a new table come to rest: pushed apart, nothing falling off. */
    private void settle() {
        for (int k = 0; k < 60; k++) {
            relax();
            for (Medal m : medals) {
                if (!m.onPlate) m.z = Math.min(m.z, EDGE - R);
                m.x = Math.max(-HALF + R, Math.min(HALF - R, m.x));
            }
        }
    }

    public List<Medal> medals() {
        return medals;
    }

    public double front() {
        return front;
    }

    /** A medal lands at (x, z): on the plate if the plate is under it there, else on the table. */
    public Medal drop(double x, double z) {
        x = Math.max(-HALF + R, Math.min(HALF - R, x));
        boolean plate = z < front;
        Medal m = new Medal(nextId++, x, plate ? Math.max(BACK + R, z) : Math.min(EDGE - R, z), plate, 0);
        medals.add(m);
        return m;
    }

    /**
     * The plate's front moves to {@code to}; everything is pushed along and what goes over an edge falls. With
     * {@code shake} (someone is playing), now and then the medal nearest the front edge creeps a little nearer.
     */
    public List<Fall> step(double to, boolean shake) {
        double d = to - front;
        front = to;
        // On the plate they ride along, but the back wall holds them as it goes in.
        for (Medal m : medals) {
            if (m.onPlate) m.z = Math.max(BACK + R, m.z + d);
        }
        // Where the bottom layer was, to carry the top one along.
        double[][] was = new double[medals.size()][];
        for (int i = 0; i < medals.size(); i++) {
            Medal m = medals.get(i);
            was[i] = new double[] {m.x, m.z};
        }
        for (int k = 0; k < PASSES; k++) relax();
        for (int i = 0; i < medals.size(); i++) {
            Medal m = medals.get(i);
            if (m.onPlate || m.layer == 0) continue;
            // Carried by the medals under it, on average; with none under it, it drops down.
            double sx = 0, sz = 0;
            int n = 0;
            for (int j = 0; j < medals.size(); j++) {
                Medal b = medals.get(j);
                if (b.onPlate || b.layer != 0) continue;
                if (dist2(m, b) < 4 * R * R) {
                    sx += b.x - was[j][0];
                    sz += b.z - was[j][1];
                    n++;
                }
            }
            if (n == 0) {
                m.layer = 0;
            } else {
                m.x += sx / n;
                m.z += sz / n;
            }
        }
        climb();
        if (shake && random.nextDouble() < 0.004) {
            Medal near = null;
            for (Medal m : medals) if (!m.onPlate && (near == null || m.z > near.z)) near = m;
            if (near != null) near.z += 0.015;
        }
        List<Fall> falls = new ArrayList<>();
        for (Iterator<Medal> it = medals.iterator(); it.hasNext(); ) {
            Medal m = it.next();
            if (m.onPlate) {
                if (m.z > front) {
                    m.onPlate = false;
                    m.layer = 0;
                }
                continue;
            }
            if (m.z > EDGE) {
                falls.add(new Fall(m, true));
                it.remove();
            } else if (Math.abs(m.x) > HALF) {
                falls.add(new Fall(m, false));
                it.remove();
            }
        }
        return falls;
    }

    /** Medals that overlap are pushed apart, half each; then the walls and the plate's front put them back in. */
    private void relax() {
        int n = medals.size();
        for (int i = 0; i < n; i++) {
            Medal a = medals.get(i);
            for (int j = i + 1; j < n; j++) {
                Medal b = medals.get(j);
                if (a.onPlate != b.onPlate || a.layer != b.layer) continue;
                double dx = b.x - a.x, dz = b.z - a.z, dd = dx * dx + dz * dz;
                if (dd >= 4 * R * R) continue;
                double dist = Math.sqrt(dd);
                if (dist < 1e-6) {
                    dx = random.nextDouble(-1, 1);
                    dz = random.nextDouble(-1, 1);
                    dist = Math.sqrt(dx * dx + dz * dz);
                }
                double push = (2 * R - Math.sqrt(dd)) / 2 / dist;
                a.x -= dx * push;
                a.z -= dz * push;
                b.x += dx * push;
                b.z += dz * push;
            }
            keepIn(a);
        }
        for (Medal m : medals) keepIn(m);
    }

    private void keepIn(Medal m) {
        if (m.onPlate) {
            m.z = Math.max(BACK + R, m.z);
            m.x = Math.max(-HALF + R, Math.min(HALF - R, m.x));
            return;
        }
        m.z = Math.max(front + R, m.z);
        // Walls along the sides, except near the front where the gutters are.
        if (m.z < EDGE - OPEN) m.x = Math.max(-HALF + R, Math.min(HALF - R, m.x));
    }

    /** A medal on the table squeezed hard by those round it climbs on top of them. */
    private void climb() {
        int top = 0;
        for (Medal m : medals) if (!m.onPlate && m.layer == 1) top++;
        for (Medal m : medals) {
            if (top >= TOP_MAX) return;
            if (m.onPlate || m.layer != 0) continue;
            double squeeze = 0;
            for (Medal o : medals) {
                if (o == m || o.onPlate || o.layer != 0) continue;
                double d2 = dist2(m, o);
                if (d2 < 4 * R * R) squeeze += 2 * R - Math.sqrt(d2);
            }
            if (squeeze > CLIMB) {
                m.layer = 1;
                top++;
            }
        }
    }

    private static double dist2(Medal a, Medal b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    /** The medals as text ("x,z,plate,layer;..."), to keep the table between restarts. */
    public String save() {
        StringBuilder s = new StringBuilder();
        for (Medal m : medals) {
            if (!s.isEmpty()) s.append(';');
            s.append(String.format(java.util.Locale.ROOT, "%.4f,%.4f,%d,%d", m.x, m.z, m.onPlate ? 1 : 0, m.layer));
        }
        return s.toString();
    }

    /** A table saved with {@link #save()} (the plate all the way in); a fresh one if the text is not one. */
    public static MedalTable load(String saved, Random random) {
        if (saved == null || saved.isBlank()) return new MedalTable(random);
        MedalTable t = new MedalTable(random, true);
        try {
            for (String part : saved.trim().split(";")) {
                String[] v = part.split(",");
                if (v.length != 4) return new MedalTable(random);
                double x = Double.parseDouble(v[0]), z = Double.parseDouble(v[1]);
                if (!Double.isFinite(x) || !Double.isFinite(z) || Math.abs(x) > HALF || z < BACK || z > EDGE) continue;
                boolean plate = v[2].equals("1");
                t.medals.add(new Medal(t.nextId++, x, plate ? Math.min(z, PLATE_IN - 0.001) : Math.max(z, PLATE_IN + R), plate,
                        v[3].equals("1") ? 1 : 0));
            }
        } catch (NumberFormatException e) {
            return new MedalTable(random);
        }
        return t;
    }
}
