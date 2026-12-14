package dev.myah.lib.features;

import dev.myah.lib.MyahFormat;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** BedWars "remember to split": detects that you and a teammate are dead at the same time. */
public final class SplitDetector {
    private static final long WINDOW_MS = 10000L;
    private static final Pattern NOT_A_DEATH = Pattern.compile(
        "^\\S+ (?:purchased|disconnected|reconnected|has |joined|left|activated|picked|opened|is ).*", Pattern.CASE_INSENSITIVE);

    private final Set<String> teammates = new HashSet<String>();
    private long selfDiedAt = Long.MIN_VALUE;
    private long mateDiedAt = Long.MIN_VALUE;
    private String deadMate = "";

    /** Names on your team (excluding you); call as often as you like during a match. */
    public void addTeammates(Collection<String> names) {
        for (String name : names) teammates.add(name.toLowerCase(Locale.ROOT));
    }

    /** Feed every server chat line. Returns the teammate's name when it is time to remind, else null. */
    public String onChat(String line, String yourName, long nowMillis) {
        String text = MyahFormat.strip(line).trim();
        if (text.isEmpty() || text.indexOf(':') >= 0 || yourName == null || NOT_A_DEATH.matcher(text).matches()) return null;
        int space = text.indexOf(' ');
        if (space < 1) return null;
        String victim = text.substring(0, space);
        boolean own = victim.equalsIgnoreCase(yourName);
        boolean mate = !own && teammates.contains(victim.toLowerCase(Locale.ROOT));
        if (!own && !mate) return null;
        if (text.endsWith("FINAL KILL!")) {
            if (mate) teammates.remove(victim.toLowerCase(Locale.ROOT));
            if (own) selfDiedAt = Long.MIN_VALUE;
            else if (victim.equalsIgnoreCase(deadMate)) mateDiedAt = Long.MIN_VALUE;
            return null;
        }
        if (own) selfDiedAt = nowMillis;
        else { mateDiedAt = nowMillis; deadMate = victim; }
        if (selfDiedAt == Long.MIN_VALUE || mateDiedAt == Long.MIN_VALUE || Math.abs(selfDiedAt - mateDiedAt) > WINDOW_MS) return null;
        selfDiedAt = Long.MIN_VALUE;
        mateDiedAt = Long.MIN_VALUE;
        return deadMate;
    }

    /** Call when a match ends or you change worlds. */
    public void reset() {
        teammates.clear();
        selfDiedAt = Long.MIN_VALUE;
        mateDiedAt = Long.MIN_VALUE;
        deadMate = "";
    }
}
