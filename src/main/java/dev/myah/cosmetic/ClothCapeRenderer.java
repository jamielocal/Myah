package dev.myah.cosmetic;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/** Uses the player's existing texture and lighting; no shaders, downloads, or extra GPU textures. */
public final class ClothCapeRenderer {
    private final ClothCapeMesh mesh = new ClothCapeMesh();

    public void render(ClothCapeSimulation simulation, float partialTicks) {
        mesh.build(simulation, partialTicks);
        boolean normalized = GL11.glIsEnabled(GL11.GL_NORMALIZE);
        GlStateManager.pushMatrix();
        try {
            GL11.glEnable(GL11.GL_NORMALIZE);
            GlStateManager.scale(.0625F, .0625F, .0625F);
            GL11.glBegin(GL11.GL_QUADS);
            try {
                for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
                    GL11.glNormal3f(mesh.value(vertex, 5), mesh.value(vertex, 6), mesh.value(vertex, 7));
                    GL11.glTexCoord2f(mesh.value(vertex, 3), mesh.value(vertex, 4));
                    GL11.glVertex3f(mesh.value(vertex, 0), mesh.value(vertex, 1), mesh.value(vertex, 2));
                }
            } finally { GL11.glEnd(); }
        } finally {
            if (!normalized) GL11.glDisable(GL11.GL_NORMALIZE);
            GL11.glNormal3f(0F, 0F, 1F);
            GlStateManager.popMatrix();
        }
    }
}
