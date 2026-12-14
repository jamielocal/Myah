package dev.myah.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import dev.myah.api.stats.PlayerStatsResult;
import java.util.UUID;
import org.junit.Test;

public class OnlineStatusTest {
    @Test
    public void describesTheLiveStatusResponse() {
        assertEquals("Jamie is ONLINE - Bedwars (Doubles) on Lotus", OnlineStatus.fromStatus("Jamie",
            "{\"success\":true,\"session\":{\"online\":true,\"gameType\":\"BEDWARS\",\"mode\":\"BEDWARS_EIGHT_TWO\",\"map\":\"Lotus\"}}"));
        assertEquals("Jamie is OFFLINE (or hides their status)",
            OnlineStatus.fromStatus("Jamie", "{\"session\":{\"online\":false}}"));
        assertNull(OnlineStatus.fromStatus("Jamie", "not json"));
    }

    @Test
    public void estimatesFromProfileTimesWithoutAKey() {
        PlayerStatsResult online = stats().withSession(10_000L, 5_000L);
        assertTrue(OnlineStatus.fromProfile("Jamie", online, 70_000L).startsWith("Jamie looks ONLINE (joined 1 min ago"));
        PlayerStatsResult offline = stats().withSession(5_000L, 10_000L);
        assertTrue(OnlineStatus.fromProfile("Jamie", offline, 70_000L).startsWith("Jamie looks OFFLINE (last seen 1 min ago"));
        assertTrue(OnlineStatus.fromProfile("Jamie", stats(), 70_000L).startsWith("Can't tell"));
    }

    private static PlayerStatsResult stats() {
        return new PlayerStatsResult(UUID.randomUUID(), "Jamie", false, 1, 1D, 1D, 1D, 0, "AVAILABLE");
    }
}
