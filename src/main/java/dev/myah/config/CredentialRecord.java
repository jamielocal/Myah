package dev.myah.config;

public final class CredentialRecord {
    public String value = "";
    public long lastValidatedAt;
    public CredentialState lastValidationResult = CredentialState.UNCONFIGURED;

    public boolean isConfigured() {
        return value != null && !value.trim().isEmpty();
    }

    public String maskedValue() {
        if (!isConfigured()) {
            return "Not configured";
        }
        String normalized = value.trim();
        if (normalized.length() < 9) {
            return "••••••••";
        }
        return normalized.substring(0, 4) + "••••••••" + normalized.substring(normalized.length() - 4);
    }
}

