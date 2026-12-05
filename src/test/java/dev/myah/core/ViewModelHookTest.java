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
