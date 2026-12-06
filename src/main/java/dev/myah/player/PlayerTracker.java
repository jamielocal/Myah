package dev.myah.player;

import dev.myah.api.flags.FlagMerger;
import dev.myah.api.flags.PlayerFlagProvider;
import dev.myah.api.flags.PlayerFlagResult;
import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.api.stats.StatsProvider;
import dev.myah.api.stats.HypixelStatsProvider;
import dev.myah.chat.MyahChat;
import dev.myah.alert.HackerAlertService;
import dev.myah.debug.MyahLog;
import dev.myah.flags.LocalFlagRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.EnumChatFormatting;

/** Converts game entities into immutable-ish render models. No lookups are performed from render events. */
public final class PlayerTracker {
    private static final Pattern SKYWARS_MODE = Pattern.compile("^mode\\s*:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SKYWARS_TEAM = Pattern.compile("^team\\s*#(1[0-2]|[1-9])\\s*:\\s*([A-Za-z0-9_]{1,16})$", Pattern.CASE_INSENSITIVE);
    /** A kill line names the victim, the cause, then the killer; only the leading name is the killed player. */
    private static final Pattern SKYWARS_DEATH = Pattern.compile("^([A-Za-z0-9_]{1,16})\\s+was killed by\\s+([A-Za-z0-9_]{1,16})!?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern KILL_MESSAGE = Pattern.compile("^([A-Za-z0-9_]{1,16})\\s+was\\s+(?:.+?\\s+)?by\\s+([A-Za-z0-9_]{1,16})[.!]*$", Pattern.CASE_INSENSITIVE);
    /** A death line always leads with the victim, optionally behind a symbol or a bracketed rank/team tag. */
    private static final Pattern FINAL_KILL_VICTIM = Pattern.compile("^[^\\[A-Za-z0-9_]*(?:\\[[^\\]]*\\]\\s*)*([A-Za-z0-9_]{1,16})(?![A-Za-z0-9_])");
    private final StatsProvider stats;
    private final List<PlayerFlagProvider> flagProviders;
    private final LocalFlagRepository localFlags;
    private final UsernameResolver usernames;
    private final HackerAlertService hackerAlerts;
    private final HypixelStatsProvider myahStats;
    private final Map<UUID, TrackedPlayer> players = new ConcurrentHashMap<UUID, TrackedPlayer>();
    /** Last emitted provider state for each player; prevents cache hits from spamming chat. */
    private final Map<UUID, String> announcedProviderFlags = new ConcurrentHashMap<UUID, String>();
    private final Set<UUID> finalKilled = Collections.newSetFromMap(new ConcurrentHashMap<UUID, Boolean>());
    private long lastScan;
    private volatile boolean gameRosterActive;
    private volatile boolean genericDiscoveryActive;
    private volatile boolean includeSelf;
    private volatile boolean awaitingWhoResponse;
    private volatile long rosterGeneration;
    private final Set<String> skyWarsWhoNames = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private volatile boolean skyWarsWhoActive;
    private volatile long skyWarsWhoStartedAt;
    private volatile long skyWarsWhoGeneration;

    public PlayerTracker(StatsProvider stats, List<PlayerFlagProvider> flagProviders, LocalFlagRepository localFlags,
                         UsernameResolver usernames, HackerAlertService hackerAlerts) {
        this(stats, flagProviders, localFlags, usernames, hackerAlerts, null);
    }

    public PlayerTracker(StatsProvider stats, List<PlayerFlagProvider> flagProviders, LocalFlagRepository localFlags,
                         UsernameResolver usernames, HackerAlertService hackerAlerts, HypixelStatsProvider myahStats) {
        this.stats = stats;
        this.flagProviders = flagProviders;
        this.localFlags = localFlags;
        this.usernames = usernames;
        this.hackerAlerts = hackerAlerts;
        this.myahStats = myahStats;
    }

    public void tick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.theWorld == null || minecraft.thePlayer == null) return;
        long now = System.currentTimeMillis();
        if (now - lastScan < 1000L) return;
        lastScan = now;
        refreshTeamColors(minecraft);
        inspectRisks(minecraft);
        if (includeSelf) observe(minecraft.thePlayer);
        if (skyWarsWhoActive && now - skyWarsWhoStartedAt > 5000L && !skyWarsScoreboardVisible(minecraft)) {
            endSkyWarsRoster();
        }
        if (retainsGameRoster(gameRosterActive)) return;
        if (skyWarsWhoActive) return;
        if (!genericDiscoveryActive) { purge(now); return; }
        for (Object object : minecraft.theWorld.playerEntities) {
            if (!(object instanceof EntityPlayer)) continue;
            EntityPlayer player = (EntityPlayer) object;
            if (player == minecraft.thePlayer) continue;
            observe(player);
        }
        purge(now);
    }

    public void observe(final EntityPlayer player) {
        observe(player.getUniqueID(), player.getName());
    }

    /** Sends one /who request per game; its response is the in-game overlay roster. */
    public void beginGameRoster() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null) return;
        clear();
        gameRosterActive = true;
        awaitingWhoResponse = true;
        rosterGeneration++;
        dev.myah.chat.LocalChatQueue.send("/who", 10000L);
        MyahLog.debug("Requested /who for the game overlay roster");
    }

    public void endGameRoster() {
        if (!gameRosterActive) return;
        gameRosterActive = false;
        awaitingWhoResponse = false;
        rosterGeneration++;
        clear();
    }

    public void onChat(String message, String formattedMessage) {
        List<String> names = parseWhoNames(message);
        if (!names.isEmpty()) {
            long generation = rosterGeneration;
            if (gameRosterActive && awaitingWhoResponse) {
                awaitingWhoResponse = false;
                MyahLog.debug("Received /who roster with " + names.size() + " players");
            }
            for (String name : names) {
                if (gameRosterActive) observeWhoName(name, generation);
                else observeManualWhoName(name);
            }
        }
        handleSkyWarsWho(message);
        if (skyWarsWhoActive) {
            String victim = skyWarsDeathVictim(message);
            if (victim != null) removeFinalKilled(victim);
        }
        String victim = finalKillVictim(message, formattedMessage, players.values());
        if (victim != null) removeFinalKilled(victim);
    }

    private void handleSkyWarsWho(String message) {
        if (message != null && (message.indexOf('\n') >= 0 || message.indexOf('\r') >= 0)) {
            for (String line : message.split("\\r?\\n")) handleSkyWarsWho(line);
            return;
        }
        String mode = skyWarsMode(message);
        if (mode != null) {
            clear();
            if (gameRosterActive) rosterGeneration++;
            skyWarsWhoNames.clear();
            skyWarsWhoActive = true;
            skyWarsWhoStartedAt = System.currentTimeMillis();
            skyWarsWhoGeneration++;
            MyahLog.debug("Received SkyWars /who mode=" + mode);
            return;
        }
        if (skyWarsWhoActive && isSkyWarsEndMessage(message)) {
            endSkyWarsRoster();
            return;
        }
        String name = skyWarsTeamMember(message);
        if (name == null || !skyWarsWhoActive) return;
        if (System.currentTimeMillis() - skyWarsWhoStartedAt > 15000L) {
            skyWarsWhoActive = false;
            skyWarsWhoNames.clear();
            return;
        }
        if (!skyWarsWhoNames.add(name)) return;
        if (gameRosterActive && awaitingWhoResponse) observeWhoName(name, rosterGeneration);
        else observeSkyWarsWhoName(name, skyWarsWhoGeneration);
    }

    private void observeSkyWarsWhoName(final String name, final long generation) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer != null && name.equalsIgnoreCase(minecraft.thePlayer.getName())) return;
        usernames.resolve(name).thenAccept(new java.util.function.Consumer<ResolvedPlayer>() {
            @Override public void accept(final ResolvedPlayer player) {
                Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                    @Override public void run() {
                        if (skyWarsWhoActive && skyWarsWhoGeneration == generation) observe(player.getUuid(), player.getName());
                    }
                });
            }
        });
    }

    static String skyWarsMode(String message) {
        Matcher matcher = SKYWARS_MODE.matcher(stripFormatting(message));
        return matcher.matches() && !matcher.group(1).trim().isEmpty() ? matcher.group(1).trim() : null;
    }

    static String skyWarsTeamMember(String message) {
        Matcher matcher = SKYWARS_TEAM.matcher(stripFormatting(message));
        return matcher.matches() ? matcher.group(2) : null;
    }

    static List<String> parseSkyWarsWhoNames(String message) {
        if (message == null) return Collections.emptyList();
        boolean modeSeen = false;
        Set<String> names = new LinkedHashSet<String>();
        for (String line : message.split("\\r?\\n")) {
            if (skyWarsMode(line) != null) modeSeen = true;
            String name = skyWarsTeamMember(line);
            if (modeSeen && name != null) names.add(name);
        }
        return new ArrayList<String>(names);
    }

    private static String stripFormatting(String value) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(value == null ? "" : value).trim();
    }

    private static boolean skyWarsScoreboardVisible(Minecraft minecraft) {
        if (minecraft.theWorld == null) return false;
        net.minecraft.scoreboard.ScoreObjective objective = minecraft.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
        return objective != null && stripFormatting(objective.getDisplayName()).toLowerCase(Locale.ROOT).contains("skywars");
    }

    static boolean isSkyWarsEndMessage(String message) {
        String text = stripFormatting(message).toLowerCase(Locale.ROOT);
        return text.startsWith("winner:") || text.startsWith("winner -") || text.contains("game over")
            || text.startsWith("you died") || text.startsWith("you win");
    }

    static String skyWarsDeathVictim(String message) {
        Matcher matcher = SKYWARS_DEATH.matcher(stripFormatting(message));
        return matcher.matches() ? matcher.group(1) : null;
    }

    static String killMessageVictim(String message) {
        Matcher matcher = KILL_MESSAGE.matcher(stripFormatting(message));
        return matcher.matches() ? matcher.group(1) : null;
    }

    static String killMessageKiller(String message) {
        Matcher matcher = KILL_MESSAGE.matcher(stripFormatting(message));
        return matcher.matches() ? matcher.group(2) : null;
    }

    static List<String> parseWhoNames(String message) {
        if (message == null) return Collections.emptyList();
        int separator = message.indexOf(':');
        if (separator < 0 || !"online".equalsIgnoreCase(message.substring(0, separator).trim())) return Collections.emptyList();
        Set<String> names = new LinkedHashSet<String>();
        for (String value : message.substring(separator + 1).split(",")) {
            String name = value.trim();
            if (name.matches("[A-Za-z0-9_]{1,16}")) names.add(name);
        }
        return new ArrayList<String>(names);
    }

    static boolean retainsGameRoster(boolean gameRosterActive) { return gameRosterActive; }

    private void observeWhoName(final String name, final long generation) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer != null && name.equalsIgnoreCase(minecraft.thePlayer.getName())) return;
        usernames.resolve(name).thenAccept(new java.util.function.Consumer<ResolvedPlayer>() {
            @Override public void accept(final ResolvedPlayer player) {
                Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                    @Override public void run() {
                        if (gameRosterActive && rosterGeneration == generation) observe(player.getUuid(), player.getName());
                    }
                });
            }
        });
    }

    private void observeManualWhoName(final String name) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer != null && name.equalsIgnoreCase(minecraft.thePlayer.getName())) return;
        usernames.resolve(name).thenAccept(new java.util.function.Consumer<ResolvedPlayer>() {
            @Override public void accept(final ResolvedPlayer player) {
                Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                    @Override public void run() { observe(player.getUuid(), player.getName()); }
                });
            }
        });
    }

    private void observe(final UUID uuid, final String name) {
        if (finalKilled.contains(uuid)) return;
        TrackedPlayer tracked = players.get(uuid);
        if (tracked == null) {
            tracked = new TrackedPlayer(uuid, name);
            players.put(uuid, tracked);
        }
        tracked.setName(name);
        tracked.markSeen();
        final TrackedPlayer target = tracked;
        stats.lookup(uuid, name).thenAccept(new java.util.function.Consumer<PlayerStatsResult>() {
            @Override public void accept(PlayerStatsResult result) {
                List<PlayerFlag> merged;
                synchronized (target) {
                    target.setStats(nickIfStatsMissing(result));
                    List<PlayerFlagResult> values = new ArrayList<PlayerFlagResult>();
                    List<PlayerFlag> existing = new ArrayList<PlayerFlag>();
                    List<PlayerFlag> currentMyah = new ArrayList<PlayerFlag>();
                    for (PlayerFlag flag : target.getFlags()) {
                        if ("myah".equalsIgnoreCase(flag.getProviderId())) currentMyah.add(flag);
                        else existing.add(flag);
                    }
                    values.add(new PlayerFlagResult("existing", uuid, existing, "AVAILABLE", System.currentTimeMillis()));
                    values.add(new PlayerFlagResult("myah", uuid, result.getFlags().isEmpty() ? currentMyah : result.getFlags(), "AVAILABLE", System.currentTimeMillis()));
                    merged = FlagMerger.merge(values);
                    target.setFlags(merged);
                }
                announceProviderFlags(target, merged);
            }
        });
        if (myahStats != null) {
            myahStats.lookupMyah(uuid, name).thenAccept(new java.util.function.Consumer<PlayerStatsResult>() {
                @Override public void accept(PlayerStatsResult result) {
                    if (result == null || result.getFlags().isEmpty()) return;
                    List<PlayerFlag> merged;
                    synchronized (target) {
                        List<PlayerFlagResult> values = new ArrayList<PlayerFlagResult>();
                        values.add(new PlayerFlagResult("existing", uuid, target.getFlags(), "AVAILABLE", System.currentTimeMillis()));
                        values.add(new PlayerFlagResult("myah", uuid, result.getFlags(), "AVAILABLE", System.currentTimeMillis()));
                        merged = FlagMerger.merge(values);
                        target.setFlags(merged);
                    }
                    announceProviderFlags(target, merged);
                }
            });
        }
        List<java.util.concurrent.CompletableFuture<PlayerFlagResult>> futures = new ArrayList<java.util.concurrent.CompletableFuture<PlayerFlagResult>>();
        futures.add(java.util.concurrent.CompletableFuture.completedFuture(localFlags.asProviderResult(uuid)));
        for (PlayerFlagProvider provider : flagProviders) futures.add(provider.lookup(uuid, name));
        java.util.concurrent.CompletableFuture.allOf(futures.toArray(new java.util.concurrent.CompletableFuture[0])).thenRun(new Runnable() {
            @Override public void run() {
                List<PlayerFlagResult> values = new ArrayList<PlayerFlagResult>();
                for (java.util.concurrent.CompletableFuture<PlayerFlagResult> future : futures) {
                    try { values.add(future.getNow(PlayerFlagResult.empty("unknown", uuid, "UNAVAILABLE"))); }
                    catch (Exception ignored) { }
                }
                List<PlayerFlag> merged;
                synchronized (target) {
                    PlayerStatsResult current = target.getStats();
                    if (current != null) values.add(new PlayerFlagResult("myah", uuid, current.getFlags(), "AVAILABLE", System.currentTimeMillis()));
                    values.add(new PlayerFlagResult("myah", uuid, myahFlags(target), "AVAILABLE", System.currentTimeMillis()));
                    merged = FlagMerger.merge(values);
                    target.setFlags(merged);
                }
                announceProviderFlags(target, merged);
            }
        });
    }

    /** The myah tag lookup answers on its own schedule, so a later provider merge keeps its tags. */
    static List<PlayerFlag> myahFlags(TrackedPlayer player) {
        List<PlayerFlag> flags = new ArrayList<PlayerFlag>();
        for (PlayerFlag flag : player.getFlags()) if ("myah".equalsIgnoreCase(flag.getProviderId())) flags.add(flag);
        return flags;
    }

    public Collection<TrackedPlayer> snapshot() {
        List<TrackedPlayer> copy = new ArrayList<TrackedPlayer>(players.values());
        Collections.sort(copy, new Comparator<TrackedPlayer>() { @Override public int compare(TrackedPlayer first, TrackedPlayer second) { return first.getName().compareToIgnoreCase(second.getName()); } });
        return copy;
    }

    public TrackedPlayer get(UUID uuid) { return players.get(uuid); }
    public int size() { return players.size(); }
    public boolean isGameRosterActive() { return gameRosterActive; }
    public void setIncludeSelf(boolean active) {
        if (includeSelf == active) return;
        includeSelf = active;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null) return;
        if (active) observe(minecraft.thePlayer);
        else { players.remove(minecraft.thePlayer.getUniqueID()); announcedProviderFlags.remove(minecraft.thePlayer.getUniqueID()); }
    }
    public void setGenericDiscoveryActive(boolean active) {
        if (genericDiscoveryActive == active) {
            return;
        }
        genericDiscoveryActive = active;
        if (!active && !gameRosterActive) {
            clear();
        }
    }

    public void reset() {
        gameRosterActive = false;
        genericDiscoveryActive = false;
        includeSelf = false;
        awaitingWhoResponse = false;
        rosterGeneration++;
        skyWarsWhoActive = false;
        skyWarsWhoNames.clear();
        skyWarsWhoGeneration++;
        finalKilled.clear();
        clear();
        hackerAlerts.clear();
    }

    private void endSkyWarsRoster() {
        skyWarsWhoActive = false;
        skyWarsWhoNames.clear();
        skyWarsWhoGeneration++;
        clear();
    }

    public void beginGame() { finalKilled.clear(); }

    public void clear() { players.clear(); announcedProviderFlags.clear(); }

    /** Adds a session-only record used by debug UI fixtures; it bypasses every provider and disk store. */
    public TrackedPlayer fixture(UUID uuid, String name, dev.myah.api.stats.PlayerStatsResult stats) {
        TrackedPlayer tracked = players.get(uuid);
        if (tracked == null) {
            tracked = new TrackedPlayer(uuid, name);
            players.put(uuid, tracked);
        }
        tracked.setName(name);
        tracked.setStats(stats);
        tracked.setFixture(true);
        tracked.markSeen();
        return tracked;
    }

    public void addFixtureFlag(UUID uuid, PlayerFlag flag) {
        TrackedPlayer tracked = players.get(uuid);
        if (tracked == null || !tracked.isFixture()) return;
        List<PlayerFlag> flags = new ArrayList<PlayerFlag>(tracked.getFlags());
        flags.add(flag);
        List<PlayerFlag> merged = FlagMerger.merge(java.util.Collections.singletonList(
            new PlayerFlagResult("debug", uuid, flags, "AVAILABLE", System.currentTimeMillis())));
        tracked.setFlags(merged);
        announceProviderFlags(tracked, merged);
    }

    public void clearFixtures() {
        for (Map.Entry<UUID, TrackedPlayer> entry : players.entrySet()) {
            if (entry.getValue().isFixture()) {
                players.remove(entry.getKey());
                announcedProviderFlags.remove(entry.getKey());
            }
        }
    }

    private void purge(long now) {
        for (Map.Entry<UUID, TrackedPlayer> entry : players.entrySet()) {
            if (!entry.getValue().isFixture() && now - entry.getValue().getLastSeen() > 15000L) {
                players.remove(entry.getKey());
                announcedProviderFlags.remove(entry.getKey());
            }
        }
    }

    /** Tab teams are the authoritative BedWars team colors, including players outside render range. */
    private void refreshTeamColors(Minecraft minecraft) {
        if (minecraft.getNetHandler() == null) return;
        for (TrackedPlayer player : players.values()) {
            NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(player.getUuid());
            ScorePlayerTeam team = info == null ? null : info.getPlayerTeam();
            player.setTeamColor(teamColor(team == null ? "" : team.getColorPrefix()));
        }
    }

    private void inspectRisks(Minecraft minecraft) {
        if (hackerAlerts == null || !minecraft.isSingleplayer() && minecraft.getNetHandler() == null) return;
        for (TrackedPlayer player : players.values()) {
            NetworkPlayerInfo info = minecraft.getNetHandler() == null ? null : minecraft.getNetHandler().getPlayerInfo(player.getUuid());
            boolean defaultSkin = info != null && info.getLocationSkin() != null && info.getLocationSkin().equals(DefaultPlayerSkin.getDefaultSkin(player.getUuid()));
            hackerAlerts.inspect(player, defaultSkin);
        }
    }

    static PlayerStatsResult nickIfStatsMissing(PlayerStatsResult result) {
        return result != null && "MISSING".equals(result.getAvailability()) ? result.asNicked() : result;
    }

    static int teamColor(String prefix) {
        String value = prefix == null ? "" : prefix;
        int color = 0xFFD0D0D0;
        for (int index = 0; index + 1 < value.length(); index++) {
            if (value.charAt(index) != '\u00a7') continue;
            int parsed = minecraftColor(value.charAt(++index));
            if (parsed != 0) color = parsed;
        }
        return color;
    }

    private static int minecraftColor(char code) {
        switch (Character.toLowerCase(code)) {
            case '0': return 0xFF000000; case '1': return 0xFF0000AA; case '2': return 0xFF00AA00; case '3': return 0xFF00AAAA;
            case '4': return 0xFFAA0000; case '5': return 0xFFAA00AA; case '6': return 0xFFFFAA00; case '7': return 0xFFAAAAAA;
            case '8': return 0xFF555555; case '9': return 0xFF5555FF; case 'a': return 0xFF55FF55; case 'b': return 0xFF55FFFF;
            case 'c': return 0xFFFF5555; case 'd': return 0xFFFF55FF; case 'e': return 0xFFFFFF55; case 'f': return 0xFFFFFFFF;
            default: return 0;
        }
    }

    private void announceProviderFlags(TrackedPlayer player, List<PlayerFlag> flags) {
        String message = providerFlagMessage(flags);
        if (message.length() == 0) {
            announcedProviderFlags.remove(player.getUuid());
            return;
        }
        String previous = announcedProviderFlags.put(player.getUuid(), message);
        if (!message.equals(previous)) {
            List<PlayerFlag> myahFlags = new ArrayList<PlayerFlag>();
            for (PlayerFlag flag : flags) if ("myah".equalsIgnoreCase(flag.getProviderId())) myahFlags.add(flag);
            if (!myahFlags.isEmpty()) MyahChat.myahFlagged(player.getName(), myahFlags);
            MyahChat.flagged(player.getName(), flags);
        }
    }

    static String providerFlagMessage(List<PlayerFlag> flags) {
        StringBuilder message = new StringBuilder();
        for (PlayerFlag flag : flags) {
            if (!"local".equalsIgnoreCase(flag.getProviderId()) && !"myah".equalsIgnoreCase(flag.getProviderId()) && !"urchin".equalsIgnoreCase(flag.getProviderId())) continue;
            if (message.length() > 0) message.append("; ");
            message.append(flag.getProviderId()).append(':').append(flag.getTag()).append(':').append(flag.getDescription());
        }
        return message.toString();
    }

    /** Returns the killed player only; the killer named later in the line keeps its overlay row. */
    static String finalKillVictim(String message, String formattedMessage, Collection<TrackedPlayer> players) {
        if (formattedMessage == null || !formattedMessage.contains("\u00a7b\u00a7lFINAL KILL!")) return null;
        String text = stripFormatting(message);
        int finalKill = text.toLowerCase(Locale.ROOT).indexOf("final kill!");
        if (finalKill < 0) return null;
        String death = text.substring(0, finalKill).trim();
        String victim = killMessageVictim(death);
        if (victim == null) victim = leadingName(death);
        if (victim == null) return null;
        for (TrackedPlayer player : players) {
            String name = player.getName();
            if (name != null && name.equalsIgnoreCase(victim)) return name;
        }
        return null;
    }

    /** The void, fall, and disconnect final kills name no killer, so the line only leads with the victim. */
    private static String leadingName(String death) {
        Matcher matcher = FINAL_KILL_VICTIM.matcher(death);
        return matcher.find() ? matcher.group(1) : null;
    }

    private void removeFinalKilled(String name) {
        for (TrackedPlayer player : players.values()) if (name.equalsIgnoreCase(player.getName())) {
            UUID uuid = player.getUuid();
            finalKilled.add(uuid);
            players.remove(uuid);
            announcedProviderFlags.remove(uuid);
            return;
        }
    }

    private static String trim(String value, int length) { return value.length() <= length ? value : value.substring(0, length - 3) + "..."; }
}
