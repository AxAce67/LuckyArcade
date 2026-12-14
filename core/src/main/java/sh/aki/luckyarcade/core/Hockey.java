package sh.aki.luckyarcade.core;

/**
 * Air hockey on a table: a puck sliding almost without friction, bouncing off the rails, and a mallet for each side.
 * The table is x across ({@code ±HALF_W}) and z along ({@code ±HALF_L}); side 0 plays from the +z end and defends the
 * goal there, side 1 from the -z end. Units are blocks and ticks.
 */
public final class Hockey {
    public static final double HALF_W = 0.55, HALF_L = 1.0, PUCK = 0.065, MALLET = 0.1, GOAL = 0.22;
    /** The fastest the puck goes, and the fastest a mallet can be moved, a tick. */
    public static final double MAX = 0.28, MALLET_MAX = 0.3;
    private static final int SUB = 6;

    /** What happened in a tick. */
    public enum Event { NONE, WALL, HIT, GOAL_0, GOAL_1 }

    private double px, pz, vx, vz;
    private final double[] mx = new double[2], mz = new double[2], mvx = new double[2], mvz = new double[2];

    public Hockey() {
        for (int s = 0; s < 2; s++) {
            mx[s] = 0;
            mz[s] = home(s);
        }
        serve(0);
    }

    /** Where side {@code s}'s mallet waits: in front of its goal. */
    public static double home(int s) {
        return (s == 0 ? 1 : -1) * (HALF_L - 0.2);
    }

    /** The puck at rest in the middle of side {@code s}'s half, for them to hit. */
    public void serve(int s) {
        px = 0;
        pz = (s == 0 ? 1 : -1) * HALF_L * 0.4;
        vx = vz = 0;
    }

    /** Moves side {@code s}'s mallet towards {@code (x, z)}, as fast as a mallet can go, kept in its own half. */
    public void aim(int s, double x, double z) {
        x = Math.max(-HALF_W + MALLET, Math.min(HALF_W - MALLET, x));
        double lo = s == 0 ? MALLET * 0.5 : -HALF_L + MALLET, hi = s == 0 ? HALF_L - MALLET : -MALLET * 0.5;
        z = Math.max(lo, Math.min(hi, z));
        double dx = x - mx[s], dz = z - mz[s], d = Math.hypot(dx, dz);
        if (d > MALLET_MAX) {
            dx *= MALLET_MAX / d;
            dz *= MALLET_MAX / d;
        }
        mvx[s] = dx;
        mvz[s] = dz;
    }

    /** The computer's move for side {@code s}, at most {@code speed} a tick: guard the goal, and hit the puck when it comes. */
    public void computer(int s, double speed) {
        double sign = s == 0 ? 1 : -1;
        boolean mine = pz * sign > 0;
        boolean coming = vz * sign > 0.005;
        double tx, tz;
        if (mine && (coming || Math.hypot(vx, vz) < 0.03)) {
            // Behind the puck (towards its own goal), a little to the side the puck should go: at the other goal.
            tx = px - vx * 0.5 + (px > 0 ? 0.02 : -0.02);
            tz = pz + sign * (PUCK + MALLET * 0.6);
        } else {
            tx = px * 0.6;
            tz = home(s);
        }
        double dx = tx - mx[s], dz = tz - mz[s], d = Math.hypot(dx, dz);
        double step = Math.min(speed, d);
        aim(s, mx[s] + (d < 1e-9 ? 0 : dx / d * step), mz[s] + (d < 1e-9 ? 0 : dz / d * step));
    }

    /** One tick: mallets move as aimed, the puck slides, bounces and is hit. Returns the most notable thing. */
    public Event step() {
        Event out = Event.NONE;
        for (int k = 0; k < SUB; k++) {
            for (int s = 0; s < 2; s++) {
                mx[s] += mvx[s] / SUB;
                mz[s] += mvz[s] / SUB;
            }
            px += vx / SUB;
            pz += vz / SUB;
            for (int s = 0; s < 2; s++) {
                double dx = px - mx[s], dz = pz - mz[s], d = Math.hypot(dx, dz), min = PUCK + MALLET;
                if (d >= min) continue;
                double nx = d < 1e-9 ? 0 : dx / d, nz = d < 1e-9 ? (s == 0 ? -1 : 1) : dz / d;
                // Out of the mallet, then bounced off it as off a moving wall.
                px = mx[s] + nx * min;
                pz = mz[s] + nz * min;
                double rx = vx - mvx[s], rz = vz - mvz[s], along = rx * nx + rz * nz;
                if (along < 0) {
                    vx -= 1.9 * along * nx;
                    vz -= 1.9 * along * nz;
                }
                // A mallet moving into it drives it on at least at the mallet's own speed.
                double push = mvx[s] * nx + mvz[s] * nz;
                if (push > 0 && vx * nx + vz * nz < push * 1.2) {
                    vx += nx * (push * 1.2 - (vx * nx + vz * nz));
                    vz += nz * (push * 1.2 - (vx * nx + vz * nz));
                }
                out = rank(out, Event.HIT);
            }
            if (px < -HALF_W + PUCK || px > HALF_W - PUCK) {
                px = Math.max(-HALF_W + PUCK, Math.min(HALF_W - PUCK, px));
                vx = -vx * 0.92;
                out = rank(out, Event.WALL);
            }
            if (Math.abs(pz) > HALF_L - PUCK) {
                if (Math.abs(px) < GOAL - PUCK * 0.3) {
                    if (Math.abs(pz) > HALF_L + PUCK) {
                        Event goal = pz > 0 ? Event.GOAL_0 : Event.GOAL_1;
                        serve(pz > 0 ? 0 : 1);
                        return goal;
                    }
                } else {
                    pz = Math.signum(pz) * (HALF_L - PUCK);
                    vz = -vz * 0.92;
                    out = rank(out, Event.WALL);
                }
            }
        }
        double v = Math.hypot(vx, vz);
        if (v > MAX) {
            vx *= MAX / v;
            vz *= MAX / v;
        }
        vx *= 0.996;
        vz *= 0.996;
        for (int s = 0; s < 2; s++) mvx[s] = mvz[s] = 0;
        return out;
    }

    private static Event rank(Event a, Event b) {
        return b.ordinal() > a.ordinal() ? b : a;
    }

    public double puckX() {
        return px;
    }

    public double puckZ() {
        return pz;
    }

    public double speed() {
        return Math.hypot(vx, vz);
    }

    public double malletX(int s) {
        return mx[s];
    }

    public double malletZ(int s) {
        return mz[s];
    }

    /** For tests: the puck here, going so fast. */
    void puck(double x, double z, double vx, double vz) {
        px = x;
        pz = z;
        this.vx = vx;
        this.vz = vz;
    }
}
