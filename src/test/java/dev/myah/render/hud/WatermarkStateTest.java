package dev.myah.render.hud;

import org.junit.Test;
import static org.junit.Assert.*;

public final class WatermarkStateTest {
    @Test public void springsConvergeAfterContentExpansionAndCollapse() {
        WatermarkState state = new WatermarkState();
        state.animate(180F, 32F, 0F);
        assertEquals(180F, state.width(), 0F);
        for (int frame = 0; frame < 300; frame++) state.animate(240F, 128F, 1F / 60F);
        assertEquals(240F, state.width(), .1F);
        assertEquals(128F, state.height(), .1F);
        for (int frame = 0; frame < 300; frame++) state.animate(180F, 32F, 1F / 60F);
        assertEquals(180F, state.width(), .1F);
        assertEquals(32F, state.height(), .1F);
    }

    @Test public void milkCountdownExpiresAndResetRemovesAllTransientState() {
        WatermarkState state = new WatermarkState();
        state.consumedMilk(1000L);
        assertEquals(30, state.milkSeconds(1000L));
        assertEquals(1, state.milkSeconds(30999L));
        assertEquals(0, state.milkSeconds(31000L));
        state.clear();
        assertEquals(0F, state.width(), 0F);
        assertEquals(0, state.milkSeconds(1000L));
    }
}
