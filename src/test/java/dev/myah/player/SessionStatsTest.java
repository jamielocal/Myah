package dev.myah.player;

import dev.myah.bedwars.BedWarsGameState;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SessionStatsTest {
    @Test public void countsLocalKillsIncludingFinalKillsAndRanks() {
        SessionStats stats = new SessionStats();
        stats.onChat("Victim was killed by Jamie.", "Jamie", true);
        stats.onChat("[VIP] Victim was thrown into the void by [MVP+] Jamie. FINAL KILL!", "Jamie", true);
        stats.onChat("\u00a7cVictim was slain by \u00a7aJamie!", "Jamie", true);
        stats.onChat("Victim was killed by SomeoneElse.", "Jamie", true);
        stats.onChat("Jamie was killed by SomeoneElse.", "Jamie", true);
        stats.onChat("Jamie was killed by Jamie.", "Jamie", true);
        stats.onChat("Party > Victim was killed by Jamie.", "Jamie", true);
        stats.onChat("Victim was killed by Jamie.", "Jamie", false);
        assertEquals(3, stats.snapshot()[0]);
    }

    @Test public void countsOnlyBedsCreditedToLocalPlayer() {
        SessionStats stats = new SessionStats();
        stats.onChat("BED DESTRUCTION > Red Bed was destroyed by Jamie!", "Jamie", true);
        stats.onChat("BED DESTRUCTION > Blue Bed was deep fried by [MVP+] Jamie!", "Jamie", true);
        stats.onChat("BED DESTRUCTION > Green Bed was destroyed by Other!", "Jamie", true);
        stats.onChat("Party > BED DESTRUCTION > Red Bed was destroyed by Jamie!", "Jamie", true);
        assertEquals(2, stats.snapshot()[1]);
    }

    @Test public void countsGamesOnceAcrossTransientUnknownStates() {
        SessionStats stats = new SessionStats();
        stats.onGameState(BedWarsGameState.PRE_GAME);
        stats.onGameState(BedWarsGameState.IN_GAME);
        stats.onGameState(BedWarsGameState.UNKNOWN);
        stats.onGameState(BedWarsGameState.IN_GAME);
        stats.onGameState(BedWarsGameState.ENDED);
        assertEquals(1, stats.snapshot()[2]);
        stats.onGameState(BedWarsGameState.PRE_GAME);
        stats.onGameState(BedWarsGameState.IN_GAME);
        assertEquals(2, stats.snapshot()[2]);
        stats.disconnected();
        assertEquals(2, stats.snapshot()[2]);
    }

    @Test public void deduplicatesSuccessfulStatsChecksAndResetsAllTotals() {
        SessionStats stats = new SessionStats();
        UUID player = UUID.randomUUID();
        stats.checked(player);
        stats.checked(player);
        stats.checked(null);
        stats.checked(UUID.randomUUID());
        stats.onGameState(BedWarsGameState.IN_GAME);
        assertArrayEquals(new int[] {0, 0, 1, 2}, stats.snapshot());
        stats.reset();
        assertArrayEquals(new int[] {0, 0, 0, 0}, stats.snapshot());
        stats.onGameState(BedWarsGameState.IN_GAME);
        assertEquals(0, stats.snapshot()[2]);
    }
}
