package dev.myah.lib;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** The myah WebSocket protocol: one {@code {path, body}} frame out, {@code {status, body}} frames back. */
final class Transport {
    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_REQUEST_BYTES = 8192;
    private static final String WEBSOCKET_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final URI url;
    private final SSLSocketFactory sslSocketFactory;

    Transport(URI url, SSLSocketFactory sslSocketFactory) {
        this.url = url;
        this.sslSocketFactory = sslSocketFactory;
    }

    Reply request(String path, JsonObject body, String token) throws IOException {
        try (Channel channel = connect(token)) {
            channel.send(path, body);
            return channel.read();
        }
    }

    Channel connect(String token) throws IOException {
        boolean secure = "wss".equalsIgnoreCase(url.getScheme());
        String host = url.getHost();
        int port = url.getPort() >= 0 ? url.getPort() : secure ? 443 : 80;
        Socket socket = new Socket();
        boolean connected = false;
        try {
            socket.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            socket.setTcpNoDelay(true);
            if (secure) {
                SSLSocketFactory factory = sslSocketFactory != null ? sslSocketFactory : (SSLSocketFactory) SSLSocketFactory.getDefault();
                SSLSocket tls = (SSLSocket) factory.createSocket(socket, host, port, true);
                SSLParameters parameters = tls.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(parameters);
                socket = tls;
            }
            Channel channel = new Channel(socket, new BufferedInputStream(socket.getInputStream()), new BufferedOutputStream(socket.getOutputStream()));
            byte[] nonce = new byte[16];
            RANDOM.nextBytes(nonce);
            String key = Base64.getEncoder().encodeToString(nonce);
            boolean defaultPort = secure ? port == 443 : port == 80;
            String origin = (secure ? "https://" : "http://") + host + (defaultPort ? "" : ":" + port);
            StringBuilder handshake = new StringBuilder("GET ").append(url.getPath().isEmpty() ? "/" : url.getPath()).append(" HTTP/1.1\r\n")
                .append("Host: ").append(host).append(':').append(port).append("\r\n")
                .append("Upgrade: websocket\r\nConnection: Upgrade\r\n")
                .append("Sec-WebSocket-Key: ").append(key).append("\r\n")
                .append("Sec-WebSocket-Version: 13\r\nOrigin: ").append(origin).append("\r\n");
            if (token != null && !token.isEmpty()) {
                if (token.indexOf('\r') >= 0 || token.indexOf('\n') >= 0) throw new IOException("Invalid token");
                handshake.append("Authorization: Bearer ").append(token).append("\r\n");
            }
            channel.output.write(handshake.append("\r\n").toString().getBytes(StandardCharsets.US_ASCII));
            channel.output.flush();
            verifyHandshake(channel.input, key);
            connected = true;
            return channel;
        } finally {
            if (!connected) socket.close();
        }
    }

    private static void verifyHandshake(InputStream input, String key) throws IOException {
        String status = readLine(input);
        if (!status.startsWith("HTTP/1.1 101") && !status.startsWith("HTTP/1.0 101")) {
            throw new IOException("The myah service rejected the connection: " + status);
        }
        String accept = "";
        int bytes = 0;
        for (String line; !(line = readLine(input)).isEmpty();) {
            bytes += line.length();
            if (bytes > 16384) throw new IOException("Response headers too large");
            int separator = line.indexOf(':');
            if (separator > 0 && "Sec-WebSocket-Accept".equalsIgnoreCase(line.substring(0, separator).trim())) {
                accept = line.substring(separator + 1).trim();
            }
        }
        if (!expectedAccept(key).equals(accept)) throw new IOException("Invalid WebSocket handshake");
    }

    static String expectedAccept(String key) throws IOException {
        try {
            return Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1").digest((key + WEBSOCKET_GUID).getBytes(StandardCharsets.US_ASCII)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IOException(impossible);
        }
    }

    private static String readLine(InputStream input) throws IOException {
        StringBuilder line = new StringBuilder();
        for (int value; (value = input.read()) >= 0;) {
            if (value == '\n') {
                if (line.length() > 0 && line.charAt(line.length() - 1) == '\r') line.setLength(line.length() - 1);
                return line.toString();
            }
            if (line.length() == 4096) throw new IOException("Response header too large");
            line.append((char) value);
        }
        throw new IOException("Connection closed");
    }

    static final class Reply {
        final int status;
        final JsonObject body;
        Reply(int status, JsonObject body) { this.status = status; this.body = body; }
    }

    static final class Channel implements Closeable {
        private final Socket socket;
        private final InputStream input;
        private final OutputStream output;

        private Channel(Socket socket, InputStream input, OutputStream output) {
            this.socket = socket;
            this.input = input;
            this.output = output;
        }

        void readTimeout(int millis) throws IOException { socket.setSoTimeout(millis); }

        void send(String path, JsonObject body) throws IOException {
            JsonObject envelope = new JsonObject();
            envelope.addProperty("path", path);
            envelope.add("body", body);
            byte[] payload = envelope.toString().getBytes(StandardCharsets.UTF_8);
            if (payload.length > MAX_REQUEST_BYTES) throw new IOException("Request too large");
            byte[] mask = new byte[4];
            RANDOM.nextBytes(mask);
            output.write(0x81);
            if (payload.length < 126) {
                output.write(0x80 | payload.length);
            } else {
                output.write(0x80 | 126);
                output.write(payload.length >>> 8);
                output.write(payload.length);
            }
            output.write(mask);
            for (int index = 0; index < payload.length; index++) output.write(payload[index] ^ mask[index & 3]);
            output.flush();
        }

        Reply read() throws IOException {
            int first = next();
            int second = next();
            if (first != 0x81 || (second & 0x80) != 0) throw new IOException("Invalid response frame");
            int length = second & 0x7F;
            if (length == 126) length = next() << 8 | next();
            else if (length == 127) throw new IOException("Response too large");
            byte[] payload = new byte[length];
            for (int offset = 0; offset < length;) {
                int count = input.read(payload, offset, length - offset);
                if (count < 0) throw new IOException("Connection closed");
                offset += count;
            }
            try {
                JsonObject value = new JsonParser().parse(new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
                return new Reply(value.get("status").getAsInt(), value.getAsJsonObject("body"));
            } catch (RuntimeException malformed) {
                throw new IOException("Invalid response", malformed);
            }
        }

        private int next() throws IOException {
            int value = input.read();
            if (value < 0) throw new IOException("Connection closed");
            return value;
        }

        @Override public void close() {
            try { socket.close(); } catch (IOException ignored) { }
        }
    }
}
