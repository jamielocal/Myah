package dev.myah.lib;

import com.google.gson.JsonObject;

/** Overall totals for one game mode such as Duels or SkyWars. */
public final class ModeStats {
    /** False when the player has no data for the mode. */
    public final boolean played;
    public final int kills, deaths, wins, losses;
    /** -1 when hidden. */
    public final int winstreak;

    ModeStats(JsonObject mode, String winstreakKey) {
        played = !mode.entrySet().isEmpty();
        kills = Json.integer(mode, "kills", 0);
        deaths = Json.integer(mode, "deaths", 0);
        wins = Json.integer(mode, "wins", 0);
        losses = Json.integer(mode, "losses", 0);
        winstreak = Json.integer(mode, winstreakKey, -1);
    }

    public double kdr() { return BedWarsStats.ratio(kills, deaths); }
    public double wlr() { return BedWarsStats.ratio(wins, losses); }
}
