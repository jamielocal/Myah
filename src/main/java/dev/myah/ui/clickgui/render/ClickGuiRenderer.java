package dev.myah.ui.clickgui.render;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.QuicksandFontRenderer;
import java.util.ArrayDeque;
import java.util.Deque;
import org.lwjgl.opengl.GL11;

/** Small state-safe facade for ClickGUI-local opacity, clipping, and color interpolation. */
public final class ClickGuiRenderer {
    private static final Deque<Rect> scissors = new ArrayDeque<Rect>();
    private static final Deque<Float> opacities = new ArrayDeque<Float>();
    private static float originX;
    private static float originY;
    private static float scale = 1F;
    private static float opacity = 1F;
    private static boolean active;

    private ClickGuiRenderer() { }

    public static void begin(float x, float y, float guiScale, float alpha) {
        if (active) throw new IllegalStateException("ClickGUI renderer is already active");
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_SCISSOR_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        active = true;
        originX = x;
        originY = y;
        scale = guiScale;
        opacity = clamp(alpha);
        scissors.clear();
        opacities.clear();
    }

    public static void end() {
        if (!active) return;
        try {
            scissors.clear();
            opacities.clear();
        } finally {
            try {
                GL11.glPopAttrib();
            } finally {
                active = false;
            }
        }
    }

    public static void pushOpacity(float multiplier) {
        opacities.push(opacity);
        opacity *= clamp(multiplier);
    }

    public static void popOpacity() {
        if (!opacities.isEmpty()) opacity = opacities.pop();
    }

    public static float currentOpacity() { return opacity; }

    public static void pushScissor(float x, float y, float width, float height) {
        Rect next = new Rect(originX + x * scale, originY + y * scale,
            Math.max(0F, width * scale), Math.max(0F, height * scale));
        if (!scissors.isEmpty()) next = next.intersect(scissors.peek());
        scissors.push(next);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        RenderPrimitives.scissor(next.x, next.y, next.width, next.height);
    }

    public static void popScissor() {
        if (scissors.isEmpty()) return;
        scissors.pop();
        if (scissors.isEmpty()) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        } else {
            Rect current = scissors.peek();
            RenderPrimitives.scissor(current.x, current.y, current.width, current.height);
        }
    }

    public static void rounded(float x, float y, float width, float height, float radius, int color) {
        RenderPrimitives.roundedRect(x, y, width, height, radius, alpha(color));
    }

    /** Rounded surface with a hairline border, matching the bordered cards used across the ClickGUI. */
    public static void card(float x, float y, float width, float height, float radius, int fill, int border) {
        float edge = dev.myah.ui.UiTheme.BORDER_WIDTH;
        rounded(x, y, width, height, radius, border);
        rounded(x + edge, y + edge, width - edge * 2F, height - edge * 2F, Math.max(0F, radius - edge), fill);
    }

    public static void rect(float x, float y, float width, float height, int color) {
        RenderPrimitives.rect(x, y, width, height, alpha(color));
    }

    public static void text(QuicksandFontRenderer font, String value, float x, float y, int color) {
        font.draw(value, x, y, alpha(color));
    }

    public static void shadow(float x, float y, float width, float height, float radius) {
        RenderPrimitives.softRect(x, y + 6F, width, height, radius, 18F, alpha(0x48000000));
    }

    public static int mix(int from, int to, float amount) {
        float value = clamp(amount);
        int a = channel(from, 24) + Math.round((channel(to, 24) - channel(from, 24)) * value);
        int r = channel(from, 16) + Math.round((channel(to, 16) - channel(from, 16)) * value);
        int g = channel(from, 8) + Math.round((channel(to, 8) - channel(from, 8)) * value);
        int b = channel(from, 0) + Math.round((channel(to, 0) - channel(from, 0)) * value);
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static int alpha(int color) {
        int source = color >>> 24;
        return Math.round(source * opacity) << 24 | color & 0x00FFFFFF;
    }

    private static int channel(int color, int shift) { return color >>> shift & 255; }
    private static float clamp(float value) { return Math.max(0F, Math.min(1F, value)); }

    private static final class Rect {
        private final float x;
        private final float y;
        private final float width;
        private final float height;

        private Rect(float x, float y, float width, float height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        private Rect intersect(Rect other) {
            float left = Math.max(x, other.x);
            float top = Math.max(y, other.y);
            float right = Math.min(x + width, other.x + other.width);
            float bottom = Math.min(y + height, other.y + other.height);
            return new Rect(left, top, Math.max(0F, right - left), Math.max(0F, bottom - top));
        }
    }
}
