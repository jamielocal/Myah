package dev.myah.account;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class AccountStatusServiceTest {
    @Test public void skipsChecksWhileConnectingOrConnected() {
        assertFalse(AccountStatusService.permitsCheck(true, false));
        assertFalse(AccountStatusService.permitsCheck(false, true));
        assertTrue(AccountStatusService.permitsCheck(false, false));
    }
}
