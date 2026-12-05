package dev.myah.alert;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Records when each player was first seen wearing/holding upgrade gear, relative to match start.
 * Times are upper bounds (first sighting, not purchase time), so they only ever under-report rushes.
 */
final class GearTimeline {
    enum Piece {
        CHAIN("chain", Kind.ARMOR), IRON_ARMOR("iron armor", Kind.ARMOR), DIAMOND_ARMOR("diamond armor", Kind.ARMOR),
        STONE_SWORD("stone sword", Kind.SWORD), IRON_SWORD("iron sword", Kind.SWORD), DIAMOND_SWORD("diamond sword", Kind.SWORD),
        PICKAXE("pickaxe", Kind.TOOL), AXE("axe", Kind.TOOL), SHEARS("shears", Kind.TOOL);
        final String label;
        final Kind kind;
        Piece(String label, Kind kind) { this.label = label; this.kind = kind; }
    }

    enum Kind { ARMOR, SWORD, TOOL }

    /** Rush score at or above this, with no other advisory reasons, reads as a possible sniper. */
    static final int RUSH_SCORE = 4;

    private final Map<UUID, EnumMap<Piece, Long>> firstSeen = new HashMap<UUID, EnumMap<Piece, Long>>();

    /** Maps a registry name (e.g. {@code minecraft:chainmail_leggings}) to a tracked piece, or null. */
    static Piece piece(String item) {
        if (item == null) return null;
        String name = item.startsWith("minecraft:") ? item.substring(10) : item;
        if (name.startsWith("chainmail_")) return Piece.CHAIN;
        if ("iron_leggings".equals(name) || "iron_boots".equals(name)) return Piece.IRON_ARMOR;
        if ("diamond_leggings".equals(name) || "diamond_boots".equals(name)) return Piece.DIAMOND_ARMOR;
        if ("stone_sword".equals(name)) return Piece.STONE_SWORD;
        if ("iron_sword".equals(name)) return Piece.IRON_SWORD;
        if ("diamond_sword".equals(name)) return Piece.DIAMOND_SWORD;
        if (name.endsWith("_pickaxe")) return Piece.PICKAXE;
        if (name.endsWith("_axe")) return Piece.AXE;
        if ("shears".equals(name)) return Piece.SHEARS;
        return null;
    }

    /** Records the first sighting only; negative elapsed (unknown match start) is ignored. */
    void observe(UUID player, Piece piece, long elapsedMillis) {
        if (player == null || piece == null || elapsedMillis < 0L) return;
        EnumMap<Piece, Long> seen = firstSeen.get(player);
        if (seen == null) { seen = new EnumMap<Piece, Long>(Piece.class); firstSeen.put(player, seen); }
        if (!seen.containsKey(piece)) seen.put(piece, elapsedMillis);
    }

    /** Earliest sighting of any piece of this kind, or -1. */
    long earliest(UUID player, Kind kind) {
        EnumMap<Piece, Long> seen = firstSeen.get(player);
        long best = -1L;
        if (seen == null) return best;
        for (Map.Entry<Piece, Long> entry : seen.entrySet()) {
            if (entry.getKey().kind == kind && (best < 0L || entry.getValue() < best)) best = entry.getValue();
        }
        return best;
    }

    /**
     * 0-8 rush score. Armor matters most (a 24-iron chainmail buy first is the classic rush),
     * then a sword upgrade and a tool for breaking into a bed.
     */
    int rushScore(UUID player) {
        int score = 0;
        long armor = earliest(player, Kind.ARMOR);
        if (armor >= 0L) score += armor <= 30000L ? 3 : armor <= 60000L ? 2 : armor <= 90000L ? 1 : 0;
        long sword = earliest(player, Kind.SWORD);
        if (sword >= 0L) score += sword <= 30000L ? 2 : sword <= 60000L ? 1 : 0;
        long tool = earliest(player, Kind.TOOL);
        if (tool >= 0L) score += tool <= 45000L ? 2 : tool <= 90000L ? 1 : 0;
        EnumMap<Piece, Long> seen = firstSeen.get(player);
        if (seen != null) {
            Long iron = seen.get(Piece.IRON_SWORD), diamond = seen.get(Piece.DIAMOND_SWORD);
            if (iron != null && iron <= 90000L || diamond != null && diamond <= 120000L) score++;
        }
        return score;
    }

    /** Human-readable first-seen times, earliest first: {@code chain 0:34, stone sword 0:41}. */
    String summary(UUID player) {
        EnumMap<Piece, Long> seen = firstSeen.get(player);
        if (seen == null || seen.isEmpty()) return "";
        List<Map.Entry<Piece, Long>> entries = new ArrayList<Map.Entry<Piece, Long>>(seen.entrySet());
        entries.sort((a, b) -> Long.compare(a.getValue(), b.getValue()));
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Piece, Long> entry : entries) {
            if (out.length() > 0) out.append(", ");
            out.append(entry.getKey().label).append(' ').append(clock(entry.getValue()));
        }
        return out.toString();
    }

    /**
     * Combines gear speed with the other advisory reasons. 0 = none, 1 = possible sniper,
     * 2 = likely sniper. Fast gear alone stays at "possible" (plenty of legit players rush)
     * unless the full kit is seen within the first half-minute or so (max score).
     */
    static int prediction(int rushScore, int otherReasons) {
        if (rushScore >= RUSH_SCORE && otherReasons >= 1 || rushScore >= 8) return 2;
        if (rushScore >= RUSH_SCORE || rushScore >= 2 && otherReasons >= 2) return 1;
        return 0;
    }

    static String predictionLabel(int level) {
        return level >= 2 ? "likely sniper" : level == 1 ? "possible sniper" : "";
    }

    static String clock(long millis) {
        long seconds = millis / 1000L;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    void clear() { firstSeen.clear(); }
}
