package dev.myah.cosmetic;

import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.client.renderer.entity.layers.LayerCape;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.opengl.GL11;

/** Wraps the existing cape layer, including OptiFine's, and retains it for all unaffected players. */
public final class CosmeticsRenderer {
    private static final ResourceLocation DRAGON = new ResourceLocation("textures/entity/enderdragon/dragon.png");
    private final CosmeticsService service;
    private final MyahConfig config;
    private final Set<RenderPlayer> installed = Collections.newSetFromMap(new WeakHashMap<RenderPlayer, Boolean>());

    public CosmeticsRenderer(CosmeticsService service, MyahConfig config) {
        this.service = service;
        this.config = config;
    }

    @SubscribeEvent
    public void beforePlayer(RenderPlayerEvent.Pre event) {
        if (!installed.add(event.renderer)) { return; }
        try {
            List<LayerRenderer<AbstractClientPlayer>> layers = ReflectionHelper.getPrivateValue(
                RendererLivingEntity.class, event.renderer, "layerRenderers", "field_177097_h");
            boolean replaced = false;
            for (int index = 0; index < layers.size(); index++) {
                if (layers.get(index) instanceof LayerCape) {
                    layers.set(index, new CapeLayer(event.renderer, layers.get(index)));
                    replaced = true;
                }
            }
            if (!replaced) { event.renderer.addLayer(new CapeLayer(event.renderer, null)); }
            event.renderer.addLayer(new WingsLayer(event.renderer));
        } catch (RuntimeException failure) {
            MyahLog.warn("Could not attach cosmetics to player renderer", failure);
        }
    }

    private final class CapeLayer implements LayerRenderer<AbstractClientPlayer> {
        private final RenderPlayer renderer;
        private final LayerRenderer<AbstractClientPlayer> original;
        private final ClothCapeRenderer cloth = new ClothCapeRenderer();

        private CapeLayer(RenderPlayer renderer, LayerRenderer<AbstractClientPlayer> original) {
            this.renderer = renderer;
            this.original = original;
        }

        @Override public void doRenderLayer(AbstractClientPlayer player, float limbSwing, float limbAmount,
                                             float partialTicks, float age, float yaw, float pitch, float scale) {
            boolean custom = service.hidesAccountCape(player);
            ResourceLocation texture = custom ? service.cape(player)
                : config.cosmetics.clothCapes && player.isWearing(EnumPlayerModelParts.CAPE) ? player.getLocationCape() : null;
            if (!custom && texture == null) {
                if (original != null) { original.doRenderLayer(player, limbSwing, limbAmount, partialTicks, age, yaw, pitch, scale); }
                return;
            }
            if (texture == null || player.isInvisible() || player.isSpectator() || player.isPlayerSleeping()) { return; }
            renderer.bindTexture(texture);
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(0F, 0F, .125F);
                if (Minecraft.getMinecraft().currentScreen instanceof GuiInventory) {
                    // The inventory renderer supplies artificial player motion; a static cape
                    // keeps that preview from inheriting a stale world-animation transform.
                    GlStateManager.rotate(6F, 1F, 0F, 0F);
                    GlStateManager.rotate(180F, 0F, 1F, 0F);
                    renderer.getMainModel().renderCape(.0625F);
                    return;
                }
                double x = interpolate(player.prevChasingPosX, player.chasingPosX, partialTicks)
                    - interpolate(player.prevPosX, player.posX, partialTicks);
                double y = interpolate(player.prevChasingPosY, player.chasingPosY, partialTicks)
                    - interpolate(player.prevPosY, player.posY, partialTicks);
                double z = interpolate(player.prevChasingPosZ, player.chasingPosZ, partialTicks)
                    - interpolate(player.prevPosZ, player.posZ, partialTicks);
                float angle = (float) interpolate(player.prevRenderYawOffset, player.renderYawOffset, partialTicks) * .017453292F;
                float sin = MathHelper.sin(angle);
                float cos = -MathHelper.cos(angle);
                float lift = MathHelper.clamp_float((float) y * 10F, -6F, 32F);
                float forward = MathHelper.clamp_float((float) (x * sin + z * cos) * 100F, 0F, 150F);
                float side = MathHelper.clamp_float((float) (x * cos - z * sin) * 100F, -90F, 90F);
                float walk = (float) interpolate(player.prevDistanceWalkedModified, player.distanceWalkedModified, partialTicks);
                float bob = (float) interpolate(player.prevCameraYaw, player.cameraYaw, partialTicks);
                lift += MathHelper.sin(walk * 6F) * 32F * bob;
                if (player.isSneaking()) {
                    lift += 25F;
                    if (config.cosmetics.clothCapes) GlStateManager.translate(0F, .142F, -.0178F);
                }
                GlStateManager.rotate(6F + forward / 2F + lift, 1F, 0F, 0F);
                GlStateManager.rotate(side / 2F, 0F, 0F, 1F);
                GlStateManager.rotate(180F - side / 2F, 0F, 1F, 0F);
                if (config.cosmetics.clothCapes) cloth.render(service.cloth().simulation(player), partialTicks);
                else renderer.getMainModel().renderCape(.0625F);
            } finally {
                GlStateManager.popMatrix();
                GlStateManager.color(1F, 1F, 1F, 1F);
            }
        }

        @Override public boolean shouldCombineTextures() { return false; }
    }

    private final class WingsLayer implements LayerRenderer<AbstractClientPlayer> {
        private final RenderPlayer renderer;
        private final ModelRenderer wing;
        private final ModelRenderer tip;

        private WingsLayer(RenderPlayer renderer) {
            this.renderer = renderer;
            ModelBase model = new ModelBase() { };
            model.textureWidth = 256;
            model.textureHeight = 256;
            wing = new ModelRenderer(model, 112, 88);
            wing.addBox(-56F, -4F, -4F, 56, 8, 8);
            wing.setTextureOffset(-56, 88).addBox(-56F, 0F, 2F, 56, 0, 56);
            tip = new ModelRenderer(model, 112, 136);
            tip.setRotationPoint(-56F, 0F, 0F);
            tip.addBox(-56F, -2F, -2F, 56, 4, 4);
            tip.setTextureOffset(-56, 144).addBox(-56F, 0F, 2F, 56, 0, 56);
            wing.addChild(tip);
        }

        @Override public void doRenderLayer(AbstractClientPlayer player, float limbSwing, float limbAmount,
                                             float partialTicks, float age, float yaw, float pitch, float scale) {
            int color = service.wingColor(player);
            if (color < 0 || player.isInvisible() || player.isSpectator() || player.isPlayerSleeping()) return;
            MyahConfig.Cosmetics settings = config.cosmetics;
            boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            GlStateManager.pushMatrix();
            try {
                renderer.bindTexture(DRAGON);
                GlStateManager.color((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
                GlStateManager.disableCull();
                if (player.isSneaking()) { GlStateManager.translate(0F, .2F, 0F); }
                renderer.getMainModel().bipedBody.postRender(.0625F);
                GlStateManager.translate(0F, .30F, .2F);
                GlStateManager.rotate(-70F, 1F, 0F, 0F);
                float size = .22F * (service.isLocal(player) ? settings.wingScale : 1F);
                GlStateManager.scale(size, size, size);
                float flap = (player.ticksExisted + partialTicks) * .18F * (service.isLocal(player) ? settings.wingSpeed : 1F);
                wing.rotateAngleX = .25F;
                wing.rotateAngleY = .35F + MathHelper.sin(flap) * .3F;
                wing.rotateAngleZ = -.15F;
                tip.rotateAngleY = -.45F - MathHelper.sin(flap + .6F) * .2F;
                wing.render(.0625F);
                GlStateManager.scale(-1F, 1F, 1F);
                wing.render(.0625F);
            } finally {
                if (culling) { GlStateManager.enableCull(); }
                GlStateManager.color(1F, 1F, 1F, 1F);
                GlStateManager.popMatrix();
            }
        }

        @Override public boolean shouldCombineTextures() { return false; }
    }

    private static double interpolate(double previous, double current, float partialTicks) {
        return previous + (current - previous) * partialTicks;
    }
}
