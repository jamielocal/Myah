package dev.myah.lib;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Long-lived chat stream on its own daemon thread; resumes from the last seen message after drops. */
final class ChatSubscription implements AutoCloseable {
    private final Transport transport;
    private final Supplier<String> token;
    private final Consumer<ChatMessage> onMessage;
    private final Consumer<Throwable> onError;
    private final Thread thread;
    private volatile Transport.Channel channel;
    private volatile boolean closed;
    private long cursor = -1L;

    ChatSubscription(Transport transport, Supplier<String> token, Consumer<ChatMessage> onMessage, Consumer<Throwable> onError) {
        this.transport = transport;
        this.token = token;
        this.onMessage = onMessage;
        this.onError = onError;
        this.thread = new Thread(this::run, "myah-lib-chat");
        thread.setDaemon(true);
        thread.start();
    }

    private void run() {
        long backoff = 1000L;
        while (!closed) {
            String used = token.get();
            try (Transport.Channel current = transport.connect(used)) {
                channel = current;
                if (closed) return;
                current.readTimeout(20000);
                JsonObject body = new JsonObject();
                body.addProperty("after", cursor);
                current.send("/v1/irc-subscribe", body);
                while (!closed) {
                    Transport.Reply reply = current.read();
                    if (reply.status != 200) throw MyahException.of(reply.status, reply.body);
                    backoff = 1000L;
                    deliver(reply.body);
                }
            } catch (Exception failure) {
                if (closed) return;
                if (onError != null) onError.accept(failure);
                int status = failure instanceof MyahException ? ((MyahException) failure).status() : 0;
                // A renewed token (partner sessions) just needs a reconnect; the same rejected one is final.
                if (status == 401 && used.equals(token.get())) return;
                try {
                    Thread.sleep(status == 429 ? 60000L : backoff);
                } catch (InterruptedException interrupted) {
                    return;
                }
                backoff = Math.min(30000L, backoff * 2L);
            }
        }
    }

    private void deliver(JsonObject body) {
        for (JsonElement element : Json.array(body, "messages")) {
            JsonObject value = element.getAsJsonObject();
            long id = value.get("id").getAsLong();
            if (id <= cursor) continue;
            cursor = id;
            try {
                onMessage.accept(new ChatMessage(id, Json.string(value, "username"), Json.string(value, "message")));
            } catch (RuntimeException listenerFailure) {
                if (onError != null) onError.accept(listenerFailure);
            }
        }
        if (body.has("latest")) cursor = Math.max(cursor, body.get("latest").getAsLong());
    }

    @Override public void close() {
        closed = true;
        Transport.Channel current = channel;
        if (current != null) current.close();
        thread.interrupt();
    }
}
