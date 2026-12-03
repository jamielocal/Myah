package dev.myah.render.font;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public final class FontManagerTest {
    @Test public void hashesAndRejectsUnexpectedFontBytes() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            FontManager.sha256("abc".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(FontManager.expectedFont("not a font".getBytes(StandardCharsets.US_ASCII)));
    }
}
