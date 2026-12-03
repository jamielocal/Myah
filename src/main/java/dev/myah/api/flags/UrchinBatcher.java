package dev.myah.api.flags;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Coalesces personal-key lookups without ever mixing credentials between batches. */
final class UrchinBatcher {
    private static final int MAX_PLAYERS = 100;
    private final Function<HttpRequest, CompletableFuture<HttpResponse>> send;
    private final ScheduledExecutorService scheduler;
    private final Map<String, Batch> pending = new LinkedHashMap<String, Batch>();
    private final List<Batch> queued = new ArrayList<Batch>();

    UrchinBatcher(Function<HttpRequest, CompletableFuture<HttpResponse>> send, ScheduledExecutorService scheduler) {
        this.send = send;
        this.scheduler = scheduler;
    }

    synchronized CompletableFuture<HttpResponse> lookup(UUID uuid, String key) {
        if (scheduler == null) return send.apply(request(Collections.singletonList(uuid), key));
        Batch batch = pending.get(key);
        if (batch == null) {
            batch = new Batch(key);
            final Batch scheduled = batch;
            pending.put(key, batch);
            queued.add(batch);
            try {
                batch.task = scheduler.schedule(() -> flush(scheduled), 150L, TimeUnit.MILLISECONDS);
            } catch (RuntimeException failure) {
                pending.remove(key);
                queued.remove(batch);
                CompletableFuture<HttpResponse> failed = new CompletableFuture<HttpResponse>();
                failed.completeExceptionally(failure);
                return failed;
            }
        }
        CompletableFuture<HttpResponse> result = batch.players.get(uuid);
        if (result != null) return result;
        result = new CompletableFuture<HttpResponse>();
        batch.players.put(uuid, result);
        if (batch.players.size() == MAX_PLAYERS) {
            batch.task.cancel(false);
            final Batch full = batch;
            try { scheduler.execute(() -> flush(full)); }
            catch (RuntimeException failure) {
                pending.remove(key);
                queued.remove(batch);
                for (CompletableFuture<HttpResponse> future : batch.players.values()) future.completeExceptionally(failure);
            }
            // A fresh group may be queued while this full group waits for its worker.
            pending.remove(key);
        }
        return result;
    }

    private void flush(Batch batch) {
        synchronized (this) {
            if (batch.sent) return;
            batch.sent = true;
            queued.remove(batch);
            pending.remove(batch.key, batch);
        }
        try {
            send.apply(request(new ArrayList<UUID>(batch.players.keySet()), batch.key)).whenComplete((response, failure) -> {
                for (CompletableFuture<HttpResponse> future : batch.players.values()) {
                    if (failure == null) future.complete(response); else future.completeExceptionally(failure);
                }
            });
        } catch (RuntimeException failure) {
            for (CompletableFuture<HttpResponse> future : batch.players.values()) future.completeExceptionally(failure);
        }
    }

    synchronized void clear() {
        List<Batch> batches = new ArrayList<Batch>(queued);
        pending.clear();
        queued.clear();
        HttpResponse cancelled = new HttpResponse(503, "{\"error\":\"Lookup settings changed\"}", null, 0L);
        for (Batch batch : batches) {
            batch.sent = true;
            batch.task.cancel(false);
            for (CompletableFuture<HttpResponse> future : batch.players.values()) future.complete(cancelled);
        }
    }

    static HttpRequest request(List<UUID> players, String key) {
        JsonArray uuids = new JsonArray();
        for (UUID player : players) uuids.add(new JsonPrimitive(player.toString().replace("-", "")));
        JsonObject body = new JsonObject();
        body.add("uuids", uuids);
        return HttpRequest.post("https://api.urchin.gg/v3/players", body.toString())
            .header("Content-Type", "application/json; charset=utf-8").header("X-API-Key", key).stats();
    }

    private static final class Batch {
        final String key;
        final Map<UUID, CompletableFuture<HttpResponse>> players = new LinkedHashMap<UUID, CompletableFuture<HttpResponse>>();
        ScheduledFuture<?> task;
        boolean sent;
        Batch(String key) { this.key = key; }
    }
}
