package dev.myah.api;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface CredentialAwareProvider {
    List<CredentialRequirement> getCredentialRequirements();
    CompletableFuture<CredentialValidationResult> validateCredentials();
}

