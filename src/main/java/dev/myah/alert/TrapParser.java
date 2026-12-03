package dev.myah.alert;

import net.minecraft.util.StringUtils;

/** Parses client-visible BedWars messages only; no packet assumptions are required. */
public final class TrapParser {
    public TrapEvent parse(String raw) {
        String message = StringUtils.stripControlCodes(raw == null ? "" : raw).trim();
        String lower = message.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("trap triggered") || lower.contains("set off your trap") || lower.contains("triggered your trap")) {
            String type = lower.contains("alarm") ? "ALARM" : lower.contains("counter") ? "COUNTER_OFFENSIVE" : "BED_TRAP";
            return new TrapEvent(type, "Enemy detected at your base");
        }
        return null;
    }
}

