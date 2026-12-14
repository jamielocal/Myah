package dev.myah.alert;

import dev.myah.bedwars.BedWarsGameDetector;
import dev.myah.bedwars.BedWarsGameState;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.util.EnumChatFormatting;

/** Equipment observations require both a live match and the current BedWars sidebar. */
public final class EquipmentGameCheck {
    private Object world;
    private long match;
    private boolean allowed;
    private boolean nextMatch;
    private boolean sawPregame;
    private boolean sidebarPresent;
    private boolean debug;
    private long startedAt = -1L;

    public void tick(Minecraft minecraft, BedWarsGameDetector games) {
        ScoreObjective sidebar = minecraft.theWorld == null ? null
            : minecraft.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
        BedWarsGameState state = games.getState();
        if (state == BedWarsGameState.IN_GAME && !games.isLiveBedWarsMatch()) state = BedWarsGameState.UNKNOWN;
        update(minecraft.thePlayer == null ? null : minecraft.theWorld, state,
            sidebar != null && bedWarsTitle(sidebar.getDisplayName()), games.isForced());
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
        if (text.matches("(?i)^Protect your bed and destroy (?:the )?enemy beds[.!]?$") && startedAt < 0L) startedAt = now;
    }


    static boolean bedWarsTitle(String title) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(title == null ? "" : title)
            .toLowerCase(Locale.ROOT).contains("bed wars");
    }

    public boolean isAllowed() { return allowed; }
    public long match() { return match; }
    public long elapsedMillis(long now) { return startedAt < 0L || now < startedAt ? -1L : now - startedAt; }
    private void clearProgress() { startedAt = -1L; sawPregame = false; }
    private static String clean(String value) { return EnumChatFormatting.getTextWithoutFormattingCodes(value == null ? "" : value).trim(); }
    static long now() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }
    public void reset() { world = null; allowed = false; nextMatch = false; sidebarPresent = false; debug = false; clearProgress(); match++; }
}
