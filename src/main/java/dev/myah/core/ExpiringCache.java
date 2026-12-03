package dev.myah.core;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Coalesces duplicate calls while a request is active and retains successful values for a TTL. */
public final class ExpiringCache<K, V> {
    private final Map<K, Entry<V>> values = new ConcurrentHashMap<K, Entry<V>>();
    private final Map<K, CompletableFuture<V>> inFlight = new ConcurrentHashMap<K, CompletableFuture<V>>();

    public CompletableFuture<V> get(K key, long ttlMs, Supplier<CompletableFuture<V>> source) {
        Entry<V> existing = values.get(key);
        long now = System.currentTimeMillis();
        if (existing != null && now - existing.createdAt < ttlMs) {
            return CompletableFuture.completedFuture(existing.value);
        }
        CompletableFuture<V> current = inFlight.get(key);
        if (current != null) {
            return current;
        }
        // Install a placeholder before calling source. Starting source first allowed two
        // client-tick callers to start duplicate HTTP requests before either won the map race.
        CompletableFuture<V> created = new CompletableFuture<V>();
        CompletableFuture<V> winning = inFlight.putIfAbsent(key, created);
        if (winning != null) {
            return winning;
        }
        try {
            CompletableFuture<V> supplied = source.get();
            if (supplied == null) created.completeExceptionally(new IllegalStateException("Cache source returned null"));
            else supplied.whenComplete(new java.util.function.BiConsumer<V, Throwable>() {
                @Override public void accept(V value, Throwable failure) {
                    if (failure == null) created.complete(value); else created.completeExceptionally(failure);
                }
            });
        } catch (Throwable failure) {
            created.completeExceptionally(failure);
        }
        created.whenComplete(new java.util.function.BiConsumer<V, Throwable>() {
            @Override
            public void accept(V value, Throwable failure) {
                inFlight.remove(key, created);
                if (failure == null && value != null) {
                    values.put(key, new Entry<V>(value, System.currentTimeMillis()));
                }
            }
        });
        return created;
    }

    public void clear() {
        values.clear();
        inFlight.clear();
    }

    public int size() {
        return values.size();
    }

    public int pendingCount() {
        return inFlight.size();
    }

    private static final class Entry<V> {
        private final V value;
        private final long createdAt;

        private Entry(V value, long createdAt) {
            this.value = value;
            this.createdAt = createdAt;
        }
    }
}
