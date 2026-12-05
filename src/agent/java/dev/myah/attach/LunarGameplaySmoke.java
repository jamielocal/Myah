package dev.myah.attach;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;

/** Observes the installed render adapters in a loaded single-player fixture. */
public final class LunarGameplaySmoke {
    private LunarGameplaySmoke() { }

    public static String run(final Instrumentation instrumentation, Path jar) throws Exception {
        if (!Files.isRegularFile(jar)) throw new IllegalArgumentException("Gameplay smoke requires an MCP runtime jar");
        final Class<?> minecraft = find(instrumentation, "net.minecraft.client.Minecraft");
        final Object game = minecraft.getMethod("getMinecraft").invoke(null);
        if (!(Boolean) minecraft.getMethod("isSingleplayer").invoke(game)
            || minecraft.getField("theWorld").get(game) == null || minecraft.getField("thePlayer").get(game) == null) {
            return "not-run: load a disposable single-player world first";
        }
        final Class<?> coreType = activeCore(instrumentation);
        if (!"ready".equals(System.getProperty("myah.lunar.gameplay"))) {
            throw new IllegalStateException("Install the current Lunar runtime before testing gameplay hooks");
        }
        final Class<?> relay = Class.forName("dev.myah.attach.LunarHookRelay", true, minecraft.getClassLoader());
        final Field dispatcher = relay.getDeclaredField("dispatcher");
        dispatcher.setAccessible(true);
        @SuppressWarnings("unchecked") final BiFunction<String, Object[], Object> previous = (BiFunction<String, Object[], Object>) dispatcher.get(null);
        if (previous == null) throw new IllegalStateException("Myah's event relay is disconnected");
        final Method connect = relay.getMethod("connect", BiFunction.class);
        final AtomicLong camera = new AtomicLong(), hand = new AtomicLong(), player = new AtomicLong();
        final BiFunction<String, Object[], Object> wrapped = (event, arguments) -> {
            if ("gameplayCameraPre".equals(event)) camera.incrementAndGet();
            if ("gameplayHandPre".equals(event)) hand.incrementAndGet();
            if ("gameplayPlayerPre".equals(event)) player.incrementAndGet();
            try { return previous.apply(event, arguments); }
            catch (Throwable failure) {
                System.setProperty("myah.lunar.gameplay.smokeError", failure.getClass().getSimpleName());
                return Boolean.FALSE;
            }
        };
        final Object core = coreType.getMethod("get").invoke(null);
        final Object store = coreType.getMethod("config").invoke(core);
        final Object config = store.getClass().getMethod("get").invoke(store);
        final Object cosmetics = config.getClass().getField("cosmetics").get(config);
        final Object settings = minecraft.getField("gameSettings").get(game);
        final Object screen = minecraft.getField("currentScreen").get(game);
        final Method display = minecraft.getMethod("displayGuiScreen", minecraft.getField("currentScreen").getType());
        final boolean pause = bool(settings, "pauseOnLostFocus"), enabled = bool(cosmetics, "enabled");
        final boolean wings = bool(cosmetics, "wings"), cloth = bool(cosmetics, "clothCapes");
        final int view = settings.getClass().getField("thirdPersonView").getInt(settings);
        System.clearProperty("myah.lunar.gameplay.smokeError");
        boolean successful = false;
        try {
            client(minecraft, game, () -> {
                connect.invoke(null, wrapped);
                Class.forName("dev.myah.core.ViewModelHook", true, coreType.getClassLoader())
                    .getMethod("installLunar", Instrumentation.class).invoke(null, instrumentation);
                set(settings, "pauseOnLostFocus", false);
                set(settings, "thirdPersonView", 0);
                display.invoke(game, new Object[] {null});
                return null;
            });
            Thread.sleep(800L);
            client(minecraft, game, () -> {
                set(cosmetics, "enabled", true); set(cosmetics, "wings", true); set(cosmetics, "clothCapes", true);
                set(settings, "thirdPersonView", 1);
                return null;
            });
            Thread.sleep(800L);
            int layers = (Integer) client(minecraft, game, () -> cosmeticLayers(minecraft, game));
            System.setProperty("myah.lunar.gameplay.camera", Long.toString(camera.get()));
            System.setProperty("myah.lunar.gameplay.hand", Long.toString(hand.get()));
            System.setProperty("myah.lunar.gameplay.player", Long.toString(player.get()));
            boolean viewModel = (Boolean) Class.forName("dev.myah.core.ViewModelHook", false, coreType.getClassLoader()).getMethod("isInstalled").invoke(null);
            String problem = System.getProperty("myah.lunar.gameplayFailure", System.getProperty("myah.lunar.gameplay.smokeError", "none"));
            successful = camera.get() > 0 && hand.get() > 0 && player.get() > 0 && layers >= 2 && viewModel && "none".equals(problem);
            if (successful) System.setProperty("myah.lunar.gameplay.smoke", "ready");
            return (successful ? "PASS" : "NOT-CONFIRMED") + ": " + counts() + "; viewModel=" + viewModel
                + "; cosmeticLayers=" + layers + "; hookFailure=" + problem + "; itemGlow appearance not exercised";
        } finally {
            client(minecraft, game, () -> {
                try {
                    set(cosmetics, "enabled", enabled); set(cosmetics, "wings", wings); set(cosmetics, "clothCapes", cloth);
                    set(settings, "thirdPersonView", view); set(settings, "pauseOnLostFocus", pause);
                    display.invoke(game, screen);
                } finally {
                    connect.invoke(null, previous);
                }
                return null;
            });
        }
    }

    private static Class<?> find(Instrumentation instrumentation, String name) {
        for (Class<?> type : instrumentation.getAllLoadedClasses()) if (name.equals(type.getName())) return type;
        throw new IllegalStateException("A required runtime class is not loaded");
    }
    private static Class<?> activeCore(Instrumentation instrumentation) throws Exception {
        for (Class<?> type : instrumentation.getAllLoadedClasses()) if ("dev.myah.core.MyahCore".equals(type.getName())
            && (Boolean) type.getMethod("isAvailable").invoke(null)) {
            if ("ready".equals(System.getProperty("myah.lunar.events"))) return type;
        }
        throw new IllegalStateException("No active Myah core was found");
    }
    private static Object client(Class<?> minecraft, Object game, Callable<Object> action) throws Exception {
        FutureTask<Object> task = new FutureTask<Object>(action);
        minecraft.getMethod("addScheduledTask", Runnable.class).invoke(game, task);
        return task.get(15, TimeUnit.SECONDS);
    }
    private static boolean bool(Object owner, String name) throws Exception { return owner.getClass().getField(name).getBoolean(owner); }
    private static void set(Object owner, String name, Object value) throws Exception { owner.getClass().getField(name).set(owner, value); }
    private static String counts() {
        return "camera=" + System.getProperty("myah.lunar.gameplay.camera", "0")
            + "; hand=" + System.getProperty("myah.lunar.gameplay.hand", "0")
            + "; player=" + System.getProperty("myah.lunar.gameplay.player", "0");
    }
    private static int cosmeticLayers(Class<?> minecraft, Object game) throws Exception {
        Object manager = minecraft.getMethod("getRenderManager").invoke(game);
        Object player = minecraft.getField("thePlayer").get(game);
        Object renderer = null;
        for (Method method : manager.getClass().getMethods()) if ("getEntityRenderObject".equals(method.getName())
            && method.getParameterTypes().length == 1 && method.getParameterTypes()[0].isInstance(player)) {
            renderer = method.invoke(manager, player); break;
        }
        if (renderer == null) return 0;
        for (Class<?> type = renderer.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) if ("layerRenderers".equals(field.getName()) || "field_177097_h".equals(field.getName())) {
                field.setAccessible(true);
                int count = 0;
                for (Object layer : (Iterable<?>) field.get(renderer)) if (layer.getClass().getName().startsWith("dev.myah.cosmetic.CosmeticsRenderer$")) count++;
                return count;
            }
        }
        return 0;
    }
}
