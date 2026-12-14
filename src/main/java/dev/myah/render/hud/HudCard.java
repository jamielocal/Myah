package dev.myah.render.hud;

import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.QuicksandFontRenderer;

/** Shared rounded HUD card: a titled header and evenly spaced label/value rows (158×104). */
final class HudCard {
    static final float WIDTH = 158F;
    static final float HEIGHT = 104F;
    static final int ACCENT = 0xFFF28BAE;
    private static final float HEADER = 24F;

    private HudCard() { }

    static void draw(QuicksandFontRenderer font, QuicksandFontRenderer titleFont, float x, float y, String title,
                     String[] labels, String[] values, int[] labelColors, int opacity) {
        draw(font, titleFont, x, y, title, labels, values, labelColors, opacity, HEIGHT);
    }

    static void draw(QuicksandFontRenderer font, QuicksandFontRenderer titleFont, float x, float y, String title,
                     String[] labels, String[] values, int[] labelColors, int opacity, float height) {
        int surface = Math.max(0, Math.min(255, opacity)) << 24 | 0x0C0D12;
        RenderPrimitives.roundedRect(x, y, WIDTH, height, 9F, RenderPrimitives.withAlpha(0xFF2A2E38, Math.min(255, opacity + 20)));
        RenderPrimitives.roundedRect(x + .5F, y + .5F, WIDTH - 1F, height - 1F, 8.5F, surface);
        float headerCenter = y + HEADER / 2F + 1F;
        RenderPrimitives.roundedRect(x + 9F, headerCenter - 3F, 6F, 6F, 3F, ACCENT);
        titleFont.draw(title, x + 20F, headerCenter - titleFont.opticalCenterY("A"), 0xFFECEDF2);
        String brand = "myah";
        font.draw(brand, x + WIDTH - 9F - font.width(brand), headerCenter - font.opticalCenterY("m"), 0xFF6B7080);
        RenderPrimitives.rect(x + 9F, y + HEADER, WIDTH - 18F, 1F, 0x14FFFFFF);
        float rowHeight = (height - HEADER - 6F) / Math.max(1, labels.length);
        for (int index = 0; index < labels.length; index++) {
            float center = y + HEADER + 3F + rowHeight * index + rowHeight / 2F;
            int labelColor = labelColors == null ? 0xFFA3A8B5 : labelColors[index];
            font.draw(labels[index], x + 10F, center - font.opticalCenterY("Ag"), labelColor);
            String value = values[index];
            titleFont.draw(value, x + WIDTH - 10F - titleFont.width(value), center - titleFont.opticalCenterY("0"), 0xFFFFFFFF);
        }
    }
}
