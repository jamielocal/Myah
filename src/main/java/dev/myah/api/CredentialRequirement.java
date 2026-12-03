package dev.myah.api;

public final class CredentialRequirement {
    private final String id;
    private final String displayName;
    private final String description;
    private final boolean required;
    private final boolean secret;
    private final String helpUrl;

    public CredentialRequirement(String id, String displayName, String description, boolean required, boolean secret, String helpUrl) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
        this.required = required;
        this.secret = secret;
        this.helpUrl = helpUrl;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }
    public boolean isRequired() { return required; }
    public boolean isSecret() { return secret; }
    public String getHelpUrl() { return helpUrl; }
}

