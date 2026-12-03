package dev.myah.ui.component;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import java.util.function.Consumer;
import org.lwjgl.input.Keyboard;

/** Keybind row: label on the left, key-cap style chip on the right. */
public final class Keybind extends UiComponent {
    private final FontManager fonts;
    private final String label;
    private final Consumer<Integer> onChanged;
    private int key;
    private boolean listening;

    public Keybind(FontManager fonts, int key) { this(fonts, "", key, value -> { }); }

    public Keybind(FontManager fonts, String label, int key, Consumer<Integer> onChanged) {
        this.fonts = fonts;
        this.label = label;
        this.key = key;
        this.onChanged = onChanged;
    }

    @Override public void render(int mx, int my, float pt) {
        boolean hovered = contains(mx, my);
        float radius = UiTheme.CONTROL_RADIUS;
        UiTheme.control(x, y, width, height, radius, hovered);
        QuicksandFontRenderer text = fonts.regular(10.5F);
        QuicksandFontRenderer chip = fonts.medium(9.5F);
        float centerY = y + height / 2F;
        if (!label.isEmpty()) text.draw(label, x + 12F, centerY - text.opticalCenterY("Ag"), UiTheme.TEXT);
        String value = listening ? "Press a key…" : Keyboard.getKeyName(key);
        float chipWidth = chip.width(value) + 14F;
        float chipX = label.isEmpty() ? x + (width - chipWidth) / 2F : x + width - chipWidth - 7F;
        float chipY = centerY - 8F;
        if (listening) UiTheme.focusRing(chipX, chipY, chipWidth, 16F, 4F);
        UiTheme.panel(chipX, chipY, chipWidth, 16F, 4F, listening ? UiTheme.SELECTED : UiTheme.PANEL);
        chip.drawCentered(value, chipX + chipWidth / 2F, centerY, listening ? UiTheme.accentText() : UiTheme.TEXT);
    }

    @Override public boolean mouseClicked(int mx, int my, int b) {
        if (b == 0 && contains(mx, my)) { listening = true; return true; }
        return false;
    }

    @Override public boolean keyTyped(char c, int code) {
        if (!listening) return false;
        key = code;
        listening = false;
        onChanged.accept(code);
        return true;
    }
}
