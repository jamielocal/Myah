package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import dev.myah.media.MediaTrack;
import dev.myah.media.MusicService;
import dev.myah.render.RenderPrimitives;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;

/** Small, non-blocking desktop media HUD. It follows the selected overlay theme palette. */
public final class MusicHudRenderer {
    private final MyahConfig config;
    private final dev.myah.media.MusicService music;

    public MusicHudRenderer(MyahConfig config, MusicService music) {
        this.config = config;
        this.music = music;
    }

    public void render() {
        if (!config.musicHud.enabled || MyahConfig.OVERLAY_THEME_MYAU.equals(config.musicHud.theme)) return;
        MediaTrack track = music.getTrack();
        if (!track.isPresent()) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        FontRenderer font = minecraft.fontRendererObj;
        String title = clip(track.title, 34);
        String detail = clip(track.artist.isEmpty() ? track.album : track.artist, 32);
        int width = Math.max(150, Math.max(font.getStringWidth(title), font.getStringWidth(detail)) + 18);
        int height = 34;
        ScaledResolution screen = new ScaledResolution(minecraft);
        float scale = config.musicHud.scale;
        float x = Math.max(4F, Math.min(screen.getScaledWidth() - width * scale - 4F, screen.getScaledWidth() * config.musicHud.x));
        float y = Math.max(4F, Math.min(screen.getScaledHeight() - height * scale - 4F, screen.getScaledHeight() * config.musicHud.y));
        int alpha = Math.max(80, Math.min(240, config.musicHud.opacity));
        int accent = MyahConfig.OVERLAY_THEME_ATMOSPHERE.equals(config.musicHud.theme) ? 0xFF5D5FEF
            : 0xFF5865F2;
        long now = System.currentTimeMillis();
        float progress = track.durationMs <= 0L ? 0F : Math.min(1F, track.positionAt(now) / (float) track.durationMs);
        org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            org.lwjgl.opengl.GL11.glTranslatef(x, y, 0F);
            org.lwjgl.opengl.GL11.glScalef(scale, scale, 1F);
            RenderPrimitives.shadow(0F, 0F, width, height, 6F);
            RenderPrimitives.roundedRect(0F, 0F, width, height, 6F, (alpha << 24) | 0x111318);
            RenderPrimitives.rect(0F, 0F, width, 2F, accent);
            font.drawString(title, 8, 6, 0xFFF0F0F0, false);
            if (!detail.isEmpty()) font.drawString(detail, 8, 17, 0xFFAAAAAA, false);
            String time = MusicService.formatRemaining(track.remainingAt(now));
            font.drawString(time, width - font.getStringWidth(time) - 8, 17, track.playing ? accent : 0xFF888888, false);
            RenderPrimitives.rect(8F, 28F, width - 16F, 2F, 0x55333333);
            if (progress > 0F) RenderPrimitives.rect(8F, 28F, (width - 16F) * progress, 2F, accent);
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    private static String clip(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 1)) + "…";
    }
}
