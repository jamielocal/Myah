package dev.myah.ui.screen;

import dev.myah.core.MyahCore;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.ui.component.Dropdown;
import dev.myah.ui.component.Keybind;
import dev.myah.ui.component.SearchField;
import dev.myah.ui.component.Slider;
import dev.myah.ui.component.TextField;
import dev.myah.ui.component.Toggle;
import dev.myah.ui.component.Tooltip;
import dev.myah.ui.component.UiList;
import java.util.Arrays;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

public final class ComponentPlaygroundScreen extends MyahScreen {
    private final FontManager fonts = MyahCore.get().fonts();
    private final GuiScreen parent;
    private Toggle toggle;
    private Slider slider;
    private Dropdown dropdown;
    private TextField field;
    private SearchField search;
    private Keybind keybind;
    private UiList list;
    private float value = .5F;
    private boolean enabled;
    private String selected = "First";

    public ComponentPlaygroundScreen() { this(null); }
    public ComponentPlaygroundScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        super.initGui();
        toggle = new Toggle(fonts, "Toggle", () -> enabled, value -> enabled = value);
        slider = new Slider(fonts, "Slider", 0, 1, () -> value, newValue -> value = newValue);
        dropdown = new Dropdown(fonts, Arrays.asList("First", "Second", "Third"), () -> selected, newValue -> selected = newValue);
        field = new TextField(fonts, "Text field", false);
        search = new SearchField(fonts, "Search field");
        keybind = new Keybind(fonts, Keyboard.KEY_R);
        list = new UiList(fonts, newValue -> selected = newValue);
        list.setItems(Arrays.asList("List item one", "List item two", "List item three"));
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        float x = width / 2F - 210F, y = height / 2F - 150F;
        RenderPrimitives.roundedRect(x, y, 420, 300, 12, 0xF0181818);
        fonts.medium(18).draw("Component Playground", x + 22, y + 20, 0xFFF2F2F2);
        toggle.bounds(x + 22, y + 60, 180, 18).render(mouseX, mouseY, partialTicks);
        slider.bounds(x + 22, y + 96, 180, 28).render(mouseX, mouseY, partialTicks);
        dropdown.bounds(x + 22, y + 140, 180, 25).render(mouseX, mouseY, partialTicks);
        field.bounds(x + 22, y + 180, 180, 26).render(mouseX, mouseY, partialTicks);
        search.bounds(x + 22, y + 218, 180, 26).render(mouseX, mouseY, partialTicks);
        keybind.bounds(x + 22, y + 254, 100, 26).render(mouseX, mouseY, partialTicks);
        list.bounds(x + 220, y + 120, 178, 130).render(mouseX, mouseY, partialTicks);
        Tooltip.draw(fonts, "Reusable components use the shared material theme", (int) x + 215, (int) y + 75);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) { toggle.mouseClicked(mouseX, mouseY, button); slider.mouseClicked(mouseX, mouseY, button); dropdown.mouseClicked(mouseX, mouseY, button); field.mouseClicked(mouseX, mouseY, button); search.mouseClicked(mouseX, mouseY, button); keybind.mouseClicked(mouseX, mouseY, button); list.mouseClicked(mouseX, mouseY, button); }
    @Override protected void mouseReleased(int mouseX, int mouseY, int button) { slider.release(); }
    @Override protected void keyTyped(char character, int keyCode) { if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(parent); return; } if (field.keyTyped(character, keyCode) || search.keyTyped(character, keyCode) || keybind.keyTyped(character, keyCode)) return; }
    @Override public boolean doesGuiPauseGame() { return false; }
}
