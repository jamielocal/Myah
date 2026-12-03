package dev.myah.notification;

import dev.myah.config.MyahConfig;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ToggleNotificationTest {
    @Test public void showsOnePlainLineAndReplacesThePreviousStateOfTheSameModule() {
        MyahConfig config = new MyahConfig();
        config.notifications.enabled = true;
        config.notifications.sound = false;
        NotificationManager manager = new NotificationManager(config);
        manager.showToggle("ItemAlerts", true);
        assertEquals("ItemAlerts Toggled on", manager.snapshot().get(0).getTitle());
        manager.showToggle("ItemAlerts", false);
        assertEquals(1, manager.snapshot().size());
        Notification value = manager.snapshot().get(0);
        assertEquals("ItemAlerts Toggled off", value.getTitle());
        assertEquals("", value.getMessage());
        assertTrue(value.isToggle());
    }

    @Test public void worksWithoutTheWatermarkAndRespectsTheNotificationsTogglePreference() {
        MyahConfig config = new MyahConfig();
        config.notifications.enabled = true;
        config.notifications.sound = false;
        config.watermark.enabled = false;
        NotificationManager manager = new NotificationManager(config);
        manager.showToggle("Watermark", false);
        assertEquals(1, manager.snapshot().size());
        config.watermark.moduleNotices = false;
        manager.showToggle("ItemAlerts", true);
        assertEquals(1, manager.snapshot().size());
    }

    @Test public void animationClampsAndEasesAtBothEndsOfTheNotificationLifetime() {
        Notification value = new Notification("Test", "", NotificationType.INFO, 1500L, "test", true);
        long start = value.getCreatedAt();
        assertEquals(0F, value.alpha(start - 1L), 0F);
        assertEquals(0F, value.alpha(start), 0F);
        assertEquals(.5F, value.alpha(start + 90L), .001F);
        assertEquals(1F, value.alpha(start + 180L), 0F);
        assertEquals(.5F, value.alpha(start + 1610L), .001F);
        assertEquals(0F, value.alpha(start + 1720L), 0F);
    }

    @Test public void defaultsOffAndDropsNotificationsWhileDisabled() {
        MyahConfig config = new MyahConfig();
        config.notifications.sound = false;
        assertFalse(config.watermark.enabled);
        assertFalse(config.notifications.enabled);
        NotificationManager manager = new NotificationManager(config);
        manager.showToggle("ItemAlerts", true);
        manager.show("Alert", "Details", NotificationType.WARNING);
        assertTrue(manager.snapshot().isEmpty());
        config.notifications.enabled = true;
        assertTrue(manager.snapshot().isEmpty());
        manager.showToggle("ItemAlerts", true);
        assertEquals(1, manager.snapshot().size());
        config.notifications.enabled = false;
        assertTrue(manager.snapshot().isEmpty());
        config.notifications.enabled = true;
        assertTrue(manager.snapshot().isEmpty());
    }
}
