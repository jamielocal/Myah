package dev.myah.bootstrap;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.lang.management.ManagementFactory;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Fetches a pinned, signed launcher and targets the Minecraft JVM that loaded this mod. */
@Mod(modid = MyahBootstrap.MODID, name = "Myah Bootstrap", version = MyahBootstrap.VERSION,
    clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public final class MyahBootstrap {
    public static final String MODID = "myahbootstrap";
    public static final String VERSION = "261206-main (beta)";
    private static final Logger LOG = LogManager.getLogger("MyahBootstrap");

    @Mod.EventHandler public void preInit(FMLPreInitializationEvent event) {
        Thread worker = new Thread(() -> {
            if (!System.getProperty("os.name", "").startsWith("Windows")) return;
            String local = System.getenv("LOCALAPPDATA");
            if (local == null || local.isEmpty()) return;
            try {
                Path executable;
                // Older installed Myah/Gson classes must not replace the bootstrap's trust implementation.
                try (java.net.URLClassLoader isolated = new java.net.URLClassLoader(
                        new java.net.URL[] {MyahBootstrap.class.getProtectionDomain().getCodeSource().getLocation()},
                        ClassLoader.getSystemClassLoader().getParent())) {
                    executable = (Path) Class.forName("dev.myah.bootstrap.BootstrapInstaller", true, isolated)
                        .getMethod("prepare", Path.class, String.class)
                        .invoke(null, Paths.get(local, "myah"), BootstrapInstaller.MANIFEST_URL);
                }
                String pid = ManagementFactory.getRuntimeMXBean().getName().split("@", 2)[0];
                if (!pid.matches("[1-9][0-9]*")) throw new IllegalStateException("Minecraft PID unavailable");
                new ProcessBuilder(executable.toString(), "--pid", pid, "--wait", "60")
                    .directory(executable.getParent().toFile()).start();
            } catch (Exception failure) {
                // Never launch an unverified legacy installation after an update failure.
                LOG.warn("Verified Myah launcher unavailable ({}). Original installations were preserved.", failure.getClass().getSimpleName());
            }
        }, "Myah-Bootstrap");
        worker.setDaemon(true); worker.start();
    }
}
