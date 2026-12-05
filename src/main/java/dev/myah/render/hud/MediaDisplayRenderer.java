package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import dev.myah.media.MediaTrack;
import dev.myah.media.MusicService;
import dev.myah.render.Animation;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * Desktop "now playing" HUD with two looks: Atmosphere (flat panel under an accent bar, matching the
 * Atmosphere overlay) and Smooth (rounded card, artwork, pill progress, and eased transitions).
 * Track data comes from {@link MusicService}, which polls the OS off-thread; this class only draws.
 */
public final class MediaDisplayRenderer {
    static final float ATMOSPHERE_WIDTH = 178F, ATMOSPHERE_HEIGHT = 48F;
    static final float SMOOTH_WIDTH = 192F, SMOOTH_HEIGHT = 60F;
    private static final int ATMOSPHERE_ACCENT = 0xFF5D5FEF;
    private static final int SMOOTH_ACCENT = 0xFF5865F2;
    private static final MediaTrack SAMPLE = new MediaTrack("Nothing playing", "Start music to see it here", "",
        215000L, 83000L, true, null);

    private final MyahConfig config;
    private final MusicService music;
    private final FontManager fonts;
    private final Animation visibility = new Animation(0F);
    private final Animation smoothProgress = new Animation(0F);
    private MediaTrack lastTrack = MediaTrack.EMPTY;
    private String trackKey = "";
    private long trackChangedAt;
    private long lastFrame;
    private String artworkKey = "";
    private ResourceLocation artworkLocation;

    public MediaDisplayRenderer(MyahConfig config, MusicService music, FontManager fonts) {
        this.config = config;
        this.music = music;
        this.fonts = fonts;
    }

    public static HudBounds bounds(MyahConfig config, int screenWidth, int screenHeight) {
        boolean smooth = smooth(config);
        float scale = config.musicHud.scale;
        return HudBounds.place(config.musicHud.x, config.musicHud.y,
            (smooth ? SMOOTH_WIDTH : ATMOSPHERE_WIDTH) * scale, (smooth ? SMOOTH_HEIGHT : ATMOSPHERE_HEIGHT) * scale,
            screenWidth, screenHeight);
    }

    public void render() {
        Minecraft minecraft = Minecraft.getMinecraft();
        long now = System.currentTimeMillis();
        long frame = lastFrame == 0L ? 16L : now - lastFrame;
        lastFrame = now;
        if (!config.musicHud.enabled || minecraft.theWorld == null || minecraft.gameSettings.hideGUI) {
            visibility.approach(0F, 1F);
            return;
        }
        MediaTrack track = music.getTrack();
        boolean show = track.isPresent() && (track.playing || config.musicHud.showWhenPaused);
        if (track.isPresent()) lastTrack = track;
        float shown = visibility.approach(show ? 1F : 0F, MediaDisplayLayout.smoothing(frame, 110F));
        if (shown < .02F || !lastTrack.isPresent()) return;
        ScaledResolution screen = new ScaledResolution(minecraft);
        HudBounds bounds = bounds(config, screen.getScaledWidth(), screen.getScaledHeight());
        draw(bounds.x, bounds.y, lastTrack, shown, now, frame);
    }

    /** HUD editor preview: the live track when one is playing, otherwise a placeholder card. */
    public void renderPreview(float x, float y) {
        MediaTrack track = music.getTrack();
        long now = System.currentTimeMillis();
        long frame = lastFrame == 0L ? 16L : now - lastFrame;
        lastFrame = now;
        draw(x, y, track.isPresent() ? track : SAMPLE, 1F, now, frame);
    }

    /** Frees the uploaded artwork texture; call when a preview-only instance is discarded. */
    public void release() {
        if (artworkLocation != null) Minecraft.getMinecraft().getTextureManager().deleteTexture(artworkLocation);
        artworkLocation = null;
        artworkKey = "";
    }

    private void draw(float x, float y, MediaTrack track, float shown, long now, long frame) {
        String key = track.title + "\u0000" + track.artist + "\u0000" + track.album;
        if (!key.equals(trackKey)) { trackKey = key; trackChangedAt = now; }
        float scale = config.musicHud.scale;
        boolean smooth = smooth(config);
        GL11.glPushMatrix();
        try {
            // Smooth slides up slightly while fading in; Atmosphere only fades, like its overlay.
            float slide = smooth ? (1F - shown) * 6F : 0F;
            GL11.glTranslatef(x, y + slide, 0F);
            GL11.glScalef(scale, scale, 1F);
            Frame f = new Frame(x, y + slide, scale, shown, now, now - trackChangedAt, frame);
            if (smooth) drawSmooth(f, track);
            else drawAtmosphere(f, track);
        } finally {
            GL11.glPopMatrix();
            RenderPrimitives.restoreHudState();
        }
    }

    private void drawAtmosphere(Frame f, MediaTrack track) {
        float w = ATMOSPHERE_WIDTH, h = ATMOSPHERE_HEIGHT;
        int surface = (Math.max(80, Math.min(240, config.musicHud.opacity)) << 24) | 0x0D0D15;
        if (f.shown > .6F) RenderPrimitives.shadow(0F, 0F, w, h, 0F);
        RenderPrimitives.rect(0F, 0F, w, 2F, f.fade(ATMOSPHERE_ACCENT));
        RenderPrimitives.rect(0F, 2F, w, h - 2F, f.fade(surface));

        float art = 32F, artX = 6F, artY = 9F;
        float textX = 7F;
        if (config.musicHud.artwork) {
            drawArtwork(f, track, artX, artY, art, 0F, 0xFF1A1B26, ATMOSPHERE_ACCENT);
            textX = artX + art + 7F;
        }
        float right = w - 7F;
        float textAlpha = f.textAlpha();

        // Title row with a small live equalizer on the right.
        float eqWidth = 10F;
        drawEqualizer(f, right - eqWidth, 9F, 8F, track.playing ? ATMOSPHERE_ACCENT : 0xFF5A5C6E, 2F, 2F, track.playing);
        QuicksandFontRenderer title = fonts.medium(9F);
        marquee(f, title, track.title, textX, 8F, right - eqWidth - 5F - textX, 0xFFF2F2F7, textAlpha);

        // Artist row shares space with elapsed/total time.
        QuicksandFontRenderer small = fonts.regular(8F);
        String time = track.durationMs > 0L
            ? MediaDisplayLayout.clock(track.positionAt(f.now)) + " / " + MediaDisplayLayout.clock(track.durationMs)
            : track.playing ? "LIVE" : "PAUSED";
        float timeWidth = small.width(time);
        text(f, small, time, right - timeWidth, 21F, track.playing ? 0xFFB9BBD0 : 0xFF6E7085, 1F);
        marquee(f, small, subtitle(track), textX, 21F, right - timeWidth - 6F - textX, 0xFF9EA0B4, textAlpha);

        // Flat progress bar aligned with the artwork's bottom edge.
        float barY = artY + art - 3F, barWidth = right - textX;
        float progress = MediaDisplayLayout.progress(track.positionAt(f.now), track.durationMs);
        RenderPrimitives.rect(textX, barY, barWidth, 2F, f.fade(0x2EFFFFFF));
        if (progress > 0F) RenderPrimitives.rect(textX, barY, barWidth * progress, 2F, f.fade(ATMOSPHERE_ACCENT));
    }

    private void drawSmooth(Frame f, MediaTrack track) {
        float w = SMOOTH_WIDTH, h = SMOOTH_HEIGHT, radius = 10F;
        int alpha = Math.max(80, Math.min(240, config.musicHud.opacity));
        RenderPrimitives.shadow(-2F, -2F, w + 4F, h + 4F, radius);
        RenderPrimitives.roundedRect(0F, 0F, w, h, radius, f.fade((Math.min(255, alpha + 25) << 24) | 0x2A2A30));
        RenderPrimitives.roundedRect(.5F, .5F, w - 1F, h - 1F, radius - .5F, f.fade((alpha << 24) | 0x0E0E11));

        float art = 44F, artX = 8F, artY = 8F;
        float textX = 12F;
        if (config.musicHud.artwork) {
            drawArtwork(f, track, artX, artY, art, 7F, 0xFF1C1D2B, SMOOTH_ACCENT);
            textX = artX + art + 10F;
        }
        float right = w - 11F;
        float textAlpha = f.textAlpha();

        // State glyph: bouncing bars while playing, a pause mark while paused.
        if (track.playing) drawEqualizer(f, right - 10F, 11F, 9F, SMOOTH_ACCENT, 2F, 2F, true);
        else {
            RenderPrimitives.roundedRect(right - 8F, 11F, 2.5F, 9F, 1.2F, f.fade(0xFF8A8D9E));
            RenderPrimitives.roundedRect(right - 3F, 11F, 2.5F, 9F, 1.2F, f.fade(0xFF8A8D9E));
        }
        QuicksandFontRenderer title = fonts.medium(10F);
        marquee(f, title, track.title, textX, 10F, right - 15F - textX, 0xFFF4F4F8, textAlpha);
        QuicksandFontRenderer artist = fonts.regular(9F);
        marquee(f, artist, subtitle(track), textX, 23F, right - textX, 0xFFA3A8B5, textAlpha);

        // Pill progress that glides to seeks/track changes instead of snapping.
        float barY = 39F, barWidth = right - textX;
        float target = MediaDisplayLayout.progress(track.positionAt(f.now), track.durationMs);
        float progress = smoothProgress.approach(target, MediaDisplayLayout.smoothing(f.frameMs, 140F));
        RenderPrimitives.roundedRect(textX, barY, barWidth, 3F, 1.5F, f.fade(0x24FFFFFF));
        if (progress > .002F) {
            float fill = Math.max(3F, barWidth * progress);
            RenderPrimitives.roundedRect(textX, barY, fill, 3F, 1.5F, f.fade(SMOOTH_ACCENT));
            if (track.playing) RenderPrimitives.glow(textX + fill - 3F, barY - 1.5F, 6F, 6F, 3F, f.fade(SMOOTH_ACCENT));
            RenderPrimitives.roundedRect(textX + fill - 3F, barY - 1.5F, 6F, 6F, 3F, f.fade(0xFFFFFFFF));
        }
        QuicksandFontRenderer small = fonts.regular(7F);
        if (track.durationMs > 0L) {
            String elapsed = MediaDisplayLayout.clock(track.positionAt(f.now));
            String remaining = "-" + MediaDisplayLayout.clock(track.remainingAt(f.now));
            text(f, small, elapsed, textX, 46F, 0xFF7C8090, 1F);
            text(f, small, remaining, right - small.width(remaining), 46F, 0xFF7C8090, 1F);
        } else {
            text(f, small, track.playing ? "LIVE" : "PAUSED", textX, 46F, 0xFF7C8090, 1F);
        }
    }

    private void drawArtwork(Frame f, MediaTrack track, float x, float y, float size, float radius,
                             int placeholder, int accent) {
        ResourceLocation texture = artwork(track);
        if (texture != null) {
            RenderPrimitives.roundedImage(texture, x, y, size, size, radius, f.shown);
            return;
        }
        if (radius > 0F) RenderPrimitives.roundedRect(x, y, size, size, radius, f.fade(placeholder));
        else RenderPrimitives.rect(x, y, size, size, f.fade(placeholder));
        float bar = size / 9F;
        drawEqualizer(f, x + (size - bar * 5F) / 2F, y + size * .3F, size * .4F,
            RenderPrimitives.withAlpha(accent, 200), bar, bar, track.playing);
    }

    /** Three bottom-aligned bars; {@code top}/{@code height} describe the box they bounce in. */
    private static void drawEqualizer(Frame f, float x, float top, float height, int color, float barWidth, float gap,
                                      boolean playing) {
        for (int bar = 0; bar < 3; bar++) {
            float level = MediaDisplayLayout.equalizer(bar, f.now, playing);
            float barHeight = Math.max(1F, height * level);
            RenderPrimitives.rect(x + bar * (barWidth + gap), top + height - barHeight, barWidth, barHeight, f.fade(color));
        }
    }

    /** Draws text, scrolling it inside a clipped box when it is wider than the space available. */
    private void marquee(Frame f, QuicksandFontRenderer font, String value, float x, float y, float boxWidth,
                         int color, float alpha) {
        if (value == null || value.isEmpty() || boxWidth <= 4F) return;
        float width = font.width(value);
        if (width <= boxWidth) { text(f, font, value, x, y, color, alpha); return; }
        float offset = MediaDisplayLayout.marqueeOffset(width, boxWidth, f.sinceTrackMs);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        try {
            RenderPrimitives.scissor(f.originX + x * f.scale, f.originY + (y - 2F) * f.scale,
                boxWidth * f.scale, (font.height() + 4F) * f.scale);
            text(f, font, value, x - offset, y, color, alpha);
        } finally {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    private static void text(Frame f, QuicksandFontRenderer font, String value, float x, float y, int color, float alpha) {
        int faded = MediaDisplayLayout.fade(color, f.shown * alpha);
        // Near-zero alpha would be treated as opaque by Minecraft's font fallback, so skip it.
        if ((faded >>> 24) < 10) return;
        font.draw(value, x, y, faded);
    }

    /** Uploads artwork once per track on the render thread; returns null until artwork is available. */
    private ResourceLocation artwork(MediaTrack track) {
        if (track.artwork == null) return trackKey.equals(artworkKey) ? artworkLocation : null;
        if (artworkLocation != null && trackKey.equals(artworkKey)) return artworkLocation;
        try {
            release();
            artworkLocation = Minecraft.getMinecraft().getTextureManager()
                .getDynamicTextureLocation("myah_media", new DynamicTexture(track.artwork));
            artworkKey = trackKey;
        } catch (RuntimeException failure) {
            artworkLocation = null;
            artworkKey = trackKey;
        }
        return artworkLocation;
    }

    private static String subtitle(MediaTrack track) {
        if (track.artist.isEmpty()) return track.album;
        return track.album.isEmpty() || track.album.equals(track.title) ? track.artist : track.artist + " • " + track.album;
    }

    private static boolean smooth(MyahConfig config) {
        return MyahConfig.OVERLAY_THEME_SMOOTH.equals(config.musicHud.theme);
    }

    /** Per-draw constants: screen origin/scale for clipping plus the fade and timing state. */
    private static final class Frame {
        final float originX, originY, scale, shown;
        final long now, sinceTrackMs, frameMs;

        Frame(float originX, float originY, float scale, float shown, long now, long sinceTrackMs, long frameMs) {
            this.originX = originX; this.originY = originY; this.scale = scale; this.shown = shown;
            this.now = now; this.sinceTrackMs = sinceTrackMs; this.frameMs = frameMs;
        }

        int fade(int color) { return MediaDisplayLayout.fade(color, shown); }

        /** New track text fades in over a quarter second. */
        float textAlpha() { return Math.min(1F, Math.max(0F, sinceTrackMs / 250F)); }
    }
}
