package dev.myah.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.objectweb.asm.*;
import static org.junit.Assert.*;

public final class ViewModelHookTest {
    @Test public void lunarCallsOnlyTheGameVisibleRelay() {
        byte[] patched = ViewModelHook.patch(renderer("hand", "(F)V"), "hand", "Matrix", "push", true);
        final List<String> callbacks = new ArrayList<String>();
        new ClassReader(patched).accept(new ClassVisitor(Opcodes.ASM5) {
            @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean itf) {
                        if (owner.startsWith("dev/myah/")) callbacks.add(owner + "." + method);
                    }
                };
            }
        }, 0);
        assertEquals(Arrays.asList("dev/myah/attach/LunarHookRelay.fire"), callbacks);
    }
    @Test public void appliesOnceInsideTheHeldItemMatrixScope() {
        byte[] patched = ViewModelHook.patch(renderer("hand", "(F)V"), "hand", "Matrix", "push");
        assertNotNull(patched);
        final List<String> calls = new ArrayList<String>();
        new ClassReader(patched).accept(new ClassVisitor(Opcodes.ASM5) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        calls.add(name);
                    }
                };
            }
        }, 0);
        assertEquals(Arrays.asList("push", "apply", "push", "pop", "pop"), calls);
    }

    @Test public void leavesOtherRenderMethodsAndOverloadsAlone() {
        assertNull(ViewModelHook.patch(renderer("world", "(F)V"), "hand", "Matrix", "push"));
        assertNull(ViewModelHook.patch(renderer("hand", "(FF)V"), "hand", "Matrix", "push"));
    }

    /** 1.7 Animations: the use pose's constant 0 swing comes from Myah, and falls back to 0 when disconnected. */
    @Test public void routesTheUsePoseSwingThroughMyahAndFallsBackToVanilla() throws Exception {
        String name = "myah/test/FirstPerson";
        boolean[] animated = {false};
        byte[] patched = ViewModelHook.patchItem(firstPerson(name), "render", name, "push", name, "transform", true, animated);
        assertTrue(animated[0]);
        Class<?> type = new FixtureLoader().define(patched);
        Object instance = type.newInstance();
        List<String> events = new ArrayList<String>();
        try {
            dev.myah.attach.LunarHookRelay.connect((event, arguments) -> {
                events.add(event);
                return "animationSwing".equals(event) ? Float.valueOf(.5F) : null;
            });
            type.getMethod("render", float.class).invoke(instance, 1F);
            assertEquals(.5F, type.getField("swing").getFloat(null), 0F);
            assertEquals(Arrays.asList("viewModel", "animationSwing"), events);
        } finally {
            dev.myah.attach.LunarHookRelay.connect(null);
        }
        type.getMethod("render", float.class).invoke(instance, 1F);
        assertEquals("Disconnected Myah must leave vanilla's 0 swing", 0F, type.getField("swing").getFloat(null), 0F);
    }

    @Test public void leavesNonZeroTransformCallsAlone() {
        boolean[] animated = {false};
        assertNotNull(ViewModelHook.patchItem(renderer("hand", "(F)V"), "hand", "Matrix", "push", "Renderer", "transform", false, animated));
        assertFalse(animated[0]);
    }

    /** NoHurtCam: every hurt-effect call is bracketed, and the effect itself still runs. */
    @Test public void bracketsEveryHurtCameraCall() throws Exception {
        String name = "myah/test/Camera";
        byte[] patched = ViewModelHook.patchRenderer(camera(name), name, "hurt", true);
        assertNotNull(patched);
        Class<?> type = new FixtureLoader().define(patched);
        Object instance = type.newInstance();
        List<String> events = new ArrayList<String>();
        try {
            dev.myah.attach.LunarHookRelay.connect((event, arguments) -> { events.add(event); return null; });
            type.getMethod("setup", float.class).invoke(instance, 1F);
        } finally {
            dev.myah.attach.LunarHookRelay.connect(null);
        }
        assertEquals(Arrays.asList("hurtCameraPre", "hurtCameraPost", "hurtCameraPre", "hurtCameraPost"), events);
        assertEquals(2, type.getField("hurts").getInt(null));
        assertNull(ViewModelHook.patchRenderer(camera(name), name, "otherMethod", true));
    }

    /** {@code render(F)V}: push(); transform(f, 0F); with {@code transform} storing its swing argument. */
    private static byte[] firstPerson(String name) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "swing", "F", null, null).visitEnd();
        constructor(writer);
        MethodVisitor push = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "push", "()V", null, null);
        push.visitCode(); push.visitInsn(Opcodes.RETURN); push.visitMaxs(0, 0); push.visitEnd();
        MethodVisitor transform = writer.visitMethod(Opcodes.ACC_PRIVATE, "transform", "(FF)V", null, null);
        transform.visitCode();
        transform.visitVarInsn(Opcodes.FLOAD, 2);
        transform.visitFieldInsn(Opcodes.PUTSTATIC, name, "swing", "F");
        transform.visitInsn(Opcodes.RETURN); transform.visitMaxs(0, 0); transform.visitEnd();
        MethodVisitor render = writer.visitMethod(Opcodes.ACC_PUBLIC, "render", "(F)V", null, null);
        render.visitCode();
        render.visitMethodInsn(Opcodes.INVOKESTATIC, name, "push", "()V", false);
        render.visitVarInsn(Opcodes.ALOAD, 0);
        render.visitVarInsn(Opcodes.FLOAD, 1);
        render.visitInsn(Opcodes.FCONST_0);
        render.visitMethodInsn(Opcodes.INVOKESPECIAL, name, "transform", "(FF)V", false);
        render.visitInsn(Opcodes.RETURN); render.visitMaxs(0, 0); render.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code setup(F)V} calls the private {@code hurt(F)V} twice, as the world and hand passes do. */
    private static byte[] camera(String name) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "hurts", "I", null, null).visitEnd();
        constructor(writer);
        MethodVisitor hurt = writer.visitMethod(Opcodes.ACC_PRIVATE, "hurt", "(F)V", null, null);
        hurt.visitCode();
        hurt.visitFieldInsn(Opcodes.GETSTATIC, name, "hurts", "I");
        hurt.visitInsn(Opcodes.ICONST_1); hurt.visitInsn(Opcodes.IADD);
        hurt.visitFieldInsn(Opcodes.PUTSTATIC, name, "hurts", "I");
        hurt.visitInsn(Opcodes.RETURN); hurt.visitMaxs(0, 0); hurt.visitEnd();
        MethodVisitor setup = writer.visitMethod(Opcodes.ACC_PUBLIC, "setup", "(F)V", null, null);
        setup.visitCode();
        for (int pass = 0; pass < 2; pass++) {
            setup.visitVarInsn(Opcodes.ALOAD, 0);
            setup.visitVarInsn(Opcodes.FLOAD, 1);
            setup.visitMethodInsn(Opcodes.INVOKESPECIAL, name, "hurt", "(F)V", false);
        }
        setup.visitInsn(Opcodes.RETURN); setup.visitMaxs(0, 0); setup.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void constructor(ClassWriter writer) {
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN); constructor.visitMaxs(0, 0); constructor.visitEnd();
    }

    private static final class FixtureLoader extends ClassLoader {
        FixtureLoader() { super(ViewModelHookTest.class.getClassLoader()); }
        Class<?> define(byte[] bytes) { return defineClass(null, bytes, 0, bytes.length); }
    }

    private byte[] renderer(String name, String descriptor) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "Renderer", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        method.visitCode();
        for (String operation : new String[] {"push", "push", "pop", "pop"}) {
            method.visitMethodInsn(Opcodes.INVOKESTATIC, "Matrix", operation, "()V", false);
        }
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 3);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
