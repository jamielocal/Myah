package dev.myah.bootstrap;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Downloads and verifies the signed Myah Launcher into {@code %LOCALAPPDATA%/myah}, then starts it against
 * this Minecraft once Forge has finished loading, so Myah is loaded into the running game.
 */
@Mod(modid = MyahBootstrap.MODID, name = "Myah Bootstrap", version = MyahBootstrap.VERSION,
    clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public final class MyahBootstrap {
    public static final String MODID = "myahbootstrap";
    public static final String VERSION = "261213-main (beta)";
    private static final Logger LOG = LogManager.getLogger("MyahBootstrap");
    /** Injecting during mod loading would race Minecraft's client loop; wait for Forge to finish. */
    private static final CountDownLatch LOADED = new CountDownLatch(1);

    @Mod.EventHandler public void preInit(FMLPreInitializationEvent event) {
        Thread worker = new Thread(() -> {
            if (!System.getProperty("os.name", "").startsWith("Windows")) return;
            String local = System.getenv("LOCALAPPDATA");
            if (local == null || local.isEmpty()) return;
            try {
                Path executable;
                // Older installed Myah/Gson classes must not replace the bootstrap's trust implementation.
                try (java.net.URLClassLoader isolated = new java.net.URLClassLoader(
                        new java.net.URL[] {jarFile(MyahBootstrap.class.getProtectionDomain().getCodeSource().getLocation())},
                        ClassLoader.getSystemClassLoader().getParent())) {
                    executable = (Path) Class.forName("dev.myah.bootstrap.BootstrapInstaller", true, isolated)
                        .getMethod("prepare", Path.class, String.class)
                        .invoke(null, Paths.get(local, "myah"), BootstrapInstaller.MANIFEST_URL);
                }
                if (!LOADED.await(10, TimeUnit.MINUTES)) throw new IllegalStateException("Forge did not finish loading");
                String pid = ManagementFactory.getRuntimeMXBean().getName().split("@", 2)[0];
                if (!pid.matches("[1-9][0-9]*")) throw new IllegalStateException("Minecraft PID unavailable");
                new ProcessBuilder(executable.toString(), "--pid", pid, "--wait", "120")
                    .directory(executable.getParent().toFile()).start();
                LOG.info("Started the verified Myah launcher for this Minecraft (PID {})", pid);
            } catch (Exception failure) {
                // Only a launcher whose every file passed signature checks is ever started.
                Throwable cause = failure;
                while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
                LOG.warn("Verified Myah launcher unavailable ({}). Original installations were preserved.", cause.getClass().getSimpleName());
                if (cause instanceof java.util.jar.JarException) {
                    LOG.warn("The Java runtime rejected the bundled crypto provider. Select a current Java 8 runtime in your Minecraft launcher.");
                }
            }
        }, "Myah-Bootstrap");
        worker.setDaemon(true); worker.start();
    }

    /**
     * Forge's LaunchClassLoader reports a mod class's code source as the class entry itself
     * ({@code jar:file:/…/mod.jar!/dev/…/MyahBootstrap.class}); a class loader needs the jar file URL.
     */
    static java.net.URL jarFile(java.net.URL location) throws java.net.MalformedURLException {
        String text = location.toString();
        if (!text.startsWith("jar:")) return location;
        int separator = text.indexOf("!/");
        return new java.net.URL(text.substring("jar:".length(), separator < 0 ? text.length() : separator));
    }

    @Mod.EventHandler public void loadComplete(FMLLoadCompleteEvent event) {
        LOADED.countDown();
    }
}
