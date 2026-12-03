package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/** Minimal, movable text or logo watermark. */
public final class WatermarkRenderer {
    private static final ResourceLocation SIGMA_LOGO = new ResourceLocation("myah", "textures/gui/sigma-logo.png");
    private static final int SIGMA_WIDTH = 162;
    private static final int SIGMA_HEIGHT = 90;
    private final MyahConfig config;

    public WatermarkRenderer(MyahConfig config) {
        this.config = config;
    }

    public void render() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.watermark.enabled || minecraft.theWorld == null || minecraft.thePlayer == null || minecraft.gameSettings.hideGUI) return;
        ScaledResolution screen = new ScaledResolution(minecraft);
        HudBounds bounds = previewBounds(screen.getScaledWidth(), screen.getScaledHeight());
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(bounds.x, bounds.y, 0F);
            GlStateManager.scale(config.watermark.scale, config.watermark.scale, 1F);
            drawStyle(0, 0);
        } finally { GlStateManager.popMatrix(); }
    }

    public HudBounds previewBounds(int width, int height) {
        float scale = config.watermark.scale;
        float contentWidth = isSigma() ? SIGMA_WIDTH : minecraftTextWidth() + 2F;
        float contentHeight = isSigma() ? SIGMA_HEIGHT : 11F;
        return HudBounds.place(config.watermark.x - contentWidth * scale / (2F * width), config.watermark.y,
            contentWidth * scale, contentHeight * scale, width, height);
    }

    public void renderPreview(float x, float y) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x, y, 0F);
            GlStateManager.scale(config.watermark.scale, config.watermark.scale, 1F);
            drawStyle(0, 0);
        } finally { GlStateManager.popMatrix(); }
    }

    private void drawStyle(int x, int y) {
        if (isSigma()) {
            Minecraft.getMinecraft().getTextureManager().bindTexture(SIGMA_LOGO);
            Gui.drawModalRectWithCustomSizedTexture(x, y, 0F, 0F, SIGMA_WIDTH, SIGMA_HEIGHT, SIGMA_WIDTH, SIGMA_HEIGHT);
        } else {
            Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow("Myah.", x, y, 0xFFFFFFFF);
        }
    }

    private float minecraftTextWidth() {
        return Minecraft.getMinecraft().fontRendererObj.getStringWidth("Myah.");
    }

    private boolean isSigma() { return "Sigma".equalsIgnoreCase(config.watermark.style); }
}
