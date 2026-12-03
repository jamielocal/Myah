package dev.myah.alert;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.BlockPos;
import org.junit.Test;

public final class MovementAnomalyServiceTest {
    @Test public void requiresSixContinuousBlocksAheadAndClearsOnAGap() {
        Set<BlockPos> blocks = new HashSet<BlockPos>();
        for (int x = 0; x <= 5; x++) blocks.add(new BlockPos(x, 63, 0));
        assertFalse(bridge(blocks, .2D, 0D));
        blocks.add(new BlockPos(6, 63, 0));
        assertTrue(bridge(blocks, .2D, 0D));
        blocks.remove(new BlockPos(3, 63, 0));
        assertFalse(bridge(blocks, .2D, 0D));
    }

    @Test public void ignoresBridgesBehindOrBesideTheMovementDirectionAndStationaryPlayers() {
        Set<BlockPos> blocks = new HashSet<BlockPos>();
        for (int x = -6; x <= 0; x++) blocks.add(new BlockPos(x, 63, 0));
        assertFalse(bridge(blocks, .2D, 0D));
        assertFalse(bridge(blocks, 0D, .2D));
        assertFalse(bridge(blocks, 0D, 0D));
        assertTrue(bridge(blocks, -.2D, 0D));
    }

    @Test public void detectsDiagonalBridgesAndDoesNotSkipShallowDiagonalGaps() {
        Set<BlockPos> diagonal = new HashSet<BlockPos>();
        for (int step = 0; step <= 6; step++) diagonal.add(new BlockPos(step, 63, step));
        assertTrue(bridge(diagonal, .2D, .2D));
        Set<BlockPos> shallow = new HashSet<BlockPos>();
        int[][] cells = {{0, 0}, {1, 0}, {2, 0}, {2, 1}, {3, 1}, {4, 1}, {5, 1}};
        for (int[] cell : cells) shallow.add(new BlockPos(cell[0], 63, cell[1]));
        assertTrue(bridge(shallow, .2D, .05D));
        shallow.remove(new BlockPos(2, 63, 1));
        assertFalse(bridge(shallow, .2D, .05D));
    }

    @Test public void acceptsSupportWhileHoppingButRequiresOneContinuousHeight() {
        Set<BlockPos> blocks = new HashSet<BlockPos>();
        for (int x = 0; x <= 6; x++) blocks.add(new BlockPos(x, 63, 0));
        assertTrue(MovementAnomalyService.hasBridgeAhead(.5D, 65D, .5D, .2D, 0D, blocks::contains));
        blocks.remove(new BlockPos(3, 63, 0));
        blocks.add(new BlockPos(3, 62, 0));
        assertFalse(bridge(blocks, .2D, 0D));
    }

    @Test public void bridgeClearsAccumulatedPlacementsAndPreventsImmediateAlertAfterLeaving() {
        ArrayDeque<Long> placements = new ArrayDeque<Long>();
        for (long time = 0; time < 5; time++) MovementAnomalyService.recordScaffoldPlacement(placements, time, true, false);
        assertEquals(5, placements.size());
        MovementAnomalyService.recordScaffoldPlacement(placements, 5, true, true);
        assertTrue(placements.isEmpty());
        MovementAnomalyService.recordScaffoldPlacement(placements, 6, true, false);
        assertEquals(1, placements.size());
        MovementAnomalyService.recordScaffoldPlacement(placements, 7, false, true);
        assertTrue(placements.isEmpty());
    }

    private static boolean bridge(Set<BlockPos> blocks, double dx, double dz) {
        return MovementAnomalyService.hasBridgeAhead(.5D, 64D, .5D, dx, dz, blocks::contains);
    }

    @Test public void recognizesOnlyTheRequestedVisualPatterns() {
        assertTrue(MovementAnomalyService.reachesBeyondVisualRange(4.5D));
        assertFalse(MovementAnomalyService.reachesBeyondVisualRange(3.9D));
        assertTrue(MovementAnomalyService.isScaffoldPosture(true, .2D, 70F, true));
        assertFalse(MovementAnomalyService.isScaffoldPosture(false, .2D, 70F, true));
    }
}
