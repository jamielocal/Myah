package dev.myah.bedwars;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import org.junit.Test;

public class BedFootSearchTest {
    private static final BlockPos ORIGIN = new BlockPos(0, 64, 0);

    private static void bed(BedFootSearch search, BlockPos foot, EnumFacing facing) {
        search.accept(foot, false, facing);
        search.accept(foot.offset(facing), true, facing);
    }

    @Test
    public void pairsHeadAndFootIntoOneBed() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        bed(search, new BlockPos(5, 64, 3), EnumFacing.EAST);
        assertEquals(1, search.candidateCount());
        BedFootSearch.Bed bed = search.result();
        assertEquals(new BlockPos(5, 64, 3), bed.foot);
        assertEquals(new BlockPos(6, 64, 3), bed.head);
        assertTrue(bed.complete);
    }

    @Test
    public void headSeenFirstResolvesToSameFoot() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        search.accept(new BlockPos(2, 64, -4), true, EnumFacing.NORTH);
        search.accept(new BlockPos(2, 64, -3), false, EnumFacing.NORTH);
        assertEquals(1, search.candidateCount());
        assertEquals(new BlockPos(2, 64, -3), search.result().foot);
        assertTrue(search.result().complete);
    }

    @Test
    public void dedupesRepeatedObservationsOfTheSameHalf() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        for (int i = 0; i < 3; i++) bed(search, new BlockPos(1, 64, 1), EnumFacing.SOUTH);
        assertEquals(1, search.candidateCount());
    }

    @Test
    public void picksNearestBedToOrigin() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        bed(search, new BlockPos(20, 64, 0), EnumFacing.EAST);
        bed(search, new BlockPos(-6, 64, 2), EnumFacing.WEST);
        bed(search, new BlockPos(0, 66, 15), EnumFacing.SOUTH);
        assertEquals(new BlockPos(-6, 64, 2), search.result().foot);
    }

    @Test
    public void completeBedBeatsCloserLoneHalf() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        search.accept(new BlockPos(1, 64, 0), true, EnumFacing.EAST);
        bed(search, new BlockPos(10, 64, 0), EnumFacing.EAST);
        BedFootSearch.Bed bed = search.result();
        assertEquals(new BlockPos(10, 64, 0), bed.foot);
        assertTrue(bed.complete);
    }

    @Test
    public void loneHalfIsUsedWhenNothingCompleteExists() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        search.accept(new BlockPos(4, 64, 4), true, EnumFacing.WEST);
        BedFootSearch.Bed bed = search.result();
        assertEquals(new BlockPos(5, 64, 4), bed.foot);
        assertEquals(new BlockPos(4, 64, 4), bed.head);
        assertFalse(bed.complete);
    }

    @Test
    public void mismatchedFacingDoesNotPairAdjacentHalves() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        search.accept(new BlockPos(3, 64, 0), false, EnumFacing.EAST);
        search.accept(new BlockPos(4, 64, 0), true, EnumFacing.NORTH);
        assertEquals(2, search.candidateCount());
        assertFalse(search.result().complete);
    }

    @Test
    public void bedStraddlingTheBoxEdgeCountsWhenOneHalfIsInside() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        bed(search, new BlockPos(25, 64, 0), EnumFacing.EAST);
        assertEquals(new BlockPos(25, 64, 0), search.result().foot);
        assertTrue(search.result().complete);
    }

    @Test
    public void ignoresBedsEntirelyOutsideTheBox() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        bed(search, new BlockPos(26, 64, 0), EnumFacing.EAST);
        bed(search, new BlockPos(0, 75, 0), EnumFacing.EAST);
        assertNull(search.result());
    }

    @Test
    public void verticalFacingIsRejected() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        search.accept(new BlockPos(1, 64, 1), false, EnumFacing.UP);
        assertEquals(0, search.candidateCount());
        assertNull(search.result());
    }

    @Test
    public void equidistantBedsResolveDeterministically() {
        BedFootSearch first = new BedFootSearch(ORIGIN);
        bed(first, new BlockPos(8, 64, 0), EnumFacing.NORTH);
        bed(first, new BlockPos(-8, 64, 0), EnumFacing.NORTH);
        BedFootSearch second = new BedFootSearch(ORIGIN);
        bed(second, new BlockPos(-8, 64, 0), EnumFacing.NORTH);
        bed(second, new BlockPos(8, 64, 0), EnumFacing.NORTH);
        assertEquals(first.result().foot, second.result().foot);
    }

    @Test
    public void centerSitsBetweenTheHalves() {
        BedFootSearch search = new BedFootSearch(ORIGIN);
        bed(search, new BlockPos(2, 64, 2), EnumFacing.SOUTH);
        BedFootSearch.Bed bed = search.result();
        assertEquals(2.5D, bed.centerX(), 1e-9);
        assertEquals(3D, bed.centerZ(), 1e-9);
    }
}
