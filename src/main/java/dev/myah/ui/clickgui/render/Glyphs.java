package dev.myah.ui.clickgui.render;

/** Vector glyphs composed from the shared rounded primitives so icons stay crisp at any window scale. */
public final class Glyphs {
    private Glyphs() { }

    /** Chevron pointing down, or up when {@code flipped}. {@code size} is the half width of the arms. */
    public static void chevron(float centerX, float centerY, float size, boolean flipped, float weight, int color) {
        int steps = Math.max(2, Math.round(size));
        for (int index = 0; index < steps; index++) {
            float travel = flipped ? steps - 1 - index : index;
            float y = centerY - steps / 2F + travel;
            ClickGuiRenderer.rounded(centerX - steps + index, y, weight, weight, weight / 2F, color);
            ClickGuiRenderer.rounded(centerX + steps - index - weight, y, weight, weight, weight / 2F, color);
        }
    }

    /** Left pointing arrow with a short shaft, used by the page back control. */
    public static void backArrow(float centerX, float centerY, float size, int color) {
        int steps = Math.max(2, Math.round(size));
        for (int index = 0; index < steps; index++) {
            float x = centerX - size / 2F + index;
            ClickGuiRenderer.rounded(x, centerY - steps + index, 1.3F, 1.3F, .65F, color);
            ClickGuiRenderer.rounded(x, centerY + steps - index - 1.3F, 1.3F, 1.3F, .65F, color);
        }
        ClickGuiRenderer.rounded(centerX - size / 2F, centerY - .65F, size * 1.6F, 1.3F, .65F, color);
    }

    /** Three stacked bars, the rail icon for the module list. */
    public static void listIcon(float x, float y, float size, int color) {
        float bar = Math.max(1.6F, size / 7F);
        float gap = (size - bar * 3F) / 2F;
        for (int index = 0; index < 3; index++) {
            float width = index == 2 ? size * .62F : size;
            ClickGuiRenderer.rounded(x, y + index * (bar + gap), width, bar, bar / 2F, color);
        }
    }

    /** Toothed ring approximating a settings cog. {@code hollow} is painted into the ring centre. */
    public static void gearIcon(float centerX, float centerY, float size, int color, int hollow) {
        float radius = size / 2F;
        float tooth = Math.max(1.8F, size / 5F);
        for (int index = 0; index < 4; index++) {
            boolean horizontal = index % 2 == 0;
            float offset = index < 2 ? -radius - tooth * .35F : radius - tooth * .65F;
            float toothX = centerX + (horizontal ? offset : -tooth / 2F);
            float toothY = centerY + (horizontal ? -tooth / 2F : offset);
            ClickGuiRenderer.rounded(toothX, toothY, horizontal ? tooth : tooth, tooth, tooth / 3F, color);
        }
        ClickGuiRenderer.rounded(centerX - radius, centerY - radius, size, size, radius, color);
        float inner = size - Math.max(2F, size / 3.4F);
        ClickGuiRenderer.rounded(centerX - inner / 2F, centerY - inner / 2F, inner, inner, inner / 2F, hollow);
    }

    /** Pill switch centred on a point; {@code progress} animates from off (0) to on (1). */
    public static void toggleSwitch(float centerX, float centerY, float height, float progress, boolean hovered) {
        float width = height * 1.8F;
        float x = centerX - width / 2F;
        float y = centerY - height / 2F;
        int idle = hovered ? ClickGuiRenderer.mix(dev.myah.ui.UiTheme.DISABLED, dev.myah.ui.UiTheme.MUTED, .25F)
            : dev.myah.ui.UiTheme.DISABLED;
        ClickGuiRenderer.rounded(x, y, width, height, height / 2F,
            ClickGuiRenderer.mix(idle, dev.myah.ui.UiTheme.ACCENT, progress));
        float knob = height - 4F;
        float knobX = x + 2F + (width - knob - 4F) * progress;
        ClickGuiRenderer.rounded(knobX, y + 2F, knob, knob, knob / 2F, ClickGuiRenderer.mix(0xFFC9CCD3, 0xFFFFFFFF, progress));
    }

    /** Small check mark drawn from dots, for checkboxes. */
    public static void check(float x, float y, float size, int color) {
        float w = Math.max(1.3F, size / 6F);
        int shortArm = Math.max(2, Math.round(size * .35F));
        int longArm = Math.max(3, Math.round(size * .65F));
        for (int i = 0; i < shortArm; i++) ClickGuiRenderer.rounded(x + i, y + size * .45F + i, w, w, w / 2F, color);
        for (int i = 0; i < longArm; i++) ClickGuiRenderer.rounded(x + shortArm + i, y + size * .45F + shortArm - 1F - i, w, w, w / 2F, color);
    }

    /** Filled circle, used for status pips. */
    public static void dot(float centerX, float centerY, float diameter, int color) {
        ClickGuiRenderer.rounded(centerX - diameter / 2F, centerY - diameter / 2F, diameter, diameter, diameter / 2F, color);
    }

    /** Magnifier drawn from a ring and a diagonal handle. */
    public static void searchIcon(float centerX, float centerY, float size, int color, int hollow) {
        float radius = size / 2F;
        ClickGuiRenderer.rounded(centerX - radius, centerY - radius, size, size, radius, color);
        float inner = size - 2.2F;
        ClickGuiRenderer.rounded(centerX - inner / 2F, centerY - inner / 2F, inner, inner, inner / 2F, hollow);
        for (int index = 0; index < 3; index++) {
            ClickGuiRenderer.rounded(centerX + radius - 1F + index * .8F, centerY + radius - 1F + index * .8F,
                1.4F, 1.4F, .7F, color);
        }
    }
}
