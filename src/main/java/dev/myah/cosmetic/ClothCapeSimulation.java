package dev.myah.cosmetic;

/** Fixed-tick Verlet chain in cape model pixels. The shoulder stays pinned; cloth stays behind the body. */
public final class ClothCapeSimulation {
    public static final int SEGMENTS = 16;
    private static final int NODES = SEGMENTS + 1;
    private final double[][] position = new double[NODES][3];
    private final double[][] velocityOrigin = new double[NODES][3];
    private final double[][] previous = new double[NODES][3];
    private int ticks;

    public ClothCapeSimulation() { reset(); }

    public void reset() {
        for (int node = 0; node < NODES; node++) {
            for (int axis = 0; axis < 3; axis++) {
                double value = axis == 1 ? node : 0D;
                position[node][axis] = velocityOrigin[node][axis] = previous[node][axis] = value;
            }
        }
        ticks = 0;
    }

    /** Motion inputs are body-relative blocks per tick; turn is wrapped degrees per tick. */
    public void step(double forward, double sideways, double vertical, double turn) {
        if (!Double.isFinite(forward) || !Double.isFinite(sideways) || !Double.isFinite(vertical) || !Double.isFinite(turn)) {
            reset();
            return;
        }
        forward = clamp(forward, -1D, 1D);
        sideways = clamp(sideways, -1D, 1D);
        vertical = clamp(vertical, -1D, 1D);
        turn = clamp(turn, -45D, 45D);
        ticks++;
        for (int node = 0; node < NODES; node++) System.arraycopy(position[node], 0, previous[node], 0, 3);
        for (int node = 1; node < NODES; node++) {
            double freedom = node / (double) SEGMENTS;
            double wind = Math.sin(ticks * .16D - node * .65D) * .009D * freedom;
            double[] force = {-sideways * .30D - turn * .003D * freedom,
                clamp(.14D + vertical * .22D, .025D, .3D), -.018D - Math.max(0D, forward) * .4D + wind};
            for (int axis = 0; axis < 3; axis++) {
                double current = position[node][axis];
                position[node][axis] += (current - velocityOrigin[node][axis]) * .86D + force[axis];
                velocityOrigin[node][axis] = current;
            }
        }
        for (int pass = 0; pass < 24; pass++) {
            pin();
            for (int node = 1; node < NODES; node++) {
                double dx = position[node][0] - position[node - 1][0];
                double dy = position[node][1] - position[node - 1][1];
                double dz = position[node][2] - position[node - 1][2];
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (distance < 1E-8D) { position[node][1] += 1D; continue; }
                double error = (distance - 1D) / distance;
                double weight = node == 1 ? 1D : .5D;
                position[node][0] -= dx * error * weight;
                position[node][1] -= dy * error * weight;
                position[node][2] -= dz * error * weight;
                if (node > 1) {
                    position[node - 1][0] += dx * error * .5D;
                    position[node - 1][1] += dy * error * .5D;
                    position[node - 1][2] += dz * error * .5D;
                }
                // A cape cannot pass through the player's back or flip above the neck.
                position[node][2] = Math.min(0D, position[node][2]);
                position[node][1] = Math.max(0D, position[node][1]);
            }
        }
        // A final forward projection makes lengths exact after the iterative solve.
        pin();
        for (int node = 1; node < NODES; node++) {
            double dx = position[node][0] - position[node - 1][0];
            double dy = position[node][1] - position[node - 1][1];
            double dz = position[node][2] - position[node - 1][2];
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance < 1E-8D) { dx = 0D; dy = 1D; dz = 0D; distance = 1D; }
            position[node][0] = position[node - 1][0] + dx / distance;
            position[node][1] = position[node - 1][1] + dy / distance;
            position[node][2] = position[node - 1][2] + dz / distance;
        }
    }

    public float coordinate(int node, int axis, float partialTicks) {
        double alpha = Float.isFinite(partialTicks) ? clamp(partialTicks, 0D, 1D) : 1D;
        return (float) (previous[node][axis] + (position[node][axis] - previous[node][axis]) * alpha);
    }

    public float time(float partialTicks) { return ticks + (Float.isFinite(partialTicks) ? partialTicks : 0F); }
    private void pin() { position[0][0] = position[0][1] = position[0][2] = 0D; }
    private static double clamp(double value, double low, double high) { return Math.max(low, Math.min(high, value)); }
}
