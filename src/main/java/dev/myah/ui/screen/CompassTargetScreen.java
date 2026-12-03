package dev.myah.ui.screen;

import dev.myah.core.MyahCore;
import dev.myah.chat.MyahChat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Chest-style selector drawn locally, without opening a container or sending inventory clicks. */
public final class CompassTargetScreen extends GuiScreen {
    private static final ResourceLocation CHEST = new ResourceLocation("textures/gui/container/generic_54.png");
    private static final ResourceLocation DEFAULT_SKIN = new ResourceLocation("textures/entity/steve.png");
    private static final int PAGE_SIZE = 27;
    private final GuiScreen parent;
    private final List<EntityPlayer> players = new ArrayList<EntityPlayer>();
    private int left;
    private int top;
    private int page;
    private int ticks;

    public CompassTargetScreen(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        left = (width - 176) / 2;
        top = (height - 110) / 2;
        buttonList.clear();
        buttonList.add(new GuiButton(1, left, top + 84, 52, 20, "Previous"));
        buttonList.add(new GuiButton(3, left + 56, top + 84, 64, 20, "Clear"));
        buttonList.add(new GuiButton(2, left + 124, top + 84, 52, 20, "Next"));
        refresh();
    }

    @Override public void updateScreen() {
        if (mc.theWorld == null || mc.thePlayer == null) { mc.displayGuiScreen(null); return; }
        if (++ticks % 10 == 0) refresh();
    }

    private void refresh() {
        players.clear();
        if (mc.theWorld != null && mc.thePlayer != null) {
            for (EntityPlayer player : mc.theWorld.playerEntities) {
                if (player != mc.thePlayer && player.isEntityAlive() && !player.isSpectator()
                    && withinRange(player.posX - mc.thePlayer.posX, player.posZ - mc.thePlayer.posZ, mc.gameSettings.renderDistanceChunks)) {
                    players.add(player);
                }
            }
            Collections.sort(players, new Comparator<EntityPlayer>() {
                @Override public int compare(EntityPlayer first, EntityPlayer second) {
                    int distance = Double.compare(first.getDistanceSqToEntity(mc.thePlayer), second.getDistanceSqToEntity(mc.thePlayer));
                    return distance != 0 ? distance : first.getName().compareToIgnoreCase(second.getName());
                }
            });
        }
        page = Math.min(page, pageCount(players.size()) - 1);
        for (GuiButton button : buttonList) {
            if (button.id == 1) button.enabled = page > 0;
            if (button.id == 2) button.enabled = page + 1 < pageCount(players.size());
        }
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        GlStateManager.color(1F, 1F, 1F, 1F);
        mc.getTextureManager().bindTexture(CHEST);
        drawTexturedModalRect(left, top, 0, 0, 176, 71);
        drawTexturedModalRect(left, top + 71, 0, 215, 176, 7);
        fontRendererObj.drawString("Compass targets", left + 8, top + 6, 0x404040);
        String caption = players.size() + " players  |  " + (page + 1) + "/" + pageCount(players.size());
        drawCenteredString(fontRendererObj, caption, left + 88, top - 12, 0xFFE6E6F0);
        int hovered = -1;
        for (int slot = 0; slot < PAGE_SIZE && page * PAGE_SIZE + slot < players.size(); slot++) {
            EntityPlayer player = players.get(page * PAGE_SIZE + slot);
            int x = left + 8 + slot % 9 * 18;
            int y = top + 18 + slot / 9 * 18;
            boolean selected = player.getName().equalsIgnoreCase(MyahCore.get().config().get().utilities.freeCompassTarget);
            if (selected) drawRect(x - 1, y - 1, x + 17, y + 17, 0xFF5D5FEF);
            NetworkPlayerInfo info = mc.getNetHandler() == null ? null : mc.getNetHandler().getPlayerInfo(player.getUniqueID());
            mc.getTextureManager().bindTexture(info == null ? DEFAULT_SKIN : info.getLocationSkin());
            GlStateManager.color(1F, 1F, 1F, 1F);
            drawScaledCustomSizeModalRect(x, y, 8F, 8F, 8, 8, 16, 16, 64F, 64F);
            drawScaledCustomSizeModalRect(x, y, 40F, 8F, 8, 8, 16, 16, 64F, 64F);
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                hovered = page * PAGE_SIZE + slot;
                drawRect(x, y, x + 16, y + 16, 0x66FFFFFF);
            }
        }
        if (players.isEmpty()) drawCenteredString(fontRendererObj, "No nearby players", left + 88, top + 40, 0xFF555555);
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (hovered >= 0 && mc.thePlayer != null) {
            EntityPlayer player = players.get(hovered);
            List<String> tooltip = new ArrayList<String>();
            tooltip.add(dev.myah.chat.PlayerNames.colorize(player.getName()));
            tooltip.add("\u00a77" + Math.round(player.getDistanceToEntity(mc.thePlayer)) + "m away");
            tooltip.add("\u00a7aClick to track");
            drawHoveringText(tooltip, mouseX, mouseY);
        }
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (button == 0 && mc.theWorld != null) {
            int slot = slotAt(mouseX - left - 8, mouseY - top - 18);
            int index = page * PAGE_SIZE + slot;
            if (slot >= 0 && index < players.size()) {
                EntityPlayer player = players.get(index);
                if (!mc.theWorld.playerEntities.contains(player)) { refresh(); return; }
                MyahCore.get().config().get().utilities.freeCompassTarget = player.getName();
                MyahCore.get().config().get().utilities.freeCompass = true;
                MyahCore.get().config().saveSoon();
                mc.displayGuiScreen(null);
                MyahChat.info("Compass | Tracking " + player.getName() + ".");
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id == 1 && page > 0) page--;
        if (button.id == 2 && page + 1 < pageCount(players.size())) page++;
        if (button.id == 3) {
            MyahCore.get().config().get().utilities.freeCompassTarget = "";
            MyahCore.get().config().saveSoon();
        }
        refresh();
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            page = Math.max(0, Math.min(pageCount(players.size()) - 1, page + (wheel < 0 ? 1 : -1)));
            refresh();
        }
    }

    @Override protected void keyTyped(char character, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
        else super.keyTyped(character, keyCode);
    }

    @Override public boolean doesGuiPauseGame() { return false; }
    static int pageCount(int size) { return Math.max(1, (size + PAGE_SIZE - 1) / PAGE_SIZE); }
    static boolean withinRange(double dx, double dz, int chunks) {
        int range = Math.max(1, chunks) * 16;
        return Math.abs(dx) <= range && Math.abs(dz) <= range;
    }
    static int slotAt(int x, int y) {
        if (x < 0 || y < 0 || x >= 162 || y >= 54 || x % 18 >= 16 || y % 18 >= 16) return -1;
        return y / 18 * 9 + x / 18;
    }
}
