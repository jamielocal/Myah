package dev.myah.player;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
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
    private volatile String myahUsername = "";
    private volatile int myahStars;
    private volatile int teamColor = 0xFFD0D0D0;
    private volatile long lastSeen;
    private volatile boolean fixture;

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
    public String getMyahUsername() { return myahUsername; }
    public int getMyahStars() { return myahStars; }
    public int getTeamColor() { return teamColor; }
    public void setTeamColor(int teamColor) { this.teamColor = teamColor; }
    /** The name and star count another myah user publishes (rank, cape and wings are read from the presence profile). */
    public void setMyahProfile(String displayName, String username, int stars) {
        myahDisplayName = displayName == null ? "" : displayName;
        myahUsername = username == null ? "" : username;
        myahStars = stars >= 1 && stars <= 1000 ? stars : 0;
    }
    public long getLastSeen() { return lastSeen; }
    public void markSeen() { lastSeen = System.currentTimeMillis(); }
    public boolean isFixture() { return fixture; }
    public void setFixture(boolean fixture) { this.fixture = fixture; }
}
