package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import dev.myah.player.ResourceCounter;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/** Uses the session panel's Atmosphere surface, spacing, and purple accent. */
public final class ResourceCountRenderer {
    private final MyahConfig config;
    private final FontManager fonts;

    public ResourceCountRenderer(MyahConfig config, FontManager fonts) { this.config = config; this.fonts = fonts; }

    public void render() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.resourceCount.enabled || minecraft.theWorld == null || minecraft.thePlayer == null || minecraft.gameSettings.hideGUI) return;
        ScaledResolution screen = new ScaledResolution(minecraft);
        HudBounds bounds = bounds(config, screen.getScaledWidth(), screen.getScaledHeight());
        renderAt(bounds.x, bounds.y, ResourceCounter.count(minecraft.thePlayer.inventory));
    }

    public static HudBounds bounds(MyahConfig config, int width, int height) {
        return HudBounds.place(config.resourceCount.x, config.resourceCount.y,
            158F * config.resourceCount.scale, 104F * config.resourceCount.scale, width, height);
    }

    public void renderPreview(float x, float y) {
        Minecraft minecraft = Minecraft.getMinecraft();
        renderAt(x, y, minecraft.thePlayer == null ? new int[] {4, 9, 81, 23} : ResourceCounter.count(minecraft.thePlayer.inventory));
    }

    private void renderAt(float x, float y, int[] counts) {
        drawScaled(fonts.regular(9F), fonts.medium(9F), x, y, config.resourceCount.scale, counts, config.overlay.opacity);
    }

    static void drawScaled(QuicksandFontRenderer font, QuicksandFontRenderer strong, float x, float y, float scale,
                           int[] counts, int opacity) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x, y, 0F);
            GlStateManager.scale(scale, scale, 1F);
            draw(font, strong, 0F, 0F, counts, opacity);
        } finally { GlStateManager.popMatrix(); }
    }

    static void draw(QuicksandFontRenderer font, QuicksandFontRenderer strong, float x, float y, int[] counts, int opacity) {
        String[] labels = {"Emeralds", "Diamonds", "Iron", "Gold"};
        int[] colors = {0xFF3DD68C, 0xFF5CD3F0, 0xFFD1D4DF, 0xFFFFC94D};
        String[] values = new String[labels.length];
        for (int index = 0; index < labels.length; index++) values[index] = Integer.toString(counts[index]);
        HudCard.draw(font, strong, x, y, "Resources", labels, values, colors, opacity);
    }
}
