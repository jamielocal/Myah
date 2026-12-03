package dev.myah.bedwars;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CompassInventoryServiceTest {
    @Test public void findsTheCompassInAnyHotbarPositionAndUsesContainerSlotIds() {
        for (int hotbar : new int[] {8, 2, 0}) {
            InventoryBasic player = new InventoryBasic("player", true, 36);
            InventoryBasic chest = new InventoryBasic("chest", true, 27);
            Item compass = new Item();
            player.setInventorySlotContents(hotbar, new ItemStack(compass));
            InventoryContainer container = container(player, chest);
            CompassInventoryService.Move move = CompassInventoryService.findMove(container, player, compass);
            assertNotNull(move);
            assertEquals(hotbar, move.hotbarIndex);
            assertEquals(54 + hotbar, move.sourceSlot);
            assertEquals(27, move.destinationSlot);
            assertSame(player, container.getSlot(move.destinationSlot).inventory);
            assertEquals(9, container.getSlot(move.destinationSlot).getSlotIndex());
        }
    }

    @Test public void skipsFilledInventoryWithoutUsingEmptyChestSlots() {
        InventoryBasic player = new InventoryBasic("player", true, 36);
        Item compass = new Item();
        player.setInventorySlotContents(8, new ItemStack(compass));
        for (int index = 9; index < 36; index++) {
            player.setInventorySlotContents(index, new ItemStack(new Item()));
        }
        assertNull(CompassInventoryService.findMove(container(player, new InventoryBasic("chest", true, 27)), player, compass));
        player.setInventorySlotContents(18, null);
        CompassInventoryService.Move move = CompassInventoryService.findMove(container(player, null), player, compass);
        assertEquals(9, move.destinationSlot);
    }

    @Test public void leavesCompassesAlreadyInMainInventoryOrChestsAlone() {
        InventoryBasic player = new InventoryBasic("player", true, 36);
        InventoryBasic chest = new InventoryBasic("chest", true, 27);
        Item compass = new Item();
        player.setInventorySlotContents(12, new ItemStack(compass));
        chest.setInventorySlotContents(8, new ItemStack(compass));
        assertNull(CompassInventoryService.findMove(container(player, chest), player, compass));
    }

    @Test public void onlyRunsInLiveGamesForLivingNonFlyingPlayers() {
        assertTrue(CompassInventoryService.canMove(BedWarsGameState.IN_GAME, true, false, false));
        assertFalse(CompassInventoryService.canMove(BedWarsGameState.LOBBY, true, false, false));
        assertFalse(CompassInventoryService.canMove(BedWarsGameState.PRE_GAME, true, false, false));
        assertFalse(CompassInventoryService.canMove(BedWarsGameState.ENDED, true, false, false));
        assertFalse(CompassInventoryService.canMove(BedWarsGameState.IN_GAME, false, false, false));
        assertFalse(CompassInventoryService.canMove(BedWarsGameState.IN_GAME, true, true, false));
        assertFalse(CompassInventoryService.canMove(BedWarsGameState.IN_GAME, true, false, true));
    }

    private static InventoryContainer container(InventoryBasic player, InventoryBasic chest) {
        InventoryContainer container = new InventoryContainer();
        if (chest != null) {
            for (int index = 0; index < chest.getSizeInventory(); index++) {
                container.add(new Slot(chest, index, 0, 0));
            }
        }
        for (int index = 9; index < 36; index++) {
            container.add(new Slot(player, index, 0, 0));
        }
        for (int index = 0; index < 9; index++) {
            container.add(new Slot(player, index, 0, 0));
        }
        return container;
    }

    private static final class InventoryContainer extends Container {
        void add(Slot slot) { addSlotToContainer(slot); }
        @Override public boolean canInteractWith(EntityPlayer player) { return true; }
    }
}
