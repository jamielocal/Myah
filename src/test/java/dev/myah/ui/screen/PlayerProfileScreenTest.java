package dev.myah.ui.screen;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PlayerProfileScreenTest {
    @Test
    public void formatsProfileValues() {
        assertEquals("1,234,567", PlayerProfileScreen.count(1234567));
        assertEquals("2.50", PlayerProfileScreen.ratio(2.5D));
        assertEquals("Hidden", PlayerProfileScreen.winstreak(-1));
        assertEquals("12", PlayerProfileScreen.winstreak(12));
        assertEquals("", PlayerProfileScreen.joined(0L));
        assertEquals("YouTube", PlayerProfileScreen.socialName("YOUTUBE"));
        assertEquals("Discord", PlayerProfileScreen.socialName("DISCORD"));
    }

    @Test
    public void coloursRatiosByTier() {
        assertEquals(0xFFB4B9C2, PlayerProfileScreen.ratioColor(.8D));
        assertEquals(0xFFFFD166, PlayerProfileScreen.ratioColor(3D));
        assertEquals(0xFFFF5C8A, PlayerProfileScreen.ratioColor(12D));
    }
}
