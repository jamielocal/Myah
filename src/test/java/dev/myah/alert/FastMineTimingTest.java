package dev.myah.alert;

import net.minecraft.util.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public final class FastMineTimingTest {
    @Test public void requiresThreeConfirmedFastBreaksAndNeverFlagsAnimationAlone() {
        FastMineTiming timing = new FastMineTiming();
        BlockPos position = new BlockPos(0, 64, 0);
        progress(timing, 1, position, 0L, 40);
        assertNull(timing.completed(position, 350L));
        progress(timing, 1, position, 1000L, 40);
        assertNull(timing.completed(position, 1350L));
        progress(timing, 1, position, 2000L, 40);
        assertEquals(Integer.valueOf(1), timing.completed(position, 2350L));
        assertNull(timing.completed(position, 2351L));
    }

    @Test public void ignoresOrdinaryMiningInstantBreaksAndBunchedPacketTiming() {
        assertFalse(FastMineTiming.isFast(20, 800, 700, 9, 9));
        assertFalse(FastMineTiming.isFast(20, 700, 650, 9, 9));
        assertFalse(FastMineTiming.isFast(3, 100, 100, 3, 9));
        assertFalse(FastMineTiming.isFast(40, 60, 20, 9, 9));
        assertFalse(FastMineTiming.isFast(40, 350, 300, 2, 9));
        assertFalse(FastMineTiming.isFast(40, 350, 300, 4, 3));
        assertTrue(FastMineTiming.isFast(40, 350, 300, 4, 9));
    }

    @Test public void normalBreaksAndWorldResetsClearAccumulatedEvidence() {
        FastMineTiming timing = new FastMineTiming();
        BlockPos position = new BlockPos(0, 64, 0);
        for (int index = 0; index < 2; index++) {
            progress(timing, 1, position, index * 1000L, 40);
            assertNull(timing.completed(position, index * 1000L + 350L));
        }
        progress(timing, 1, position, 2000L, 10);
        assertNull(timing.completed(position, 2450L));
        progress(timing, 1, position, 3000L, 40);
        assertNull(timing.completed(position, 3350L));
        timing.clear();
        progress(timing, 1, position, 4000L, 40);
        assertNull(timing.completed(position, 4350L));
    }

    @Test public void ignoresSharedBlocksLateStartsAndCancelledMining() {
        FastMineTiming timing = new FastMineTiming();
        BlockPos position = new BlockPos(0, 64, 0);
        for (int index = 0; index < 4; index++) {
            long start = index * 1000L;
            progress(timing, 1, position, start, 40);
            timing.progress(2, position, 0, 40, start + 10L);
            assertNull(timing.completed(position, start + 350L));
        }
        timing.progress(1, position, 5, 40, 5000L);
        timing.progress(1, position, 9, 40, 5300L);
        assertNull(timing.completed(position, 5350L));
        progress(timing, 1, position, 6000L, 40);
        timing.cancel(position);
        assertNull(timing.completed(position, 6350L));
    }

    @Test public void allowsResetAnimationBeforeTheMatchingBlockRemovalButExpiresAborts() {
        FastMineTiming timing = new FastMineTiming();
        BlockPos position = new BlockPos(0, 64, 0);
        for (int index = 0; index < 3; index++) {
            long start = index * 1000L;
            progress(timing, 1, position, start, 40);
            timing.progress(1, position, -1, 0, start + 310L);
            Integer result = timing.completed(position, start + 350L);
            if (index == 2) assertEquals(Integer.valueOf(1), result); else assertNull(result);
        }
        progress(timing, 1, position, 4000L, 40);
        timing.progress(1, position, -1, 0, 4310L);
        assertNull(timing.completed(position, 4800L));
    }

    @Test public void accountsForEfficiencyHasteAndToolUpgradesWithoutEnvironmentalPenalties() {
        assertEquals(0, FastMineCheck.conservativeTicks(-1F, 8F, 0, -1));
        assertEquals(0, FastMineCheck.conservativeTicks(Float.NaN, 8F, 0, -1));
        assertTrue(FastMineCheck.conservativeTicks(50F, 8F, 5, -1) < FastMineCheck.conservativeTicks(50F, 8F, 0, -1));
        assertTrue(FastMineCheck.conservativeTicks(50F, 8F, 5, 4) < FastMineCheck.conservativeTicks(50F, 8F, 5, 1));
        assertEquals(FastMineCheck.conservativeTicks(3F, 8F, 0, -1), FastMineCheck.conservativeTicks(3F, 8F, 0, 1));
        FastMineTiming timing = new FastMineTiming();
        BlockPos position = new BlockPos(0, 64, 0);
        for (int index = 0; index < 4; index++) {
            long start = index * 1000L;
            progress(timing, 1, position, start, 40);
            timing.progress(1, position, 9, 3, start + 320L);
            assertNull(timing.completed(position, start + 350L));
        }
    }

    @Test public void evidenceExpiresInsteadOfAccumulatingAcrossDistantMiningSessions() {
        FastMineTiming timing = new FastMineTiming();
        BlockPos position = new BlockPos(0, 64, 0);
        progress(timing, 1, position, 0L, 40);
        assertNull(timing.completed(position, 350L));
        progress(timing, 1, position, 1000L, 40);
        assertNull(timing.completed(position, 1350L));
        progress(timing, 1, position, 40000L, 40);
        assertNull(timing.completed(position, 40350L));
    }

    private static void progress(FastMineTiming timing, int entity, BlockPos position, long start, int ticks) {
        timing.progress(entity, position, 0, ticks, start);
        timing.progress(entity, position, 4, ticks, start + 150L);
        timing.progress(entity, position, 9, ticks, start + 300L);
    }
}
