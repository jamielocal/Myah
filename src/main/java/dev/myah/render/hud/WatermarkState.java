package dev.myah.render.hud;

/** The original island's damped spring sizing and local milk timer. */
public final class WatermarkState {
    private float width, height, widthVelocity, heightVelocity;
    private long milkUntil;

    public void animate(float targetWidth, float targetHeight, float dt) {
        dt = Math.max(0F, Math.min(.05F, Float.isFinite(dt) ? dt : 0F));
        if (width <= 0F) { width = targetWidth; height = targetHeight; return; }
        float damping = (float) Math.exp(-20F * dt);
        widthVelocity = widthVelocity * damping + (targetWidth - width) * 170F * dt;
        heightVelocity = heightVelocity * damping + (targetHeight - height) * 170F * dt;
        width = Math.max(1F, width + widthVelocity * dt);
        height = Math.max(1F, height + heightVelocity * dt);
    }

    public float width() { return width; }
    public float height() { return height; }
    public void consumedMilk(long now) { milkUntil = now + 30000L; }
    public int milkSeconds(long now) { return (int) Math.max(0L, (milkUntil - now + 999L) / 1000L); }
    public void clearMilk() { milkUntil = 0L; }
    public void clear() { clearMilk(); width = height = widthVelocity = heightVelocity = 0F; }
}
