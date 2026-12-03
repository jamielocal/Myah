package dev.myah.account;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.api.network.HttpService;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** Authenticated Java profile changes; failures never expose tokens or raw response bodies. */
public final class MinecraftProfileService {
    private static final String PROFILE = "https://api.minecraftservices.com/minecraft/profile";
    private final Function<HttpRequest, CompletableFuture<HttpResponse>> transport;

    public MinecraftProfileService(HttpService http) { this(http::execute); }

    MinecraftProfileService(Function<HttpRequest, CompletableFuture<HttpResponse>> transport) {
        this.transport = transport;
    }

    public static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{3,16}");
    }

    public static java.util.UUID profileUuid(String value) {
        String id = compactUuid(value);
        if (!id.matches("[0-9a-f]{32}")) {
            throw new IllegalArgumentException("Invalid Minecraft profile UUID");
        }
        return java.util.UUID.fromString(id.substring(0, 8) + '-' + id.substring(8, 12) + '-'
            + id.substring(12, 16) + '-' + id.substring(16, 20) + '-' + id.substring(20));
    }

    /** Prevents a saved token for a different profile from changing the wrong account. */
    public CompletableFuture<Void> verifyProfile(String token, String expectedUuid) {
        String expected = compactUuid(expectedUuid);
        if (!expected.matches("[0-9a-f]{32}")) {
            return failed("Account profile is missing; sign in again");
        }
        return request(HttpRequest.get(PROFILE), token).thenApply(response -> {
            JsonObject profile = object(response);
            if (!expected.equals(compactUuid(text(profile, "id")))) {
                throw new IllegalArgumentException("Session belongs to another Minecraft account; sign in again");
            }
            return null;
        });
    }

    public CompletableFuture<String> rename(String token, String newName) {
        final String name = newName == null ? "" : newName.trim();
        if (!validName(name)) {
            return failed("Minecraft name must be 3-16 letters, numbers, or underscores");
        }
        return request(HttpRequest.get(PROFILE + "/namechange"), token).thenCompose(response -> {
            JsonObject eligibility = object(response);
            if (!eligibility.has("nameChangeAllowed") || !eligibility.get("nameChangeAllowed").isJsonPrimitive()
                || !"true".equals(eligibility.get("nameChangeAllowed").getAsString())) {
                return failed("Minecraft does not allow a name change yet; check the 30-day cooldown");
            }
            return request(HttpRequest.get(PROFILE + "/name/" + name + "/available"), token);
        }).thenCompose(response -> {
            String availability = text(object(response), "status");
            if (!"AVAILABLE".equals(availability)) {
                return failed("DUPLICATE".equals(availability) ? "That Minecraft name is already taken"
                    : "Minecraft does not allow that name");
            }
            return request(HttpRequest.put(PROFILE + "/name/" + name), token);
        }).thenApply(response -> {
            if (response.getStatusCode() == 204 || response.getBody().trim().isEmpty()) {
                return name;
            }
            String changedName = text(object(response), "name");
            if (!validName(changedName) || !name.equalsIgnoreCase(changedName)) {
                throw new IllegalArgumentException("Name change accepted, but profile could not be read; sign in again");
            }
            return changedName;
        });
    }

    private CompletableFuture<HttpResponse> request(HttpRequest request, String token) {
        if (token == null || token.trim().isEmpty() || "0".equals(token.trim())) {
            return failed("This account needs an authenticated Minecraft session");
        }
        return transport.apply(request.retries(0).header("Authorization", "Bearer " + token.trim())).thenApply(response -> {
            if (response == null) {
                throw new IllegalArgumentException("Minecraft did not return a profile response");
            }
            int status = response.getStatusCode();
            if (status >= 200 && status < 300) {
                return response;
            }
            if (status == 401) {
                throw new IllegalArgumentException("Session expired or rejected; sign in again");
            }
            if (status == 403) {
                throw new IllegalArgumentException("Minecraft rejected the change; check name cooldown and account restrictions");
            }
            if (status == 400 || status == 409) {
                throw new IllegalArgumentException("Minecraft rejected that name; it may be taken or unavailable");
            }
            if (status == 429) {
                throw new IllegalArgumentException("Rate limited by Minecraft; try again shortly");
            }
            throw new IllegalArgumentException("Minecraft profile request failed (HTTP " + status + ')');
        });
    }

    private static JsonObject object(HttpResponse response) {
        try {
            return new JsonParser().parse(response.getBody()).getAsJsonObject();
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException("Minecraft returned an invalid profile response");
        }
    }

    private static String text(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }

    private static String compactUuid(String uuid) {
        return uuid == null ? "" : uuid.replace("-", "").toLowerCase(Locale.ROOT);
    }

    private static <T> CompletableFuture<T> failed(String message) {
        CompletableFuture<T> result = new CompletableFuture<T>();
        result.completeExceptionally(new IllegalArgumentException(message));
        return result;
    }
}
