package dev.myah.ui.clickgui.component.setting;

import java.util.Locale;
import java.util.function.BooleanSupplier;

public abstract class SettingComponent {
    protected final String label;
    protected float x;
    protected float y;
    protected float width;
    private BooleanSupplier visible = new BooleanSupplier() {
        @Override public boolean getAsBoolean() { return true; }
    };

    protected SettingComponent(String label) { this.label = label; }

    public final void bounds(float x, float y, float width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    public final String label() { return label; }
    public final boolean visible() { return visible.getAsBoolean(); }
    public final SettingComponent visibleWhen(BooleanSupplier condition) { visible = condition; return this; }
    public boolean matches(String query) { return label.toLowerCase(Locale.ROOT).contains(query); }
    public abstract float height();
    public abstract void render(float mouseX, float mouseY);
    public boolean mouseClicked(float mouseX, float mouseY, int button) { return false; }
    public boolean keyTyped(char character, int keyCode) { return false; }
    public void mouseReleased(int button) { }
    public void cancelCapture() { }
    public boolean hasPointerCapture() { return false; }

    protected final boolean contains(float mouseX, float mouseY) {
        return visible() && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height();
    }
}
