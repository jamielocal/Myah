package dev.myah.alert;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpService;
import dev.myah.api.network.HttpResponse;
import dev.myah.bedwars.BedWarsGameState;
import dev.myah.chat.MyahChat;
import dev.myah.config.MyahConfig;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import dev.myah.player.TrackedPlayer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;

/** Local BedWars player advisories; an alert is a review hint, never a cheating verdict. */
public final class SnipeAlertService {
    private static final long NAME_HISTORY_TTL = 24L * 60L * 60L * 1000L;
    private static final long RECENT_NAME_CHANGE = 3L * 24L * 60L * 60L * 1000L;
    private static final String[] TERMS = {"raven", "snipe", "ass", "cheat", "myau", "chiterl", "yahu"};
    private static final String[] PREFIXES = {"tzi_", "fernan_", "mog_", "nice_", "localts_", "shulker_"};

    private final MyahConfig config;
    private final NotificationManager notifications;
    private final HttpService http;
    private final Set<UUID> alerted = new HashSet<UUID>();
    private final Set<UUID> historyPending = new HashSet<UUID>();
    private final Map<UUID, HistoryEntry> history = new HashMap<UUID, HistoryEntry>();
    private final Map<UUID, TrackedPlayer> currentPlayers = new HashMap<UUID, TrackedPlayer>();
    /** Team colors are fixed for this match; retain the first known assignment per UUID. */
    private final Map<UUID, Integer> gameTeams = new HashMap<UUID, Integer>();
    private int localTeam;
    private Object world;
    private BedWarsGameState state = BedWarsGameState.UNKNOWN;
    private long lastScan;

    public SnipeAlertService(MyahConfig config, NotificationManager notifications, HttpService http) {
        this.config = config;
        this.notifications = notifications;
        this.http = http;
    }

    public void tick(List<TrackedPlayer> players) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.snipeAlert.enabled || minecraft.theWorld == null || minecraft.thePlayer == null
            || state != BedWarsGameState.IN_GAME || System.currentTimeMillis() - lastScan < 1000L) return;
        lastScan = System.currentTimeMillis();
        currentPlayers.clear();
        for (TrackedPlayer player : players) currentPlayers.put(player.getUuid(), player);
        UUID localUuid = minecraft.thePlayer.getUniqueID();
        if (localTeam == 0) {
            localTeam = teamColor(minecraft.getNetHandler() == null ? null
                : minecraft.getNetHandler().getPlayerInfo(localUuid));
            if (localTeam != 0) gameTeams.put(localUuid, localTeam);
        }
        if (localTeam == 0) return; // Without our team color, do not risk alerting teammates.
        Map<Integer, List<TrackedPlayer>> teams = new HashMap<Integer, List<TrackedPlayer>>();
        for (TrackedPlayer player : players) {
            if (player.getUuid().equals(minecraft.thePlayer.getUniqueID())) continue;
            Integer knownTeam = gameTeams.get(player.getUuid());
            if (knownTeam == null && player.getTeamColor() != 0 && player.getTeamColor() != 0xFFD0D0D0) {
                knownTeam = player.getTeamColor();
                gameTeams.put(player.getUuid(), knownTeam);
            }
            int team = knownTeam == null ? 0 : knownTeam;
            if (team != 0 && team != 0xFFD0D0D0) {
                List<TrackedPlayer> members = teams.get(team);
                if (members == null) { members = new ArrayList<TrackedPlayer>(); teams.put(team, members); }
                members.add(player);
            }
            if (localTeam != 0 && localTeam == team) continue;
            List<String> reasons = reasons(player);
            if (config.snipeAlert.nameHistory) {
                HistoryEntry cached = history.get(player.getUuid());
                if (cached != null && System.currentTimeMillis() - cached.checkedAt < NAME_HISTORY_TTL) {
                    if (cached.recentChange) reasons.add("name changed within 3 days");
                } else requestNameHistory(player.getUuid());
            }
            notifyOnce(player, reasons);
        }
        if (config.snipeAlert.teamStats && isFourTeamRoster(teams)) inspectTeamStats(teams, localTeam);
    }

    private List<String> reasons(TrackedPlayer player) {
        List<String> reasons = new ArrayList<String>();
        if (config.snipeAlert.fkdr && player.getStats() != null && player.getStats().isAvailable()
            && player.getStats().getFkdr() >= config.snipeAlert.fkdrThreshold) {
            reasons.add(String.format(Locale.ROOT, "FKDR %.1f", player.getStats().getFkdr()));
        }
        if (config.snipeAlert.nick && player.getStats() != null && player.getStats().isNicked()) reasons.add("nicked");
        if (config.snipeAlert.tags && !player.getFlags().isEmpty()) {
            for (dev.myah.api.flags.PlayerFlag flag : player.getFlags()) {
                String tag = flag.getTag() == null ? "" : flag.getTag().trim();
                if (!tag.isEmpty()) { reasons.add("tag: " + tag); break; }
            }
        }
        if (config.snipeAlert.nameLayout) {
            String name = player.getName() == null ? "" : player.getName().toLowerCase(Locale.ROOT);
            for (String prefix : PREFIXES) if (name.startsWith(prefix)) { reasons.add("name pattern: " + prefix); break; }
            for (String term : TERMS) {
                boolean match = "ass".equals(term)
                    ? java.util.regex.Pattern.compile("(?i)(^|[^a-z0-9])ass([^a-z0-9]|$)").matcher(name).find()
                    : name.contains(term);
                if (match) { reasons.add("name keyword: " + term); break; }
            }
        }
        return reasons;
    }

    private void inspectTeamStats(Map<Integer, List<TrackedPlayer>> teams, int localTeam) {
        // BedWars 4v4v4v4 has exactly four tab-list team colors. Require a near-full roster
        // shape to avoid applying the 4s heuristic to duos, trios, or partial /who responses.
        if (teams.size() != 4) return;
        for (Map.Entry<Integer, List<TrackedPlayer>> entry : teams.entrySet()) {
            List<TrackedPlayer> members = entry.getValue();
            if (members.size() < 3 || members.size() > 4) continue;
            if (localTeam != 0 && localTeam == entry.getKey()) continue;
            int low = 0;
            TrackedPlayer high = null;
            for (TrackedPlayer player : members) {
                if (player.getStats() == null || !player.getStats().isAvailable()) continue;
                int stars = player.getStats().getStars();
                if (stars < 8) low++;
                else if (stars > 8) high = player;
            }
            if (low >= 2 && high != null) notifyOnce(high,
                Collections.singletonList("team has " + low + " accounts under 8 stars"));
        }
    }

    private static boolean isFourTeamRoster(Map<Integer, List<TrackedPlayer>> teams) {
        if (teams.size() != 4) return false;
        for (List<TrackedPlayer> members : teams.values()) if (members.size() < 3 || members.size() > 4) return false;
        return true;
    }

    private void notifyOnce(TrackedPlayer player, List<String> reasons) {
        if (reasons.isEmpty() || !alerted.add(player.getUuid())) return;
        String message = player.getName() + " • " + join(reasons);
        notifications.show("SnipeAlert", message, NotificationType.WARNING, "snipe-alert-" + player.getUuid());
        MyahChat.info("SnipeAlert | " + message);
    }

    private void requestNameHistory(final UUID uuid) {
        synchronized (historyPending) { if (!historyPending.add(uuid)) return; }
        String compact = uuid.toString().replace("-", "");
        http.execute(HttpRequest.get("https://api.mojang.com/user/profiles/" + compact + "/names").timeout(5000).retries(0))
            .thenAccept(response -> {
                boolean recent = response.getStatusCode() == 200 && recentChange(response, System.currentTimeMillis());
                Minecraft.getMinecraft().addScheduledTask(() -> {
                    synchronized (historyPending) { historyPending.remove(uuid); }
                    history.put(uuid, new HistoryEntry(System.currentTimeMillis(), recent));
                    if (recent && config.snipeAlert.enabled && state == BedWarsGameState.IN_GAME) {
                        TrackedPlayer player = currentPlayers.get(uuid);
                        if (player != null) notifyOnce(player, Collections.singletonList("name changed within 3 days"));
                    }
                });
            }).exceptionally(failure -> {
                Minecraft.getMinecraft().addScheduledTask(() -> {
                    synchronized (historyPending) { historyPending.remove(uuid); }
                    history.put(uuid, new HistoryEntry(System.currentTimeMillis(), false));
                });
                return null;
            });
    }

    private static boolean recentChange(HttpResponse response, long now) {
        try {
            JsonArray names = new JsonParser().parse(response.getBody()).getAsJsonArray();
            if (names.size() != 2) return false; // First observed/current name plus exactly one previous name.
            JsonObject previous = names.get(0).getAsJsonObject();
            JsonElement changed = previous.get("changedToAt");
            return changed != null && changed.isJsonPrimitive() && now >= changed.getAsLong()
                && now - changed.getAsLong() <= RECENT_NAME_CHANGE;
        } catch (RuntimeException ignored) { return false; }
    }

    public void updateGame(Object currentWorld, BedWarsGameState next) {
        if (world != currentWorld || next == BedWarsGameState.PRE_GAME && state != next) {
            alerted.clear();
            gameTeams.clear();
            localTeam = 0;
        }
        world = currentWorld; state = next;
    }

    public void clear() { alerted.clear(); history.clear(); historyPending.clear(); gameTeams.clear(); localTeam = 0; world = null; state = BedWarsGameState.UNKNOWN; }

    private static int teamColor(NetworkPlayerInfo info) {
        if (info == null || info.getPlayerTeam() == null) return 0;
        String prefix = info.getPlayerTeam().getColorPrefix();
        if (prefix == null) return 0;
        for (int i = 0; i + 1 < prefix.length(); i++) if (prefix.charAt(i) == '\u00a7') {
            int color = minecraftColor(prefix.charAt(i + 1));
            if (color != 0) return color;
            i++;
        }
        return 0;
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

    private static String join(List<String> values) { StringBuilder out = new StringBuilder(); for (String value : values) { if (out.length() > 0) out.append(", "); out.append(value); } return out.toString(); }
    private static final class HistoryEntry { final long checkedAt; final boolean recentChange; HistoryEntry(long checkedAt, boolean recentChange) { this.checkedAt = checkedAt; this.recentChange = recentChange; } }
}
