package dev.myah.scripting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.MessageToByteEncoder;
import io.netty.util.ReferenceCountUtil;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

/**
 * Hypixel ban checker — connects via random proxy, completes MC 1.8.9 login handshake,
 * parses disconnect messages for ban duration.
 *
 * Proxy source (priority order):
 *   1. External file — if proxyFilePath is provided and exists
 *   2. Proxies.ProxiesL  — default fallback list
 *
 * Proxy entry format (one per line in file, or one per entry in ProxiesL):
 *   socks5:1.2.3.4:1080
 *   socks5:1.2.3.4:1080:user:pass
 *   socks5://1.2.3.4:1080
 *   1.2.3.4:1080              (defaults to socks5)
 *   1.2.3.4:1080:user:pass   (defaults to socks5)
 *
 * Returns:
 *   "Unb"  — connected successfully, not banned
 *   "30d"  — temp banned, 30 days
 *   "perm" — permanent ban
 *   "err"  — connection/auth failure or unknown disconnect
 */
public final class BuiltinAccountScript {

    private static final String HYPIXEL_HOST = "mc.hypixel.net";
    private static final int HYPIXEL_PORT = 25565;
    private static final int PROTOCOL_VERSION = 47; // 1.8.9
    private static final int CONNECT_TIMEOUT = 15000;
    private static final int READ_TIMEOUT = 20000;
    private static final String BUNDLED_PROXY_URL = dev.myah.config.MyahConfig.BUILTIN_PROXY_LIST_URL;
    private static final long PROXY_REUSE_DELAY_MS = TimeUnit.MINUTES.toMillis(10);
    // ponytail: global cooldown map; use a bounded concurrent cache only if proxy lists become large.
    private static final Map<String, Long> PROXY_LAST_USED = new HashMap<String, Long>();

    private final String accessToken;
    private String username;
    private String profileId;
    private final String proxyFilePath;
    private final boolean useBundledProxies;
    private final List<ProxyEntry> proxyList = new ArrayList<>();
    private final Random random = new Random();

    private CountDownLatch latch;
    private volatile String result;
    private volatile String error;
    private volatile int compressionThreshold = -1;

    // ─── Constructors ───────────────────────────────────────

    public BuiltinAccountScript(String accessToken) {
        this(accessToken, null, null, null, false);
    }

    public BuiltinAccountScript(String accessToken, String proxyFilePath) {
        this(accessToken, null, null, proxyFilePath, false);
    }

    public BuiltinAccountScript(String accessToken, String username, String profileId, String proxyFilePath) {
        this(accessToken, username, profileId, proxyFilePath, false);
    }

    private BuiltinAccountScript(String accessToken, String username, String profileId, String proxyFilePath,
                                 boolean useBundledProxies) {
        this.accessToken = accessToken;
        this.username = username;
        this.profileId = profileId;
        this.proxyFilePath = proxyFilePath;
        this.useBundledProxies = useBundledProxies;
    }

    // ─── Public API ────────────────────────────────────────

    public static CompletableFuture<String> checkAsync(TaskExecutor executor, String accessToken,
                                                        String username, String profileId, String proxyFilePath) {
        return checkAsync(executor, accessToken, username, profileId, proxyFilePath, false);
    }

    public static CompletableFuture<String> checkAsync(TaskExecutor executor, String accessToken,
                                                        String username, String profileId, String proxyFilePath,
                                                        boolean useBundledProxies) {
        return executor.supply(new java.util.concurrent.Callable<String>() {
            @Override public String call() {
                return new BuiltinAccountScript(accessToken, username, profileId, proxyFilePath, useBundledProxies).checkBan();
            }
        });
    }

    private String checkBan() {
        try {
            if (username == null || username.trim().isEmpty() || profileId == null || profileId.trim().isEmpty()) {
                MyahLog.debug("Account check is fetching the active Minecraft profile");
                fetchProfile();
                MyahLog.debug("Account check fetched the active Minecraft profile");
            }
            if (!useBundledProxies && (proxyFilePath == null || proxyFilePath.trim().isEmpty())) {
                MyahLog.debug("Account check is opening a direct TCP connection to mc.hypixel.net:25565");
                return connect(null);
            }
            loadProxies();
            if (proxyList.isEmpty()) {
                MyahLog.debug("Account check found no valid SOCKS5 proxies in the selected file");
                return "err";
            }
            List<ProxyEntry> candidates = new ArrayList<ProxyEntry>(proxyList);
            ProxyEntry proxy;
            while ((proxy = randomAvailableProxy(candidates)) != null) {
                try {
                    MyahLog.debug("Account check is connecting through a random SOCKS5 proxy");
                    String status = connect(proxy);
                    if (!"err".equals(status)) return status;
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    return "err";
                } catch (Exception failure) {
                    MyahLog.debug("Account check proxy failed; trying another proxy");
                }
            }
            MyahLog.debug("Account check found no unused SOCKS5 proxies");
            return "err";
        } catch (Exception e) {
            MyahLog.warn("Built-in account check failed", e);
            return "err";
        }
    }

    // ─── Profile Fetch ─────────────────────────────────────

    private void fetchProfile() throws IOException {
        URL url = new URL("https://api.minecraftservices.com/minecraft/profile");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        dev.myah.api.network.TlsPolicy.configure(conn);
        conn.setRequestProperty("Authorization", "Bearer " + accessToken);
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);

        int code = conn.getResponseCode();
        if (code != 200) {
            conn.disconnect();
            throw new IOException("Profile fetch failed: HTTP " + code);
        }

        String response = readStream(conn.getInputStream());
        conn.disconnect();

        JsonObject json = new JsonParser().parse(response).getAsJsonObject();
        this.username = json.get("name").getAsString();
        this.profileId = json.get("id").getAsString();
    }

    // ─── Proxy Management ──────────────────────────────────

    static final class ProxyEntry {
        final String type;
        final String host;
        final int port;
        final String username;
        final String password;

        ProxyEntry(String type, String host, int port, String username, String password) {
            this.type = type;
            this.host = host;
            this.port = port;
            this.username = username;
            this.password = password;
        }
    }

    private void loadProxies() throws IOException {
        proxyList.clear();

        if (useBundledProxies) {
            MyahLog.debug("Account check is loading proxies from nuqe.lol");
            HttpURLConnection conn = (HttpURLConnection) new URL(BUNDLED_PROXY_URL).openConnection();
            dev.myah.api.network.TlsPolicy.configure(conn);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            int code = conn.getResponseCode();
            if (code != 200) {
                conn.disconnect();
                MyahLog.debug("Account check proxy source returned HTTP " + code);
                return;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                addProxies(reader);
            } finally {
                conn.disconnect();
            }
            return;
        }

        File file = new File(proxyFilePath);
        if (!file.isFile()) {
            MyahLog.debug("Account check proxy file is unavailable");
            return;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            addProxies(reader);
        }
    }

    private void addProxies(BufferedReader reader) throws IOException {
        int rejected = 0;
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int before = proxyList.size();
            addProxy(line);
            if (proxyList.size() == before) rejected++;
        }
        if (rejected > 0) MyahLog.debug("Account check ignored " + rejected + " invalid proxy entries");
    }

    private void addProxy(String entry) {
        try {
            if (entry != null && !entry.trim().isEmpty()) proxyList.add(parseProxy(entry));
        } catch (IllegalArgumentException ignored) {
        }
    }

    static ProxyEntry parseProxy(String line) {
        // ponytail: IPv4/hostname proxy syntax; add bracketed IPv6 parsing only if it is needed.
        String[] parts = line.trim().replaceFirst("(?i)^socks5://", "socks5:").split(":", -1);
        if (parts.length < 2) throw new IllegalArgumentException("Missing proxy host or port");
        String type = "socks5";
        String host;
        int port;
        String user = null;
        String pass = null;

        int idx;
        if (parts.length >= 3 && parts[0].equalsIgnoreCase("socks5")) {
            type = parts[0].toLowerCase();
            host = parts[1].trim();
            port = port(parts[2]);
            idx = 3;
        } else {
            host = parts[0].trim();
            port = port(parts[1]);
            idx = 2;
        }

        if (host.isEmpty() || (parts.length != idx && parts.length != idx + 2)) throw new IllegalArgumentException("Invalid proxy entry");
        if (parts.length == idx + 2) { user = parts[idx]; pass = parts[idx + 1]; }

        if (!"socks5".equals(type)) throw new IllegalArgumentException("Only SOCKS5 proxies are supported");
        return new ProxyEntry(type, host, port, user, pass);
    }

    private ProxyEntry randomAvailableProxy(List<ProxyEntry> candidates) {
        while (!candidates.isEmpty()) {
            ProxyEntry proxy = candidates.remove(random.nextInt(candidates.size()));
            if (reserveProxy(proxy.host.toLowerCase(Locale.ROOT) + ":" + proxy.port, System.currentTimeMillis())) return proxy;
        }
        return null;
    }

    static boolean reserveProxy(String key, long now) {
        synchronized (PROXY_LAST_USED) {
            java.util.Iterator<Map.Entry<String, Long>> entries = PROXY_LAST_USED.entrySet().iterator();
            while (entries.hasNext()) {
                if (now - entries.next().getValue() >= PROXY_REUSE_DELAY_MS) entries.remove();
            }
            Long lastUsed = PROXY_LAST_USED.get(key);
            if (lastUsed != null && now - lastUsed < PROXY_REUSE_DELAY_MS) return false;
            PROXY_LAST_USED.put(key, now);
            return true;
        }
    }

    private static int port(String value) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1 || parsed > 65535) throw new IllegalArgumentException("Invalid proxy port");
            return parsed;
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("Invalid proxy port", failure);
        }
    }

    // ─── Connection ────────────────────────────────────────

    private String connect(ProxyEntry proxy) throws Exception {
        latch = new CountDownLatch(1);
        result = null;
        error = null;
        compressionThreshold = -1;

        NioEventLoopGroup group = new NioEventLoopGroup(1);
        Channel channel = null;
        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ChannelPipeline pipeline = ch.pipeline();
                            if (proxy != null) pipeline.addLast("proxy", new Socks5ConnectHandler(proxy));
                            pipeline.addLast("frame", new VarIntFrameDecoder());
                            pipeline.addLast("handler", new BanCheckHandler());
                        }
                    });

            ChannelFuture future = proxy == null
                ? bootstrap.connect(HYPIXEL_HOST, HYPIXEL_PORT)
                : bootstrap.connect(proxy.host, proxy.port);
            future.sync();
            MyahLog.debug(proxy == null
                ? "Account check TCP connection established with Hypixel"
                : "Account check TCP connection established with the SOCKS5 proxy; negotiating tunnel");

            channel = future.channel();
            if (proxy == null) beginLogin(channel);

            if (!latch.await(READ_TIMEOUT, TimeUnit.MILLISECONDS)) {
                MyahLog.debug("Account check timed out waiting for Hypixel");
                return "err";
            }

            if (error != null) {
                MyahLog.debug("Account check connection failed: " + error);
                return "err";
            }

            MyahLog.debug("Account check completed with status " + (result == null ? "err" : result));
            return result != null ? result : "err";

        } finally {
            if (channel != null) channel.close().syncUninterruptibly();
            group.shutdownGracefully();
        }
    }

    private void beginLogin(Channel channel) {
        sendHandshake(channel);
        sendLoginStart(channel);
        MyahLog.debug("Account check queued the Minecraft 1.8.9 handshake and Login Start; waiting for a login response");
    }
    private void sendHandshake(Channel channel) {
        ByteBuf buf = Unpooled.buffer();
        writeVarInt(buf, 0x00);
        writeVarInt(buf, PROTOCOL_VERSION);
        writeString(buf, HYPIXEL_HOST);
        buf.writeShort(HYPIXEL_PORT);
        writeVarInt(buf, 2); // login state
        sendPacket(channel, buf);
    }

    private void sendLoginStart(Channel channel) {
        ByteBuf buf = Unpooled.buffer();
        writeVarInt(buf, 0x00);
        writeString(buf, username);
        sendPacket(channel, buf);
    }

    private ChannelFuture sendPacket(Channel channel, ByteBuf packetData) {
        ByteBuf framed = Unpooled.buffer();
        writeVarInt(framed, packetData.readableBytes());
        framed.writeBytes(packetData);
        packetData.release();
        return channel.writeAndFlush(framed);
    }

    // ─── Session Server ────────────────────────────────────

    private void joinSession(String serverHash) throws IOException {
        MyahLog.debug("Account check is joining the Mojang session over HTTPS");
        URL url = new URL("https://sessionserver.mojang.com/session/minecraft/join");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        dev.myah.api.network.TlsPolicy.configure(conn);
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);

        String payload = sessionJoinPayload(accessToken, profileId, serverHash);

        conn.getOutputStream().write(payload.getBytes(StandardCharsets.UTF_8));
        int code = conn.getResponseCode();
        conn.disconnect();

        if (code != 204) {
            MyahLog.debug("Account check Mojang session join was rejected with HTTP " + code);
            throw new IOException("Session join failed: HTTP " + code);
        }
        MyahLog.debug("Account check Mojang session join was accepted");
    }

    static String sessionJoinPayload(String accessToken, String profileId, String serverHash) {
        JsonObject payload = new JsonObject();
        payload.addProperty("accessToken", accessToken);
        payload.addProperty("selectedProfile", profileId);
        payload.addProperty("serverId", serverHash);
        return payload.toString();
    }

    private static void enableEncryption(Channel channel, SecretKey secretKey) throws GeneralSecurityException {
        channel.pipeline().addBefore("frame", "decrypt", new MinecraftCipherDecoder(minecraftCipher(Cipher.DECRYPT_MODE, secretKey)));
        channel.pipeline().addAfter("handler", "encrypt", new MinecraftCipherEncoder(minecraftCipher(Cipher.ENCRYPT_MODE, secretKey)));
    }

    static Cipher minecraftCipher(int mode, SecretKey secretKey) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/CFB8/NoPadding");
        cipher.init(mode, secretKey, new IvParameterSpec(secretKey.getEncoded()));
        return cipher;
    }

    static String computeServerHash(String serverId, PublicKey publicKey, SecretKey secretKey) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            sha1.update((serverId == null ? "" : serverId).getBytes(StandardCharsets.ISO_8859_1));
            sha1.update(secretKey.getEncoded());
            sha1.update(publicKey.getEncoded());
            byte[] hash = sha1.digest();
            return new BigInteger(hash).toString(16);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // ─── Ban Parsing ───────────────────────────────────────

    static String parseBanResult(String jsonText) {
        String plain = flattenJson(jsonText);

        // match ###d pattern (30d, 7d, 365d, etc.)
        Pattern dayPattern = Pattern.compile("(\\d+)d\\b", Pattern.CASE_INSENSITIVE);
        Matcher matcher = dayPattern.matcher(plain);
        if (matcher.find()) {
            return matcher.group(1) + "d";
        }

        // no day count but "Ban" in message → perm
        String lower = plain.toLowerCase();
        if (lower.contains("ban") || lower.contains("blocked")) {
            return "perm";
        }

        return "err";
    }

    private static String flattenJson(String json) {
        try {
            JsonElement element = new JsonParser().parse(json);
            if (element.isJsonObject() || element.isJsonArray()) {
                StringBuilder sb = new StringBuilder();
                flattenJson(element, sb);
                return sb.toString();
            } else {
                return element.getAsString();
            }
        } catch (Exception e) {
            return json;
        }
    }

    private static void flattenJson(JsonElement element, StringBuilder sb) {
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("text")) {
                sb.append(obj.get("text").getAsString());
            }
            if (obj.has("extra")) {
                for (JsonElement e : obj.getAsJsonArray("extra")) {
                    flattenJson(e, sb);
                }
            }
        } else if (element.isJsonArray()) {
            for (JsonElement e : element.getAsJsonArray()) {
                flattenJson(e, sb);
            }
        } else if (element.isJsonPrimitive()) {
            sb.append(element.getAsString());
        }
    }

    // ─── Utility ──────────────────────────────────────────

    private static String readStream(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int len;
        while ((len = is.read(buffer)) != -1) {
            baos.write(buffer, 0, len);
        }
        return baos.toString(StandardCharsets.UTF_8.name());
    }

    private static void writeVarInt(ByteBuf buf, int value) {
        while ((value & ~0x7F) != 0) {
            buf.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        buf.writeByte(value);
    }

    private static int readVarInt(ByteBuf buf) {
        int value = 0;
        int length = 0;
        byte b;
        do {
            b = buf.readByte();
            value |= (b & 0x7F) << (length * 7);
            length++;
            if (length > 5) throw new RuntimeException("VarInt too big");
        } while ((b & 0x80) != 0);
        return value;
    }

    private static void writeString(ByteBuf buf, String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        writeVarInt(buf, bytes.length);
        buf.writeBytes(bytes);
    }

    private static String readString(ByteBuf buf) {
        int len = readVarInt(buf);
        byte[] bytes = new byte[len];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    // ─── Frame Decoder ─────────────────────────────────────

    /** Minimal SOCKS5 tunnel handler because Forge 1.8.9's bundled Netty has no proxy codec. */
    private final class Socks5ConnectHandler extends ByteToMessageDecoder {
        private static final int METHOD_RESPONSE = 0;
        private static final int AUTH_RESPONSE = 1;
        private static final int CONNECT_RESPONSE = 2;

        private final ProxyEntry proxy;
        private int state = METHOD_RESPONSE;

        private Socks5ConnectHandler(ProxyEntry proxy) {
            this.proxy = proxy;
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            MyahLog.debug("Account check is starting SOCKS5 authentication");
            ByteBuf greeting = Unpooled.buffer();
            greeting.writeByte(5);
            if (proxy.username == null) {
                greeting.writeByte(1);
                greeting.writeByte(0);
            } else {
                greeting.writeByte(2);
                greeting.writeByte(0);
                greeting.writeByte(2);
            }
            ctx.writeAndFlush(greeting);
            ctx.fireChannelActive();
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            if (state == METHOD_RESPONSE) {
                if (in.readableBytes() < 2) return;
                int version = in.readUnsignedByte();
                int method = in.readUnsignedByte();
                if (version != 5 || method == 0xFF) {
                    fail(ctx, "SOCKS5 authentication was rejected");
                    return;
                }
                if (method == 0) {
                    sendConnect(ctx);
                    state = CONNECT_RESPONSE;
                    return;
                }
                if (method == 2 && proxy.username != null) {
                    sendAuthentication(ctx);
                    state = AUTH_RESPONSE;
                    return;
                }
                fail(ctx, "SOCKS5 chose an unsupported authentication method");
                return;
            }

            if (state == AUTH_RESPONSE) {
                if (in.readableBytes() < 2) return;
                int version = in.readUnsignedByte();
                int status = in.readUnsignedByte();
                if (version != 1 || status != 0) {
                    fail(ctx, "SOCKS5 proxy authentication failed");
                    return;
                }
                sendConnect(ctx);
                state = CONNECT_RESPONSE;
                return;
            }

            if (!consumeConnectResponse(ctx, in)) return;
            ctx.pipeline().remove(this);
            MyahLog.debug("Account check SOCKS5 tunnel is connected to Hypixel; starting Minecraft login");
            beginLogin(ctx.channel());
            if (in.isReadable()) out.add(in.readBytes(in.readableBytes()));
        }

        private void sendAuthentication(ChannelHandlerContext ctx) {
            byte[] usernameBytes = proxy.username.getBytes(StandardCharsets.UTF_8);
            byte[] passwordBytes = proxy.password.getBytes(StandardCharsets.UTF_8);
            if (usernameBytes.length > 255 || passwordBytes.length > 255) {
                fail(ctx, "SOCKS5 credentials are too long");
                return;
            }
            ByteBuf request = Unpooled.buffer(3 + usernameBytes.length + passwordBytes.length);
            request.writeByte(1);
            request.writeByte(usernameBytes.length);
            request.writeBytes(usernameBytes);
            request.writeByte(passwordBytes.length);
            request.writeBytes(passwordBytes);
            ctx.writeAndFlush(request);
        }

        private void sendConnect(ChannelHandlerContext ctx) {
            byte[] host = HYPIXEL_HOST.getBytes(StandardCharsets.UTF_8);
            if (host.length > 255) {
                fail(ctx, "SOCKS5 destination is too long");
                return;
            }
            ByteBuf request = Unpooled.buffer(7 + host.length);
            request.writeByte(5);
            request.writeByte(1);
            request.writeByte(0);
            request.writeByte(3);
            request.writeByte(host.length);
            request.writeBytes(host);
            request.writeShort(HYPIXEL_PORT);
            ctx.writeAndFlush(request);
        }

        private boolean consumeConnectResponse(ChannelHandlerContext ctx, ByteBuf in) {
            if (in.readableBytes() < 4) return false;
            in.markReaderIndex();
            int version = in.readUnsignedByte();
            int reply = in.readUnsignedByte();
            in.readUnsignedByte();
            int addressType = in.readUnsignedByte();
            int addressLength;
            if (addressType == 1) {
                addressLength = 4;
            } else if (addressType == 3) {
                if (!in.isReadable()) {
                    in.resetReaderIndex();
                    return false;
                }
                addressLength = in.readUnsignedByte();
            } else if (addressType == 4) {
                addressLength = 16;
            } else {
                fail(ctx, "SOCKS5 proxy returned an invalid address type");
                return false;
            }
            if (in.readableBytes() < addressLength + 2) {
                in.resetReaderIndex();
                return false;
            }
            in.skipBytes(addressLength + 2);
            if (version != 5 || reply != 0) {
                fail(ctx, "SOCKS5 connection request was rejected");
                return false;
            }
            return true;
        }

        private void fail(ChannelHandlerContext ctx, String message) {
            error = message;
            latch.countDown();
            if (ctx != null) ctx.close();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            MyahLog.debug("Account check SOCKS5 error: " + cause.getClass().getSimpleName());
            fail(ctx, cause.getMessage() == null ? "SOCKS5 proxy error" : cause.getMessage());
        }
    }

    private class VarIntFrameDecoder extends ByteToMessageDecoder {
        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            while (in.isReadable()) {
                in.markReaderIndex();
                int length = 0;
                int shift = 0;
                boolean complete = false;
                for (int i = 0; i < 5; i++) {
                    if (!in.isReadable()) {
                        in.resetReaderIndex();
                        return;
                    }
                    byte b = in.readByte();
                    length |= (b & 0x7F) << shift;
                    shift += 7;
                    if ((b & 0x80) == 0) {
                        complete = true;
                        break;
                    }
                }
                if (!complete) {
                    in.resetReaderIndex();
                    throw new RuntimeException("VarInt too big");
                }
                if (length == 0) {
                    continue;
                }
                if (in.readableBytes() < length) {
                    in.resetReaderIndex();
                    return;
                }
                out.add(in.readBytes(length));
            }
        }
    }

    static final class MinecraftCipherDecoder extends ByteToMessageDecoder {
        private final Cipher cipher;

        MinecraftCipherDecoder(Cipher cipher) {
            this.cipher = cipher;
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
            if (!in.isReadable()) return;
            byte[] encrypted = new byte[in.readableBytes()];
            in.readBytes(encrypted);
            byte[] decrypted = cipher.update(encrypted);
            if (decrypted != null && decrypted.length > 0) out.add(Unpooled.wrappedBuffer(decrypted));
        }
    }

    static final class MinecraftCipherEncoder extends MessageToByteEncoder<ByteBuf> {
        private final Cipher cipher;

        MinecraftCipherEncoder(Cipher cipher) {
            this.cipher = cipher;
        }

        @Override
        protected void encode(ChannelHandlerContext ctx, ByteBuf in, ByteBuf out) {
            byte[] plaintext = new byte[in.readableBytes()];
            in.readBytes(plaintext);
            byte[] encrypted = cipher.update(plaintext);
            if (encrypted != null) out.writeBytes(encrypted);
        }
    }

    // ─── Packet Handler ────────────────────────────────────

    private class BanCheckHandler extends ChannelInboundHandlerAdapter {

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ByteBuf in = (ByteBuf) msg;
            ByteBuf packet = null;
            boolean ownsPacket = false;

            try {
                // handle compression if enabled
                if (compressionThreshold >= 0) {
                    int dataLength = readVarInt(in);
                    if (dataLength > 0) {
                        byte[] compressed = new byte[in.readableBytes()];
                        in.readBytes(compressed);
                        Inflater inflater = new Inflater();
                        inflater.setInput(compressed);
                        byte[] output = new byte[dataLength + compressionThreshold];
                        int actualLength = inflater.inflate(output);
                        inflater.end();
                        packet = Unpooled.buffer(actualLength);
                        packet.writeBytes(output, 0, actualLength);
                        ownsPacket = true;
                    } else {
                        packet = in;
                    }
                } else {
                    packet = in;
                }

                int packetId = readVarInt(packet);
                MyahLog.debug("Account check received Minecraft login packet 0x" + Integer.toHexString(packetId));

                switch (packetId) {
                    case 0x00: // Disconnect (login state)
                        String reason = readString(packet);
                        String plainReason = flattenJson(reason).replaceAll("\\s+", " ").trim();
                        result = parseBanResult(plainReason);
                        MyahLog.debug("Account check received a Hypixel login disconnect with status " + result + ": "
                            + (plainReason.length() > 240 ? plainReason.substring(0, 240) + "..." : plainReason));
                        latch.countDown();
                        ctx.close();
                        break;

                    case 0x01: // Encryption Request
                        MyahLog.debug("Account check received Hypixel's encryption request");
                        handleEncryptionRequest(ctx, packet);
                        break;

                    case 0x02: // Login Success
                        result = "Unb";
                        MyahLog.debug("Account check received Hypixel login success");
                        latch.countDown();
                        ctx.close();
                        break;

                    case 0x03: // Set Compression
                        compressionThreshold = readVarInt(packet);
                        MyahLog.debug("Account check enabled Minecraft compression");
                        break;

                    default:
                        break;
                }
            } catch (Exception e) {
                MyahLog.debug("Account check could not process a Minecraft login packet: " + e.getClass().getSimpleName());
                error = e.getMessage();
                latch.countDown();
                ctx.close();
            } finally {
                if (ownsPacket && packet != null) {
                    packet.release();
                }
                ReferenceCountUtil.release(msg);
            }
        }

        private void handleEncryptionRequest(ChannelHandlerContext ctx, ByteBuf buf) {
            try {
                // server id (usually empty string)
                String serverId = readString(buf);
                MyahLog.debug("Account check received an encryption request with "
                    + (serverId.isEmpty() ? "an empty" : "a non-empty") + " server ID");

                // public key
                int keyLen = readVarInt(buf);
                byte[] publicKeyBytes = new byte[keyLen];
                buf.readBytes(publicKeyBytes);

                // verify token
                int tokenLen = readVarInt(buf);
                byte[] verifyToken = new byte[tokenLen];
                buf.readBytes(verifyToken);

                // generate AES shared secret
                KeyGenerator keyGen = KeyGenerator.getInstance("AES");
                keyGen.init(128);
                SecretKey secretKey = keyGen.generateKey();
                byte[] secretBytes = secretKey.getEncoded();

                // parse server RSA public key
                X509EncodedKeySpec keySpec = new X509EncodedKeySpec(publicKeyBytes);
                KeyFactory keyFactory = KeyFactory.getInstance("RSA");
                PublicKey publicKey = keyFactory.generatePublic(keySpec);

                // encrypt secret + verify token with RSA
                Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
                cipher.init(Cipher.ENCRYPT_MODE, publicKey);
                byte[] encryptedSecret = cipher.doFinal(secretBytes);
                byte[] encryptedToken = cipher.doFinal(verifyToken);

                // compute server hash for session join
                String serverHash = computeServerHash(serverId, publicKey, secretKey);

                // authenticate with session server
                joinSession(serverHash);

                // send encryption response
                ByteBuf response = Unpooled.buffer();
                writeVarInt(response, 0x01); // Encryption Response
                writeVarInt(response, encryptedSecret.length);
                response.writeBytes(encryptedSecret);
                writeVarInt(response, encryptedToken.length);
                response.writeBytes(encryptedToken);
                sendPacket(ctx.channel(), response).addListener(new ChannelFutureListener() {
                    @Override public void operationComplete(ChannelFuture future) {
                        if (!future.isSuccess()) {
                            error = "Could not send Minecraft encryption response";
                            latch.countDown();
                            ctx.close();
                            return;
                        }
                        try {
                            enableEncryption(ctx.channel(), secretKey);
                            MyahLog.debug("Account check enabled Minecraft AES/CFB8 encryption; waiting for login response");
                        } catch (Exception e) {
                            MyahLog.debug("Account check could not enable Minecraft encryption: " + e.getClass().getSimpleName());
                            error = e.getMessage();
                            latch.countDown();
                            ctx.close();
                        }
                    }
                });
                MyahLog.debug("Account check queued the plaintext Minecraft encryption response");

            } catch (Exception e) {
                MyahLog.debug("Account check encryption setup failed: " + e.getClass().getSimpleName());
                error = e.getMessage();
                latch.countDown();
                ctx.close();
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            MyahLog.debug("Account check socket error: " + cause.getClass().getSimpleName());
            error = cause.getMessage();
            latch.countDown();
            ctx.close();
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            if (latch.getCount() > 0) {
                if (result == null) {
                    error = "Connection closed";
                    MyahLog.debug("Account check socket closed before Hypixel completed the login handshake");
                }
                latch.countDown();
            }
        }
    }

    // ─── Entry Point ───────────────────────────────────────

}
