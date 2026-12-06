package dev.myah.user;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.network.HttpResponse;
import dev.myah.chat.MyahChat;
import dev.myah.config.CredentialsStore;
import dev.myah.config.MyahConfig;
import dev.myah.core.MyahCore;
import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import dev.myah.notification.NotificationType;
import dev.myah.player.TrackedPlayer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumChatFormatting;

/** Optional authenticated presence. Guests make no requests and see no myah-user markers. */
public final class UserService {
    private static final String TOKEN_KEY = "myah-user-token";
    private static final String USERNAME_KEY = "myah-user-username";
    /** Legacy key cleared on load; passwords are never retained for automatic login. */
    private static final String PASSWORD_KEY = "myah-user-password";
    static final String USER_SERVICE_URL = MyahConfig.USER_SERVICE_URL;
    private static final long PRESENCE_INTERVAL_MS = 45000L;
    private static final long PRESENCE_UPDATE_DELAY_MS = 500L;
    private static final long LOOKUP_INTERVAL_MS = 2000L;
    private static final long RATE_LIMIT_BACKOFF_MS = 60000L;
    private static final int IRC_MAX_MESSAGE_LENGTH = 256;
    private static final int IRC_POLL_LIMIT = 20;
    private static final Pattern LIQUID_PROXY_SERVER = Pattern.compile("^(?:[a-z0-9-]+\\.)*liquidproxy\\.[a-z0-9-]+$");
    /** Minimum spacing between Minecraft-name verifications, and the retry delay after a failure. */
    private static final long VERIFY_SPACING_MS = 60000L;
    private static final long VERIFY_RETRY_MS = 5L * 60000L;
    private final TaskExecutor executor;
    private volatile boolean verifyPending;
    private volatile long verifyBackoffUntil;
    private final LocalUserSocket socket;
    private final CredentialsStore credentials;
    private final MyahConfig config;
    private long lastPresence;
    private long lastLookup;
    private volatile long lookupBackoffUntil;
    private long presenceChangedAt;
    private String pendingPresence = "";
    private String sentPresence = "";
    private CompletableFuture<HttpResponse> presenceRequest = CompletableFuture.completedFuture(null);
    private boolean sendPresenceOnJoin = true;
    private volatile boolean lookupPending;
    /** Rotates through large lobbies 80 names at a time; the server accepts at most 80 per lookup. */
    private int lookupCursor;
    private long lastFriendsLookup;
    private volatile long friendsBackoffUntil;
    private volatile boolean friendsLookupPending;
    private volatile long connectionGeneration;
    private volatile boolean serverConnected;
    private volatile long ircGeneration;
    private int ircFailures;
    private long lastIrcMessageId;
    private boolean ircCursorReady;
    private volatile long ircBackoffUntil;
    private volatile boolean ircStreamActive;
    private volatile long serviceLatencyMs = -1L;
    private volatile Map<String, PresenceProfile> remoteProfiles = Collections.emptyMap();
    private volatile Map<String, FriendPresence> presentFriends = Collections.emptyMap();
    private boolean friendsInitialized;

    public UserService(TaskExecutor executor, CredentialsStore credentials, MyahConfig config) {
        this.executor = executor;
        this.socket = new LocalUserSocket(executor, config.users.serviceUrl == null ? USER_SERVICE_URL : config.users.serviceUrl);
        this.credentials = credentials;
        this.config = config;
    }

    public void setServiceMode(String mode) {
        boolean local = "local".equalsIgnoreCase(mode);
        config.users.serviceMode = local ? "local" : "online";
        config.users.serviceUrl = local ? MyahConfig.LOCAL_USER_SERVICE_URL : USER_SERVICE_URL;
        socket.setEndpoint(config.users.serviceUrl);
        resetConnectionState();
    }

    public void close() { ircGeneration++; socket.closeIrc(); }

    public boolean needsSetup() { return !config.users.setupComplete; }
    public boolean isGuest() { return MyahConfig.USER_MODE_GUEST.equals(config.users.mode); }
    public boolean isSignedIn() { return MyahConfig.USER_MODE_ACCOUNT.equals(config.users.mode) && credentials.get(TOKEN_KEY).isConfigured(); }
    public String authorizationToken() { return isSignedIn() ? credentials.get(TOKEN_KEY).value : ""; }
    public String username() { return isSignedIn() ? config.users.username : ""; }
    public boolean isIrcEnabled() { return isSignedIn() && config.users.ircEnabled; }
    public String role() { return isSignedIn() ? config.users.role : "Guest"; }
    public long serviceLatencyMs() { return serviceLatencyMs; }

    /** Toggles the optional IRC for the signed-in user. */
    public boolean toggleIrc() {
        if (!isSignedIn()) return false;
        config.users.ircEnabled = !config.users.ircEnabled;
        ircGeneration++;
        ircStreamActive = false;
        ircBackoffUntil = 0L;
        ircFailures = 0;
        socket.closeIrc();
        if (config.users.ircEnabled) { lastIrcMessageId = 0L; ircCursorReady = false; }
        return true;
    }

    /** Returns true only when a # chat line was accepted for IRC delivery. */
    public boolean sendIrc(String message) {
        if (!isIrcEnabled() || message == null || message.isEmpty() || message.length() > IRC_MAX_MESSAGE_LENGTH) return false;
        JsonObject body = new JsonObject();
        body.addProperty("message", message);
        final long generation = ircGeneration;
        authorizedPost("/v1/irc-send", body).whenComplete((response, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (generation != ircGeneration || !isIrcEnabled()) return;
                if (failure != null || response == null || response.getStatusCode() != 200) {
                    MyahChat.info("IRC message could not be delivered. Please try again.");
                    if (response != null && response.getStatusCode() == 429) {
                        ircBackoffUntil = System.currentTimeMillis() + RATE_LIMIT_BACKOFF_MS;
                    }
                }
            }));
        return true;
    }

    /** Adds a one-way Myah-user friend; no Minecraft username is required. */
    public CompletableFuture<String> addFriend(String username) {
        if (!isSignedIn()) return failed("Sign in to a myah user account first");
        if (!validUsername(username)) return failed("Myah username must use 3-16 letters, numbers, or underscores");
        JsonObject body = new JsonObject();
        body.addProperty("username", username);
        return authorizedPost("/v1/friends/add", body).thenApply(new Function<HttpResponse, String>() {
            @Override public String apply(HttpResponse response) {
                if (response == null) throw new IllegalArgumentException("User service did not return a response");
                if (response.getStatusCode() != 200) throw new IllegalArgumentException(error(response));
                try {
                    String friend = string(new JsonParser().parse(response.getBody()).getAsJsonObject(), "username");
                    if (!validUsername(friend)) throw new IllegalArgumentException("Server returned an invalid friend response");
                    return friend;
                } catch (IllegalArgumentException exception) { throw exception; }
                catch (Exception exception) { throw new IllegalArgumentException("Server returned an invalid friend response"); }
            }
        });
    }

    /** Lists the signed-in user's friends and their currently published presence. */
    public CompletableFuture<List<FriendPresence>> listFriends() {
        if (!isSignedIn()) return failed("Sign in to a myah user account first");
        return authorizedPost("/v1/friends/list", new JsonObject()).thenApply(new Function<HttpResponse, List<FriendPresence>>() {
            @Override public List<FriendPresence> apply(HttpResponse response) {
                if (response == null || response.getStatusCode() != 200) throw new IllegalArgumentException(response == null ? "User service did not return a response" : error(response));
                return new ArrayList<FriendPresence>(friendPresences(response.getBody()).values());
            }
        });
    }

    public void useGuest() {
        config.users.setupComplete = true;
        config.users.mode = MyahConfig.USER_MODE_GUEST;
        config.users.username = "";
        config.users.role = "";
        config.users.ircEnabled = false;
        credentials.setSecret(TOKEN_KEY, "");
        credentials.setSecret(USERNAME_KEY, "");
        credentials.setSecret(PASSWORD_KEY, "");
        resetConnectionState();
    }

    public void signOut() {
        config.users.setupComplete = true;
        config.users.mode = MyahConfig.USER_MODE_GUEST;
        config.users.username = "";
        config.users.role = "";
        config.users.ircEnabled = false;
        credentials.setSecret(TOKEN_KEY, "");
        credentials.setSecret(USERNAME_KEY, "");
        credentials.setSecret(PASSWORD_KEY, "");
        resetConnectionState();
    }

    /** Leaves the optional presence feature inactive until the user opens it manually. */
    public void dismissUnavailableService() {
        config.users.setupComplete = true;
        config.users.mode = "";
        config.users.username = "";
        config.users.role = "";
        config.users.ircEnabled = false;
        credentials.setSecret(TOKEN_KEY, "");
        credentials.setSecret(USERNAME_KEY, "");
        credentials.setSecret(PASSWORD_KEY, "");
        resetConnectionState();
    }

    public CompletableFuture<SignInResult> register(String username, String password) {
        return authenticate("/v1/register", username, password);
    }

    public CompletableFuture<SignInResult> signIn(String username, String password) {
        return authenticate("/v1/login", username, password);
    }

    public void accept(SignInResult result) {
        boolean wasSignedIn = isSignedIn();
        config.users.setupComplete = true;
        config.users.mode = MyahConfig.USER_MODE_ACCOUNT;
        config.users.username = result.username;
        config.users.role = result.role;
        if (!wasSignedIn) config.users.viewOtherUsers = true;
        credentials.setSecret(TOKEN_KEY, result.token);
        credentials.setSecret(USERNAME_KEY, result.username);
        credentials.setSecret(PASSWORD_KEY, "");
        resetConnectionState();
    }

    public void resumeSignIn() {
        if (!isSignedIn()) return;
        String username = credentials.get(USERNAME_KEY).value;
        if (validUsername(username)) config.users.username = username;
        if (credentials.get(PASSWORD_KEY).isConfigured()) credentials.setSecret(PASSWORD_KEY, "");
    }

    /** Clears old requests and publishes the current display overrides after joining a server. */
    public void onServerConnected() { serverConnected = true; resetConnectionState(false); }

    public void onServerDisconnected() {
        boolean wasConnected = serverConnected;
        serverConnected = false;
        if (wasConnected && isSignedIn()) {
            JsonObject body = new JsonObject();
            body.addProperty("left", true);
            sendPresence(body);
        }
        resetConnectionState(false);
    }

    private void resetConnectionState() { resetConnectionState(true); }

    private void resetConnectionState(boolean resetIrc) {
        connectionGeneration++;
        sendPresenceOnJoin = true;
        lastPresence = 0L;
        lastLookup = 0L;
        lookupBackoffUntil = 0L;
        lookupPending = false;
        remoteProfiles = Collections.emptyMap();
        lastFriendsLookup = 0L;
        friendsBackoffUntil = 0L;
        friendsLookupPending = false;
        presentFriends = Collections.emptyMap();
        friendsInitialized = false;
        if (resetIrc) {
            ircGeneration++;
            ircFailures = 0;
            socket.closeIrc();
            lastIrcMessageId = 0L;
            ircBackoffUntil = 0L;
            ircStreamActive = false;
            ircCursorReady = false;
        }
    }

    public void tick(Collection<TrackedPlayer> players) {
        if (!isSignedIn()) {
            remoteProfiles = Collections.emptyMap();
            clearMarkers(players);
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer == null || !canUseWorldPresence(minecraft.theWorld != null, serverConnected, minecraft.isSingleplayer())) {
            remoteProfiles = Collections.emptyMap();
            clearMarkers(players);
            return;
        }
        long now = System.currentTimeMillis();
        tickIrc(now);
        tickFriends(minecraft, now);
        MyahCore.get().partyAutomation().tick();
        String presence = presenceValue(minecraft);
        if (!presence.equals(pendingPresence)) {
            pendingPresence = presence;
            presenceChangedAt = now;
        }
        if (sendPresenceOnJoin || (!pendingPresence.equals(sentPresence) && now - presenceChangedAt >= PRESENCE_UPDATE_DELAY_MS)
            || now - lastPresence >= PRESENCE_INTERVAL_MS) {
            lastPresence = now;
            sentPresence = pendingPresence;
            sendPresenceOnJoin = false;
            publishPresence(minecraft);
        }
        if (lookupPending || now < lookupBackoffUntil || now - lastLookup < LOOKUP_INTERVAL_MS) return;
        final List<TrackedPlayer> snapshot = new ArrayList<TrackedPlayer>(players);
        List<String> candidates = lookupNames(minecraft, snapshot);
        final Set<String> present = new java.util.HashSet<String>();
        for (String name : candidates) present.add(name.toLowerCase(Locale.ROOT));
        final List<String> batch = rotatingBatch(candidates, lookupCursor, LOOKUP_BATCH);
        lookupCursor = candidates.size() <= LOOKUP_BATCH ? 0 : (lookupCursor + LOOKUP_BATCH) % candidates.size();
        JsonArray names = new JsonArray();
        for (String name : batch) names.add(new com.google.gson.JsonPrimitive(name));
        JsonObject body = new JsonObject();
        body.add("names", names);
        final long lookupGeneration = connectionGeneration;
        lookupPending = true;
        lastLookup = now;
        authorizedPost("/v1/visible-users", body).whenComplete((response, failure) -> {
            if (lookupGeneration != connectionGeneration) return;
            lookupPending = false;
            if (failure != null) {
                MyahLog.warn("Could not retrieve myah-user presence", failure);
                return;
            }
            if (response == null || response.getStatusCode() != 200) {
                if (response != null && response.getStatusCode() == 429) lookupBackoffUntil = System.currentTimeMillis() + RATE_LIMIT_BACKOFF_MS;
                MyahLog.warn("myah-user presence lookup rejected (HTTP " + (response == null ? 0 : response.getStatusCode()) + ')');
                return;
            }
            final Map<String, PresenceProfile> visible = visibleProfiles(response.getBody());
            Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                @Override public void run() {
                    if (lookupGeneration != connectionGeneration) return;
                    if (Minecraft.getMinecraft().thePlayer != null) {
                        visible.remove(Minecraft.getMinecraft().thePlayer.getName().toLowerCase(Locale.ROOT));
                    }
                    Map<String, PresenceProfile> merged = mergeProfiles(remoteProfiles, batch, visible, present);
                    remoteProfiles = merged;
                    applyMarkers(snapshot, merged);
                }
            });
        });
    }

    private String presenceValue(Minecraft minecraft) {
        return minecraft.thePlayer.getName() + '\u0000' + (config.fakers.nickHide ? config.fakers.fakeName : "") + '\u0000'
            + (config.fakers.rankFaker ? config.fakers.displayedRank() : "") + '\u0000'
            + (config.fakers.starFaker ? config.fakers.fakeStars : 0) + '\u0000' + currentServer(minecraft) + '\u0000' + sharedCape() + '\u0000' + sharedWings() + '\u0000' + sharedWingColor();
    }

    private void publishPresence(Minecraft minecraft) {
        JsonObject body = new JsonObject();
        body.addProperty("minecraftName", minecraft.thePlayer.getName());
        body.addProperty("displayName", config.fakers.nickHide ? config.fakers.fakeName : "");
        body.addProperty("rank", config.fakers.rankFaker ? config.fakers.displayedRank() : "");
        body.addProperty("stars", config.fakers.starFaker ? config.fakers.fakeStars : 0);
        body.addProperty("server", currentServer(minecraft));
        body.addProperty("cape", sharedCape());
        body.addProperty("wings", sharedWings());
        body.addProperty("wingColor", sharedWingColor());
        sendPresence(body);
    }

    /** Serializes presence changes so a slow heartbeat cannot overwrite a later disconnect. */
    private synchronized void sendPresence(JsonObject body) {
        final String payload = body.toString();
        final String token = credentials.get(TOKEN_KEY).value;
        final String minecraftName = string(body, "minecraftName");
        presenceRequest = presenceRequest.exceptionally(failure -> null)
            .thenCompose(ignored -> request("/v1/presence", payload, token));
        presenceRequest.whenComplete((response, failure) -> {
            if (failure != null) MyahLog.warn("Could not publish myah-user presence", failure);
            else if (response != null && response.getStatusCode() == 403 && !minecraftName.isEmpty()) {
                // The server only accepts names proven through Mojang; prove it, then republish.
                verifyName(minecraftName);
            } else if (response == null || response.getStatusCode() != 200) {
                MyahLog.warn("myah-user presence update rejected (HTTP " + (response == null ? 0 : response.getStatusCode()) + ')');
            } else {
                try { config.users.role = role(string(new JsonParser().parse(response.getBody()).getAsJsonObject(), "role")); }
                catch (Exception ignored) { }
            }
        });
    }

    /**
     * Proves ownership of {@code minecraftName}: the server issues a one-time server id, this client
     * joins it through Mojang's session service (as when joining any online-mode server), and the
     * server confirms with Mojang's hasJoined. The session token goes only to Mojang, never to myah.
     */
    private void verifyName(final String minecraftName) {
        if (verifyPending || System.currentTimeMillis() < verifyBackoffUntil || !isSignedIn()) return;
        verifyPending = true;
        JsonObject challenge = new JsonObject();
        challenge.addProperty("minecraftName", minecraftName);
        authorizedPost("/v1/name-challenge", challenge).thenCompose(response -> {
            if (response == null || response.getStatusCode() != 200) {
                throw new IllegalStateException("challenge rejected (HTTP " + (response == null ? 0 : response.getStatusCode()) + ')');
            }
            final String serverId = string(new JsonParser().parse(response.getBody()).getAsJsonObject(), "serverId");
            if (!validServerId(serverId)) throw new IllegalStateException("invalid challenge");
            return executor.supply(() -> {
                joinSession(minecraftName, serverId);
                return serverId;
            });
        }).thenCompose(serverId -> {
            JsonObject proof = new JsonObject();
            proof.addProperty("minecraftName", minecraftName);
            proof.addProperty("serverId", serverId);
            return authorizedPost("/v1/name-verify", proof);
        }).whenComplete((response, failure) -> {
            boolean verified = failure == null && response != null && response.getStatusCode() == 200;
            verifyBackoffUntil = System.currentTimeMillis() + (verified ? VERIFY_SPACING_MS : VERIFY_RETRY_MS);
            verifyPending = false;
            if (verified) {
                Minecraft.getMinecraft().addScheduledTask(() -> { sendPresenceOnJoin = true; });
            } else {
                MyahLog.warn("Could not verify the Minecraft name for myah presence"
                    + (response == null ? "" : " (HTTP " + response.getStatusCode() + ')'), failure);
            }
        });
    }

    /** Mojang session join for the active account; runs on the background executor. */
    private static void joinSession(String minecraftName, String serverId) throws Exception {
        Minecraft minecraft = Minecraft.getMinecraft();
        net.minecraft.util.Session session = minecraft.getSession();
        if (session == null || session.getProfile() == null || !minecraftName.equalsIgnoreCase(session.getUsername())) {
            throw new IllegalStateException("The active session does not match the in-game name");
        }
        minecraft.getSessionService().joinServer(session.getProfile(), session.getToken(), serverId);
    }

    static boolean validServerId(String value) { return value != null && value.matches("[0-9a-f]{16,64}"); }

    private String sharedCape() {
        return config.users.shareCosmetics && config.cosmetics.enabled && "Minecraft".equals(config.cosmetics.capeSource)
            ? config.cosmetics.minecraftCape : "";
    }
    private boolean sharedWings() { return config.users.shareCosmetics && config.cosmetics.enabled && config.cosmetics.wings; }
    private String sharedWingColor() { return sharedWings() ? config.cosmetics.wingColor : ""; }

    private void tickFriends(Minecraft minecraft, long now) {
        String server = currentServer(minecraft);
        if (server.isEmpty() || friendsLookupPending || now < friendsBackoffUntil || now - lastFriendsLookup < LOOKUP_INTERVAL_MS) return;
        JsonObject body = new JsonObject();
        body.addProperty("server", server);
        final long friendsGeneration = connectionGeneration;
        friendsLookupPending = true;
        lastFriendsLookup = now;
        authorizedPost("/v1/friends/presence", body).whenComplete((response, failure) -> {
            if (friendsGeneration != connectionGeneration) return;
            friendsLookupPending = false;
            if (failure != null || response == null || response.getStatusCode() != 200) {
                friendsBackoffUntil = System.currentTimeMillis() + RATE_LIMIT_BACKOFF_MS;
                return;
            }
            final Map<String, FriendPresence> visible = friendPresences(response.getBody());
            Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                @Override public void run() {
                    if (friendsGeneration != connectionGeneration) return;
                    MyahCore.get().partyAutomation().updateFriends(visible.values());
                    if (friendsInitialized) for (Map.Entry<String, FriendPresence> entry : visible.entrySet()) {
                        if (presentFriends.containsKey(entry.getKey())) continue;
                        FriendPresence friend = entry.getValue();
                        MyahCore.get().notifications().show("Friend joined", friend.username + " joined as " + friend.minecraftName,
                            NotificationType.INFO, "friend-joined-" + friend.username);
                        MyahChat.friendJoined(friend.username, friend.minecraftName);
                        MyahCore.get().partyAutomation().onFriendJoined(friend);
                    }
                    presentFriends = visible;
                    friendsInitialized = true;
                }
            });
        });
    }

    private void tickIrc(long now) {
        if (!isIrcEnabled() || ircStreamActive || now < ircBackoffUntil) return;
        final long generation = ircGeneration;
        final long cursor = ircCursorReady ? lastIrcMessageId : -1L;
        ircStreamActive = true;
        socket.subscribeIrc(authorizationToken(), cursor, response -> {
            final IrcBatch batch = response.getStatusCode() == 200 ? parseIrcBatch(response.getBody(), 0L) : null;
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (generation != ircGeneration || !isIrcEnabled()) return;
                if (batch == null || !batch.valid) {
                    socket.closeIrc();
                    ircStreamActive = false;
                    ircBackoffUntil = System.currentTimeMillis() + RATE_LIMIT_BACKOFF_MS;
                    return;
                }
                ircFailures = 0;
                ircBackoffUntil = 0L;
                if (!ircCursorReady) {
                    lastIrcMessageId = batch.latest;
                    ircCursorReady = true;
                    return;
                }
                for (IrcMessage message : batch.messages) {
                    if (message.id > lastIrcMessageId) {
                        MyahChat.irc(message.username, message.uid, message.message);
                        lastIrcMessageId = message.id;
                    }
                }
            });
        }, failure -> Minecraft.getMinecraft().addScheduledTask(() -> {
            if (generation != ircGeneration) return;
            ircStreamActive = false;
            ircFailures = Math.min(ircFailures + 1, 6);
            ircBackoffUntil = Math.max(ircBackoffUntil, System.currentTimeMillis()
                + Math.min(30000L, 1000L << (ircFailures - 1)));
        }));
    }

    /** Uses the tab list because it includes players outside the world-render distance. */
    private static List<String> lookupNames(Minecraft minecraft, Collection<TrackedPlayer> trackedPlayers) {
        Set<String> loadedNames = new LinkedHashSet<String>();
        List<String> worldNames = new ArrayList<String>();
        if (minecraft.theWorld != null) {
            for (Object value : minecraft.theWorld.playerEntities) {
                if (value instanceof EntityPlayer) {
                    // Hypixel lobby NPCs are player entities with version-2 UUIDs; real accounts use version 4.
                    if (((EntityPlayer) value).getUniqueID() != null && ((EntityPlayer) value).getUniqueID().version() == 2) continue;
                    String name = ((EntityPlayer) value).getName();
                    loadedNames.add(name.toLowerCase(Locale.ROOT));
                    worldNames.add(name);
                }
            }
        }
        List<String> tabNames = new ArrayList<String>();
        if (minecraft.getNetHandler() != null) {
            for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
                String name = info.getGameProfile() == null ? "" : info.getGameProfile().getName();
                boolean loadedPlayer = name != null && loadedNames.contains(name.toLowerCase(Locale.ROOT));
                if (usableTabPlayer(name, loadedPlayer, info.getResponseTime())) {
                    tabNames.add(name);
                }
            }
        }
        List<String> trackedNames = new ArrayList<String>();
        for (TrackedPlayer player : trackedPlayers) {
            trackedNames.add(player.getName());
        }
        return presenceLookupNames(worldNames, tabNames, trackedNames, LOOKUP_CANDIDATES);
    }

    static final int LOOKUP_BATCH = 80;
    private static final int LOOKUP_CANDIDATES = 400;

    /** Up to {@code max} names starting at {@code cursor}, wrapping, so every player is eventually queried. */
    static List<String> rotatingBatch(List<String> names, int cursor, int max) {
        if (names.size() <= max) return new ArrayList<String>(names);
        List<String> batch = new ArrayList<String>(max);
        int start = Math.floorMod(cursor, names.size());
        for (int index = 0; index < max; index++) batch.add(names.get((start + index) % names.size()));
        return batch;
    }

    /**
     * Keeps profiles learned from earlier pages, replaces the queried page with the server's answer,
     * and forgets players who are no longer in the world or tab list.
     */
    static Map<String, PresenceProfile> mergeProfiles(Map<String, PresenceProfile> previous, Collection<String> queried,
                                                      Map<String, PresenceProfile> answered, Set<String> present) {
        Map<String, PresenceProfile> merged = new HashMap<String, PresenceProfile>(previous);
        for (String name : queried) merged.remove(name.toLowerCase(Locale.ROOT));
        merged.putAll(answered);
        merged.keySet().retainAll(present);
        return merged;
    }

    /** Visible world players take priority over a game-specific overlay roster. */
    static List<String> presenceLookupNames(Collection<String> world, Collection<String> tab, Collection<String> tracked) {
        return presenceLookupNames(world, tab, tracked, LOOKUP_BATCH);
    }

    static List<String> presenceLookupNames(Collection<String> world, Collection<String> tab, Collection<String> tracked, int limit) {
        Map<String, String> names = new java.util.LinkedHashMap<String, String>();
        for (Collection<String> group : java.util.Arrays.asList(world, tab, tracked)) {
            for (String name : group) {
                if (validMinecraftName(name)) {
                    names.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
                }
                if (names.size() == limit) {
                    return new ArrayList<String>(names.values());
                }
            }
        }
        return new ArrayList<String>(names.values());
    }

    static boolean canUseWorldPresence(boolean hasWorld, boolean connected, boolean singleplayer) {
        return hasWorld && (connected || singleplayer);
    }

    private static String currentServer(Minecraft minecraft) {
        if (minecraft.isSingleplayer()) {
            return "";
        }
        ServerData server = minecraft.getCurrentServerData();
        return server == null ? "" : normalizeServerAddress(server.serverIP);
    }

    static String normalizeServerAddress(String address) {
        String server = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
        int separator = server.lastIndexOf(':');
        String host = separator > 0 && server.indexOf(':') == separator && server.substring(separator + 1).matches("\\d{1,5}")
            ? server.substring(0, separator) : server;
        return "hypixel.net".equals(host) || host.endsWith(".hypixel.net") || LIQUID_PROXY_SERVER.matcher(host).matches() ? "hypixel.net" : server;
    }

    /** Zero-ping tab-only entries are normally server NPCs or bots, so do not query them. */
    static boolean usableTabPlayer(String name, boolean loadedPlayer, int responseTime) {
        return validMinecraftName(name) && (loadedPlayer || responseTime > 0);
    }

    private CompletableFuture<SignInResult> authenticate(String path, String username, String password) {
        if (!validUsername(username)) return failed("Username must use 3-16 letters, numbers, or underscores");
        if (!validPassword(password)) return failed("Password must be 12-128 characters");
        JsonObject body = new JsonObject();
        body.addProperty("username", username);
        body.addProperty("password", password);
        return request(path, body.toString(), "")
            .thenApply(new Function<HttpResponse, SignInResult>() {
                @Override public SignInResult apply(HttpResponse response) {
                    if (response.getStatusCode() != 200 && response.getStatusCode() != 201) throw new IllegalArgumentException(error(response));
                    try {
                        JsonObject value = new JsonParser().parse(response.getBody()).getAsJsonObject();
                        String token = string(value, "token");
                        String returnedName = string(value, "username");
                        if (token.length() < 32 || !validUsername(returnedName)) throw new IllegalArgumentException("Server returned an invalid sign-in response");
                        return new SignInResult(returnedName, token, role(string(value, "role")));
                    } catch (IllegalArgumentException exception) { throw exception; }
                    catch (Exception exception) { throw new IllegalArgumentException("Server returned an invalid sign-in response"); }
                }
            }).whenComplete((result, failure) -> {
                if (failure != null) MyahLog.enableDebugForFailure(config, "Myah user authentication", failure);
            });
    }

    private CompletableFuture<HttpResponse> authorizedPost(String path, JsonObject body) {
        return request(path, body.toString(), credentials.get(TOKEN_KEY).value);
    }

    private CompletableFuture<HttpResponse> request(String path, String body, String token) {
        return socket.request(path, body, token).thenApply(new Function<HttpResponse, HttpResponse>() {
            @Override public HttpResponse apply(HttpResponse response) {
                if (response != null) serviceLatencyMs = response.getLatencyMs();
                return response;
            }
        });
    }

    /** Returns the locally displayed identity for a currently visible myah user. */
    public PresenceProfile remoteProfile(String minecraftName) {
        if (!config.users.viewOtherUsers || minecraftName == null) {
            return null;
        }
        return remoteProfiles.get(minecraftName.toLowerCase(Locale.ROOT));
    }

    public boolean hasRemoteProfiles() { return !remoteProfiles.isEmpty(); }

    public String remoteDisplayName(String minecraftName, String fallback) {
        PresenceProfile profile = remoteProfile(minecraftName);
        return profile == null ? fallback : replaceRemoteIdentity(fallback, minecraftName, profile, true, config.users.showUsernames);
    }

    /** Applies other myah users' local display replacements to received chat and party output. */
    public String rewriteRemoteText(String text) {
        if (!config.users.viewOtherUsers) return text;
        String result = text;
        for (Map.Entry<String, PresenceProfile> entry : remoteProfiles.entrySet()) {
            result = replaceRemoteIdentity(result, entry.getKey(), entry.getValue(), true, config.users.showUsernames);
        }
        return result;
    }

    static String formatProfile(PresenceProfile profile, String fallback) {
        String name = profile.displayName.isEmpty() ? fallback : profile.displayName;
        if (!profile.username.isEmpty()) name += " (" + profile.username + ')';
        return profile.rank.isEmpty() ? name : "[" + profile.rank + "] " + name;
    }

    static boolean isPartyText(String text) {
        String plain = EnumChatFormatting.getTextWithoutFormattingCodes(text == null ? "" : text).trim().toLowerCase(Locale.ROOT);
        return plain.startsWith("party >") || plain.startsWith("party members") || plain.startsWith("party leader")
            || plain.startsWith("party moderators") || plain.startsWith("party officers");
    }

    static String replaceRemoteIdentity(String text, String minecraftName, PresenceProfile profile) {
        return replaceRemoteIdentity(text, minecraftName, profile, true, true);
    }

    static String replaceRemoteIdentity(String text, String minecraftName, PresenceProfile profile, boolean showUsername) {
        return replaceRemoteIdentity(text, minecraftName, profile, true, showUsername);
    }

    private static String replaceRemoteIdentity(String text, String minecraftName, PresenceProfile profile, boolean forceDisplay, boolean showUsername) {
        if (text == null || minecraftName == null || profile == null) return text;
        String formatting = "(?:\u00a7[0-9A-FK-ORa-fk-or])*";
        String transformed = text;
        if (profile.stars > 0) transformed = replaceStars(transformed, minecraftName, profile.stars, formatting);
        if (!profile.rank.isEmpty()) transformed = replaceRank(transformed, minecraftName, profile.rank, formatting);
        Pattern identity = Pattern.compile("(?i)(?<![A-Za-z0-9_])" + Pattern.quote(minecraftName) + "(?![A-Za-z0-9_])");
        Matcher matcher = identity.matcher(transformed);
        int body = messageBodyStart(transformed);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            if (showUsername && !profile.username.isEmpty()
                && transformed.startsWith(" (" + profile.username + ')', matcher.end())) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            boolean display = forceDisplay || isDisplayIdentity(transformed, matcher.start(), matcher.end());
            // Each occurrence (sender, mention, kill feed...) gets the faked rank unless one already precedes it.
            boolean rankBefore = rankPrecedes(transformed.substring(Math.max(0, matcher.start() - 48), matcher.start()), profile.rank);
            // A plain mention inside a message body ("hello notmynick") shows only the NickHide name.
            boolean mention = body >= 0 && matcher.start() >= body && !rankBefore;
            String replacement = display && !mention ? displayName(profile, minecraftName, !rankBefore, showUsername) : nickHideName(profile, minecraftName);
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String replaceStars(String text, String minecraftName, int stars, String formatting) {
        Pattern star = Pattern.compile(formatting + "\\[(?:" + formatting + "\\d){1,4}" + formatting + "[\u272b\u272a]" + formatting + "\\]");
        Matcher matcher = star.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String suffix = EnumChatFormatting.getTextWithoutFormattingCodes(text.substring(matcher.end(), Math.min(text.length(), matcher.end() + 80)));
            if (suffix.matches("^\\s*(?:\\[[^\\]]+\\]\\s*)*" + Pattern.quote(minecraftName) + "(?![A-Za-z0-9_]).*")) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(coloredStar(stars)));
            }
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String replaceRank(String text, String minecraftName, String rank, String formatting) {
        Pattern rankedName = Pattern.compile("(?i)(" + formatting + "\\[([^\\]]+)\\]" + formatting + "\\s*)(?="
            + Pattern.quote(minecraftName) + "(?![A-Za-z0-9_]))");
        Matcher matcher = rankedName.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            if (supportedRank(matcher.group(2))) matcher.appendReplacement(result, Matcher.quoteReplacement(coloredRank(rank)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /** The first ": " (colour codes allowed around it) separates a chat sender from the message body. */
    private static final Pattern MESSAGE_SEPARATOR = Pattern.compile(":(?:\\u00a7[0-9A-FK-ORa-fk-or])*\\s");

    /** Index where the message body starts, or -1 for lines without a sender separator. */
    static int messageBodyStart(String text) {
        Matcher matcher = MESSAGE_SEPARATOR.matcher(text);
        return matcher.find() ? matcher.end() : -1;
    }

    private static final Pattern TRAILING_RANK = Pattern.compile("\\[([^\\]]+)\\]\\s*$");

    /** True when the text right before a name already ends in a rank bracket (real, or this user's custom rank). */
    static boolean rankPrecedes(String before, String rank) {
        Matcher matcher = TRAILING_RANK.matcher(EnumChatFormatting.getTextWithoutFormattingCodes(before));
        if (!matcher.find()) return false;
        String found = matcher.group(1).trim();
        return supportedRank(found) || found.equals(rank);
    }

    private static String displayName(PresenceProfile profile, String minecraftName, boolean includeRank, boolean showUsername) {
        String name = profile.displayName.isEmpty() ? minecraftName : profile.displayName;
        if (showUsername && !profile.username.isEmpty()) name += " (" + profile.username + ')';
        return includeRank && !profile.rank.isEmpty() ? coloredRank(profile.rank) + name : name;
    }

    private static String nickHideName(PresenceProfile profile, String minecraftName) {
        return profile.displayName.isEmpty() ? minecraftName : profile.displayName;
    }

    private static boolean isDisplayIdentity(String text, int start, int end) {
        String before = EnumChatFormatting.getTextWithoutFormattingCodes(text.substring(Math.max(0, start - 80), start));
        String after = EnumChatFormatting.getTextWithoutFormattingCodes(text.substring(end, Math.min(text.length(), end + 8)));
        Matcher rank = Pattern.compile("\\[([^\\]]+)\\]\\s*$").matcher(before);
        if (rank.find() && supportedRank(rank.group(1))) return true;
        if (before.matches("(?i).*(?:1st|2nd|3rd)\\s+killer\\s*-\\s*$")) return true;
        return before.matches(".*\\[\\d{1,4}[\u272b\u272a]\\]\\s*(?:\\[[^\\]]+\\]\\s*)*$") || after.startsWith(":");
    }

    private static boolean supportedRank(String value) {
        String rank = EnumChatFormatting.getTextWithoutFormattingCodes(value).trim().toUpperCase(Locale.ROOT);
        return "VIP".equals(rank) || "VIP+".equals(rank) || "MVP".equals(rank) || "MVP+".equals(rank)
            || "MVP++".equals(rank) || "YOUTUBE".equals(rank) || "STAFF".equals(rank) || "OWNER".equals(rank) || "ADMIN".equals(rank)
            || "MOD".equals(rank) || "HELPER".equals(rank) || "GM".equals(rank) || "ዞ".equals(rank);
    }

    private static String coloredRank(String rank) {
        if ("VIP".equals(rank)) return "\u00a7a[VIP] ";
        if ("VIP+".equals(rank)) return "\u00a7a[VIP\u00a76+\u00a7a] ";
        if ("MVP".equals(rank)) return "\u00a7b[MVP] ";
        if ("MVP++".equals(rank)) return "\u00a76[MVP\u00a7c++\u00a76] ";
        if ("YOUTUBE".equals(rank)) return "\u00a7c[\u00a7fYOUTUBE\u00a7c] ";
        if ("STAFF".equals(rank)) return "\u00a7c[\u00a7eዞ\u00a7c] ";
        if ("MVP+".equals(rank)) return "\u00a7b[MVP\u00a7c+\u00a7b] ";
        return "\u00a7d[" + rank + "\u00a7d] ";
    }

    private static String coloredStar(int stars) {
        int value = Math.max(1, Math.min(1000, stars));
        String color;
        switch (value / 100) {
            case 1: color = "\u00a7f"; break;
            case 2: color = "\u00a76"; break;
            case 3: color = "\u00a7b"; break;
            case 4: color = "\u00a72"; break;
            case 5: color = "\u00a73"; break;
            case 6: color = "\u00a74"; break;
            case 7: color = "\u00a7d"; break;
            case 8: color = "\u00a79"; break;
            case 9: color = "\u00a75"; break;
            default: color = "\u00a77"; break;
        }
        return color + "[" + value + "\u272b]";
    }

    static Map<String, PresenceProfile> visibleProfiles(String body) {
        Map<String, PresenceProfile> profiles = new HashMap<String, PresenceProfile>();
        try {
            JsonObject object = new JsonParser().parse(body).getAsJsonObject();
            JsonElement users = object.get("users");
            if (users == null || !users.isJsonArray()) return profiles;
            for (JsonElement value : users.getAsJsonArray()) {
                if (!value.isJsonObject()) continue;
                JsonObject user = value.getAsJsonObject();
                String minecraftName = string(user, "minecraftName");
                String displayName = string(user, "displayName");
                String rank = string(user, "rank");
                String username = string(user, "username");
                int stars = integer(user, "stars");
                String cape = string(user, "cape");
                boolean wings = booleanValue(user, "wings");
                String wingColor = string(user, "wingColor");
                if (validMinecraftName(minecraftName) && (displayName.isEmpty() || validMinecraftName(displayName)) && validRank(rank)
                    && validUsername(username) && validStars(stars) && (cape.isEmpty() || cape.matches("[a-z0-9]{6,16}")) && (!wings || wingColor.matches("[0-9A-Fa-f]{6}"))) {
                    profiles.put(minecraftName.toLowerCase(Locale.ROOT), new PresenceProfile(displayName, rank, username, stars, cape, wings, wingColor));
                }
            }
        } catch (Exception ignored) { }
        return profiles;
    }

    static List<IrcMessage> ircMessages(String body) { return parseIrcBatch(body, 0L).messages; }

    static long ircCursor(String body, long fallback) { return parseIrcBatch(body, fallback).latest; }

    /** One parse per response; ordered IDs prevent duplicates and out-of-order cursor skips. */
    static IrcBatch parseIrcBatch(String body, long fallback) {
        java.util.SortedMap<Long, IrcMessage> messages = new java.util.TreeMap<Long, IrcMessage>();
        long latest = fallback;
        boolean valid = false;
        try {
            JsonObject object = new JsonParser().parse(body).getAsJsonObject();
            latest = positiveLong(object, "latest", fallback, true);
            JsonElement values = object.get("messages");
            valid = positiveLong(object, "latest", -1L, true) >= 0L && values != null && values.isJsonArray();
            if (values != null && values.isJsonArray()) for (JsonElement value : values.getAsJsonArray()) {
                if (!value.isJsonObject()) continue;
                try {
                    JsonObject message = value.getAsJsonObject();
                    long id = positiveLong(message, "id", 0L, false);
                    long uid = positiveLong(message, "uid", 0L, false);
                    String username = string(message, "username");
                    String text = string(message, "message");
                    if (id > 0 && validUsername(username) && !text.isEmpty() && text.length() <= IRC_MAX_MESSAGE_LENGTH) {
                        messages.put(id, new IrcMessage(id, uid, username, text));
                    }
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
        List<IrcMessage> ordered = new ArrayList<IrcMessage>(messages.values());
        if (ordered.size() > IRC_POLL_LIMIT) ordered = new ArrayList<IrcMessage>(ordered.subList(0, IRC_POLL_LIMIT));
        return new IrcBatch(latest, ordered, valid);
    }

    private static long positiveLong(JsonObject object, String key, long fallback, boolean allowZero) {
        try {
            JsonElement element = object.get(key);
            if (element == null || !element.isJsonPrimitive()) return fallback;
            String text = element.getAsString();
            if (!text.matches("[0-9]{1,19}")) return fallback;
            long value = Long.parseLong(text);
            return value > 0 || allowZero && value == 0 ? value : fallback;
        } catch (Exception ignored) { return fallback; }
    }

    static final class IrcBatch {
        final long latest;
        final List<IrcMessage> messages;
        final boolean valid;
        IrcBatch(long latest, List<IrcMessage> messages, boolean valid) {
            this.latest = latest; this.messages = messages; this.valid = valid;
        }
    }

    static Map<String, FriendPresence> friendPresences(String body) {
        Map<String, FriendPresence> friends = new HashMap<String, FriendPresence>();
        try {
            JsonObject object = new JsonParser().parse(body).getAsJsonObject();
            JsonElement values = object.get("friends");
            if (values == null || !values.isJsonArray()) return friends;
            for (JsonElement value : values.getAsJsonArray()) {
                if (!value.isJsonObject()) continue;
                JsonObject friend = value.getAsJsonObject();
                String username = string(friend, "username");
                String minecraftName = string(friend, "minecraftName");
                String server = string(friend, "server");
                if (validUsername(username) && (minecraftName.isEmpty() || validMinecraftName(minecraftName)) && server.length() <= 255) {
                    friends.put(username.toLowerCase(Locale.ROOT), new FriendPresence(username, minecraftName, server));
                }
            }
        } catch (Exception ignored) { }
        return friends;
    }

    private static void applyMarkers(Collection<TrackedPlayer> players, Map<String, PresenceProfile> visible) {
        for (TrackedPlayer player : players) {
            PresenceProfile profile = visible.get(player.getName().toLowerCase(Locale.ROOT));
            player.setMyahUser(profile != null);
            player.setMyahProfile(profile == null ? "" : profile.displayName, profile == null ? "" : profile.rank,
                profile == null ? "" : profile.username, profile == null ? 0 : profile.stars, profile == null ? "" : profile.cape,
                profile != null && profile.wings, profile == null ? "" : profile.wingColor);
        }
    }

    private static void clearMarkers(Collection<TrackedPlayer> players) {
        for (TrackedPlayer player : players) { player.setMyahUser(false); player.setMyahProfile("", "", "", 0); }
    }

    static boolean validUsername(String value) { return value != null && value.matches("[A-Za-z0-9_]{3,16}"); }
    static String role(String value) { return "Admin".equals(value) ? "Admin" : "User"; }
    static boolean validPassword(String value) { return value != null && value.length() >= 12 && value.length() <= 128; }
    public static boolean unavailable(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) if (cause instanceof IOException) return true;
        return false;
    }
    private static boolean validMinecraftName(String value) { return value != null && value.matches("[A-Za-z0-9_]{1,16}"); }
    private static boolean validRank(String value) {
        return value != null && (value.isEmpty() || MyahConfig.validCustomRank(value)
            || (MyahConfig.SUPPORTED_FAKE_RANKS.contains(value) && !MyahConfig.FAKE_RANK_CUSTOM.equals(value)));
    }
    private static boolean validStars(int value) { return value >= 0 && value <= 1000; }
    private static String string(JsonObject value, String key) { return value.has(key) && value.get(key).isJsonPrimitive() ? value.get(key).getAsString() : ""; }
    private static int integer(JsonObject value, String key) {
        try { return value.has(key) && value.get(key).isJsonPrimitive() ? value.get(key).getAsInt() : 0; }
        catch (Exception ignored) { return -1; }
    }
    private static boolean booleanValue(JsonObject value, String key) { try { return value.has(key) && value.get(key).isJsonPrimitive() && value.get(key).getAsBoolean(); } catch (Exception ignored) { return false; } }
    static String error(HttpResponse response) { return response.getStatusCode() == 401 ? "Invalid username or password" : response.getStatusCode() == 409 ? "Username is unavailable" : "User service rejected the request (HTTP " + response.getStatusCode() + ')'; }
    private static <T> CompletableFuture<T> failed(String message) { CompletableFuture<T> result = new CompletableFuture<T>(); result.completeExceptionally(new IllegalArgumentException(message)); return result; }

    public static final class SignInResult {
        private final String username;
        private final String token;
        private final String role;
        private SignInResult(String username, String token, String role) { this.username = username; this.token = token; this.role = role; }
    }

    public static final class PresenceProfile {
        final String displayName;
        final String rank;
        final String username;
        final int stars;
        final String cape;
        final boolean wings;
        final String wingColor;
        public String getCape() { return cape; }
        public String getRank() { return rank; }
        public int getStars() { return stars; }
        public boolean hasWings() { return wings; }
        public String getWingColor() { return wingColor; }
        private PresenceProfile(String displayName, String rank, String username, int stars) { this(displayName, rank, username, stars, ""); }
        private PresenceProfile(String displayName, String rank, String username, int stars, String cape) { this(displayName, rank, username, stars, cape, false, ""); }
        private PresenceProfile(String displayName, String rank, String username, int stars, String cape, boolean wings, String wingColor) {
            this.displayName = displayName;
            this.rank = rank;
            this.username = username;
            this.stars = stars;
            this.cape = cape;
            this.wings = wings;
            this.wingColor = wingColor;
        }
    }

    static final class IrcMessage {
        final long id;
        final long uid;
        final String username;
        final String message;
        private IrcMessage(long id, long uid, String username, String message) {
            this.id = id; this.uid = uid; this.username = username; this.message = message;
        }
    }

    public static final class FriendPresence {
        final String username;
        final String minecraftName;
        final String server;
        private FriendPresence(String username, String minecraftName, String server) { this.username = username; this.minecraftName = minecraftName; this.server = server; }
        public String getUsername() { return username; }
        public String getMinecraftName() { return minecraftName; }
        public String getServer() { return server; }
    }
}
