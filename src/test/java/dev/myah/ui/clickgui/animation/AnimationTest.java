package dev.myah.ui.clickgui.animation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class AnimationTest {
    @Test public void reversesFromCurrentValueWithoutRestartingAnUnchangedTarget() {
        Animation animation = new Animation(0F, 1000L, Easing.LINEAR);
        animation.animateTo(1F, 0L);
        assertEquals(.5F, animation.value(500_000_000L), .0001F);

        animation.animateTo(0F, 500_000_000L);
        assertEquals(.5F, animation.value(500_000_000L), .0001F);
        animation.animateTo(0F, 750_000_000L);
        assertEquals(.25F, animation.value(1_000_000_000L), .0001F);
        assertFalse(animation.finished(1_000_000_000L));
        assertEquals(0F, animation.value(1_500_000_000L), 0F);
        assertTrue(animation.finished(1_500_000_000L));
    }

    @Test public void clampsProgressAndSupportsImmediateChanges() {
        Animation animation = new Animation(2F, 100L, Easing.CUBIC_OUT);
        animation.animateTo(4F, 10L);
        assertEquals(2F, animation.value(0L), 0F);
        assertEquals(4F, animation.value(200_000_000L), 0F);
        assertEquals(-3F, animation.snap(-3F).value(200_000_000L), 0F);

        Animation immediate = new Animation(0F, 0L, Easing.LINEAR);
        immediate.animateTo(1F, 0L);
        assertEquals(1F, immediate.value(0L), 0F);
        assertTrue(immediate.finished(0L));
    }

    @Test public void easingStaysWithinItsEndpoints() {
        for (Easing easing : Easing.values()) {
            assertEquals(0F, easing.apply(-1F), 0F);
            assertEquals(1F, easing.apply(2F), 0F);
        }
    }
}
