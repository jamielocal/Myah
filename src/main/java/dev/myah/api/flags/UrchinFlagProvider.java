package dev.myah.api.flags;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.CredentialAwareProvider;
import dev.myah.api.CredentialRequirement;
import dev.myah.api.CredentialValidationResult;
import dev.myah.api.ProviderStatus;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.api.network.HttpService;
import dev.myah.api.stats.MyahStatsService;
import dev.myah.config.CredentialState;
import dev.myah.config.CredentialsStore;
import dev.myah.config.MyahConfig;
import dev.myah.core.ExpiringCache;
import dev.myah.debug.MyahLog;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Function;

/** Uses the Myah server relay by default, with an opt-in direct request using the player's own key. */
public final class UrchinFlagProvider implements PlayerFlagProvider, CredentialAwareProvider {
    private final HttpService http;
    private final CredentialsStore credentials;
    private final MyahStatsService myahStats;
    private final MyahConfig config;
    private final UrchinBatcher batches;
    private final ExpiringCache<UUID, PlayerFlagResult> cache = new ExpiringCache<UUID, PlayerFlagResult>();
    private volatile ProviderStatus status = ProviderStatus.UNKNOWN;
    private volatile long lastLatencyMs;

    public UrchinFlagProvider(HttpService http, CredentialsStore credentials, MyahStatsService myahStats,
                              MyahConfig config) {
        this(http, credentials, myahStats, config, null);
    }

    public UrchinFlagProvider(HttpService http, CredentialsStore credentials, MyahStatsService myahStats,
                              MyahConfig config, ScheduledExecutorService scheduler) {
        this.http = http;
        this.credentials = credentials;
        this.myahStats = myahStats;
        this.config = config;
        this.batches = new UrchinBatcher(request -> http.execute(request), scheduler);
    }

    @Override public String getId() { return "urchin"; }
    @Override public boolean isEnabled() { return config.providers.urchinEnabled; }
    @Override public ProviderStatus getStatus() { return !isEnabled() ? ProviderStatus.DISABLED : status; }
    public int cacheSize() { return cache.size(); }
    public int queuedRequests() { return cache.pendingCount(); }
    public long getLastLatencyMs() { return lastLatencyMs; }

    @Override
    public CompletableFuture<PlayerFlagResult> lookup(final UUID uuid, final String name) {
        if (!isEnabled()) return CompletableFuture.completedFuture(PlayerFlagResult.empty(getId(), uuid, "DISABLED"));
        if (name == null || name.trim().isEmpty()) {
            return CompletableFuture.completedFuture(PlayerFlagResult.empty(getId(), uuid, "INVALID_NAME"));
        }
        if (config.providers.urchinUseOwnKey && !credentials.get(getId()).isConfigured()) {
            status = ProviderStatus.UNCONFIGURED;
            return CompletableFuture.completedFuture(PlayerFlagResult.empty(getId(), uuid, "UNCONFIGURED"));
        }
        return cache.get(uuid, config.providers.flagsTtlMs, new java.util.function.Supplier<CompletableFuture<PlayerFlagResult>>() {
            @Override public CompletableFuture<PlayerFlagResult> get() {
                CompletableFuture<HttpResponse> request = config.providers.urchinUseOwnKey
                    ? batches.lookup(uuid, credentials.get(getId()).value.trim())
                    : myahStats.lookupUrchin(name);
                return request.thenApply(new Function<HttpResponse, PlayerFlagResult>() {
                    @Override public PlayerFlagResult apply(HttpResponse response) {
                        lastLatencyMs = response.getLatencyMs();
                        status = statusFor(response.getStatusCode());
                        if (response.getStatusCode() == 404) {
                            return PlayerFlagResult.empty(getId(), uuid, "MISSING");
                        }
                        if (response.getStatusCode() != 200) {
                            return PlayerFlagResult.empty(getId(), uuid, status.name());
                        }
                        return parse(uuid, name, response.getBody());
                    }
                }).exceptionally(new Function<Throwable, PlayerFlagResult>() {
                    @Override public PlayerFlagResult apply(Throwable failure) {
                        status = ProviderStatus.UNAVAILABLE;
                        MyahLog.warn("Urchin request failed", failure);
                        return PlayerFlagResult.empty(getId(), uuid, "UNAVAILABLE");
                    }
                });
            }
        });
    }

    @Override
    public List<CredentialRequirement> getCredentialRequirements() {
        if (!config.providers.urchinUseOwnKey) return Collections.emptyList();
        return Collections.singletonList(new CredentialRequirement("apiKey", "API Key",
            "Used for direct Urchin blacklist lookups instead of the Myah server relay.", true, true,
            "https://api.urchin.gg/"));
    }

    @Override
    public CompletableFuture<CredentialValidationResult> validateCredentials() {
        if (!config.providers.urchinUseOwnKey) {
            return CompletableFuture.completedFuture(new CredentialValidationResult(CredentialState.UNCONFIGURED,
                "Using the Myah server relay"));
        }
        if (!credentials.get(getId()).isConfigured()) {
            return CompletableFuture.completedFuture(new CredentialValidationResult(CredentialState.UNCONFIGURED,
                "No API key configured"));
        }
        status = ProviderStatus.VALIDATING;
        HttpRequest request = directRequest(UUID.fromString("00000000-0000-0000-0000-000000000000"),
            credentials.get(getId()).value.trim()).retries(0);
        return http.execute(request).thenApply(new Function<HttpResponse, CredentialValidationResult>() {
            @Override public CredentialValidationResult apply(HttpResponse response) {
                CredentialState result = credentialState(response.getStatusCode());
                status = statusFor(response.getStatusCode());
                String message = result == CredentialState.VALID ? "Credential validated" : "HTTP " + response.getStatusCode();
                return new CredentialValidationResult(result, message);
            }
        }).exceptionally(new Function<Throwable, CredentialValidationResult>() {
            @Override public CredentialValidationResult apply(Throwable failure) {
                status = ProviderStatus.UNAVAILABLE;
                return new CredentialValidationResult(CredentialState.UNAVAILABLE, "Service unavailable");
            }
        });
    }

    @Override public void clearCache() { batches.clear(); cache.clear(); }

    private HttpRequest directRequest(UUID uuid, String key) {
        return UrchinBatcher.request(Collections.singletonList(uuid), key);
    }

    private PlayerFlagResult parse(UUID uuid, String username, String body) {
        try {
            JsonObject root = new JsonParser().parse(body).getAsJsonObject();
            JsonArray tags = new JsonArray();
            if (root.has("tags") && root.get("tags").isJsonArray()) {
                tags = root.getAsJsonArray("tags");
            } else if (root.has("players") && root.get("players").isJsonObject()) {
                JsonObject players = root.getAsJsonObject("players");
                for (Map.Entry<String, JsonElement> entry : players.entrySet()) {
                    if ((entry.getKey().equalsIgnoreCase(username)
                        || entry.getKey().replace("-", "").equalsIgnoreCase(uuid.toString().replace("-", ""))) && entry.getValue().isJsonArray()) {
                        tags = entry.getValue().getAsJsonArray();
                        break;
                    }
                }
            }

            List<PlayerFlag> result = new ArrayList<PlayerFlag>();
            for (JsonElement element : tags) {
                if (!element.isJsonObject()) continue;
                JsonObject tag = element.getAsJsonObject();
                String type = tag.has("tag_type") ? tag.get("tag_type").getAsString()
                    : tag.has("type") ? tag.get("type").getAsString() : "Caution";
                String reason = tag.has("reason") ? tag.get("reason").getAsString() : "Urchin database tag";
                String displayTag = displayTag(type);
                if (displayTag != null) result.add(new PlayerFlag(getId(), displayTag,
                    "Urchin " + type + ": " + reason, 1.0D, System.currentTimeMillis()));
            }
            status = ProviderStatus.AVAILABLE;
            return new PlayerFlagResult(getId(), uuid, result, "AVAILABLE", System.currentTimeMillis());
        } catch (Exception exception) {
            status = ProviderStatus.UNAVAILABLE;
            MyahLog.warn("Urchin response could not be parsed", exception);
            return PlayerFlagResult.empty(getId(), uuid, "MALFORMED");
        }
    }

    private static String displayTag(String type) {
        String value = type == null ? "" : type.toLowerCase(java.util.Locale.ROOT);
        if (value.contains("sniper")) return "Sniper (U)";
        if (value.contains("closet")) return "Closet (U)";
        if (value.contains("blatant") || value.contains("confirmed")) return "Blatant (U)";
        return "Caution (U)";
    }

    private ProviderStatus statusFor(int code) {
        if (code == 200 || code == 404) return ProviderStatus.AVAILABLE;
        if (code == 429) return ProviderStatus.RATE_LIMITED;
        if (config.providers.urchinUseOwnKey && (code == 401 || code == 403)) return ProviderStatus.INVALID_CREDENTIAL;
        return ProviderStatus.UNAVAILABLE;
    }

    private static CredentialState credentialState(int code) {
        if (code == 200 || code == 404) return CredentialState.VALID;
        if (code == 401 || code == 403) return CredentialState.UNAUTHORIZED;
        if (code == 429) return CredentialState.RATE_LIMITED;
        return CredentialState.UNAVAILABLE;
    }
}
