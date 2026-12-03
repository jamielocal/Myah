package dev.myah.ui.clickgui.component;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import dev.myah.ui.clickgui.render.Glyphs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;

/** Native 1.8.9 text editing behavior with custom ClickGUI rendering. */
public final class SearchBox {
    private static final float TEXT_INSET = 27F;
    private static final float TRAILING_INSET = 10F;
    private final GuiTextField field;
    private final QuicksandFontRenderer font;
    private final QuicksandFontRenderer hintFont;
    private final Animation focus = new Animation(0F, 120L, Easing.CUBIC_OUT);
    private float x;
    private float y;
    private float width;
    private float height;
    private int displayStart;

    public SearchBox(FontManager fonts) {
        field = new GuiTextField(1782, Minecraft.getMinecraft().fontRendererObj, 0, 0, 1, 1);
        field.setMaxStringLength(64);
        field.setEnableBackgroundDrawing(false);
        field.setCanLoseFocus(true);
        font = fonts.regular(9.5F);
        hintFont = fonts.medium(7.5F);
    }

    public void bounds(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void update() { field.updateCursorCounter(); }
    public String text() { return field.getText(); }
    public boolean focused() { return field.isFocused(); }
    public void focus() { field.setFocused(true); field.setCursorPositionEnd(); }
    public void clear() { field.setText(""); displayStart = 0; field.setFocused(false); }

    public void render(float mouseX, float mouseY) {
        boolean hovered = contains(mouseX, mouseY);
        focus.animateTo(field.isFocused() ? 1F : hovered ? .55F : 0F);
        float progress = focus.value();
        float radius = Math.min(height / 2F, 8F);
        int surface = ClickGuiRenderer.mix(UiTheme.PANEL, UiTheme.ELEVATED, progress);
        int border = ClickGuiRenderer.mix(UiTheme.BORDER, UiTheme.ACCENT, field.isFocused() ? progress * .8F : 0F);
        ClickGuiRenderer.card(x, y, width, height, radius, surface, border);
        Glyphs.searchIcon(x + 15F, y + height / 2F, 7.5F,
            ClickGuiRenderer.mix(UiTheme.DIM, UiTheme.MUTED, progress), surface);

        String value = field.getText();
        float textX = x + TEXT_INSET;
        float textY = y + height / 2F - font.opticalCenterY("Ag");
        if (value.isEmpty()) {
            ClickGuiRenderer.text(font, "Search", textX, textY, UiTheme.DIM);
            if (!field.isFocused()) {
                String shortcut = "Ctrl F";
                float chipWidth = hintFont.width(shortcut) + 10F;
                float chipX = x + width - chipWidth - 6F;
                float chipY = y + (height - 14F) / 2F;
                ClickGuiRenderer.card(chipX, chipY, chipWidth, 14F, 4F, UiTheme.ELEVATED, UiTheme.BORDER);
                ClickGuiRenderer.text(hintFont, shortcut, chipX + 5F, y + height / 2F - hintFont.opticalCenterY("C"),
                    UiTheme.DIM);
            }
            return;
        }

        float available = width - TEXT_INSET - TRAILING_INSET;
        int cursor = field.getCursorPosition();
        displayStart = Math.min(displayStart, value.length());
        while (displayStart < cursor && font.width(value, displayStart, cursor) > available) displayStart++;
        while (displayStart > 0 && font.width(value, displayStart - 1, cursor) <= available) displayStart--;
        int end = displayStart;
        while (end < value.length() && font.width(value, displayStart, end + 1) <= available) end++;
        String visible = value.substring(displayStart, end);

        int selection = field.getSelectionEnd();
        int selectionStart = Math.max(displayStart, Math.min(cursor, selection));
        int selectionEnd = Math.min(end, Math.max(cursor, selection));
        if (selectionEnd > selectionStart) {
            float left = textX + font.width(value, displayStart, selectionStart);
            float right = textX + font.width(value, displayStart, selectionEnd);
            ClickGuiRenderer.rect(left, textY - 1F, right - left, font.height() + 2F,
                0x66000000 | UiTheme.ACCENT & 0x00FFFFFF);
        }
        ClickGuiRenderer.text(font, visible, textX, textY, UiTheme.TEXT);

        if (field.isFocused() && (System.currentTimeMillis() / 500L & 1L) == 0L && cursor >= displayStart && cursor <= end) {
            float cursorX = textX + font.width(value, displayStart, cursor);
            ClickGuiRenderer.rect(cursorX, textY - 1F, 1F, font.height() + 2F, UiTheme.ACCENT);
        }
    }

    public boolean mouseClicked(float mouseX, float mouseY, int button) {
        boolean inside = contains(mouseX, mouseY);
        if (button != 0) return false;
        field.setFocused(inside);
        if (!inside) return false;
        String value = field.getText();
        float relative = mouseX - x - TEXT_INSET;
        int cursor = displayStart;
        while (cursor < value.length()) {
            float midpoint = font.width(value, displayStart, cursor + 1)
                - font.width(String.valueOf(value.charAt(cursor))) / 2F;
            if (relative < midpoint) break;
            cursor++;
        }
        field.setCursorPosition(cursor);
        field.setSelectionPos(cursor);
        return true;
    }

    public boolean keyTyped(char character, int keyCode) {
        if (!field.isFocused() || !field.textboxKeyTyped(character, keyCode)) return false;
        if (!field.getText().isEmpty() && field.getText().trim().isEmpty()) field.setText("");
        return true;
    }

    private boolean contains(float mouseX, float mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}
