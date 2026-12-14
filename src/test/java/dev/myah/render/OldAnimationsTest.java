package dev.myah.render;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class OldAnimationsTest {
    @Test public void restartsTheLocalSwingLikeVanilla() {
        assertTrue("idle", OldAnimations.restartSwing(false, 0));
        assertTrue("past halfway", OldAnimations.restartSwing(true, 3));
        assertTrue("just restarted", OldAnimations.restartSwing(true, -1));
        assertFalse("early in a swing", OldAnimations.restartSwing(true, 1));
    }

    @Test public void returnsVanillaSwingWhenMyahIsUnavailable() {
        assertEquals(0F, OldAnimations.usingSwing(0F), 0F);
    }

    @Test public void normalizesUnknownAnimationStylesTo17() {
        MyahConfig config = new MyahConfig();
        config.utilities.animationStyle = "1.12";
        config.migrate();
        assertEquals(MyahConfig.ANIMATION_STYLE_1_7, config.utilities.animationStyle);
        assertFalse("Animations and NoHurtCam are opt-in", config.utilities.animations || config.utilities.noHurtCam);
    }
}
