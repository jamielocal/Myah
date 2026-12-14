package dev.myah.attach;

import java.util.function.BiFunction;

/** System-loader relay: instrumented game classes never depend on an isolated Myah loader. */
public final class LunarHookRelay {
    private static volatile BiFunction<String, Object[], Object> dispatcher;

    private LunarHookRelay() { }

    public static void connect(BiFunction<String, Object[], Object> callback) { dispatcher = callback; }

    public static Object rewrite(String event, Object[] arguments) {
        BiFunction<String, Object[], Object> callback = dispatcher;
        if (callback != null) return callback.apply(event, arguments);
        if ("chat".equals(event)) return arguments[0];
        if ("guiAction".equals(event)) vanillaAction(arguments[0], arguments[1]);
        return null;
    }

    public static void fire(String event, Object[] arguments) { rewrite(event, arguments); }

    public static boolean cancel(String event, Object[] arguments) { return Boolean.TRUE.equals(rewrite(event, arguments)); }

    /** A float answer from Myah, or the vanilla value when Myah is disconnected or has none. */
    public static float number(String event, Object[] arguments, float fallback) {
        Object value = rewrite(event, arguments);
        return value instanceof Float ? (Float) value : fallback;
    }

    private static void vanillaAction(Object screen, Object button) {
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
                if (!("actionPerformed".equals(method.getName()) || "func_146284_a".equals(method.getName()))
                    || method.getParameterTypes().length != 1 || !method.getParameterTypes()[0].isInstance(button)) continue;
                try {
                    method.setAccessible(true);
                    method.invoke(screen, button);
                    return;
                } catch (ReflectiveOperationException failure) {
                    throw new IllegalStateException("Vanilla GUI action failed", failure);
                }
            }
        }
        throw new IllegalStateException("Vanilla GUI action method was not found");
    }
}
