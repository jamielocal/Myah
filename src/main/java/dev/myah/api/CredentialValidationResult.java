package dev.myah.api;

import dev.myah.config.CredentialState;

public final class CredentialValidationResult {
    private final CredentialState state;
    private final String message;

    public CredentialValidationResult(CredentialState state, String message) {
        this.state = state;
        this.message = message;
    }

    public CredentialState getState() { return state; }
    public String getMessage() { return message; }
}

