package dev.myah.ui.component;

public abstract class UiComponent {
    protected float x, y, width, height;
    protected boolean visible = true;
    public UiComponent bounds(float x, float y, float width, float height) { this.x=x; this.y=y; this.width=width; this.height=height; return this; }
    public abstract void render(int mouseX, int mouseY, float partialTicks);
    public boolean mouseClicked(int mouseX, int mouseY, int button) { return false; }
    public boolean keyTyped(char character, int keyCode) { return false; }
    protected boolean contains(float mouseX, float mouseY) { return visible && mouseX >= x && mouseY >= y && mouseX <= x + width && mouseY <= y + height; }
    public void setVisible(boolean visible) { this.visible = visible; }
}

