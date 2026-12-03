package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class HudBoundsTest {
    @Test public void resourceBoundsMatchScaledDrawingAndHitTesting() {
        MyahConfig config = new MyahConfig();
        config.resourceCount.scale = 1.5F;
        config.resourceCount.x = .2F;
        config.resourceCount.y = .3F;
        HudBounds bounds = ResourceCountRenderer.bounds(config, 800, 600);
        assertEquals(237F, bounds.width, 0F);
        assertEquals(156F, bounds.height, 0F);
        assertEquals(160F, bounds.x, .001F);
        assertTrue(bounds.contains(396F, 335F));
        assertFalse(bounds.contains(398F, 335F));
    }

    @Test public void clampsEntireScaledPanelAndPreservesItsPositionWhenDraggingStarts() {
        MyahConfig config = new MyahConfig();
        config.resourceCount.scale = 2F;
        config.resourceCount.x = 1F;
        config.resourceCount.y = 1F;
        HudBounds bounds = ResourceCountRenderer.bounds(config, 800, 600);
        assertEquals(480F, bounds.x, 0F);
        assertEquals(388F, bounds.y, 0F);
        HudBounds moved = bounds.move(500F - 20F, 400F - 12F, 800, 600);
        assertEquals(bounds.x, moved.x, 0F);
        assertEquals(bounds.y, moved.y, 0F);
        config.resourceCount.x = moved.normalizedX(800);
        config.resourceCount.y = moved.normalizedY(600);
        assertEquals(bounds.x, ResourceCountRenderer.bounds(config, 800, 600).x, .001F);
        assertEquals(4F, bounds.move(-100F, -100F, 800, 600).x, 0F);
    }

    @Test public void scalingResourcesDoesNotChangeSessionBounds() {
        MyahConfig config = new MyahConfig();
        config.resourceCount.scale = 2F;
        HudBounds session = SessionStatsRenderer.bounds(config, 800, 600);
        assertEquals(158F, session.width, 0F);
        assertEquals(104F, session.height, 0F);
    }
}
