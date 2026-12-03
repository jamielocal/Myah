package dev.myah.api.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonParser;
import dev.myah.MyahMod;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.api.network.HttpService;
import dev.myah.config.MyahConfig;
import dev.myah.user.UserService;
import java.net.URI;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** Authenticated client for the stats addon hosted beside the myah user service. */
public final class MyahStatsService {
    private static final String URCHIN_SOURCES = "GAME,PARTY,PARTY_INVITES,CHAT,CHAT_MENTIONS,MANUAL,ME";
    private final HttpService http;
    private final UserService users;
    private final MyahConfig config;
    private volatile String guestToken = "";
    private CompletableFuture<String> pendingGuestToken;

    public MyahStatsService(HttpService http, UserService users, MyahConfig config) {
        this.http = http;
        this.users = users;
        this.config = config;
    }

    public CompletableFuture<HttpResponse> lookup(UUID uuid, boolean repull) {
        String path = "/plugin/stats/" + uuid.toString().replace("-", "") + (repull ? "/repull" : "");
        return authorized(HttpRequest.get(endpoint(path)).stats(), false).thenApply(new Function<HttpResponse, HttpResponse>() {
            @Override public HttpResponse apply(HttpResponse response) {
                if (response.getStatusCode() == 401 && !users.isSignedIn()) clearGuestToken();
                return response;
            }
        });
    }

    public CompletableFuture<HttpResponse> lookupUrchin(String username) {
        JsonArray usernames = new JsonArray();
        usernames.add(new JsonPrimitive(username));
        JsonObject body = new JsonObject();
        body.add("usernames", usernames);
        String sources;
        try { sources = URLEncoder.encode(URCHIN_SOURCES, "UTF-8"); }
        catch (Exception ignored) { sources = URCHIN_SOURCES; }
        return authorized(post("/urchin/?sources=" + sources, body).stats(), true);
    }

    public CompletableFuture<String> submitTag(UUID uuid, String username, String reason) {
        JsonObject body = new JsonObject();
        body.addProperty("uuid", uuid.toString().replace("-", ""));
        body.addProperty("username", username);
        body.addProperty("reason", reason);
        return authorized(post("/plugin/tags", body), true).thenApply(new Function<HttpResponse, String>() {
            @Override public String apply(HttpResponse response) {
                JsonObject value = require(response, 201);
                return "Tag #" + value.get("id").getAsInt() + " submitted for review.";
            }
        });
    }

    public CompletableFuture<List<String>> pendingTags() {
        return authorized(HttpRequest.get(endpoint("/plugin/tags/pending")), true).thenApply(new Function<HttpResponse, List<String>>() {
            @Override public List<String> apply(HttpResponse response) {
                JsonObject value = require(response, 200);
                List<String> result = new ArrayList<String>();
                JsonElement requests = value.get("requests");
                if (requests != null && requests.isJsonArray()) for (JsonElement element : requests.getAsJsonArray()) {
                    if (!element.isJsonObject()) continue;
                    JsonObject request = element.getAsJsonObject();
                    result.add("#" + request.get("id").getAsInt() + " " + request.get("username").getAsString()
                        + " — " + request.get("reason").getAsString() + " (by " + request.get("submitter").getAsString() + ")");
                }
                return result;
            }
        });
    }

    public CompletableFuture<String> reviewTag(int id, boolean approve) {
        return authorized(post("/plugin/tags/" + id + (approve ? "/approve" : "/deny"), new JsonObject()), true)
            .thenApply(new Function<HttpResponse, String>() {
                @Override public String apply(HttpResponse response) {
                    JsonObject value = require(response, 200);
                    if (!value.has("updated") || !value.get("updated").getAsBoolean()) throw new IllegalArgumentException("Tag request was not pending");
                    return approve ? "Tag approved." : "Tag denied.";
                }
            });
    }

    private CompletableFuture<HttpResponse> authorized(final HttpRequest request, boolean registeredOnly) {
        request.header("X-Myah-Version", MyahMod.VERSION);
        if (users.isSignedIn()) {
            request.header("Authorization", "Bearer " + users.authorizationToken());
            request.header("X-Myah-Username", users.username());
            return http.execute(request);
        }
        if (registeredOnly || !users.isGuest()) return CompletableFuture.completedFuture(
            new HttpResponse(401, "{\"error\":\"Signed-in myah account required\"}", Collections.<String, List<String>>emptyMap(), 0L));
        return guestToken().thenCompose(new Function<String, CompletableFuture<HttpResponse>>() {
            @Override public CompletableFuture<HttpResponse> apply(String token) {
                request.header("X-Myah-Guest", token);
                request.header("X-Myah-Install", config.users.guestId);
                return http.execute(request);
            }
        });
    }

    private synchronized CompletableFuture<String> guestToken() {
        if (!guestToken.isEmpty()) return CompletableFuture.completedFuture(guestToken);
        if (pendingGuestToken != null) return pendingGuestToken;
        JsonObject body = new JsonObject();
        body.addProperty("installId", config.users.guestId);
        HttpRequest request = post("/plugin/stats/guest-token", body).stats().header("X-Myah-Version", MyahMod.VERSION);
        final CompletableFuture<String> result = http.execute(request).thenApply(new Function<HttpResponse, String>() {
            @Override public String apply(HttpResponse response) {
                JsonObject value = require(response, 200);
                if (!value.has("token") || value.get("token").getAsString().length() < 32) throw new IllegalArgumentException("Server returned an invalid guest token");
                guestToken = value.get("token").getAsString();
                return guestToken;
            }
        });
        pendingGuestToken = result;
        result.whenComplete((value, failure) -> { synchronized (MyahStatsService.this) { pendingGuestToken = null; } });
        return result;
    }

    private synchronized void clearGuestToken() { guestToken = ""; }

    private HttpRequest post(String path, JsonObject body) {
        return HttpRequest.post(endpoint(path), body.toString()).header("Content-Type", "application/json; charset=utf-8");
    }

    private String endpoint(String path) { return serviceBase(config.users.serviceUrl) + path; }

    static String serviceBase(String socketUrl) {
        try {
            URI socket = new URI(socketUrl);
            String scheme = "wss".equalsIgnoreCase(socket.getScheme()) ? "https" : "ws".equalsIgnoreCase(socket.getScheme()) ? "http" : "";
            return scheme.isEmpty() || socket.getHost() == null ? "" : new URI(scheme, null, socket.getHost(), socket.getPort(), null, null, null).toString();
        } catch (Exception ignored) { return ""; }
    }

    private static JsonObject require(HttpResponse response, int status) {
        try {
            JsonObject value = new JsonParser().parse(response.getBody()).getAsJsonObject();
            if (response.getStatusCode() == status) return value;
            String error = value.has("error") ? value.get("error").getAsString() : "HTTP " + response.getStatusCode();
            throw new IllegalArgumentException(error);
        } catch (IllegalArgumentException exception) { throw exception; }
        catch (Exception ignored) { throw new IllegalArgumentException("Stats service returned HTTP " + response.getStatusCode()); }
    }
}
