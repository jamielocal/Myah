package dev.myah.api.stats;

import dev.myah.api.flags.PlayerFlag;
import java.util.ArrayList;
import java.util.UUID;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class PlayerStatsResult {
    private final UUID uuid;
    private final String name;
    private final boolean nicked;
    private final int stars;
    private final double fkdr;
    private final double kdr;
    private final double wlr;
    private final int winstreak;
    private final String availability;
    private final long firstLogin;
    private Map<String, String> socials;
    private int networkLevel;
    private int finalKills;
    private int finalDeaths;
    private int gamesPlayed;
    private List<PlayerFlag> flags = Collections.emptyList();
    private long lastLogin;
    private long lastLogout;
    private GameModeStats bedWars = GameModeStats.EMPTY;
    private GameModeStats duels = GameModeStats.EMPTY;

    public PlayerStatsResult(UUID uuid, String name, boolean nicked, int stars, double fkdr, double kdr, double wlr, int winstreak, String availability) {
        this(uuid, name, nicked, stars, fkdr, kdr, wlr, winstreak, availability, 0L);
    }

    public PlayerStatsResult(UUID uuid, String name, boolean nicked, int stars, double fkdr, double kdr, double wlr, int winstreak, String availability, long firstLogin) {
        this.uuid = uuid;
        this.name = name;
        this.nicked = nicked;
        this.stars = stars;
        this.fkdr = fkdr;
        this.kdr = kdr;
        this.wlr = wlr;
        this.winstreak = winstreak;
        this.availability = availability;
        this.firstLogin = firstLogin;
        this.socials = Collections.emptyMap();
    }

    public PlayerStatsResult withSocials(Map<String, String> values) {
        socials = values == null ? Collections.<String, String>emptyMap() : Collections.unmodifiableMap(values);
        return this;
    }
    public PlayerStatsResult withFlags(List<PlayerFlag> values) { flags = values == null ? Collections.<PlayerFlag>emptyList() : Collections.unmodifiableList(new ArrayList<PlayerFlag>(values)); return this; }
    public PlayerStatsResult withNetworkLevel(int value) { networkLevel = Math.max(0, value); return this; }
    /** Raw totals are retained for local risk heuristics; no additional API request is made. */
    public PlayerStatsResult withBedWarsTotals(int kills, int deaths, int games) {
        finalKills = Math.max(0, kills); finalDeaths = Math.max(0, deaths); gamesPlayed = Math.max(0, games); return this;
    }

    /** Raw BedWars and Duels totals for the profile screen; parsed from the same payload. */
    public PlayerStatsResult withModes(GameModeStats bedWarsStats, GameModeStats duelsStats) {
        bedWars = bedWarsStats == null ? GameModeStats.EMPTY : bedWarsStats;
        duels = duelsStats == null ? GameModeStats.EMPTY : duelsStats;
        return this;
    }

    /** Hypixel's last join/leave times; 0 when the player hides them or the provider omits them. */
    public PlayerStatsResult withSession(long login, long logout) {
        lastLogin = Math.max(0L, login);
        lastLogout = Math.max(0L, logout);
        return this;
    }

    public static PlayerStatsResult unavailable(UUID uuid, String name, String reason) { return new PlayerStatsResult(uuid, name, false, 0, 0, 0, 0, 0, reason); }
    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public boolean isNicked() { return nicked; }
    public int getStars() { return stars; }
    public double getFkdr() { return fkdr; }
    public double getKdr() { return kdr; }
    public double getWlr() { return wlr; }
    public int getWinstreak() { return winstreak; }
    public String getAvailability() { return availability; }
    public long getFirstLogin() { return firstLogin; }
    public Map<String, String> getSocials() { return socials; }
    public int getNetworkLevel() { return networkLevel; }
    public int getFinalKills() { return finalKills; }
    public int getFinalDeaths() { return finalDeaths; }
    public int getGamesPlayed() { return gamesPlayed; }
    public List<PlayerFlag> getFlags() { return flags; }
    public long getLastLogin() { return lastLogin; }
    public long getLastLogout() { return lastLogout; }
    public GameModeStats getBedWars() { return bedWars; }
    public GameModeStats getDuels() { return duels; }
    public boolean isAvailable() { return "AVAILABLE".equals(availability); }
    public PlayerStatsResult asNicked() {
        if (nicked) return this;
        return new PlayerStatsResult(uuid, name, true, stars, fkdr, kdr, wlr, winstreak, availability, firstLogin)
            .withSocials(socials).withNetworkLevel(networkLevel).withBedWarsTotals(finalKills, finalDeaths, gamesPlayed).withFlags(flags).withModes(bedWars, duels).withSession(lastLogin, lastLogout);
    }
}
