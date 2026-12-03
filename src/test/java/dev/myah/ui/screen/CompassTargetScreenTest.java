package dev.myah.ui.screen;

import org.junit.Test;
import static org.junit.Assert.*;

public final class CompassTargetScreenTest {
    @Test public void pagesAllNearbyPlayersAndRejectsClicksBetweenSlots() {
        assertEquals(1, CompassTargetScreen.pageCount(0));
        assertEquals(1, CompassTargetScreen.pageCount(27));
        assertEquals(2, CompassTargetScreen.pageCount(28));
        assertEquals(4, CompassTargetScreen.pageCount(100));
        assertEquals(0, CompassTargetScreen.slotAt(0, 0));
        assertEquals(26, CompassTargetScreen.slotAt(158, 50));
        assertEquals(-1, CompassTargetScreen.slotAt(16, 0));
        assertEquals(-1, CompassTargetScreen.slotAt(0, 16));
        assertEquals(-1, CompassTargetScreen.slotAt(-1, 0));
        assertEquals(-1, CompassTargetScreen.slotAt(162, 0));
        assertEquals(-1, CompassTargetScreen.slotAt(0, 54));
    }

    @Test public void limitsTargetsToTheConfiguredRenderDistance() {
        assertTrue(CompassTargetScreen.withinRange(128, -128, 8));
        assertFalse(CompassTargetScreen.withinRange(129, 0, 8));
        assertFalse(CompassTargetScreen.withinRange(0, -129, 8));
    }
}
