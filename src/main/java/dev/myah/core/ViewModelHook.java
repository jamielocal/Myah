package dev.myah.core;

import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import dev.myah.render.OldAnimations;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Method;
import java.security.ProtectionDomain;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * First-person and camera render hooks: ViewModel (required), 1.7 Animations and NoHurtCam (optional).
 * Every insertion is straight-line calls with no branches, so existing stack map frames stay valid on
 * every client, including Badlion's agent-rewritten classes.
 */
public final class ViewModelHook implements ClassFileTransformer {
    private static final String OWNER = "dev/myah/core/ViewModelHook";
    private static final String RELAY = "dev/myah/attach/LunarHookRelay";
    private static volatile boolean installed;
    private static volatile boolean animationsReady, noHurtCamReady;
    /** Render-thread only: whether hurtCameraPre pushed a matrix for hurtCameraPost to discard. */
    private static boolean hurtCameraPushed;

    private final String itemMethod, matrixOwner, pushMethod, itemOwner, transformMethod, rendererOwner, hurtMethod;
    private final boolean relay;
    private volatile boolean patchRenderer = true;
    private boolean applied;

    private ViewModelHook(String itemMethod, String matrixOwner, String pushMethod, String itemOwner, String transformMethod,
                          String rendererOwner, String hurtMethod, boolean relay) {
        this.itemMethod = itemMethod;
        this.matrixOwner = matrixOwner;
        this.pushMethod = pushMethod;
        this.itemOwner = itemOwner;
        this.transformMethod = transformMethod;
        this.rendererOwner = rendererOwner;
        this.hurtMethod = hurtMethod;
        this.relay = relay;
    }

    public static boolean isInstalled() { return installed; }
    public static boolean animationsReady() { return animationsReady; }
    public static boolean noHurtCamReady() { return noHurtCamReady; }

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
        String transform = optionalMethod(ItemRenderer.class, new String[] {"transformFirstPersonItem", "func_178096_b"}, float.class, float.class);
        String hurt = instrumentation.isModifiableClass(EntityRenderer.class)
            ? optionalMethod(EntityRenderer.class, new String[] {"hurtCameraEffect", "func_78482_e"}, float.class) : null;
        ViewModelHook transformer = new ViewModelHook(item.getName(), Type.getInternalName(GlStateManager.class), push.getName(),
            Type.getInternalName(ItemRenderer.class), transform, Type.getInternalName(EntityRenderer.class), hurt, relay);
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(ItemRenderer.class);
            if (!transformer.applied) throw new IllegalStateException("First-person item matrix scope was not found");
            installed = true;
        } catch (Exception | LinkageError failure) {
            instrumentation.removeTransformer(transformer);
            throw failure;
        }
        if (hurt == null) {
            transformer.patchRenderer = false;
        } else {
            try {
                instrumentation.retransformClasses(EntityRenderer.class);
            } catch (Exception | LinkageError failure) {
                // NoHurtCam is optional: stop patching the camera so later retransforms stay valid.
                transformer.patchRenderer = false;
                noHurtCamReady = false;
                MyahLog.warn("NoHurtCam unavailable on this client", failure);
                try { instrumentation.retransformClasses(EntityRenderer.class); }
                catch (Exception | LinkageError ignored) { MyahLog.info("Camera renderer restore after NoHurtCam failure was rejected"); }
            }
        }
        System.setProperty("myah.hooks.animations", animationsReady ? "ready" : "unavailable");
        System.setProperty("myah.hooks.noHurtCam", noHurtCamReady ? "ready" : "unavailable");
        if (!animationsReady) MyahLog.info("Animations unavailable: this client's first-person renderer has no vanilla use pose");
        if (!noHurtCamReady) MyahLog.info("NoHurtCam unavailable: this client's camera renderer has no vanilla hurt effect call");
    }

    private static <T> String optionalMethod(Class<T> owner, String[] names, Class<?>... parameters) {
        try { return ReflectionHelper.<T>findMethod(owner, null, names, parameters).getName(); }
        catch (RuntimeException absent) { return null; }
    }

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> type,
                                       ProtectionDomain domain, byte[] bytes) {
        if (loader != ItemRenderer.class.getClassLoader()) return null;
        if (itemOwner.equals(name)) {
            boolean[] animated = {false};
            byte[] result = patchItem(bytes, itemMethod, matrixOwner, pushMethod, itemOwner, transformMethod, relay, animated);
            applied = result != null;
            animationsReady = animated[0];
            return result;
        }
        if (patchRenderer && hurtMethod != null && rendererOwner.equals(name)) {
            byte[] result = patchRenderer(bytes, rendererOwner, hurtMethod, relay);
            noHurtCamReady = result != null;
            return result;
        }
        return null;
    }

    static byte[] patch(byte[] bytes, final String itemMethod, final String matrixOwner, final String pushMethod) {
        return patch(bytes, itemMethod, matrixOwner, pushMethod, false);
    }

    static byte[] patch(byte[] bytes, final String itemMethod, final String matrixOwner, final String pushMethod, final boolean relay) {
        return patchItem(bytes, itemMethod, matrixOwner, pushMethod, null, null, relay, new boolean[1]);
    }

    /**
     * Inserts ViewModel after the first matrix push in the first-person method (required; otherwise
     * {@code null}). When {@code transformMethod} is known, each {@code transformFirstPersonItem(f, 0.0F)}
     * call there takes its swing from {@link OldAnimations} instead; {@code animated[0]} reports whether any did.
     */
    static byte[] patchItem(byte[] bytes, String itemMethod, String matrixOwner, String pushMethod,
                            String itemOwner, String transformMethod, boolean relay, boolean[] animated) {
        ClassNode node = new ClassNode(Opcodes.ASM5);
        new ClassReader(bytes).accept(node, 0);
        boolean viewModel = false;
        for (MethodNode method : node.methods) {
            if (!itemMethod.equals(method.name) || !"(F)V".equals(method.desc)) continue;
            for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
                if (!(instruction instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) instruction;
                if (!viewModel && call.getOpcode() == Opcodes.INVOKESTATIC && matrixOwner.equals(call.owner)
                    && pushMethod.equals(call.name) && "()V".equals(call.desc)) {
                    method.instructions.insert(call, relay ? relayFire("viewModel")
                        : single(new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, "apply", "()V", false)));
                    viewModel = true;
                } else if (transformMethod != null && call.owner.equals(itemOwner) && transformMethod.equals(call.name)
                    && "(FF)V".equals(call.desc)) {
                    AbstractInsnNode swing = previousCode(call);
                    if (swing == null || swing.getOpcode() != Opcodes.FCONST_0) continue;
                    if (relay) {
                        // LunarHookRelay.number("animationSwing", new Object[0], 0F)
                        InsnList prefix = new InsnList();
                        prefix.add(new LdcInsnNode("animationSwing"));
                        prefix.add(new InsnNode(Opcodes.ICONST_0));
                        prefix.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
                        method.instructions.insertBefore(swing, prefix);
                        method.instructions.insert(swing, new MethodInsnNode(Opcodes.INVOKESTATIC, RELAY, "number",
                            "(Ljava/lang/String;[Ljava/lang/Object;F)F", false));
                    } else {
                        method.instructions.insert(swing, new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, "animationSwing", "(F)F", false));
                    }
                    animated[0] = true;
                }
            }
        }
        if (!viewModel) {
            animated[0] = false;
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** Brackets every {@code hurtCameraEffect(F)V} call so NoHurtCam can discard its rotation. */
    static byte[] patchRenderer(byte[] bytes, String rendererOwner, String hurtMethod, boolean relay) {
        ClassNode node = new ClassNode(Opcodes.ASM5);
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
                if (!(instruction instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) instruction;
                if (!rendererOwner.equals(call.owner) || !hurtMethod.equals(call.name) || !"(F)V".equals(call.desc)) continue;
                method.instructions.insertBefore(call, relay ? relayFire("hurtCameraPre")
                    : single(new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, "hurtCameraPre", "()V", false)));
                method.instructions.insert(call, relay ? relayFire("hurtCameraPost")
                    : single(new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, "hurtCameraPost", "()V", false)));
                changed = true;
            }
        }
        if (!changed) return null;
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static AbstractInsnNode previousCode(AbstractInsnNode instruction) {
        AbstractInsnNode previous = instruction.getPrevious();
        while (previous != null && previous.getOpcode() < 0) previous = previous.getPrevious();
        return previous;
    }

    private static InsnList relayFire(String event) {
        InsnList code = new InsnList();
        code.add(new LdcInsnNode(event));
        code.add(new InsnNode(Opcodes.ICONST_0));
        code.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RELAY, "fire", "(Ljava/lang/String;[Ljava/lang/Object;)V", false));
        return code;
    }

    private static InsnList single(AbstractInsnNode instruction) {
        InsnList code = new InsnList();
        code.add(instruction);
        return code;
    }

    public static void apply() {
        if (!MyahCore.isAvailable()) return;
        MyahConfig.Utilities settings = MyahCore.get().config().get().utilities;
        if (!settings.viewModel) return;
        GlStateManager.translate(settings.viewModelX, settings.viewModelY, settings.viewModelZ);
        GlStateManager.scale(settings.viewModelScale, settings.viewModelScale, settings.viewModelScale);
    }

    public static float animationSwing(float vanilla) { return OldAnimations.usingSwing(vanilla); }

    public static void hurtCameraPre() {
        hurtCameraPushed = MyahCore.isAvailable() && MyahCore.get().config().get().utilities.noHurtCam;
        if (hurtCameraPushed) GlStateManager.pushMatrix();
    }

    public static void hurtCameraPost() {
        if (!hurtCameraPushed) return;
        hurtCameraPushed = false;
        GlStateManager.popMatrix();
    }
}
