package dev.myah.api.network;

import java.util.LinkedHashMap;
import java.util.Map;
import java.net.Proxy;

public final class HttpRequest {
    public final String method;
    public final String url;
    public final String body;
    public final Map<String, String> headers = new LinkedHashMap<String, String>();
    public final int timeoutMs;
    public final int retries;
    public final Proxy proxy;
    public boolean statsDiagnostics;

    private HttpRequest(String method, String url, String body, int timeoutMs, int retries) {
        this(method, url, body, timeoutMs, retries, null);
    }

    private HttpRequest(String method, String url, String body, int timeoutMs, int retries, Proxy proxy) {
        this.method = method;
        this.url = url;
        this.body = body;
        this.timeoutMs = timeoutMs;
        this.retries = retries;
        this.proxy = proxy;
    }

    public static HttpRequest get(String url) { return new HttpRequest("GET", url, null, 7000, 1); }
    public static HttpRequest post(String url, String body) { return new HttpRequest("POST", url, body, 7000, 1); }
    public static HttpRequest put(String url) { return new HttpRequest("PUT", url, null, 12000, 0); }
    public HttpRequest stats() { statsDiagnostics = true; return this; }
    public HttpRequest header(String key, String value) { headers.put(key, value); return this; }
    public HttpRequest timeout(int value) { return new HttpRequestCopy(this, value, retries).copy(); }
    public HttpRequest retries(int value) { return new HttpRequestCopy(this, timeoutMs, value).copy(); }
    public HttpRequest proxy(Proxy value) {
        HttpRequest copy = new HttpRequest(method, url, body, timeoutMs, retries, value);
        copy.headers.putAll(headers);
        copy.statsDiagnostics = statsDiagnostics;
        return copy;
    }

    private static final class HttpRequestCopy {
        private final HttpRequest source;
        private final int timeout;
        private final int retryCount;
        private HttpRequestCopy(HttpRequest source, int timeout, int retryCount) { this.source = source; this.timeout = timeout; this.retryCount = retryCount; }
        private HttpRequest copy() {
            HttpRequest copy = new HttpRequest(source.method, source.url, source.body, timeout, retryCount, source.proxy);
            copy.headers.putAll(source.headers);
            copy.statsDiagnostics = source.statsDiagnostics;
            return copy;
        }
    }
}
