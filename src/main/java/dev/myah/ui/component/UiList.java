package dev.myah.ui.component;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Simple selectable list with hover and accent selection states. */
public final class UiList extends UiComponent {
    private static final float ROW = 20F;
    private final FontManager fonts;
    private final List<String> items = new ArrayList<String>();
    private final Consumer<String> select;
    private int selected = -1;

    public UiList(FontManager fonts, Consumer<String> select) { this.fonts = fonts; this.select = select; }

    public void setItems(List<String> values) {
        items.clear();
        items.addAll(values);
        if (selected >= items.size()) selected = -1;
    }

    @Override public void render(int mouseX, int mouseY, float partialTicks) {
        UiTheme.panel(x, y, width, height, 7F, UiTheme.PANEL);
        int shown = Math.min(items.size(), (int) (height / ROW));
        QuicksandFontRenderer textFont = fonts.regular(10.5F);
        for (int i = 0; i < shown; i++) {
            float itemY = y + 2F + i * ROW;
            boolean hovered = mouseX >= x && mouseX <= x + width && mouseY >= itemY && mouseY < itemY + ROW;
            if (i == selected) RenderPrimitives.roundedRect(x + 3F, itemY, width - 6F, ROW - 2F, 5F, UiTheme.accentSoft());
            else if (hovered) RenderPrimitives.roundedRect(x + 3F, itemY, width - 6F, ROW - 2F, 5F, UiTheme.HOVER);
            textFont.drawCentered(items.get(i), x + width / 2F, itemY + (ROW - 2F) / 2F,
                i == selected ? UiTheme.accentText() : UiTheme.TEXT);
        }
    }

    @Override public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || !contains(mouseX, mouseY)) return false;
        int index = (int) ((mouseY - y) / ROW);
        if (index >= 0 && index < items.size()) { selected = index; select.accept(items.get(index)); }
        return true;
    }
}
