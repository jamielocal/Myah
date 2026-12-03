package dev.myah.render.font;

import dev.myah.debug.MyahLog;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureUtil;
import org.lwjgl.opengl.GL11;

/**
 * A size-cached Quicksand renderer. Each instance builds one supersampled glyph atlas on the
 * render thread, rather than creating a low-resolution texture for every character it draws.
 */
public final class QuicksandFontRenderer {
    private static final int SMALL_ATLAS_SIZE = 512;
    private static final int LARGE_ATLAS_SIZE = 1024;
    private static final int SUPERSAMPLE = 4;
    private static final int PADDING = 4;
    private static final float REGULAR_WEIGHT = .55F;
    private static final float MEDIUM_WEIGHT = .68F;
    private static final char[] EXTRA_GLYPHS = {'\u00b7', '\u00d7', '\u2013', '\u2014', '\u2018', '\u2019', '\u201c', '\u201d',
        '\u2022', '\u2026', '\u2039', '\u203a', '\u2190', '\u2191', '\u2192', '\u2193', '\u2713', '\u2699'};

    private Font font;
    private final Font fallback;
    private Font highFont;
    private final Font highFallback;
    private FontMetrics fontMetrics;
    private final FontMetrics fallbackMetrics;
    private FontMetrics highFontMetrics;
    private final FontMetrics highFallbackMetrics;
    private final float size;
    private int atlasSize;
    private final Map<Character, Glyph> glyphs = new HashMap<Character, Glyph>();
    private final Map<Character, Float> advances = new HashMap<Character, Float>();
    private int height;
    private volatile boolean customRenderingDisabled;
    private int atlasTexture = -1;
    /** Multiplier for the supersampled stroke that thickens light faces; zero for faces with real weights. */
    private float strokeScale = 1F;

    QuicksandFontRenderer(float size, int style, File fontFile) {
        this.size = size;
        fallback = new Font("Dialog", style, Math.max(8, Math.round(size)));
        highFallback = fallback.deriveFont(fallback.getStyle(), size * SUPERSAMPLE);
        fallbackMetrics = metrics(fallback);
        highFallbackMetrics = metrics(highFallback);
        height = fallbackMetrics.getHeight();
        atlasSize = SMALL_ATLAS_SIZE;
        customRenderingDisabled = true;
        reload(fontFile);
    }

    /** Called on the client thread after the verified font cache becomes available. */
    void reload(File fontFile) {
        if (fontFile == null || !fontFile.isFile()) return;
        try {
            InputStream input = new FileInputStream(fontFile);
            Font loaded;
            try { loaded = Font.createFont(Font.TRUETYPE_FONT, input).deriveFont(fallback.getStyle(), size); }
            finally { input.close(); }
            reload(loaded);
        } catch (Throwable failure) {
            customRenderingDisabled = true;
        }
    }

    /** Switches to a font that already has the intended weight, optionally adjusting the stroke. */
    void reload(Font loaded, float strokeScale) {
        if (loaded == null) { customRenderingDisabled = true; return; }
        // The face already carries its weight; deriving BOLD here would add synthetic emboldening.
        apply(loaded.deriveFont(Font.PLAIN, size));
        this.strokeScale = Math.max(0F, strokeScale);
    }

    /** Switches to an already-created logical or custom font on the client thread. */
    void reload(Font loaded) {
        if (loaded == null) { customRenderingDisabled = true; return; }
        strokeScale = 1F;
        apply(loaded.deriveFont(fallback.getStyle(), size));
    }

    private void apply(Font derived) {
        try {
            font = derived;
            highFont = font.deriveFont(font.getStyle(), size * SUPERSAMPLE);
            fontMetrics = metrics(font);
            highFontMetrics = metrics(highFont);
            atlasSize = fitsAtlas(SMALL_ATLAS_SIZE) ? SMALL_ATLAS_SIZE : LARGE_ATLAS_SIZE;
            height = fontMetrics.getHeight();
            glyphs.clear(); advances.clear(); atlasTexture = -1;
            customRenderingDisabled = false;
        } catch (Throwable failure) { customRenderingDisabled = true; }
    }

    public void draw(String text, float x, float y, int color) {
        if (text == null || text.isEmpty()) return;
        if (customRenderingDisabled) {
            vanilla(text, x, y, color);
            return;
        }
        try {
            ensureAtlas();
            drawAtlas(text, x, y, color);
        } catch (Throwable failure) {
            customRenderingDisabled = true;
            MyahLog.warn("Quicksand atlas rendering failed; using Minecraft fallback", failure);
            vanilla(text, x, y, color);
        }
    }

    public int width(String text) {
        return width(text, 0, text == null ? 0 : text.length());
    }

    public void drawCentered(String text, float centerX, float centerY, int color) {
        if (text == null || text.isEmpty()) return;
        String plain = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(text);
        draw(text, centerX - width(text) / 2F, centerY - opticalCenterY(plain), color);
    }

    public int width(String text, int start, int end) {
        if (text == null || text.isEmpty()) return 0;
        int safeStart = Math.max(0, Math.min(start, text.length()));
        int safeEnd = Math.max(safeStart, Math.min(end, text.length()));
        if (customRenderingDisabled) {
            return net.minecraft.client.Minecraft.getMinecraft().fontRendererObj
                .getStringWidth(text.substring(safeStart, safeEnd));
        }
        float value = 0F;
        for (int index = safeStart; index < safeEnd; index++) {
            if (text.charAt(index) == '\u00a7' && index + 1 < safeEnd) { index++; continue; }
            value += advance(text.charAt(index));
        }
        return Math.round(value);
    }

    /**
     * Horizontal distance from the drawn origin to the optical centre of a single character,
     * measured from the glyph ink so a letter centres inside a shape rather than inside its
     * advance box. Only meaningful for one character, because the atlas pads every glyph cell.
     */
    public float opticalCenterX(String text) {
        Rectangle2D ink = ink(text);
        return ink == null ? width(text) / 2F : (PADDING + (float) (ink.getX() + ink.getWidth() / 2D)) / SUPERSAMPLE;
    }

    /** Vertical counterpart to {@link #opticalCenterX(String)}, measured from the glyph ink. */
    public float opticalCenterY(String text) {
        Rectangle2D ink = ink(text);
        if (ink == null) return height() / 2F;
        FontMetrics metrics = inkMetrics(text);
        return (PADDING + metrics.getAscent() + (float) (ink.getY() + ink.getHeight() / 2D)) / SUPERSAMPLE;
    }

    private Rectangle2D ink(String text) {
        if (text == null || text.isEmpty() || customRenderingDisabled || highFont == null) return null;
        try {
            FontMetrics metrics = inkMetrics(text);
            Font selected = metrics == highFontMetrics ? highFont : highFallback;
            return selected.createGlyphVector(metrics.getFontRenderContext(), text).getVisualBounds();
        } catch (Throwable failure) {
            return null;
        }
    }

    private FontMetrics inkMetrics(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (!highFont.canDisplay(text.charAt(index))) return highFallbackMetrics;
        }
        return highFontMetrics;
    }

    public int height() {
        return customRenderingDisabled ? net.minecraft.client.Minecraft.getMinecraft().fontRendererObj.FONT_HEIGHT : height;
    }

    private void ensureAtlas() {
        if (atlasTexture != -1) return;
        BufferedImage atlas = new BufferedImage(atlasSize, atlasSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = atlas.createGraphics();
        try {
            configure(graphics);
            int cursorX = PADDING;
            int cursorY = PADDING;
            int rowHeight = 0;
            /*
             * UI copy is overwhelmingly ASCII. Keeping the eager atlas to that bounded set
             * prevents the 18–19px heading renderers from overflowing a 1024px texture and
             * silently falling back to Minecraft's bitmap font. Non-ASCII UI punctuation is
             * added below; unsupported incoming player text falls back to '?'.
             */
            for (int code = 32; code <= 126; code++) {
                char value = (char) code;
                Glyph glyph = paintGlyph(graphics, value, highFont, highFontMetrics, highFallback,
                    highFallbackMetrics, cursorX, cursorY);
                if (cursorX + glyph.pixelWidth + PADDING > atlasSize) {
                    cursorX = PADDING;
                    cursorY += rowHeight + PADDING;
                    rowHeight = 0;
                    glyph = paintGlyph(graphics, value, highFont, highFontMetrics, highFallback,
                        highFallbackMetrics, cursorX, cursorY);
                }
                if (cursorY + glyph.pixelHeight + PADDING > atlasSize) {
                    throw new IllegalStateException("Quicksand glyph atlas is full");
                }
                glyphs.put(value, glyph.at(cursorX, cursorY, atlasSize));
                cursorX += glyph.pixelWidth + PADDING;
                rowHeight = Math.max(rowHeight, glyph.pixelHeight);
            }
            for (char value : EXTRA_GLYPHS) {
                Glyph glyph = paintGlyph(graphics, value, highFont, highFontMetrics, highFallback,
                    highFallbackMetrics, cursorX, cursorY);
                if (cursorX + glyph.pixelWidth + PADDING > atlasSize) {
                    cursorX = PADDING;
                    cursorY += rowHeight + PADDING;
                    rowHeight = 0;
                    glyph = paintGlyph(graphics, value, highFont, highFontMetrics, highFallback,
                        highFallbackMetrics, cursorX, cursorY);
                }
                if (cursorY + glyph.pixelHeight + PADDING > atlasSize) {
                    throw new IllegalStateException("Quicksand glyph atlas is full");
                }
                glyphs.put(value, glyph.at(cursorX, cursorY, atlasSize));
                cursorX += glyph.pixelWidth + PADDING;
                rowHeight = Math.max(rowHeight, glyph.pixelHeight);
            }
        } finally {
            graphics.dispose();
        }
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            int texture = TextureUtil.uploadTextureImageAllocate(GL11.glGenTextures(), atlas, true, false);
            GlStateManager.bindTexture(texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            atlasTexture = texture;
        } finally {
            GlStateManager.bindTexture(previousTexture);
        }
    }

    private Glyph paintGlyph(Graphics2D graphics, char value, Font highFont, FontMetrics highMetrics,
                             Font highFallback, FontMetrics highFallbackMetrics, int x, int y) {
        boolean useFont = highFont.canDisplay(value);
        Font selected = useFont ? highFont : highFallback;
        FontMetrics metrics = useFont ? highMetrics : highFallbackMetrics;
        int advance = metrics.charWidth(value);
        int pixelWidth = Math.max(1, advance + PADDING * 2);
        int pixelHeight = Math.max(1, metrics.getHeight() + PADDING * 2);
        graphics.setFont(selected);
        graphics.setColor(Color.WHITE);
        Shape outline = selected.createGlyphVector(graphics.getFontRenderContext(), String.valueOf(value))
            .getOutline(x + PADDING, y + PADDING + metrics.getAscent());
        graphics.fill(outline);
        // Quicksand's supplied Regular face is intentionally light at Minecraft UI sizes. The
        // supersampled stroke gives it a readable, crisp UI weight without replacing the font.
        if (strokeScale > 0F) {
            graphics.setStroke(new BasicStroke(SUPERSAMPLE * strokeScale * (selected.isBold() ? MEDIUM_WEIGHT : REGULAR_WEIGHT),
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(outline);
        }
        return new Glyph(0F, 0F, 0F, 0F, pixelWidth, pixelHeight, advance / (float) SUPERSAMPLE);
    }

    private void drawAtlas(String text, float x, float y, int color) {
        float cursor = x;
        // Text changes GL's current color directly. Preserve it so Minecraft's
        // cached fill color still matches the actual color after drawing glyphs.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glColor4f(red(color), green(color), blue(color), alpha(color));
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlasTexture);
            GL11.glBegin(GL11.GL_QUADS);
            for (int index = 0; index < text.length(); index++) {
                char value = text.charAt(index);
                if (value == '\u00a7' && index + 1 < text.length()) {
                    char code = Character.toLowerCase(text.charAt(++index));
                    if ("0123456789abcdefr".indexOf(code) >= 0) {
                        int formatted = formattingColor(code, color);
                        GL11.glColor4f(red(formatted), green(formatted), blue(formatted), alpha(formatted));
                    }
                    continue;
                }
                if (Character.isISOControl(value)) continue;
                Glyph glyph = glyphs.get(value);
                if (glyph == null) glyph = glyphs.get('?');
                float glyphWidth = glyph.pixelWidth / (float) SUPERSAMPLE;
                float glyphHeight = glyph.pixelHeight / (float) SUPERSAMPLE;
                GL11.glTexCoord2f(glyph.u0, glyph.v0); GL11.glVertex2f(cursor, y);
                GL11.glTexCoord2f(glyph.u0, glyph.v1); GL11.glVertex2f(cursor, y + glyphHeight);
                GL11.glTexCoord2f(glyph.u1, glyph.v1); GL11.glVertex2f(cursor + glyphWidth, y + glyphHeight);
                GL11.glTexCoord2f(glyph.u1, glyph.v0); GL11.glVertex2f(cursor + glyphWidth, y);
                cursor += glyph.advance;
            }
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void vanilla(String text, float x, float y, int color) {
        net.minecraft.client.Minecraft.getMinecraft().fontRendererObj.drawString(text, Math.round(x), Math.round(y), color, false);
    }

    static int formattingColor(char code, int base) {
        int value = "0123456789abcdef".indexOf(Character.toLowerCase(code));
        if (value < 0) return base;
        int extra = (value >> 3 & 1) * 85;
        int red = (value >> 2 & 1) * 170 + extra;
        int green = (value >> 1 & 1) * 170 + extra;
        int blue = (value & 1) * 170 + extra;
        if (value == 6) red += 85;
        return (base & 0xFF000000) | red << 16 | green << 8 | blue;
    }

    private float advance(char value) {
        char rendered = supports(value) ? value : '?';
        Float cached = advances.get(rendered);
        if (cached != null) return cached;
        FontMetrics metrics = highFont != null && highFont.canDisplay(rendered) ? highFontMetrics : highFallbackMetrics;
        float measured = metrics.charWidth(rendered) / (float) SUPERSAMPLE;
        advances.put(rendered, measured);
        return measured;
    }

    private static boolean supports(char value) {
        if (value >= 32 && value <= 126) return true;
        for (char extra : EXTRA_GLYPHS) if (extra == value) return true;
        return false;
    }

    private boolean fitsAtlas(int dimension) {
        int cursorX = PADDING;
        int cursorY = PADDING;
        int rowHeight = 0;
        int asciiGlyphs = 126 - 32 + 1;
        for (int index = 0; index < asciiGlyphs + EXTRA_GLYPHS.length; index++) {
            char value = index < asciiGlyphs ? (char) (32 + index) : EXTRA_GLYPHS[index - asciiGlyphs];
            FontMetrics metrics = highFont != null && highFont.canDisplay(value) ? highFontMetrics : highFallbackMetrics;
            int pixelWidth = Math.max(1, metrics.charWidth(value) + PADDING * 2);
            int pixelHeight = Math.max(1, metrics.getHeight() + PADDING * 2);
            if (cursorX + pixelWidth + PADDING > dimension) {
                cursorX = PADDING;
                cursorY += rowHeight + PADDING;
                rowHeight = 0;
            }
            if (cursorY + pixelHeight + PADDING > dimension) return false;
            cursorX += pixelWidth + PADDING;
            rowHeight = Math.max(rowHeight, pixelHeight);
        }
        return true;
    }

    private static void configure(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_GASP);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }
    private static float alpha(int color) { return ((color >>> 24) & 255) / 255F; }
    private static float red(int color) { return ((color >>> 16) & 255) / 255F; }
    private static float green(int color) { return ((color >>> 8) & 255) / 255F; }
    private static float blue(int color) { return (color & 255) / 255F; }
    private static FontMetrics metrics(Font font) {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setFont(font);
        FontMetrics result = graphics.getFontMetrics();
        graphics.dispose();
        return result;
    }

    private static final class Glyph {
        private final float u0, v0, u1, v1;
        private final int pixelWidth, pixelHeight;
        private final float advance;

        private Glyph(float u0, float v0, float u1, float v1, int pixelWidth, int pixelHeight, float advance) {
            this.u0 = u0; this.v0 = v0; this.u1 = u1; this.v1 = v1;
            this.pixelWidth = pixelWidth; this.pixelHeight = pixelHeight; this.advance = advance;
        }

        private Glyph at(int x, int y, int atlasSize) {
            return new Glyph(x / (float) atlasSize, y / (float) atlasSize,
                (x + pixelWidth) / (float) atlasSize, (y + pixelHeight) / (float) atlasSize,
                pixelWidth, pixelHeight, advance);
        }
    }
}
