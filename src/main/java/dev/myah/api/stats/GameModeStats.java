package dev.myah.api.stats;

/** Raw per-mode totals from the Hypixel player payload (BedWars or Duels). Winstreak -1 means hidden by API settings. */
public final class GameModeStats {
    public static final GameModeStats EMPTY = new GameModeStats(0, 0, 0, 0, -1, false);

    private final int kills;
    private final int deaths;
    private final int wins;
    private final int losses;
    private final int winstreak;
    private final boolean present;

    public GameModeStats(int kills, int deaths, int wins, int losses, int winstreak, boolean present) {
        this.kills = Math.max(0, kills);
        this.deaths = Math.max(0, deaths);
        this.wins = Math.max(0, wins);
        this.losses = Math.max(0, losses);
        this.winstreak = winstreak < 0 ? -1 : winstreak;
        this.present = present;
    }

    public int getKills() { return kills; }
    public int getDeaths() { return deaths; }
    public int getWins() { return wins; }
    public int getLosses() { return losses; }
    /** Current winstreak, or -1 when the player hides winstreaks from the API. */
    public int getWinstreak() { return winstreak; }
    /** False when the payload had no section for this mode (never played, or the provider trimmed it). */
    public boolean isPresent() { return present; }
    public double getKdr() { return BedWarsStatsMath.ratio(kills, deaths); }
    public double getWlr() { return BedWarsStatsMath.ratio(wins, losses); }
}
