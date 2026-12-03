package dev.myah.ui.component;

import dev.myah.render.Animation;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import java.util.function.BooleanSupplier;

/** Rounded button with three looks: secondary (default), primary accent fill, and quiet ghost. */
public final class Button extends UiComponent {
    public enum Style { SECONDARY, PRIMARY, GHOST, DANGER }

    private final FontManager fonts;
    private final String label;
    private final Runnable action;
    private final BooleanSupplier selected;
    private final Animation hover = new Animation(0);
    private Style style = Style.SECONDARY;

    public Button(FontManager fonts, String label, Runnable action) { this(fonts, label, action, () -> false); }

    public Button(FontManager fonts, String label, Runnable action, BooleanSupplier selected) {
        this.fonts = fonts;
        this.label = label;
        this.action = action;
        this.selected = selected;
    }

    public Button style(Style value) { style = value == null ? Style.SECONDARY : value; return this; }
    public Button primary() { return style(Style.PRIMARY); }
    public Button ghost() { return style(Style.GHOST); }
    public Button danger() { return style(Style.DANGER); }

    @Override public void render(int mouseX, int mouseY, float partialTicks) {
        boolean hovered = contains(mouseX, mouseY);
        boolean active = selected.getAsBoolean();
        float h = hover.approach(hovered ? 1F : 0F, .3F);
        float radius = UiTheme.CONTROL_RADIUS;
        QuicksandFontRenderer textFont = style == Style.PRIMARY || active ? fonts.medium(10.5F) : fonts.regular(10.5F);
        int textColor;
        switch (style) {
            case PRIMARY:
                UiTheme.primary(x, y, width, height, radius, hovered);
                textColor = UiTheme.onAccent();
                break;
            case DANGER: {
                int red = 0xFFE5484D;
                RenderPrimitives.roundedRect(x, y, width, height, radius,
                    RenderPrimitives.withAlpha(red, 0x26 + Math.round(0x22 * h)));
                textColor = RenderPrimitives.mix(red, 0xFFFFFFFF, .35F);
                break;
            }
            case GHOST:
                if (h > .01F || active) RenderPrimitives.roundedRect(x, y, width, height, radius,
                    active ? UiTheme.accentSoft() : RenderPrimitives.withAlpha(UiTheme.HOVER, Math.round(255 * h)));
                textColor = active ? UiTheme.accentText() : RenderPrimitives.mix(UiTheme.MUTED, UiTheme.TEXT, h);
                break;
            default:
                if (active) {
                    UiTheme.panel(x, y, width, height, radius, UiTheme.SELECTED);
                    RenderPrimitives.roundedRect(x + .5F, y + .5F, width - 1F, height - 1F, radius, UiTheme.accentSoft());
                    textColor = UiTheme.accentText();
                } else {
                    UiTheme.panel(x, y, width, height, radius, RenderPrimitives.mix(UiTheme.ELEVATED, UiTheme.HOVER, h));
                    textColor = RenderPrimitives.mix(UiTheme.MUTED, UiTheme.TEXT, .55F + .45F * h);
                }
        }
        textFont.drawCentered(label, x + width / 2F, y + height / 2F, textColor);
    }

    @Override public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && contains(mouseX, mouseY)) { action.run(); return true; }
        return false;
    }
}
