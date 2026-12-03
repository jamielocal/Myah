package dev.myah.ui.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.Project;

/**
 * Slowly rotating title-screen panorama, drawn from the active resource pack's six panorama faces.
 * A few jittered, fading passes give it the same soft focus as the main menu.
 */
final class PanoramaBackground {
    private static final ResourceLocation[] FACES = new ResourceLocation[6];
    private static final long START = System.currentTimeMillis();
    private static final int PASSES = 16;

    static {
        for (int i = 0; i < FACES.length; i++) {
            FACES[i] = new ResourceLocation("textures/gui/title/background/panorama_" + i + ".png");
        }
    }

    private PanoramaBackground() { }

    static void draw() {
        Minecraft mc = Minecraft.getMinecraft();
        float ticks = (System.currentTimeMillis() - START) / 50F;
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getWorldRenderer();

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        Project.gluPerspective(120F, mc.displayWidth / (float) Math.max(1, mc.displayHeight), .05F, 10F);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.color(1F, 1F, 1F, 1F);
        // Vanilla renders rolled 90° into a texture and transposes it on blit; drawing straight to
        // the screen, those combine into a single point reflection.
        GlStateManager.scale(-1F, -1F, -1F);
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.enableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        try {
            for (int pass = 0; pass < PASSES; pass++) {
                GlStateManager.pushMatrix();
                float jitterX = ((pass % 4) / 4F - .5F) / 64F;
                float jitterY = ((pass / 4) / 4F - .5F) / 64F;
                GlStateManager.translate(jitterX, jitterY, 0F);
                GlStateManager.rotate((float) Math.sin(ticks / 400F) * 25F + 20F, 1F, 0F, 0F);
                GlStateManager.rotate(-ticks * .1F, 0F, 1F, 0F);
                int alpha = 255 / (pass + 1);
                for (int face = 0; face < FACES.length; face++) {
                    GlStateManager.pushMatrix();
                    orient(face);
                    mc.getTextureManager().bindTexture(FACES[face]);
                    buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
                    buffer.pos(-1D, -1D, 1D).tex(0D, 0D).color(255, 255, 255, alpha).endVertex();
                    buffer.pos(1D, -1D, 1D).tex(1D, 0D).color(255, 255, 255, alpha).endVertex();
                    buffer.pos(1D, 1D, 1D).tex(1D, 1D).color(255, 255, 255, alpha).endVertex();
                    buffer.pos(-1D, 1D, 1D).tex(0D, 1D).color(255, 255, 255, alpha).endVertex();
                    tessellator.draw();
                    GlStateManager.popMatrix();
                }
                GlStateManager.popMatrix();
                // Later passes only soften colour; leave destination alpha untouched.
                GlStateManager.colorMask(true, true, true, false);
            }
        } finally {
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.matrixMode(GL11.GL_PROJECTION);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.popMatrix();
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableAlpha();
            GlStateManager.enableDepth();
            GlStateManager.color(1F, 1F, 1F, 1F);
        }
    }

    private static void orient(int face) {
        switch (face) {
            case 1: GlStateManager.rotate(90F, 0F, 1F, 0F); break;
            case 2: GlStateManager.rotate(180F, 0F, 1F, 0F); break;
            case 3: GlStateManager.rotate(-90F, 0F, 1F, 0F); break;
            case 4: GlStateManager.rotate(-90F, 1F, 0F, 0F); break;
            case 5: GlStateManager.rotate(90F, 1F, 0F, 0F); break;
            default: break;
        }
    }
}
