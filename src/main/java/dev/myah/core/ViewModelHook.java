package dev.myah.core;

import dev.myah.config.MyahConfig;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.security.ProtectionDomain;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** Applies ViewModel inside the first-person renderer's own balanced matrix scope. */
public final class ViewModelHook implements ClassFileTransformer {
    private static final String OWNER = "dev/myah/core/ViewModelHook";
    private static volatile boolean installed;
    private final String itemMethod, matrixOwner, pushMethod;
    private final boolean relay;
    private boolean applied;

    private ViewModelHook(String itemMethod, String matrixOwner, String pushMethod, boolean relay) {
        this.itemMethod = itemMethod;
        this.matrixOwner = matrixOwner;
        this.pushMethod = pushMethod;
        this.relay = relay;
    }

    public static boolean isInstalled() { return installed; }

    public static synchronized void install(Instrumentation instrumentation) throws Exception {
        install(instrumentation, false);
    }

    public static synchronized void installLunar(Instrumentation instrumentation) throws Exception {
        install(instrumentation, true);
    }

    private static void install(Instrumentation instrumentation, boolean relay) throws Exception {
        if (installed) return;
        if (!instrumentation.isRetransformClassesSupported() || !instrumentation.isModifiableClass(ItemRenderer.class)) {
            throw new IllegalStateException("The JVM does not support the first-person rendering hook");
        }
        Method item = ReflectionHelper.findMethod(ItemRenderer.class, null,
            new String[] {"renderItemInFirstPerson", "func_78440_a"}, float.class);
        Method push = ReflectionHelper.findMethod(GlStateManager.class, null,
            new String[] {"pushMatrix", "func_179094_E"});
        ViewModelHook transformer = new ViewModelHook(item.getName(), Type.getInternalName(GlStateManager.class), push.getName(), relay);
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(ItemRenderer.class);
            if (!transformer.applied) throw new IllegalStateException("First-person item matrix scope was not found");
            installed = true;
        } catch (Exception | LinkageError failure) {
            instrumentation.removeTransformer(transformer);
            throw failure;
        }
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> type,
                                       ProtectionDomain domain, byte[] bytes) {
        if (loader != ItemRenderer.class.getClassLoader() || !Type.getInternalName(ItemRenderer.class).equals(name)) return null;
        byte[] result = patch(bytes, itemMethod, matrixOwner, pushMethod, relay);
        applied = result != null;
        return result;
    }

    static byte[] patch(byte[] bytes, final String itemMethod, final String matrixOwner, final String pushMethod) {
        return patch(bytes, itemMethod, matrixOwner, pushMethod, false);
    }

    static byte[] patch(byte[] bytes, final String itemMethod, final String matrixOwner, final String pushMethod, final boolean relay) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        final boolean[] inserted = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                MethodVisitor delegate = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (!itemMethod.equals(name) || !"(F)V".equals(descriptor)) return delegate;
                return new MethodVisitor(Opcodes.ASM5, delegate) {
                    @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                        if (!inserted[0] && opcode == Opcodes.INVOKESTATIC && matrixOwner.equals(owner)
                            && pushMethod.equals(name) && "()V".equals(descriptor)) {
                            if (relay) {
                                super.visitLdcInsn("viewModel");
                                super.visitInsn(Opcodes.ICONST_0);
                                super.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/myah/attach/LunarHookRelay", "fire", "(Ljava/lang/String;[Ljava/lang/Object;)V", false);
                            } else super.visitMethodInsn(Opcodes.INVOKESTATIC, OWNER, "apply", "()V", false);
                            inserted[0] = true;
                        }
                    }
                };
            }
        }, 0);
        return inserted[0] ? writer.toByteArray() : null;
    }

    public static void apply() {
        if (!MyahCore.isAvailable()) return;
        MyahConfig.Utilities settings = MyahCore.get().config().get().utilities;
        if (!settings.viewModel) return;
        GlStateManager.translate(settings.viewModelX, settings.viewModelY, settings.viewModelZ);
        GlStateManager.scale(settings.viewModelScale, settings.viewModelScale, settings.viewModelScale);
    }
}
