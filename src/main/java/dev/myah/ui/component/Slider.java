package dev.myah.ui.component;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Labelled slider with a value chip, thin track, accent fill and round handle. */
public class Slider extends UiComponent {
    protected final FontManager fonts;
    protected final String label;
    protected final float min, max;
    protected final Supplier<Float> getter;
    protected final Consumer<Float> setter;
    protected boolean dragging;

    public Slider(FontManager fonts, String label, float min, float max, Supplier<Float> getter, Consumer<Float> setter) {
        this.fonts = fonts;
        this.label = label;
        this.min = min;
        this.max = max;
        this.getter = getter;
        this.setter = setter;
    }

    @Override public void render(int mouseX, int mouseY, float partialTicks) {
        if (dragging) set(mouseX);
        QuicksandFontRenderer title = fonts.regular(10.5F);
        QuicksandFontRenderer valueFont = fonts.medium(9.5F);
        float value = getter.get();
        float p = Math.max(0F, Math.min(1F, (value - min) / (max - min)));
        String formatted = format(value);
        float trackX = x + 10F;
        float trackWidth = width - 20F;
        title.draw(label, trackX, y, UiTheme.TEXT);
        float chipWidth = valueFont.width(formatted) + 10F;
        float chipX = x + width - 10F - chipWidth;
        RenderPrimitives.roundedRect(chipX, y - 2F, chipWidth, 14F, 4F, UiTheme.ELEVATED);
        valueFont.drawCentered(formatted, chipX + chipWidth / 2F, y + 5F, UiTheme.MUTED);
        float trackY = y + height - 8F;
        boolean hot = dragging || contains(mouseX, mouseY);
        RenderPrimitives.roundedRect(trackX, trackY, trackWidth, 4F, 2F, UiTheme.DISABLED);
        RenderPrimitives.roundedRect(trackX, trackY, Math.max(4F, trackWidth * p), 4F, 2F, UiTheme.ACCENT);
        float knob = hot ? 12F : 10F;
        float knobX = trackX + trackWidth * p - knob / 2F;
        float knobY = trackY + 2F - knob / 2F;
        RenderPrimitives.roundedRect(knobX, knobY, knob, knob, knob / 2F, 0xFFFFFFFF);
    }

    @Override public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button == 0 && contains(mouseX, mouseY)) { dragging = true; set(mouseX); return true; }
        return false;
    }

    public void release() { dragging = false; }

    protected void set(float mouse) {
        float p = Math.max(0F, Math.min(1F, (mouse - (x + 10F)) / (width - 20F)));
        setter.accept(min + (max - min) * p);
    }

    protected String format(float value) { return String.format(java.util.Locale.ROOT, "%.2f", value); }
}
