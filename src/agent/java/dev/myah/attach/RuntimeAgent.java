package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Uses native Forge, Lunar's Ichor Forge loader, or OneClient's Forge Compat remapper. */
public final class RuntimeAgent {
    private RuntimeAgent() { }

    public static synchronized void agentmain(String argument, Instrumentation instrumentation) throws Exception {
        if (argument != null && argument.startsWith("myah:lunar-test-gameplay:")) {
            String request = argument.substring("myah:lunar-test-gameplay:".length());
            String id = request.substring(0, 36);
            String report = LunarGameplaySmoke.run(instrumentation, Paths.get(request.substring(37)));
            System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, id + "\n" + report);
            return;
        }
        if (argument != null && argument.startsWith("myah:lunar-prepare-world:")) {
            String request = argument.substring("myah:lunar-prepare-world:".length());
            System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, request + "\n" + LunarModuleSmoke.prepareWorld(instrumentation));
            return;
        }
        if (argument != null && argument.startsWith("myah:lunar-test-modules:")) {
            String request = argument.substring("myah:lunar-test-modules:".length());
            System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, request + "\n" + LunarModuleSmoke.run(instrumentation));
            return;
        }
        if ("myah:lunar-open-gui".equals(argument)) {
            if (!"true".equals(System.getProperty("myah.lunar.active"))) throw new IllegalStateException("Myah is not active in Lunar");
            Class<?> minecraft = gameMinecraft(instrumentation.getAllLoadedClasses());
            Class.forName("dev.myah.attach.LunarHookRelay", true, minecraft.getClassLoader())
                .getMethod("fire", String.class, Object[].class).invoke(null, "openGui", new Object[0]);
            System.setProperty("myah.lunar.guiRequest", "ready");
            return;
        }
        if (argument != null && argument.startsWith("myah:lunar-cosmetics:")) {
            String request = argument.substring("myah:lunar-cosmetics:".length());
            String id = request.substring(0, 36);
            if (!java.util.UUID.fromString(id).toString().equals(id)) {
                throw new IllegalArgumentException("Invalid Lunar cosmetics request");
            }
            boolean enable = request.endsWith(":on");
            System.clearProperty(LunarRuntimeProbe.REPORT_PROPERTY);
            System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, id + "\n" + LunarCosmeticsProbe.run(instrumentation, enable));
            return;
        }
        if (argument != null && argument.startsWith(LunarRuntimeProbe.ARGUMENT + ":names:")) {
            String request = argument.substring((LunarRuntimeProbe.ARGUMENT + ":names:").length());
            int separator = request.indexOf(':');
            if (separator != 36) throw new IllegalArgumentException("Invalid Lunar name request");
            String id = request.substring(0, separator);
            if (!java.util.UUID.fromString(id).toString().equals(id)) {
                throw new IllegalArgumentException("Invalid Lunar name request");
            }
            String needle = request.substring(separator + 1);
            System.clearProperty(LunarRuntimeProbe.REPORT_PROPERTY);
            System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, id + "\n"
                + LunarRuntimeProbe.names(instrumentation.getAllLoadedClasses(), needle));
            return;
        }
        if (argument != null && argument.startsWith(LunarRuntimeProbe.ARGUMENT + ":")) {
            String request = argument.substring(LunarRuntimeProbe.ARGUMENT.length() + 1);
            if (!java.util.UUID.fromString(request).toString().equals(request)) {
                throw new IllegalArgumentException("Invalid Lunar probe request");
            }
            System.clearProperty(LunarRuntimeProbe.REPORT_PROPERTY);
            System.setProperty(LunarRuntimeProbe.REPORT_PROPERTY, request + "\n" + LunarRuntimeProbe.report(instrumentation.getAllLoadedClasses()));
            return;
        }
        try {
            Path mod = AttachLauncher.validateMod(argument);
            Class<?> compatibility = null;
            try {
                compatibility = findCompatibility(instrumentation.getAllLoadedClasses());
            } catch (IllegalStateException nativeForge) {
                // Native Forge does not have the OneClient compatibility layer.
            }
            Class<?>[] loaded = instrumentation.getAllLoadedClasses();
            Class<?> minecraft = gameMinecraft(loaded);
            if (minecraft == null || !hasSingleton(minecraft)) {
                System.setProperty("myah.attach.status", "waiting");
                return;
            }
            ClassLoader loader = minecraft.getClassLoader();
            String runtime = runtimeLabel(mod);
            boolean badlion = isBadlion(loaded);
            if (BADLION_RUNTIME.equals(runtime)) {
                if (!badlion || !isBadlionGameLoader(loader)) {
                    throw new IllegalArgumentException("The Badlion build requires a running Badlion Client 1.8.9");
                }
                startLunar(mod, loader, instrumentation);
                return;
            }
            if (badlion) throw new IllegalArgumentException("Badlion Client needs the myah-badlion-1.8.9 build");
            if (LUNAR_RUNTIME.equals(runtime)) {
                if (!isIchorLoader(loader) || compatibility != null
                    || findLoaded(instrumentation.getAllLoadedClasses(), "net.minecraftforge.fml.common.Loader") != null) {
                    throw new IllegalArgumentException("The Lunar compatibility jar requires plain Lunar without an active Forge layer");
                }
                startLunar(mod, loader, instrumentation);
                return;
            }
            if (compatibility == null) {
                Class<?> forge = findLoaded(instrumentation.getAllLoadedClasses(), "net.minecraftforge.fml.common.Loader");
                if (forge == null) {
                    System.setProperty("myah.attach.status", isIchorLoader(loader) ? "unsupported-lunar" : "waiting");
                    return;
                }
                if (!"1.8.9".equals(forge.getField("MC_VERSION").get(null))) {
                    throw new IllegalArgumentException("Runtime loading requires Minecraft Forge 1.8.9");
                }
            }
            mod = cacheMod(mod, Paths.get(System.getProperty("java.io.tmpdir"), "myah-runtime"));
            for (Class<?> type : instrumentation.getAllLoadedClasses()) {
                if ("dev.myah.core.MyahCore".equals(type.getName()) && type.getClassLoader() == loader
                    && Boolean.TRUE.equals(type.getMethod("isAvailable").invoke(null))) {
                    System.setProperty("myah.attach.status", existingBuildStatus(mod.getFileName().toString(),
                        System.getProperty("myah.attach.loadedJar")));
                    return;
                }
            }
            Class<?> previousBootstrap = findLoaded(instrumentation.getAllLoadedClasses(), "dev.myah.core.RuntimeBootstrap");
            if (previousBootstrap != null && previousBootstrap.getClassLoader() == loader) {
                System.setProperty("myah.attach.status", "restart-required");
                return;
            }
            if (compatibility != null) {
                // Forge Compat may remove its empty remap cache after startup.
                Field output = compatibility.getDeclaredField("outDir");
                output.setAccessible(true);
                Files.createDirectories((Path) output.get(null));
                compatibility.getMethod("addJar", Path.class).invoke(null, mod);
            } else {
                addForgeJar(loader, mod);
            }
            Class<?> bootstrap = Class.forName("dev.myah.core.RuntimeBootstrap", true, loader);
            Future<?> initialized = (Future<?>) bootstrap.getMethod("start").invoke(null);
            initialized.get(60, TimeUnit.SECONDS);
            Class.forName("dev.myah.core.ViewModelHook", true, loader)
                .getMethod("install", Instrumentation.class).invoke(null, instrumentation);
            System.setProperty("myah.attach.loadedJar", mod.getFileName().toString());
            System.setProperty("myah.attach.status", "ready");
            System.out.println("[MYAH ATTACH] Initialized successfully");
        } catch (Exception | LinkageError failure) {
            System.setProperty("myah.attach.status", "failed");
            // Do not dump game properties, command lines, tokens or exception messages.
            Throwable cause = failure;
            for (int depth = 0; cause.getCause() != null && depth < 16; depth++) {
                cause = cause.getCause();
            }
            System.err.println("[MYAH ATTACH] Initialization failed: " + cause.getClass().getName());
            // Some clients (Badlion) discard stderr; keep the same redacted summary readable by --probe.
            StringBuilder summary = new StringBuilder(cause.getClass().getName());
            // Linkage/verifier messages name only classes, methods and bytecode offsets, never user data.
            if (cause instanceof LinkageError && cause.getMessage() != null) {
                summary.append(": ").append(cause.getMessage(), 0, Math.min(600, cause.getMessage().length()));
            }
            int frames = 0;
            for (StackTraceElement frame : cause.getStackTrace()) {
                System.err.println("[MYAH ATTACH] at " + frame);
                if (frames++ < 12) summary.append("\n  at ").append(frame);
            }
            System.setProperty("myah.attach.failure", summary.toString());
            throw new IllegalStateException("Runtime initialization failed: " + cause.getClass().getName());
        }
    }

    static Class<?> findCompatibility(Class<?>[] classes) {
        for (Class<?> type : classes) {
            if ("org.polyfrost.forgecompat.ForgeCompat".equals(type.getName())) {
                return type;
            }
        }
        throw new IllegalStateException("This runtime loader requires OneClient with Forge Compat already running");
    }

    static String existingBuildStatus(String requested, String loaded) {
        return requested.equals(loaded) ? "ready" : "restart-required";
    }

    static final String LUNAR_RUNTIME = "lunar-mcp";
    static final String BADLION_RUNTIME = "badlion-notch";
    /** Badlion runs vanilla's obfuscated names; {@code ave} is {@code net.minecraft.client.Minecraft}. */
    static final String OBFUSCATED_MINECRAFT = "ave";

    /** Jars that run in an isolated loader with Myah's own event bridge (Lunar and Badlion builds). */
    static boolean isLunarJar(Path path) throws Exception {
        String runtime = runtimeLabel(path);
        return LUNAR_RUNTIME.equals(runtime) || BADLION_RUNTIME.equals(runtime);
    }

    static String runtimeLabel(Path path) throws Exception {
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(path.toFile())) {
            return jar.getManifest() == null ? null : jar.getManifest().getMainAttributes().getValue("Myah-Runtime");
        }
    }

    static boolean isBadlion(Class<?>[] classes) {
        for (Class<?> type : classes) if (type.getName().startsWith("net.badlion.")) return true;
        return false;
    }

    /** The MCP-named Minecraft class, or Badlion's obfuscated one when that client is running. */
    static Class<?> gameMinecraft(Class<?>[] classes) {
        Class<?> named = findLoaded(classes, "net.minecraft.client.Minecraft");
        if (named != null || !isBadlion(classes)) return named;
        for (Class<?> type : classes) {
            if (OBFUSCATED_MINECRAFT.equals(type.getName()) && isBadlionGameLoader(type.getClassLoader())) return type;
        }
        return null;
    }

    /**
     * Badlion starts {@code net.minecraft.client.main.Main} directly, so vanilla is on the JDK application
     * loader even though launchwrapper is on its classpath. Accept both in case a build switches.
     */
    static boolean isBadlionGameLoader(ClassLoader loader) {
        return loader != null && (loader == ClassLoader.getSystemClassLoader() || isLaunchClassLoader(loader));
    }

    static boolean isLaunchClassLoader(ClassLoader loader) {
        if (loader == null) return false;
        for (Class<?> type = loader.getClass(); type != null; type = type.getSuperclass()) {
            if ("net.minecraft.launchwrapper.LaunchClassLoader".equals(type.getName())) return true;
        }
        return false;
    }

    private static void startLunar(Path source, ClassLoader game, Instrumentation instrumentation) throws Exception {
        Path cached = cacheMod(source, Paths.get(System.getProperty("java.io.tmpdir"), "myah-runtime"));
        if ("true".equals(System.getProperty("myah.lunar.active"))) {
            if (!"ready".equals(System.getProperty("myah.lunar.events"))) {
                System.setProperty("myah.attach.status", "failed");
                return;
            }
            System.setProperty("myah.attach.status", existingBuildStatus(cached.getFileName().toString(), System.getProperty("myah.lunar.loadedJar")));
            return;
        }
        Path relayJar = Files.createTempFile(cached.getParent(), "myah-lunar-relay-", ".jar");
        try (java.util.jar.JarOutputStream output = new java.util.jar.JarOutputStream(Files.newOutputStream(relayJar));
             InputStream input = RuntimeAgent.class.getClassLoader().getResourceAsStream("dev/myah/attach/LunarHookRelay.class")) {
            if (input == null) throw new IllegalStateException("The native agent is missing its Lunar relay");
            output.putNextEntry(new java.util.jar.JarEntry("dev/myah/attach/LunarHookRelay.class"));
            byte[] buffer = new byte[4096];
            for (int count; (count = input.read(buffer)) != -1;) output.write(buffer, 0, count);
            output.closeEntry();
        }
        if (game == ClassLoader.getSystemClassLoader()) {
            // The JDK application loader has no public addURL; this is the supported agent route.
            instrumentation.appendToSystemClassLoaderSearch(new java.util.jar.JarFile(relayJar.toFile()));
        } else {
            addForgeJar(game, relayJar);
        }
        Class.forName("dev.myah.attach.LunarHookRelay", true, game).getMethod("connect", java.util.function.BiFunction.class);
        LunarClassLoader child = new LunarClassLoader(cached.toUri().toURL(), game);
        try {
            try (java.util.jar.JarFile jar = new java.util.jar.JarFile(cached.toFile())) {
                java.util.Enumeration<java.util.jar.JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (!name.startsWith("dev/myah/") || !name.endsWith(".class")) continue;
                    String typeName = name.substring(0, name.length() - 6).replace('/', '.');
                    System.setProperty("myah.lunar.linkCheck", typeName);
                    Class<?> type = Class.forName(typeName, false, child);
                    type.getDeclaredConstructors();
                    type.getDeclaredMethods();
                    type.getDeclaredFields();
                }
            }
            System.clearProperty("myah.lunar.linkCheck");
            Class<?> bootstrap = Class.forName("dev.myah.core.LunarBootstrap", true, child);
            Future<?> initialization = (Future<?>) bootstrap.getMethod("start", Instrumentation.class).invoke(null, instrumentation);
            initialization.get(60, TimeUnit.SECONDS);
            System.setProperty("myah.lunar.loadedJar", cached.getFileName().toString());
            System.clearProperty("myah.attach.failure");
            System.clearProperty("myah.attach.linkFailure");
            System.setProperty("myah.attach.status", "ready");
            System.out.println("[MYAH ATTACH] Isolated compatibility bridge initialized (" + runtimeLabel(source) + ")");
        } catch (Exception | LinkageError failure) {
            child.close();
            String linking = System.getProperty("myah.lunar.linkCheck");
            if (linking != null) {
                System.err.println("[MYAH ATTACH] Link check failed in " + linking);
                System.setProperty("myah.attach.linkFailure", linking);
            }
            System.clearProperty("myah.lunar.linkCheck");
            throw failure;
        }
    }

    static Class<?> findLoaded(Class<?>[] classes, String name) {
        for (Class<?> type : classes) if (name.equals(type.getName())) return type;
        return null;
    }

    static void addForgeJar(ClassLoader loader, Path mod) throws Exception {
        boolean supported = isIchorLoader(loader);
        for (Class<?> type = loader.getClass(); type != null; type = type.getSuperclass()) {
            if ("net.minecraft.launchwrapper.LaunchClassLoader".equals(type.getName())) supported = true;
        }
        if (!supported) throw new IllegalArgumentException("The Forge client must use LaunchClassLoader or Lunar Ichor");
        loader.getClass().getMethod("addURL", java.net.URL.class).invoke(loader, mod.toUri().toURL());
    }

    static boolean isIchorLoader(ClassLoader loader) {
        if (loader == null) return false;
        for (Class<?> type = loader.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().startsWith("com.moonsworth.lunar.ichor.")
                && java.net.URLClassLoader.class.isAssignableFrom(type)) return true;
            if (java.net.URLClassLoader.class.isAssignableFrom(type)) {
                for (Class<?> contract : type.getInterfaces()) {
                    if (contract.getName().startsWith("com.moonsworth.lunar.ichor.api.")) return true;
                }
            }
        }
        return false;
    }

    /** Scheduling on Minecraft's queue waits for its client loop, regardless of Forge mod startup state. */
    static boolean hasSingleton(Class<?> type) throws IllegalAccessException {
        for (Field field : type.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) && field.getType() == type) {
                field.setAccessible(true);
                if (field.get(null) != null) return true;
            }
        }
        return false;
    }

    /** The game must not hold the build output open on Windows. */
    static Path cacheMod(Path source, Path directory) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(source)) {
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1;) {
                digest.update(buffer, 0, count);
            }
        }
        StringBuilder hash = new StringBuilder();
        for (byte value : digest.digest()) {
            hash.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        }
        Files.createDirectories(directory);
        Path target = directory.resolve(hash + ".jar");
        if (!Files.exists(target)) {
            Path temporary = Files.createTempFile(directory, "myah-", ".tmp");
            try {
                Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        return target;
    }
}
