package dev.myah.ui.component;

import dev.myah.render.Animation;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Labelled row with a compact animated pill switch on the right. */
public final class Toggle extends UiComponent {
    private final FontManager fonts;
    private final String label;
    private final Supplier<Boolean> getter;
    private final Consumer<Boolean> setter;
    private final Animation animation = new Animation(0);
    private final Animation hover = new Animation(0);

    public Toggle(FontManager fonts, String label, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        this.fonts = fonts;
        this.label = label;
        this.getter = getter;
        this.setter = setter;
    }

    @Override public void render(int mouseX, int mouseY, float partialTicks) {
        boolean on = getter.get();
        float p = animation.approach(on ? 1F : 0F, .3F);
        float h = hover.approach(contains(mouseX, mouseY) ? 1F : 0F, .3F);
        QuicksandFontRenderer text = fonts.regular(11F);
        if (h > .01F) RenderPrimitives.roundedRect(x, y, width, height, UiTheme.CONTROL_RADIUS,
            RenderPrimitives.withAlpha(UiTheme.HOVER, Math.round(200 * h)));
        text.draw(label, x + 10F, y + height / 2F - text.opticalCenterY(label), UiTheme.TEXT);
        float trackWidth = 30F;
        float trackHeight = 16F;
        float tx = x + width - trackWidth - 10F;
        float ty = y + (height - trackHeight) / 2F;
        int track = RenderPrimitives.mix(UiTheme.DISABLED, UiTheme.ACCENT, p);
        RenderPrimitives.roundedRect(tx, ty, trackWidth, trackHeight, trackHeight / 2F, track);
        float knob = trackHeight - 4F;
        float knobX = tx + 2F + p * (trackWidth - knob - 4F);
        RenderPrimitives.roundedRect(knobX, ty + 2F, knob, knob, knob / 2F, 0xFFFFFFFF);
    }

    @Override public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && contains(mouseX, mouseY)) { setter.accept(!getter.get()); return true; }
        return false;
    }
}
