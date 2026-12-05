package dev.myah.core;

import java.io.File;
import java.util.List;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.FileResourcePack;
import net.minecraft.client.resources.IResourcePack;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Entry point after the release jar is available in the running game's transforming class loader. */
public final class RuntimeBootstrap {
    private static Future<?> initialization;

    private RuntimeBootstrap() { }

    public static synchronized Future<?> start() {
        if (initialization != null) {
            return initialization;
        }
        final Minecraft minecraft = Minecraft.getMinecraft();
        initialization = minecraft.addScheduledTask(new Runnable() {
            @Override public void run() {
                if (MyahCore.isAvailable()) {
                    return;
                }
                try {
                    File jar = resourceJar(RuntimeBootstrap.class.getProtectionDomain().getCodeSource().getLocation());
                    List<IResourcePack> packs = ReflectionHelper.getPrivateValue(Minecraft.class, minecraft,
                        "defaultResourcePacks", "field_110449_ao");
                    packs.add(new FileResourcePack(jar));
                    minecraft.refreshResources();
                    MyahCore.create(new File(minecraft.mcDataDir, "config"));
                    MyahCore core = MyahCore.get();
                    if (usesNativeForge(Minecraft.class.getClassLoader())) {
                        ForgeRuntimeEventRegistration registration = new ForgeRuntimeEventRegistration(jar);
                        core.initialize(registration);
                        core.postInitialize(registration);
                    } else {
                        core.initialize();
                        core.postInitialize();
                    }
                    if (minecraft.getNetHandler() != null) {
                        core.preventCrash().attach(minecraft.getNetHandler().getNetworkManager());
                        core.connectionAlerts().onConnected();
                        core.users().onServerConnected();
                    }
                } catch (Exception failure) {
                    throw new IllegalStateException("Runtime initialization failed; restart before retrying a failed initialization", failure);
                }
            }
        });
        return initialization;
    }

    static boolean usesNativeForge(ClassLoader loader) {
        for (Class<?> type = loader.getClass(); type != null; type = type.getSuperclass()) {
            if ("net.minecraft.launchwrapper.LaunchClassLoader".equals(type.getName())) {
                return true;
            }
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

    static File resourceJar(java.net.URL location) throws Exception {
        if ("jar".equals(location.getProtocol())) {
            location = ((java.net.JarURLConnection) location.openConnection()).getJarFileURL();
        }
        return new File(location.toURI());
    }
}
