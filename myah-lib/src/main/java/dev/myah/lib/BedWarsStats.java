package dev.myah.lib;

import com.google.gson.JsonObject;

/** BedWars totals from a Hypixel player payload. {@link #raw} has everything else (including myah tags). */
public final class BedWarsStats {
    private static final int[] EARLY_LEVEL_XP = {500, 1000, 2000, 3500};
    private static final int PRESTIGE_XP = 487000;

    public final boolean found;
    public final String name;
    public final int stars;
    public final int finalKills, finalDeaths, kills, deaths, wins, losses;
    /** -1 when the player hides winstreaks. */
    public final int winstreak;
    public final JsonObject raw;

    private BedWarsStats(JsonObject root) {
        raw = root;
        JsonObject player = Json.object(root, "player");
        JsonObject bedwars = Json.object(Json.object(player, "stats"), "Bedwars");
        found = !player.entrySet().isEmpty();
        name = Json.string(player, "displayname");
        int fromExperience = starsFromExperience(Json.integer(bedwars, "Experience", 0));
        stars = fromExperience > 0 ? fromExperience : Json.integer(Json.object(player, "achievements"), "bedwars_level", 0);
        finalKills = Json.integer(bedwars, "final_kills_bedwars", 0);
        finalDeaths = Json.integer(bedwars, "final_deaths_bedwars", 0);
        kills = Json.integer(bedwars, "kills_bedwars", 0);
        deaths = Json.integer(bedwars, "deaths_bedwars", 0);
        wins = Json.integer(bedwars, "wins_bedwars", 0);
        losses = Json.integer(bedwars, "losses_bedwars", 0);
        winstreak = Json.integer(bedwars, "winstreak", -1);
    }

    public static BedWarsStats from(JsonObject hypixelResponse) { return new BedWarsStats(hypixelResponse); }

    public double fkdr() { return ratio(finalKills, finalDeaths); }
    public double kdr() { return ratio(kills, deaths); }
    public double wlr() { return ratio(wins, losses); }

    public static double ratio(int numerator, int denominator) { return numerator / (double) Math.max(1, denominator); }

    public static int starsFromExperience(int experience) {
        if (experience <= 0) return 0;
        int stars = experience / PRESTIGE_XP * 100;
        int remaining = experience % PRESTIGE_XP;
        for (int cost : EARLY_LEVEL_XP) {
            if (remaining < cost) return stars;
            stars++;
            remaining -= cost;
        }
        return stars + remaining / 5000;
    }
}
