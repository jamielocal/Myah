package dev.myah.player;

import dev.myah.bedwars.BedWarsGameState;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Client session totals, shared by the game thread and completed provider lookups. */
public final class SessionStats {
    private static final Pattern RANK = Pattern.compile("\\[[^\\]]+\\]\\s*");
    private static final Pattern KILL = Pattern.compile(
        "^([A-Za-z0-9_]{1,16})\\s+(?:was .+? by|fell .+? (?:to|by))\\s+([A-Za-z0-9_]{1,16})[.!]*(?:\\s+FINAL KILL!)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BED = Pattern.compile(
        "^BED DESTRUCTION > .+? Bed .+? by ([A-Za-z0-9_]{1,16})[!.]*$", Pattern.CASE_INSENSITIVE);
    private final Set<UUID> checked = new HashSet<UUID>();
    private int kills;
    private int beds;
    private int games;
    private boolean gameCounted;

    public synchronized void onGameState(BedWarsGameState state) {
        if (state == BedWarsGameState.PRE_GAME || state == BedWarsGameState.LOBBY) gameCounted = false;
        if (state == BedWarsGameState.IN_GAME && !gameCounted) {
            games++;
            gameCounted = true;
        }
    }

    public synchronized void onChat(String message, String localName, boolean inGame) {
        if (!inGame || message == null || localName == null || localName.isEmpty()) return;
        String text = RANK.matcher(message.replaceAll("\u00a7.", "")).replaceAll("").trim();
        Matcher kill = KILL.matcher(text);
        if (kill.matches() && localName.equalsIgnoreCase(kill.group(2)) && !localName.equalsIgnoreCase(kill.group(1))) kills++;
        Matcher bed = BED.matcher(text);
        if (bed.matches() && localName.equalsIgnoreCase(bed.group(1))) beds++;
    }

    public synchronized void checked(UUID uuid) { if (uuid != null) checked.add(uuid); }
    public synchronized int[] snapshot() { return new int[] {kills, beds, games, checked.size()}; }
    public synchronized void disconnected() { gameCounted = false; }
    public synchronized void reset() { kills = 0; beds = 0; games = 0; checked.clear(); }
}
