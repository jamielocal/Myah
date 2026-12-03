package dev.myah.api.stats;

import dev.myah.api.ProviderStatus;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface StatsProvider {
    String getId();
    CompletableFuture<PlayerStatsResult> lookup(UUID uuid, String name);
    ProviderStatus getStatus();
    boolean isEnabled();
    void clearCache();
}

