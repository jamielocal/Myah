package dev.myah.player;

import dev.myah.api.stats.PlayerStatsResult;
import java.util.Arrays;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PlayerTrackerTest {
    @Test public void gameRosterRetainsPlayersWithoutVisibleEntityUpdates() {
        assertTrue(PlayerTracker.retainsGameRoster(true));
        assertFalse(PlayerTracker.retainsGameRoster(false));
    }

    @Test public void parsesSkyWarsModeAndTeamLinesOnlyWithinTheSupportedRange() {
        assertEquals("Normal", PlayerTracker.skyWarsMode("Mode: Normal"));
        assertEquals("Player_12", PlayerTracker.skyWarsTeamMember("Team #12: Player_12"));
        assertEquals("Player", PlayerTracker.skyWarsTeamMember("\u00a7eTeam #1: \u00a7fPlayer"));
        assertEquals(null, PlayerTracker.skyWarsTeamMember("Team #13: Player"));
        assertEquals(null, PlayerTracker.skyWarsMode("Mode:"));
        assertEquals(Arrays.asList("Alpha", "Beta"), PlayerTracker.parseSkyWarsWhoNames(
            "Mode: Insane\nTeam #1: Alpha\nTeam #12: Beta"));
        assertTrue(PlayerTracker.isSkyWarsEndMessage("Winner: Alpha"));
        assertTrue(PlayerTracker.isSkyWarsEndMessage("You died!"));
        assertFalse(PlayerTracker.isSkyWarsEndMessage("Cages opened!"));
        assertEquals("Victim", PlayerTracker.skyWarsDeathVictim("\u00a7cVictim\u00a7r was killed by \u00a7bKiller"));
        assertEquals(null, PlayerTracker.skyWarsDeathVictim("Victim fell into the void"));
    }

    @Test public void parsesNormalWhoResponsesForRepeatedLookups() {
        assertEquals(Arrays.asList("Alpha", "Beta"), PlayerTracker.parseWhoNames("Online: Alpha, Beta"));
    }

    @Test public void safelistsOnlyTheKilledPlayerFromCyanBoldFinalKillChat() {
        TrackedPlayer victim = new TrackedPlayer(UUID.randomUUID(), "Victim");
        TrackedPlayer killer = new TrackedPlayer(UUID.randomUUID(), "Killer");
        assertEquals("Victim", PlayerTracker.killMessageVictim("Victim was killed by Killer."));
        assertEquals("Killer", PlayerTracker.killMessageKiller("Victim was killed by Killer."));
        assertEquals("Victim", PlayerTracker.killMessageVictim("Victim was thrown into the void by Killer"));
        assertEquals(null, PlayerTracker.killMessageVictim("Victim fell into the void"));
        assertEquals("Victim", PlayerTracker.finalKillVictim("Victim was slain by Killer FINAL KILL!",
            "\u00a7cVictim\u00a77 was slain by \u00a7cKiller \u00a7b\u00a7lFINAL KILL!", Arrays.asList(killer, victim)));
        assertEquals("Victim", PlayerTracker.finalKillVictim("[MVP+] Victim was slain by [VIP] Killer FINAL KILL!",
            "\u00a7cVictim\u00a77 was slain by \u00a7cKiller \u00a7b\u00a7lFINAL KILL!", Arrays.asList(killer, victim)));
        assertEquals("Victim", PlayerTracker.finalKillVictim("Victim fell into the void. FINAL KILL!",
            "\u00a7cVictim\u00a77 fell into the void. \u00a7b\u00a7lFINAL KILL!", Arrays.asList(killer, victim)));
        assertEquals(null, PlayerTracker.finalKillVictim("Victim was slain by Killer FINAL KILL!",
            "\u00a7cVictim\u00a77 was slain by \u00a7cKiller \u00a7b\u00a7lFINAL KILL!", Arrays.asList(killer)));
        assertEquals(null, PlayerTracker.finalKillVictim("Victim was slain by Killer",
            "\u00a7cVictim\u00a77 was slain by \u00a7cKiller", Arrays.asList(killer, victim)));
    }

    @Test public void includesProviderAndCommunityTagsInAnnouncements() {
        assertEquals("urchin:Sniper:Urchin Sniper; myah:Community:Reviewed tag; local:Watch:Local note", PlayerTracker.providerFlagMessage(Arrays.asList(
            new dev.myah.api.flags.PlayerFlag("urchin", "Sniper", "Urchin Sniper", 1D, 1L),
            new dev.myah.api.flags.PlayerFlag("myah", "Community", "Reviewed tag", 1D, 1L),
            new dev.myah.api.flags.PlayerFlag("local", "Watch", "Local note", 1D, 1L))));
    }

    @Test public void keepsServiceFailuresAsErrorsButMarksMissingStatsAsNick() {
        PlayerStatsResult missing = PlayerTracker.nickIfStatsMissing(PlayerStatsResult.unavailable(UUID.randomUUID(), "Nick", "MISSING"));
        assertTrue(missing.isNicked());
        assertFalse(PlayerTracker.nickIfStatsMissing(PlayerStatsResult.unavailable(UUID.randomUUID(), "Error", "RATE_LIMITED")).isNicked());
        assertEquals(0xFFFF5555, PlayerTracker.teamColor("\u00a77[R] \u00a7c"));
    }
}
