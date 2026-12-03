package dev.myah.alert;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import dev.myah.api.stats.PlayerStatsResult;
import java.util.UUID;
import org.junit.Test;

public final class HackerRiskTest {
    @Test public void legacyHeuristicsRequireEnoughObservedGames() {
        PlayerStatsResult stats = new PlayerStatsResult(UUID.randomUUID(), "Player", false, 10, 20D, 20D, 2D, 0, "AVAILABLE")
            .withBedWarsTotals(500, 2, 7);
        assertFalse(HackerRisk.evaluate("Player1234", stats, true, System.currentTimeMillis()).isAdvisory());
    }

    @Test public void explainsAHighRiskCombinationWithoutCallingItProof() {
        PlayerStatsResult stats = new PlayerStatsResult(UUID.randomUUID(), "Player", false, 10, 12D, 7D, 2D, 0, "AVAILABLE", System.currentTimeMillis())
            .withBedWarsTotals(600, 50, 120);
        HackerRisk risk = HackerRisk.evaluate("Player1234", stats, true, System.currentTimeMillis());
        assertTrue(risk.isAdvisory()); assertTrue(risk.getReasons().size() >= 2);
    }

    @Test public void flagsConfiguredNamePrefixesWithoutWaitingForStats() {
        assertTrue(HackerRisk.evaluate("tzi_example", null, false, 0L).isAdvisory());
        assertTrue(HackerRisk.evaluate("MOG_Player", null, false, 0L).isAdvisory());
        assertTrue(HackerRisk.evaluate("Sv2Anything", null, false, 0L).isAdvisory());
    }
    @Test public void flagsBelowTenStarsAtEightFkdrWithoutGameMinimum() {
        PlayerStatsResult stats = stats(9, 8D);
        HackerRisk risk = HackerRisk.evaluate("Player", stats, false, 0L);
        assertTrue(risk.isAdvisory());
        assertTrue(risk.getReasons().get(0).contains("below 10 stars"));
        assertFalse(HackerRisk.evaluate("Player", stats(10, 8D), false, 0L).isAdvisory());
        assertFalse(HackerRisk.evaluate("Player", stats(9, 7.99D), false, 0L).isAdvisory());
        assertFalse(HackerRisk.evaluate("Player", PlayerStatsResult.unavailable(UUID.randomUUID(), "Player", "ERROR"), false, 0L).isAdvisory());
    }

    @Test public void matchesWholeNameTermsAnywhereIgnoringCase() {
        for (String term : new String[] {"Fernan", "zzxgp", "mogalts", "ravealts", "localts", "hypixel",
            "watchdog", "dort", "Raven", "cheat", "Nerdy", "Myau", "Vape", "Rise"}) {
            assertTrue(term, HackerRisk.evaluate("x" + term.toUpperCase(java.util.Locale.ROOT) + "x", null, false, 0L).isAdvisory());
        }
        assertFalse(HackerRisk.evaluate("Rav", null, false, 0L).isAdvisory());
        assertFalse(HackerRisk.evaluate(null, null, false, 0L).isAdvisory());
    }

    private static PlayerStatsResult stats(int stars, double fkdr) {
        return new PlayerStatsResult(UUID.randomUUID(), "Player", false, stars, fkdr, 1D, 1D, 0, "AVAILABLE");
    }
}
