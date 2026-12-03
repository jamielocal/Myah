package dev.myah.debug;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Called on HttpService's network workers, never on the client/render thread. */
public final class StatsNetworkLog {
    private static final AtomicLong IDS = new AtomicLong();
    private static volatile boolean enabled;

    private StatsNetworkLog() { }

    public static boolean isEnabled() { return enabled; }
    public static void setEnabled(boolean value) { enabled = value; }

    public static long request(HttpRequest request, int attempt) {
        if (!enabled || !request.statsDiagnostics) return 0;
        long id = IDS.incrementAndGet();
        MyahLog.info("[STATS HTTP] #" + id + " REQUEST attempt=" + (attempt + 1) + " " + requestDetails(request));
        return id;
    }

    public static void response(long id, HttpRequest request, HttpResponse response) {
        String message = responseMessage(id, request, response);
        if (message != null) MyahLog.info(message);
    }

    static String responseMessage(long id, HttpRequest request, HttpResponse response) {
        if (!enabled || !request.statsDiagnostics) return null;
        // A lookup may already be in progress when /myah log all is enabled.
        long responseId = id == 0 ? IDS.incrementAndGet() : id;
        return "[STATS HTTP] #" + responseId + " RESPONSE "
            + (id == 0 ? "requestStartedBeforeLogging=true " : "") + responseDetails(request, response);
    }

    public static void failure(long id, Exception failure) {
        // Exception messages may include the original URL or credentials.
        if (enabled && id != 0) MyahLog.info("[STATS HTTP] #" + id + " FAILURE " + failure.getClass().getSimpleName());
    }

    static String requestDetails(HttpRequest request) {
        List<String> secrets = secrets(request);
        return request.method + " " + scrub(safeUrl(request.url), secrets)
            + " headers=" + headers(request.headers, secrets) + " body=" + body(request.body, secrets);
    }

    static String responseDetails(HttpRequest request, HttpResponse response) {
        List<String> secrets = secrets(request);
        collectBodySecrets(response.getBody(), secrets);
        for (Map.Entry<String, List<String>> header : response.getHeaders().entrySet()) {
            if (sensitive(header.getKey()) && header.getValue() != null) {
                for (String value : header.getValue()) addSecret(secrets, value);
            }
        }
        return "status=" + response.getStatusCode() + " latency=" + response.getLatencyMs()
            + "ms " + request.method + " " + scrub(safeUrl(request.url), secrets)
            + " headers=" + headers(response.getHeaders(), secrets) + " body=" + body(response.getBody(), secrets);
    }

    private static boolean sensitive(String name) {
        String key = name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return key.endsWith("key") || key.contains("authorization") || key.equals("auth")
            || key.contains("token") || key.contains("cookie") || key.contains("password")
            || key.contains("secret") || key.contains("session") || key.contains("credential")
            || key.equals("xmyahguest") || key.equals("xmyahinstall") || key.equals("installid");
    }

    private static List<String> secrets(HttpRequest request) {
        List<String> result = new ArrayList<String>();
        for (Map.Entry<String, String> header : request.headers.entrySet()) {
            if (sensitive(header.getKey())) addSecret(result, header.getValue());
        }
        try {
            String query = new URI(request.url).getRawQuery();
            if (query != null) for (String part : query.split("&")) {
                String[] pair = part.split("=", 2);
                if (pair.length == 2 && sensitive(decode(pair[0]))) addSecret(result, decode(pair[1]));
            }
        } catch (Exception ignored) { /* Invalid URLs are omitted from diagnostics. */ }
        collectBodySecrets(request.body, result);
        return result;
    }

    private static void addSecret(List<String> secrets, String value) {
        if (value == null || value.isEmpty()) return;
        secrets.add(value);
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) secrets.add(value.substring(7));
    }

    private static void collectBodySecrets(String body, List<String> secrets) {
        if (body == null || body.isEmpty()) return;
        try { collect(new JsonParser().parse(body), secrets); }
        catch (RuntimeException ignored) { /* Non-JSON bodies are omitted. */ }
    }

    private static void collect(JsonElement value, List<String> secrets) {
        if (value.isJsonObject()) for (Map.Entry<String, JsonElement> field : value.getAsJsonObject().entrySet()) {
            if (sensitive(field.getKey())) collectValues(field.getValue(), secrets);
            else collect(field.getValue(), secrets);
        }
        else if (value.isJsonArray()) for (JsonElement child : value.getAsJsonArray()) collect(child, secrets);
    }

    private static void collectValues(JsonElement value, List<String> secrets) {
        if (value.isJsonPrimitive()) addSecret(secrets, value.getAsString());
        else if (value.isJsonArray()) for (JsonElement child : value.getAsJsonArray()) collectValues(child, secrets);
        else if (value.isJsonObject()) for (Map.Entry<String, JsonElement> field : value.getAsJsonObject().entrySet()) collectValues(field.getValue(), secrets);
    }

    private static String safeUrl(String url) {
        try {
            URI uri = new URI(url);
            if (uri.getHost() == null) return "[invalid URL omitted]";
            String result = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() < 0 ? "" : ":" + uri.getPort()) + uri.getRawPath();
            if (uri.getRawQuery() != null) {
                StringBuilder query = new StringBuilder();
                for (String part : uri.getRawQuery().split("&")) {
                    if (query.length() > 0) query.append('&');
                    String[] pair = part.split("=", 2);
                    query.append(pair[0]);
                    if (pair.length == 2) query.append('=').append(sensitive(decode(pair[0])) ? "<redacted>" : pair[1]);
                }
                result += "?" + query;
            }
            return result;
        } catch (Exception ignored) { return "[invalid URL omitted]"; }
    }

    private static String decode(String value) throws Exception { return URLDecoder.decode(value, "UTF-8"); }

    private static String headers(Map<String, ?> headers, List<String> secrets) {
        JsonObject result = new JsonObject();
        for (Map.Entry<String, ?> header : headers.entrySet()) {
            result.add(header.getKey() == null ? "status-line" : header.getKey(), sensitive(header.getKey())
                ? new JsonPrimitive("<redacted>") : new Gson().toJsonTree(header.getValue()));
        }
        return scrub(result.toString(), secrets);
    }

    private static String body(String body, List<String> secrets) {
        if (body == null || body.isEmpty()) return "<empty>";
        String trimmed = body.trim();
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return "[non-JSON body omitted; " + body.length() + " characters]";
        }
        try { return scrub(redact(new JsonParser().parse(body)).toString(), secrets); }
        catch (RuntimeException ignored) { return "[non-JSON body omitted; " + body.length() + " characters]"; }
    }

    private static JsonElement redact(JsonElement value) {
        if (value.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> field : value.getAsJsonObject().entrySet()) {
                result.add(field.getKey(), sensitive(field.getKey()) ? new JsonPrimitive("<redacted>") : redact(field.getValue()));
            }
            return result;
        }
        if (value.isJsonArray()) {
            com.google.gson.JsonArray result = new com.google.gson.JsonArray();
            for (JsonElement child : value.getAsJsonArray()) result.add(redact(child));
            return result;
        }
        return value;
    }

    private static String scrub(String text, List<String> secrets) {
        for (String secret : secrets) {
            text = text.replace(secret, "<redacted>");
            // Also redact escaped JSON and URL-encoded echoes of known credentials.
            String json = new JsonPrimitive(secret).toString();
            text = text.replace(json.substring(1, json.length() - 1), "<redacted>");
            try { text = text.replace(URLEncoder.encode(secret, "UTF-8"), "<redacted>"); }
            catch (Exception ignored) { }
        }
        return text.replace("\r", "\\r").replace("\n", "\\n");
    }
}
