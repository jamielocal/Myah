package dev.myah.ui.clickgui.component.setting;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.input.InputBinding;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import org.lwjgl.input.Keyboard;

public final class KeybindSettingComponent extends SettingComponent {
    private final QuicksandFontRenderer font;
    private final QuicksandFontRenderer valueFont;
    private final IntSupplier getter;
    private final Consumer<Integer> setter;
    private boolean listening;

    public KeybindSettingComponent(FontManager fonts, String label, IntSupplier getter, Consumer<Integer> setter) {
        super(label);
        this.font = fonts.regular(10F);
        this.valueFont = fonts.medium(9F);
        this.getter = getter;
        this.setter = setter;
    }

    @Override public float height() { return 30F; }

    @Override public void render(float mouseX, float mouseY) {
        ClickGuiRenderer.text(font, label, x + 10F, y + (height() - font.height()) / 2F, UiTheme.MUTED);
        String value = listening ? "..." : InputBinding.name(getter.getAsInt());
        float buttonWidth = buttonWidth(value);
        float buttonX = x + width - buttonWidth - 9F;
        boolean hovered = mouseX >= buttonX && mouseX <= buttonX + buttonWidth && mouseY >= y + 4F && mouseY <= y + height() - 4F;
        ClickGuiRenderer.card(buttonX, y + 5F, buttonWidth, height() - 10F, 5F,
            listening ? UiTheme.SELECTED : hovered ? UiTheme.HOVER : UiTheme.PANEL,
            listening ? UiTheme.ACCENT : UiTheme.BORDER);
        ClickGuiRenderer.text(valueFont, value, buttonX + (buttonWidth - valueFont.width(value)) / 2F,
            y + (height() - valueFont.height()) / 2F, listening || hovered ? UiTheme.TEXT : UiTheme.MUTED);
    }

    @Override public boolean mouseClicked(float mouseX, float mouseY, int button) {
        if (listening) {
            setter.accept(InputBinding.mouse(button));
            listening = false;
            return true;
        }
        String value = InputBinding.name(getter.getAsInt());
        float buttonWidth = buttonWidth(value);
        float buttonX = x + width - buttonWidth - 9F;
        if (button != 0 || mouseX < buttonX || mouseX > buttonX + buttonWidth
            || mouseY < y + 4F || mouseY > y + height() - 4F) return false;
        listening = true;
        return true;
    }

    @Override public boolean keyTyped(char character, int keyCode) {
        if (!listening) return false;
        if (keyCode == Keyboard.KEY_ESCAPE) {
            listening = false;
            return true;
        }
        if (keyCode == Keyboard.KEY_DELETE || keyCode == Keyboard.KEY_BACK) setter.accept(Keyboard.KEY_NONE);
        else setter.accept(keyCode);
        listening = false;
        return true;
    }

    @Override public void cancelCapture() { listening = false; }
    @Override public boolean hasPointerCapture() { return listening; }
    private float buttonWidth(String value) { return Math.max(50F, valueFont.width(value) + 18F); }
}
