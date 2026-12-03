package dev.myah.ui;

import net.minecraft.util.BlockPos;
import org.junit.Assert;
import org.junit.Test;

public final class ClientEventsTest {
    @Test public void rejectsMissingAndInvalidServerAddresses() {
        Assert.assertFalse(ClientEvents.AddressValidator.valid(null));
        Assert.assertFalse(ClientEvents.AddressValidator.valid(":25565"));
        Assert.assertFalse(ClientEvents.AddressValidator.valid("play.example:0"));
        Assert.assertFalse(ClientEvents.AddressValidator.valid("play.example:not-a-port"));
        Assert.assertTrue(ClientEvents.AddressValidator.valid("play.example"));
        Assert.assertTrue(ClientEvents.AddressValidator.valid("play.example:25565"));
    }

    @Test public void onlyAllowsObsidianDestinationsAdjacentToBeds() {
        BlockPos target = new BlockPos(0, 0, 0);
        Assert.assertTrue(ClientEvents.isAdjacentToBed(target, position -> position.equals(new BlockPos(1, 0, 0))));
        Assert.assertFalse(ClientEvents.isAdjacentToBed(target, position -> false));
    }

    @Test public void treatsOnlyRealChestsAndEnderChestsAsStorage() {
        Assert.assertTrue(ClientEvents.isStorageTitle("container.chest", "Chest"));
        Assert.assertTrue(ClientEvents.isStorageTitle("container.chestDouble", "Large Chest"));
        Assert.assertTrue(ClientEvents.isStorageTitle("container.enderchest", "Ender Chest"));
        Assert.assertTrue(ClientEvents.isStorageTitle("§8Ender Chest", null));
        Assert.assertFalse(ClientEvents.isStorageTitle("Quick Buy", "Quick Buy"));
        Assert.assertFalse(ClientEvents.isStorageTitle("Item Shop", "Item Shop"));
        Assert.assertFalse(ClientEvents.isStorageTitle("Chest Upgrades", "Chest Upgrades"));
        Assert.assertFalse(ClientEvents.isStorageTitle(null, null));
    }

}
