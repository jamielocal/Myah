package dev.myah.media;

import java.awt.image.BufferedImage;

/** Immutable media-session snapshot produced away from Minecraft's threads. */
public final class MediaTrack {
    public static final MediaTrack EMPTY = new MediaTrack("", "", "", 0L, 0L, false, null);
    public final String title;
    public final String artist;
    public final String album;
    public final long durationMs;
    public final long positionMs;
    public final boolean playing;
    public final BufferedImage artwork;
    private final long capturedAt;

    public MediaTrack(String title, String artist, String album, long durationMs, long positionMs,
                      boolean playing, BufferedImage artwork) {
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
        this.album = album == null ? "" : album;
        this.durationMs = Math.max(0L, durationMs);
        this.positionMs = Math.max(0L, positionMs);
        this.playing = playing;
        this.artwork = artwork;
        this.capturedAt = System.currentTimeMillis();
    }

    public boolean isPresent() {
        return !title.isEmpty() || !artist.isEmpty();
    }

    public long positionAt(long now) {
        if (!playing) return Math.min(durationMs, positionMs);
        return Math.min(durationMs, positionMs + Math.max(0L, now - capturedAt));
    }

    public long remainingAt(long now) {
        return Math.max(0L, durationMs - positionAt(now));
    }
}
