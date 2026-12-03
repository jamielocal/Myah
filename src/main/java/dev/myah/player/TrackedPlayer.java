package dev.myah.player;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.alert.HackerRisk;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class TrackedPlayer {
    private final UUID uuid;
    private volatile String name;
    private volatile PlayerStatsResult stats;
    private volatile List<PlayerFlag> flags = Collections.emptyList();
    private volatile boolean myahUser;
    private volatile String myahDisplayName = "";
    private volatile String myahRank = "";
    private volatile String myahUsername = "";
    private volatile int myahStars;
    private volatile String myahCape = "";
    private volatile boolean myahWings;
    private volatile String myahWingColor = "";
    private volatile int teamColor = 0xFFD0D0D0;
    private volatile long lastSeen;
    private volatile boolean fixture;
    private volatile HackerRisk hackerRisk = HackerRisk.evaluate("", null, false, 0L);

    public TrackedPlayer(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }
    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public PlayerStatsResult getStats() { return stats; }
    public void setStats(PlayerStatsResult stats) { this.stats = stats; }
    public List<PlayerFlag> getFlags() { return flags; }
    public void setFlags(List<PlayerFlag> flags) { this.flags = Collections.unmodifiableList(new ArrayList<PlayerFlag>(flags)); }
    public boolean isMyahUser() { return myahUser; }
    public void setMyahUser(boolean myahUser) { this.myahUser = myahUser; }
    public String getMyahDisplayName() { return myahDisplayName; }
    public String getMyahRank() { return myahRank; }
    public String getMyahUsername() { return myahUsername; }
    public int getMyahStars() { return myahStars; }
    public int getTeamColor() { return teamColor; }
    public void setTeamColor(int teamColor) { this.teamColor = teamColor; }
    public String getMyahCape() { return myahCape; }
    public boolean hasMyahWings() { return myahWings; }
    public String getMyahWingColor() { return myahWingColor; }
    public void setMyahProfile(String displayName, String rank, String username, int stars) { setMyahProfile(displayName, rank, username, stars, ""); }
    public void setMyahProfile(String displayName, String rank, String username, int stars, String cape) { setMyahProfile(displayName, rank, username, stars, cape, false, ""); }
    public void setMyahProfile(String displayName, String rank, String username, int stars, String cape, boolean wings, String wingColor) {
        myahDisplayName = displayName == null ? "" : displayName;
        myahRank = rank == null ? "" : rank;
        myahUsername = username == null ? "" : username;
        myahStars = stars >= 1 && stars <= 1000 ? stars : 0;
        myahCape = cape != null && cape.matches("[a-z0-9]{6,16}") ? cape : "";
        myahWings = wings && wingColor != null && wingColor.matches("[0-9A-Fa-f]{6}");
        myahWingColor = myahWings ? wingColor.toUpperCase(java.util.Locale.ROOT) : "";
    }
    public long getLastSeen() { return lastSeen; }
    public void markSeen() { lastSeen = System.currentTimeMillis(); }
    public boolean isFixture() { return fixture; }
    public void setFixture(boolean fixture) { this.fixture = fixture; }
    public HackerRisk getHackerRisk() { return hackerRisk; }
    public void setHackerRisk(HackerRisk risk) { hackerRisk = risk == null ? HackerRisk.evaluate("", null, false, 0L) : risk; }
}
