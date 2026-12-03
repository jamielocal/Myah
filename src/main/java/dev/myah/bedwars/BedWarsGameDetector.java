package dev.myah.bedwars;

import dev.myah.debug.MyahLog;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumChatFormatting;

/**
 * Detects the visible Hypixel BedWars lifecycle from redundant signals. A public Forge 1.8.9
 * project, AutoMessageMod, also uses the literal countdown chat line as a lightweight start
 * signal. myah treats that as a pre-game hint and confirms the actual start from the in-game
 * sidebar or BedWars start message, which avoids treating a countdown as an active game.
 */
public final class BedWarsGameDetector {
    private static final String COUNTDOWN = "the game starts in 5 seconds";
    private final Listener listener;
    private volatile BedWarsGameState state = BedWarsGameState.UNKNOWN;
    private volatile boolean forced;
    private long lastTransition;

    public BedWarsGameDetector(Listener listener) {
        this.listener = listener;
    }

    public void tick() {
        if (forced) return;
        transition(detectSidebar(), "scoreboard");
    }

    public void onChat(String message) {
        String text = normalize(message);
        if (text.isEmpty()) return;
        if (text.contains(COUNTDOWN) || text.contains("the game starts in ")) {
            transition(BedWarsGameState.PRE_GAME, "chat-countdown");
            return;
        }
        if (text.contains("protect your bed and destroy the enemy beds")
            || text.contains("protect your bed and destroy enemy beds")) {
            transition(BedWarsGameState.IN_GAME, "chat-start");
            return;
        }
        if (isEndMessage(text)) {
            transition(BedWarsGameState.ENDED, "chat-end");
        }
    }

    public void forceGameStart() {
        forced = true;
        transition(BedWarsGameState.IN_GAME, "developer-forced");
    }

    public void clearForcedState() {
        forced = false;
        transition(BedWarsGameState.UNKNOWN, "developer-reset");
    }

    public BedWarsGameState getState() {
        return state;
    }

    public boolean isForced() {
        return forced;
    }

    public boolean isLiveBedWarsMatch() {
        return !forced && state == BedWarsGameState.IN_GAME && detectSidebar() == BedWarsGameState.IN_GAME;
    }

    private BedWarsGameState detectSidebar() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.theWorld == null) return BedWarsGameState.UNKNOWN;
        Scoreboard board = minecraft.theWorld.getScoreboard();
        ScoreObjective objective = board.getObjectiveInDisplaySlot(1);
        if (objective == null || !normalize(objective.getDisplayName()).contains("bed wars")) return BedWarsGameState.LOBBY;
        return sidebarState(sidebarLines(board, objective), state);
    }

    static BedWarsGameState sidebarState(List<String> lines, BedWarsGameState current) {
        for (String line : lines) if (isEndMessage(line)) return BedWarsGameState.ENDED;
        if (contains(lines, "waiting...") || contains(lines, "starting in") || contains(lines, "waiting for players")) return BedWarsGameState.PRE_GAME;

        // Generator timers and bed status lines exist only after players have been placed in-game.
        if (contains(lines, "diamond ") || contains(lines, "emerald ") || contains(lines, "beds broken")
            || contains(lines, "final kills")) return BedWarsGameState.IN_GAME;
        if (contains(lines, "your level") || contains(lines, "progress:") || contains(lines, "total wins")
            || contains(lines, "total kills") || contains(lines, "loot chests") || contains(lines, "achievements")) return BedWarsGameState.LOBBY;
        return incompleteSidebarState(current);
    }

    static BedWarsGameState incompleteSidebarState(BedWarsGameState current) {
        return current == BedWarsGameState.PRE_GAME || current == BedWarsGameState.IN_GAME ? current : BedWarsGameState.LOBBY;
    }

    static boolean isEndMessage(String value) {
        String text = normalize(value);
        return text.startsWith("winner:") || text.startsWith("winner -") || "game over!".equals(text) || "game over".equals(text);
    }

    private static List<String> sidebarLines(Scoreboard board, ScoreObjective objective) {
        Collection<Score> scores = board.getSortedScores(objective);
        List<String> lines = new ArrayList<String>();
        for (Score score : scores) {
            String name = score.getPlayerName();
            if (name.startsWith("#")) continue;
            ScorePlayerTeam team = board.getPlayersTeam(name);
            lines.add(normalize(ScorePlayerTeam.formatPlayerName(team, name)));
        }
        return lines;
    }

    private void transition(BedWarsGameState next, String source) {
        if (next == state) return;
        long now = System.currentTimeMillis();
        // A sidebar update can momentarily omit one line; do not churn terminal states per tick.
        if (now - lastTransition < 350L && next != BedWarsGameState.IN_GAME) return;
        BedWarsGameState previous = state;
        state = next;
        lastTransition = now;
        MyahLog.debug("BedWars state " + previous + " -> " + next + " source=" + source);
        listener.onStateChanged(previous, next, source);
    }

    private static boolean contains(List<String> values, String fragment) {
        for (String value : values) if (value.contains(fragment)) return true;
        return false;
    }

    private static String normalize(String value) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(value == null ? "" : value).trim().toLowerCase(Locale.ROOT);
    }

    public interface Listener {
        void onStateChanged(BedWarsGameState previous, BedWarsGameState current, String source);
    }
}
