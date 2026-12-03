package dev.myah.alert;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.minecraft.util.BlockPos;
import org.junit.Test;

public final class StasisTimingTest {
    @Test public void requiresMoreThanTwentyFullStationaryTicks() {
        StasisTiming timing = new StasisTiming();
        assertFalse(timing.observe(.5D, 40D, .5D, true));
        for (int tick = 1; tick <= 20; tick++) assertFalse(timing.observe(.5D, 40D, .5D, true));
        assertTrue(timing.observe(.5D, 40D, .5D, true));
    }

    @Test public void fallingAndHorizontalMovementRestartTheWindow() {
        StasisTiming timing = almostReady();
        assertFalse(timing.observe(.5D, 39.9D, .5D, true));
        for (int tick = 0; tick < 20; tick++) assertFalse(timing.observe(.5D, 39.9D, .5D, true));
        assertFalse(timing.observe(.6D, 39.9D, .5D, true));
    }

    @Test public void slowDriftCannotCountAsStationaryDespiteSmallIndividualSteps() {
        StasisTiming timing = new StasisTiming();
        for (int tick = 0; tick < 100; tick++) {
            assertFalse(timing.observe(.5D + tick * .002D, 40D, .5D, true));
        }
    }

    @Test public void supportOrIneligibilityResetsTheWholeWindow() {
        StasisTiming timing = almostReady();
        assertFalse(timing.observe(.5D, 40D, .5D, false));
        assertFalse(timing.observe(.5D, 40D, .5D, true));
        for (int tick = 1; tick <= 20; tick++) assertFalse(timing.observe(.5D, 40D, .5D, true));
        assertTrue(timing.observe(.5D, 40D, .5D, true));
    }

    @Test public void invalidCoordinatesCannotProduceAnAlert() {
        StasisTiming timing = almostReady();
        assertFalse(timing.observe(Double.NaN, 40D, .5D, true));
        assertFalse(timing.observe(.5D, Double.POSITIVE_INFINITY, .5D, true));
        assertFalse(MovementAnomalyService.emptyBelow(.5D, Double.NaN, .5D, position -> true));
    }

    @Test public void requiresAnEmptyColumnAllTheWayToTheBottom() {
        assertTrue(MovementAnomalyService.emptyBelow(.5D, 40D, .5D, position -> true));
        assertFalse(MovementAnomalyService.emptyBelow(.5D, 40D, .5D,
            position -> !position.equals(new BlockPos(0, 0, 0))));
        assertFalse(MovementAnomalyService.emptyBelow(.5D, 40D, .5D,
            position -> !position.equals(new BlockPos(0, 39, 0))));
    }

    @Test public void partialFootprintSupportOrUnknownColumnsRejectTheObservation() {
        assertFalse(MovementAnomalyService.emptyBelow(.9D, 40D, .5D,
            position -> !position.equals(new BlockPos(1, 39, 0))));
        assertFalse(MovementAnomalyService.emptyBelow(.9D, 40D, .5D, position -> position.getX() == 0));
    }

    private static StasisTiming almostReady() {
        StasisTiming timing = new StasisTiming();
        for (int tick = 0; tick <= 20; tick++) assertFalse(timing.observe(.5D, 40D, .5D, true));
        return timing;
    }
}
