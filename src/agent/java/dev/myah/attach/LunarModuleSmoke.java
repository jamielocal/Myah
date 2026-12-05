package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Local single-player smoke checks; never invokes module action buttons or account operations. */
final class LunarModuleSmoke {
    private static final Set<String> CONDITIONAL = new HashSet<String>(Arrays.asList(
        "trap-alerts", "anticheat", "prevent-crash", "hacker-alert", "snipe-alert", "item-alerts", "armor-alerts",
        "bed-tracker", "teams", "party-automation", "auto-gg", "auto-gl", "party-notifier", "party-utils",
        "hypixel", "myah-users", "auto-updater", "discord", "urchin", "packet-test", "auto-compass",
        "anti-misplace", "anti-multi-purchase", "connection-alerts", "tab-stats", "stats-overlay", "free-compass"));
    private static final Set<String> NO_TOGGLE = new HashSet<String>(Arrays.asList(
        "hypixel", "myah-users", "auto-updater", "discord", "urchin", "packet-test", "party-automation",
        "auto-gg", "auto-gl", "party-notifier", "party-utils"));

    private LunarModuleSmoke() { }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static String prepareWorld(Instrumentation instrumentation) throws Exception {
        Class<?> minecraft = LunarRuntimeProbe.find(instrumentation.getAllLoadedClasses(), "net.minecraft.client.Minecraft");
        if (minecraft == null) return "BLOCKED: Minecraft is not loaded";
        Object game = minecraft.getMethod("getMinecraft").invoke(null);
        return onClient(minecraft, game, () -> {
            if (minecraft.getField("theWorld").get(game) != null) {
                return Boolean.TRUE.equals(minecraft.getMethod("isSingleplayer").invoke(game))
                    ? "Single-player world already loaded; fixture creation skipped" : "BLOCKED: a multiplayer world is loaded";
            }
            String name = "Myah-Compatibility-" + System.currentTimeMillis();
            java.io.File data = (java.io.File) minecraft.getField("mcDataDir").get(game);
            if (new java.io.File(data, "saves/" + name).exists()) throw new IllegalStateException("Test world name already exists");
            ClassLoader loader = minecraft.getClassLoader();
            Class<?> settings = Class.forName("net.minecraft.world.WorldSettings", true, loader);
            Class<?> gameType = Class.forName("net.minecraft.world.WorldSettings$GameType", true, loader);
            Class<?> worldType = Class.forName("net.minecraft.world.WorldType", true, loader);
            Object creative = Enum.valueOf((Class<Enum>) gameType, "CREATIVE");
            Object flat = worldType.getField("FLAT").get(null);
            Object options = settings.getConstructor(long.class, gameType, boolean.class, boolean.class, worldType)
                .newInstance(1L, creative, false, false, flat);
            settings.getMethod("enableCommands").invoke(options);
            minecraft.getMethod("launchIntegratedServer", String.class, String.class, settings).invoke(game, name, "Myah Compatibility Test", options);
            return "Prepared disposable flat creative world: " + name;
        });
    }

    static String run(Instrumentation instrumentation) throws Exception {
        Class<?> minecraft = LunarRuntimeProbe.find(instrumentation.getAllLoadedClasses(), "net.minecraft.client.Minecraft");
        if (minecraft == null) return "BLOCKED: Minecraft is not loaded";
        final Object game = minecraft.getMethod("getMinecraft").invoke(null);
        if (minecraft.getField("theWorld").get(game) == null || !Boolean.TRUE.equals(minecraft.getMethod("isSingleplayer").invoke(game))) {
            return "BLOCKED: load a disposable single-player world before running module smoke checks";
        }
        ClassLoader mod = null;
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if ("dev.myah.core.MyahCore".equals(type.getName()) && Boolean.TRUE.equals(type.getMethod("isAvailable").invoke(null))) {
                if ("ready".equals(System.getProperty("myah.lunar.events"))) mod = type.getClassLoader();
            }
        }
        if (mod == null) return "BLOCKED: no active Myah bridge";
        final ClassLoader loader = mod;
        List<?> modules = onClient(minecraft, game, () -> (List<?>) Class.forName("dev.myah.ui.clickgui.ClickGuiCatalog", true, loader)
            .getMethod("create", Class.forName("net.minecraft.client.gui.GuiScreen", false, loader)).invoke(null, new Object[] {null}));
        StringBuilder report = new StringBuilder("Single-player module smoke: UI rendering and reversible local toggles; conditional behavior is NOT certified.\n");
        int passed = 0, failed = 0, conditional = 0;
        for (Object module : new ArrayList<Object>(modules)) {
            final String id = (String) module.getClass().getMethod("id").invoke(module);
            String result = onClient(minecraft, game, () -> check(module, id, loader));
            if (result.startsWith("FAIL")) failed++; else passed++;
            if (CONDITIONAL.contains(id)) conditional++;
            report.append(id).append(": ").append(result);
            if (CONDITIONAL.contains(id)) report.append("; requires matching server, fixture, media or service for behavioral confirmation");
            report.append('\n');
            if (!"ready".equals(System.getProperty("myah.lunar.events"))) {
                report.append("FAIL: bridge stopped during smoke checks\n");
                failed++;
                break;
            }
        }
        report.append("Summary: ").append(passed).append(" UI/toggle checks passed, ").append(failed)
            .append(" failed, ").append(conditional).append(" conditional modules; no external actions were executed.");
        return report.toString();
    }

    @SuppressWarnings("unchecked")
    private static String check(Object module, String id, ClassLoader loader) {
        BooleanSupplier getter = null;
        Consumer<Boolean> setter = null;
        Boolean original = null;
        try {
            Class<?> type = module.getClass();
            Field enabled = type.getDeclaredField("enabled"); enabled.setAccessible(true);
            Field toggle = type.getDeclaredField("toggle"); toggle.setAccessible(true);
            getter = (BooleanSupplier) enabled.get(module);
            setter = (Consumer<Boolean>) toggle.get(module);
            if (getter != null && setter != null && !NO_TOGGLE.contains(id)) {
                original = getter.getAsBoolean();
                setter.accept(!original);
                if (getter.getAsBoolean() == original) return "FAIL toggle did not change";
            }
            type.getMethod("bounds", float.class, float.class, float.class).invoke(module, 16F, 16F, 300F);
            type.getMethod("setExpanded", boolean.class, boolean.class).invoke(module, true, false);
            type.getMethod("render", float.class, float.class).invoke(module, -1F, -1F);
            return original == null ? "PASS UI render (no external/action invocation)" : "PASS UI render and toggle round trip";
        } catch (Throwable failure) {
            Throwable cause = failure instanceof InvocationTargetException ? ((InvocationTargetException) failure).getCause() : failure;
            return "FAIL " + cause.getClass().getSimpleName();
        } finally {
            if (original != null && setter != null) setter.accept(original);
            try { Class.forName("dev.myah.render.RenderPrimitives", true, loader).getMethod("restoreHudState").invoke(null); }
            catch (ReflectiveOperationException ignored) { }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T onClient(Class<?> minecraft, Object game, Callable<T> callable) throws Exception {
        final Object[] result = new Object[1];
        Future<?> future = (Future<?>) minecraft.getMethod("addScheduledTask", Runnable.class).invoke(game, (Runnable) () -> {
            try { result[0] = callable.call(); }
            catch (Exception failure) { throw new IllegalStateException("Module smoke task failed", failure); }
        });
        future.get(60, TimeUnit.SECONDS);
        return (T) result[0];
    }
}
