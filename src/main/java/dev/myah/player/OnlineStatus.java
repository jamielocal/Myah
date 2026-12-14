package dev.myah.player;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.account.AccountLibrary;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.core.MyahCore;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Hypixel online status. With the user's own Hypixel API key it uses the live status endpoint; without one
 * it can only estimate from the profile's last login/logout times, which providers cache.
 */
public final class OnlineStatus {
    private OnlineStatus() { }

    /** One chat line describing the player's status. */
    public static CompletableFuture<String> lookup(MyahCore core, UUID uuid, String name) {
        String key = core.credentials().get("hypixel").value;
        if (key == null || key.trim().isEmpty()) return estimate(core, uuid, name);
        HttpRequest request = HttpRequest.get("https://api.hypixel.net/v2/status?uuid=" + uuid.toString().replace("-", ""))
            .header("API-Key", key.trim()).timeout(6000).retries(0);
        return core.http().execute(request).thenCompose(response -> {
            String line = response.getStatusCode() == 200 ? fromStatus(name, response.getBody()) : null;
            return line != null ? CompletableFuture.completedFuture(line) : estimate(core, uuid, name);
        });
    }

    private static CompletableFuture<String> estimate(MyahCore core, UUID uuid, String name) {
        return core.hypixel().lookup(uuid, name).thenApply(stats -> fromProfile(name, stats, System.currentTimeMillis()));
    }

    /** Parses the /v2/status response; null when it is not usable. */
    static String fromStatus(String name, String body) {
        try {
            JsonObject root = new JsonParser().parse(body).getAsJsonObject();
            JsonObject session = root.getAsJsonObject("session");
            if (!session.get("online").getAsBoolean()) return name + " is OFFLINE (or hides their status)";
            StringBuilder line = new StringBuilder(name).append(" is ONLINE");
            if (session.has("gameType")) line.append(" - ").append(words(session.get("gameType").getAsString()));
            if (session.has("mode")) line.append(" (").append(mode(session.get("mode").getAsString())).append(')');
            if (session.has("map")) line.append(" on ").append(session.get("map").getAsString());
            return line.toString();
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    static String fromProfile(String name, PlayerStatsResult stats, long now) {
        if (stats == null || !stats.isAvailable() || stats.getLastLogin() <= 0L) {
            return "Can't tell if " + name + " is online (status hidden or unavailable). Add a Hypixel API key for live status.";
        }
        if (stats.getLastLogin() > stats.getLastLogout()) {
            return name + " looks ONLINE (joined " + AccountLibrary.ago(stats.getLastLogin(), now).toLowerCase(Locale.ROOT)
                + "; estimate from cached profile)";
        }
        return name + " looks OFFLINE (last seen " + AccountLibrary.ago(stats.getLastLogout(), now).toLowerCase(Locale.ROOT)
            + "; estimate from cached profile)";
    }

    static String mode(String value) {
        if (value.endsWith("EIGHT_ONE")) return "Solo";
        if (value.endsWith("EIGHT_TWO")) return "Doubles";
        if (value.endsWith("FOUR_THREE")) return "3v3v3v3";
        if (value.endsWith("FOUR_FOUR")) return "4v4v4v4";
        if (value.endsWith("TWO_FOUR")) return "4v4";
        return "LOBBY".equals(value) ? "Lobby" : words(value);
    }

    /** "SKY_WARS" -> "Sky Wars". */
    private static String words(String value) {
        StringBuilder out = new StringBuilder();
        for (String part : value.split("_")) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }
}
