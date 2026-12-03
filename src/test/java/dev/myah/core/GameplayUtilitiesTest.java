package dev.myah.core;

import org.junit.Assert;
import org.junit.Test;

public final class GameplayUtilitiesTest {
    @Test
    public void clampsFreelookPitchAndConfirmsOnlyNewHurtTime() {
        Assert.assertEquals(90F, FreelookService.clampPitch(120F), 0F);
        Assert.assertEquals(-90F, FreelookService.clampPitch(-120F), 0F);
        Assert.assertTrue(HitRegService.isConfirmed(3, 4));
        Assert.assertFalse(HitRegService.isConfirmed(4, 4));
    }
}
