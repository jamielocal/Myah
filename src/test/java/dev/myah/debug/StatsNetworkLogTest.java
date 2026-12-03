package dev.myah.debug;

import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import java.net.Proxy;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public final class StatsNetworkLogTest {
    @Test public void includesStatsResponsesForRequestsStartedBeforeLoggingWasEnabled() {
        HttpRequest request = HttpRequest.get("https://stats.example/player?uuid=abc&key=known-secret").stats();
        HttpResponse response = new HttpResponse(200,
            "{\"player\":{\"stats\":{\"Bedwars\":{\"wins_bedwars\":42}}},\"echo\":\"known-secret\"}", null, 123);
        StatsNetworkLog.setEnabled(false);
        long id = StatsNetworkLog.request(request, 0);
        assertEquals(0, id);
        assertNull(StatsNetworkLog.responseMessage(id, request, response));
        try {
            StatsNetworkLog.setEnabled(true);
            String text = StatsNetworkLog.responseMessage(id, request, response);
            assertTrue(text.contains("RESPONSE requestStartedBeforeLogging=true"));
            assertTrue(text.contains("status=200 latency=123ms GET https://stats.example/player?uuid=abc"));
            assertTrue(text.contains("\"wins_bedwars\":42"));
            assertFalse(text.contains("known-secret"));
            assertNull(StatsNetworkLog.responseMessage(0, HttpRequest.get("https://example.com/update"), response));
            String paired = StatsNetworkLog.responseMessage(42, request, response);
            assertTrue(paired.startsWith("[STATS HTTP] #42 RESPONSE status=200"));
            assertFalse(paired.contains("requestStartedBeforeLogging"));
            StatsNetworkLog.setEnabled(false);
            assertNull(StatsNetworkLog.responseMessage(42, request, response));
        } finally { StatsNetworkLog.setEnabled(false); }
    }

    @Test public void logsOnlyMarkedRequestsWhileEnabled() {
        StatsNetworkLog.setEnabled(false);
        assertEquals(0, StatsNetworkLog.request(HttpRequest.get("https://stats.example/player").stats(), 0));
        try {
            StatsNetworkLog.setEnabled(true);
            assertEquals(0, StatsNetworkLog.request(HttpRequest.get("https://example.com/update"), 0));
            assertTrue(StatsNetworkLog.request(HttpRequest.get("https://stats.example/player").stats(), 1) > 0);
        } finally { StatsNetworkLog.setEnabled(false); }
    }

    @Test public void preservesStatsScopeAcrossTimeoutRetryAndProxyCopies() {
        HttpRequest request = HttpRequest.get("https://stats.example/player").stats()
            .header("API-Key", "test-key").timeout(1000).retries(2).proxy(Proxy.NO_PROXY);
        assertTrue(request.statsDiagnostics);
        assertEquals("test-key", request.headers.get("API-Key"));
        assertFalse(HttpRequest.get("https://example.com/update").timeout(1000).statsDiagnostics);
    }

    @Test public void redactsUrlHeadersAndNestedBodyCredentialsWhileKeepingLookupData() {
        HttpRequest request = HttpRequest.post("https://user:password@stats.example/player?uuid=abc&%61pi_key=url%2Bsecret",
            "{\"uuid\":\"abc\",\"nested\":[{\"refresh_token\":\"refresh-secret\"}],\"echo\":\"bearer-secret\"}")
            .header("Authorization", "Bearer bearer-secret").header("X-Myah-Guest", "guest-secret")
            .header("API-Key", "header-secret").header("Accept", "application/json");
        String text = StatsNetworkLog.requestDetails(request);
        for (String secret : new String[] {"user:password", "url%2Bsecret", "header-secret", "guest-secret", "refresh-secret", "bearer-secret"}) {
            assertFalse(secret, text.contains(secret));
        }
        assertTrue(text.contains("POST https://stats.example/player?uuid=abc"));
        assertTrue(text.contains("application/json"));
        assertTrue(text.contains("\"uuid\":\"abc\""));
    }

    @Test public void logsStatusTimingResponseHeadersAndStatsWithSecretsRemoved() {
        HttpRequest request = HttpRequest.get("https://stats.example/player?key=known-secret");
        HttpResponse response = new HttpResponse(429,
            "{\"player\":{\"wins\":42},\"access_token\":\"new-secret\",\"echo\":\"known-secret new-secret\"}",
            Collections.singletonMap("Set-Cookie", Collections.singletonList("session=cookie-secret")), 123);
        String text = StatsNetworkLog.responseDetails(request, response);
        assertTrue(text.contains("status=429 latency=123ms"));
        assertTrue(text.contains("\"wins\":42"));
        assertFalse(text.contains("known-secret"));
        assertFalse(text.contains("new-secret"));
        assertFalse(text.contains("cookie-secret"));
    }

    @Test public void omitsNonJsonBodiesAndInvalidUrlsRatherThanLeakingSecrets() {
        String text = StatsNetworkLog.requestDetails(HttpRequest.post("invalid secret-url", "private HTML or plain text"));
        assertTrue(text.contains("invalid URL omitted"));
        assertTrue(text.contains("non-JSON body omitted"));
        assertFalse(text.contains("secret-url"));
        assertFalse(text.contains("private HTML"));
    }
}
