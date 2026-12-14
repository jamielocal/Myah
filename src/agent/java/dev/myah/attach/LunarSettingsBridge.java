package dev.myah.attach;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Short-lived loopback inspector session for Lunar's own persisted profile-settings API. */
final class LunarSettingsBridge {
    private LunarSettingsBridge() { }

    static void checkRuntime() throws Exception {
        Class.forName("java.net.http.WebSocket");
        // Exercise Gson's dependency on java.sql inside the trimmed desktop runtime.
        expression(java.nio.file.Paths.get("myah-runtime-agent.jar"), java.nio.file.Paths.get("settings-backup.json"), true);
    }

    static int install(Path executable, Path agent, Path backupDirectory) throws Exception {
        if (!Files.isRegularFile(executable)) throw new IllegalArgumentException("Lunar Client is not installed in its default location.");
        checkRuntime();
        // Only Electron launcher processes are restarted; Minecraft runs in a separate Java process.
        Process stop = new ProcessBuilder("taskkill", "/IM", "Lunar Client.exe", "/T", "/F").redirectErrorStream(true).start();
        drain(stop.getInputStream());
        if (!stop.waitFor(10, TimeUnit.SECONDS)) throw new IllegalStateException("Lunar launcher did not close");
        Path backup = backupDirectory.resolve("lunar-jvm-backup-" + java.util.UUID.randomUUID() + ".json");
        int count = session(executable, expression(agent, backup, false));
        // A fresh process must read the value from disk, not just from the old process's Redux state.
        session(executable, expression(agent, backup, true));
        return count;
    }

    static String expression(Path agent, Path backup, boolean verify) throws Exception {
        String script;
        try (InputStream input = LunarSettingsBridge.class.getResourceAsStream("/dev/myah/attach/lunar-settings.js")) {
            if (input == null) throw new IllegalStateException("Lunar settings helper is missing");
            script = new String(read(input), StandardCharsets.UTF_8);
        }
        com.google.gson.Gson gson = new com.google.gson.Gson();
        return script.replace("__MYAH_AGENT__", gson.toJson(agent.toAbsolutePath().normalize().toString()))
            .replace("__MYAH_BACKUP__", gson.toJson(backup.toAbsolutePath().normalize().toString()))
            .replace("__MYAH_VERIFY__", Boolean.toString(verify));
    }

    private static int session(Path executable, String expression) throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) { port = socket.getLocalPort(); }
        Process launcher = new ProcessBuilder(executable.toString(), "--inspect=127.0.0.1:" + port, "--hidden")
            .redirectErrorStream(true).start();
        Thread output = new Thread(() -> { try { drain(launcher.getInputStream()); } catch (Exception ignored) { } }, "Myah-Lunar-Output");
        output.setDaemon(true);
        output.start();
        Inspector inspector = null;
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
            while (System.nanoTime() < deadline) {
                try {
                    inspector = new Inspector(endpoint(port));
                    JsonObject ready = inspector.evaluate("(()=>{const e=process.mainModule?.require('electron');const w=e?.BrowserWindow.getAllWindows()[0];const l=e?.ipcMain.listeners('electron-redux.INIT_STATE')[0];if(!w||!l)return {ready:false};const v={sender:w.webContents};l(v);return {ready:e.ipcMain._invokeHandlers.has('profiles:setJvmArguments')&&JSON.parse(v.returnValue).profiles.profiles.length>0}})()");
                    if (ready.has("ready") && ready.get("ready").getAsBoolean()) break;
                    inspector.close();
                    inspector = null;
                } catch (Exception notReady) {
                    if (inspector != null) { inspector.close(); inspector = null; }
                }
                if (!launcher.isAlive()) throw new IllegalStateException("Lunar launcher exited before settings were ready");
                Thread.sleep(500);
            }
            if (inspector == null) throw new IllegalStateException("Lunar settings timed out");
            JsonObject result = inspector.evaluate(expression);
            return result.get("profiles").getAsInt();
        } finally {
            if (inspector != null) {
                try { inspector.evaluate("(setTimeout(()=>process.mainModule.require('electron').app.quit(),100),{closing:true})"); }
                catch (Exception ignored) { }
                inspector.close();
            }
            if (!launcher.waitFor(10, TimeUnit.SECONDS)) {
                launcher.destroyForcibly();
                launcher.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }

    private static URI endpoint(int port) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/json/list").openConnection();
        connection.setConnectTimeout(1000);
        connection.setReadTimeout(1000);
        connection.setInstanceFollowRedirects(false);
        try (InputStream input = connection.getInputStream()) {
            for (com.google.gson.JsonElement target : new JsonParser().parse(new String(read(input), StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject object = target.getAsJsonObject();
                if (!"node".equals(object.get("type").getAsString())) continue;
                URI uri = new URI(object.get("webSocketDebuggerUrl").getAsString());
                if ("ws".equals(uri.getScheme()) && "127.0.0.1".equals(uri.getHost()) && uri.getPort() == port) return uri;
            }
            throw new IllegalStateException("No Lunar main-process inspector");
        } finally { connection.disconnect(); }
    }

    private static byte[] read(InputStream input) throws Exception {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = input.read(buffer)) != -1;) {
            if (output.size() + n > 1048576) throw new IllegalStateException("Lunar response too large");
            output.write(buffer, 0, n);
        }
        return output.toByteArray();
    }

    private static void drain(InputStream input) throws Exception {
        try (InputStream stream = input) { byte[] buffer = new byte[8192]; while (stream.read(buffer) != -1) { } }
    }

    /** Reflective use keeps the agent's Java 8 bytecode; the desktop package runs on Java 17. */
    private static final class Inspector implements AutoCloseable {
        private final Class<?> socketType = Class.forName("java.net.http.WebSocket");
        private final Object socket;
        private volatile CompletableFuture<JsonObject> reply;
        private volatile int sequence;
        private final StringBuilder message = new StringBuilder();

        Inspector(URI endpoint) throws Exception {
            Class<?> clientType = Class.forName("java.net.http.HttpClient");
            Class<?> listenerType = Class.forName("java.net.http.WebSocket$Listener");
            Object client = clientType.getMethod("newHttpClient").invoke(null);
            Object builder = clientType.getMethod("newWebSocketBuilder").invoke(client);
            Object listener = java.lang.reflect.Proxy.newProxyInstance(listenerType.getClassLoader(), new Class<?>[] {listenerType}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy == args[0];
                    return "Myah Lunar inspector listener";
                }
                if ("onOpen".equals(method.getName())) socketType.getMethod("request", long.class).invoke(args[0], 1L);
                if ("onText".equals(method.getName())) {
                    message.append(args[1]);
                    if (message.length() > 1048576) throw new IllegalStateException("Lunar inspector response too large");
                    if (Boolean.TRUE.equals(args[2])) {
                        JsonObject value = new JsonParser().parse(message.toString()).getAsJsonObject();
                        message.setLength(0);
                        if (value.has("id") && value.get("id").getAsInt() == sequence && reply != null) reply.complete(value);
                    }
                    socketType.getMethod("request", long.class).invoke(args[0], 1L);
                }
                if ("onError".equals(method.getName()) && reply != null) reply.completeExceptionally((Throwable) args[1]);
                return method.getReturnType() == void.class ? null : CompletableFuture.completedFuture(null);
            });
            Object pending = Class.forName("java.net.http.WebSocket$Builder").getMethod("buildAsync", URI.class, listenerType)
                .invoke(builder, endpoint, listener);
            socket = ((CompletableFuture<?>) pending).get(10, TimeUnit.SECONDS);
        }

        JsonObject evaluate(String expression) throws Exception {
            reply = new CompletableFuture<JsonObject>();
            JsonObject params = new JsonObject();
            params.addProperty("expression", expression);
            params.addProperty("awaitPromise", true);
            params.addProperty("returnByValue", true);
            JsonObject request = new JsonObject();
            request.addProperty("id", ++sequence);
            request.addProperty("method", "Runtime.evaluate");
            request.add("params", params);
            ((CompletableFuture<?>) socketType.getMethod("sendText", CharSequence.class, boolean.class)
                .invoke(socket, request.toString(), true)).get(10, TimeUnit.SECONDS);
            JsonObject response = reply.get(30, TimeUnit.SECONDS);
            if (response.has("error") || !response.has("result") || response.getAsJsonObject("result").has("exceptionDetails")) {
                throw new IllegalStateException("Lunar rejected the settings request");
            }
            return response.getAsJsonObject("result").getAsJsonObject("result").getAsJsonObject("value");
        }

        @Override public void close() {
            try { socketType.getMethod("abort").invoke(socket); } catch (Exception ignored) { }
        }
    }
}
