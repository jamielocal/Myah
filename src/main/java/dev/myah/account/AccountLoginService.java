package dev.myah.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.myah.api.network.HttpRequest;
import dev.myah.api.network.HttpResponse;
import dev.myah.api.network.HttpService;
import dev.myah.config.MyahConfig;
import dev.myah.core.TaskExecutor;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

/** Small, dependency-free Microsoft/Xbox/Minecraft authentication client. */
public final class AccountLoginService {
    public static final String REFRESH_CLIENT_ID = "00000000402b5328";
    private static final String LEGACY_AUTH_URL = "https://login.live.com/oauth20_authorize.srf";
    private static final String LEGACY_TOKEN_URL = "https://login.live.com/oauth20_token.srf";
    private static final String REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf";
    private static final String XBL_URL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String MINECRAFT_TOKEN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox";
    private static final String ENTITLEMENTS_URL = "https://api.minecraftservices.com/entitlements/license?requestId=auth";
    private static final String PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";
    private static final String LEGACY_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
    private static final String COOKIE_OAUTH_URL = "https://login.live.com/oauth20_authorize.srf?client_id="
        + REFRESH_CLIENT_ID + "&redirect_uri=https%3A%2F%2Flogin.live.com%2Foauth20_desktop.srf"
        + "&response_type=token&scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL&prompt=none";
    private static final List<String> COOKIE_ORDER = Arrays.asList("__Host-MSAAUTH", "__Host-MSAAUTHP", "JSHP", "JSH");

    private final HttpService http;
    private final TaskExecutor executor;
    private final MyahConfig.AccountCheck accountCheck;
    private final Random random = new Random();

    public AccountLoginService(HttpService http) {
        this(http, null, null);
    }

    public AccountLoginService(HttpService http, TaskExecutor executor, MyahConfig.AccountCheck accountCheck) {
        this.http = http;
        this.executor = executor;
        this.accountCheck = accountCheck;
    }

    public static String authorizationUrl() {
        return LEGACY_AUTH_URL + "?client_id=" + encode(REFRESH_CLIENT_ID)
            + "&response_type=code&redirect_uri=" + encode(REDIRECT_URI)
            + "&scope=" + encode(LEGACY_SCOPE) + "&prompt=select_account";
    }

    public static String authorizationCode(String input) {
        String value = input == null ? "" : input.trim();
        if (blank(value)) throw new IllegalArgumentException("Paste the OAuth redirect URL or authorization code");
        if (!value.contains("?") && !value.startsWith("code=")) return value;
        String query = value.startsWith("code=") ? value : value.substring(value.indexOf('?') + 1);
        int fragment = query.indexOf('#');
        if (fragment >= 0) query = query.substring(0, fragment);
        for (String pair : query.split("&")) {
            int equals = pair.indexOf('=');
            if (equals < 0) continue;
            String key = decode(pair.substring(0, equals));
            if ("code".equals(key)) return decode(pair.substring(equals + 1));
            if ("error".equals(key)) throw new IllegalArgumentException("Microsoft OAuth returned " + decode(pair.substring(equals + 1)));
        }
        throw new IllegalArgumentException("The OAuth redirect did not contain a code");
    }

    public CompletableFuture<LoginResult> loginWithRefreshToken(String refreshToken) {
        return diagnose(loginWithRefreshTokenUnchecked(refreshToken));
    }

    public CompletableFuture<LoginResult> loginWithAuthorizationCode(String input) {
        return diagnose(loginWithAuthorizationCodeUnchecked(input));
    }

    public CompletableFuture<LoginResult> loginWithCookieFile(File file) {
        return diagnose(loginWithCookieFileUnchecked(file));
    }

    public CompletableFuture<LoginResult> loginWithSessionToken(String sessionToken) {
        return diagnose(loginWithSessionTokenUnchecked(sessionToken));
    }

    public CompletableFuture<LoginResult> loginWithCookies(String header) {
        return diagnose(loginWithCookiesUnchecked(header));
    }

    private CompletableFuture<LoginResult> diagnose(CompletableFuture<LoginResult> task) {
        return task.whenComplete((result, failure) -> {
            if (failure != null) {
                dev.myah.debug.MyahLog.enableDebugForFailure("Minecraft login", failure);
            }
        });
    }

    private CompletableFuture<LoginResult> loginWithRefreshTokenUnchecked(String refreshToken) {
        if (blank(refreshToken)) return failed(new LoginException("Enter a refresh token"));
        HttpRequest request = form(LEGACY_TOKEN_URL,
            "client_id", REFRESH_CLIENT_ID,
            "grant_type", "refresh_token",
            "redirect_uri", REDIRECT_URI,
            "refresh_token", refreshToken,
            "scope", LEGACY_SCOPE);
        return loginProxy().thenCompose(proxy -> oauthResult(request, refreshToken, proxy));
    }

    private CompletableFuture<LoginResult> loginWithAuthorizationCodeUnchecked(String input) {
        final String code;
        try {
            code = authorizationCode(input);
        } catch (IllegalArgumentException exception) {
            return failed(new LoginException(exception.getMessage()));
        }
        HttpRequest request = form(LEGACY_TOKEN_URL,
            "client_id", REFRESH_CLIENT_ID,
            "grant_type", "authorization_code",
            "redirect_uri", REDIRECT_URI,
            "code", code,
            "scope", LEGACY_SCOPE);
        return loginProxy().thenCompose(proxy -> oauthResult(request, "", proxy));
    }

    /** Imports user-selected Microsoft browser cookies; cookie contents are never logged. */
    private CompletableFuture<LoginResult> loginWithCookieFileUnchecked(File file) {
        if (file == null || !file.isFile()) return failed(new LoginException("Choose a valid cookie file"));
        if (executor == null) return failed(new LoginException("Cookie login is unavailable"));
        return executor.supply(new java.util.concurrent.Callable<String>() {
            @Override public String call() throws Exception {
                return cookieHeader(readText(file));
            }
        }).thenCompose(this::loginWithCookiesUnchecked);
    }

    /** Uses a Minecraft services access token and verifies its profile before switching sessions. */
    private CompletableFuture<LoginResult> loginWithSessionTokenUnchecked(String sessionToken) {
        if (blank(sessionToken)) return failed(new LoginException("Enter a Minecraft session token"));
        return loginProxy().thenCompose(proxy -> json(HttpRequest.get(PROFILE_URL)
            .header("Authorization", "Bearer " + sessionToken.trim()), proxy).thenApply(profile ->
                new LoginResult(required(profile, "name", "Minecraft did not return a profile name"),
                    required(profile, "id", "Minecraft did not return a profile UUID"), sessionToken.trim(), "", sessionToken.trim())));
    }

    private CompletableFuture<LoginResult> oauthResult(HttpRequest request, String originalRefreshToken, Proxy proxy) {
        return json(request, proxy).thenCompose(token -> {
            String access = required(token, "access_token", "Microsoft did not return an access token");
            String rotated = value(token, "refresh_token");
            String savedRefreshToken = blank(rotated) ? originalRefreshToken : rotated;
            if (blank(savedRefreshToken)) return failed(new LoginException("Microsoft did not return a refresh token"));
            return minecraftLogin(access, "t=", savedRefreshToken, savedRefreshToken, proxy);
        });
    }

    private CompletableFuture<LoginResult> loginWithCookiesUnchecked(String header) {
        if (blank(header)) return failed(new LoginException("No valid Microsoft auth cookies found"));
        if (executor == null) return failed(new LoginException("Cookie login is unavailable"));
        return loginProxy().thenCompose(proxy -> executor.supply(new java.util.concurrent.Callable<String>() {
            @Override public String call() throws Exception { return microsoftAccessToken(header, proxy); }
        }).thenCompose(access -> minecraftLogin(access, "t=", "", header, proxy)));
    }

    private CompletableFuture<LoginResult> minecraftLogin(String microsoftAccessToken, String ticketPrefix, String refreshToken,
                                                          String accountSecret, Proxy proxy) {
        JsonObject payload = new JsonObject();
        JsonObject properties = new JsonObject();
        properties.addProperty("AuthMethod", "RPS");
        properties.addProperty("SiteName", "user.auth.xboxlive.com");
        properties.addProperty("RpsTicket", ticketPrefix + microsoftAccessToken);
        payload.add("Properties", properties);
        payload.addProperty("RelyingParty", "http://auth.xboxlive.com");
        payload.addProperty("TokenType", "JWT");

        return json(jsonRequest(XBL_URL, payload), proxy).thenCompose(xbl -> {
            String xblToken = required(xbl, "Token", "Xbox Live did not return a token");
            String userHash = displayClaim(xbl, "Xbox Live did not return a user hash");
            JsonObject xstsPayload = new JsonObject();
            JsonObject xstsProperties = new JsonObject();
            JsonArray userTokens = new JsonArray();
            userTokens.add(new JsonPrimitive(xblToken));
            xstsProperties.addProperty("SandboxId", "RETAIL");
            xstsProperties.add("UserTokens", userTokens);
            xstsPayload.add("Properties", xstsProperties);
            xstsPayload.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
            xstsPayload.addProperty("TokenType", "JWT");
            return json(jsonRequest(XSTS_URL, xstsPayload), proxy).thenCompose(xsts -> {
                String xstsToken = required(xsts, "Token", "Xbox security did not return a token");
                JsonObject minecraftPayload = new JsonObject();
                minecraftPayload.addProperty("identityToken", "XBL3.0 x=" + userHash + ";" + xstsToken);
                return json(jsonRequest(MINECRAFT_TOKEN_URL, minecraftPayload), proxy).thenCompose(minecraft -> {
                    String minecraftToken = required(minecraft, "access_token", "Minecraft Services did not return an access token");
                    return json(HttpRequest.get(ENTITLEMENTS_URL).header("Authorization", "Bearer " + minecraftToken), proxy).thenCompose(entitlements -> {
                        if (!entitlements.has("items") || !entitlements.get("items").isJsonArray() || entitlements.getAsJsonArray("items").size() == 0) {
                            return failed(new LoginException("This Microsoft account does not own Minecraft"));
                        }
                        return json(HttpRequest.get(PROFILE_URL).header("Authorization", "Bearer " + minecraftToken), proxy).thenApply(profile ->
                            new LoginResult(required(profile, "name", "Minecraft did not return a profile name"),
                                required(profile, "id", "Minecraft did not return a profile UUID"), minecraftToken, refreshToken, accountSecret));
                    });
                });
            });
        });
    }

    private CompletableFuture<JsonObject> json(HttpRequest request, Proxy proxy) {
        return http.execute(proxy == null ? request : request.proxy(proxy)).thenApply(response -> {
            if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
                throw new java.util.concurrent.CompletionException(new LoginException(errorMessage(response, "Authentication request failed")));
            }
            try {
                return new JsonParser().parse(response.getBody()).getAsJsonObject();
            } catch (Exception exception) {
                throw new java.util.concurrent.CompletionException(new LoginException("Authentication service returned invalid JSON"));
            }
        });
    }

    private CompletableFuture<Proxy> loginProxy() {
        if (accountCheck == null || !accountCheck.oauthProxyEnabled) return CompletableFuture.completedFuture(null);
        if (executor == null) return failed(new LoginException("OAuth proxy support is unavailable"));
        return executor.supply(new java.util.concurrent.Callable<Proxy>() {
            @Override public Proxy call() throws Exception { return loadLoginProxy(); }
        });
    }

    private Proxy loadLoginProxy() throws Exception {
        File file = new File(accountCheck.oauthProxyFile);
        if (!file.isFile()) throw new LoginException("OAuth proxy file is unavailable");
        List<Proxy> proxies = new ArrayList<Proxy>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                try { if (!line.trim().isEmpty() && !line.trim().startsWith("#")) proxies.add(parseLoginProxy(line)); }
                catch (IllegalArgumentException ignored) { }
            }
        }
        if (proxies.isEmpty()) throw new LoginException("OAuth proxy file has no valid SOCKS5 or HTTPS proxies");
        return proxies.get(random.nextInt(proxies.size()));
    }

    static Proxy parseLoginProxy(String line) {
        String value = line == null ? "" : line.trim();
        if (value.regionMatches(true, 0, "socks5:", 0, 7) && !value.regionMatches(true, 0, "socks5://", 0, 9)) value = "socks5://" + value.substring(7);
        else if (!value.contains("://")) value = "socks5://" + value;
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            if (uri.getUserInfo() != null || uri.getHost() == null || uri.getPort() < 1 || uri.getPort() > 65535) throw new IllegalArgumentException("Invalid OAuth proxy");
            Proxy.Type type = "socks5".equals(scheme) ? Proxy.Type.SOCKS : ("http".equals(scheme) || "https".equals(scheme) ? Proxy.Type.HTTP : null);
            if (type == null) throw new IllegalArgumentException("Only SOCKS5 or HTTPS proxies are supported");
            return new Proxy(type, InetSocketAddress.createUnresolved(uri.getHost(), uri.getPort()));
        } catch (Exception failure) {
            throw new IllegalArgumentException("Invalid OAuth proxy", failure);
        }
    }

    static String cookieHeader(String content) {
        Map<String, String> cookies = new LinkedHashMap<String, String>();
        String value = content == null ? "" : content.trim();
        if (value.startsWith("[") || value.startsWith("{")) {
            try {
                JsonElement root = new JsonParser().parse(value);
                JsonArray entries = root.isJsonArray() ? root.getAsJsonArray()
                    : root.isJsonObject() && root.getAsJsonObject().has("cookies") && root.getAsJsonObject().get("cookies").isJsonArray()
                        ? root.getAsJsonObject().getAsJsonArray("cookies") : null;
                if (entries != null) {
                    for (JsonElement entry : entries) if (entry.isJsonObject()) {
                        JsonObject cookie = entry.getAsJsonObject();
                        String domain = value(cookie, "domain");
                        if (blank(domain)) domain = value(cookie, "host");
                        putCookie(cookies, value(cookie, "name"), value(cookie, "value"), domain);
                    }
                    return orderedCookies(cookies);
                }
            } catch (Exception ignored) { }
        }
        for (String line : value.split("\\r?\\n")) {
            String[] parts = line.trim().split("\\t", 7);
            if (parts.length >= 7) putCookie(cookies, parts[5].trim(), parts[6].trim(), parts[0].trim());
        }
        if (cookies.isEmpty()) {
            for (String entry : value.replace('\r', ';').replace('\n', ';').split(";")) {
                int separator = entry.indexOf('=');
                if (separator > 0) putCookie(cookies, entry.substring(0, separator).trim(), entry.substring(separator + 1).trim(), "");
            }
        }
        String header = orderedCookies(cookies);
        if (blank(header)) throw new IllegalArgumentException("No valid Microsoft auth cookies found");
        return header;
    }

    static String accessTokenFromRedirect(String redirect) {
        try {
            URI uri = new URI(redirect);
            String token = parameter(uri.getRawFragment(), "access_token");
            return blank(token) ? parameter(uri.getRawQuery(), "access_token") : token;
        } catch (Exception ignored) { return ""; }
    }

    private static String microsoftAccessToken(String header, Proxy proxy) throws Exception {
        Map<String, String> cookies = cookieMap(header);
        if (!hasMicrosoftAuthCookie(cookies)) throw new LoginException("Cookie file is missing Microsoft auth cookies");
        String current = COOKIE_OAUTH_URL;
        for (int hop = 0; hop < 12; hop++) {
            URI uri = new URI(current);
            HttpURLConnection connection = (HttpURLConnection) (proxy == null
                ? new URL(current).openConnection() : new URL(current).openConnection(proxy));
            dev.myah.api.network.TlsPolicy.configure(connection);
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(7000);
                connection.setReadTimeout(7000);
                connection.setRequestProperty("User-Agent", "Mozilla/5.0");
                connection.setRequestProperty("Accept", "*/*");
                if ("login.live.com".equalsIgnoreCase(uri.getHost())) connection.setRequestProperty("Cookie", orderedCookies(cookies));
                int status = connection.getResponseCode();
                mergeCookies(cookies, connection);
                String location = connection.getHeaderField("Location");
                if (blank(location)) throw new LoginException(status == 200 ? "Cookies were rejected or expired" : "Cookie sign-in returned HTTP " + status);
                URI redirect = uri.resolve(location);
                String error = parameter(redirect.getRawFragment(), "error_description");
                if (blank(error)) error = parameter(redirect.getRawQuery(), "error_description");
                if (!blank(error)) throw new LoginException("Microsoft cookie sign-in failed: " + error);
                String token = accessTokenFromRedirect(redirect.toString());
                if (!blank(token)) return token;
                if (status < 300 || status >= 400 || !trustedOAuthHost(redirect.getHost())) throw new LoginException("Cookie sign-in did not return a Microsoft token");
                current = redirect.toString();
            } finally {
                connection.disconnect();
            }
        }
        throw new LoginException("Cookie sign-in redirected too many times");
    }

    private static Map<String, String> cookieMap(String header) {
        Map<String, String> result = new LinkedHashMap<String, String>();
        for (String entry : header.split(";")) {
            int separator = entry.indexOf('=');
            if (separator > 0) result.put(entry.substring(0, separator).trim(), entry.substring(separator + 1).trim());
        }
        return result;
    }

    private static void mergeCookies(Map<String, String> cookies, HttpURLConnection connection) {
        for (Map.Entry<String, List<String>> header : connection.getHeaderFields().entrySet()) {
            if (header.getKey() == null || !"Set-Cookie".equalsIgnoreCase(header.getKey()) || header.getValue() == null) continue;
            for (String value : header.getValue()) {
                int end = value == null ? -1 : value.indexOf(';');
                String pair = end < 0 ? value : value.substring(0, end);
                int separator = pair.indexOf('=');
                if (separator > 0) cookies.put(pair.substring(0, separator).trim(), pair.substring(separator + 1).trim());
            }
        }
    }

    private static void putCookie(Map<String, String> cookies, String name, String value, String domain) {
        if (blank(name) || blank(value) || (!blank(domain) && !relevantCookieDomain(domain))) return;
        cookies.put(name.trim(), value.trim());
    }

    private static String orderedCookies(Map<String, String> cookies) {
        StringBuilder result = new StringBuilder();
        List<String> names = new ArrayList<String>(COOKIE_ORDER);
        for (String name : cookies.keySet()) if (!names.contains(name)) names.add(name);
        for (String name : names) if (cookies.containsKey(name)) {
            if (result.length() > 0) result.append("; ");
            result.append(name).append('=').append(cookies.get(name));
        }
        return result.toString();
    }

    private static boolean hasMicrosoftAuthCookie(Map<String, String> cookies) {
        return cookies.containsKey("__Host-MSAAUTH") || cookies.containsKey("__Host-MSAAUTHP")
            || cookies.containsKey("JSH") || cookies.containsKey("JSHP");
    }

    private static boolean relevantCookieDomain(String domain) {
        String value = domain.toLowerCase(java.util.Locale.ROOT);
        return value.contains("live.com") || value.contains("microsoft.com") || value.contains("microsoftonline.com");
    }

    private static boolean trustedOAuthHost(String host) {
        String value = host == null ? "" : host.toLowerCase(java.util.Locale.ROOT);
        return "login.live.com".equals(value) || value.endsWith(".live.com") || value.endsWith(".microsoft.com")
            || value.endsWith(".microsoftonline.com") || value.endsWith(".xboxlive.com");
    }

    private static String parameter(String source, String name) {
        if (blank(source)) return "";
        for (String pair : source.split("&")) {
            int separator = pair.indexOf('=');
            if (separator >= 0 && name.equals(decode(pair.substring(0, separator)))) return decode(pair.substring(separator + 1));
        }
        return "";
    }

    private static String readText(File file) throws Exception {
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) result.append(line).append('\n');
        }
        return result.toString();
    }

    private static HttpRequest jsonRequest(String url, JsonObject body) {
        return HttpRequest.post(url, body.toString()).header("Content-Type", "application/json; charset=UTF-8");
    }

    private static HttpRequest form(String url, String... values) {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < values.length; i += 2) {
            if (i > 0) body.append('&');
            body.append(encode(values[i])).append('=').append(encode(values[i + 1]));
        }
        return HttpRequest.post(url, body.toString()).header("Content-Type", "application/x-www-form-urlencoded");
    }

    private static String encode(String value) {
        try { return URLEncoder.encode(value == null ? "" : value, "UTF-8"); }
        catch (Exception exception) { throw new IllegalStateException(exception); }
    }

    private static String decode(String value) {
        try { return URLDecoder.decode(value, "UTF-8"); }
        catch (Exception exception) { throw new IllegalArgumentException("The OAuth response was not valid", exception); }
    }

    private static String displayClaim(JsonObject body, String error) {
        if (!body.has("DisplayClaims") || !body.get("DisplayClaims").isJsonObject()) throw new java.util.concurrent.CompletionException(new LoginException(error));
        JsonObject claims = body.getAsJsonObject("DisplayClaims");
        if (!claims.has("xui") || !claims.get("xui").isJsonArray() || claims.getAsJsonArray("xui").size() == 0) throw new java.util.concurrent.CompletionException(new LoginException(error));
        return required(claims.getAsJsonArray("xui").get(0).getAsJsonObject(), "uhs", error);
    }

    private static String required(JsonObject body, String key, String error) {
        String value = value(body, key);
        if (blank(value)) throw new java.util.concurrent.CompletionException(new LoginException(error));
        return value;
    }

    private static String value(JsonObject body, String key) {
        return body != null && body.has(key) && !body.get(key).isJsonNull() ? body.get(key).getAsString() : "";
    }

    private static String errorMessage(HttpResponse response, String fallback) {
        try {
            JsonObject body = new JsonParser().parse(response.getBody()).getAsJsonObject();
            String description = value(body, "error_description");
            if (!blank(description)) return description + " (HTTP " + response.getStatusCode() + ")";
            String error = value(body, "error");
            return (blank(error) ? fallback : error) + " (HTTP " + response.getStatusCode() + ")";
        } catch (Exception ignored) { return fallback + " (HTTP " + response.getStatusCode() + ")"; }
    }

    private static boolean blank(String value) { return value == null || value.trim().isEmpty(); }

    private static <T> CompletableFuture<T> failed(Throwable throwable) {
        CompletableFuture<T> future = new CompletableFuture<T>();
        future.completeExceptionally(throwable);
        return future;
    }

    public static final class LoginResult {
        public final String username;
        public final String uuid;
        public final String accessToken;
        public final String refreshToken;
        public final String accountSecret;
        private LoginResult(String username, String uuid, String accessToken, String refreshToken, String accountSecret) {
            this.username = username; this.uuid = uuid; this.accessToken = accessToken; this.refreshToken = refreshToken; this.accountSecret = accountSecret;
        }
    }

    public static final class LoginException extends Exception {
        private LoginException(String message) { super(message); }
    }
}
