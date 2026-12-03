package dev.myah.api.network;

import java.io.IOException;
import javax.net.ssl.SSLSocket;
import org.junit.Test;
import static org.junit.Assert.*;

public final class TlsPolicyTest {
    @Test public void selectsOnlyModernProtocolsInPreferenceOrder() throws Exception {
        assertArrayEquals(new String[] {"TLSv1.3", "TLSv1.2"},
            TlsPolicy.protocols(new String[] {"SSLv3", "TLSv1", "TLSv1.1", "TLSv1.2", "TLSv1.3"}));
        assertArrayEquals(new String[] {"TLSv1.2"}, TlsPolicy.protocols(new String[] {"TLSv1", "TLSv1.2"}));
    }

    @Test(expected = IOException.class) public void rejectsLegacyOnlyRuntimes() throws Exception {
        TlsPolicy.protocols(new String[] {"SSLv3", "TLSv1", "TLSv1.1"});
    }

    @Test public void factoryCreatesSocketsWithNoLegacyProtocolsEnabled() throws Exception {
        try (SSLSocket socket = (SSLSocket) TlsPolicy.socketFactory().createSocket()) {
            assertTrue(socket.getEnabledProtocols().length > 0);
            for (String protocol : socket.getEnabledProtocols()) {
                assertTrue(protocol, "TLSv1.2".equals(protocol) || "TLSv1.3".equals(protocol));
            }
        }
    }
}
