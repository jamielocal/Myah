package dev.myah.bedwars;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class GameAutomationServiceTest {
    @Test public void schedulesBedNoticesThreeAndOneMinutesBeforeDestruction() {
        assertEquals(34L, GameAutomationService.BED_DESTRUCTION_MINUTES);
        assertEquals(31L * 60L * 1000L, GameAutomationService.bedWarningDelayMs(3L));
        assertEquals(33L * 60L * 1000L, GameAutomationService.bedWarningDelayMs(1L));
        assertEquals("Bed Gone! in 3m", GameAutomationService.bedWarningMessage(3L));
        assertEquals("Bed Gone! in 1m", GameAutomationService.bedWarningMessage(1L));
    }
}
