package net.minecraftforge.event.entity.player;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.eventhandler.Event;

public class PlayerEvent extends Event {
    public final EntityPlayer entityPlayer;
    public PlayerEvent(EntityPlayer player) { entityPlayer = player; }
    public static class NameFormat extends PlayerEvent {
        public final String username;
        public String displayname;
        public NameFormat(EntityPlayer player, String username) { super(player); this.username = username; displayname = username; }
    }
}
