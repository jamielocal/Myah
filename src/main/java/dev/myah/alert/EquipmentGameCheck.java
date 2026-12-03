package dev.myah.alert;

import dev.myah.bedwars.BedWarsGameDetector;
import dev.myah.bedwars.BedWarsGameState;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.util.EnumChatFormatting;

/** Equipment observations require both a live match and the current BedWars sidebar. */
public final class EquipmentGameCheck {
    private static final String TEAMS = "Red|Blue|Green|Yellow|Aqua|White|Pink|Gray|Grey";
    private static final Pattern BED_MESSAGE = Pattern.compile("(?i)^BED DESTRUCTION\\s*>\\s*(" + TEAMS + ") Bed was destroyed by .+[!.]?$");
    private static final Pattern BED_STATUS = Pattern.compile("(?i)^(?:[A-Z]\\s+)?(" + TEAMS + "):\\s*(.+)$");
    private Object world;
    private long match;
    private boolean allowed;
    private boolean nextMatch;
    private boolean sawPregame;
    private boolean sidebarPresent;
    private boolean debug;
    private long startedAt = -1L;
    private final Set<String> brokenBeds = new HashSet<String>();

    public void tick(Minecraft minecraft, BedWarsGameDetector games) {
        ScoreObjective sidebar = minecraft.theWorld == null ? null
            : minecraft.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
        BedWarsGameState state = games.getState();
        if (state == BedWarsGameState.IN_GAME && !games.isLiveBedWarsMatch()) state = BedWarsGameState.UNKNOWN;
        update(minecraft.thePlayer == null ? null : minecraft.theWorld, state,
            sidebar != null && bedWarsTitle(sidebar.getDisplayName()), games.isForced());
        if (allowed && startedAt >= 0L && sidebar != null) {
            for (Score score : minecraft.theWorld.getScoreboard().getSortedScores(sidebar)) {
                if (score.getPlayerName().startsWith("#")) continue;
                ScorePlayerTeam team = minecraft.theWorld.getScoreboard().getPlayersTeam(score.getPlayerName());
                observeBedStatus(ScorePlayerTeam.formatPlayerName(team, score.getPlayerName()));
            }
        }
    }

    void update(Object currentWorld, BedWarsGameState state, boolean bedWarsSidebar, boolean forced) {
        update(currentWorld, state, bedWarsSidebar, forced, now());
    }

    void update(Object currentWorld, BedWarsGameState state, boolean bedWarsSidebar, boolean forced, long now) {
        if (world != currentWorld) { world = currentWorld; match++; nextMatch = false; clearProgress(); }
        sidebarPresent = bedWarsSidebar;
        debug = forced;
        if (state == BedWarsGameState.PRE_GAME || state == BedWarsGameState.ENDED) {
            if (!nextMatch) clearProgress();
            nextMatch = true;
            if (state == BedWarsGameState.PRE_GAME && bedWarsSidebar && !forced) sawPregame = true;
        }
        allowed = currentWorld != null && bedWarsSidebar && state == BedWarsGameState.IN_GAME && !forced;
        if (allowed && nextMatch) { match++; nextMatch = false; }
        if (allowed && sawPregame && startedAt < 0L) startedAt = now;
    }

    public void onChat(String message) { onChat(message, now()); }

    void onChat(String message, long now) {
        if (world == null || !sidebarPresent || debug) return;
        String text = clean(message);
        if (text.matches("(?i)^Protect your bed and destroy (?:the )?enemy beds[.!]?$") && startedAt < 0L) {
            startedAt = now;
            brokenBeds.clear();
        }
        if (startedAt < 0L || !allowed) return;
        Matcher bed = BED_MESSAGE.matcher(text);
        if (bed.matches()) brokenBeds.add(teamKey(bed.group(1)));
        if (text.equalsIgnoreCase("All beds have been destroyed!")) {
            for (String team : TEAMS.split("\\|")) brokenBeds.add(teamKey(team));
        }
    }

    void observeBedStatus(String line) {
        if (startedAt < 0L) return;
        Matcher status = BED_STATUS.matcher(clean(line));
        if (!status.matches()) return;
        String value = status.group(2).trim();
        if (value.matches("^(?:[✗✘✖×❌Xx]|\\d+)(?:\\s.*)?$")) brokenBeds.add(teamKey(status.group(1)));
    }

    static boolean bedWarsTitle(String title) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(title == null ? "" : title)
            .toLowerCase(Locale.ROOT).contains("bed wars");
    }

    public boolean isAllowed() { return allowed; }
    public long match() { return match; }
    public long elapsedMillis(long now) { return startedAt < 0L || now < startedAt ? -1L : now - startedAt; }
    public int bedsBroken() { return startedAt < 0L ? -1 : brokenBeds.size(); }
    private void clearProgress() { startedAt = -1L; sawPregame = false; brokenBeds.clear(); }
    private static String clean(String value) { return EnumChatFormatting.getTextWithoutFormattingCodes(value == null ? "" : value).trim(); }
    private static String teamKey(String value) { return value.toLowerCase(Locale.ROOT).replace("grey", "gray"); }
    static long now() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }
    public void reset() { world = null; allowed = false; nextMatch = false; sidebarPresent = false; debug = false; clearProgress(); match++; }
}
