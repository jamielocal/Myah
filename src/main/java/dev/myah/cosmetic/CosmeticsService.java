package dev.myah.cosmetic;

import dev.myah.config.MyahConfig;
import dev.myah.core.TaskExecutor;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import dev.myah.core.MyahCore;

/** One selected cape in GPU memory. All file, image and HTTP work runs in the shared background pool. */
public final class CosmeticsService {
    private static final ResourceLocation TEXTURE = new ResourceLocation("myah", "cosmetics/selected_cape");
    private final MyahConfig config;
    private final TaskExecutor executor;
    private final Path directory;
    private String requestedSource = "";
    private String status = "Account cape";
    private long changedAt;
    private int generation;
    private boolean loading;
    private boolean ready;
    private boolean forceRefresh;
    private final ClothCapeAnimator cloth = new ClothCapeAnimator();
    private final CosmeticUnlocker unlocker;
    private final LunarCosmeticBridge lunarCosmetics;

    public CosmeticsService(File configDirectory, MyahConfig config, TaskExecutor executor, final dev.myah.config.ConfigStore store) {
        this.config = config;
        this.executor = executor;
        this.directory = configDirectory.toPath().resolve("myah/capes");
        this.unlocker = new CosmeticUnlocker(config, store == null ? null : new Runnable() {
            @Override public void run() { store.saveSoon(); }
        });
        this.lunarCosmetics = new LunarCosmeticBridge(unlocker);
        // Injection means Lunar is the host: leave the wardrobe on by default.
        this.unlocker.forceEnable();
    }

    /** Local-only Lunar cosmetic unlock state; never touches the account or the network. */
    public CosmeticUnlocker unlocker() { return unlocker; }
    public LunarCosmeticBridge lunarCosmetics() { return lunarCosmetics; }
    public void tick() {
        cloth.tick(Minecraft.getMinecraft(), config.cosmetics.clothCapes);
        lunarCosmetics.tick();
        String source;
        try {
            source = config.cosmetics.enabled ? CapeImages.source(config.cosmetics,
                Minecraft.getMinecraft().getSession().getUsername()) : "";
        } catch (IllegalArgumentException failure) {
            invalidate("");
            status = failure.getMessage();
            return;
        }
        if (!source.equals(requestedSource)) {
            invalidate(source);
            status = "Loading cape...";
        }
        if (source.isEmpty()) {
            status = !config.cosmetics.enabled ? "Cosmetics disabled"
                : "None".equals(config.cosmetics.capeSource) ? "Cape hidden" : "Account cape";
            return;
        }
        if (loading || ready || changedAt == 0L || System.currentTimeMillis() - changedAt < 350L) { return; }
        changedAt = 0L;
        loading = true;
        final int request = generation;
        final String selected = source;
        final boolean refresh = forceRefresh;
        forceRefresh = false;
        // Dispatch via the scheduler so the pool's CallerRunsPolicy can never do IO on the client thread.
        executor.scheduler().execute(() -> executor.supply(() -> load(selected, refresh)).whenComplete((image, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                loading = false;
                if (request != generation) { return; }
                if (failure != null) {
                    Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                    status = cause instanceof IOException && cause.getMessage() != null
                        ? cause.getMessage() : "Cape unavailable. Use Reload to retry.";
                    return;
                }
                Minecraft.getMinecraft().getTextureManager().loadTexture(TEXTURE, new DynamicTexture(image));
                ready = true;
                status = "Cape ready";
            })));
    }

    public void reload() {
        invalidate("");
        forceRefresh = true;
        tick();
    }

    private void invalidate(String source) {
        if (ready) { Minecraft.getMinecraft().getTextureManager().deleteTexture(TEXTURE); }
        ready = false;
        requestedSource = source;
        changedAt = System.currentTimeMillis();
        generation++;
    }

    public String status() { return status; }
    public ClothCapeAnimator cloth() { return cloth; }
    public ResourceLocation previewTexture() { return ready && config.cosmetics.enabled ? TEXTURE : null; }
    public boolean isLocal(AbstractClientPlayer player) { return player == Minecraft.getMinecraft().thePlayer; }

    public ResourceLocation cape(AbstractClientPlayer player) {
        if (isLocal(player)) return previewTexture();
        if (!config.users.viewOtherUsers || !MyahCore.isAvailable()) return null;
        dev.myah.user.UserService.PresenceProfile profile = MyahCore.get().users().remoteProfile(player.getName());
        return profile == null || profile.getCape().isEmpty() ? null : new ResourceLocation("myah", "textures/capes/" + profile.getCape() + ".png");
    }

    public boolean hidesAccountCape(AbstractClientPlayer player) {
        if (isLocal(player)) return config.cosmetics.enabled && ("None".equals(config.cosmetics.capeSource) || previewTexture() != null);
        return cape(player) != null;
    }

    /** Returns a validated wing color for the local player or an opted-in myah profile; -1 means none. */
    public int wingColor(AbstractClientPlayer player) {
        String color = "";
        if (isLocal(player)) color = config.cosmetics.enabled && config.cosmetics.wings ? config.cosmetics.wingColor : "";
        else if (config.users.viewOtherUsers && MyahCore.isAvailable()) {
            dev.myah.user.UserService.PresenceProfile profile = MyahCore.get().users().remoteProfile(player.getName());
            color = profile != null && profile.hasWings() ? profile.getWingColor() : "";
        }
        try { return color.matches("[0-9A-Fa-f]{6}") ? Integer.parseInt(color, 16) : -1; }
        catch (Exception ignored) { return -1; }
    }

    private BufferedImage load(String source, boolean refresh) throws Exception {
        if (source.startsWith("resource:")) {
            try (InputStream input = CosmeticsService.class.getResourceAsStream(
                "/assets/myah/textures/capes/" + source.substring(9))) {
                if (input == null) { throw new IOException("Bundled cape missing."); }
                return CapeImages.decode(CapeImages.readBytes(input));
            }
        }
        Files.createDirectories(directory);
        if (source.startsWith("file:")) {
            Path file = directory.resolve(source.substring(5));
            if (!Files.isRegularFile(file)) { throw new IOException("Place the PNG in config/myah/capes, then Reload."); }
            if (!file.toRealPath().getParent().equals(directory.toRealPath())) {
                throw new IOException("Cape file must stay inside config/myah/capes.");
            }
            try (InputStream input = Files.newInputStream(file)) {
                return CapeImages.decode(CapeImages.readBytes(input));
            }
        }
        if (!source.startsWith("https://")) { throw new IOException("Remote cloaks require HTTPS."); }
        Path cache = directory.resolve("cache");
        Files.createDirectories(cache);
        StringBuilder key = new StringBuilder();
        for (byte part : MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8))) {
            key.append(String.format(java.util.Locale.ROOT, "%02x", part & 255));
        }
        Path file = cache.resolve(key + ".png");
        BufferedImage cached = null;
        if (Files.isRegularFile(file)) {
            try (InputStream input = Files.newInputStream(file)) {
                cached = CapeImages.decode(CapeImages.readBytes(input));
                if (!refresh && System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < 900000L) { return cached; }
            } catch (IOException ignored) {
                // A damaged cache entry is replaced only after a valid download.
            }
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(source).openConnection();
        dev.myah.api.network.TlsPolicy.configure(connection);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", "myah/1.0 (Minecraft Forge 1.8.9)");
        try {
            int response = connection.getResponseCode();
            if (response != 200) { throw new IOException(response == 404 ? "No cape found for that username." : "Cape provider unavailable. Use Reload to retry."); }
            if (connection.getContentLengthLong() > CapeImages.MAX_BYTES) { throw new IOException("Cape PNG exceeds 1 MiB."); }
            byte[] bytes;
            try (InputStream input = connection.getInputStream()) {
                bytes = CapeImages.readBytes(input);
            }
            BufferedImage image = CapeImages.decode(bytes);
            Path temporary = Files.createTempFile(cache, "cape-", ".tmp");
            try {
                Files.write(temporary, bytes);
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            return image;
        } catch (IOException failure) {
            if (cached != null) { return cached; }
            throw failure;
        } finally {
            connection.disconnect();
        }
    }
}
