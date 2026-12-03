package dev.myah.core;

import static org.junit.Assert.assertEquals;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public final class ExpiringCacheTest {
    @Test public void coalescesCallersBeforeStartingTheSecondSource() {
        ExpiringCache<UUID, String> cache = new ExpiringCache<UUID, String>();
        AtomicInteger calls = new AtomicInteger(); CompletableFuture<String> pending = new CompletableFuture<String>(); UUID key = UUID.randomUUID();
        CompletableFuture<String> first = cache.get(key, 1000L, () -> { calls.incrementAndGet(); return pending; });
        CompletableFuture<String> second = cache.get(key, 1000L, () -> { calls.incrementAndGet(); return CompletableFuture.completedFuture("wrong"); });
        pending.complete("value");
        assertEquals(1, calls.get()); assertEquals("value", first.join()); assertEquals("value", second.join());
    }
}
