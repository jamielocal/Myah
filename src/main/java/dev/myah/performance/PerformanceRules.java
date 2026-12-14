package dev.myah.performance;

/** Pure decisions for the Performance module, kept free of Minecraft types so they can be unit tested. */
public final class PerformanceRules {
    /** Slider maximum for render distances; at this value the limit is off (vanilla behaviour). */
    public static final int NO_DISTANCE_LIMIT = 128;
    /** Vanilla only draws name tags within 64 blocks, so 64 means "vanilla". */
    public static final int VANILLA_NAME_TAG_DISTANCE = 64;
    /** Vanilla caps each particle list at 4000; this value means "no extra cap". */
    public static final int VANILLA_PARTICLE_CAP = 4000;
    public static final int MINIMIZED_FPS = 5;

    public enum Kind { PLAYER, BOSS, ARMOR_STAND, MOB }

    private PerformanceRules() { }

    /**
     * Whether to skip rendering an entity's model. Players and bosses (which drive the boss bar) are never
     * skipped; invisible armor stands without a visible name render nothing useful and are always skipped
     * when that option is on.
     */
    public static boolean skipModel(Kind kind, double distanceSq, int mobDistance, int armorStandDistance,
                                    boolean hideHiddenStands, boolean hiddenNamelessStand) {
        if (kind == Kind.PLAYER || kind == Kind.BOSS) return false;
        if (kind == Kind.ARMOR_STAND) {
            if (hideHiddenStands && hiddenNamelessStand) return true;
            return beyond(distanceSq, armorStandDistance);
        }
        return beyond(distanceSq, mobDistance);
    }

    /** Whether to skip an entity's name tag. 64+ keeps vanilla's own limit. */
    public static boolean skipNameTag(double distanceSq, int nameTagDistance) {
        return nameTagDistance < VANILLA_NAME_TAG_DISTANCE && distanceSq > (double) nameTagDistance * nameTagDistance;
    }

    /** Frame cap while the window is unfocused or minimised; 0 means no extra cap. */
    public static int frameCap(boolean visible, boolean active, int unfocusedFps) {
        if (!visible) return MINIMIZED_FPS;
        return active ? 0 : unfocusedFps;
    }

    /** Nanoseconds to wait so frames are at least 1/fps apart; never more than one frame period. */
    public static long frameWaitNanos(long lastFrameNanos, long nowNanos, int fps) {
        if (fps <= 0 || lastFrameNanos == 0L) return 0L;
        long period = 1_000_000_000L / fps;
        return Math.max(0L, Math.min(period, lastFrameNanos + period - nowNanos));
    }

    /** How many of the oldest particles to drop from a list of {@code size}. */
    public static int particleExcess(int size, int cap) {
        return cap >= VANILLA_PARTICLE_CAP ? 0 : Math.max(0, size - cap);
    }

    private static boolean beyond(double distanceSq, int limit) {
        return limit < NO_DISTANCE_LIMIT && distanceSq > (double) limit * limit;
    }
}
