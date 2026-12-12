package sh.aki.luckyarcade.core;

/** Whether a shot, a ray from the eye, hits a box. */
public final class Aim {
    private Aim() {}

    /**
     * How far along the ray ({@code o} + t·{@code d}, d need not be unit length) it first enters the box centred on
     * {@code c} with half sizes {@code h}, in units of d; -1 for a miss or a box behind.
     */
    public static double hit(double[] o, double[] d, double[] c, double[] h) {
        double near = Double.NEGATIVE_INFINITY, far = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 3; i++) {
            double lo = c[i] - h[i], hi = c[i] + h[i];
            if (Math.abs(d[i]) < 1e-12) {
                if (o[i] < lo || o[i] > hi) return -1;
                continue;
            }
            double t1 = (lo - o[i]) / d[i], t2 = (hi - o[i]) / d[i];
            near = Math.max(near, Math.min(t1, t2));
            far = Math.min(far, Math.max(t1, t2));
            if (near > far) return -1;
        }
        if (far < 0) return -1;
        return Math.max(near, 0);
    }
}
