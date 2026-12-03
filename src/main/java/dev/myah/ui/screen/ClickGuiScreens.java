package dev.myah.ui.screen;

import dev.myah.core.MyahCore;
import dev.myah.ui.ClientEvents;

/** Selects the configured ClickGUI layout for every entry point. */
public final class ClickGuiScreens {
    private ClickGuiScreens() { }

    public static void open() {
        if ("Classic".equalsIgnoreCase(MyahCore.get().config().get().clickGui.theme)) {
            ClientEvents.openAfterChat(new MyahClickGui());
        } else {
            ClientEvents.openAfterChat(new RocketClickGuiScreen());
        }
    }
}
