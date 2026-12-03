package dev.myah.api.stats;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class BedWarsStatsMathTest {
    @Test public void protectsRatiosAgainstZeroDeaths() {
        assertEquals(7D, BedWarsStatsMath.ratio(7, 0), 0.0001D);
        assertEquals(2.5D, BedWarsStatsMath.ratio(5, 2), 0.0001D);
    }

    @Test public void derivesStarsFromPrismExperience() {
        assertEquals(0, BedWarsStatsMath.starsFromExperience(0));
        assertEquals(1, BedWarsStatsMath.starsFromExperience(500));
        assertEquals(4, BedWarsStatsMath.starsFromExperience(7000));
        assertEquals(100, BedWarsStatsMath.starsFromExperience(487000));
        assertEquals(223, BedWarsStatsMath.starsFromExperience(1076936));
    }
}
