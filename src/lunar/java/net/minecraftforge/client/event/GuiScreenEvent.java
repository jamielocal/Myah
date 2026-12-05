package net.minecraftforge.client.event;

import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.common.eventhandler.Event;

public class GuiScreenEvent extends Event {
    public final GuiScreen gui;
    public GuiScreenEvent(GuiScreen gui) { this.gui = gui; }
    public static class InitGuiEvent extends GuiScreenEvent {
        public List<GuiButton> buttonList;
        public InitGuiEvent(GuiScreen gui, List<GuiButton> buttons) { super(gui); buttonList = buttons; }
        public static class Pre extends InitGuiEvent { public Pre(GuiScreen gui, List<GuiButton> buttons) { super(gui, buttons); } }
        public static class Post extends InitGuiEvent { public Post(GuiScreen gui, List<GuiButton> buttons) { super(gui, buttons); } }
    }
    public static class ActionPerformedEvent extends GuiScreenEvent {
        public GuiButton button;
        public List<GuiButton> buttonList;
        public ActionPerformedEvent(GuiScreen gui, GuiButton button, List<GuiButton> buttons) { super(gui); this.button = button; buttonList = buttons; }
        public static class Pre extends ActionPerformedEvent { public Pre(GuiScreen gui, GuiButton button, List<GuiButton> buttons) { super(gui, button, buttons); } }
        public static class Post extends ActionPerformedEvent { public Post(GuiScreen gui, GuiButton button, List<GuiButton> buttons) { super(gui, button, buttons); } }
    }
    public static class MouseInputEvent extends GuiScreenEvent {
        public MouseInputEvent(GuiScreen gui) { super(gui); }
        public static class Pre extends MouseInputEvent { public Pre(GuiScreen gui) { super(gui); } }
        public static class Post extends MouseInputEvent { public Post(GuiScreen gui) { super(gui); } }
    }
    public static class KeyboardInputEvent extends GuiScreenEvent {
        public KeyboardInputEvent(GuiScreen gui) { super(gui); }
        public static class Pre extends KeyboardInputEvent { public Pre(GuiScreen gui) { super(gui); } }
        public static class Post extends KeyboardInputEvent { public Post(GuiScreen gui) { super(gui); } }
    }
    public static class DrawScreenEvent extends GuiScreenEvent {
        public final int mouseX, mouseY;
        public final float renderPartialTicks;
        public DrawScreenEvent(GuiScreen gui, int mouseX, int mouseY, float ticks) { super(gui); this.mouseX = mouseX; this.mouseY = mouseY; renderPartialTicks = ticks; }
        public static class Pre extends DrawScreenEvent { public Pre(GuiScreen gui, int x, int y, float ticks) { super(gui, x, y, ticks); } }
        public static class Post extends DrawScreenEvent { public Post(GuiScreen gui, int x, int y, float ticks) { super(gui, x, y, ticks); } }
    }
}
