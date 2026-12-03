package dev.myah.ui.clickgui.component.setting;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ModeSettingComponent extends SettingComponent {
    private final QuicksandFontRenderer font;
    private final QuicksandFontRenderer valueFont;
    private final List<String> options;
    private final Supplier<String> getter;
    private final Consumer<String> setter;

    public ModeSettingComponent(FontManager fonts, String label, List<String> options,
                                Supplier<String> getter, Consumer<String> setter) {
        super(label);
        this.font = fonts.regular(10F);
        this.valueFont = fonts.medium(9F);
        this.options = options;
        this.getter = getter;
        this.setter = setter;
    }

    @Override public float height() { return 30F; }

    @Override public void render(float mouseX, float mouseY) {
        ClickGuiRenderer.text(font, label, x + 10F, y + (height() - font.height()) / 2F, UiTheme.MUTED);
        String value = getter.get();
        String shown = (value == null ? "-" : value) + "  \u203a";
        float boxWidth = valueBoxWidth(shown);
        boolean hovered = mouseX >= x + width - boxWidth - 8F && mouseX <= x + width - 8F
            && mouseY >= y + 4F && mouseY <= y + height() - 4F;
        ClickGuiRenderer.card(x + width - boxWidth - 8F, y + 5F, boxWidth, height() - 10F, 5F,
            hovered ? UiTheme.HOVER : UiTheme.PANEL, hovered ? ClickGuiRenderer.mix(UiTheme.BORDER, UiTheme.ACCENT, .5F) : UiTheme.BORDER);
        ClickGuiRenderer.text(valueFont, shown, x + width - valueFont.width(shown) - 16F,
            y + (height() - valueFont.height()) / 2F, hovered ? UiTheme.TEXT : UiTheme.MUTED);
    }

    @Override public boolean mouseClicked(float mouseX, float mouseY, int button) {
        String value = getter.get();
        String shown = (value == null ? "-" : value) + "  \u203a";
        float boxWidth = valueBoxWidth(shown);
        boolean hit = mouseX >= x + width - boxWidth - 8F && mouseX <= x + width - 8F && mouseY >= y + 4F && mouseY <= y + height() - 4F;
        if ((button != 0 && button != 1) || options.isEmpty() || !hit) return false;
        int index = options.indexOf(getter.get());
        if (index < 0) index = 0;
        index = (index + (button == 0 ? 1 : options.size() - 1)) % options.size();
        setter.accept(options.get(index));
        return true;
    }

    @Override public boolean matches(String query) {
        if (super.matches(query)) return true;
        for (String option : options) if (option.toLowerCase(Locale.ROOT).contains(query)) return true;
        return false;
    }

    private float valueBoxWidth(String shown) { return Math.max(68F, valueFont.width(shown) + 16F); }
}
