package dev.myah.user;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.network.HttpResponse;
import dev.myah.core.TaskExecutor;
import java.io.IOException;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;

/** Background WebSocket transport with negotiated connection reuse for IRC. */
final class LocalUserSocket {
    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_RESPONSE_BYTES = 32768;
    private static final String WEBSOCKET_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final TaskExecutor executor;
    private volatile URI endpoint;
    private final Object ircLock = new Object();
    private volatile Channel ircChannel;
    private volatile Channel streamChannel;
    private final Object streamLock = new Object();
    private final java.util.concurrent.atomic.AtomicLong streamGeneration = new java.util.concurrent.atomic.AtomicLong();

    /** Closing the socket interrupts pending work without waiting on the client thread. */
    void closeIrc() {
        Channel streaming;
        synchronized (streamLock) {
            streamGeneration.incrementAndGet();
            streaming = streamChannel;
            streamChannel = null;
        }
        if (streaming != null) streaming.close();
        Channel channel = ircChannel;
        if (channel != null) channel.close();
    }

    /** A dedicated daemon keeps streaming reads out of the bounded background task pool. */
    void subscribeIrc(final String token, final long after,
                      final java.util.function.Consumer<HttpResponse> received,
                      final java.util.function.Consumer<Throwable> failed) {
        final long generation = streamGeneration.incrementAndGet();
        Thread reader = new Thread(() -> {
            Channel channel = null;
            try {
                channel = connect(token, false);
                synchronized (streamLock) {
                    if (generation != streamGeneration.get()) return;
                    streamChannel = channel;
                }
                channel.connection.setSoTimeout(20000);
                JsonObject body = new JsonObject();
                body.addProperty("after", after);
                HttpResponse response = exchange(channel, "/v1/irc-subscribe", body.toString());
                while (generation == streamGeneration.get()) {
                    received.accept(response);
                    if (response.getStatusCode() != 200) throw new IOException("IRC subscription ended");
                    response = readResponse(channel);
                }
            } catch (Exception failure) {
                if (generation == streamGeneration.get()) failed.accept(failure);
            } finally {
                if (channel != null) channel.close();
                synchronized (streamLock) {
                    if (streamChannel == channel) streamChannel = null;
                }
            }
        }, "myah-irc");
        reader.setDaemon(true);
        reader.start();
    }

    LocalUserSocket(TaskExecutor executor, String serviceUrl) {
        this.executor = executor;
        setEndpoint(serviceUrl);
    }

    void setEndpoint(String serviceUrl) {
        try { endpoint = new URI(serviceUrl); }
        catch (Exception failure) { throw new IllegalArgumentException("Invalid user service URL", failure); }
    }

    CompletableFuture<HttpResponse> request(final String path, final String body, final String token) {
        return executor.supply(new java.util.concurrent.Callable<HttpResponse>() {
            @Override public HttpResponse call() throws Exception {
                return requestOnce(path, body, token);
            }
        });
    }

    private HttpResponse requestOnce(String path, String body, String token) throws Exception {
        if (!path.startsWith("/v1/irc-")) {
            Channel channel = connect(token, false);
            try { return exchange(channel, path, body); }
            finally { channel.close(); }
        }
        synchronized (ircLock) {
            Channel channel = ircChannel;
            if (channel != null && (channel.connection.isClosed() || !channel.target.equals(endpoint)
                || !channel.token.equals(token) || System.nanoTime() - channel.lastUsed > 10000000000L)) {
                channel.close();
                channel = null;
            }
            long started = System.nanoTime();
            if (channel == null) channel = connect(token, true);
            ircChannel = channel;
            try {
                HttpResponse response = exchange(channel, path, body);
                return new HttpResponse(response.getStatusCode(), response.getBody(),
                    Collections.<String, java.util.List<String>>emptyMap(), (System.nanoTime() - started) / 1000000L);
            } catch (Exception failure) {
                channel.close();
                ircChannel = null;
                // Never replay a send: the server may already have stored the message.
                throw failure;
            } finally {
                if (!channel.keepAlive) { channel.close(); ircChannel = null; }
            }
        }
    }

    private Channel connect(String token, boolean reuse) throws Exception {
        URI target = endpoint;
        boolean secure = "wss".equalsIgnoreCase(target.getScheme());
        String host = target.getHost();
        int port = target.getPort() < 0 ? secure ? 443 : 80 : target.getPort();
        Socket connection = new Socket();
        try {
            connection.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
            connection.setSoTimeout(TIMEOUT_MS);
            connection.setTcpNoDelay(true);
            if (secure) {
                connection = dev.myah.api.network.TlsPolicy.socketFactory().createSocket(connection, host, port, true);
                SSLSocket socket = (SSLSocket) connection;
                SSLParameters parameters = socket.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(parameters);
            }
            InputStream input = new BufferedInputStream(connection.getInputStream());
            OutputStream output = new BufferedOutputStream(connection.getOutputStream());
            byte[] nonce = new byte[16];
            RANDOM.nextBytes(nonce);
            String key = Base64.getEncoder().encodeToString(nonce);
            String origin = !secure && "127.0.0.1".equals(host) && port == 8080 ? "http://127.0.0.1"
                : (secure ? "https" : "http") + "://" + host + ((secure && port == 443) || (!secure && port == 80) ? "" : ":" + port);
            String socketPath = target.getPath().isEmpty() ? "/" : target.getPath();
            StringBuilder handshake = new StringBuilder("GET ").append(socketPath).append(" HTTP/1.1\r\n")
                .append("Host: ").append(host).append(':').append(port).append("\r\n")
                .append("Upgrade: websocket\r\nConnection: Upgrade\r\n")
                .append("Sec-WebSocket-Key: ").append(key).append("\r\n")
                .append("Sec-WebSocket-Version: 13\r\nOrigin: ").append(origin).append("\r\n");
            if (reuse) handshake.append("X-Myah-Keepalive: 1\r\n");
            if (token != null && !token.isEmpty()) handshake.append("Authorization: Bearer ").append(token).append("\r\n");
            output.write((handshake.append("\r\n").toString()).getBytes(StandardCharsets.US_ASCII));
            output.flush();
            boolean keepAlive = verifyHandshake(input, key) && reuse;
            return new Channel(connection, input, output, target, token, keepAlive);
        } catch (Exception failure) {
            connection.close();
            throw failure;
        }
    }

    private HttpResponse exchange(Channel channel, String path, String body) throws Exception {
        long started = System.nanoTime();
        JsonObject envelope = new JsonObject();
        envelope.addProperty("path", path);
        envelope.add("body", new JsonParser().parse(body));
        writeFrame(channel.output, envelope.toString().getBytes(StandardCharsets.UTF_8));
        HttpResponse response = readResponse(channel);
        return new HttpResponse(response.getStatusCode(), response.getBody(), Collections.<String, java.util.List<String>>emptyMap(),
            (System.nanoTime() - started) / 1000000L);
    }

    private HttpResponse readResponse(Channel channel) throws Exception {
        long started = System.nanoTime();
        JsonObject response = new JsonParser().parse(new String(readTextFrame(channel.input), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonElement status = response.get("status");
        JsonElement value = response.get("body");
        if (status == null || !status.isJsonPrimitive() || value == null || !value.isJsonObject()) throw new IOException("Invalid user-service response");
        int code = status.getAsInt();
        if (code < 100 || code > 599) throw new IOException("Invalid user-service status");
        channel.lastUsed = System.nanoTime();
        return new HttpResponse(code, value.toString(), Collections.<String, java.util.List<String>>emptyMap(),
            (System.nanoTime() - started) / 1000000L);
    }

    private static final class Channel {
        final Socket connection;
        final InputStream input;
        final OutputStream output;
        final URI target;
        final String token;
        final boolean keepAlive;
        long lastUsed = System.nanoTime();
        Channel(Socket connection, InputStream input, OutputStream output, URI target, String token, boolean keepAlive) {
            this.connection = connection; this.input = input; this.output = output;
            this.target = target; this.token = token == null ? "" : token; this.keepAlive = keepAlive;
        }
        void close() { try { connection.close(); } catch (IOException ignored) { } }
    }

    private static boolean verifyHandshake(InputStream input, String key) throws Exception {
        String status = readLine(input);
        if (!"HTTP/1.0 101 Switching Protocols".equals(status) && !"HTTP/1.1 101 Switching Protocols".equals(status)) {
            throw new IOException("User service rejected the WebSocket upgrade: " + status);
        }
        String accept = "";
        boolean keepAlive = false;
        int headerBytes = 0;
        String line;
        while (!(line = readLine(input)).isEmpty()) {
            headerBytes += line.length();
            if (headerBytes > 16384) throw new IOException("User-service response headers are too large");
            if ("X-Myah-Keepalive: 1".equalsIgnoreCase(line.trim())) keepAlive = true;
            int separator = line.indexOf(':');
            if (separator > 0 && "Sec-WebSocket-Accept".equalsIgnoreCase(line.substring(0, separator).trim())) {
                accept = line.substring(separator + 1).trim();
            }
        }
        if (!expectedAccept(key).equals(accept)) throw new IOException("Invalid local user-service WebSocket handshake");
        return keepAlive;
    }

    static String expectedAccept(String key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            return Base64.getEncoder().encodeToString(digest.digest((key + WEBSOCKET_GUID).getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-1 is unavailable", exception);
        }
    }

    private static String readLine(InputStream input) throws IOException {
        StringBuilder line = new StringBuilder();
        int value;
        while ((value = input.read()) >= 0) {
            if (value == '\n') return line.length() > 0 && line.charAt(line.length() - 1) == '\r'
                ? line.substring(0, line.length() - 1) : line.toString();
            if (line.length() == 4096) throw new IOException("Local user-service response header is too large");
            line.append((char) value);
        }
        throw new IOException("Local user service closed the connection");
    }

    private static void writeFrame(OutputStream output, byte[] payload) throws IOException {
        if (payload.length > 8192) throw new IOException("Local user-service request is too large");
        output.write(0x81);
        byte[] mask = new byte[4];
        RANDOM.nextBytes(mask);
        if (payload.length < 126) output.write(0x80 | payload.length);
        else {
            output.write(0x80 | 126);
            output.write(payload.length >>> 8);
            output.write(payload.length);
        }
        output.write(mask);
        for (int index = 0; index < payload.length; index++) output.write(payload[index] ^ mask[index & 3]);
        output.flush();
    }

    private static byte[] readTextFrame(InputStream input) throws IOException {
        int first = readByte(input);
        int second = readByte(input);
        if ((first & 0xF0) != 0x80 || (first & 0x0F) != 1 || (second & 0x80) != 0) throw new IOException("Invalid local user-service WebSocket frame");
        int length = second & 0x7F;
        if (length == 126) length = (readByte(input) << 8) | readByte(input);
        else if (length == 127) throw new IOException("Local user-service response is too large");
        if (length > MAX_RESPONSE_BYTES) throw new IOException("Local user-service response is too large");
        byte[] payload = new byte[length];
        readFully(input, payload);
        return payload;
    }

    private static int readByte(InputStream input) throws IOException {
        int value = input.read();
        if (value < 0) throw new IOException("Local user service closed the connection");
        return value;
    }

    private static void readFully(InputStream input, byte[] payload) throws IOException {
        for (int offset = 0; offset < payload.length;) {
            int count = input.read(payload, offset, payload.length - offset);
            if (count < 0) throw new IOException("Local user service closed the connection");
            offset += count;
        }
    }
}
