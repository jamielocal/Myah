package dev.myah.ui.clickgui.component.setting;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.lwjgl.input.Keyboard;

public final class TextSettingComponent extends SettingComponent {
    private final QuicksandFontRenderer font;
    private final QuicksandFontRenderer valueFont;
    private final Supplier<String> getter;
    private final Consumer<String> setter;
    private final int maxLength;
    private final Predicate<Character> acceptedCharacter;
    private boolean editing;
    private String value = "";

    public TextSettingComponent(FontManager fonts, String label, Supplier<String> getter, Consumer<String> setter) {
        this(fonts, label, getter, setter, 16, new Predicate<Character>() {
            @Override public boolean test(Character value) { return Character.isLetterOrDigit(value) || value == '_'; }
        });
    }

    public TextSettingComponent(FontManager fonts, String label, Supplier<String> getter, Consumer<String> setter,
                                int maxLength, Predicate<Character> acceptedCharacter) {
        super(label);
        this.font = fonts.regular(10F);
        this.valueFont = fonts.regular(9F);
        this.getter = getter;
        this.setter = setter;
        this.maxLength = maxLength;
        this.acceptedCharacter = acceptedCharacter;
    }

    @Override public float height() { return 30F; }

    @Override public void render(float mouseX, float mouseY) {
        ClickGuiRenderer.text(font, label, x + 10F, y + (height() - font.height()) / 2F, UiTheme.MUTED);
        String shown = editing ? value : getter.get();
        float boxWidth = Math.max(82F, valueFont.width(shown) + 18F);
        float boxX = x + width - boxWidth - 8F;
        ClickGuiRenderer.card(boxX, y + 5F, boxWidth, height() - 10F, 5F,
            editing ? UiTheme.ELEVATED : UiTheme.PANEL, editing ? UiTheme.ACCENT : UiTheme.BORDER);
        ClickGuiRenderer.text(valueFont, shown, boxX + 9F, y + (height() - valueFont.height()) / 2F,
            editing ? UiTheme.TEXT : UiTheme.MUTED);
    }

    @Override public boolean mouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0 || !contains(mouseX, mouseY)) return false;
        editing = true;
        value = getter.get() == null ? "" : getter.get();
        return true;
    }

    @Override public boolean keyTyped(char character, int keyCode) {
        if (!editing) return false;
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN) {
            editing = false;
            return true;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (!value.isEmpty()) value = value.substring(0, value.length() - 1);
        } else if (acceptedCharacter.test(character) && value.length() < maxLength) {
            value += character;
        } else {
            return true;
        }
        setter.accept(value);
        return true;
    }

    @Override public void cancelCapture() { editing = false; }
}
