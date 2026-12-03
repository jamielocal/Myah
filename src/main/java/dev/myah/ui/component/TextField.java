package dev.myah.ui.component;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import org.lwjgl.input.Keyboard;

/** Single-line input with an accent focus ring and a blinking caret. */
public class TextField extends UiComponent {
    protected final FontManager fonts;
    protected String value = "";
    protected String hint;
    protected boolean focused;
    protected final boolean secret;

    public TextField(FontManager fonts, String hint, boolean secret) {
        this.fonts = fonts;
        this.hint = hint;
        this.secret = secret;
    }

    public void focus() { focused = true; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value == null ? "" : (secret ? value : value.trim()); }

    @Override public void render(int mouseX, int mouseY, float partialTicks) {
        boolean hovered = contains(mouseX, mouseY);
        float radius = UiTheme.CONTROL_RADIUS;
        if (focused) UiTheme.focusRing(x, y, width, height, radius);
        UiTheme.panel(x, y, width, height, radius, focused ? UiTheme.PANEL : hovered ? UiTheme.HOVER : UiTheme.ELEVATED);
        QuicksandFontRenderer font = fonts.regular(10.5F);
        float available = width - 24F;
        boolean empty = value.isEmpty();
        String display = empty ? fit(hint, font, available, true)
            : secret ? mask(font, available) : fit(value, font, available, false);
        float textY = y + height / 2F - font.opticalCenterY("Ag");
        font.draw(display, x + 12F, textY, empty ? UiTheme.DIM : UiTheme.TEXT);
        if (focused && (System.currentTimeMillis() / 530L) % 2L == 0L) {
            float caretX = x + 12F + (empty ? 0F : font.width(display)) + 1F;
            RenderPrimitives.rect(caretX, y + height / 2F - 6F, 1F, 12F, UiTheme.ACCENT);
        }
    }

    @Override public boolean mouseClicked(int mouseX, int mouseY, int button) {
        focused = contains(mouseX, mouseY);
        return focused;
    }

    @Override public boolean keyTyped(char c, int code) {
        if (!focused) return false;
        if (code == Keyboard.KEY_BACK) {
            if (!value.isEmpty()) value = value.substring(0, value.length() - 1);
            return true;
        }
        if (code == Keyboard.KEY_V && Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)) {
            try {
                String clip = (String) java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .getData(java.awt.datatransfer.DataFlavor.stringFlavor);
                setValue(value + clip);
            } catch (Exception ignored) { }
            return true;
        }
        if (c >= 32 && c != 127 && value.length() < 256) { value += c; return true; }
        return false;
    }

    private String mask(QuicksandFontRenderer font, float available) { return fit(maskedValue(value), font, available, false); }

    static String maskedValue(String value) {
        StringBuilder masked = new StringBuilder();
        for (int i = 0; i < value.length(); i++) masked.append('•');
        return masked.toString();
    }

    private static String fit(String value, QuicksandFontRenderer font, float available, boolean keepStart) {
        int start = 0, end = value.length();
        while (start < end && font.width(value.substring(start, end)) > available) {
            if (keepStart) end--; else start++;
        }
        return value.substring(start, end);
    }
}
