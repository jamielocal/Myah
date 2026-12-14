package dev.myah.core;

import dev.myah.api.stats.HypixelStatsProvider;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.bedwars.BedWarsGameState;
import dev.myah.chat.ChatComponentUtil;
import dev.myah.config.MyahConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

/** Rewrites only local display text; no server packet or account data is changed. */
public final class LocalDisplayFaker {
    private static final java.lang.reflect.Method NAME_REFRESH = displayNameRefresh(net.minecraft.entity.player.EntityPlayer.class);
    private static final String FORMAT_CODE = "\\u00A7[0-9A-FK-ORa-fk-or]";
    private static final String FORMATTING = "(?:\\u00A7[0-9A-FK-ORa-fk-or])*";
    private static final Pattern RANK = Pattern.compile(FORMATTING + "\\[(?:" + FORMAT_CODE + "|[A-Za-z+ዞ])+\\]" + FORMATTING + "\\s*");
    private static final Pattern STAR = Pattern.compile(FORMATTING + "\\[(?:" + FORMATTING + "\\d){1,4}" + FORMATTING + "[✫✪]" + FORMATTING + "\\]");
    private static final Pattern LIQUID_PROXY = Pattern.compile("(?i)\\b(?:[a-z0-9-]+\\.)+liquidproxy\\.[a-z0-9-]+\\b");
    private final MyahConfig config;
    private final HypixelStatsProvider stats;
    private volatile int prismStars = -1;
    private long nextStarLookupAt;
    private UUID tabUuid;
    private IChatComponent originalTabName;
    private String originalTabText;
    private String renderedTabText;
    private String originalTabTeam;
    /** Space and '!' sort before the digits/letters servers use for rank teams (vanilla compares names). */
    static final String TOP_TAB_TEAM = " !myah_0";
    /** Prefix for per-player teams that pin other myah users; sorts right after our own pinned entry. */
    static final String REMOTE_TOP_TAB_TEAM = " !myah_1";
    /** Suffix that places a remote myah user right after the server team showing their faked rank. */
    static final String REMOTE_TEAM_SUFFIX = "~myah_";
    /** Remote player name (lowercase) -> their real server team and the local team they were moved to. */
    private final Map<String, RemotePin> remotePins = new HashMap<String, RemotePin>();
    private boolean fakingExperience;
    private int originalExperienceLevel;
    private int originalExperienceTotal;
    private float originalExperienceProgress;
    private final List<ScoreSnapshot> rewrittenScores = new ArrayList<ScoreSnapshot>();
    private final Map<UUID, RemoteTabName> remoteTabNames = new HashMap<UUID, RemoteTabName>();
    private long nextRemoteTabUpdateAt;
    private long nextNameRefreshAt;
    private final Map<net.minecraft.entity.player.EntityPlayer, String> worldNameStates =
        new java.util.WeakHashMap<net.minecraft.entity.player.EntityPlayer, String>();

    public LocalDisplayFaker(MyahConfig config, HypixelStatsProvider stats) {
        this.config = config;
        this.stats = stats;
    }

    public void tick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null) return;
        updateExperience(minecraft);
        refreshWorldNames(minecraft);
        if (minecraft.getNetHandler() == null) return;
        updateRemoteTabNames(minecraft);
        if (!active()) {
            restoreTab(minecraft);
            return;
        }
        if (!config.fakers.rankFaker) restoreTabTeam(minecraft);
        String name = joinedName(minecraft);
        UUID uuid = minecraft.thePlayer.getUniqueID();
        refreshPrismStars(uuid, name);
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(uuid);
        if (info == null) return;

        IChatComponent current = info.getDisplayName();
        String currentText = displayText(info, current);
        if (!uuid.equals(tabUuid) || renderedTabText == null || !renderedTabText.equals(currentText)) {
            tabUuid = uuid;
            originalTabName = current;
            originalTabText = currentText;
            renderedTabText = null;
        }
        boolean inGame = MyahCore.get().games().getState() == BedWarsGameState.IN_GAME;
        String replacement = rewrite(originalTabText, config, name, prismStars);
        if (!replacement.equals(originalTabText)) {
            info.setDisplayName(new ChatComponentText(replacement));
            // Read back what the component actually reports; getFormattedText() adds a reset code.
            renderedTabText = displayText(info, info.getDisplayName());
        }
        if (inGame) restoreTabTeam(minecraft); else updateTabTeam(minecraft, uuid);
    }

    public void rewriteChat(net.minecraftforge.client.event.ClientChatReceivedEvent event) {
        if (event.message == null) return;
        final String name = joinedName(Minecraft.getMinecraft());
        event.message = ChatComponentUtil.applyTextRewrite(event.message, new java.util.function.Function<String, String>() {
            @Override public String apply(String source) {
                String replacement = rewrite(source, config, name, prismStars);
                if (config.fakers.rankFaker) {
                    replacement = whiteGrayChatColor(replacement, config.fakers.nickHide ? config.fakers.fakeName : name);
                }
                return replacement;
            }
        });
    }

    public String rewriteLocalText(String value) {
        return rewrite(value, config, joinedName(Minecraft.getMinecraft()), prismStars);
    }

    /** Hides LiquidProxy hostnames in all local displays. */
    public String redact(String value) {
        if (value == null) return null;
        return LIQUID_PROXY.matcher(value).replaceAll("*****");
    }

    public void reset() {
        restoreExperience(Minecraft.getMinecraft());
        restoreTabTeam(Minecraft.getMinecraft());
        restoreRemoteTabNames(Minecraft.getMinecraft());
        restoreScoreboard();
        tabUuid = null;
        originalTabName = null;
        originalTabText = null;
        renderedTabText = null;
        originalTabTeam = null;
        prismStars = -1;
        nextStarLookupAt = 0L;
        nextRemoteTabUpdateAt = 0L;
        nextNameRefreshAt = 0L;
        worldNameStates.clear();
    }

    /** NameFormat is cached by Forge; refresh it when settings or shared identities change. */
    private void refreshWorldNames(Minecraft minecraft) {
        if (NAME_REFRESH == null || minecraft.theWorld == null || System.currentTimeMillis() < nextNameRefreshAt) {
            return;
        }
        nextNameRefreshAt = System.currentTimeMillis() + 250L;
        Set<net.minecraft.entity.player.EntityPlayer> present = new HashSet<net.minecraft.entity.player.EntityPlayer>();
        for (Object value : minecraft.theWorld.playerEntities) {
            if (!(value instanceof net.minecraft.entity.player.EntityPlayer)) {
                continue;
            }
            net.minecraft.entity.player.EntityPlayer player = (net.minecraft.entity.player.EntityPlayer) value;
            present.add(player);
            String name = player.getName();
            String identity = player == minecraft.thePlayer ? rewrite(name, config, name, prismStars)
                + '\u0000' + config.fakers.starFaker + ':' + config.fakers.fakeStars + ':' + prismStars
                : MyahCore.get().users().remoteDisplayName(name, name);
            if (player != minecraft.thePlayer) {
                dev.myah.user.UserService.PresenceProfile profile = MyahCore.get().users().remoteProfile(name);
                identity += '\u0000' + Integer.toString(profile == null ? 0 : profile.getStars());
            }
            if (!identity.equals(worldNameStates.get(player))) {
                worldNameStates.put(player, identity);
                try {
                    NAME_REFRESH.invoke(player);
                } catch (ReflectiveOperationException failure) {
                    dev.myah.debug.MyahLog.warn("Could not refresh the local player display name", failure);
                }
            }
        }
        worldNameStates.keySet().retainAll(present);
    }

    /** Forge adds this cache invalidation method; vanilla-derived compatibility clients may omit it. */
    static java.lang.reflect.Method displayNameRefresh(Class<?> playerType) {
        try {
            return playerType.getMethod("refreshDisplayName");
        } catch (NoSuchMethodException missing) {
            return null;
        }
    }

    static String rewrite(String source, MyahConfig config, String joinedName, int verifiedStars) {
        String value = source == null ? "" : source;
        value = LIQUID_PROXY.matcher(value).replaceAll("*****");
        if (joinedName == null || joinedName.isEmpty()) return value;
        if (config.fakers.rankFaker) value = replaceRanks(value, joinedName, config.fakers.displayedRank());
        if (config.fakers.starFaker && verifiedStars >= 0) value = replaceStars(value, joinedName, verifiedStars, config.fakers.fakeStars);
        if (config.fakers.nickHide) value = replaceName(value, joinedName, config.fakers.fakeName);
        return value;
    }

    public static String formatStar(int stars) {
        int value = Math.max(1, Math.min(1000, stars));
        if (value == 1000) return "§c[§61§e0§a0§b0§d✫§5]";
        String color;
        switch (value / 100) {
            case 1: color = "§f"; break;
            case 2: color = "§6"; break;
            case 3: color = "§b"; break;
            case 4: color = "§2"; break;
            case 5: color = "§3"; break;
            case 6: color = "§4"; break;
            case 7: color = "§d"; break;
            case 8: color = "§9"; break;
            case 9: color = "§5"; break;
            default: color = "§7"; break;
        }
        return color + "[" + value + "✫]";
    }

    private boolean active() {
        return config.fakers.rankFaker || config.fakers.starFaker || config.fakers.nickHide;
    }

    private void refreshPrismStars(UUID uuid, String name) {
        if (!config.fakers.starFaker || System.currentTimeMillis() < nextStarLookupAt) return;
        nextStarLookupAt = System.currentTimeMillis() + config.providers.statsTtlMs;
        stats.lookupPrism(uuid, name).thenAccept(new java.util.function.Consumer<PlayerStatsResult>() {
            @Override public void accept(PlayerStatsResult result) {
                prismStars = result.isAvailable() ? result.getStars() : -1;
            }
        });
    }

    private void restoreTab(Minecraft minecraft) {
        if (tabUuid != null && renderedTabText != null && minecraft.getNetHandler() != null) {
            NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(tabUuid);
            if (info != null && renderedTabText.equals(displayText(info, info.getDisplayName()))) info.setDisplayName(originalTabName);
        }
        restoreTabTeam(minecraft);
        tabUuid = null;
        originalTabName = null;
        originalTabText = null;
        renderedTabText = null;
    }

    /** Applies received myah identities to the local tab list only. */
    private void updateRemoteTabNames(Minecraft minecraft) {
        if (!config.users.viewOtherUsers) {
            restoreRemoteTabNames(minecraft);
            return;
        }
        if (System.currentTimeMillis() < nextRemoteTabUpdateAt) return;
        nextRemoteTabUpdateAt = System.currentTimeMillis() + 250L;
        Set<UUID> present = new HashSet<UUID>();
        Set<String> pinned = new HashSet<String>();
        UUID ownUuid = minecraft.thePlayer.getUniqueID();
        // BedWars teams drive tab colours and grouping in a match, so team moves only apply outside games.
        boolean inGame = MyahCore.get().games().getState() == BedWarsGameState.IN_GAME;
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            UUID uuid = info.getGameProfile().getId();
            if (ownUuid.equals(uuid)) continue;
            present.add(uuid);
            String playerName = info.getGameProfile().getName();
            dev.myah.user.UserService.PresenceProfile profile = MyahCore.get().users().remoteProfile(playerName);
            if (!inGame && playerName != null && profile != null && !profile.getRank().isEmpty()
                && placeRemote(minecraft, ownUuid, playerName, profile.getRank())) {
                pinned.add(playerName.toLowerCase(Locale.ROOT));
            }
            IChatComponent current = info.getDisplayName();
            String currentText = displayText(info, current);
            RemoteTabName previous = remoteTabNames.get(uuid);
            String originalText = previous != null && previous.renderedText.equals(currentText) ? previous.originalText : currentText;
            String replacement = MyahCore.get().users().remoteDisplayName(info.getGameProfile().getName(), originalText);
            if (replacement.equals(originalText)) {
                if (previous != null && previous.renderedText.equals(currentText)) info.setDisplayName(previous.originalName);
                remoteTabNames.remove(uuid);
                continue;
            }
            if (previous == null || !previous.renderedText.equals(currentText)) {
                previous = new RemoteTabName(current, originalText);
                remoteTabNames.put(uuid, previous);
            }
            if (!replacement.equals(currentText)) info.setDisplayName(new ChatComponentText(replacement));
            previous.renderedText = displayText(info, info.getDisplayName());
        }
        for (UUID uuid : new ArrayList<UUID>(remoteTabNames.keySet())) {
            if (present.contains(uuid)) continue;
            restoreRemoteTabName(minecraft, uuid, remoteTabNames.remove(uuid));
        }
        for (String name : new ArrayList<String>(remotePins.keySet())) {
            if (!pinned.contains(name)) unpinRemote(minecraft, name);
        }
    }

    private void restoreRemoteTabNames(Minecraft minecraft) {
        for (UUID uuid : new ArrayList<UUID>(remoteTabNames.keySet())) {
            restoreRemoteTabName(minecraft, uuid, remoteTabNames.remove(uuid));
        }
        for (String name : new ArrayList<String>(remotePins.keySet())) unpinRemote(minecraft, name);
    }

    /**
     * Moves another myah user who fakes a rank into a local per-player team. Its prefix is their real
     * team's prefix minus the real rank bracket, so world name tags (team prefix + NameFormat name)
     * show only the faked rank. YouTube/Staff/Custom sort above every server team; other ranks sort
     * right after the server team that shows that rank. Returns false when they have no team.
     */
    private boolean placeRemote(Minecraft minecraft, UUID ownUuid, String playerName, String rank) {
        Scoreboard board = minecraft.theWorld.getScoreboard();
        String key = playerName.toLowerCase(Locale.ROOT);
        ScorePlayerTeam current = board.getPlayersTeam(playerName);
        if (current == null) return false;
        RemotePin previous = remotePins.get(key);
        String original = isLocalTeam(current.getRegisteredName())
            ? previous == null ? null : previous.original : current.getRegisteredName();
        if (original == null || board.getTeam(original) == null) return false;
        String target;
        if (pinsRankToTop(rank)) {
            target = REMOTE_TOP_TAB_TEAM + key;
        } else {
            ScorePlayerTeam rankTeam = matchingRankTeam(minecraft, ownUuid, rank);
            target = (rankTeam == null ? original : rankTeam.getRegisteredName()) + REMOTE_TEAM_SUFFIX + key;
        }
        ScorePlayerTeam style = board.getTeam(original);
        ScorePlayerTeam team = localTeam(board, target, style, stripRankPrefix(style.getColorPrefix()));
        if (current != team) board.addPlayerToTeam(playerName, target);
        if (previous != null && !previous.team.equals(target)) {
            ScorePlayerTeam stale = board.getTeam(previous.team);
            if (stale != null) board.removeTeam(stale);
        }
        remotePins.put(key, new RemotePin(original, target));
        return true;
    }

    private void unpinRemote(Minecraft minecraft, String key) {
        RemotePin pin = remotePins.remove(key);
        if (pin == null || minecraft == null || minecraft.theWorld == null) return;
        Scoreboard board = minecraft.theWorld.getScoreboard();
        ScorePlayerTeam team = board.getTeam(pin.team);
        if (team == null) return;
        String member = null;
        for (String name : team.getMembershipCollection()) member = name;
        if (member != null && board.getTeam(pin.original) != null) board.addPlayerToTeam(member, pin.original);
        board.removeTeam(team);
    }

    static boolean isLocalTeam(String name) {
        return name != null && (name.startsWith(" !myah_") || name.contains(REMOTE_TEAM_SUFFIX));
    }

    /** Removes a real rank bracket such as {@code §b[MVP§c+§b] } from a team prefix, keeping other text. */
    static String stripRankPrefix(String prefix) {
        if (prefix == null || prefix.isEmpty()) return "";
        Matcher matcher = RANK.matcher(prefix);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) matcher.appendReplacement(result, supportedRank(matcher.group()) ? "" : Matcher.quoteReplacement(matcher.group()));
        matcher.appendTail(result);
        return result.toString();
    }

    private static final class RemotePin {
        final String original;
        final String team;
        RemotePin(String original, String team) { this.original = original; this.team = team; }
    }

    private static void restoreRemoteTabName(Minecraft minecraft, UUID uuid, RemoteTabName snapshot) {
        if (snapshot == null || minecraft == null || minecraft.getNetHandler() == null) return;
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(uuid);
        if (info != null && snapshot.renderedText.equals(displayText(info, info.getDisplayName()))) info.setDisplayName(snapshot.originalName);
    }

    /**
     * Vanilla orders the tab list by team registered name, not display text. Join a matching rank team
     * locally; YouTube, Staff, and Custom ranks instead join a local team that sorts above every server team.
     */
    private void updateTabTeam(Minecraft minecraft, UUID ownUuid) {
        if (minecraft.theWorld == null || minecraft.thePlayer == null) return;
        Scoreboard board = minecraft.theWorld.getScoreboard();
        ScorePlayerTeam current = board.getPlayersTeam(minecraft.thePlayer.getName());
        if (originalTabTeam == null) {
            if (current == null || isLocalTeam(current.getRegisteredName())) return;
            originalTabTeam = current.getRegisteredName();
        }
        ScorePlayerTeam rankTeam = matchingRankTeam(minecraft, ownUuid, config.fakers.displayedRank());
        ScorePlayerTeam target = pinsToTop(config.fakers.fakeRank)
            ? topTabTeam(board, TOP_TAB_TEAM, rankTeam != null ? rankTeam : board.getTeam(originalTabTeam)) : rankTeam;
        if (target == null) {
            restoreTabTeam(minecraft);
            return;
        }
        if (current == null || !target.getRegisteredName().equals(current.getRegisteredName())) {
            board.addPlayerToTeam(minecraft.thePlayer.getName(), target.getRegisteredName());
        }
    }

    private void restoreTabTeam(Minecraft minecraft) {
        if (originalTabTeam == null || minecraft == null || minecraft.theWorld == null || minecraft.thePlayer == null) return;
        Scoreboard board = minecraft.theWorld.getScoreboard();
        ScorePlayerTeam original = board.getTeam(originalTabTeam);
        if (original != null) board.addPlayerToTeam(minecraft.thePlayer.getName(), originalTabTeam);
        ScorePlayerTeam top = board.getTeam(TOP_TAB_TEAM);
        if (top != null) board.removeTeam(top);
        originalTabTeam = null;
    }

    /** Ranks with no ordinary tab bracket of their own are pinned to the very top of the tab list. */
    static boolean pinsToTop(String fakeRank) {
        return "YOUTUBE".equals(fakeRank) || "STAFF".equals(fakeRank) || MyahConfig.FAKE_RANK_CUSTOM.equals(fakeRank);
    }

    /** Same rule for a published (displayed) rank, where a custom rank arrives as its own text. */
    static boolean pinsRankToTop(String displayedRank) {
        if (displayedRank == null || displayedRank.isEmpty()) return false;
        return "YOUTUBE".equals(displayedRank) || "STAFF".equals(displayedRank)
            || !MyahConfig.SUPPORTED_FAKE_RANKS.contains(displayedRank);
    }

    /** Local-only team whose name sorts before server teams; it borrows the styling of {@code style}. */
    private static ScorePlayerTeam topTabTeam(Scoreboard board, String name, ScorePlayerTeam style) {
        return localTeam(board, name, style, style == null ? null : style.getColorPrefix());
    }

    private static ScorePlayerTeam localTeam(Scoreboard board, String name, ScorePlayerTeam style, String prefix) {
        ScorePlayerTeam team = board.getTeam(name);
        if (team == null) team = board.createTeam(name);
        if (style != null && style != team) {
            if (!prefix.equals(team.getColorPrefix())) team.setNamePrefix(prefix);
            if (!style.getColorSuffix().equals(team.getColorSuffix())) team.setNameSuffix(style.getColorSuffix());
            if (team.getNameTagVisibility() != style.getNameTagVisibility()) team.setNameTagVisibility(style.getNameTagVisibility());
            if (team.getChatFormat() != style.getChatFormat()) team.setChatFormat(style.getChatFormat());
        }
        return team;
    }

    private static ScorePlayerTeam matchingRankTeam(Minecraft minecraft, UUID ownUuid, String rank) {
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            if (ownUuid.equals(info.getGameProfile().getId()) || !matchesRank(displayText(info, info.getDisplayName()), rank)) continue;
            ScorePlayerTeam team = info.getPlayerTeam();
            // Local teams belong to other myah users' faked ranks, not the server's real rank groups.
            if (team != null && !isLocalTeam(team.getRegisteredName())) return team;
        }
        return null;
    }

    private static String replaceRanks(String value, String name, String fakeRank) {
        Matcher matcher = RANK.matcher(value);
        StringBuffer result = new StringBuffer();
        boolean replaced = false;
        while (matcher.find()) {
            if (supportedRank(matcher.group()) && belongsToName(value, matcher.end(), name)) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(formatRank(fakeRank)));
                replaced = true;
            }
        }
        matcher.appendTail(result);
        if (replaced) return result.toString();
        String prefix = formatRank(fakeRank);
        if (value.contains(prefix.trim())) return value;
        Matcher ownName = ownNamePattern(name).matcher(value);
        return ownName.find() ? value.substring(0, ownName.start()) + prefix + value.substring(ownName.end(1)) : value;
    }

    private static String replaceStars(String value, String name, int verifiedStars, int fakeStars) {
        Matcher matcher = STAR.matcher(value);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            if (shownStars(matcher.group()) == verifiedStars && belongsToName(value, matcher.end(), name)) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(formatStar(fakeStars)));
            }
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String replaceName(String value, String name, String fakeName) {
        return ownNamePattern(name).matcher(value).replaceAll("$1" + Matcher.quoteReplacement(fakeName));
    }

    private static Pattern ownNamePattern(String name) {
        return Pattern.compile("(?i)(?<![A-Za-z0-9_])(" + FORMATTING + ")" + Pattern.quote(name) + "(?![A-Za-z0-9_])");
    }

    /** RankFaker keeps gray chat text readable without touching other players' messages. */
    static String whiteGrayChatColor(String value, String name) {
        if (value == null || name == null || name.isEmpty()) return value;
        Matcher matcher = Pattern.compile("(?i)(" + Pattern.quote(name) + ")(" + FORMATTING + ")(:)").matcher(value);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group(1) + matcher.group(2).replace("\u00a77", "\u00a7f") + matcher.group(3)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static boolean belongsToName(String value, int start, String name) {
        String suffix = EnumChatFormatting.getTextWithoutFormattingCodes(value.substring(start));
        return Pattern.compile("^\\s*(?:\\[[^]]*\\]\\s*)?" + Pattern.quote(name) + "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE)
            .matcher(suffix).find();
    }

    private static int shownStars(String value) {
        Matcher digits = Pattern.compile("\\d+").matcher(EnumChatFormatting.getTextWithoutFormattingCodes(value));
        return digits.find() ? Integer.parseInt(digits.group()) : -1;
    }

    private static String formatRank(String rank) {
        if ("VIP".equals(rank)) return "§a[VIP] ";
        if ("VIP+".equals(rank)) return "§a[VIP§6+§a] ";
        if ("MVP".equals(rank)) return "§b[MVP] ";
        if ("MVP++".equals(rank)) return "§6[MVP§c++§6] ";
        if ("YOUTUBE".equals(rank)) return "§c[§fYOUTUBE§c] ";
        if ("STAFF".equals(rank)) return "§c[§eዞ§c] ";
        if ("MVP+".equals(rank)) return "§b[MVP§c+§b] ";
        return "§d[" + rank + "§d] ";
    }

    /** Replaces the local XP HUD only while StarFaker is enabled. */
    private void updateExperience(Minecraft minecraft) {
        if (!config.fakers.starFaker) {
            restoreExperience(minecraft);
            return;
        }
        if (!fakingExperience) {
            originalExperienceLevel = minecraft.thePlayer.experienceLevel;
            originalExperienceTotal = minecraft.thePlayer.experienceTotal;
            originalExperienceProgress = minecraft.thePlayer.experience;
            fakingExperience = true;
        }
        minecraft.thePlayer.experienceLevel = config.fakers.fakeStars;
        minecraft.thePlayer.experienceTotal = config.fakers.fakeStars;
        minecraft.thePlayer.experience = 0F;
    }

    private void restoreExperience(Minecraft minecraft) {
        if (!fakingExperience) return;
        if (minecraft != null && minecraft.thePlayer != null) {
            minecraft.thePlayer.experienceLevel = originalExperienceLevel;
            minecraft.thePlayer.experienceTotal = originalExperienceTotal;
            minecraft.thePlayer.experience = originalExperienceProgress;
        }
        fakingExperience = false;
    }

    /** Rewrites the local sidebar for this HUD frame only: our own fakers plus other myah users' identities. */
    public void rewriteScoreboard(BedWarsGameState state) {
        restoreScoreboard();
        boolean remote = config.users.viewOtherUsers && MyahCore.get().users().hasRemoteProfiles();
        if (!config.fakers.rankFaker && !config.fakers.starFaker && !config.fakers.nickHide && !remote) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.theWorld == null) return;
        Scoreboard scoreboard = minecraft.theWorld.getScoreboard();
        ScoreObjective objective = scoreboard.getObjectiveInDisplaySlot(1);
        if (objective == null) return;
        String name = joinedName(minecraft);
        int replacementIndex = 0;
        for (Score score : new ArrayList<Score>(scoreboard.getSortedScores(objective))) {
            if (config.fakers.starFaker && state == BedWarsGameState.LOBBY && isLobbyProgress(scoreboard, score)) {
                rememberScore(scoreboard, objective, score, null);
                continue;
            }
            String original = scoreboardLine(scoreboard, score);
            String replacement = rewrite(original, config, name, prismStars);
            if (config.fakers.starFaker && replacement.equals(original)) replacement = replaceScoreboardStars(original, name, prismStars, config.fakers.fakeStars);
            if (remote) replacement = MyahCore.get().users().rewriteRemoteText(replacement);
            if (replacement.equals(original)) continue;
            String fakeEntry = scoreboardEntry(replacement, replacementIndex++);
            rememberScore(scoreboard, objective, score, fakeEntry);
        }
    }

    public void restoreScoreboard() {
        for (ScoreSnapshot score : rewrittenScores) {
            if (score.replacementName != null) score.board.removeObjectiveFromEntity(score.replacementName, score.objective);
            score.board.getValueFromObjective(score.playerName, score.objective).setScorePoints(score.points);
        }
        rewrittenScores.clear();
    }

    private void rememberScore(Scoreboard board, ScoreObjective objective, Score score, String replacementName) {
        rewrittenScores.add(new ScoreSnapshot(board, objective, score.getPlayerName(), score.getScorePoints(), replacementName));
        board.removeObjectiveFromEntity(score.getPlayerName(), objective);
        if (replacementName != null) board.getValueFromObjective(replacementName, objective).setScorePoints(score.getScorePoints());
    }

    private static String scoreboardLine(Scoreboard scoreboard, Score score) {
        ScorePlayerTeam team = scoreboard.getPlayersTeam(score.getPlayerName());
        return ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
    }

    private static String scoreboardEntry(String value, int index) {
        String entry = value.length() > 38 ? value.substring(0, 38) : value;
        if (entry.endsWith("\u00A7")) entry = entry.substring(0, entry.length() - 1);
        return entry + "\u00A7" + "0123456789abcdef".charAt(index & 15);
    }

    private static boolean supportedRank(String value) {
        String rank = EnumChatFormatting.getTextWithoutFormattingCodes(value).replace("[", "").replace("]", "")
            .trim().toUpperCase(Locale.ROOT);
        return "VIP".equals(rank) || "VIP+".equals(rank) || "MVP".equals(rank) || "MVP+".equals(rank)
            || "MVP++".equals(rank) || "YOUTUBE".equals(rank) || "OWNER".equals(rank) || "ADMIN".equals(rank)
            || "MOD".equals(rank) || "HELPER".equals(rank) || "GM".equals(rank) || "ዞ".equals(rank);
    }

    private static boolean matchesRank(String value, String fakeRank) {
        String plain = EnumChatFormatting.getTextWithoutFormattingCodes(value).toUpperCase(Locale.ROOT);
        if ("STAFF".equals(fakeRank)) {
            return plain.contains("[ዞ]") || plain.contains("[H]") || plain.contains("[OWNER]") || plain.contains("[ADMIN]")
                || plain.contains("[MOD]") || plain.contains("[HELPER]") || plain.contains("[GM]");
        }
        return plain.contains("[" + fakeRank + "]");
    }

    private static boolean isLobbyProgress(Scoreboard scoreboard, Score score) {
        String line = EnumChatFormatting.getTextWithoutFormattingCodes(scoreboardLine(scoreboard, score))
            .trim().toLowerCase(Locale.ROOT);
        return line.startsWith("progress:") && line.contains("xp");
    }

    private static String replaceScoreboardStars(String value, String name, int verifiedStars, int fakeStars) {
        if (verifiedStars < 0) return value;
        String plain = EnumChatFormatting.getTextWithoutFormattingCodes(value).toLowerCase(Locale.ROOT);
        if (!plain.contains(name.toLowerCase(Locale.ROOT)) && !plain.contains("level") && !plain.contains("stars")) return value;
        return Pattern.compile("(?i)(\\b(?:level|stars?)\\s*:?\\s*)" + verifiedStars + "(?!\\d)")
            .matcher(value).replaceAll("$1" + fakeStars);
    }

    private static String joinedName(Minecraft minecraft) {
        return minecraft.getSession() == null ? "" : minecraft.getSession().getUsername();
    }

    private static String displayText(NetworkPlayerInfo info, IChatComponent displayName) {
        return displayName == null ? ScorePlayerTeam.formatPlayerName(info.getPlayerTeam(), info.getGameProfile().getName())
            : displayName.getFormattedText();
    }

    private static final class ScoreSnapshot {
        private final Scoreboard board;
        private final ScoreObjective objective;
        private final String playerName;
        private final int points;
        private final String replacementName;

        private ScoreSnapshot(Scoreboard board, ScoreObjective objective, String playerName, int points, String replacementName) {
            this.board = board;
            this.objective = objective;
            this.playerName = playerName;
            this.points = points;
            this.replacementName = replacementName;
        }
    }

    private static final class RemoteTabName {
        private final IChatComponent originalName;
        private final String originalText;
        private String renderedText;

        private RemoteTabName(IChatComponent originalName, String originalText) {
            this.originalName = originalName;
            this.originalText = originalText;
        }
    }
}
