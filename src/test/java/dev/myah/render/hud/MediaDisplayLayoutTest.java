package dev.myah.render.hud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MediaDisplayLayoutTest {
    @Test
    public void formatsShortAndHourLongClocks() {
        assertEquals("0:00", MediaDisplayLayout.clock(-5L));
        assertEquals("3:05", MediaDisplayLayout.clock(185_400L));
        assertEquals("1:02:03", MediaDisplayLayout.clock(3_723_000L));
    }

    @Test
    public void marqueeHoldsThenScrollsThenHoldsAtEnd() {
        assertEquals(0F, MediaDisplayLayout.marqueeOffset(80F, 100F, 5000L), 0F);
        assertEquals(0F, MediaDisplayLayout.marqueeOffset(148F, 100F, 1000L), 0F);
        float mid = MediaDisplayLayout.marqueeOffset(148F, 100F, MediaDisplayLayout.MARQUEE_PAUSE_MS + 1000L);
        assertEquals(MediaDisplayLayout.MARQUEE_SPEED, mid, .01F);
        // 48px of travel at 24px/s = 2s scroll, then it rests at the end.
        assertEquals(48F, MediaDisplayLayout.marqueeOffset(148F, 100F, MediaDisplayLayout.MARQUEE_PAUSE_MS + 2500L), 0F);
    }

    @Test
    public void clampsProgressAndTreatsLiveStreamsAsZero() {
        assertEquals(0F, MediaDisplayLayout.progress(5000L, 0L), 0F);
        assertEquals(.5F, MediaDisplayLayout.progress(5000L, 10000L), 0F);
        assertEquals(1F, MediaDisplayLayout.progress(15000L, 10000L), 0F);
    }

    @Test
    public void equalizerStaysWithinBoundsAndRestsWhenPaused() {
        for (long t = 0L; t < 5000L; t += 37L) {
            float level = MediaDisplayLayout.equalizer((int) (t % 3), t, true);
            assertTrue(level >= .24F && level <= 1F);
        }
        assertEquals(MediaDisplayLayout.equalizer(0, 0L, false), MediaDisplayLayout.equalizer(0, 900L, false), 0F);
    }

    @Test
    public void fadeScalesOnlyAlpha() {
        assertEquals(0x80123456, MediaDisplayLayout.fade(0xFF123456, .5F + .001F));
        assertEquals(0x00123456, MediaDisplayLayout.fade(0xFF123456, 0F));
    }

    @Test
    public void smoothingIsFrameRateIndependentAndBounded() {
        assertEquals(0F, MediaDisplayLayout.smoothing(0L, 100F), 0F);
        float twoSmall = 1F - (1F - MediaDisplayLayout.smoothing(8L, 100F)) * (1F - MediaDisplayLayout.smoothing(8L, 100F));
        assertEquals(MediaDisplayLayout.smoothing(16L, 100F), twoSmall, .0001F);
        assertTrue(MediaDisplayLayout.smoothing(10_000L, 100F) < 1F);
    }
}
