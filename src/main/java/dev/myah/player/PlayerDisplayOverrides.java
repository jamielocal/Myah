package dev.myah.player;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Session-only display edits for the player faker screen. Provider results remain unchanged. */
public final class PlayerDisplayOverrides {
    private final Map<UUID, Value> values = new ConcurrentHashMap<UUID, Value>();

    public void apply(UUID uuid, String name, String stars, String fkdr, String kdr, String wlr, String winstreak, String urchinTags) {
        Value value = new Value(cleanName(name), integer(stars, 0, 10000), decimal(fkdr), decimal(kdr), decimal(wlr),
            integer(winstreak, 0, 10000), cleanTags(urchinTags));
        if (value.empty()) values.remove(uuid); else values.put(uuid, value);
    }

    public void clear(UUID uuid) { values.remove(uuid); }
    public void clear() { values.clear(); }
    public boolean has(UUID uuid) { return values.containsKey(uuid); }

    public String name(TrackedPlayer player) {
        Value value = values.get(player.getUuid());
        return value == null || value.name == null ? player.getName() : value.name;
    }

    public PlayerStatsResult stats(TrackedPlayer player) {
        Value value = values.get(player.getUuid());
        PlayerStatsResult source = player.getStats();
        if (value == null || !value.hasStats()) return source;
        return new PlayerStatsResult(player.getUuid(), name(player), source != null && source.isNicked(),
            value.stars == null ? source == null ? 0 : source.getStars() : value.stars,
            value.fkdr == null ? source == null ? 0D : source.getFkdr() : value.fkdr,
            value.kdr == null ? source == null ? 0D : source.getKdr() : value.kdr,
            value.wlr == null ? source == null ? 0D : source.getWlr() : value.wlr,
            value.winstreak == null ? source == null ? 0 : source.getWinstreak() : value.winstreak,
            "AVAILABLE", source == null ? 0L : source.getFirstLogin());
    }

    public List<PlayerFlag> flags(TrackedPlayer player) {
        Value value = values.get(player.getUuid());
        if (value == null || value.urchinTags == null) return player.getFlags();
        List<PlayerFlag> result = new ArrayList<PlayerFlag>();
        for (PlayerFlag flag : player.getFlags()) if (!"urchin".equalsIgnoreCase(flag.getProviderId())) result.add(flag);
        for (String tag : value.urchinTags) result.add(new PlayerFlag("urchin", tag, "Local Urchin display override: " + tag, 1D, System.currentTimeMillis()));
        return result;
    }

    private static String cleanName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty()) return null;
        if (!name.matches("[A-Za-z0-9_]{1,16}")) throw new IllegalArgumentException("Name must be 1-16 letters, digits, or underscores");
        return name;
    }

    private static Integer integer(String value, int minimum, int maximum) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) return null;
        try {
            int number = Integer.parseInt(text);
            if (number < minimum || number > maximum) throw new IllegalArgumentException("Number must be between " + minimum + " and " + maximum);
            return number;
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("Expected a whole number");
        }
    }

    private static Double decimal(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) return null;
        try {
            double number = Double.parseDouble(text);
            if (Double.isNaN(number) || Double.isInfinite(number) || number < 0D || number > 9999D) throw new IllegalArgumentException("Ratio must be between 0 and 9999");
            return number;
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("Expected a number");
        }
    }

    private static String[] cleanTags(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) return null;
        String[] parts = text.split(",");
        List<String> result = new ArrayList<String>();
        for (String part : parts) {
            String tag = part.trim();
            if (tag.isEmpty()) continue;
            if (tag.length() > 24) throw new IllegalArgumentException("Each Urchin tag must be 24 characters or fewer");
            result.add(tag);
        }
        return result.isEmpty() ? null : result.toArray(new String[result.size()]);
    }

    private static final class Value {
        private final String name;
        private final Integer stars;
        private final Double fkdr;
        private final Double kdr;
        private final Double wlr;
        private final Integer winstreak;
        private final String[] urchinTags;

        private Value(String name, Integer stars, Double fkdr, Double kdr, Double wlr, Integer winstreak, String[] urchinTags) {
            this.name = name;
            this.stars = stars;
            this.fkdr = fkdr;
            this.kdr = kdr;
            this.wlr = wlr;
            this.winstreak = winstreak;
            this.urchinTags = urchinTags;
        }

        private boolean hasStats() { return stars != null || fkdr != null || kdr != null || wlr != null || winstreak != null; }
        private boolean empty() { return name == null && !hasStats() && urchinTags == null; }
    }
}
