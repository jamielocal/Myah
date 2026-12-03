package dev.myah.alert;

import dev.myah.config.AnticheatMemoryStore;
import dev.myah.config.MyahConfig;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class AnticheatMemoryServiceTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void warnsOnceOnTheNextEncounterAndDoesNotWarnForTheCurrentFlag() throws Exception {
        MyahConfig config = new MyahConfig();
        AnticheatMemoryStore store = new AnticheatMemoryStore(temporary.newFolder(), null);
        AnticheatMemoryService memory = new AnticheatMemoryService(config, store);
        UUID player = UUID.randomUUID();
        assertNull(memory.encounter(player));
        memory.record(player, "Name", "Stasis");
        assertNull(memory.encounter(player));
        memory.resetQueue();
        assertEquals("Stasis", memory.encounter(player));
        assertNull(memory.encounter(player));
        memory.resetQueue();
        assertEquals("Stasis", memory.encounter(player));
    }

    @Test public void disabledMemoryDoesNotStoreFlagsOrConsumeNotices() throws Exception {
        MyahConfig config = new MyahConfig();
        AnticheatMemoryStore store = new AnticheatMemoryStore(temporary.newFolder(), null);
        AnticheatMemoryService memory = new AnticheatMemoryService(config, store);
        UUID player = UUID.randomUUID();
        config.detection.memory = false;
        memory.record(player, "Name", "Fast Mine");
        assertEquals(0, store.size());
        store.record(player, "Name", "Stasis", 0L);
        assertNull(memory.encounter(player));
        config.detection.memory = true;
        assertEquals("Stasis", memory.encounter(player));
    }
}
