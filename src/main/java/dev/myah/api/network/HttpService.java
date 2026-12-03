package dev.myah.api.network;

import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import dev.myah.debug.StatsNetworkLog;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Central HTTP implementation. Providers only declare requests and normalize responses. */
public final class HttpService {
    private static final String USER_AGENT = "myah/1.0 (Minecraft Forge 1.8.9)";
    private static final long MAX_AUTOMATIC_RETRY_DELAY_MS = TimeUnit.MINUTES.toMillis(1);
    private final TaskExecutor executor;

    public HttpService(TaskExecutor executor) {
        this.executor = executor;
    }

    public CompletableFuture<HttpResponse> execute(final HttpRequest request) {
        return attempt(request, 0);
    }

    private CompletableFuture<HttpResponse> attempt(final HttpRequest request, final int attempt) {
        return executor.supply(new java.util.concurrent.Callable<HttpResponse>() {
            @Override public HttpResponse call() throws Exception { return executeOnce(request, attempt); }
        }).handle(new java.util.function.BiFunction<HttpResponse, Throwable, CompletableFuture<HttpResponse>>() {
            @Override public CompletableFuture<HttpResponse> apply(HttpResponse response, Throwable failure) {
                boolean retry = failure != null || response == null || response.getStatusCode() == 429 || response.getStatusCode() >= 500;
                if (!retry || attempt >= request.retries) {
                    if (failure != null) {
                        CompletableFuture<HttpResponse> failed = new CompletableFuture<HttpResponse>();
                        failed.completeExceptionally(failure);
                        return failed;
                    }
                    return CompletableFuture.completedFuture(response);
                }
                long delay = failure == null ? retryDelay(response, attempt) : 300L * (1L << attempt);
                if (delay > MAX_AUTOMATIC_RETRY_DELAY_MS) return CompletableFuture.completedFuture(response);
                CompletableFuture<HttpResponse> result = new CompletableFuture<HttpResponse>();
                executor.scheduler().schedule(new Runnable() {
                    @Override public void run() { attempt(request, attempt + 1).whenComplete((value, nextFailure) -> {
                        if (nextFailure == null) result.complete(value); else result.completeExceptionally(nextFailure);
                    }); }
                }, delay, TimeUnit.MILLISECONDS);
                return result;
            }
        }).thenCompose(new java.util.function.Function<CompletableFuture<HttpResponse>, CompletableFuture<HttpResponse>>() {
            @Override public CompletableFuture<HttpResponse> apply(CompletableFuture<HttpResponse> value) { return value; }
        });
    }

    private HttpResponse executeOnce(HttpRequest request, int attempt) throws Exception {
        long diagnosticId = StatsNetworkLog.request(request, attempt);
        try {
            long started = System.nanoTime();
            HttpURLConnection connection = (HttpURLConnection) (request.proxy == null
                ? new URL(request.url).openConnection() : new URL(request.url).openConnection(request.proxy));
            dev.myah.api.network.TlsPolicy.configure(connection);
            connection.setConnectTimeout(request.timeoutMs);
            connection.setReadTimeout(request.timeoutMs);
            connection.setRequestMethod(request.method);
            connection.setUseCaches(false);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/json");
            for (Map.Entry<String, String> header : request.headers.entrySet()) {
                connection.setRequestProperty(header.getKey(), header.getValue());
            }
            if (request.body != null) {
                byte[] bytes = request.body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                OutputStream output = connection.getOutputStream();
                output.write(bytes);
                output.close();
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = stream == null ? "" : read(stream);
            long latency = (System.nanoTime() - started) / 1000000L;
            MyahLog.debug("HTTP " + request.method + " completed status=" + status + " latency=" + latency + "ms");
            HttpResponse response = new HttpResponse(status, body, connection.getHeaderFields(), latency);
            StatsNetworkLog.response(diagnosticId, request, response);
            return response;
        } catch (Exception failure) {
            StatsNetworkLog.failure(diagnosticId, failure);
            throw failure;
        }
    }

    private static String read(InputStream stream) throws Exception {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) >= 0) {
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            stream.close();
        }
    }


    static long retryDelay(HttpResponse response, int attempt) {
        long fallback = 300L * (1L << attempt);
        if (response.getStatusCode() != 429) return fallback;
        for (Map.Entry<String, List<String>> header : response.getHeaders().entrySet()) {
            if (!"Retry-After".equalsIgnoreCase(header.getKey()) || header.getValue() == null || header.getValue().isEmpty()) continue;
            try {
                // ponytail: supports delta-seconds; add HTTP-date parsing if a provider emits it.
                long delay = TimeUnit.SECONDS.toMillis(Long.parseLong(header.getValue().get(0).trim()));
                return delay < 0L ? fallback : Math.max(fallback, delay);
            } catch (NumberFormatException ignored) { return fallback; }
        }
        return fallback;
    }
}
