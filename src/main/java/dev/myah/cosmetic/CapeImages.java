package dev.myah.cosmetic;

import dev.myah.config.MyahConfig;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Locale;
import java.net.URI;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Pure source validation and PNG conversion, also used by the offline checks. */
public final class CapeImages {
    public static final int MAX_BYTES = 1024 * 1024;

    private CapeImages() { }

    public static String source(MyahConfig.Cosmetics settings, String username) {
        switch (settings.capeSource) {
            case "Account":
            case "None":
                return "";
            case "Minecraft":
                if (CapeCatalog.find(settings.minecraftCape) == null) {
                    throw new IllegalArgumentException("Choose a Minecraft cape.");
                }
                return "resource:" + settings.minecraftCape + ".png";
            case "Remote Cloak":
                return remoteUrl(settings.remoteCloakUrl);
            case "OptiFine":
                if (!CapeCatalog.OPTIFINE_STYLES.contains(settings.optifineStyle)) {
                    throw new IllegalArgumentException("Choose an OptiFine design.");
                }
                if ("Username".equals(settings.optifineStyle)) {
                    String name = settings.optifineUsername.trim();
                    if (name.isEmpty()) { name = username; }
                    if (name == null || !name.matches("[A-Za-z0-9_]{1,16}")) {
                        throw new IllegalArgumentException("Enter a Minecraft username.");
                    }
                    return "https://s.optifine.net/capes/" + name + ".png";
                }
                if ("Custom".equals(settings.optifineStyle)) {
                    return "https://optifine.net/showCape?colTop=" + color(settings.colorTop)
                        + "&colBottom=" + color(settings.colorBottom) + "&colText=" + color(settings.colorText)
                        + "&colShadow=" + color(settings.colorShadow);
                }
                return "resource:optifine-" + settings.optifineStyle.toLowerCase(Locale.ROOT) + ".png";
            case "Banner":
                String code = bannerCode(settings.banner);
                int alignment = CapeCatalog.ALIGNMENTS.indexOf(settings.bannerAlignment);
                if (alignment < 0) { throw new IllegalArgumentException("Choose a banner alignment."); }
                return "https://optifine.net/showBanner?format=" + code + "&colTop=" + color(settings.colorTop)
                    + "&colBottom=" + color(settings.colorBottom) + "&valign=" + "stmb".charAt(alignment);
            case "Custom PNG":
                String file = settings.customFile == null ? "" : settings.customFile.trim();
                if (!file.matches("[A-Za-z0-9][A-Za-z0-9_. -]{0,79}\\.png")) {
                    throw new IllegalArgumentException("Use a PNG filename inside config/myah/capes.");
                }
                return "file:" + file;
            default:
                throw new IllegalArgumentException("Choose a cape source.");
        }
    }

    public static String bannerCode(String value) {
        String code = value == null ? "" : value.trim();
        int marker = code.lastIndexOf("?=");
        if (marker >= 0) { code = code.substring(marker + 2); }
        if (!code.matches("(?:[a-p][a-zA-Z]){1,17}")) {
            throw new IllegalArgumentException("Paste a banner code or editor URL (up to 16 layers).");
        }
        return code;
    }

    public static String remoteUrl(String value) {
        String url = value == null ? "" : value.trim();
        try {
            URI parsed = URI.create(url);
            if (!"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getHost() == null
                || url.length() > 512 || parsed.getUserInfo() != null || parsed.getFragment() != null) {
                throw new IllegalArgumentException("Use an HTTPS cloak URL.");
            }
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException("Use an HTTPS cloak URL.");
        }
        return url;
    }

    public static String color(String value) {
        String color = value == null ? "" : value.trim().replaceFirst("^#", "");
        if (!color.matches("[a-fA-F0-9]{6}")) {
            throw new IllegalArgumentException("Colors need six hex digits, e.g. B8A4E8.");
        }
        return color.toUpperCase(Locale.ROOT);
    }

    public static byte[] readBytes(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > MAX_BYTES) { throw new IOException("Cape PNG exceeds 1 MiB."); }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    public static BufferedImage decode(byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES || bytes.length < 8 || bytes[0] != (byte) 137
            || bytes[1] != 80 || bytes[2] != 78 || bytes[3] != 71
            || bytes[4] != 13 || bytes[5] != 10 || bytes[6] != 26 || bytes[7] != 10) {
            throw new IOException("Expected a cape PNG, at most 1 MiB.");
        }
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) { throw new IOException("Invalid cape PNG."); }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (!validSize(width, height)) {
                    throw new IOException("Use a 64x32 cape atlas or an OptiFine cape (HD up to 1024x512).");
                }
                BufferedImage original = reader.read(0);
                int targetWidth = 64;
                while (targetWidth < width) { targetWidth *= 2; }
                BufferedImage padded = new BufferedImage(targetWidth, targetWidth / 2, BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = padded.createGraphics();
                try {
                    graphics.drawImage(original, 0, 0, null);
                } finally {
                    graphics.dispose();
                }
                return padded;
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean validSize(int width, int height) {
        for (int scale = 1; scale <= 16; scale *= 2) {
            if ((width == 64 * scale && height == 32 * scale)
                || (width == 46 * scale && height == 22 * scale)) return true;
        }
        return false;
    }
}
