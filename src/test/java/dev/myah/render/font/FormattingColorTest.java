package dev.myah.render.font;

import org.junit.Test;
import static org.junit.Assert.*;

public final class FormattingColorTest {
    @Test public void usesMinecraftTeamColorsAndRetainsNotificationOpacity() {
        assertEquals(0x8055FF55, QuicksandFontRenderer.formattingColor('a', 0x80CCCCCC));
        assertEquals(0x80FFAA00, QuicksandFontRenderer.formattingColor('6', 0x80CCCCCC));
        assertEquals(0x805555FF, QuicksandFontRenderer.formattingColor('9', 0x80CCCCCC));
        assertEquals(0x80CCCCCC, QuicksandFontRenderer.formattingColor('r', 0x80CCCCCC));
    }
}
