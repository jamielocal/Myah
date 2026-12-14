package dev.myah.alert;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import dev.myah.api.stats.PlayerStatsResult;
import java.util.UUID;
import org.junit.Test;

public class FreshAccountRuleTest {
    private static PlayerStatsResult stats(int stars, double fkdr, double kdr, double wlr, int winstreak) {
        return new PlayerStatsResult(UUID.randomUUID(), "Player", false, stars, fkdr, kdr, wlr, winstreak, "AVAILABLE");
    }

    @Test
    public void flagsAccountsWithEveryStatAtZeroWhateverTheirStars() {
        assertEquals("fresh account (all stats 0.00)", FreshAccountRule.reason(stats(12, 0D, 0D, 0D, 0)));
        assertEquals("fresh account (all stats 0.00)", FreshAccountRule.reason(stats(0, .004D, 0D, 0D, 0)));
    }

    @Test
    public void flagsAnyZeroRatioExceptKills() {
        assertEquals("fresh account (0.00 FKDR, WLR)", FreshAccountRule.reason(stats(3, 0D, 1.2D, 0D, 0)));
        assertEquals("fresh account (0.00 WLR)", FreshAccountRule.reason(stats(3, .8D, 0D, 0D, 0)));
        assertNull(FreshAccountRule.reason(stats(3, .8D, 0D, .5D, 0)));
        assertNull(FreshAccountRule.reason(stats(50, 1.5D, 1.1D, .9D, 2)));
    }

    @Test
    public void ignoresNickedAndUnavailableStats() {
        assertNull(FreshAccountRule.reason(null));
        assertNull(FreshAccountRule.reason(stats(1, 0D, 0D, 0D, 0).asNicked()));
        assertNull(FreshAccountRule.reason(PlayerStatsResult.unavailable(UUID.randomUUID(), "Gone", "ERROR")));
    }
}
