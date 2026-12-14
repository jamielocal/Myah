package dev.myah.bedwars;

import dev.myah.config.MyahConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryEnderChest;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Silently frees the compass hotbar slot once per inventory opening during a live BedWars game. */
public final class CompassInventoryService {
    private final MyahConfig config;
    private final BedWarsGameDetector games;
    private GuiScreen lastScreen;

    public CompassInventoryService(MyahConfig config, BedWarsGameDetector games) {
        this.config = config;
        this.games = games;
    }

    public void tick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        GuiScreen screen = minecraft.currentScreen;
        if (screen == lastScreen) {
            return;
        }
        lastScreen = screen;
        if (!config.utilities.autoCompass || !(screen instanceof GuiContainer)
            || minecraft.thePlayer == null || minecraft.theWorld == null || minecraft.playerController == null) {
            return;
        }
        if (!canMove(games.getState(), minecraft.thePlayer.isEntityAlive(), minecraft.thePlayer.isSpectator(),
            minecraft.thePlayer.capabilities.allowFlying) || minecraft.thePlayer.inventory.getItemStack() != null) {
            return;
        }
        Container container = ((GuiContainer) screen).inventorySlots;
        if (container != minecraft.thePlayer.openContainer || !allowedInventory(screen, container)) {
            return;
        }
        Move move = findMove(container, minecraft.thePlayer.inventory, Items.compass);
        if (move == null || !container.getSlot(move.sourceSlot).canTakeStack(minecraft.thePlayer)
            || !container.getSlot(move.destinationSlot).canTakeStack(minecraft.thePlayer)) {
            return;
        }
        // A hotbar swap into an empty player slot avoids shift-clicking the compass into a chest/shop.
        minecraft.playerController.windowClick(container.windowId, move.destinationSlot, move.hotbarIndex, 2, minecraft.thePlayer);
    }

    public void reset() { lastScreen = null; }

    static boolean canMove(BedWarsGameState state, boolean alive, boolean spectator, boolean canFly) {
        return state == BedWarsGameState.IN_GAME && alive && !spectator && !canFly;
    }

    static boolean allowedInventory(GuiScreen screen, Container container) {
        if (screen instanceof GuiInventory) return true;
        if (!(screen instanceof GuiChest) || container == null) return false;
        for (Slot slot : container.inventorySlots) {
            if (slot.inventory instanceof InventoryEnderChest) return true;
        }
        return false;
    }

    static Move findMove(Container container, IInventory playerInventory, Item compass) {
        Slot source = null;
        int sourceIndex = -1;
        for (Slot slot : container.inventorySlots) {
            int index = playerIndex(slot, playerInventory);
            if (index >= 0 && index < 9 && slot.getHasStack() && slot.getStack().getItem() == compass) {
                source = slot;
                sourceIndex = index;
                break;
            }
        }
        if (source == null) {
            return null;
        }
        ItemStack stack = source.getStack();
        for (Slot slot : container.inventorySlots) {
            int index = playerIndex(slot, playerInventory);
            if (index >= 9 && index < 36 && !slot.getHasStack() && slot.isItemValid(stack)) {
                return new Move(source.slotNumber, slot.slotNumber, sourceIndex);
            }
        }
        return null;
    }

    /**
     * The slot's index within the player inventory, or -1. Uses vanilla {@code isHere} rather than Forge's
     * {@code getSlotIndex}, which does not exist on Lunar or Badlion.
     */
    static int playerIndex(Slot slot, IInventory playerInventory) {
        if (slot.inventory != playerInventory) return -1;
        for (int index = 0; index < 36; index++) if (slot.isHere(playerInventory, index)) return index;
        return -1;
    }

    static final class Move {
        final int sourceSlot;
        final int destinationSlot;
        final int hotbarIndex;
        Move(int sourceSlot, int destinationSlot, int hotbarIndex) {
            this.sourceSlot = sourceSlot;
            this.destinationSlot = destinationSlot;
            this.hotbarIndex = hotbarIndex;
        }
    }
}
