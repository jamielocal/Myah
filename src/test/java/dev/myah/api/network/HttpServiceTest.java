package dev.myah.api.network;

import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class HttpServiceTest {
    @Test public void honorsRetryAfterSecondsForRateLimits() {
        HttpResponse response = new HttpResponse(429, "", Collections.singletonMap("Retry-After", Collections.singletonList("2")), 0L);

        assertEquals(2000L, HttpService.retryDelay(response, 0));
    }
}
