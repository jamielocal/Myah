package net.minecraftforge.client.event;

import java.util.ArrayList;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.fml.common.eventhandler.Event;

public class RenderGameOverlayEvent extends Event {
    public enum ElementType { ALL, HELMET, PORTAL, CROSSHAIRS, BOSSHEALTH, ARMOR, HEALTH, FOOD, AIR, HOTBAR, EXPERIENCE, TEXT, HEALTHMOUNT, JUMPBAR, CHAT, PLAYER_LIST, DEBUG }
    public final float partialTicks;
    public final ScaledResolution resolution;
    public final ElementType type;
    public RenderGameOverlayEvent(float partialTicks, ScaledResolution resolution) { this(partialTicks, resolution, ElementType.ALL); }
    protected RenderGameOverlayEvent(float partialTicks, ScaledResolution resolution, ElementType type) {
        this.partialTicks = partialTicks; this.resolution = resolution; this.type = type;
    }
    public static class Pre extends RenderGameOverlayEvent {
        public Pre(RenderGameOverlayEvent parent, ElementType type) { super(parent.partialTicks, parent.resolution, type); }
    }
    public static class Post extends RenderGameOverlayEvent {
        public Post(RenderGameOverlayEvent parent, ElementType type) { super(parent.partialTicks, parent.resolution, type); }
    }
    public static class Text extends Pre {
        public final ArrayList<String> left;
        public final ArrayList<String> right;
        public Text(RenderGameOverlayEvent parent, ArrayList<String> left, ArrayList<String> right) {
            super(parent, ElementType.TEXT); this.left = left; this.right = right;
        }
    }
}
