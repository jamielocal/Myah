package dev.myah.config;

import java.io.File;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class AnticheatMemoryStoreTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void persistsByUuidAcrossRestartsAndNameChanges() throws Exception {
        File directory = temporary.newFolder();
        UUID player = UUID.randomUUID();
        AnticheatMemoryStore store = new AnticheatMemoryStore(directory, null);
        store.record(player, "OldName", "Stasis", 1L);
        store.saveNow();
        AnticheatMemoryStore loaded = new AnticheatMemoryStore(directory, null);
        loaded.load();
        assertEquals("Stasis", loaded.previousCheck(player));
        assertNull(loaded.previousCheck(UUID.randomUUID()));
        loaded.record(player, "NewName", "Fast Mine", 2L);
        assertEquals(1, loaded.size());
        loaded.saveNow();
        store = new AnticheatMemoryStore(directory, null);
        store.load();
        assertEquals("Fast Mine", store.previousCheck(player));
    }

    @Test public void clearingPersistsAndBoundsStoredHistory() throws Exception {
        File directory = temporary.newFolder();
        AnticheatMemoryStore store = new AnticheatMemoryStore(directory, null);
        UUID oldest = new UUID(0L, 0L);
        for (int index = 0; index < 5001; index++) store.record(new UUID(0L, index), "Player", "Stasis", index);
        assertEquals(5000, store.size());
        assertNull(store.previousCheck(oldest));
        store.clear();
        store.saveNow();
        AnticheatMemoryStore loaded = new AnticheatMemoryStore(directory, null);
        loaded.load();
        assertEquals(0, loaded.size());
    }
}
