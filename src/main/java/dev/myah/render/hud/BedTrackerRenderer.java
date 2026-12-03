package dev.myah.render.hud;

import dev.myah.bedwars.BedTrackerService;
import dev.myah.config.MyahConfig;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumChatFormatting;

/** Compact own-bed status and distance HUD. */
public final class BedTrackerRenderer {
    private final MyahConfig config;
    private final BedTrackerService service;
    private final FontManager fonts;
    public BedTrackerRenderer(MyahConfig config, BedTrackerService service, FontManager fonts) {
        this.config = config; this.service = service; this.fonts = fonts;
    }

    public void render() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.bedDistance.enabled || !config.bedDistance.hud || !service.active() || minecraft.gameSettings.hideGUI) return;
        ScaledResolution screen = new ScaledResolution(minecraft);
        HudBounds bounds = bounds(config, screen.getScaledWidth(), screen.getScaledHeight());
        draw(fonts.regular(10F), bounds.x, bounds.y, config.bedDistance.scale, service.text(minecraft), config.overlay.opacity);
    }
    public void renderPreview(float x, float y) {
        draw(fonts.regular(10F), x, y, config.bedDistance.scale, "Bed: true | Distance: 23m", config.overlay.opacity);
    }
    public static HudBounds bounds(MyahConfig config, int width, int height) {
        return HudBounds.place(config.bedDistance.x, config.bedDistance.y, 180F * config.bedDistance.scale,
            24F * config.bedDistance.scale, width, height);
    }
    static void draw(QuicksandFontRenderer font, float x, float y, float scale, String text, int opacity) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x, y, 0F); GlStateManager.scale(scale, scale, 1F);
            RenderPrimitives.shadow(0F, 0F, 180F, 24F, 3F);
            RenderPrimitives.roundedRect(0F, 0F, 180F, 24F, 3F, opacity << 24 | 0x0D0D15);
            RenderPrimitives.rect(0F, 0F, 180F, 1.5F, 0xFF5D5FEF);
            String plain = EnumChatFormatting.getTextWithoutFormattingCodes(text);
            float fit = Math.min(1F, 164F / Math.max(1F, font.width(text)));
            GlStateManager.translate(90F, 12F, 0F); GlStateManager.scale(fit, fit, 1F);
            font.draw(text, -font.width(text) / 2F, -font.opticalCenterY(plain), 0xFFEAEAF2);
        } finally { GlStateManager.popMatrix(); }
    }
}
