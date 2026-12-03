package dev.myah.api.stats;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class MyahStatsServiceTest {
    @Test public void derivesHttpOriginFromUserSocketEndpoint() {
        assertEquals("http://127.0.0.1:3712", MyahStatsService.serviceBase("ws://127.0.0.1:3712/v1/socket"));
        assertEquals("https://example.com", MyahStatsService.serviceBase("wss://example.com/v1/socket"));
        assertEquals("", MyahStatsService.serviceBase("https://example.com/v1/socket"));
    }
}
