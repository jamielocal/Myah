package dev.myah.ui.screen;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import dev.myah.api.flags.FlagMerger;
import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.flags.PlayerFlagResult;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.core.MyahCore;
import dev.myah.player.ResolvedPlayer;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;

/** Read-only profile card backed by the existing resolver, stats provider, flag providers, and skin cache. */
public final class PlayerProfileScreen extends MyahScreen {
    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final String requestedName;
    private volatile ResolvedPlayer profile;
    private volatile PlayerStatsResult stats;
    private volatile List<PlayerFlag> flags = Collections.emptyList();
    private volatile ResourceLocation skin;
    private volatile String state = "Resolving Minecraft profile...";
    private boolean started;

    public PlayerProfileScreen(String requestedName) { this.requestedName = requestedName; }

    @Override public void initGui() {
        if (started) return;
        started = true;
        core.usernameResolver().resolve(requestedName).whenComplete((value, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (failure != null) { state = safeMessage(failure); return; }
                profile = value;
                state = "Loading player data...";
                requestSkin(value);
                requestStats(value);
                requestFlags(value);
            }));
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        float panelWidth = Math.min(590F, width - 16F);
        float panelHeight = Math.min(340F, height - 16F);
        float x = (width - panelWidth) / 2F;
        float y = (height - panelHeight) / 2F;
        UiTheme.window(x, y, panelWidth, panelHeight);
        fonts.medium(18F).draw("Player Profile", x + 22F, y + 20F, UiTheme.TEXT);
        fonts.regular(9F).draw("Read-only stats, skin, and blacklist data", x + 22F, y + 43F, UiTheme.MUTED);
        button("Back", x + panelWidth - 78F, y + 18F, 56F, 23F, mouseX, mouseY);
        UiTheme.divider(x + 22F, y + 62F, panelWidth - 44F);

        if (profile == null) {
            fonts.medium(12F).draw(requestedName, x + 24F, y + 88F, UiTheme.TEXT);
            fonts.regular(10F).draw(state, x + 24F, y + 111F, UiTheme.MUTED);
            return;
        }
        drawIdentity(x, y);
        drawStats(x, y);
        drawFlags(x, y);
        drawSocials(x, y);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        float panelWidth = Math.min(590F, width - 16F);
        float panelHeight = Math.min(340F, height - 16F);
        float x = (width - panelWidth) / 2F;
        float y = (height - panelHeight) / 2F;
        if (button == 0 && inside(mouseX, mouseY, x + panelWidth - 78F, y + 18F, 56F, 23F)) mc.displayGuiScreen(null);
    }

    @Override protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(null); return; }
        super.keyTyped(character, keyCode);
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void drawIdentity(float x, float y) {
        UiTheme.panel(x + 22F, y + 80F, 132F, 132F, 6F, UiTheme.PANEL);
        drawSkin(x + 40F, y + 98F, 96);
        fonts.medium(15F).draw(dev.myah.chat.PlayerNames.colorize(profile.getName()), x + 176F, y + 87F, UiTheme.TEXT);
        fonts.regular(9F).draw("UUID " + profile.getUuid().toString(), x + 176F, y + 110F, UiTheme.MUTED);
        String status = stats == null ? state : stats.isAvailable() ? "Stats loaded" : stats.isNicked() ? "Nicked / no public stats" : stats.getAvailability();
        fonts.regular(10F).draw(status, x + 176F, y + 134F, stats != null && !stats.isAvailable() ? 0xFFFFB85C : UiTheme.ACCENT);
    }

    private void drawStats(float x, float y) {
        statCard("STARS", stats == null ? "..." : stats.isAvailable() ? Integer.toString(stats.getStars()) : "-", x + 176F, y + 160F);
        statCard("FKDR", stats == null ? "..." : stats.isAvailable() ? ratio(stats.getFkdr()) : "-", x + 266F, y + 160F);
        statCard("KDR", stats == null ? "..." : stats.isAvailable() ? ratio(stats.getKdr()) : "-", x + 356F, y + 160F);
        statCard("WLR", stats == null ? "..." : stats.isAvailable() ? ratio(stats.getWlr()) : "-", x + 446F, y + 160F);
        statCard("WINSTREAK", stats == null ? "..." : stats.isAvailable() ? Integer.toString(stats.getWinstreak()) : "-", x + 176F, y + 222F);
        statCard("NICK", stats == null ? "..." : stats.isNicked() ? "YES" : "NO", x + 266F, y + 222F);
    }

    private void drawFlags(float x, float y) {
        float left = x + 22F, top = y + 230F, width = 132F;
        UiTheme.panel(left, top, width, 88F, 6F, UiTheme.PANEL);
        fonts.medium(9F).draw("FLAGS", left + 10F, top + 10F, UiTheme.TEXT);
        if (flags.isEmpty()) { fonts.regular(9F).draw("No flags found", left + 10F, top + 31F, UiTheme.DIM); return; }
        for (int index = 0; index < flags.size() && index < 3; index++) {
            PlayerFlag flag = flags.get(index);
            fonts.regular(8F).draw(fit(flag.getProviderId() + ": " + flag.getTag(), 19), left + 10F, top + 30F + index * 17F, UiTheme.MUTED);
        }
    }

    private void drawSocials(float x, float y) {
        float left = x + 176F, top = y + 280F;
        fonts.medium(9F).draw("SOCIALS", left, top, UiTheme.TEXT);
        if (stats == null || stats.getSocials().isEmpty()) {
            fonts.regular(8F).draw("Not provided by Hypixel", left, top + 16F, UiTheme.DIM);
            return;
        }
        int index = 0;
        for (java.util.Map.Entry<String, String> entry : stats.getSocials().entrySet()) {
            if (index++ >= 3) break;
            fonts.regular(8F).draw(fit(entry.getKey() + ": " + entry.getValue(), 48), left, top + 16F + index * 13F, UiTheme.MUTED);
        }
    }

    private void statCard(String label, String value, float x, float y) {
        UiTheme.panel(x, y, 80F, 49F, 5F, UiTheme.PANEL);
        fonts.regular(8F).draw(label, x + 8F, y + 8F, UiTheme.DIM);
        fonts.medium(13F).draw(value, x + 8F, y + 24F, UiTheme.TEXT);
    }

    private void button(String label, float x, float y, float width, float height, int mouseX, int mouseY) {
        UiTheme.control(x, y, width, height, UiTheme.CONTROL_RADIUS, inside(mouseX, mouseY, x, y, width, height));
        fonts.medium(9F).draw(label, x + (width - fonts.medium(9F).width(label)) / 2F, y + 7F, UiTheme.TEXT);
    }

    private void drawSkin(float x, float y, int size) {
        if (skin == null) return;
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        mc.getTextureManager().bindTexture(skin);
        drawScaledCustomSizeModalRect((int) x, (int) y, 8F, 8F, 8, 8, size, size, 64F, 64F);
        drawScaledCustomSizeModalRect((int) x, (int) y, 40F, 8F, 8, 8, size, size, 64F, 64F);
    }

    private void requestSkin(ResolvedPlayer value) {
        UUID uuid = value.getUuid();
        skin = DefaultPlayerSkin.getDefaultSkin(uuid);
        Minecraft.getMinecraft().getSkinManager().loadProfileTextures(new GameProfile(uuid, value.getName()), new SkinManager.SkinAvailableCallback() {
            @Override public void skinAvailable(MinecraftProfileTexture.Type type, ResourceLocation location, MinecraftProfileTexture texture) {
                if (MinecraftProfileTexture.Type.SKIN == type) skin = location;
            }
        }, true);
    }

    private void requestStats(final ResolvedPlayer value) {
        core.hypixel().lookup(value.getUuid(), value.getName()).whenComplete((result, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                stats = failure == null ? result : PlayerStatsResult.unavailable(value.getUuid(), value.getName(), "UNAVAILABLE");
                if (stats != null && "MISSING".equals(stats.getAvailability())) stats = stats.asNicked();
                state = stats != null && stats.isAvailable() ? "Stats loaded" : stats == null ? "Stats unavailable" : stats.getAvailability();
            }));
    }

    private void requestFlags(final ResolvedPlayer value) {
        final List<CompletableFuture<PlayerFlagResult>> requests = new ArrayList<CompletableFuture<PlayerFlagResult>>();
        requests.add(CompletableFuture.completedFuture(core.flags().asProviderResult(value.getUuid())));
        requests.add(core.urchin().lookup(value.getUuid(), value.getName()));
        CompletableFuture.allOf(requests.toArray(new CompletableFuture[requests.size()])).whenComplete((ignored, failure) -> {
            List<PlayerFlagResult> results = new ArrayList<PlayerFlagResult>();
            for (CompletableFuture<PlayerFlagResult> request : requests) {
                try { results.add(request.getNow(PlayerFlagResult.empty("unknown", value.getUuid(), "UNAVAILABLE"))); }
                catch (Exception ignoredFailure) { }
            }
            final List<PlayerFlag> resolved = FlagMerger.merge(results);
            Minecraft.getMinecraft().addScheduledTask(() -> flags = resolved);
        });
    }

    private static String ratio(double value) { return String.format(java.util.Locale.ROOT, "%.2f", value); }
    private static boolean inside(float mouseX, float mouseY, float x, float y, float width, float height) { return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height; }
    private static String fit(String value, int length) { return value.length() <= length ? value : value.substring(0, length - 3) + "..."; }
    private static String safeMessage(Throwable failure) { String message = failure.getMessage(); return message == null || message.trim().isEmpty() ? "Player lookup unavailable" : message.replaceAll("[\\r\\n]", " "); }
}
