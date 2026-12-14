package dev.myah.core;

import dev.myah.compat.lunar.LunarEventBridge;
import dev.myah.compat.lunar.LunarGameplayBridge;
import dev.myah.cosmetic.LunarCosmeticBridge;
import java.io.File;
import java.lang.instrument.Instrumentation;
import java.util.List;
import java.util.concurrent.Future;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.FileResourcePack;
import net.minecraft.client.resources.IResourcePack;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Client-thread startup for the isolated MCP build and its local compatibility event buses. */
public final class LunarBootstrap {
    private LunarBootstrap() { }

    public static Future<?> start(final Instrumentation instrumentation) {
        final Minecraft minecraft = Minecraft.getMinecraft();
        return minecraft.addScheduledTask(new Runnable() {
            @Override public void run() {
                List<IResourcePack> packs = ReflectionHelper.getPrivateValue(Minecraft.class, minecraft,
                    "defaultResourcePacks", "field_110449_ao");
                IResourcePack pack = null;
                try {
                    File source = new File(LunarBootstrap.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                    pack = new FileResourcePack(source);
                    packs.add(pack);
                    minecraft.refreshResources();
                    MyahCore.create(new File(minecraft.mcDataDir, "config"));
                    MyahCore.get().initialize();
                    LunarEventBridge.install(instrumentation);
                    LunarGameplayBridge.install(instrumentation);
                    LunarCosmeticBridge.install(instrumentation);
                    ViewModelHook.installLunar(instrumentation);
                    MyahCore.get().postInitialize();
                    System.setProperty("myah.lunar.active", "true");
                } catch (Throwable failure) {
                    try { LunarGameplayBridge.uninstall(instrumentation); }
                    catch (Throwable cleanup) { failure.addSuppressed(cleanup); }
                    try { LunarEventBridge.uninstall(instrumentation); }
                    catch (Throwable cleanup) { failure.addSuppressed(cleanup); }
                    if (MyahCore.isAvailable()) {
                        try { MyahCore.get().shutdown(); }
                        catch (Throwable cleanup) { failure.addSuppressed(cleanup); }
                    }
                    if (pack != null) packs.remove(pack);
                    throw new IllegalStateException("Plain Lunar compatibility initialization failed", failure);
                }
            }
        });
    }
}
