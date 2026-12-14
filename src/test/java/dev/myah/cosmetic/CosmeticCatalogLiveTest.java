package dev.myah.cosmetic;

import dev.myah.config.MyahConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Covers the live-registry path: once Lunar's own cosmetics table has been read, the wardrobe
 * must use it instead of the bundled fallback table.
 */
public class CosmeticCatalogLiveTest {

    @After public void clearLiveRegistry() {
        // The live table is process-static; do not let one test leak into the next.
        CosmeticCatalog.resetLive();
    }

    private static List<Object[]> rows() {
        List<Object[]> rows = new ArrayList<Object[]>();
        rows.add(new Object[] { Integer.valueOf(4101), "Pumpkin Cape", "cloak" });
        rows.add(new Object[] { Integer.valueOf(4102), "Frost Cape", "cloak" });
        rows.add(new Object[] { Integer.valueOf(4200), "Dragon Wings", "wings" });
        return rows;
    }

    @Test public void liveRowsReplaceTheFallbackTable() {
        assertFalse(CosmeticCatalog.hasLive());
        CosmeticCatalog.adoptLive(rows());
        assertTrue(CosmeticCatalog.hasLive());
        assertEquals(3, CosmeticCatalog.total());

        List<CosmeticCatalog.Entry> cloaks = CosmeticCatalog.entries("cloak");
        assertEquals(2, cloaks.size());
        assertEquals("Pumpkin Cape", cloaks.get(0).name);
        assertEquals(4101, cloaks.get(0).id);
        assertEquals("cloak", cloaks.get(0).slot);
    }

    @Test public void liveSlotsComeFromTheRegistryNotAConstant() {
        CosmeticCatalog.adoptLive(rows());
        List<String> slots = CosmeticCatalog.activeSlots();
        assertEquals(Arrays.asList("cloak", "wings"), slots);
    }

    @Test public void liveIdsResolveByNameRegardlessOfSlot() {
        CosmeticCatalog.adoptLive(rows());
        CosmeticCatalog.Entry wings = CosmeticCatalog.findById(4200);
        assertTrue(wings != null);
        assertEquals("Dragon Wings", wings.name);
        assertEquals("Dragon Wings", CosmeticCatalog.nameOf(4200, null));
        assertNull(CosmeticCatalog.findById(1));
    }

    @Test public void malformedRowsAreIgnored() {
        CosmeticCatalog.adoptLive(rows());
        int before = CosmeticCatalog.total();
        List<Object[]> bad = new ArrayList<Object[]>();
        bad.add(new Object[] { "not-an-int", "Broken", "cloak" });
        bad.add(new Object[] { Integer.valueOf(1) });
        bad.add(null);
        CosmeticCatalog.adoptLive(bad);
        assertEquals(before, CosmeticCatalog.total());
    }

    @Test public void emptyAdoptionKeepsTheCurrentTable() {
        CosmeticCatalog.adoptLive(rows());
        CosmeticCatalog.adoptLive(new ArrayList<Object[]>());
        assertTrue(CosmeticCatalog.hasLive());
        assertEquals(3, CosmeticCatalog.total());
    }

    @Test public void unlockAllCoversEveryLiveEntry() {
        MyahConfig config = new MyahConfig();
        config.cosmetics.enabled = true;
        config.cosmetics.unlockAll = true;
        CosmeticCatalog.adoptLive(rows());
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertEquals(3, unlocker.unlockedCount());
        assertTrue(unlocker.owns("cloak", 4101));
        assertTrue(unlocker.owns("wings", 4200));
        // Unlock-all intentionally answers yes for unknown ids too: Lunar reports ids this
        // catalogue never sees, and the bridge passes them straight through.
        assertTrue(unlocker.owns("cloak", 1));
    }

    @Test public void liveCategoryIsAcceptedAsAnEquipSlot() {
        MyahConfig config = new MyahConfig();
        config.cosmetics.enabled = true;
        config.cosmetics.unlockAll = true;
        CosmeticCatalog.adoptLive(rows());
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertTrue(unlocker.equip("wings", 4200));
        assertEquals(Integer.valueOf(4200), unlocker.equippedId("wings"));
        assertFalse(unlocker.equip("hat", 4200));
    }

    // ------------------------------------------------------------------ performance contract

    /**
     * The wardrobe and the tick path both hammer these lookups, so they have to be map hits rather
     * than scans over the live registry. With a large table, thousands of calls must stay fast.
     */
    @Test public void lookupsStayCheapOnALargeRegistry() {
        List<Object[]> big = new ArrayList<Object[]>();
        for (int id = 1; id <= 6000; id++) {
            big.add(new Object[] { Integer.valueOf(id), "Cosmetic " + id, id % 2 == 0 ? "cloak" : "wings" });
        }
        CosmeticCatalog.adoptLive(big);
        assertEquals(6000, CosmeticCatalog.total());

        long started = System.nanoTime();
        for (int repeat = 0; repeat < 200; repeat++) {
            for (int id = 1; id <= 6000; id += 7) {
                CosmeticCatalog.nameOf(id, null);
            }
            CosmeticCatalog.entries("cloak");
            CosmeticCatalog.activeSlots();
        }
        long elapsedMs = (System.nanoTime() - started) / 1000000L;
        // Generous bound: the old scanning implementation took seconds for a fraction of this.
        assertTrue("6000-entry lookups took " + elapsedMs + "ms", elapsedMs < 2000L);
    }

    /** Repeated adoption of the same size must not grow the derived indexes. */
    @Test public void adoptionRebuildsDerivedIndexes() {
        CosmeticCatalog.adoptLive(rows());
        assertEquals(Arrays.asList("cloak", "wings"), CosmeticCatalog.activeSlots());

        List<Object[]> narrowed = new ArrayList<Object[]>();
        narrowed.add(new Object[] { Integer.valueOf(4300), "Only Hat", "hat" });
        CosmeticCatalog.adoptLive(narrowed);
        assertEquals(1, CosmeticCatalog.total());
        assertEquals(Arrays.asList("hat"), CosmeticCatalog.activeSlots());
        assertTrue(CosmeticCatalog.entries("cloak").isEmpty());
    }
}
