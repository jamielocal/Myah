package net.minecraftforge.event.entity.player;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public abstract class PlayerUseItemEvent extends PlayerEvent {
    public final ItemStack item;
    public int duration;
    protected PlayerUseItemEvent(EntityPlayer player, ItemStack item, int duration) { super(player); this.item = item; this.duration = duration; }
    public static class Finish extends PlayerUseItemEvent {
        public ItemStack result;
        public Finish(EntityPlayer player, ItemStack item, int duration, ItemStack result) { super(player, item, duration); this.result = result; }
    }
}
