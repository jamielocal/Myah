package dev.myah.api.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.myah.config.MyahConfig;
import java.util.Arrays;
import java.lang.reflect.Method;
import java.util.UUID;
import org.junit.Test;

public final class HypixelStatsProviderTest {
    @Test public void forcesStatisticsOnWhileOverlayIsEnabled() {
        MyahConfig config = new MyahConfig();
        config.providers.hypixelEnabled = false;
        config.overlay.enabled = false;
        HypixelStatsProvider provider = new HypixelStatsProvider(null, null, config);
        assertFalse(provider.isEnabled());
        assertEquals(dev.myah.api.ProviderStatus.DISABLED, provider.getStatus());

        config.overlay.enabled = true;
        assertTrue(provider.isEnabled());
        assertFalse(dev.myah.api.ProviderStatus.DISABLED.equals(provider.getStatus()));

        config.overlay.enabled = false;
        assertFalse(provider.isEnabled());
        config.providers.hypixelEnabled = true;
        assertTrue(provider.isEnabled());
    }

    @Test public void parsesPrismBedWarsStatsWithoutAchievements() throws Exception {
        String response = "{\"success\":true,\"player\":{\"displayname\":\"wordscale\",\"achievements\":{\"bedwars_level\":1},\"stats\":{\"Bedwars\":{"
            + "\"Experience\":39638,\"final_kills_bedwars\":235,\"final_deaths_bedwars\":201,"
            + "\"kills_bedwars\":606,\"deaths_bedwars\":607,\"wins_bedwars\":20,"
            + "\"losses_bedwars\":202,\"winstreak\":0}}}}";

        PlayerStatsResult result = parse(response);

        assertEquals("wordscale", result.getName());
        assertEquals(10, result.getStars());
        assertEquals(235D / 201D, result.getFkdr(), .0001D);
        assertEquals(606D / 607D, result.getKdr(), .0001D);
        assertEquals(20D / 202D, result.getWlr(), .0001D);
        assertEquals(0, result.getWinstreak());
    }

    @Test public void parsesBedWarsTotalsAndDuelsForTheProfileScreen() throws Exception {
        String response = "{\"success\":true,\"player\":{\"displayname\":\"wordscale\",\"stats\":{\"Bedwars\":{"
            + "\"final_kills_bedwars\":10,\"final_deaths_bedwars\":5,\"kills_bedwars\":40,\"deaths_bedwars\":20,"
            + "\"wins_bedwars\":7,\"losses_bedwars\":3,\"winstreak\":4},"
            + "\"Duels\":{\"kills\":300,\"deaths\":150,\"wins\":250,\"losses\":100}}}}";

        PlayerStatsResult result = parse(response);

        assertEquals(40, result.getBedWars().getKills());
        assertEquals(20, result.getBedWars().getDeaths());
        assertEquals(7, result.getBedWars().getWins());
        assertEquals(4, result.getBedWars().getWinstreak());
        assertTrue(result.getDuels().isPresent());
        assertEquals(300, result.getDuels().getKills());
        assertEquals(2.5D, result.getDuels().getWlr(), .0001D);
        assertEquals(-1, result.getDuels().getWinstreak());
        assertEquals(250, result.asNicked().getDuels().getWins());
    }

    @Test public void parsesAuroraCachedBedWarsStats() throws Exception {
        String response = "{\"success\":true,\"player\":{\"displayname\":\"wordscale\",\"achievements\":{\"bedwars_level\":10},\"stats\":{\"Bedwars\":{"
            + "\"final_kills_bedwars\":230,\"final_deaths_bedwars\":193,\"kills_bedwars\":600,\"deaths_bedwars\":597,"
            + "\"wins_bedwars\":20,\"losses_bedwars\":194,\"winstreak\":1}}}}";

        PlayerStatsResult result = parse(response);

        assertEquals("wordscale", result.getName());
        assertEquals(10, result.getStars());
        assertEquals(230D / 193D, result.getFkdr(), .0001D);
        assertEquals(1, result.getWinstreak());
    }

    @Test public void sendsAuroraKeyOnlyWhenConfigured() {
        UUID uuid = UUID.fromString("94a49820-5dae-4378-9212-13be0582d081");

        assertEquals("https://api.bordic.xyz/v3/cache/hypixel?uuid=94a498205dae4378921213be0582d081",
            HypixelStatsProvider.auroraUrl(uuid, ""));
        assertEquals("https://api.bordic.xyz/v3/cache/hypixel?uuid=94a498205dae4378921213be0582d081&key=test-key",
            HypixelStatsProvider.auroraUrl(uuid, "test-key"));
    }

    @Test public void triesEveryOtherSourceAfterTheSelectedSourceFails() {
        assertEquals(Arrays.asList(MyahConfig.STATS_API_MYAH, MyahConfig.STATS_API_PRISM, MyahConfig.STATS_API_AURORA),
            HypixelStatsProvider.fallbackProviders(MyahConfig.STATS_API_HYPIXEL));
        assertEquals(Arrays.asList(MyahConfig.STATS_API_MYAH, MyahConfig.STATS_API_PRISM, MyahConfig.STATS_API_HYPIXEL),
            HypixelStatsProvider.fallbackProviders(MyahConfig.STATS_API_AURORA));
    }

    @Test public void parsesReviewedMyahTagsWithStats() throws Exception {
        PlayerStatsResult result = parse("{\"player\":{\"displayname\":\"wordscale\",\"stats\":{\"Bedwars\":{}}},"
            + "\"myahTags\":[{\"tag\":\"Community\",\"reason\":\"Known sniper\",\"approvedAt\":123}]}" );

        assertEquals(1, result.getFlags().size());
        assertEquals("myah", result.getFlags().get(0).getProviderId());
        assertEquals("Known sniper", result.getFlags().get(0).getDescription());
        assertEquals(123000L, result.getFlags().get(0).getTimestamp());
    }

    @Test public void keepsConsoleErrorsOnOneBoundedLine() {
        assertEquals("first second", HypixelStatsProvider.consoleError("first\r\nsecond"));
        assertEquals(256, HypixelStatsProvider.consoleError(new String(new char[300]).replace('\0', 'x')).length());
    }

    private static PlayerStatsResult parse(String response) throws Exception {
        HypixelStatsProvider provider = new HypixelStatsProvider(null, null, new MyahConfig());
        Method parse = HypixelStatsProvider.class.getDeclaredMethod("parse", UUID.class, String.class, String.class);
        parse.setAccessible(true);
        return (PlayerStatsResult) parse.invoke(provider, UUID.fromString("94a49820-5dae-4378-9212-13be0582d081"), "fallback", response);
    }
}
