package dev.myah.account;

import dev.myah.config.AccountRecord;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/** Sorting, filtering, tags and status wording for the account manager; no Minecraft or GL code. */
public final class AccountLibrary {
    public static final String SORT_RECENT = "Recent";
    public static final String SORT_METHOD = "Method";
    public static final String SORT_TAG = "Tag";
    public static final String SORT_NAME = "Name";
    public static final List<String> SORTS = Arrays.asList(SORT_RECENT, SORT_METHOD, SORT_TAG, SORT_NAME);

    public static final String FILTER_ALL = "All";
    /** Filters for a tag are stored as this prefix plus the tag. */
    public static final String TAG_FILTER = "#";

    public static final String METHOD_REFRESH = "Refresh Token";
    public static final String METHOD_COOKIE = "Cookie";
    public static final String METHOD_MICROSOFT = "Microsoft";
    public static final String METHOD_OFFLINE = "Offline";
    public static final String METHOD_OTHER = "Other";
    public static final List<String> METHODS = Arrays.asList(METHOD_REFRESH, METHOD_COOKIE, METHOD_MICROSOFT, METHOD_OFFLINE, METHOD_OTHER);

    public static final int MAX_TAGS = 6;
    public static final int MAX_TAG_LENGTH = 16;

    private AccountLibrary() { }

    /** Groups the stored account types into the four login methods shown to the user. */
    public static String method(String type) {
        if ("Refresh Token".equals(type)) return METHOD_REFRESH;
        if ("Cookie File".equals(type) || "Session Token".equals(type)) return METHOD_COOKIE;
        if ("MS Login".equals(type)) return METHOD_MICROSOFT;
        if ("Cracked".equals(type)) return METHOD_OFFLINE;
        return METHOD_OTHER;
    }

    /** Comma-separated input -> trimmed, de-duplicated (case-insensitive) tags without formatting codes. */
    public static List<String> parseTags(String input) {
        List<String> tags = new ArrayList<String>();
        Set<String> seen = new LinkedHashSet<String>();
        if (input == null) return tags;
        for (String part : input.split(",")) {
            StringBuilder clean = new StringBuilder();
            for (int index = 0; index < part.length(); index++) {
                char character = part.charAt(index);
                if (character == '§') { index++; continue; }
                if (character >= ' ' && character != 127) clean.append(character);
            }
            String tag = clean.toString().trim().replaceAll(" {2,}", " ");
            if (tag.length() > MAX_TAG_LENGTH) tag = tag.substring(0, MAX_TAG_LENGTH).trim();
            if (tag.isEmpty() || !seen.add(tag.toLowerCase(Locale.ROOT))) continue;
            tags.add(tag);
            if (tags.size() == MAX_TAGS) break;
        }
        return tags;
    }

    public static String joinTags(List<String> tags) {
        return tags == null ? "" : String.join(", ", tags);
    }

    /** Filter choices that currently match at least one account: All, used methods, then used tags. */
    public static List<String> filters(List<AccountRecord> accounts) {
        List<String> result = new ArrayList<String>();
        result.add(FILTER_ALL);
        Set<String> methods = new LinkedHashSet<String>();
        for (AccountRecord account : accounts) methods.add(method(account.type));
        for (String method : METHODS) if (methods.contains(method)) result.add(method);
        Set<String> tags = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (AccountRecord account : accounts) if (account.tags != null) tags.addAll(account.tags);
        for (String tag : tags) result.add(TAG_FILTER + tag);
        return result;
    }

    /** Applies the search query, filter, and sort. {@code current} marks the logged-in account. */
    public static List<AccountRecord> arrange(List<AccountRecord> accounts, String sort, String filter, String query,
                                              Predicate<AccountRecord> current) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<AccountRecord> result = new ArrayList<AccountRecord>();
        for (AccountRecord account : accounts) {
            if (matchesFilter(account, filter) && matchesQuery(account, needle)) result.add(account);
        }
        Comparator<AccountRecord> byName = Comparator.comparing(account -> name(account).toLowerCase(Locale.ROOT));
        Comparator<AccountRecord> order;
        if (SORT_METHOD.equals(sort)) {
            order = Comparator.<AccountRecord>comparingInt(account -> METHODS.indexOf(method(account.type))).thenComparing(byName);
        } else if (SORT_TAG.equals(sort)) {
            // Tagged accounts first, grouped by their first tag; untagged accounts last.
            order = Comparator.<AccountRecord, Boolean>comparing(account -> firstTag(account).isEmpty())
                .thenComparing(account -> firstTag(account).toLowerCase(Locale.ROOT)).thenComparing(byName);
        } else if (SORT_NAME.equals(sort)) {
            order = byName;
        } else {
            order = Comparator.<AccountRecord, Boolean>comparing(account -> !current.test(account))
                .thenComparing(Comparator.<AccountRecord>comparingLong(account -> account.lastLogin).reversed());
        }
        Collections.sort(result, order);
        return result;
    }

    static boolean matchesFilter(AccountRecord account, String filter) {
        if (filter == null || FILTER_ALL.equals(filter) || filter.isEmpty()) return true;
        if (filter.startsWith(TAG_FILTER)) {
            String tag = filter.substring(TAG_FILTER.length());
            if (account.tags != null) for (String value : account.tags) if (value.equalsIgnoreCase(tag)) return true;
            return false;
        }
        return filter.equals(method(account.type));
    }

    static boolean matchesQuery(AccountRecord account, String needle) {
        if (needle.isEmpty()) return true;
        StringBuilder haystack = new StringBuilder(name(account)).append(' ').append(account.type).append(' ').append(method(account.type));
        if (account.tags != null) for (String tag : account.tags) haystack.append(' ').append(tag);
        return haystack.toString().toLowerCase(Locale.ROOT).contains(needle);
    }

    /** Human wording for the built-in Hypixel check result (Unb, 30d, perm, err). */
    public static String banStatus(String status) {
        String value = status == null ? "" : status.trim();
        if (value.isEmpty() || "--".equals(value)) return "Not checked";
        if ("Unb".equalsIgnoreCase(value)) return "Not banned";
        if ("perm".equalsIgnoreCase(value)) return "Permanently banned";
        if ("err".equalsIgnoreCase(value)) return "Check failed";
        if (value.matches("\\d+d")) return "Banned (" + value.substring(0, value.length() - 1) + " days)";
        return "Unknown (" + value + ")";
    }

    /** Green for clean, red for banned, amber for failed/unknown, grey when never checked. */
    public static int banColor(String status) {
        String label = banStatus(status);
        if ("Not banned".equals(label)) return 0xFF5FD38D;
        if (label.startsWith("Banned") || label.startsWith("Permanently")) return 0xFFFF6B6B;
        if ("Not checked".equals(label)) return 0xFF8A8F99;
        return 0xFFFFB85C;
    }

    /** Relative time such as "Just now", "5 min ago", "3 h ago", "2 days ago", or "Never". */
    public static String ago(long when, long now) {
        if (when <= 0L) return "Never";
        long seconds = Math.max(0L, (now - when) / 1000L);
        if (seconds < 60L) return "Just now";
        if (seconds < 3600L) return seconds / 60L + " min ago";
        if (seconds < 86400L) return seconds / 3600L + " h ago";
        long days = seconds / 86400L;
        if (days < 30L) return days + (days == 1L ? " day ago" : " days ago");
        return new java.text.SimpleDateFormat("d MMM yyyy", Locale.ROOT).format(new java.util.Date(when));
    }

    private static String name(AccountRecord account) { return account.username == null ? "" : account.username; }
    private static String firstTag(AccountRecord account) {
        return account.tags == null || account.tags.isEmpty() ? "" : account.tags.get(0);
    }
}
