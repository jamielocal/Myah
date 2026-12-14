package dev.myah.ui.screen;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import dev.myah.api.flags.FlagMerger;
import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.flags.PlayerFlagResult;
import dev.myah.api.stats.GameModeStats;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.core.LocalDisplayFaker;
import dev.myah.core.MyahCore;
import dev.myah.player.ResolvedPlayer;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;

/**
 * Read-only /player profile: identity header, BedWars and Duels stat cards, flags and socials.
 * Laid out at a fixed design size and scaled down to fit small windows.
 */
public final class PlayerProfileScreen extends MyahScreen {
    private static final float W = 620F, H = 356F, PAD = 22F, GAP = 12F;
    private static final float CARD_W = (W - PAD * 2F - GAP) / 2F;
    private static final float STATS_Y = 88F, STATS_H = 132F;
    private static final float LOWER_Y = STATS_Y + STATS_H + GAP;
    private static final int BEDWARS_ACCENT = 0xFFE5534B;
    private static final int DUELS_ACCENT = 0xFF58A6FF;

    private final MyahCore core = MyahCore.get();
    private final FontManager fonts = core.fonts();
    private final String requestedName;
    private volatile ResolvedPlayer profile;
    private volatile PlayerStatsResult stats;
    private volatile List<PlayerFlag> flags = Collections.emptyList();
    private volatile ResourceLocation skin;
    private volatile String state = "Resolving Minecraft profile...";
    private boolean started;
    private float originX, originY, scale = 1F;

    public PlayerProfileScreen(String requestedName) { this.requestedName = requestedName; }

    @Override public void initGui() {
        if (started) return;
        started = true;
        core.usernameResolver().resolve(requestedName).whenComplete((value, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (failure != null) { state = safeMessage(failure); return; }
                profile = value;
                state = "Loading stats...";
                requestSkin(value);
                requestStats(value);
                requestFlags(value);
            }));
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        layout();
        float mx = (mouseX - originX) / scale, my = (mouseY - originY) / scale;
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(originX, originY, 0F);
            GlStateManager.scale(scale, scale, 1F);
            UiTheme.window(0F, 0F, W, H);
            button("Back", W - PAD - 56F, 22F, 56F, 23F, mx, my);
            drawHeader();
            UiTheme.divider(PAD, 76F, W - PAD * 2F);
            if (profile == null) {
                fonts.regular(10F).draw(state, PAD, STATS_Y + 4F, UiTheme.MUTED);
                return;
            }
            GameModeStats bedWars = stats == null ? null : stats.getBedWars();
            GameModeStats duels = stats == null ? null : stats.getDuels();
            drawModeCard("BEDWARS", BEDWARS_ACCENT, PAD, bedWarsSubtitle(), new String[] {"FKDR", "KDR", "WINS", "KILLS", "DEATHS", "WINSTREAK"},
                bedWarsValues(bedWars), bedWarsColors(bedWars));
            drawModeCard("DUELS", DUELS_ACCENT, PAD + CARD_W + GAP, duelsSubtitle(duels), new String[] {"WLR", "KDR", "WINS", "KILLS", "DEATHS", "WINSTREAK"},
                duelsValues(duels), duelsColors(duels));
            drawFlags(PAD, LOWER_Y);
            drawSocials(PAD + CARD_W + GAP, LOWER_Y);
        } finally {
            GlStateManager.popMatrix();
        }
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        layout();
        float mx = (mouseX - originX) / scale, my = (mouseY - originY) / scale;
        if (button == 0 && inside(mx, my, W - PAD - 56F, 22F, 56F, 23F)) mc.displayGuiScreen(null);
    }

    @Override protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(null); return; }
        super.keyTyped(character, keyCode);
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void layout() {
        scale = Math.min(1F, Math.min((width - 16F) / W, (height - 16F) / H));
        originX = (width - W * scale) / 2F;
        originY = (height - H * scale) / 2F;
    }

    private void drawHeader() {
        UiTheme.panel(PAD, 20F, 46F, 46F, 7F, UiTheme.PANEL);
        drawSkin(PAD + 5F, 25F, 36);
        String name = profile == null ? requestedName : profile.getName();
        float textX = PAD + 58F;
        fonts.medium(16F).draw(dev.myah.chat.PlayerNames.colorize(name), textX, 22F, UiTheme.TEXT);
        QuicksandFontRenderer small = fonts.regular(9F);
        StringBuilder detail = new StringBuilder();
        if (stats != null && stats.isAvailable()) {
            detail.append(LocalDisplayFaker.formatStar(stats.getStars())).append("§r  ");
            if (stats.getNetworkLevel() > 0) detail.append("§7Level ").append(stats.getNetworkLevel()).append("  ");
            String joined = joined(stats.getFirstLogin());
            if (!joined.isEmpty()) detail.append("§7Joined ").append(joined);
        } else if (profile != null) {
            detail.append("§7").append(profile.getUuid());
        }
        small.draw(detail.toString(), textX, 45F, UiTheme.MUTED);
        String status = status();
        if (!status.isEmpty()) {
            float pillWidth = small.width(status) + 16F;
            float pillX = W - PAD - 56F - 10F - pillWidth;
            int color = statusColor();
            UiTheme.panel(pillX, 24F, pillWidth, 19F, 9.5F, RenderPrimitives.withAlpha(color, 0x30));
            small.draw(status, pillX + 8F, 24F + (19F - small.height()) / 2F + 1F, color);
        }
    }

    private void drawModeCard(String title, int accent, float x, String subtitle, String[] labels, String[] values, int[] colors) {
        UiTheme.panel(x, STATS_Y, CARD_W, STATS_H, 8F, UiTheme.PANEL);
        RenderPrimitives.roundedRect(x + 12F, STATS_Y + 13F, 6F, 6F, 3F, accent);
        fonts.medium(10F).draw(title, x + 24F, STATS_Y + 10F, UiTheme.TEXT);
        if (!subtitle.isEmpty()) {
            QuicksandFontRenderer small = fonts.regular(8F);
            small.draw(subtitle, x + CARD_W - 12F - small.width(subtitle), STATS_Y + 12F, UiTheme.DIM);
        }
        float tileGap = 6F, tileW = (CARD_W - 20F - tileGap * 2F) / 3F, tileH = 42F;
        for (int index = 0; index < labels.length; index++) {
            float tileX = x + 10F + (index % 3) * (tileW + tileGap);
            float tileY = STATS_Y + 32F + (index / 3) * (tileH + tileGap);
            UiTheme.panel(tileX, tileY, tileW, tileH, 6F, UiTheme.ELEVATED);
            fonts.regular(7.5F).draw(labels[index], tileX + 9F, tileY + 8F, UiTheme.DIM);
            fonts.medium(13F).draw(values[index], tileX + 9F, tileY + 21F, colors[index]);
        }
    }

    private void drawFlags(float x, float y) {
        float height = H - y - PAD;
        UiTheme.panel(x, y, CARD_W, height, 8F, UiTheme.PANEL);
        fonts.medium(10F).draw("FLAGS", x + 12F, y + 10F, UiTheme.TEXT);
        if (flags.isEmpty()) { fonts.regular(9F).draw("No flags found", x + 12F, y + 32F, UiTheme.DIM); return; }
        QuicksandFontRenderer body = fonts.regular(8.5F);
        for (int index = 0; index < flags.size() && index < 4; index++) {
            PlayerFlag flag = flags.get(index);
            float rowY = y + 30F + index * 15F;
            RenderPrimitives.roundedRect(x + 12F, rowY + 2F, 4F, 4F, 2F, 0xFFFFB85C);
            body.draw(fit(flag.getProviderId() + ": " + flag.getTag(), 44), x + 22F, rowY, UiTheme.MUTED);
        }
    }

    private void drawSocials(float x, float y) {
        float height = H - y - PAD;
        UiTheme.panel(x, y, CARD_W, height, 8F, UiTheme.PANEL);
        fonts.medium(10F).draw("SOCIALS", x + 12F, y + 10F, UiTheme.TEXT);
        if (stats == null || stats.getSocials().isEmpty()) {
            fonts.regular(9F).draw(stats == null ? "Loading..." : "Not linked on Hypixel", x + 12F, y + 32F, UiTheme.DIM);
            return;
        }
        QuicksandFontRenderer label = fonts.medium(8.5F), body = fonts.regular(8.5F);
        int index = 0;
        for (Map.Entry<String, String> entry : stats.getSocials().entrySet()) {
            if (index >= 4) break;
            float rowY = y + 30F + index++ * 15F;
            String key = socialName(entry.getKey());
            label.draw(key, x + 12F, rowY, UiTheme.TEXT);
            body.draw(fit(entry.getValue(), 40), x + 12F + Math.max(58F, label.width(key) + 8F), rowY, UiTheme.MUTED);
        }
    }

    private String[] bedWarsValues(GameModeStats mode) {
        if (!usable(mode)) return placeholders(6);
        return new String[] {ratio(stats.getFkdr()), ratio(mode.getKdr()), count(mode.getWins()),
            count(mode.getKills()), count(mode.getDeaths()), winstreak(mode.getWinstreak())};
    }

    private int[] bedWarsColors(GameModeStats mode) {
        if (!usable(mode)) return dims(6);
        return new int[] {ratioColor(stats.getFkdr()), ratioColor(mode.getKdr()), UiTheme.TEXT, UiTheme.TEXT, UiTheme.TEXT,
            mode.getWinstreak() < 0 ? UiTheme.DIM : UiTheme.TEXT};
    }

    private String[] duelsValues(GameModeStats mode) {
        if (!usable(mode)) return placeholders(6);
        return new String[] {ratio(mode.getWlr()), ratio(mode.getKdr()), count(mode.getWins()),
            count(mode.getKills()), count(mode.getDeaths()), winstreak(mode.getWinstreak())};
    }

    private int[] duelsColors(GameModeStats mode) {
        if (!usable(mode)) return dims(6);
        return new int[] {ratioColor(mode.getWlr()), ratioColor(mode.getKdr()), UiTheme.TEXT, UiTheme.TEXT, UiTheme.TEXT,
            mode.getWinstreak() < 0 ? UiTheme.DIM : UiTheme.TEXT};
    }

    private boolean usable(GameModeStats mode) { return stats != null && stats.isAvailable() && mode != null; }

    private String[] placeholders(int count) {
        String[] out = new String[count];
        java.util.Arrays.fill(out, stats == null ? "..." : "-");
        return out;
    }

    private static int[] dims(int count) { int[] out = new int[count]; java.util.Arrays.fill(out, UiTheme.DIM); return out; }

    private String bedWarsSubtitle() {
        if (stats == null || !stats.isAvailable()) return "";
        GameModeStats mode = stats.getBedWars();
        return count(stats.getFinalKills()) + " finals  •  " + count(mode.getWins() + mode.getLosses()) + " games";
    }

    private String duelsSubtitle(GameModeStats mode) {
        if (stats == null || !stats.isAvailable() || mode == null) return "";
        if (!mode.isPresent()) return "No Duels data";
        return count(mode.getWins() + mode.getLosses()) + " games";
    }

    private String status() {
        if (profile == null) return "";
        if (stats == null) return "Loading";
        if (stats.isAvailable()) return "";
        return stats.isNicked() ? "Nicked / no stats" : "Stats " + stats.getAvailability().toLowerCase(Locale.ROOT);
    }

    private int statusColor() { return stats == null ? UiTheme.ACCENT : 0xFFFFB85C; }

    private void button(String label, float x, float y, float width, float height, float mouseX, float mouseY) {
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

    static String ratio(double value) { return String.format(Locale.ROOT, "%.2f", value); }
    static String count(int value) { return String.format(Locale.ROOT, "%,d", value); }
    static String winstreak(int value) { return value < 0 ? "Hidden" : count(value); }

    /** Grey under 1, white under 2, then gold, orange and pink for higher ratios. */
    static int ratioColor(double value) {
        if (value < 1D) return 0xFFB4B9C2;
        if (value < 2D) return 0xFFF2F3F5;
        if (value < 4D) return 0xFFFFD166;
        if (value < 8D) return 0xFFFF8A5C;
        return 0xFFFF5C8A;
    }

    static String joined(long firstLogin) {
        if (firstLogin <= 0L) return "";
        return new java.text.SimpleDateFormat("MMM yyyy", Locale.ROOT).format(new java.util.Date(firstLogin));
    }

    static String socialName(String key) {
        String value = key == null ? "" : key.toLowerCase(Locale.ROOT).replace('_', ' ');
        if ("youtube".equals(value)) return "YouTube";
        if ("tiktok".equals(value)) return "TikTok";
        if ("hypixel".equals(value)) return "Forums";
        return value.isEmpty() ? "" : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static boolean inside(float mouseX, float mouseY, float x, float y, float width, float height) { return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height; }
    private static String fit(String value, int length) { return value.length() <= length ? value : value.substring(0, length - 3) + "..."; }
    private static String safeMessage(Throwable failure) {
        String message = failure.getMessage();
        if (message == null || message.trim().isEmpty()) return "Player lookup unavailable";
        StringBuilder out = new StringBuilder();
        for (char character : message.toCharArray()) out.append(character == '\r' || character == '\n' ? ' ' : character);
        return out.toString();
    }
}
