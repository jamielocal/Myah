package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import dev.myah.player.SessionStats;
import dev.myah.render.font.FontManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/** Compact rounded session panel sharing the HUD card style. */
public final class SessionStatsRenderer {
    private final MyahConfig config;
    private final SessionStats stats;
    private final FontManager fonts;

    public SessionStatsRenderer(MyahConfig config, SessionStats stats, FontManager fonts) {
        this.config = config;
        this.stats = stats;
        this.fonts = fonts;
    }

    public void render() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.sessionStats.enabled || minecraft.theWorld == null || minecraft.thePlayer == null || minecraft.gameSettings.hideGUI) return;
        ScaledResolution screen = new ScaledResolution(minecraft);
        HudBounds bounds = bounds(config, screen.getScaledWidth(), screen.getScaledHeight());
        renderPreview(bounds.x, bounds.y);
    }

    public static HudBounds bounds(MyahConfig config, int width, int height) {
        return HudBounds.place(config.sessionStats.x, config.sessionStats.y, 158F, 104F, width, height);
    }

    public void renderPreview(float x, float y) {
        String[] labels = {"Kills", "Bed Breaks", "Games Played", "Stats Checked"};
        int[] snapshot = stats.snapshot();
        String[] values = new String[labels.length];
        for (int index = 0; index < labels.length; index++) values[index] = Integer.toString(snapshot[index]);
        HudCard.draw(fonts.regular(9F), fonts.medium(9F), x, y, "Session", labels, values, null, config.overlay.opacity);
    }
}
