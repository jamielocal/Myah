package dev.myah.render;

import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.BufferUtils;

/** Isolated first-person item bloom; leaves Minecraft's shader chain alone. */
public final class VisualEffects {
    private static final FloatBuffer CLEAR_COLOR = BufferUtils.createFloatBuffer(16);
    private final MyahConfig config;
    private Object world;
    private Framebuffer hand;
    private Framebuffer blur;
    private int glowProgram;
    private Method renderHand;
    private boolean capturedHand;
    private boolean capturingHand;
    private boolean glowFailed;

    public VisualEffects(MyahConfig config) { this.config = config; }

    public void reset() {
        world = null;
        capturedHand = false;
    }

    public void captureHand(RenderHandEvent event) {
        // Render hooks installed by other clients can fire again inside renderHand.
        if (capturingHand) return;
        Minecraft mc = Minecraft.getMinecraft();
        capturedHand = false;
        if (!config.visuals.itemGlow || glowFailed || mc.thePlayer == null || mc.theWorld == null
            || mc.gameSettings.thirdPersonView != 0 || mc.gameSettings.hideGUI
            || mc.gameSettings.anaglyph || mc.thePlayer.isSpectator() || mc.thePlayer.isPlayerSleeping()
            || mc.thePlayer.isBurning() || mc.thePlayer.isInsideOfMaterial(Material.water)
            || mc.thePlayer.isEntityInsideOpaqueBlock() || !OpenGlHelper.isFramebufferEnabled()) return;
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null) return;
        net.minecraft.util.ResourceLocation name = Item.itemRegistry.getNameForObject(held.getItem());
        if (!config.visuals.selectsItem(name == null ? "" : name.toString(), held.getItem() instanceof ItemSword)) return;

        capturingHand = true;
        int previousMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        try {
            ensureBuffers(mc);
            hand.framebufferClear();
            hand.bindFramebuffer(true);
            if (renderHand == null) {
                renderHand = ReflectionHelper.findMethod(EntityRenderer.class, mc.entityRenderer,
                    new String[] {"renderHand", "func_78476_b"}, float.class, int.class);
            }
            // Invoke the vanilla hand renderer directly; Forge dispatches this event outside it.
            renderHand.invoke(mc.entityRenderer, event.partialTicks, event.renderPass);
            capturedHand = true;
        } catch (Exception failure) {
            glowFailed = true;
            MyahLog.warn("Item Glow unavailable; keeping vanilla item rendering", failure);
        } finally {
            capturingHand = false;
            mc.getFramebuffer().bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(previousMode);
            GL11.glPopAttrib();
            syncState();
        }
    }

    public void render() {
        Minecraft mc = Minecraft.getMinecraft();
        boolean changedWorld = world != mc.theWorld;
        if (changedWorld) world = mc.theWorld;
        if (mc.theWorld == null || mc.thePlayer == null
            || mc.displayWidth <= 0 || mc.displayHeight <= 0 || mc.gameSettings.anaglyph) {
            release();
            return;
        }
        ScaledResolution screen = new ScaledResolution(mc);
        int previousMode = beginScreen(screen.getScaledWidth(), screen.getScaledHeight());
        try {
            if (config.visuals.itemGlow && capturedHand && !glowFailed && !changedWorld) {
                try { glow(mc); }
                catch (RuntimeException failure) {
                    glowFailed = true;
                    MyahLog.warn("Item Glow unavailable", failure);
                }
            }
            capturedHand = false;
            if (!config.visuals.itemGlow || glowFailed) releaseGlow();
        } finally {
            endScreen(previousMode);
        }
    }

    private void ensureBuffers(Minecraft mc) {
        if (hand != null && hand.framebufferWidth == mc.displayWidth && hand.framebufferHeight == mc.displayHeight) return;
        releaseGlow();
        hand = new Framebuffer(mc.displayWidth, mc.displayHeight, true);
        hand.setFramebufferColor(0F, 0F, 0F, 0F);
        hand.setFramebufferFilter(GL11.GL_LINEAR);
        blur = new Framebuffer(Math.max(1, mc.displayWidth / 2), Math.max(1, mc.displayHeight / 2), false);
        blur.setFramebufferColor(0F, 0F, 0F, 0F);
        blur.setFramebufferFilter(GL11.GL_LINEAR);
    }

    private void glow(Minecraft mc) {
        int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            if (glowProgram == 0) glowProgram = program();
            ScaledResolution screen = new ScaledResolution(mc);
            setup2D();
            GL20.glUseProgram(glowProgram);
            GL20.glUniform1i(GL20.glGetUniformLocation(glowProgram, "image"), 0);
            float radius = Math.max(1F, Math.min(20F, config.visuals.glowRadius)) * screen.getScaleFactor();
            blur.framebufferClear();
            blur.bindFramebuffer(true);
            drawGlowPass(hand.framebufferTexture, glowProgram, screen.getScaledWidth(), screen.getScaledHeight(),
                radius / mc.displayWidth / 4F, 0F, 0xFFFFFF, 1F, false);

            mc.getFramebuffer().bindFramebuffer(true);
            drawGlowPass(blur.framebufferTexture, glowProgram, screen.getScaledWidth(), screen.getScaledHeight(),
                0F, radius / mc.displayHeight / 4F, config.visuals.color(), config.visuals.glowIntensity, true);
        } finally {
            mc.getFramebuffer().bindFramebuffer(true);
            GL20.glUseProgram(oldProgram);
            GL11.glPopAttrib();
            syncState();
        }
    }

    static int beginScreen(int width, int height) {
        // Forge's Pre(ALL) event precedes vanilla setupOverlayRendering().
        int previousMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0D, width, height, 0D, -1D, 1D);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        return previousMode;
    }

    static void endScreen(int previousMode) {
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(previousMode);
    }

    static void drawGlowPass(int texture, int program, int width, int height, float dx, float dy,
                             int color, float intensity, boolean composite) {
        setup2D();
        if (composite) {
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
        } else {
            GlStateManager.disableBlend();
        }
        GL20.glUseProgram(program);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "image"), 0);
        GlStateManager.bindTexture(texture);
        GL20.glUniform2f(GL20.glGetUniformLocation(program, "direction"), dx, dy);
        GL20.glUniform4f(GL20.glGetUniformLocation(program, "tint"),
            (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, intensity);
        quad(width, height);
    }

    private static int program() {
        int vertex = 0, fragment = 0, program = 0;
        try {
            vertex = compile(GL20.GL_VERTEX_SHADER, "#version 120\nvoid main(){gl_Position=ftransform();gl_TexCoord[0]=gl_MultiTexCoord0;}");
            fragment = compile(GL20.GL_FRAGMENT_SHADER, "#version 120\nuniform sampler2D image; uniform vec2 direction; uniform vec4 tint;"
                + "void main(){vec2 uv=gl_TexCoord[0].xy;float a=0.0;float weight=0.0;"
                + "for(int i=-4;i<=4;i++){float w=exp(-float(i*i)/8.0);a+=texture2D(image,uv+direction*float(i)).a*w;weight+=w;}"
                + "gl_FragColor=vec4(tint.rgb,a/weight*tint.a);}");
            program = GL20.glCreateProgram();
            GL20.glAttachShader(program, vertex);
            GL20.glAttachShader(program, fragment);
            GL20.glLinkProgram(program);
            if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) throw new IllegalStateException("Glow shader link failed");
            return program;
        } catch (RuntimeException failure) {
            if (program != 0) GL20.glDeleteProgram(program);
            throw failure;
        } finally {
            if (vertex != 0) GL20.glDeleteShader(vertex);
            if (fragment != 0) GL20.glDeleteShader(fragment);
        }
    }

    private static int compile(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            GL20.glDeleteShader(shader);
            throw new IllegalStateException("Glow shader compile failed");
        }
        return shader;
    }

    private static void setup2D() {
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private static void quad(float width, float height) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0F, 1F); GL11.glVertex2f(0F, 0F);
        GL11.glTexCoord2f(0F, 0F); GL11.glVertex2f(0F, height);
        GL11.glTexCoord2f(1F, 0F); GL11.glVertex2f(width, height);
        GL11.glTexCoord2f(1F, 1F); GL11.glVertex2f(width, 0F);
        GL11.glEnd();
    }

    private static void syncState() {
        // glPopAttrib restores actual GL state; align Minecraft's cached state with it.
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager.bindTexture(0);
        GlStateManager.bindTexture(texture);
        boolean textured = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        if (textured) { GlStateManager.disableTexture2D(); GlStateManager.enableTexture2D(); }
        else { GlStateManager.enableTexture2D(); GlStateManager.disableTexture2D(); }
        int sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int destRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int destAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.tryBlendFuncSeparate(sourceRgb, destRgb, sourceAlpha, destAlpha);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        if (depth) { GlStateManager.disableDepth(); GlStateManager.enableDepth(); }
        else { GlStateManager.enableDepth(); GlStateManager.disableDepth(); }
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        if (blend) { GlStateManager.disableBlend(); GlStateManager.enableBlend(); }
        else { GlStateManager.enableBlend(); GlStateManager.disableBlend(); }
        boolean alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        if (alpha) { GlStateManager.disableAlpha(); GlStateManager.enableAlpha(); }
        else { GlStateManager.enableAlpha(); GlStateManager.disableAlpha(); }
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        if (lighting) { GlStateManager.disableLighting(); GlStateManager.enableLighting(); }
        else { GlStateManager.enableLighting(); GlStateManager.disableLighting(); }
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        if (cull) { GlStateManager.disableCull(); GlStateManager.enableCull(); }
        else { GlStateManager.enableCull(); GlStateManager.disableCull(); }
        boolean rescale = GL11.glIsEnabled(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
        if (rescale) { GlStateManager.disableRescaleNormal(); GlStateManager.enableRescaleNormal(); }
        else { GlStateManager.enableRescaleNormal(); GlStateManager.disableRescaleNormal(); }
        CLEAR_COLOR.clear();
        GL11.glGetFloat(GL11.GL_COLOR_CLEAR_VALUE, CLEAR_COLOR);
        GlStateManager.clearColor(1F, 1F, 1F, 1F);
        GlStateManager.clearColor(CLEAR_COLOR.get(0), CLEAR_COLOR.get(1), CLEAR_COLOR.get(2), CLEAR_COLOR.get(3));
        GlStateManager.depthMask(GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK));
        GlStateManager.resetColor();
    }

    private void releaseGlow() {
        boolean hadBuffers = hand != null || blur != null;
        if (hand != null) { hand.deleteFramebuffer(); hand = null; }
        if (blur != null) { blur.deleteFramebuffer(); blur = null; }
        if (glowProgram != 0) { GL20.glDeleteProgram(glowProgram); glowProgram = 0; }
        if (hadBuffers) Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(true);
    }

    private void release() {
        reset();
        releaseGlow();
    }
}
