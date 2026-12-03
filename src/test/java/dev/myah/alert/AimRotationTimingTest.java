package dev.myah.alert;

import java.util.EnumSet;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AimRotationTimingTest {
    @Test public void movementOnlyPacketsNeverSupplyZeroYawOrPitch() {
        AimCheck.ReportedRotation rotation = new AimCheck.ReportedRotation();
        net.minecraft.network.play.server.S14PacketEntity movement =
            new net.minecraft.network.play.server.S14PacketEntity.S15PacketEntityRelMove(1, (byte) 4, (byte) 0, (byte) 2, true);
        assertFalse(rotation.update(movement));
        assertTrue(rotation.update(new net.minecraft.network.play.server.S14PacketEntity.S16PacketEntityLook(
            1, (byte) 64, (byte) 16, true)));
        assertEquals(90F, rotation.yaw, 0F);
        assertEquals(22.5F, rotation.pitch, 0F);
        assertTrue(rotation.update(movement));
        assertEquals(90F, rotation.yaw, 0F);
        assertEquals(22.5F, rotation.pitch, 0F);
    }

    @Test public void acceptsVanillasCoarseSmallCorrectionsWhileSettling() {
        Replay replay = new Replay();
        for (int snap = 0; snap < 5; snap++) {
            replay.sample(replay.yaw, 0F, true, 1);
            replay.sample(replay.yaw, 0F, true, 1);
            replay.sample(AimRotationTiming.wrap(replay.yaw + 90F), 0F, true, 1);
            replay.sample(AimRotationTiming.wrap(replay.yaw + 5.625F), 0F, true, 1);
            replay.sample(replay.yaw, 0F, true, 1);
        }
        assertTrue(replay.flags.contains(AimRotationTiming.Check.SNAP_ROTATIONS));
    }

    @Test public void requiresFiveSeparateSnapsThatSettleOnNearbyPlayers() {
        Replay replay = new Replay();
        for (int snap = 0; snap < 4; snap++) replay.snap(true);
        assertTrue(replay.flags.isEmpty());
        replay.snap(true);
        assertEquals(EnumSet.of(AimRotationTiming.Check.SNAP_ROTATIONS), replay.flags);
    }

    @Test public void oneFastFlickAndOrdinaryTrackingDoNotAlert() {
        Replay replay = new Replay();
        replay.snap(true);
        for (int sample = 0; sample < 200; sample++) replay.sample(AimRotationTiming.wrap(replay.yaw + 6F), 0F, true, 1);
        assertTrue(replay.flags.isEmpty());
    }

    @Test public void deceleratingFlicksAndUnsettledTargetChangesAreNotSnapEvidence() {
        Replay replay = new Replay();
        for (int snap = 0; snap < 10; snap++) {
            replay.sample(0F, 0F, true, -1);
            replay.sample(0F, 0F, true, 1);
            replay.sample(0F, 0F, true, 1);
            replay.sample(100F, 0F, true, 1);
            replay.sample(120F, 0F, true, 1);
            replay.sample(125F, 0F, true, 1);
            replay.sample(125F, 0F, true, 1);
        }
        assertTrue(replay.flags.isEmpty());
        replay = new Replay();
        for (int snap = 0; snap < 10; snap++) replay.snap(false);
        assertTrue(replay.flags.isEmpty());
    }

    @Test public void requiresSixExtremeReversalsRatherThanARegularTurn() {
        Replay replay = new Replay();
        for (int sample = 1; sample <= 6; sample++) replay.sample(sample % 2 == 0 ? 0F : 110F, 0F, true, sample % 2);
        assertTrue(replay.flags.isEmpty());
        replay.sample(110F, 0F, true, 1);
        assertEquals(EnumSet.of(AimRotationTiming.Check.AIM_MOVEMENT), replay.flags);
    }

    @Test public void excludesNonCombatRotationsAndRotationsWithoutPlayerAlignment() {
        Replay replay = new Replay();
        for (int sample = 0; sample < 100; sample++) replay.sample(sample % 2 == 0 ? 0F : 110F, 0F, false, 1);
        assertTrue(replay.flags.isEmpty());
        for (int sample = 0; sample < 100; sample++) replay.sample(sample % 2 == 0 ? 0F : 110F, 0F, true, -1);
        assertTrue(replay.flags.isEmpty());
    }

    @Test public void wrapsYawAtTheBoundaryAndDoesNotTreatByteQuantizationAsAimAssistance() {
        Replay replay = new Replay();
        for (int sample = 0; sample < 100; sample++) replay.sample(sample % 2 == 0 ? 179F : -179F, 0F, true, 1);
        assertTrue(replay.flags.isEmpty());
        assertEquals(2F, AimRotationTiming.wrap(-358F), 0F);
        assertEquals(-2F, AimRotationTiming.wrap(358F), 0F);
        assertEquals(-1.40625F, AimCheck.decode((byte) -1), 0F);
        assertEquals(90F, AimCheck.decode((byte) 64), 0F);
    }

    @Test public void packetBurstsGapsAndTimeReversalsResetAllEvidence() {
        for (long interval : new long[] {0L, 1L, 200L, -50L}) {
            Replay replay = new Replay();
            for (int snap = 0; snap < 4; snap++) replay.snap(true);
            replay.time += interval;
            assertTrue(replay.timing.observe(replay.yaw, 0F, replay.time, true, 1).isEmpty());
            replay.snap(true);
            assertTrue(replay.flags.isEmpty());
        }
    }

    @Test public void oldEvidenceAndTeleportResetsCannotCompleteALaterSnapWindow() {
        Replay replay = new Replay();
        for (int snap = 0; snap < 4; snap++) replay.snap(true);
        for (int sample = 0; sample < 220; sample++) replay.sample(replay.yaw, 0F, true, 1);
        replay.snap(true);
        assertTrue(replay.flags.isEmpty());
        replay = new Replay();
        for (int snap = 0; snap < 4; snap++) replay.snap(true);
        replay.timing.clear();
        replay.snap(true);
        assertTrue(replay.flags.isEmpty());
    }

    @Test public void invalidAnglesDiscardEvidenceWithoutProducingAimAlerts() {
        for (float invalid : new float[] {Float.NaN, Float.POSITIVE_INFINITY, 91F, -91F}) {
            Replay replay = new Replay();
            for (int snap = 0; snap < 4; snap++) replay.snap(true);
            replay.sample(replay.yaw, invalid, true, 1);
            replay.snap(true);
            assertTrue(replay.flags.isEmpty());
        }
    }

    private static final class Replay {
        final AimRotationTiming timing = new AimRotationTiming();
        final EnumSet<AimRotationTiming.Check> flags = EnumSet.noneOf(AimRotationTiming.Check.class);
        float yaw;
        long time;
        Replay() { sample(0F, 0F, true, 1); }
        void sample(float yaw, float pitch, boolean combat, int target) {
            time += 50L;
            this.yaw = yaw;
            flags.addAll(timing.observe(yaw, pitch, time, combat, target));
        }
        void snap(boolean settled) {
            sample(yaw, 0F, true, 1);
            sample(yaw, 0F, true, 1);
            sample(yaw == 0F ? 110F : 0F, 0F, true, 1);
            sample(yaw, 0F, true, settled ? 1 : 2);
            sample(yaw, 0F, true, settled ? 1 : 2);
        }
    }
}
