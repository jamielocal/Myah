package dev.myah.ui.clickgui.component.setting;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;

public final class ActionSettingComponent extends SettingComponent {
    private final QuicksandFontRenderer font;
    private final QuicksandFontRenderer buttonFont;
    private final String actionLabel;
    private final Runnable action;

    public ActionSettingComponent(FontManager fonts, String label, String actionLabel, Runnable action) {
        super(label);
        this.font = fonts.regular(10F);
        this.buttonFont = fonts.medium(9F);
        this.actionLabel = actionLabel;
        this.action = action;
    }

    @Override public float height() { return 31F; }

    @Override public void render(float mouseX, float mouseY) {
        ClickGuiRenderer.text(font, label, x + 10F, y + (height() - font.height()) / 2F, UiTheme.MUTED);
        float buttonWidth = Math.max(64F, buttonFont.width(actionLabel) + 20F);
        float buttonX = x + width - buttonWidth - 9F;
        boolean hovered = mouseX >= buttonX && mouseX <= buttonX + buttonWidth && mouseY >= y + 4F && mouseY <= y + height() - 4F;
        ClickGuiRenderer.card(buttonX, y + 5F, buttonWidth, height() - 10F, 5F,
            hovered ? ClickGuiRenderer.mix(UiTheme.ELEVATED, UiTheme.ACCENT, .18F) : UiTheme.ELEVATED,
            hovered ? ClickGuiRenderer.mix(UiTheme.BORDER, UiTheme.ACCENT, .6F) : UiTheme.BORDER);
        ClickGuiRenderer.text(buttonFont, actionLabel, buttonX + (buttonWidth - buttonFont.width(actionLabel)) / 2F,
            y + (height() - buttonFont.height()) / 2F, hovered ? UiTheme.TEXT : UiTheme.MUTED);
    }

    @Override public boolean mouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0 || !visible()) return false;
        float buttonWidth = Math.max(64F, buttonFont.width(actionLabel) + 20F);
        float buttonX = x + width - buttonWidth - 9F;
        if (mouseX < buttonX || mouseX > buttonX + buttonWidth || mouseY < y + 4F || mouseY > y + height() - 4F) return false;
        action.run();
        return true;
    }
}
