package net.minecraftforge.client.event;

import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;

public abstract class RenderPlayerEvent extends PlayerEvent {
    public final RenderPlayer renderer;
    public final float partialRenderTick;
    public final double x, y, z;
    public RenderPlayerEvent(EntityPlayer player, RenderPlayer renderer, float ticks, double x, double y, double z) {
        super(player); this.renderer = renderer; partialRenderTick = ticks; this.x = x; this.y = y; this.z = z;
    }
    public static class Pre extends RenderPlayerEvent {
        public Pre(EntityPlayer player, RenderPlayer renderer, float ticks, double x, double y, double z) { super(player, renderer, ticks, x, y, z); }
    }
    public static class Post extends RenderPlayerEvent {
        public Post(EntityPlayer player, RenderPlayer renderer, float ticks, double x, double y, double z) { super(player, renderer, ticks, x, y, z); }
    }
}
