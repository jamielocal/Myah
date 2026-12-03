package dev.myah.api.flags;

import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import java.util.UUID;
import org.junit.Test;

public final class FlagMergerTest {
    @Test public void preservesSourceAttributionAndRemovesDuplicatePairs() {
        UUID uuid = UUID.randomUUID();
        PlayerFlag same = new PlayerFlag("local", "Watch", "note", 1D, 1L);
        PlayerFlag sourceTwo = new PlayerFlag("urchin", "Watch", "reason", 1D, 2L);
        assertEquals(2, FlagMerger.merge(Arrays.asList(
            new PlayerFlagResult("local", uuid, Arrays.asList(same, same), "AVAILABLE", 1L),
            new PlayerFlagResult("urchin", uuid, Arrays.asList(sourceTwo), "AVAILABLE", 2L))).size());
    }
}
