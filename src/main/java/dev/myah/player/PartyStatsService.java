package dev.myah.player;

import dev.myah.api.stats.HypixelStatsProvider;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import dev.myah.core.TaskExecutor;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/** Requests a Hypixel party roster, then reports the selected stats provider's results locally. */
public final class PartyStatsService {
    private static final Pattern PARTY_SIZE = Pattern.compile("(?i)^party members \\((\\d+)\\)\\s*$");
    private static final Pattern PARTY_LINE = Pattern.compile("(?i)^party (?:leader|moderators?|members?):\\s*(.*)$");
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    /** Hypixel separates roster entries with a bullet, and older responses used commas. */
    private static final Pattern MEMBER_SEPARATOR = Pattern.compile("[,\\u25CF\\u2022]");
    private final HypixelStatsProvider stats;
    private final UsernameResolver usernames;
    private final MyahConfig config;
    private final TaskExecutor executor;
    private final Set<String> partyMembers = new LinkedHashSet<String>();
    private long requestId;
    private boolean awaitingParty;
    private boolean partyListSeen;
    private int expectedMembers;

    public PartyStatsService(HypixelStatsProvider stats, UsernameResolver usernames, MyahConfig config, TaskExecutor executor) {
        this.stats = stats;
        this.usernames = usernames;
        this.config = config;
        this.executor = executor;
    }

    public void requestStats() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null) {
            MyahChat.info("Join a server before checking stats.");
            return;
        }
        final long request = ++requestId;
        awaitingParty = true;
        partyListSeen = false;
        expectedMembers = -1;
        partyMembers.clear();
        dev.myah.chat.LocalChatQueue.send("/p list", 5000L);
        executor.scheduler().schedule(new Runnable() {
            @Override public void run() {
                Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                    @Override public void run() { finish(request); }
                });
            }
        }, 1500L, TimeUnit.MILLISECONDS);
    }

    public CompletableFuture<PlayerStatsResult> lookupPlayer(String name) {
        String value = name == null ? "" : name.trim();
        if (!USERNAME.matcher(value).matches()) return CompletableFuture.completedFuture(PlayerStatsResult.unavailable(null, value, "INVALID"));
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null) return CompletableFuture.completedFuture(PlayerStatsResult.unavailable(null, value, "UNAVAILABLE"));
        return lookup(value, minecraft.thePlayer.getName(), minecraft.thePlayer.getUniqueID());
    }

    public void onChat(String message) {
        if (!awaitingParty) return;
        if (notInParty(message)) {
            partyListSeen = false;
            finish(requestId);
            return;
        }
        int count = partySize(message);
        if (count >= 0) {
            partyListSeen = true;
            expectedMembers = count;
        }
        List<String> names = parsePartyMembers(message);
        if (!names.isEmpty()) {
            partyListSeen = true;
            partyMembers.addAll(names);
        }
        if (partyListSeen && expectedMembers > 0 && partyMembers.size() >= expectedMembers) finish(requestId);
    }

    static int partySize(String message) {
        Matcher matcher = PARTY_SIZE.matcher(message == null ? "" : message.trim());
        return matcher.matches() ? Integer.parseInt(matcher.group(1)) : -1;
    }

    public static List<String> parsePartyMembers(String message) {
        Matcher line = PARTY_LINE.matcher(message == null ? "" : message.trim());
        if (!line.matches()) return java.util.Collections.emptyList();
        List<String> names = new ArrayList<String>();
        for (String entry : MEMBER_SEPARATOR.split(line.group(1))) {
            // A leading rank would otherwise match as the username; a trailing myah username is left behind.
            String value = entry.trim().replaceFirst("^(?:\\[[^]]+\\]\\s*)?", "");
            Matcher username = USERNAME.matcher(value);
            if (username.find()) names.add(username.group());
        }
        return names;
    }

    static List<String> partyMembers(String message) { return parsePartyMembers(message); }

    static boolean notInParty(String message) {
        String value = message == null ? "" : message.toLowerCase(Locale.ROOT);
        return value.contains("not in a party") || value.contains("not currently in a party");
    }

    private void finish(long request) {
        if (!awaitingParty || request != requestId) return;
        awaitingParty = false;
        Set<String> names = new LinkedHashSet<String>(partyMembers);
        boolean party = partyListSeen && !names.isEmpty();
        if (!party) {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft.thePlayer != null) names.add(minecraft.thePlayer.getName());
        }
        lookup(names, party);
    }

    private void lookup(Set<String> names, final boolean party) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || names.isEmpty()) return;
        final UUID ownUuid = minecraft.thePlayer.getUniqueID();
        final String ownName = minecraft.thePlayer.getName();
        List<CompletableFuture<PlayerStatsResult>> futures = new ArrayList<CompletableFuture<PlayerStatsResult>>();
        for (String name : names) futures.add(lookup(name, ownName, ownUuid));
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).thenRun(new Runnable() {
            @Override public void run() {
                List<PlayerStatsResult> results = new ArrayList<PlayerStatsResult>();
                for (CompletableFuture<PlayerStatsResult> future : futures) {
                    results.add(future.getNow(PlayerStatsResult.unavailable(null, "Unknown", "UNAVAILABLE")));
                }
                report(results, party);
            }
        });
    }

    private CompletableFuture<PlayerStatsResult> lookup(final String name, String ownName, UUID ownUuid) {
        if (name.equalsIgnoreCase(ownName)) return stats.lookup(ownUuid, ownName);
        return usernames.resolve(name).thenCompose(new Function<ResolvedPlayer, CompletableFuture<PlayerStatsResult>>() {
            @Override public CompletableFuture<PlayerStatsResult> apply(ResolvedPlayer player) {
                return stats.lookup(player.getUuid(), player.getName());
            }
        }).exceptionally(new Function<Throwable, PlayerStatsResult>() {
            @Override public PlayerStatsResult apply(Throwable failure) {
                return PlayerStatsResult.unavailable(null, name, "UNAVAILABLE");
            }
        });
    }

    private void report(List<PlayerStatsResult> results, boolean party) {
        for (int index = 0; index < results.size(); index++) {
            String line = format(results.get(index));
            MyahChat.info(line);
            if (party && config.automation.partyNotifier) sendParty(line, index * 3000L);
        }
    }

    private void sendParty(final String message, long delayMs) {
        executor.scheduler().schedule(new Runnable() {
            @Override public void run() {
                Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                    @Override public void run() {
                        Minecraft minecraft = Minecraft.getMinecraft();
                        if (minecraft.thePlayer != null && config.automation.partyNotifier)
                            dev.myah.chat.LocalChatQueue.send(dev.myah.chat.PartyMessage.command(message),
                                () -> config.automation.partyNotifier, 15000L);
                    }
                });
            }
        }, delayMs, TimeUnit.MILLISECONDS);
    }

    public static String format(PlayerStatsResult result) {
        if (!result.isAvailable()) return result.getName() + ": " + result.getAvailability().toLowerCase(Locale.ROOT);
        return result.getName() + ": " + result.getStars() + " stars | " + decimal(result.getFkdr())
            + " FKDR | " + decimal(result.getKdr()) + " KDR | " + decimal(result.getWlr())
            + " WLR | " + result.getWinstreak() + " WS";
    }

    private static String decimal(double value) { return String.format(Locale.ROOT, "%.2f", value); }
}
