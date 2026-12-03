package dev.myah.config;

public enum CredentialState {
    UNCONFIGURED,
    VALIDATING,
    VALID,
    INVALID,
    UNAUTHORIZED,
    RATE_LIMITED,
    UNAVAILABLE,
    UNKNOWN
}

