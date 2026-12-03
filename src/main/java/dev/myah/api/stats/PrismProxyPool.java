package dev.myah.api.stats;

import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/** Loads an optional local proxy list and selects a different proxy for each Prism request. */
final class PrismProxyPool {
    private final TaskExecutor executor;
    private final AtomicInteger next = new AtomicInteger();
    private volatile String loadedFile = "";
    private volatile List<Proxy> proxies = Collections.emptyList();
    private CompletableFuture<List<Proxy>> loading;
    private String loadingFile = "";

    PrismProxyPool(TaskExecutor executor) {
        this.executor = executor;
    }

    CompletableFuture<Proxy> nextProxy(boolean enabled, String file) {
        String path = file == null ? "" : file.trim();
        if (!enabled || path.isEmpty() || executor == null) return CompletableFuture.completedFuture(null);
        return load(path).thenApply(new java.util.function.Function<List<Proxy>, Proxy>() {
            @Override public Proxy apply(List<Proxy> ignored) { return pick(); }
        });
    }

    synchronized void clear() {
        loadedFile = "";
        proxies = Collections.emptyList();
        loading = null;
        loadingFile = "";
        next.set(0);
    }

    private synchronized CompletableFuture<List<Proxy>> load(final String file) {
        if (file.equals(loadedFile)) return CompletableFuture.completedFuture(proxies);
        if (loading != null && file.equals(loadingFile)) return loading;
        loadingFile = file;
        loading = executor.supply(new java.util.concurrent.Callable<List<Proxy>>() {
            @Override public List<Proxy> call() {
                try {
                    return read(new File(file));
                } catch (Exception failure) {
                    MyahLog.warn("Prism proxy list could not be loaded", failure);
                    return Collections.emptyList();
                }
            }
        }).thenApply(new java.util.function.Function<List<Proxy>, List<Proxy>>() {
            @Override public List<Proxy> apply(List<Proxy> result) {
                synchronized (PrismProxyPool.this) {
                    if (file.equals(loadingFile)) {
                        loadedFile = file;
                        proxies = result;
                        loading = null;
                    }
                }
                if (result.isEmpty()) MyahLog.warn("Prism proxy list has no valid unauthenticated SOCKS5, HTTP, or HTTPS proxies");
                return result;
            }
        });
        return loading;
    }

    private Proxy pick() {
        List<Proxy> current = proxies;
        if (current.isEmpty()) return null;
        return current.get((next.getAndIncrement() & Integer.MAX_VALUE) % current.size());
    }

    private static List<Proxy> read(File file) throws Exception {
        if (!file.isFile()) throw new IllegalArgumentException("Proxy file is unavailable");
        List<Proxy> result = new ArrayList<Proxy>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                try {
                    if (!line.trim().isEmpty() && !line.trim().startsWith("#")) result.add(parse(line));
                } catch (IllegalArgumentException ignored) {
                    // One malformed line must not disable the rest of the list.
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    static Proxy parse(String line) {
        String value = line == null ? "" : line.trim();
        if (value.regionMatches(true, 0, "socks5:", 0, 7) && !value.regionMatches(true, 0, "socks5://", 0, 9)) {
            value = "socks5://" + value.substring(7);
        } else if (!value.contains("://")) {
            value = "socks5://" + value;
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
            if (uri.getUserInfo() != null || uri.getHost() == null || uri.getPort() < 1 || uri.getPort() > 65535) {
                throw new IllegalArgumentException("Invalid Prism proxy");
            }
            Proxy.Type type = "socks5".equals(scheme) ? Proxy.Type.SOCKS
                : ("http".equals(scheme) || "https".equals(scheme) ? Proxy.Type.HTTP : null);
            if (type == null) throw new IllegalArgumentException("Unsupported Prism proxy");
            return new Proxy(type, InetSocketAddress.createUnresolved(uri.getHost(), uri.getPort()));
        } catch (Exception failure) {
            throw new IllegalArgumentException("Invalid Prism proxy", failure);
        }
    }
}
