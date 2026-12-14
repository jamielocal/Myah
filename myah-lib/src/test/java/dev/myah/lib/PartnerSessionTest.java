package dev.myah.lib;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public class PartnerSessionTest {
    @Test
    public void closingAnInFlightSessionCannotReplaceAnotherAccount() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
             MyahClient client = MyahClient.builder("Test Client")
                 .url("ws://127.0.0.1:" + server.getLocalPort() + "/v1/socket").build()) {
            CountDownLatch requested = new CountDownLatch(1);
            CountDownLatch respond = new CountDownLatch(1);
            CountDownLatch callback = new CountDownLatch(1);
            CompletableFuture<Void> peer = CompletableFuture.runAsync(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    DataInputStream input = new DataInputStream(socket.getInputStream());
                    ByteArrayOutputStream headers = new ByteArrayOutputStream();
                    int end = 0;
                    while (end != 0x0d0a0d0a) {
                        int next = input.readUnsignedByte();
                        headers.write(next);
                        end = end << 8 | next;
                    }
                    String key = new String(headers.toByteArray(), StandardCharsets.US_ASCII)
                        .split("Sec-WebSocket-Key: ")[1].split("\r\n")[0];
                    OutputStream output = socket.getOutputStream();
                    output.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                        + "Sec-WebSocket-Accept: " + Transport.expectedAccept(key) + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    output.flush();
                    input.readUnsignedByte();
                    int length = input.readUnsignedByte() & 127;
                    if (length == 126) length = input.readUnsignedShort();
                    byte[] frame = new byte[4 + length];
                    input.readFully(frame);
                    requested.countDown();
                    assertTrue(respond.await(5, TimeUnit.SECONDS));
                    byte[] reply = ("{\"status\":200,\"body\":{\"token\":\"stale\",\"username\":\"OldUser\","
                        + "\"role\":\"User\",\"expiresIn\":43200}}").getBytes(StandardCharsets.UTF_8);
                    output.write(0x81);
                    output.write(reply.length);
                    output.write(reply);
                    output.flush();
                    assertEquals(-1, input.read()); // The real client consumed and closed the response.
                } catch (Exception failure) {
                    throw new RuntimeException(failure);
                }
            });
            try {
                AutoCloseable session = client.keepPartnerSession(() -> "ticket", account -> callback.countDown(), failure -> callback.countDown());
                assertTrue(requested.await(5, TimeUnit.SECONDS));
                session.close();
                client.useAccount("replacement", "NewUser");
                respond.countDown();
                peer.get(5, TimeUnit.SECONDS);
                assertFalse(callback.await(1, TimeUnit.SECONDS));
                assertEquals("NewUser", client.username());
                assertTrue(client.isSignedIn());
            } finally {
                respond.countDown();
            }
        }
    }
}
