package dev.myah.ui.clickgui.component.setting;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class NumberSettingComponentTest {
    @Test public void clampsAndSnapsRelativeToMinimum() {
        assertEquals(.7D, NumberSettingComponent.snap(.1D, .7D, 1.5D, .05D), .000001D);
        assertEquals(1.5D, NumberSettingComponent.snap(2D, .7D, 1.5D, .05D), .000001D);
        assertEquals(.75D, NumberSettingComponent.snap(.74D, .7D, 1.5D, .05D), .000001D);
        assertEquals(.7D, NumberSettingComponent.snap(.72D, .7D, 1.5D, .05D), .000001D);
    }
}
