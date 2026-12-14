package dev.myah.core;

import java.util.Locale;
import net.minecraft.client.ClientBrandRetriever;

/** Uses the brand reported by the running client, independently of the server brand. */
public final class ClientIdentity {
    /** OneClient runs Forge mods through Polyfrost's Forge Compat layer (same check as the attach agent). */
    static final String FORGE_COMPAT_CLASS = "org.polyfrost.forgecompat.ForgeCompat";
    private static volatile Boolean oneClient;

    private ClientIdentity() { }

    public static String current() {
        return displayName(ClientBrandRetriever.getClientModName());
    }

    /** True on OneClient, detected by its brand or by the Forge Compat loader being present. Cached. */
    public static boolean isOneClient() {
        Boolean cached = oneClient;
        if (cached != null) return cached;
        boolean detected;
        try {
            detected = "OneClient".equals(current()) || classPresent(FORGE_COMPAT_CLASS);
        } catch (Throwable unavailable) {
            detected = classPresent(FORGE_COMPAT_CLASS);
        }
        oneClient = detected;
        return detected;
    }

    static boolean classPresent(String name) {
        ClassLoader[] loaders = {Thread.currentThread().getContextClassLoader(), ClientIdentity.class.getClassLoader(),
            ClassLoader.getSystemClassLoader()};
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            try {
                Class.forName(name, false, loader);
                return true;
            } catch (Throwable missing) {
                // Try the next loader.
            }
        }
        return false;
    }

    static String displayName(String brand) {
        if (brand == null || brand.trim().isEmpty()) return "Unknown";
        String value = brand.trim();
        String normalized = value.toLowerCase(Locale.ROOT);
        if (normalized.contains("oneclient")) return "OneClient";
        if (normalized.contains("lunar")) return "Lunar Client";
        if (normalized.contains("badlion")) return "Badlion Client";
        if (normalized.contains("forge") || normalized.equals("fml")) return "Forge";
        if (normalized.contains("fabric")) return "Fabric";
        if (normalized.equals("vanilla")) return "Vanilla";
        return value.length() > 40 ? value.substring(0, 37) + "..." : value;
    }
}
