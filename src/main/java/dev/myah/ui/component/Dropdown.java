package dev.myah.ui.component;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Select box with a floating, shadowed option menu. */
public final class Dropdown extends UiComponent {
    private static final float MENU_GAP = 3F;
    private static final float OPTION_HEIGHT = 22F;
    private final FontManager fonts;
    private final List<String> options;
    private final Supplier<String> getter;
    private final Consumer<String> setter;
    private boolean open;

    public Dropdown(FontManager fonts, List<String> options, Supplier<String> getter, Consumer<String> setter) {
        this.fonts = fonts;
        this.options = options;
        this.getter = getter;
        this.setter = setter;
    }

    @Override public void render(int mouseX, int mouseY, float partialTicks) {
        QuicksandFontRenderer text = fonts.regular(10.5F);
        float radius = UiTheme.CONTROL_RADIUS;
        if (open) UiTheme.focusRing(x, y, width, height, radius);
        UiTheme.control(x, y, width, height, radius, contains(mouseX, mouseY));
        String value = getter.get();
        float centerY = y + height / 2F;
        text.draw(value, x + 12F, centerY - text.opticalCenterY("Ag"), UiTheme.TEXT);
        chevron(x + width - 17F, centerY, open, UiTheme.MUTED);
        if (!open) return;
        float menuY = y + height + MENU_GAP;
        float menuHeight = options.size() * OPTION_HEIGHT;
        RenderPrimitives.shadow(x, menuY, width, menuHeight, 7F);
        UiTheme.panel(x, menuY, width, menuHeight, 7F, UiTheme.PANEL);
        for (int index = 0; index < options.size(); index++) {
            float optionY = menuY + index * OPTION_HEIGHT;
            String option = options.get(index);
            boolean hovered = mouseX >= x && mouseX <= x + width && mouseY >= optionY && mouseY < optionY + OPTION_HEIGHT;
            boolean current = option.equals(value);
            if (current) RenderPrimitives.roundedRect(x + 3F, optionY + 1F, width - 6F, OPTION_HEIGHT - 2F, 5F, UiTheme.accentSoft());
            else if (hovered) RenderPrimitives.roundedRect(x + 3F, optionY + 1F, width - 6F, OPTION_HEIGHT - 2F, 5F, UiTheme.HOVER);
            text.draw(option, x + 10F, optionY + OPTION_HEIGHT / 2F - text.opticalCenterY("Ag"),
                current ? UiTheme.accentText() : UiTheme.TEXT);
            if (current) text.draw("✓", x + width - 18F, optionY + OPTION_HEIGHT / 2F - text.opticalCenterY("✓"),
                UiTheme.accentText());
        }
    }

    /** Small two-stroke chevron drawn from rectangles so it renders identically in every font. */
    static void chevron(float centerX, float centerY, boolean up, int color) {
        for (int i = 0; i < 4; i++) {
            float dy = up ? (i - 1.5F) : (1.5F - i);
            RenderPrimitives.roundedRect(centerX - 4F + i, centerY - dy - .75F, 1.5F, 1.5F, .5F, color);
            RenderPrimitives.roundedRect(centerX + 2.5F - i, centerY - dy - .75F, 1.5F, 1.5F, .5F, color);
        }
    }

    @Override public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return false;
        if (contains(mouseX, mouseY)) { open = !open; return true; }
        float menuY = y + height + MENU_GAP;
        if (open && mouseX >= x && mouseX <= x + width && mouseY >= menuY && mouseY < menuY + options.size() * OPTION_HEIGHT) {
            setter.accept(options.get((int) ((mouseY - menuY) / OPTION_HEIGHT)));
            open = false;
            return true;
        }
        open = false;
        return false;
    }
}
