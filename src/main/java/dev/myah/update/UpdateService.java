package dev.myah.update;

import dev.myah.MyahMod;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpService;
import dev.myah.config.MyahConfig;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import dev.myah.core.TaskExecutor;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.concurrent.CompletableFuture;

/** Signed update checks and explicit, hash-verified staging. Forge loads updates on the next launch. */
public final class UpdateService {
    private final MyahConfig config; private final HttpService http; private final NotificationManager notifications; private final TaskExecutor executor; private final File directory;
    private volatile UpdateManifest available; private volatile boolean checking; private volatile boolean downloading;
    public UpdateService(MyahConfig config, HttpService http, NotificationManager notifications, TaskExecutor executor, File configDirectory) { this.config=config; this.http=http; this.notifications=notifications; this.executor=executor; directory = new File(configDirectory, "myah/updates"); }
    public UpdateManifest available() { return available; }
    public CompletableFuture<UpdateManifest> check() {
        if (!config.updates.enabled || checking) return CompletableFuture.completedFuture(available);
        checking = true;
        return http.execute(HttpRequest.get(config.updates.manifestUrl).timeout(5000).retries(0)).thenApply(response -> {
            if (response.getStatusCode() != 200) throw new IllegalStateException("Update manifest HTTP " + response.getStatusCode());
            UpdateManifest manifest = UpdateManifest.parse(response.getBody());
            if (!manifest.verifies(config.updates.publicKeyPem)) throw new IllegalArgumentException("Update signature rejected");
            if (manifest.newerThan(MyahMod.VERSION)) {
                available = manifest; notifications.show("Update available", manifest.version + " is ready to download.", NotificationType.INFO, "update-available");
                if (config.updates.autoInstall) download();
            }
            return available;
        }).whenComplete((value, failure) -> checking = false).exceptionally(failure -> null);
    }

    /** Downloads only a previously signature-verified manifest, and never replaces a loaded mod jar. */
    public synchronized CompletableFuture<File> download() {
        final UpdateManifest manifest = available;
        if (manifest == null || downloading) return CompletableFuture.completedFuture(null);
        downloading = true;
        return executor.supply(new java.util.concurrent.Callable<File>() {
            @Override public File call() throws Exception {
                Files.createDirectories(directory.toPath());
                File temporary = new File(directory, manifest.version + ".jar.part");
                File target = new File(directory, manifest.version + ".jar");
                HttpURLConnection connection = (HttpURLConnection) new URL(manifest.url).openConnection();
                dev.myah.api.network.TlsPolicy.configure(connection);
                connection.setInstanceFollowRedirects(false); connection.setConnectTimeout(5000); connection.setReadTimeout(15000); connection.setRequestProperty("Accept", "application/java-archive");
                if (connection.getResponseCode() != 200 || connection.getContentLengthLong() != manifest.size) throw new IllegalStateException("Update download was incomplete");
                MessageDigest digest = MessageDigest.getInstance("SHA-256"); long copied = 0L;
                try {
                    InputStream input = connection.getInputStream(); FileOutputStream output = new FileOutputStream(temporary);
                    try {
                        byte[] buffer = new byte[8192]; int count;
                        while ((count = input.read(buffer)) >= 0) { copied += count; if (copied > manifest.size) throw new IllegalStateException("Update exceeds manifest size"); output.write(buffer, 0, count); digest.update(buffer, 0, count); }
                    } finally { input.close(); output.close(); }
                    if (copied != manifest.size || !hex(digest.digest()).equals(manifest.sha256)) throw new IllegalStateException("Update hash rejected");
                    try { Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
                    catch (java.nio.file.AtomicMoveNotSupportedException ignored) { Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING); }
                    notifications.show("Update downloaded", "Restart and move " + target.getName() + " into mods.", NotificationType.INFO, "update-downloaded");
                    return target;
                } finally { connection.disconnect(); if (temporary.isFile()) temporary.delete(); }
            }
        }).exceptionally(failure -> { notifications.show("Update download failed", "The signed update could not be verified.", NotificationType.ERROR, "update-download-failed"); return null; })
            .whenComplete((value, failure) -> downloading = false);
    }

    private static String hex(byte[] bytes) { StringBuilder value = new StringBuilder(64); for (byte current : bytes) value.append(String.format(java.util.Locale.ROOT, "%02x", current & 255)); return value.toString(); }
}
