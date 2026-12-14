package dev.myah.attach;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;

/** Inspects already loaded types only; never initializes game classes or changes game state. */
final class LunarRuntimeProbe {
    static final String ARGUMENT = "myah:lunar-probe";
    static final String REPORT_PROPERTY = "myah.attach.lunar.report";

    private LunarRuntimeProbe() { }

    static String report(Class<?>[] classes) {
        StringBuilder report = new StringBuilder("Lunar runtime probe (Myah is not loaded by this probe)\n");
        boolean ichor = false;
        int minecraftClasses = 0;
        for (Class<?> type : classes) {
            if (type.getName().startsWith("com.moonsworth.lunar.ichor.")) ichor = true;
            if (type.getName().startsWith("net.minecraft.")) minecraftClasses++;
        }
        report.append("Ichor classes: ").append(ichor ? "loaded" : "not loaded").append('\n');
        report.append("Badlion classes: ").append(RuntimeAgent.isBadlion(classes) ? "loaded" : "not loaded").append('\n');
        for (Class<?> type : classes) {
            if (!RuntimeAgent.OBFUSCATED_MINECRAFT.equals(type.getName())) continue;
            report.append("Obfuscated Minecraft candidate loader: ").append(loaderChain(type.getClassLoader())).append('\n');
        }
        report.append("Minecraft classes: ").append(minecraftClasses).append('\n');
        Class<?> minecraft = RuntimeAgent.gameMinecraft(classes);
        if (minecraft == null) {
            report.append("Named Minecraft class: not loaded; runtime mappings need inspection\n");
        } else {
            report.append("Minecraft loader: ").append(loaderName(minecraft.getClassLoader())).append('\n');
            report.append("Public addURL: ").append(hasPublicAddUrl(minecraft.getClassLoader())).append('\n');
            report.append("Minecraft entry points: ").append(entryPoints(minecraft)).append('\n');
            try {
                Object instance = minecraft.getMethod("getMinecraft").invoke(null);
                report.append("World loaded: ").append(minecraft.getField("theWorld").get(instance) != null).append('\n');
                report.append("Single-player: ").append(minecraft.getMethod("isSingleplayer").invoke(instance)).append('\n');
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                report.append("World state: unavailable\n");
            }
        }
        for (String name : new String[] {
            "net.minecraftforge.fml.common.Loader",
            "net.minecraftforge.common.MinecraftForge",
            "net.minecraftforge.fml.common.FMLCommonHandler",
            "net.minecraftforge.fml.common.eventhandler.EventBus",
            "net.minecraftforge.fml.common.gameevent.TickEvent$ClientTickEvent",
            "net.minecraftforge.client.event.RenderGameOverlayEvent",
            "net.minecraftforge.client.event.ClientChatReceivedEvent"
        }) {
            Class<?> type = find(classes, name);
            report.append(name).append(": ").append(type == null ? "not loaded" : loaderName(type.getClassLoader())).append('\n');
        }
        Class<?> debug = find(classes, "net.minecraft.client.gui.GuiOverlayDebug");
        if (debug != null) {
            report.append("Debug list methods:");
            for (Method method : debug.getDeclaredMethods()) if (java.util.List.class.isAssignableFrom(method.getReturnType())) {
                report.append(' ').append(method.getName()).append('/').append(method.getParameterTypes().length);
            }
            report.append('\n');
        }
        report.append("Loaded types do not prove compatible mappings or event delivery.\n");
        report.append("Standard Lunar runtime support is experimental; this probe does not initialize Myah.\n");
        for (String key : new String[] {"myah.attach.status", "myah.attach.linkFailure", "myah.attach.failure", "myah.lunar.verifyFailure", "myah.hooks.animations", "myah.hooks.noHurtCam", "myah.lunar.active", "myah.lunar.events", "myah.lunar.ticks", "myah.lunar.frames", "myah.lunar.screen", "myah.lunar.eventFailure",
            "myah.lunar.mouse", "myah.lunar.gameplay", "myah.lunar.gameplay.camera", "myah.lunar.gameplay.hand", "myah.lunar.gameplay.player", "myah.lunar.gameplayFailure"}) {
            report.append(key).append(": ").append(System.getProperty(key, "unset")).append('\n');
        }
        return report.toString();
    }

    /** Lists loaded type names matching a caller-supplied case-insensitive substring. Read-only. */
    static String names(Class<?>[] classes, String needle) {
        String wanted = needle.toLowerCase(java.util.Locale.ROOT);
        java.util.TreeSet<String> matches = new java.util.TreeSet<String>();
        java.util.Map<String, Integer> packages = new java.util.TreeMap<String, Integer>();
        for (Class<?> type : classes) {
            String name = type.getName();
            if (name.toLowerCase(java.util.Locale.ROOT).indexOf(wanted) < 0) continue;
            matches.add(name);
            int end = name.lastIndexOf('.');
            String owner = end < 0 ? "(default)" : name.substring(0, end);
            Integer count = packages.get(owner);
            packages.put(owner, count == null ? 1 : count + 1);
        }
        StringBuilder out = new StringBuilder("Loaded types matching '").append(needle).append("': ")
            .append(matches.size()).append('\n');
        out.append("Packages:\n");
        for (java.util.Map.Entry<String, Integer> entry : packages.entrySet()) {
            out.append("  ").append(entry.getKey()).append("  (").append(entry.getValue()).append(")\n");
        }
        out.append("Types:\n");
        for (String name : matches) out.append("  ").append(name).append('\n');
        return out.toString();
    }

    static Class<?> find(Class<?>[] classes, String name) {
        for (Class<?> type : classes) if (name.equals(type.getName())) return type;
        return null;
    }

    static boolean hasPublicAddUrl(ClassLoader loader) {
        if (loader == null) return false;
        try {
            Method method = loader.getClass().getMethod("addURL", URL.class);
            return method.getReturnType() == Void.TYPE && !Modifier.isStatic(method.getModifiers());
        } catch (NoSuchMethodException | SecurityException | LinkageError unavailable) {
            return false;
        }
    }

    static String entryPoints(Class<?> type) {
        StringBuilder names = new StringBuilder();
        try {
            for (Method method : type.getDeclaredMethods()) {
                String name = method.getName();
                if (name.equals("getMinecraft") || name.equals("func_71410_x")
                    || name.equals("addScheduledTask") || name.equals("func_152344_a")
                    || name.equals("runTick") || name.equals("func_71407_l")) {
                    if (names.length() > 0) names.append(", ");
                    names.append(name);
                }
            }
        } catch (LinkageError | SecurityException unavailable) {
            return "unavailable (" + unavailable.getClass().getSimpleName() + ")";
        }
        return names.length() == 0 ? "no MCP/SRG matches" : names.toString();
    }

    /** Loader class hierarchy, e.g. {@code a.B < java.net.URLClassLoader < ...}; names only. */
    static String loaderChain(ClassLoader loader) {
        if (loader == null) return "bootstrap";
        StringBuilder chain = new StringBuilder();
        for (Class<?> type = loader.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            if (chain.length() > 0) chain.append(" < ");
            chain.append(type.getName());
        }
        return chain.toString();
    }

    private static String loaderName(ClassLoader loader) {
        return loader == null ? "bootstrap" : loader.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(loader));
    }
}
