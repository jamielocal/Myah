package dev.myah.player;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

public final class ResourceCounter {
    private static final String[] ITEMS = {"minecraft:emerald", "minecraft:diamond", "minecraft:iron_ingot", "minecraft:gold_ingot"};
    private ResourceCounter() { }

    public static int[] count(InventoryPlayer inventory) {
        int[] counts = new int[ITEMS.length];
        if (inventory != null) for (ItemStack stack : inventory.mainInventory) {
            if (stack == null) continue;
            ResourceLocation name = Item.itemRegistry.getNameForObject(stack.getItem());
            add(counts, name == null ? "" : name.toString(), stack.stackSize);
        }
        return counts;
    }

    static void add(int[] counts, String item, int amount) {
        if (amount <= 0) return;
        for (int index = 0; index < ITEMS.length; index++) if (ITEMS[index].equals(item)) counts[index] += amount;
    }
}
