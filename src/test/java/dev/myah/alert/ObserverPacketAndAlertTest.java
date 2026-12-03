package dev.myah.alert;

import java.util.UUID;
import net.minecraft.util.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ObserverPacketAndAlertTest {
    @Test public void miningNeedsCompletionAndRetainsThePreviousAnimationStage() {
        ObserverMiningState state = new ObserverMiningState();
        UUID player = UUID.randomUUID(); BlockPos position = new BlockPos(1, 2, 3);
        state.animation(player, 42, position, 7);
        assertNull(state.completed(position));
        state.animation(player, 42, position, 255);
        ObserverMiningState.Animation completed = state.completed(position);
        assertEquals(42, completed.entity); assertEquals(7, completed.stage);
        assertNull(state.completed(position));
    }

    @Test public void firstCompletionWithoutEarlierAnimationDoesNotInventABreaker() {
        ObserverMiningState state = new ObserverMiningState(); BlockPos position = new BlockPos(1, 2, 3);
        state.animation(UUID.randomUUID(), 1, position, 255); assertNull(state.completed(position));
    }

    @Test public void completionUsesTheCompletionPositionEvenIfEarlierAnimationWasElsewhere() {
        ObserverMiningState state = new ObserverMiningState(); UUID player = UUID.randomUUID();
        BlockPos first = new BlockPos(1, 2, 3), next = new BlockPos(4, 5, 6);
        state.animation(player, 42, first, 6); state.animation(player, 42, next, 255);
        assertNull(state.completed(first)); assertEquals(6, state.completed(next).stage);
    }

    @Test public void playerAnimationHistoriesStaySeparateAndLifecycleResetClearsBothMaps() {
        ObserverMiningState state = new ObserverMiningState(); UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        BlockPos a = new BlockPos(1, 2, 3), b = new BlockPos(4, 5, 6);
        state.animation(first, 1, a, 5); state.animation(second, 2, b, 9);
        state.animation(first, 1, a, 255); state.animation(second, 2, b, 255);
        assertEquals(5, state.completed(a).stage); state.clear(); assertNull(state.completed(b));
        state.animation(second, 2, b, 255); assertNull(state.completed(b));
    }

    @Test public void cooldownIsInclusiveAndIndependentForEachPlayerAndCheck() {
        ObserverAlertPolicy policy = new ObserverAlertPolicy(); UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(policy.allow(a, "Scaffold", 5F, 10000L));
        assertFalse(policy.allow(a, "Scaffold", 5F, 15000L));
        assertTrue(policy.allow(a, "FastMine", 5F, 10001L));
        assertTrue(policy.allow(b, "Scaffold", 5F, 10001L));
        assertTrue(policy.allow(a, "Scaffold", 5F, 15001L));
    }

    @Test public void zeroCooldownAllowsEveryFlagAndClockRollbackUsesAbsoluteDifference() {
        ObserverAlertPolicy policy = new ObserverAlertPolicy(); UUID player = UUID.randomUUID();
        assertTrue(policy.allow(player, "Scaffold", 5F, 10000L));
        assertFalse(policy.allow(player, "Scaffold", 5F, 5000L));
        assertTrue(policy.allow(player, "Scaffold", 5F, 4999L));
        assertTrue(policy.allow(player, "Scaffold", 0F, 4999L));
        assertTrue(policy.allow(player, "Scaffold", 0F, 4999L));
    }

    @Test public void pingCooldownIsGlobalStrictAndIndependentOfChatAndFlagCooldown() {
        ObserverAlertPolicy policy = new ObserverAlertPolicy();
        assertFalse(policy.ping(false, 10000L)); assertTrue(policy.ping(true, 10000L));
        assertFalse(policy.ping(true, 11500L)); assertTrue(policy.ping(true, 11501L));
        policy.clear(); assertTrue(policy.ping(true, 11502L));
    }

    @Test public void ignoredNamesMatchWholeNamesAndSupportCommaOrSpaceSeparators() {
        assertTrue(PortedAntiCheatService.ignoredName("Friend_1", "Someone, friend_1 Other"));
        assertFalse(PortedAntiCheatService.ignoredName("Friend", "Friend_1, Other"));
        assertFalse(PortedAntiCheatService.ignoredName("Friend", null));
    }
}
