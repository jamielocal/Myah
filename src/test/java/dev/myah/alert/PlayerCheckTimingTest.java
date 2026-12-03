package dev.myah.alert;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PlayerCheckTimingTest {
    @Test public void acceptsLegalPitchEndpointsAndRejectsImpossiblePitch() {
        assertFalse(PlayerCheckService.illegalPitch(90F));
        assertFalse(PlayerCheckService.illegalPitch(-90F));
        assertFalse(PlayerCheckService.illegalPitch(0F));
        assertTrue(PlayerCheckService.illegalPitch(AimCheck.decode((byte) 65)));
        assertTrue(PlayerCheckService.illegalPitch(AimCheck.decode((byte) -65)));
        assertTrue(PlayerCheckService.illegalPitch(Float.NaN));
        assertTrue(PlayerCheckService.illegalPitch(Float.POSITIVE_INFINITY));
    }

    @Test public void autoArmorRequiresThreeSingleSlotUpgradesDuringMovement() {
        AutoArmorTiming check = new AutoArmorTiming();
        assertFalse(check.observe(new int[]{1, 1, 1, 1}, 0D, false, true, 0L));
        assertFalse(check.observe(new int[]{2, 1, 1, 1}, .6D, false, true, 50L));
        assertFalse(check.observe(new int[]{2, 2, 1, 1}, .6D, false, true, 100L));
        assertTrue(check.observe(new int[]{2, 2, 2, 1}, .6D, false, true, 150L));
    }

    @Test public void initialEquipmentAndSimultaneousServerUpgradesAreNotAutoArmor() {
        AutoArmorTiming check = new AutoArmorTiming();
        assertFalse(check.observe(new int[]{0, 0, 0, 0}, .6D, false, true, 0L));
        assertFalse(check.observe(new int[]{1, 1, 1, 1}, .6D, false, true, 50L));
        assertFalse(check.observe(new int[]{2, 2, 2, 2}, .6D, false, true, 100L));
        assertFalse(check.observe(new int[]{3, 3, 3, 3}, .6D, false, true, 150L));
    }

    @Test public void armorHeldRecentlyExemptsRightClickEquipping() {
        AutoArmorTiming check = new AutoArmorTiming();
        check.observe(new int[]{1, 1, 1, 1}, 0D, true, true, 0L);
        assertFalse(check.observe(new int[]{2, 1, 1, 1}, .6D, false, true, 50L));
        assertFalse(check.observe(new int[]{2, 2, 1, 1}, .6D, false, true, 100L));
        assertFalse(check.observe(new int[]{2, 2, 2, 1}, .6D, false, true, 150L));
    }

    @Test public void stationaryUpgradesAndPositionJumpsAreNotAutoArmor() {
        for (double distance : new double[]{0D, .49D, 3D, 10D}) {
            AutoArmorTiming check = new AutoArmorTiming();
            check.observe(new int[]{1, 1, 1, 1}, 0D, false, true, 0L);
            assertFalse(check.observe(new int[]{2, 1, 1, 1}, distance, false, true, 50L));
            assertFalse(check.observe(new int[]{2, 2, 1, 1}, distance, false, true, 100L));
            assertFalse(check.observe(new int[]{2, 2, 2, 1}, distance, false, true, 150L));
        }
    }

    @Test public void interruptedObservationDropsAutoArmorEvidence() {
        AutoArmorTiming check = new AutoArmorTiming();
        check.observe(new int[]{1, 1, 1, 1}, 0D, false, true, 0L);
        check.observe(new int[]{2, 1, 1, 1}, .6D, false, true, 50L);
        check.observe(new int[]{2, 2, 1, 1}, .6D, false, true, 100L);
        assertFalse(check.observe(new int[]{2, 2, 2, 1}, .6D, false, true, 1000L));
        assertFalse(check.observe(new int[]{2, 2, 2, 2}, .6D, false, true, 1050L));
    }

}
