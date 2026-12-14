package dev.myah.core;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ClientIdentityTest {
    @Test public void identifiesTheReportedClientBrand() {
        assertEquals("OneClient", ClientIdentity.displayName("oneclient"));
        assertEquals("Forge", ClientIdentity.displayName("fml,forge"));
        assertEquals("Fabric", ClientIdentity.displayName("fabric"));
        assertEquals("Vanilla", ClientIdentity.displayName("vanilla"));
        assertEquals("Lunar Client", ClientIdentity.displayName("lunarclient"));
        assertEquals("Custom Client", ClientIdentity.displayName(" Custom Client "));
    }

    @Test public void handlesMissingAndOversizedBrands() {
        assertEquals("Unknown", ClientIdentity.displayName(null));
        assertEquals("Unknown", ClientIdentity.displayName(" "));
        assertTrue(ClientIdentity.displayName(new String(new char[100]).replace('\0', 'x')).length() <= 40);
    }

    @Test public void detectsOneClientsForgeCompatLoaderByClassName() {
        org.junit.Assert.assertTrue(ClientIdentity.classPresent("java.lang.String"));
        // Forge Compat is not on the test classpath, so a plain Forge/dev environment is not OneClient.
        org.junit.Assert.assertFalse(ClientIdentity.classPresent(ClientIdentity.FORGE_COMPAT_CLASS));
    }
}
