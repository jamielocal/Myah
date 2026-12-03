package dev.myah.media;

import dev.myah.config.MyahConfig;
import dev.myah.core.TaskExecutor;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

/**
 * Best-effort bridge to operating-system media sessions. It polls only while the opt-in HUD is enabled
 * and does all process, image, and parsing work on the shared background executor.
 */
public final class MusicService {
    private static final long POLL_INTERVAL_MS = 2500L;
    private static final long COMMAND_TIMEOUT_MS = 3000L;
    private static final int MAX_ARTWORK_BYTES = 192 * 1024;
    private static final int ARTWORK_SIZE = 64;
    private static final String WINDOWS_SCRIPT =
        "$ErrorActionPreference='Stop';Add-Type -AssemblyName System.Runtime.WindowsRuntime;"
        + "function Await($op,[Type]$type){$m=[System.WindowsRuntimeSystemExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsTask' -and $_.IsGenericMethodDefinition -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -like 'IAsyncOperation*'}|Select-Object -First 1;return $m.MakeGenericMethod($type).Invoke($null,@($op)).GetAwaiter().GetResult()};"
        + "function Enc($value){[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes([string]$value))};"
        + "$manager=Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]);"
        + "$session=$manager.GetCurrentSession();if($null -eq $session){exit};"
        + "$media=Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]);"
        + "$timeline=$session.GetTimelineProperties();$playback=$session.GetPlaybackInfo();$art='';"
        + "if($null -ne $media.Thumbnail){$stream=Await ($media.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime]);if($stream.Size -gt 0 -and $stream.Size -le " + MAX_ARTWORK_BYTES + "){$reader=New-Object Windows.Storage.Streams.DataReader($stream);Await ($reader.LoadAsync($stream.Size)) ([uint32])|Out-Null;$bytes=New-Object byte[] ([int]$stream.Size);$reader.ReadBytes($bytes);$art=[Convert]::ToBase64String($bytes)}};"
        + "[Console]::Out.WriteLine((Enc $media.Title)+'|'+(Enc $media.Artist)+'|'+(Enc $media.AlbumTitle)+'|'+[int64]$timeline.EndTime.TotalMilliseconds+'|'+[int64]$timeline.Position.TotalMilliseconds+'|'+$art+'|'+(Enc $playback.PlaybackStatus.ToString()))";

    private final MyahConfig config;
    private final TaskExecutor executor;
    private volatile MediaTrack track = MediaTrack.EMPTY;
    private volatile boolean pollInFlight;
    private long nextPollAt;

    public MusicService(MyahConfig config, TaskExecutor executor) {
        this.config = config;
        this.executor = executor;
    }

    public MediaTrack getTrack() {
        return track;
    }

    /** Called from the client tick; it schedules and never performs a system call itself. */
    public void tick() {
        if (!config.musicHud.enabled) {
            track = MediaTrack.EMPTY;
            return;
        }
        long now = System.currentTimeMillis();
        if (pollInFlight || now < nextPollAt) return;
        pollInFlight = true;
        nextPollAt = now + POLL_INTERVAL_MS;
        executor.submit(new Runnable() {
            @Override public void run() {
                try {
                    track = readCurrentTrack();
                } catch (Exception ignored) {
                    track = MediaTrack.EMPTY;
                } finally {
                    pollInFlight = false;
                }
            }
        });
    }

    private static MediaTrack readCurrentTrack() throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) return parseWindows(execute("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", WINDOWS_SCRIPT));
        if (os.contains("linux")) return parseLinux(execute("playerctl", "metadata", "--format",
            "{{title}}\t{{artist}}\t{{album}}\t{{mpris:length}}\t{{position}}\t{{mpris:artUrl}}\t{{status}}"));
        return MediaTrack.EMPTY;
    }

    static MediaTrack parseLinux(String output) {
        String[] fields = firstLine(output).split("\\t", -1);
        if (fields.length < 7 || fields[0].trim().isEmpty()) return MediaTrack.EMPTY;
        long duration = microseconds(fields[3]);
        long position = seconds(fields[4]);
        return new MediaTrack(fields[0].trim(), fields[1].trim(), fields[2].trim(), duration, position,
            "Playing".equalsIgnoreCase(fields[6].trim()), fileArtwork(fields[5].trim()));
    }

    static MediaTrack parseWindows(String output) {
        String[] fields = firstLine(output).split("\\|", -1);
        if (fields.length < 7) return MediaTrack.EMPTY;
        String title = decoded(fields[0]);
        if (title.isEmpty()) return MediaTrack.EMPTY;
        return new MediaTrack(title, decoded(fields[1]), decoded(fields[2]), milliseconds(fields[3]),
            milliseconds(fields[4]), "Playing".equalsIgnoreCase(decoded(fields[6])), decodedArtwork(fields[5]));
    }

    public static String formatRemaining(long milliseconds) {
        long seconds = Math.max(0L, milliseconds / 1000L);
        return String.format(Locale.ROOT, "-%d:%02d", seconds / 60L, seconds % 60L);
    }

    private static String execute(String... command) throws Exception {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader = new Thread(new Runnable() {
            @Override public void run() {
                try (InputStream input = process.getInputStream()) {
                    byte[] buffer = new byte[4096];
                    for (int read; (read = input.read(buffer)) != -1;) output.write(buffer, 0, read);
                } catch (Exception ignored) { }
            }
        }, "myah-media-output");
        reader.setDaemon(true);
        reader.start();
        if (!process.waitFor(COMMAND_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            process.destroy();
            if (!process.waitFor(250L, TimeUnit.MILLISECONDS)) process.destroyForcibly();
        }
        reader.join(500L);
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String firstLine(String value) {
        int lineEnd = value == null ? -1 : value.indexOf('\n');
        return (lineEnd < 0 ? value : value.substring(0, lineEnd)).replace("\r", "");
    }

    private static long microseconds(String value) {
        try { return Math.max(0L, Long.parseLong(value.trim()) / 1000L); }
        catch (Exception ignored) { return 0L; }
    }

    private static long seconds(String value) {
        try { return Math.max(0L, (long) (Double.parseDouble(value.trim()) * 1000D)); }
        catch (Exception ignored) { return 0L; }
    }

    private static long milliseconds(String value) {
        try { return Math.max(0L, Long.parseLong(value.trim())); }
        catch (Exception ignored) { return 0L; }
    }

    private static String decoded(String value) {
        try { return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8); }
        catch (Exception ignored) { return ""; }
    }

    private static BufferedImage decodedArtwork(String value) {
        if (value == null || value.length() > MAX_ARTWORK_BYTES * 2) return null;
        try { return resized(ImageIO.read(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(value)))); }
        catch (Exception ignored) { return null; }
    }

    private static BufferedImage fileArtwork(String value) {
        if (value == null || !value.startsWith("file:")) return null;
        try { return resized(ImageIO.read(new File(new URI(value)))); }
        catch (Exception ignored) { return null; }
    }

    private static BufferedImage resized(BufferedImage source) {
        if (source == null) return null;
        BufferedImage image = new BufferedImage(ARTWORK_SIZE, ARTWORK_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, ARTWORK_SIZE, ARTWORK_SIZE, null);
        } finally {
            graphics.dispose();
        }
        return image;
    }
}
