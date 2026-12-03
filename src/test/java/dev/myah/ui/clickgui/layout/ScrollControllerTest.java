package dev.myah.ui.clickgui.layout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class ScrollControllerTest {
    @Test public void wheelMovesPositiveOffsetWithinContentBounds() {
        ScrollController scroll = new ScrollController();
        scroll.update(300F, 100F, 0L);
        scroll.wheel(-120);
        assertEquals(40F, scroll.target(), 0F);

        float offset = scroll.update(300F, 100F, 16_000_000L);
        assertTrue(offset > 0F && offset < 40F);
        scroll.wheel(-1000);
        assertEquals(200F, scroll.target(), 0F);
        scroll.wheel(1000);
        assertEquals(0F, scroll.target(), 0F);
    }

    @Test public void capsLongFrameDeltaAndClampsAfterContentCollapses() {
        ScrollController regularFrame = scrolledController();
        ScrollController stalledFrame = scrolledController();
        assertEquals(
            regularFrame.update(300F, 100F, 50_000_000L),
            stalledFrame.update(300F, 100F, 5_000_000_000L),
            .0001F);

        regularFrame.update(80F, 100F, 60_000_000L);
        assertEquals(0F, regularFrame.offset(), 0F);
        assertEquals(0F, regularFrame.target(), 0F);
        assertEquals(0F, regularFrame.maximum(), 0F);
    }

    @Test public void resetClearsPositionAndTimingState() {
        ScrollController scroll = scrolledController();
        scroll.update(300F, 100F, 16_000_000L);
        scroll.reset();
        assertEquals(0F, scroll.offset(), 0F);
        assertEquals(0F, scroll.target(), 0F);
        assertEquals(0F, scroll.update(300F, 100F, 10_000_000_000L), 0F);
    }

    private static ScrollController scrolledController() {
        ScrollController scroll = new ScrollController();
        scroll.update(300F, 100F, 0L);
        scroll.wheel(-120);
        return scroll;
    }
}
