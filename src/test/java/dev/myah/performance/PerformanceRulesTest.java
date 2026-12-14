package dev.myah.performance;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PerformanceRulesTest {
    private static final PerformanceRules.Kind MOB = PerformanceRules.Kind.MOB;
    private static final PerformanceRules.Kind STAND = PerformanceRules.Kind.ARMOR_STAND;

    @Test
    public void neverSkipsPlayersOrBosses() {
        assertFalse(PerformanceRules.skipModel(PerformanceRules.Kind.PLAYER, 1e9, 16, 8, true, true));
        assertFalse(PerformanceRules.skipModel(PerformanceRules.Kind.BOSS, 1e9, 16, 8, true, true));
    }

    @Test
    public void skipsMobsAndStandsBeyondTheirDistance() {
        assertFalse(PerformanceRules.skipModel(MOB, 63 * 63, 64, 48, true, false));
        assertTrue(PerformanceRules.skipModel(MOB, 65 * 65, 64, 48, true, false));
        assertTrue(PerformanceRules.skipModel(STAND, 49 * 49, 64, 48, true, false));
        // At the slider maximum the limit is off.
        assertFalse(PerformanceRules.skipModel(MOB, 1e9, PerformanceRules.NO_DISTANCE_LIMIT, 48, true, false));
    }

    @Test
    public void skipsInvisibleNamelessStandsAtAnyDistanceWhenEnabled() {
        assertTrue(PerformanceRules.skipModel(STAND, 1, 64, 48, true, true));
        assertFalse(PerformanceRules.skipModel(STAND, 1, 64, 48, false, true));
    }

    @Test
    public void nameTagDistanceOfSixtyFourKeepsVanilla() {
        assertFalse(PerformanceRules.skipNameTag(1e9, 64));
        assertTrue(PerformanceRules.skipNameTag(33 * 33, 32));
        assertFalse(PerformanceRules.skipNameTag(31 * 31, 32));
    }

    @Test
    public void capsFramesOnlyWhenUnfocusedOrMinimised() {
        assertEquals(0, PerformanceRules.frameCap(true, true, 30));
        assertEquals(30, PerformanceRules.frameCap(true, false, 30));
        assertEquals(PerformanceRules.MINIMIZED_FPS, PerformanceRules.frameCap(false, false, 30));
        long period = 1_000_000_000L / 30;
        assertEquals(period - 10L, PerformanceRules.frameWaitNanos(1_000L, 1_010L, 30));
        assertEquals(0L, PerformanceRules.frameWaitNanos(1_000L, 1_000L + period + 5L, 30));
        assertEquals(0L, PerformanceRules.frameWaitNanos(1_000L, 1_010L, 0));
        assertEquals(0L, PerformanceRules.frameWaitNanos(0L, 1_010L, 30));
    }

    @Test
    public void trimsOnlyParticlesOverTheCap() {
        assertEquals(500, PerformanceRules.particleExcess(1500, 1000));
        assertEquals(0, PerformanceRules.particleExcess(800, 1000));
        assertEquals(0, PerformanceRules.particleExcess(3999, PerformanceRules.VANILLA_PARTICLE_CAP));
    }
}
