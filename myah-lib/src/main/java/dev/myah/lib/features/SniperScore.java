package dev.myah.lib.features;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Sniper hints from how fast a player gets rush gear, plus "fresh account" stats. A hint, never proof. */
public final class SniperScore {
    private enum Kind { ARMOR, SWORD, TOOL }

    private enum Gear {
        CHAIN("chain", Kind.ARMOR), IRON_ARMOR("iron armor", Kind.ARMOR), DIAMOND_ARMOR("diamond armor", Kind.ARMOR),
        STONE_SWORD("stone sword", Kind.SWORD), IRON_SWORD("iron sword", Kind.SWORD), DIAMOND_SWORD("diamond sword", Kind.SWORD),
        PICKAXE("pickaxe", Kind.TOOL), AXE("axe", Kind.TOOL), SHEARS("shears", Kind.TOOL);
        private final String label;
        private final Kind kind;
        Gear(String label, Kind kind) { this.label = label; this.kind = kind; }
    }

    private final Map<UUID, EnumMap<Gear, Long>> seen = new HashMap<UUID, EnumMap<Gear, Long>>();

    /** Report visible armor and held items by registry name, with milliseconds since the match started. */
    public void observe(UUID player, String item, long elapsedMillis) {
        Gear gear = gear(item);
        if (player == null || gear == null || elapsedMillis < 0L) return;
        EnumMap<Gear, Long> items = seen.get(player);
        if (items == null) { items = new EnumMap<Gear, Long>(Gear.class); seen.put(player, items); }
        if (!items.containsKey(gear)) items.put(gear, elapsedMillis);
    }

    /** 0-8: how quickly the player got armor, a sword upgrade, and a tool. */
    public int rushScore(UUID player) {
        EnumMap<Gear, Long> items = seen.get(player);
        if (items == null) return 0;
        long armor = earliest(items, Kind.ARMOR), sword = earliest(items, Kind.SWORD), tool = earliest(items, Kind.TOOL);
        int score = armor <= 30000L ? 3 : armor <= 60000L ? 2 : armor <= 90000L ? 1 : 0;
        score += sword <= 30000L ? 2 : sword <= 60000L ? 1 : 0;
        score += tool <= 45000L ? 2 : tool <= 90000L ? 1 : 0;
        Long iron = items.get(Gear.IRON_SWORD), diamond = items.get(Gear.DIAMOND_SWORD);
        if (iron != null && iron <= 90000L || diamond != null && diamond <= 120000L) score++;
        return score;
    }

    /** "", "possible sniper", or "likely sniper"; {@code otherReasons} counts your other warning signs. */
    public String verdict(UUID player, int otherReasons) {
        int rush = rushScore(player);
        if (rush >= 4 && otherReasons >= 1 || rush >= 8) return "likely sniper";
        return rush >= 4 || rush >= 2 && otherReasons >= 2 ? "possible sniper" : "";
    }

    /** First-seen times, earliest first, e.g. {@code chain 0:34, stone sword 0:41}. */
    public String summary(UUID player) {
        EnumMap<Gear, Long> items = seen.get(player);
        if (items == null) return "";
        List<Map.Entry<Gear, Long>> entries = new ArrayList<Map.Entry<Gear, Long>>(items.entrySet());
        entries.sort((first, second) -> Long.compare(first.getValue(), second.getValue()));
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Gear, Long> entry : entries) {
            long seconds = entry.getValue() / 1000L;
            if (out.length() > 0) out.append(", ");
            out.append(entry.getKey().label).append(' ').append(String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L));
        }
        return out.toString();
    }

    public void reset() { seen.clear(); }

    /** Every ratio at 0.00, or a 0.00 FKDR or WLR. */
    public static boolean freshAccount(double fkdr, double kdr, double wlr, int winstreak) {
        return zero(fkdr) && zero(kdr) && zero(wlr) && winstreak <= 0 || zero(fkdr) || zero(wlr);
    }

    private static boolean zero(double value) { return !(value >= .005D); }

    private static long earliest(EnumMap<Gear, Long> items, Kind kind) {
        long best = Long.MAX_VALUE;
        for (Map.Entry<Gear, Long> entry : items.entrySet()) if (entry.getKey().kind == kind) best = Math.min(best, entry.getValue());
        return best;
    }

    private static Gear gear(String item) {
        if (item == null) return null;
        String name = item.startsWith("minecraft:") ? item.substring(10) : item;
        if (name.startsWith("chainmail_")) return Gear.CHAIN;
        if ("iron_leggings".equals(name) || "iron_boots".equals(name)) return Gear.IRON_ARMOR;
        if ("diamond_leggings".equals(name) || "diamond_boots".equals(name)) return Gear.DIAMOND_ARMOR;
        if ("stone_sword".equals(name)) return Gear.STONE_SWORD;
        if ("iron_sword".equals(name)) return Gear.IRON_SWORD;
        if ("diamond_sword".equals(name)) return Gear.DIAMOND_SWORD;
        if (name.endsWith("_pickaxe")) return Gear.PICKAXE;
        if (name.endsWith("_axe")) return Gear.AXE;
        return "shears".equals(name) ? Gear.SHEARS : null;
    }
}
