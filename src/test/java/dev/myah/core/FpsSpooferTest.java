package dev.myah.core;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class FpsSpooferTest {
    @Test public void rewritesOnlyDisplayedFpsWhenEnabled() {
        MyahConfig config = new MyahConfig();
        assertEquals(87, FpsSpoofer.displayedFps(config, 87));
        assertEquals("87 fps (2 chunk updates)", FpsSpoofer.debugLine("87 fps (2 chunk updates)", config));
        config.utilities.fpsSpoofer = true;
        config.utilities.spoofedFps = 999;
        assertEquals("999 fps (2 chunk updates)", FpsSpoofer.debugLine("87 fps (2 chunk updates)", config));
        assertEquals("C: 87/400", FpsSpoofer.debugLine("C: 87/400", config));
        config.utilities.spoofedFps = Integer.MAX_VALUE;
        assertEquals(10000, FpsSpoofer.displayedFps(config, 87));
        config.utilities.spoofedFps = -20;
        assertEquals(1, FpsSpoofer.displayedFps(config, 87));
    }
}
