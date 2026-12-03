package dev.myah.ui;

/** Immutable palette accepted by the small public Myah theming API. */
public final class ThemePalette {
    public final String id;
    public final float windowRadius, controlRadius;
    public final int window, sidebar, panel, elevated, hover, selected, border, divider, text, muted, dim, accent, disabled;

    public ThemePalette(String id, float windowRadius, float controlRadius, int window, int sidebar, int panel, int elevated,
                        int hover, int selected, int border, int divider, int text, int muted, int dim, int accent, int disabled) {
        this.id = id;
        this.windowRadius = windowRadius;
        this.controlRadius = controlRadius;
        this.window = window; this.sidebar = sidebar; this.panel = panel; this.elevated = elevated; this.hover = hover;
        this.selected = selected; this.border = border; this.divider = divider; this.text = text; this.muted = muted;
        this.dim = dim; this.accent = accent; this.disabled = disabled;
    }
}
