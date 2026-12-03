package dev.myah.ui.clickgui.component.setting;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.util.List;
import java.util.Locale;

public final class MultiSelectSettingComponent extends SettingComponent {
    private float headerHeight() { return 30F; }
    private float optionHeight() { return 21F; }
    private final QuicksandFontRenderer font;
    private final QuicksandFontRenderer valueFont;
    private final List<String> options;
    private final List<String> selected;
    private final Runnable onChanged;
    private boolean open;

    public MultiSelectSettingComponent(FontManager fonts, String label, List<String> options,
                                       List<String> selected, Runnable onChanged) {
        super(label);
        this.font = fonts.regular(10F);
        this.valueFont = fonts.regular(9F);
        this.options = options;
        this.selected = selected;
        this.onChanged = onChanged;
    }

    @Override public float height() { return headerHeight() + (open ? optionHeight() * options.size() : 0F); }

    @Override public void render(float mouseX, float mouseY) {
        ClickGuiRenderer.text(font, label, x + 10F, y + (headerHeight() - font.height()) / 2F, UiTheme.MUTED);
        String summary = selected.size() + " selected";
        ClickGuiRenderer.text(valueFont, summary, x + width - valueFont.width(summary) - 24F,
            y + (headerHeight() - valueFont.height()) / 2F, UiTheme.MUTED);
        dev.myah.ui.clickgui.render.Glyphs.chevron(x + width - 14F, y + headerHeight() / 2F, 3F, open, 1.2F, UiTheme.DIM);
        float revealed = height() - headerHeight();
        if (revealed <= .5F) return;
        ClickGuiRenderer.pushScissor(x, y + headerHeight(), width, revealed);
        try {
            for (int index = 0; index < options.size(); index++) {
                float optionY = y + headerHeight() + index * optionHeight();
                String option = options.get(index);
                boolean hovered = mouseX >= x + 8F && mouseX <= x + width - 8F
                    && mouseY >= optionY && mouseY <= optionY + optionHeight();
                if (hovered) ClickGuiRenderer.rounded(x + 7F, optionY + 1F, width - 14F, optionHeight() - 2F, 3F, UiTheme.HOVER);
                boolean checked = selected.contains(option);
                float box = 10F;
                float boxY = optionY + (optionHeight() - box) / 2F;
                if (checked) ClickGuiRenderer.rounded(x + 13F, boxY, box, box, 3F, UiTheme.ACCENT);
                else ClickGuiRenderer.card(x + 13F, boxY, box, box, 3F, UiTheme.PANEL, UiTheme.MUTED & 0x80FFFFFF);
                if (checked) dev.myah.ui.clickgui.render.Glyphs.check(x + 14.5F, boxY + 1F, 7F, 0xFFFFFFFF);
                ClickGuiRenderer.text(valueFont, option, x + 29F,
                    optionY + (optionHeight() - valueFont.height()) / 2F, checked ? UiTheme.TEXT : UiTheme.MUTED);
            }
        } finally {
            ClickGuiRenderer.popScissor();
        }
    }

    @Override public boolean mouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0 || !visible()) return false;
        if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + headerHeight()) {
            open = !open;
            return true;
        }
        if (!open || mouseX < x + 8F || mouseX > x + width - 8F
            || mouseY < y + headerHeight() || mouseY > y + height()) return false;
        int index = (int) ((mouseY - y - headerHeight()) / optionHeight());
        if (index < 0 || index >= options.size()) return false;
        String toggled = options.get(index);
        if (selected.contains(toggled) && selectedOptions() <= 1) return true;
        if (!selected.remove(toggled)) selected.add(toggled);
        onChanged.run();
        return true;
    }

    @Override public boolean matches(String query) {
        if (super.matches(query)) return true;
        for (String option : options) if (option.toLowerCase(Locale.ROOT).contains(query)) return true;
        return false;
    }

    @Override public void cancelCapture() { open = false; }

    private int selectedOptions() {
        int count = 0;
        for (String option : options) if (selected.contains(option)) count++;
        return count;
    }
}
