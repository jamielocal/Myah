package dev.myah.render;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class VisualEffectsTest {
    @Test public void ignoresReentrantHandEventsBeforeAccessingMinecraftOrOpenGl() throws Exception {
        VisualEffects effects = new VisualEffects(new MyahConfig());
        java.lang.reflect.Field capturing = VisualEffects.class.getDeclaredField("capturingHand");
        capturing.setAccessible(true);
        capturing.setBoolean(effects, true);
        effects.captureHand(null);
        assertTrue(capturing.getBoolean(effects));
    }

    @Test public void selectsSwordsAndExactCustomItemIdentifiers() {
        MyahConfig config = new MyahConfig();
        assertFalse(config.visuals.itemGlow);
        assertTrue(config.visuals.selectsItem("minecraft:iron_sword", true));
        assertFalse(config.visuals.selectsItem("minecraft:apple", false));
        config.visuals.glowSwords = false;
        config.visuals.glowItems = " ender_pearl, MINECRAFT:DIAMOND_SWORD, example:wand ";
        assertTrue(config.visuals.selectsItem("minecraft:ender_pearl", false));
        assertTrue(config.visuals.selectsItem("minecraft:diamond_sword", true));
        assertTrue(config.visuals.selectsItem("example:wand", false));
        assertFalse(config.visuals.selectsItem("minecraft:iron_sword", true));
        assertFalse(config.visuals.selectsItem("example:wand_extra", false));
    }

    @Test public void sanitizesPersistedEffectStrengthAndGlowColor() {
        MyahConfig config = new MyahConfig();
        config.visuals.glowRadius = Float.NaN;
        config.visuals.glowIntensity = 99F;
        config.visuals.glowItems = null;
        config.visuals.glowColor = "#abcdef";
        config.migrate();
        assertEquals(8F, config.visuals.glowRadius, 0F);
        assertEquals(2F, config.visuals.glowIntensity, 0F);
        assertEquals("", config.visuals.glowItems);
        assertEquals("ABCDEF", config.visuals.glowColor);
        config.visuals.glowColor = "invalid";
        assertEquals(0x7779FF, config.visuals.color());
    }
}
