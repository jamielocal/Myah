package dev.myah.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.opengl.GL11;

/** Small screen-copy blur for GUI backdrops; it never replaces Minecraft's post-processing chain. */
public final class ScreenBlur {
    private static int texture = -1;
    private static int textureWidth;
    private static int textureHeight;
    private static boolean captured;
    private static GuiScreen capturedScreen;

    private ScreenBlur() { }

    // ponytail: paused screens reuse one snapshot; add an FBO only if live paused-world blur is required.
    public static void capture() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.theWorld == null || minecraft.currentScreen == null) {
            captured = false;
            capturedScreen = null;
            return;
        }
        int width = minecraft.displayWidth;
        int height = minecraft.displayHeight;
        if (width <= 0 || height <= 0) {
            captured = false;
            return;
        }
        if (captured && capturedScreen == minecraft.currentScreen && minecraft.currentScreen.doesGuiPauseGame()
            && width == textureWidth && height == textureHeight) return;
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT);
        try {
            if (texture == -1) texture = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            if (width != textureWidth || height != textureHeight) {
                textureWidth = width;
                textureHeight = height;
            }
            GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, 0, 0, width, height, 0);
        } finally {
            GL11.glPopAttrib();
        }
        captured = true;
        capturedScreen = minecraft.currentScreen;
    }

    public static void draw() {
        if (!captured) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        ScaledResolution resolution = new ScaledResolution(minecraft);
        float width = resolution.getScaledWidth();
        float height = resolution.getScaledHeight();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            float[] offsets = {-2F, -1F, 0F, 1F, 2F};
            for (float offset : offsets) {
                GL11.glColor4f(1F, 1F, 1F, offset == 0F ? .16F : .12F);
                quad(width, height, offset, offset);
                if (offset != 0F) quad(width, height, -offset, offset);
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void quad(float width, float height, float x, float y) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0F, 1F); GL11.glVertex2f(x, y);
        GL11.glTexCoord2f(0F, 0F); GL11.glVertex2f(x, height + y);
        GL11.glTexCoord2f(1F, 0F); GL11.glVertex2f(width + x, height + y);
        GL11.glTexCoord2f(1F, 1F); GL11.glVertex2f(width + x, y);
        GL11.glEnd();
    }
}
