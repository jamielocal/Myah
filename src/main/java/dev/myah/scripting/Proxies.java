package dev.myah.scripting;

import java.util.ArrayList;
import java.util.List;

/**
 * Default proxy list — loaded at runtime, no file needed.
 * Format per entry: ip:port or ip:port:user:pass. Entries are SOCKS5.
 */
public class Proxies {

    public static final List<String> ProxiesL = new ArrayList<>();

    static {
        // ─── add your proxies here ───────────────────────
        // 1.2.3.4:1080
        // 1.2.3.4:1080:user:pass
        // ─────────────────────────────────────────────────

        // example entries (replace with real ones):
        // ProxiesL.add("1.2.3.4:1080");
        // ProxiesL.add("5.6.7.8:1080:user:pass");
    }
}
