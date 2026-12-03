package dev.myah.core;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ConnectionAlertServiceTest {
    @Test public void identifiesOnlyLargeHighPingJumps() {
        assertTrue(ConnectionAlertService.isPingSpike(100, 300));
        assertFalse(ConnectionAlertService.isPingSpike(250, 350));
        assertFalse(ConnectionAlertService.isPingSpike(-1, 500));
    }
}
