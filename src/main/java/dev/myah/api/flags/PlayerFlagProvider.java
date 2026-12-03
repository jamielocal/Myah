package dev.myah.api.flags;

import dev.myah.api.ProviderStatus;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface PlayerFlagProvider {
    String getId();
    CompletableFuture<PlayerFlagResult> lookup(UUID uuid, String name);
    ProviderStatus getStatus();
    boolean isEnabled();
    void clearCache();
}

