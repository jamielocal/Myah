package dev.myah.api.flags;

import com.google.gson.JsonParser;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.config.MyahConfig;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public final class UrchinBatcherTest {
    @Test public void groupsDistinctUuidsAndDeduplicatesRepeatedLookupsWithPrivateHeaders() throws Exception {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
        CountDownLatch release = block(scheduler);
        List<HttpRequest> requests = Collections.synchronizedList(new ArrayList<HttpRequest>());
        try {
            UrchinBatcher batcher = batcher(scheduler, requests);
            UUID first = UUID.randomUUID(), second = UUID.randomUUID();
            CompletableFuture<HttpResponse> one = batcher.lookup(first, "personal-key");
            assertSame(one, batcher.lookup(first, "personal-key"));
            CompletableFuture<HttpResponse> two = batcher.lookup(second, "personal-key");
            release.countDown();
            CompletableFuture.allOf(one, two).get(3, TimeUnit.SECONDS);
            assertEquals(1, requests.size());
            HttpRequest request = requests.get(0);
            assertEquals("POST", request.method);
            assertEquals("https://api.urchin.gg/v3/players", request.url);
            assertEquals("personal-key", request.headers.get("X-API-Key"));
            assertFalse(request.body.contains("personal-key"));
            assertEquals(2, new JsonParser().parse(request.body).getAsJsonObject().getAsJsonArray("uuids").size());
        } finally { release.countDown(); scheduler.shutdownNow(); }
    }

    @Test public void splitsAtOneHundredPlayersAndSeparatesDifferentKeys() throws Exception {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
        CountDownLatch release = block(scheduler);
        List<HttpRequest> requests = Collections.synchronizedList(new ArrayList<HttpRequest>());
        try {
            UrchinBatcher batcher = batcher(scheduler, requests);
            List<CompletableFuture<HttpResponse>> futures = new ArrayList<CompletableFuture<HttpResponse>>();
            for (int index = 0; index < 101; index++) futures.add(batcher.lookup(new UUID(0, index), "first-key"));
            futures.add(batcher.lookup(UUID.randomUUID(), "second-key"));
            release.countDown();
            CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0])).get(3, TimeUnit.SECONDS);
            assertEquals(3, requests.size());
            int count = 0;
            for (HttpRequest request : requests) {
                int size = new JsonParser().parse(request.body).getAsJsonObject().getAsJsonArray("uuids").size();
                assertTrue(size >= 1 && size <= 100);
                count += size;
            }
            assertEquals(102, count);
        } finally { release.countDown(); scheduler.shutdownNow(); }
    }

    @Test public void settingsChangesCancelFullAndPartialGroupsBeforeTheySend() throws Exception {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
        CountDownLatch release = block(scheduler);
        List<HttpRequest> requests = Collections.synchronizedList(new ArrayList<HttpRequest>());
        try {
            UrchinBatcher batcher = batcher(scheduler, requests);
            List<CompletableFuture<HttpResponse>> futures = new ArrayList<CompletableFuture<HttpResponse>>();
            for (int index = 0; index < 101; index++) futures.add(batcher.lookup(new UUID(0, index), "personal-key"));
            batcher.clear();
            for (CompletableFuture<HttpResponse> future : futures) assertEquals(503, future.get().getStatusCode());
            release.countDown();
            scheduler.submit(() -> {}).get(3, TimeUnit.SECONDS);
            assertTrue(requests.isEmpty());
        } finally { release.countDown(); scheduler.shutdownNow(); }
    }

    @Test public void parsesOnlyTheRequestedPlayersV3TagsAndKeepsRelayCompatibility() throws Exception {
        UUID player = UUID.fromString("94a49820-5dae-4378-9212-13be0582d081");
        UrchinFlagProvider provider = new UrchinFlagProvider(null, null, null, new MyahConfig());
        Method parse = UrchinFlagProvider.class.getDeclaredMethod("parse", UUID.class, String.class, String.class);
        parse.setAccessible(true);
        PlayerFlagResult result = (PlayerFlagResult) parse.invoke(provider, player, "PlayerOne",
            "{\"players\":{\"94a498205dae4378921213be0582d081\":[{\"tag_type\":\"confirmed_cheater\",\"reason\":\"Evidence\"}],"
            + "\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\":[{\"tag_type\":\"sniper\",\"reason\":\"Other player\"}]}}");
        assertEquals(1, result.getFlags().size());
        assertEquals("Blatant (U)", result.getFlags().get(0).getTag());
        result = (PlayerFlagResult) parse.invoke(provider, player, "PlayerOne",
            "{\"players\":{\"PlayerOne\":[{\"type\":\"sniper\",\"reason\":\"Relay\"}]}}");
        assertEquals("Sniper (U)", result.getFlags().get(0).getTag());
    }

    private static UrchinBatcher batcher(ScheduledThreadPoolExecutor scheduler, List<HttpRequest> requests) {
        return new UrchinBatcher(request -> {
            requests.add(request);
            return CompletableFuture.completedFuture(new HttpResponse(200, "{\"players\":{}}", null, 1L));
        }, scheduler);
    }

    private static CountDownLatch block(ScheduledThreadPoolExecutor scheduler) throws Exception {
        CountDownLatch release = new CountDownLatch(1), started = new CountDownLatch(1);
        scheduler.execute(() -> {
            started.countDown();
            try { release.await(); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        });
        assertTrue(started.await(3, TimeUnit.SECONDS));
        return release;
    }
}
