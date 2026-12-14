package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Optional JVM startup entry; failures must never prevent Minecraft from starting. */
public final class LunarStartupAgent {
    private LunarStartupAgent() { }

    public static void premain(String ignored, Instrumentation instrumentation) {
        Thread worker = new Thread(() -> {
            try {
                Path app = new java.io.File(LunarStartupAgent.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toPath().getParent();
                LauncherIntegrity.verifyDirectory(LauncherIntegrity.imageRoot(app));
                Path mod = null;
                try (java.nio.file.DirectoryStream<Path> jars = Files.newDirectoryStream(app, "myah-lunar-1.8.9-*.jar")) {
                    for (Path jar : jars) {
                        if (mod != null) throw new IllegalStateException("Multiple Lunar builds");
                        mod = jar;
                    }
                }
                if (mod == null) throw new IllegalStateException("Lunar build missing");
                System.setProperty("myah.startup.status", "waiting");
                long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(10);
                while (System.nanoTime() < deadline) {
                    Class<?> game = RuntimeAgent.gameMinecraft(instrumentation.getAllLoadedClasses());
                    if (game != null && RuntimeAgent.isIchorLoader(game.getClassLoader()) && RuntimeAgent.hasSingleton(game)) {
                        Class<?> constants = Class.forName("net.minecraft.realms.RealmsSharedConstants", true, game.getClassLoader());
                        String version = (String) constants.getField("VERSION_STRING").get(null);
                        if (!supportsVersion(version)) {
                            System.setProperty("myah.startup.status", "unsupported-version");
                            return;
                        }
                        // Wait for the first screen, after Minecraft has created its render resources.
                        java.lang.reflect.Field screen = game.getDeclaredField("currentScreen");
                        screen.setAccessible(true);
                        Object minecraft = game.getMethod("getMinecraft").invoke(null);
                        if (screen.get(minecraft) != null) {
                            RuntimeAgent.agentmain(mod.toString(), instrumentation);
                            System.setProperty("myah.startup.status", "ready");
                            return;
                        }
                    }
                    Thread.sleep(1000);
                }
                System.setProperty("myah.startup.status", "timed-out");
            } catch (Exception | LinkageError failure) {
                System.setProperty("myah.startup.status", "failed:" + failure.getClass().getSimpleName());
                System.err.println("[MYAH STARTUP] Could not load Myah (" + failure.getClass().getSimpleName() + ")");
            }
        }, "Myah-Lunar-Startup");
        worker.setDaemon(true);
        worker.start();
    }

    static boolean supportsVersion(String version) { return "1.8.9".equals(version); }
}
