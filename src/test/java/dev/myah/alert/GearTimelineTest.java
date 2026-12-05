package dev.myah.alert;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.UUID;
import org.junit.Test;

public class GearTimelineTest {
    private final UUID player = UUID.randomUUID();

    @Test
    public void mapsBedWarsGearRegistryNames() {
        assertEquals(GearTimeline.Piece.CHAIN, GearTimeline.piece("minecraft:chainmail_leggings"));
        assertEquals(GearTimeline.Piece.IRON_ARMOR, GearTimeline.piece("minecraft:iron_boots"));
        assertEquals(GearTimeline.Piece.STONE_SWORD, GearTimeline.piece("minecraft:stone_sword"));
        assertEquals(GearTimeline.Piece.PICKAXE, GearTimeline.piece("minecraft:wooden_pickaxe"));
        assertEquals(GearTimeline.Piece.AXE, GearTimeline.piece("minecraft:stone_axe"));
        assertEquals(GearTimeline.Piece.SHEARS, GearTimeline.piece("minecraft:shears"));
        assertNull(GearTimeline.piece("minecraft:wooden_sword"));
        assertNull(GearTimeline.piece("minecraft:leather_chestplate"));
        assertNull(GearTimeline.piece(null));
    }

    @Test
    public void keepsFirstSightingAndSummarizesEarliestFirst() {
        GearTimeline gear = new GearTimeline();
        gear.observe(player, GearTimeline.Piece.STONE_SWORD, 41000L);
        gear.observe(player, GearTimeline.Piece.CHAIN, 34000L);
        gear.observe(player, GearTimeline.Piece.CHAIN, 90000L);
        assertEquals("chain 0:34, stone sword 0:41", gear.summary(player));
    }

    @Test
    public void ignoresSightingsBeforeMatchStartIsKnown() {
        GearTimeline gear = new GearTimeline();
        gear.observe(player, GearTimeline.Piece.CHAIN, -1L);
        assertEquals("", gear.summary(player));
        assertEquals(0, gear.rushScore(player));
    }

    @Test
    public void scoresFastRushKitHigherThanSlowBuys() {
        GearTimeline fast = new GearTimeline();
        fast.observe(player, GearTimeline.Piece.CHAIN, 28000L);
        fast.observe(player, GearTimeline.Piece.STONE_SWORD, 29000L);
        fast.observe(player, GearTimeline.Piece.SHEARS, 40000L);
        assertEquals(7, fast.rushScore(player));

        GearTimeline slow = new GearTimeline();
        slow.observe(player, GearTimeline.Piece.CHAIN, 150000L);
        slow.observe(player, GearTimeline.Piece.STONE_SWORD, 120000L);
        assertEquals(0, slow.rushScore(player));
    }

    @Test
    public void predictsLikelySniperOnlyWhenRushPairsWithOtherReasons() {
        assertEquals(0, GearTimeline.prediction(3, 0));
        assertEquals(1, GearTimeline.prediction(4, 0));
        assertEquals(2, GearTimeline.prediction(4, 1));
        assertEquals(1, GearTimeline.prediction(2, 2));
        assertEquals(2, GearTimeline.prediction(8, 0));
        assertEquals("likely sniper", GearTimeline.predictionLabel(2));
    }
}
