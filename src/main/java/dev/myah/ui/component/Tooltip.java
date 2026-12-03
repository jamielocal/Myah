package dev.myah.ui.component;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;

/** Floating hint bubble. */
public final class Tooltip {
    private Tooltip() { }

    public static void draw(FontManager fonts, String text, int x, int y) {
        QuicksandFontRenderer font = fonts.regular(10F);
        float w = font.width(text) + 14F;
        float h = 20F;
        RenderPrimitives.shadow(x, y, w, h, 6F);
        UiTheme.panel(x, y, w, h, 6F, UiTheme.ELEVATED);
        font.draw(text, x + 7F, y + h / 2F - font.opticalCenterY("Ag"), UiTheme.TEXT);
    }
}
