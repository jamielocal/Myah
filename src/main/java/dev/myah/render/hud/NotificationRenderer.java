package dev.myah.render.hud;

import dev.myah.chat.PlayerNames;
import dev.myah.notification.Notification;
import dev.myah.notification.NotificationManager;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/** Rounded toast cards with an accent edge that ease in from the right and retract when finished. */
public final class NotificationRenderer {
    private final NotificationManager manager;
    private final FontManager fonts;

    public NotificationRenderer(NotificationManager manager, FontManager fonts) { this.manager = manager; this.fonts = fonts; }

    public void render() {
        ScaledResolution screen = new ScaledResolution(Minecraft.getMinecraft());
        QuicksandFontRenderer titleFont = fonts.medium(9F), bodyFont = fonts.regular(8F);
        long now = System.currentTimeMillis();
        float offset = 0F;
        List<Notification> notifications = manager.snapshot();
        for (int index = notifications.size() - 1; index >= 0; index--) {
            Notification notification = notifications.get(index);
            float progress = notification.alpha(now);
            if (progress <= 0F) continue;
            String title = PlayerNames.colorize(notification.getTitle());
            String message = PlayerNames.colorize(notification.getMessage());
            boolean single = notification.isToggle() || message.isEmpty();
            float width = Math.min(Math.max(80F, screen.getScaledWidth() - 16F),
                Math.max(170F, Math.min(260F, Math.max(titleFont.width(title), bodyFont.width(message)) + 24F)));
            float height = single ? 28F : 42F;
            float x = screen.getScaledWidth() + 8F - (width + 16F) * progress;
            float y = screen.getScaledHeight() - height - 8F - offset;
            drawBox(titleFont, bodyFont, x, y, width, title, message, single, progress);
            offset += (height + 5F) * progress;
        }
    }

    static void drawBox(QuicksandFontRenderer titleFont, QuicksandFontRenderer bodyFont,
                        float x, float y, float width, String title, String message, boolean single, float alpha) {
        float height = single ? 28F : 42F;
        RenderPrimitives.roundedRect(x, y, width, height, 8F, opacity(0xFF2A2E38, alpha));
        RenderPrimitives.roundedRect(x + .5F, y + .5F, width - 1F, height - 1F, 7.5F, opacity(0xF40C0D12, alpha));
        RenderPrimitives.roundedRect(x + 5F, y + 7F, 2.5F, height - 14F, 1.25F, opacity(0xFFF28BAE, alpha));
        float textX = x + 15F;
        String fittedTitle = fit(title, titleFont, width - 26F);
        float titleCenter = y + (single ? height / 2F : 14F);
        titleFont.draw(fittedTitle, textX, titleCenter - titleFont.opticalCenterY("Ag"), opacity(0xFFECEDF2, alpha));
        if (!single) bodyFont.draw(fit(message, bodyFont, width - 26F), textX,
            y + 28F - bodyFont.opticalCenterY("Ag"), opacity(0xFFA3A8B5, alpha));
    }

    private static String fit(String text, QuicksandFontRenderer font, float width) {
        if (text == null) return "";
        if (font.width(text) <= width) return text;
        int end = text.length();
        while (end > 0 && font.width(text, 0, end) + font.width("…") > width) end--;
        if (end > 0 && text.charAt(end - 1) == '\u00a7') end--;
        return text.substring(0, end).trim() + "…";
    }

    private static int opacity(int color, float alpha) {
        return color & 0x00FFFFFF | Math.round((color >>> 24) * Math.max(0F, Math.min(1F, alpha))) << 24;
    }
}
