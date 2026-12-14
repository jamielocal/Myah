package dev.myah.chat;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ColorCodesTest {
    @Test
    public void mapsColourCodesAndIgnoresStyles() {
        assertEquals(0xFF000000, ColorCodes.argb('0'));
        assertEquals(0xFFFFAA00, ColorCodes.argb('6'));
        assertEquals(0xFF55FFFF, ColorCodes.argb('B'));
        assertEquals(0xFFFFFFFF, ColorCodes.argb('f'));
        assertEquals(0, ColorCodes.argb('l'));
        assertEquals(0, ColorCodes.argb('r'));
        assertEquals(0, ColorCodes.argb('z'));
    }
}
