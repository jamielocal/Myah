package dev.myah.attach;

import java.net.URL;
import java.net.URLClassLoader;

/** Keeps Myah and its small Forge API shim separate from the client's optional Forge module. */
final class LunarClassLoader extends URLClassLoader {
    LunarClassLoader(URL source, ClassLoader game) { super(new URL[] {source}, game); }

    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null && (name.startsWith("dev.myah.") || name.startsWith("net.minecraftforge."))) {
                try { type = findClass(name); }
                catch (ClassNotFoundException absent) { /* Shared relay and unbundled types come from the parent. */ }
            }
            if (type == null) type = super.loadClass(name, false);
            if (resolve) resolveClass(type);
            return type;
        }
    }
}
