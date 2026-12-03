package dev.myah.account;

import static org.junit.Assert.assertEquals;
import java.util.UUID;
import org.junit.Test;

public final class AccountSessionTest {
    @Test
    public void createsVanillaCompatibleOfflineUuid() {
        assertEquals(UUID.fromString("5627dd98-e6be-3c21-b8a8-e92344183641"), AccountSession.offlineUuid("Steve"));
    }
}
