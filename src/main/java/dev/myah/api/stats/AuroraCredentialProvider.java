package dev.myah.api.stats;

import dev.myah.api.CredentialAwareProvider;
import dev.myah.api.CredentialRequirement;
import dev.myah.api.CredentialValidationResult;
import dev.myah.config.CredentialState;
import dev.myah.config.CredentialsStore;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Optional Aurora key entry; the player-cache endpoint also works without one. */
public final class AuroraCredentialProvider implements CredentialAwareProvider {
    private final CredentialsStore credentials;

    public AuroraCredentialProvider(CredentialsStore credentials) {
        this.credentials = credentials;
    }

    @Override public List<CredentialRequirement> getCredentialRequirements() {
        return Collections.singletonList(new CredentialRequirement("apiKey", "API Key",
            "Optional: paste your own or a shared Aurora key. Leave blank for keyless Aurora stats.",
            false, true, "https://api.bordic.xyz/#description/introduction"));
    }

    @Override public CompletableFuture<CredentialValidationResult> validateCredentials() {
        return CompletableFuture.completedFuture(new CredentialValidationResult(
            credentials.get("aurora").isConfigured() ? CredentialState.UNKNOWN : CredentialState.UNCONFIGURED,
            "Aurora key is applied to player-cache requests"));
    }
}
