package dev.myah.account;

import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MinecraftProfileServiceTest {
    private static final String UUID = "123456781234123412341234567890ab";

    @Test public void changesTheRealProfileNameUsingOneNonRetriedPut() {
        List<HttpRequest> requests = new ArrayList<HttpRequest>();
        MinecraftProfileService service = new MinecraftProfileService(request -> {
            requests.add(request);
            if (request.url.endsWith("namechange")) {
                return response(200, "{\"nameChangeAllowed\":true}");
            }
            if (request.url.endsWith("available")) {
                return response(200, "{\"status\":\"AVAILABLE\"}");
            }
            return response(200, "{\"id\":\"" + UUID + "\",\"name\":\"New_Name\"}");
        });
        assertEquals("New_Name", service.rename("test-token", "New_Name").join());
        assertEquals(3, requests.size());
        HttpRequest mutation = requests.get(2);
        assertEquals("PUT", mutation.method);
        assertEquals("https://api.minecraftservices.com/minecraft/profile/name/New_Name", mutation.url);
        assertEquals("Bearer test-token", mutation.headers.get("Authorization"));
        assertEquals(0, mutation.retries);
        assertNull(mutation.body);
    }

    @Test public void refusesTakenNamesAndCooldownWithoutChangingProfile() {
        List<HttpRequest> requests = new ArrayList<HttpRequest>();
        MinecraftProfileService cooldown = new MinecraftProfileService(request -> {
            requests.add(request);
            return response(200, "{\"nameChangeAllowed\":false}");
        });
        assertFailure(cooldown.rename("test-token", "New_Name"), "cooldown");
        assertEquals(1, requests.size());
        requests.clear();
        MinecraftProfileService taken = new MinecraftProfileService(request -> {
            requests.add(request);
            return response(200, request.url.endsWith("namechange") ? "{\"nameChangeAllowed\":true}"
                : "{\"status\":\"DUPLICATE\"}");
        });
        assertFailure(taken.rename("test-token", "New_Name"), "taken");
        assertEquals(2, requests.size());
        for (HttpRequest request : requests) {
            assertEquals("GET", request.method);
        }
    }

    @Test public void verifiesTokenOwnershipWithCompactOrDashedUuid() {
        MinecraftProfileService service = new MinecraftProfileService(request -> response(200, "{\"id\":\"" + UUID + "\"}"));
        service.verifyProfile("test-token", "12345678-1234-1234-1234-1234567890ab").join();
        assertFailure(service.verifyProfile("test-token", "ffffffffffffffffffffffffffffffff"), "another Minecraft account");
        assertEquals(java.util.UUID.fromString("12345678-1234-1234-1234-1234567890ab"), MinecraftProfileService.profileUuid(UUID));
    }

    @Test public void rejectsInvalidNamesAndOfflineTokensBeforeNetworkWork() {
        MinecraftProfileService service = new MinecraftProfileService(request -> {
            fail("Invalid input must not make a network request");
            return response(500, "");
        });
        for (String name : new String[] {"ab", "x/y", "name with spaces", "12345678901234567"}) {
            assertFailure(service.rename("test-token", name), "3-16");
        }
        assertFailure(service.rename("0", "New_Name"), "authenticated");
    }

    @Test public void redactsServerBodiesAndHandlesExpiredSessionsAndLimits() {
        for (int status : new int[] {401, 403, 429, 500}) {
            MinecraftProfileService service = new MinecraftProfileService(request -> response(status, "SECRET_VALUE"));
            try {
                service.rename("test-token", "New_Name").join();
                fail("Expected rejected request");
            } catch (CompletionException failure) {
                assertFalse(failure.getCause().getMessage().contains("SECRET_VALUE"));
                assertFalse(failure.getCause().getMessage().contains("test-token"));
            }
        }
    }

    private static CompletableFuture<HttpResponse> response(int status, String body) {
        return CompletableFuture.completedFuture(new HttpResponse(status, body, Collections.emptyMap(), 0L));
    }

    private static void assertFailure(CompletableFuture<?> task, String message) {
        try {
            task.join();
            fail("Expected rejected change");
        } catch (CompletionException failure) {
            assertTrue(failure.getCause().getMessage(), failure.getCause().getMessage().contains(message));
        }
    }
}
