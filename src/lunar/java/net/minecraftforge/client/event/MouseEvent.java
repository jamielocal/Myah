package net.minecraftforge.client.event;

import net.minecraftforge.fml.common.eventhandler.Event;
import org.lwjgl.input.Mouse;

public class MouseEvent extends Event {
    public final int x, y, dx, dy, dwheel, button;
    public final boolean buttonstate;
    public final long nanoseconds;
    public MouseEvent() {
        x = Mouse.getEventX(); y = Mouse.getEventY(); dx = Mouse.getEventDX(); dy = Mouse.getEventDY();
        dwheel = Mouse.getEventDWheel(); button = Mouse.getEventButton(); buttonstate = Mouse.getEventButtonState(); nanoseconds = Mouse.getEventNanoseconds();
    }
}
