package dev.myah.lib;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A Hypixel player: general profile, game modes, and reviewed myah tags. */
public final class PlayerStats {
    /** False when Hypixel has no such player (usually a nick). */
    public final boolean found;
    public final String name;
    /** "", "VIP", "VIP+", "MVP", "MVP+", "MVP++", "YOUTUBE", or a staff rank. */
    public final String rank;
    public final double networkLevel;
    public final long karma;
    public final int achievementPoints;
    /** Milliseconds; 0 when unknown or hidden. */
    public final long firstLogin, lastLogin, lastLogout;
    public final Map<String, String> socials;
    public final BedWarsStats bedwars;
    public final ModeStats duels, skywars;
    public final List<Tag> tags;
    public final JsonObject raw;

    private PlayerStats(JsonObject root) {
        raw = root;
        JsonObject player = Json.object(root, "player");
        JsonObject stats = Json.object(player, "stats");
        found = !player.entrySet().isEmpty();
        name = Json.string(player, "displayname");
        rank = rankOf(player);
        double experience = number(player, "networkExp");
        networkLevel = !found ? 0 : experience > 0 ? Math.sqrt(2 * experience + 30625) / 50 - 2.5 : number(player, "networkLevel") + 1;
        karma = (long) number(player, "karma");
        achievementPoints = Json.integer(player, "achievementPoints", 0);
        firstLogin = (long) number(player, "firstLogin");
        lastLogin = (long) number(player, "lastLogin");
        lastLogout = (long) number(player, "lastLogout");
        Map<String, String> links = new LinkedHashMap<String, String>();
        for (Map.Entry<String, JsonElement> entry : Json.object(Json.object(player, "socialMedia"), "links").entrySet()) {
            if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsString().length() <= 100) {
                links.put(entry.getKey(), MyahFormat.strip(entry.getValue().getAsString()));
            }
        }
        socials = Collections.unmodifiableMap(links);
        bedwars = BedWarsStats.from(root);
        duels = new ModeStats(Json.object(stats, "Duels"), "current_winstreak");
        skywars = new ModeStats(Json.object(stats, "SkyWars"), "win_streak");
        List<Tag> reviewed = new ArrayList<Tag>();
        for (JsonElement element : Json.array(root, "myahTags")) {
            if (!element.isJsonObject()) continue;
            JsonObject value = element.getAsJsonObject();
            reviewed.add(new Tag("myah", Json.string(value, "tag"), Json.string(value, "reason")));
        }
        tags = Collections.unmodifiableList(reviewed);
    }

    public static PlayerStats from(JsonObject hypixelResponse) { return new PlayerStats(hypixelResponse); }

    /** Any numeric Hypixel stat, e.g. {@code value("Bedwars", "eight_one_wins_bedwars")}; 0 if absent. */
    public double value(String game, String key) {
        return number(Json.object(Json.object(Json.object(raw, "player"), "stats"), game), key);
    }

    private static String rankOf(JsonObject player) {
        String staff = Json.string(player, "rank");
        if (!staff.isEmpty() && !"NORMAL".equals(staff)) return "YOUTUBER".equals(staff) ? "YOUTUBE" : staff;
        if ("SUPERSTAR".equals(Json.string(player, "monthlyPackageRank"))) return "MVP++";
        String bought = Json.string(player, "newPackageRank");
        return "NONE".equals(bought) ? "" : bought.replace("_PLUS", "+");
    }

    private static double number(JsonObject object, String key) {
        try {
            JsonElement value = object.get(key);
            return value != null && value.isJsonPrimitive() ? value.getAsDouble() : 0D;
        } catch (NumberFormatException notANumber) {
            return 0D;
        }
    }
}
