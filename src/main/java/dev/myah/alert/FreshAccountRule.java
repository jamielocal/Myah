package dev.myah.alert;

import dev.myah.api.stats.PlayerStatsResult;
import java.util.ArrayList;
import java.util.List;

/**
 * SnipeAlert "fresh account" reason: every ratio at 0.00 (stars ignored), or at least one 0.00 ratio
 * other than kills (FKDR or WLR). Nicked or unavailable stats never qualify.
 */
final class FreshAccountRule {
    private FreshAccountRule() { }

    /** Advisory reason text, or null when the account does not look fresh. */
    static String reason(PlayerStatsResult stats) {
        if (stats == null || !stats.isAvailable() || stats.isNicked()) return null;
        boolean fkdr = zero(stats.getFkdr()), kdr = zero(stats.getKdr()), wlr = zero(stats.getWlr());
        if (fkdr && kdr && wlr && stats.getWinstreak() <= 0) return "fresh account (all stats 0.00)";
        List<String> zeroes = new ArrayList<String>();
        if (fkdr) zeroes.add("FKDR");
        if (wlr) zeroes.add("WLR");
        return zeroes.isEmpty() ? null : "fresh account (0.00 " + String.join(", ", zeroes) + ")";
    }

    /** Matches what the overlay displays as 0.00. */
    private static boolean zero(double value) { return !(value >= .005D); }
}
