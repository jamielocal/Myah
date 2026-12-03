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

/** Uses the running game's native Forge loader or OneClient's Forge Compat remapper. */
public final class RuntimeAgent {
    private RuntimeAgent() { }

    public static synchronized void agentmain(String argument, Instrumentation instrumentation) throws Exception {
        try {
            Path mod = AttachLauncher.validateMod(argument);
            Class<?> compatibility = null;
            try {
                compatibility = findCompatibility(instrumentation.getAllLoadedClasses());
            } catch (IllegalStateException nativeForge) {
                // Native Forge does not have the OneClient compatibility layer.
            }
            if (!hasMinecraftInstance(instrumentation.getAllLoadedClasses())) {
                System.setProperty("myah.attach.status", "waiting");
                return;
            }
            Class<?> minecraft = findLoaded(instrumentation.getAllLoadedClasses(), "net.minecraft.client.Minecraft");
            ClassLoader loader = minecraft.getClassLoader();
            if (compatibility == null) {
                Class<?> forge = findLoaded(instrumentation.getAllLoadedClasses(), "net.minecraftforge.fml.common.Loader");
                if (forge == null) {
                    System.setProperty("myah.attach.status", "waiting");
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
            for (StackTraceElement frame : cause.getStackTrace()) {
                System.err.println("[MYAH ATTACH] at " + frame);
            }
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

    private static Class<?> findLoaded(Class<?>[] classes, String name) {
        for (Class<?> type : classes) if (name.equals(type.getName())) return type;
        return null;
    }

    static void addForgeJar(ClassLoader loader, Path mod) throws Exception {
        boolean launchLoader = false;
        for (Class<?> type = loader.getClass(); type != null; type = type.getSuperclass()) {
            if ("net.minecraft.launchwrapper.LaunchClassLoader".equals(type.getName())) launchLoader = true;
        }
        if (!launchLoader) throw new IllegalArgumentException("The Forge client must use LaunchClassLoader");
        loader.getClass().getMethod("addURL", java.net.URL.class).invoke(loader, mod.toUri().toURL());
    }

    private static boolean hasMinecraftInstance(Class<?>[] classes) throws IllegalAccessException {
        for (Class<?> type : classes) {
            if ("net.minecraft.client.Minecraft".equals(type.getName())) return hasSingleton(type);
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
