package dev.myah.flags;

import static org.junit.Assert.assertEquals;
import java.util.UUID;
import org.junit.Test;

public final class UuidNormalizerTest {
    @Test public void normalizesDashedAndUndashedValues() {
        UUID expected = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        assertEquals(expected, UuidNormalizer.parse("550e8400e29b41d4a716446655440000"));
        assertEquals(expected, UuidNormalizer.parse("550e8400-e29b-41d4-a716-446655440000"));
    }
}
