package dev.myah.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class PreventCrashServiceTest {
    @Test public void limitsCrashSizedPacketFields() {
        assertTrue(PreventCrashService.tooLargeExplosion(4097, 1F));
        assertTrue(PreventCrashService.tooLargeExplosion(1, Float.NaN));
        assertFalse(PreventCrashService.tooLargeExplosion(32, 4F));
        assertTrue(PreventCrashService.tooManyParticles(4097));
        assertFalse(PreventCrashService.tooManyParticles(512));
        assertTrue(PreventCrashService.invalidPotion(-1));
    }
}
