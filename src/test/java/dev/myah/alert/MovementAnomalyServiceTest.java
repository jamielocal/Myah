package dev.myah.alert;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class MovementAnomalyServiceTest {

    @Test public void bedRangeStartsBeyondNormalBreakingDistance() {
        assertTrue(MovementAnomalyService.distantBedRange(4.5D));
        assertFalse(MovementAnomalyService.distantBedRange(3.9D));
        assertFalse(MovementAnomalyService.distantBedRange(8D));
    }

    @Test public void bedSwingsAccumulateAcrossSeparateSwingsAndResetOnOrdinaryOrStaleOnes() {
        int first = MovementAnomalyService.nextBedSwings(0, 0L, 10_000L, true);
        assertEquals(1, first);
        assertEquals(2, MovementAnomalyService.nextBedSwings(first, 10_000L, 11_000L, true));
        assertEquals(0, MovementAnomalyService.nextBedSwings(first, 10_000L, 11_000L, false));
        assertEquals(1, MovementAnomalyService.nextBedSwings(first, 10_000L, 20_000L, true));
    }
}
