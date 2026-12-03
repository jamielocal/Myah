package dev.myah.api.network;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class HttpResponse {
    private final int statusCode;
    private final String body;
    private final Map<String, List<String>> headers;
    private final long latencyMs;

    public HttpResponse(int statusCode, String body, Map<String, List<String>> headers, long latencyMs) {
        this.statusCode = statusCode;
        this.body = body;
        this.headers = headers == null ? Collections.<String, List<String>>emptyMap() : headers;
        this.latencyMs = latencyMs;
    }

    public int getStatusCode() { return statusCode; }
    public String getBody() { return body; }
    public Map<String, List<String>> getHeaders() { return headers; }
    public long getLatencyMs() { return latencyMs; }
}

