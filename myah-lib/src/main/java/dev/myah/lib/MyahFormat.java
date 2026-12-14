package dev.myah.lib;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows other myah users the way they chose to appear, in any Minecraft formatted text. */
public final class MyahFormat {
    private static final String FORMATTING = "(?:§[0-9A-FK-ORa-fk-or])*";
    private static final Pattern CODES = Pattern.compile("§[0-9A-FK-ORa-fk-or]");
    private static final Pattern MESSAGE_SEPARATOR = Pattern.compile(":" + FORMATTING + "\\s");
    private static final Pattern TRAILING_RANK = Pattern.compile("\\[([^\\]]+)\\]\\s*$");
    private static final Pattern STAR = Pattern.compile(FORMATTING + "\\[(?:" + FORMATTING + "\\d){1,4}" + FORMATTING
        + "[✫✪]" + FORMATTING + "\\]");
    private static final String STAFF_GLYPH = "ዞ";

    private MyahFormat() { }

    /** Applies every user in a {@link MyahClient#lookup} result to one line of text. */
    public static String apply(String text, Map<String, MyahUser> users, boolean showUsername) {
        String result = text;
        for (MyahUser user : users.values()) result = apply(result, user, showUsername);
        return result;
    }

    /**
     * Rewrites a user's stars, rank, and name in chat, tab, or sidebar text: {@code [RANK] Nick (username)}.
     * A plain mention inside a chat message shows only the nick.
     */
    public static String apply(String text, MyahUser user, boolean showUsername) {
        if (text == null || user == null || user.minecraftName.isEmpty()) return text;
        String name = user.minecraftName;
        String result = user.stars > 0 ? replaceStars(text, name, user.stars) : text;
        if (!user.rank.isEmpty()) result = replaceRank(result, name, user.rank);
        Matcher matcher = Pattern.compile("(?i)(?:(?<![A-Za-z0-9_])|(?<=\u00a7[0-9A-FK-ORa-fk-or]))" + Pattern.quote(name) + "(?![A-Za-z0-9_])").matcher(result);
        Matcher separator = MESSAGE_SEPARATOR.matcher(result);
        int body = separator.find() ? separator.end() : -1;
        String shown = user.nick.isEmpty() ? name : user.nick;
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            if (showUsername && !user.username.isEmpty() && result.startsWith(" (" + user.username + ')', matcher.end())) {
                matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            boolean rankBefore = rankPrecedes(result.substring(Math.max(0, matcher.start() - 48), matcher.start()), user.rank);
            boolean mention = body >= 0 && matcher.start() >= body && !rankBefore;
            String replacement = shown;
            if (!mention) {
                if (showUsername && !user.username.isEmpty()) replacement += " (" + user.username + ')';
                if (!rankBefore && !user.rank.isEmpty()) replacement = rank(user.rank) + replacement;
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Removes a real rank bracket directly before this name, leaving it grey like an unranked player. */
    public static String hideRank(String text, String name) {
        Matcher matcher = Pattern.compile("(?i)" + FORMATTING + "\\[([^\\]]+)\\]" + FORMATTING + "\\s*(?="
            + Pattern.quote(name) + "(?![A-Za-z0-9_]))").matcher(text);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            if (realRank(matcher.group(1))) matcher.appendReplacement(out, "\u00a77");
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Coloured rank prefix with a trailing space, e.g. {@code [MVP+] }. */
    public static String rank(String rank) {
        if ("VIP".equals(rank)) return "§a[VIP] ";
        if ("VIP+".equals(rank)) return "§a[VIP§6+§a] ";
        if ("MVP".equals(rank)) return "§b[MVP] ";
        if ("MVP+".equals(rank)) return "§b[MVP§c+§b] ";
        if ("MVP++".equals(rank)) return "§6[MVP§c++§6] ";
        if ("YOUTUBE".equals(rank)) return "§c[§fYOUTUBE§c] ";
        if ("STAFF".equals(rank)) return "§c[§e" + STAFF_GLYPH + "§c] ";
        return "§d[" + rank + "§d] ";
    }

    /** Coloured BedWars level badge, e.g. {@code [312✫]}. */
    public static String star(int stars) {
        int value = Math.max(1, Math.min(1000, stars));
        String[] colors = {"§7", "§f", "§6", "§b", "§2", "§3", "§4", "§d", "§9", "§5"};
        return colors[value / 100 < colors.length ? value / 100 : 0] + "[" + value + "✫]";
    }

    public static String strip(String text) { return text == null ? "" : CODES.matcher(text).replaceAll(""); }

    private static String replaceStars(String text, String name, int stars) {
        Matcher matcher = STAR.matcher(text);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String after = strip(text.substring(matcher.end(), Math.min(text.length(), matcher.end() + 80)));
            if (after.matches("^\\s*(?:\\[[^\\]]+\\]\\s*)*" + Pattern.quote(name) + "(?![A-Za-z0-9_]).*")) {
                matcher.appendReplacement(out, Matcher.quoteReplacement(star(stars)));
            }
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String replaceRank(String text, String name, String rank) {
        Matcher matcher = Pattern.compile("(?i)(" + FORMATTING + "\\[([^\\]]+)\\]" + FORMATTING + "\\s*)(?="
            + Pattern.quote(name) + "(?![A-Za-z0-9_]))").matcher(text);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            if (realRank(matcher.group(2))) matcher.appendReplacement(out, Matcher.quoteReplacement(rank(rank)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static boolean rankPrecedes(String before, String rank) {
        Matcher matcher = TRAILING_RANK.matcher(strip(before));
        if (!matcher.find()) return false;
        String found = matcher.group(1).trim();
        return realRank(found) || found.equals(rank);
    }

    private static boolean realRank(String value) {
        String rank = strip(value).trim().toUpperCase(Locale.ROOT);
        return rank.matches("VIP\\+?|MVP(?:\\+\\+?)?|YOUTUBE|STAFF|OWNER|ADMIN|MOD|HELPER|GM") || STAFF_GLYPH.equals(rank);
    }
}
