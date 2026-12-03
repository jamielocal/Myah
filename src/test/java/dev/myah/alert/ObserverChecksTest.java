package dev.myah.alert;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ObserverChecksTest {
    @Test public void aimAssistRequiresTwentyFiveYawTicksAndUnchangedPitch() {
        MyahConfig.Detection config = none(); config.aimAssist = true;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        ObserverChecks.Observation player = player();
        player.yaw = 2F;
        for (int tick = 1; tick < 25; tick++) {
            player.tick = tick; tracker.update(player);
            assertNull(check(config, player, tracker)); tracker.endTick(player);
        }
        player.tick = 25; tracker.update(player);
        assertEquals("AimAssist", check(config, player, tracker).check);
        player.pitch = 80F;
        assertNull(check(config, player, tracker));
        player.pitch = -80F;
        assertNull(check(config, player, tracker));
        player.pitch = .1F; tracker.update(player);
        assertNull(check(config, player, tracker));
    }

    @Test public void autoClickerCountsTenThreeToZeroSwingTransitions() {
        MyahConfig.Detection config = none(); config.autoClicker = true;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        ObserverChecks.Observation player = player(); player.swinging = true;
        for (int count = 1; count <= 10; count++) {
            player.swing = 3; tracker.update(player); tracker.endTick(player);
            player.swing = 0; tracker.update(player); tracker.endTick(player);
            if (count < 10) assertNull(check(config, player, tracker));
        }
        assertEquals("AutoClicker", check(config, player, tracker).check);
        player.distanceSq = 700D; assertNull(check(config, player, tracker));
        player.distanceSq = 699.99D; player.fishingRod = true; assertNull(check(config, player, tracker));
        player.fishingRod = false; player.creative = true; assertNull(check(config, player, tracker));
        player.creative = false; tracker.lastBreakAnim = 5; tracker.update(player);
        assertEquals(0, tracker.quickSwings);
    }

    @Test public void autoBlockRequiresFifteenSwingingAndBlockingTicks() {
        MyahConfig.Detection config = none(); config.autoBlock = true;
        ObserverChecks.Observation player = player(); player.swinging = player.blocking = true;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        for (int tick = 1; tick <= 15; tick++) {
            tracker.update(player); tracker.endTick(player);
            if (tick < 15) assertNull(check(config, player, tracker));
        }
        assertEquals("AutoBlock", check(config, player, tracker).check);
        player.blocking = false; tracker.update(player);
        assertNull(check(config, player, tracker));
    }

    @Test public void removedBlinkEventsDoNotFlagEvenWithOldSavedSettings() {
        com.google.gson.Gson gson = new com.google.gson.Gson();
        com.google.gson.JsonObject saved = gson.toJsonTree(none()).getAsJsonObject();
        saved.addProperty("blink", true); saved.addProperty("nuker", true);
        MyahConfig.Detection config = gson.fromJson(saved, MyahConfig.Detection.class);
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        tracker.lastSprintTicks = 2; tracker.lastRestTicks = 6; tracker.maxHorizontal = 1D;
        assertNull(check(config, player(), tracker));
    }

    @Test public void legitScaffoldRequiresThreeFreshSneaksAtSwingOne() {
        MyahConfig.Detection config = none(); config.legitScaffold = true;
        ObserverChecks.Observation player = player(); player.swinging = player.holdingBlock = true; player.pitch = 65F;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        for (int count = 1; count <= 3; count++) {
            player.swing = 0; player.sneaking = false; tracker.update(player); tracker.endTick(player);
            player.swing = 1; player.sneaking = true; tracker.update(player); tracker.endTick(player);
            if (count < 3) assertNull(check(config, player, tracker));
        }
        assertEquals("LegitScaffold", check(config, player, tracker).check);
        player.pitch = 64.99F; tracker.update(player);
        assertEquals(0, tracker.perfectSneaks);
    }

    @Test public void noFallStartsOnExactlyTenStillTicksAndChecksLandingDistance() {
        MyahConfig.Detection config = none(); config.noFall = true;
        ObserverChecks.Observation player = player(); player.y = 100D; player.belowAir = true;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        tracker.stillTicks = 9; check(config, player, tracker); assertNull(tracker.fallStart);
        tracker.stillTicks = 10; check(config, player, tracker); assertNotNull(tracker.fallStart);
        tracker.stillTicks = 0; tracker.lastFallingTicks = 5; player.belowAir = false; player.y = 95D;
        assertEquals("NoFall", check(config, player, tracker).check); assertNull(tracker.fallStart);
        tracker.fallStart = new double[]{0D, 100D, 0D}; player.hurtTime = 1;
        assertNull(check(config, player, tracker)); assertNull(tracker.fallStart);
        player.hurtTime = 0; player.x = 12D; tracker.fallStart = new double[]{0D, 100D, 0D};
        assertNull(check(config, player, tracker));
        player.x = 0D; tracker.lastFallingTicks = 6; tracker.fallStart = new double[]{0D, 100D, 0D};
        assertNull(check(config, player, tracker));
    }

    @Test public void noSlowPreservesElevenTicksPointZeroEightAndThirtyFiveTickGrace() {
        MyahConfig.Detection config = none(); config.noSlow = true;
        ObserverChecks.Observation player = player(); player.tick = 35;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        tracker.useSprintTicks = 10; tracker.maxHorizontal = .08D; assertNull(check(config, player, tracker));
        tracker.useSprintTicks = 11; player.tick = 34; assertNull(check(config, player, tracker));
        player.tick = 35; assertEquals("NoSlow", check(config, player, tracker).check);
        tracker.maxHorizontal = .0799D; assertNull(check(config, player, tracker));
        player.sprinting = player.using = true; player.riding = true; tracker.update(player);
        assertEquals(0, tracker.useSprintTicks);
        player.riding = false; player.inWater = true; tracker.update(player);
        assertEquals(0, tracker.useSprintTicks);
    }

    @Test public void scaffoldRequiresSourcePostureAndFourAirBlocksBelow() {
        MyahConfig.Detection config = none(); config.scaffold = true;
        ObserverChecks.Observation player = player(); player.dx = .07D; player.pitch = player.previousPitch = 65F;
        player.swinging = player.holdingBlock = true;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        for (int tick = 1; tick <= 25; tick++) {
            player.tick = tick; tracker.update(player); tracker.endTick(player);
            if (tick < 25) assertNull(check(config, player, tracker));
        }
        assertNull(ObserverChecks.evaluate(config, player, tracker, () -> false));
        assertEquals("Scaffold", check(config, player, tracker).check);
        tracker.lastDeltaYTick = 25; assertNull(check(config, player, tracker));
        tracker.scaffoldTicks = 26; assertEquals("Scaffold", check(config, player, tracker).check);
        tracker.lastSneakTick = 1; assertNull(check(config, player, tracker));
    }

    @Test public void protocolUsesNinetyTwoDegreeBoundaryWithoutSubstitutingPacketChecks() {
        MyahConfig.Detection config = none(); config.protocol = true;
        ObserverChecks.Observation player = player(); ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        player.pitch = 91.99F; assertNull(check(config, player, tracker));
        player.pitch = 92F; assertEquals("Protocol", check(config, player, tracker).check);
        player.pitch = -92F; assertEquals("Protocol", check(config, player, tracker).check);
    }

    @Test public void oneHigherPriorityCheckWinsEachTickAndTogglesTakeEffectImmediately() {
        MyahConfig.Detection config = none(); config.aimAssist = config.autoClicker = config.autoBlock = true;
        ObserverChecks.Observation player = player();
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker();
        tracker.yawTicks = 25; tracker.quickSwings = 10; tracker.swingBlockTicks = 15;
        assertEquals("AimAssist", check(config, player, tracker).check);
        config.aimAssist = false; assertEquals("AutoClicker", check(config, player, tracker).check);
        config.autoClicker = false; assertEquals("AutoBlock", check(config, player, tracker).check);
        config.autoBlock = false; assertNull(check(config, player, tracker));
    }

    @Test public void horizontalMotionIsMaximumAxisRatherThanEuclideanDistance() {
        ObserverChecks.Observation player = player(); player.dx = .06D; player.dz = .06D;
        ObserverChecks.Tracker tracker = new ObserverChecks.Tracker(); tracker.update(player);
        assertEquals(.06D, tracker.maxHorizontal, 0D);
        assertEquals(0, tracker.horizontalTicks);
    }

    @Test public void fastMineStagesAreExactlyFiveThroughNine() {
        for (int stage = -1; stage <= 255; stage++) assertEquals(stage >= 5 && stage <= 9, ObserverChecks.fastMineStage(stage));
    }

    private static ObserverChecks.Observation player() {
        ObserverChecks.Observation player = new ObserverChecks.Observation(); player.tick = 100; return player;
    }
    private static ObserverChecks.Flag check(MyahConfig.Detection config, ObserverChecks.Observation player, ObserverChecks.Tracker tracker) {
        return ObserverChecks.evaluate(config, player, tracker, () -> true);
    }
    private static MyahConfig.Detection none() {
        MyahConfig.Detection config = new MyahConfig.Detection();
        config.aimAssist = config.autoClicker = config.autoBlock = config.legitScaffold = false;
        config.noFall = config.noSlow = config.scaffold = config.protocol = false;
        return config;
    }
}
