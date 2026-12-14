package net.minecraftforge.fml.relauncher;

import dev.myah.compat.RuntimeMappings;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class ReflectionHelper {
    public static Field findField(Class<?> type, String... names) {
        for (String name : names) for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(RuntimeMappings.get().runtimeField(current, name));
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) { }
        }
        throw new IllegalArgumentException("Compatibility field was not found in " + type.getName());
    }

    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> type, E instance, String... names) {
        try { return (T) findField(type, names).get(instance); }
        catch (IllegalAccessException failure) { throw new IllegalStateException("Could not read compatibility field", failure); }
    }

    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> type, E instance, int index) {
        try { Field field = type.getDeclaredFields()[index]; field.setAccessible(true); return (T) field.get(instance); }
        catch (IllegalAccessException failure) { throw new IllegalStateException("Could not read compatibility field", failure); }
    }

    public static <T, E> void setPrivateValue(Class<? super T> type, T instance, E value, String... names) {
        try { findField(type, names).set(instance, value); }
        catch (IllegalAccessException failure) { throw new IllegalStateException("Could not write compatibility field", failure); }
    }

    public static <T, E> void setPrivateValue(Class<? super T> type, T instance, E value, int index) {
        try { Field field = type.getDeclaredFields()[index]; field.setAccessible(true); field.set(instance, value); }
        catch (IllegalAccessException failure) { throw new IllegalStateException("Could not write compatibility field", failure); }
    }

    public static <E> Method findMethod(Class<? super E> type, E instance, String[] names, Class<?>... parameters) {
        for (String name : names) for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(RuntimeMappings.get().runtimeMethod(current, name, parameters), parameters);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) { }
        }
        throw new IllegalArgumentException("Compatibility method was not found in " + type.getName());
    }

    @SuppressWarnings("unchecked")
    public static Class<? super Object> getClass(ClassLoader loader, String... names) {
        for (String name : names) {
            try {
                String runtime = RuntimeMappings.get().runtimeClass(name.replace('.', '/')).replace('/', '.');
                return (Class<? super Object>) Class.forName(runtime, false, loader);
            }
            catch (ClassNotFoundException ignored) { }
        }
        throw new IllegalArgumentException("Compatibility class was not found");
    }
}
