package dev.myah.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.myah.bedwars.BedWarsGameState;
import dev.myah.config.MyahConfig;
import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Optional local Discord IPC presence. It never contacts Discord over the network.
 *
 * <p>Discord drops a client's activity as soon as its IPC pipe closes, so the connection is opened
 * once and held for the session; every refresh reuses it and a broken pipe simply reconnects.
 */
public final class DiscordRpcService {
    /** Fixed myah application. Presence is branded by the client, so this is never configurable. */
    private static final String APPLICATION_ID = "1551048628703989831";
    private static final String DETAILS = "Myah!";
    private static final String DESCRIPTION = "The Best Overlay";
    private static final String BUTTON_LABEL = "Download Now!";
    private static final String BUTTON_URL = dev.myah.config.MyahConfig.DISCORD_RPC_BUTTON_URL;
    private static final String SEPARATOR = " | ";
    /** Discord rejects activity strings longer than this. */
    private static final int FIELD_LIMIT = 128;
    private static final int MAX_FRAME_BYTES = 1 << 20;
    /** Also bounds reconnect attempts, so a closed Discord is not probed every client tick. */
    private static final long REFRESH_INTERVAL_MS = 15000L;
    private static final int OP_HANDSHAKE = 0;
    private static final int OP_FRAME = 1;
    private static final int OP_CLOSE = 2;
    private static final int OP_PING = 3;
    private static final int OP_PONG = 4;
    private final MyahConfig config;
    private final TaskExecutor executor;
    private final NotificationManager notifications;
    private final AtomicBoolean sending = new AtomicBoolean();
    private final Object connectionLock = new Object();
    private final long startedAt = System.currentTimeMillis() / 1000L;
    private RandomAccessFile pipe;
    private volatile String pendingActivity = "";
    private volatile long lastAttempt;
    /** Last outcome, surfaced by the ClickGUI connection test so failures are visible without logs. */
    private volatile String lastStatus = "Not attempted yet";
    private volatile boolean connected;
    private volatile boolean reportedFailure;

    public DiscordRpcService(MyahConfig config, TaskExecutor executor, NotificationManager notifications) {
        this.config = config;
        this.executor = executor;
        this.notifications = notifications;
    }

    public String status() { return lastStatus; }

    public boolean connected() { return connected; }

    /** Forces a fresh connection and presence push, then reports the outcome as a notification. */
    public void test() {
        final String outbound = pendingActivity.isEmpty() ? DESCRIPTION : pendingActivity;
        lastAttempt = System.currentTimeMillis();
        executor.submit(new Runnable() {
            @Override public void run() {
                disconnect("connection test");
                send(outbound);
                if (notifications == null) return;
                notifications.show(connected ? "Discord presence" : "Discord presence failed",
                    lastStatus, connected ? NotificationType.COMPLETE : NotificationType.WARNING);
            }
        });
    }

    public void tick(BedWarsGameState state, String server, String username) {
        if (!config.discord.enabled) return;
        final String outbound = describe(state, server, username);
        long now = System.currentTimeMillis();
        if (outbound.equals(pendingActivity) && now - lastAttempt < REFRESH_INTERVAL_MS) return;
        pendingActivity = outbound;
        lastAttempt = now;
        if (!sending.compareAndSet(false, true)) return;
        executor.submit(new Runnable() {
            @Override public void run() {
                try { send(outbound); } finally { sending.set(false); }
            }
        });
    }

    /** The description always leads; the three toggles append whatever context the user opted into. */
    private String describe(BedWarsGameState state, String server, String username) {
        StringBuilder result = new StringBuilder(DESCRIPTION);
        if (config.discord.showStatus) {
            result.append(SEPARATOR).append(state == BedWarsGameState.IN_GAME ? "Playing BedWars" : "In Minecraft");
        }
        if (config.discord.showServer && server != null && server.matches("[A-Za-z0-9._:-]{1,64}")) {
            result.append(SEPARATOR).append(server);
        }
        if (config.discord.showUsername && username != null && username.matches("\\w{3,16}")) {
            result.append(SEPARATOR).append(username);
        }
        return result.length() <= FIELD_LIMIT ? result.toString() : result.substring(0, FIELD_LIMIT);
    }

    public void clear() {
        pendingActivity = "";
        lastAttempt = 0L;
        executor.submit(new Runnable() {
            @Override public void run() {
                try { send(null); } finally { disconnect("presence cleared"); }
            }
        });
    }

    private void send(String description) {
        if (!config.discord.enabled && description != null) return;
        synchronized (connectionLock) {
            try {
                if (!connect()) return;
                JsonObject command = new JsonObject();
                command.addProperty("cmd", "SET_ACTIVITY");
                command.addProperty("nonce", Long.toString(System.nanoTime()));
                JsonObject args = new JsonObject();
                args.addProperty("pid", processId());
                if (description != null) args.add("activity", activity(description));
                else args.add("activity", com.google.gson.JsonNull.INSTANCE);
                command.add("args", args);
                writeFrame(pipe, OP_FRAME, command.toString());
                awaitResponse();
                reportedFailure = false;
                lastStatus = description == null ? "Presence cleared" : "Presence sent: " + description;
                MyahLog.debug("discord presence updated: " + (description == null ? "<cleared>" : description));
            } catch (IOException failure) {
                note("Send failed: " + failure.getClass().getSimpleName());
                disconnect("write failed: " + failure.getClass().getSimpleName());
            }
        }
    }

    /** Opens the first responsive Discord pipe and completes the handshake. */
    private boolean connect() {
        if (pipe != null) return true;
        for (int index = 0; index < 10; index++) {
            RandomAccessFile candidate;
            try {
                candidate = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + index, "rw");
            } catch (IOException unavailable) {
                continue;
            }
            try {
                JsonObject handshake = new JsonObject();
                handshake.addProperty("v", 1);
                handshake.addProperty("client_id", APPLICATION_ID);
                writeFrame(candidate, OP_HANDSHAKE, handshake.toString());
                Frame reply = readFrame(candidate);
                if (reply.opcode == OP_FRAME) {
                    pipe = candidate;
                    connected = true;
                    lastStatus = "Connected on discord-ipc-" + index;
                    MyahLog.debug("discord ipc connected on pipe " + index);
                    return true;
                }
                note("Discord refused the application ID on discord-ipc-" + index
                    + " (opcode " + reply.opcode + ')');
                MyahLog.debug("discord ipc pipe " + index + " refused the handshake with opcode " + reply.opcode);
            } catch (IOException failure) {
                MyahLog.debug("discord ipc pipe " + index + " failed: " + failure.getClass().getSimpleName());
            }
            try { candidate.close(); } catch (IOException ignored) { }
        }
        note("No Discord IPC pipe accepted the handshake; is Discord running?");
        MyahLog.debug("discord ipc unavailable; no pipe accepted the handshake");
        return false;
    }

    /** Drains Discord's reply, answering pings so the pipe buffer never backs up. */
    private void awaitResponse() throws IOException {
        for (int index = 0; index < 4; index++) {
            Frame reply = readFrame(pipe);
            if (reply.opcode == OP_PING) { writeFrame(pipe, OP_PONG, reply.payload); continue; }
            if (reply.opcode == OP_CLOSE) throw new IOException("Discord closed the connection");
            return;
        }
    }

    /** Records a failure and warns once per outage, so a closed Discord cannot spam the log. */
    private void note(String message) {
        lastStatus = message;
        connected = false;
        if (reportedFailure) { MyahLog.debug("discord ipc: " + message); return; }
        reportedFailure = true;
        MyahLog.warn("discord presence unavailable: " + message);
    }

    private void disconnect(String reason) {
        synchronized (connectionLock) {
            connected = false;
            if (pipe != null) {
                try { pipe.close(); } catch (IOException ignored) { }
                pipe = null;
                MyahLog.debug("discord ipc disconnected: " + reason);
            }
        }
    }

    private JsonObject activity(String description) {
        JsonObject value = new JsonObject();
        value.addProperty("details", DETAILS);
        value.addProperty("state", description);
        JsonObject timestamps = new JsonObject(); timestamps.addProperty("start", startedAt);
        value.add("timestamps", timestamps);
        JsonObject button = new JsonObject();
        button.addProperty("label", BUTTON_LABEL);
        button.addProperty("url", BUTTON_URL);
        JsonArray buttons = new JsonArray(); buttons.add(button);
        value.add("buttons", buttons);
        return value;
    }

    static byte[] frame(int opcode, String body) {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8); byte[] result = new byte[payload.length + 8];
        littleEndian(result, 0, opcode); littleEndian(result, 4, payload.length); System.arraycopy(payload, 0, result, 8, payload.length); return result;
    }

    private static void writeFrame(RandomAccessFile target, int opcode, String body) throws IOException {
        target.write(frame(opcode, body));
    }

    private static Frame readFrame(RandomAccessFile source) throws IOException {
        byte[] header = new byte[8];
        source.readFully(header);
        int opcode = readLittleEndian(header, 0);
        int length = readLittleEndian(header, 4);
        if (length < 0 || length > MAX_FRAME_BYTES) throw new IOException("Malformed Discord IPC frame");
        byte[] payload = new byte[length];
        if (length > 0) source.readFully(payload);
        return new Frame(opcode, new String(payload, StandardCharsets.UTF_8));
    }

    private static void littleEndian(byte[] value, int index, int number) { for (int shift = 0; shift < 32; shift += 8) value[index + shift / 8] = (byte) (number >>> shift); }

    private static int readLittleEndian(byte[] value, int index) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) result |= (value[index + shift / 8] & 255) << shift;
        return result;
    }

    private static int processId() { try { return Integer.parseInt(java.lang.management.ManagementFactory.getRuntimeMXBean().getName().split("@", 2)[0]); } catch (Exception ignored) { return 0; } }

    private static final class Frame {
        private final int opcode;
        private final String payload;
        private Frame(int opcode, String payload) { this.opcode = opcode; this.payload = payload; }
    }
}
