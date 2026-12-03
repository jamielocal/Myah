package dev.myah.ui.clickgui.component.setting;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

public final class NumberSettingComponent extends SettingComponent {
    private final QuicksandFontRenderer font;
    private final QuicksandFontRenderer valueFont;
    private final double minimum;
    private final double maximum;
    private final double increment;
    private final int decimals;
    private final String suffix;
    private final DoubleSupplier getter;
    private final DoubleConsumer setter;
    private final Animation knob = new Animation(0F, 90L, Easing.CUBIC_OUT);
    private double formattedValue = Double.NaN;
    private String formattedText = "";
    private boolean dragging;

    public NumberSettingComponent(FontManager fonts, String label, double minimum, double maximum, double increment,
                                  String suffix, DoubleSupplier getter, DoubleConsumer setter) {
        super(label);
        this.font = fonts.regular(10F);
        this.valueFont = fonts.regular(9F);
        this.minimum = minimum;
        this.maximum = maximum;
        this.increment = increment;
        this.decimals = decimalPlaces(increment);
        this.suffix = suffix == null ? "" : suffix;
        this.getter = getter;
        this.setter = setter;
        knob.snap(progress(getter.getAsDouble()));
    }

    @Override public float height() { return 34F; }

    @Override public void render(float mouseX, float mouseY) {
        float trackWidth = Math.min(126F, width * .38F);
        float trackX = x + width - trackWidth - 11F;
        if (dragging) setFromMouse(mouseX, trackX, trackWidth);
        double value = clamp(getter.getAsDouble(), minimum, maximum);
        float progress = progress(value);
        if (dragging) knob.snap(progress); else knob.animateTo(progress);
        ClickGuiRenderer.text(font, label, x + 10F, y + (height() - font.height()) / 2F, UiTheme.MUTED);
        String shown = formatted(value);
        float chipWidth = valueFont.width(shown) + 12F;
        float chipX = trackX - chipWidth - 9F;
        float chipY = y + height() / 2F - 8F;
        ClickGuiRenderer.card(chipX, chipY, chipWidth, 16F, 5F, UiTheme.PANEL, UiTheme.BORDER);
        ClickGuiRenderer.text(valueFont, shown, chipX + 6F, y + height() / 2F - valueFont.opticalCenterY("0"),
            dragging ? UiTheme.TEXT : UiTheme.MUTED);
        float trackY = y + height() / 2F - 1.5F;
        ClickGuiRenderer.rounded(trackX, trackY, trackWidth, 3F, 1.5F, UiTheme.DISABLED);
        ClickGuiRenderer.rounded(trackX, trackY, Math.max(3F, trackWidth * knob.value()), 3F, 1.5F, UiTheme.ACCENT);
        float handleX = trackX + trackWidth * knob.value();
        boolean hovered = mouseX >= trackX - 5F && mouseX <= trackX + trackWidth + 5F
            && mouseY >= trackY - 7F && mouseY <= trackY + 10F;
        float handle = hovered || dragging ? 11F : 9F;
        float handleY = trackY + 1.5F - handle / 2F;
        ClickGuiRenderer.rounded(handleX - handle / 2F, handleY, handle, handle, handle / 2F, 0xFFFFFFFF);
    }

    @Override public boolean mouseClicked(float mouseX, float mouseY, int button) {
        if (button != 0 || !visible()) return false;
        float trackWidth = Math.min(126F, width * .38F);
        float trackX = x + width - trackWidth - 11F;
        float trackY = y + height() / 2F - 1F;
        if (mouseX < trackX - 7F || mouseX > trackX + trackWidth + 7F
            || mouseY < trackY - 9F || mouseY > trackY + 12F) return false;
        dragging = true;
        setFromMouse(mouseX, trackX, trackWidth);
        return true;
    }

    @Override public void mouseReleased(int button) { if (button == 0) dragging = false; }
    @Override public void cancelCapture() { dragging = false; }
    @Override public boolean hasPointerCapture() { return dragging; }

    public static double snap(double value, double minimum, double maximum, double increment) {
        double clamped = clamp(value, minimum, maximum);
        if (increment <= 0D) return clamped;
        return clamp(minimum + Math.round((clamped - minimum) / increment) * increment, minimum, maximum);
    }

    private void setFromMouse(float mouseX, float trackX, float trackWidth) {
        double raw = minimum + (maximum - minimum) * clamp((mouseX - trackX) / trackWidth, 0F, 1F);
        double snapped = snap(raw, minimum, maximum, increment);
        if (Math.abs(snapped - getter.getAsDouble()) > Math.max(0.000000001D, increment * 0.000001D)) {
            setter.accept(snapped);
        }
    }

    private float progress(double value) {
        return maximum == minimum ? 0F : (float) ((clamp(value, minimum, maximum) - minimum) / (maximum - minimum));
    }

    private String formatted(double value) {
        if (Double.compare(value, formattedValue) != 0) {
            formattedValue = value;
            formattedText = String.format(Locale.ROOT, "%." + decimals + "f%s", value, suffix);
        }
        return formattedText;
    }

    private static int decimalPlaces(double increment) {
        int places = 0;
        double value = increment;
        while (places < 4 && Math.abs(value - Math.rint(value)) > 0.0000001D) {
            value *= 10D;
            places++;
        }
        return places;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
