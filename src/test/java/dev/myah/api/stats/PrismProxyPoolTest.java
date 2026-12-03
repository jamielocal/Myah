package dev.myah.api.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.net.InetSocketAddress;
import java.net.Proxy;
import org.junit.Test;

public final class PrismProxyPoolTest {
    @Test public void parsesSocksAndHttpProxyLines() {
        Proxy socks = PrismProxyPool.parse("127.0.0.1:1080");
        Proxy http = PrismProxyPool.parse("https://proxy.example:8443");

        assertEquals(Proxy.Type.SOCKS, socks.type());
        assertEquals(1080, ((InetSocketAddress) socks.address()).getPort());
        assertEquals(Proxy.Type.HTTP, http.type());
        assertEquals(8443, ((InetSocketAddress) http.address()).getPort());
    }

    @Test public void rejectsAuthenticatedProxyLines() {
        try {
            PrismProxyPool.parse("socks5://user:password@proxy.example:1080");
            fail("Expected authenticated proxy to be rejected");
        } catch (IllegalArgumentException expected) {
            // Prism proxy rotation intentionally never receives proxy credentials.
        }
    }
}
