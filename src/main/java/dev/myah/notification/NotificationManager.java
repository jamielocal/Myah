package dev.myah.notification;

import dev.myah.config.MyahConfig;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;

public final class NotificationManager {
    private final MyahConfig config;
    private final List<Notification> notifications = new ArrayList<Notification>();

    public NotificationManager(MyahConfig config) { this.config = config; }
    public synchronized void showToggle(String name, boolean enabled) {
        if (!config.notifications.enabled || !config.watermark.moduleNotices) return;
        String key = "module-toggle-" + name;
        notifications.removeIf(value -> value.getDuplicateKey().equals(key));
        notifications.add(new Notification(trim(name, 48) + " Toggled " + (enabled ? "on" : "off"), "",
            NotificationType.INFO, config.notifications.durationMs, key, true));
        while (notifications.size() > 6) notifications.remove(0);
        playSound();
    }
    public synchronized void show(String title, String message, NotificationType type) { show(title, message, type, title + '\u0000' + message); }
    public synchronized void show(String title, String message, NotificationType type, String duplicateKey) {
        if (!config.notifications.enabled) return;
        long now = System.currentTimeMillis();
        for (Notification notification : notifications) if (notification.getDuplicateKey().equals(duplicateKey) && now - notification.getCreatedAt() < 2000L) return;
        notifications.add(new Notification(trim(title, 48), trim(message, 160), type, config.notifications.durationMs, duplicateKey));
        while (notifications.size() > 6) notifications.remove(0);
        playSound();
    }
    public synchronized List<Notification> snapshot() {
        if (!config.notifications.enabled) notifications.clear();
        prune();
        return new ArrayList<Notification>(notifications);
    }
    public synchronized void dismiss(Notification notification) { notifications.remove(notification); }
    public synchronized void clear() { notifications.clear(); }
    private void playSound() {
        if (!config.notifications.sound) return;
        try {
            final Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null) return;
            minecraft.addScheduledTask(new Runnable() {
                @Override public void run() {
                    try {
                        if (minecraft.getSoundHandler() != null) minecraft.getSoundHandler().playSound(
                            PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 1F));
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }
    private void prune() { long now = System.currentTimeMillis(); for (Iterator<Notification> it = notifications.iterator(); it.hasNext();) if (it.next().expired(now)) it.remove(); }
    private static String trim(String value, int maximum) { value = value == null ? "" : value.trim(); return value.length() <= maximum ? value : value.substring(0, maximum - 1) + "…"; }
}
