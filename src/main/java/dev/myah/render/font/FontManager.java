package dev.myah.render.font;

import dev.myah.core.TaskExecutor;
import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.awt.Font;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;

public final class FontManager {
    private static final String FONT_URL = "https://raw.githubusercontent.com/andrew-paglinawan/QuicksandFamily/be4b9d638e1c79fa42d4a0ab0aa7fe29466419c7/fonts/statics/Quicksand-Regular.ttf";
    private static final String FONT_SHA256 = "0fcef958e59a46295d76b70d3333b1d771045a5673294ddb7830cc8cdb220511";
    private static final int FONT_SIZE = 110268;
    private final Map<String, QuicksandFontRenderer> renderers = new HashMap<String, QuicksandFontRenderer>();
    private final File fontFile;
    private final File directory;
    private static final String INTER_REGULAR = "/assets/myah/fonts/Inter-Medium.ttf";
    private static final String INTER_SEMIBOLD = "/assets/myah/fonts/Inter-SemiBold.ttf";
    /** Inter Medium is the body weight; a light supersampled stroke keeps small UI text from looking hairline. */
    private static final float INTER_STROKE = .2F;
    private final MyahConfig config;
    private final TaskExecutor executor;
    private final Map<Integer, Font> bundled = new HashMap<Integer, Font>();
    private boolean downloadRequested;
    private String applied = "";

    public FontManager(File minecraftConfigDirectory, TaskExecutor executor, MyahConfig config) {
        this.config = config;
        this.executor = executor;
        directory = new File(new File(minecraftConfigDirectory, "myah"), "fonts");
        fontFile = new File(directory, "Quicksand-Regular.ttf");
        requestQuicksandIfSelected();
    }

    /** Quicksand is optional now that Inter ships in the jar, so it is only fetched once chosen. */
    private void requestQuicksandIfSelected() {
        if (downloadRequested || !"Quicksand".equals(config.appearance.font) || trustedFont(fontFile)) return;
        downloadRequested = true;
        downloadAsync(executor);
    }

    /** Loads the bundled Inter face; bold requests use the real SemiBold file, not synthetic bold. */
    private Font bundledInter(int style) {
        if (bundled.containsKey(style)) return bundled.get(style);
        Font loaded = null;
        InputStream input = FontManager.class.getResourceAsStream(style == Font.BOLD ? INTER_SEMIBOLD : INTER_REGULAR);
        if (input != null) {
            try {
                try { loaded = Font.createFont(Font.TRUETYPE_FONT, input); }
                finally { input.close(); }
            } catch (Exception failure) {
                MyahLog.warn("Could not load bundled Inter font", failure);
            }
        }
        bundled.put(style, loaded);
        return loaded;
    }

    public QuicksandFontRenderer regular(float size) { return get(size, Font.PLAIN); }
    public QuicksandFontRenderer medium(float size) { return get(size, Font.BOLD); }
    private QuicksandFontRenderer get(float size, int style) {
        refreshSelection();
        String key = size + ":" + style;
        QuicksandFontRenderer renderer = renderers.get(key);
        if (renderer == null) { renderer = new QuicksandFontRenderer(size, style, selectedFile()); renderers.put(key, renderer); apply(renderer, style); }
        return renderer;
    }

    private void refreshSelection() {
        String selected = config.appearance.font + '\u0000' + config.appearance.customFontFile;
        if (selected.equals(applied)) return;
        applied = selected;
        requestQuicksandIfSelected();
        for (Map.Entry<String, QuicksandFontRenderer> entry : renderers.entrySet()) apply(entry.getValue(), entry.getKey().endsWith(":" + Font.BOLD) ? Font.BOLD : Font.PLAIN);
    }

    private File selectedFile() {
        if ("Quicksand".equals(config.appearance.font)) return fontFile;
        if (!"Custom".equals(config.appearance.font) || config.appearance.customFontFile.isEmpty()) return null;
        File selected = new File(directory, config.appearance.customFontFile);
        return selected.getParentFile().equals(directory) ? selected : null;
    }

    private void apply(QuicksandFontRenderer renderer, int style) {
        if ("Minecraft".equals(config.appearance.font)) { renderer.reload((Font) null); return; }
        if ("Inter".equals(config.appearance.font)) {
            Font inter = bundledInter(style);
            if (inter != null) { renderer.reload(inter, INTER_STROKE); return; }
        }
        File selected = selectedFile();
        if (selected != null) { renderer.reload(selected); return; }
        String family = "Sans".equals(config.appearance.font) ? "SansSerif" : "Serif".equals(config.appearance.font) ? "Serif" : "Monospace".equals(config.appearance.font) ? "Monospaced" : "Dialog";
        renderer.reload(new Font(family, style, 12));
    }

    private void downloadAsync(TaskExecutor executor) {
        executor.submit(new Runnable() {
            @Override public void run() {
                try {
                    download();
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override public void run() {
                            applied = "";
                            refreshSelection();
                        }
                    });
                } catch (Exception failure) {
                    MyahLog.warn("Could not download Quicksand; using Minecraft fallback", failure);
                }
            }
        });
    }

    private void download() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(FONT_URL).openConnection();
        dev.myah.api.network.TlsPolicy.configure(connection);
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("User-Agent", "myah/1.0");
            connection.setRequestProperty("Accept", "font/ttf,application/octet-stream");
            if (connection.getResponseCode() != 200) throw new IOException("Font download rejected (HTTP " + connection.getResponseCode() + ')');
            byte[] bytes = read(connection.getInputStream());
            if (!expectedFont(bytes)) throw new IOException("Font download failed verification");
            Path directory = fontFile.toPath().getParent();
            Files.createDirectories(directory);
            Path temporary = Files.createTempFile(directory, "quicksand-", ".tmp");
            try {
                Files.write(temporary, bytes);
                try {
                    Files.move(temporary, fontFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, fontFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static byte[] read(InputStream input) throws IOException {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream(FONT_SIZE);
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) >= 0;) {
                if (output.size() + count > FONT_SIZE) throw new IOException("Font download is too large");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    private static boolean trustedFont(File file) {
        try { return file.isFile() && expectedFont(Files.readAllBytes(file.toPath())); }
        catch (IOException ignored) { return false; }
    }

    static boolean expectedFont(byte[] value) {
        return value != null && value.length == FONT_SIZE && FONT_SHA256.equals(sha256(value));
    }

    static String sha256(byte[] value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value);
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte part : digest) result.append(String.format("%02x", part & 0xFF));
            return result.toString();
        } catch (Exception exception) { throw new IllegalStateException("SHA-256 is unavailable", exception); }
    }
}
