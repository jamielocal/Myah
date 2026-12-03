package dev.myah.ui.clickgui.input;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class InputBinding {
    private InputBinding() { }

    public static boolean isDown(int code) {
        if (code >= 0) return code < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(code);
        int button = mouseButton(code);
        return button >= 0 && button < Mouse.getButtonCount() && Mouse.isButtonDown(button);
    }

    public static int mouse(int button) { return -button - 1; }
    public static int mouseButton(int code) { return -code - 1; }

    public static String name(int code) {
        if (code < 0) {
            int button = mouseButton(code);
            String name = button >= 0 && button < Mouse.getButtonCount() ? Mouse.getButtonName(button) : null;
            return name == null ? "MOUSE " + (button + 1) : name.toUpperCase(java.util.Locale.ROOT);
        }
        String name = Keyboard.getKeyName(code);
        return name == null ? "NONE" : name;
    }
}
