package dev.myah.account;

import dev.myah.core.TaskExecutor;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/**
 * Applies a skin to the Minecraft profile that owns an access token. Every call runs on the shared
 * executor, and the bearer token is never logged or echoed back in a failure message.
 */
public final class SkinService {
    public static final String VARIANT_CLASSIC = "classic";
    public static final String VARIANT_SLIM = "slim";
    private static final String SKINS_ENDPOINT = "https://api.minecraftservices.com/minecraft/profile/skins";
    private static final String ACTIVE_SKIN_ENDPOINT = SKINS_ENDPOINT + "/active";
    /** Mojang rejects anything larger; checking locally keeps a bad file off the network. */
    private static final int MAX_SKIN_BYTES = 24576;
    private static final int TIMEOUT_MS = 12000;
    private final TaskExecutor executor;
    private final ConnectionFactory connections;

    public SkinService(TaskExecutor executor) {
        this(executor, url -> (HttpURLConnection) url.openConnection());
    }

    SkinService(TaskExecutor executor, ConnectionFactory connections) {
        this.executor = executor;
        this.connections = connections;
    }

    interface ConnectionFactory { HttpURLConnection open(URL url) throws IOException; }

    public static String normalizedVariant(String variant) {
        return VARIANT_SLIM.equalsIgnoreCase(variant) ? VARIANT_SLIM : VARIANT_CLASSIC;
    }

    /** Uploads a local PNG. The file is validated before any request is made. */
    public CompletableFuture<String> applyFile(final String accessToken, final File file, final String variant) {
        return executor.supply(new Callable<String>() {
            @Override public String call() throws Exception {
                byte[] payload = readSkin(file);
                return uploadFile(accessToken, file.getName(), payload, normalizedVariant(variant));
            }
        });
    }

    /** Asks Mojang to fetch the skin from a public https URL. */
    public CompletableFuture<String> applyUrl(final String accessToken, final String url, final String variant) {
        return executor.supply(new Callable<String>() {
            @Override public String call() throws Exception {
                String trimmed = url == null ? "" : url.trim();
                java.net.URI address;
                try {
                    address = new java.net.URI(trimmed);
                } catch (java.net.URISyntaxException invalid) {
                    throw new SkinException("Enter a valid https skin URL");
                }
                if (!"https".equalsIgnoreCase(address.getScheme()) || address.getHost() == null || address.getUserInfo() != null) {
                    throw new SkinException("Skin URL must be a public https address");
                }
                JsonObject body = new JsonObject();
                body.addProperty("variant", normalizedVariant(variant));
                body.addProperty("url", trimmed);
                HttpURLConnection connection = open(SKINS_ENDPOINT, "POST", accessToken);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                OutputStream output = connection.getOutputStream();
                try { output.write(body.toString().getBytes(StandardCharsets.UTF_8)); } finally { output.close(); }
                return finish(connection, "Skin applied");
            }
        });
    }

    /** Clears the active skin, returning the profile to its default. */
    public CompletableFuture<String> reset(final String accessToken) {
        return executor.supply(new Callable<String>() {
            @Override public String call() throws Exception {
                return finish(open(ACTIVE_SKIN_ENDPOINT, "DELETE", accessToken), "Skin reset");
            }
        });
    }

    private static byte[] readSkin(File file) throws Exception {
        if (file == null || !file.isFile()) throw new SkinException("Skin file not found");
        long length = file.length();
        if (length <= 0L || length > MAX_SKIN_BYTES) throw new SkinException("Skin must be a PNG under 24 KB");
        BufferedImage image;
        InputStream probe = new FileInputStream(file);
        try { image = ImageIO.read(probe); } finally { probe.close(); }
        if (image == null) throw new SkinException("Skin file is not a readable PNG");
        boolean valid = image.getWidth() == 64 && (image.getHeight() == 64 || image.getHeight() == 32);
        if (!valid) throw new SkinException("Skin must be 64x64 or 64x32");
        byte[] payload = new byte[(int) length];
        InputStream input = new FileInputStream(file);
        try {
            int read = 0;
            while (read < payload.length) {
                int count = input.read(payload, read, payload.length - read);
                if (count < 0) break;
                read += count;
            }
            if (read != payload.length) throw new SkinException("Skin file could not be read");
        } finally {
            input.close();
        }
        return payload;
    }

    private String uploadFile(String accessToken, String name, byte[] payload, String variant) throws Exception {
        String boundary = "myah" + Long.toHexString(System.nanoTime());
        HttpURLConnection connection = open(SKINS_ENDPOINT, "POST", accessToken);
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        connection.setDoOutput(true);
        DataOutputStream output = new DataOutputStream(connection.getOutputStream());
        try {
            output.writeBytes("--" + boundary + "\r\n");
            output.writeBytes("Content-Disposition: form-data; name=\"variant\"\r\n\r\n");
            output.writeBytes(variant + "\r\n");
            output.writeBytes("--" + boundary + "\r\n");
            output.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"" + safeName(name) + "\"\r\n");
            output.writeBytes("Content-Type: image/png\r\n\r\n");
            output.write(payload);
            output.writeBytes("\r\n--" + boundary + "--\r\n");
            output.flush();
        } finally {
            output.close();
        }
        return finish(connection, "Skin applied");
    }

    private HttpURLConnection open(String endpoint, String method, String accessToken) throws Exception {
        if (accessToken == null || accessToken.trim().isEmpty() || "0".equals(accessToken.trim())) {
            throw new SkinException("This account has no active session");
        }
        HttpURLConnection connection = connections.open(new URL(endpoint));
        dev.myah.api.network.TlsPolicy.configure(connection);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod(method);
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setRequestProperty("Authorization", "Bearer " + accessToken.trim());
        connection.setRequestProperty("Accept", "application/json");
        return connection;
    }

    private static String finish(HttpURLConnection connection, String success) throws Exception {
        try {
            int status = connection.getResponseCode();
            if (status >= 200 && status < 300) return success;
            if (status == 401 || status == 403) throw new SkinException("Session rejected; sign in again");
            if (status == 429) throw new SkinException("Rate limited by Mojang; try again shortly");
            throw new SkinException("Mojang rejected the skin (HTTP " + status + ')');
        } finally {
            connection.disconnect();
        }
    }

    private static String safeName(String name) {
        String cleaned = name == null ? "" : name.replaceAll("[^A-Za-z0-9._-]", "");
        return cleaned.isEmpty() ? "skin.png" : cleaned;
    }

    public static final class SkinException extends Exception {
        SkinException(String message) { super(message); }
    }
}
