package dev.myah.lib;

import com.google.gson.JsonObject;

/** How you appear to other myah users. Only the Minecraft name is required. */
public final class Presence {
    private final String minecraftName;
    private String nick = "";
    private String rank = "";
    private String server = "";
    private int stars;
    private String cape = "";
    private String wingColor = "";

    private Presence(String minecraftName) { this.minecraftName = minecraftName; }

    /** Your real in-game session name. */
    public static Presence of(String minecraftName) { return new Presence(minecraftName); }

    /** Name other users should see instead (1-16 letters, digits, underscores). */
    public Presence nick(String value) { nick = value == null ? "" : value; return this; }
    /** VIP, VIP+, MVP, MVP+, MVP++, YOUTUBE, STAFF, or a custom rank of up to 16 characters. */
    public Presence rank(String value) { rank = value == null ? "" : value; return this; }
    /** Displayed BedWars stars, 1-1000; 0 leaves the real value. */
    public Presence stars(int value) { stars = value; return this; }
    public Presence server(String address) { server = address == null ? "" : address; return this; }
    public Presence cape(String id) { cape = id == null ? "" : id; return this; }
    public Presence wings(String hexColor) { wingColor = hexColor == null ? "" : hexColor; return this; }

    String minecraftName() { return minecraftName; }

    JsonObject toJson() {
        JsonObject body = new JsonObject();
        body.addProperty("minecraftName", minecraftName);
        body.addProperty("displayName", nick);
        body.addProperty("rank", rank);
        body.addProperty("stars", stars);
        body.addProperty("server", server);
        body.addProperty("cape", cape);
        body.addProperty("wings", !wingColor.isEmpty());
        body.addProperty("wingColor", wingColor);
        return body;
    }
}
