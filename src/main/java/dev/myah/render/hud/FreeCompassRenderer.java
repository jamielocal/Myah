package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

/** Local-only direction display for a player in the current world. */
public final class FreeCompassRenderer {
    private final MyahConfig config;
    private final FontManager fonts;

    public FreeCompassRenderer(MyahConfig config, FontManager fonts) {
        this.config = config;
        this.fonts = fonts;
    }

    public void render() {
        String targetName = config.utilities.freeCompassTarget;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.utilities.freeCompass || targetName == null || targetName.trim().isEmpty()
            || minecraft.thePlayer == null || minecraft.theWorld == null) return;

        EntityPlayer target = findTarget(minecraft, targetName);
        String label;
        float relativeYaw = 0F;
        if (target == null) {
            label = targetName + " is not visible";
        } else {
            double dx = target.posX - minecraft.thePlayer.posX;
            double dz = target.posZ - minecraft.thePlayer.posZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            relativeYaw = relativeBearing(dx, dz, minecraft.thePlayer.rotationYaw);
            label = target.getName() + "  " + Math.round(distance) + "m";
        }

        ScaledResolution resolution = new ScaledResolution(minecraft);
        int centerX = resolution.getScaledWidth() / 2;
        float top = 8F;
        float cardWidth = Math.max(116F, fonts.medium(10F).width(label) + 48F);
        float left = centerX - cardWidth / 2F;
        RenderPrimitives.roundedRect(left, top, cardWidth, 36F, 6F, 0xB8141820);
        RenderPrimitives.outline(left, top, cardWidth, 36F, 6F, 1F, 0x553B4653);

        if (target != null) drawArrow(centerX, top + 11F, relativeYaw);
        label = dev.myah.chat.PlayerNames.colorize(label);
        fonts.medium(10F).draw(label, centerX - fonts.medium(10F).width(label) / 2F,
            top + 22F, target == null ? 0xFFFFC078 : 0xFFEAF2F8);
    }

    private static EntityPlayer findTarget(Minecraft minecraft, String name) {
        for (Object value : minecraft.theWorld.playerEntities) {
            if (value instanceof EntityPlayer) {
                EntityPlayer player = (EntityPlayer) value;
                if (player != minecraft.thePlayer && name.equalsIgnoreCase(player.getName())) return player;
            }
        }
        return null;
    }

    private static void drawArrow(float x, float y, float relativeYaw) {
        GlStateManager.pushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GlStateManager.translate(x, y, 0F);
            GlStateManager.rotate(relativeYaw, 0F, 0F, 1F);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(0.28F, 0.88F, 0.73F, 1F);
            GL11.glBegin(GL11.GL_TRIANGLES);
            GL11.glVertex2f(0F, -7F); GL11.glVertex2f(5F, 6F); GL11.glVertex2f(0F, 3F);
            GL11.glVertex2f(0F, -7F); GL11.glVertex2f(0F, 3F); GL11.glVertex2f(-5F, 6F);
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
            GlStateManager.popMatrix();
        }
    }

    static float relativeBearing(double dx, double dz, float yaw) {
        return wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90D) - yaw);
    }

    static float wrapDegrees(float value) {
        value %= 360F;
        if (value >= 180F) value -= 360F;
        if (value < -180F) value += 360F;
        return value;
    }
}
