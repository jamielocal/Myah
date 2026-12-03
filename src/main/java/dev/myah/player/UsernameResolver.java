package dev.myah.player;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.api.network.HttpService;
import dev.myah.core.ExpiringCache;
import dev.myah.flags.UuidNormalizer;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Resolves non-visible names asynchronously through Mojang's documented public profile lookup. */
public final class UsernameResolver {
    private final HttpService http;
    private final ExpiringCache<String, ResolvedPlayer> cache = new ExpiringCache<String, ResolvedPlayer>();
    public UsernameResolver(HttpService http) { this.http = http; }
    public CompletableFuture<ResolvedPlayer> resolve(String name) {
        final String normalized = name == null ? "" : name.trim();
        if (!normalized.matches("[A-Za-z0-9_]{1,16}")) return failed("Invalid Minecraft username");
        return cache.get(normalized.toLowerCase(Locale.ROOT), 86400000L, new java.util.function.Supplier<CompletableFuture<ResolvedPlayer>>() {
            @Override public CompletableFuture<ResolvedPlayer> get() {
                String url = "https://api.mojang.com/users/profiles/minecraft/" + encode(normalized);
                return http.execute(HttpRequest.get(url).retries(0)).thenApply(response -> parse(response, normalized));
            }
        });
    }
    private static ResolvedPlayer parse(HttpResponse response, String requested) {
        if (response.getStatusCode() == 404 || response.getStatusCode() == 204) throw new IllegalArgumentException("Minecraft profile not found");
        if (response.getStatusCode() != 200) throw new IllegalStateException("Profile lookup unavailable");
        JsonObject object = new JsonParser().parse(response.getBody()).getAsJsonObject();
        return new ResolvedPlayer(UuidNormalizer.parse(object.get("id").getAsString()), object.has("name") ? object.get("name").getAsString() : requested);
    }
    private static String encode(String value) { try { return URLEncoder.encode(value, StandardCharsets.UTF_8.name()); } catch (Exception ignored) { return value; } }
    private static <T> CompletableFuture<T> failed(String message) { CompletableFuture<T> future = new CompletableFuture<T>(); future.completeExceptionally(new IllegalArgumentException(message)); return future; }
}
