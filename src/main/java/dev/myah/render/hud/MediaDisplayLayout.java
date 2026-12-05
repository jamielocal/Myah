package dev.myah.render.hud;

import java.util.Locale;

/** Deterministic timing/layout math for the Media Display, kept free of GL so it can be unit tested. */
final class MediaDisplayLayout {
    /** Pause at each end of a marquee scroll, then glide at a readable speed. */
    static final long MARQUEE_PAUSE_MS = 1800L;
    static final float MARQUEE_SPEED = 24F; // px per second

    private MediaDisplayLayout() { }

    /** {@code m:ss}, or {@code h:mm:ss} for long media such as podcasts and streams. */
    static String clock(long millis) {
        long seconds = Math.max(0L, millis) / 1000L;
        if (seconds >= 3600L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L);
        }
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    /**
     * Horizontal scroll offset for text wider than its box: hold at the start, scroll to the end,
     * hold, then restart. Text that fits never moves.
     */
    static float marqueeOffset(float textWidth, float boxWidth, long elapsedMs) {
        float travel = textWidth - boxWidth;
        if (travel <= 0F || elapsedMs <= 0L) return 0F;
        long scrollMs = (long) (travel / MARQUEE_SPEED * 1000F);
        long cycle = MARQUEE_PAUSE_MS * 2L + scrollMs;
        long t = elapsedMs % cycle;
        if (t < MARQUEE_PAUSE_MS) return 0F;
        if (t < MARQUEE_PAUSE_MS + scrollMs) return (t - MARQUEE_PAUSE_MS) / 1000F * MARQUEE_SPEED;
        return travel;
    }

    /** 0..1 playback progress; unknown durations (live streams) report 0. */
    static float progress(long positionMs, long durationMs) {
        if (durationMs <= 0L) return 0F;
        return Math.max(0F, Math.min(1F, positionMs / (float) durationMs));
    }

    /** Equalizer bar height 0.25..1; playing bars bounce out of phase, paused bars rest low. */
    static float equalizer(int bar, long timeMs, boolean playing) {
        if (!playing) return .25F + .1F * (bar % 2);
        double phase = timeMs / 1000D * (5.3D + bar * 1.7D) + bar * 1.9D;
        return (float) (.25D + .75D * (.5D + .5D * Math.sin(phase)) * (.65D + .35D * Math.sin(phase * .37D + bar)));
    }

    /** Frame-rate independent smoothing factor for {@code Animation.approach}. */
    static float smoothing(long frameMs, float timeConstantMs) {
        if (frameMs <= 0L) return 0F;
        return (float) (1D - Math.exp(-Math.min(250L, frameMs) / (double) timeConstantMs));
    }

    /** Multiplies a colour's alpha by {@code amount} (0..1). */
    static int fade(int color, float amount) {
        int alpha = Math.round((color >>> 24) * Math.max(0F, Math.min(1F, amount)));
        return alpha << 24 | color & 0x00FFFFFF;
    }
}
