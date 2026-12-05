package net.minecraftforge.client.event;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.common.eventhandler.Event;

public class EntityViewRenderEvent extends Event {
    public final EntityRenderer renderer;
    public final Entity entity;
    public final Block block;
    public final double renderPartialTicks;
    public EntityViewRenderEvent(EntityRenderer renderer, Entity entity, Block block, double ticks) {
        this.renderer = renderer; this.entity = entity; this.block = block; renderPartialTicks = ticks;
    }
    public static class CameraSetup extends EntityViewRenderEvent {
        public float yaw, pitch, roll;
        public CameraSetup(EntityRenderer renderer, Entity entity, Block block, double ticks, float yaw, float pitch, float roll) {
            super(renderer, entity, block, ticks); this.yaw = yaw; this.pitch = pitch; this.roll = roll;
        }
    }
}
