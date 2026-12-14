package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class StatusEffectsRendererTest {
    @Test public void formatsRemainingTicksWithoutShowingZeroForAnActiveEffect() {
        assertEquals("0:00", StatusEffectsRenderer.duration(-1));
        assertEquals("0:00", StatusEffectsRenderer.duration(0));
        assertEquals("0:01", StatusEffectsRenderer.duration(1));
        assertEquals("0:01", StatusEffectsRenderer.duration(20));
        assertEquals("0:02", StatusEffectsRenderer.duration(21));
        assertEquals("1:00", StatusEffectsRenderer.duration(1200));
        assertEquals("60:00", StatusEffectsRenderer.duration(72000));
    }

    @Test public void usesEffectLevelsWithoutChangingTheLocalizedName() {
        assertEquals("Speed", StatusEffectsRenderer.label("Speed", 0));
        assertEquals("Speed II", StatusEffectsRenderer.label("Speed", 1));
        assertEquals("Jump Boost V", StatusEffectsRenderer.label("Jump Boost", 4));
        assertEquals("Speed X", StatusEffectsRenderer.label("Speed", 9));
        assertEquals("Speed 11", StatusEffectsRenderer.label("Speed", 10));
    }

    @Test public void boundsFitTheActualRowCountAndScale() {
        MyahConfig config = new MyahConfig();
        config.statusEffects.scale = 1.5F;
        config.statusEffects.x = 1F;
        config.statusEffects.y = 1F;
        HudBounds one = StatusEffectsRenderer.bounds(config, 800, 600, 1);
        HudBounds three = StatusEffectsRenderer.bounds(config, 800, 600, 3);
        assertEquals(237F, three.width, 0F);
        assertEquals(72F, one.height, 0F);
        assertEquals(126F, three.height, 0F);
        assertTrue(three.x + three.width <= 800F);
        assertTrue(three.y + three.height <= 600F);
    }

    @Test public void migratesAndClampsSavedHudSettings() {
        MyahConfig config = new com.google.gson.Gson().fromJson("{}", MyahConfig.class);
        assertTrue(config.statusEffects.enabled);
        config.statusEffects.x = Float.NaN;
        config.statusEffects.y = 5F;
        config.statusEffects.scale = Float.POSITIVE_INFINITY;
        config.migrate();
        assertEquals(.78F, config.statusEffects.x, 0F);
        assertEquals(1F, config.statusEffects.y, 0F);
        assertEquals(1F, config.statusEffects.scale, 0F);
    }
}
