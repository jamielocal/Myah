package dev.myah.render.hud;

/** Screen-space bounds shared by HUD drawing and dragging, including scaled panel dimensions. */
public final class HudBounds {
    public final float x, y, width, height;

    public HudBounds(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public static HudBounds place(float normalizedX, float normalizedY, float width, float height,
                                  int screenWidth, int screenHeight) {
        return new HudBounds(clamp(normalizedX * screenWidth, width, screenWidth),
            clamp(normalizedY * screenHeight, height, screenHeight), width, height);
    }

    public HudBounds move(float x, float y, int screenWidth, int screenHeight) {
        return new HudBounds(clamp(x, width, screenWidth), clamp(y, height, screenHeight), width, height);
    }

    public boolean contains(float mouseX, float mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    public float normalizedX(int screenWidth) { return x / Math.max(1, screenWidth); }
    public float normalizedY(int screenHeight) { return y / Math.max(1, screenHeight); }

    private static float clamp(float value, float size, int screenSize) {
        return Math.max(4F, Math.min(screenSize - size - 4F, Float.isFinite(value) ? value : 4F));
    }
}
