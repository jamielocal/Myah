package dev.myah.flags;

import java.util.UUID;

public final class UuidNormalizer {
    private UuidNormalizer() { }

    public static UUID parse(String value) {
        if (value == null) throw new IllegalArgumentException("UUID is required");
        String normalized = value.trim().replace("-", "");
        if (!normalized.matches("[0-9a-fA-F]{32}")) throw new IllegalArgumentException("Invalid UUID");
        return UUID.fromString(normalized.substring(0, 8) + '-' + normalized.substring(8, 12) + '-' + normalized.substring(12, 16) + '-' + normalized.substring(16, 20) + '-' + normalized.substring(20));
    }

    public static String canonical(UUID uuid) { return uuid.toString(); }
}

