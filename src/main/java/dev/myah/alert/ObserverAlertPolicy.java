package dev.myah.alert;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Source semantics: per-player/check inclusive cooldown and one global sound every >1500 ms. */
final class ObserverAlertPolicy {
    private final Map<UUID, Map<String, Long>> lastFlags = new HashMap<UUID, Map<String, Long>>();
    private long lastPing;

    boolean allow(UUID player, String check, float intervalSeconds, long now) {
        if (intervalSeconds <= 0F) return true;
        Map<String, Long> flags = lastFlags.get(player);
        if (flags == null) { flags = new HashMap<String, Long>(); lastFlags.put(player, flags); }
        Long previous = flags.get(check);
        if (previous != null && Math.abs(now - previous) <= (double) intervalSeconds * 1000D) return false;
        flags.put(check, now);
        return true;
    }

    boolean ping(boolean enabled, long now) {
        if (!enabled || now - lastPing <= 1500L) return false;
        lastPing = now;
        return true;
    }

    void clear() { lastFlags.clear(); lastPing = 0L; }
}
