package dev.myah.compat.lunar;

import org.objectweb.asm.ClassWriter;

/**
 * Recomputes stack map frames from the running client's own class hierarchy. Used for every class the
 * bridges rewrite with frames, so the JVM's type-checking verifier always sees a complete, correct table
 * and never has to fall back to the stricter inference verifier (which rejects some client-injected code).
 */
final class GameFrameWriter extends ClassWriter {
    private final ClassLoader loader;

    GameFrameWriter(ClassLoader loader) {
        super(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        this.loader = loader;
    }

    @Override protected String getCommonSuperClass(String left, String right) {
        try {
            Class<?> a = Class.forName(left.replace('/', '.'), false, loader);
            Class<?> b = Class.forName(right.replace('/', '.'), false, loader);
            if (a.isAssignableFrom(b)) return left;
            if (b.isAssignableFrom(a)) return right;
            if (a.isInterface() || b.isInterface()) return "java/lang/Object";
            do { a = a.getSuperclass(); } while (!a.isAssignableFrom(b));
            return a.getName().replace('.', '/');
        } catch (ClassNotFoundException failure) {
            throw new IllegalStateException("Could not verify hook frames", failure);
        }
    }
}
