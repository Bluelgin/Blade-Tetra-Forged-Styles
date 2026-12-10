package dev.bladetetra.client;

import java.util.Arrays;

/** Local, cosmetic view-yaw response. A still view always settles; there is no wind clock. */
final class SayaCordMotion {
    private static final double[] OMEGA = {0, 17, 11, 20};
    private static final double[] DAMPING = {0, .54, .44, .62};
    private static final double[] GAIN = {0, .17, .25, .108};
    private final double[] angle = new double[4];
    private final double[] speed = new double[4];
    private Object owner;
    private Object item;
    private int view;
    private double yaw;
    private long last;

    double angle(int lane) {
        return angle[lane];
    }

    void reset() {
        owner = null;
        item = null;
        last = 0;
        Arrays.fill(angle, 0);
        Arrays.fill(speed, 0);
    }

    void sample(Object wearer, Object stack, int camera, double viewYaw, long now) {
        if (!Double.isFinite(viewYaw)) {
            reset();
            return;
        }
        double elapsed = (now - last) * 1.0e-9;
        if (owner != wearer || item != stack || view != camera || elapsed < 0 || elapsed > .15) {
            reset();
            owner = wearer;
            item = stack;
            view = camera;
            yaw = viewYaw;
            last = now;
            return;
        }
        // Repeated renders of the same stack in a frame do not advance the cloth twice.
        if (elapsed < 1.0 / 160.0) return;
        double turn = Math.IEEEremainder(viewYaw - yaw, 360);
        yaw = viewYaw;
        last = now;
        if (Math.abs(turn) > 90) {
            Arrays.fill(angle, 0);
            Arrays.fill(speed, 0);
            return;
        }
        double rate = Math.abs(turn) < .02 ? 0 : turn / elapsed;
        int steps = Math.max(1, (int) Math.ceil(elapsed * 180));
        double dt = elapsed / steps;
        for (int lane = 1; lane <= 3; lane++) {
            double target = limit(-rate * GAIN[lane], 27);
            double omega = OMEGA[lane];
            for (int s = 0; s < steps; s++) {
                speed[lane] += (omega * omega * (target - angle[lane])
                        - 2 * DAMPING[lane] * omega * speed[lane]) * dt;
                angle[lane] = limit(angle[lane] + speed[lane] * dt, 34);
            }
            if (rate == 0 && Math.abs(angle[lane]) < .18 && Math.abs(speed[lane]) < .8) {
                angle[lane] = 0;
                speed[lane] = 0;
            }
        }
    }

    private static double limit(double in, double bound) {
        return Math.max(-bound, Math.min(bound, in));
    }
}
