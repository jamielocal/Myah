package dev.myah.ui.clickgui.animation;

import java.util.concurrent.TimeUnit;

public final class Animation {
    private final long durationNanos;
    private final Easing easing;
    private float start;
    private float target;
    private float value;
    private long startedAtNanos;
    private boolean running;

    public Animation(float initialValue, long durationMillis, Easing easing) {
        if (durationMillis < 0L) throw new IllegalArgumentException("durationMillis must not be negative");
        if (easing == null) throw new NullPointerException("easing");
        this.durationNanos = TimeUnit.MILLISECONDS.toNanos(durationMillis);
        this.easing = easing;
        this.start = initialValue;
        this.target = initialValue;
        this.value = initialValue;
    }

    public Animation animateTo(float newTarget) {
        return animateTo(newTarget, System.nanoTime());
    }

    Animation animateTo(float newTarget, long nowNanos) {
        update(nowNanos);
        if (Float.compare(target, newTarget) == 0) return this;
        start = value;
        target = newTarget;
        startedAtNanos = nowNanos;
        running = durationNanos > 0L && Float.compare(start, target) != 0;
        if (!running) value = target;
        return this;
    }

    public float value() {
        return update(System.nanoTime());
    }

    float value(long nowNanos) {
        return update(nowNanos);
    }

    public Animation snap(float newValue) {
        start = newValue;
        target = newValue;
        value = newValue;
        running = false;
        return this;
    }

    public boolean finished() {
        return finished(System.nanoTime());
    }

    boolean finished(long nowNanos) {
        update(nowNanos);
        return !running;
    }

    private float update(long nowNanos) {
        if (!running) return value;
        long elapsedNanos = nowNanos - startedAtNanos;
        float progress = Math.max(0F, Math.min(1F, (float) ((double) elapsedNanos / durationNanos)));
        if (progress >= 1F) {
            value = target;
            running = false;
        } else {
            value = start + (target - start) * easing.apply(progress);
        }
        return value;
    }
}
