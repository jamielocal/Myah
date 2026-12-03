package dev.myah.user;

import dev.myah.core.TaskExecutor;
import dev.myah.api.network.HttpResponse;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LocalUserSocketTest {
    @Test public void rejectedAuthenticationAutomaticallyEnablesDebug() throws Exception {
        TaskExecutor executor = new TaskExecutor();
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(4000);
            CompletableFuture<Void> served = serve(server, false, (input, output) -> {
                assertTrue(readRequest(input).contains("/v1/login"));
                writeResponse(output, 401, "{\"error\":\"Invalid username or password\"}");
            });
            dev.myah.config.MyahConfig config = new dev.myah.config.MyahConfig();
            config.developer.debug = false;
            config.users.serviceUrl = "ws://127.0.0.1:" + server.getLocalPort() + "/v1/socket";
            UserService users = new UserService(executor,
                new dev.myah.config.CredentialsStore(new java.io.File("build/tmp/debug-login-test"), executor), config);
            try {
                users.signIn("myah_user", "not-important").get(4, TimeUnit.SECONDS);
                fail("Expected rejected authentication");
            } catch (java.util.concurrent.ExecutionException expected) {
                assertTrue(config.developer.debug);
                assertFalse(config.developer.debugHud);
            } finally { users.close(); }
            served.get(4, TimeUnit.SECONDS);
        } finally { executor.shutdown(); }
    }

    @Test public void receivesMultiplePushesWithoutIssuingAnotherRequest() throws Exception {
        TaskExecutor executor = new TaskExecutor();
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(4000);
            CompletableFuture<Void> served = serve(server, false, (input, output) -> {
                assertTrue(readRequest(input).contains("/v1/irc-subscribe"));
                writeResponse(output, "{\"messages\":[],\"latest\":0}");
                writeResponse(output, "{\"messages\":[{\"id\":1,\"uid\":7,\"username\":\"myah_user\",\"message\":\"hello\"}],\"latest\":1}");
                assertEquals(-1, input.read());
            });
            LocalUserSocket transport = new LocalUserSocket(executor, "ws://127.0.0.1:" + server.getLocalPort() + "/v1/socket");
            CountDownLatch received = new CountDownLatch(2);
            List<HttpResponse> responses = new CopyOnWriteArrayList<HttpResponse>();
            List<Throwable> failures = new CopyOnWriteArrayList<Throwable>();
            try {
                transport.subscribeIrc("test-token", -1L, response -> {
                    responses.add(response); received.countDown();
                }, failures::add);
                assertTrue(received.await(4, TimeUnit.SECONDS));
                assertEquals(2, responses.size());
                assertTrue(responses.get(1).getBody().contains("hello"));
                assertTrue(failures.isEmpty());
            } finally { transport.closeIrc(); }
            served.get(4, TimeUnit.SECONDS);
        } finally { executor.shutdown(); }
    }

    @Test public void reusesOneNegotiatedConnectionForTwoSends() throws Exception {
        TaskExecutor executor = new TaskExecutor();
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(4000);
            CompletableFuture<Void> served = serve(server, true, (input, output) -> {
                for (int index = 1; index <= 2; index++) {
                    assertTrue(readRequest(input).contains("/v1/irc-send"));
                    writeResponse(output, "{\"id\":" + index + "}");
                }
            });
            LocalUserSocket transport = new LocalUserSocket(executor, "ws://127.0.0.1:" + server.getLocalPort() + "/v1/socket");
            try {
                for (int index = 1; index <= 2; index++) {
                    assertEquals(200, transport.request("/v1/irc-send", "{\"message\":\"hello\"}", "test-token")
                        .get(4, TimeUnit.SECONDS).getStatusCode());
                }
                served.get(4, TimeUnit.SECONDS);
            } finally { transport.closeIrc(); }
        } finally { executor.shutdown(); }
    }

    private interface Conversation { void run(InputStream input, OutputStream output) throws Exception; }

    private static CompletableFuture<Void> serve(ServerSocket server, boolean keepAlive, Conversation conversation) {
        CompletableFuture<Void> result = new CompletableFuture<Void>();
        Thread thread = new Thread(() -> {
            try (Socket socket = server.accept()) {
                socket.setSoTimeout(4000);
                InputStream input = socket.getInputStream();
                OutputStream output = socket.getOutputStream();
                String key = "";
                String line;
                while (!(line = readLine(input)).isEmpty()) {
                    if (line.startsWith("Sec-WebSocket-Key: ")) key = line.substring(19);
                }
                String headers = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: " + LocalUserSocket.expectedAccept(key) + "\r\n"
                    + (keepAlive ? "X-Myah-Keepalive: 1\r\n" : "") + "\r\n";
                output.write(headers.getBytes(StandardCharsets.US_ASCII)); output.flush();
                conversation.run(input, output);
                result.complete(null);
            } catch (Throwable failure) { result.completeExceptionally(failure); }
        }, "irc-test-server");
        thread.setDaemon(true); thread.start();
        return result;
    }

    private static String readLine(InputStream input) throws IOException {
        StringBuilder value = new StringBuilder();
        int next;
        while ((next = input.read()) != -1) {
            if (next == 10) return value.toString().replace("\r", "");
            value.append((char) next);
        }
        throw new IOException("Unexpected end of handshake");
    }

    private static String readRequest(InputStream input) throws IOException {
        assertEquals(0x81, input.read());
        int flags = input.read();
        assertTrue((flags & 0x80) != 0);
        int length = flags & 127;
        if (length == 126) length = input.read() * 256 + input.read();
        byte[] mask = readExact(input, 4);
        byte[] payload = readExact(input, length);
        for (int index = 0; index < length; index++) payload[index] ^= mask[index & 3];
        return new String(payload, StandardCharsets.UTF_8);
    }

    private static byte[] readExact(InputStream input, int length) throws IOException {
        byte[] bytes = new byte[length];
        int offset = 0;
        while (offset < length) {
            int count = input.read(bytes, offset, length - offset);
            if (count < 0) throw new IOException("Unexpected end of frame");
            offset += count;
        }
        return bytes;
    }

    private static void writeResponse(OutputStream output, String body) throws IOException {
        writeResponse(output, 200, body);
    }

    private static void writeResponse(OutputStream output, int status, String body) throws IOException {
        byte[] payload = ("{\"status\":" + status + ",\"body\":" + body + "}").getBytes(StandardCharsets.UTF_8);
        output.write(0x81);
        if (payload.length < 126) output.write(payload.length);
        else { output.write(126); output.write(payload.length >>> 8); output.write(payload.length); }
        output.write(payload); output.flush();
    }
}
