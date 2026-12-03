package dev.myah.core;

import dev.myah.config.MyahConfig;

/** Changes displayed FPS text without touching Minecraft's frame timing or counters. */
public final class FpsSpoofer {
    private FpsSpoofer() { }

    public static int displayedFps(MyahConfig config, int measured) {
        return config.utilities.fpsSpoofer ? Math.max(1, Math.min(10000, config.utilities.spoofedFps)) : measured;
    }

    public static String debugLine(String line, MyahConfig config) {
        if (!config.utilities.fpsSpoofer || line == null) return line;
        return line.replaceFirst("^[0-9]+ fps", displayedFps(config, 0) + " fps");
    }
}
