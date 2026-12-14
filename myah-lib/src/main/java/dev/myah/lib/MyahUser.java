package dev.myah.lib;

import com.google.gson.JsonObject;

/** Another myah user's published identity. Empty strings and zero mean "not changed". */
public final class MyahUser {
    public final String minecraftName;
    public final String username;
    public final String nick;
    public final String rank;
    public final int stars;
    public final String cape;
    public final String wingColor;
    /** "official" for the myah mod, otherwise the other program's self-reported name; "" if unknown. */
    public final String client;

    public MyahUser(String minecraftName, String username, String nick, String rank, int stars, String cape, String wingColor) {
        this(minecraftName, username, nick, rank, stars, cape, wingColor, "");
    }

    public MyahUser(String minecraftName, String username, String nick, String rank, int stars, String cape, String wingColor,
                    String client) {
        this.minecraftName = minecraftName;
        this.username = username;
        this.nick = nick;
        this.rank = rank;
        this.stars = stars;
        this.cape = cape;
        this.wingColor = wingColor;
        this.client = client;
    }

    /** Server data is validated again here so it is always safe to draw. */
    static MyahUser from(JsonObject value) {
        int stars = Json.integer(value, "stars", 0);
        String wings = Json.bool(value, "wings") ? Json.string(value, "wingColor") : "";
        return new MyahUser(safe(Json.string(value, "minecraftName"), "[A-Za-z0-9_]{1,16}"),
            safe(Json.string(value, "username"), "[A-Za-z0-9_]{3,16}"), safe(Json.string(value, "displayName"), "[A-Za-z0-9_]{1,16}"),
            safe(Json.string(value, "rank"), "[A-Za-z0-9+_-]{1,16}"), stars >= 0 && stars <= 1000 ? stars : 0,
            safe(Json.string(value, "cape"), "[a-z0-9]{6,16}"), safe(wings, "[0-9A-Fa-f]{6}"),
            safe(Json.string(value, "client"), "[A-Za-z0-9 ._+-]{1,32}"));
    }

    private static String safe(String value, String pattern) { return value.matches(pattern) ? value : ""; }
}
