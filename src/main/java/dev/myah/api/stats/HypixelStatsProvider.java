package dev.myah.api.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import com.google.gson.JsonParser;
import dev.myah.api.CredentialAwareProvider;
import dev.myah.api.CredentialRequirement;
import dev.myah.api.CredentialValidationResult;
import dev.myah.api.ProviderStatus;
import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.api.network.HttpService;
import dev.myah.config.CredentialState;
import dev.myah.config.CredentialsStore;
import dev.myah.config.MyahConfig;
import dev.myah.core.ExpiringCache;
import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import java.net.Proxy;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** Official Hypixel v2 player endpoint adapter. Provider JSON stays in this class. */
public final class HypixelStatsProvider implements StatsProvider, CredentialAwareProvider {
    private static final String PRISM_URL = "https://flashlight.prismoverlay.com/v1/playerdata?uuid=";
    private static final String AURORA_URL = "https://api.bordic.xyz/v3/cache/hypixel?uuid=";
    private static final String PRISM_VERSION = "v1.11.0";
    private static final String PRISM_USER_ID = UUID.randomUUID().toString().replace("-", "");
    private final HttpService http;
    private final CredentialsStore credentials;
    private final MyahConfig config;
    private final MyahStatsService myahStats;
    private final dev.myah.player.SessionStats sessionStats;
    private final PrismProxyPool prismProxies;
    private final ExpiringCache<UUID, PlayerStatsResult> cache = new ExpiringCache<UUID, PlayerStatsResult>();
    private final ExpiringCache<UUID, PlayerStatsResult> myahCache = new ExpiringCache<UUID, PlayerStatsResult>();
    private final ExpiringCache<UUID, PlayerStatsResult> prismCache = new ExpiringCache<UUID, PlayerStatsResult>();
    private final ExpiringCache<UUID, PlayerStatsResult> auroraCache = new ExpiringCache<UUID, PlayerStatsResult>();
    private volatile ProviderStatus status = ProviderStatus.UNCONFIGURED;
    private volatile long lastLatencyMs;

    public HypixelStatsProvider(HttpService http, CredentialsStore credentials, MyahConfig config) {
        this(http, credentials, config, null, null);
    }

    public HypixelStatsProvider(HttpService http, CredentialsStore credentials, MyahConfig config, TaskExecutor executor) {
        this(http, credentials, config, executor, null);
    }

    public HypixelStatsProvider(HttpService http, CredentialsStore credentials, MyahConfig config, TaskExecutor executor, MyahStatsService myahStats) {
        this(http, credentials, config, executor, myahStats, null);
    }

    public HypixelStatsProvider(HttpService http, CredentialsStore credentials, MyahConfig config, TaskExecutor executor,
                                MyahStatsService myahStats, dev.myah.player.SessionStats sessionStats) {
        this.http = http;
        this.credentials = credentials;
        this.config = config;
        this.myahStats = myahStats;
        this.sessionStats = sessionStats;
        this.prismProxies = new PrismProxyPool(executor);
    }

    @Override public String getId() { return "hypixel"; }
    @Override public boolean isEnabled() { return config.overlay.enabled || config.providers.hypixelEnabled; }
    @Override public ProviderStatus getStatus() { return !isEnabled() ? ProviderStatus.DISABLED : status; }
    public long getLastLatencyMs() { return lastLatencyMs; }
    public int cacheSize() { return cache.size() + myahCache.size() + prismCache.size() + auroraCache.size(); }
    public int queuedRequests() { return cache.pendingCount() + myahCache.pendingCount() + prismCache.pendingCount() + auroraCache.pendingCount(); }

    @Override
    public CompletableFuture<PlayerStatsResult> lookup(final UUID uuid, final String knownName) {
        if (!isEnabled()) return CompletableFuture.completedFuture(PlayerStatsResult.unavailable(uuid, knownName, "DISABLED"));
        final String selected = config.providers.statsApi;
        return lookup(uuid, knownName, selected, cacheFor(selected)).thenCompose(new Function<PlayerStatsResult, CompletableFuture<PlayerStatsResult>>() {
            @Override public CompletableFuture<PlayerStatsResult> apply(PlayerStatsResult result) {
                return result.isAvailable() ? CompletableFuture.completedFuture(result) : lookupFallback(uuid, knownName, selected, 0, result);
            }
        });
    }

    /** Uses Prism directly for local visual features without changing the selected stats provider. */
    public CompletableFuture<PlayerStatsResult> lookupPrism(final UUID uuid, final String knownName) {
        if (!isEnabled()) return CompletableFuture.completedFuture(PlayerStatsResult.unavailable(uuid, knownName, "DISABLED"));
        return lookup(uuid, knownName, MyahConfig.STATS_API_PRISM, prismCache);
    }

    /** Fetches the Myah-enriched payload so reviewed tags are available when another provider is selected. */
    public CompletableFuture<PlayerStatsResult> lookupMyah(final UUID uuid, final String knownName) {
        if (!isEnabled()) return CompletableFuture.completedFuture(PlayerStatsResult.unavailable(uuid, knownName, "DISABLED"));
        return lookup(uuid, knownName, MyahConfig.STATS_API_MYAH, myahCache);
    }

    private CompletableFuture<PlayerStatsResult> lookupFallback(final UUID uuid, final String knownName, final String selected,
                                                                final int index, final PlayerStatsResult last) {
        List<String> providers = fallbackProviders(selected);
        if (index >= providers.size()) return CompletableFuture.completedFuture(last);
        final String provider = providers.get(index);
        return lookup(uuid, knownName, provider, cacheFor(provider)).thenCompose(new Function<PlayerStatsResult, CompletableFuture<PlayerStatsResult>>() {
            @Override public CompletableFuture<PlayerStatsResult> apply(PlayerStatsResult result) {
                return result.isAvailable() ? CompletableFuture.completedFuture(result)
                    : lookupFallback(uuid, knownName, selected, index + 1, result);
            }
        });
    }

    static List<String> fallbackProviders(String selected) {
        List<String> providers = new java.util.ArrayList<String>();
        for (String provider : new String[] { MyahConfig.STATS_API_MYAH, MyahConfig.STATS_API_PRISM, MyahConfig.STATS_API_AURORA, MyahConfig.STATS_API_HYPIXEL }) {
            if (!provider.equals(selected)) providers.add(provider);
        }
        return providers;
    }

    private ExpiringCache<UUID, PlayerStatsResult> cacheFor(String provider) {
        if (MyahConfig.STATS_API_MYAH.equals(provider)) return myahCache;
        if (MyahConfig.STATS_API_PRISM.equals(provider)) return prismCache;
        if (MyahConfig.STATS_API_AURORA.equals(provider)) return auroraCache;
        return cache;
    }

    private CompletableFuture<PlayerStatsResult> lookup(final UUID uuid, final String knownName, final String provider,
                                                        ExpiringCache<UUID, PlayerStatsResult> targetCache) {
        return targetCache.get(uuid, config.providers.statsTtlMs, new java.util.function.Supplier<CompletableFuture<PlayerStatsResult>>() {
            @Override public CompletableFuture<PlayerStatsResult> get() {
                final boolean myah = MyahConfig.STATS_API_MYAH.equals(provider);
                final boolean official = MyahConfig.STATS_API_HYPIXEL.equals(provider);
                final boolean aurora = MyahConfig.STATS_API_AURORA.equals(provider);
                final String providerName = myah ? "Myah" : official ? "Hypixel" : aurora ? "Aurora" : "Prism";
                status = ProviderStatus.UNKNOWN;
                if (official && !credentials.get(getId()).isConfigured()) {
                    status = ProviderStatus.UNCONFIGURED;
                    MyahLog.warn("Hypixel stats unavailable uuid=" + uuid + " reason=unconfigured API key");
                    return CompletableFuture.completedFuture(PlayerStatsResult.unavailable(uuid, knownName, "UNCONFIGURED"));
                }
                HttpRequest request = myah ? null : official
                    ? HttpRequest.get("https://api.hypixel.net/v2/player?uuid=" + encode(uuid.toString().replace("-", "")))
                        .header("API-Key", credentials.get(getId()).value.trim())
                    : aurora
                        ? HttpRequest.get(auroraUrl(uuid, config.providers.auroraKeyEnabled ? credentials.get("aurora").value : ""))
                    : HttpRequest.get(PRISM_URL + encode(uuid.toString().replace("-", "")))
                        .header("User-Agent", "Mozilla/5.0")
                        .header("X-User-Id", PRISM_USER_ID)
                        .header("X-Prism-Version", PRISM_VERSION);
                if (request != null) request.stats();
                MyahLog.debug("Stats lookup queued uuid=" + uuid);
                CompletableFuture<HttpResponse> response = myah
                    ? myahStats == null
                        ? CompletableFuture.completedFuture(new HttpResponse(503, "", Collections.<String, List<String>>emptyMap(), 0L))
                        : myahStats.lookup(uuid, false)
                    : official || aurora ? http.execute(request)
                    : prismProxies.nextProxy(config.providers.prismProxyRotation, config.providers.prismProxyFile)
                        .thenCompose(new Function<Proxy, CompletableFuture<HttpResponse>>() {
                            @Override public CompletableFuture<HttpResponse> apply(Proxy proxy) {
                                return http.execute(proxy == null ? request : request.proxy(proxy));
                            }
                        });
                return response.thenApply(new Function<HttpResponse, PlayerStatsResult>() {
                    @Override public PlayerStatsResult apply(HttpResponse response) {
                        lastLatencyMs = response.getLatencyMs();
                        status = official ? statusFor(response.getStatusCode()) : prismStatusFor(response.getStatusCode());
                        if (response.getStatusCode() != 200) {
                            String error = consoleError(response.getBody());
                            MyahLog.warn(providerName + " stats unavailable uuid=" + uuid
                                + " http=" + response.getStatusCode() + (error.isEmpty() ? "" : " error=" + error));
                            return PlayerStatsResult.unavailable(uuid, knownName, status.name());
                        }
                        PlayerStatsResult result = parse(uuid, knownName, response.getBody());
                        if (sessionStats != null && result.isAvailable()) sessionStats.checked(uuid);
                        return result;
                    }
                }).exceptionally(new java.util.function.Function<Throwable, PlayerStatsResult>() {
                    @Override public PlayerStatsResult apply(Throwable failure) {
                        status = ProviderStatus.UNAVAILABLE;
                        MyahLog.warn(providerName + " stats request failed uuid=" + uuid, failure);
                        return PlayerStatsResult.unavailable(uuid, knownName, "UNAVAILABLE");
                    }
                });
            }
        });
    }

    @Override
    public List<CredentialRequirement> getCredentialRequirements() {
        return Collections.singletonList(new CredentialRequirement("apiKey", "API Key", "Optional: enables official Hypixel statistics; Prism and Aurora work without one.", false, true, "https://developer.hypixel.net/"));
    }

    @Override
    public CompletableFuture<CredentialValidationResult> validateCredentials() {
        if (!credentials.get(getId()).isConfigured()) return CompletableFuture.completedFuture(new CredentialValidationResult(CredentialState.UNCONFIGURED, "No API key configured"));
        status = ProviderStatus.VALIDATING;
        HttpRequest request = HttpRequest.get("https://api.hypixel.net/v2/counts").header("API-Key", credentials.get(getId()).value.trim()).retries(0).stats();
        return http.execute(request).thenApply(new Function<HttpResponse, CredentialValidationResult>() {
            @Override public CredentialValidationResult apply(HttpResponse response) {
                CredentialState state = credentialState(response.getStatusCode());
                status = statusFor(response.getStatusCode());
                return new CredentialValidationResult(state, response.getStatusCode() == 200 ? "Credential validated" : "HTTP " + response.getStatusCode());
            }
        }).exceptionally(new java.util.function.Function<Throwable, CredentialValidationResult>() {
            @Override public CredentialValidationResult apply(Throwable failure) {
                status = ProviderStatus.UNAVAILABLE;
                return new CredentialValidationResult(CredentialState.UNAVAILABLE, "Service unavailable");
            }
        });
    }

    @Override public void clearCache() { cache.clear(); myahCache.clear(); prismCache.clear(); auroraCache.clear(); prismProxies.clear(); }

    private PlayerStatsResult parse(UUID uuid, String fallbackName, String body) {
        try {
            JsonObject root = new JsonParser().parse(body).getAsJsonObject();
            if (!root.has("player") || root.get("player").isJsonNull()) {
                status = ProviderStatus.UNAVAILABLE;
                MyahLog.warn("Stats response missing player uuid=" + uuid);
                return PlayerStatsResult.unavailable(uuid, fallbackName, "MISSING");
            }
            JsonObject player = root.getAsJsonObject("player");
            String name = string(player, "displayname", fallbackName);
            JsonObject achievements = object(player, "achievements");
            JsonObject stats = object(player, "stats");
            JsonObject bedwars = object(stats, "Bedwars");
            int stars = BedWarsStatsMath.starsFromExperience(integer(bedwars, "Experience", 0));
            if (stars <= 0) stars = integer(achievements, "bedwars_level", 0);
            int finalKills = integer(bedwars, "final_kills_bedwars", 0);
            int finalDeaths = integer(bedwars, "final_deaths_bedwars", 0);
            int kills = integer(bedwars, "kills_bedwars", 0);
            int deaths = integer(bedwars, "deaths_bedwars", 0);
            int wins = integer(bedwars, "wins_bedwars", 0);
            int losses = integer(bedwars, "losses_bedwars", 0);
            int winstreak = integer(bedwars, "winstreak", 0);
            Map<String, String> socials = new LinkedHashMap<String, String>();
            JsonObject socialMedia = object(player, "socialMedia");
            JsonObject links = object(socialMedia, "links");
            for (Map.Entry<String, com.google.gson.JsonElement> entry : links.entrySet()) {
                if (entry.getValue().isJsonPrimitive()) {
                    String value = entry.getValue().getAsString();
                    if (value.length() <= 100) socials.put(entry.getKey(), value);
                }
            }
            List<PlayerFlag> flags = new ArrayList<PlayerFlag>();
            JsonElement tags = root.get("myahTags");
            if (tags != null && tags.isJsonArray()) for (JsonElement value : tags.getAsJsonArray()) {
                if (!value.isJsonObject()) continue;
                JsonObject tag = value.getAsJsonObject();
                String label = string(tag, "tag", "Community");
                String reason = string(tag, "reason", "Reviewed community tag");
                if (label.length() <= 32 && reason.length() <= 160) flags.add(new PlayerFlag("myah", label, reason, 1D, longValue(tag, "approvedAt", 0L) * 1000L));
            }
            status = ProviderStatus.AVAILABLE;
            return new PlayerStatsResult(uuid, name, false, stars, BedWarsStatsMath.ratio(finalKills, finalDeaths), BedWarsStatsMath.ratio(kills, deaths), BedWarsStatsMath.ratio(wins, losses), winstreak, "AVAILABLE", longValue(player, "firstLogin", 0L)).withNetworkLevel(integer(player, "networkLevel", 0)).withBedWarsTotals(finalKills, finalDeaths, wins + losses).withSocials(socials).withFlags(flags)
                .withModes(new GameModeStats(kills, deaths, wins, losses, bedwars.has("winstreak") ? winstreak : -1, stats.has("Bedwars")), duels(stats))
                .withSession(longValue(player, "lastLogin", 0L), longValue(player, "lastLogout", 0L));
        } catch (Exception exception) {
            status = ProviderStatus.UNAVAILABLE;
            MyahLog.warn("Stats response could not be parsed uuid=" + uuid, exception);
            return PlayerStatsResult.unavailable(uuid, fallbackName, "MALFORMED");
        }
    }

    /** Overall Duels totals; a missing current_winstreak means the player hides winstreaks. */
    static GameModeStats duels(JsonObject stats) {
        JsonObject duels = object(stats, "Duels");
        return new GameModeStats(integer(duels, "kills", 0), integer(duels, "deaths", 0), integer(duels, "wins", 0),
            integer(duels, "losses", 0), integer(duels, "current_winstreak", -1), stats != null && stats.has("Duels"));
    }

    private static JsonObject object(JsonObject parent, String key) { return parent != null && parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject(); }
    private static String string(JsonObject object, String key, String fallback) { return object.has(key) ? object.get(key).getAsString() : fallback; }
    private static int integer(JsonObject object, String key, int fallback) { try { return object.has(key) ? object.get(key).getAsInt() : fallback; } catch (Exception ignored) { return fallback; } }
    private static long longValue(JsonObject object, String key, long fallback) { try { return object.has(key) ? object.get(key).getAsLong() : fallback; } catch (Exception ignored) { return fallback; } }
    static String auroraUrl(UUID uuid, String key) {
        String value = AURORA_URL + encode(uuid.toString().replace("-", ""));
        return key == null || key.trim().isEmpty() ? value : value + "&key=" + encode(key.trim());
    }
    private static String encode(String value) { try { return URLEncoder.encode(value, StandardCharsets.UTF_8.name()); } catch (Exception ignored) { return value; } }
    static String consoleError(String body) {
        String value = body == null ? "" : body.replaceAll("[\\r\\n]+", " ").trim();
        return value.length() <= 256 ? value : value.substring(0, 253) + "...";
    }
    private static ProviderStatus statusFor(int code) { if (code == 200) return ProviderStatus.AVAILABLE; if (code == 403 || code == 401) return ProviderStatus.INVALID_CREDENTIAL; if (code == 429) return ProviderStatus.RATE_LIMITED; return ProviderStatus.UNAVAILABLE; }
    private static ProviderStatus prismStatusFor(int code) { return code == 200 ? ProviderStatus.AVAILABLE : code == 429 ? ProviderStatus.RATE_LIMITED : ProviderStatus.UNAVAILABLE; }
    private static CredentialState credentialState(int code) { if (code == 200) return CredentialState.VALID; if (code == 401 || code == 403) return CredentialState.UNAUTHORIZED; if (code == 429) return CredentialState.RATE_LIMITED; return CredentialState.UNAVAILABLE; }
}
