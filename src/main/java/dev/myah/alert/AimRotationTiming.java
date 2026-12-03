package dev.myah.alert;

import java.util.ArrayDeque;
import java.util.EnumSet;

/** Uses coarse server rotations, not interpolated frames or mouse-sensitivity/GCD assumptions. */
final class AimRotationTiming {
    enum Check { SNAP_ROTATIONS, AIM_MOVEMENT }
    private final ArrayDeque<Long> snaps = new ArrayDeque<Long>();
    private final ArrayDeque<Long> reversals = new ArrayDeque<Long>();
    private boolean initialized;
    private float yaw, pitch;
    private long at;
    private double yawSpeed, pitchSpeed;
    private int quiet, previousTarget = -1, pendingTarget = -1, stopped;
    private long pendingAt;

    EnumSet<Check> observe(float nextYaw, float nextPitch, long now, boolean combat, int target) {
        EnumSet<Check> result = EnumSet.noneOf(Check.class);
        if (!combat || !Float.isFinite(nextYaw) || !Float.isFinite(nextPitch) || Math.abs(nextPitch) > 90F) {
            clear();
            return result;
        }
        long elapsed = now - at;
        // Packet bursts, sparse updates and reversed timestamps provide no trustworthy timing.
        if (!initialized || elapsed < 25L || elapsed > 175L) {
            clear();
            initialized = true;
            yaw = nextYaw;
            pitch = nextPitch;
            at = now;
            return result;
        }
        prune(snaps, now, 10000L);
        prune(reversals, now, 4000L);
        double deltaYaw = wrap(nextYaw - yaw), deltaPitch = nextPitch - pitch;
        double nextYawSpeed = deltaYaw * 50D / elapsed, nextPitchSpeed = deltaPitch * 50D / elapsed;
        double speed = Math.hypot(nextYawSpeed, nextPitchSpeed);

        if (pendingTarget >= 0) {
            // Vanilla commonly batches look changes in four-byte-angle steps (5.625 degrees).
            if (now - pendingAt > 150L || speed > 8.5D || target != pendingTarget) {
                pendingTarget = -1;
                stopped = 0;
            } else if (++stopped >= 2) {
                snaps.addLast(now);
                pendingTarget = -1;
                stopped = 0;
            }
        }
        // Quiet -> large step -> two settled packets, still pointing at the same nearby player.
        if (quiet >= 2 && Math.hypot(deltaYaw, deltaPitch) >= 70D && speed >= 70D && target >= 0) {
            pendingTarget = target;
            pendingAt = now;
            stopped = 0;
        }
        boolean yawReversal = nextYawSpeed * yawSpeed < 0D && Math.abs(nextYawSpeed) >= 65D
            && Math.abs(yawSpeed) >= 65D && Math.abs(nextYawSpeed - yawSpeed) >= 180D;
        boolean pitchReversal = nextPitchSpeed * pitchSpeed < 0D && Math.abs(nextPitchSpeed) >= 35D
            && Math.abs(pitchSpeed) >= 35D && Math.abs(nextPitchSpeed - pitchSpeed) >= 100D;
        if ((yawReversal || pitchReversal) && target >= 0 && previousTarget >= 0) reversals.addLast(now);
        quiet = speed <= 8D ? Math.min(3, quiet + 1) : 0;
        yaw = nextYaw;
        pitch = nextPitch;
        at = now;
        yawSpeed = nextYawSpeed;
        pitchSpeed = nextPitchSpeed;
        previousTarget = target;
        if (snaps.size() >= 5) { result.add(Check.SNAP_ROTATIONS); snaps.clear(); }
        if (reversals.size() >= 6) { result.add(Check.AIM_MOVEMENT); reversals.clear(); }
        return result;
    }

    static float wrap(float angle) {
        angle %= 360F;
        return angle >= 180F ? angle - 360F : angle < -180F ? angle + 360F : angle;
    }

    private static void prune(ArrayDeque<Long> values, long now, long window) {
        while (!values.isEmpty() && now - values.peekFirst() > window) values.removeFirst();
    }

    void clear() {
        snaps.clear();
        reversals.clear();
        initialized = false;
        quiet = stopped = 0;
        previousTarget = pendingTarget = -1;
        yawSpeed = pitchSpeed = 0D;
        pendingAt = at = 0L;
    }
}
