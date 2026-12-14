package dev.myah.lib;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Proves you own your Minecraft name, the same way joining an online-mode server does. The session token
 * goes only to Mojang; the myah service just receives the one-time server id.
 */
public interface MinecraftSession {
    void joinServer(String serverId) throws Exception;

    /** Talks to Mojang directly, for programs that do not have Minecraft's session service. */
    static MinecraftSession mojang(Supplier<String> accessToken, UUID profileId) {
        return serverId -> {
            JsonObject body = new JsonObject();
            body.addProperty("accessToken", accessToken.get());
            body.addProperty("selectedProfile", profileId.toString().replace("-", ""));
            body.addProperty("serverId", serverId);
            HttpURLConnection connection = (HttpURLConnection)
                new URL("https://sessionserver.mojang.com/session/minecraft/join").openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(8000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            connection.disconnect();
            if (status != 204 && status != 200) throw new IOException("Mojang rejected the session (" + status + ")");
        };
    }
}
