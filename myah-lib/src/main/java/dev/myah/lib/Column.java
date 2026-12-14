package dev.myah.lib;

import java.util.Comparator;
import java.util.Locale;

/** Ready-made overlay columns: header, cell text, a colour, and sorting. Use them or read {@link PlayerView}. */
public enum Column {
    NAME("Player"), STARS("Stars"), FKDR("FKDR"), KDR("KDR"), WLR("WLR"), FINALS("Finals"), WINS("Wins"),
    WINSTREAK("WS"), LEVEL("Level"), MYAH("Myah"), TAGS("Tags");

    public final String header;

    Column(String header) { this.header = header; }

    public String text(PlayerView view) {
        if (this == NAME) return view.displayName;
        if (this == MYAH) return view.myahUsername();
        if (this == TAGS) {
            StringBuilder out = new StringBuilder(view.state == PlayerView.State.NICKED ? "NICK" : "");
            for (Tag tag : view.tags) {
                if (out.length() > 0) out.append(", ");
                out.append(tag.label);
            }
            return out.toString();
        }
        if (this == STARS) return view.stars < 0 ? placeholder(view) : Integer.toString(view.stars);
        if (view.state != PlayerView.State.READY) return placeholder(view);
        double value = number(view);
        if (this == WINSTREAK && value < 0) return "?";
        if (this == FKDR || this == KDR || this == WLR) return String.format(Locale.ROOT, "%.2f", value);
        return String.format(Locale.ROOT, "%d", (long) value);
    }

    /** The value this column sorts by; -1 when unknown. */
    public double number(PlayerView view) {
        if (this == STARS) return view.stars;
        if (this == TAGS) return view.tags.size() + (view.state == PlayerView.State.NICKED ? 1 : 0);
        if (view.state != PlayerView.State.READY) return -1;
        BedWarsStats bedwars = view.stats.bedwars;
        switch (this) {
            case FKDR: return bedwars.fkdr();
            case KDR: return bedwars.kdr();
            case WLR: return bedwars.wlr();
            case FINALS: return bedwars.finalKills;
            case WINS: return bedwars.wins;
            case WINSTREAK: return bedwars.winstreak;
            case LEVEL: return Math.floor(view.stats.networkLevel);
            default: return -1;
        }
    }

    /** RGB for the cell: ratios go grey, white, gold, orange, pink; tags and nicks are red. */
    public int color(PlayerView view) {
        if (this == TAGS) return 0xFF5555;
        if (this == MYAH) return 0xFF77AA;
        if (this != FKDR && this != KDR && this != WLR) return 0xFFFFFF;
        double value = number(view);
        if (value < 1) return 0xAAAAAA;
        if (value < 2) return 0xFFFFFF;
        if (value < 4) return 0xFFD166;
        return value < 8 ? 0xFF8A5C : 0xFF5C8A;
    }

    /** Highest value first for numbers, alphabetical for names. */
    public Comparator<PlayerView> order() {
        if (this == NAME || this == MYAH) return (first, second) -> text(first).compareToIgnoreCase(text(second));
        return (first, second) -> Double.compare(number(second), number(first));
    }

    private static String placeholder(PlayerView view) {
        return view.state == PlayerView.State.LOADING ? "..." : "-";
    }
}
