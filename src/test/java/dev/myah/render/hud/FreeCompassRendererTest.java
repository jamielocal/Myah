package dev.myah.render.hud;

import org.junit.Test;
import static org.junit.Assert.*;

public final class FreeCompassRendererTest {
    @Test public void pointsLeftAndRightRelativeToMinecraftYaw() {
        assertEquals(0F, FreeCompassRenderer.relativeBearing(0, 10, 0), .001F);
        assertEquals(-90F, FreeCompassRenderer.relativeBearing(10, 0, 0), .001F);
        assertEquals(90F, FreeCompassRenderer.relativeBearing(-10, 0, 0), .001F);
        assertEquals(-180F, FreeCompassRenderer.relativeBearing(0, -10, 0), .001F);
        assertEquals(0F, FreeCompassRenderer.relativeBearing(10, 0, -90), .001F);
        assertEquals(0F, FreeCompassRenderer.relativeBearing(-10, 0, 450), .001F);
    }
}
