package dev.myah.render.tab;

import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.core.LocalDisplayFaker;
import java.util.Locale;

/** Builds the tab-list suffix, e.g. {@code " ▸ FKD: 11.0 • WS: 3"}, in Hypixel-style colours. */
public final class TabStatsFormatter {
    private static final String ARROW = " §7▸ ";
    private static final String DOT = " §8• ";

    private TabStatsFormatter() { }

    /** FKDR and winstreak only (the original layout). */
    public static String suffix(PlayerStatsResult stats, boolean fkdr, boolean winstreak, boolean nicked) {
        return suffix(stats, false, fkdr, false, winstreak, nicked);
    }

    /** Stars, FKDR, KDR, then winstreak; each part is optional. Empty when nothing applies or stats are unknown. */
    public static String suffix(PlayerStatsResult stats, boolean stars, boolean fkdr, boolean kdr, boolean winstreak, boolean nicked) {
        if (stats == null) return "";
        if (stats.isNicked()) return nicked ? ARROW + "§cNICKED" : "";
        if (!stats.isAvailable()) return "";
        StringBuilder out = new StringBuilder();
        if (stars) out.append(LocalDisplayFaker.formatStar(stats.getStars()));
        if (fkdr) separate(out).append("§6FKD: ").append(String.format(Locale.ROOT, "%.1f", stats.getFkdr()));
        if (kdr) separate(out).append("§bKDR: ").append(String.format(Locale.ROOT, "%.1f", stats.getKdr()));
        if (winstreak && stats.getWinstreak() >= 0) separate(out).append("§fWS: ").append(stats.getWinstreak());
        return out.length() == 0 ? "" : ARROW + out;
    }

    private static StringBuilder separate(StringBuilder out) {
        return out.length() > 0 ? out.append(DOT) : out;
    }
}
