package dev.myah.config;

import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import java.io.File;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/** Credentials are deliberately stored separately from regular configuration and never logged. */
public final class CredentialsStore {
    private final Path file;
    private final TaskExecutor executor;
    private CredentialsFile values = new CredentialsFile();

    public CredentialsStore(File minecraftConfigDirectory, TaskExecutor executor) {
        this.file = minecraftConfigDirectory.toPath().resolve("myah").resolve("credentials.json");
        this.executor = executor;
    }

    public synchronized void load() {
        values = JsonFiles.read(file, CredentialsFile.class, new CredentialsFile());
    }

    public synchronized CredentialRecord get(String providerId) {
        CredentialRecord record = values.providers.get(providerId);
        if (record == null) {
            record = new CredentialRecord();
            values.providers.put(providerId, record);
        }
        return record;
    }

    public synchronized void setSecret(String providerId, String secret) {
        CredentialRecord record = get(providerId);
        record.value = secret == null ? "" : secret;
        record.lastValidatedAt = 0L;
        record.lastValidationResult = record.isConfigured() ? CredentialState.UNKNOWN : CredentialState.UNCONFIGURED;
        saveAsync();
    }

    public synchronized void setValidation(String providerId, CredentialState state) {
        CredentialRecord record = get(providerId);
        record.lastValidatedAt = System.currentTimeMillis();
        record.lastValidationResult = state;
        saveAsync();
    }

    public synchronized boolean needsValidation(String providerId, long intervalMs) {
        CredentialRecord record = get(providerId);
        return record.isConfigured() && System.currentTimeMillis() - record.lastValidatedAt >= intervalMs;
    }

    private void saveAsync() {
        executor.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    synchronized (CredentialsStore.this) {
                        JsonFiles.writeAtomically(file, values);
                    }
                } catch (Exception exception) {
                    MyahLog.warn("Could not save credential metadata", exception);
                }
            }
        });
    }
}
