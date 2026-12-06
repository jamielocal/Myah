package dev.myah.render.hud;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.config.MyahConfig;
import dev.myah.player.TrackedPlayer;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class StatsOverlayRendererTest {
    @Test public void marksUnavailableStatsAsErrorsAndPendingStatsAsLoading() {
        UUID uuid = UUID.fromString("123e4567-e89b-12d3-a456-426655440000");
        PlayerStatsResult available = new PlayerStatsResult(uuid, "Player", false, 10, 1.25D, 0D, 0D, 0, "AVAILABLE");
        PlayerStatsResult unavailable = PlayerStatsResult.unavailable(uuid, "Player", "RATE_LIMITED");

        assertEquals("...", StatsOverlayRenderer.statsValue(null, "10"));
        assertEquals("ERR", StatsOverlayRenderer.statsValue(unavailable, "10"));
        assertEquals("10", StatsOverlayRenderer.statsValue(available, "10"));
        assertEquals("ERR", StatsOverlayRenderer.ratio(unavailable, 1.25D));
        assertEquals("1.25", StatsOverlayRenderer.ratio(available, 1.25D));
    }

    @Test public void showsOnlyMyahNickHideAndConfiguredStarsInTheOverlay() {
        TrackedPlayer player = new TrackedPlayer(UUID.fromString("123e4567-e89b-12d3-a456-426655440000"), "MinecraftName");
        player.setMyahUser(true);
        player.setMyahProfile("HiddenName", "MVP+", "myah_user", 100);

        assertEquals("MinecraftName", StatsOverlayRenderer.myahName(player, "MinecraftName", false));
        assertEquals("HiddenName", StatsOverlayRenderer.myahName(player, "MinecraftName", true));
        assertEquals("HiddenName (myah_user)", StatsOverlayRenderer.myahName(player, "MinecraftName", true, true));
        assertEquals("100", StatsOverlayRenderer.myahStars(player, null, true));
        player.setMyahProfile("", "", "myah_user", 0);
        assertEquals("MinecraftName (myah_user)", StatsOverlayRenderer.myahName(player, "MinecraftName", true, true));
        assertEquals("Nick", StatsOverlayRenderer.nickValue(PlayerStatsResult.unavailable(player.getUuid(), "MinecraftName", "MISSING").asNicked()));
    }

    @Test public void sortsUpToThirtyTwoPlayersByTheConfiguredMetric() {
        TrackedPlayer zoo = player("Zoo", 20, .5D);
        TrackedPlayer alpha = player("Alpha", 5, 3D);
        TrackedPlayer bravo = player("Bravo", 10, 1D);
        List<TrackedPlayer> players = Arrays.asList(zoo, alpha, bravo);

        assertEquals("Zoo", StatsOverlayRenderer.sortedEntries(players, MyahConfig.OVERLAY_SORT_STARS).get(0).getName());
        assertEquals("Alpha", StatsOverlayRenderer.sortedEntries(players, MyahConfig.OVERLAY_SORT_FKDR).get(0).getName());
        assertEquals("Alpha", StatsOverlayRenderer.sortedEntries(players, MyahConfig.OVERLAY_SORT_NAME).get(0).getName());
        assertEquals(1, StatsOverlayRenderer.panelCount(16));
        assertEquals(2, StatsOverlayRenderer.panelCount(17));
        assertEquals(16, StatsOverlayRenderer.rowsPerPanel(32));
        assertEquals(26, StatsOverlayRenderer.mellowHeight(0));
    }

    @Test public void usesSmoothThemeFkdrThresholdColours() {
        assertEquals(0xFFFF5555, StatsOverlayRenderer.smoothFkdrColor(5D));
        assertEquals(0xFFFFA63D, StatsOverlayRenderer.smoothFkdrColor(3D));
        assertEquals(0xFFFFFF55, StatsOverlayRenderer.smoothFkdrColor(2D));
        assertEquals(0xFF55DD77, StatsOverlayRenderer.smoothFkdrColor(1D));
        assertEquals(0xFFB0B0B0, StatsOverlayRenderer.smoothFkdrColor(.99D));
    }

    private static TrackedPlayer player(String name, int stars, double fkdr) {
        TrackedPlayer player = new TrackedPlayer(UUID.randomUUID(), name);
        player.setStats(new PlayerStatsResult(player.getUuid(), name, false, stars, fkdr, 0D, 0D, 0, "AVAILABLE"));
        return player;
    }

    @Test public void showsMyahTagsBesideProviderTagsInTheTagsColumn() {
        PlayerFlag custom = new PlayerFlag("custom", "Blatant", "Custom: Verified report", 1D, 1L);
        PlayerFlag myah = new PlayerFlag("myah", "Community", "Reviewed tag", 1D, 1L);
        PlayerFlag urchin = new PlayerFlag("urchin", "Sniper", "Urchin Sniper", 1D, 1L);
        assertEquals("-", StatsOverlayRenderer.chips(java.util.Collections.<PlayerFlag>emptyList()));
        assertEquals("Blatant", StatsOverlayRenderer.chips(java.util.Arrays.asList(custom)));
        assertEquals("Blatant Community", StatsOverlayRenderer.chips(java.util.Arrays.asList(custom, myah)));
        assertEquals("Sniper Blatant +", StatsOverlayRenderer.chips(java.util.Arrays.asList(urchin, custom, myah)));
    }
}
