package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import dev.myah.render.font.FontManager;
import net.minecraft.client.Minecraft;

/** Minimal height-limit reminder for modes that cap building at Y 256. */
public final class HeightLimitRenderer {
    private final MyahConfig config;
    private final FontManager fonts;

    public HeightLimitRenderer(MyahConfig config, FontManager fonts) {
        this.config = config;
        this.fonts = fonts;
    }

    public void render() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.utilities.heightLimit || minecraft.thePlayer == null || minecraft.theWorld == null) return;
        int remaining = remainingBlocks(minecraft.thePlayer.posY);
        int color = remaining <= 10 ? 0xFFFF6B6B : remaining <= 30 ? 0xFFFFD166 : 0xFFE8EEF8;
        fonts.medium(11F).draw("Height: " + remaining + " blocks to limit", 6F, 6F, color);
    }

    static int remainingBlocks(double y) {
        return Math.max(0, (int) Math.ceil(256D - y));
    }
}
