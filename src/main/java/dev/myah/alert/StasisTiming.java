package dev.myah.alert;

/** Counts consecutive stationary observations against one anchor, so slow drift cannot accumulate. */
final class StasisTiming {
    private double x, y, z;
    private int ticks;
    private boolean anchored;

    boolean observe(double nextX, double nextY, double nextZ, boolean overVoid) {
        if (!overVoid || !Double.isFinite(nextX) || !Double.isFinite(nextY) || !Double.isFinite(nextZ)) {
            anchored = false;
            ticks = 0;
            return false;
        }
        double dx = nextX - x, dy = nextY - y, dz = nextZ - z;
        if (!anchored || dx * dx + dy * dy + dz * dz > .0001D) {
            x = nextX;
            y = nextY;
            z = nextZ;
            ticks = 0;
            anchored = true;
            return false;
        }
        ticks = Math.min(21, ticks + 1);
        return ticks > 20;
    }
}
