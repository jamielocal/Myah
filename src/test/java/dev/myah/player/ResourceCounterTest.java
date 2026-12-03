package dev.myah.player;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ResourceCounterTest {
    @Test public void totalsMultipleStacksOfEachResourceAndIgnoresUnrelatedItems() {
        int[] counts = new int[4];
        ResourceCounter.add(counts, "minecraft:iron_ingot", 64);
        ResourceCounter.add(counts, "minecraft:iron_ingot", 17);
        ResourceCounter.add(counts, "minecraft:emerald", 4);
        ResourceCounter.add(counts, "minecraft:diamond", 9);
        ResourceCounter.add(counts, "minecraft:gold_ingot", 23);
        ResourceCounter.add(counts, "minecraft:iron_block", 64);
        ResourceCounter.add(counts, "minecraft:emerald", -3);
        assertArrayEquals(new int[] {4, 9, 81, 23}, counts);
    }
}
