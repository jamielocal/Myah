package dev.myah.api;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The credential prompt consumes this registry rather than hard-coding providers. Adding a
 * future blacklist only requires registering its provider and enabled setting with myah core.
 */
public final class CredentialProviderRegistration {
    private final String id;
    private final String displayName;
    private final CredentialAwareProvider provider;
    private final Supplier<Boolean> enabled;
    private final Consumer<Boolean> setEnabled;

    public CredentialProviderRegistration(String id, String displayName, CredentialAwareProvider provider, Supplier<Boolean> enabled, Consumer<Boolean> setEnabled) {
        this.id = id;
        this.displayName = displayName;
        this.provider = provider;
        this.enabled = enabled;
        this.setEnabled = setEnabled;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public CredentialAwareProvider getProvider() { return provider; }
    public boolean isEnabled() { return enabled.get(); }
    public void setEnabled(boolean value) { setEnabled.accept(value); }
}

