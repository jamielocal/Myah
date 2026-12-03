package dev.myah.core;

import java.util.Locale;
import net.minecraft.client.ClientBrandRetriever;

/** Uses the brand reported by the running client, independently of the server brand. */
public final class ClientIdentity {
    private ClientIdentity() { }

    public static String current() {
        return displayName(ClientBrandRetriever.getClientModName());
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
