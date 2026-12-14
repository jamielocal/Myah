package dev.myah.bootstrap;

import java.nio.file.Path;
import java.nio.file.Paths;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Downloads and verifies the signed Myah Launcher into {@code %LOCALAPPDATA%/myah}. It only installs the
 * launcher files: it never starts the launcher or injects anything into this Minecraft.
 */
@Mod(modid = MyahBootstrap.MODID, name = "Myah Bootstrap", version = MyahBootstrap.VERSION,
    clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public final class MyahBootstrap {
    public static final String MODID = "myahbootstrap";
    public static final String VERSION = "261213-main (beta)";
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
                LOG.info("Verified Myah launcher installed: {}", executable.getParent());
            } catch (Exception failure) {
                LOG.warn("Verified Myah launcher unavailable ({}). Original installations were preserved.", failure.getClass().getSimpleName());
            }
        }, "Myah-Bootstrap");
        worker.setDaemon(true); worker.start();
    }
}
