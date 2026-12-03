package dev.myah.ui;

import dev.myah.render.RenderPrimitives;
import java.util.LinkedHashMap;
import java.util.Map;

/** The Rocket palette shared by every custom screen; scripts may register more. */
public final class UiTheme {
    public static float WINDOW_RADIUS = 9F;
    public static float CONTROL_RADIUS = 4F;
    public static final float BORDER_WIDTH = .5F;
    public static int WINDOW = 0xF515171C;
    public static int SIDEBAR = 0xF7111317;
    public static int PANEL = 0xFF1B1E24;
    public static int ELEVATED = 0xFF20242B;
    public static int HOVER = 0xFF272C34;
    public static int SELECTED = 0xFF2B3038;
    public static int BORDER = 0xFF30343C;
    public static int DIVIDER = 0xFF292D34;
    public static int TEXT = 0xFFF2F3F5;
    public static int MUTED = 0xFFAEB3BB;
    public static int DIM = 0xFF777D87;
    public static int ACCENT = 0xFF8F9EAE;
    public static int DISABLED = 0xFF4D535D;
    private static final Map<String, ThemePalette> PALETTES = new LinkedHashMap<String, ThemePalette>();
    private static ThemePalette active;

    static {
        // Flagship palette: neutral (not blue-tinted) blacks with the pink from Myah's logo.
        register(new ThemePalette("Rocket", 10F, 6F, 0xF6111113, 0xF80D0D0F, 0xFF161618,
            0xFF1B1B1E, 0xFF232326, 0xFF29292D, 0xFF2B2B2F, 0xFF202023, 0xFFF3F1F2,
            0xFFB3AEB1, 0xFF7A7579, 0xFFF28BAE, 0xFF3B393D));
        activate("Rocket");
    }

    private UiTheme() { }

    public static synchronized void register(ThemePalette palette) {
        if (palette == null || palette.id == null || !palette.id.matches("[A-Za-z0-9_-]{1,32}")) throw new IllegalArgumentException("Invalid theme palette");
        PALETTES.put(palette.id.toLowerCase(java.util.Locale.ROOT), palette);
    }

    public static synchronized boolean activate(String id) {
        ThemePalette palette = PALETTES.get((id == null ? "" : id).toLowerCase(java.util.Locale.ROOT));
        if (palette == null) palette = PALETTES.get("rocket");
        active = palette;
        WINDOW_RADIUS = palette.windowRadius; CONTROL_RADIUS = palette.controlRadius;
        WINDOW = palette.window; SIDEBAR = palette.sidebar; PANEL = palette.panel; ELEVATED = palette.elevated;
        HOVER = palette.hover; SELECTED = palette.selected; BORDER = palette.border; DIVIDER = palette.divider;
        TEXT = palette.text; MUTED = palette.muted; DIM = palette.dim; ACCENT = palette.accent; DISABLED = palette.disabled;
        return PALETTES.containsKey((id == null ? "" : id).toLowerCase(java.util.Locale.ROOT));
    }

    public static synchronized ThemePalette current() { return active; }


    /** Accent at a low alpha, for selection washes and focus fills. */
    public static int accentSoft() { return RenderPrimitives.withAlpha(ACCENT, 0x24); }

    /** Readable text colour for content placed on a solid accent fill. */
    public static int onAccent() {
        int r = ACCENT >>> 16 & 255, g = ACCENT >>> 8 & 255, b = ACCENT & 255;
        return (r * 299 + g * 587 + b * 114) / 1000 > 150 ? 0xFF1C1015 : 0xFFFFFFFF;
    }

    /** Accent tuned for text placed on dark surfaces. */
    public static int accentText() { return RenderPrimitives.mix(ACCENT, 0xFFFFFFFF, .1F); }

    /** Filled accent call-to-action surface. */
    public static void primary(float x, float y, float width, float height, float radius, boolean hovered) {
        int fill = hovered ? RenderPrimitives.mix(ACCENT, 0xFFFFFFFF, .1F) : ACCENT;
        RenderPrimitives.roundedRect(x, y, width, height, radius, fill);
    }

    /** Hairline accent ring drawn around focused inputs. */
    public static void focusRing(float x, float y, float width, float height, float radius) {
        RenderPrimitives.roundedRect(x - 1F, y - 1F, width + 2F, height + 2F, radius + 1F,
            RenderPrimitives.withAlpha(ACCENT, 0xB0));
    }

    public static void window(float x, float y, float width, float height) {
        RenderPrimitives.shadow(x, y, width, height, WINDOW_RADIUS);
        panel(x, y, width, height, WINDOW_RADIUS, WINDOW);
        // Faint top sheen gives the surface a little depth without a visible gradient band.
        float inset = Math.max(WINDOW_RADIUS, 6F);
        RenderPrimitives.rect(x + inset, y + BORDER_WIDTH, width - inset * 2F, .5F, 0x14FFFFFF);
    }

    /** Small uppercase field label used above inputs. */
    public static void fieldLabel(dev.myah.render.font.FontManager fonts, String label, float x, float y) {
        fonts.medium(7.5F).draw(label.toUpperCase(java.util.Locale.ROOT), x, y, DIM);
    }

    public static void panel(float x, float y, float width, float height, float radius, int fill) {
        RenderPrimitives.roundedRect(x, y, width, height, radius, BORDER);
        RenderPrimitives.roundedRect(x + BORDER_WIDTH, y + BORDER_WIDTH, width - BORDER_WIDTH * 2F, height - BORDER_WIDTH * 2F, Math.max(0F, radius - BORDER_WIDTH), fill);
    }

    public static void control(float x, float y, float width, float height, float radius, boolean hovered) {
        control(x, y, width, height, radius, hovered, false);
    }

    public static void control(float x, float y, float width, float height, float radius, boolean hovered, boolean selected) {
        panel(x, y, width, height, radius, selected ? SELECTED : hovered ? HOVER : ELEVATED);
    }

    public static void divider(float x, float y, float width) {
        RenderPrimitives.roundedRect(x, y, width, 1F, 0F, DIVIDER);
    }

    public static void dividerVertical(float x, float y, float height) {
        RenderPrimitives.roundedRect(x, y, 1F, height, 0F, DIVIDER);
    }
}
