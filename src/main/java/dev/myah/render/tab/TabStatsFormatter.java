package dev.myah.render.tab;

import dev.myah.api.stats.PlayerStatsResult;
import java.util.Locale;

/** Builds the tab-list suffix, e.g. {@code " ▸ FKD: 11.0 • WS: 3"}, in Hypixel-style colours. */
public final class TabStatsFormatter {
    private static final String ARROW = " §7▸ ";
    private static final String DOT = " §8• ";

    private TabStatsFormatter() { }

    /** Empty when nothing is enabled or the player's stats are unknown. */
    public static String suffix(PlayerStatsResult stats, boolean fkdr, boolean winstreak, boolean nicked) {
        if (stats == null) return "";
        if (stats.isNicked()) return nicked ? ARROW + "§cNICKED" : "";
        if (!stats.isAvailable()) return "";
        StringBuilder out = new StringBuilder();
        if (fkdr) out.append("§6FKD: ").append(String.format(Locale.ROOT, "%.1f", stats.getFkdr()));
        if (winstreak && stats.getWinstreak() >= 0) {
            if (out.length() > 0) out.append(DOT);
            out.append("§fWS: ").append(stats.getWinstreak());
        }
        return out.length() == 0 ? "" : ARROW + out;
    }
}
