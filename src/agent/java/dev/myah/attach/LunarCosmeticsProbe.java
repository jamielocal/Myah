package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/** Drives the local Lunar cosmetic unlocker once and reports what the bridge actually resolved. */
final class LunarCosmeticsProbe {
    private LunarCosmeticsProbe() { }

    static String run(Instrumentation instrumentation, boolean enable) throws Exception {
        Class<?> minecraft = null;
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if ("net.minecraft.client.Minecraft".equals(type.getName())) { minecraft = type; break; }
        }
        if (minecraft == null) return "minecraft: not loaded";
        ClassLoader loader = minecraft.getClassLoader();
        Class<?> core = null;
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if (!"dev.myah.core.MyahCore".equals(type.getName())) continue;
            try {
                if (Boolean.TRUE.equals(type.getMethod("isAvailable").invoke(null))) {
                    core = type;
                    loader = type.getClassLoader();
                    break;
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Not the active Myah runtime.
            }
        }
        if (core == null) return "myah: not loaded";
        Object coreInstance = core.getMethod("get").invoke(null);
        if (coreInstance == null) return "myah: core not initialized";
        Object service = coreInstance.getClass().getMethod("cosmetics").invoke(coreInstance);
        if (service == null) return "myah: cosmetics service unavailable";
        Object unlockState = service.getClass().getMethod("unlocker").invoke(service);
        Object bridgeState = service.getClass().getMethod("lunarCosmetics").invoke(service);

        // Flip the live config flags the unlocker reads, then use its real persist path.
        Field configField = unlockState.getClass().getDeclaredField("config");
        configField.setAccessible(true);
        Object config = configField.get(unlockState);
        Object settings = config.getClass().getField("cosmetics").get(config);
        settings.getClass().getField("enabled").setBoolean(settings, enable);
        settings.getClass().getField("unlockAll").setBoolean(settings, enable);
        if (enable) {
            unlockState.getClass().getMethod("unlockAll").invoke(unlockState);
        } else {
            unlockState.getClass().getMethod("lockAll").invoke(unlockState);
        }

        Method tick = service.getClass().getMethod("tick");
        for (int pass = 0; pass < 5; pass++) {
            tick.invoke(service);
            Thread.sleep(250L);
        }

        StringBuilder out = new StringBuilder();
        out.append("unlocker enabled: ").append(enable).append('\n');
        Map<?, ?> snapshot = (Map<?, ?>) bridgeState.getClass().getMethod("snapshot").invoke(bridgeState);
        for (Map.Entry<?, ?> entry : snapshot.entrySet()) {
            out.append("snapshot.").append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
        }
        out.append("available: ").append(bridgeState.getClass().getMethod("available").invoke(bridgeState)).append('\n');
        out.append("registryCount: ").append(bridgeState.getClass().getMethod("registryCount").invoke(bridgeState)).append('\n');
        out.append("liveOwned: ").append(bridgeState.getClass().getMethod("liveOwned").invoke(bridgeState)).append('\n');
        out.append("patchedOwners: ").append(bridgeState.getClass().getMethod("patchedOwners").invoke(bridgeState)).append('\n');
        out.append("usedAllCosmeticsIngest: ").append(bridgeState.getClass().getMethod("usedAllCosmeticsIngest").invoke(bridgeState)).append('\n');
        out.append("status: ").append(bridgeState.getClass().getMethod("status").invoke(bridgeState)).append('\n');
        return out.toString();
    }
}
