package dev.myah.lib;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.net.ssl.SSLSocketFactory;

/**
 * Client for the myah service: accounts, presence, other myah users, friends, chat, and BedWars stats.
 *
 * <p>Every call is asynchronous and completes on a library thread, never on a game thread; hop back to your
 * client thread before touching the game. Failures complete the future with a {@link MyahException}.
 * The library stores nothing on disk: persist the {@link Account} token yourself and restore it with
 * {@link #useAccount}.
 */
public final class MyahClient implements AutoCloseable {
    public static final String DEFAULT_URL = "wss://myah.novoline.lol/v1/socket";
    private static final int LOOKUP_BATCH = 80;
    private static final long PRESENCE_REFRESH_MS = 45000L;
    // The stats service only answers clients that identify like the myah mod.
    private static final String STATS_USER_AGENT = "myah/1.0 (Minecraft Forge 1.8.9)";

    private final Transport transport;
    private final String httpBase;
    private final String installId;
    private final String clientVersion;
    private final String client;
    private final SSLSocketFactory sslSocketFactory;
    private PartnerSession partnerSession;
    private final ExecutorService io;
    private final ScheduledExecutorService timer;
    private final List<AutoCloseable> open = new ArrayList<AutoCloseable>();
    private volatile String token = "";
    private volatile String username = "";
    private volatile String guestToken = "";

    private MyahClient(Builder builder) {
        URI url = URI.create(builder.url);
        this.transport = new Transport(url, builder.sslSocketFactory);
        this.httpBase = ("wss".equalsIgnoreCase(url.getScheme()) ? "https://" : "http://") + url.getAuthority();
        this.installId = builder.installId;
        this.clientVersion = builder.clientVersion;
        this.client = builder.client;
        this.sslSocketFactory = builder.sslSocketFactory;
        ThreadFactory daemons = task -> {
            Thread thread = new Thread(task, "myah-lib");
            thread.setDaemon(true);
            return thread;
        };
        this.io = Executors.newFixedThreadPool(4, daemons);
        this.timer = Executors.newSingleThreadScheduledExecutor(daemons);
    }

    /** {@code clientName} is your program's name; the service records it for each account. */
    public static MyahClient create(String clientName) { return builder(clientName).build(); }
    public static Builder builder(String clientName) { return new Builder(clientName); }
    public String clientName() { return client; }

    // ---- account ---------------------------------------------------------------------------------

    public CompletableFuture<Account> register(String name, String password) { return authenticate("/v1/register", name, password); }

    public CompletableFuture<Account> login(String name, String password) { return authenticate("/v1/login", name, password); }

    /**
     * Signs in with a ticket your own backend signed for its user (see docs/partner-login.md). The token
     * lasts {@link Account#expiresIn} seconds; {@link #keepPartnerSession} renews it for you.
     */
    public CompletableFuture<Account> loginWithTicket(String ticket) {
        return exchangeTicket(ticket).thenApply(account -> {
            useAccount(account.token, account.username);
            return account;
        });
    }

    CompletableFuture<Account> exchangeTicket(String ticket) {
        JsonObject body = new JsonObject();
        body.addProperty("ticket", ticket);
        return async(() -> {
            JsonObject value = call("/v1/partner-login", body, "");
            Account account = new Account(Json.string(value, "token"), Json.string(value, "username"), Json.string(value, "role"),
                Json.integer(value, "expiresIn", 0));
            return account;
        });
    }

    /**
     * Signs in through your client's own accounts and stays signed in. {@code ticketSource} asks your
     * backend for a fresh ticket; it runs on a library thread and may block. It is called now, again before
     * each token expires, and once a minute after a failure. Close to stop renewing.
     */
    public synchronized AutoCloseable keepPartnerSession(Callable<String> ticketSource, Consumer<Account> onSignIn, Consumer<Throwable> onError) {
        signOut();
        PartnerSession session = new PartnerSession(this, ticketSource, onSignIn, onError, io, timer);
        partnerSession = session;
        session.start();
        return track(session);
    }

    /** Restores a previously saved sign-in without contacting the server. */
    public synchronized void useAccount(String savedToken, String savedUsername) {
        if (partnerSession != null) { partnerSession.cancel(); partnerSession = null; }
        token = savedToken == null ? "" : savedToken;
        username = savedUsername == null ? "" : savedUsername;
    }

    public void signOut() { useAccount("", ""); }
    public boolean isSignedIn() { return !token.isEmpty(); }
    public String username() { return username; }

    synchronized boolean acceptPartnerSession(PartnerSession session, Account account) {
        if (partnerSession != session || session.isClosed()) return false;
        token = account.token; username = account.username;
        return true;
    }

    synchronized void releasePartnerSession(PartnerSession session) {
        session.cancel();
        if (partnerSession == session) partnerSession = null;
    }

    private CompletableFuture<Account> authenticate(String path, String name, String password) {
        JsonObject body = new JsonObject();
        body.addProperty("username", name);
        body.addProperty("password", password);
        body.addProperty("client", client);
        return async(() -> {
            JsonObject value = call(path, body, "");
            Account account = new Account(Json.string(value, "token"), Json.string(value, "username"), Json.string(value, "role"));
            useAccount(account.token, account.username);
            return account;
        });
    }

    // ---- presence --------------------------------------------------------------------------------

    /**
     * Publishes how you want other myah users to see you; the server keeps it for two minutes. The first
     * publish for a Minecraft name needs {@code session} to prove you own it.
     */
    public CompletableFuture<Void> publish(Presence presence, MinecraftSession session) {
        return async(() -> {
            JsonObject body = presence.toJson();
            body.addProperty("client", client);
            try {
                call("/v1/presence", body, requireToken());
            } catch (MyahException rejected) {
                if (rejected.status() != 403 || session == null) throw rejected;
                verify(presence.minecraftName(), session);
                call("/v1/presence", body, requireToken());
            }
            return null;
        });
    }

    /** Removes your presence immediately (call when leaving a server). */
    public CompletableFuture<Void> leave() {
        JsonObject body = new JsonObject();
        body.addProperty("left", true);
        String departingToken = token;
        return async(() -> {
            if (departingToken.isEmpty()) throw new MyahException(401, "Sign in first");
            call("/v1/presence", body, departingToken);
            return null;
        });
    }

    /**
     * Keeps your presence up to date: {@code current} is polled every two seconds and published when it
     * changes, and at least every 45 seconds. Return null while you are not on a server. Close to stop.
     */
    public AutoCloseable keepPresence(Supplier<Presence> current, MinecraftSession session, Consumer<Throwable> onError) {
        final String[] sent = {""};
        final long[] sentAt = {0L};
        final CompletableFuture<?>[] pending = {CompletableFuture.completedFuture(null)};
        ScheduledFuture<?> task = timer.scheduleWithFixedDelay(() -> {
            try {
                Presence presence = current.get();
                // Forget what was sent while away, so rejoining publishes at once (leave() removed it).
                if (presence == null || !isSignedIn()) { sent[0] = ""; return; }
                if (!pending[0].isDone()) return;
                String value = presence.toJson().toString();
                long now = System.currentTimeMillis();
                if (value.equals(sent[0]) && now - sentAt[0] < PRESENCE_REFRESH_MS) return;
                sent[0] = value;
                sentAt[0] = now;
                pending[0] = publish(presence, session).whenComplete((ignored, failure) -> {
                    if (failure != null && onError != null) onError.accept(unwrap(failure));
                });
            } catch (RuntimeException failure) {
                if (onError != null) onError.accept(failure);
            }
        }, 0L, 2L, TimeUnit.SECONDS);
        return track(() -> task.cancel(false));
    }

    private void verify(String minecraftName, MinecraftSession session) throws Exception {
        JsonObject request = new JsonObject();
        request.addProperty("minecraftName", minecraftName);
        String serverId = Json.string(call("/v1/name-challenge", request, requireToken()), "serverId");
        session.joinServer(serverId);
        request.addProperty("serverId", serverId);
        call("/v1/name-verify", request, requireToken());
    }

    // ---- other users and friends -----------------------------------------------------------------

    /** Myah users among these Minecraft names, keyed by lower-case Minecraft name. Any number of names. */
    public CompletableFuture<Map<String, MyahUser>> lookup(Collection<String> minecraftNames) {
        List<String> names = new ArrayList<String>();
        for (String name : minecraftNames) if (name != null && name.matches("[A-Za-z0-9_]{1,16}")) names.add(name);
        return async(() -> {
            Map<String, MyahUser> users = new LinkedHashMap<String, MyahUser>();
            for (int start = 0; start < names.size(); start += LOOKUP_BATCH) {
                JsonArray batch = new JsonArray();
                for (String name : names.subList(start, Math.min(names.size(), start + LOOKUP_BATCH))) batch.add(new JsonPrimitive(name));
                JsonObject body = new JsonObject();
                body.add("names", batch);
                for (JsonElement element : Json.array(call("/v1/visible-users", body, requireToken()), "users")) {
                    MyahUser user = MyahUser.from(element.getAsJsonObject());
                    users.put(user.minecraftName.toLowerCase(Locale.ROOT), user);
                }
            }
            return users;
        });
    }

    public CompletableFuture<String> addFriend(String myahUsername) {
        JsonObject body = new JsonObject();
        body.addProperty("username", myahUsername);
        return async(() -> Json.string(call("/v1/friends/add", body, requireToken()), "username"));
    }

    /** All your friends; {@code minecraftName} and {@code server} are empty for offline friends. */
    public CompletableFuture<List<Friend>> friends() { return friends("/v1/friends/list", new JsonObject()); }

    /** Friends currently on this server address. */
    public CompletableFuture<List<Friend>> friendsOn(String serverAddress) {
        JsonObject body = new JsonObject();
        body.addProperty("server", serverAddress);
        return friends("/v1/friends/presence", body);
    }

    private CompletableFuture<List<Friend>> friends(String path, JsonObject body) {
        return async(() -> {
            List<Friend> friends = new ArrayList<Friend>();
            for (JsonElement element : Json.array(call(path, body, requireToken()), "friends")) {
                JsonObject value = element.getAsJsonObject();
                friends.add(new Friend(Json.string(value, "username"), Json.string(value, "minecraftName"), Json.string(value, "server")));
            }
            return friends;
        });
    }

    // ---- chat ------------------------------------------------------------------------------------

    /** Sends one message (1-256 characters) to the public myah channel. Never retried automatically. */
    public CompletableFuture<Void> sendChat(String message) {
        JsonObject body = new JsonObject();
        body.addProperty("message", message);
        return async(() -> { call("/v1/irc-send", body, requireToken()); return null; });
    }

    /** Streams new chat messages on a background thread, reconnecting as needed. Close to stop. */
    public AutoCloseable subscribeChat(Consumer<ChatMessage> onMessage, Consumer<Throwable> onError) {
        return track(new ChatSubscription(transport, () -> token, onMessage, onError));
    }

    // ---- stats -----------------------------------------------------------------------------------

    /** The UUID currently using a Minecraft name, from Mojang's public profile API. */
    public CompletableFuture<UUID> uuid(String minecraftName) {
        return async(() -> {
            if (minecraftName == null || !minecraftName.matches("[A-Za-z0-9_]{1,16}")) throw new MyahException(400, "Invalid name");
            HttpURLConnection connection = (HttpURLConnection)
                new URL("https://api.mojang.com/users/profiles/minecraft/" + minecraftName).openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(8000);
            int status = connection.getResponseCode();
            if (status != 200) throw new MyahException(status == 204 ? 404 : status, "No such player");
            try (java.io.Reader reader = new java.io.InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                String id = Json.string(new JsonParser().parse(reader).getAsJsonObject(), "id");
                if (!id.matches("[0-9a-fA-F]{32}")) throw new MyahException(404, "No such player");
                return UUID.fromString(id.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
            }
        });
    }

    /** The whole profile: general stats, game modes and reviewed tags. Signed in or guest. */
    public CompletableFuture<PlayerStats> playerStats(UUID player) {
        return stats(player).thenApply(bedwars -> PlayerStats.from(bedwars.raw));
    }

    /** Urchin blacklist tags for these names, keyed by lower-case name (signed in). */
    public CompletableFuture<Map<String, List<Tag>>> urchinTags(Collection<String> minecraftNames) {
        List<String> names = new ArrayList<String>();
        for (String name : minecraftNames) if (name != null && name.matches("[A-Za-z0-9_]{1,16}")) names.add(name);
        return async(() -> {
            Map<String, List<Tag>> result = new LinkedHashMap<String, List<Tag>>();
            for (int start = 0; start < names.size(); start += 20) {
                JsonArray batch = new JsonArray();
                for (String name : names.subList(start, Math.min(names.size(), start + 20))) batch.add(new JsonPrimitive(name));
                JsonObject body = new JsonObject();
                body.add("usernames", batch);
                JsonObject players = Json.object(http("POST", "/urchin/?sources=GAME", body, accountHeaders()), "players");
                for (Map.Entry<String, JsonElement> entry : players.entrySet()) {
                    List<Tag> tags = new ArrayList<Tag>();
                    if (entry.getValue().isJsonArray()) for (JsonElement element : entry.getValue().getAsJsonArray()) {
                        if (!element.isJsonObject()) continue;
                        JsonObject value = element.getAsJsonObject();
                        String type = Json.string(value, "tag_type").isEmpty() ? Json.string(value, "type") : Json.string(value, "tag_type");
                        tags.add(new Tag("urchin", type.isEmpty() ? "Caution" : type, Json.string(value, "reason")));
                    }
                    result.put(entry.getKey().toLowerCase(Locale.ROOT), tags);
                }
            }
            return result;
        });
    }

    /** Sends a community tag for review (signed in); completes with the request number. */
    public CompletableFuture<Integer> submitTag(UUID player, String minecraftName, String reason) {
        JsonObject body = new JsonObject();
        body.addProperty("uuid", player.toString().replace("-", ""));
        body.addProperty("username", minecraftName);
        body.addProperty("reason", reason);
        return async(() -> Json.integer(http("POST", "/plugin/tags", body, accountHeaders()), "id", 0));
    }

    private Map<String, String> accountHeaders() throws MyahException {
        Map<String, String> headers = new LinkedHashMap<String, String>();
        headers.put("Authorization", "Bearer " + requireToken());
        headers.put("X-Myah-Username", username);
        return headers;
    }

    /** BedWars stats through the myah stats service; works signed in or as a guest. */
    public CompletableFuture<BedWarsStats> stats(UUID player) {
        return async(() -> {
            Map<String, String> headers = new LinkedHashMap<String, String>();
            String signedIn = token;
            if (!signedIn.isEmpty()) {
                headers.put("Authorization", "Bearer " + signedIn);
                headers.put("X-Myah-Username", username);
            } else {
                headers.put("X-Myah-Guest", guestToken());
                headers.put("X-Myah-Install", installId);
            }
            try {
                return BedWarsStats.from(http("GET", "/plugin/stats/" + player.toString().replace("-", ""), null, headers));
            } catch (MyahException rejected) {
                if (rejected.status() == 401) guestToken = "";
                throw rejected;
            }
        });
    }

    private synchronized String guestToken() throws Exception {
        if (guestToken.isEmpty()) {
            JsonObject body = new JsonObject();
            body.addProperty("installId", installId);
            guestToken = Json.string(http("POST", "/plugin/stats/guest-token", body, new LinkedHashMap<String, String>()), "token");
        }
        return guestToken;
    }

    // ---- plumbing --------------------------------------------------------------------------------

    @Override public void close() {
        List<AutoCloseable> closing;
        synchronized (open) { closing = new ArrayList<AutoCloseable>(open); open.clear(); }
        for (AutoCloseable item : closing) {
            try { item.close(); } catch (Exception ignored) { }
        }
        timer.shutdownNow();
        io.shutdown();
    }

    private AutoCloseable track(AutoCloseable item) {
        synchronized (open) { open.add(item); }
        return item;
    }

    private String requireToken() throws MyahException {
        String value = token;
        if (value.isEmpty()) throw new MyahException(401, "Sign in first");
        return value;
    }

    private JsonObject call(String path, JsonObject body, String bearer) throws Exception {
        Transport.Reply reply = transport.request(path, body, bearer);
        if (reply.status != 200 && reply.status != 201) throw MyahException.of(reply.status, reply.body);
        return reply.body;
    }

    private JsonObject http(String method, String path, JsonObject body, Map<String, String> headers) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(httpBase + path).openConnection();
        if (sslSocketFactory != null && connection instanceof javax.net.ssl.HttpsURLConnection) {
            ((javax.net.ssl.HttpsURLConnection) connection).setSSLSocketFactory(sslSocketFactory);
        }
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(12000);
        connection.setRequestMethod(method);
        connection.setRequestProperty("User-Agent", STATS_USER_AGENT);
        connection.setRequestProperty("X-Myah-Version", clientVersion);
        for (Map.Entry<String, String> header : headers.entrySet()) connection.setRequestProperty(header.getKey(), header.getValue());
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        int status = connection.getResponseCode();
        JsonObject value = new JsonObject();
        try (InputStream input = status >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
            if (input != null) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int read; (read = input.read(buffer)) != -1;) {
                    bytes.write(buffer, 0, read);
                    if (bytes.size() > 4 * 1024 * 1024) throw new IOException("Response too large");
                }
                value = new JsonParser().parse(new String(bytes.toByteArray(), StandardCharsets.UTF_8)).getAsJsonObject();
            }
        } catch (RuntimeException notJson) {
            if (status == 200) throw new IOException("Invalid response from the stats service", notJson);
        }
        if (status != 200 && status != 201) throw MyahException.of(status, value);
        return value;
    }

    private <T> CompletableFuture<T> async(Callable<T> task) {
        CompletableFuture<T> result = new CompletableFuture<T>();
        io.execute(() -> {
            try { result.complete(task.call()); }
            catch (Throwable failure) { result.completeExceptionally(failure); }
        });
        return result;
    }

    private static Throwable unwrap(Throwable failure) {
        return failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
    }

    public static final class Builder {
        private final String client;
        private String url = DEFAULT_URL;
        private String installId = UUID.randomUUID().toString();
        private String clientVersion = "261208-main (beta)";
        private SSLSocketFactory sslSocketFactory;

        private Builder(String clientName) {
            String name = clientName == null ? "" : clientName.trim();
            if (!name.matches("[A-Za-z0-9 ._+-]{1,32}")) {
                throw new IllegalArgumentException("Client name must be 1-32 letters, digits, spaces or . _ + -");
            }
            if ("official".equalsIgnoreCase(name)) throw new IllegalArgumentException("\"official\" is reserved for the myah mod");
            client = name;
        }

        /** Service WebSocket URL, e.g. {@code ws://localhost:3712/v1/socket} for a local server. */
        public Builder url(String value) { url = value; return this; }
        /** A UUID string you persist, so guest stats quota stays stable between launches. */
        public Builder installId(String value) { installId = value; return this; }
        public Builder clientVersion(String value) { clientVersion = value; return this; }
        /** Replaces the JDK's TLS socket factory (hostname verification stays on). */
        public Builder sslSocketFactory(SSLSocketFactory value) { sslSocketFactory = value; return this; }
        public MyahClient build() { return new MyahClient(this); }
    }
}
