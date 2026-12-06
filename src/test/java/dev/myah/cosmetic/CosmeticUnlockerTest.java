package dev.myah.cosmetic;

import dev.myah.config.MyahConfig;
import java.util.Arrays;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The unlocker is local state only; these assert ownership answers and slot hygiene. */
public class CosmeticUnlockerTest {
    private static MyahConfig enabled() {
        MyahConfig config = new MyahConfig();
        config.cosmetics.enabled = true;

        return config;
    }
    @Test public void forceEnableTurnsTheWardrobeOnAndPersists() {
        MyahConfig config = new MyahConfig();
        config.cosmetics.enabled = false;
        config.cosmetics.unlockAll = false;
        final int[] saves = {0};
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, new Runnable() {
            @Override public void run() { saves[0]++; }
        });
        assertFalse(unlocker.enabled());
        unlocker.forceEnable();
        assertTrue(unlocker.enabled());
        assertTrue(config.cosmetics.enabled);
        assertTrue(config.cosmetics.unlockAll);
        assertEquals("forceEnable must persist exactly once", 1, saves[0]);
        unlocker.forceEnable();
        assertEquals("forceEnable is idempotent", 1, saves[0]);
    }


    @Test public void catalogIdsAreUniquePerSlot() {
        int total = 0;
        int populated = 0;
        for (String slot : CosmeticCatalog.SLOTS) {
            java.util.List<CosmeticCatalog.Entry> entries = CosmeticCatalog.entries(slot);
            total += entries.size();
            if (!entries.isEmpty()) populated++;
            for (CosmeticCatalog.Entry entry : entries) {
                assertEquals(slot, entry.slot);
                assertEquals(entry, CosmeticCatalog.find(slot, entry.id));
                assertTrue(entry.id > 0);
            }
        }
        assertEquals(total, CosmeticCatalog.total());
        // Slots mirror Lunar's own category enum, which has more members than the local fallback
        // table labels. Every slot must be listed, but not every slot needs a preset.
        assertTrue("fallback table must label at least one slot", populated > 0);
        assertTrue("slots must cover Lunar's categories", CosmeticCatalog.SLOTS.size() >= 20);
    }

    @Test public void ownsNothingWhileDisabled() {
        MyahConfig config = new MyahConfig();
        config.cosmetics.enabled = false;
        config.cosmetics.unlockAll = true;
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertFalse(unlocker.owns("cloak", 1));
        assertFalse(unlocker.owns(1));
        assertFalse(unlocker.enabled());
    }

    @Test public void unlockAllPresentsEveryCatalogEntry() {
        MyahConfig config = enabled();
        config.cosmetics.unlockAll = true;
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertTrue(unlocker.enabled());
        assertEquals(CosmeticCatalog.total(), unlocker.unlockedCount());
        for (String slot : CosmeticCatalog.SLOTS) {
            for (CosmeticCatalog.Entry entry : CosmeticCatalog.entries(slot)) {
                assertTrue(Integer.toString(entry.id), unlocker.owns(slot, entry.id));
            }
        }
    }

    @Test public void unknownIdsStillOwnedUnderUnlockAll() {
        // Lunar reports ids the catalogue does not know about; unlock-all must answer yes,
        // because the bridge passes Lunar's own ids straight through.
        MyahConfig config = enabled();
        config.cosmetics.unlockAll = true;
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertTrue(unlocker.owns(999_999));
        assertFalse(CosmeticCatalog.known(999_999));
        assertEquals("Cosmetic #999999", CosmeticCatalog.nameOf(999_999, "cloak"));
    }

    @Test public void selectiveUnlockOnlyOwnsListedIds() {
        MyahConfig config = enabled();
        config.cosmetics.unlockedIds = new java.util.ArrayList<Integer>(Arrays.asList(2, 120));
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertTrue(unlocker.owns("cloak", 2));
        assertTrue(unlocker.owns(2));
        assertTrue(unlocker.ownsById(Integer.valueOf(120)));
        assertFalse(unlocker.owns("cloak", 5));
        assertEquals(2, unlocker.unlockedCount());
    }

    @Test public void lockedEntriesAreHiddenFromTheWardrobe() {
        MyahConfig config = enabled();
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertEquals(0, unlocker.visible("cloak").size());
        unlocker.unlock("cloak", 5);
        assertEquals(1, unlocker.visible("cloak").size());
        assertEquals(5, unlocker.visible("cloak").get(0).id);
    }

    @Test public void equipRequiresOwnership() {
        MyahConfig config = enabled();
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertFalse(unlocker.equip("cloak", 2));
        assertNull(unlocker.equippedId("cloak"));
        unlocker.unlock("cloak", 2);
        assertTrue(unlocker.equip("cloak", 2));
        assertEquals(Integer.valueOf(2), unlocker.equippedId("cloak"));
    }

    @Test public void equipRejectsUnknownSlotsAndIds() {
        MyahConfig config = enabled();
        config.cosmetics.unlockAll = true;
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        assertFalse(unlocker.equip("rocket", 2));
        assertTrue(unlocker.equip("cloak", 2));
        assertEquals(Integer.valueOf(2), unlocker.equippedId("cloak"));
    }

    @Test public void lockAllClearsEquippedState() {
        MyahConfig config = enabled();
        config.cosmetics.unlockAll = true;
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        unlocker.equip("cloak", 2);
        unlocker.lockAll();
        assertNull(unlocker.equippedId("cloak"));
        assertNull(config.cosmetics.equippedBySlot.get("cloak"));
        assertTrue(config.cosmetics.unlockedIds.isEmpty());
    }

    @Test public void configRoundTripsThroughUnlockerState() {
        MyahConfig config = enabled();
        CosmeticUnlocker first = new CosmeticUnlocker(config, null);
        first.unlock("wings", 12);
        first.equip("wings", 12);
        // A fresh service (as after a restart) must read the same state back.
        CosmeticUnlocker second = new CosmeticUnlocker(config, null);
        assertTrue(second.owns("wings", 12));
        assertEquals(Integer.valueOf(12), second.equippedId("wings"));
        assertNotNull(CosmeticCatalog.find("wings", 12));
    }

    @Test public void lockDropsEquippedRowsPointingAtIt() {
        MyahConfig config = enabled();
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, null);
        unlocker.unlock(12);
        unlocker.equip("wings", 12);
        assertTrue(unlocker.lock(12));
        assertNull(unlocker.equippedId("wings"));
        assertFalse(unlocker.owns(12));
    }

    @Test public void saveCallbackFiresOnMutations() {
        MyahConfig config = enabled();
        final int[] saves = { 0 };
        CosmeticUnlocker unlocker = new CosmeticUnlocker(config, new Runnable() {
            @Override public void run() { saves[0]++; }
        });
        unlocker.unlock("hat", 32);
        unlocker.equip("hat", 32);
        unlocker.unequip("hat");
        assertEquals(3, saves[0]);
    }
}
