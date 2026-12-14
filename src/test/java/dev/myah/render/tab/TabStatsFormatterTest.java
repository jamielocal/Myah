package dev.myah.render.tab;

import static org.junit.Assert.assertEquals;

import dev.myah.api.stats.PlayerStatsResult;
import java.util.UUID;
import org.junit.Test;

public class TabStatsFormatterTest {
    private static PlayerStatsResult stats(double fkdr, int winstreak) {
        return new PlayerStatsResult(UUID.randomUUID(), "Player", false, 1, fkdr, 1D, 1D, winstreak, "AVAILABLE");
    }

    @Test
    public void formatsFkdrAndWinstreakLikeHypixelTab() {
        assertEquals(" §7▸ §6FKD: 11.0 §8• §fWS: 3", TabStatsFormatter.suffix(stats(11D, 3), true, true, true));
        assertEquals(" §7▸ §6FKD: 0.4", TabStatsFormatter.suffix(stats(.42D, 3), true, false, true));
        assertEquals(" §7▸ §fWS: 0", TabStatsFormatter.suffix(stats(2D, 0), false, true, true));
    }

    @Test
    public void addsOptionalStarsAndKdr() {
        String dot = " §8• ";
        assertEquals(" §7▸ §7[1✫]" + dot + "§6FKD: 11.0" + dot + "§bKDR: 1.0" + dot + "§fWS: 3",
            TabStatsFormatter.suffix(stats(11D, 3), true, true, true, true, true));
        assertEquals(" §7▸ §bKDR: 1.0", TabStatsFormatter.suffix(stats(11D, 3), false, false, true, false, true));
    }

    @Test
    public void omitsUnknownStatsAndMarksNicksWhenEnabled() {
        assertEquals("", TabStatsFormatter.suffix(null, true, true, true));
        assertEquals("", TabStatsFormatter.suffix(PlayerStatsResult.unavailable(UUID.randomUUID(), "Gone", "ERROR"), true, true, true));
        assertEquals("", TabStatsFormatter.suffix(stats(5D, 1), false, false, true));
        PlayerStatsResult nick = stats(5D, 1).asNicked();
        assertEquals(" §7▸ §cNICKED", TabStatsFormatter.suffix(nick, true, true, true));
        assertEquals("", TabStatsFormatter.suffix(nick, true, true, false));
    }
}
