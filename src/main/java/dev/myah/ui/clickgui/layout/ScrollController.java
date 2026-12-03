package dev.myah.ui.clickgui.layout;

public final class ScrollController {
    private static final float WHEEL_SCALE = 1F / 3F;
    private static final float RESPONSE_PER_SECOND = 18F;
    private static final float MAX_DELTA_SECONDS = .05F;
    private float offset;
    private float target;
    private float maximum;
    private long lastUpdateNanos;
    private boolean initialized;

    public void wheel(int wheelDelta) {
        target = clamp(target - wheelDelta * WHEEL_SCALE, 0F, maximum);
    }

    public float update(float contentHeight, float viewportHeight) {
        return update(contentHeight, viewportHeight, System.nanoTime());
    }

    float update(float contentHeight, float viewportHeight, long nowNanos) {
        maximum = Math.max(contentHeight - viewportHeight, 0F);
        target = clamp(target, 0F, maximum);
        offset = clamp(offset, 0F, maximum);
        if (!initialized) {
            initialized = true;
            lastUpdateNanos = nowNanos;
            return offset;
        }

        float deltaSeconds = clamp((nowNanos - lastUpdateNanos) / 1_000_000_000F, 0F, MAX_DELTA_SECONDS);
        lastUpdateNanos = nowNanos;
        offset += (target - offset) * (1F - (float) Math.exp(-RESPONSE_PER_SECOND * deltaSeconds));
        if (Math.abs(target - offset) < .01F) offset = target;
        return offset;
    }

    public float offset() {
        return offset;
    }

    public float target() {
        return target;
    }

    public float maximum() {
        return maximum;
    }

    public void reset() {
        offset = 0F;
        target = 0F;
        maximum = 0F;
        initialized = false;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
