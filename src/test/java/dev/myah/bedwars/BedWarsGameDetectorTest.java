package dev.myah.bedwars;

import java.util.Arrays;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class BedWarsGameDetectorTest {
    @Test public void retainsInGameWhenBedWarsSidebarMomentarilyLacksLifecycleLines() {
        assertEquals(BedWarsGameState.IN_GAME, BedWarsGameDetector.incompleteSidebarState(BedWarsGameState.IN_GAME));
    }

    @Test public void returnsToLobbyForTheBedWarsProfileSidebar() {
        assertEquals(BedWarsGameState.LOBBY, BedWarsGameDetector.sidebarState(
            Arrays.asList("your level: 217", "progress: 14%", "total wins: 42"), BedWarsGameState.IN_GAME));
    }

    @Test public void recognizesExactBedWarsEndResultsWithoutMatchingPlayerNames() {
        assertTrue(BedWarsGameDetector.isEndMessage("Winner: Red Team"));
        assertTrue(BedWarsGameDetector.isEndMessage("Winner - Red Team"));
        assertFalse(BedWarsGameDetector.isEndMessage("Winner_123 fell into the void"));
    }
}
