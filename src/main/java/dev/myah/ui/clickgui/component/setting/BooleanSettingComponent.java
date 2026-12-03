package dev.myah.ui.clickgui.component.setting;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import dev.myah.ui.clickgui.render.Glyphs;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class BooleanSettingComponent extends SettingComponent {
    private final QuicksandFontRenderer font;
    private final BooleanSupplier getter;
    private final Consumer<Boolean> setter;
    private final Animation state;
    private final Animation hover = new Animation(0F, 110L, Easing.CUBIC_OUT);

    public BooleanSettingComponent(FontManager fonts, String label, BooleanSupplier getter, Consumer<Boolean> setter) {
        super(label);
        this.font = fonts.regular(10F);
        this.getter = getter;
        this.setter = setter;
        this.state = new Animation(getter.getAsBoolean() ? 1F : 0F, 140L, Easing.CUBIC_OUT);
    }

    @Override public float height() { return 30F; }

    @Override public void render(float mouseX, float mouseY) {
        hover.animateTo(contains(mouseX, mouseY) ? 1F : 0F);
        state.animateTo(getter.getAsBoolean() ? 1F : 0F);
        float hovered = hover.value();
        if (hovered > .01F) ClickGuiRenderer.rounded(x + 3F, y + 2F, width - 6F, height() - 4F, 4F,
            ClickGuiRenderer.mix(UiTheme.ELEVATED & 0x00FFFFFF, UiTheme.HOVER, hovered));
        ClickGuiRenderer.text(font, label, x + 10F, y + height() / 2F - font.opticalCenterY("Ag"),
            ClickGuiRenderer.mix(UiTheme.MUTED, UiTheme.TEXT, hovered * .6F));
        float progress = state.value();
        float centerX = x + width - 21F;
        float centerY = y + height() / 2F;
        Glyphs.toggleSwitch(centerX - 2F, centerY, 12F, progress, hovered > .5F);
    }

    @Override public boolean mouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0 || !contains(mouseX, mouseY)) return false;
        setter.accept(!getter.getAsBoolean());
        return true;
    }
}
