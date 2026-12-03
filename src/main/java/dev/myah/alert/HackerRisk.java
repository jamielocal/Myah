package dev.myah.alert;

import dev.myah.api.stats.PlayerStatsResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Explainable local risk indicators, deliberately not a cheating verdict. */
public final class HackerRisk {
    private static final String[] NAME_TERMS = {
        "fernan", "zzxgp", "mogalts", "ravealts", "localts", "hypixel", "watchdog",
        "dort", "raven", "cheat", "nerdy", "myau", "vape", "rise"
    };
    private final int score;
    private final List<String> reasons;
    private HackerRisk(int score, List<String> reasons) { this.score = score; this.reasons = Collections.unmodifiableList(reasons); }
    public int getScore() { return score; }
    public List<String> getReasons() { return reasons; }
    public boolean isAdvisory() { return score >= 70; }

    public static HackerRisk evaluate(String username, PlayerStatsResult stats, boolean defaultSkin, long now) {
        List<String> reasons = new ArrayList<String>();
        String name = username == null ? "" : username;
        String normalizedName = name.toLowerCase(Locale.ROOT);
        for (String term : NAME_TERMS) {
            if (normalizedName.contains(term)) reasons.add("username contains " + term);
        }
        if (stats != null && stats.isAvailable() && stats.getStars() >= 0
            && stats.getStars() < 10 && stats.getFkdr() >= 8D) {
            reasons.add("below 10 stars with FKDR of 8 or higher");
        }
        if (!reasons.isEmpty()) return new HackerRisk(70, reasons);
        if (name.matches("(?i)(?:tzi_|mog_|sv2).*")) {
            reasons.add("configured suspicious username prefix");
            return new HackerRisk(70, reasons);
        }
        if (stats == null || !stats.isAvailable() || stats.getGamesPlayed() < 8) return new HackerRisk(0, reasons);
        int score = 0;
        if (stats.getStars() <= 20 && stats.getGamesPlayed() >= 25 && stats.getFkdr() >= 6D) { score += 30; reasons.add("very high FKDR for low stars"); }
        else if (stats.getStars() <= 50 && stats.getGamesPlayed() >= 40 && stats.getFkdr() >= 10D) { score += 20; reasons.add("unusual FKDR-to-stars ratio"); }
        if (stats.getFirstLogin() > 0L && now - stats.getFirstLogin() < 14L * 24L * 60L * 60L * 1000L && stats.getFkdr() >= 5D) { score += 20; reasons.add("new account with strong combat stats"); }
        if (stats.getFinalKills() >= 500 && stats.getStars() <= 30) { score += 15; reasons.add("large final-kill total for star level"); }
        if (stats.getGamesPlayed() >= 100 && stats.getKdr() >= 6D) { score += 10; reasons.add("unusually high KDR"); }
        if (defaultSkin) { score += 4; reasons.add("default skin"); }
        if (name.matches("(?i)[a-z]{3,8}\\d{4,}")) { score += 4; reasons.add("numeric-suffix username"); }
        return new HackerRisk(Math.min(100, score), reasons);
    }
}
