package dev.myah.core;

import org.junit.Test;
import static org.junit.Assert.*;

public final class WorldChangerServiceTest {
    @Test public void selectsSkyTimesWithoutOverridingServerModeOrUnknownValues() {
        assertEquals(-1L, WorldChangerService.selectedTime("Server", 0));
        assertEquals(-1L, WorldChangerService.selectedTime(null, 0));
        assertEquals(0L, WorldChangerService.selectedTime("Sunrise", 0));
        assertEquals(6000L, WorldChangerService.selectedTime("Day", 0));
        assertEquals(12000L, WorldChangerService.selectedTime("Sunset", 0));
        assertEquals(18000L, WorldChangerService.selectedTime("Night", 0));
        assertEquals(23999L, WorldChangerService.selectedTime("Custom", -1));
        assertEquals(1L, WorldChangerService.selectedTime("Custom", 24001));
    }

    @Test public void restoresAdvancingServerTimeButPreservesFrozenServerTime() {
        assertEquals(12030L, WorldChangerService.restoredTime(12000L, true, 30L));
        assertEquals(12000L, WorldChangerService.restoredTime(12000L, false, 30L));
        assertEquals(12000L, WorldChangerService.restoredTime(12000L, true, -30L));
    }

    @Test public void selectsClearRainThunderAndServerWeather() {
        assertEquals(-1, WorldChangerService.selectedWeather("Server"));
        assertEquals(-1, WorldChangerService.selectedWeather(null));
        assertEquals(0, WorldChangerService.selectedWeather("Clear"));
        assertEquals(1, WorldChangerService.selectedWeather("Rain"));
        assertEquals(2, WorldChangerService.selectedWeather("Thunder"));
    }

    @Test public void remembersVanillaRainTransitionsAndLatestServerStrengths() {
        WorldChangerService.WeatherState weather = new WorldChangerService.WeatherState();
        weather.update(1, 0F);
        assertTrue(weather.raining);
        assertEquals(0F, weather.rain, 0F);
        weather.update(7, .7F);
        weather.update(8, .4F);
        assertEquals(.7F, weather.rain, 0F);
        assertEquals(.4F, weather.thunder, 0F);
        weather.update(7, Float.NaN);
        assertEquals(.7F, weather.rain, 0F);
        weather.update(8, 2F);
        assertEquals(1F, weather.thunder, 0F);
        weather.update(2, 0F);
        assertFalse(weather.raining);
        assertEquals(1F, weather.rain, 0F);
        weather.update(7, 0F);
        assertEquals(0F, weather.rain, 0F);
    }
}
