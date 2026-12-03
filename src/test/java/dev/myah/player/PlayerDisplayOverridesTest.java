package dev.myah.player;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PlayerDisplayOverridesTest {
    @Test public void overlaysStatsAndUrchinTagsWithoutChangingTrackedPlayer() {
        UUID uuid = UUID.fromString("123e4567-e89b-12d3-a456-426655440000");
        TrackedPlayer player = new TrackedPlayer(uuid, "RealName");
        player.setStats(new PlayerStatsResult(uuid, "RealName", false, 25, 1.25D, .5D, .3D, 4, "AVAILABLE"));
        player.setFlags(Arrays.asList(
            new PlayerFlag("urchin", "Real Urchin", "provider result", 1D, 1L),
            new PlayerFlag("local", "Watch", "local result", 1D, 1L)));

        PlayerDisplayOverrides overrides = new PlayerDisplayOverrides();
        overrides.apply(uuid, "FakeName", "450", "2.5", "", "", "10", "Blatant, Closet");

        assertTrue(overrides.has(uuid));
        assertEquals("FakeName", overrides.name(player));
        assertEquals(450, overrides.stats(player).getStars());
        assertEquals(2.5D, overrides.stats(player).getFkdr(), 0D);
        assertEquals(.5D, overrides.stats(player).getKdr(), 0D);
        assertEquals(25, player.getStats().getStars());
        List<PlayerFlag> flags = overrides.flags(player);
        assertEquals(3, flags.size());
        assertEquals("Watch", flags.get(0).getTag());
        assertEquals("Blatant", flags.get(1).getTag());
        assertEquals("Closet", flags.get(2).getTag());

        overrides.clear(uuid);
        assertFalse(overrides.has(uuid));
        assertEquals("RealName", overrides.name(player));
        assertEquals(25, overrides.stats(player).getStars());
        assertEquals(2, overrides.flags(player).size());
    }
}
