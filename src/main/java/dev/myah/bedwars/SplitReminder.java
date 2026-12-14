package dev.myah.bedwars;

import dev.myah.chat.ColorCodes;
import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.util.EnumChatFormatting;

/**
 * In team BedWars modes, reminds you in local chat to split when you and a teammate are dead at the same
 * time. Solo games have no teammate, so it never fires there. Final kills never trigger it.
 */
public final class SplitReminder {
    /** Respawning takes five seconds; the margin covers deaths that overlap and late chat lines. */
    static final long WINDOW_MS = 10000L;
    private static final int MAX_TEAM_SIZE = 4;
    private static final int UNASSIGNED = 0xFFAAAAAA;
    /** Lines that start with a player's name but are not deaths. */
    private static final Pattern NOT_A_DEATH = Pattern.compile(
        "^\\S+ (?:purchased|disconnected|reconnected|has |joined|left|activated|picked|opened|is ).*", Pattern.CASE_INSENSITIVE);

    private final MyahConfig config;
    private final Set<String> teammates = new HashSet<String>();
    private Object world;
    private long selfDiedAt = Long.MIN_VALUE;
    private long mateDiedAt = Long.MIN_VALUE;
    private String deadMate = "";
    private long lastScan;

    public SplitReminder(MyahConfig config) { this.config = config; }

    /** Learns teammates from tab-list team colours while a match is running. */
    public void tick(Minecraft minecraft, BedWarsGameState state) {
        if (world != minecraft.theWorld || state != BedWarsGameState.IN_GAME) {
            world = minecraft.theWorld;
            reset();
            if (state != BedWarsGameState.IN_GAME) return;
        }
        long now = System.currentTimeMillis();
        if (!config.automation.splitReminder || now - lastScan < 1000L || minecraft.thePlayer == null
            || minecraft.getNetHandler() == null) return;
        lastScan = now;
        UUID self = minecraft.thePlayer.getUniqueID();
        int ownColor = teamColor(minecraft.getNetHandler().getPlayerInfo(self));
        if (ownColor == 0 || ownColor == UNASSIGNED) return;
        Set<String> found = new HashSet<String>();
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            if (info.getGameProfile() == null || self.equals(info.getGameProfile().getId())) continue;
            String name = info.getGameProfile().getName();
            if (name != null && teamColor(info) == ownColor) found.add(name.toLowerCase(Locale.ROOT));
        }
        addTeammates(found);
    }

    /** A colour shared by more players than a team can hold is not a team (e.g. a half-loaded tab list). */
    void addTeammates(Set<String> names) {
        if (names.size() < MAX_TEAM_SIZE) teammates.addAll(names);
    }

    public void onChat(String message) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.automation.splitReminder || minecraft.thePlayer == null) return;
        String mate = observe(message, minecraft.thePlayer.getName(), System.currentTimeMillis());
        if (mate != null) MyahChat.info("Split reminder: you and " + mate + " are both down - remember to split!");
    }

    /** Returns the teammate's name when this line completes an overlapping pair of deaths, else null. */
    String observe(String message, String self, long now) {
        String text = EnumChatFormatting.getTextWithoutFormattingCodes(message == null ? "" : message).trim();
        // Player chat always has "name: message"; death lines never contain a colon.
        if (text.isEmpty() || text.indexOf(':') >= 0 || self == null || NOT_A_DEATH.matcher(text).matches()) return null;
        int space = text.indexOf(' ');
        if (space < 1) return null;
        String victim = text.substring(0, space);
        boolean own = victim.equalsIgnoreCase(self);
        boolean mate = !own && teammates.contains(victim.toLowerCase(Locale.ROOT));
        if (!own && !mate) return null;
        if (text.endsWith("FINAL KILL!")) {
            if (mate) teammates.remove(victim.toLowerCase(Locale.ROOT));
            if (own) selfDiedAt = Long.MIN_VALUE;
            else if (victim.equalsIgnoreCase(deadMate)) mateDiedAt = Long.MIN_VALUE;
            return null;
        }
        if (own) selfDiedAt = now;
        else { mateDiedAt = now; deadMate = victim; }
        if (selfDiedAt == Long.MIN_VALUE || mateDiedAt == Long.MIN_VALUE || Math.abs(selfDiedAt - mateDiedAt) > WINDOW_MS) return null;
        selfDiedAt = Long.MIN_VALUE;
        mateDiedAt = Long.MIN_VALUE;
        return deadMate;
    }

    public void reset() {
        teammates.clear();
        selfDiedAt = Long.MIN_VALUE;
        mateDiedAt = Long.MIN_VALUE;
        deadMate = "";
        lastScan = 0L;
    }

    private static int teamColor(NetworkPlayerInfo info) {
        if (info == null || info.getPlayerTeam() == null) return 0;
        String prefix = info.getPlayerTeam().getColorPrefix();
        if (prefix == null) return 0;
        for (int index = 0; index + 1 < prefix.length(); index++) {
            if (prefix.charAt(index) != '§') continue;
            int color = ColorCodes.argb(prefix.charAt(++index));
            if (color != 0) return color;
        }
        return 0;
    }
}
